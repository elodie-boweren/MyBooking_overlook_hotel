#!/usr/bin/env python3
"""
MyBooking — Fail-Closed Normalized SARIF Evaluator for Read-Only PR SAST (CICD-009)
===================================================================================
Evaluates CodeQL SARIF output(s) produced during read-only PR analysis (`contents: read`,
zero `upload-sarif`, zero `security-events: write`) against MyBooking's Stage B SAST
policy (cicd-architecture.md §§6.3, 12):
  1. Parses SARIF 2.1.0 JSON and builds rule -> numeric `security-severity` map.
  2. Fails closed on malformed/missing SARIF, missing/non-numeric `security-severity`
     for any reported result, or CodeQL tool/version mismatch when comparing base vs head.
  3. Normalizes finding identity as `(ruleId, primaryArtifactUri, stableFingerprintOrRegionHash)`.
     When `--base-sarif` is provided, compares head against base so pre-existing baseline
     findings with matching normalized identity are ignored while any newly introduced or
     unmatched finding with `security-severity >= 7.0` blocks the PR unless covered by an
     active, unexpired `CICD-008` exception in `docs/security/exceptions/`.

Usage:
  python3 scripts/ci/evaluate-sarif.py --head-sarif <file.sarif> [--base-sarif <base.sarif>] [--threshold 7.0]
  python3 scripts/ci/evaluate-sarif.py --run-self-tests
"""

import argparse
import datetime
import hashlib
import importlib.util
import json
import sys
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
_spec = importlib.util.spec_from_file_location(
    "validate_security_exceptions", SCRIPT_DIR / "validate-security-exceptions.py"
)
_exc_mod = importlib.util.module_from_spec(_spec)
assert _spec and _spec.loader
_spec.loader.exec_module(_exc_mod)


def _extract_rule_severities(run: dict) -> Dict[str, float]:
    tool = run.get("tool")
    if not isinstance(tool, dict):
        raise ValueError("Malformed SARIF: run missing 'tool' object")
    driver = tool.get("driver")
    if not isinstance(driver, dict):
        raise ValueError("Malformed SARIF: tool missing 'driver' object")

    rules_list = list(driver.get("rules") or [])
    for ext in (tool.get("extensions") or []):
        if isinstance(ext, dict):
            rules_list.extend(ext.get("rules") or [])

    severities: Dict[str, float] = {}
    for rule in rules_list:
        if not isinstance(rule, dict):
            continue
        rule_id = rule.get("id")
        if not rule_id:
            continue
        props = rule.get("properties") or {}
        raw_sev = props.get("security-severity")
        if raw_sev is not None:
            try:
                severities[str(rule_id)] = float(raw_sev)
            except (TypeError, ValueError) as exc:
                raise ValueError(
                    f"Non-numeric security-severity for rule '{rule_id}': {raw_sev!r}"
                ) from exc
    return severities


def _tool_signature(sarif: dict) -> Tuple[str, str]:
    runs = sarif.get("runs")
    if not isinstance(runs, list) or not runs:
        raise ValueError("Malformed SARIF: missing non-empty 'runs' array")
    driver = (runs[0].get("tool") or {}).get("driver") or {}
    name = str(driver.get("name", "")).strip()
    version = str(driver.get("semanticVersion") or driver.get("version") or "").strip()
    if not name:
        raise ValueError("Malformed SARIF: tool.driver.name is missing")
    return name, version


def _normalize_finding_identity(result: dict) -> Tuple[str, str, str]:
    rule_id = str(result.get("ruleId") or "").strip()
    if not rule_id:
        raise ValueError("Malformed SARIF result: missing 'ruleId'")

    locations = result.get("locations") or []
    artifact_uri = "unknown"
    region_basis = ""
    if locations and isinstance(locations[0], dict):
        phys = locations[0].get("physicalLocation") or {}
        artifact_uri = str((phys.get("artifactLocation") or {}).get("uri") or "unknown").strip()
        region = phys.get("region") or {}
        snippet = str((region.get("snippet") or {}).get("text") or "").strip()
        if snippet:
            region_basis = f"snippet:{snippet}"
        else:
            region_basis = f"line:{region.get('startLine', '')}:col:{region.get('startColumn', '')}"

    partial_fps = result.get("partialFingerprints") or {}
    if isinstance(partial_fps, dict) and partial_fps:
        stable_fp = str(
            partial_fps.get("primaryLocationLineHash")
            or partial_fps.get("primaryLocationStartColumnFingerprint")
            or next(iter(partial_fps.values()))
        ).strip()
    else:
        stable_fp = hashlib.sha256(f"{rule_id}|{artifact_uri}|{region_basis}".encode("utf-8")).hexdigest()[:16]

    return rule_id, artifact_uri, stable_fp


def extract_findings(sarif: object) -> List[Tuple[Tuple[str, str, str], float, str]]:
    if not isinstance(sarif, dict) or "runs" not in sarif:
        raise ValueError("Malformed SARIF document: missing top-level 'runs'")
    runs = sarif.get("runs")
    if not isinstance(runs, list) or not runs:
        raise ValueError("Malformed SARIF document: 'runs' must be a non-empty list")

    findings: List[Tuple[Tuple[str, str, str], float, str]] = []
    for run in runs:
        if not isinstance(run, dict):
            raise ValueError("Malformed SARIF: run entry must be an object")
        rule_severities = _extract_rule_severities(run)
        for res in (run.get("results") or []):
            if not isinstance(res, dict):
                raise ValueError("Malformed SARIF: result entry must be an object")
            identity = _normalize_finding_identity(res)
            rule_id = identity[0]
            props = res.get("properties") or {}
            if "security-severity" in props and props["security-severity"] is not None:
                try:
                    sev = float(props["security-severity"])
                except (TypeError, ValueError) as exc:
                    raise ValueError(
                        f"Non-numeric result security-severity for '{rule_id}': {props['security-severity']!r}"
                    ) from exc
            elif rule_id in rule_severities:
                sev = rule_severities[rule_id]
            else:
                # Fail closed per CICD-009 §3: missing security-severity on a reported finding is an error
                raise ValueError(f"Missing numeric 'security-severity' metadata for reported rule '{rule_id}'")

            msg = str((res.get("message") or {}).get("text") or "").strip()
            findings.append((identity, sev, msg))

    return findings


def is_excepted(rule_id: str, artifact_uri: str, active_exceptions: List[Dict[str, str]]) -> bool:
    for exc in active_exceptions:
        if exc["finding_id"].strip().lower() == rule_id.strip().lower():
            comp = exc["component"].strip().lower()
            if comp in artifact_uri.strip().lower() or artifact_uri.strip().lower() in comp:
                return True
    return False


def evaluate_sarif_documents(
    head_sarif: object,
    base_sarif: Optional[object],
    threshold: float,
    active_exceptions: List[Dict[str, str]],
) -> List[str]:
    head_sig = _tool_signature(head_sarif)
    baseline_ids: Set[Tuple[str, str, str]] = set()

    if base_sarif is not None:
        base_sig = _tool_signature(base_sarif)
        if base_sig != head_sig:
            raise ValueError(
                f"Fail-closed SARIF version/tool mismatch: base={base_sig} vs head={head_sig}"
            )
        for identity, _, _ in extract_findings(base_sarif):
            baseline_ids.add(identity)

    blocking: List[str] = []
    for identity, severity, msg in extract_findings(head_sarif):
        if identity in baseline_ids:
            continue
        if severity >= threshold:
            rule_id, artifact_uri, fp = identity
            if not is_excepted(rule_id, artifact_uri, active_exceptions):
                blocking.append(
                    f"[{severity:.1f}] {rule_id} at {artifact_uri} (fp={fp}): {msg}"
                )

    return blocking


def run_self_tests() -> None:
    print("[evaluate-sarif] Running fail-closed SARIF evaluator self-tests (CICD-009 §8)...")

    def make_sarif(results, rule_sev="8.5", version="2.20.0"):
        rule_props = {"security-severity": rule_sev} if rule_sev is not None else {}
        return {
            "version": "2.1.0",
            "runs": [
                {
                    "tool": {
                        "driver": {
                            "name": "CodeQL",
                            "semanticVersion": version,
                            "rules": [{"id": "java/ssrf", "properties": rule_props}],
                        }
                    },
                    "results": results,
                }
            ],
        }

    # 1. Clean SARIF -> PASS
    assert evaluate_sarif_documents(make_sarif([]), None, 7.0, []) == []
    print("[evaluate-sarif] PASS: Clean SARIF passes")

    # 2. Newly introduced finding with security-severity >= 7.0 -> BLOCK
    ssrf_finding = {
        "ruleId": "java/ssrf",
        "message": {"text": "Server-side request forgery"},
        "locations": [{"physicalLocation": {"artifactLocation": {"uri": "backend/src/Proxy.java"}, "region": {"startLine": 42}}}],
        "partialFingerprints": {"primaryLocationLineHash": "abc123"},
    }
    blocked = evaluate_sarif_documents(make_sarif([ssrf_finding], "8.5"), make_sarif([]), 7.0, [])
    assert len(blocked) == 1 and "java/ssrf" in blocked[0]
    print(f"[evaluate-sarif] PASS (blocked new >=7.0 finding): {blocked[0]}")

    # 3. Missing security-severity metadata -> FAIL CLOSED
    try:
        evaluate_sarif_documents(make_sarif([ssrf_finding], rule_sev=None), None, 7.0, [])
    except ValueError as err:
        print(f"[evaluate-sarif] PASS (rejected missing security-severity): {err}")
    else:
        raise AssertionError("Missing security-severity was NOT rejected")

    # 4. Non-numeric security-severity metadata -> FAIL CLOSED
    try:
        evaluate_sarif_documents(make_sarif([ssrf_finding], rule_sev="HIGH-INVALID"), None, 7.0, [])
    except ValueError as err:
        print(f"[evaluate-sarif] PASS (rejected non-numeric security-severity): {err}")
    else:
        raise AssertionError("Non-numeric security-severity was NOT rejected")

    # 5. Base/head CodeQL tool version mismatch -> FAIL CLOSED
    try:
        evaluate_sarif_documents(make_sarif([], version="2.20.0"), make_sarif([], version="2.19.0"), 7.0, [])
    except ValueError as err:
        print(f"[evaluate-sarif] PASS (rejected base/head version mismatch): {err}")
    else:
        raise AssertionError("Version mismatch was NOT rejected")

    # 6. Malformed SARIF -> FAIL CLOSED
    try:
        evaluate_sarif_documents({"not": "sarif"}, None, 7.0, [])
    except ValueError as err:
        print(f"[evaluate-sarif] PASS (rejected malformed SARIF): {err}")
    else:
        raise AssertionError("Malformed SARIF was NOT rejected")

    print("[evaluate-sarif] All 6 SARIF fail-closed self-tests passed.")


def main() -> int:
    parser = argparse.ArgumentParser(description="Fail-closed SARIF evaluator for read-only PR SAST (CICD-009).")
    parser.add_argument("--head-sarif", nargs="+", help="One or more head SARIF files to evaluate")
    parser.add_argument("--base-sarif", default=None, help="Optional base SARIF file for head-vs-base diff")
    parser.add_argument("--threshold", type=float, default=7.0, help="Blocking security-severity threshold (default 7.0)")
    parser.add_argument("--exceptions-dir", default="docs/security/exceptions", help="Path to CICD-008 exceptions directory")
    parser.add_argument("--run-self-tests", action="store_true", help="Run built-in negative self-tests")
    args = parser.parse_args()

    try:
        if args.run_self_tests:
            run_self_tests()
            if not args.head_sarif:
                return 0

        if not args.head_sarif:
            raise ValueError("--head-sarif is required")

        repo_root = Path(__file__).resolve().parents[2]
        exceptions_dir = Path(args.exceptions_dir)
        if not exceptions_dir.is_absolute():
            exceptions_dir = repo_root / exceptions_dir
        today = datetime.datetime.now(datetime.timezone.utc).date()

        active_exceptions = _exc_mod.load_and_validate_directory(
            exceptions_dir, today, require_codeowners=True, repo_root=repo_root
        )

        base_doc = None
        if args.base_sarif:
            base_path = Path(args.base_sarif)
            if not base_path.is_file():
                raise ValueError(f"Base SARIF file not found: {base_path}")
            base_doc = json.loads(base_path.read_text(encoding="utf-8"))

        all_blocking: List[str] = []
        for sarif_arg in args.head_sarif:
            p = Path(sarif_arg)
            if not p.is_file():
                raise ValueError(f"Head SARIF file not found: {p}")
            head_doc = json.loads(p.read_text(encoding="utf-8"))
            all_blocking.extend(evaluate_sarif_documents(head_doc, base_doc, args.threshold, active_exceptions))

        if all_blocking:
            print(f"[evaluate-sarif] FAIL: {len(all_blocking)} blocking SAST finding(s) >= {args.threshold}:", file=sys.stderr)
            for item in all_blocking:
                print(f"  - {item}", file=sys.stderr)
            return 1

        print(f"[evaluate-sarif] PASS: Zero unapproved SAST findings >= {args.threshold} across {len(args.head_sarif)} SARIF file(s).")
        return 0
    except Exception as exc:
        print(f"[evaluate-sarif] FAIL: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())

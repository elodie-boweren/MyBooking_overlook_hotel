#!/usr/bin/env python3
"""
MyBooking — Two-Pass Trivy Filesystem SCA Evaluator (CICD-007 / CICD-008)
=========================================================================
Evaluates a Trivy `fs --format json` visibility report against MyBooking's
Stage B SCA policy (cicd-architecture.md §§6.3, 12):
  - Visibility (Pass 1): preserves all CRITICAL, HIGH, MEDIUM findings in the
    uploaded JSON/SARIF report (including unfixed HIGH/MEDIUM).
  - Enforcement (Pass 2, fail-closed):
      1. Blocks any FIXABLE CRITICAL or HIGH vulnerability unless covered by an
         active, unexpired CICD-008 exception matching (finding_id, component).
      2. Blocks any UNFIXED CRITICAL vulnerability unless covered by an active,
         unexpired CICD-008 exception matching (finding_id, component).
      3. Allows unfixed HIGH and MEDIUM vulnerabilities to remain non-blocking
         visibility findings.
      4. Fails closed if the Trivy JSON report is missing, malformed, or if
         docs/security/exceptions/ fails CICD-008 validation.

Usage:
  python3 scripts/ci/evaluate-trivy-sca.py --report <trivy.json> [--exceptions-dir docs/security/exceptions] [--today YYYY-MM-DD]
  python3 scripts/ci/evaluate-trivy-sca.py --run-self-tests
"""

import argparse
import datetime
import json
import sys
from pathlib import Path
from typing import Dict, List, Tuple

# Reuse CICD-008 validator directly so exception schema/SLA rules stay single-sourced
SCRIPT_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))
import importlib.util

_spec = importlib.util.spec_from_file_location(
    "validate_security_exceptions", SCRIPT_DIR / "validate-security-exceptions.py"
)
_exc_mod = importlib.util.module_from_spec(_spec)
assert _spec and _spec.loader
_spec.loader.exec_module(_exc_mod)


def is_excepted(vuln_id: str, pkg_name: str, active_exceptions: List[Dict[str, str]]) -> bool:
    for exc in active_exceptions:
        if exc["finding_id"].strip().lower() == vuln_id.strip().lower():
            comp = exc["component"].strip().lower()
            if comp in pkg_name.strip().lower() or pkg_name.strip().lower() in comp:
                return True
    return False


def evaluate_trivy_report(
    report: object, active_exceptions: List[Dict[str, str]]
) -> Tuple[List[str], Dict[str, int]]:
    if not isinstance(report, dict) or "Results" not in report:
        raise ValueError("Malformed Trivy JSON report: missing top-level 'Results' key")

    results = report.get("Results")
    if results is None:
        results = []
    if not isinstance(results, list):
        raise ValueError("Malformed Trivy JSON report: 'Results' must be a list")

    blocking: List[str] = []
    counts = {
        "fixable_critical": 0,
        "fixable_high": 0,
        "unfixed_critical": 0,
        "unfixed_high": 0,
        "medium": 0,
        "excepted": 0,
    }

    for target in results:
        if not isinstance(target, dict):
            raise ValueError("Malformed Trivy target entry")
        target_name = target.get("Target", "unknown")
        vulns = target.get("Vulnerabilities") or []
        for vuln in vulns:
            if not isinstance(vuln, dict):
                raise ValueError("Malformed Trivy vulnerability entry")
            vuln_id = str(vuln.get("VulnerabilityID", "")).strip()
            pkg_name = str(vuln.get("PkgName", "")).strip()
            installed = str(vuln.get("InstalledVersion", "")).strip()
            fixed = str(vuln.get("FixedVersion", "") or "").strip()
            severity = str(vuln.get("Severity", "")).upper()
            has_fix = bool(fixed)

            if severity == "MEDIUM":
                counts["medium"] += 1
                continue

            if severity == "HIGH":
                if has_fix:
                    counts["fixable_high"] += 1
                    if is_excepted(vuln_id, pkg_name, active_exceptions):
                        counts["excepted"] += 1
                    else:
                        blocking.append(
                            f"FIXABLE HIGH: {vuln_id} in {pkg_name}@{installed} ({target_name}) -> fix: {fixed}"
                        )
                else:
                    counts["unfixed_high"] += 1
                continue

            if severity == "CRITICAL":
                if has_fix:
                    counts["fixable_critical"] += 1
                    if is_excepted(vuln_id, pkg_name, active_exceptions):
                        counts["excepted"] += 1
                    else:
                        blocking.append(
                            f"FIXABLE CRITICAL: {vuln_id} in {pkg_name}@{installed} ({target_name}) -> fix: {fixed}"
                        )
                else:
                    counts["unfixed_critical"] += 1
                    if is_excepted(vuln_id, pkg_name, active_exceptions):
                        counts["excepted"] += 1
                    else:
                        blocking.append(
                            f"UNFIXED CRITICAL (no active CICD-008 exception): {vuln_id} in {pkg_name}@{installed} ({target_name})"
                        )

    return blocking, counts


def run_self_tests() -> None:
    print("[evaluate-trivy-sca] Running fail-closed SCA policy self-tests (CICD-007 §8)...")

    # 1. Clean + unfixed HIGH + MEDIUM -> PASS (visibility only)
    report_visibility_only = {
        "Results": [
            {
                "Target": "frontend/package-lock.json",
                "Vulnerabilities": [
                    {"VulnerabilityID": "CVE-2026-0001", "PkgName": "demo-lib", "InstalledVersion": "1.0.0", "Severity": "HIGH"},
                    {"VulnerabilityID": "CVE-2026-0002", "PkgName": "demo-lib", "InstalledVersion": "1.0.0", "FixedVersion": "1.0.1", "Severity": "MEDIUM"},
                ],
            }
        ]
    }
    blocking, _ = evaluate_trivy_report(report_visibility_only, [])
    assert not blocking, f"Expected 0 blocking findings, got {blocking}"
    print("[evaluate-trivy-sca] PASS: Unfixed HIGH and MEDIUM preserved as non-blocking visibility")

    # 2. Fixable HIGH CVE -> BLOCK
    report_fixable_high = {
        "Results": [
            {
                "Target": "backend/pom.xml",
                "Vulnerabilities": [
                    {"VulnerabilityID": "CVE-2026-1111", "PkgName": "org.example:vuln", "InstalledVersion": "2.0.0", "FixedVersion": "2.0.1", "Severity": "HIGH"}
                ],
            }
        ]
    }
    blocking, _ = evaluate_trivy_report(report_fixable_high, [])
    assert len(blocking) == 1 and "FIXABLE HIGH" in blocking[0]
    print(f"[evaluate-trivy-sca] PASS (blocked fixable HIGH): {blocking[0]}")

    # 3. Unapproved unfixed CRITICAL CVE -> BLOCK
    report_unfixed_crit = {
        "Results": [
            {
                "Target": "backend/pom.xml",
                "Vulnerabilities": [
                    {"VulnerabilityID": "CVE-2026-2222", "PkgName": "org.example:crit", "InstalledVersion": "3.0.0", "Severity": "CRITICAL"}
                ],
            }
        ]
    }
    blocking, _ = evaluate_trivy_report(report_unfixed_crit, [])
    assert len(blocking) == 1 and "UNFIXED CRITICAL" in blocking[0]
    print(f"[evaluate-trivy-sca] PASS (blocked unapproved unfixed CRITICAL): {blocking[0]}")

    # 4. Approved active CICD-008 exception for unfixed CRITICAL -> PASS
    active_exc = [
        {
            "id": "EX-2026-001",
            "finding_id": "CVE-2026-2222",
            "component": "org.example:crit",
            "severity": "CRITICAL",
        }
    ]
    blocking, counts = evaluate_trivy_report(report_unfixed_crit, active_exc)
    assert not blocking and counts["excepted"] == 1
    print("[evaluate-trivy-sca] PASS: Active CICD-008 exception cleanly exempted unfixed CRITICAL")

    print("[evaluate-trivy-sca] All SCA policy self-tests passed.")


def main() -> int:
    parser = argparse.ArgumentParser(description="Evaluate Trivy fs JSON report against CICD-007/CICD-008 policy.")
    parser.add_argument("--report", help="Path to Trivy fs JSON report")
    parser.add_argument("--exceptions-dir", default="docs/security/exceptions", help="Path to CICD-008 exceptions directory")
    parser.add_argument("--today", default=None, help="Override UTC date (YYYY-MM-DD)")
    parser.add_argument("--run-self-tests", action="store_true", help="Run built-in negative/positive self-tests")
    args = parser.parse_args()

    try:
        if args.run_self_tests:
            run_self_tests()
            if not args.report:
                return 0

        if not args.report:
            raise ValueError("--report is required when not running --run-self-tests alone")

        repo_root = Path(__file__).resolve().parents[2]
        exceptions_dir = Path(args.exceptions_dir)
        if not exceptions_dir.is_absolute():
            exceptions_dir = repo_root / exceptions_dir
        today = datetime.date.fromisoformat(args.today) if args.today else datetime.datetime.now(datetime.timezone.utc).date()

        active_exceptions = _exc_mod.load_and_validate_directory(
            exceptions_dir, today, require_codeowners=True, repo_root=repo_root
        )

        report_path = Path(args.report)
        if not report_path.is_file():
            raise ValueError(f"Trivy report file not found: {report_path}")
        report = json.loads(report_path.read_text(encoding="utf-8"))

        blocking, counts = evaluate_trivy_report(report, active_exceptions)
        print(f"[evaluate-trivy-sca] Summary: {json.dumps(counts)}")
        if blocking:
            print("[evaluate-trivy-sca] FAIL: Blocking SCA vulnerabilities detected:", file=sys.stderr)
            for item in blocking:
                print(f"  - {item}", file=sys.stderr)
            return 1

        print("[evaluate-trivy-sca] PASS: Zero unapproved fixable CRITICAL/HIGH or unfixed CRITICAL CVEs.")
        return 0
    except Exception as exc:
        print(f"[evaluate-trivy-sca] FAIL: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())

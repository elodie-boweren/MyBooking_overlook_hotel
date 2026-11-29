#!/usr/bin/env python3
"""
MyBooking — Security Exception Registry Validator (CICD-008)
=============================================================
Validates all machine-readable exception records under docs/security/exceptions/
against the 8-field schema, expiry date, SLA window caps, and CODEOWNERS presence.
Fails closed (non-zero exit) on any missing, malformed, expired, SLA-violating,
duplicate, or unauthorized exception.

Usage:
  python3 scripts/ci/validate-security-exceptions.py [--dir <path>] [--today YYYY-MM-DD] [--run-self-tests]
"""

import argparse
import datetime
import json
import os
import re
import sys
import tempfile
from pathlib import Path
from typing import Dict, List, Optional, Tuple

REQUIRED_FIELDS = (
    "id",
    "finding_id",
    "component",
    "severity",
    "justification",
    "approver",
    "created_date",
    "expiry_date",
)

MAX_SLA_DAYS = {
    "CRITICAL": 30,
    "HIGH": 30,
    "MEDIUM": 90,
}

ID_PATTERN = re.compile(r"^EX-[0-9]{4}-[0-9]{3,}$")
APPROVER_PATTERN = re.compile(r"^@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,37}[a-zA-Z0-9])?$")
DATE_PATTERN = re.compile(r"^[0-9]{4}-[0-9]{2}-[0-9]{2}$")


def parse_iso_date(value: str, field_name: str) -> datetime.date:
    if not isinstance(value, str) or not DATE_PATTERN.match(value):
        raise ValueError(f"Field '{field_name}' must be YYYY-MM-DD, got: {value!r}")
    return datetime.date.fromisoformat(value)


def validate_exception_record(record: object, source_name: str, today: datetime.date) -> Dict[str, str]:
    if not isinstance(record, dict):
        raise ValueError(f"{source_name}: exception record must be a JSON object")

    missing = [f for f in REQUIRED_FIELDS if f not in record]
    if missing:
        raise ValueError(f"{source_name}: missing mandatory field(s): {', '.join(missing)}")

    extra = [k for k in record.keys() if k not in REQUIRED_FIELDS]
    if extra:
        raise ValueError(f"{source_name}: unexpected extra field(s): {', '.join(extra)}")

    exc_id = record["id"]
    if not isinstance(exc_id, str) or not ID_PATTERN.match(exc_id):
        raise ValueError(f"{source_name}: invalid 'id' ({exc_id!r}); expected EX-YYYY-NNN")

    finding_id = record["finding_id"]
    if not isinstance(finding_id, str) or not (3 <= len(finding_id.strip()) <= 128):
        raise ValueError(f"{source_name}: 'finding_id' must be a non-blank string (3..128 chars)")

    component = record["component"]
    if not isinstance(component, str) or not (2 <= len(component.strip()) <= 255):
        raise ValueError(f"{source_name}: 'component' must be a non-blank string (2..255 chars)")

    severity = record["severity"]
    if severity not in MAX_SLA_DAYS:
        raise ValueError(f"{source_name}: 'severity' must be one of {list(MAX_SLA_DAYS.keys())}, got {severity!r}")

    justification = record["justification"]
    if not isinstance(justification, str) or len(justification.strip()) < 20:
        raise ValueError(f"{source_name}: 'justification' must be at least 20 characters explaining compensating controls")

    approver = record["approver"]
    if not isinstance(approver, str) or not APPROVER_PATTERN.match(approver):
        raise ValueError(f"{source_name}: 'approver' must be a valid @github-handle, got {approver!r}")

    created = parse_iso_date(record["created_date"], "created_date")
    expiry = parse_iso_date(record["expiry_date"], "expiry_date")

    if expiry < created:
        raise ValueError(f"{source_name}: 'expiry_date' ({expiry}) cannot precede 'created_date' ({created})")

    if expiry < today:
        raise ValueError(f"{source_name}: exception '{exc_id}' EXPIRED on {expiry} (today is {today})")

    sla_days = (expiry - created).days
    max_allowed = MAX_SLA_DAYS[severity]
    if sla_days > max_allowed:
        raise ValueError(
            f"{source_name}: exception '{exc_id}' duration ({sla_days}d) exceeds max {severity} SLA ({max_allowed}d)"
        )

    return record


def verify_codeowners(repo_root: Path) -> None:
    codeowners = repo_root / ".github" / "CODEOWNERS"
    if not codeowners.is_file():
        raise ValueError("Missing .github/CODEOWNERS protecting /docs/security/exceptions/ (CICD-008)")
    text = codeowners.read_text(encoding="utf-8")
    if "/docs/security/exceptions/" not in text:
        raise ValueError(".github/CODEOWNERS must explicitly protect /docs/security/exceptions/")


def load_and_validate_directory(
    exceptions_dir: Path, today: datetime.date, require_codeowners: bool = True, repo_root: Optional[Path] = None
) -> List[Dict[str, str]]:
    if require_codeowners and repo_root is not None:
        verify_codeowners(repo_root)

    if not exceptions_dir.is_dir():
        raise ValueError(f"Exceptions directory does not exist: {exceptions_dir}")

    schema_file = exceptions_dir / "schema.json"
    if not schema_file.is_file():
        raise ValueError(f"Missing schema.json in {exceptions_dir}")
    # Ensure schema.json itself is valid JSON
    json.loads(schema_file.read_text(encoding="utf-8"))

    validated: List[Dict[str, str]] = []
    seen_ids = set()

    for path in sorted(exceptions_dir.glob("*.json")):
        if path.name == "schema.json":
            continue
        try:
            raw = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            raise ValueError(f"{path.name}: malformed JSON ({exc})") from exc

        record = validate_exception_record(raw, path.name, today)
        if record["id"] in seen_ids:
            raise ValueError(f"{path.name}: duplicate exception id '{record['id']}'")
        seen_ids.add(record["id"])
        validated.append(record)

    return validated


def run_self_tests(repo_root: Path) -> None:
    print("[validate-security-exceptions] Running 5 fail-closed negative self-tests (CICD-008 §8)...")
    today = datetime.date(2026, 11, 29)
    valid_base = {
        "id": "EX-2026-001",
        "finding_id": "CVE-2026-99999",
        "component": "org.example:demo:1.0.0",
        "severity": "HIGH",
        "justification": "Unfixed upstream issue mitigated by strict WAF and BFF allowlist.",
        "approver": "@sergey-chukhno",
        "created_date": "2026-11-20",
        "expiry_date": "2026-12-15",
    }

    # Positive check
    validate_exception_record(valid_base, "valid.json", today)

    negative_cases: List[Tuple[str, dict]] = []

    # 1. Missing required field
    c1 = dict(valid_base)
    del c1["justification"]
    negative_cases.append(("missing required field", c1))

    # 2. Expired expiry_date
    c2 = dict(valid_base, created_date="2026-10-01", expiry_date="2026-10-20")
    negative_cases.append(("expired expiry_date", c2))

    # 3. SLA window violation (HIGH > 30 days)
    c3 = dict(valid_base, created_date="2026-11-20", expiry_date="2027-01-25")
    negative_cases.append(("SLA window violation (>30d for HIGH)", c3))

    # 4. Invalid severity / malformed handle
    c4 = dict(valid_base, approver="not-a-github-handle")
    negative_cases.append(("invalid approver format", c4))

    for label, payload in negative_cases:
        try:
            validate_exception_record(payload, f"neg-{label}.json", today)
        except ValueError as err:
            print(f"[validate-security-exceptions] PASS (rejected {label}): {err}")
        else:
            raise AssertionError(f"Self-test failed: {label} was NOT rejected")

    # 5. Missing CODEOWNERS protection must fail closed
    with tempfile.TemporaryDirectory() as tmp:
        tmp_root = Path(tmp)
        tmp_exc = tmp_root / "docs" / "security" / "exceptions"
        tmp_exc.mkdir(parents=True)
        (tmp_exc / "schema.json").write_text("{}", encoding="utf-8")
        try:
            load_and_validate_directory(tmp_exc, today, require_codeowners=True, repo_root=tmp_root)
        except ValueError as err:
            print(f"[validate-security-exceptions] PASS (rejected missing CODEOWNERS): {err}")
        else:
            raise AssertionError("Self-test failed: missing CODEOWNERS was NOT rejected")

    print("[validate-security-exceptions] All 5 negative self-tests passed.")


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate MyBooking security exception registry (CICD-008).")
    parser.add_argument("--dir", default="docs/security/exceptions", help="Path to exceptions directory")
    parser.add_argument("--today", default=None, help="Override current UTC date (YYYY-MM-DD)")
    parser.add_argument("--run-self-tests", action="store_true", help="Run built-in negative self-tests")
    args = parser.parse_args()

    repo_root = Path(__file__).resolve().parents[2]
    exceptions_dir = Path(args.dir)
    if not exceptions_dir.is_absolute():
        exceptions_dir = repo_root / exceptions_dir

    today = datetime.date.fromisoformat(args.today) if args.today else datetime.datetime.now(datetime.timezone.utc).date()

    try:
        records = load_and_validate_directory(exceptions_dir, today, require_codeowners=True, repo_root=repo_root)
        print(f"[validate-security-exceptions] PASS: Validated {len(records)} active exception(s) in {exceptions_dir} + CODEOWNERS.")
        if args.run_self_tests:
            run_self_tests(repo_root)
        return 0
    except Exception as exc:
        print(f"[validate-security-exceptions] FAIL: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())

# MyBooking — Authoritative Security Exception Registry (`CICD-008`)

This directory (`docs/security/exceptions/`) is the **sole authoritative, machine-readable registry** for temporary SCA (Trivy) and SAST (CodeQL) security exceptions (`cicd-architecture.md §12`).

## Governance Rules

1. **No Permanent Ignores or Informal Approvals:**
   - GitHub Issues may track remediation work only and **never** independently authorize a CI exception.
   - Inline `.trivyignore` or permanent scanner suppression files are prohibited.
2. **8 Mandatory Fields (`schema.json`):**
   Every exception file (`EX-YYYY-NNN.json`) MUST contain:
   - `id`: Stable unique ID (`EX-YYYY-NNN`)
   - `finding_id`: Exact CVE/GHSA ID or CodeQL rule ID
   - `component`: Affected dependency coordinate or source path
   - `severity`: `CRITICAL`, `HIGH`, or `MEDIUM`
   - `justification`: Concrete technical rationale and compensating controls (`>= 20` chars)
   - `approver`: GitHub handle (`@handle`) of reviewer
   - `created_date`: `YYYY-MM-DD`
   - `expiry_date`: `YYYY-MM-DD` (strictly capped at **`<= 30` days** for `CRITICAL` or `HIGH`, and **`<= 90` days** for `MEDIUM`)
3. **Protected-PR Authorization (`.github/CODEOWNERS`):**
   - A self-declared `"approver"` string inside a JSON file is **never** trusted as authorization.
   - Any modification to `docs/security/exceptions/**` requires explicit protected-PR review from the repository owner / security reviewer defined in `.github/CODEOWNERS`.
4. **Fail-Closed CI Enforcement:**
   - `scripts/ci/validate-security-exceptions.py` runs on every PR touching `docs/security/exceptions/**` or security workflows and fails closed on missing fields, expired dates, SLA window violations, duplicate IDs, or malformed JSON.

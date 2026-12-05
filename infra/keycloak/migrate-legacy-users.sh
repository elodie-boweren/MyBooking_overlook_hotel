#!/usr/bin/env bash
# ==============================================================================
# MyBooking — Controlled Legacy Account Migration Script (IDP-T07 / T-01)
# ==============================================================================
# Strictly separated from runtime JIT authentication (Case 3 email collisions
# NEVER auto-link at runtime). This admin script idempotently links existing
# unmigrated PostgreSQL app_user rows (WHERE external_subject IS NULL) to their
# corresponding Keycloak mybooking realm users:
#   - Queries Keycloak Admin API for matching user by email (or creates one
#     with requiredActions: ["VERIFY_EMAIL", "UPDATE_PASSWORD"] if absent).
#   - Writes (external_issuer, external_subject) atomically under V10
#     chk_app_user_external_identity_pair, sets auth_migrated_at = clock_timestamp(),
#     and clears legacy app_user.password = NULL.
# ==============================================================================
set -euo pipefail

KC_URL="${KC_URL:-http://127.0.0.1:8180}"
KC_REALM="${KC_REALM:-mybooking}"
KC_ADMIN_USER="${KC_BOOTSTRAP_ADMIN_USERNAME:-admin}"
KC_ADMIN_PASS="${KC_BOOTSTRAP_ADMIN_PASSWORD:-dev_only_kc_admin_password_change_me}"
ISSUER_URI="${APP_SECURITY_ISSUER_URI:-${KC_URL}/realms/${KC_REALM}}"
PG_CONTAINER="${PG_CONTAINER:-mybooking-app-db}"
DB_USER="${DB_USER:-mybooking}"
DB_NAME="${DB_NAME:-mybooking}"

echo "[migrate-legacy-users] Authenticating to Keycloak Admin API at ${KC_URL}..."
ADMIN_TOKEN="$(curl -sf -X POST "${KC_URL}/realms/master/protocol/openid-connect/token" \
  -d "client_id=admin-cli" \
  -d "grant_type=password" \
  -d "username=${KC_ADMIN_USER}" \
  -d "password=${KC_ADMIN_PASS}" | jq -r '.access_token')"

if [[ -z "${ADMIN_TOKEN}" || "${ADMIN_TOKEN}" == "null" ]]; then
  echo "[migrate-legacy-users] ERROR: Failed to obtain Keycloak admin token" >&2
  exit 1
fi

echo "[migrate-legacy-users] Querying unlinked app_user rows (external_subject IS NULL)..."
UNLINKED_ROWS="$(docker exec -i "${PG_CONTAINER}" psql -U "${DB_USER}" -d "${DB_NAME}" -At -F '|' \
  -c "SELECT id, email, first_name, last_name, role FROM app_user WHERE external_subject IS NULL ORDER BY id;")"

if [[ -z "${UNLINKED_ROWS}" ]]; then
  echo "[migrate-legacy-users] Zero unlinked legacy app_user rows remaining. Nothing to do."
  exit 0
fi

while IFS='|' read -r user_id email first_name last_name role; do
  [[ -z "${user_id}" ]] && continue
  echo "[migrate-legacy-users] Processing legacy user id=${user_id} email=${email} role=${role}..."

  # Look up existing Keycloak user by exact email
  kc_sub="$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    "${KC_URL}/admin/realms/${KC_REALM}/users?email=${email}&exact=true" | jq -r '.[0].id // empty')"

  if [[ -z "${kc_sub}" ]]; then
    echo "[migrate-legacy-users] Creating Keycloak user for ${email} with requiredActions=[VERIFY_EMAIL, UPDATE_PASSWORD]..."
    payload="$(jq -n \
      --arg email "${email}" \
      --arg fn "${first_name}" \
      --arg ln "${last_name}" \
      '{
        username: $email,
        email: $email,
        firstName: $fn,
        lastName: $ln,
        enabled: true,
        emailVerified: false,
        requiredActions: ["VERIFY_EMAIL", "UPDATE_PASSWORD"]
      }')"
    curl -sf -X POST -H "Authorization: Bearer ${ADMIN_TOKEN}" -H "Content-Type: application/json" \
      -d "${payload}" "${KC_URL}/admin/realms/${KC_REALM}/users" >/dev/null

    kc_sub="$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" \
      "${KC_URL}/admin/realms/${KC_REALM}/users?email=${email}&exact=true" | jq -r '.[0].id // empty')"
  fi

  if [[ -z "${kc_sub}" ]]; then
    echo "[migrate-legacy-users] ERROR: Could not resolve Keycloak sub for ${email}" >&2
    exit 1
  fi

  # Atomically bind (external_issuer, external_subject), record auth_migrated_at, and clear legacy password
  docker exec -i "${PG_CONTAINER}" psql -U "${DB_USER}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 \
    -c "UPDATE app_user SET external_issuer = '${ISSUER_URI}', external_subject = '${kc_sub}', auth_migrated_at = clock_timestamp(), password = NULL, updated_at = NOW() WHERE id = ${user_id} AND external_subject IS NULL;"

  echo "[migrate-legacy-users] Linked app_user id=${user_id} (${email}) -> (${ISSUER_URI}, ${kc_sub}), password cleared."
done <<< "${UNLINKED_ROWS}"

echo "[migrate-legacy-users] Controlled legacy account migration completed cleanly."

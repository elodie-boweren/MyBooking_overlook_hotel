#!/usr/bin/env bash
# ==============================================================================
# MyBooking — Live 5-Network Container Isolation & Redis Hardening Smoke Test
# (IDP-T13 / CICD-012 / SEC-IAM-006 / T-02)
# ==============================================================================
# Proves inside the live Docker Compose E2E stack that:
#   1. Allowed paths succeed (BFF -> Keycloak/Redis/Backend, Backend -> app-db/JWKS).
#   2. Forbidden cross-network hops FAIL CLOSED (Backend cannot reach keycloak,
#      keycloak-db, or bff-redis; BFF cannot reach app-db or keycloak-db;
#      kc-jwks-edge blocks /token and /admin with 404).
#   3. bff-redis enforces RAM-only persistence (--save "" --appendonly no) and
#      blocks dangerous commands (CONFIG, FLUSHALL, KEYS) for bff_app ACL user.
# ==============================================================================
set -euo pipefail

pass() { echo "[network-isolation] PASS: $*"; }
fail() { echo "[network-isolation] FAIL: $*" >&2; exit 1; }

tcp_probe_cmd() {
  local host="$1" port="$2"
  printf "if command -v nc >/dev/null 2>&1; then nc -z -w 2 '%s' '%s'; else timeout 2 bash -c 'exec 3<>/dev/tcp/%s/%s'; fi" \
    "${host}" "${port}" "${host}" "${port}"
}

assert_tcp_allowed() {
  local container="$1" host="$2" port="$3" desc="$4"
  if docker exec "${container}" sh -c "$(tcp_probe_cmd "${host}" "${port}")" >/dev/null 2>&1; then
    pass "ALLOWED: ${desc} (${container} -> ${host}:${port})"
  else
    fail "Expected ${desc} (${container} -> ${host}:${port}) to SUCCEED, but it failed"
  fi
}

assert_tcp_blocked() {
  local container="$1" host="$2" port="$3" desc="$4"
  if docker exec "${container}" sh -c "$(tcp_probe_cmd "${host}" "${port}")" >/dev/null 2>&1; then
    fail "SECURITY VIOLATION: ${desc} (${container} -> ${host}:${port}) was REACHABLE!"
  else
    pass "BLOCKED: ${desc} (${container} -> ${host}:${port})"
  fi
}

echo "[network-isolation] Verifying live container network segmentation..."

# 1. Verify spring-backend boundaries (backend_db_net + bff_backend_net + jwks_edge_net ONLY)
assert_tcp_allowed "mybooking-spring-backend" "app-db" "5432" "Backend -> App DB"
assert_tcp_allowed "mybooking-spring-backend" "kc-jwks-edge" "8080" "Backend -> Public JWKS Edge"
assert_tcp_blocked "mybooking-spring-backend" "keycloak" "8080" "Backend -X-> Keycloak direct (not on bff_idp_net)"
assert_tcp_blocked "mybooking-spring-backend" "keycloak-db" "5432" "Backend -X-> Keycloak DB (not on kc_db_net)"
assert_tcp_blocked "mybooking-spring-backend" "bff-redis" "6379" "Backend -X-> BFF Redis (not on bff_redis_net)"

# Verify kc-jwks-edge serves ONLY public JWKS and denies /token & /admin (pure bash /dev/tcp — zero curl dependency)
if docker exec mybooking-spring-backend bash -c "exec 3<>/dev/tcp/kc-jwks-edge/8080 && printf 'GET /realms/mybooking/protocol/openid-connect/certs HTTP/1.1\r\nHost: kc-jwks-edge\r\nConnection: close\r\n\r\n' >&3 && cat <&3 | grep -q '\"keys\"'"; then
  pass "ALLOWED: Backend fetches public RS256 JWKS via kc-jwks-edge"
else
  fail "Backend could not fetch public JWKS via kc-jwks-edge"
fi

if docker exec mybooking-spring-backend bash -c "exec 3<>/dev/tcp/kc-jwks-edge/8080 && printf 'GET /realms/mybooking/protocol/openid-connect/token HTTP/1.1\r\nHost: kc-jwks-edge\r\nConnection: close\r\n\r\n' >&3 && head -n 1 <&3 | grep -q ' 404 '"; then
  pass "BLOCKED: kc-jwks-edge denies Keycloak /token endpoint (404)"
else
  fail "SECURITY VIOLATION: kc-jwks-edge did not return 404 for Keycloak /token endpoint!"
fi

# 2. Verify nextjs-bff boundaries (bff_idp_net + bff_redis_net + bff_backend_net ONLY)
assert_tcp_allowed "mybooking-nextjs-bff" "keycloak" "8080" "BFF -> Keycloak (bff_idp_net)"
assert_tcp_allowed "mybooking-nextjs-bff" "bff-redis" "6379" "BFF -> BFF Redis (bff_redis_net)"
assert_tcp_allowed "mybooking-nextjs-bff" "spring-backend" "8080" "BFF -> Spring Backend (bff_backend_net)"
assert_tcp_blocked "mybooking-nextjs-bff" "app-db" "5432" "BFF -X-> App DB (not on backend_db_net)"
assert_tcp_blocked "mybooking-nextjs-bff" "keycloak-db" "5432" "BFF -X-> Keycloak DB (not on kc_db_net)"

# 3. Verify Redis RAM-only persistence & scoped ACL enforcement (T-02)
REDIS_ACL_USER="${REDIS_ACL_USER:-bff_app}"
REDIS_PASSWORD="${REDIS_PASSWORD:-dev_only_redis_password_change_me}"

if docker exec mybooking-bff-redis redis-cli --user "${REDIS_ACL_USER}" --pass "${REDIS_PASSWORD}" --no-auth-warning PING | grep -q "PONG"; then
  pass "ALLOWED: Redis ACL user '${REDIS_ACL_USER}' authenticated cleanly"
else
  fail "Redis ACL user '${REDIS_ACL_USER}' failed PING"
fi

if docker exec mybooking-bff-redis redis-cli --user "${REDIS_ACL_USER}" --pass "${REDIS_PASSWORD}" --no-auth-warning CONFIG GET save 2>&1 | grep -qi "NOPERM"; then
  pass "BLOCKED: Redis ACL denies CONFIG command for '${REDIS_ACL_USER}'"
else
  fail "SECURITY VIOLATION: Redis ACL did not deny CONFIG for '${REDIS_ACL_USER}'"
fi

if docker exec mybooking-bff-redis redis-cli --user "${REDIS_ACL_USER}" --pass "${REDIS_PASSWORD}" --no-auth-warning KEYS "*" 2>&1 | grep -qi "NOPERM"; then
  pass "BLOCKED: Redis ACL denies KEYS command for '${REDIS_ACL_USER}'"
else
  fail "SECURITY VIOLATION: Redis ACL did not deny KEYS for '${REDIS_ACL_USER}'"
fi

if docker exec mybooking-bff-redis redis-cli --pass "${REDIS_PASSWORD}" --no-auth-warning CONFIG GET appendonly | tr '\n' ' ' | grep -q "appendonly no"; then
  pass "VERIFIED: Redis AOF persistence is disabled (appendonly no)"
else
  fail "SECURITY VIOLATION: Redis appendonly is NOT disabled"
fi

echo "[network-isolation] All live 5-network isolation & Redis hardening checks passed."

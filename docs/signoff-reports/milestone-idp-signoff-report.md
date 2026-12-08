# MyBooking — Milestone IdP & CI/CD Foundation Final Sign-Off Report

- **Document ID:** `SIGNOFF-IDP-001`
- **Card Reference:** `IDP-T14` (Gate 5 — Final Milestone IdP Closure & Phase 4 Go/No-Go Gate)
- **Date:** `2026-12-05`
- **Repository / Remote:** `personal` (`https://github.com/sergey-chukhno/MyBooking_overlook_hotel.git`)
- **Baseline Commit on `main`:** `603254f` (PR #15 `CICD-012` merged)
- **Status:** **READY FOR FORMAL SIGN-OFF (ALL GATES 0–4 GREEN; GATE 5 DRILLS EXECUTED & PASSED)**

---

## Table of Contents

1. [Executive Summary, Gate 0–5 Scorecard & Delivery Lineage](#1-executive-summary-gate-05-scorecard--delivery-lineage)
2. [Infrastructure & 5-Network Docker Segmentation Architecture](#2-infrastructure--5-network-docker-segmentation-architecture)
3. [Keycloak 26.4.0 Identity Provider, PKCE (S256), Back-Channel Logout & Future Federation](#3-keycloak-2640-identity-provider-pkce-s256-back-channel-logout--future-federation)
4. [Asymmetric RS256 JWKS Verification, Algorithm Security & Token Separation](#4-asymmetric-rs256-jwks-verification-algorithm-security--token-separation)
5. [Zero-Trust Identity Resolution (Case 1/2/3), Dual-Key UUIDv7 (V9–V12) & Authorization PEP](#5-zero-trust-identity-resolution-case-123-dual-key-uuidv7-v9v12--authorization-pep)
6. [Next.js OIDC BFF Core (IDP-T10): Redis RAM-Only Store, AES-256-GCM Envelope Encryption & Test Breakdown](#6-nextjs-oidc-bff-core-idp-t10-redis-ram-only-store-aes-256-gcm-envelope-encryption--test-breakdown)
7. [Next.js BFF API Proxy (IDP-T11): 7-Step Pipeline, 21-Prefix Allowlist, 10s Refresh Mutex & Test Breakdown](#7-nextjs-bff-api-proxy-idp-t11-7-step-pipeline-21-prefix-allowlist-10s-refresh-mutex--test-breakdown)
8. [Frontend Unified AuthProvider Cutover (IDP-T12), Legacy/Mock Eradication & Static Security Audit](#8-frontend-unified-authprovider-cutover-idp-t12-legacymock-eradication--static-security-audit)
9. [CI/CD Foundation (CICD-001–CICD-012), SAST/CodeQL Architecture & Two-Pass Container Scanning](#9-cicd-foundation-cicd-001cicd-012-sastcodeql-architecture--two-pass-container-scanning)
10. [Threat-Model Traceability (T-01–T-13), Full IDP-T13 Test Breakdown & Artifact Hygiene Proof](#10-threat-model-traceability-t-01t-13-full-idp-t13-test-breakdown--artifact-hygiene-proof)
11. [Live Executed Operational Drills (IDP-T14) & Runbook Verification](#11-live-executed-operational-drills-idp-t14--runbook-verification)
12. [Phase 4 Readiness Gate Checklist, V13+ Handover & Formal Sign-Off](#12-phase-4-readiness-gate-checklist-v13-handover--formal-sign-off)

---

## 1. Executive Summary, Gate 0–5 Scorecard & Delivery Lineage

### 1.1 Executive Verdict

**Milestone IdP** (*Keycloak Identity Provider Adoption, Next.js OIDC Backend-for-Frontend, Asymmetric RS256 JWKS Resource Server, Dual-Key Public UUIDv7 Contract Migration, and Full-Stack Security Validation*) and **CI/CD Foundation Stages A–C** (`CICD-001` through `CICD-012`) are **100% implemented, verified end-to-end across automated CI and live operational drills, and ready for Gate 5 Go/No-Go approval**.

Before Milestone IdP, MyBooking suffered from six structural security and architectural risks:
1. **Symmetric HS256 JWT minting inside the domain monolith (`JwtService`)** coupled credential lifecycle, password hashing (`BCrypt`), and token issuance directly to the Spring Boot application database.
2. **Browser `localStorage` JWT storage** exposed bearer tokens to any XSS payload or third-party script.
3. **Hardcoded mock authentication backdoors (`employee@company.com` / `employee123`), `/api/mock`, and unauthenticated `/debug-*` & `/test-*` pages** remained in the frontend codebase alongside three conflicting React auth contexts.
4. **Sequential `BIGINT` database primary keys exposed in REST URLs and JSON payloads** enabled trivial resource enumeration and leaked internal storage keys across 18 controllers (including raw JPA entity serialization in `AuthController` and `RoomController`).
5. **Wildcard CORS (`*`) and direct browser-to-backend `:8080` API calls** widened the browser attack surface.
6. **Zero automated CI/CD security gates** existed to catch secret leaks, vulnerable dependencies, SAST issues, infrastructure drift, or broken migrations before reaching `main`.

Every one of those six risks has been permanently eliminated and replaced by a defense-in-depth, zero-trust identity architecture validated by **1,388+ automated security, unit, integration, container-isolation, and browser E2E checks** plus **3 live operational drills**.

### 1.2 Quantified Verification Scorecard

| Verification Layer | Tool / Runner | Scope Verified | Result |
| :--- | :--- | :--- | :--- |
| **Backend Unit & Security Suite** | `./mvnw -B -pl backend test` | 73 test classes: `RS256` JWKS rotation, `JwtAuthenticationConverter`, `HotelSecurityEvaluator`, `AllControllersUuidV7ContractAuditTest`, `IdpThreatModelVerificationTest`, `CorsConfigTest`, concurrency & domain suites | **1,253 / 1,253 PASSED** (`0` fail, `0` err, `0` skip) |
| **Backend PostgreSQL `16.6` Migration Gate** | `./mvnw -B -pl backend failsafe:integration-test failsafe:verify` | Flyway `V1`–`V12`, Hibernate `ddl-auto: validate` across all **23 JPA entities** (`19` Tier A + `4` Tier B), Failsafe fail-closed zero-test guard | **PASSED** (`CICD-006` + `CICD-011`) |
| **Frontend BFF & Security Audit Suite** | `npm --prefix frontend run test` (Vitest 5) | 10 test files: `config`, `crypto`, `session-store`, `oidc`, `backchannel-logout`, `auth-routes`, `proxy-security`, `refresh-mutex`, `proxy-routes`, `frontend-security-cutover` | **112 / 112 PASSED** (`0` fail) |
| **Frontend Typecheck, Lint & Prod Build** | `tsc --noEmit`, `eslint`, `next build` | Standalone Next.js 16 production build: 38 static pages + 7 dynamic BFF routes; zero `"server-only"` leaks | **PASSED** (`0` errors) |
| **Static Infra & Realm Policy Linter** | `./scripts/ci/lint-infra-policy.sh --run-self-tests` | 5-network Compose matrix, pinned tags, `127.0.0.1` bindings, Redis RAM-only/ACL, Keycloak realm invariants + 5 negative self-tests | **PASSED** (`5 / 5` negative self-tests) |
| **Dockerfile Lint (`Hadolint v2.12.0`)** | `ghcr.io/hadolint/hadolint:v2.12.0` | `backend/Dockerfile` & `frontend/Dockerfile` | **PASSED** (`0` warnings/errors) |
| **Two-Pass Container Image Scan (`Trivy 0.58.2`)** | `aquasec/trivy:0.58.2` + `evaluate-trivy-sca.py` | `mybooking-bff:e2e` (full `os+lib`: `0` CRIT / `0` HIGH / `0` MED), `mybooking-backend:e2e` (`os`: `0` CRIT / `0` HIGH; full Pass 1 report archived 7d) | **PASSED** (`0` blocking CVEs) |
| **Live 5-Network Container Isolation** | `./scripts/ci/verify-network-isolation.sh` | Live TCP/HTTP reachability matrix across all 7 containers & Redis ACL enforcement (`CONFIG`/`KEYS` denied, `appendonly no`) | **16 / 16 PASSED** |
| **Full-Stack Playwright E2E Security** | `npm --prefix e2e run test:security` | Headless Chromium (`@playwright/test@1.65.2`, `0` npm audit CVEs) against 7 containers covering `T-01`–`T-12` | **4 / 4 SUITES PASSED** (`7.6s`) |
| **Playwright Artifact Hygiene & Negative Proof** | `inspect:artifacts` + `test:artifact-hygiene` | Zero JWTs/Bearer/cookies/secrets; zero `.har`/`.zip`/`.webm`/`error-context.md`; `0 / 2` synthetic markers survived controlled failure | **PASSED** (`0 / 2` leaked) |
| **Live Manual Smoke Test (Browser + DevTools)** | Chrome DevTools against live local stack | Client PKCE login + JIT (`bm_session` `HttpOnly`/`SameSite=Lax`, empty `localStorage`), RBAC boundary, OIDC logout, Case 3 staff fail-closed `403` → linked `200` | **4 / 4 PASSED** |
| **Live Operational Drills (`IDP-T14`)** | Local 5-network Compose stack | Drill A: KEK `v1` Redis `SCAN`; Drill B: Emergency session kill (`401`); Drill C: `keycloak-db` `pg_dump` → `DROP DATABASE` → `pg_restore` → identical `publicId` | **3 / 3 PASSED** (`23s`) |

### 1.3 Governance Gates 0–5 Status

| Gate | Name | Required Cards | Status | Evidence Summary |
| :--- | :--- | :--- | :--- | :--- |
| **Gate 0** | Toolchain, Lockfile & Local Hygiene Baseline | `CICD-001`, `CICD-002`, `CICD-003` | **GREEN** | Deterministic `frontend/package-lock.json` & `e2e/package-lock.json`, Maven Surefire/Failsafe split, Spring Boot `3.5.7` alignment, GitHub branch protection + Push Protection + read-only `GITHUB_TOKEN`. |
| **Gate 1** | Infrastructure, Keycloak & Schema `V1`–`V12` Parity | `IDP-T01`–`IDP-T05`, `CICD-010`, `CICD-011` | **GREEN** | 5-network Compose stack, Keycloak `26.4.0` realm-as-code, Flyway `V9`–`V12`, `UuidV7Generator` (`uuid-creator:6.0.0`), 23 entities validated against PostgreSQL `16.6-alpine`. |
| **Gate 2** | Initial CI Foundation Active | `CICD-004`, `CICD-005`, `CICD-006` | **GREEN** | Stable `ci-required-gate` status check, internal path classifier (`docs/**`-safe), Gitleaks always-on secret scan, Failsafe fail-closed zero-test check. |
| **Gate 3** | Security Enforcement Active | `CICD-007`, `CICD-008`, `CICD-009` | **GREEN** | Two-pass `trivy fs` SCA, machine-readable `docs/security/exceptions/` + `CODEOWNERS` governance, read-only PR CodeQL SAST (`evaluate-sarif.py`) + trusted `main` SARIF upload. |
| **Gate 4** | Milestone IdP Integration Complete | `IDP-T06`–`IDP-T13`, `CICD-012` | **GREEN** | `RS256` JWKS backend, 18 controllers on UUIDv7, Next.js BFF core + proxy + frontend cutover, 5-network Playwright `T-01`–`T-13`, two-pass `trivy image`, `compose-e2e-security` & `stage-c-main.yml` live on `main` (`603254f`). |
| **Gate 5** | Final Milestone IdP Go/No-Go & Phase 4 Handover | `IDP-T14` | **READY FOR SIGN-OFF** | Operational runbook (`docs/runbooks/idp-operations.md`), 3 live executed drills, this Sign-Off Report, and `V13__*` Phase 4 roadmap handover. |

### 1.4 Complete Card & PR Delivery Lineage

| Workstream / Stage | Cards Completed | Key Deliverables Merged to `personal/main` |
| :--- | :--- | :--- |
| **CI/CD Stage A (Foundation)** | `CICD-001`–`CICD-006` | Lockfiles, Surefire/Failsafe split, `.github/workflows/ci-pr.yml`, `changes` classifier, `secret-scan`, `backend-fast`, `backend-pg-migration`, `frontend-fast`, `ci-required-gate`. |
| **CI/CD Stage B (Security)** | `CICD-007`–`CICD-009` | `evaluate-trivy-sca.py`, `validate-security-exceptions.py`, `docs/security/exceptions/`, `.github/CODEOWNERS`, `evaluate-sarif.py`, `codeql-reusable.yml`, `codeql-main.yml`. |
| **CI/CD Stage C (Infra & E2E)** | `CICD-010`–`CICD-012` | `lint-infra-policy.sh`, `V9`–`V12` migration gate, `compose-e2e-security` in `ci-pr.yml`, two-pass `trivy image`, `.github/workflows/stage-c-main.yml`. |
| **IdP Workstream 1 (Infra & IdP)** | `IDP-T01`, `IDP-T02` | `docker-compose.yml` (5 networks), `infra/keycloak/realm-mybooking.json`, `realm-mybooking-dev-users.json`, `kc-init-and-start.sh`, `.env.example`. |
| **IdP Workstream 2 (Data & UUIDv7)** | `IDP-T03`, `IDP-T04`, `IDP-T05` | Flyway `V9`–`V12`, `UuidV7Generator`, `PublicIdentifiable`, `PublicIdEntityListener`, 19 Tier A + 4 Tier B JPA entities & repositories, `FlywayPostgresValidationIntegrationTest`. |
| **IdP Workstream 3 (Backend Auth)** | `IDP-T06`, `IDP-T07` | `SecurityConfig` (`RS256`-only `NimbusJwtDecoder`), `AudienceValidator`, `AuthorizedPartyAndTypeValidator`, retirement of `JwtService`, `UserPrincipal`, `JwtAuthenticationConverter` (Case 1/2/3), `IdentityProvisioningService`, `TenantContextResolver`, retirement of `/api/auth/login` & `/register`. |
| **IdP Workstream 4 (API Contract)** | `IDP-T08`, `IDP-T09` | All 18 REST controllers migrated to UUIDv7 `publicId`, narrow operation-specific DTOs (zero raw entity serialization), `HotelSecurityEvaluator` PEP, `AllControllersUuidV7ContractAuditTest`. |
| **IdP Workstream 5 (Next.js BFF & UI)** | `IDP-T10`, `IDP-T11`, `IDP-T12` | PR #11 (`ad43ccf`): BFF Core & `/api/auth/*` (61 tests); PR #12 (`6f305f2`): BFF Proxy, 21-prefix allowlist, 10s Lua refresh mutex (102 tests); PR #13 (`efeaa04`): Unified `AuthProvider`, mock/debug eradication, UUIDv7 UI cutover, `CorsConfig` hardening (112 tests). |
| **IdP Workstream 6 (E2E Security)** | `IDP-T13`, `CICD-012` | PR #14 (`c7981b4`): Multi-stage Dockerfiles, `docker-compose.e2e.yml`, `verify-network-isolation.sh`, `IdpThreatModelVerificationTest`, Playwright `e2e/` suite, `inspect-e2e-artifacts.mjs`, synthetic-marker negative proof, concurrent JIT race fix; PR #15 (`603254f`): `compose-e2e-security` & `stage-c-main.yml`. |
| **IdP Workstream 7 (Ops & Closure)** | `IDP-T14` | `docs/runbooks/idp-operations.md`, live KEK/session-kill/DR drills, this Sign-Off Report, `docs/roadmap/15-phase-roadmap.md` `V13__*` handover. |
| **Deferred Post-IdP (Explicitly Out of Scope)** | `CICD-013`–`CICD-016` | `ghcr.io` digest/SBOM promotion, Cosign/SLSA provenance, production CD environments/Vault OIDC, PITR/RPO/RTO rollback drills (awaiting `OD-08`/`OD-09` post-Gate 5). |

---

## 2. Infrastructure & 5-Network Docker Segmentation Architecture

### 2.1 Why 5 Segmented Logical Networks (`SEC-IAM-006`)

A common anti-pattern in containerized web applications is placing every service (frontend, backend, Redis, Keycloak, and both PostgreSQL databases) onto a single flat Docker bridge network (`default`). On a flat network, a single SSRF, RCE, or compromised dependency in *any* container grants immediate lateral TCP reachability to every database, cache, and identity credential store.

MyBooking enforces **strict least-privilege network segmentation across 5 logical Docker networks** (plus a read-only E2E JWKS edge network mirroring a production public ingress):

```text
                                 [Browser / User Agent]
                                           │
                                    HTTPS (prod) /
                              127.0.0.1:3000 (local/E2E)
                                           │
                                           ▼
                                ┌──────────────────────┐
       ┌────────────────────────┤      nextjs-bff      ├────────────────────────┐
       │                        │ (Next.js 16 OIDC BFF)│                        │
       │ bff_idp_net            └──────────┬───────────┘        bff_redis_net   │
       │                                   │ bff_backend_net    (internal prod) │
       ▼                                   │ (internal: true)                   ▼
┌──────────────────┐                       │                        ┌──────────────────────┐
│  keycloak 26.4.0 │                       ▼                        │   bff-redis 7.4.1    │
│  (OIDC / OAuth2) │            ┌──────────────────────┐            │ RAM-only, ~bff:* ACL │
└────────┬─────────┘            │    spring-backend    │            └──────────────────────┘
         │ kc_db_net            │  (RS256 Resource Srv)│
         │ (internal: true)     └──────────┬───────────┘
         ▼                                 │ backend_db_net
┌──────────────────┐                       │ (internal prod)
│ keycloak-db 16.6 │                       ▼
│ (0 host ports!)  │            ┌──────────────────────┐
└──────────────────┘            │     app-db 16.6      │
                                │ (Domain PG, V1-V12)  │
                                └──────────────────────┘

Public JWKS Retrieval Boundary:
  - Production: spring-backend fetches public RS256 JWKS over HTTPS from canonical IdP ingress
  - E2E Compose: keycloak ◄──[bff_idp_net]── kc-jwks-edge (nginx: GET /certs ONLY, 404 on /token & /admin)
                                                 ▲
                                                 └──[jwks_edge_net (internal: true)]── spring-backend
```

### 2.2 Blast-Radius Analysis per Compromised Container

| If Attacker Compromises… | Directly Reachable | Cryptographically / Network Blocked From |
| :--- | :--- | :--- |
| **Browser / XSS Payload** | Public/same-origin `/api/auth/*` and `/api/bff/*` only | Zero JWTs in `localStorage`/`sessionStorage`/`document.cookie`; `HttpOnly` opaque `bm_session` unreadable by JS; zero direct access to `:8080`, Redis, or Postgres. |
| **`nextjs-bff`** | `keycloak` (`bff_idp_net`), `bff-redis` (`bff_redis_net`), `spring-backend` (`bff_backend_net`) | **Blocked** from `app-db` (cannot bypass domain authorization or read DB directly) and **blocked** from `keycloak-db` (cannot dump PBKDF2 password hashes). |
| **`spring-backend`** | `app-db` (`backend_db_net`), public JWKS only (`kc-jwks-edge` / HTTPS ingress) | **Blocked** from `bff-redis` (cannot read encrypted refresh tokens), **blocked** from `keycloak` `/token` & `/admin` (`bff_idp_net`), and **blocked** from `keycloak-db` (`kc_db_net`). |
| **`bff-redis`** | Passive memory-only store on `bff_redis_net` | Contains **zero plaintext tokens** (all blobs AES-256-GCM envelope-encrypted with BFF KEK); `--save "" --appendonly no` prevents disk exfiltration; ACL blocks `CONFIG`/`FLUSHALL`/`KEYS`. |
| **`keycloak`** | `keycloak-db` (`kc_db_net`), `nextjs-bff` (`bff_idp_net`) | **Blocked** from `app-db` (cannot alter reservations/roles in domain DB) and **blocked** from `bff-redis`. |

### 2.3 `container-config-lint` (`CICD-010`) Drift Prevention

Architectural rules documented only in Markdown inevitably drift under delivery pressure. `CICD-010` prevents infrastructure drift permanently via `scripts/ci/lint-infra-policy.sh` (executed in `.github/workflows/ci-pr.yml` and `.github/workflows/stage-c-main.yml`):
1. **Docker Compose AST Verification (`docker compose config --format json` + `jq`):**
   - Asserts all 5 logical networks exist and `kc_db_net` + `bff_backend_net` set `internal: true`.
   - Rejects any unpinned or `:latest` image tag.
   - Asserts `keycloak-db` exposes **zero** host ports and all dev host ports bind strictly to `127.0.0.1`.
   - Enforces the exact per-service network attachment matrix (explicitly rejecting `spring-backend` on `kc_db_net`/`bff_idp_net`/`bff_redis_net` and `nextjs-bff` on `kc_db_net`/`backend_db_net`).
   - Enforces Redis `--save ""` + `--appendonly no` and `--requirepass` + `~bff:*` ACL denying `-flushall`, `-config`, `-keys`.
2. **Keycloak Realm Template Verification:**
   - Rejects literal `localhost`/`127.0.0.1`/`host.docker.internal` URLs or embedded seed users in `infra/keycloak/realm-mybooking.json`.
   - Enforces `RS256`, `bruteForceProtected=true`, `permanentLockout=false`, `revokeRefreshToken=true`, `refreshTokenMaxReuse=0`, `300s`/`1800s`/`28800s` lifespans, `pbkdf2-sha512(210000)` password policy, confidential `mybooking-bff` client (`publicClient=false`, `directAccessGrantsEnabled=false`, `implicitFlowEnabled=false`, `pkce.code.challenge.method=S256`), zero wildcard `redirectUris`, and access-token-only `mybooking-api` audience mapper (`id.token.claim=false`).
3. **5 Fail-Closed Negative Self-Tests (`--run-self-tests`):** On every CI run, the linter mutates temporary fixtures in memory (enabling ROPC, injecting wildcard `redirectUris`, setting `id.token.claim=true`, enabling `--appendonly yes`, and adding a cross-network link) and proves the linter **rejects all 5 violations** before approving the real files.
4. **Hadolint `v2.12.0`:** Lints both `backend/Dockerfile` and `frontend/Dockerfile` on every infra PR (`0` warnings/errors).

### 2.4 How Milestone IdP Identity Transitions into Microservices (Phases 8–15)

The identity boundaries built in Milestone IdP were engineered explicitly so MyBooking can decompose from a Modular Monolith (Phase 4) into 13 polyglot microservices (Phases 6–15) **without rewriting authentication or breaking external API contracts**:
- **Phase 4 (`V13+` Modular Monolith):** `app_user` (`auth` schema) and `employee` (`work` schema) already possess independent UUIDv7 `public_id` columns (`IDP-T04`/`IDP-T05`), avoiding cross-schema PK coupling.
- **Phase 7 (Go Edge API Gateway):** The Go Edge Gateway can adopt the exact `RS256` JWKS verification contract (`iss`, `aud="mybooking-api"`, `azp="mybooking-bff"`, `RS256`-only) at the perimeter while the Next.js BFF continues holding browser sessions.
- **Phase 8 (`identity-service` Extraction + SPIFFE/SPIRE mTLS):** `User`, `IdentityProvisioningService`, and `TenantContextResolver` lift cleanly out of the monolith into `identity-service`. User-facing identity stays **OIDC `RS256` JWTs from Keycloak**, while service-to-service trust between `booking-service`, `pricing-engine` (C++20), `availability-search` (Go), `payment-service`, and `analytics-service` uses **SPIFFE/SPIRE X.509 SVID mTLS** (never reusing end-user OAuth tokens as machine credentials!).
- **Phases 9–14 (Kafka Sagas, ClickHouse, AI Agents, Rust IoT/ROS2, Tauri Desktop):** Every domain event and cross-service reference uses immutable **UUIDv7 `publicId`s** (never internal `BIGINT` sequence IDs), and the reserved disabled `mybooking-mobile` / `mybooking-service-worker` Keycloak clients are already scaffolded for native OAuth2 PKCE (Phase 14 Tauri workstation) when authorized.

---

## 3. Keycloak 26.4.0 Identity Provider, PKCE (S256), Back-Channel Logout & Future Federation

### 3.1 Realm-as-Code Baseline (`infra/keycloak/realm-mybooking.json`)

Keycloak `26.4.0` boots via `infra/keycloak/kc-init-and-start.sh`, which renders `realm-mybooking.json` using environment parameters (`KC_SSL_REQUIRED`, `KC_CLIENT_SECRET_BFF`, `KC_BFF_REDIRECT_URI`, `KC_BFF_WEB_ORIGIN`, `KC_BFF_POST_LOGOUT_REDIRECT_URI`, `KC_BFF_BACKCHANNEL_LOGOUT_URL`) and imports `realm-mybooking-dev-users.json` **strictly** when `KC_IMPORT_DEV_USERS=true` (forbidden in production).

Key security baselines enforced in the realm:
- **Signature Algorithm:** `RS256` exclusively.
- **Token Lifespans:** `accessTokenLifespan = 300s` (5 min), `ssoSessionIdleTimeout = 1800s` (30 min), `ssoSessionMaxLifespan = 28800s` (8 hours) — aligned 1:1 with BFF Redis TTLs.
- **Refresh Token Rotation:** `revokeRefreshToken = true`, `refreshTokenMaxReuse = 0` (strict single-use rotating refresh tokens; replay triggers `invalid_grant` and BFF session purge).
- **Brute-Force Protection:** `bruteForceProtected = true`, `permanentLockout = false`, `failureFactor = 5` (progressive temporary backoff preventing credential stuffing without creating a permanent-lockout DoS vector against VIP/staff accounts).
- **Password Policy:** `hashAlgorithm(pbkdf2-sha512)` with `210,000` iterations, `duplicateEmailsAllowed = false`, `verifyEmail = true`.
- **Disabled Legacy Grants:** `implicitFlowEnabled = false`, `directAccessGrantsEnabled = false` (ROPC permanently rejected with `400 unauthorized_client`), `serviceAccountsEnabled = false`.

### 3.2 Why Mandatory PKCE (`S256`) Even on a Confidential BFF Client

Even though `mybooking-bff` is a **confidential client** (`publicClient = false`, authenticating to `/token` with `client_secret`), Milestone IdP enforces **mandatory PKCE `S256`** (`pkce.code.challenge.method = S256`) on every authorization flow (`T-03`):
1. **Authorization Code Interception Defense:** If an attacker intercepts the authorization `code` from browser history, proxy logs, or a compromised redirect handler, the `code` is useless without the high-entropy 32-byte `code_verifier` stored strictly inside Redis (`bff:oidc_txn:{txnId}`) and bound to the browser via an HMAC-signed `HttpOnly` transaction cookie (`__Host-oidc_txn`).
2. **Code Injection / Login CSRF Defense:** Binding `state` + `nonce` + `code_verifier` inside a single-use Redis transaction consumed atomically via **`GETDEL bff:oidc_txn:{txnId}`** ensures an attacker cannot inject their own authorization code into a victim's browser session and cannot replay a captured callback URL.
3. **Why `S256` (Never `plain`):** `code_challenge = BASE64URL(SHA256(code_verifier))` is a one-way cryptographic commitment; even if an observer sees `code_challenge` in the browser redirect URL, they cannot derive `code_verifier`.

### 3.3 OIDC Back-Channel Logout Architecture

Front-channel logout (browser redirect to Keycloak `end_session_endpoint`) only works when the user clicks **Sign Out** in their own browser. When an **administrator revokes a compromised account** in Keycloak, or a user logs out from another device, the user's browser may be closed or hostile.

**OIDC Back-Channel Logout (`POST /api/auth/backchannel-logout`)** solves server-to-server revocation over `bff_idp_net`:
1. Keycloak signs a short-lived `RS256` **`logout_token`** JWT containing `iss`, `aud = "mybooking-bff"`, `jti` (unique token ID), `iat`, `events = { "http://schemas.openid.net/event/backchannel-logout": {} }`, **zero `nonce` claim**, and either `sid` (Keycloak session ID), `sub` (user subject), or both.
2. `frontend/lib/bff/backchannel-logout.ts` strictly validates the `logout_token` against Keycloak's JWKS (`RS256`-only):
   - Rejects with `400 Bad Request` if signature fails, `iss`/`aud` mismatches, `events` is missing/wrong, `nonce` is present (OIDC Back-Channel Logout 1.0 §2.4 prohibition), `jti` is missing, `iat` is stale/future, or **both** `sid` and `sub` are missing.
3. **Replay Idempotency (`jti` cache):** Uses atomic Redis `SET bff:bcl:jti:{jti} 1 NX EX 86400`; duplicate `jti` deliveries return idempotent `200 OK` without redundant work.
4. **Indexed Session Purge:** Looks up BFF session IDs in `bff:idx:kcsid:{sid}` and/or `bff:idx:sub:{sub}` and atomically deletes every matching `bff:session:{sid}` and `bff:lock:refresh:{sid}` key.
5. **Redis Outage Behavior:** Returns `503 Service Unavailable` so Keycloak knows delivery failed and can retry/alert, rather than silently dropping a revocation.

### 3.4 Future Roles (`GUEST` / `CONTRACTOR`) & External Partner IdP Federation

Milestone IdP intentionally decouples **authentication identity** from **domain authorization**:
- **Composite External Identity Key (`V9`–`V10`):** `app_user` stores `(external_issuer, external_subject)` with a composite unique index `uq_app_user_external_identity` and check constraint `chk_app_user_external_identity_pair` (both `NULL` or both `NOT NULL`). Because `external_issuer` is part of the unique key alongside opaque case-sensitive `external_subject`, MyBooking can federate **corporate SSO partners (Okta, Azure AD / Entra ID, Google Workspace)** or **brokered social/OTA IdPs** through Keycloak Identity Brokering without ever suffering cross-IdP `sub` collisions or unsafe email-based account merging.
- **Future Roles (`GUEST` / `CONTRACTOR`):**
  - Currently `default-roles-mybooking` grants **only `ROLE_CLIENT`**, and JIT provisioning (`Case 2`) creates only `Role.CLIENT` accounts.
  - Adding `ROLE_GUEST` (e.g., short-lived magic-link/check-in-code stay-only guests) or `ROLE_CONTRACTOR` (e.g., external maintenance vendors scoped to a single property and time window) requires zero changes to the OIDC/BFF transport layer: add the domain `Role` enum value, add explicit `HotelSecurityEvaluator` PEP rules, and keep `Case 2` JIT strictly limited to lowest-privilege consumer roles while provisioning `CONTRACTOR` accounts via controlled admin onboarding (never auto-JIT).

---

## 4. Asymmetric RS256 JWKS Verification, Algorithm Security & Token Separation

### 4.1 Why Asymmetric `RS256` JWKS Replaces Symmetric `HS256`

In legacy MyBooking (`Phase 2`), `JwtService` signed and verified JWTs using a single shared symmetric HMAC secret (`HS256`). That design breaks down at enterprise scale and under zero-trust security principles:

| Dimension | Legacy Symmetric `HS256` (`JwtService` — Retired) | Milestone IdP Asymmetric `RS256` JWKS (`NimbusJwtDecoder`) |
| :--- | :--- | :--- |
| **Who can mint tokens?** | Every service holding `jwt.secret` can forge tokens for any user or `ADMIN`. | **Only Keycloak** holds the RSA private key inside its isolated trust zone; zero backend services can mint tokens. |
| **Blast radius of backend leak** | Leaking Spring Boot's env vars allows attacker to forge arbitrary `ROLE_ADMIN` tokens. | Spring Boot holds **zero signing secrets** — only public RSA modulus/exponent fetched from JWKS. |
| **Key rotation** | Requires coordinated secret swap + downtime or dual-secret hacks across every service. | Standard OIDC `kid` header + JWKS publishing enables zero-downtime rotation across unlimited microservices. |
| **Future microservices (Phases 6–15)** | Sharing one HMAC secret across Java, Go, C++, and Rust services creates a catastrophic lateral-minting risk. | Every service independently verifies signatures with Keycloak's public JWKS (zero shared secret). |

### 4.2 Defeating the `RS256` → `HS256` Key-Confusion Attack

One of the most famous JWT vulnerabilities in security history is **algorithm key confusion** (`T-10`):
1. An attacker downloads the server's **public RSA key** (which is intentionally public at `/protocol/openid-connect/certs`).
2. The attacker crafts a forged JWT claiming `sub = admin`, sets the JOSE header `"alg": "HS256"`, and signs it with HMAC-SHA256 using the **raw bytes of the public RSA key as the symmetric secret**.
3. A naive JWT library that dynamically trusts the untrusted header's `alg` field sees `"alg": "HS256"`, plugs the public RSA key bytes into its HMAC verifier, and **accepts the forged admin token as valid**!

**How Milestone IdP Eliminates Key Confusion Permanently (`SecurityConfig.java`):**
- `NimbusJwtDecoder` is explicitly locked to **`SignatureAlgorithm.RS256` only** (`.jwsAlgorithm(SignatureAlgorithm.RS256)`).
- **Zero algorithm negotiation or fallback:** Tokens carrying `alg: none`, `alg: HS256` (even signed with the exact public RSA key bytes), or `alg: ES256` (even with a cryptographically valid ECDSA signature!) are deterministically rejected with **`401 Unauthorized`** before claims are ever inspected.
- Verified explicitly by `JwksRotationAndAlgorithmSecurityTest.java` (`T-10`).

### 4.3 `JwtService` (Retired) vs. Spring Security `NimbusJwtDecoder` Pipeline

`backend/src/main/java/com/MyBooking/common/security/JwtService.java` and all `jwt.secret` configuration properties have been permanently deleted (`IDP-T06`). Every incoming bearer token on `/api/**` now passes through a 5-stage `DelegatingOAuth2TokenValidator<Jwt>`:

1. **Cryptographic `RS256` Signature & Bounded JWKS Fetch (`NimbusJwtDecoder`):**
   - Fetches JWKS from `${APP_SECURITY_JWK_SET_URI}` with strict HTTP timeouts (`connectTimeout = 1,500ms`, `readTimeout = 2,000ms`), caching valid keys in memory.
   - **Fail-closed unknown-`kid` behavior:** When an incoming token presents an uncached `kid`, Nimbus refreshes JWKS once within timeout bounds and rejects with `401` both when JWKS confirms the `kid` does not exist **and** when the JWKS endpoint times out or returns 5xx. Meanwhile, **already-cached valid keys (`kid-2`) continue authenticating requests cleanly during brief JWKS outages** (`SEC-STD-001 §2.5`).
2. **Canonical Issuer Validation (`JwtIssuerValidator`):** Requires `iss === ${APP_SECURITY_ISSUER_URI}` (never dynamically trusting `iss` from an unverified JWT).
3. **Strict Temporal Validation (`JwtTimestampValidator`):** Enforces `exp` and `nbf` with `<= 30s` clock skew, rejects future `iat` beyond `30s`, and rejects blank/missing `sub`.
4. **Access-Token Audience Validation (`AudienceValidator`):** Requires `"mybooking-api"` in `aud`.
5. **Authorized Party & Token-Type Guard (`AuthorizedPartyAndTypeValidator`):** Enforces `azp === "mybooking-bff"` and rejects any token containing an OIDC `events` claim (`logout_token`).

### 4.4 `id_token` vs. `access_token` Separation

OIDC issues two distinct JWTs at login that serve fundamentally different purposes and must **never** be interchanged:
- **`id_token` (Authentication Proof for the BFF):**
  - Audience is strictly `aud = "mybooking-bff"`.
  - Contains `nonce` (binding the login to the browser's PKCE transaction) and user display claims.
  - Consumed **only** by `nextjs-bff` during `/api/auth/callback` (and later passed as `id_token_hint` during front-channel logout).
  - Because Keycloak's `mybooking-api` audience protocol mapper sets **`id.token.claim = false`**, an `id_token` **never** carries `aud = "mybooking-api"`. If a buggy client or attacker sends an `id_token` as a `Bearer` token to Spring Boot, `AudienceValidator` deterministically rejects it with **`401 Unauthorized`**.
- **`access_token` (API Authorization Credential for Spring Boot):**
  - Short-lived (`300s` = 5 minutes).
  - Carries `aud = ["mybooking-api"]` (`access.token.claim = true`), `azp = "mybooking-bff"`, `sub`, `email`, `email_verified`, and `realm_access.roles`.
  - Stored **only** inside the AES-256-GCM encrypted Redis session blob; injected by `nextjs-bff` as `Authorization: Bearer <access_token>` over internal `bff_backend_net`; **never** sent to the browser.

---

## 5. Zero-Trust Identity Resolution (Case 1/2/3), Dual-Key UUIDv7 (V9–V12) & Authorization PEP

### 5.1 Deterministic Three-Case `(iss, sub)` Resolution (`JwtAuthenticationConverter`)

After `NimbusJwtDecoder` cryptographically validates the `RS256` access token, `JwtAuthenticationConverter` resolves the domain `UserPrincipal` (`Long id`, `UUID publicId`, `String email`, `Role role`, `Department department`, `boolean activeEmployee`, `Set<Long> assignedPropertyIds`) from PostgreSQL using **strict three-case logic** (`T-01`, `T-08`):

```text
Incoming Valid RS256 Access Token (iss, sub, email, email_verified, realm_access.roles)
   │
   ├─► Query: app_user WHERE external_issuer = iss AND external_subject = sub
   │     │
   │     ├─ FOUND (CASE 1 — Mapped External Identity):
   │     │    ├─ If !user.enabled ────────────────────────► 403 ACCOUNT_DISABLED (instant revocation!)
   │     │    ├─ Load authoritative domain role from app_user.role (log divergence if Keycloak differs)
   │     │    ├─ If EMPLOYEE: require Employee row with EmployeeStatus.ACTIVE ─► else 403 Forbidden
   │     │    └─ Resolve assignedPropertyIds via TenantContextResolver ────────► 200 UserPrincipal
   │     │
   │     └─ NOT FOUND:
   │          ├─ Query: app_user WHERE lower(email) = lower(jwt.email)
   │          │    │
   │          │    ├─ FOUND (CASE 3 — Unlinked Email Collision):
   │          │    │    └─► FAIL CLOSED 403 AccountLinkConflictException + SECURITY_AUDIT log!
   │          │    │        (NEVER auto-link by email, EVEN IF email_verified == true!)
   │          │    │
   │          │    └─ NOT FOUND (CASE 2 — Eligible Client-Only JIT Provisioning):
   │          │         ├─ Require jwt.email_verified == true ──────────────────► else 403
   │          │         ├─ Filter Keycloak built-in roles (default-roles-mybooking,
   │          │         │   offline_access, uma_authorization)
   │          │         ├─ Reject if appRoles contains ROLE_ADMIN or ROLE_EMPLOYEE ─► 403
   │          │         ├─ Require appRoles contains ROLE_CLIENT ───────────────► else 403
   │          │         └─ IdentityProvisioningService.provisionClientJit() (REQUIRES_NEW):
   │          │              Atomically creates User(CLIENT, password=null) + LoyaltyAccount(0)
   │          │              + default NotificationPreferences; concurrent first-login races
   │          │              recover cleanly outside REQUIRES_NEW by re-reading (iss, sub)!
```

#### Why Keycloak Default Role Filtering Matters
Keycloak `26.4.0` automatically includes technical/default roles (`default-roles-mybooking`, `offline_access`, `uma_authorization`) inside `realm_access.roles` on every token. `JwtAuthenticationConverter.extractApplicationRoles()` explicitly filters to MyBooking application roles (`ROLE_CLIENT`, `ROLE_EMPLOYEE`, `ROLE_ADMIN`) so valid client tokens are not falsely rejected by built-in technical roles while any privileged role (`ROLE_EMPLOYEE`, `ROLE_ADMIN`) is still strictly blocked from JIT provisioning.

#### Real Concurrent JIT Race Caught & Fixed in `IDP-T13`
During our live 5-network Playwright E2E run, React fired `/api/bff/auth/me` and `/api/bff/loyalty/account` concurrently on the very first millisecond after a brand-new client logged in. Both threads entered `provisionClientJit()` (`@Transactional(REQUIRES_NEW)`) simultaneously. The loser hit PostgreSQL's `app_user_email_key` unique constraint (`DataIntegrityViolationException`), and catching it *inside* the same `@Transactional(REQUIRES_NEW)` method caused Hibernate to attempt flushing the failed transient entity (`id == null`), throwing `HHH000099`. Moving the `catch (DataIntegrityViolationException)` into `JwtAuthenticationConverter.handleUnmappedIdentity()` (outside the rolled-back `REQUIRES_NEW` boundary) fixed the race cleanly: the losing thread now re-reads the committed winner by `(iss, sub)` in a fresh PostgreSQL transaction and both concurrent requests return `200 OK`.

### 5.2 Flyway `V9`–`V12` Schema Evolution & Dual-Key UUIDv7 (`ADR-0021`)

Milestone IdP preserves internal `BIGINT` PKs/FKs for PostgreSQL join performance and Phase 3 transactional locking while exposing **RFC 9562 UUIDv7 (`UuidCreator.getTimeOrderedEpoch()` via `com.github.f4b6a3:uuid-creator:6.0.0`)** on every external REST API surface:

| Migration | Purpose | Key Invariants Enforced |
| :--- | :--- | :--- |
| **`V9`** | External Identity Columns on `app_user` | Adds `external_issuer`, `external_subject`, `email_verified`, `enabled`, `auth_migrated_at`; drops `NOT NULL` on `app_user.password` (Keycloak owns credentials). |
| **`V10`** | External Identity Constraints & Indexes | Composite unique index `uq_app_user_external_identity(external_issuer, external_subject)` + check constraint `chk_app_user_external_identity_pair` (both `NULL` or both `NOT NULL`). |
| **`V11`** | Nullable `public_id UUID` + Deterministic Backfill | Adds `public_id UUID` across all **19 Tier A tables** (`app_user`, `employee`, `room`, `room_photo`, `equipment`, `installation`, `reservation`, `feedback`, `feedback_reply`, `event`, `event_booking`, `loyalty_account`, `loyalty_transaction`, `announcement`, `announcement_reply`, `employee_task`, `leave_request`, `shift`, `training`) and backfills existing rows with RFC 9562 UUIDv7. |
| **`V12`** | `NOT NULL` + `UNIQUE` Constraints on `public_id` | Promotes all 19 Tier A `public_id` columns to `NOT NULL` with `UNIQUE` indexes; confirms **4 Tier B** tables (`employee_training`, `notification_preference`, `room_status_update`, `event_notification`) remain cleanly modeled without spurious surrogate UUIDs. |

All **23 JPA entities** (`19` Tier A + `4` Tier B) are validated on every backend/infra PR via `FlywayPostgresValidationIntegrationTest` (`spring.flyway.enabled=true`, `spring.jpa.hibernate.ddl-auto=validate`) against real Testcontainers `postgres:16.6-alpine`.

### 5.3 `HotelSecurityEvaluator` PEP Rationale & Anti-Oracle `403` vs `404` Policy

- **Why a Dedicated Policy Enforcement Point (`HotelSecurityEvaluator`):** Scattering inline ownership, role, department, and property checks across 18 controllers creates silent authorization gaps. Centralizing ABAC/RBAC checks into `@Component("hotelSecurity")` (`HotelSecurityEvaluator`) called from `@PreAuthorize` expressions ensures uniform enforcement of:
  1. Role checks (`ROLE_CLIENT`, `ROLE_EMPLOYEE`, `ROLE_ADMIN`).
  2. Active employee gate (`principal.isActiveEmployee()`).
  3. Department scoping (e.g., `FRONT_DESK` vs `HOUSEKEEPING` vs `MAINTENANCE` for tasks/announcements).
  4. Property scope (`principal.getAssignedPropertyIds()` resolved via `TenantContextResolver` from `app.tenancy.default-property-id` today, ready for Phase 4 `employee_property_assignment` `V13+` tables without touching controller signatures!).
- **Anti-Oracle `403` vs `404` Policy (`T-06`, `T-07`):**
  - **Role/function-level denials (BFLA):** `ROLE_CLIENT` calling `/api/admin/**` or `/api/auth/users` returns **`403 Forbidden`** (the caller already knows admin endpoints exist; no per-record existence is revealed).
  - **Single-resource lookups by UUIDv7 (BOLA / Enumeration):** Ownership-scoped repository queries (`findByPublicIdAndClientId(publicId, principal.getId())`) return `Optional.empty()` for **both** nonexistent UUIDs **and** valid UUIDs owned by another client, producing **byte-for-byte identical `404 Not Found` (`"Resource not found"`) responses** — eliminating existence oracles completely.
  - **UUIDv7 Possession Is Never Authorization:** A valid UUIDv7 never grants access on its own; every single-resource operation pairs UUIDv7 lookup with server-side principal scoping.

### 5.4 Phase 4 `V13+` Multi-Property Handover & Post-IdP Hospitality Follow-Ups

- **Phase 4 Multi-Property Tables (`V13+`):** `UserPrincipal.assignedPropertyIds` and `TenantContextResolver` are already wired in Milestone IdP using the single-property descriptor (`app.tenancy.default-property-id = 1`). When Phase 4 introduces `property` and `employee_property_assignment` tables in `V13+`, `TenantContextResolver` switches from the default descriptor to a database lookup with **zero breaking changes** to `SecurityConfig`, `JwtAuthenticationConverter`, or controllers.
- **Recommended Post-IdP Hospitality Security Follow-Ups (Phase 4+):**
  1. **Fine-Grained RBAC & Permission Groups:** Split coarse `ROLE_EMPLOYEE` into granular hospitality capabilities (e.g., `RESERVATION_CHECKIN`, `ROOM_STATUS_UPDATE`, `NIGHT_AUDIT_VIEW`, `REFUND_APPROVE`) mapped via Keycloak groups/roles.
  2. **Machine Identities & Partner API Keys:** Use SPIFFE/SPIRE X.509 SVIDs (Phase 8) for internal service-to-service traffic and dedicated OAuth2 Client Credentials clients (never user tokens) for OTA/channel-manager integrations.
  3. **Ephemeral `GUEST` / Stay-Pass Accounts:** Support passwordless booking-reference / QR check-in access scoped strictly to a single active reservation window.
  4. **Centralized SIEM & Immutable Audit Trail:** Stream `SECURITY_AUDIT` events, Keycloak admin/login events, and BFF `X-Request-Id` correlation IDs to centralized tamper-evident SIEM storage.
  5. **Automated JML (Joiner–Mover–Leaver) Lifecycle:** Integrate HR/PMS offboarding events to simultaneously set `app_user.enabled = false`, `employee.status = INACTIVE`, disable the Keycloak user, and trigger OIDC Back-Channel Logout to purge Redis sessions instantaneously.

---

## 6. Next.js OIDC BFF Core (IDP-T10): Redis RAM-Only Store, AES-256-GCM Envelope Encryption & Test Breakdown

### 6.1 Why Redis RAM-Only Persistence (`--save "" --appendonly no`) + Scoped ACLs

Every active user session in `bff-redis` holds encrypted OAuth2 tokens (`access_token`, `refresh_token`, `id_token`). Even though every value is encrypted with AES-256-GCM before touching Redis, Milestone IdP applies defense-in-depth at the storage layer (`T-02`):
1. **Zero Disk Persistence (`--save "" --appendonly no`):** Prevents RDB snapshots (`dump.rdb`) and AOF logs (`appendonly.aof`) from ever writing session material to container volumes, EBS snapshots, or host disks. If Redis restarts, users simply re-authenticate transparently via Keycloak SSO (or PKCE login) — trading trivial ephemeral re-login for **zero at-rest token persistence**.
2. **Scoped Redis ACL (`bff_app` user):** Default user is disabled (`--requirepass`); `bff_app` is restricted strictly to `~bff:*` keyspace and explicitly **denied** `-@dangerous`, `-@admin`, `-flushall`, `-flushdb`, `-config`, `-debug`, `-shutdown`, `-acl`, and `-keys` (preventing both catastrophic flushes and blocking `KEYS *` scans).
3. **Network & TLS Guard:** Attached strictly to `bff_redis_net`; `frontend/lib/bff/config.ts` fails closed in production if `REDIS_URL` uses plaintext `redis://` over any non-private host (requiring `rediss://`).

### 6.2 Two-Operation AES-256-GCM Envelope Encryption (`frontend/lib/bff/crypto.ts`)

Instead of encrypting every session directly with one static master key (which risks IV reuse across millions of sessions and makes key rotation painful), `crypto.ts` implements **two-operation AES-256-GCM envelope encryption**:

```text
Session Plaintext JSON: { accessToken, refreshToken, idToken, csrfSecret, sub, kcSid, ... }
                                              │
          ┌───────────────────────────────────┴───────────────────────────────────┐
          │ Step 1: Generate fresh random 256-bit DEK (32 bytes) + 96-bit IVs     │
          │                                                                       │
          │ Operation 1 — Wrap DEK under active KEK (keyVersion = "v1"):          │
          │   AAD_wrap    = "v1:wrap:{sid}:{keyVersion}:{refreshVersion}"         │
          │   wrappedDek  = AES-256-GCM-Encrypt(KEK[v1], wrapIv, DEK, AAD_wrap)   │
          │                 -> { wrappedDek, wrapIv, wrappedDekTag }              │
          │                                                                       │
          │ Operation 2 — Encrypt Payload under DEK:                              │
          │   AAD_payload = "v1:payload:{sid}:{keyVersion}:{refreshVersion}"      │
          │   ciphertext  = AES-256-GCM-Encrypt(DEK, payloadIv, JSON, AAD_payload)│
          │                 -> { ciphertext, payloadIv, payloadTag }              │
          │                                                                       │
          │ Zeroize plaintext DEK buffer in memory (dek.fill(0))                  │
          └───────────────────────────────────┬───────────────────────────────────┘
                                              ▼
Stored in Redis key `bff:session:{sid}`:
  { v: 1, keyVersion: "v1", refreshVersion: 0, wrapIv, wrappedDek, wrappedDekTag,
    payloadIv, ciphertext, payloadTag, absoluteExpiresAt, idleExpiresAt }
```

**Why Cryptographic AAD Binding (`v1:wrap:` & `v1:payload:`) Is Critical:**
- **Anti-Blob-Swap:** Because `{sid}` is authenticated inside both AADs, an attacker with Redis write access who copies Admin's encrypted blob from `bff:session:{adminSid}` into their own `bff:session:{attackerSid}` fails GCM tag verification immediately (`401`).
- **Anti-Rollback / Anti-Downgrade:** Because `{keyVersion}` and `{refreshVersion}` are authenticated inside both AADs, tampering with either metadata field or replaying an older refresh generation fails GCM authentication deterministically.
- **Zero Plaintext Tokens:** Inspecting Redis `GET bff:session:{sid}` reveals zero `eyJ...` JWT strings, zero `access_token`, and zero `refresh_token`.

### 6.3 Complete Next.js ↔ BFF ↔ Redis ↔ Keycloak Route & Parameter Architecture

| Route | Method | Browser Sends | BFF ↔ Redis / Keycloak Action | Response to Browser |
| :--- | :--- | :--- | :--- | :--- |
| **`/api/auth/login`** | `GET` | `?returnTo=/rooms` (sanitized; blocks `https://`, `//`, `\`, control chars) | Generates 256-bit `txnId`, `state`, `nonce`, 32-byte PKCE `code_verifier` (`S256` challenge). Stores `bff:oidc_txn:{txnId}` (`EX 300`). Signs `txnId` with HMAC-SHA256 (`OIDC_TXN_SECRET`). | `302` → Keycloak `/auth` with `code_challenge`, `code_challenge_method=S256`, `state`, `nonce`; sets `HttpOnly`, `SameSite=Lax` `oidc_txn` (`__Host-oidc_txn` in HTTPS) cookie. |
| **`/api/auth/callback`** | `GET` | `?code=...&state=...` + `oidc_txn` cookie | Verifies HMAC `oidc_txn` cookie; atomically consumes `GETDEL bff:oidc_txn:{txnId}` (single-use anti-replay); verifies `state`; exchanges `code` + `code_verifier` + `client_secret` at Keycloak `/token` over `bff_idp_net`; verifies `RS256` `id_token` (`iss`, `aud="mybooking-bff"`, `nonce`); generates fresh 256-bit `sid` (anti-fixation) + 32-byte `csrfSecret`; stores AES-256-GCM envelope in `bff:session:{sid}` (`EX 1800`) + secondary indices `bff:idx:sub:{sub}` & `bff:idx:kcsid:{kcSid}` (`EX 28800`). | `302` → sanitized `returnTo`; clears `oidc_txn`; sets `HttpOnly`, `SameSite=Lax`, `Path=/`, `Max-Age=28800` `bm_session` (`__Host-bm_session` in HTTPS) cookie. |
| **`/api/auth/session`** | `GET` | `bm_session` cookie | Decrypts `bff:session:{sid}`, enforces `idleExpiresAt` (`30m`) & `absoluteExpiresAt` (`8h`), renews sliding TTL bounded by `remainingUntilAbsolute`, computes per-session `csrfToken = HMAC_SHA256(csrfSecret, sid)`. | `200 OK` (`Cache-Control: no-store`): `{ authenticated: true, csrfToken, expiresAt }` or `{ authenticated: false }` (**zero tokens**). |
| **`/api/auth/logout`** | `POST` | `bm_session` cookie + `Origin` + `X-CSRF-Token` | Validates `Origin` + constant-time `X-CSRF-Token`; deletes `bff:session:{sid}`, `bff:lock:refresh:{sid}`, and index entries; builds Keycloak `end_session_endpoint` URL with `id_token_hint` & `post_logout_redirect_uri`. | `200 OK` (`Cache-Control: no-store`): `{ loggedOut: true, endSessionUrl }`; clears `bm_session` cookie (`Max-Age=0`). |
| **`/api/auth/backchannel-logout`** | `POST` | Keycloak server-to-server `application/x-www-form-urlencoded` (`logout_token=...`) | Verifies `RS256` `logout_token` against JWKS (`iss`, `aud="mybooking-bff"`, `events`, no `nonce`, `jti`, `iat`, `sid` and/or `sub`); dedupes `jti` via `SET bff:bcl:jti:{jti} 1 NX EX 86400`; purges all matching BFF sessions from `bff:idx:kcsid` / `bff:idx:sub`. | `200 OK` (or `400` on invalid token, `503` on Redis outage). |

### 6.4 Complete Test-by-Test Breakdown — `IDP-T10` (61 Tests Across 6 Suites)

Every unit and integration test in `IDP-T10` was engineered to verify a specific cryptographic, protocol, or fail-closed invariant:

#### Suite 1: `frontend/lib/bff/__tests__/config.test.ts` (16 Tests)
- **Why needed:** Misconfigured environment variables (plain HTTP in prod, all-zero dev KEK, short HMAC secret, plaintext Redis over public links) silently undermine the entire BFF security model.
- **What each test verifies & how it works:**
  1. *Dev HTTP config loads cleanly:* Passes dev env vars → asserts `bm_session`/`oidc_txn` cookie names and `cookieSecure=false`.
  2. *Prod HTTPS config loads cleanly:* Passes `NODE_ENV=production` + `https://` URLs + non-zero 32-byte KEK → asserts `__Host-bm_session`/`__Host-oidc_txn` and `cookieSecure=true`.
  3. *Prod rejects HTTP `APP_BASE_URL`:* Throws `BffConfigError` when `APP_BASE_URL` uses `http://`.
  4. *Prod rejects `localhost` `APP_BASE_URL`:* Throws `BffConfigError` when `APP_BASE_URL` points to `localhost` without explicit localhost E2E opt-in.
  5. *Prod rejects HTTP `OIDC_ISSUER`:* Throws `BffConfigError` when `OIDC_ISSUER` is non-HTTPS.
  6. *Malformed / wrong-length `BFF_MASTER_KEK_JSON`:* Tests invalid JSON, missing `activeKeyId`, non-canonical base64, and non-32-byte keys → all fail closed with `BffConfigError`.
  7. *All-zero dev KEK & `dev_only_*` secrets rejected in prod:* Passes `AAAA...` KEK, `dev_only_` `OIDC_TXN_SECRET`, and `dev_only_` `KC_CLIENT_SECRET_BFF` under `NODE_ENV=production` → all throw `BffConfigError`.
  8. *Non-private plaintext `redis://` rejected in prod:* Passes public Redis hostname with `redis://` → throws `BffConfigError` requiring `rediss://`; private Docker hostname / RFC1918 succeeds.
  9. *Short `OIDC_TXN_SECRET` (< 32 bytes) rejected:* Fails closed with `BffConfigError`.
- **Outcome:** **16 / 16 PASSED**.

#### Suite 2: `frontend/lib/bff/__tests__/crypto.test.ts` (8 Tests)
- **Why needed:** Proves two-operation AES-256-GCM envelope encryption, AAD binding, KEK rotation, and CSRF HMAC derivation work without cryptographic regressions (`T-02`, `T-04`).
- **What each test verifies & how it works:**
  1. *Round-trip seal & open:* Encrypts a synthetic session payload (`accessToken`, `refreshToken`, `idToken`) → asserts serialized JSON contains zero plaintext token substrings and decrypts back identically.
  2. *Fresh random DEK & IVs per seal:* Seals identical payload twice → asserts `wrapIv`, `payloadIv`, `wrappedDek`, and `ciphertext` differ completely.
  3. *AAD cross-`sid` swap rejection:* Opens envelope sealed for `sid-A` using `sid-B` → throws authentication failure (defeats Redis blob-swapping).
  4. *AAD `keyVersion` & `refreshVersion` tamper rejection:* Mutates `keyVersion` or `refreshVersion` in envelope metadata → GCM tag verification throws immediately.
  5. *Ciphertext / `wrappedDekTag` / `payloadTag` bit-flip rejection:* Flips a single bit in each tag/ciphertext → throws authentication failure.
  6. *Zero-downtime KEK rotation (`v1` → `v2`):* Seals under `v1`, loads keyring with `activeKeyId="v2"` + `{v1, v2}` → opens `v1` cleanly and seals new blobs under `v2`; removing `v1` fails closed on `v1` blobs.
  7. *HMAC-SHA256 `csrfToken` derivation & constant-time verify:* Verifies `verifyCsrfToken` accepts matching `(csrfSecret, sid)` token and rejects wrong-session, truncated, or 1-bit-mutated tokens via `crypto.timingSafeEqual`.
  8. *Signed `oidc_txn` cookie tamper rejection:* Signs `txnId` with `OIDC_TXN_SECRET`, verifies valid signature, and rejects tampered payload or wrong secret.
- **Outcome:** **8 / 8 PASSED**.

#### Suite 3: `frontend/lib/bff/__tests__/session-store.test.ts` (7 Tests)
- **Why needed:** Validates Redis session lifecycle, TTL ceilings, sliding renewal, `GETDEL` single-use PKCE transactions, and Redis outage fail-closed behavior (`T-02`, `T-03`).
- **What each test verifies & how it works:**
  1. *Create & read session:* Writes encrypted envelope to `bff:session:{sid}` (`EX 1800`) + secondary indices `bff:idx:sub:{sub}` and `bff:idx:kcsid:{kcSid}` (`EX 28800`); verifies zero plaintext JWTs stored in mock Redis.
  2. *Idle expiry (`30m`) rejection:* Advances clock past `idleExpiresAt` → returns `null` (fail-closed `401`) and deletes stale key.
  3. *Hard `8h` absolute expiry rejection:* Advances clock past `absoluteExpiresAt` even with active sliding use → returns `null` and purges session.
  4. *Sliding TTL bounded by `remainingUntilAbsolute`:* When only `600s` remain until `absoluteExpiresAt`, sliding renewal sets `EX 600` (never extending past 8h ceiling).
  5. *Single-use `GETDEL` OIDC transaction:* First `consumeOidcTransaction(txnId)` returns PKCE state; second concurrent/replayed call returns `null`.
  6. *Delete session purges indices & refresh lock:* Deletes `bff:session:{sid}`, `bff:lock:refresh:{sid}`, and removes `sid` from `sub`/`kcsid` sets.
  7. *Redis outage raises `SessionStoreUnavailableError`:* Simulates Redis connection timeout → throws typed error so routes return `503` without clearing the user's cookie.
- **Outcome:** **7 / 7 PASSED**.

#### Suite 4: `frontend/lib/bff/__tests__/oidc.test.ts` (21 Tests)
- **Why needed:** Guards against open redirects (`T-03`), broken PKCE commitments, forged `id_token`s, and cross-origin CSRF (`T-04`).
- **What each test verifies & how it works:**
  - *`sanitizeReturnTo` (12+ cases):* Accepts `/rooms`, `/rooms?guests=2#top`; rejects `https://evil.example`, `//evil.example`, `/\evil.example`, `javascript:alert(1)`, percent-encoded traversal, and control characters (falling back safely to `/rooms`).
  - *PKCE `S256` & Auth URL:* Verifies RFC 7636 `BASE64URL(SHA256(code_verifier))` against test vectors and confirms authorization URL carries `code_challenge_method=S256`, `state`, `nonce`, and exact callback URI.
  - *`verifyIdToken` (runtime-generated RSA keypair + JWKS mock):* Accepts valid `RS256` `id_token` matching `iss`, `aud="mybooking-bff"`, and `nonce`; rejects mismatched `nonce`, wrong `aud`, wrong `iss`, expired `exp`, and non-`RS256` alg.
  - *`validateSameOrigin`:* Accepts exact `Origin` match (and `Referer` fallback when `Origin` omitted); rejects foreign `Origin`, missing both headers, and subdomain lookalikes (`http://localhost:3000.evil.example`).
- **Outcome:** **21 / 21 PASSED**.

#### Suite 5: `frontend/lib/bff/__tests__/backchannel-logout.test.ts` (4 Tests)
- **Why needed:** Ensures Keycloak server-to-server revocations immediately kill BFF sessions while rejecting forged or malformed `logout_token`s (`T-09`).
- **What each test verifies & how it works:**
  1. *Valid `sid`-only, `sub`-only, and `sid`+`sub` `logout_token`s:* Signs valid `RS256` `logout_token`s with runtime RSA keypair → verifies matching sessions are purged from Redis (`200 OK`).
  2. *Invalid `logout_token` matrix (`400`):* Rejects missing both `sid` & `sub`, missing `jti`, wrong `events`, forbidden `nonce` claim present, wrong `iss`/`aud`, bad signature, and stale/future `iat`.
  3. *Duplicate `jti` idempotency:* Replays same `jti` → hits `bff:bcl:jti:{jti}` cache and returns idempotent `200 OK`.
  4. *Redis outage propagation (`503`):* Simulates Redis failure → returns `503` so Keycloak knows revocation was not applied.
- **Outcome:** **4 / 4 PASSED**.

#### Suite 6: `frontend/app/api/auth/__tests__/auth-routes.integration.test.ts` (5 Tests)
- **Why needed:** Exercises all 5 HTTP route handlers (`/login`, `/callback`, `/session`, `/logout`, `/backchannel-logout`) end-to-end with real Next.js `NextRequest`/`NextResponse` objects, signed cookies, and mocked Keycloak/Redis.
- **What each test verifies & how it works:**
  1. *Full Login → Callback → Session → Logout lifecycle:* Calls `GET /api/auth/login` → extracts `oidc_txn` cookie + `state` → calls `GET /api/auth/callback` → confirms fresh `bm_session` cookie issued (anti-fixation) + `oidc_txn` cleared → `GET /api/auth/session` returns `{ authenticated: true, csrfToken }` (`no-store`) → `POST /api/auth/logout` with valid `X-CSRF-Token` deletes session and returns Keycloak `endSessionUrl`.
  2. *Concurrent callback replay (`GETDEL` race):* Fires 2 simultaneous `GET /api/auth/callback` requests with identical `code`+`state` → **exactly 1** calls Keycloak `/token` and succeeds; the 2nd fails closed (`302` → `/login?error=...`).
  3. *Fixated cookie & open-redirect rejection:* Sends pre-planted `bm_session` cookie + `returnTo=https://evil.example` → issues brand-new `sid` and redirects safely to `/rooms`.
  4. *Logout CSRF rejection (`403`):* Sends `POST /api/auth/logout` with missing/forged `X-CSRF-Token` or foreign `Origin` → rejected `403` and session remains untouched.
  5. *Back-channel logout route integration:* Posts valid form-encoded `logout_token` → `200 OK` and subsequent `GET /api/auth/session` returns `{ authenticated: false }`.
- **Outcome:** **5 / 5 PASSED**.

---

## 7. Next.js BFF API Proxy (IDP-T11): 7-Step Pipeline, 21-Prefix Allowlist, 10s Refresh Mutex & Test Breakdown

### 7.1 Architectural Role of the BFF Proxy

Every domain API call from the React UI travels strictly to same-origin **`/api/bff/**`** (and **`/api/bff/auth/me`**) on `nextjs-bff`. The browser **never** talks to Spring Boot directly and **never** sees an `access_token` or `refresh_token`. `IDP-T11` implements five `"server-only"` security modules in `frontend/lib/bff/`:

1. **`proxy-allowlist.ts` (Anti-SSRF & 21-Prefix Contract):**
   - Rejects raw path traversal and SSRF primitives **before** URL construction: `..`, `%2e`, `\`, `%5c`, `%2f`, `@`, `//`, control characters (`\x00`–`\x1f`, `\x7f`), and scheme prefixes (`http:`, `https:`).
   - Enforces single-pass canonical normalization and matches against an explicit **21-prefix allowlist** covering all 18 backend REST controllers, using **longest-prefix-first precedence** (so `/api/employee/reservations` stays `GET`-only even though `/api/employee` permits mutations on tasks/leaves):

| # | Backend Prefix | Allowed Methods | Auth Mode |
| :--- | :--- | :--- | :--- |
| 1 | `/api/auth/me` | `GET` | Authenticated |
| 2 | `/api/auth/profile` | `GET`, `PUT` | Authenticated |
| 3 | `/api/auth/notification-preferences` | `GET`, `PUT` | Authenticated |
| 4 | `/api/auth/users` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Admin) |
| 5 | `/api/rooms` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Public `GET` / Auth mutations |
| 6 | `/api/installations` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Public `GET` / Auth mutations |
| 7 | `/api/events` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Public `GET` / Auth mutations |
| 8 | `/api/client/reservations` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 9 | `/api/employee/reservations` | `GET` | Authenticated (Staff — `GET`-only!) |
| 10 | `/api/admin/reservations` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Admin) |
| 11 | `/api/feedback` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 12 | `/api/feedback-replies` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 13 | `/api/admin/feedback` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Admin) |
| 14 | `/api/event-bookings` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 15 | `/api/loyalty` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 16 | `/api/announcements` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated |
| 17 | `/api/employee` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Staff) |
| 18 | `/api/admin/employees` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Admin) |
| 19 | `/api/admin/analytics` | `GET` | Authenticated (Admin — `GET`-only!) |
| 20 | `/api/admin/loyalty` | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` | Authenticated (Admin) |
| 21 | `/api/admin/dashboard` | `GET` | Authenticated (Admin — `GET`-only!) |

   - Retired endpoints (`/api/auth/login`, `/api/auth/register`, `/actuator/**`, unknown prefixes) are deterministically rejected with `404` before any outbound `fetch` executes. Disallowed HTTP methods return `405 Method Not Allowed`.
   - Constructs the final upstream URL strictly against fixed `config.backendInternalBaseUrl` (`http://spring-backend:8080`) with `redirect: "manual"` so upstream redirects can never pivot the BFF to an internal cloud metadata IP (`169.254.169.254`).

2. **`proxy-headers.ts` (Header Scrubbing & 64 KB Body Cap):**
   - **Outbound scrubbing:** Strips all browser-supplied `Cookie`, `Authorization`, `Host`, `X-Forwarded-Host`, `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Real-IP`, `Connection`, and hop-by-hop headers. Injects server-side `Authorization: Bearer <accessToken>` (when authenticated) and a validated/regenerated `X-Request-Id` correlation UUID.
   - **Body cap (`64 KB` = `65,536` bytes):** Checks both `Content-Length` and actual streamed byte length, failing closed with `413 Payload Too Large` (`ProxyPayloadTooLargeError`) before forwarding.
   - **Inbound scrubbing:** Strips any upstream `Set-Cookie` header (Spring Boot is stateless and must never set browser cookies) and forces `Cache-Control: no-store, no-cache, must-revalidate` + `Pragma: no-cache` on every proxied response.

3. **`csrf.ts` (Stateful Synchronizer CSRF + Origin Guard):**
   - Safe methods (`GET`, `HEAD`, `OPTIONS`) pass without CSRF headers.
   - Mutating methods (`POST`, `PUT`, `PATCH`, `DELETE`) require **BOTH**:
     1. Exact `Origin` (or `Referer` fallback) match against `config.appPublicOrigin`.
     2. Constant-time (`crypto.timingSafeEqual`) match of `X-CSRF-Token` against `HMAC_SHA256(session.csrfSecret, sid)`.
   - Reinforced by `SameSite=Lax` cookie attribute as defense-in-depth.

4. **`refresh-mutex.ts` (10s Distributed Redis Lock + Atomic Lua Fencing):**
   - **Why a distributed mutex is mandatory:** Keycloak `26.4.0` enforces **single-use rotating refresh tokens** (`revokeRefreshToken=true`, `refreshTokenMaxReuse=0`). If a user opens 10 parallel tabs right as their 5-minute `access_token` expires, 10 concurrent BFF requests without a mutex would send the same `refresh_token` to Keycloak simultaneously — 1 would succeed and the other 9 would trigger `invalid_grant` replay detection and kick the user out!
   - **Exact protocol (`T-09`):**
     1. Triggered when `accessToken` expires in `<= 30s` (proactive) or on a single downstream `401` retry (reactive).
     2. Reads `expectedRefreshVersion`, generates unique `lockOwnerUuid`, attempts `SET bff:lock:refresh:{sid} {lockOwnerUuid} NX PX 10000` (**10-second lease**).
     3. **Lock holder:** Re-reads `bff:session:{sid}` (double-checked locking) → if still expiring, calls Keycloak `/token` (`grant_type=refresh_token`) with **`connectTimeout = 1,000ms`**, **`responseTimeout = 3,000ms`**, and **zero automatic retries**.
     4. Secondary local safeguard: if `elapsed >= 8,000ms` (approaching 10s lease expiry), aborts commit without overwriting Redis.
     5. **Atomic Lua Commit (`REFRESH_COMMIT_AND_UNLOCK_LUA`):** Executes atomically inside Redis:
        - Checks `GET lock == lockOwnerUuid` → returns **`-1`** if lease expired & another worker owns lock (stale worker aborts without deleting the new owner's lock!).
        - Checks `EXISTS bff:session:{sid}` → returns **`-2`** if user logged out while refresh was in flight (deletes lock and **never resurrects a logged-out session**!).
        - Checks `cur.refreshVersion == expectedRefreshVersion` → returns **`-3`** if another worker already committed a newer version (stale worker fenced off!).
        - Otherwise writes new AES-256-GCM envelope with `refreshVersion + 1` (fresh DEK, fresh IVs, updated `v1:wrap:`/`v1:payload:` AADs) with `EX min(1800, remainingUntilAbsolute)` and deletes the lock atomically (`1`).
     6. **Contenders (non-lock-holders):** Poll `bff:session:{sid}` every `100ms` up to `4,000ms` → adopt the freshly committed `access_token` (`200`), or return `401` if session was deleted, or `503` on timeout.
     7. **On Keycloak `invalid_grant` / 4xx:** Atomically purges `bff:session:{sid}`, lock, and index entries, clears `bm_session`, and returns `401 { code: "SESSION_EXPIRED" }`.

5. **`proxy-handler.ts` (The 7-Step Request Pipeline):**
   1. **Step 1 — Allowlist & SSRF Validation:** Canonicalize path, enforce 21-prefix allowlist & HTTP method (`400`/`404`/`405`).
   2. **Step 2 — Session Resolution:** Read `bm_session` cookie and decrypt `bff:session:{sid}` (anonymous allowed only for public `GET` catalog prefixes `/api/rooms`, `/api/installations`, `/api/events`; mutations always require session → `401`).
   3. **Step 3 — CSRF Enforcement:** Verify `Origin` + `X-CSRF-Token` on `POST`/`PUT`/`PATCH`/`DELETE` (`403`).
   4. **Step 4 — Proactive Token Refresh:** If `accessToken` expires in `<= 30s`, acquire 10s Lua mutex and refresh cleanly.
   5. **Step 5 — Body Cap & Header Scrubbing:** Enforce `<= 64 KB` body cap (`413`), strip untrusted browser headers, inject `Authorization: Bearer <accessToken>` & `X-Request-Id`.
   6. **Step 6 — Upstream Forward (`redirect: "manual"`):** Forward to `BACKEND_INTERNAL_BASE_URL`; on downstream `401`, perform **at most one** mutex-protected refresh retry (purging session on `invalid_grant`).
   7. **Step 7 — Response Sanitization:** Strip any upstream `Set-Cookie`, enforce `Cache-Control: no-store`, attach `X-Request-Id`, return to browser.

### 7.2 Complete Test-by-Test Breakdown — `IDP-T11` (41 Tests Across 3 Suites)

#### Suite 1: `frontend/lib/bff/__tests__/proxy-security.test.ts` (28 Tests)
- **Why needed:** Exhaustively proves anti-SSRF path parsing, longest-prefix precedence, header scrubbing, `64 KB` payload cap, and CSRF enforcement in isolation (`T-04`, `T-11`).
- **What it tests & how it works:**
  - *Allowlist cardinality & exact 21 prefixes:* Asserts `PROXY_ALLOWLIST.length === 21` and valid allowlisted paths preserve query parameters strictly on `BACKEND_INTERNAL_BASE_URL`.
  - *Longest-prefix precedence:* Proves `GET /api/employee/reservations` succeeds while `POST`/`DELETE /api/employee/reservations` returns `405` (does not fall through to broader `/api/employee`).
  - *Method enforcement (`405`):* Verifies `DELETE /api/admin/analytics`, `POST /api/auth/me`, etc., fail with `405`.
  - *Adversarial SSRF & traversal probes (`400`/`404`):* Tests `..`, `%2e%2e`, `\`, `%5c`, `%2f`, `@evil.tld`, `//169.254.169.254/latest/meta-data`, null bytes/control chars, retired `/api/auth/login`, `/api/auth/register`, and `/actuator/env` — every probe rejected before URL resolution.
  - *Header scrubbing & `X-Request-Id`:* Passes spoofed `Host`, `X-Forwarded-Host`, `X-Forwarded-For`, `Authorization: Bearer evil`, and `Cookie: evil=1` → verifies all are stripped/replaced with server `Bearer` token and valid UUID `X-Request-Id`; invalid `X-Request-Id` values containing newlines/special chars are regenerated.
  - *Inbound response sanitization:* Verifies upstream `Set-Cookie` is stripped and `Cache-Control: no-store` is forced.
  - *`64 KB` body cap:* Accepts exact `65,536`-byte JSON payload; rejects `65,537`-byte payload with `ProxyPayloadTooLargeError` (`413`).
  - *CSRF guard:* Allows `GET` without CSRF; accepts `POST` with valid `Origin` + `X-CSRF-Token`; rejects forged `Origin`, missing `X-CSRF-Token`, or another session's `X-CSRF-Token` (`403`).
- **Outcome:** **28 / 28 PASSED**.

#### Suite 2: `frontend/lib/bff/__tests__/refresh-mutex.test.ts` (7 Tests)
- **Why needed:** Proves every edge case of distributed refresh locking and atomic Lua fencing (`-1`, `-2`, `-3`), timeouts, and `invalid_grant` session purging (`T-09`).
- **What each test verifies & how it works:**
  1. *Fresh token fast-path:* When `accessToken` has `> 30s` remaining, returns immediately without touching Redis lock or Keycloak.
  2. *10-parallel-request storm:* Fires `Promise.all` of 10 simultaneous calls across expiry window → asserts lock holder calls Keycloak `/token` **exactly 1 time**, 9 contenders poll and adopt the refreshed token, and all 10 succeed.
  3. *Stale worker fenced on lost lease (`-1`):* Simulates lock lease expiring and Worker B acquiring the lock before Worker A tries to commit → Lua script returns `-1`; Worker A aborts without overwriting Worker B's session or deleting Worker B's lock.
  4. *Logout-wins race (`-2`):* Simulates `POST /api/auth/logout` deleting `bff:session:{sid}` while refresh is in flight → Lua script returns `-2`, deletes lock, and **never resurrects the logged-out session** (`401`).
  5. *Stale `refreshVersion` fenced (`-3`):* Simulates `refreshVersion` already incremented in Redis → Lua script returns `-3` and rejects stale overwrite.
  6. *Local `>= 8,000ms` safeguard & `1s`/`3s` Keycloak timeout with zero retries:* Verifies slow Keycloak responses abort cleanly without retrying single-use refresh tokens.
  7. *Keycloak `invalid_grant` replay purge:* Mocks `400 { error: "invalid_grant" }` → verifies `bff:session:{sid}`, lock, and secondary indices are purged and typed `SessionExpiredError` (`401 SESSION_EXPIRED`) is thrown.
- **Outcome:** **7 / 7 PASSED**.

#### Suite 3: `frontend/app/api/bff/__tests__/proxy-routes.integration.test.ts` (6 Tests)
- **Why needed:** Exercises the actual Next.js Route Handlers (`/api/bff/auth/me` and `/api/bff/[...path]`) end-to-end with real encrypted Redis sessions, CSRF headers, refresh mutex, and mocked backend/Keycloak HTTP responses.
- **What each test verifies & how it works:**
  1. *Authenticated `/api/bff/auth/me` end-to-end:* Verifies header scrubbing, server `Bearer` injection, upstream `Set-Cookie` stripping, `Cache-Control: no-store`, and sanitized JSON profile return (`200 OK`).
  2. *10-request concurrent refresh storm through `/api/bff/rooms`:* Fires 10 parallel requests with expiring session → Keycloak `/token` executes **once**, all 10 return `200 OK`.
  3. *Reactive single retry on downstream `401` + `invalid_grant` purge:* First backend call returns `401` → BFF refreshes once and retries (`200 OK`); when Keycloak returns `invalid_grant`, BFF purges Redis session, clears `bm_session`, and returns `401 { code: "SESSION_EXPIRED" }`.
  4. *Mutating proxy CSRF enforcement (`T-04`):* `POST /api/bff/client/reservations` fails `403` without `X-CSRF-Token`, with wrong `X-CSRF-Token`, or with foreign `Origin`; succeeds `201` with valid `Origin` + `X-CSRF-Token`.
  5. *SSRF, retired routes, disallowed methods & `>64 KB` body blocked before backend (`T-11`):* Verifies backend mock receives **zero** outbound calls on traversal, retired `/api/auth/login`, `DELETE /api/admin/analytics` (`405`), and `>64 KB` JSON (`413`).
  6. *Anonymous public catalog `GET` vs. anonymous mutation:* `GET /api/bff/rooms` succeeds `200` without `Authorization` header; `POST /api/bff/rooms` fails closed `401`.
- **Outcome:** **6 / 6 PASSED**.

---

## 8. Frontend Unified AuthProvider Cutover (IDP-T12), Legacy/Mock Eradication & Static Security Audit

### 8.1 Eradicated Legacy & Insecure Surfaces

`IDP-T12` (PR #13, `efeaa04`, `-3,632` lines removed) permanently deleted every legacy auth backdoor and duplicate context:
- Deleted `frontend/components/employee-auth-context.tsx` (contained hardcoded `employee@company.com` / `employee123` backdoor!).
- Deleted duplicate/insecure `frontend/lib/auth-context.tsx` and `frontend/components/auth-context.tsx`.
- Deleted `frontend/lib/api-test.ts`, `frontend/app/api/mock/route.ts`, all 4 `/debug-*` pages (`debug-auth`, `debug-cors`, `debug-detailed`, `debug-login`), and all 4 `/test-*` pages (`test-api`, `test-connection`, `test-images`, `test-installations`).
- Hardened backend `CorsConfig.java` (removed wildcard `*` and insecure defaults; explicit `APP_CORS_ALLOWED_ORIGINS` allowlist) verified by `CorsConfigTest.java` (3 unit tests).

### 8.2 Unified BFF `AuthProvider` & UUIDv7 Cutover

- **Single Source of Auth Truth (`frontend/components/auth-provider.tsx` + `frontend/lib/csrf-memory.ts`):**
  - Bootstraps session state via `GET /api/auth/session` (storing `csrfToken` strictly in module/React memory — zero `localStorage`/`sessionStorage`/JS-readable cookies) and profile via `GET /api/bff/auth/me`.
  - Routes `/login`, `/register`, and `/employee/login` (`Sign In with Staff SSO`) to `GET /api/auth/login?returnTo=...` (Keycloak PKCE).
  - Routes Sign Out to CSRF-protected `POST /api/auth/logout` and navigates to Keycloak `endSessionUrl`.
- **API Client & 22 UI Components (`frontend/lib/api.ts`, `frontend/lib/api-hooks.ts`):**
  - Base URL locked to relative `/api/bff` with `credentials: "include"` and in-memory `X-CSRF-Token` on `POST`/`PUT`/`PATCH`/`DELETE`.
  - All 19 Tier A and 4 Tier B TypeScript models, hooks, and pages migrated from numeric `number` IDs to `string` UUIDv7 (`publicId`, `employeePublicId`, `roomPublicId`, `eventPublicId`, etc.).

### 8.3 Test-by-Test Breakdown — `IDP-T12` (`frontend-security-cutover.test.ts`, 10 Tests)

- **Why needed:** Prevents any future PR from accidentally re-introducing `localStorage` tokens, direct `localhost:8080` browser calls, hardcoded mock credentials, or debug routes (`T-04`, `T-05`, `T-11`, `T-13`).
- **Runtime Contract Tests (6 tests):**
  1. `GET` calls use relative `/api/bff` + `credentials: "include"` + `cache: "no-store"` with **zero** `Authorization` or `X-CSRF-Token` headers.
  2. `POST`, `PUT`, `PATCH`, and `DELETE` calls automatically inject in-memory `X-CSRF-Token` alongside `credentials: "include"`.
  3. `401 SESSION_EXPIRED` clears in-memory `csrfToken` immediately and throws typed `ApiError(401)`.
  4. Domain API methods route to `/api/bff/...` using `string` UUIDv7 `publicId` path segments (zero numeric IDs).
- **Repo-Wide Static Security Audit Tests (4 tests — recursively scans every `.ts`/`.tsx` file under `frontend/`):**
  5. **Zero `localStorage` / `sessionStorage`:** Fails if any frontend source file references `localStorage` or `sessionStorage`.
  6. **Zero legacy auth / mock / debug surfaces:** Asserts deleted files (`employee-auth-context.tsx`, `api/mock/route.ts`, `debug-*`, `test-*`) do not exist and `employee123` appears nowhere in `frontend/`.
  7. **Zero direct `localhost:8080` or browser `Authorization: Bearer`:** Fails if any client file calls `localhost:8080` directly or builds a browser `Authorization: Bearer` header.
- **Outcome:** **10 / 10 PASSED** (part of `112 / 112` frontend suite).

### 8.4 Live Manual Browser Smoke Test Evidence (Chrome DevTools)

Before merging PR #13 (`IDP-T12`), all 4 live browser flows were manually executed against Keycloak + Redis + Postgres + Spring Boot + Next.js BFF and visually verified via Chrome DevTools screenshots:
- **Test 1 (Client PKCE Login & JIT Provisioning):** Signed in as `client.test@mybooking.local` → landed on `/rooms`; DevTools confirmed empty `localStorage`, single opaque `bm_session` cookie (`HttpOnly: ✓`, `SameSite: Lax`), `GET /api/auth/session` (`200 OK`, `Cache-Control: no-store`), `GET /api/bff/auth/me` (`200 OK`, `X-Request-Id`, `Cache-Control: no-store`, UUIDv7 `publicId`), and zero direct browser calls to Spring Boot.
- **Test 2 (Client RBAC Boundary):** Navigating to `/employee/dashboard` and `/admin` as `ROLE_CLIENT` displayed `Access Denied` and redirected cleanly.
- **Test 3 (CSRF-Protected Logout & Keycloak SSO Termination):** Clicking Sign Out executed `POST /api/auth/logout` (deleting Redis session & clearing cookie) → Keycloak `end_session_endpoint` → redirected to `/`; visiting `/profile` confirmed unauthenticated state.
- **Test 4 (Staff Login & Case 3 Anti-Takeover):** Unlinked `employee@example.com` triggered live `SECURITY_AUDIT [CASE_3_EMAIL_COLLISION]` (`403 Forbidden`); after explicit `(external_issuer, external_subject)` linking in `app_user`, staff login succeeded cleanly (`200 OK`).

---

## 9. CI/CD Foundation (CICD-001–CICD-012), SAST/CodeQL Architecture & Two-Pass Container Scanning

### 9.1 End-to-End CI/CD Gate Architecture (`.github/workflows/ci-pr.yml` + `stage-c-main.yml`)

Every Pull Request and `merge_group` flows through a single stable required status check (**`ci-required-gate`**) configured in GitHub branch protection on `main`:

```text
PR / merge_group
  ├─► [changes] Internal Path & Label Classifier (never stalls docs/** PRs!)
  ├─► [secret-scan] Gitleaks — ALWAYS RUNS (mandatory on every PR)
  ├─► [backend-fast] Maven Surefire (*Test: 1,253 tests) — scoped to backend/**
  ├─► [backend-pg-migration] Failsafe (*IT: V1-V12, 23 entities on PG 16.6 + zero-test guard)
  ├─► [frontend-fast] Vitest (112 tests) + tsc --noEmit + eslint + next build — scoped to frontend/**
  ├─► [container-config-lint] lint-infra-policy.sh (+5 negative self-tests) + Hadolint v2.12.0
  ├─► [security-exception-lint] validate-security-exceptions.py (+5 negative self-tests)
  ├─► [sca-dependency-scan] Two-Pass Trivy fs + evaluate-trivy-sca.py (+CICD-008 exceptions)
  ├─► [sast-codeql] Read-Only PR CodeQL (contents: read ONLY + evaluate-sarif.py)
  ├─► [compose-e2e-security] Docker build + Two-Pass Trivy image + 5-Net Compose +
  │                          verify-network-isolation.sh + Playwright T-01..T-13 +
  │                          inspect-e2e-artifacts.mjs + synthetic-marker negative proof
  │                          (runs on security-critical PRs, `security-e2e` label, & merge_group)
  └─► [ci-required-gate] Fail-closed aggregator: passes ONLY if every in-scope job succeeded
                         and every out-of-scope job was legitimately skipped!
```

### 9.2 SAST & CodeQL Architecture (`CICD-008` + `CICD-009`)

A subtle GitHub Actions security pitfall is granting `security-events: write` to PR workflows (`pull_request`), which either fails on fork PRs or invites `pull_request_target` privilege-escalation vulnerabilities. MyBooking cleanly separates **untrusted PR analysis** from **trusted `main` SARIF publishing**:
1. **Read-Only PR SAST (`.github/workflows/codeql-reusable.yml` called by `ci-pr.yml`):**
   - Runs strictly with **`permissions: { contents: read }`** — **zero** `security-events: write` and **zero** `github/codeql-action/upload-sarif`.
   - Builds Java (`backend`) and JavaScript/TypeScript (`frontend`) CodeQL databases and emits normalized local SARIF files.
   - Evaluates SARIF findings fail-closed via **`scripts/ci/evaluate-sarif.py`**: blocks merge on any unapproved finding with security severity **`>= 7.0` (`HIGH` / `CRITICAL`)**.
   - Cross-checks any suppressed finding against the machine-readable **`docs/security/exceptions/`** registry (`CICD-008`), which is protected by **`.github/CODEOWNERS`** (requiring Security Architect / Lead review on protected PRs — never trusting self-declared `Approver` strings!) and enforces strict JSON schema, expiry SLA dates, and justification via `scripts/ci/validate-security-exceptions.py` (with 5 negative self-tests).
2. **Trusted Post-Merge CodeQL (`.github/workflows/codeql-main.yml`):**
   - Triggers only on `push` to `main` and weekly schedule (`cron`).
   - Uploads SARIF to GitHub Code Scanning (`security-events: write`) strictly from trusted `main` commits, populating the Security tab dashboard without ever exposing write tokens to PRs.

### 9.3 Two-Pass Trivy Scanning (`trivy fs` & `trivy image`)

Both dependency SCA (`CICD-007`) and container image scanning (`CICD-012`) follow the **two-pass pattern**:
- **Pass 1 (Visibility — Non-Blocking Archive):** Scans `CRITICAL,HIGH,MEDIUM` (full `os + library`) and uploads the JSON report as a `7`-day CI artifact so engineering always has full visibility into medium/unfixed advisories (including future major-version tracking such as Spring Boot 4 / Spring Framework 7).
- **Pass 2 (Enforcement — Fail-Closed Gate):** Evaluates findings via `scripts/ci/evaluate-trivy-sca.py`, failing the build immediately on any **fixable `CRITICAL` or `HIGH` CVE** or any **unapproved unfixed `CRITICAL` CVE** lacking a valid, unexpired `CICD-008` exception.
- **Dockerfile Hardening Achieved in `CICD-012`:**
  - `frontend/Dockerfile` (`node:20.19.0-alpine3.21` + `apk upgrade --no-cache` + stripping unused runtime `npm`/`yarn`/`corepack`): **`0` CRITICAL, `0` HIGH, `0` MEDIUM** across both OS and Node runtime layers.
  - `backend/Dockerfile` (`eclipse-temurin:17.0.14_7-jre-jammy` + `apt-get upgrade`): **`0` CRITICAL, `0` HIGH** on the container OS layer (while `sca-dependency-scan` governs `pom.xml` manifests and Pass 1 archives full fat-JAR visibility).

---

## 10. Threat-Model Traceability (T-01–T-13), Full IDP-T13 Test Breakdown & Artifact Hygiene Proof

### 10.1 Master Threat-Model Traceability Summary (`T-01` through `T-13`)

Every threat identifier in `docs/security/milestone-idp-threat-model.md` (`v1.1`) is mapped 1:1 to multi-layer automated controls and verified green across backend JUnit, frontend Vitest, static CI linters, live 5-network isolation probes, and headless Chromium Playwright E2E tests:

| Threat ID | Threat Name | Primary Control Layers | Automated Verification Suites | Status |
| :--- | :--- | :--- | :--- | :--- |
| **`T-01`** | Account Takeover (ATO), Brute Force & Email-Collision Linking | Keycloak brute-force protection (`failureFactor=5`, `permanentLockout=false`), ROPC disabled (`directAccessGrantsEnabled=false`), `JwtAuthenticationConverter` Case 3 fail-closed (`AccountLinkConflictException`), Client-only Case 2 JIT | `lint-infra-policy.sh`, `JwtAuthenticationConverterTest`, `IdpThreatModelVerificationTest$T01AccountTakeoverGuard`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-02`** | Session Hijacking, Redis Compromise & Lifetime Bypass | `HttpOnly` + `SameSite=Lax` + `Path=/` (`__Host-` + `Secure` in HTTPS), AES-256-GCM two-operation envelope encryption (`v1:wrap:`/`v1:payload:` AADs), 30m idle / 8h hard absolute TTL, Redis `--save "" --appendonly no` + `~bff:*` ACL + `rediss://` prod guard | `crypto.test.ts`, `session-store.test.ts`, `config.test.ts`, `lint-infra-policy.sh`, `verify-network-isolation.sh`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-03`** | OIDC Login CSRF, Session Fixation & Open Redirect | Mandatory PKCE `S256`, HMAC-signed `HttpOnly` `oidc_txn` cookie, atomic single-use `GETDEL bff:oidc_txn:{txnId}`, fresh 256-bit `sid` on callback, strict `sanitizeReturnTo` | `oidc.test.ts`, `session-store.test.ts`, `auth-routes.integration.test.ts`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-04`** | Cross-Site Request Forgery (CSRF) on Mutations | Dual check: strict `Origin` (fallback `Referer`) match + constant-time (`crypto.timingSafeEqual`) `X-CSRF-Token` HMAC verification + `SameSite=Lax` cookie | `crypto.test.ts`, `proxy-security.test.ts`, `auth-routes.integration.test.ts`, `proxy-routes.integration.test.ts`, `frontend-security-cutover.test.ts`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-05`** | XSS Token Exfiltration from Browser | Zero JWTs in browser (`localStorage`, `sessionStorage`, `document.cookie`, DOM, `__NEXT_DATA__`, RSC `self.__next_f`); tokens live exclusively inside encrypted Redis | `frontend-security-cutover.test.ts`, `e2e/tests/idp-security.spec.ts`, live Chrome DevTools audit | **VERIFIED** |
| **`T-06`** | Broken Object Level Authorization (BOLA / IDOR) | Server-side `@AuthenticationPrincipal UserPrincipal`, ownership-scoped queries (`findByPublicIdAndClientId`), `HotelSecurityEvaluator` PEP | `HotelSecurityEvaluatorTest`, `SecurityIntegrationTest`, `Phase3ControllerSecurityAlignmentTest`, `IdpThreatModelVerificationTest$T06T08BolaAndEmployeeStatus`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-07`** | Resource Enumeration & Existence Oracles | Dual-key RFC 9562 UUIDv7 across 19 Tier A tables, `400` on integer probes, byte-for-byte identical `404` on unowned vs. nonexistent UUIDs, zero `BIGINT`/sensitive field serialization | `AllControllersUuidV7ContractAuditTest`, `IdpThreatModelVerificationTest$T07AntiEnumerationAndSanitization`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-08`** | Horizontal Staff / Department / Tenant Privilege Escalation | `UserPrincipal` (`department`, `activeEmployee`, `assignedPropertyIds`), `INACTIVE` employee fail-closed `403`, `TenantContextResolver` single-property scope ready for Phase 4 `V13+` | `UserPrincipalTest`, `JwtAuthenticationConverterTest`, `HotelSecurityEvaluatorTest`, `IdpThreatModelVerificationTest$T06T08BolaAndEmployeeStatus` | **VERIFIED** |
| **`T-09`** | Refresh Token Replay, Concurrency Races & Logout Revocation | Keycloak `revokeRefreshToken=true` + `refreshTokenMaxReuse=0`, 10s Redis refresh mutex + atomic Lua fencing (`-1`/`-2`/`-3`), `1s`/`3s` timeouts with `0` retries, `invalid_grant` purge, OIDC Back-Channel Logout (`jti` dedupe) | `refresh-mutex.test.ts`, `backchannel-logout.test.ts`, `proxy-routes.integration.test.ts`, `auth-routes.integration.test.ts`, `lint-infra-policy.sh` | **VERIFIED** |
| **`T-10`** | JWT Forgery, Algorithm Confusion (`RS256`→`HS256`) & JWKS Rotation | `NimbusJwtDecoder` locked strictly to `SignatureAlgorithm.RS256`, `DelegatingOAuth2TokenValidator` (`iss`, `exp`/`nbf`/`iat <= 30s`, `aud="mybooking-api"`, `azp="mybooking-bff"`, zero `events` claim), fail-closed unknown `kid` | `AudienceValidatorTest`, `JwksRotationAndAlgorithmSecurityTest`, `lint-infra-policy.sh` | **VERIFIED** |
| **`T-11`** | SSRF, Proxy Bypass, Legacy Auth & Debug Backdoors | 21-prefix longest-match allowlist, pre-URL traversal/scheme/authority rejection, `redirect: "manual"`, `64 KB` body cap (`413`), header scrubbing, retired `/api/auth/login` & `/register`, eradicated `employee123`/`/api/mock`/`/debug-*`, `TestSecurityConfig` absent from production classes | `proxy-security.test.ts`, `proxy-routes.integration.test.ts`, `frontend-security-cutover.test.ts`, `FailFastSecretStartupTest`, `IdpThreatModelVerificationTest$T11ProductionPackagingAndLegacyRemoval`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-12`** | Broken Function Level Authorization (BFLA) & Mass Assignment (`API3:2023`) | `@PreAuthorize` RBAC on all 18 controllers, narrow operation-specific DTOs (zero raw JPA entities in controllers), explicit service mapping | `AllControllersUuidV7ContractAuditTest`, `SecurityIntegrationTest`, `IdpThreatModelVerificationTest$T12BflaAndMassAssignment`, `e2e/tests/idp-security.spec.ts` | **VERIFIED** |
| **`T-13`** | Secret Leakage in Git, Images, Logs & CI Artifacts | Gitleaks always-on PR scan, GitHub Push Protection, zero secrets in `realm-mybooking.json` or Dockerfiles, `preserveOutput: "never"` in Playwright, `inspect-e2e-artifacts.mjs` pre-upload scanner, synthetic-marker negative test, `7`-day CI artifact retention | `secret-scan`, `lint-infra-policy.sh`, `inspect-e2e-artifacts.mjs`, `run-artifact-hygiene-negative-test.mjs` (`artifact-hygiene-negative.spec.ts`) | **VERIFIED** |

---

### 10.2 Per-Threat Adversarial Walkthroughs (`T-01` through `T-13`)

#### `T-01` — Account Takeover (ATO), Brute Force & Email-Collision Auto-Linking
- **Attack Scenario:** An attacker attempts (a) direct password stuffing via OAuth2 ROPC (`grant_type=password`), (b) registering an account on an external IdP with a victim staff member's email address to hijack their pre-existing local `app_user` row via email auto-linking, or (c) asserting `ROLE_ADMIN` in a fresh JIT login.
- **Defenses Verified:**
  - Keycloak `mybooking-bff` disables `directAccessGrantsEnabled` → ROPC returns `400 unauthorized_client`.
  - Keycloak enables `bruteForceProtected=true` (`failureFactor=5`, `permanentLockout=false`).
  - `JwtAuthenticationConverter` enforces Case 3 fail-closed: any unmapped `(iss, sub)` whose email matches an existing `app_user` row throws `AccountLinkConflictException` (`403`) and logs `SECURITY_AUDIT [CASE_3_EMAIL_COLLISION]` **even when `email_verified=true`**.
  - Case 2 JIT strictly rejects `ROLE_ADMIN`/`ROLE_EMPLOYEE` (`403`) and unverified emails (`403`).
- **Outcome:** Proven at unit, Spring MVC integration, live Playwright E2E, and live manual browser smoke test layers.

#### `T-02` — Session Hijacking, Redis Compromise & Lifetime Bypass
- **Attack Scenario:** An attacker reads Redis memory/disk snapshots, copies an admin's encrypted session blob into their own `sid` key, tampers with `keyVersion`/`refreshVersion` metadata, or replays a session cookie past its 30m idle or 8h absolute ceiling.
- **Defenses Verified:**
  - `bm_session` (`__Host-bm_session` in HTTPS) is an opaque 256-bit random ID (`HttpOnly`, `SameSite=Lax`, `Path=/`, `Max-Age=28800`, `Secure` in HTTPS).
  - Redis runs RAM-only (`--save "" --appendonly no`) with scoped `~bff:*` ACLs denying `CONFIG`, `FLUSHALL`, `FLUSHDB`, `DEBUG`, `KEYS`, `ACL`, `SHUTDOWN`.
  - Two-operation AES-256-GCM envelope encryption binds `{sid}`, `{keyVersion}`, and `{refreshVersion}` into both `v1:wrap:` and `v1:payload:` AADs — any bit-flip or cross-`sid` swap fails GCM tag authentication deterministically.
  - Hard 8h `absoluteExpiresAt` rejects renewal regardless of sliding activity.
- **Outcome:** Proven via `crypto.test.ts`, `session-store.test.ts`, `verify-network-isolation.sh`, and live Redis inspection in `e2e/tests/idp-security.spec.ts`.

#### `T-03` — OIDC Login CSRF, Session Fixation & Open Redirect
- **Attack Scenario:** An attacker plants a known session cookie in a victim's browser before login (session fixation), replays a captured `/api/auth/callback?code=...&state=...` URL, or tricks `/api/auth/login?returnTo=https://evil.example` into redirecting the user to a phishing domain.
- **Defenses Verified:**
  - `/api/auth/login` sanitizes `returnTo` strictly to safe relative paths (blocking schemes, `//`, `\`, and control chars).
  - `/api/auth/callback` verifies HMAC-signed `oidc_txn` cookie, atomically consumes `bff:oidc_txn:{txnId}` via `GETDEL` (so concurrent/replayed callbacks fail closed), verifies PKCE `S256` + `state` + `id_token` `nonce`, and **always mints a fresh 256-bit `sid`**.
- **Outcome:** Proven via `oidc.test.ts`, `auth-routes.integration.test.ts`, and `e2e/tests/idp-security.spec.ts`.

#### `T-04` — Cross-Site Request Forgery (CSRF)
- **Attack Scenario:** A malicious third-party website submits a cross-origin `POST`/`PUT`/`DELETE` request to `/api/bff/client/reservations` or `/api/auth/logout`, relying on the browser to attach `bm_session`.
- **Defenses Verified:**
  - Every mutating BFF route verifies **both** exact `Origin` (fallback `Referer`) against `APP_PUBLIC_ORIGIN` **and** constant-time (`crypto.timingSafeEqual`) `X-CSRF-Token` derived via `HMAC_SHA256(session.csrfSecret, sid)` — backed by `SameSite=Lax`.
- **Outcome:** Proven across `proxy-security.test.ts`, `auth-routes.integration.test.ts`, `proxy-routes.integration.test.ts`, and `e2e/tests/idp-security.spec.ts` (all unauthorized probes return `403`).

#### `T-05` — XSS Token Exfiltration from Browser
- **Attack Scenario:** A compromised npm package or XSS injection executes JavaScript inside the browser attempting to read JWTs from `localStorage`, `sessionStorage`, `document.cookie`, DOM attributes, `__NEXT_DATA__`, or Next.js RSC `self.__next_f` payloads.
- **Defenses Verified:**
  - Zero tokens ever leave the BFF server. `frontend-security-cutover.test.ts` statically bans `localStorage`/`sessionStorage` across `frontend/`.
  - `e2e/tests/idp-security.spec.ts` executes `page.evaluate()` post-login and scans every browser storage surface, `document.cookie`, full HTML DOM, `__NEXT_DATA__`, and all `__next_f` RSC scripts against the JWT regex `eyJ...` — asserting **0 matches**.
- **Outcome:** Proven statically, via Playwright headless browser, and visually in Chrome DevTools.

#### `T-06` & `T-08` — BOLA / IDOR & Staff / Department / Tenant Escalation
- **Attack Scenario:** Client A passes Client B's valid reservation UUIDv7 to `GET /api/client/reservations/{publicId}`; or an offboarded `INACTIVE` employee uses an unexpired `<5m` `RS256` token; or a `HOUSEKEEPING` employee attempts to access `MAINTENANCE` tasks.
- **Defenses Verified:**
  - Ownership-scoped queries (`findByPublicIdAndClientId`) return anti-oracle `404`.
  - `JwtAuthenticationConverter` checks `user.isEnabled()` and `EmployeeStatus.ACTIVE` on **every** request (`403` immediately regardless of token `exp`).
  - `HotelSecurityEvaluator` enforces department and property scope (`assignedPropertyIds`).
- **Outcome:** Proven across `HotelSecurityEvaluatorTest`, `SecurityIntegrationTest`, `IdpThreatModelVerificationTest`, and `e2e/tests/idp-security.spec.ts`.

#### `T-07` — Resource Enumeration & Existence Oracles
- **Attack Scenario:** An attacker iterates `/api/rooms/1`, `/api/client/reservations/2`, `/api/auth/users/3` to enumerate records, or probes valid UUIDs to distinguish "does not exist" from "belongs to another user", or inspects JSON payloads for internal `BIGINT id`, `password`, or `externalSubject`.
- **Defenses Verified:**
  - All 19 Tier A entities expose UUIDv7 `publicId`; integer probes return `400 Bad Request`.
  - Unowned peer UUIDs and nonexistent random UUIDs return identical `404 Not Found` (`"Resource not found"`).
  - Narrow DTOs strip `id`, `password`, `externalIssuer`, and `externalSubject` completely.
- **Outcome:** Proven across `AllControllersUuidV7ContractAuditTest`, `IdpThreatModelVerificationTest`, and `e2e/tests/idp-security.spec.ts`.

#### `T-09` — Refresh Token Replay, Concurrency Races & Logout Revocation
- **Attack Scenario:** 10 concurrent browser requests race across `access_token` expiry; a stalled worker wakes up after its lock lease expires; a user clicks Sign Out while a refresh is in flight; or a stolen refresh token is replayed.
- **Defenses Verified:**
  - 10s Redis mutex (`NX PX 10000`) + `1s`/`3s` Keycloak timeouts (`0` retries) + atomic `REFRESH_COMMIT_AND_UNLOCK_LUA` (`-1` lost lease, `-2` logout-wins, `-3` stale version) + `invalid_grant` atomic session purge + OIDC Back-Channel Logout (`jti` replay cache).
- **Outcome:** Proven across `refresh-mutex.test.ts`, `backchannel-logout.test.ts`, and `proxy-routes.integration.test.ts`.

#### `T-10` — JWT Forgery, Algorithm Confusion & JWKS Rotation
- **Attack Scenario:** Attacker submits `alg: none`, `HS256` signed with public RSA key bytes, valid `ES256` token, valid Keycloak `id_token` (`aud="mybooking-bff"`), `logout_token` (`events` claim), wrong `iss`/`azp`, expired token (`>30s` skew), or unknown `kid` during JWKS outage.
- **Defenses Verified:**
  - `NimbusJwtDecoder` locked to `SignatureAlgorithm.RS256` + 5-stage `DelegatingOAuth2TokenValidator` + fail-closed unknown `kid` while preserving cached `kid-2` during brief JWKS outage.
- **Outcome:** Proven via `AudienceValidatorTest` and `JwksRotationAndAlgorithmSecurityTest`.

#### `T-11` — SSRF, Proxy Bypass, Legacy Auth & Debug Backdoors
- **Attack Scenario:** Attacker sends `/api/bff/..%2factuator/health`, `/api/bff/@evil.tld`, `/api/bff//169.254.169.254/latest/meta-data`, spoofed `Host`/`X-Forwarded-Host`, `>64 KB` JSON DoS body, calls retired `/api/auth/login`, or tries to reach `/api/mock` or `/debug-login`.
- **Defenses Verified:**
  - 21-prefix allowlist, pre-URL traversal/authority/scheme rejection, `redirect: "manual"`, `64 KB` `413` cap, header scrubbing, retired backend endpoints, deleted mock/debug routes, and `TestSecurityConfig` absent from `target/classes`.
- **Outcome:** Proven across `proxy-security.test.ts`, `proxy-routes.integration.test.ts`, `frontend-security-cutover.test.ts`, `FailFastSecretStartupTest`, `IdpThreatModelVerificationTest`, and `e2e/tests/idp-security.spec.ts`.

#### `T-12` — BFLA & Mass Assignment (`OWASP API3:2023`)
- **Attack Scenario:** `ROLE_CLIENT` invokes admin endpoints (`/api/auth/users`, `/api/admin/reservations`), or injects `"role": "ADMIN"`, `"id": 999999`, `"publicId": "..."`, `"enabled": false`, `"email": "hijacked@evil.example"` into `PUT /api/auth/profile`.
- **Defenses Verified:**
  - `@PreAuthorize` denies `ROLE_CLIENT` with `403`.
  - Narrow `ClientProfileUpdateDto` ignores all injected protected fields; database state remains 100% invariant.
- **Outcome:** Proven via `IdpThreatModelVerificationTest$T12BflaAndMassAssignment` and `e2e/tests/idp-security.spec.ts`.

#### `T-13` — Secret Leakage in Git, Images, Logs & CI Artifacts
- **Attack Scenario:** A developer commits a secret/KEK, a failing Playwright test writes `Authorization: Bearer` or `bm_session` into failure artifacts (`trace.zip`, `.har`, `error-context.md`), or a container image embeds credentials.
- **Defenses Verified:**
  - Always-on Gitleaks (`secret-scan`) + GitHub Push Protection.
  - Zero hardcoded secrets in `realm-mybooking.json`, `docker-compose.yml`, `backend/Dockerfile`, or `frontend/Dockerfile`.
  - Playwright `trace: "off"`, `screenshot: "off"`, `video: "off"`, `preserveOutput: "never"`.
  - `scripts/ci/inspect-e2e-artifacts.mjs` pre-upload scanner + `scripts/ci/run-artifact-hygiene-negative-test.mjs` synthetic-marker negative test + `7`-day retention.
- **Outcome:** Proven on every security PR and `stage-c-main.yml` run (`0 / 2` synthetic markers leaked).

---

### 10.3 Complete Test-by-Test Breakdown — `IDP-T13` (Backend Matrix, Live Isolation, Playwright E2E & Negative Artifact Proof)

#### A. `backend/src/test/java/com/MyBooking/common/security/IdpThreatModelVerificationTest.java` (11 Tests)
- **Why needed:** Provides a single, auditable Spring MVC + JPA adversarial suite proving backend threat controls end-to-end (complementing the 1,242 unit/service/JWKS/controller tests).
- **Test-by-Test Breakdown:**
  1. `case3EmailCollisionMustFailClosedAndNeverAutoLink` (`T-01`): Sends valid `RS256` token for unmapped `(iss, sub)` with `email_verified=true` matching an existing unlinked `app_user` row → asserts `403` and DB row `externalIssuer == null && externalSubject == null`.
  2. `privilegedRoleCannotJitProvision` (`T-01`): Sends valid `RS256` token for unknown `(iss, sub)` claiming `ROLE_ADMIN` → asserts `403` and zero row created in `app_user`.
  3. `crossClientBolaReturnsAntiOracle404` (`T-06`): Client A calls `GET /api/client/reservations/{clientBReservation.publicId}` → asserts `404 Not Found`.
  4. `inactiveEmployeeRejectedFailClosed` (`T-08`): `INACTIVE` employee with valid unexpired `RS256` token calls `GET /api/auth/me` → asserts `403 Forbidden`.
  5. `integerIdProbesReturn400` (`T-07`): Probes `/api/rooms/1`, `/api/client/reservations/1`, `/api/auth/users/1` → asserts `400 Bad Request` on all three.
  6. `nonexistentAndUnownedUuidReturnIdentical404Shape` (`T-07`): Compares `404` JSON responses (`status`, `error`, `message`) between Client B's real UUID and a random nonexistent UUID → asserts identical shape and zero victim email leakage.
  7. `authResponsesNeverLeakSensitiveInternalFields` (`T-07`): Calls `GET /api/auth/me` and `GET /api/auth/users` as Admin → scans raw JSON strings asserting zero `"password"`, `"externalSubject"`, `"externalIssuer"`, or `"id":`.
  8. `legacyPasswordEndpointsAreRetired` (`T-11`): Posts credentials to `/api/auth/login` and `/api/auth/register` → asserts both return `401`/`403`/`404`/`405`/`410` (never `200`/`201`).
  9. `testSecurityConfigAbsentFromProductionClasses` (`T-11`): Inspects `backend/target/classes/com/MyBooking/common/security/TestSecurityConfig.class` → asserts `Files.exists(...) == false`.
  10. `clientBlockedFromAdminEndpoints` (`T-12`): Client A calls `GET /api/auth/users` and `GET /api/admin/reservations` → asserts `403 Forbidden`.
  11. `profileUpdateRejectsMassAssignmentOfProtectedFields` (`T-12`): Client A sends `PUT /api/auth/profile` containing forged `role: "ADMIN"`, `id: 999999`, `publicId`, `email`, and `enabled: false` → asserts `200 OK`, legitimate `firstName` updated, and all 5 protected fields unchanged in the database.
- **Outcome:** **11 / 11 PASSED** (`1,253 / 1,253` total backend suite).

#### B. `scripts/ci/verify-network-isolation.sh` (16 Live Container Probes)
- **Why needed:** Static Compose linting verifies YAML intent; live container probes prove actual Linux kernel routing, Docker bridge isolation, nginx JWKS-only filtering, and Redis runtime ACLs inside the running 7-container stack.
- **Probes Executed & Outcomes:**
  1–2. `mybooking-spring-backend` → `app-db:5432` (**ALLOWED**) & `kc-jwks-edge:8080` (**ALLOWED**).
  3–5. `mybooking-spring-backend` → `keycloak:8080` (**BLOCKED**), `keycloak-db:5432` (**BLOCKED**), `bff-redis:6379` (**BLOCKED**).
  6–7. `mybooking-spring-backend` → `kc-jwks-edge` `/certs` (**ALLOWED**, returns `"keys"`) & `/token` (**BLOCKED**, `404`).
  8–10. `mybooking-nextjs-bff` → `keycloak:8080` (**ALLOWED**), `bff-redis:6379` (**ALLOWED**), `spring-backend:8080` (**ALLOWED**).
  11–12. `mybooking-nextjs-bff` → `app-db:5432` (**BLOCKED**), `keycloak-db:5432` (**BLOCKED**).
  13–16. `mybooking-bff-redis`: `bff_app` `PING` → `PONG` (**ALLOWED**); `bff_app` `CONFIG GET save` → `NOPERM` (**BLOCKED**); `bff_app` `KEYS *` → `NOPERM` (**BLOCKED**); `appendonly` verified **`no`** (**VERIFIED**).
- **Outcome:** **16 / 16 PASSED**.

#### C. `e2e/tests/idp-security.spec.ts` (4 Full-Stack Playwright Browser Suites)
- **Why needed:** Exercises a real Chromium browser against the full 7-container stack over real HTTP/cookies/Keycloak/Redis/Postgres/Spring Boot — catching cross-container integration issues (such as the real PostgreSQL/Hibernate concurrent JIT race!) that unit mocks can never surface.
- **Test-by-Test Breakdown:**
  1. *`T-01`: Keycloak ROPC rejection:* Posts `grant_type=password` to Keycloak `/token` → asserts `400` (`unauthorized_client` / `unsupported_grant_type`).
  2. *`T-03`: Open-redirect & callback replay guard:* Calls `GET /api/auth/login?returnTo=https://evil.example/phish` (asserts redirect goes strictly to Keycloak without `evil.example`) and calls `GET /api/auth/callback?code=fake-code&state=fake-state` (asserts fail-closed redirect to `/login` or `400`/`401`).
  3. *`T-01`, `T-02`, `T-04`, `T-05`, `T-06`, `T-07`, `T-11`, `T-12` Full Client Lifecycle & Adversarial Matrix:*
     - Performs real browser PKCE login (`client.test@mybooking.local`) → verifies `/rooms`, `/api/auth/session` (`200`, `no-store`, `csrfToken`), `/api/bff/auth/me` (`200`, `no-store`, UUIDv7 `publicId`, zero `id`/`password`/`externalSubject`).
     - Verifies `bm_session` cookie (`httpOnly: true`, `sameSite: "Lax"`, `path: "/"`, non-JWT) and inspects live Redis `bff:session:{sid}` confirming **0 plaintext JWTs**.
     - Audits `localStorage` (`[]`), `sessionStorage`, `document.cookie`, DOM HTML, `__NEXT_DATA__`, and RSC `self.__next_f` confirming **0 JWT strings (`eyJ...`)**.
     - Fires missing CSRF, forged CSRF, forged `Origin`, and logout-without-CSRF → all **`403`**.
     - Fires `ROLE_CLIENT` requests to `/api/bff/auth/users` & `/api/bff/admin/reservations` (`403`), `/api/bff/rooms/1` (`400`), retired `POST /api/bff/auth/login` (`403`/`404`).
     - Fires SSRF/traversal probes (`..%2factuator/health`, `@evil.tld`, `//169.254.169.254/latest/meta-data` → `400`/`403`/`404`) and `70 KB` JSON payload (`413`).
     - Executes CSRF-protected `POST /api/auth/logout` (`200`) and verifies `/api/auth/session` returns `{ authenticated: false }`.
  4. *`T-01`: Case 3 unlinked staff collision → linked staff access:* Resets `employee@example.com` to `external_issuer=NULL, external_subject=NULL` → signs in via `/employee/login` (`Sign In with Staff SSO`) → verifies `/api/bff/auth/me` fails closed **`403`** → binds `(external_issuer, external_subject)` as admin migration does → verifies `/api/bff/auth/me` immediately returns **`200 OK`** (`role: "EMPLOYEE"`).
- **Outcome:** **4 / 4 PASSED** (`7.6s`).

#### D. `e2e/tests/artifact-hygiene-negative.spec.ts` + `scripts/ci/inspect-e2e-artifacts.mjs` (`T-13` / `CICD-012`)
- **Why needed:** Proves empirically — not by assumption — that even when a Playwright test **fails** during an authenticated request, **zero** tokens, cookies, or secrets survive in any file uploaded to GitHub Actions.
- **How it works & real leak it caught:**
  - `run-artifact-hygiene-negative-test.mjs` injects two synthetic markers (`SYNTHETIC_MARKER_BEARER_9F3A7C1D` and `SYNTHETIC_MARKER_COOKIE_4E8B2A9F`) via env vars into `artifact-hygiene-negative.spec.ts`, which sends them in `Authorization` and `Cookie` headers to `/api/auth/session` and intentionally fails with a sanitized error message.
  - **Real leak caught on first run:** Even with `trace: "off"`, `screenshot: "off"`, and `video: "off"`, Playwright 1.65 emitted `error-context.md` containing the failing test's context, causing `inspect-e2e-artifacts.mjs` to **fail closed** and catch both markers!
  - **Fix verified:** Added `preserveOutput: "never"` to `e2e/playwright.config.ts`, removed literal marker defaults from test source, and added `error-context.md` to `FORBIDDEN_FILENAMES` in `inspect-e2e-artifacts.mjs` (alongside `.har`, `.zip`, `.webm`).
- **Outcome:** **PASSED** (`Scanned 2 artifact file(s); 0 secret patterns, 0 forbidden capture channels, and 0/2 synthetic markers leaked`).

---

## 11. Live Executed Operational Drills (IDP-T14) & Runbook Verification

All operational procedures documented in `docs/runbooks/idp-operations.md` (`RUNBOOK-IDP-001`) were executed live against the full 7-container, 5-network Docker Compose stack on `2026-12-05`.

### 11.1 Verbatim Live Execution Transcript (Drills A, B, and C)

```text
=== [PRE-DR] Initial Client PKCE Login & JIT Provisioning ===
PRE_DR_PUBLIC_ID=01a24678-73f1-7c26-8534-8835c1610ecc
PRE_DR_APP_USER_ROWS=1

=== [DRILL A] Non-Blocking Redis SCAN for KEK keyVersion=v1 ===
SCAN_V1_ENVELOPES=1

=== [DRILL B] Emergency Single-User Session Kill (bff:idx:sub) ===
PURGED_SESSIONS=1
AFTER_KILL_ME_STATUS=401
AFTER_KILL_SESSION={"authenticated":false}

=== [DRILL C] Keycloak DB Full Backup -> Wipe -> Restore DR Drill ===
BACKUP_DUMP_BYTES=217127
Container mybooking-keycloak Stopped (0.5s)
DROP DATABASE
CREATE DATABASE
pg_restore --no-owner --role=keycloak (completed cleanly)
Container mybooking-keycloak Started (0.2s)
KEYCLOAK_RESTORED_HEALTH=UP
POST_DR_PUBLIC_ID=01a24678-73f1-7c26-8534-8835c1610ecc
POST_DR_APP_USER_ROWS=1
DR_DRILL_RESULT=PASS (100% identity continuity preserved across full keycloak-db wipe & restore)
```

### 11.2 Operational Drill Verification Analysis

| Drill | Procedure Verified | Objective | Measured Outcome | Status |
| :--- | :--- | :--- | :--- | :--- |
| **Drill A** | Non-blocking Redis `SCAN` KEK inspection (`RUNBOOK-IDP-001 §2.1`) | Verify operators can count remaining `keyVersion="v1"` envelopes safely before retiring an old KEK without invoking forbidden `KEYS *` | `SCAN_V1_ENVELOPES=1` via `bff_app` ACL user; `KEYS *` confirmed denied (`NOPERM`) | **PASS** |
| **Drill B** | Emergency Single-User Session Kill (`RUNBOOK-IDP-001 §5.2`) | Verify revoking a compromised user's Redis sessions via `bff:idx:sub:{sub}` immediately invalidates an active browser cookie | `PURGED_SESSIONS=1` → previously valid `bm_session` cookie immediately returned **`401 Unauthorized`** on `/api/bff/auth/me` and **`{"authenticated":false}`** on `/api/auth/session` | **PASS** |
| **Drill C** | Full `keycloak-db` Backup → Wipe → Restore (`RUNBOOK-IDP-001 §4`) | Verify complete loss & restore of `keycloak-db` preserves Keycloak `(iss, sub)` mappings so existing `app_user.public_id` records remain 100% continuous with zero duplicate JIT accounts | `pg_dump -Fc` (`217,127` bytes) → `DROP DATABASE` + `CREATE DATABASE` → `pg_restore` → Keycloak `UP` → fresh PKCE login returned **`01a24678-73f1-7c26-8534-8835c1610ecc`** (exact match to pre-DR UUIDv7; `app_user` rows = `1`) | **PASS** |

### 11.3 Key Rotation & Incident Response SLA Baselines

| Operational Procedure | Minimum Safe Window / SLA | Guardrail Enforced |
| :--- | :--- | :--- |
| **BFF Master KEK Rotation (`BFF_MASTER_KEK_JSON`)** | Retain old `keyVersion` read-only for **`>= 9` hours (`32,400s`)** (`8h` max session + `1h` grace) | Retire old key ONLY after **both** `bff_session_decrypt_total{key_version="<old>"} == 0` (1h trailing) **and** Redis `SCAN` returns `0` matching envelopes. |
| **Keycloak `RS256` Signing Key Rotation** | Stage passive `>= 5m`, promote active, wait **`>= 15m`** (`> 5m accessTokenLifespan + 30s skew + JWKS refresh`) before retiring old `kid` | `NimbusJwtDecoder` fetches new `kid` automatically on cache miss; fails closed (`401`) on unknown/revoked `kid`. |
| **Emergency Compromise Revocation** | `< 60` seconds end-to-end | Keycloak `Not Before` push + `Logout all` (back-channel logout) + Redis `bff:idx:sub` purge + emergency KEK / client-secret rotation. |
| **CI Artifact Retention** | Exact **`7` days** (`retention-days: 7`) | Pre-upload `inspect-e2e-artifacts.mjs` scanner + disabled raw Playwright capture (`preserveOutput: "never"`). |

---

## 12. Phase 4 Readiness Gate Checklist, V13+ Handover & Formal Sign-Off

### 12.1 Phase 4 Readiness Gate Checklist (`docs/roadmap/milestone-idp-phase4-readiness.md`)

| # | Exit Criterion | Verification Evidence | Status |
| :--- | :--- | :--- | :--- |
| 1 | Dedicated Keycloak `26.4.0` + `keycloak-db` isolated on 5 logical Docker networks (`kc_db_net`, `bff_idp_net`, `bff_redis_net`, `backend_db_net`, `bff_backend_net`) | `docker-compose.yml`, `docker-compose.e2e.yml`, `lint-infra-policy.sh`, `verify-network-isolation.sh` (`16 / 16` PASS) | **GREEN** |
| 2 | Zero symmetric `HS256` `JwtService` or local password auth endpoints remaining in Spring Boot | `JwtService.java` deleted; `/api/auth/login` & `/register` retired; `NimbusJwtDecoder` locked to `RS256` (`JwksRotationAndAlgorithmSecurityTest`, `FailFastSecretStartupTest`) | **GREEN** |
| 3 | Deterministic three-case `(external_issuer, external_subject)` resolution with zero email auto-linking | `JwtAuthenticationConverterTest`, `IdpThreatModelVerificationTest$T01AccountTakeoverGuard`, live Case 3 `403` verification | **GREEN** |
| 4 | Flyway `V1`–`V12` validated cleanly on PostgreSQL `16.6-alpine` with Hibernate `ddl-auto: validate` across all 23 JPA entities (`19` Tier A + `4` Tier B) | `FlywayPostgresValidationIntegrationTest` (`backend-pg-migration` CI gate, `CICD-011`) | **GREEN** |
| 5 | All 18 backend REST controllers migrated to RFC 9562 UUIDv7 `publicId` + narrow DTOs (zero raw entity serialization) + `HotelSecurityEvaluator` PEP | `AllControllersUuidV7ContractAuditTest`, `HotelSecurityEvaluatorTest`, `IdpThreatModelVerificationTest` (`1,253 / 1,253` backend tests PASS) | **GREEN** |
| 6 | Next.js OIDC BFF enforcing AES-256-GCM two-operation envelope encryption in RAM-only Redis, 21-prefix anti-SSRF allowlist, 64 KB cap, CSRF guard, and 10s Lua refresh mutex | `IDP-T10` (61 tests) + `IDP-T11` (41 tests) = `102 / 102` BFF tests PASS | **GREEN** |
| 7 | Unified frontend `AuthProvider` cut over to `/api/bff` + UUIDv7; `employee123` backdoor, `/api/mock`, `/debug-*`, `/test-*`, and `localStorage` tokens 100% eradicated | `IDP-T12` (`frontend-security-cutover.test.ts`, `112 / 112` frontend tests PASS, `next build` clean, live manual smoke test 4/4 PASS) | **GREEN** |
| 8 | All 13 Threat-Model controls (`T-01`–`T-13`) verified end-to-end across containerized 5-network Playwright E2E + synthetic-marker artifact hygiene proof (`7`-day retention) | `IDP-T13` (`c7981b4`) & `CICD-012` (`603254f`) green on GitHub Actions (`compose-e2e-security` & `stage-c-main.yml`) | **GREEN** |
| 9 | CI/CD Foundation Stages A–C (`CICD-001`–`CICD-012`) enforcing `ci-required-gate`, Gitleaks, Trivy `fs`/`image`, `CICD-008` exception registry + `CODEOWNERS`, and read-only PR CodeQL SAST | All PRs #1–#15 merged through `ci-required-gate` on `personal/main` | **GREEN** |
| 10 | Operational Security Runbook delivered and live DR / KEK-`SCAN` / Emergency Session-Kill drills executed cleanly | `docs/runbooks/idp-operations.md` + 3/3 live drills PASS (`IDP-T14`) | **GREEN** |
| 11 | Phase 4 DDL handover cleanly shifted from `V9__*` to **`V13__*`** (`V1`–`V12` consumed by Phases 1–3 + Milestone IdP) | Updated in `docs/roadmap/15-phase-roadmap.md` | **GREEN** |

### 12.2 Deferred Scope Boundary (Explicitly Outside Milestone IdP)

The following items remain **explicitly deferred** until after Gate 5 closure and owner architectural decisions (`OD-08`, `OD-09`):
- **`CICD-013`–`CICD-016` (Stages D & E):** Container registry (`ghcr.io`) digest/SBOM promotion, Cosign/SLSA provenance signing, production CD environments with Vault/KMS OIDC, and PostgreSQL PITR/RPO/RTO rollback drills.
- **Phase 4 (`V13+`):** Modular Monolith bounded-context PostgreSQL schemas (`auth`, `inventory`, `booking`, `loyalty`, `operations`), multi-property tables (`property`, `employee_property_assignment`), and Phase 4 hospitality aggregates. Opening Phase 4 requires separate roadmap authorization following this Gate 5 sign-off.

### 12.3 Formal Gate 5 Sign-Off Block

- **Milestone:** Milestone IdP (`IDP-T01`–`IDP-T14`) + CI/CD Foundation Stages A–C (`CICD-001`–`CICD-012`)
- **Recommendation:** **APPROVE GATE 5 — CLOSE MILESTONE IdP & AUTHORIZE PHASE 4 (`V13__*`) READINESS**
- **Prepared By:** Antigravity Engineering Agent (`2026-12-05`)
- **Approved By (Repository Owner / Lead Architect):** _________________________ *(Pending PR Merge & Owner Sign-Off)*

---

## Appendix A — Complete 19 Tier A + 4 Tier B Database & JPA Entity Contract Reference (`V1`–`V12`)

Milestone IdP enforces the Dual-Key Public UUIDv7 pattern (`ADR-0021`) across all **23 JPA entities** in PostgreSQL `16.6-alpine`. Internal `BIGINT` primary keys and foreign keys remain strictly internal for join performance and Phase 3 pessimistic locking, while external REST routes, DTOs, and frontend hooks exclusively use immutable RFC 9562 UUIDv7 `public_id` values generated by `UuidV7Generator` (`com.github.f4b6a3:uuid-creator:6.0.0`, `UuidCreator.getTimeOrderedEpoch()`) via `@EntityListeners(PublicIdEntityListener.class)`.

### A.1 Tier A Entities — External UUIDv7 `public_id` Required (`19` Entities)

| # | Table Name | JPA Entity Class | Internal PK | External `public_id` (`V11`–`V12`) | Primary Repository Lookup Methods | Phase 4 Schema Target (`V13+`) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `app_user` | `com.MyBooking.auth.domain.User` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByExternalIssuerAndExternalSubject`, `findByEmailIgnoreCase` | `auth` |
| 2 | `employee` | `com.MyBooking.employee.domain.Employee` | `BIGINT user_id` (`@MapsId`) | `UUID public_id NOT NULL UNIQUE` (independent of `app_user.public_id`!) | `findByPublicId`, `findByUserId`, `findByDepartment` | `operations` / `work` |
| 3 | `room` | `com.MyBooking.room.domain.Room` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByNumber`, `existsByPublicId` | `inventory` |
| 4 | `room_photo` | `com.MyBooking.room.domain.RoomPhoto` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByRoomId` | `inventory` |
| 5 | `equipment` | `com.MyBooking.room.domain.Equipment` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByRoomId` | `inventory` |
| 6 | `installation` | `com.MyBooking.installation.domain.Installation` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `existsByPublicId` | `inventory` |
| 7 | `reservation` | `com.MyBooking.reservation.domain.Reservation` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByPublicIdAndClientId`, `findByClientId` | `booking` |
| 8 | `feedback` | `com.MyBooking.feedback.domain.Feedback` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByPublicIdAndUserId` | `booking` |
| 9 | `feedback_reply` | `com.MyBooking.feedback.domain.FeedbackReply` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByFeedbackId` | `booking` |
| 10 | `event` | `com.MyBooking.event.domain.Event` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `existsByPublicId` | `booking` |
| 11 | `event_booking` | `com.MyBooking.event.domain.EventBooking` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByPublicIdAndClientId` | `booking` |
| 12 | `loyalty_account` | `com.MyBooking.loyalty.domain.LoyaltyAccount` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByUserId` | `loyalty` |
| 13 | `loyalty_transaction` | `com.MyBooking.loyalty.domain.LoyaltyTransaction` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByAccountId` | `loyalty` |
| 14 | `announcement` | `com.MyBooking.announcement.domain.Announcement` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByDepartment` | `operations` |
| 15 | `announcement_reply` | `com.MyBooking.announcement.domain.AnnouncementReply` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByAnnouncementId` | `operations` |
| 16 | `employee_task` | `com.MyBooking.employee.domain.EmployeeTask` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByPublicIdAndAssignedToId` | `operations` |
| 17 | `leave_request` | `com.MyBooking.employee.domain.LeaveRequest` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByPublicIdAndEmployeeId` | `operations` |
| 18 | `shift` | `com.MyBooking.employee.domain.Shift` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `findByEmployeeId` | `operations` |
| 19 | `training` | `com.MyBooking.employee.domain.Training` | `BIGINT id` | `UUID public_id NOT NULL UNIQUE` | `findByPublicId`, `existsByPublicId` | `operations` |

### A.2 Tier B Entities — Composite / Internal Join & Audit Tables (`4` Entities, Zero Surrogate `public_id`)

| # | Table Name | JPA Entity Class | External Identification Contract | Rationale for Tier B Classification |
| :--- | :--- | :--- | :--- | :--- |
| 1 | `employee_training` | `com.MyBooking.employee.domain.EmployeeTraining` | Composite `(employeePublicId, trainingPublicId)` | Pure many-to-many enrollment join table; addressed cleanly via its parent Tier A UUIDv7 pair. |
| 2 | `notification_preference` | `com.MyBooking.auth.domain.NotificationPreference` | Scoped `(userPublicId, notificationType)` | Caller-scoped preference keyed by semantic `notificationType` (`RESERVATION`, `FEEDBACK`); zero surrogate ID exposed (`NotificationPreferenceResponseDto`). |
| 3 | `room_status_update` | `com.MyBooking.room.domain.RoomStatusUpdate` | Append-only audit trail scoped by `roomPublicId` | Internal operational status history log; never addressed individually via REST path. |
| 4 | `event_notification` | `com.MyBooking.event.domain.EventNotification` | Scoped by `eventPublicId` / `eventBookingPublicId` | Internal notification dispatch record; zero public surrogate key needed. |

### A.3 UUIDv7 Security & Engineering Invariants (`UuidV7Generator`)
- **RFC 9562 Compliance:** `UuidCreator.getTimeOrderedEpoch()` sets version nibble `7` (`0111`) and RFC variant `10xx`, packing a 48-bit Unix millisecond timestamp + 74 bits of cryptographic randomness.
- **Immutability:** Every Tier A entity maps `@Column(name = "public_id", columnDefinition = "uuid", nullable = false, unique = true, updatable = false)` so Hibernate dirty-checking can never overwrite an assigned `publicId`.
- **Timestamp Trade-Off (`ADR-0021`):** Because UUIDv7's top 48 bits encode creation millisecond precision, `public_id` is **not** a secret capability token and never replaces server-side authorization; `created_at` remains the authoritative business timestamp.
- **Database-Enforced Uniqueness:** PostgreSQL `UNIQUE` indexes (`V12`) provide final uniqueness enforcement across multi-node restarts and clock rollbacks.

---

## Appendix B — Complete 18 Backend REST Controller Security & UUIDv7 Contract Reference

Every REST controller in `backend/src/main/java/com/MyBooking/` was audited and migrated in Workstream 4 (`IDP-T08` + `IDP-T09`) and verified automatically by `AllControllersUuidV7ContractAuditTest.java`. Zero controllers accept or return raw JPA entities, zero controllers expose internal `BIGINT` IDs, and every protected route enforces `@PreAuthorize` + `@AuthenticationPrincipal UserPrincipal`.

### B.1 Part 1 Controllers (`IDP-T08` — 9 Controllers)

| # | Controller | Base Route | Allowed Roles / PEP | External Identifier Contract | Anti-Oracle & DTO Hardening |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `AuthController` | `/api/auth` | `/me`, `/profile`, `/notification-preferences`: `CLIENT`/`EMPLOYEE`/`ADMIN`; `/users/**`: `ADMIN` | `UUID publicId` | Retired `/login`, `/register`, `/change-password`, `/reset-password`; narrow `UserResponseDto`, `ClientProfileUpdateDto`, `NotificationPreferenceResponseDto`; zero `password`/`externalSubject`/`id`. |
| 2 | `RoomController` | `/api/rooms` | `GET`: Public catalog; mutations: `ADMIN` / `EMPLOYEE` (status) | `UUID publicId`, `photoPublicId`, `equipmentPublicId` | Eliminated `@RequestBody Room` & `ResponseEntity<Room>`; narrow `RoomResponseDto`, `RoomUpdateRequestDto`, `RoomPhotoDto`, `EquipmentDto`. |
| 3 | `InstallationController` | `/api/installations` | `GET`: Public catalog; mutations: `ADMIN` | `UUID publicId` | Narrow installation DTOs; push-down availability queries preserve Phase 3 SQL performance. |
| 4 | `ClientReservationController` | `/api/client/reservations` | `ROLE_CLIENT` + ownership (`findByPublicIdAndClientId`) | `UUID publicId`, `roomPublicId` | Unowned peer UUID and nonexistent UUID return identical `404 Not Found` (`"Resource not found"`). |
| 5 | `EmployeeReservationController` | `/api/employee/reservations` | `ROLE_EMPLOYEE` (active) / `ROLE_ADMIN` + `HotelSecurityEvaluator` | `UUID publicId` | Strictly `GET`-only on BFF allowlist (`405` on mutations). |
| 6 | `AdminReservationController` | `/api/admin/reservations` | `ROLE_ADMIN` | `UUID publicId`, `clientPublicId`, `roomPublicId` | Full reservation administration scoped by server-verified `ADMIN` authority. |
| 7 | `FeedbackController` | `/api/feedback` | Authenticated caller + ownership on updates/deletes | `UUID publicId`, `reservationPublicId` | Narrow DTOs prevent spoofing `userPublicId` or altering other guests' feedback. |
| 8 | `FeedbackReplyController` | `/api/feedback-replies` | `ROLE_EMPLOYEE` (active) / `ROLE_ADMIN` | `UUID publicId`, `feedbackPublicId` | Server derives author from `@AuthenticationPrincipal UserPrincipal`. |
| 9 | `AdminFeedbackController` | `/api/admin/feedback` | `ROLE_ADMIN` | `UUID publicId` | Admin moderation and analytics endpoints isolated from `ROLE_CLIENT` (`403`). |

### B.2 Part 2 Controllers (`IDP-T09` — 9 Controllers)

| # | Controller | Base Route | Allowed Roles / PEP | External Identifier Contract | Anti-Oracle & DTO Hardening |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 10 | `EventController` | `/api/events` | `GET`: Public catalog; mutations: `ADMIN` | `UUID publicId`, `installationPublicId` | Pessimistic capacity locking preserved via internal `BIGINT` FK joins after UUIDv7 resolution. |
| 11 | `EventBookingController` | `/api/event-bookings` | Authenticated caller + ownership (`findByPublicIdAndClientId`) / `ADMIN` | `UUID publicId`, `eventPublicId` | Ownership-scoped queries return identical `404` on unowned vs. missing UUIDs. |
| 12 | `LoyaltyController` | `/api/loyalty` | Authenticated caller (`@AuthenticationPrincipal`) | `UUID publicId` (account & transaction) | Server resolves caller's own `LoyaltyAccount` from `principal.getId()`; balance & clawbacks strictly server-computed. |
| 13 | `AdminLoyaltyController` | `/api/admin/loyalty` | `ROLE_ADMIN` | `UUID userPublicId`, `accountPublicId` | Admin point adjustments audited; `ROLE_CLIENT` blocked (`403`). |
| 14 | `AnnouncementController` | `/api/announcements` | `ROLE_EMPLOYEE` (active + department PEP) / `ROLE_ADMIN` | `UUID publicId`, `replyPublicId` | `HotelSecurityEvaluator` enforces department visibility so cross-department announcements return `404`. |
| 15 | `EmployeeController` | `/api/employee` | `ROLE_EMPLOYEE` (active + `HotelSecurityEvaluator`) / `ROLE_ADMIN` | `UUID employeePublicId`, `taskPublicId`, `leavePublicId`, `shiftPublicId`, `trainingPublicId` | `INACTIVE` employees fail closed `403` in `JwtAuthenticationConverter`; composite `(employeePublicId, trainingPublicId)` for `EmployeeTraining`. |
| 16 | `AdminEmployeeController` | `/api/admin/employees` | `ROLE_ADMIN` | `UUID employeePublicId`, `userPublicId` | Binds `(externalIssuer, externalSubject)` cleanly without domain password storage. |
| 17 | `AnalyticsController` | `/api/admin/analytics` | `ROLE_ADMIN` | Aggregated USALI metrics (`ADR`, `RevPAR`, `Occupancy`) | Strictly `GET`-only on BFF allowlist (`405` on mutations); database-level aggregations preserved. |
| 18 | `AdminDashboardController` | `/api/admin/dashboard` | `ROLE_ADMIN` | Summary KPIs & UUIDv7 references | Strictly `GET`-only on BFF allowlist; `ROLE_CLIENT` blocked (`403`). |

---

## Appendix C — BFF Redis Keyspace Schema, Lua Fencing Contract & Environment Variable Matrix

### C.1 Complete BFF Redis Keyspace (`bff-redis`, ACL Scope `~bff:*`)

Every Redis key written by `nextjs-bff` lives strictly under the `bff:` namespace (enforced at the Redis server level by ACL rule `~bff:*`), never touches disk (`--save "" --appendonly no`), and carries an explicit TTL:

| Key Pattern | Data Type | TTL (`EX` / `PX`) | Encryption / Format | Purpose & Security Invariant |
| :--- | :--- | :--- | :--- | :--- |
| `bff:oidc_txn:{txnId}` | String (JSON) | `EX 300` (5m) | Plaintext ephemeral PKCE `state`, `nonce`, `codeVerifier`, `returnTo` (no tokens!) | Consumed atomically via **`GETDEL`** on `/api/auth/callback` (single-use anti-replay & login-CSRF binding). |
| `bff:session:{sid}` | String (JSON) | `EX min(1800, remainingUntilAbsolute)` | **Two-Operation AES-256-GCM Envelope** (`v`, `keyVersion`, `refreshVersion`, `wrapIv`, `wrappedDek`, `wrappedDekTag`, `payloadIv`, `ciphertext`, `payloadTag`, `idleExpiresAt`, `absoluteExpiresAt`) | Holds encrypted `accessToken`, `refreshToken`, `idToken`, `csrfSecret`, `sub`, `kcSid`; **zero plaintext JWTs**. |
| `bff:lock:refresh:{sid}` | String (UUID) | `PX 10000` (10s) | Unique `lockOwnerUuid` | Distributed refresh mutex acquired via `SET ... NX PX 10000`; released atomically only by owner via `REFRESH_COMMIT_AND_UNLOCK_LUA`. |
| `bff:idx:sub:{sub}` | Set | `EX 28800` (8h) | Set of active BFF `sid` strings | Secondary index enabling `sub`-only OIDC Back-Channel Logout & emergency single-user session kill without `KEYS *`. |
| `bff:idx:kcsid:{kcSid}` | Set | `EX 28800` (8h) | Set of active BFF `sid` strings | Secondary index enabling `sid`-only OIDC Back-Channel Logout for single-device revocation. |
| `bff:bcl:jti:{jti}` | String (`"1"`) | `EX 86400` (24h) | Replay marker | Atomic `SET ... NX EX 86400` deduplicating replayed OIDC Back-Channel `logout_token` deliveries. |

### C.2 Atomic Refresh Commit Lua Script (`REFRESH_COMMIT_AND_UNLOCK_LUA`) Return Semantics

| Return Code | Condition Inside Atomic Redis Lua Execution | BFF Worker Behavior |
| :--- | :--- | :--- |
| **`1`** | `GET lock == lockOwnerUuid` **AND** `EXISTS bff:session:{sid}` **AND** `cur.refreshVersion == expectedRefreshVersion` | New AES-256-GCM envelope (`refreshVersion + 1`) committed with bounded TTL and lock deleted atomically; caller & waiting contenders proceed with fresh `access_token`. |
| **`-1`** | Lock expired or owned by another worker (`GET lock != lockOwnerUuid`) | Stale worker aborts immediately without overwriting `bff:session:{sid}` and **without deleting the new owner's lock**. |
| **`-2`** | User logged out while refresh was in flight (`EXISTS bff:session:{sid} == 0`) | Lock deleted; logged-out session is **never resurrected**; caller receives `401 SESSION_EXPIRED`. |
| **`-3`** | Another worker already committed a newer generation (`cur.refreshVersion != expectedRefreshVersion`) | Stale worker aborts and deletes its own lock without clobbering the newer token pair. |

### C.3 Complete Environment Variable Matrix (Dev vs. E2E vs. Production)

| Variable | Local Host Dev (`.env` / `.env.local`) | Containerized E2E (`docker-compose.e2e.yml`) | Production (Fail-Closed Requirements) |
| :--- | :--- | :--- | :--- |
| `NODE_ENV` | `development` | `production` (standalone build) | `production` |
| `BFF_ALLOW_LOCAL_HTTP_E2E` | unset | `"true"` (strictly localhost-bounded) | **MUST BE UNSET** |
| `APP_BASE_URL` | `http://localhost:3000` | `http://localhost:3000` | `https://app.mybooking.example` (`https://` mandatory) |
| `BACKEND_INTERNAL_BASE_URL` | `http://127.0.0.1:8081` | `http://spring-backend:8080` | `http(s)://spring-backend:8080` (internal `bff_backend_net`) |
| `OIDC_ISSUER` | `http://127.0.0.1:8180/realms/mybooking` | `http://127.0.0.1:8180/realms/mybooking` | `https://auth.mybooking.example/realms/mybooking` (`https://` mandatory) |
| `OIDC_INTERNAL_BASE_URL` | unset (defaults to `OIDC_ISSUER`) | `http://keycloak:8080/realms/mybooking` | Internal `bff_idp_net` Keycloak URL |
| `KC_CLIENT_ID` | `mybooking-bff` | `mybooking-bff` | `mybooking-bff` |
| `KC_CLIENT_SECRET_BFF` | `dev_only_...` | `e2e_synthetic_...` | High-entropy Vault/KMS secret (rejects `dev_only_*`) |
| `OIDC_TXN_SECRET` | `dev_only_...` (>=32B) | `e2e_synthetic_...` (>=32B) | 32-byte random Vault/KMS secret (rejects `dev_only_*`) |
| `BFF_MASTER_KEK_JSON` | `{"activeKeyId":"v1","keys":{"v1":"AAAA..."}}` | `{"activeKeyId":"v1","keys":{"v1":"BAQE..."}}` | KMS/Vault keyring with random 32-byte canonical base64 keys (rejects all-zero) |
| `REDIS_URL` | `redis://bff_app:...@127.0.0.1:6380/0` | `redis://bff_app:...@bff-redis:6379/0` | `rediss://bff_app:...@<redis-host>:6379/0` (`rediss://` mandatory over non-private hops) |
| `KC_SSL_REQUIRED` | `external` | `external` | `ALL` |
| `KC_IMPORT_DEV_USERS` | `true` | `true` | **`false`** (zero dev seed users in prod!) |
| `APP_SECURITY_ISSUER_URI` | `http://127.0.0.1:8180/realms/mybooking` | `http://127.0.0.1:8180/realms/mybooking` | `https://auth.mybooking.example/realms/mybooking` |
| `APP_SECURITY_JWK_SET_URI` | `http://127.0.0.1:8180/.../certs` | `http://kc-jwks-edge:8080/.../certs` | `https://auth.mybooking.example/.../certs` |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | `http://localhost:3000` | Explicit production origin(s) only (zero `*`) |
| `APP_DEFAULT_PROPERTY_ID` | `1` | `1` | Replaced by Phase 4 `employee_property_assignment` (`V13+`) |

---

## Appendix D — Reproducible Verification Command Playbook & Architecture Decision Ledger

### D.1 Copy-Paste Verification Playbook

Every claim in this Sign-Off Report can be independently reproduced locally or in GitHub Actions using these exact commands:

```bash
# 1. Backend Unit & Security Suite (1,253 tests including IdpThreatModelVerificationTest)
JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw -B -pl backend test

# 2. Backend PostgreSQL 16.6-alpine Flyway V1-V12 & 23-Entity Validation (*IT)
JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw -B -pl backend failsafe:integration-test failsafe:verify

# 3. Frontend BFF Unit, Proxy, Cutover & Static Audit Suite (112 tests) + Typecheck + Lint + Prod Build
npm --prefix frontend run test
npm --prefix frontend run typecheck
npm --prefix frontend run lint
npm --prefix frontend run build

# 4. Static 5-Network Compose, Redis & Keycloak Realm Policy Linter (+5 Negative Self-Tests)
./scripts/ci/lint-infra-policy.sh --run-self-tests

# 5. Dockerfile Lint (Hadolint v2.12.0)
docker run --rm -i ghcr.io/hadolint/hadolint:v2.12.0 < backend/Dockerfile
docker run --rm -i ghcr.io/hadolint/hadolint:v2.12.0 < frontend/Dockerfile

# 6. Security Exception Registry Validator (+5 Negative Self-Tests) & SCA Policy Evaluator (+Self-Tests)
python3 scripts/ci/validate-security-exceptions.py --run-self-tests
python3 scripts/ci/evaluate-trivy-sca.py --run-self-tests

# 7. Build Multi-Stage Production Images & Run Two-Pass Trivy Image Scan
docker compose -f docker-compose.yml -f docker-compose.e2e.yml build
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock:ro -v /tmp:/out aquasec/trivy:0.58.2 \
  image --scanners vuln --severity CRITICAL,HIGH,MEDIUM --format json --output /out/trivy-image-bff-full.json --exit-code 0 mybooking-bff:e2e
python3 scripts/ci/evaluate-trivy-sca.py --report /tmp/trivy-image-bff-full.json
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock:ro -v /tmp:/out aquasec/trivy:0.58.2 \
  image --pkg-types os --scanners vuln --severity CRITICAL,HIGH,MEDIUM --format json --output /out/trivy-image-backend-os.json --exit-code 0 mybooking-backend:e2e
python3 scripts/ci/evaluate-trivy-sca.py --report /tmp/trivy-image-backend-os.json

# 8. Boot Full 5-Network E2E Stack, Verify Live Isolation, Run Playwright T-01..T-13 & Artifact Hygiene Proof
docker compose -f docker-compose.yml -f docker-compose.e2e.yml up -d --wait
./scripts/ci/verify-network-isolation.sh
npm --prefix e2e run test:security
npm --prefix e2e run inspect:artifacts
npm --prefix e2e run test:artifact-hygiene
docker compose -f docker-compose.yml -f docker-compose.e2e.yml down -v
```

### D.2 Architecture Decision & Security Standard Alignment Ledger

| Reference ID | Decision / Standard | How Milestone IdP Satisfies It |
| :--- | :--- | :--- |
| **`ADR-0003`** | Zero-Trust Spring Security Resource Server | `NimbusJwtDecoder` (`RS256`-only), `@AuthenticationPrincipal UserPrincipal`, zero `X-User-Id` trust, zero symmetric `JwtService`. |
| **`ADR-0004`** | Next.js OIDC BFF & Zero Browser Tokens | Encrypted Redis RAM-only sessions (`bm_session` / `__Host-bm_session`), two-operation AES-256-GCM envelope encryption, `X-CSRF-Token`, zero `localStorage` tokens. |
| **`ADR-0016`** | Self-Hosted Keycloak `26.4.0` Identity Provider | Realm-as-code (`mybooking`), mandatory PKCE `S256`, single-use refresh tokens, Back-Channel Logout, dedicated `keycloak-db` on internal `kc_db_net`. |
| **`ADR-0017`** | Domain Authorization & Multi-Tenancy Readiness | Authoritative domain roles & `EmployeeStatus.ACTIVE` in `app-db`, `HotelSecurityEvaluator` PEP, `TenantContextResolver` ready for Phase 4 `V13+` `employee_property_assignment`. |
| **`ADR-0021`** | Dual-Key Public UUIDv7 Anti-Enumeration Pattern | RFC 9562 UUIDv7 `public_id` across all 19 Tier A entities (`V11`–`V12`), internal `BIGINT` PKs/FKs preserved for joins/locking, `400` on integer probes, anti-oracle `404` parity. |
| **`SEC-IAM-006`** | 5-Network Logical Infrastructure Segmentation | `kc_db_net`, `bff_idp_net`, `bff_redis_net`, `backend_db_net`, `bff_backend_net` enforced statically (`CICD-010`) and live (`IDP-T13` / `CICD-012`). |
| **`OWASP ASVS 5.0 L2` & `API Top 10 (2023)`** | Authentication, Session, BOLA, BFLA, Mass Assignment (`API3`), SSRF (`API7`) | Verified 1:1 across `T-01`–`T-13` automated suites and live drills with zero open High/Critical findings. |

---

## Appendix E — Deep-Dive Wire-Level Sequence Diagrams & Protocol Walkthroughs

This appendix documents the exact wire-level request/response headers, cryptographic operations, Redis commands, and failure branches for the five core security flows in Milestone IdP. Every flow below was verified both by automated integration/E2E suites and by live execution against the 7-container Compose stack.

### E.1 Flow 1 — Browser PKCE (`S256`) Login, AES-256-GCM Session Creation & Case 2 JIT Provisioning

```text
Browser                    nextjs-bff (:3000)             bff-redis (:6379)           keycloak (:8080)           spring-backend (:8080)
  │                               │                               │                           │                             │
  │ 1. GET /api/auth/login        │                               │                           │                             │
  │    ?returnTo=/rooms           │                               │                           │                             │
  ├──────────────────────────────►│                               │                           │                             │
  │                               │ 2. sanitizeReturnTo("/rooms") │                           │                             │
  │                               │    gen random txnId (32B),    │                           │                             │
  │                               │    state (32B), nonce (32B),  │                           │                             │
  │                               │    codeVerifier (32B)         │                           │                             │
  │                               │    codeChallenge = S256(v)    │                           │                             │
  │                               │                               │                           │                             │
  │                               │ 3. SET bff:oidc_txn:{txnId}   │                           │                             │
  │                               │    {state,nonce,verifier,ret} │                           │                             │
  │                               │    EX 300                     │                           │                             │
  │                               ├──────────────────────────────►│                           │                             │
  │                               │◄────────────────────── OK ────┤                           │                             │
  │                               │                               │                           │                             │
  │ 4. 302 Found                  │                               │                           │                             │
  │    Location: KC /auth?...     │                               │                           │                             │
  │      &code_challenge=...      │                               │                           │                             │
  │      &code_challenge_method=S256                              │                           │                             │
  │    Set-Cookie: __Host-oidc_txn│                               │                           │                             │
  │      =HMAC(txnId); HttpOnly;  │                               │                           │                             │
  │      SameSite=Lax; Path=/     │                               │                           │                             │
  │◄──────────────────────────────┤                               │                           │                             │
  │                               │                               │                           │                             │
  │ 5. User authenticates at KC   │                               │                           │                             │
  ├───────────────────────────────┼───────────────────────────────┼──────────────────────────►│                             │
  │◄── 302 /api/auth/callback?code=...&state=... ─────────────────┼───────────────────────────┤                             │
  │                               │                               │                           │                             │
  │ 6. GET /api/auth/callback     │                               │                           │                             │
  │    Cookie: __Host-oidc_txn    │                               │                           │                             │
  ├──────────────────────────────►│                               │                           │                             │
  │                               │ 7. Verify HMAC(oidc_txn)      │                           │                             │
  │                               │    GETDEL bff:oidc_txn:{txnId}│ (atomic single-use!)      │                             │
  │                               ├──────────────────────────────►│                           │                             │
  │                               │◄── {state,nonce,verifier,ret}─┤                           │                             │
  │                               │ 8. Verify state === expected  │                           │                             │
  │                               │                               │                           │                             │
  │                               │ 9. POST /protocol/openid-connect/token (over bff_idp_net) │                             │
  │                               │    code + code_verifier + client_secret                   │                             │
  │                               ├───────────────────────────────┼──────────────────────────►│                             │
  │                               │◄── {access_token, refresh_token, id_token} (RS256) ───────┤                             │
  │                               │                               │                           │                             │
  │                               │ 10. Verify RS256 id_token     │                           │                             │
  │                               │     (iss, aud=mybooking-bff,  │                           │                             │
  │                               │      nonce === expected)      │                           │                             │
  │                               │ 11. Mint fresh 256-bit sid    │                           │                             │
  │                               │     + 32B csrfSecret          │                           │                             │
  │                               │     Seal AES-256-GCM envelope │                           │                             │
  │                               │     (DEK wrapped under KEK v1)│                           │                             │
  │                               │                               │                           │                             │
  │                               │ 12. SET bff:session:{sid}     │                           │                             │
  │                               │       EX 1800                 │                           │                             │
  │                               │     SADD bff:idx:sub:{sub} sid│                           │                             │
  │                               │     SADD bff:idx:kcsid:{ks}   │                           │                             │
  │                               ├──────────────────────────────►│                           │                             │
  │                               │◄────────────────────── OK ────┤                           │                             │
  │                               │                               │                           │                             │
  │ 13. 302 Location: /rooms      │                               │                           │                             │
  │     Set-Cookie: __Host-oidc_txn=; Max-Age=0                   │                           │                             │
  │     Set-Cookie: __Host-bm_session={sid}; HttpOnly; Secure;    │                           │                             │
  │       SameSite=Lax; Path=/; Max-Age=28800                     │                           │                             │
  │◄──────────────────────────────┤                               │                           │                             │
  │                               │                               │                           │                             │
  │ 14. GET /api/auth/session     │                               │                           │                             │
  │     Cookie: __Host-bm_session │                               │                           │                             │
  ├──────────────────────────────►│ ──► Open envelope, compute    │                           │                             │
  │◄── 200 {authenticated:true,   │     csrfToken=HMAC(secret,sid)│                           │                             │
  │         csrfToken} (no-store) │                               │                           │                             │
  │                               │                               │                           │                             │
  │ 15. GET /api/bff/auth/me      │                               │                           │                             │
  │     Cookie: __Host-bm_session │                               │                           │                             │
  ├──────────────────────────────►│ 16. Scrub browser headers     │                           │                             │
  │                               │     Attach Bearer <access_tok>│                           │                             │
  │                               │     GET /api/auth/me (over bff_backend_net)               │                             │
  │                               ├───────────────────────────────┼───────────────────────────┼────────────────────────────►│
  │                               │                               │                           │ 17. NimbusJwtDecoder (RS256)│
  │                               │                               │                           │     Validate iss/aud/azp/exp│
  │                               │                               │                           │     Case 2 JIT (CLIENT only)│
  │                               │                               │                           │     Create User + Loyalty   │
  │                               │◄── 200 UserResponseDto (UUIDv7 publicId, zero BIGINT id) ─┼─────────────────────────────┤
  │◄── 200 UserResponseDto ───────┤                               │                           │                             │
  │    Cache-Control: no-store    │                               │                           │                             │
  │    X-Request-Id: <uuid>       │                               │                           │                             │
```

**Security Invariants Verified Across Flow 1:**
- The browser **never** observes `code_verifier`, `client_secret`, `access_token`, `refresh_token`, or `id_token`.
- Pre-planted session cookies are ignored because step 11 always mints a brand-new 256-bit `sid`.
- Replaying step 6 fails closed because step 7 uses atomic `GETDEL`.
- Concurrent first-login calls to step 15 (`/api/bff/auth/me` + `/api/bff/loyalty/account`) recover cleanly from `DataIntegrityViolationException` outside `@Transactional(REQUIRES_NEW)` in `JwtAuthenticationConverter`.

---

### E.2 Flow 2 — Authenticated Mutating Request (`POST /api/bff/client/reservations`) Through 7-Step Proxy Pipeline

```text
Browser                    nextjs-bff (proxy-handler.ts)                    spring-backend (:8080)
  │                                     │                                             │
  │ POST /api/bff/client/reservations   │                                             │
  │ Origin: https://app.mybooking.ex    │                                             │
  │ Cookie: __Host-bm_session={sid}     │                                             │
  │ X-CSRF-Token: <in-memory HMAC>      │                                             │
  │ Content-Type: application/json      │                                             │
  │ Body: { roomPublicId: "<UUIDv7>",   │                                             │
  │         checkIn, checkOut, guests } │                                             │
  ├────────────────────────────────────►│                                             │
  │                                     │ [Step 1] proxy-allowlist.ts:                │
  │                                     │   - Reject .., %2e, \, @, //, ctrl chars    │
  │                                     │   - Match prefix #8 /api/client/reservations│
  │                                     │   - Verify POST in allowedMethods           │
  │                                     │ [Step 2] session-store.ts:                  │
  │                                     │   - Read & AES-256-GCM open bff:session:sid │
  │                                     │   - Verify idleExpiresAt & absoluteExpiresAt│
  │                                     │ [Step 3] csrf.ts:                           │
  │                                     │   - Verify Origin === APP_PUBLIC_ORIGIN     │
  │                                     │   - timingSafeEqual(X-CSRF-Token, HMAC)     │
  │                                     │ [Step 4] refresh-mutex.ts:                  │
  │                                     │   - If exp <= 30s -> acquire 10s Redis lock │
  │                                     │ [Step 5] proxy-headers.ts:                  │
  │                                     │   - Verify body <= 65,536 bytes (else 413)  │
  │                                     │   - Strip Cookie, Authorization, Host, XFF  │
  │                                     │   - Inject Bearer <accessToken>, X-Req-Id   │
  │                                     │ [Step 6] fetch(BACKEND_INTERNAL_BASE_URL,   │
  │                                     │          redirect: "manual")                │
  │                                     ├────────────────────────────────────────────►│
  │                                     │                                             │ NimbusJwtDecoder (RS256)
  │                                     │                                             │ UserPrincipal (Case 1 DB)
  │                                     │                                             │ @PreAuthorize ROLE_CLIENT
  │                                     │                                             │ RoomRepository.findByPublicId
  │                                     │                                             │ Overlap lock & persist
  │                                     │◄── 201 Created ReservationResponseDto ──────┤
  │                                     │    (UUIDv7 publicId, zero internal BIGINT)  │
  │                                     │ [Step 7] Strip Set-Cookie, force no-store   │
  │◄── 201 Created + X-Request-Id ──────┤                                             │
```

---

### E.3 Flow 3 — 10-Tab Concurrent Token Expiry Storm (`refresh-mutex.ts` + `REFRESH_COMMIT_AND_UNLOCK_LUA`)

```text
10 Parallel BFF Requests (all see accessToken expiring in <= 30s, refreshVersion = 4)
  │
  ├─► Worker 1: SET bff:lock:refresh:{sid} <uuid-1> NX PX 10000 ──► OK (ACQUIRED LOCK!)
  │     │
  │     ├─► Double-check GET bff:session:{sid} (still refreshVersion == 4)
  │     ├─► POST keycloak /token (grant_type=refresh_token, connect=1s, read=3s, 0 retries)
  │     │     └─► Receives fresh {access_token_5, refresh_token_5}
  │     ├─► Local safeguard: assert elapsed < 8,000ms
  │     ├─► Seal new AES-256-GCM envelope (refreshVersion = 5, fresh DEK & IVs, new AADs)
  │     └─► EVAL REFRESH_COMMIT_AND_UNLOCK_LUA:
  │           1. GET lock == <uuid-1>?          (NO -> return -1, abort without deleting lock!)
  │           2. EXISTS bff:session:{sid} == 1? (NO -> DEL lock, return -2, never resurrect!)
  │           3. cur.refreshVersion == 4?       (NO -> DEL lock, return -3, fence stale write!)
  │           4. SET bff:session:{sid} <new_blob> EX min(1800, remainingUntilAbsolute)
  │           5. DEL bff:lock:refresh:{sid}
  │           6. return 1 (ATOMIC SUCCESS!)
  │
  └─► Workers 2..10: SET bff:lock:refresh:{sid} <uuid-k> NX PX 10000 ──► NIL (CONTENDERS)
        │
        └─► Poll GET bff:session:{sid} every 100ms (up to 4,000ms):
              ├─► Session deleted (logout / invalid_grant) ──► 401 SESSION_EXPIRED
              ├─► refreshVersion > 4 detected ───────────────► Open fresh envelope, use access_token_5 -> 200 OK!
              └─► 4,000ms elapsed without update ────────────► 503 Service Unavailable
```

---

### E.4 Flow 4 — Admin-Initiated OIDC Back-Channel Logout

```text
Keycloak Admin ("Logout all" / User Revocation)
  │
  │ POST http://nextjs-bff:3000/api/auth/backchannel-logout (over bff_idp_net)
  │ Content-Type: application/x-www-form-urlencoded
  │ Body: logout_token=<RS256-signed JWT>
  ▼
nextjs-bff (backchannel-logout.ts)
  ├─► 1. Parse logout_token; verify RS256 signature via Keycloak JWKS
  ├─► 2. Validate iss, aud="mybooking-bff", events[".../backchannel-logout"],
  │      no `nonce` claim, non-empty `jti`, valid `iat`, and (`sid` OR `sub` present)
  │      (Any failure -> 400 Bad Request)
  ├─► 3. Atomic replay dedupe: SET bff:bcl:jti:{jti} 1 NX EX 86400
  │      (Duplicate jti -> idempotent 200 OK)
  ├─► 4. Resolve BFF sids via SMEMBERS bff:idx:kcsid:{sid} and/or SMEMBERS bff:idx:sub:{sub}
  ├─► 5. DEL bff:session:{bffSid}, DEL bff:lock:refresh:{bffSid}, clean index sets
  │      (Redis unavailable -> 503 Service Unavailable so Keycloak retries/alerts)
  └─► 6. Return 200 OK (Cache-Control: no-store)
```

---

### E.5 Flow 5 — Case 3 Email-Collision Fail-Closed vs. Controlled Legacy Migration

```text
Scenario A (Runtime Unlinked Email Collision — BLOCKED):
  Legacy app_user row: { id: 2, email: "employee@example.com", role: EMPLOYEE, external_issuer: NULL, external_subject: NULL }
  Incoming RS256 JWT:  { iss: ".../mybooking", sub: "0000-...-0002", email: "employee@example.com", email_verified: true }
    ├─► Case 1 lookup (iss, sub) -> EMPTY
    ├─► Case 3 lookup lower(email) -> MATCH FOUND!
    └─► ABORT: Throw AccountLinkConflictException (403 Forbidden) + log SECURITY_AUDIT [CASE_3_EMAIL_COLLISION]
        Database row remains UNCHANGED (external_issuer=NULL, external_subject=NULL).

Scenario B (Controlled Admin Migration — ALLOWED):
  Offline migration tool / verified admin procedure:
    1. Creates/verifies Keycloak user with requiredActions: ["VERIFY_EMAIL", "UPDATE_PASSWORD"].
    2. Atomically updates app_user:
       SET external_issuer = :iss, external_subject = :sub, auth_migrated_at = clock_timestamp(), password = NULL
       (validated by V10 chk_app_user_external_identity_pair & uq_app_user_external_identity).
    3. Next login hits Case 1 lookup (iss, sub) -> MATCH FOUND -> UserPrincipal resolved cleanly (200 OK)!
```

---

## Appendix F — Complete Backend Security Test Suite Inventory & Repository File Ledger

### F.1 Backend Security & Migration Test Suites (`1,253` Total Backend Tests)

| # | Test Class | Package | Threats Covered | Key Assertions & Mechanics |
| :--- | :--- | :--- | :--- | :--- |
| 1 | `UuidV7GeneratorTest` | `com.MyBooking.common.domain` | `T-07` | Verifies RFC 9562 version `7` / variant `10xx`, multi-threaded concurrent uniqueness, time ordering, and clock-rollback resilience via `uuid-creator:6.0.0`. |
| 2 | `FlywayPostgresValidationIntegrationTest` (`*IT`) | `com.MyBooking.migration` | `T-07`, `CICD-006`, `CICD-011` | Boots real Testcontainers `postgres:16.6-alpine`, executes Flyway `V1`–`V12` cleanly on empty & populated schemas, verifies Hibernate `ddl-auto: validate` across all **23 JPA entities** (`19` Tier A + `4` Tier B), and confirms `UNIQUE` constraint enforcement on `public_id`. |
| 3 | `AudienceValidatorTest` | `com.MyBooking.common.security` | `T-10` | Unit-tests `AudienceValidator` & `AuthorizedPartyAndTypeValidator`: accepts `aud="mybooking-api"` + `azp="mybooking-bff"` with zero `events`; rejects missing audience, ID tokens (`aud="mybooking-bff"`), `logout_token` (`events`), wrong `azp`, and blank `sub`. |
| 4 | `JwksRotationAndAlgorithmSecurityTest` | `com.MyBooking.common.security` | `T-09`, `T-10` | Uses local MockWebServer JWKS serving RSA `kid-1`, rotating to `kid-2`, and simulating JWKS outage/timeout: proves `alg: none`, `HS256` (signed with public RSA key bytes!), and `ES256` all fail `401`; proves `kid-1` → `kid-2` seamless rotation, unknown `kid-3` `401` when JWKS responds, unknown `kid-4` `401` when JWKS times out, and cached `kid-2` survival during brief JWKS outage. |
| 5 | `FailFastSecretStartupTest` | `com.MyBooking.common.security` | `T-11` | Uses `ApplicationContextRunner` on production `SecurityConfig`: proves startup fails fast (`IllegalStateException`) if `APP_SECURITY_ISSUER_URI` or `APP_SECURITY_JWK_SET_URI` is unset, loads `NimbusJwtDecoder` cleanly when configured, and confirms `TestSecurityConfig` is absent from production context. |
| 6 | `UserPrincipalTest` | `com.MyBooking.common.security` | `T-06`, `T-08` | Verifies immutable `UserPrincipal` contract (`id`, `publicId`, `email`, `role`, `department`, `activeEmployee`, `assignedPropertyIds`) and Spring Security granted authority mapping. |
| 7 | `JwtAuthenticationConverterTest` | `com.MyBooking.common.security` | `T-01`, `T-08` | Verifies Case 1 `(iss, sub)` resolution, `enabled=false` → `403`, `INACTIVE` employee → `403`, Case 2 Client-only JIT (filtering Keycloak default roles), Case 3 email-collision fail-closed (`AccountLinkConflictException` even with `email_verified=true`), `email_verified=false` denial, and `ROLE_ADMIN`/`ROLE_EMPLOYEE` JIT denial. |
| 8 | `HotelSecurityEvaluatorTest` | `com.MyBooking.common.security` | `T-06`, `T-08`, `T-12` | Unit-tests centralized PEP rules: active-employee requirement, department isolation, ownership scoping, and single-property `assignedPropertyIds` validation. |
| 9 | `SecurityIntegrationTest` | `com.MyBooking.common.security` | `T-01`, `T-06`, `T-11`, `T-12` | Full `@SpringBootTest` + `MockMvc` integration tests verifying `401` `WWW-Authenticate: Bearer` RFC 7807 Problem Details, `403` JSON responses, role boundaries across client/employee/admin routes, and `/api/auth/me` contract. |
| 10 | `AllControllersUuidV7ContractAuditTest` | `com.MyBooking.common.security` | `T-07`, `T-12` | Reflection-based structural audit across all **18 REST controllers** asserting zero raw `@Entity` types in `@RequestBody` or return types and zero `Long` path variables on Tier A external resource routes. |
| 11 | `CorsConfigTest` | `com.MyBooking.common.config` | `T-04`, `T-11` | Verifies `CorsConfig` rejects wildcard `*` origins, honors explicit `APP_CORS_ALLOWED_ORIGINS`, and fails closed when configured with unsafe wildcards. |
| 12 | `IdpThreatModelVerificationTest` | `com.MyBooking.common.security` | `T-01`, `T-06`, `T-07`, `T-08`, `T-11`, `T-12` | 11 end-to-end Spring MVC + JPA adversarial tests mapped 1:1 to `T-01`, `T-06`/`T-08`, `T-07`, `T-11` (including `target/classes` packaging check), and `T-12` (mass-assignment invariance on `PUT /api/auth/profile`). |

### F.2 Repository File Ownership & Delivery Ledger

| Layer | Key Files Delivered / Hardened |
| :--- | :--- |
| **Infrastructure & Containers** | `docker-compose.yml`, `docker-compose.e2e.yml`, `.env.example`, `.dockerignore`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/.dockerignore`, `infra/e2e/kc-jwks-edge.conf`, `infra/keycloak/realm-mybooking.json`, `infra/keycloak/realm-mybooking-dev-users.json`, `infra/keycloak/kc-init-and-start.sh` |
| **Database Migrations** | `backend/src/main/resources/db/migration/V9__*.sql`, `V10__*.sql`, `V11__*.sql`, `V12__*.sql` |
| **Backend Identity & Security** | `SecurityConfig.java`, `AudienceValidator.java`, `AuthorizedPartyAndTypeValidator.java`, `UserPrincipal.java`, `JwtAuthenticationConverter.java`, `IdentityProvisioningService.java`, `TenantContextResolver.java`, `HotelSecurityEvaluator.java`, `AccountLinkConflictException.java`, `CorsConfig.java`, `UuidV7Generator.java`, `PublicIdentifiable.java`, `PublicIdEntityListener.java` |
| **Next.js BFF Core & Proxy (`"server-only"`)** | `frontend/lib/bff/{config,crypto,redis,session-store,oidc,backchannel-logout,proxy-allowlist,proxy-headers,csrf,refresh-mutex,proxy-handler}.ts`, `frontend/app/api/auth/{login,callback,session,logout,backchannel-logout}/route.ts`, `frontend/app/api/bff/auth/me/route.ts`, `frontend/app/api/bff/[...path]/route.ts` |
| **Frontend UI Cutover** | `frontend/components/auth-provider.tsx`, `frontend/lib/csrf-memory.ts`, `frontend/lib/api.ts`, `frontend/lib/api-hooks.ts`, `frontend/next.config.mjs`, and 22 migrated client/employee/admin views |
| **E2E & Security Automation** | `e2e/{package.json,package-lock.json,playwright.config.ts,.gitignore}`, `e2e/tests/{idp-security,artifact-hygiene-negative}.spec.ts`, `scripts/ci/{lint-infra-policy.sh,verify-network-isolation.sh,inspect-e2e-artifacts.mjs,run-artifact-hygiene-negative-test.mjs,evaluate-trivy-sca.py,validate-security-exceptions.py,evaluate-sarif.py}` |
| **CI/CD Workflows & Governance** | `.github/workflows/{ci-pr.yml,stage-c-main.yml,codeql-reusable.yml,codeql-main.yml}`, `.github/CODEOWNERS`, `.github/dependabot.yml`, `docs/security/exceptions/` |
| **Operational Docs & Sign-Off** | `docs/runbooks/idp-operations.md`, `docs/signoff-reports/milestone-idp-signoff-report.md`, `docs/roadmap/15-phase-roadmap.md` |

---

## Appendix G — Complete CI/CD Foundation (CICD-001–CICD-012) Verification Ledger & Engineering Post-Mortem

### G.1 Card-by-Card CI/CD Foundation Verification Ledger (`CICD-001` through `CICD-012`)

| Card ID | Title | Key Artifacts Implemented | Positive & Negative Verification Proof |
| :--- | :--- | :--- | :--- |
| **`CICD-001`** | Frontend Lockfile & Deterministic Build Validation | `frontend/package-lock.json` (zero `"latest"` deps), `npm ci`, `typecheck`, `lint`, `build` scripts | Deterministic `npm --prefix frontend ci`, `tsc --noEmit` (`0` errors), `eslint` (`0` errors), `next build` (`38` static + `7` dynamic routes). |
| **`CICD-002`** | Backend Spring Boot `3.5.7` Alignment & Surefire/Failsafe Split | `backend/pom.xml` (`maven-surefire-plugin` `*Test` vs `maven-failsafe-plugin` `*IT` with `failIfNoTests=true`), Testcontainers PG `16.6` | `./mvnw -B -pl backend test` (`1,253` tests) cleanly separated from `./mvnw -B -pl backend verify` (`*IT`); zero-test negative probe (`-Dit.test=NonExistentIT`) fails closed! |
| **`CICD-003`** | Local Artifact Hygiene & GitHub Security Baseline | `.gitignore` hygiene, GitHub `main` branch protection, Push Protection, Secret Scanning, read-only `GITHUB_TOKEN` default | Verified no `.env` or dump artifacts tracked; `main` enforces `ci-required-gate`. |
| **`CICD-004`** | PR Workflow Skeleton, `merge_group` & Stable `ci-required-gate` | `.github/workflows/ci-pr.yml` (`changes` internal path classifier + fail-closed `ci-required-gate`) | `docs/**`-only PRs pass without stalling; `merge_group` runs all scoped checks; unexpected skip or cancellation fails `ci-required-gate`. |
| **`CICD-005`** | Fast PR Gates & Fork Isolation | `secret-scan` (Gitleaks always-on), `backend-fast`, `frontend-fast`, strict `permissions: { contents: read }` | Never uses `pull_request_target`; Gitleaks caught a real synthetic static JWT in `IDP-T10` test fixtures (fixed via runtime base64url JWT builder). |
| **`CICD-006`** | PostgreSQL `16.6-alpine` Testcontainers Migration Gate | `backend-pg-migration` job in `ci-pr.yml` + Failsafe zero-test fail-closed guard | Proves Failsafe fails on `NonExistentIT`, then runs real PostgreSQL `16.6-alpine` Flyway migrations + `ddl-auto: validate`. |
| **`CICD-007`** | Two-Pass Trivy Filesystem SCA & Dependabot | `sca-dependency-scan` job (`aquasec/trivy:0.58.2 fs`), `scripts/ci/evaluate-trivy-sca.py`, `.github/dependabot.yml` | Pass 1 archives `CRITICAL,HIGH,MEDIUM` JSON (7d); Pass 2 enforces zero unapproved fixable `CRITICAL`/`HIGH` + runs negative self-tests. |
| **`CICD-008`** | Machine-Readable Security Exception Registry & `CODEOWNERS` | `docs/security/exceptions/`, `.github/CODEOWNERS`, `scripts/ci/validate-security-exceptions.py`, `security-exception-lint` job | Enforces JSON schema, mandatory expiry SLA, justification, and protected-PR `CODEOWNERS` review (5 negative self-tests pass). |
| **`CICD-009`** | Read-Only PR CodeQL SAST & Trusted `main` SARIF Publishing | `.github/workflows/codeql-reusable.yml`, `.github/workflows/codeql-main.yml`, `scripts/ci/evaluate-sarif.py` | PR analysis runs strictly with `contents: read` (zero `upload-sarif`); blocks merge on unapproved `>= 7.0` findings; `main` publishes SARIF safely. |
| **`CICD-010`** | Static Container, 5-Network Compose & Keycloak Realm Lint | `scripts/ci/lint-infra-policy.sh`, `container-config-lint` job (`Hadolint v2.12.0` + 5 negative self-tests) | Rejects ROPC enablement, wildcard `redirectUris`, `id.token.claim=true`, Redis `--appendonly yes`, and 5-network violations. |
| **`CICD-011`** | Incremental IdP `V9`–`V12` PostgreSQL Migration Gate | `FlywayPostgresValidationIntegrationTest` covering `V1`–`V12` + 23 JPA entities (`19` Tier A + `4` Tier B) | Green on every backend/infra PR in `backend-pg-migration`. |
| **`CICD-012`** | 5-Network `compose-e2e-security` Gate, Two-Pass `trivy image` & `stage-c-main.yml` | `compose-e2e-security` in `ci-pr.yml`, `.github/workflows/stage-c-main.yml`, hardened Dockerfiles, `7`-day retention | Live GitHub Actions `ubuntu-latest` proof on PR #15 (`603254f`) + post-merge `stage-c-main.yml` + `0 / 2` synthetic marker negative proof. |

---

### G.2 Engineering Post-Mortem: Real Bugs & Security Gaps Caught Before Production

Our multi-layered testing strategy (static CI linters, Gitleaks, Trivy, live manual smoke tests, live Playwright E2E, and negative artifact hygiene testing) proved its worth by catching **six real bugs before they ever reached production**:

1. **Gitleaks Caught Static Test JWT Strings (`IDP-T10`):**
   - *Symptom:* `secret-scan` flagged a hardcoded test placeholder `"eyJhbGciOiJSUzI1NiJ9.id.sig"` in `session-store.test.ts` as `generic-api-key`.
   - *Root Cause:* High-entropy JWT-shaped literals in source files are indistinguishable from leaked tokens to static secret scanners.
   - *Fix & Standard Established:* Replaced all static test JWT literals with runtime-constructed base64url strings (`Buffer.from(...).toString("base64url")`) across all BFF unit and integration tests (`IDP-T10`, `IDP-T11`, `IDP-T12`).

2. **Vitest 5 Optional Native `rolldown` Bindings (`IDP-T10`):**
   - *Symptom:* Cross-platform `package-lock.json` lacked optional native bindings required by Vitest 5 on Linux vs. macOS.
   - *Fix:* Cleanly regenerated `frontend/package-lock.json` (`npm install`), resolving all native bindings and simultaneously dropping `npm audit` findings.

3. **Local macOS IPv4/IPv6 Port `8080` Shadow Listener (`IDP-T12` Live Smoke Test):**
   - *Symptom:* After Keycloak PKCE login succeeded, `/rooms` bounced back to `/login` because `GET /api/bff/auth/me` received `308 Permanent Redirect` (`Location: https://127.0.0.1:8443/api/auth/me`).
   - *Root Cause:* Another Docker container on the host was bound to IPv4 `127.0.0.1:8080`, while Spring Boot silently bound to IPv6 `*:8080`.
   - *Fix:* Bound local host Spring Boot explicitly to `127.0.0.1:8081` (`SERVER_PORT=8081`, `SERVER_ADDRESS=127.0.0.1`) and confirmed containerized E2E isolates `spring-backend` exclusively on internal `bff_backend_net` with zero host ports.

4. **PostgreSQL / Hibernate Concurrent First-Login JIT Race (`HHH000099`, Caught by Live Playwright E2E in `IDP-T13`):**
   - *Symptom:* On the very first login of a brand-new JIT client, React fired `GET /api/bff/auth/me` and `GET /api/bff/loyalty/account` concurrently. The losing thread threw `ERROR: duplicate key value violates unique constraint "app_user_email_key"` followed by `org.hibernate.AssertionFailure: HHH000099: Entry for instance of 'com.MyBooking.auth.domain.User' has a null identifier`.
   - *Root Cause:* `IdentityProvisioningService.provisionClientJit()` caught `DataIntegrityViolationException` *inside* its `@Transactional(REQUIRES_NEW)` method and immediately executed `userRepository.findByExternalIssuerAndExternalSubject(...)` inside the same aborted PostgreSQL transaction / dirty Hibernate session!
   - *Fix:* Removed the inner `catch` so `REQUIRES_NEW` rolls back cleanly on constraint violation, and moved `catch (DataIntegrityViolationException)` into `JwtAuthenticationConverter.handleUnmappedIdentity()` (outside the rolled-back transaction), where a fresh query cleanly reads the committed winner.

5. **Playwright `1.65` Failure Context Leak (`error-context.md`, Caught by Synthetic-Marker Negative Test in `IDP-T13`):**
   - *Symptom:* Even with `trace: "off"`, `screenshot: "off"`, and `video: "off"`, `run-artifact-hygiene-negative-test.mjs` failed with: `Synthetic marker "SYNTHETIC_MARKER_BEARER_9F3A7C1D" leaked into .../error-context.md`.
   - *Root Cause:* Modern Playwright automatically writes `error-context.md` failure attachment files unless `preserveOutput: "never"` is configured.
   - *Fix:* Set `preserveOutput: "never"` in `e2e/playwright.config.ts`, eliminated literal marker defaults from test source, and added `error-context.md` to `FORBIDDEN_FILENAMES` in `scripts/ci/inspect-e2e-artifacts.mjs`. Re-running proved **`0 / 2` synthetic markers leaked**.

6. **Container Base Image OS & Unused Runtime `npm` CVEs (Caught by Local Two-Pass `trivy image` in `CICD-012`):**
   - *Symptom:* Initial `trivy image` scan flagged OS package CVEs in `alpine 3.21.3` / `ubuntu 22.04` plus old `tar@6.2.1` / `cross-spawn@7.0.3` inside unused runtime `/usr/local/lib/node_modules/npm`.
   - *Fix:* Added `apk upgrade --no-cache` + removal of unused runtime `npm`/`yarn`/`corepack` in `frontend/Dockerfile` (`0` CRITICAL / `0` HIGH / `0` MEDIUM!) and `apt-get update && apt-get upgrade -y` in `backend/Dockerfile` (`0` CRITICAL / `0` HIGH on OS layer!), both passing Hadolint `v2.12.0` cleanly.

---

## Appendix H — Operational Failure-Mode & Resilience Matrix

| Failure Mode | Layer Affected | Observed System Behavior (Fail-Closed vs. Graceful) | Recovery Path |
| :--- | :--- | :--- | :--- |
| **Redis Outage (`bff-redis` unreachable)** | Next.js BFF | `/api/auth/session`, `/api/auth/callback`, `/api/bff/**`, and `/api/auth/backchannel-logout` return **`503 Service Unavailable`**; browser `bm_session` cookie is **NOT cleared** so users recover seamlessly if outage is brief, or re-authenticate cleanly if Redis restarted empty. | Restart `bff-redis`; RAM-only startup completes in `< 2s`; users transparently re-establish sessions via Keycloak SSO. |
| **Keycloak Outage (Brief `< 5m`)** | Next.js BFF & Spring Boot | Existing authenticated requests continue succeeding on Spring Boot using **in-memory cached JWKS (`kid`)** until `access_token` expires (`5m`); unknown `kid` fails closed (`401`); BFF refresh fails fast after `1s` connect / `3s` read timeout (`0` retries). | Restore Keycloak service; cached JWKS resumes refreshing automatically. |
| **Keycloak DB Total Loss** | `keycloak-db` | New logins & refreshes fail until restored; `app-db` domain data is unaffected on isolated `backend_db_net`. | Execute `RUNBOOK-IDP-001 §4.2` (`pg_restore` from encrypted off-box `pg_dump -Fc` backup); verified in Drill C (`100%` `app_user.public_id` continuity). |
| **Stale / Corrupted KEK or Tampered Redis Blob** | Next.js BFF (`crypto.ts`) | AES-256-GCM tag verification fails immediately → session rejected (`401`); zero partial plaintext returned. | If routine rotation: ensure old KEK kept `>= 9h` (`RUNBOOK-IDP-001 §2.1`). If attack: rotate KEK immediately (`§2.2`). |
| **Compromised Staff / Client Account** | Keycloak + Redis + `app-db` | Setting `app_user.enabled = false` or `employee.status = INACTIVE` blocks API access **immediately (`403`)** even for unexpired `< 5m` `RS256` tokens; Back-Channel Logout / `bff:idx:sub` purge kills BFF sessions instantaneously (`401`). | Follow `RUNBOOK-IDP-001 §5.2` (verified in Drill B). |
| **Missing Production Env Vars (`APP_SECURITY_ISSUER_URI`, `BFF_MASTER_KEK_JSON`, HTTP prod URL)** | Spring Boot & Next.js BFF | **Fail-fast / fail-closed:** Spring Boot throws `IllegalStateException` at startup; Next.js BFF throws `BffConfigError` on first config load (never falling back to insecure defaults). | Inject valid HTTPS URLs and KMS/Vault secrets per Appendix C.3. |
| **Docker / Compose Daemon Unavailable in CI** | `compose-e2e-security` & `backend-pg-migration` | Fails closed immediately in preflight (`docker info` / Testcontainers); `ci-required-gate` blocks merge. | Restore runner Docker service and re-run CI job. |
| **Playwright E2E Test Failure in CI** | `compose-e2e-security` & `stage-c-main.yml` | `preserveOutput: "never"` prevents raw failure snapshots/traces; `inspect-e2e-artifacts.mjs` scans JUnit XML before `7`-day upload; `always()` step tears down Compose (`down -v`). | Inspect sanitized `junit-results.xml` + CI console output; fix root cause; zero secrets leaked. |

---

## Appendix I — Complete Card-by-Card Delivery & Acceptance Audit (`IDP-T01` through `IDP-T14`)

This ledger provides an auditable, card-by-card record of every Milestone IdP deliverable from `IDP-T01` through `IDP-T14`, documenting objective, exact implementation scope, security invariants, and verification evidence.

### `IDP-T01` — 5-Network Docker Compose Infrastructure, Dedicated `keycloak-db` & Hardened RAM-Only `bff-redis`
- **Objective:** Provision reproducible, network-segmented local/E2E infrastructure isolating Keycloak, its database, BFF Redis, and the application PostgreSQL database.
- **Key Artifacts:**
  - `docker-compose.yml`: Defines 4 core infra services (`keycloak-db`, `keycloak`, `bff-redis`, `app-db`) and 5 logical Docker networks (`kc_db_net` `internal: true`, `bff_idp_net`, `bff_redis_net`, `backend_db_net`, `bff_backend_net` `internal: true`).
  - `.env.example`: Parameterized dev template with zero real secrets.
- **Security Controls Enforced:**
  - All images pinned to exact patch tags (`postgres:16.6-alpine`, `quay.io/keycloak/keycloak:26.4.0`, `redis:7.4.1-alpine`, `nginx:1.27.3-alpine`).
  - `keycloak-db` exposes **zero** host ports (`kc_db_net` internal-only).
  - All local dev host port bindings restricted strictly to `127.0.0.1`.
  - `bff-redis` runs strictly RAM-only (`--save "" --appendonly no`) with scoped `~bff:*` ACL user (`bff_app`) denying `@dangerous`, `@admin`, `flushall`, `flushdb`, `config`, `debug`, `shutdown`, `acl`, and `keys`.
- **Verification Evidence:** `scripts/ci/lint-infra-policy.sh --run-self-tests` (PASS) & `scripts/ci/verify-network-isolation.sh` (`16 / 16` PASS).
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T02` — Keycloak `26.4.0` Realm-as-Code (`mybooking`), Confidential PKCE Client & Isolated Dev Seed Fixture
- **Objective:** Author declarative, production-safe Keycloak realm configuration with zero hardcoded `localhost` URLs or embedded users.
- **Key Artifacts:**
  - `infra/keycloak/realm-mybooking.json`: Parameterized base realm template (`${KC_SSL_REQUIRED}`, `${KC_CLIENT_SECRET_BFF}`, `${KC_BFF_REDIRECT_URI}`, `${KC_BFF_WEB_ORIGIN}`, `${KC_BFF_POST_LOGOUT_REDIRECT_URI}`, `${KC_BFF_BACKCHANNEL_LOGOUT_URL}`).
  - `infra/keycloak/realm-mybooking-dev-users.json`: Dev-only seed accounts (`admin@example.com`, `employee@example.com`, `client.test@mybooking.local`) imported strictly when `KC_IMPORT_DEV_USERS=true`.
  - `infra/keycloak/kc-init-and-start.sh`: Startup renderer & conditional dev seed bootstrapper.
- **Security Controls Enforced:**
  - `defaultSignatureAlgorithm = "RS256"`, `revokeRefreshToken = true`, `refreshTokenMaxReuse = 0`.
  - Lifespans: `accessTokenLifespan = 300`, `ssoSessionIdleTimeout = 1800`, `ssoSessionMaxLifespan = 28800`.
  - `bruteForceProtected = true`, `permanentLockout = false`, `failureFactor = 5`, `pbkdf2-sha512(210000)`.
  - Confidential `mybooking-bff` client: `publicClient = false`, `standardFlowEnabled = true`, `implicitFlowEnabled = false`, `directAccessGrantsEnabled = false`, `serviceAccountsEnabled = false`, `pkce.code.challenge.method = "S256"`, `backchannel.logout.session.required = "true"`, zero wildcard `redirectUris`.
  - Access-token-only `mybooking-api` audience mapper (`access.token.claim = "true"`, `id.token.claim = "false"`).
  - Deferred clients (`mybooking-service-worker`, `mybooking-mobile`) kept `enabled = false`.
- **Verification Evidence:** `lint-infra-policy.sh` realm checks + 3 realm negative self-tests + Playwright ROPC `400` check.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T03` — Flyway `V9` & `V10` External Identity Schema Evolution on `app_user`
- **Objective:** Prepare `app_user` for externalized OIDC identity while preserving existing internal `BIGINT` foreign keys and blocking partial/duplicate external identity links.
- **Key Artifacts:**
  - `backend/src/main/resources/db/migration/V9__add_external_identity_columns.sql`
  - `backend/src/main/resources/db/migration/V10__enforce_external_identity_constraints.sql`
- **Security Controls Enforced:**
  - `app_user.password` made nullable (Keycloak owns credentials).
  - Composite unique index `uq_app_user_external_identity(external_issuer, external_subject)`.
  - Check constraint `chk_app_user_external_identity_pair` preventing half-populated `(external_issuer, external_subject)` rows.
  - `enabled` and `email_verified` flags persisted authoritatively in PostgreSQL.
- **Verification Evidence:** `FlywayPostgresValidationIntegrationTest` on Testcontainers PostgreSQL `16.6-alpine`.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T04` — RFC 9562 `UuidV7Generator` & Flyway `V11`–`V12` Dual-Key Backfill Across 19 Tier A Tables
- **Objective:** Introduce deterministic RFC 9562 UUIDv7 generation and backfill `public_id UUID NOT NULL UNIQUE` across all 19 Tier A tables without disrupting internal `BIGINT` PKs/FKs.
- **Key Artifacts:**
  - `backend/pom.xml`: Added `com.github.f4b6a3:uuid-creator:6.0.0`.
  - `backend/src/main/java/com/MyBooking/common/domain/UuidV7Generator.java` + `UuidV7GeneratorTest.java`.
  - `backend/src/main/resources/db/migration/V11__add_and_backfill_public_uuidv7.sql`
  - `backend/src/main/resources/db/migration/V12__enforce_public_uuidv7_constraints.sql`
- **Security Controls Enforced:**
  - All 19 Tier A tables (explicitly including `employee.public_id` independent of `app_user.public_id`) backfilled with zero `NULL` values and enforced `NOT NULL UNIQUE`.
  - 4 Tier B tables (`employee_training`, `notification_preference`, `room_status_update`, `event_notification`) kept free of spurious surrogate UUIDs.
- **Verification Evidence:** `UuidV7GeneratorTest` (version/variant, concurrency, clock rollback) + `FlywayPostgresValidationIntegrationTest`.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T05` — Upgrade All 19 Tier A JPA Entities & Repositories to Dual-Key `publicId`
- **Objective:** Wire `@EntityListeners(PublicIdEntityListener.class)` and `findByPublicId` / ownership-scoped repository queries across all 19 Tier A entities while validating all 23 entities under `ddl-auto: validate`.
- **Key Artifacts:**
  - `PublicIdentifiable.java` & `PublicIdEntityListener.java`.
  - 19 updated `@Entity` classes (`User`, `Employee`, `Room`, `RoomPhoto`, `Equipment`, `Installation`, `Reservation`, `Feedback`, `FeedbackReply`, `Event`, `EventBooking`, `LoyaltyAccount`, `LoyaltyTransaction`, `Announcement`, `AnnouncementReply`, `EmployeeTask`, `LeaveRequest`, `Shift`, `Training`).
  - 19 updated Spring Data repositories with `findByPublicId` and ownership-scoped methods (`findByPublicIdAndClientId`, `findByPublicIdAndUserId`, `findByPublicIdAndAssignedToId`, `existsByPublicId`).
- **Security Controls Enforced:**
  - `updatable = false` prevents dirty-checking mutation of `publicId`.
  - Existing `@EntityGraph` optimizations preserved (zero N+1 regressions).
- **Verification Evidence:** `FlywayPostgresValidationIntegrationTest` (`V1`–`V12`, 23 entities, `ddl-auto: validate` green).
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T06` — Asymmetric `RS256` JWKS OAuth2 Resource Server & Retirement of HS256 `JwtService`
- **Objective:** Replace symmetric HMAC `JwtService` with Spring Security 6 `NimbusJwtDecoder` enforcing `RS256`-only signature and strict 5-stage claim validation.
- **Key Artifacts:**
  - `SecurityConfig.java`, `AudienceValidator.java`, `AuthorizedPartyAndTypeValidator.java`.
  - Deleted `JwtService.java`.
  - Isolated test-only `TestSecurityConfig.java` strictly inside `backend/src/test/java/`.
- **Security Controls Enforced:**
  - Locked strictly to `SignatureAlgorithm.RS256` (rejects `alg: none`, `HS256` key confusion, `ES256`).
  - Enforces `iss`, `exp`/`nbf`/`iat <= 30s`, `aud="mybooking-api"`, `azp="mybooking-bff"`, zero `events` claim (`logout_token` rejected), bounded JWKS HTTP timeouts (`1,500ms`/`2,000ms`), fail-closed unknown `kid`, and fail-fast startup if JWKS/issuer env vars are unset.
- **Verification Evidence:** `AudienceValidatorTest`, `JwksRotationAndAlgorithmSecurityTest`, `FailFastSecretStartupTest`.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T07` — Zero-Trust `(iss, sub)` Identity Resolution, Case 1/2/3 Guard & Legacy Auth Endpoint Removal
- **Objective:** Resolve `UserPrincipal` strictly via `(external_issuer, external_subject)`, enforce Case 3 anti-takeover email-collision fail-closed, enable Case 2 Client-only JIT, and permanently remove local password endpoints.
- **Key Artifacts:**
  - `UserPrincipal.java`, `JwtAuthenticationConverter.java`, `IdentityProvisioningService.java`, `TenantContextResolver.java`, `AccountLinkConflictException.java`.
  - Refactored `AuthController.java` & `AuthService.java` (removed `/api/auth/login`, `/register`, `/change-password`, `/reset-password`; exposed sanitized `/api/auth/me`).
- **Security Controls Enforced:**
  - Instant `403` enforcement for `user.enabled=false` and `EmployeeStatus.INACTIVE`.
  - Case 3 email-collision fail-closed even when `email_verified=true`.
  - Case 2 Client-only JIT filtering Keycloak built-in roles and blocking `ROLE_ADMIN`/`ROLE_EMPLOYEE`.
  - Concurrent first-login JIT race recovery moved outside `REQUIRES_NEW` (`IDP-T13` fix).
- **Verification Evidence:** `JwtAuthenticationConverterTest`, `UserPrincipalTest`, `SecurityIntegrationTest`, `IdpThreatModelVerificationTest`.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T08` & `IDP-T09` — All 18 REST Controllers Migrated to UUIDv7, Narrow DTOs & `HotelSecurityEvaluator` PEP
- **Objective:** Convert external API contracts across all 18 backend controllers from `Long id` to `UUID publicId`, eliminate raw JPA entity serialization, and enforce centralized ABAC/RBAC via `HotelSecurityEvaluator`.
- **Key Artifacts:**
  - Part 1 (`IDP-T08`, 9 controllers): `AuthController`, `RoomController`, `InstallationController`, `ClientReservationController`, `EmployeeReservationController`, `AdminReservationController`, `FeedbackController`, `FeedbackReplyController`, `AdminFeedbackController`.
  - Part 2 (`IDP-T09`, 9 controllers): `EventController`, `EventBookingController`, `LoyaltyController`, `AdminLoyaltyController`, `AnnouncementController`, `EmployeeController`, `AdminEmployeeController`, `AnalyticsController`, `AdminDashboardController`.
  - `HotelSecurityEvaluator.java` + `AllControllersUuidV7ContractAuditTest.java`.
- **Security Controls Enforced:**
  - Zero raw `@Entity` payloads in any controller; narrow DTOs block mass assignment (`API3:2023`).
  - Anti-oracle `404` parity on single-resource lookups; `403` on BFLA role denials; `400` on integer probes.
- **Verification Evidence:** `AllControllersUuidV7ContractAuditTest`, `HotelSecurityEvaluatorTest`, `Phase3ControllerSecurityAlignmentTest`, full `1,253 / 1,253` backend suite.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T10` — Next.js OIDC BFF Core, Two-Operation AES-256-GCM Encryption & `/api/auth/*` Routes (PR #11, `ad43ccf`)
- **Objective:** Implement the server-side OIDC confidential client, RAM-only encrypted Redis session store, and all 5 `/api/auth/*` routes with zero browser token exposure.
- **Key Artifacts:**
  - `frontend/lib/bff/{config,crypto,redis,session-store,oidc,backchannel-logout}.ts` (`"server-only"`).
  - `frontend/app/api/auth/{login,callback,session,logout,backchannel-logout}/route.ts`.
  - Vitest 5 test harness + 6 test suites (`61` tests).
- **Verification Evidence:** `61 / 61` Vitest tests passing (detailed in §6.4).
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T11` — Next.js BFF API Proxy, 21-Prefix Anti-SSRF Allowlist, CSRF Guard & 10s Lua Refresh Mutex (PR #12, `6f305f2`)
- **Objective:** Proxy all domain API traffic through `/api/bff/**` with strict SSRF protection, header scrubbing, `64 KB` body cap, Synchronizer CSRF, and distributed token-refresh concurrency fencing.
- **Key Artifacts:**
  - `frontend/lib/bff/{proxy-allowlist,proxy-headers,csrf,refresh-mutex,proxy-handler}.ts`.
  - `frontend/app/api/bff/auth/me/route.ts` & `frontend/app/api/bff/[...path]/route.ts`.
  - 3 test suites (`41` tests).
- **Verification Evidence:** `41 / 41` Vitest tests passing (`102 / 102` cumulative; detailed in §7.2).
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T12` — Unified `AuthProvider`, Legacy/Mock Eradication, `CorsConfig` Hardening & Frontend UUIDv7 Cutover (PR #13, `efeaa04`)
- **Objective:** Consolidate all frontend authentication onto one BFF-backed `AuthProvider`, delete hardcoded mock backdoors and debug routes, harden backend CORS, and cut all 22 UI views over to `/api/bff` + `string` UUIDv7.
- **Key Artifacts:**
  - `frontend/components/auth-provider.tsx`, `frontend/lib/csrf-memory.ts`, `frontend/lib/api.ts`, `frontend/lib/api-hooks.ts`, `CorsConfig.java`, `CorsConfigTest.java`, `frontend-security-cutover.test.ts` (`10` tests).
  - Deleted `employee-auth-context.tsx` (`employee123`), `lib/auth-context.tsx`, `components/auth-context.tsx`, `lib/api-test.ts`, `/api/mock`, `/debug-*`, `/test-*`.
- **Verification Evidence:** `112 / 112` frontend tests, `0` TS/lint errors, clean `next build`, live Chrome DevTools 4/4 manual smoke test.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T13` — Multi-Stage Dockerfiles, 5-Network E2E Stack, Playwright `T-01`–`T-13` Suite & Artifact Hygiene (PR #14, `c7981b4`)
- **Objective:** Prove every threat control `T-01`–`T-13` across a real containerized 7-container, 5-network stack and prove zero sensitive markers leak into failing Playwright CI artifacts.
- **Key Artifacts:**
  - `backend/Dockerfile`, `frontend/Dockerfile`, `docker-compose.e2e.yml`, `infra/e2e/kc-jwks-edge.conf`, `scripts/ci/verify-network-isolation.sh`.
  - `IdpThreatModelVerificationTest.java` (`11` tests).
  - `e2e/{package.json,package-lock.json,playwright.config.ts}`, `e2e/tests/{idp-security,artifact-hygiene-negative}.spec.ts`, `scripts/ci/{inspect-e2e-artifacts,run-artifact-hygiene-negative-test}.mjs`.
  - Concurrent JIT race fix (`IdentityProvisioningService.java`, `JwtAuthenticationConverter.java`).
- **Verification Evidence:** `1,253 / 1,253` backend tests, `16 / 16` live isolation probes, `4 / 4` Playwright E2E security suites, `0 / 2` synthetic markers leaked.
- **Status:** **COMPLETE & VERIFIED**.

---

### `IDP-T14` — Operational Security Runbooks, Live DR/KEK/Session-Kill Drills & Final Sign-Off Report (Wave 7)
- **Objective:** Deliver copy-paste-verified production operational procedures, execute live DR & security drills, compile this comprehensive Final Sign-Off Report, and complete the `V13__*` Phase 4 handover.
- **Key Artifacts:**
  - `docs/runbooks/idp-operations.md` (`RUNBOOK-IDP-001`).
  - `docs/signoff-reports/milestone-idp-signoff-report.md` (`SIGNOFF-IDP-001` — this document).
  - `docs/roadmap/15-phase-roadmap.md` (`V13__*` Phase 4 handover).
- **Verification Evidence:** 3/3 live drills executed and passed (`SCAN_V1_ENVELOPES=1`, Emergency Kill → `401`, `keycloak-db` wipe & restore → identical `publicId=01a24678-73f1-7c26-8534-8835c1610ecc`).
- **Status:** **COMPLETE & READY FOR GATE 5 SIGN-OFF**.

---

## Appendix J — OWASP ASVS 5.0 Level 2 & OWASP API Security Top 10 (2023) Compliance Mapping

### J.1 OWASP ASVS 5.0 Level 2 Alignment

| ASVS Chapter | Requirement Area | MyBooking Milestone IdP Implementation | Verification Suite |
| :--- | :--- | :--- | :--- |
| **V2 — Authentication** | Credential storage (`pbkdf2-sha512 >= 210k`), brute-force throttling, no password auth in resource server, OAuth2 PKCE `S256` | Keycloak `26.4.0` realm-as-code (`pbkdf2-sha512(210000)`, `bruteForceProtected=true`, `permanentLockout=false`, ROPC disabled); Spring Boot `/api/auth/login` & `/register` deleted; mandatory PKCE `S256` in BFF | `lint-infra-policy.sh`, `oidc.test.ts`, `IdpThreatModelVerificationTest`, `e2e/tests/idp-security.spec.ts` |
| **V3 — Session Management** | High-entropy opaque session IDs, hardened cookie flags (`HttpOnly`, `SameSite=Lax`, `Secure`, `__Host-`), idle/absolute timeouts, session regeneration on login, server-side logout revocation | 256-bit random `sid`, `bm_session`/`__Host-bm_session`, `30m` idle / `8h` hard absolute TTL in RAM-only Redis, fresh `sid` on every `/api/auth/callback`, CSRF-protected `POST /api/auth/logout`, OIDC Back-Channel Logout (`jti` dedupe) | `session-store.test.ts`, `auth-routes.integration.test.ts`, `backchannel-logout.test.ts`, `e2e/tests/idp-security.spec.ts`, Drill B |
| **V4 — Access Control** | Centralized server-side PEP, deny-by-default, ownership & tenant enforcement, immediate revocation on disabled accounts | `HotelSecurityEvaluator` PEP + `@PreAuthorize` across 18 controllers; `UserPrincipal` resolved from PostgreSQL on every request (`enabled=false` & `EmployeeStatus.INACTIVE` → immediate `403`) | `HotelSecurityEvaluatorTest`, `JwtAuthenticationConverterTest`, `SecurityIntegrationTest`, `IdpThreatModelVerificationTest` |
| **V6 — Stored Cryptography** | Authenticated encryption (AEAD), envelope encryption with per-record DEK, zero-downtime key rotation, constant-time MAC verification | Two-operation AES-256-GCM (`crypto.ts`) with per-session random 256-bit DEK, 96-bit IVs, AAD binding (`v1:wrap:` & `v1:payload:`), keyring rotation (`>= 9h` retention + `SCAN`), `crypto.timingSafeEqual` for CSRF | `crypto.test.ts`, `config.test.ts`, `RUNBOOK-IDP-001 §2`, Drill A |
| **V7 — Error Handling & Logging** | Sanitized RFC 7807 / RFC 9457 Problem Details, zero stack traces, zero secret/token leakage into logs or CI artifacts | `SecurityConfig` sanitized `401`/`403` JSON handlers, `Cache-Control: no-store`, `SECURITY_AUDIT` structured markers, Playwright `preserveOutput: "never"`, `inspect-e2e-artifacts.mjs` | `SecurityIntegrationTest`, `inspect-e2e-artifacts.mjs`, `run-artifact-hygiene-negative-test.mjs` |
| **V13 — API & Web Service** | Strict `RS256` JWKS validation, `aud`/`azp`/`iss`/`exp` verification, anti-SSRF proxy allowlist, bounded payload size | `NimbusJwtDecoder` (`RS256`-only) + 5-stage validator; 21-prefix `proxy-allowlist.ts`; `64 KB` body cap (`413`); `redirect: "manual"` | `JwksRotationAndAlgorithmSecurityTest`, `AudienceValidatorTest`, `proxy-security.test.ts`, `proxy-routes.integration.test.ts` |
| **V14 — Configuration** | Fail-closed startup, zero dev secrets/debug endpoints in production, pinned container images, non-root users, SCA/SAST gates | `FailFastSecretStartupTest`, `config.test.ts`, `frontend-security-cutover.test.ts`, `backend/Dockerfile` & `frontend/Dockerfile` (non-root, Hadolint clean), `ci-pr.yml` (`CICD-001`–`CICD-012`) | `ci-required-gate`, `stage-c-main.yml`, `lint-infra-policy.sh` |

### J.2 OWASP API Security Top 10 (2023) Alignment

| OWASP API Risk | Relevance to MyBooking | Implemented Mitigation & Proof |
| :--- | :--- | :--- |
| **`API1:2023` — Broken Object Level Authorization (BOLA)** | Guests probing other guests' reservations, event bookings, or feedback | Ownership-scoped UUIDv7 queries (`findByPublicIdAndClientId`) + `HotelSecurityEvaluator` PEP + anti-oracle `404` parity (`IdpThreatModelVerificationTest$T06T08BolaAndEmployeeStatus`). |
| **`API2:2023` — Broken Authentication** | Forged JWTs, `RS256`→`HS256` key confusion, ID-token replay, refresh replay, Case 3 email takeover | `RS256`-only `NimbusJwtDecoder`, `aud="mybooking-api"`, `azp="mybooking-bff"`, `revokeRefreshToken=true`, 10s Lua refresh mutex, Case 3 fail-closed (`JwksRotationAndAlgorithmSecurityTest`, `refresh-mutex.test.ts`). |
| **`API3:2023` — Broken Object Property Level Authorization (Mass Assignment & Excessive Data Exposure)** | Injecting `role: "ADMIN"`, `enabled: false`, `id`, or leaking `password`/`externalSubject` | Zero raw JPA entities in all 18 controllers (`AllControllersUuidV7ContractAuditTest`); narrow DTOs (`ClientProfileUpdateDto`, `UserResponseDto`) verified invariant under malicious payloads (`IdpThreatModelVerificationTest$T12BflaAndMassAssignment`). |
| **`API4:2023` — Unrestricted Resource Consumption** | Oversized JSON payloads, Keycloak brute-force, refresh storms, blocking Redis `KEYS *` | `64 KB` BFF proxy body cap (`413`), Keycloak brute-force throttling, 10s refresh mutex (`1` Keycloak call per 10 concurrent tabs), Redis ACL `-keys` + non-blocking `SCAN`. |
| **`API5:2023` — Broken Function Level Authorization (BFLA)** | `ROLE_CLIENT` calling `/api/admin/**`, `/api/auth/users`, or `/api/employee/**` | Explicit `@PreAuthorize` on all 18 controllers + BFF method allowlist (`405` on disallowed verbs) (`IdpThreatModelVerificationTest`, `e2e/tests/idp-security.spec.ts`). |
| **`API6:2023` — Unrestricted Access to Sensitive Business Flows** | Unauthorized room/event overbooking or loyalty point manipulation | Preserved Phase 3 pessimistic locking, server-computed loyalty accrual/clawbacks, and CSRF-protected mutations (`T-04`). |
| **`API7:2023` — Server Side Request Forgery (SSRF)** | Pivoting Next.js BFF `/api/bff/[...path]` to internal metadata (`169.254.169.254`), Redis, or Keycloak admin | Pre-URL traversal/authority/scheme rejection, 21-prefix allowlist, fixed `BACKEND_INTERNAL_BASE_URL`, `redirect: "manual"`, 5-network Docker segmentation (`proxy-security.test.ts`, `verify-network-isolation.sh`). |
| **`API8:2023` — Security Misconfiguration** | Wildcard CORS `*`, debug routes, `TestSecurityConfig` in prod, plaintext prod HTTP, disk-persisted Redis | Hardened `CorsConfig.java`, deleted `/debug-*`/`/test-*`/`/api/mock`, `TestSecurityConfig` absent from `target/classes`, `config.ts` HTTPS/`rediss://` fail-closed, Redis `--save "" --appendonly no`. |
| **`API9:2023` — Improper Inventory Management** | Forgotten legacy `/api/auth/login`, `/api/auth/register`, or `/api/mock` endpoints | Permanently deleted and asserted unreachable in backend (`IdpThreatModelVerificationTest`), BFF (`proxy-security.test.ts`), frontend (`frontend-security-cutover.test.ts`), and Playwright E2E (`idp-security.spec.ts`). |
| **`API10:2023` — Unsafe Consumption of APIs** | Trusting unverified upstream `Set-Cookie`, spoofed headers, or unvalidated Keycloak claims | BFF strips upstream `Set-Cookie` and forces `Cache-Control: no-store`; Spring Boot treats Keycloak `sub` as opaque and loads authoritative `role`, `enabled`, and `EmployeeStatus` from PostgreSQL. |

---

## Appendix K — Security Control Reference, HTTP Error Contract & Phase 4 `V13+` Migration Pre-Flight

### K.1 Authoritative HTTP Status Code & Error Contract Matrix (BFF + Spring Boot)

Every failure path in Milestone IdP is deterministic, fail-closed, and free of stack traces, internal `BIGINT` IDs, or existence oracles:

| HTTP Status | Origin | Canonical Error Code / Shape | Exact Trigger Conditions | Browser / Client Handling |
| :--- | :--- | :--- | :--- | :--- |
| **`200 OK`** | BFF `/api/auth/session` | `{ authenticated: true, csrfToken, expiresAt }` or `{ authenticated: false }` (`Cache-Control: no-store`) | Valid session (or unauthenticated check); never leaks tokens | `AuthProvider` stores `csrfToken` strictly in React/module memory. |
| **`200 OK`** | Spring Boot `/api/auth/me` (via BFF) | `UserResponseDto` (`publicId`, `email`, `firstName`, `lastName`, `role`, `department`, `enabled`) | Case 1 mapped user or Case 2 JIT-provisioned `CLIENT` | `AuthProvider` hydrates user role/profile in memory. |
| **`302 Found`** | BFF `/api/auth/login` & `/callback` | `Location: <Keycloak /auth>` or `<sanitized returnTo>` | PKCE login initiation or successful callback (`GETDEL` consumed) | Browser follows redirect; open-redirect targets sanitized to `/rooms`. |
| **`400 Bad Request`** | BFF & Spring Boot | RFC 7807 / JSON `{ error }` | Sequential integer ID probe (`/api/rooms/1`), malformed UUID, invalid `logout_token` (missing `sid`/`sub`/`jti`, forbidden `nonce`, bad `events`), or SSRF path syntax | Client surfaces validation error; zero stack traces exposed. |
| **`401 Unauthorized`** | BFF & Spring Boot | `WWW-Authenticate: Bearer` / `{ code: "SESSION_EXPIRED" }` (RFC 7807 `application/problem+json`) | Missing/expired/tampered `bm_session`, `invalid_grant` refresh purge, invalid `RS256` signature, `alg: none`/`HS256`/`ES256`, wrong `iss`/`aud`/`azp`, ID token sent as Bearer, unknown `kid` | `api.ts` clears in-memory `csrfToken` and redirects to `/login` (or `/employee/login`). |
| **`403 Forbidden`** | BFF & Spring Boot | RFC 7807 `application/problem+json` | Missing/forged `X-CSRF-Token`, foreign `Origin`, `ROLE_CLIENT` calling `/api/admin/**` or `/api/auth/users` (BFLA), `user.enabled=false` (`ACCOUNT_DISABLED`), `EmployeeStatus.INACTIVE`, Case 3 email collision (`AccountLinkConflictException`), or privileged JIT denial | `ProtectedRoute` displays `Access Denied` and redirects away; `SECURITY_AUDIT` logged on backend. |
| **`404 Not Found`** | BFF & Spring Boot | `{ status: 404, error: "Not Found", message: "Resource not found" }` | Non-allowlisted BFF path (retired `/api/auth/login`, `/actuator/**`), nonexistent UUIDv7, **OR** valid UUIDv7 owned by another user (anti-oracle parity!) | Client treats identically; zero existence oracle leaked. |
| **`405 Method Not Allowed`** | BFF `proxy-allowlist.ts` | `{ error: "Method not allowed" }` | Disallowed HTTP verb on allowlisted prefix (e.g., `POST /api/employee/reservations`, `DELETE /api/admin/analytics`) | Blocked at BFF before any outbound request reaches Spring Boot. |
| **`413 Payload Too Large`** | BFF `proxy-headers.ts` | `{ error: "Payload too large" }` | Request body exceeding `65,536` bytes (`64 KB`) | Blocked at BFF before buffering/forwarding to Spring Boot. |
| **`503 Service Unavailable`** | BFF `session-store.ts` / `refresh-mutex.ts` | `{ error: "Service temporarily unavailable" }` | `bff-redis` unreachable, refresh contender 4s poll timeout, or Back-Channel Logout Redis outage | **Does NOT clear `bm_session` cookie** so transient outages recover cleanly. |

---

### K.2 Complete Cookie Lifecycle & Attribute Matrix

| Cookie | Environment | Name | `HttpOnly` | `Secure` | `SameSite` | `Path` | `Max-Age` | Value Format | Lifecycle |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **OIDC Transaction Cookie** | Local Dev / E2E (`http://localhost:3000`) | `oidc_txn` | `true` | `false` | `Lax` | `/` | `300s` (5m) | `txnId.HMAC_SHA256(OIDC_TXN_SECRET, txnId)` | Set on `/api/auth/login`; cleared (`Max-Age=0`) immediately on `/api/auth/callback`. |
| **OIDC Transaction Cookie** | Production (`https://...`) | `__Host-oidc_txn` | `true` | `true` | `Lax` | `/` | `300s` (5m) | `txnId.HMAC_SHA256(OIDC_TXN_SECRET, txnId)` | `__Host-` prefix guarantees host-only scope (no `Domain` attribute), `Secure`, and `Path=/`. |
| **BFF Session Cookie** | Local Dev / E2E (`http://localhost:3000`) | `bm_session` | `true` | `false` | `Lax` | `/` | `28800s` (8h) | 32-byte CSPRNG base64url opaque ID (**never a JWT**) | Minted fresh on `/api/auth/callback`; cleared on `POST /api/auth/logout` or `invalid_grant`. |
| **BFF Session Cookie** | Production (`https://...`) | `__Host-bm_session` | `true` | `true` | `Lax` | `/` | `28800s` (8h) | 32-byte CSPRNG base64url opaque ID (**never a JWT**) | Bound cryptographically into AES-256-GCM AADs (`v1:wrap:{sid}:...` & `v1:payload:{sid}:...`). |

---

### K.3 Complete Keycloak `mybooking` Realm Client & Protocol Mapper Specification

#### K.3.1 Realm Clients (`infra/keycloak/realm-mybooking.json`)

| Client ID | Status in Milestone IdP | Client Type | Enabled Flows | Disabled Flows | Special Security Attributes |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`mybooking-bff`** | **ENABLED** | Confidential (`publicClient=false`) | Authorization Code (`standardFlowEnabled=true`) | Implicit (`false`), ROPC (`directAccessGrantsEnabled=false`), Client Credentials (`serviceAccountsEnabled=false`) | `pkce.code.challenge.method=S256`, `access.token.signed.response.alg=RS256`, `backchannel.logout.session.required=true`, `backchannel.logout.url=${KC_BFF_BACKCHANNEL_LOGOUT_URL}`, exact `redirectUris` (zero `*`). |
| **`mybooking-service-worker`** | **DISABLED** (`enabled=false`) | Reserved (Phase 8+ service-to-service) | None active | All disabled | Guarded by `lint-infra-policy.sh` check #9 so deferred clients cannot be silently enabled in Milestone IdP. |
| **`mybooking-mobile`** | **DISABLED** (`enabled=false`) | Reserved (Phase 14 Tauri / Mobile PKCE) | None active | All disabled | Guarded by `lint-infra-policy.sh` check #9 until authorized in later phases. |

#### K.3.2 Protocol Mappers on `mybooking-bff`

| Mapper Name | Protocol Mapper Type | Target Claim | `access.token.claim` | `id.token.claim` | Purpose |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`mybooking-api-audience`** | `oidc-audience-mapper` | `aud` (`"mybooking-api"`) | **`"true"`** | **`"false"`** | Guarantees **only** `access_token`s pass Spring Boot `AudienceValidator` — `id_token`s are deterministically rejected (`401`). |
| **`realm-roles`** | `oidc-usermodel-realm-role-mapper` | `realm_access.roles` | **`"true"`** | `"false"` | Supplies Keycloak realm roles for Case 2 JIT eligibility check (authoritative domain roles for Case 1 always come from PostgreSQL `app_user.role`). |

---

### K.4 Complete GitHub Actions Workflow Trigger, Permissions & Required-Check Matrix

| Workflow File | Triggers | `GITHUB_TOKEN` Permissions | Jobs Executed | Required by Branch Protection (`main`)? | Artifact Retention |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`.github/workflows/ci-pr.yml`** | `pull_request` (`opened`, `synchronize`, `reopened`, `ready_for_review`, `labeled`), `merge_group` (`checks_requested`) | `contents: read` (strictly read-only; zero `pull_request_target`) | `changes`, `secret-scan`, `backend-fast`, `backend-pg-migration`, `frontend-fast`, `container-config-lint`, `security-exception-lint`, `sca-dependency-scan`, `sast-codeql`, `compose-e2e-security`, **`ci-required-gate`** | **YES (`ci-required-gate`)** | `7` days (Trivy Pass 1 JSONs, inspected E2E JUnit XML) |
| **`.github/workflows/codeql-reusable.yml`** | `workflow_call` (called by `ci-pr.yml`) | `contents: read` (zero `security-events: write`, zero `upload-sarif`) | `analyze-java`, `analyze-js` + `scripts/ci/evaluate-sarif.py` (`>= 7.0` fail-closed + `CICD-008` exceptions) | Via `ci-required-gate` | Ephemeral local SARIF (not uploaded to Security tab from untrusted PRs) |
| **`.github/workflows/codeql-main.yml`** | `push` (`main`), `schedule` (weekly) | `actions: read`, `contents: read`, `security-events: write` (trusted `main` only!) | Java & JS/TS CodeQL + `github/codeql-action/upload-sarif` | Post-merge security dashboard | GitHub Code Scanning managed |
| **`.github/workflows/stage-c-main.yml`** | `push` (`main`), `workflow_dispatch` | `contents: read` | `stage-c-compose-e2e-security` (infra lint, image build, two-pass `trivy image`, 5-network Compose, `verify-network-isolation.sh`, Playwright `T-01`–`T-13`, `inspect:artifacts`, `test:artifact-hygiene`) | Post-merge continuous Gate 4 verification | `7` days (Trivy Pass 1 JSONs, inspected E2E JUnit XML) |

#### K.4.1 `changes` Path Classifier Scope Matrix (`ci-pr.yml`)

| Classifier Output | Triggering Paths / Conditions | Job Governed |
| :--- | :--- | :--- |
| `backend` | `backend/**`, `pom.xml`, `mvnw`, `.mvn/**`, `.github/workflows/ci-pr.yml` | `backend-fast` |
| `db_infra` | `backend/**`, `pom.xml`, `mvnw`, `.mvn/**`, `infra/**`, `docker-compose*`, `.github/workflows/ci-pr.yml` | `backend-pg-migration` |
| `infra_config` | `infra/**`, `docker-compose*`, `.env.example`, `scripts/ci/lint-infra-policy.sh`, `**/Dockerfile`, `.github/workflows/ci-pr.yml` | `container-config-lint` |
| `sca_deps` | `pom.xml`, `backend/pom.xml`, `frontend/package*.json`, `e2e/package*.json`, `docs/security/exceptions/**`, `scripts/ci/evaluate-trivy-sca.py`, `scripts/ci/validate-security-exceptions.py`, `.github/workflows/ci-pr.yml` | `sca-dependency-scan` |
| `sec_exceptions` | `docs/security/exceptions/**`, `.github/CODEOWNERS`, `scripts/ci/validate-security-exceptions.py`, `.github/workflows/ci-pr.yml` | `security-exception-lint` |
| `sast_java` | `backend/src/main/**`, `scripts/ci/evaluate-sarif.py`, `.github/workflows/codeql-reusable.yml`, `.github/workflows/ci-pr.yml` | `sast-codeql` (Java) |
| `sast_js` | `frontend/{app,components,lib,src,hooks}/**`, `scripts/ci/evaluate-sarif.py`, `.github/workflows/codeql-reusable.yml`, `.github/workflows/ci-pr.yml` | `sast-codeql` (JS/TS) |
| `frontend` | `frontend/**`, `.github/workflows/ci-pr.yml` | `frontend-fast` |
| `security_e2e` | `infra/**`, `docker-compose*`, `**/Dockerfile`, `frontend/lib/bff/**`, `frontend/app/api/{auth,bff}/**`, `backend/src/main/java/**/{security,auth}/**`, `backend/src/main/java/**/CorsConfig.java`, `e2e/**`, `scripts/ci/{verify-network-isolation.sh,inspect-e2e-artifacts.mjs,run-artifact-hygiene-negative-test.mjs}`, `.github/workflows/ci-pr.yml`, PR label `security-e2e`, OR `merge_group` | `compose-e2e-security` |

---

### K.5 Phase 4 (`V13__*`) Migration Pre-Flight & Compatibility Checklist

When formal authorization is granted to begin **Phase 4 (Modular Monolith Bounded Contexts & PostgreSQL Schema Isolation)**, the Phase 4 engineering kickoff MUST preserve every Milestone IdP invariant:

1. **DDL Numbering Continuity:** All new Phase 4 Flyway migrations MUST begin at **`V13__*.sql`** (`V1`–`V8` belong to Phases 1–3; `V9`–`V12` belong to Milestone IdP). Never alter or renumber `V1`–`V12`.
2. **Pre-Migration Snapshot:** Take a verified `pg_dump -Fc` snapshot of `app-db` (`RUNBOOK-IDP-001 §4.1`) prior to moving tables into logical PostgreSQL schemas (`auth`, `inventory`, `booking`, `loyalty`, `operations`).
3. **Preserve Dual-Key UUIDv7 & External Identity Constraints:** Moving `app_user` into `auth.app_user` and `employee` into `operations.employee` MUST preserve `uq_app_user_external_identity`, `chk_app_user_external_identity_pair`, and all 19 Tier A `public_id UUID NOT NULL UNIQUE` constraints (`FlywayPostgresValidationIntegrationTest` will automatically validate `V1`–`V13+` in CI).
4. **Multi-Property Tenancy Activation (`V13+`):** When `property` and `employee_property_assignment` tables are added in `V13+`, update `TenantContextResolver` to resolve `UserPrincipal.assignedPropertyIds` from `employee_property_assignment` rather than `app.tenancy.default-property-id` — keeping `SecurityConfig`, `JwtAuthenticationConverter`, `HotelSecurityEvaluator`, and all 18 controller signatures cleanly intact.
5. **Maintain BFF & CI/CD Gates:** Any new Phase 4 REST controller prefix added in Spring Boot MUST be explicitly registered in `frontend/lib/bff/proxy-allowlist.ts` (with least-privilege HTTP methods) and covered by `AllControllersUuidV7ContractAuditTest`, `proxy-security.test.ts`, and `compose-e2e-security`.
6. **Keep `CICD-013`–`CICD-016` Decoupled:** Stage D/E deployment cards (`ghcr.io` promotion, Cosign/SLSA, Vault OIDC CD, PITR drills) remain independently schedulable once `OD-08` and `OD-09` are approved.

---

---

## Appendix L — Complete Granular Test-Case Registry (BFF, Frontend Cutover, Backend Threat Matrix & Playwright E2E)

This registry enumerates the individual security test cases across `IDP-T10`, `IDP-T11`, `IDP-T12`, and `IDP-T13`, providing 1:1 traceability from every automated assertion to its threat ID, execution layer, mechanics, and verified outcome.

### L.1 `IDP-T10` — BFF Core Unit & Route Integration Registry (`61` Tests)

| Test Suite | Test Case | Threat ID | Why Needed / What It Verifies | How It Works | Outcome |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `config.test.ts` | Valid dev HTTP config | `T-02`, `T-11` | Confirms local dev uses `bm_session`/`oidc_txn` without HTTPS requirement | Loads `loadBffConfig` with `NODE_ENV=development` + `http://localhost:3000` | **PASS** |
| `config.test.ts` | Valid prod HTTPS config | `T-02`, `T-11` | Confirms prod activates `__Host-` prefix & `Secure=true` | Loads `NODE_ENV=production` + `https://` URLs + random 32B KEK | **PASS** |
| `config.test.ts` | Reject HTTP `APP_BASE_URL` in prod | `T-02` | Prevents accidental plaintext production cookie issuance | Asserts `BffConfigError` on `http://app.example` under `production` | **PASS** |
| `config.test.ts` | Reject `localhost` `APP_BASE_URL` in prod | `T-11` | Prevents dev loopback misconfiguration in prod | Asserts `BffConfigError` on `https://localhost:3000` under `production` | **PASS** |
| `config.test.ts` | Reject HTTP `OIDC_ISSUER` in prod | `T-10` | Enforces TLS on IdP issuer validation | Asserts `BffConfigError` on `http://auth.example` under `production` | **PASS** |
| `config.test.ts` | Reject malformed / wrong-length `BFF_MASTER_KEK_JSON` | `T-02` | Prevents weak/corrupt AES-256 keys at boot | Tests invalid JSON, missing `activeKeyId`, non-canonical base64, 16B key | **PASS** |
| `config.test.ts` | Reject all-zero dev KEK & `dev_only_*` secrets in prod | `T-13` | Blocks shipping placeholder secrets to prod | Passes `AAAA...` KEK, `dev_only_` `OIDC_TXN_SECRET`/`KC_CLIENT_SECRET_BFF` | **PASS** |
| `config.test.ts` | Require `rediss://` for non-private Redis in prod | `T-02` | Prevents unencrypted Redis session traffic over untrusted networks | Passes public Redis host with `redis://` → throws; private Docker host passes | **PASS** |
| `config.test.ts` | Reject `< 32B` `OIDC_TXN_SECRET` | `T-03` | Ensures sufficient HMAC-SHA256 key entropy | Passes 16-byte secret → throws `BffConfigError` | **PASS** |
| `crypto.test.ts` | Envelope seal & open round-trip | `T-02` | Verifies zero plaintext JWTs & lossless decryption | Seals synthetic tokens → asserts `JSON.stringify` hides tokens → opens cleanly | **PASS** |
| `crypto.test.ts` | Unique DEK & IVs per seal | `T-02` | Prevents GCM nonce reuse catastrophies | Seals identical payload twice → asserts all IVs/DEKs/ciphertexts differ | **PASS** |
| `crypto.test.ts` | Cross-`sid` AAD swap rejection | `T-02` | Defeats Redis blob-copying privilege escalation | Seals for `sid-A`, opens with `sid-B` → GCM auth tag throws | **PASS** |
| `crypto.test.ts` | `keyVersion` & `refreshVersion` tamper rejection | `T-02`, `T-09` | Defeats envelope metadata downgrade/rollback | Mutates `keyVersion`/`refreshVersion` → GCM AAD verification throws | **PASS** |
| `crypto.test.ts` | Bit-flip rejection on `wrappedDekTag` / `payloadTag` / ciphertext | `T-02` | Proves integrity of both GCM operations | Flips 1 bit in each buffer → open throws deterministically | **PASS** |
| `crypto.test.ts` | KEK zero-downtime rotation (`v1` → `v2`) | `T-02` | Proves rolling rotation works without invalidating active sessions | Seals under `v1`, opens with `{active:"v2", keys:{v1,v2}}`, fails when `v1` removed | **PASS** |
| `crypto.test.ts` | `csrfToken` HMAC & constant-time verify | `T-04` | Prevents timing oracle attacks on CSRF validation | Verifies matching token via `timingSafeEqual`; rejects wrong-`sid`/mutated token | **PASS** |
| `crypto.test.ts` | Signed `oidc_txn` cookie verification | `T-03` | Prevents forged OIDC transaction cookies | Signs `txnId` with `OIDC_TXN_SECRET`; rejects tampered payload or wrong key | **PASS** |
| `session-store.test.ts` | Create/read encrypted session & indices | `T-02` | Verifies Redis key layout & zero plaintext storage | Checks `bff:session:{sid}` (`EX 1800`) + `bff:idx:sub`/`kcsid` (`EX 28800`) | **PASS** |
| `session-store.test.ts` | 30m idle expiry enforcement | `T-02` | Enforces idle timeout even with valid cookie | Advances fake clock `> 1800s` → returns `null` & deletes stale key | **PASS** |
| `session-store.test.ts` | 8h hard absolute expiry enforcement | `T-02` | Prevents infinite session extension via sliding renewal | Advances fake clock `> 28800s` → returns `null` & purges session | **PASS** |
| `session-store.test.ts` | Sliding TTL capped by `remainingUntilAbsolute` | `T-02` | Ensures Redis `EX` never exceeds 8h ceiling | With 600s remaining, asserts renewed TTL `<= 600s` | **PASS** |
| `session-store.test.ts` | Atomic `GETDEL` single-use OIDC txn | `T-03` | Blocks authorization code callback replay | First `consumeOidcTransaction` returns state; second returns `null` | **PASS** |
| `session-store.test.ts` | Session deletion purges lock & indices | `T-09` | Ensures clean logout with zero orphaned keys | Deletes session → asserts session, lock, and index entries all removed | **PASS** |
| `session-store.test.ts` | Redis outage throws `SessionStoreUnavailableError` | `T-02` | Ensures `503` without clearing browser cookie | Mock Redis rejects commands → typed outage error propagated | **PASS** |
| `oidc.test.ts` | `sanitizeReturnTo` allow/block matrix (12+ cases) | `T-03` | Blocks open-redirect phishing on login | Allows `/rooms?a=1#b`; blocks `https://`, `//`, `/\`, `javascript:`, ctrl chars | **PASS** |
| `oidc.test.ts` | RFC 7636 PKCE `S256` challenge & auth URL | `T-03` | Verifies cryptographic code challenge binding | Checks SHA-256 base64url challenge & exact callback URI | **PASS** |
| `oidc.test.ts` | `verifyIdToken` (`RS256` JWKS, `iss`, `aud`, `nonce`) | `T-03`, `T-10` | Blocks forged or wrong-nonce ID tokens | Signs runtime RSA `id_token`; rejects wrong `nonce`/`aud`/`iss`/alg | **PASS** |
| `oidc.test.ts` | `validateSameOrigin` (`Origin` + `Referer` fallback) | `T-04` | Blocks cross-origin browser requests | Accepts exact origin; rejects foreign, missing, and subdomain lookalikes | **PASS** |
| `backchannel-logout.test.ts` | Valid `sid`-only, `sub`-only, `sid`+`sub` logout | `T-09` | Verifies all OIDC Back-Channel Logout revocation modes | Signs runtime RSA `logout_token`s → purges matching Redis sessions (`200`) | **PASS** |
| `backchannel-logout.test.ts` | Invalid `logout_token` matrix (`400`) | `T-09`, `T-10` | Blocks spoofed or malformed logout requests | Rejects missing `sid`&`sub`, missing `jti`, bad `events`, `nonce` present, bad sig | **PASS** |
| `backchannel-logout.test.ts` | Duplicate `jti` idempotent `200` | `T-09` | Prevents duplicate work on Keycloak retries | Replays `jti` → hits `bff:bcl:jti:{jti}` cache (`200`) | **PASS** |
| `backchannel-logout.test.ts` | Redis outage returns `503` | `T-09` | Signals Keycloak that revocation failed | Simulates Redis failure → returns `503` | **PASS** |
| `auth-routes.integration.test.ts` | Full `/login` → `/callback` → `/session` → `/logout` | `T-02`–`T-04` | Proves end-to-end HTTP route wiring | Invokes all Next.js Route Handlers sequentially with real cookies & mocks | **PASS** |
| `auth-routes.integration.test.ts` | Concurrent `/callback` `GETDEL` replay race | `T-03` | Proves only 1 of 2 simultaneous callbacks exchanges code | `Promise.all` of 2 identical callbacks → 1 Keycloak `/token` call, 2nd fails closed | **PASS** |
| `auth-routes.integration.test.ts` | Fixated cookie + open-redirect blocked | `T-03` | Defeats pre-login session fixation | Pre-plants cookie + `returnTo=https://evil` → mints fresh `sid`, redirects `/rooms` | **PASS** |
| `auth-routes.integration.test.ts` | Logout CSRF enforcement (`403`) | `T-04` | Blocks cross-site logout DoS | Missing/forged `X-CSRF-Token` or foreign `Origin` → `403`, session intact | **PASS** |
| `auth-routes.integration.test.ts` | Back-channel logout route HTTP integration | `T-09` | Verifies form-encoded route kills active session | Posts `logout_token` → `200`, subsequent `/api/auth/session` returns `false` | **PASS** |

---

### L.2 `IDP-T11` — BFF Proxy, Refresh Mutex & Route Integration Registry (`41` Tests)

| Test Suite | Test Case | Threat ID | Why Needed / What It Verifies | How It Works | Outcome |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `proxy-security.test.ts` | Exact 21 allowlisted prefixes & query preservation | `T-11` | Ensures every controller prefix is explicitly governed | Asserts `PROXY_ALLOWLIST.length === 21` and fixed backend origin | **PASS** |
| `proxy-security.test.ts` | Longest-prefix precedence (`/api/employee/reservations`) | `T-11`, `T-12` | Prevents broader `/api/employee` from opening mutations on reservations | `GET` allowed; `POST`/`DELETE` return `405` | **PASS** |
| `proxy-security.test.ts` | Disallowed HTTP methods (`405`) | `T-11`, `T-12` | Enforces read-only routes (`analytics`, `dashboard`, `auth/me`) | Sends `DELETE`/`POST` to read-only prefixes → `405` | **PASS** |
| `proxy-security.test.ts` | Adversarial SSRF & traversal matrix (`400`/`404`) | `T-11` | Blocks path traversal, metadata SSRF, retired endpoints | Tests `..`, `%2e%2e`, `\`, `%5c`, `%2f`, `@`, `//169.254.169.254`, `/api/auth/login`, `/actuator/env` | **PASS** |
| `proxy-security.test.ts` | Outbound header scrubbing & `X-Request-Id` validation | `T-11` | Prevents header smuggling & spoofed `Authorization`/`Host` | Strips browser `Cookie`/`Authorization`/`Host`/`X-Forwarded-*`; regenerates bad `X-Request-Id` | **PASS** |
| `proxy-security.test.ts` | Inbound `Set-Cookie` strip & `Cache-Control: no-store` | `T-02`, `T-11` | Prevents upstream cookie injection & proxy caching | Mocks upstream `Set-Cookie` → stripped; forces `no-store` | **PASS** |
| `proxy-security.test.ts` | `64 KB` body cap (`413`) | `T-11`, `API4` | Prevents memory exhaustion via oversized JSON | Accepts `65,536`B; rejects `65,537`B with `ProxyPayloadTooLargeError` | **PASS** |
| `proxy-security.test.ts` | CSRF guard (`GET` pass; mutating `Origin` + `X-CSRF-Token`) | `T-04` | Verifies dual CSRF protection on proxy mutations | Tests valid pass + missing/forged token & foreign `Origin` (`403`) | **PASS** |
| `refresh-mutex.test.ts` | Fresh token fast-path (`> 30s` remaining) | `T-09` | Avoids unnecessary Redis lock overhead | Returns existing `accessToken` with 0 lock/Keycloak calls | **PASS** |
| `refresh-mutex.test.ts` | 10-parallel-request expiry storm | `T-09` | Prevents single-use refresh-token race revocation | Fires 10 parallel refreshes → 1 Keycloak `/token` call, all 10 succeed | **PASS** |
| `refresh-mutex.test.ts` | Stale worker fenced on lost lease (`-1`) | `T-09` | Prevents expired lock holder from clobbering newer lock/session | Mock Redis changes lock owner mid-refresh → Lua returns `-1`, aborts safely | **PASS** |
| `refresh-mutex.test.ts` | Logout-wins race (`-2`) | `T-09` | Prevents in-flight refresh from resurrecting logged-out session | Deletes `bff:session:{sid}` mid-refresh → Lua returns `-2`, stays deleted (`401`) | **PASS** |
| `refresh-mutex.test.ts` | Stale `refreshVersion` fenced (`-3`) | `T-09` | Prevents older token pair overwriting newer commit | Increments `refreshVersion` mid-refresh → Lua returns `-3`, aborts | **PASS** |
| `refresh-mutex.test.ts` | Local `>= 8,000ms` abort & `1s`/`3s` timeouts (`0` retries) | `T-09` | Prevents double-spending single-use refresh tokens on timeout | Simulates slow Keycloak → aborts cleanly with zero retries | **PASS** |
| `refresh-mutex.test.ts` | `invalid_grant` atomic session purge | `T-09` | Immediately terminates compromised/replayed sessions | Mocks Keycloak `invalid_grant` → deletes session, lock & indices (`401 SESSION_EXPIRED`) | **PASS** |
| `proxy-routes.integration.test.ts` | `/api/bff/auth/me` full handler flow | `T-02`, `T-11` | Verifies auth, header scrubbing, `Set-Cookie` strip, `no-store` | Calls `GET /api/bff/auth/me` route handler with encrypted Redis session | **PASS** |
| `proxy-routes.integration.test.ts` | 10-request concurrent refresh via `/api/bff/rooms` | `T-09` | Proves end-to-end route-level refresh serialization | 10 parallel route calls → 1 Keycloak refresh, 10 `200 OK` | **PASS** |
| `proxy-routes.integration.test.ts` | Downstream `401` single retry + `invalid_grant` purge | `T-09` | Proves reactive refresh & fail-closed purge on replay | First backend `401` → refresh → `200`; `invalid_grant` → `401` + cleared cookie | **PASS** |
| `proxy-routes.integration.test.ts` | Mutating proxy CSRF (`403` vs `201`) | `T-04` | Proves route-level CSRF gate on `POST /api/bff/client/reservations` | Missing/forged CSRF or `Origin` → `403`; valid → `201` | **PASS** |
| `proxy-routes.integration.test.ts` | SSRF, retired routes, `405` & `413` blocked before backend | `T-11` | Proves zero backend calls on adversarial probes | Asserts backend mock invocation count === `0` across all probes | **PASS** |
| `proxy-routes.integration.test.ts` | Public catalog `GET` vs anonymous mutation `401` | `T-11`, `T-12` | Allows browsing rooms anonymously while blocking anonymous writes | `GET /api/bff/rooms` → `200` (no `Bearer`); `POST` → `401` | **PASS** |

---

### L.3 `IDP-T12` & `IDP-T13` — Frontend Security Cutover, Backend Matrix & Playwright E2E Registry (`42` Tests / Probes)

| Suite | Count | Scope & Verified Outcome |
| :--- | :--- | :--- |
| `frontend-security-cutover.test.ts` (`IDP-T12`) | **10 tests** | Runtime `/api/bff` + `credentials: "include"` + in-memory `X-CSRF-Token` + `401` reset + UUIDv7 paths; static repo audit proving **0** `localStorage`/`sessionStorage`, **0** `employee123`/`/api/mock`/`/debug-*`/`/test-*`, **0** `localhost:8080` or browser `Bearer` headers — **10 / 10 PASSED**. |
| `IdpThreatModelVerificationTest.java` (`IDP-T13`) | **11 tests** | Spring MVC + JPA adversarial suite covering `T-01` (Case 3 email collision & privileged JIT), `T-06`/`T-08` (BOLA `404` & `INACTIVE` employee `403`), `T-07` (integer `400`, anti-oracle `404`, zero sensitive fields), `T-11` (retired `/login`/`/register`, `TestSecurityConfig` absent from `target/classes`), `T-12` (BFLA `403` & mass-assignment invariance) — **11 / 11 PASSED**. |
| `verify-network-isolation.sh` (`IDP-T13`) | **16 probes** | Live container TCP/HTTP reachability across all 7 containers + `kc-jwks-edge` `/token` `404` + Redis `bff_app` ACL (`CONFIG`/`KEYS` `NOPERM`, `appendonly no`) — **16 / 16 PASSED**. |
| `e2e/tests/idp-security.spec.ts` (`IDP-T13`) | **4 suites** | Live headless Chromium browser + HTTP + Redis verification across `T-01`, `T-02`, `T-03`, `T-04`, `T-05`, `T-06`, `T-07`, `T-08`, `T-11`, `T-12` against all 7 containers — **4 / 4 PASSED (`7.6s`)**. |
| `artifact-hygiene-negative.spec.ts` + `inspect-e2e-artifacts.mjs` (`IDP-T13` / `CICD-012`) | **1 negative proof** | Controlled failing Playwright test carrying synthetic `Authorization: Bearer` & `bm_session` markers → `inspect-e2e-artifacts.mjs` verified **0** secret patterns, **0** forbidden capture channels (`error-context.md`, `.har`, `.zip`, `.webm`), and **`0 / 2` synthetic markers leaked** — **PASSED**. |

---

---

## Appendix M — Cryptographic Parameter Ledger & Architectural Design FAQ

### M.1 Cryptographic & Security Parameter Quick-Reference Ledger

| Parameter / Control | Configured Value | Enforcing File / Layer | Rationale |
| :--- | :--- | :--- | :--- |
| **Access Token Signature Algorithm** | `RS256` ONLY (2048/4096-bit RSA + SHA-256) | `SecurityConfig.java`, `realm-mybooking.json` | Eliminates `RS256`→`HS256` key-confusion attacks and disables algorithm negotiation. |
| **Access Token Lifespan** | `300s` (`5` minutes) | `realm-mybooking.json` | Limits blast radius of any stolen access token while keeping BFF refresh load modest. |
| **JWT Clock Skew Tolerance** | `<= 30s` (`exp`, `nbf`, future `iat`) | `SecurityConfig.java` | Tolerates minor NTP drift across nodes without opening wide replay windows. |
| **JWKS HTTP Fetch Timeouts** | `connectTimeout = 1,500ms`, `readTimeout = 2,000ms` | `SecurityConfig.java` | Prevents slow-loris or IdP outage from exhausting Tomcat request threads; fails closed on unknown `kid`. |
| **Refresh Token Policy** | Single-use rotation (`revokeRefreshToken=true`, `refreshTokenMaxReuse=0`) | `realm-mybooking.json` | Detects refresh token theft/replay immediately via `invalid_grant` and triggers BFF session purge. |
| **Password Hashing Policy** | `pbkdf2-sha512` (`210,000` iterations) | `realm-mybooking.json` | OWASP-compliant KDF isolated exclusively inside Keycloak (`keycloak-db` on internal `kc_db_net`). |
| **Brute-Force Protection** | `failureFactor = 5`, `permanentLockout = false` | `realm-mybooking.json` | Throttles credential stuffing via progressive temporary backoff without enabling permanent-lockout DoS. |
| **PKCE Challenge Method** | `S256` (`BASE64URL(SHA256(code_verifier))`) | `realm-mybooking.json`, `oidc.ts` | Prevents authorization code interception & code injection even for confidential BFF clients. |
| **OIDC Transaction Entropy & TTL** | 256-bit `txnId`, `state`, `nonce`, `code_verifier`; `EX 300` (`5m`), `GETDEL` | `oidc.ts`, `session-store.ts` | Cryptographically unguessable single-use login transactions; defeats callback replay & fixation. |
| **Session ID (`sid`) Entropy** | 256-bit CSPRNG base64url (`32` bytes) | `session-store.ts` | Opaque lookup key; zero user claims or JWT data inside browser cookie. |
| **Session Envelope Cipher** | Two-operation `AES-256-GCM` (256-bit KEK, per-session 256-bit DEK, 96-bit IVs, 128-bit tags) | `crypto.ts` | Authenticated encryption with AAD binding (`v1:wrap:` & `v1:payload:`) defeating blob swaps & rollbacks. |
| **KEK Rotation Retention Floor** | `>= 9` hours (`32,400s` = `8h` absolute TTL + `1h` grace) | `RUNBOOK-IDP-001 §2.1` | Guarantees zero-downtime key rotation; retirement requires `0` trailing decrypts AND `0` Redis `SCAN` matches. |
| **Session Lifetimes** | `1,800s` (`30m`) sliding idle; `28,800s` (`8h`) hard absolute ceiling | `config.ts`, `session-store.ts`, `realm-mybooking.json` | Aligned 1:1 between Keycloak SSO and BFF Redis; sliding TTL always bounded by `remainingUntilAbsolute`. |
| **CSRF Token Derivation** | `HMAC_SHA256(session.csrfSecret, sid)` verified with `crypto.timingSafeEqual` | `crypto.ts`, `csrf.ts` | Per-session cryptographically bound Synchronizer token held strictly in React/module memory. |
| **Distributed Refresh Lock** | `SET bff:lock:refresh:{sid} <uuid> NX PX 10000` (`10s` lease) | `refresh-mutex.ts` | Serializes concurrent expiry storms; `1s`/`3s` Keycloak timeouts (`0` retries); atomic Lua `-1`/`-2`/`-3` fencing. |
| **BFF Proxy Body Limit** | `65,536` bytes (`64 KB`) | `proxy-headers.ts` | Prevents memory exhaustion / oversized JSON DoS (`413 Payload Too Large`). |
| **Public Resource Identifier** | RFC 9562 UUIDv7 (`UuidCreator.getTimeOrderedEpoch()`, `uuid-creator:6.0.0`) | `UuidV7Generator.java`, `V11`–`V12` | Time-ordered B-tree friendly non-enumerable external keys across all 19 Tier A entities. |
| **CI Artifact Retention** | Exact `7` days (`retention-days: 7`) | `ci-pr.yml`, `stage-c-main.yml` | Minimizes retention window for CI reports; pre-upload scanner proves zero secrets/markers survive. |

---

### M.2 Architectural Design FAQ (Key Decisions Documented for Future Maintainers)

#### Q1: Why is `employee.public_id` independent from `app_user.public_id`?
Although `Employee` currently shares an internal `@MapsId` foreign key (`user_id`) with `User` inside the monolith, Phase 4 separates `auth` (`app_user`) and `operations`/`work` (`employee`) into distinct bounded-context schemas (and Phase 8 extracts `identity-service`). Giving `employee` its own independent `public_id` UUIDv7 column (`V11`–`V12`) guarantees that staff scheduling, shifts, tasks, and trainings never couple their external API contracts to `app_user.public_id`, making schema and microservice extraction non-breaking.

#### Q2: Why does `bff-redis` disable disk persistence (`--save "" --appendonly no`)?
`bff-redis` stores encrypted OAuth2 tokens (`access_token`, `refresh_token`, `id_token`) for active browser sessions. Keeping Redis strictly in RAM ensures that container volume snapshots, host disk backups, or accidental volume mounts can **never** leak session ciphertexts to persistent storage. Because session state is ephemeral and Keycloak holds durable SSO state on `kc_db_net`, a Redis restart simply prompts transparent re-authentication without any data loss.

#### Q3: How does CI automatically decide whether a PR is "security-critical"?
The `changes` job in `.github/workflows/ci-pr.yml` evaluates three deterministic rules (any one sets `security_e2e=true`):
1. **Path match:** Any modification to `infra/**`, `docker-compose*`, `**/Dockerfile`, `frontend/lib/bff/**`, `frontend/app/api/{auth,bff}/**`, `backend/src/main/java/**/{security,auth}/**`, `backend/src/main/java/**/CorsConfig.java`, `e2e/**`, E2E CI scripts, or `.github/workflows/ci-pr.yml`.
2. **Label escalation:** Adding the `security-e2e` label to any PR forces `compose-e2e-security` to run.
3. **Merge Queue & `main`:** `merge_group` and post-merge `stage-c-main.yml` **always** execute the full 5-network E2E & two-pass image scan regardless of changed paths.

#### Q4: Is `T-01`–`T-13` exhaustive for every possible future threat to MyBooking?
`T-01`–`T-13` is **exhaustive for the Milestone IdP scope** (derived via STRIDE across every identity, session, BFF proxy, API access-control, and secret-hygiene trust boundary and mapped to OWASP ASVS 5.0 L2 and OWASP API Top 10 2023). Threats outside Milestone IdP — such as zero-day dependency CVEs (covered continuously by Dependabot, Trivy `fs`/`image`, and CodeQL), future payment/PCI-DSS fraud, DDoS/WAF/KMS cloud operations (`CICD-013`–`016`), Phase 4 multi-property tenancy, and Phase 5+ Kafka/AI/IoT event security — are governed by their respective roadmap phases as this threat model evolves.

#### Q5: Why does `spring-backend` fetch JWKS via `kc-jwks-edge` in E2E instead of joining `bff_idp_net`?
Joining `spring-backend` to `bff_idp_net` would give the backend container direct TCP access to Keycloak's `/token` and `/admin` endpoints — violating our 5-network isolation invariant (`SEC-IAM-006`). In production, `spring-backend` fetches public JWKS over HTTPS from Keycloak's public edge ingress. In `docker-compose.e2e.yml`, `kc-jwks-edge` (`nginx:1.27.3-alpine`) mirrors that exact production boundary: it proxies **only** `GET /realms/mybooking/protocol/openid-connect/certs` and returns `404` on `/token`, `/admin`, and every other path — proven live by `scripts/ci/verify-network-isolation.sh`.

#### Q6: Why is `TestSecurityConfig` kept strictly in `backend/src/test/java/` instead of using `@Profile("test")` in `src/main/java/`?
Placing test-only authentication shortcuts in `src/main/java/` guarded only by `@Profile("test")` creates a latent production risk if a deployment environment variable accidentally activates the `test` profile (`T-11`). Keeping `TestSecurityConfig` exclusively under `backend/src/test/java/` ensures Maven **never compiles it into `target/classes` or the production JAR** — verified automatically on every build by `IdpThreatModelVerificationTest#testSecurityConfigAbsentFromProductionClasses` and `FailFastSecretStartupTest`.

#### Q7: Why did we run a negative synthetic-marker artifact test instead of just trusting Playwright's `trace: "off"`?
Trusting configuration flags without negative proof is how CI secret leaks happen in practice. When we executed `run-artifact-hygiene-negative-test.mjs` for the first time, it **immediately caught Playwright 1.65 writing `error-context.md`** containing our synthetic bearer and cookie markers despite `trace: "off"`, `screenshot: "off"`, and `video: "off"`! Adding `preserveOutput: "never"` and banning `error-context.md` in `inspect-e2e-artifacts.mjs` eliminated the leak permanently and gave us continuous empirical proof (`0 / 2` markers leaked) on every CI run.

#### Q8: What is the relationship between Gate 4 (`CICD-012` / `IDP-T13`) and Gate 5 (`IDP-T14`)?
- **Gate 4 (Milestone IdP Integration Complete)** proves that the complete 7-container, 5-network system builds cleanly, passes two-pass `trivy image` scanning, passes `V1`–`V12` (`23` entities) on PostgreSQL `16.6`, passes `16 / 16` live network-isolation checks, passes Playwright `T-01`–`T-13`, and leaks `0` secrets into `7`-day CI artifacts on GitHub Actions (`603254f`).
- **Gate 5 (Final Milestone IdP Closure & Phase 4 Go/No-Go)** builds directly on Gate 4 by proving **operational readiness** (`RUNBOOK-IDP-001`, live KEK `SCAN`, live emergency session kill, live `keycloak-db` wipe-and-restore DR drill preserving `publicId`) and compiling this complete audit record (`SIGNOFF-IDP-001`) so Phase 4 (`V13__*`) can open on a rock-solid, zero-trust foundation.

---

---

## Appendix N — Production Observability, Security Audit Log Catalog & SIEM Alert Specifications

To sustain the security posture proven in Milestone IdP across production operations, every identity and session component emits structured, secret-scrubbed telemetry ready for Prometheus, OpenTelemetry, and SIEM ingestion.

### N.1 Structured `SECURITY_AUDIT` Log Event Catalog (Spring Boot & Next.js BFF)

| Event Code | Emitting Component | Severity | Trigger Condition | Fields Logged (Strict PII/Secret Redaction) | Prohibited Fields (NEVER Logged) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `SECURITY_AUDIT [CASE_3_EMAIL_COLLISION]` | `JwtAuthenticationConverter` | **HIGH** | Unmapped `(iss, sub)` collides with existing `app_user` email during runtime request | `iss`, `sub`, timestamp, `X-Request-Id` | Raw JWT, `Authorization`, victim password/PII |
| `SECURITY_AUDIT [CASE_3_RACE_COLLISION]` | `JwtAuthenticationConverter` | **HIGH** | Concurrent JIT race resolved to an email collision rather than same `(iss, sub)` | `iss`, `sub`, timestamp, `X-Request-Id` | Raw JWT, `Authorization`, email plaintext |
| `SECURITY_AUDIT [JIT_UNVERIFIED_EMAIL]` | `JwtAuthenticationConverter` | **MEDIUM** | Unmapped identity attempted JIT with `email_verified != true` | `iss`, `sub`, `email_verified=false` | Raw JWT, `Authorization` |
| `SECURITY_AUDIT [JIT_PRIVILEGED_ROLE_DENIED]` | `JwtAuthenticationConverter` | **CRITICAL** | Unmapped identity attempted JIT carrying `ROLE_ADMIN` or `ROLE_EMPLOYEE` | `iss`, `sub`, `appRoles` | Raw JWT, `Authorization` |
| `SECURITY_AUDIT [JIT_MISSING_CLIENT_ROLE]` | `JwtAuthenticationConverter` | **MEDIUM** | Unmapped identity lacked `ROLE_CLIENT` in `realm_access.roles` | `iss`, `sub`, `appRoles` | Raw JWT, `Authorization` |
| `SECURITY_AUDIT [ACCOUNT_DISABLED]` | `JwtAuthenticationConverter` | **MEDIUM** | Authenticated user with `app_user.enabled = false` presented valid unexpired `RS256` token | `publicId`, `iss`, `sub` | Raw JWT, `Authorization` |
| `SECURITY_AUDIT [INACTIVE_EMPLOYEE_DENIED]` | `JwtAuthenticationConverter` | **MEDIUM** | `ROLE_EMPLOYEE` user without `EmployeeStatus.ACTIVE` attempted API access | `publicId`, `employeeStatus` | Raw JWT, `Authorization` |
| `SECURITY_AUDIT [ROLE_DIVERGENCE]` | `JwtAuthenticationConverter` | **MEDIUM** | Keycloak `realm_access.roles` diverged from authoritative `app_user.role` | `publicId`, `dbRole`, `jwtRoles` | Raw JWT, `Authorization` |
| `BFF_CSRF_REJECTED` | `frontend/lib/bff/csrf.ts` | **HIGH** | Missing/mismatched `X-CSRF-Token` or foreign `Origin`/`Referer` on mutating route | `method`, `path`, `X-Request-Id`, reason | `bm_session`, `csrfToken`, `csrfSecret` |
| `BFF_SSRF_BLOCKED` | `frontend/lib/bff/proxy-allowlist.ts` | **HIGH** | Path traversal (`..`, `%2e`, `\`, `@`, `//`), retired route, or unknown prefix | `method`, sanitized path, `X-Request-Id` | `bm_session`, `Authorization` |
| `BFF_REFRESH_INVALID_GRANT` | `frontend/lib/bff/refresh-mutex.ts` | **HIGH** | Keycloak rejected refresh token (`invalid_grant` — possible token replay/theft) | `sub`, `X-Request-Id`, action=`SESSION_PURGED` | `refresh_token`, `access_token`, `bm_session` |
| `BFF_BACKCHANNEL_LOGOUT_APPLIED` | `frontend/lib/bff/backchannel-logout.ts` | **INFO** | Valid `RS256` `logout_token` purged Redis sessions | `jti`, `purgedCount`, mode (`sid`/`sub`/`both`) | Raw `logout_token`, `bm_session` |
| `BFF_ENVELOPE_AUTH_FAILED` | `frontend/lib/bff/crypto.ts` | **CRITICAL** | AES-256-GCM tag failure on `wrappedDek` or `payload` (tampering/blob swap/missing KEK) | `keyVersion`, `X-Request-Id` | Ciphertext, KEK, DEK, `bm_session` |

---

### N.2 Key Operational Metrics & Recommended Alert Thresholds

| Metric Name | Component | Type | Alert Condition | Runbook Action |
| :--- | :--- | :--- | :--- | :--- |
| `bff_session_decrypt_total{key_version}` | `nextjs-bff` | Counter | Must equal **`0`** over trailing `1h` before retiring `key_version` | `RUNBOOK-IDP-001 §2.1` (KEK safe retirement gate) |
| `bff_refresh_mutex_lock_contention_total` | `nextjs-bff` | Counter | Spike `> 50` / 5m | Check Keycloak `/token` latency & Redis latency |
| `bff_refresh_mutex_lua_fence_total{code}` | `nextjs-bff` | Counter | `code="-1"` (lost lease) `> 5` / 15m | Investigate Keycloak timeout spikes (`> 8s` approaching 10s lease) |
| `bff_refresh_invalid_grant_total` | `nextjs-bff` | Counter | `>= 3` / 10m for same `sub` | `RUNBOOK-IDP-001 §5.2` (possible refresh-token theft; kill sessions) |
| `bff_redis_unavailable_total` | `nextjs-bff` | Counter | `>= 1` sustained `> 30s` | Check `bff-redis` container health & `bff_redis_net` connectivity |
| `spring_security_jwt_validation_failures_total{reason}` | `spring-backend` | Counter | Spike in `invalid_signature` or `unknown_kid` | Verify JWKS endpoint health (`RUNBOOK-IDP-001 §3`) or active forgery probe |
| `keycloak_login_error_total{error}` | `keycloak` | Counter | `>= 20` / 5m per IP or username | Verify brute-force progressive delay & edge WAF rate limiting |
| `keycloak_db_backup_age_seconds` | Backup Cron | Gauge | `> 86,400s` (24h) | Re-run encrypted `pg_dump -Fc` (`RUNBOOK-IDP-001 §4.1`) |

---

### N.3 Operational Telemetry Scrubbing Invariants (`T-13`)

Every production log pipeline (Fluent Bit / Vector / OpenTelemetry Collector) MUST enforce redaction filters mirroring `scripts/ci/inspect-e2e-artifacts.mjs`:
1. **HTTP Headers Dropped Before Span/Log Export:** `Authorization`, `Cookie`, `Set-Cookie`, `X-CSRF-Token`, `Proxy-Authorization`.
2. **Regex Redaction Patterns Applied to Log Bodies:**
   - JWTs: `eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}` → `[REDACTED_JWT]`
   - Session Cookies: `(__Host-)?bm_session=[A-Za-z0-9._~+/-]+` → `[REDACTED_SESSION_COOKIE]`
   - PKCE & OAuth Secrets: `(code_verifier|client_secret|refresh_token|access_token|id_token)[=:"'\s]+[^&\s"',}]+` → `[REDACTED_OAUTH_SECRET]`
3. **CI Artifact Guard:** Every PR and post-merge Stage C run enforces `preserveOutput: "never"`, `scripts/ci/inspect-e2e-artifacts.mjs`, `scripts/ci/run-artifact-hygiene-negative-test.mjs`, and `retention-days: 7`.

---

---

## Appendix O — On-Call Security Incident Quick-Response Cards

These quick-response cards summarize the immediate containment actions from `docs/runbooks/idp-operations.md` (`RUNBOOK-IDP-001`) for the four highest-severity Milestone IdP security incidents.

### Card O.1 — Compromised Staff or Admin Account
1. **Immediate Containment (`< 30s`):**
   - Set `app_user.enabled = false` (and `employee.status = 'INACTIVE'` for staff) in `app-db` → blocks all unexpired `< 5m` `RS256` tokens immediately with `403 ACCOUNT_DISABLED`.
   - Disable the user in Keycloak Admin Console and click **Logout all sessions** (triggers OIDC Back-Channel Logout to `nextjs-bff`).
   - Run the Redis `bff:idx:sub:{sub}` emergency purge (`RUNBOOK-IDP-001 §5.2`) → active `bm_session` cookies immediately return `401`.
2. **Investigation & Recovery:**
   - Correlate `X-Request-Id` across BFF & Spring Boot logs; inspect `SECURITY_AUDIT` entries and Keycloak Admin/Login events.
   - Force `UPDATE_PASSWORD` + MFA re-enrollment in Keycloak before re-enabling `app_user.enabled = true`.

### Card O.2 — Suspected BFF Master KEK Compromise (`BFF_MASTER_KEK_JSON`)
1. **Immediate Containment (`< 60s`):**
   - Generate a fresh 256-bit KEK (`openssl rand -base64 32`) in KMS/Vault as `"v_emergency"`.
   - Replace `BFF_MASTER_KEK_JSON` with **only** `"v_emergency"` (intentionally removing the compromised key so every session encrypted under it fails closed with `401`).
   - Rotate `OIDC_TXN_SECRET` and `KC_CLIENT_SECRET_BFF` simultaneously.
   - Perform rolling restart of `nextjs-bff`.
2. **Verification:**
   - Confirm active sessions encrypted under the old key fail closed (`401`) and fresh PKCE logins succeed cleanly under `"v_emergency"`.

### Card O.3 — Suspected Keycloak `RS256` Signing Key Compromise
1. **Immediate Containment (`< 60s`):**
   - In Keycloak Admin Console → **Realm Settings → Keys**, disable & delete the compromised `RS256` provider and promote a fresh `RS256` provider.
   - Set **Realm Settings → Tokens → Not Before = Push Now** (invalidates all previously issued tokens).
   - Execute **Sessions → Logout all** to push signed Back-Channel Logout tokens to `nextjs-bff`.
2. **Verification:**
   - Confirm `curl -fsS ${APP_SECURITY_JWK_SET_URI}` publishes **only** the new `kid`.
   - Confirm Spring Boot rejects any token signed by the retired `kid` with `401 Unauthorized`.

### Card O.4 — Suspected `bff-redis` Unauthorized Read / Memory Snapshot Exposure
1. **Risk Assessment:**
   - Because `bff-redis` runs RAM-only (`--save "" --appendonly no`) and every `bff:session:{sid}` value is sealed with two-operation AES-256-GCM envelope encryption (`crypto.ts`), raw Redis data contains **zero plaintext JWTs** as long as `BFF_MASTER_KEK_JSON` was not also compromised.
2. **Containment (Defense-in-Depth):**
   - Rotate `REDIS_PASSWORD` (`bff_app` ACL user) and verify `bff_redis_net` isolation (`./scripts/ci/verify-network-isolation.sh`).
   - If KEK exposure cannot be ruled out, execute **Card O.2** immediately.
   - Verify `REDIS_URL` uses `rediss://` TLS over any non-private network hop.

---

---

## Appendix P — Pull Request & Merge Commit Audit Trail (`personal/main`)

| Wave / Workstream | Cards | Merge Commit on `personal/main` | Scope Verified in CI (`ci-required-gate`) |
| :--- | :--- | :--- | :--- |
| **CI/CD Stages A–C (Gates 0–3)** | `CICD-001`–`CICD-011` | Merged prior to `040ab31` | Lockfiles, Surefire/Failsafe, `ci-pr.yml`, Gitleaks, Trivy `fs`, `CICD-008` exceptions, CodeQL read-only PR + `main`, `lint-infra-policy.sh`, `V9`–`V12` PG gate. |
| **IdP Workstreams 1–4** | `IDP-T01`–`IDP-T09` | `040ab31` | 5-network Compose, Keycloak `26.4.0` realm-as-code, Flyway `V9`–`V12`, 23 JPA entities, `RS256` JWKS `NimbusJwtDecoder`, Case 1/2/3 identity resolution, all 18 controllers on UUIDv7 + `HotelSecurityEvaluator`. |
| **IdP Workstream 5 — PR 1** | `IDP-T10` | `ad43ccf` (PR #11) | Next.js OIDC BFF core (`config`, `crypto`, `redis`, `session-store`, `oidc`, `backchannel-logout`), 5 `/api/auth/*` routes, Vitest harness (`61 / 61` tests). |
| **IdP Workstream 5 — PR 2** | `IDP-T11` | `6f305f2` (PR #12) | Next.js BFF API proxy (`proxy-allowlist`, `proxy-headers`, `csrf`, `refresh-mutex`, `proxy-handler`), `/api/bff/auth/me` & `/api/bff/[...path]` (`102 / 102` tests). |
| **IdP Workstream 5 — PR 3** | `IDP-T12` | `efeaa04` (PR #13) | Unified `AuthProvider`, `csrf-memory.ts`, eradication of `employee123`/`/api/mock`/`/debug-*`/`/test-*`/`localStorage`, `CorsConfig` hardening, UUIDv7 UI cutover (`112 / 112` tests + live 4/4 manual smoke test). |
| **IdP Workstream 6 — PR 1** | `IDP-T13` | `c7981b4` (PR #14) | Multi-stage Dockerfiles, `docker-compose.e2e.yml`, `verify-network-isolation.sh` (`16 / 16`), `IdpThreatModelVerificationTest` (`11 / 11`, `1,253` backend total), Playwright `e2e/` (`4 / 4`), `inspect-e2e-artifacts.mjs` & synthetic-marker negative proof (`0 / 2` leaked), concurrent JIT race fix. |
| **IdP Workstream 6 — PR 2** | `CICD-012` | `603254f` (PR #15) | `compose-e2e-security` in `ci-pr.yml` + `ci-required-gate`, two-pass `trivy image` (`0` blocking CVEs), Dockerfile OS/npm hardening, `V1-V12` label update, post-merge `.github/workflows/stage-c-main.yml`. |
| **IdP Workstream 7 — Final Closure** | `IDP-T14` | `feat/idp-t14-runbooks-dr-signoff` *(this PR)* | Operational security runbook (`docs/runbooks/idp-operations.md`), 3/3 live executed drills (KEK `SCAN`, emergency session kill, `keycloak-db` wipe & restore), this Final Sign-Off Report (`SIGNOFF-IDP-001`), and `docs/roadmap/15-phase-roadmap.md` `V13__*` Phase 4 handover. |

---

*End of Report — `SIGNOFF-IDP-001` (MyBooking Milestone IdP & CI/CD Foundation Final Sign-Off Report).*

import "server-only";

import crypto from "node:crypto";
import type { BffConfig } from "@/lib/bff/config";
import { encryptSessionEnvelope, type SessionPayload } from "@/lib/bff/crypto";
import { getTokenUrl } from "@/lib/bff/oidc";
import { BffRedisUnavailableError, type BffRedisLike } from "@/lib/bff/redis";
import {
  calculateSessionTtlSeconds,
  deleteSession,
  getSession,
  refreshLockKey,
  sessionKey,
  type LoadedSession,
} from "@/lib/bff/session-store";

export const REFRESH_BUFFER_MS = 30_000; // Refresh when <= 30s remaining
export const REFRESH_LOCK_LEASE_MS = 10_000; // 10-second distributed lock lease
export const REFRESH_LOCAL_ABORT_MS = 8_000; // Secondary local safeguard < 10s lease
export const REFRESH_KEYCLOAK_CONNECT_TIMEOUT_MS = 1_000;
export const REFRESH_KEYCLOAK_RESPONSE_TIMEOUT_MS = 3_000;
export const REFRESH_CONTENDER_POLL_INTERVAL_MS = 100;
export const REFRESH_CONTENDER_MAX_WAIT_MS = 4_000;

/**
 * Atomic refresh commit & unlock script:
 *  KEYS[1] = bff:lock:refresh:{sid}
 *  KEYS[2] = bff:session:{sid}
 *  ARGV[1] = lockOwnerUuid
 *  ARGV[2] = expectedRefreshVersion
 *  ARGV[3] = newEnvelopeJson
 *  ARGV[4] = nextTtlSeconds
 *
 * Returns:
 *   1  = committed new envelope with EX and deleted lock
 *  -1  = lock lease lost (current owner mismatch); aborts without touching session or lock
 *  -2  = session deleted (logout won during refresh); deletes lock, never resurrects session
 *  -3  = stale refreshVersion; deletes lock and aborts overwrite
 */
export const REFRESH_COMMIT_AND_UNLOCK_LUA = `
local lockKey = KEYS[1]
local sessionKey = KEYS[2]
local expectedOwner = ARGV[1]
local expectedVersion = tonumber(ARGV[2])
local newEnvelopeJson = ARGV[3]
local nextTtlSeconds = tonumber(ARGV[4])

local currentOwner = redis.call("GET", lockKey)
if currentOwner ~= expectedOwner then
  return -1
end

local currentSessionJson = redis.call("GET", sessionKey)
if not currentSessionJson then
  redis.call("DEL", lockKey)
  return -2
end

local ok, decoded = pcall(cjson.decode, currentSessionJson)
if not ok or not decoded or tonumber(decoded.refreshVersion) ~= expectedVersion then
  redis.call("DEL", lockKey)
  return -3
end

redis.call("SET", sessionKey, newEnvelopeJson, "EX", nextTtlSeconds)
redis.call("DEL", lockKey)
return 1
`;

export const RELEASE_LOCK_IF_OWNER_LUA = `
if redis.call("GET", KEYS[1]) == ARGV[1] then
  return redis.call("DEL", KEYS[1])
end
return 0
`;

export type RefreshResult =
  | { status: "ok"; session: LoadedSession; refreshed: boolean }
  | { status: "expired"; code: "SESSION_EXPIRED" }
  | { status: "unavailable"; code: "REFRESH_UNAVAILABLE" };

export interface RefreshTokenEndpointResponse {
  accessToken: string;
  refreshToken: string;
  idToken?: string;
  expiresIn: number;
}

type KeycloackRefreshOutcome =
  | { ok: true; tokens: RefreshTokenEndpointResponse }
  | { ok: false; invalidGrant: boolean };

export interface RefreshMutexOptions {
  forceRefresh?: boolean;
  now?: () => number;
  sleep?: (ms: number) => Promise<void>;
  fetchImpl?: typeof fetch;
  pollIntervalMs?: number;
  contenderMaxWaitMs?: number;
  keycloakResponseTimeoutMs?: number;
}

export function needsTokenRefresh(
  session: LoadedSession,
  nowMs: number,
  forceRefresh = false,
): boolean {
  if (forceRefresh) return true;
  return session.payload.expiresAt - nowMs <= REFRESH_BUFFER_MS;
}

function defaultSleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function callKeycloakRefresh(
  config: BffConfig,
  refreshToken: string,
  fetchImpl: typeof fetch,
  timeoutMs: number,
): Promise<KeycloackRefreshOutcome> {
  if (!refreshToken) {
    return { ok: false, invalidGrant: true };
  }

  const body = new URLSearchParams({
    grant_type: "refresh_token",
    client_id: config.kcClientId,
    client_secret: config.kcClientSecretBff,
    refresh_token: refreshToken,
  });

  // Zero automatic retries; strict bounded timeout (3s total / 1s connect budget)
  let response: Response;
  try {
    response = await fetchImpl(getTokenUrl(config), {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Accept: "application/json",
      },
      body: body.toString(),
      cache: "no-store",
      signal: AbortSignal.timeout(timeoutMs),
    });
  } catch {
    return { ok: false, invalidGrant: false };
  }

  if (response.status >= 400 && response.status < 500) {
    return { ok: false, invalidGrant: true };
  }
  if (!response.ok) {
    return { ok: false, invalidGrant: false };
  }

  let json: Record<string, unknown>;
  try {
    json = (await response.json()) as Record<string, unknown>;
  } catch {
    return { ok: false, invalidGrant: false };
  }

  const accessToken = typeof json.access_token === "string" ? json.access_token : "";
  const nextRefreshToken =
    typeof json.refresh_token === "string" && json.refresh_token
      ? json.refresh_token
      : refreshToken;
  const idToken = typeof json.id_token === "string" ? json.id_token : undefined;
  const expiresIn = typeof json.expires_in === "number" && json.expires_in > 0 ? json.expires_in : 300;

  if (!accessToken) {
    return { ok: false, invalidGrant: false };
  }

  return {
    ok: true,
    tokens: {
      accessToken,
      refreshToken: nextRefreshToken,
      idToken,
      expiresIn,
    },
  };
}

async function releaseLockBestEffort(
  redis: BffRedisLike,
  lockKey: string,
  lockOwnerUuid: string,
): Promise<void> {
  try {
    await redis.eval(RELEASE_LOCK_IF_OWNER_LUA, 1, lockKey, lockOwnerUuid);
  } catch {
    // Best-effort unlock; lock expires automatically via PX 10000
  }
}

async function purgeExpiredSession(
  sid: string,
  config: BffConfig,
  redis: BffRedisLike,
  lockKey: string,
  lockOwnerUuid: string,
  indices: { kcsid?: string; sub?: string },
): Promise<void> {
  await deleteSession(sid, config, redis, indices).catch(() => undefined);
  await releaseLockBestEffort(redis, lockKey, lockOwnerUuid);
}

/**
 * Coordinates single-flight OAuth2 token refreshes across concurrent requests
 * sharing the same BFF session ID using a 10-second Redis distributed mutex
 * and atomic `REFRESH_COMMIT_AND_UNLOCK_LUA` fencing.
 */
export async function ensureFreshSession(
  initialSession: LoadedSession,
  config: BffConfig,
  redis: BffRedisLike,
  options: RefreshMutexOptions = {},
): Promise<RefreshResult> {
  const now = options.now ?? Date.now;
  const sleep = options.sleep ?? defaultSleep;
  const fetchImpl = options.fetchImpl ?? fetch;
  const pollIntervalMs = options.pollIntervalMs ?? REFRESH_CONTENDER_POLL_INTERVAL_MS;
  const contenderMaxWaitMs = options.contenderMaxWaitMs ?? REFRESH_CONTENDER_MAX_WAIT_MS;
  const kcTimeoutMs = options.keycloakResponseTimeoutMs ?? REFRESH_KEYCLOAK_RESPONSE_TIMEOUT_MS;
  const forceRefresh = options.forceRefresh ?? false;

  const startMs = now();
  if (!needsTokenRefresh(initialSession, startMs, forceRefresh)) {
    return { status: "ok", session: initialSession, refreshed: false };
  }

  const sid = initialSession.sid;
  const expectedRefreshVersion = initialSession.envelope.refreshVersion;
  const lockKey = refreshLockKey(sid);
  const lockOwnerUuid = crypto.randomUUID();

  let lockAcquired: unknown;
  try {
    lockAcquired = await redis.call(
      "SET",
      lockKey,
      lockOwnerUuid,
      "NX",
      "PX",
      REFRESH_LOCK_LEASE_MS,
    );
  } catch (err) {
    throw new BffRedisUnavailableError("Failed to acquire refresh lock", err);
  }

  if (lockAcquired === "OK") {
    // Lock holder path: double-checked locking before calling Keycloak
    const latest = await getSession(sid, config, redis, { touch: false, nowMs: now() });
    if (!latest) {
      await releaseLockBestEffort(redis, lockKey, lockOwnerUuid);
      return { status: "expired", code: "SESSION_EXPIRED" };
    }

    if (
      latest.envelope.refreshVersion > expectedRefreshVersion ||
      (!forceRefresh && !needsTokenRefresh(latest, now(), false))
    ) {
      await releaseLockBestEffort(redis, lockKey, lockOwnerUuid);
      return { status: "ok", session: latest, refreshed: true };
    }

    const holderVersion = latest.envelope.refreshVersion;
    const refreshStartMs = now();

    const kcOutcome = await callKeycloakRefresh(
      config,
      latest.payload.refreshToken,
      fetchImpl,
      kcTimeoutMs,
    );

    if (!kcOutcome.ok) {
      if (kcOutcome.invalidGrant) {
        await purgeExpiredSession(sid, config, redis, lockKey, lockOwnerUuid, {
          kcsid: latest.payload.kcsid,
          sub: latest.payload.sub,
        });
        return { status: "expired", code: "SESSION_EXPIRED" };
      }
      await releaseLockBestEffort(redis, lockKey, lockOwnerUuid);
      return { status: "unavailable", code: "REFRESH_UNAVAILABLE" };
    }

    const afterKcMs = now();
    // Secondary local safeguard: abort before committing if elapsed >= 8,000ms
    if (afterKcMs - refreshStartMs >= REFRESH_LOCAL_ABORT_MS) {
      await releaseLockBestEffort(redis, lockKey, lockOwnerUuid);
      return { status: "unavailable", code: "REFRESH_UNAVAILABLE" };
    }

    const nextTtlSeconds = calculateSessionTtlSeconds(
      afterKcMs,
      latest.payload.absoluteExpiresAt,
      config.sessionIdleTtlSeconds,
    );
    if (nextTtlSeconds <= 0) {
      await purgeExpiredSession(sid, config, redis, lockKey, lockOwnerUuid, {
        kcsid: latest.payload.kcsid,
        sub: latest.payload.sub,
      });
      return { status: "expired", code: "SESSION_EXPIRED" };
    }

    const nextVersion = holderVersion + 1;
    const nextPayload: SessionPayload = {
      ...latest.payload,
      accessToken: kcOutcome.tokens.accessToken,
      refreshToken: kcOutcome.tokens.refreshToken,
      idToken: kcOutcome.tokens.idToken ?? latest.payload.idToken,
      expiresAt: afterKcMs + kcOutcome.tokens.expiresIn * 1000,
    };
    const nextEnvelope = encryptSessionEnvelope(sid, nextVersion, nextPayload, config.kekKeyring);

    let commitCode: number;
    try {
      const rawCommit = await redis.eval(
        REFRESH_COMMIT_AND_UNLOCK_LUA,
        2,
        lockKey,
        sessionKey(sid),
        lockOwnerUuid,
        holderVersion,
        JSON.stringify(nextEnvelope),
        nextTtlSeconds,
      );
      commitCode = Number(rawCommit);
    } catch (err) {
      throw new BffRedisUnavailableError("Failed to commit refreshed session", err);
    }

    if (commitCode === 1) {
      return {
        status: "ok",
        refreshed: true,
        session: {
          sid,
          payload: nextPayload,
          envelope: nextEnvelope,
          remainingAbsoluteSeconds: Math.max(
            0,
            Math.floor((nextPayload.absoluteExpiresAt - afterKcMs) / 1000),
          ),
        },
      };
    }

    if (commitCode === -2) {
      // Logout won during in-flight refresh; session stays deleted
      return { status: "expired", code: "SESSION_EXPIRED" };
    }

    // -1 (lock lease lost) or -3 (stale refreshVersion): re-read latest if available
    const refreshedByOther = await getSession(sid, config, redis, { touch: false, nowMs: now() });
    if (!refreshedByOther) {
      return { status: "expired", code: "SESSION_EXPIRED" };
    }
    if (refreshedByOther.envelope.refreshVersion > holderVersion) {
      return { status: "ok", session: refreshedByOther, refreshed: true };
    }
    return { status: "unavailable", code: "REFRESH_UNAVAILABLE" };
  }

  // Contender path: poll bff:session:{sid} every 100ms up to 4,000ms
  const deadlineMs = now() + contenderMaxWaitMs;
  while (now() < deadlineMs) {
    await sleep(pollIntervalMs);
    const current = await getSession(sid, config, redis, { touch: false, nowMs: now() });
    if (!current) {
      return { status: "expired", code: "SESSION_EXPIRED" };
    }
    if (
      current.envelope.refreshVersion > expectedRefreshVersion ||
      (!forceRefresh && !needsTokenRefresh(current, now(), false))
    ) {
      return { status: "ok", session: current, refreshed: true };
    }
  }

  return { status: "unavailable", code: "REFRESH_UNAVAILABLE" };
}

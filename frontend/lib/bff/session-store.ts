import "server-only";

import type { BffConfig } from "@/lib/bff/config";
import {
  BffCryptoError,
  decryptOidcTxnRecord,
  decryptSessionEnvelope,
  encryptOidcTxnRecord,
  encryptSessionEnvelope,
  generateSessionId,
  type EncryptedSessionEnvelope,
  type OidcTransactionPayload,
  type SessionPayload,
} from "@/lib/bff/crypto";
import { BffRedisUnavailableError, type BffRedisLike } from "@/lib/bff/redis";

export const SESSION_KEY_PREFIX = "bff:session:";
export const OIDC_TXN_KEY_PREFIX = "bff:oidc_txn:";
export const KCSID_INDEX_PREFIX = "bff:idx:kcsid:";
export const SUB_INDEX_PREFIX = "bff:idx:sub:";
export const LOGOUT_JTI_PREFIX = "bff:logout:jti:";
export const REFRESH_LOCK_PREFIX = "bff:lock:refresh:";

export const BACKCHANNEL_LOGOUT_JTI_TTL_SECONDS = 300;

export function sessionKey(sid: string): string {
  return `${SESSION_KEY_PREFIX}${sid}`;
}

export function oidcTxnKey(txnId: string): string {
  return `${OIDC_TXN_KEY_PREFIX}${txnId}`;
}

export function kcSidIndexKey(kcSid: string): string {
  return `${KCSID_INDEX_PREFIX}${kcSid}`;
}

export function subIndexKey(sub: string): string {
  return `${SUB_INDEX_PREFIX}${sub}`;
}

export function logoutJtiKey(jti: string): string {
  return `${LOGOUT_JTI_PREFIX}${jti}`;
}

export function refreshLockKey(sid: string): string {
  return `${REFRESH_LOCK_PREFIX}${sid}`;
}

/**
 * Computes sliding idle TTL bounded strictly by remaining absolute lifetime:
 *   EX = min(idleTtlSeconds, remainingSecondsUntilAbsoluteExpiry)
 * Returns 0 when the hard absolute lifetime has been reached or exceeded.
 */
export function calculateSessionTtlSeconds(
  nowMs: number,
  absoluteExpiresAtMs: number,
  idleTtlSeconds: number,
): number {
  const remainingMs = absoluteExpiresAtMs - nowMs;
  if (remainingMs <= 0) {
    return 0;
  }
  const remainingSeconds = Math.floor(remainingMs / 1000);
  if (remainingSeconds <= 0) {
    return 0;
  }
  return Math.min(idleTtlSeconds, remainingSeconds);
}

/**
 * Atomic back-channel logout purge script:
 *  KEYS[1] = bff:logout:jti:{jti}
 *  KEYS[2] = bff:idx:kcsid:{kcSid} (or empty string)
 *  KEYS[3] = bff:idx:sub:{sub} (or empty string)
 *  ARGV[1] = jtiTtlSeconds (300)
 *  ARGV[2] = sessionKeyPrefix ("bff:session:")
 *  ARGV[3] = hasKcSid ("1" | "0")
 *  ARGV[4] = hasSub ("1" | "0")
 *
 * Returns [purgedCount, isDuplicate (0 | 1)].
 * - Sets JTI marker with NX EX 300; duplicate JTI returns [0, 1] idempotently.
 * - sid-only: purges all sids in KEYS[2] and deletes KEYS[2].
 * - sub-only: purges all sids in KEYS[3] and deletes KEYS[3].
 * - sid+sub: purges intersection (SINTER KEYS[2] KEYS[3]) so only sessions matching
 *   both kcSid and sub are removed, updating both index sets cleanly.
 */
export const BACKCHANNEL_LOGOUT_PURGE_LUA = `
local jtiKey = KEYS[1]
local kcSidKey = KEYS[2]
local subKey = KEYS[3]
local jtiTtl = tonumber(ARGV[1])
local sessionPrefix = ARGV[2]
local hasKcSid = ARGV[3] == "1"
local hasSub = ARGV[4] == "1"

local marked = redis.call("SET", jtiKey, "1", "EX", jtiTtl, "NX")
if not marked then
  return {0, 1}
end

local sids = {}
if hasKcSid and hasSub then
  sids = redis.call("SINTER", kcSidKey, subKey)
elseif hasKcSid then
  sids = redis.call("SMEMBERS", kcSidKey)
elseif hasSub then
  sids = redis.call("SMEMBERS", subKey)
end

local purged = 0
for _, sid in ipairs(sids) do
  purged = purged + redis.call("DEL", sessionPrefix .. sid)
  if hasKcSid then
    redis.call("SREM", kcSidKey, sid)
  end
  if hasSub then
    redis.call("SREM", subKey, sid)
  end
end

if hasKcSid and not hasSub then
  redis.call("DEL", kcSidKey)
end
if hasSub and not hasKcSid then
  redis.call("DEL", subKey)
end

return {purged, 0}
`;

export interface CreatedSession {
  sid: string;
  envelope: EncryptedSessionEnvelope;
  ttlSeconds: number;
}

export interface LoadedSession {
  sid: string;
  payload: SessionPayload;
  envelope: EncryptedSessionEnvelope;
  remainingAbsoluteSeconds: number;
}

export interface BackchannelPurgeResult {
  purgedCount: number;
  duplicate: boolean;
}

async function withRedisGuard<T>(operation: () => Promise<T>): Promise<T> {
  try {
    return await operation();
  } catch (err) {
    if (err instanceof BffRedisUnavailableError || err instanceof BffCryptoError) {
      throw err;
    }
    throw new BffRedisUnavailableError("Redis session store command failed", err);
  }
}

export async function createSession(
  payload: SessionPayload,
  config: BffConfig,
  redis: BffRedisLike,
  nowMs = Date.now(),
): Promise<CreatedSession> {
  const ttlSeconds = calculateSessionTtlSeconds(
    nowMs,
    payload.absoluteExpiresAt,
    config.sessionIdleTtlSeconds,
  );
  if (ttlSeconds <= 0) {
    throw new Error("Cannot create session with expired absoluteExpiresAt");
  }

  const sid = generateSessionId();
  const envelope = encryptSessionEnvelope(sid, 1, payload, config.kekKeyring);
  const serialized = JSON.stringify(envelope);

  await withRedisGuard(async () => {
    await redis.set(sessionKey(sid), serialized, "EX", ttlSeconds);
    if (payload.kcsid) {
      const kKey = kcSidIndexKey(payload.kcsid);
      await redis.sadd(kKey, sid);
      await redis.expire(kKey, config.sessionAbsoluteTtlSeconds);
    }
    if (payload.sub) {
      const sKey = subIndexKey(payload.sub);
      await redis.sadd(sKey, sid);
      await redis.expire(sKey, config.sessionAbsoluteTtlSeconds);
    }
  });

  return { sid, envelope, ttlSeconds };
}

export async function getSession(
  sid: string,
  config: BffConfig,
  redis: BffRedisLike,
  options: { touch?: boolean; nowMs?: number } = {},
): Promise<LoadedSession | null> {
  if (!sid) {
    return null;
  }

  const nowMs = options.nowMs ?? Date.now();
  const raw = await withRedisGuard(() => redis.get(sessionKey(sid)));
  if (!raw) {
    return null;
  }

  let envelope: EncryptedSessionEnvelope;
  let payload: SessionPayload;
  try {
    envelope = JSON.parse(raw) as EncryptedSessionEnvelope;
    payload = decryptSessionEnvelope(sid, envelope, config.kekKeyring);
  } catch {
    // Tampered or undecryptable envelope fails closed and is evicted
    await withRedisGuard(() => redis.del(sessionKey(sid))).catch(() => undefined);
    return null;
  }

  const nextTtlSeconds = calculateSessionTtlSeconds(
    nowMs,
    payload.absoluteExpiresAt,
    config.sessionIdleTtlSeconds,
  );

  if (nextTtlSeconds <= 0) {
    await deleteSession(sid, config, redis, { kcsid: payload.kcsid, sub: payload.sub }).catch(
      () => undefined,
    );
    return null;
  }

  if (options.touch !== false) {
    await withRedisGuard(() => redis.expire(sessionKey(sid), nextTtlSeconds));
  }

  const remainingAbsoluteSeconds = Math.max(
    0,
    Math.floor((payload.absoluteExpiresAt - nowMs) / 1000),
  );

  return {
    sid,
    payload,
    envelope,
    remainingAbsoluteSeconds,
  };
}

export async function deleteSession(
  sid: string,
  config: BffConfig,
  redis: BffRedisLike,
  knownIndices?: { kcsid?: string; sub?: string },
): Promise<void> {
  if (!sid) return;

  let kcsid = knownIndices?.kcsid;
  let sub = knownIndices?.sub;

  if (!kcsid && !sub) {
    const raw = await withRedisGuard(() => redis.get(sessionKey(sid)));
    if (raw) {
      try {
        const envelope = JSON.parse(raw) as EncryptedSessionEnvelope;
        const payload = decryptSessionEnvelope(sid, envelope, config.kekKeyring);
        kcsid = payload.kcsid;
        sub = payload.sub;
      } catch {
        // Proceed with direct session key deletion even if envelope is unreadable
      }
    }
  }

  await withRedisGuard(async () => {
    await redis.del(sessionKey(sid));
    if (kcsid) {
      await redis.srem(kcSidIndexKey(kcsid), sid);
    }
    if (sub) {
      await redis.srem(subIndexKey(sub), sid);
    }
  });
}

export async function saveOidcTransaction(
  txn: OidcTransactionPayload,
  config: BffConfig,
  redis: BffRedisLike,
): Promise<void> {
  const encrypted = encryptOidcTxnRecord(txn, config.oidcTxnSecret);
  await withRedisGuard(() =>
    redis.set(oidcTxnKey(txn.txnId), encrypted, "EX", config.oidcTxnTtlSeconds),
  );
}

/**
 * Authoritative one-time consumption of an OIDC login transaction using atomic Redis GETDEL.
 * Only a single caller can ever receive the transaction payload; concurrent or replayed
 * callbacks receive null and perform zero token exchanges.
 */
export async function consumeOidcTransaction(
  txnId: string,
  config: BffConfig,
  redis: BffRedisLike,
  nowMs = Date.now(),
): Promise<OidcTransactionPayload | null> {
  if (!txnId) return null;

  const raw = await withRedisGuard(() => redis.call("GETDEL", oidcTxnKey(txnId)));
  if (typeof raw !== "string" || !raw) {
    return null;
  }

  let txn: OidcTransactionPayload;
  try {
    txn = decryptOidcTxnRecord(raw, txnId, config.oidcTxnSecret);
  } catch {
    return null;
  }

  const maxAgeMs = config.oidcTxnTtlSeconds * 1000;
  if (nowMs - txn.createdAt > maxAgeMs || txn.createdAt > nowMs + 30_000) {
    return null;
  }

  return txn;
}

export async function purgeSessionsForBackchannelLogout(
  params: { jti: string; kcSid?: string; sub?: string },
  redis: BffRedisLike,
): Promise<BackchannelPurgeResult> {
  const hasKcSid = Boolean(params.kcSid);
  const hasSub = Boolean(params.sub);
  if (!hasKcSid && !hasSub) {
    throw new Error("Backchannel logout requires at least one of kcSid or sub");
  }

  const result = await withRedisGuard(() =>
    redis.eval(
      BACKCHANNEL_LOGOUT_PURGE_LUA,
      3,
      logoutJtiKey(params.jti),
      hasKcSid ? kcSidIndexKey(params.kcSid!) : "",
      hasSub ? subIndexKey(params.sub!) : "",
      BACKCHANNEL_LOGOUT_JTI_TTL_SECONDS,
      SESSION_KEY_PREFIX,
      hasKcSid ? "1" : "0",
      hasSub ? "1" : "0",
    ),
  );

  if (!Array.isArray(result) || result.length < 2) {
    throw new BffRedisUnavailableError("Unexpected Lua response from BACKCHANNEL_LOGOUT_PURGE_LUA");
  }

  return {
    purgedCount: Number(result[0]),
    duplicate: Number(result[1]) === 1,
  };
}

/**
 * Non-blocking Redis SCAN across `bff:session:*` counting how many stored
 * envelopes still reference a given KEK keyVersion (KEK retirement safety check).
 */
export async function countEnvelopesUsingKeyVersion(
  keyVersion: string,
  redis: BffRedisLike,
): Promise<number> {
  let cursor = "0";
  let count = 0;

  do {
    const [nextCursor, keys] = await withRedisGuard(() =>
      redis.scan(cursor, "MATCH", `${SESSION_KEY_PREFIX}*`, "COUNT", 100),
    );
    cursor = nextCursor;

    for (const key of keys) {
      const raw = await withRedisGuard(() => redis.get(key));
      if (!raw) continue;
      try {
        const parsed = JSON.parse(raw) as Partial<EncryptedSessionEnvelope>;
        if (parsed.keyVersion === keyVersion) {
          count += 1;
        }
      } catch {
        // ignore unreadable entries
      }
    }
  } while (cursor !== "0");

  return count;
}

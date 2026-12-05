import crypto from "node:crypto";
import { describe, expect, it } from "vitest";
import { loadBffConfig } from "@/lib/bff/config";
import { generateCsrfSecret, type OidcTransactionPayload, type SessionPayload } from "@/lib/bff/crypto";
import { BffRedisUnavailableError, type BffRedisLike } from "@/lib/bff/redis";
import {
  calculateSessionTtlSeconds,
  consumeOidcTransaction,
  countEnvelopesUsingKeyVersion,
  createSession,
  deleteSession,
  getSession,
  kcSidIndexKey,
  purgeSessionsForBackchannelLogout,
  saveOidcTransaction,
  sessionKey,
  subIndexKey,
} from "@/lib/bff/session-store";

class InMemoryRedis implements BffRedisLike {
  readonly strings = new Map<string, { value: string; ttlSeconds?: number }>();
  readonly sets = new Map<string, Set<string>>();
  failAll = false;

  private ensureUp() {
    if (this.failAll) {
      throw new Error("ECONNREFUSED redis unavailable");
    }
  }

  async get(key: string): Promise<string | null> {
    this.ensureUp();
    return this.strings.get(key)?.value ?? null;
  }

  async set(key: string, value: string, ...args: (string | number)[]): Promise<string | null> {
    this.ensureUp();
    let ttlSeconds: number | undefined;
    for (let i = 0; i < args.length; i += 1) {
      if (String(args[i]).toUpperCase() === "EX" && args[i + 1] !== undefined) {
        ttlSeconds = Number(args[i + 1]);
      }
    }
    this.strings.set(key, { value, ttlSeconds });
    return "OK";
  }

  async del(...keys: string[]): Promise<number> {
    this.ensureUp();
    let deleted = 0;
    for (const k of keys) {
      if (this.strings.delete(k)) deleted += 1;
      if (this.sets.delete(k)) deleted += 1;
    }
    return deleted;
  }

  async expire(key: string, seconds: number): Promise<number> {
    this.ensureUp();
    const entry = this.strings.get(key);
    if (entry) {
      entry.ttlSeconds = seconds;
      return 1;
    }
    return this.sets.has(key) ? 1 : 0;
  }

  async sadd(key: string, ...members: string[]): Promise<number> {
    this.ensureUp();
    let set = this.sets.get(key);
    if (!set) {
      set = new Set<string>();
      this.sets.set(key, set);
    }
    let added = 0;
    for (const m of members) {
      if (!set.has(m)) {
        set.add(m);
        added += 1;
      }
    }
    return added;
  }

  async srem(key: string, ...members: string[]): Promise<number> {
    this.ensureUp();
    const set = this.sets.get(key);
    if (!set) return 0;
    let removed = 0;
    for (const m of members) {
      if (set.delete(m)) removed += 1;
    }
    return removed;
  }

  async call(command: string, ...args: (string | number)[]): Promise<unknown> {
    this.ensureUp();
    if (command.toUpperCase() === "GETDEL") {
      const key = String(args[0]);
      const entry = this.strings.get(key);
      if (!entry) return null;
      this.strings.delete(key);
      return entry.value;
    }
    throw new Error(`Unsupported command in InMemoryRedis: ${command}`);
  }

  async eval(_script: string, numkeys: number, ...args: (string | number)[]): Promise<unknown> {
    this.ensureUp();
    const jtiKey = String(args[0]);
    const kcSidKey = String(args[1]);
    const subKey = String(args[2]);
    const sessionPrefix = String(args[numkeys + 1]);
    const hasKcSid = String(args[numkeys + 2]) === "1";
    const hasSub = String(args[numkeys + 3]) === "1";

    if (this.strings.has(jtiKey)) {
      return [0, 1];
    }
    this.strings.set(jtiKey, { value: "1", ttlSeconds: Number(args[numkeys]) });

    const kcSet = this.sets.get(kcSidKey) ?? new Set<string>();
    const subSet = this.sets.get(subKey) ?? new Set<string>();

    let targetSids: string[] = [];
    if (hasKcSid && hasSub) {
      targetSids = [...kcSet].filter((sid) => subSet.has(sid));
    } else if (hasKcSid) {
      targetSids = [...kcSet];
    } else if (hasSub) {
      targetSids = [...subSet];
    }

    let purged = 0;
    for (const sid of targetSids) {
      if (this.strings.delete(`${sessionPrefix}${sid}`)) {
        purged += 1;
      }
      if (hasKcSid) kcSet.delete(sid);
      if (hasSub) subSet.delete(sid);
    }

    if (hasKcSid && !hasSub) this.sets.delete(kcSidKey);
    if (hasSub && !hasKcSid) this.sets.delete(subKey);

    return [purged, 0];
  }

  async scan(cursor: string | number, ...args: (string | number)[]): Promise<[string, string[]]> {
    this.ensureUp();
    if (String(cursor) !== "0") {
      return ["0", []];
    }
    let pattern = "*";
    for (let i = 0; i < args.length; i += 1) {
      if (String(args[i]).toUpperCase() === "MATCH" && args[i + 1] !== undefined) {
        pattern = String(args[i + 1]);
      }
    }
    const prefix = pattern.endsWith("*") ? pattern.slice(0, -1) : pattern;
    const matched = [...this.strings.keys()].filter((k) => k.startsWith(prefix));
    return ["0", matched];
  }
}

function makeTestConfig(activeKeyId = "v1") {
  return loadBffConfig({
    NODE_ENV: "development",
    APP_BASE_URL: "http://localhost:3000",
    BACKEND_INTERNAL_BASE_URL: "http://127.0.0.1:8080",
    OIDC_ISSUER: "http://127.0.0.1:8180/realms/mybooking",
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "test-secret",
    REDIS_URL: "redis://127.0.0.1:6379/0",
    OIDC_TXN_SECRET: crypto.randomBytes(32).toString("base64"),
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId,
      keys: {
        v1: crypto.randomBytes(32).toString("base64"),
        v2: crypto.randomBytes(32).toString("base64"),
      },
    }),
  });
}

function makeFakeJwt(kind: string): string {
  const header = Buffer.from('{"alg":"RS256"}', "utf8").toString("base64url");
  return `${header}.${kind}.sig`;
}

function makeSessionPayload(nowMs: number, kcsid = "kc-1", sub = "sub-1"): SessionPayload {
  return {
    accessToken: makeFakeJwt("access"),
    refreshToken: makeFakeJwt("refresh"),
    idToken: makeFakeJwt("id"),
    expiresAt: nowMs + 300_000,
    absoluteExpiresAt: nowMs + 28_800_000,
    kcsid,
    sub,
    csrfSecret: generateCsrfSecret(),
  };
}

describe("session-store", () => {
  it("caps sliding 30m idle TTL by remaining 8h absolute lifetime", () => {
    const start = 1_700_000_000_000;
    const absoluteEnd = start + 28_800_000;

    expect(calculateSessionTtlSeconds(start, absoluteEnd, 1800)).toBe(1800);
    // 5 minutes before absolute expiry -> capped at 300s
    expect(calculateSessionTtlSeconds(absoluteEnd - 300_000, absoluteEnd, 1800)).toBe(300);
    // At or past absolute expiry -> 0 (expired)
    expect(calculateSessionTtlSeconds(absoluteEnd, absoluteEnd, 1800)).toBe(0);
    expect(calculateSessionTtlSeconds(absoluteEnd + 10_000, absoluteEnd, 1800)).toBe(0);
  });

  it("creates encrypted Redis sessions with zero plaintext JWTs and populates revocation indices", async () => {
    const redis = new InMemoryRedis();
    const config = makeTestConfig("v1");
    const now = 1_700_000_000_000;

    const created = await createSession(makeSessionPayload(now, "kc-a", "sub-a"), config, redis, now);
    const stored = redis.strings.get(sessionKey(created.sid));

    expect(stored).toBeDefined();
    expect(stored?.ttlSeconds).toBe(1800);
    expect(stored?.value).not.toContain("eyJ");
    expect(redis.sets.get(kcSidIndexKey("kc-a"))?.has(created.sid)).toBe(true);
    expect(redis.sets.get(subIndexKey("sub-a"))?.has(created.sid)).toBe(true);
  });

  it("enforces hard 8h absoluteExpiresAt even when Redis key still exists", async () => {
    const redis = new InMemoryRedis();
    const config = makeTestConfig("v1");
    const start = 1_700_000_000_000;

    const created = await createSession(makeSessionPayload(start), config, redis, start);

    // 7h55m later -> sliding touch caps TTL to 300s
    const nearEnd = await getSession(created.sid, config, redis, {
      nowMs: start + 28_500_000,
    });
    expect(nearEnd).not.toBeNull();
    expect(redis.strings.get(sessionKey(created.sid))?.ttlSeconds).toBe(300);

    // 8h00m01s later -> rejected and evicted even though key is still in Redis
    const expired = await getSession(created.sid, config, redis, {
      nowMs: start + 28_801_000,
    });
    expect(expired).toBeNull();
    expect(redis.strings.has(sessionKey(created.sid))).toBe(false);
  });

  it("throws BffRedisUnavailableError during Redis outage (for 503 without clearing cookie)", async () => {
    const redis = new InMemoryRedis();
    const config = makeTestConfig("v1");
    redis.failAll = true;

    await expect(getSession("some-sid", config, redis)).rejects.toThrow(BffRedisUnavailableError);
  });

  it("consumes OIDC transaction exactly once via atomic GETDEL", async () => {
    const redis = new InMemoryRedis();
    const config = makeTestConfig("v1");
    const now = 1_700_000_000_000;

    const txn: OidcTransactionPayload = {
      txnId: "txn-once",
      state: "state-1",
      nonce: "nonce-1",
      codeVerifier: "verifier-1",
      returnTo: "/my-reservations",
      createdAt: now,
    };

    await saveOidcTransaction(txn, config, redis);

    const [first, second] = await Promise.all([
      consumeOidcTransaction("txn-once", config, redis, now + 5_000),
      consumeOidcTransaction("txn-once", config, redis, now + 5_000),
    ]);

    const winners = [first, second].filter((x) => x !== null);
    expect(winners).toHaveLength(1);
    expect(winners[0]).toEqual(txn);
  });

  it("purges sessions via backchannel logout for sid-only, sub-only, sid+sub, and duplicate jti", async () => {
    const redis = new InMemoryRedis();
    const config = makeTestConfig("v1");
    const now = 1_700_000_000_000;

    const s1 = await createSession(makeSessionPayload(now, "kc-1", "sub-1"), config, redis, now);
    const s2 = await createSession(makeSessionPayload(now, "kc-2", "sub-1"), config, redis, now);
    const s3 = await createSession(makeSessionPayload(now, "kc-3", "sub-2"), config, redis, now);

    // sid+sub targets only s1
    const r1 = await purgeSessionsForBackchannelLogout(
      { jti: "jti-1", kcSid: "kc-1", sub: "sub-1" },
      redis,
    );
    expect(r1).toEqual({ purgedCount: 1, duplicate: false });
    expect(redis.strings.has(sessionKey(s1.sid))).toBe(false);
    expect(redis.strings.has(sessionKey(s2.sid))).toBe(true);
    expect(redis.strings.has(sessionKey(s3.sid))).toBe(true);

    // Duplicate jti returns idempotent duplicate=true
    const dup = await purgeSessionsForBackchannelLogout(
      { jti: "jti-1", kcSid: "kc-1", sub: "sub-1" },
      redis,
    );
    expect(dup).toEqual({ purgedCount: 0, duplicate: true });

    // sub-only purges remaining sessions for sub-1 (s2), leaves sub-2 (s3) intact
    const r2 = await purgeSessionsForBackchannelLogout({ jti: "jti-2", sub: "sub-1" }, redis);
    expect(r2).toEqual({ purgedCount: 1, duplicate: false });
    expect(redis.strings.has(sessionKey(s2.sid))).toBe(false);
    expect(redis.strings.has(sessionKey(s3.sid))).toBe(true);

    // sid-only purges s3
    const r3 = await purgeSessionsForBackchannelLogout({ jti: "jti-3", kcSid: "kc-3" }, redis);
    expect(r3).toEqual({ purgedCount: 1, duplicate: false });
    expect(redis.strings.has(sessionKey(s3.sid))).toBe(false);
  });

  it("counts remaining envelopes referencing a KEK version via non-blocking SCAN and deletes sessions cleanly", async () => {
    const redis = new InMemoryRedis();
    const cfgV1 = makeTestConfig("v1");
    const cfgV2 = makeTestConfig("v2");
    const now = 1_700_000_000_000;

    const s1 = await createSession(makeSessionPayload(now, "kc-1", "sub-1"), cfgV1, redis, now);
    await createSession(makeSessionPayload(now, "kc-2", "sub-2"), cfgV2, redis, now);

    expect(await countEnvelopesUsingKeyVersion("v1", redis)).toBe(1);
    expect(await countEnvelopesUsingKeyVersion("v2", redis)).toBe(1);

    await deleteSession(s1.sid, cfgV1, redis);
    expect(await countEnvelopesUsingKeyVersion("v1", redis)).toBe(0);
    expect(redis.sets.get(kcSidIndexKey("kc-1"))?.has(s1.sid)).toBe(false);
  });
});

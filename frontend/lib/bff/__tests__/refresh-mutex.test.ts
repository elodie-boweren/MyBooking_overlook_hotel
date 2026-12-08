import crypto from "node:crypto";
import { describe, expect, it } from "vitest";
import { loadBffConfig } from "@/lib/bff/config";
import { generateCsrfSecret, type SessionPayload } from "@/lib/bff/crypto";
import type { BffRedisLike } from "@/lib/bff/redis";
import {
  REFRESH_COMMIT_AND_UNLOCK_LUA,
  REFRESH_LOCAL_ABORT_MS,
  RELEASE_LOCK_IF_OWNER_LUA,
  ensureFreshSession,
} from "@/lib/bff/refresh-mutex";
import {
  createSession,
  getSession,
  kcSidIndexKey,
  refreshLockKey,
  sessionKey,
  subIndexKey,
} from "@/lib/bff/session-store";

class MutexTestRedis implements BffRedisLike {
  readonly strings = new Map<string, { value: string; ttlSeconds?: number }>();
  readonly sets = new Map<string, Set<string>>();

  async get(key: string): Promise<string | null> {
    return this.strings.get(key)?.value ?? null;
  }

  async set(key: string, value: string, _ex: "EX", seconds: number): Promise<string | null> {
    this.strings.set(key, { value, ttlSeconds: seconds });
    return "OK";
  }

  async del(...keys: string[]): Promise<number> {
    let deleted = 0;
    for (const k of keys) {
      if (this.strings.delete(k)) deleted += 1;
      if (this.sets.delete(k)) deleted += 1;
    }
    return deleted;
  }

  async expire(key: string, seconds: number): Promise<number> {
    const entry = this.strings.get(key);
    if (entry) {
      entry.ttlSeconds = seconds;
      return 1;
    }
    return this.sets.has(key) ? 1 : 0;
  }

  async sadd(key: string, ...members: string[]): Promise<number> {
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
    const set = this.sets.get(key);
    if (!set) return 0;
    let removed = 0;
    for (const m of members) {
      if (set.delete(m)) removed += 1;
    }
    return removed;
  }

  async call(command: string, ...args: (string | number)[]): Promise<unknown> {
    if (command.toUpperCase() === "SET") {
      const key = String(args[0]);
      const val = String(args[1]);
      const hasNx = args.some((a) => String(a).toUpperCase() === "NX");
      if (hasNx && this.strings.has(key)) {
        return null;
      }
      this.strings.set(key, { value: val });
      return "OK";
    }
    throw new Error(`Unsupported command: ${command}`);
  }

  async eval(script: string, numkeys: number, ...args: (string | number)[]): Promise<unknown> {
    if (script === RELEASE_LOCK_IF_OWNER_LUA) {
      const lockKey = String(args[0]);
      const owner = String(args[1]);
      if (this.strings.get(lockKey)?.value === owner) {
        this.strings.delete(lockKey);
        return 1;
      }
      return 0;
    }

    if (script === REFRESH_COMMIT_AND_UNLOCK_LUA) {
      const lockKey = String(args[0]);
      const sessKey = String(args[1]);
      const expectedOwner = String(args[numkeys]);
      const expectedVersion = Number(args[numkeys + 1]);
      const newEnvelopeJson = String(args[numkeys + 2]);
      const nextTtlSeconds = Number(args[numkeys + 3]);

      const currentOwner = this.strings.get(lockKey)?.value;
      if (currentOwner !== expectedOwner) {
        return -1;
      }

      const currentSessionJson = this.strings.get(sessKey)?.value;
      if (!currentSessionJson) {
        this.strings.delete(lockKey);
        return -2;
      }

      const parsed = JSON.parse(currentSessionJson) as { refreshVersion?: number };
      if (parsed.refreshVersion !== expectedVersion) {
        this.strings.delete(lockKey);
        return -3;
      }

      this.strings.set(sessKey, { value: newEnvelopeJson, ttlSeconds: nextTtlSeconds });
      this.strings.delete(lockKey);
      return 1;
    }

    throw new Error("Unknown Lua script");
  }

  async scan(): Promise<[string, string[]]> {
    return ["0", [...this.strings.keys()]];
  }
}

function makeFakeJwt(kind: string): string {
  const header = Buffer.from('{"alg":"RS256"}', "utf8").toString("base64url");
  return `${header}.${kind}.sig`;
}

function makeTestConfig() {
  return loadBffConfig({
    NODE_ENV: "production",
    APP_BASE_URL: "https://app.mybooking.example",
    BACKEND_INTERNAL_BASE_URL: "http://backend:8080",
    OIDC_ISSUER: "https://auth.mybooking.example/realms/mybooking",
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "prod-client-secret",
    REDIS_URL: "redis://bff_app:pass@bff-redis:6379/0",
    OIDC_TXN_SECRET: crypto.randomBytes(32).toString("base64"),
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId: "v1",
      keys: { v1: crypto.randomBytes(32).toString("base64") },
    }),
  });
}

function makePayload(nowMs: number, expiresInMs: number): SessionPayload {
  return {
    accessToken: makeFakeJwt("old-access"),
    refreshToken: makeFakeJwt("old-refresh"),
    idToken: makeFakeJwt("old-id"),
    expiresAt: nowMs + expiresInMs,
    absoluteExpiresAt: nowMs + 28_800_000,
    kcsid: "kc-sid-mutex",
    sub: "kc-sub-mutex",
    csrfSecret: generateCsrfSecret(),
  };
}

describe("refresh-mutex (10s distributed lock + atomic Lua fencing)", () => {
  it("returns immediately without locking when access_token has > 30s remaining", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    const now = 1_700_000_000_000;
    let fetchCalls = 0;

    const created = await createSession(makePayload(now, 120_000), config, redis, now);
    const loaded = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => now,
      fetchImpl: async () => {
        fetchCalls += 1;
        return new Response();
      },
    });

    expect(result.status).toBe("ok");
    if (result.status === "ok") {
      expect(result.refreshed).toBe(false);
      expect(result.session.payload.accessToken).toBe(loaded.payload.accessToken);
    }
    expect(fetchCalls).toBe(0);
  });

  it("executes Keycloak /token exactly once across 10 parallel requests while all 10 succeed", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    const now = 1_700_000_000_000;
    let kcCalls = 0;

    // Expiring in 10s (<= 30s buffer)
    const created = await createSession(makePayload(now, 10_000), config, redis, now);
    const loaded = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;

    const fakeFetch: typeof fetch = async () => {
      kcCalls += 1;
      await new Promise((r) => setTimeout(r, 30));
      return new Response(
        JSON.stringify({
          access_token: makeFakeJwt("fresh-access-v2"),
          refresh_token: makeFakeJwt("fresh-refresh-v2"),
          expires_in: 300,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    };

    const results = await Promise.all(
      Array.from({ length: 10 }, () =>
        ensureFreshSession(loaded, config, redis, {
          now: () => now,
          fetchImpl: fakeFetch,
          pollIntervalMs: 10,
          contenderMaxWaitMs: 1000,
        }),
      ),
    );

    expect(kcCalls).toBe(1);
    for (const r of results) {
      expect(r.status).toBe("ok");
      if (r.status === "ok") {
        expect(r.session.payload.accessToken).toBe(makeFakeJwt("fresh-access-v2"));
        expect(r.session.envelope.refreshVersion).toBe(2);
      }
    }
    // Lock must be cleaned up
    expect(redis.strings.has(refreshLockKey(created.sid))).toBe(false);
  });

  it("fences off stale worker (-1) when lock lease expires and another worker holds the lock", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    const now = 1_700_000_000_000;

    const created = await createSession(makePayload(now, 5_000), config, redis, now);
    const loaded = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;

    const fakeFetch: typeof fetch = async () => {
      // Simulate lock expiry & another worker taking ownership while we were stalled
      redis.strings.set(refreshLockKey(created.sid), { value: "other-worker-owner" });
      return new Response(
        JSON.stringify({
          access_token: makeFakeJwt("stale-worker-access"),
          refresh_token: makeFakeJwt("stale-worker-refresh"),
          expires_in: 300,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    };

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => now,
      fetchImpl: fakeFetch,
    });

    expect(result).toEqual({ status: "unavailable", code: "REFRESH_UNAVAILABLE" });
    // Must NOT overwrite the session or delete the other worker's lock
    expect(redis.strings.get(refreshLockKey(created.sid))?.value).toBe("other-worker-owner");
    const stillStored = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;
    expect(stillStored.envelope.refreshVersion).toBe(1);
  });

  it("ensures logout wins (-2) and never resurrects a session deleted during in-flight refresh", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    const now = 1_700_000_000_000;

    const created = await createSession(makePayload(now, 5_000), config, redis, now);
    const loaded = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;

    const fakeFetch: typeof fetch = async () => {
      // User logs out while Keycloak /token is in-flight
      redis.strings.delete(sessionKey(created.sid));
      return new Response(
        JSON.stringify({
          access_token: makeFakeJwt("resurrected-access"),
          refresh_token: makeFakeJwt("resurrected-refresh"),
          expires_in: 300,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    };

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => now,
      fetchImpl: fakeFetch,
    });

    expect(result).toEqual({ status: "expired", code: "SESSION_EXPIRED" });
    expect(redis.strings.has(sessionKey(created.sid))).toBe(false);
    expect(redis.strings.has(refreshLockKey(created.sid))).toBe(false);
  });

  it("aborts locally when refresh elapsed >= 8,000ms without overwriting Redis", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    let currentNow = 1_700_000_000_000;

    const created = await createSession(makePayload(currentNow, 5_000), config, redis, currentNow);
    const loaded = (await getSession(created.sid, config, redis, {
      touch: false,
      nowMs: currentNow,
    }))!;

    const fakeFetch: typeof fetch = async () => {
      currentNow += REFRESH_LOCAL_ABORT_MS;
      return new Response(
        JSON.stringify({
          access_token: makeFakeJwt("late-access"),
          refresh_token: makeFakeJwt("late-refresh"),
          expires_in: 300,
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    };

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => currentNow,
      fetchImpl: fakeFetch,
    });

    expect(result).toEqual({ status: "unavailable", code: "REFRESH_UNAVAILABLE" });
    const stored = (await getSession(created.sid, config, redis, {
      touch: false,
      nowMs: currentNow,
    }))!;
    expect(stored.envelope.refreshVersion).toBe(1);
  });

  it("atomically purges session and revocation indices on Keycloak invalid_grant (4xx) with zero retries", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    const now = 1_700_000_000_000;
    let attempts = 0;

    const created = await createSession(makePayload(now, 5_000), config, redis, now);
    const loaded = (await getSession(created.sid, config, redis, { touch: false, nowMs: now }))!;

    const fakeFetch: typeof fetch = async () => {
      attempts += 1;
      return new Response(JSON.stringify({ error: "invalid_grant" }), { status: 400 });
    };

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => now,
      fetchImpl: fakeFetch,
    });

    expect(attempts).toBe(1); // zero retries
    expect(result).toEqual({ status: "expired", code: "SESSION_EXPIRED" });
    expect(redis.strings.has(sessionKey(created.sid))).toBe(false);
    expect(redis.strings.has(refreshLockKey(created.sid))).toBe(false);
    expect(redis.sets.get(kcSidIndexKey("kc-sid-mutex"))?.has(created.sid)).toBe(false);
    expect(redis.sets.get(subIndexKey("kc-sub-mutex"))?.has(created.sid)).toBe(false);
  });

  it("returns 503 unavailable when contender poll window expires while lock stays held", async () => {
    const redis = new MutexTestRedis();
    const config = makeTestConfig();
    let currentNow = 1_700_000_000_000;

    const created = await createSession(makePayload(currentNow, 5_000), config, redis, currentNow);
    const loaded = (await getSession(created.sid, config, redis, {
      touch: false,
      nowMs: currentNow,
    }))!;

    // Another worker holds the lock indefinitely
    redis.strings.set(refreshLockKey(created.sid), { value: "stuck-worker" });

    const result = await ensureFreshSession(loaded, config, redis, {
      now: () => currentNow,
      sleep: async (ms) => {
        currentNow += ms;
      },
      pollIntervalMs: 100,
      contenderMaxWaitMs: 300,
    });

    expect(result).toEqual({ status: "unavailable", code: "REFRESH_UNAVAILABLE" });
  });
});

import crypto from "node:crypto";
import http, { type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { NextRequest } from "next/server";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import {
  DELETE as proxyDelete,
  GET as proxyGet,
  POST as proxyPost,
} from "@/app/api/bff/[...path]/route";
import { GET as authMeGet } from "@/app/api/bff/auth/me/route";
import { getBffConfig, resetBffConfigCache } from "@/lib/bff/config";
import { deriveCsrfToken, generateCsrfSecret, type SessionPayload } from "@/lib/bff/crypto";
import { MAX_PROXY_BODY_BYTES } from "@/lib/bff/proxy-headers";
import { setRedisClientForTest, type BffRedisLike } from "@/lib/bff/redis";
import {
  REFRESH_COMMIT_AND_UNLOCK_LUA,
  RELEASE_LOCK_IF_OWNER_LUA,
} from "@/lib/bff/refresh-mutex";
import {
  createSession,
  kcSidIndexKey,
  sessionKey,
  subIndexKey,
} from "@/lib/bff/session-store";

class ProxyTestRedis implements BffRedisLike {
  readonly strings = new Map<string, { value: string; ttlSeconds?: number }>();
  readonly sets = new Map<string, Set<string>>();

  reset() {
    this.strings.clear();
    this.sets.clear();
  }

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
      if (hasNx && this.strings.has(key)) return null;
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

      if (this.strings.get(lockKey)?.value !== expectedOwner) return -1;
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

const APP_ORIGIN = "https://app.mybooking.example";
const OIDC_ISSUER = "https://auth.mybooking.example/realms/mybooking";

let mockKcServer: Server;
let mockBackendServer: Server;
let kcRefreshCalls = 0;
let kcReturnInvalidGrant = false;
let backendCalls: Array<{
  method: string;
  url: string;
  headers: http.IncomingHttpHeaders;
  body: string;
}> = [];
let rejectTokenValue: string | null = null;

const redis = new ProxyTestRedis();
const originalEnv = { ...process.env };

beforeAll(async () => {
  mockKcServer = http.createServer(async (req, res) => {
    if (req.method === "POST" && req.url === "/realms/mybooking/protocol/openid-connect/token") {
      kcRefreshCalls += 1;
      await new Promise((r) => setTimeout(r, 25));
      if (kcReturnInvalidGrant) {
        res.writeHead(400, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "invalid_grant" }));
        return;
      }
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(
        JSON.stringify({
          access_token: makeFakeJwt(`refreshed-access-${kcRefreshCalls}`),
          refresh_token: makeFakeJwt(`refreshed-rt-${kcRefreshCalls}`),
          expires_in: 300,
        }),
      );
      return;
    }
    res.writeHead(404);
    res.end();
  });

  mockBackendServer = http.createServer(async (req, res) => {
    const chunks: Buffer[] = [];
    for await (const chunk of req) {
      chunks.push(Buffer.from(chunk));
    }
    const body = Buffer.concat(chunks).toString("utf8");
    backendCalls.push({
      method: req.method ?? "",
      url: req.url ?? "",
      headers: req.headers,
      body,
    });

    const auth = req.headers.authorization ?? "";
    if (rejectTokenValue && auth === `Bearer ${rejectTokenValue}`) {
      res.writeHead(401, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ error: "token_expired" }));
      return;
    }

    if (req.url === "/api/auth/me") {
      res.writeHead(200, {
        "Content-Type": "application/json",
        "Set-Cookie": "JSESSIONID=forbidden-upstream-cookie",
      });
      res.end(
        JSON.stringify({
          publicId: "01950000-0000-7000-8000-000000000001",
          email: "guest@example.com",
          firstName: "Jane",
          lastName: "Doe",
          role: "CLIENT",
        }),
      );
      return;
    }

    if (req.method === "POST" && req.url === "/api/client/reservations") {
      res.writeHead(201, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ publicId: "01950000-0000-7000-8000-000000000099" }));
      return;
    }

    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ ok: true, authPresent: Boolean(auth) }));
  });

  await new Promise<void>((resolve) => mockKcServer.listen(0, "127.0.0.1", () => resolve()));
  await new Promise<void>((resolve) => mockBackendServer.listen(0, "127.0.0.1", () => resolve()));

  const kcPort = (mockKcServer.address() as AddressInfo).port;
  const backendPort = (mockBackendServer.address() as AddressInfo).port;

  process.env = {
    ...originalEnv,
    NODE_ENV: "production",
    APP_BASE_URL: APP_ORIGIN,
    BACKEND_INTERNAL_BASE_URL: `http://127.0.0.1:${backendPort}`,
    OIDC_ISSUER,
    OIDC_INTERNAL_BASE_URL: `http://127.0.0.1:${kcPort}/realms/mybooking`,
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "prod-client-secret-for-proxy-it",
    REDIS_URL: "redis://bff_app:strong-pass@bff-redis:6379/0",
    OIDC_TXN_SECRET: crypto.randomBytes(32).toString("base64"),
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId: "v1",
      keys: { v1: crypto.randomBytes(32).toString("base64") },
    }),
  };
  resetBffConfigCache();
  setRedisClientForTest(redis);
});

afterAll(async () => {
  setRedisClientForTest(null);
  process.env = originalEnv;
  resetBffConfigCache();
  await new Promise<void>((resolve) => mockKcServer.close(() => resolve()));
  await new Promise<void>((resolve) => mockBackendServer.close(() => resolve()));
});

beforeEach(() => {
  redis.reset();
  kcRefreshCalls = 0;
  kcReturnInvalidGrant = false;
  backendCalls = [];
  rejectTokenValue = null;
});

async function seedSession(expiresInMs = 120_000) {
  const config = getBffConfig();
  const now = Date.now();
  const payload: SessionPayload = {
    accessToken: makeFakeJwt("initial-access"),
    refreshToken: makeFakeJwt("initial-refresh"),
    idToken: makeFakeJwt("initial-id"),
    expiresAt: now + expiresInMs,
    absoluteExpiresAt: now + 28_800_000,
    kcsid: "kc-sid-proxy-it",
    sub: "kc-sub-proxy-it",
    csrfSecret: generateCsrfSecret(),
  };
  const created = await createSession(payload, config, redis, now);
  const csrfToken = deriveCsrfToken(payload.csrfSecret, created.sid);
  return { sid: created.sid, csrfToken, payload };
}

describe("BFF /api/bff/* end-to-end proxy security & concurrency integration", () => {
  it("enforces auth on /api/bff/auth/me, scrubs headers, strips upstream Set-Cookie, and returns profile", async () => {
    // Unauthenticated -> 401 without calling Spring Boot
    const unauthRes = await authMeGet(new NextRequest(`${APP_ORIGIN}/api/bff/auth/me`));
    expect(unauthRes.status).toBe(401);
    expect(backendCalls).toHaveLength(0);

    const { sid, payload } = await seedSession();
    const res = await authMeGet(
      new NextRequest(`${APP_ORIGIN}/api/bff/auth/me`, {
        method: "GET",
        headers: {
          cookie: `__Host-bm_session=${sid}`,
          authorization: "Bearer browser-spoofed-token",
          "x-forwarded-host": "evil.internal",
          "x-forwarded-for": "9.9.9.9",
        },
      }),
    );

    expect(res.status).toBe(200);
    expect(res.headers.get("set-cookie")).toBeNull();
    expect(res.headers.get("cache-control")).toBe("no-store, no-cache, must-revalidate");
    const json = (await res.json()) as { email: string; role: string };
    expect(json.email).toBe("guest@example.com");
    expect(json.role).toBe("CLIENT");

    expect(backendCalls).toHaveLength(1);
    expect(backendCalls[0].headers.authorization).toBe(`Bearer ${payload.accessToken}`);
    expect(backendCalls[0].headers.cookie).toBeUndefined();
    expect(backendCalls[0].headers["x-forwarded-host"]).toBeUndefined();
    expect(backendCalls[0].headers["x-forwarded-for"]).toBeUndefined();
  });

  it("serializes 10 parallel requests across token expiry via 10s mutex so Keycloak refreshes once (T-09)", async () => {
    // Token expires in 5s (<= 30s proactive refresh window)
    const { sid } = await seedSession(5_000);

    const responses = await Promise.all(
      Array.from({ length: 10 }, () =>
        proxyGet(
          new NextRequest(`${APP_ORIGIN}/api/bff/rooms`, {
            method: "GET",
            headers: { cookie: `__Host-bm_session=${sid}` },
          }),
        ),
      ),
    );

    expect(kcRefreshCalls).toBe(1);
    expect(backendCalls).toHaveLength(10);
    for (const res of responses) {
      expect(res.status).toBe(200);
    }
    for (const call of backendCalls) {
      expect(call.headers.authorization).toBe(`Bearer ${makeFakeJwt("refreshed-access-1")}`);
    }
  });

  it("retries once on downstream 401 after refresh and purges session on invalid_grant (T-09)", async () => {
    const { sid, payload } = await seedSession(120_000);
    rejectTokenValue = payload.accessToken;

    const retryRes = await proxyGet(
      new NextRequest(`${APP_ORIGIN}/api/bff/rooms`, {
        method: "GET",
        headers: { cookie: `__Host-bm_session=${sid}` },
      }),
    );
    expect(retryRes.status).toBe(200);
    expect(kcRefreshCalls).toBe(1);
    expect(backendCalls).toHaveLength(2);

    // Now simulate invalid_grant during refresh -> 401 SESSION_EXPIRED + cookie clear + Redis purge
    const { sid: sid2 } = await seedSession(5_000);
    kcReturnInvalidGrant = true;
    const expiredRes = await proxyGet(
      new NextRequest(`${APP_ORIGIN}/api/bff/rooms`, {
        method: "GET",
        headers: { cookie: `__Host-bm_session=${sid2}` },
      }),
    );

    expect(expiredRes.status).toBe(401);
    expect(await expiredRes.json()).toEqual({ code: "SESSION_EXPIRED" });
    expect(expiredRes.headers.getSetCookie().join(";")).toContain("Max-Age=0");
    expect(redis.strings.has(sessionKey(sid2))).toBe(false);
    expect(redis.sets.get(kcSidIndexKey("kc-sid-proxy-it"))?.has(sid2)).toBe(false);
    expect(redis.sets.get(subIndexKey("kc-sub-proxy-it"))?.has(sid2)).toBe(false);
  });

  it("enforces Origin and X-CSRF-Token on mutating proxy requests (T-04)", async () => {
    const { sid, csrfToken } = await seedSession();

    const forgedOrigin = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/client/reservations`, {
        method: "POST",
        headers: {
          origin: "https://evil.example",
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": csrfToken,
          "content-type": "application/json",
        },
        body: JSON.stringify({ roomPublicId: "01950000-0000-7000-8000-000000000002" }),
      }),
    );
    expect(forgedOrigin.status).toBe(403);

    const badCsrf = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/client/reservations`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": "wrong-csrf",
          "content-type": "application/json",
        },
        body: JSON.stringify({ roomPublicId: "01950000-0000-7000-8000-000000000002" }),
      }),
    );
    expect(badCsrf.status).toBe(403);
    expect(backendCalls).toHaveLength(0);

    const validPost = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/client/reservations`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": csrfToken,
          "content-type": "application/json",
        },
        body: JSON.stringify({ roomPublicId: "01950000-0000-7000-8000-000000000002" }),
      }),
    );
    expect(validPost.status).toBe(201);
    expect(backendCalls).toHaveLength(1);
  });

  it("blocks SSRF traversal, retired routes, disallowed methods, and >64 KB bodies before reaching backend (T-11)", async () => {
    const { sid, csrfToken } = await seedSession();

    const traversal = await proxyGet(
      new NextRequest(`${APP_ORIGIN}/api/bff/..%2factuator/health`, {
        headers: { cookie: `__Host-bm_session=${sid}` },
      }),
    );
    expect(traversal.status).toBe(400);

    const retiredLogin = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/auth/login`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": csrfToken,
        },
      }),
    );
    expect(retiredLogin.status).toBe(404);

    const badMethod = await proxyDelete(
      new NextRequest(`${APP_ORIGIN}/api/bff/admin/analytics/overview`, {
        method: "DELETE",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": csrfToken,
        },
      }),
    );
    expect(badMethod.status).toBe(405);

    const hugePayload = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/rooms`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": csrfToken,
          "content-type": "application/json",
        },
        body: "x".repeat(MAX_PROXY_BODY_BYTES + 10),
      }),
    );
    expect(hugePayload.status).toBe(413);

    // None of these probes may ever touch the internal backend
    expect(backendCalls).toHaveLength(0);
  });

  it("allows anonymous GET on public catalog without Authorization while blocking anonymous mutations", async () => {
    const anonGet = await proxyGet(new NextRequest(`${APP_ORIGIN}/api/bff/rooms`));
    expect(anonGet.status).toBe(200);
    expect(backendCalls).toHaveLength(1);
    expect(backendCalls[0].headers.authorization).toBeUndefined();

    const anonPost = await proxyPost(
      new NextRequest(`${APP_ORIGIN}/api/bff/client/reservations`, {
        method: "POST",
        headers: { origin: APP_ORIGIN },
        body: JSON.stringify({}),
      }),
    );
    expect(anonPost.status).toBe(401);
    expect(backendCalls).toHaveLength(1);
  });
});

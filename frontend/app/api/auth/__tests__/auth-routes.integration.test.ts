import crypto from "node:crypto";
import http, { type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { SignJWT, exportJWK, generateKeyPair } from "jose";
import { NextRequest } from "next/server";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { POST as backchannelLogoutPost } from "@/app/api/auth/backchannel-logout/route";
import { GET as callbackGet } from "@/app/api/auth/callback/route";
import { GET as loginGet } from "@/app/api/auth/login/route";
import { POST as logoutPost } from "@/app/api/auth/logout/route";
import { GET as sessionGet } from "@/app/api/auth/session/route";
import { BACKCHANNEL_LOGOUT_EVENT } from "@/lib/bff/backchannel-logout";
import { resetBffConfigCache } from "@/lib/bff/config";
import { setRedisClientForTest, type BffRedisLike } from "@/lib/bff/redis";
import { sessionKey } from "@/lib/bff/session-store";

class ControllableRedis implements BffRedisLike {
  readonly strings = new Map<string, { value: string; ttlSeconds?: number }>();
  readonly sets = new Map<string, Set<string>>();
  failAll = false;

  reset() {
    this.strings.clear();
    this.sets.clear();
    this.failAll = false;
  }

  private ensureUp() {
    if (this.failAll) {
      throw new Error("ECONNREFUSED simulated Redis outage");
    }
  }

  async get(key: string): Promise<string | null> {
    this.ensureUp();
    return this.strings.get(key)?.value ?? null;
  }

  async set(key: string, value: string, _exToken: "EX", seconds: number): Promise<string | null> {
    this.ensureUp();
    this.strings.set(key, { value, ttlSeconds: seconds });
    return "OK";
  }

  async del(...keys: string[]): Promise<number> {
    this.ensureUp();
    let count = 0;
    for (const k of keys) {
      if (this.strings.delete(k)) count += 1;
      if (this.sets.delete(k)) count += 1;
    }
    return count;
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
    throw new Error(`Unsupported command: ${command}`);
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
      if (this.strings.delete(`${sessionPrefix}${sid}`)) purged += 1;
      if (hasKcSid) kcSet.delete(sid);
      if (hasSub) subSet.delete(sid);
    }

    if (hasKcSid && !hasSub) this.sets.delete(kcSidKey);
    if (hasSub && !hasKcSid) this.sets.delete(subKey);

    return [purged, 0];
  }

  async scan(cursor: string): Promise<[string, string[]]> {
    this.ensureUp();
    if (cursor !== "0") return ["0", []];
    return ["0", [...this.strings.keys()]];
  }
}

const APP_ORIGIN = "https://app.mybooking.example";
const OIDC_ISSUER = "https://auth.mybooking.example/realms/mybooking";
const CLIENT_ID = "mybooking-bff";
const KID = "integration-rsa-kid-1";

let mockIdpServer: Server;
let mockIdpBaseUrl: string;
let rsaPrivateKey: CryptoKey;
let nextIdTokenNonce = "";
let nextKcSid = "kc-sid-default";
let nextSub = "kc-sub-default";
let tokenExchangeCount = 0;
let revokeCount = 0;

const redis = new ControllableRedis();
const originalEnv = { ...process.env };

function extractCookieValue(setCookieHeaders: string[], cookieName: string): string | null {
  for (const header of setCookieHeaders) {
    if (header.startsWith(`${cookieName}=`)) {
      const firstPart = header.split(";")[0];
      return firstPart.slice(cookieName.length + 1);
    }
  }
  return null;
}

function findSetCookieHeader(setCookieHeaders: string[], cookieName: string): string | undefined {
  return setCookieHeaders.find((h) => h.startsWith(`${cookieName}=`));
}

beforeAll(async () => {
  const { publicKey, privateKey } = await generateKeyPair("RS256");
  rsaPrivateKey = privateKey;
  const publicJwk = await exportJWK(publicKey);
  publicJwk.kid = KID;
  publicJwk.alg = "RS256";
  publicJwk.use = "sig";

  mockIdpServer = http.createServer(async (req, res) => {
    const url = req.url ?? "";

    if (req.method === "GET" && url === "/realms/mybooking/protocol/openid-connect/certs") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ keys: [publicJwk] }));
      return;
    }

    if (req.method === "POST" && url === "/realms/mybooking/protocol/openid-connect/token") {
      tokenExchangeCount += 1;
      const chunks: Buffer[] = [];
      for await (const chunk of req) {
        chunks.push(Buffer.from(chunk));
      }

      const idToken = await new SignJWT({
        iss: OIDC_ISSUER,
        aud: CLIENT_ID,
        sub: nextSub,
        sid: nextKcSid,
        nonce: nextIdTokenNonce,
      })
        .setProtectedHeader({ alg: "RS256", kid: KID })
        .setIssuedAt()
        .setExpirationTime("5m")
        .sign(rsaPrivateKey);

      const accessToken = await new SignJWT({
        iss: OIDC_ISSUER,
        aud: "mybooking-api",
        azp: CLIENT_ID,
        sub: nextSub,
        sid: nextKcSid,
      })
        .setProtectedHeader({ alg: "RS256", kid: KID })
        .setIssuedAt()
        .setExpirationTime("5m")
        .sign(rsaPrivateKey);

      const mockRefreshToken = `${Buffer.from('{"alg":"RS256"}', "utf8").toString("base64url")}.mock-refresh.sig`;
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(
        JSON.stringify({
          access_token: accessToken,
          refresh_token: mockRefreshToken,
          id_token: idToken,
          expires_in: 300,
          token_type: "Bearer",
        }),
      );
      return;
    }

    if (req.method === "POST" && url === "/realms/mybooking/protocol/openid-connect/revoke") {
      revokeCount += 1;
      res.writeHead(200);
      res.end();
      return;
    }

    res.writeHead(404);
    res.end();
  });

  await new Promise<void>((resolve) => {
    mockIdpServer.listen(0, "127.0.0.1", () => resolve());
  });
  const addr = mockIdpServer.address() as AddressInfo;
  mockIdpBaseUrl = `http://127.0.0.1:${addr.port}/realms/mybooking`;

  process.env = {
    ...originalEnv,
    NODE_ENV: "production",
    APP_BASE_URL: APP_ORIGIN,
    BACKEND_INTERNAL_BASE_URL: "http://backend:8080",
    OIDC_ISSUER,
    OIDC_INTERNAL_BASE_URL: mockIdpBaseUrl,
    KC_CLIENT_ID: CLIENT_ID,
    KC_CLIENT_SECRET_BFF: "prod-client-secret-for-integration-test",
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
  await new Promise<void>((resolve) => mockIdpServer.close(() => resolve()));
});

beforeEach(() => {
  redis.reset();
  tokenExchangeCount = 0;
  revokeCount = 0;
  nextKcSid = "kc-sid-1";
  nextSub = "kc-sub-1";
});

async function runLoginStep(returnTo = "/my-reservations") {
  const loginReq = new NextRequest(
    `${APP_ORIGIN}/api/auth/login?returnTo=${encodeURIComponent(returnTo)}`,
    { method: "GET" },
  );
  const loginRes = await loginGet(loginReq);
  const location = loginRes.headers.get("location") ?? "";
  const authUrl = new URL(location);
  const state = authUrl.searchParams.get("state") ?? "";
  const nonce = authUrl.searchParams.get("nonce") ?? "";
  const setCookies = loginRes.headers.getSetCookie();
  const oidcTxnCookie = extractCookieValue(setCookies, "__Host-oidc_txn") ?? "";
  nextIdTokenNonce = nonce;
  return { loginRes, authUrl, state, nonce, oidcTxnCookie, setCookies };
}

describe("BFF /api/auth/* end-to-end route-handler security integration", () => {
  it("completes full PKCE login -> session inspection -> CSRF-protected logout with hardened cookies & encrypted Redis", async () => {
    // 1. GET /api/auth/login
    const { loginRes, authUrl, state, oidcTxnCookie, setCookies: loginCookies } =
      await runLoginStep("/my-reservations");

    expect(loginRes.status).toBe(302);
    expect(loginRes.headers.get("cache-control")).toContain("no-store");
    expect(authUrl.searchParams.get("code_challenge_method")).toBe("S256");
    const txnHeader = findSetCookieHeader(loginCookies, "__Host-oidc_txn") ?? "";
    expect(txnHeader).toContain("HttpOnly");
    expect(txnHeader).toContain("Secure");
    expect(txnHeader.toLowerCase()).toContain("samesite=lax");
    expect(txnHeader).toContain("Path=/");
    expect(txnHeader).toContain("Max-Age=300");

    // 2. GET /api/auth/callback
    const cbReq = new NextRequest(
      `${APP_ORIGIN}/api/auth/callback?code=auth-code-123&state=${encodeURIComponent(state)}`,
      {
        method: "GET",
        headers: { cookie: `__Host-oidc_txn=${oidcTxnCookie}` },
      },
    );
    const cbRes = await callbackGet(cbReq);
    expect(cbRes.status).toBe(302);
    expect(cbRes.headers.get("location")).toBe(`${APP_ORIGIN}/my-reservations`);
    expect(cbRes.headers.get("cache-control")).toContain("no-store");
    expect(tokenExchangeCount).toBe(1);

    const cbCookies = cbRes.headers.getSetCookie();
    const sessionHeader = findSetCookieHeader(cbCookies, "__Host-bm_session") ?? "";
    const clearedTxnHeader = findSetCookieHeader(cbCookies, "__Host-oidc_txn") ?? "";
    expect(sessionHeader).toContain("HttpOnly");
    expect(sessionHeader).toContain("Secure");
    expect(sessionHeader.toLowerCase()).toContain("samesite=lax");
    expect(sessionHeader).toContain("Max-Age=28800");
    expect(clearedTxnHeader).toContain("Max-Age=0");

    const sid = extractCookieValue(cbCookies, "__Host-bm_session") ?? "";
    expect(sid.length).toBeGreaterThanOrEqual(40);

    // Raw Redis value must contain zero plaintext JWTs (T-02, T-13)
    const rawRedisValue = redis.strings.get(sessionKey(sid))?.value ?? "";
    expect(rawRedisValue.length).toBeGreaterThan(0);
    expect(rawRedisValue).not.toContain("eyJ");

    // 3. GET /api/auth/session
    const sessReq = new NextRequest(`${APP_ORIGIN}/api/auth/session`, {
      method: "GET",
      headers: { cookie: `__Host-bm_session=${sid}` },
    });
    const sessRes = await sessionGet(sessReq);
    expect(sessRes.status).toBe(200);
    expect(sessRes.headers.get("cache-control")).toContain("no-store");
    const sessJson = (await sessRes.json()) as { authenticated: boolean; csrfToken: string };
    expect(sessJson.authenticated).toBe(true);
    expect(sessJson.csrfToken.length).toBeGreaterThan(20);

    // 4. POST /api/auth/logout rejects forged Origin and missing/forged CSRF token (T-04)
    const badOriginRes = await logoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
        method: "POST",
        headers: {
          origin: "https://evil.example",
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": sessJson.csrfToken,
        },
      }),
    );
    expect(badOriginRes.status).toBe(403);

    const badCsrfRes = await logoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": "forged-csrf-token",
        },
      }),
    );
    expect(badCsrfRes.status).toBe(403);
    expect(redis.strings.has(sessionKey(sid))).toBe(true);

    // 5. Valid POST /api/auth/logout revokes token, deletes Redis session, clears cookie
    const logoutRes = await logoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
        method: "POST",
        headers: {
          origin: APP_ORIGIN,
          cookie: `__Host-bm_session=${sid}`,
          "x-csrf-token": sessJson.csrfToken,
        },
      }),
    );
    expect(logoutRes.status).toBe(200);
    expect(revokeCount).toBe(1);
    expect(redis.strings.has(sessionKey(sid))).toBe(false);
    const logoutJson = (await logoutRes.json()) as { logoutUrl: string };
    expect(logoutJson.logoutUrl).toContain(`${OIDC_ISSUER}/protocol/openid-connect/logout`);
    expect(findSetCookieHeader(logoutRes.headers.getSetCookie(), "__Host-bm_session")).toContain(
      "Max-Age=0",
    );
  });

  it("allows only one winner across 5 concurrent identical /api/auth/callback requests via atomic GETDEL (T-03)", async () => {
    const { state, oidcTxnCookie } = await runLoginStep("/rooms");

    const makeCbReq = () =>
      new NextRequest(
        `${APP_ORIGIN}/api/auth/callback?code=race-code&state=${encodeURIComponent(state)}`,
        {
          method: "GET",
          headers: { cookie: `__Host-oidc_txn=${oidcTxnCookie}` },
        },
      );

    const responses = await Promise.all([
      callbackGet(makeCbReq()),
      callbackGet(makeCbReq()),
      callbackGet(makeCbReq()),
      callbackGet(makeCbReq()),
      callbackGet(makeCbReq()),
    ]);

    const succeeded = responses.filter((r) => r.headers.get("location") === `${APP_ORIGIN}/rooms`);
    const failed = responses.filter(
      (r) => r.headers.get("location") === `${APP_ORIGIN}/login?error=auth_failed`,
    );

    expect(succeeded).toHaveLength(1);
    expect(failed).toHaveLength(4);
    expect(tokenExchangeCount).toBe(1);
  });

  it("performs zero /token exchange on tampered state or missing oidc_txn cookie (T-03)", async () => {
    const { oidcTxnCookie } = await runLoginStep("/rooms");

    const tamperedStateRes = await callbackGet(
      new NextRequest(`${APP_ORIGIN}/api/auth/callback?code=c1&state=tampered-state`, {
        method: "GET",
        headers: { cookie: `__Host-oidc_txn=${oidcTxnCookie}` },
      }),
    );
    expect(tamperedStateRes.status).toBe(302);
    expect(tamperedStateRes.headers.get("location")).toBe(`${APP_ORIGIN}/login?error=auth_failed`);

    const missingCookieRes = await callbackGet(
      new NextRequest(`${APP_ORIGIN}/api/auth/callback?code=c1&state=anything`, {
        method: "GET",
      }),
    );
    expect(missingCookieRes.status).toBe(302);
    expect(missingCookieRes.headers.get("location")).toBe(`${APP_ORIGIN}/login?error=auth_failed`);
    expect(tokenExchangeCount).toBe(0);
  });

  it("fails closed with 503 during Redis outage without clearing a valid session cookie (T-02)", async () => {
    const { state, oidcTxnCookie } = await runLoginStep("/rooms");
    const cbRes = await callbackGet(
      new NextRequest(
        `${APP_ORIGIN}/api/auth/callback?code=ok-code&state=${encodeURIComponent(state)}`,
        {
          method: "GET",
          headers: { cookie: `__Host-oidc_txn=${oidcTxnCookie}` },
        },
      ),
    );
    const sid = extractCookieValue(cbRes.headers.getSetCookie(), "__Host-bm_session") ?? "";

    // Simulate Redis outage
    redis.failAll = true;

    const loginOutage = await loginGet(new NextRequest(`${APP_ORIGIN}/api/auth/login`));
    expect(loginOutage.status).toBe(503);
    expect(loginOutage.headers.get("retry-after")).toBe("5");

    const sessionOutage = await sessionGet(
      new NextRequest(`${APP_ORIGIN}/api/auth/session`, {
        method: "GET",
        headers: { cookie: `__Host-bm_session=${sid}` },
      }),
    );
    expect(sessionOutage.status).toBe(503);
    expect(sessionOutage.headers.get("retry-after")).toBe("5");
    expect(sessionOutage.headers.get("cache-control")).toContain("no-store");
    // Valid session cookie MUST NOT be cleared on transient Redis outage
    expect(findSetCookieHeader(sessionOutage.headers.getSetCookie(), "__Host-bm_session")).toBeUndefined();
  });

  it("purges active Redis session on valid RS256 back-channel logout, handles duplicate jti idempotently, and rejects invalid tokens (T-09)", async () => {
    nextKcSid = "kc-sid-bcl";
    nextSub = "kc-sub-bcl";
    const { state, oidcTxnCookie } = await runLoginStep("/rooms");
    const cbRes = await callbackGet(
      new NextRequest(
        `${APP_ORIGIN}/api/auth/callback?code=bcl-code&state=${encodeURIComponent(state)}`,
        {
          method: "GET",
          headers: { cookie: `__Host-oidc_txn=${oidcTxnCookie}` },
        },
      ),
    );
    const sid = extractCookieValue(cbRes.headers.getSetCookie(), "__Host-bm_session") ?? "";
    expect(redis.strings.has(sessionKey(sid))).toBe(true);

    // Invalid logout_token containing nonce -> 400
    const badLogoutJwt = await new SignJWT({
      iss: OIDC_ISSUER,
      aud: CLIENT_ID,
      iat: Math.floor(Date.now() / 1000),
      jti: "jti-bad",
      sid: "kc-sid-bcl",
      nonce: "forbidden-nonce",
      events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
    })
      .setProtectedHeader({ alg: "RS256", kid: KID })
      .sign(rsaPrivateKey);

    const badRes = await backchannelLogoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/backchannel-logout`, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ logout_token: badLogoutJwt }).toString(),
      }),
    );
    expect(badRes.status).toBe(400);
    expect(redis.strings.has(sessionKey(sid))).toBe(true);

    // Valid RS256 logout_token -> 200 and purges session immediately
    const validLogoutJwt = await new SignJWT({
      iss: OIDC_ISSUER,
      aud: CLIENT_ID,
      iat: Math.floor(Date.now() / 1000),
      jti: "jti-valid-1",
      sid: "kc-sid-bcl",
      sub: "kc-sub-bcl",
      events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
    })
      .setProtectedHeader({ alg: "RS256", kid: KID })
      .sign(rsaPrivateKey);

    const okRes = await backchannelLogoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/backchannel-logout`, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ logout_token: validLogoutJwt }).toString(),
      }),
    );
    expect(okRes.status).toBe(200);
    expect(redis.strings.has(sessionKey(sid))).toBe(false);

    // Duplicate jti replay -> idempotent 200 OK
    const dupRes = await backchannelLogoutPost(
      new NextRequest(`${APP_ORIGIN}/api/auth/backchannel-logout`, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ logout_token: validLogoutJwt }).toString(),
      }),
    );
    expect(dupRes.status).toBe(200);

    // Subsequent /api/auth/session fails closed and clears stale cookie
    const postLogoutSess = await sessionGet(
      new NextRequest(`${APP_ORIGIN}/api/auth/session`, {
        method: "GET",
        headers: { cookie: `__Host-bm_session=${sid}` },
      }),
    );
    expect(postLogoutSess.status).toBe(200);
    expect(await postLogoutSess.json()).toEqual({ authenticated: false });
    expect(findSetCookieHeader(postLogoutSess.headers.getSetCookie(), "__Host-bm_session")).toContain(
      "Max-Age=0",
    );
  });
});

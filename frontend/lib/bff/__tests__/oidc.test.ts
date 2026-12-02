import crypto from "node:crypto";
import { SignJWT, createLocalJWKSet, exportJWK, generateKeyPair } from "jose";
import { NextRequest } from "next/server";
import { beforeAll, describe, expect, it } from "vitest";
import { loadBffConfig, type BffConfig } from "@/lib/bff/config";
import {
  BffOidcError,
  buildAuthorizationUrl,
  computeCodeChallengeS256,
  generateCodeVerifier,
  sanitizeReturnTo,
  validateSameOrigin,
  verifyIdToken,
} from "@/lib/bff/oidc";

const APP_ORIGIN = "https://app.mybooking.example";
const ISSUER = "https://auth.mybooking.example/realms/mybooking";

let config: BffConfig;
let rsaPrivateKey: CryptoKey;
let localJwks: ReturnType<typeof createLocalJWKSet>;

beforeAll(async () => {
  config = loadBffConfig({
    NODE_ENV: "production",
    APP_BASE_URL: APP_ORIGIN,
    BACKEND_INTERNAL_BASE_URL: "http://backend:8080",
    OIDC_ISSUER: ISSUER,
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "prod-client-secret",
    REDIS_URL: "redis://bff_app:pass@bff-redis:6379/0",
    OIDC_TXN_SECRET: crypto.randomBytes(32).toString("base64"),
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId: "v1",
      keys: { v1: crypto.randomBytes(32).toString("base64") },
    }),
  });

  const { publicKey, privateKey } = await generateKeyPair("RS256");
  rsaPrivateKey = privateKey;
  const publicJwk = await exportJWK(publicKey);
  publicJwk.kid = "test-kid-1";
  publicJwk.alg = "RS256";
  publicJwk.use = "sig";
  localJwks = createLocalJWKSet({ keys: [publicJwk] });
});

describe("sanitizeReturnTo", () => {
  it("allows safe relative application paths with query and hash", () => {
    expect(sanitizeReturnTo("/rooms", APP_ORIGIN)).toBe("/rooms");
    expect(sanitizeReturnTo("/rooms/abc-123?tab=details#reviews", APP_ORIGIN)).toBe(
      "/rooms/abc-123?tab=details#reviews",
    );
    expect(sanitizeReturnTo("/my-reservations", APP_ORIGIN)).toBe("/my-reservations");
  });

  it.each([
    ["external https URL", "https://evil.com/phish"],
    ["protocol-relative URL", "//evil.com"],
    ["backslash bypass", "/\\evil.com"],
    ["encoded backslash", "/%5cevil.com"],
    ["encoded slash", "/%2f/evil.com"],
    ["double slash inside path", "/rooms//evil.com"],
    ["dot-segment traversal", "/rooms/../admin"],
    ["encoded dot-segment", "/%2e%2e/admin"],
    ["CR/LF control characters", "/rooms\r\nSet-Cookie: evil=1"],
    ["null byte", "/rooms\x00"],
    ["over 512 chars", `/${"a".repeat(520)}`],
    ["/api/auth login loop", "/api/auth/login"],
    ["/api/auth callback loop", "/api/auth/callback?code=123"],
    ["empty string", ""],
    ["javascript scheme", "javascript:alert(1)"],
  ])("rejects %s and falls back to /", (_label, candidate) => {
    expect(sanitizeReturnTo(candidate, APP_ORIGIN)).toBe("/");
  });
});

describe("PKCE S256 & authorization URL", () => {
  it("computes RFC 7636 S256 code challenge accurately", () => {
    // RFC 7636 Appendix B test vector
    const rfcVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    const expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
    expect(computeCodeChallengeS256(rfcVerifier)).toBe(expectedChallenge);

    const generated = generateCodeVerifier();
    expect(generated.length).toBeGreaterThanOrEqual(43);
    expect(generated.length).toBeLessThanOrEqual(128);
  });

  it("builds Keycloak authorization URL with PKCE S256 and exact callback URI", () => {
    const url = new URL(
      buildAuthorizationUrl(config, {
        state: "state-1",
        nonce: "nonce-1",
        codeChallenge: "challenge-1",
      }),
    );

    expect(url.origin).toBe("https://auth.mybooking.example");
    expect(url.pathname).toBe("/realms/mybooking/protocol/openid-connect/auth");
    expect(url.searchParams.get("client_id")).toBe("mybooking-bff");
    expect(url.searchParams.get("response_type")).toBe("code");
    expect(url.searchParams.get("code_challenge_method")).toBe("S256");
    expect(url.searchParams.get("redirect_uri")).toBe(`${APP_ORIGIN}/api/auth/callback`);
  });
});

describe("verifyIdToken", () => {
  async function signTestIdToken(claims: Record<string, unknown>, alg = "RS256") {
    return new SignJWT(claims)
      .setProtectedHeader({ alg, kid: "test-kid-1" })
      .setIssuedAt()
      .setExpirationTime("5m")
      .sign(rsaPrivateKey);
  }

  it("accepts a valid RS256 ID token matching iss, aud, and nonce", async () => {
    const jwt = await signTestIdToken({
      iss: ISSUER,
      aud: "mybooking-bff",
      sub: "kc-user-sub-1",
      sid: "kc-session-1",
      nonce: "expected-nonce-123",
    });

    const claims = await verifyIdToken(jwt, {
      config,
      expectedNonce: "expected-nonce-123",
      jwks: localJwks,
    });
    expect(claims).toEqual({ sub: "kc-user-sub-1", sid: "kc-session-1" });
  });

  it("rejects mismatched nonce, wrong audience, and wrong issuer", async () => {
    const wrongNonce = await signTestIdToken({
      iss: ISSUER,
      aud: "mybooking-bff",
      sub: "kc-user-sub-1",
      nonce: "other-nonce",
    });
    await expect(
      verifyIdToken(wrongNonce, { config, expectedNonce: "expected-nonce", jwks: localJwks }),
    ).rejects.toThrow(BffOidcError);

    const wrongAud = await signTestIdToken({
      iss: ISSUER,
      aud: "mybooking-api",
      sub: "kc-user-sub-1",
      nonce: "expected-nonce",
    });
    await expect(
      verifyIdToken(wrongAud, { config, expectedNonce: "expected-nonce", jwks: localJwks }),
    ).rejects.toThrow(BffOidcError);

    const wrongIss = await signTestIdToken({
      iss: "https://evil-idp.example/realms/other",
      aud: "mybooking-bff",
      sub: "kc-user-sub-1",
      nonce: "expected-nonce",
    });
    await expect(
      verifyIdToken(wrongIss, { config, expectedNonce: "expected-nonce", jwks: localJwks }),
    ).rejects.toThrow(BffOidcError);
  });
});

describe("validateSameOrigin", () => {
  it("accepts matching Origin or fallback Referer and rejects foreign or missing headers", () => {
    const okOrigin = new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
      method: "POST",
      headers: { origin: APP_ORIGIN },
    });
    expect(validateSameOrigin(okOrigin, APP_ORIGIN)).toBe(true);

    const okReferer = new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
      method: "POST",
      headers: { referer: `${APP_ORIGIN}/profile` },
    });
    expect(validateSameOrigin(okReferer, APP_ORIGIN)).toBe(true);

    const evilOrigin = new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
      method: "POST",
      headers: { origin: "https://evil.example" },
    });
    expect(validateSameOrigin(evilOrigin, APP_ORIGIN)).toBe(false);

    const missingBoth = new NextRequest(`${APP_ORIGIN}/api/auth/logout`, {
      method: "POST",
    });
    expect(validateSameOrigin(missingBoth, APP_ORIGIN)).toBe(false);
  });
});

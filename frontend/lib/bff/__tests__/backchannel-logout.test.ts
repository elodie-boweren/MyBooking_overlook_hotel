import crypto from "node:crypto";
import { SignJWT, createLocalJWKSet, exportJWK, generateKeyPair } from "jose";
import { beforeAll, describe, expect, it } from "vitest";
import {
  BACKCHANNEL_LOGOUT_EVENT,
  BackchannelLogoutValidationError,
  verifyLogoutToken,
} from "@/lib/bff/backchannel-logout";
import { loadBffConfig, type BffConfig } from "@/lib/bff/config";

const ISSUER = "https://auth.mybooking.example/realms/mybooking";
const NOW_SECONDS = 1_700_000_000;

let config: BffConfig;
let rsaPrivateKey: CryptoKey;
let localJwks: ReturnType<typeof createLocalJWKSet>;

beforeAll(async () => {
  config = loadBffConfig({
    NODE_ENV: "production",
    APP_BASE_URL: "https://app.mybooking.example",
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
  publicJwk.kid = "logout-kid-1";
  publicJwk.alg = "RS256";
  publicJwk.use = "sig";
  localJwks = createLocalJWKSet({ keys: [publicJwk] });
});

async function signLogoutJwt(claims: Record<string, unknown>) {
  return new SignJWT(claims)
    .setProtectedHeader({ alg: "RS256", kid: "logout-kid-1" })
    .sign(rsaPrivateKey);
}

describe("verifyLogoutToken", () => {
  it("accepts valid sid-only, sub-only, and sid+sub logout tokens", async () => {
    const base = {
      iss: ISSUER,
      aud: "mybooking-bff",
      iat: NOW_SECONDS - 10,
      jti: "jti-1",
      events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
    };

    const sidOnly = await signLogoutJwt({ ...base, sid: "kc-sid-1" });
    expect(
      await verifyLogoutToken(sidOnly, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
    ).toEqual({ jti: "jti-1", sid: "kc-sid-1", sub: undefined });

    const subOnly = await signLogoutJwt({ ...base, jti: "jti-2", sub: "kc-sub-1" });
    expect(
      await verifyLogoutToken(subOnly, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
    ).toEqual({ jti: "jti-2", sid: undefined, sub: "kc-sub-1" });

    const both = await signLogoutJwt({ ...base, jti: "jti-3", sid: "kc-sid-1", sub: "kc-sub-1" });
    expect(
      await verifyLogoutToken(both, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
    ).toEqual({ jti: "jti-3", sid: "kc-sid-1", sub: "kc-sub-1" });
  });

  it("rejects logout tokens missing both sid and sub", async () => {
    const token = await signLogoutJwt({
      iss: ISSUER,
      aud: "mybooking-bff",
      iat: NOW_SECONDS - 5,
      jti: "jti-no-target",
      events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
    });

    await expect(
      verifyLogoutToken(token, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
    ).rejects.toThrow(BackchannelLogoutValidationError);
  });

  it("rejects logout tokens containing a nonce claim (prevents ID token replay)", async () => {
    const token = await signLogoutJwt({
      iss: ISSUER,
      aud: "mybooking-bff",
      iat: NOW_SECONDS - 5,
      jti: "jti-with-nonce",
      sid: "kc-sid-1",
      nonce: "should-not-be-here",
      events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
    });

    await expect(
      verifyLogoutToken(token, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
    ).rejects.toThrow(BackchannelLogoutValidationError);
  });

  it("rejects missing jti, missing/malformed events, stale iat (>120s), future iat (>30s), and wrong iss/aud", async () => {
    const cases: Record<string, unknown>[] = [
      // Missing jti
      {
        iss: ISSUER,
        aud: "mybooking-bff",
        iat: NOW_SECONDS,
        sid: "s1",
        events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
      },
      // Missing events
      {
        iss: ISSUER,
        aud: "mybooking-bff",
        iat: NOW_SECONDS,
        jti: "j1",
        sid: "s1",
      },
      // Malformed events
      {
        iss: ISSUER,
        aud: "mybooking-bff",
        iat: NOW_SECONDS,
        jti: "j1",
        sid: "s1",
        events: { "http://example.com/other": {} },
      },
      // Stale iat (121s old)
      {
        iss: ISSUER,
        aud: "mybooking-bff",
        iat: NOW_SECONDS - 121,
        jti: "j1",
        sid: "s1",
        events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
      },
      // Future iat (35s ahead)
      {
        iss: ISSUER,
        aud: "mybooking-bff",
        iat: NOW_SECONDS + 35,
        jti: "j1",
        sid: "s1",
        events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
      },
      // Wrong audience
      {
        iss: ISSUER,
        aud: "mybooking-api",
        iat: NOW_SECONDS,
        jti: "j1",
        sid: "s1",
        events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
      },
      // Wrong issuer
      {
        iss: "https://evil.example/realms/mybooking",
        aud: "mybooking-bff",
        iat: NOW_SECONDS,
        jti: "j1",
        sid: "s1",
        events: { [BACKCHANNEL_LOGOUT_EVENT]: {} },
      },
    ];

    for (const claims of cases) {
      const token = await signLogoutJwt(claims);
      await expect(
        verifyLogoutToken(token, { config, jwks: localJwks, nowSeconds: NOW_SECONDS }),
      ).rejects.toThrow(BackchannelLogoutValidationError);
    }
  });
});

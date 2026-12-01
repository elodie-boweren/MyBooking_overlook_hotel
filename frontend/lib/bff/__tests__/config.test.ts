import crypto from "node:crypto";
import { describe, expect, it } from "vitest";
import { BffConfigError, loadBffConfig } from "@/lib/bff/config";

const VALID_PROD_KEK_B64 = crypto.randomBytes(32).toString("base64");
const VALID_PROD_TXN_SECRET_B64 = crypto.randomBytes(32).toString("base64");

function makeDevEnv(overrides: Record<string, string | undefined> = {}): NodeJS.ProcessEnv {
  return {
    NODE_ENV: "development",
    APP_BASE_URL: "http://localhost:3000",
    BACKEND_INTERNAL_BASE_URL: "http://127.0.0.1:8080",
    OIDC_ISSUER: "http://127.0.0.1:8180/realms/mybooking",
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "dev_only_bff_client_secret_change_me",
    REDIS_URL: "redis://bff_app:dev_only_redis_password@127.0.0.1:6379/0",
    OIDC_TXN_SECRET: "dev_only_32_byte_oidc_txn_secret_change_me",
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId: "v1",
      keys: { v1: "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" },
    }),
    ...overrides,
  };
}

function makeProdEnv(overrides: Record<string, string | undefined> = {}): NodeJS.ProcessEnv {
  return {
    NODE_ENV: "production",
    APP_BASE_URL: "https://app.mybooking.example",
    BACKEND_INTERNAL_BASE_URL: "http://backend:8080",
    OIDC_ISSUER: "https://auth.mybooking.example/realms/mybooking",
    KC_CLIENT_ID: "mybooking-bff",
    KC_CLIENT_SECRET_BFF: "prod-client-secret-value-rotated-via-kms",
    REDIS_URL: "redis://bff_app:strong-redis-pass@bff-redis:6379/0",
    OIDC_TXN_SECRET: VALID_PROD_TXN_SECRET_B64,
    BFF_MASTER_KEK_JSON: JSON.stringify({
      activeKeyId: "v2",
      keys: {
        v1: crypto.randomBytes(32).toString("base64"),
        v2: VALID_PROD_KEK_B64,
      },
    }),
    ...overrides,
  };
}

describe("loadBffConfig", () => {
  it("loads valid development HTTP configuration with dev cookie names", () => {
    const cfg = loadBffConfig(makeDevEnv());

    expect(cfg.isProduction).toBe(false);
    expect(cfg.appPublicOrigin).toBe("http://localhost:3000");
    expect(cfg.sessionCookieName).toBe("bm_session");
    expect(cfg.oidcTxnCookieName).toBe("oidc_txn");
    expect(cfg.cookieSecure).toBe(false);
    expect(cfg.kekKeyring.activeKeyId).toBe("v1");
    expect(cfg.kekKeyring.keys.v1.length).toBe(32);
    expect(cfg.oidcTxnSecret.length).toBe(32);
    expect(cfg.sessionIdleTtlSeconds).toBe(1800);
    expect(cfg.sessionAbsoluteTtlSeconds).toBe(28800);
    expect(cfg.redisCommandTimeoutMs).toBe(1500);
  });

  it("loads valid production HTTPS configuration with __Host- cookie names", () => {
    const cfg = loadBffConfig(makeProdEnv());

    expect(cfg.isProduction).toBe(true);
    expect(cfg.appPublicOrigin).toBe("https://app.mybooking.example");
    expect(cfg.sessionCookieName).toBe("__Host-bm_session");
    expect(cfg.oidcTxnCookieName).toBe("__Host-oidc_txn");
    expect(cfg.cookieSecure).toBe(true);
    expect(cfg.kekKeyring.activeKeyId).toBe("v2");
    expect(Object.keys(cfg.kekKeyring.keys)).toEqual(["v1", "v2"]);
  });

  it("fails closed in production when APP_BASE_URL is not https://", () => {
    expect(() =>
      loadBffConfig(makeProdEnv({ APP_BASE_URL: "http://app.mybooking.example" })),
    ).toThrow(BffConfigError);
  });

  it("fails closed in production when APP_BASE_URL points to localhost", () => {
    expect(() =>
      loadBffConfig(makeProdEnv({ APP_BASE_URL: "https://localhost:3000" })),
    ).toThrow(BffConfigError);
  });

  it("fails closed in production when OIDC_ISSUER is not https://", () => {
    expect(() =>
      loadBffConfig(makeProdEnv({ OIDC_ISSUER: "http://auth.mybooking.example/realms/mybooking" })),
    ).toThrow(BffConfigError);
  });

  it.each([
    "APP_BASE_URL",
    "BACKEND_INTERNAL_BASE_URL",
    "OIDC_ISSUER",
    "KC_CLIENT_SECRET_BFF",
    "REDIS_URL",
    "OIDC_TXN_SECRET",
    "BFF_MASTER_KEK_JSON",
  ])("fails closed when required env var %s is missing", (envVar) => {
    expect(() => loadBffConfig(makeProdEnv({ [envVar]: undefined }))).toThrow(BffConfigError);
  });

  it("fails closed when BFF_MASTER_KEK_JSON is malformed, missing activeKeyId, or wrong byte length", () => {
    expect(() => loadBffConfig(makeDevEnv({ BFF_MASTER_KEK_JSON: "not-json" }))).toThrow(
      BffConfigError,
    );

    expect(() =>
      loadBffConfig(
        makeDevEnv({
          BFF_MASTER_KEK_JSON: JSON.stringify({
            activeKeyId: "v99",
            keys: { v1: VALID_PROD_KEK_B64 },
          }),
        }),
      ),
    ).toThrow(BffConfigError);

    expect(() =>
      loadBffConfig(
        makeDevEnv({
          BFF_MASTER_KEK_JSON: JSON.stringify({
            activeKeyId: "v1",
            keys: { v1: crypto.randomBytes(16).toString("base64") },
          }),
        }),
      ),
    ).toThrow(BffConfigError);
  });

  it("rejects all-zero dev KEK and dev_only_ secrets in production", () => {
    expect(() =>
      loadBffConfig(
        makeProdEnv({
          BFF_MASTER_KEK_JSON: JSON.stringify({
            activeKeyId: "v1",
            keys: { v1: "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" },
          }),
        }),
      ),
    ).toThrow(BffConfigError);

    expect(() =>
      loadBffConfig(makeProdEnv({ KC_CLIENT_SECRET_BFF: "dev_only_secret" })),
    ).toThrow(BffConfigError);

    expect(() =>
      loadBffConfig(makeProdEnv({ OIDC_TXN_SECRET: "dev_only_32_byte_oidc_txn_secret_change_me" })),
    ).toThrow(BffConfigError);
  });

  it("requires rediss:// TLS for non-private Redis hosts in production", () => {
    expect(() =>
      loadBffConfig(makeProdEnv({ REDIS_URL: "redis://user:pass@redis.cloud.example.com:6379/0" })),
    ).toThrow(BffConfigError);

    const tlsCfg = loadBffConfig(
      makeProdEnv({ REDIS_URL: "rediss://user:pass@redis.cloud.example.com:6379/0" }),
    );
    expect(tlsCfg.redisUrl).toMatch(/^rediss:\/\//);
  });

  it("rejects OIDC_TXN_SECRET shorter than 32 bytes", () => {
    expect(() => loadBffConfig(makeDevEnv({ OIDC_TXN_SECRET: "too-short" }))).toThrow(
      BffConfigError,
    );
  });
});

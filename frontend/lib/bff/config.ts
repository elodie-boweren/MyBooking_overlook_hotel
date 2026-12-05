import "server-only";

import crypto from "node:crypto";
import { z } from "zod";

const DEV_PLACEHOLDER_KEK_BASE64 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

export const BFF_SESSION_IDLE_TTL_SECONDS = 1800; // 30 minutes
export const BFF_SESSION_ABSOLUTE_TTL_SECONDS = 28800; // 8 hours
export const BFF_OIDC_TXN_TTL_SECONDS = 300; // 5 minutes
export const BFF_REDIS_COMMAND_TIMEOUT_MS = 1500;

export interface KekKeyring {
  readonly activeKeyId: string;
  readonly keys: Readonly<Record<string, Buffer>>;
}

export interface BffConfig {
  readonly isProduction: boolean;
  readonly appBaseUrl: URL;
  readonly appPublicOrigin: string;
  readonly backendInternalBaseUrl: URL;
  readonly redisUrl: string;
  readonly oidcIssuer: string;
  readonly oidcInternalBaseUrl: string;
  readonly kcClientId: string;
  readonly kcClientSecretBff: string;
  readonly oidcTxnSecret: Buffer;
  readonly kekKeyring: KekKeyring;
  readonly sessionCookieName: "__Host-bm_session" | "bm_session";
  readonly oidcTxnCookieName: "__Host-oidc_txn" | "oidc_txn";
  readonly cookieSecure: boolean;
  readonly sessionIdleTtlSeconds: number;
  readonly sessionAbsoluteTtlSeconds: number;
  readonly oidcTxnTtlSeconds: number;
  readonly redisCommandTimeoutMs: number;
}

export class BffConfigError extends Error {
  constructor(message: string) {
    super(`BFF configuration error: ${message}`);
    this.name = "BffConfigError";
  }
}

const kekJsonSchema = z.object({
  activeKeyId: z.string().trim().min(1, "activeKeyId must be a non-empty string"),
  keys: z
    .record(z.string().trim().min(1), z.string().trim().min(1))
    .refine((obj) => Object.keys(obj).length > 0, "keys map must contain at least one KEK"),
});

function requireEnv(env: NodeJS.ProcessEnv, name: string): string {
  const value = env[name]?.trim();
  if (!value) {
    throw new BffConfigError(`Missing required environment variable ${name}`);
  }
  return value;
}

function parseHttpUrl(raw: string, envName: string): URL {
  let parsed: URL;
  try {
    parsed = new URL(raw);
  } catch {
    throw new BffConfigError(`${envName} must be a valid URL`);
  }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    throw new BffConfigError(`${envName} must use http: or https: protocol`);
  }
  return parsed;
}

function isLocalhostHost(hostname: string): boolean {
  const lower = hostname.toLowerCase();
  return lower === "localhost" || lower === "127.0.0.1" || lower === "::1" || lower === "[::1]";
}

function isPrivateRedisHost(hostname: string): boolean {
  const lower = hostname.toLowerCase();
  if (isLocalhostHost(lower)) return true;
  // Docker Compose internal service hostnames (no dots)
  if (!lower.includes(".")) return true;
  // RFC1918 private IPv4 ranges
  if (lower.startsWith("10.") || lower.startsWith("192.168.")) return true;
  const match172 = /^172\.(\d+)\./.exec(lower);
  if (match172) {
    const secondOctet = Number(match172[1]);
    if (secondOctet >= 16 && secondOctet <= 31) return true;
  }
  return false;
}

function parseKekKeyring(rawJson: string, isProduction: boolean): KekKeyring {
  let parsedJson: unknown;
  try {
    parsedJson = JSON.parse(rawJson);
  } catch {
    throw new BffConfigError("BFF_MASTER_KEK_JSON must be valid JSON");
  }

  const validation = kekJsonSchema.safeParse(parsedJson);
  if (!validation.success) {
    throw new BffConfigError(
      `BFF_MASTER_KEK_JSON schema invalid: ${validation.error.issues.map((i) => i.message).join("; ")}`,
    );
  }

  const { activeKeyId, keys: rawKeys } = validation.data;
  if (!(activeKeyId in rawKeys)) {
    throw new BffConfigError(`BFF_MASTER_KEK_JSON activeKeyId "${activeKeyId}" does not exist in keys`);
  }

  const keys: Record<string, Buffer> = {};
  for (const [keyId, b64Value] of Object.entries(rawKeys)) {
    if (isProduction && b64Value === DEV_PLACEHOLDER_KEK_BASE64) {
      throw new BffConfigError(
        `BFF_MASTER_KEK_JSON key "${keyId}" uses the all-zero dev placeholder in production`,
      );
    }

    const decoded = Buffer.from(b64Value, "base64");
    if (decoded.length !== 32) {
      throw new BffConfigError(
        `BFF_MASTER_KEK_JSON key "${keyId}" must decode to exactly 32 bytes (256-bit AES key), got ${decoded.length} bytes`,
      );
    }
    // Reject non-canonical base64 garbage that accidentally decodes to 32 bytes
    if (decoded.toString("base64") !== b64Value) {
      throw new BffConfigError(`BFF_MASTER_KEK_JSON key "${keyId}" must be valid canonical base64`);
    }
    keys[keyId] = decoded;
  }

  return {
    activeKeyId,
    keys: Object.freeze(keys),
  };
}

function parseOidcTxnSecret(rawSecret: string, isProduction: boolean): Buffer {
  if (isProduction && rawSecret.toLowerCase().startsWith("dev_only_")) {
    throw new BffConfigError("OIDC_TXN_SECRET cannot use a dev_only_ placeholder in production");
  }

  // If canonical base64 decoding to exactly 32 bytes, use raw bytes directly.
  const b64Candidate = Buffer.from(rawSecret, "base64");
  if (b64Candidate.length === 32 && b64Candidate.toString("base64") === rawSecret) {
    return b64Candidate;
  }

  const utf8Bytes = Buffer.from(rawSecret, "utf8");
  if (utf8Bytes.length < 32) {
    throw new BffConfigError("OIDC_TXN_SECRET must be at least 32 bytes (or 32-byte base64)");
  }
  return crypto.createHash("sha256").update(utf8Bytes).digest();
}

function validateRedisUrl(rawUrl: string, isProduction: boolean): string {
  let parsed: URL;
  try {
    parsed = new URL(rawUrl);
  } catch {
    throw new BffConfigError("REDIS_URL must be a valid redis:// or rediss:// URL");
  }

  if (parsed.protocol !== "redis:" && parsed.protocol !== "rediss:") {
    throw new BffConfigError("REDIS_URL must use redis:// or rediss:// protocol");
  }

  if (isProduction && parsed.protocol === "redis:" && !isPrivateRedisHost(parsed.hostname)) {
    throw new BffConfigError(
      "REDIS_URL must use rediss:// (TLS) over non-private network links in production",
    );
  }

  return rawUrl;
}

export function loadBffConfig(env: NodeJS.ProcessEnv = process.env): BffConfig {
  const isProduction = env.NODE_ENV === "production";

  const appBaseUrl = parseHttpUrl(requireEnv(env, "APP_BASE_URL"), "APP_BASE_URL");
  const backendInternalBaseUrl = parseHttpUrl(
    requireEnv(env, "BACKEND_INTERNAL_BASE_URL"),
    "BACKEND_INTERNAL_BASE_URL",
  );
  const oidcIssuerUrl = parseHttpUrl(requireEnv(env, "OIDC_ISSUER"), "OIDC_ISSUER");
  const oidcInternalBaseRaw = env.OIDC_INTERNAL_BASE_URL?.trim();
  const oidcInternalBaseUrl = oidcInternalBaseRaw
    ? parseHttpUrl(oidcInternalBaseRaw, "OIDC_INTERNAL_BASE_URL").toString().replace(/\/$/, "")
    : oidcIssuerUrl.toString().replace(/\/$/, "");

  const allowLocalHttpE2e =
    env.BFF_ALLOW_LOCAL_HTTP_E2E === "true" &&
    isLocalhostHost(appBaseUrl.hostname) &&
    isLocalhostHost(oidcIssuerUrl.hostname);

  if (isProduction && !allowLocalHttpE2e) {
    if (appBaseUrl.protocol !== "https:") {
      throw new BffConfigError("APP_BASE_URL must use https:// in production");
    }
    if (isLocalhostHost(appBaseUrl.hostname)) {
      throw new BffConfigError("APP_BASE_URL cannot point to localhost in production");
    }
    if (oidcIssuerUrl.protocol !== "https:") {
      throw new BffConfigError("OIDC_ISSUER must use https:// in production");
    }
  }

  const kcClientId = env.KC_CLIENT_ID?.trim() || "mybooking-bff";
  const kcClientSecretBff = requireEnv(env, "KC_CLIENT_SECRET_BFF");
  if (isProduction && kcClientSecretBff.toLowerCase().startsWith("dev_only_")) {
    throw new BffConfigError("KC_CLIENT_SECRET_BFF cannot use a dev_only_ placeholder in production");
  }

  const redisUrl = validateRedisUrl(requireEnv(env, "REDIS_URL"), isProduction);
  const oidcTxnSecret = parseOidcTxnSecret(requireEnv(env, "OIDC_TXN_SECRET"), isProduction);
  const kekKeyring = parseKekKeyring(requireEnv(env, "BFF_MASTER_KEK_JSON"), isProduction);

  const isHttps = appBaseUrl.protocol === "https:";

  return Object.freeze({
    isProduction,
    appBaseUrl,
    appPublicOrigin: appBaseUrl.origin,
    backendInternalBaseUrl,
    redisUrl,
    oidcIssuer: oidcIssuerUrl.toString().replace(/\/$/, ""),
    oidcInternalBaseUrl,
    kcClientId,
    kcClientSecretBff,
    oidcTxnSecret,
    kekKeyring,
    sessionCookieName: isHttps ? "__Host-bm_session" : "bm_session",
    oidcTxnCookieName: isHttps ? "__Host-oidc_txn" : "oidc_txn",
    cookieSecure: isHttps,
    sessionIdleTtlSeconds: BFF_SESSION_IDLE_TTL_SECONDS,
    sessionAbsoluteTtlSeconds: BFF_SESSION_ABSOLUTE_TTL_SECONDS,
    oidcTxnTtlSeconds: BFF_OIDC_TXN_TTL_SECONDS,
    redisCommandTimeoutMs: BFF_REDIS_COMMAND_TIMEOUT_MS,
  });
}

let cachedConfig: BffConfig | null = null;

export function getBffConfig(): BffConfig {
  if (!cachedConfig) {
    cachedConfig = loadBffConfig(process.env);
  }
  return cachedConfig;
}

export function resetBffConfigCache(): void {
  cachedConfig = null;
}

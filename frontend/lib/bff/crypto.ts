import "server-only";

import crypto from "node:crypto";
import type { KekKeyring } from "@/lib/bff/config";

export const ENVELOPE_SCHEMA_VERSION = 1 as const;
export const KEK_ROTATION_MIN_RETENTION_SECONDS = 32400; // 8h max session + 1h grace

const AES_256_GCM = "aes-256-gcm";
const GCM_IV_BYTES = 12; // 96-bit IV
const GCM_TAG_BYTES = 16; // 128-bit auth tag
const DEK_BYTES = 32; // 256-bit DEK
const SID_BYTES = 32; // 256-bit opaque session ID
const CSRF_SECRET_BYTES = 32; // 256-bit CSRF HMAC secret

export class BffCryptoError extends Error {
  constructor(message: string) {
    super(`BFF crypto error: ${message}`);
    this.name = "BffCryptoError";
  }
}

export interface SessionPayload {
  accessToken: string;
  refreshToken: string;
  idToken: string;
  expiresAt: number;
  absoluteExpiresAt: number;
  kcsid: string;
  sub: string;
  csrfSecret: string;
}

export interface EncryptedSessionEnvelope {
  schemaVersion: typeof ENVELOPE_SCHEMA_VERSION;
  keyVersion: string;
  refreshVersion: number;
  wrappedDek: string;
  wrappedDekIv: string;
  wrappedDekTag: string;
  ciphertext: string;
  payloadIv: string;
  payloadTag: string;
}

export interface OidcTransactionPayload {
  txnId: string;
  state: string;
  nonce: string;
  codeVerifier: string;
  returnTo: string;
  createdAt: number;
}

export interface OidcTxnCookiePayload {
  txnId: string;
  stateHash: string;
}

interface SingleGcmBlob {
  v: 1;
  iv: string;
  tag: string;
  ct: string;
}

export function generateSessionId(): string {
  return crypto.randomBytes(SID_BYTES).toString("base64url");
}

export function generateCsrfSecret(): string {
  return crypto.randomBytes(CSRF_SECRET_BYTES).toString("base64url");
}

export function generateRandomToken(byteLength = 32): string {
  return crypto.randomBytes(byteLength).toString("base64url");
}

export function sha256Hex(value: string): string {
  return crypto.createHash("sha256").update(value, "utf8").digest("hex");
}

/**
 * Constant-time string comparison. Comparing SHA-256 digests avoids leaking
 * length mismatches while still preventing timing side-channels.
 */
export function timingSafeEqualStrings(a: string, b: string): boolean {
  const digestA = crypto.createHash("sha256").update(a, "utf8").digest();
  const digestB = crypto.createHash("sha256").update(b, "utf8").digest();
  return crypto.timingSafeEqual(digestA, digestB) && a.length === b.length;
}

export function deriveCsrfToken(csrfSecret: string, sid: string): string {
  return crypto.createHmac("sha256", csrfSecret).update(sid, "utf8").digest("base64url");
}

export function verifyCsrfToken(csrfSecret: string, sid: string, candidate: string): boolean {
  if (!candidate) return false;
  const expected = deriveCsrfToken(csrfSecret, sid);
  return timingSafeEqualStrings(expected, candidate);
}

export function buildWrapAad(sid: string, keyVersion: string, refreshVersion: number): Buffer {
  return Buffer.from(`v1:wrap:${sid}:${keyVersion}:${refreshVersion}`, "utf8");
}

export function buildPayloadAad(sid: string, keyVersion: string, refreshVersion: number): Buffer {
  return Buffer.from(`v1:payload:${sid}:${keyVersion}:${refreshVersion}`, "utf8");
}

function decodeFixedBase64(b64: string, expectedBytes: number, fieldName: string): Buffer {
  const buf = Buffer.from(b64, "base64");
  if (buf.length !== expectedBytes) {
    throw new BffCryptoError(`${fieldName} must be ${expectedBytes} bytes`);
  }
  return buf;
}

/**
 * Seals a Redis session payload using two independent AES-256-GCM operations:
 *  1) KEK wraps a fresh CSPRNG 256-bit DEK with AAD `v1:wrap:{sid}:{keyVersion}:{refreshVersion}`
 *  2) Ephemeral DEK encrypts the session payload with AAD `v1:payload:{sid}:{keyVersion}:{refreshVersion}`
 *
 * Fresh CSPRNG 256-bit DEKs and fresh 96-bit IVs keep (key, IV) collision
 * probability negligible under operational limits.
 */
export function encryptSessionEnvelope(
  sid: string,
  refreshVersion: number,
  payload: SessionPayload,
  keyring: KekKeyring,
): EncryptedSessionEnvelope {
  if (!sid) {
    throw new BffCryptoError("sid is required");
  }
  if (!Number.isInteger(refreshVersion) || refreshVersion < 1) {
    throw new BffCryptoError("refreshVersion must be a positive integer");
  }

  const keyVersion = keyring.activeKeyId;
  const kek = keyring.keys[keyVersion];
  if (!kek || kek.length !== DEK_BYTES) {
    throw new BffCryptoError(`Active KEK "${keyVersion}" is unavailable`);
  }

  const dek = crypto.randomBytes(DEK_BYTES);
  try {
    // Operation 1: Wrap ephemeral DEK under active KEK
    const wrappedDekIv = crypto.randomBytes(GCM_IV_BYTES);
    const wrapCipher = crypto.createCipheriv(AES_256_GCM, kek, wrappedDekIv, {
      authTagLength: GCM_TAG_BYTES,
    });
    wrapCipher.setAAD(buildWrapAad(sid, keyVersion, refreshVersion));
    const wrappedDek = Buffer.concat([wrapCipher.update(dek), wrapCipher.final()]);
    const wrappedDekTag = wrapCipher.getAuthTag();

    // Operation 2: Encrypt session payload under ephemeral DEK
    const payloadIv = crypto.randomBytes(GCM_IV_BYTES);
    const payloadCipher = crypto.createCipheriv(AES_256_GCM, dek, payloadIv, {
      authTagLength: GCM_TAG_BYTES,
    });
    payloadCipher.setAAD(buildPayloadAad(sid, keyVersion, refreshVersion));
    const plaintext = Buffer.from(JSON.stringify(payload), "utf8");
    const ciphertext = Buffer.concat([payloadCipher.update(plaintext), payloadCipher.final()]);
    const payloadTag = payloadCipher.getAuthTag();

    return {
      schemaVersion: ENVELOPE_SCHEMA_VERSION,
      keyVersion,
      refreshVersion,
      wrappedDek: wrappedDek.toString("base64"),
      wrappedDekIv: wrappedDekIv.toString("base64"),
      wrappedDekTag: wrappedDekTag.toString("base64"),
      ciphertext: ciphertext.toString("base64"),
      payloadIv: payloadIv.toString("base64"),
      payloadTag: payloadTag.toString("base64"),
    };
  } finally {
    dek.fill(0);
  }
}

export function decryptSessionEnvelope(
  sid: string,
  envelope: EncryptedSessionEnvelope,
  keyring: KekKeyring,
): SessionPayload {
  if (!sid) {
    throw new BffCryptoError("sid is required");
  }
  if (envelope.schemaVersion !== ENVELOPE_SCHEMA_VERSION) {
    throw new BffCryptoError(`Unsupported envelope schemaVersion: ${String(envelope.schemaVersion)}`);
  }
  if (!Number.isInteger(envelope.refreshVersion) || envelope.refreshVersion < 1) {
    throw new BffCryptoError("Invalid envelope refreshVersion");
  }

  const kek = keyring.keys[envelope.keyVersion];
  if (!kek || kek.length !== DEK_BYTES) {
    throw new BffCryptoError(`Unknown KEK version "${envelope.keyVersion}"`);
  }

  let dek: Buffer | null = null;
  try {
    // Operation 1: Unwrap DEK with KEK and verify wrap AAD + tag
    const wrappedDek = Buffer.from(envelope.wrappedDek, "base64");
    const wrappedDekIv = decodeFixedBase64(envelope.wrappedDekIv, GCM_IV_BYTES, "wrappedDekIv");
    const wrappedDekTag = decodeFixedBase64(envelope.wrappedDekTag, GCM_TAG_BYTES, "wrappedDekTag");

    const unwrapDecipher = crypto.createDecipheriv(AES_256_GCM, kek, wrappedDekIv, {
      authTagLength: GCM_TAG_BYTES,
    });
    unwrapDecipher.setAAD(buildWrapAad(sid, envelope.keyVersion, envelope.refreshVersion));
    unwrapDecipher.setAuthTag(wrappedDekTag);
    dek = Buffer.concat([unwrapDecipher.update(wrappedDek), unwrapDecipher.final()]);

    if (dek.length !== DEK_BYTES) {
      throw new BffCryptoError("Unwrapped DEK has invalid length");
    }

    // Operation 2: Decrypt payload with DEK and verify payload AAD + tag
    const ciphertext = Buffer.from(envelope.ciphertext, "base64");
    const payloadIv = decodeFixedBase64(envelope.payloadIv, GCM_IV_BYTES, "payloadIv");
    const payloadTag = decodeFixedBase64(envelope.payloadTag, GCM_TAG_BYTES, "payloadTag");

    const payloadDecipher = crypto.createDecipheriv(AES_256_GCM, dek, payloadIv, {
      authTagLength: GCM_TAG_BYTES,
    });
    payloadDecipher.setAAD(buildPayloadAad(sid, envelope.keyVersion, envelope.refreshVersion));
    payloadDecipher.setAuthTag(payloadTag);
    const plaintext = Buffer.concat([payloadDecipher.update(ciphertext), payloadDecipher.final()]);

    return JSON.parse(plaintext.toString("utf8")) as SessionPayload;
  } catch (err) {
    if (err instanceof BffCryptoError) {
      throw err;
    }
    throw new BffCryptoError("Session envelope authentication or decryption failed");
  } finally {
    if (dek) {
      dek.fill(0);
    }
  }
}

function encryptSingleGcm(plaintextObj: unknown, key: Buffer, aad: string): string {
  const iv = crypto.randomBytes(GCM_IV_BYTES);
  const cipher = crypto.createCipheriv(AES_256_GCM, key, iv, { authTagLength: GCM_TAG_BYTES });
  cipher.setAAD(Buffer.from(aad, "utf8"));
  const plaintext = Buffer.from(JSON.stringify(plaintextObj), "utf8");
  const ct = Buffer.concat([cipher.update(plaintext), cipher.final()]);
  const tag = cipher.getAuthTag();
  const blob: SingleGcmBlob = {
    v: 1,
    iv: iv.toString("base64url"),
    tag: tag.toString("base64url"),
    ct: ct.toString("base64url"),
  };
  return Buffer.from(JSON.stringify(blob), "utf8").toString("base64url");
}

function decryptSingleGcm<T>(encoded: string, key: Buffer, aad: string): T {
  try {
    const raw = Buffer.from(encoded, "base64url").toString("utf8");
    const blob = JSON.parse(raw) as SingleGcmBlob;
    if (blob.v !== 1) {
      throw new BffCryptoError("Unsupported blob version");
    }
    const iv = Buffer.from(blob.iv, "base64url");
    const tag = Buffer.from(blob.tag, "base64url");
    const ct = Buffer.from(blob.ct, "base64url");
    if (iv.length !== GCM_IV_BYTES || tag.length !== GCM_TAG_BYTES) {
      throw new BffCryptoError("Malformed GCM IV or tag");
    }
    const decipher = crypto.createDecipheriv(AES_256_GCM, key, iv, { authTagLength: GCM_TAG_BYTES });
    decipher.setAAD(Buffer.from(aad, "utf8"));
    decipher.setAuthTag(tag);
    const plaintext = Buffer.concat([decipher.update(ct), decipher.final()]);
    return JSON.parse(plaintext.toString("utf8")) as T;
  } catch (err) {
    if (err instanceof BffCryptoError) {
      throw err;
    }
    throw new BffCryptoError("GCM blob authentication or decryption failed");
  }
}

export function encryptOidcTxnRecord(txn: OidcTransactionPayload, secret: Buffer): string {
  return encryptSingleGcm(txn, secret, `v1:oidc_txn:${txn.txnId}`);
}

export function decryptOidcTxnRecord(
  encoded: string,
  txnId: string,
  secret: Buffer,
): OidcTransactionPayload {
  return decryptSingleGcm<OidcTransactionPayload>(encoded, secret, `v1:oidc_txn:${txnId}`);
}

export function encryptOidcTxnCookie(payload: OidcTxnCookiePayload, secret: Buffer): string {
  return encryptSingleGcm(payload, secret, "v1:oidc_txn_cookie");
}

export function decryptOidcTxnCookie(encoded: string, secret: Buffer): OidcTxnCookiePayload {
  return decryptSingleGcm<OidcTxnCookiePayload>(encoded, secret, "v1:oidc_txn_cookie");
}

export interface KekRetirementCheckInput {
  keyVersion: string;
  activeKeyId: string;
  rotatedAtMs: number;
  nowMs: number;
  trailingHourDecryptCount: number;
  remainingRedisEnvelopeCount: number;
}

export interface KekRetirementCheckResult {
  retirable: boolean;
  reason?: string;
}

/**
 * Enforces the KEK retirement lifecycle gate:
 *  - Cannot retire the active KEK
 *  - Must retain read-only for >= 9h (32,400s = 8h max session + 1h grace)
 *  - Trailing-hour decrypt metric for this keyVersion must be 0
 *  - Non-blocking Redis SCAN must confirm 0 remaining envelopes reference keyVersion
 */
export function evaluateKekRetirement(input: KekRetirementCheckInput): KekRetirementCheckResult {
  if (input.keyVersion === input.activeKeyId) {
    return { retirable: false, reason: "Cannot retire the currently active KEK" };
  }
  const elapsedSeconds = Math.floor((input.nowMs - input.rotatedAtMs) / 1000);
  if (elapsedSeconds < KEK_ROTATION_MIN_RETENTION_SECONDS) {
    return {
      retirable: false,
      reason: `Retention window not met (${elapsedSeconds}s < ${KEK_ROTATION_MIN_RETENTION_SECONDS}s)`,
    };
  }
  if (input.trailingHourDecryptCount > 0) {
    return {
      retirable: false,
      reason: `Trailing-hour decrypt count is non-zero (${input.trailingHourDecryptCount})`,
    };
  }
  if (input.remainingRedisEnvelopeCount > 0) {
    return {
      retirable: false,
      reason: `Redis SCAN found ${input.remainingRedisEnvelopeCount} envelopes still referencing ${input.keyVersion}`,
    };
  }
  return { retirable: true };
}

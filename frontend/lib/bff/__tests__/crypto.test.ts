import crypto from "node:crypto";
import { describe, expect, it } from "vitest";
import type { KekKeyring } from "@/lib/bff/config";
import {
  BffCryptoError,
  KEK_ROTATION_MIN_RETENTION_SECONDS,
  decryptOidcTxnCookie,
  decryptOidcTxnRecord,
  decryptSessionEnvelope,
  deriveCsrfToken,
  encryptOidcTxnCookie,
  encryptOidcTxnRecord,
  encryptSessionEnvelope,
  evaluateKekRetirement,
  generateCsrfSecret,
  generateSessionId,
  verifyCsrfToken,
  type SessionPayload,
} from "@/lib/bff/crypto";

function makeKeyring(activeKeyId = "v1"): KekKeyring {
  return {
    activeKeyId,
    keys: {
      v1: crypto.randomBytes(32),
      v2: crypto.randomBytes(32),
    },
  };
}

function makeFakeJwt(kind: string): string {
  const header = Buffer.from('{"alg":"RS256"}', "utf8").toString("base64url");
  return `${header}.${kind}.sig`;
}

function makePayload(): SessionPayload {
  const now = Date.now();
  return {
    accessToken: makeFakeJwt("access-payload"),
    refreshToken: makeFakeJwt("refresh-payload"),
    idToken: makeFakeJwt("id-payload"),
    expiresAt: now + 5 * 60 * 1000,
    absoluteExpiresAt: now + 8 * 60 * 60 * 1000,
    kcsid: "kc-session-uuid-123",
    sub: "kc-subject-uuid-456",
    csrfSecret: generateCsrfSecret(),
  };
}

function flipFirstByteBase64(b64: string): string {
  const buf = Buffer.from(b64, "base64");
  buf[0] ^= 0xff;
  return buf.toString("base64");
}

describe("BFF two-operation AES-256-GCM envelope crypto", () => {
  it("encrypts and decrypts a session envelope cleanly with zero plaintext token leakage", () => {
    const keyring = makeKeyring("v1");
    const sid = generateSessionId();
    const payload = makePayload();

    const envelope = encryptSessionEnvelope(sid, 1, payload, keyring);
    const serialized = JSON.stringify(envelope);

    expect(serialized).not.toContain("eyJ");
    expect(serialized).not.toContain(payload.csrfSecret);
    expect(serialized).not.toContain(payload.kcsid);
    expect(envelope.wrappedDekIv).not.toBe(envelope.payloadIv);

    const decrypted = decryptSessionEnvelope(sid, envelope, keyring);
    expect(decrypted).toEqual(payload);
  });

  it("uses fresh DEKs and IVs on every encryption call", () => {
    const keyring = makeKeyring("v1");
    const sid = generateSessionId();
    const payload = makePayload();

    const env1 = encryptSessionEnvelope(sid, 1, payload, keyring);
    const env2 = encryptSessionEnvelope(sid, 1, payload, keyring);

    expect(env1.wrappedDek).not.toBe(env2.wrappedDek);
    expect(env1.wrappedDekIv).not.toBe(env2.wrappedDekIv);
    expect(env1.payloadIv).not.toBe(env2.payloadIv);
    expect(env1.ciphertext).not.toBe(env2.ciphertext);
  });

  it("rejects tampered wrappedDekTag, payloadTag, and ciphertext", () => {
    const keyring = makeKeyring("v1");
    const sid = generateSessionId();
    const envelope = encryptSessionEnvelope(sid, 1, makePayload(), keyring);

    expect(() =>
      decryptSessionEnvelope(
        sid,
        { ...envelope, wrappedDekTag: flipFirstByteBase64(envelope.wrappedDekTag) },
        keyring,
      ),
    ).toThrow(BffCryptoError);

    expect(() =>
      decryptSessionEnvelope(
        sid,
        { ...envelope, payloadTag: flipFirstByteBase64(envelope.payloadTag) },
        keyring,
      ),
    ).toThrow(BffCryptoError);

    expect(() =>
      decryptSessionEnvelope(
        sid,
        { ...envelope, ciphertext: flipFirstByteBase64(envelope.ciphertext) },
        keyring,
      ),
    ).toThrow(BffCryptoError);
  });

  it("rejects AAD mismatches on swapped sid, tampered keyVersion, or rolled-back refreshVersion", () => {
    const keyring = makeKeyring("v1");
    const sidA = generateSessionId();
    const sidB = generateSessionId();
    const envelope = encryptSessionEnvelope(sidA, 2, makePayload(), keyring);

    // Ciphertext transplantation across sessions
    expect(() => decryptSessionEnvelope(sidB, envelope, keyring)).toThrow(BffCryptoError);

    // Rollback of refreshVersion
    expect(() => decryptSessionEnvelope(sidA, { ...envelope, refreshVersion: 1 }, keyring)).toThrow(
      BffCryptoError,
    );

    // Tampered keyVersion
    expect(() => decryptSessionEnvelope(sidA, { ...envelope, keyVersion: "v2" }, keyring)).toThrow(
      BffCryptoError,
    );
  });

  it("supports lazy KEK rotation without invalidating active sessions", () => {
    const v1Key = crypto.randomBytes(32);
    const v2Key = crypto.randomBytes(32);

    const keyringV1: KekKeyring = { activeKeyId: "v1", keys: { v1: v1Key } };
    const keyringV2: KekKeyring = { activeKeyId: "v2", keys: { v1: v1Key, v2: v2Key } };

    const sid = generateSessionId();
    const payload = makePayload();

    const oldEnvelope = encryptSessionEnvelope(sid, 1, payload, keyringV1);
    expect(oldEnvelope.keyVersion).toBe("v1");

    // Existing v1 session still decrypts cleanly after activeKeyId switches to v2
    expect(decryptSessionEnvelope(sid, oldEnvelope, keyringV2)).toEqual(payload);

    // Next refresh automatically re-seals under v2
    const refreshedEnvelope = encryptSessionEnvelope(sid, 2, payload, keyringV2);
    expect(refreshedEnvelope.keyVersion).toBe("v2");
    expect(decryptSessionEnvelope(sid, refreshedEnvelope, keyringV2)).toEqual(payload);
  });

  it("enforces all KEK retirement safety gates (active check, >=9h retention, 0 decrypts, 0 SCAN matches)", () => {
    const rotatedAtMs = 1_700_000_000_000;
    const after9h = rotatedAtMs + KEK_ROTATION_MIN_RETENTION_SECONDS * 1000;

    expect(
      evaluateKekRetirement({
        keyVersion: "v2",
        activeKeyId: "v2",
        rotatedAtMs,
        nowMs: after9h,
        trailingHourDecryptCount: 0,
        remainingRedisEnvelopeCount: 0,
      }).retirable,
    ).toBe(false);

    expect(
      evaluateKekRetirement({
        keyVersion: "v1",
        activeKeyId: "v2",
        rotatedAtMs,
        nowMs: after9h - 1000,
        trailingHourDecryptCount: 0,
        remainingRedisEnvelopeCount: 0,
      }).retirable,
    ).toBe(false);

    expect(
      evaluateKekRetirement({
        keyVersion: "v1",
        activeKeyId: "v2",
        rotatedAtMs,
        nowMs: after9h,
        trailingHourDecryptCount: 1,
        remainingRedisEnvelopeCount: 0,
      }).retirable,
    ).toBe(false);

    expect(
      evaluateKekRetirement({
        keyVersion: "v1",
        activeKeyId: "v2",
        rotatedAtMs,
        nowMs: after9h,
        trailingHourDecryptCount: 0,
        remainingRedisEnvelopeCount: 2,
      }).retirable,
    ).toBe(false);

    expect(
      evaluateKekRetirement({
        keyVersion: "v1",
        activeKeyId: "v2",
        rotatedAtMs,
        nowMs: after9h,
        trailingHourDecryptCount: 0,
        remainingRedisEnvelopeCount: 0,
      }).retirable,
    ).toBe(true);
  });

  it("derives and verifies session-bound HMAC CSRF tokens in constant time", () => {
    const secret = generateCsrfSecret();
    const sidA = generateSessionId();
    const sidB = generateSessionId();

    const tokenA = deriveCsrfToken(secret, sidA);
    expect(verifyCsrfToken(secret, sidA, tokenA)).toBe(true);
    expect(verifyCsrfToken(secret, sidB, tokenA)).toBe(false);
    expect(verifyCsrfToken(secret, sidA, `${tokenA}x`)).toBe(false);
    expect(verifyCsrfToken(secret, sidA, "")).toBe(false);
  });

  it("seals and authenticates OIDC transaction Redis records and cookies", () => {
    const secret = crypto.randomBytes(32);
    const txn = {
      txnId: "txn-123",
      state: "state-abc",
      nonce: "nonce-xyz",
      codeVerifier: "verifier-123",
      returnTo: "/rooms",
      createdAt: Date.now(),
    };

    const sealedTxn = encryptOidcTxnRecord(txn, secret);
    expect(decryptOidcTxnRecord(sealedTxn, "txn-123", secret)).toEqual(txn);
    expect(() => decryptOidcTxnRecord(sealedTxn, "txn-other", secret)).toThrow(BffCryptoError);

    const cookiePayload = { txnId: "txn-123", stateHash: "deadbeef" };
    const sealedCookie = encryptOidcTxnCookie(cookiePayload, secret);
    expect(decryptOidcTxnCookie(sealedCookie, secret)).toEqual(cookiePayload);
  });
});

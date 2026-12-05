import { NextResponse, type NextRequest } from "next/server";
import { getBffConfig } from "@/lib/bff/config";
import { encryptOidcTxnCookie, generateRandomToken, sha256Hex } from "@/lib/bff/crypto";
import {
  applyNoStoreHeaders,
  buildAuthorizationUrl,
  computeCodeChallengeS256,
  generateCodeVerifier,
  sanitizeReturnTo,
  setOidcTxnCookie,
} from "@/lib/bff/oidc";
import { BffRedisUnavailableError, getRedisClient } from "@/lib/bff/redis";
import { saveOidcTransaction } from "@/lib/bff/session-store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: NextRequest): Promise<NextResponse> {
  const config = getBffConfig();
  const redis = getRedisClient(config);

  const rawReturnTo = request.nextUrl.searchParams.get("returnTo");
  const screenHintParam = request.nextUrl.searchParams.get("screen_hint");
  const returnTo = sanitizeReturnTo(rawReturnTo, config.appPublicOrigin);

  const txnId = generateRandomToken(32);
  const state = generateRandomToken(32);
  const nonce = generateRandomToken(32);
  const codeVerifier = generateCodeVerifier();
  const codeChallenge = computeCodeChallengeS256(codeVerifier);

  try {
    await saveOidcTransaction(
      {
        txnId,
        state,
        nonce,
        codeVerifier,
        returnTo,
        createdAt: Date.now(),
      },
      config,
      redis,
    );
  } catch (err) {
    if (err instanceof BffRedisUnavailableError) {
      const res = NextResponse.json(
        { error: "SESSION_STORE_UNAVAILABLE" },
        { status: 503, headers: { "Retry-After": "5" } },
      );
      return applyNoStoreHeaders(res);
    }
    throw err;
  }

  const encryptedCookie = encryptOidcTxnCookie(
    { txnId, stateHash: sha256Hex(state) },
    config.oidcTxnSecret,
  );

  const authorizationUrl = buildAuthorizationUrl(config, {
    state,
    nonce,
    codeChallenge,
    screenHint: screenHintParam === "register" ? "register" : undefined,
  });

  const response = NextResponse.redirect(authorizationUrl, { status: 302 });
  setOidcTxnCookie(response, encryptedCookie, config);
  return applyNoStoreHeaders(response);
}

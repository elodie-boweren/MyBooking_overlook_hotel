import { NextResponse, type NextRequest } from "next/server";
import { getBffConfig } from "@/lib/bff/config";
import {
  decryptOidcTxnCookie,
  generateCsrfSecret,
  sha256Hex,
  timingSafeEqualStrings,
} from "@/lib/bff/crypto";
import {
  applyNoStoreHeaders,
  clearOidcTxnCookie,
  exchangeAuthorizationCode,
  setSessionCookie,
  verifyIdToken,
} from "@/lib/bff/oidc";
import { BffRedisUnavailableError, getRedisClient } from "@/lib/bff/redis";
import { consumeOidcTransaction, createSession } from "@/lib/bff/session-store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

function authFailedRedirect(appPublicOrigin: string): NextResponse {
  return NextResponse.redirect(new URL("/login?error=auth_failed", appPublicOrigin), {
    status: 302,
  });
}

export async function GET(request: NextRequest): Promise<NextResponse> {
  const config = getBffConfig();
  const redis = getRedisClient(config);

  const failClosed = (): NextResponse => {
    const res = authFailedRedirect(config.appPublicOrigin);
    clearOidcTxnCookie(res, config);
    return applyNoStoreHeaders(res);
  };

  const errorParam = request.nextUrl.searchParams.get("error");
  const code = request.nextUrl.searchParams.get("code")?.trim() ?? "";
  const queryState = request.nextUrl.searchParams.get("state")?.trim() ?? "";
  const rawTxnCookie = request.cookies.get(config.oidcTxnCookieName)?.value ?? "";

  if (errorParam || !code || !queryState || !rawTxnCookie) {
    return failClosed();
  }

  let cookiePayload: { txnId: string; stateHash: string };
  try {
    cookiePayload = decryptOidcTxnCookie(rawTxnCookie, config.oidcTxnSecret);
  } catch {
    return failClosed();
  }

  // Constant-time stateHash comparison against encrypted cookie before Redis GETDEL
  const computedStateHash = sha256Hex(queryState);
  if (!timingSafeEqualStrings(computedStateHash, cookiePayload.stateHash)) {
    return failClosed();
  }

  try {
    // Authoritative one-time consumption via atomic Redis GETDEL
    const txn = await consumeOidcTransaction(cookiePayload.txnId, config, redis);
    if (!txn || !timingSafeEqualStrings(queryState, txn.state)) {
      return failClosed();
    }

    const tokens = await exchangeAuthorizationCode(config, {
      code,
      codeVerifier: txn.codeVerifier,
    });

    const idClaims = await verifyIdToken(tokens.idToken, {
      config,
      expectedNonce: txn.nonce,
    });

    const nowMs = Date.now();
    const created = await createSession(
      {
        accessToken: tokens.accessToken,
        refreshToken: tokens.refreshToken,
        idToken: tokens.idToken,
        expiresAt: nowMs + tokens.expiresIn * 1000,
        absoluteExpiresAt: nowMs + config.sessionAbsoluteTtlSeconds * 1000,
        kcsid: idClaims.sid,
        sub: idClaims.sub,
        csrfSecret: generateCsrfSecret(),
      },
      config,
      redis,
      nowMs,
    );

    const response = NextResponse.redirect(new URL(txn.returnTo, config.appPublicOrigin), {
      status: 302,
    });
    clearOidcTxnCookie(response, config);
    setSessionCookie(response, created.sid, config);
    return applyNoStoreHeaders(response);
  } catch (err) {
    if (err instanceof BffRedisUnavailableError) {
      const res = NextResponse.json(
        { error: "SESSION_STORE_UNAVAILABLE" },
        { status: 503, headers: { "Retry-After": "5" } },
      );
      clearOidcTxnCookie(res, config);
      return applyNoStoreHeaders(res);
    }
    return failClosed();
  }
}

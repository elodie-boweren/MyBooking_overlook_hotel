import { NextResponse, type NextRequest } from "next/server";
import { getBffConfig } from "@/lib/bff/config";
import { verifyCsrfToken } from "@/lib/bff/crypto";
import {
  applyNoStoreHeaders,
  buildEndSessionUrl,
  clearSessionCookie,
  revokeRefreshTokenBestEffort,
  validateSameOrigin,
} from "@/lib/bff/oidc";
import { BffRedisUnavailableError, getRedisClient } from "@/lib/bff/redis";
import { deleteSession, getSession } from "@/lib/bff/session-store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function POST(request: NextRequest): Promise<NextResponse> {
  const config = getBffConfig();
  const redis = getRedisClient(config);

  if (!validateSameOrigin(request, config.appPublicOrigin)) {
    return applyNoStoreHeaders(NextResponse.json({ error: "CSRF_ORIGIN_MISMATCH" }, { status: 403 }));
  }

  const sid = request.cookies.get(config.sessionCookieName)?.value?.trim() ?? "";
  if (!sid) {
    const res = NextResponse.json({ logoutUrl: buildEndSessionUrl(config) }, { status: 200 });
    clearSessionCookie(res, config);
    return applyNoStoreHeaders(res);
  }

  try {
    const session = await getSession(sid, config, redis, { touch: false });
    if (!session) {
      const res = NextResponse.json({ logoutUrl: buildEndSessionUrl(config) }, { status: 200 });
      clearSessionCookie(res, config);
      return applyNoStoreHeaders(res);
    }

    const csrfHeader = request.headers.get("x-csrf-token")?.trim() ?? "";
    if (!verifyCsrfToken(session.payload.csrfSecret, sid, csrfHeader)) {
      return applyNoStoreHeaders(
        NextResponse.json({ error: "CSRF_TOKEN_INVALID" }, { status: 403 }),
      );
    }

    await revokeRefreshTokenBestEffort(config, session.payload.refreshToken);
    await deleteSession(sid, config, redis, {
      kcsid: session.payload.kcsid,
      sub: session.payload.sub,
    });

    const logoutUrl = buildEndSessionUrl(config, session.payload.idToken);
    const res = NextResponse.json({ logoutUrl }, { status: 200 });
    clearSessionCookie(res, config);
    return applyNoStoreHeaders(res);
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
}

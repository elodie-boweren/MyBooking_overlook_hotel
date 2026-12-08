import { NextResponse, type NextRequest } from "next/server";
import { getBffConfig } from "@/lib/bff/config";
import { deriveCsrfToken } from "@/lib/bff/crypto";
import { applyNoStoreHeaders, clearSessionCookie } from "@/lib/bff/oidc";
import { BffRedisUnavailableError, getRedisClient } from "@/lib/bff/redis";
import { getSession } from "@/lib/bff/session-store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: NextRequest): Promise<NextResponse> {
  const config = getBffConfig();
  const redis = getRedisClient(config);

  const sid = request.cookies.get(config.sessionCookieName)?.value?.trim() ?? "";
  if (!sid) {
    return applyNoStoreHeaders(NextResponse.json({ authenticated: false }, { status: 200 }));
  }

  try {
    const session = await getSession(sid, config, redis, { touch: true });
    if (!session) {
      const res = NextResponse.json({ authenticated: false }, { status: 200 });
      clearSessionCookie(res, config);
      return applyNoStoreHeaders(res);
    }

    const csrfToken = deriveCsrfToken(session.payload.csrfSecret, sid);
    return applyNoStoreHeaders(
      NextResponse.json({ authenticated: true, csrfToken }, { status: 200 }),
    );
  } catch (err) {
    if (err instanceof BffRedisUnavailableError) {
      // Fail closed 503 WITHOUT clearing the valid session cookie
      const res = NextResponse.json(
        { error: "SESSION_STORE_UNAVAILABLE" },
        { status: 503, headers: { "Retry-After": "5" } },
      );
      return applyNoStoreHeaders(res);
    }
    throw err;
  }
}

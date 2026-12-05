import { NextResponse, type NextRequest } from "next/server";
import {
  BackchannelLogoutValidationError,
  verifyLogoutToken,
} from "@/lib/bff/backchannel-logout";
import { getBffConfig } from "@/lib/bff/config";
import { applyNoStoreHeaders } from "@/lib/bff/oidc";
import { BffRedisUnavailableError, getRedisClient } from "@/lib/bff/redis";
import { purgeSessionsForBackchannelLogout } from "@/lib/bff/session-store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const MAX_BACKCHANNEL_BODY_BYTES = 16 * 1024;

export async function POST(request: NextRequest): Promise<NextResponse> {
  const config = getBffConfig();
  const redis = getRedisClient(config);

  let rawBody: string;
  try {
    rawBody = await request.text();
  } catch {
    return applyNoStoreHeaders(NextResponse.json({ error: "INVALID_BODY" }, { status: 400 }));
  }

  if (Buffer.byteLength(rawBody, "utf8") > MAX_BACKCHANNEL_BODY_BYTES) {
    return applyNoStoreHeaders(NextResponse.json({ error: "PAYLOAD_TOO_LARGE" }, { status: 413 }));
  }

  const form = new URLSearchParams(rawBody);
  const logoutToken = form.get("logout_token")?.trim() ?? "";
  if (!logoutToken) {
    return applyNoStoreHeaders(NextResponse.json({ error: "MISSING_LOGOUT_TOKEN" }, { status: 400 }));
  }

  let claims: { jti: string; sid?: string; sub?: string };
  try {
    claims = await verifyLogoutToken(logoutToken, { config });
  } catch (err) {
    if (err instanceof BackchannelLogoutValidationError) {
      return applyNoStoreHeaders(
        NextResponse.json({ error: "INVALID_LOGOUT_TOKEN" }, { status: 400 }),
      );
    }
    throw err;
  }

  try {
    await purgeSessionsForBackchannelLogout(
      { jti: claims.jti, kcSid: claims.sid, sub: claims.sub },
      redis,
    );
    return applyNoStoreHeaders(NextResponse.json({ status: "ok" }, { status: 200 }));
  } catch (err) {
    if (err instanceof BffRedisUnavailableError) {
      return applyNoStoreHeaders(
        NextResponse.json(
          { error: "SESSION_STORE_UNAVAILABLE" },
          { status: 503, headers: { "Retry-After": "5" } },
        ),
      );
    }
    throw err;
  }
}

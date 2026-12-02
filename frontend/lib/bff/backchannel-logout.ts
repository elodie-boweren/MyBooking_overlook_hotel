import "server-only";

import { jwtVerify, type JWTVerifyGetKey } from "jose";
import type { BffConfig } from "@/lib/bff/config";
import { getOidcJwks } from "@/lib/bff/oidc";

export const BACKCHANNEL_LOGOUT_EVENT =
  "http://schemas.openid.net/event/backchannel-logout" as const;
export const MAX_LOGOUT_TOKEN_AGE_SECONDS = 120;
export const LOGOUT_TOKEN_CLOCK_SKEW_SECONDS = 30;

export class BackchannelLogoutValidationError extends Error {
  constructor(message: string) {
    super(`Invalid back-channel logout_token: ${message}`);
    this.name = "BackchannelLogoutValidationError";
  }
}

export interface VerifiedLogoutTokenClaims {
  jti: string;
  sid?: string;
  sub?: string;
}

/**
 * Validates an OIDC Back-Channel Logout token per OpenID Connect Back-Channel Logout 1.0:
 *  - RS256 signature verified against Keycloak JWKS
 *  - iss === config.oidcIssuer, aud === config.kcClientId
 *  - events contains "http://schemas.openid.net/event/backchannel-logout"
 *  - jti present and non-empty
 *  - nonce explicitly absent (prevents ID token replay)
 *  - iat within 120s max age and <= 30s future skew; exp >= now - 30s if present
 *  - at least one non-empty sid or sub present
 */
export async function verifyLogoutToken(
  logoutToken: string,
  options: { config: BffConfig; jwks?: JWTVerifyGetKey; nowSeconds?: number },
): Promise<VerifiedLogoutTokenClaims> {
  if (!logoutToken || typeof logoutToken !== "string") {
    throw new BackchannelLogoutValidationError("missing logout_token");
  }

  const jwks = options.jwks ?? getOidcJwks(options.config);
  const nowSeconds = options.nowSeconds ?? Math.floor(Date.now() / 1000);

  let payload: Record<string, unknown>;
  try {
    const verified = await jwtVerify(logoutToken, jwks, {
      issuer: options.config.oidcIssuer,
      audience: options.config.kcClientId,
      algorithms: ["RS256"],
      clockTolerance: LOGOUT_TOKEN_CLOCK_SKEW_SECONDS,
      currentDate: new Date(nowSeconds * 1000),
    });
    payload = verified.payload as Record<string, unknown>;
  } catch {
    throw new BackchannelLogoutValidationError("signature or standard JWT claim verification failed");
  }

  // Explicit absence of nonce prevents replaying regular ID tokens as logout tokens
  if ("nonce" in payload && payload.nonce !== undefined) {
    throw new BackchannelLogoutValidationError("nonce claim is forbidden in logout_token");
  }

  // Validate required back-channel logout event claim
  const events = payload.events;
  if (
    !events ||
    typeof events !== "object" ||
    Array.isArray(events) ||
    !(BACKCHANNEL_LOGOUT_EVENT in events)
  ) {
    throw new BackchannelLogoutValidationError("missing required backchannel-logout event");
  }
  const eventPayload = (events as Record<string, unknown>)[BACKCHANNEL_LOGOUT_EVENT];
  if (!eventPayload || typeof eventPayload !== "object" || Array.isArray(eventPayload)) {
    throw new BackchannelLogoutValidationError("malformed backchannel-logout event payload");
  }

  const jti = typeof payload.jti === "string" ? payload.jti.trim() : "";
  if (!jti) {
    throw new BackchannelLogoutValidationError("missing jti claim");
  }

  const iat = payload.iat;
  if (typeof iat !== "number" || !Number.isFinite(iat)) {
    throw new BackchannelLogoutValidationError("missing iat claim");
  }
  if (nowSeconds - iat > MAX_LOGOUT_TOKEN_AGE_SECONDS) {
    throw new BackchannelLogoutValidationError("logout_token iat exceeds maximum 120s age");
  }
  if (iat > nowSeconds + LOGOUT_TOKEN_CLOCK_SKEW_SECONDS) {
    throw new BackchannelLogoutValidationError("logout_token iat is too far in the future");
  }

  if (payload.exp !== undefined) {
    if (typeof payload.exp !== "number" || !Number.isFinite(payload.exp)) {
      throw new BackchannelLogoutValidationError("invalid exp claim");
    }
    if (payload.exp < nowSeconds - LOGOUT_TOKEN_CLOCK_SKEW_SECONDS) {
      throw new BackchannelLogoutValidationError("logout_token has expired");
    }
  }

  const sid = typeof payload.sid === "string" && payload.sid.trim() ? payload.sid.trim() : undefined;
  const sub = typeof payload.sub === "string" && payload.sub.trim() ? payload.sub.trim() : undefined;

  if (!sid && !sub) {
    throw new BackchannelLogoutValidationError("logout_token must contain at least sid or sub");
  }

  return { jti, sid, sub };
}

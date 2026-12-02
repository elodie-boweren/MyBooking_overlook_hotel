import "server-only";

import crypto from "node:crypto";
import { createRemoteJWKSet, jwtVerify, type JWTVerifyGetKey } from "jose";
import type { NextRequest, NextResponse } from "next/server";
import type { BffConfig } from "@/lib/bff/config";
import { timingSafeEqualStrings } from "@/lib/bff/crypto";

const MAX_RETURN_TO_LENGTH = 512;
const CLOCK_SKEW_SECONDS = 30;

export class BffOidcError extends Error {
  constructor(message: string) {
    super(`BFF OIDC error: ${message}`);
    this.name = "BffOidcError";
  }
}

export interface TokenExchangeResult {
  accessToken: string;
  refreshToken: string;
  idToken: string;
  expiresIn: number;
}

export interface VerifiedIdTokenClaims {
  sub: string;
  sid: string;
}

/**
 * Canonical returnTo validator blocking open redirects, backslash/encoded-slash
 * bypasses, control characters, path traversal, and /api/auth/* redirect loops.
 */
export function sanitizeReturnTo(
  candidate: string | null | undefined,
  appPublicOrigin: string,
): string {
  if (!candidate || typeof candidate !== "string") {
    return "/";
  }
  if (candidate.length > MAX_RETURN_TO_LENGTH) {
    return "/";
  }
  // Reject ASCII control chars (CR, LF, NUL, etc.)
  if (/[\x00-\x1f\x7f]/.test(candidate)) {
    return "/";
  }
  // Must start with a single forward slash, never // or scheme:
  if (!candidate.startsWith("/") || candidate.startsWith("//")) {
    return "/";
  }
  // Reject raw or percent-encoded backslashes, encoded slashes, double slashes, or dot-segment traversal
  const lower = candidate.toLowerCase();
  if (
    lower.includes("\\") ||
    lower.includes("%5c") ||
    lower.includes("%2f") ||
    lower.includes("//") ||
    lower.includes("..") ||
    lower.includes("%2e")
  ) {
    return "/";
  }

  let parsed: URL;
  try {
    parsed = new URL(candidate, appPublicOrigin);
  } catch {
    return "/";
  }

  if (parsed.origin !== appPublicOrigin) {
    return "/";
  }
  if (parsed.pathname === "/api/auth" || parsed.pathname.startsWith("/api/auth/")) {
    return "/";
  }

  return `${parsed.pathname}${parsed.search}${parsed.hash}`;
}

export function generateCodeVerifier(): string {
  // 64 bytes -> 86 base64url chars (RFC 7636 requires 43..128 chars)
  return crypto.randomBytes(64).toString("base64url");
}

export function computeCodeChallengeS256(codeVerifier: string): string {
  return crypto.createHash("sha256").update(codeVerifier, "ascii").digest("base64url");
}

export function getJwksUrl(config: BffConfig): string {
  return `${config.oidcInternalBaseUrl}/protocol/openid-connect/certs`;
}

export function getTokenUrl(config: BffConfig): string {
  return `${config.oidcInternalBaseUrl}/protocol/openid-connect/token`;
}

export function getRevocationUrl(config: BffConfig): string {
  return `${config.oidcInternalBaseUrl}/protocol/openid-connect/revoke`;
}

export function getCallbackUrl(config: BffConfig): string {
  return `${config.appPublicOrigin}/api/auth/callback`;
}

export function buildAuthorizationUrl(
  config: BffConfig,
  params: { state: string; nonce: string; codeChallenge: string; screenHint?: "register" },
): string {
  const endpoint =
    params.screenHint === "register"
      ? `${config.oidcIssuer}/protocol/openid-connect/registrations`
      : `${config.oidcIssuer}/protocol/openid-connect/auth`;

  const url = new URL(endpoint);
  url.searchParams.set("client_id", config.kcClientId);
  url.searchParams.set("response_type", "code");
  url.searchParams.set("scope", "openid profile email");
  url.searchParams.set("redirect_uri", getCallbackUrl(config));
  url.searchParams.set("state", params.state);
  url.searchParams.set("nonce", params.nonce);
  url.searchParams.set("code_challenge", params.codeChallenge);
  url.searchParams.set("code_challenge_method", "S256");
  return url.toString();
}

export function buildEndSessionUrl(config: BffConfig, idTokenHint?: string): string {
  const url = new URL(`${config.oidcIssuer}/protocol/openid-connect/logout`);
  url.searchParams.set("client_id", config.kcClientId);
  url.searchParams.set("post_logout_redirect_uri", `${config.appPublicOrigin}/`);
  if (idTokenHint) {
    url.searchParams.set("id_token_hint", idTokenHint);
  }
  return url.toString();
}

const jwksCache = new Map<string, JWTVerifyGetKey>();

export function getOidcJwks(config: BffConfig): JWTVerifyGetKey {
  const url = getJwksUrl(config);
  let jwks = jwksCache.get(url);
  if (!jwks) {
    jwks = createRemoteJWKSet(new URL(url));
    jwksCache.set(url, jwks);
  }
  return jwks;
}

export async function verifyIdToken(
  idToken: string,
  options: { config: BffConfig; expectedNonce: string; jwks?: JWTVerifyGetKey },
): Promise<VerifiedIdTokenClaims> {
  const jwks = options.jwks ?? getOidcJwks(options.config);
  try {
    const { payload } = await jwtVerify(idToken, jwks, {
      issuer: options.config.oidcIssuer,
      audience: options.config.kcClientId,
      algorithms: ["RS256"],
      clockTolerance: CLOCK_SKEW_SECONDS,
    });

    const tokenNonce = typeof payload.nonce === "string" ? payload.nonce : "";
    if (!tokenNonce || !timingSafeEqualStrings(tokenNonce, options.expectedNonce)) {
      throw new BffOidcError("ID token nonce mismatch");
    }

    const sub = typeof payload.sub === "string" ? payload.sub.trim() : "";
    if (!sub) {
      throw new BffOidcError("ID token missing sub claim");
    }

    const sid = typeof payload.sid === "string" ? payload.sid.trim() : "";
    return { sub, sid };
  } catch (err) {
    if (err instanceof BffOidcError) {
      throw err;
    }
    throw new BffOidcError("ID token verification failed");
  }
}

export async function exchangeAuthorizationCode(
  config: BffConfig,
  params: { code: string; codeVerifier: string },
  fetchImpl: typeof fetch = fetch,
): Promise<TokenExchangeResult> {
  const body = new URLSearchParams({
    grant_type: "authorization_code",
    client_id: config.kcClientId,
    client_secret: config.kcClientSecretBff,
    code: params.code,
    redirect_uri: getCallbackUrl(config),
    code_verifier: params.codeVerifier,
  });

  let response: Response;
  try {
    response = await fetchImpl(getTokenUrl(config), {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Accept: "application/json",
      },
      body: body.toString(),
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
  } catch {
    throw new BffOidcError("Failed to contact IdP token endpoint");
  }

  if (!response.ok) {
    throw new BffOidcError(`IdP token exchange rejected (${response.status})`);
  }

  const json = (await response.json()) as Record<string, unknown>;
  const accessToken = typeof json.access_token === "string" ? json.access_token : "";
  const refreshToken = typeof json.refresh_token === "string" ? json.refresh_token : "";
  const idToken = typeof json.id_token === "string" ? json.id_token : "";
  const expiresIn = typeof json.expires_in === "number" && json.expires_in > 0 ? json.expires_in : 300;

  if (!accessToken || !idToken) {
    throw new BffOidcError("IdP token response missing required tokens");
  }

  return { accessToken, refreshToken, idToken, expiresIn };
}

export async function revokeRefreshTokenBestEffort(
  config: BffConfig,
  refreshToken: string,
  fetchImpl: typeof fetch = fetch,
): Promise<void> {
  if (!refreshToken) return;

  const body = new URLSearchParams({
    client_id: config.kcClientId,
    client_secret: config.kcClientSecretBff,
    token: refreshToken,
    token_type_hint: "refresh_token",
  });

  try {
    await fetchImpl(getRevocationUrl(config), {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString(),
      cache: "no-store",
      signal: AbortSignal.timeout(3000),
    });
  } catch {
    // Best-effort revocation; local Redis session deletion still proceeds
  }
}

export function validateSameOrigin(request: NextRequest, appPublicOrigin: string): boolean {
  const origin = request.headers.get("origin");
  if (origin) {
    return origin === appPublicOrigin;
  }

  const referer = request.headers.get("referer");
  if (referer) {
    try {
      return new URL(referer).origin === appPublicOrigin;
    } catch {
      return false;
    }
  }

  return false;
}

export function applyNoStoreHeaders(response: NextResponse): NextResponse {
  response.headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
  response.headers.set("Pragma", "no-cache");
  return response;
}

export function setSessionCookie(response: NextResponse, sid: string, config: BffConfig): void {
  response.cookies.set(config.sessionCookieName, sid, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
    maxAge: config.sessionAbsoluteTtlSeconds,
  });
}

export function clearSessionCookie(response: NextResponse, config: BffConfig): void {
  response.cookies.set(config.sessionCookieName, "", {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
    maxAge: 0,
  });
}

export function setOidcTxnCookie(
  response: NextResponse,
  encryptedValue: string,
  config: BffConfig,
): void {
  response.cookies.set(config.oidcTxnCookieName, encryptedValue, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
    maxAge: config.oidcTxnTtlSeconds,
  });
}

export function clearOidcTxnCookie(response: NextResponse, config: BffConfig): void {
  response.cookies.set(config.oidcTxnCookieName, "", {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
    maxAge: 0,
  });
}

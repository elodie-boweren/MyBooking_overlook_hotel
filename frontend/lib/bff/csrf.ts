import "server-only";

import type { NextRequest } from "next/server";
import { verifyCsrfToken } from "@/lib/bff/crypto";
import { validateSameOrigin } from "@/lib/bff/oidc";

const MUTATING_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"]);

export type CsrfCheckResult =
  | { ok: true }
  | { ok: false; status: 403; code: "CSRF_ORIGIN_MISMATCH" | "CSRF_TOKEN_INVALID" };

export function isMutatingHttpMethod(method: string): boolean {
  return MUTATING_METHODS.has(method.toUpperCase());
}

/**
 * Enforces defense-in-depth CSRF protection on mutating BFF requests (T-04):
 *  1) Strict Origin (fallback Referer) match against APP_PUBLIC_ORIGIN
 *  2) Constant-time validation of X-CSRF-Token against HMAC_SHA256(session.csrfSecret, sid)
 */
export function verifyProxyCsrf(params: {
  request: NextRequest;
  appPublicOrigin: string;
  csrfSecret: string;
  sid: string;
}): CsrfCheckResult {
  if (!isMutatingHttpMethod(params.request.method)) {
    return { ok: true };
  }

  if (!validateSameOrigin(params.request, params.appPublicOrigin)) {
    return { ok: false, status: 403, code: "CSRF_ORIGIN_MISMATCH" };
  }

  const candidateToken = params.request.headers.get("x-csrf-token")?.trim() ?? "";
  if (!verifyCsrfToken(params.csrfSecret, params.sid, candidateToken)) {
    return { ok: false, status: 403, code: "CSRF_TOKEN_INVALID" };
  }

  return { ok: true };
}

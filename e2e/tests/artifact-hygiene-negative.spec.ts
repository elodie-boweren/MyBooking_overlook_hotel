import { test, expect } from "@playwright/test";

/**
 * CICD-012 §8 Negative Artifact Security Test (T-13):
 * Runs ONLY when RUN_ARTIFACT_HYGIENE_NEGATIVE=1.
 *
 * Intentionally sends synthetic bearer & cookie markers in an HTTP request and
 * triggers a controlled test failure so scripts/ci/inspect-e2e-artifacts.mjs can
 * verify that ZERO synthetic markers survive in any generated Playwright artifact
 * (JUnit XML, traces, HARs, screenshots, or videos).
 */
test.describe("T-13 Negative Artifact Hygiene Proof", () => {
  test.skip(
    process.env.RUN_ARTIFACT_HYGIENE_NEGATIVE !== "1",
    "Runs only via scripts/ci/run-artifact-hygiene-negative-test.mjs",
  );

  test("controlled failure with synthetic auth markers leaks zero markers into artifacts", async ({
    request,
  }) => {
    const baseUrl = process.env.E2E_BASE_URL || "http://localhost:3000";
    const bearerMarker = process.env.SYNTHETIC_BEARER_MARKER ?? "";
    const cookieMarker = process.env.SYNTHETIC_COOKIE_MARKER ?? "";
    if (!bearerMarker || !cookieMarker) {
      throw new Error("Missing synthetic marker environment variables");
    }

    await request.get(`${baseUrl}/api/auth/session`, {
      headers: {
        Authorization: `Bearer ${bearerMarker}`,
        Cookie: `bm_session=${cookieMarker}`,
      },
    });

    // Controlled failure with sanitized message (must NOT embed raw markers)
    expect(false, "Intentional negative-test failure to generate Playwright failure artifacts").toBe(true);
  });
});

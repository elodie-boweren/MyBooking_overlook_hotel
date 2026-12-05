import { defineConfig, devices } from "@playwright/test";

/**
 * MyBooking — Hardened Playwright E2E Security Configuration (IDP-T13 / CICD-012 / T-13)
 *
 * Artifact Security Policy (CICD-012):
 *   Because Playwright traces, HAR files, videos, and DOM screenshots can capture
 *   cookies, auth headers, or session metadata outside URL filters, all raw capture
 *   channels (trace, screenshot, video, recordHar) are EXPLICITLY DISABLED here.
 *   Only sanitized JUnit XML + console summary are emitted and inspected by
 *   scripts/ci/inspect-e2e-artifacts.mjs prior to CI upload (7-day retention).
 */
const outputDir = process.env.PW_OUTPUT_DIR || "test-results";

export default defineConfig({
  testDir: "./tests",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 45_000,
  expect: {
    timeout: 15_000,
  },
  outputDir,
  preserveOutput: "never",
  reporter: [
    ["list"],
    ["junit", { outputFile: `${outputDir}/junit-results.xml` }],
  ],
  use: {
    baseURL: process.env.E2E_BASE_URL || "http://localhost:3000",
    trace: "off",
    screenshot: "off",
    video: "off",
    headless: true,
    ignoreHTTPSErrors: false,
  },
  projects: [
    {
      name: "chromium",
      use: { ...devices["Desktop Chrome"] },
    },
  ],
});

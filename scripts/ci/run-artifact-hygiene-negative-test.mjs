#!/usr/bin/env node
/**
 * MyBooking — Negative Artifact Security Test Runner (CICD-012 §8 / T-13)
 *
 * 1. Runs artifact-hygiene-negative.spec.ts with synthetic bearer & cookie markers,
 *    asserting the test fails as designed (generating Playwright failure artifacts).
 * 2. Executes scripts/ci/inspect-e2e-artifacts.mjs against those generated artifacts
 *    and proves ZERO synthetic markers survive on disk.
 */
import { spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, "../..");
const e2eDir = path.join(rootDir, "e2e");
const negativeOutputDir = path.join(e2eDir, "test-results-negative");

const bearerMarker = "SYNTHETIC_MARKER_BEARER_9F3A7C1D";
const cookieMarker = "SYNTHETIC_MARKER_COOKIE_4E8B2A9F";

fs.rmSync(negativeOutputDir, { recursive: true, force: true });

console.log("[artifact-hygiene-negative] Running controlled failing Playwright test with synthetic auth markers...");
const pwRun = spawnSync(
  "npx",
  ["playwright", "test", "tests/artifact-hygiene-negative.spec.ts"],
  {
    cwd: e2eDir,
    env: {
      ...process.env,
      RUN_ARTIFACT_HYGIENE_NEGATIVE: "1",
      PW_OUTPUT_DIR: "test-results-negative",
      SYNTHETIC_BEARER_MARKER: bearerMarker,
      SYNTHETIC_COOKIE_MARKER: cookieMarker,
    },
    encoding: "utf8",
  },
);

if (pwRun.status === 0) {
  console.error("[artifact-hygiene-negative] FAIL: Expected controlled negative test to fail, but it passed!");
  process.exit(1);
}

console.log("[artifact-hygiene-negative] Controlled test failed as expected; inspecting generated artifacts...");
const inspectRun = spawnSync(
  "node",
  [
    path.join(rootDir, "scripts/ci/inspect-e2e-artifacts.mjs"),
    "--dir",
    negativeOutputDir,
    "--marker",
    bearerMarker,
    "--marker",
    cookieMarker,
  ],
  { stdio: "inherit" },
);

fs.rmSync(negativeOutputDir, { recursive: true, force: true });

if (inspectRun.status !== 0) {
  console.error("[artifact-hygiene-negative] FAIL: Synthetic marker survived in Playwright artifacts!");
  process.exit(1);
}

console.log("[artifact-hygiene-negative] PASS: Zero synthetic markers survived in failing Playwright artifacts.");

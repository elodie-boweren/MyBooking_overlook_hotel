#!/usr/bin/env node
/**
 * MyBooking — Pre-Upload E2E Artifact Hygiene & Secret Scanner (IDP-T13 / CICD-012 / T-13)
 *
 * Inspects every file generated in the Playwright artifact directory before CI upload:
 *   1. Fails closed if forbidden raw-capture files exist (.har, .zip trace, .webm video).
 *   2. Scans every file for JWTs, Bearer headers, session cookies, code_verifier,
 *      client_secret, KEK material, and any custom --marker strings.
 *
 * Usage:
 *   node scripts/ci/inspect-e2e-artifacts.mjs --dir e2e/test-results [--marker <str> ...]
 */
import fs from "node:fs";
import path from "node:path";

const args = process.argv.slice(2);
let targetDir = "";
const customMarkers = [];

for (let i = 0; i < args.length; i++) {
  if (args[i] === "--dir" && args[i + 1]) {
    targetDir = args[++i];
  } else if (args[i] === "--marker" && args[i + 1]) {
    customMarkers.push(args[++i]);
  }
}

if (!targetDir) {
  console.error("[inspect-e2e-artifacts] Usage: --dir <artifact-directory> [--marker <str>]");
  process.exit(2);
}

const resolvedDir = path.resolve(targetDir);
if (!fs.existsSync(resolvedDir)) {
  console.error(`[inspect-e2e-artifacts] FAIL: Artifact directory not found: ${resolvedDir}`);
  process.exit(1);
}

const FORBIDDEN_EXTENSIONS = new Set([".har", ".zip", ".webm"]);
const FORBIDDEN_FILENAMES = new Set(["error-context.md"]);
const SECRET_PATTERNS = [
  { name: "JWT token", regex: /eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/ },
  { name: "Authorization Bearer header", regex: /Authorization\s*:\s*Bearer\s+[A-Za-z0-9._~+/-]+/i },
  { name: "bm_session cookie value", regex: /(__Host-)?bm_session=[A-Za-z0-9._~+/-]{8,}/i },
  { name: "PKCE code_verifier", regex: /code_verifier[=:"'\s]+[A-Za-z0-9._~-]{20,}/i },
  { name: "Keycloak client_secret", regex: /dev_only_bff_client_secret_change_me/ },
  { name: "BFF KEK material", regex: /BFF_MASTER_KEK_JSON/ },
];

const findings = [];
let scannedFiles = 0;

function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walk(fullPath);
      continue;
    }

    scannedFiles += 1;
    const relPath = path.relative(resolvedDir, fullPath);
    const ext = path.extname(entry.name).toLowerCase();

    if (FORBIDDEN_EXTENSIONS.has(ext) || FORBIDDEN_FILENAMES.has(entry.name.toLowerCase())) {
      findings.push(`Forbidden raw capture file present (${entry.name}): ${relPath}`);
      continue;
    }

    const content = fs.readFileSync(fullPath, "utf8");
    for (const pattern of SECRET_PATTERNS) {
      if (pattern.regex.test(content)) {
        findings.push(`Sensitive pattern "${pattern.name}" detected in ${relPath}`);
      }
    }

    for (const marker of customMarkers) {
      if (content.includes(marker)) {
        findings.push(`Synthetic marker "${marker}" leaked into ${relPath}`);
      }
    }
  }
}

walk(resolvedDir);

if (scannedFiles === 0) {
  console.error(`[inspect-e2e-artifacts] FAIL: Zero artifact files found in ${resolvedDir}`);
  process.exit(1);
}

if (findings.length > 0) {
  console.error("[inspect-e2e-artifacts] FAIL: Artifact hygiene violations detected:");
  for (const f of findings) {
    console.error(`  - ${f}`);
  }
  process.exit(1);
}

console.log(
  `[inspect-e2e-artifacts] PASS: Scanned ${scannedFiles} artifact file(s) in ${resolvedDir}; ` +
    `0 secret patterns, 0 forbidden capture channels, and 0/${customMarkers.length} synthetic markers leaked.`,
);

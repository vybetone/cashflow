#!/usr/bin/env node
// One-time helper for an Android READ-ONLY telemetry token.
// Store the printed token only in Cash Flow AI's Android Keystore-backed vault.
const crypto = require("crypto");
const accountId = process.argv[2];
const server = process.argv[3];
const pepper = process.env.CF_BRIDGE_PEPPER;
if (!accountId || !server || !pepper || pepper.length < 32) {
  console.error("Usage: CF_BRIDGE_PEPPER=<secret> node provision-mobile-read-token.js <accountId> <server>");
  process.exit(1);
}
const token = crypto.randomBytes(32).toString("base64url");
const tokenId = crypto.createHash("sha256").update(token + pepper).digest("hex");
console.log(JSON.stringify({
  oneTimeReadOnlyBearerToken: token,
  firestoreDocumentId: tokenId,
  firestoreDocument: {
    environment: "DEMO",
    permissions: ["read"],
    revoked: false,
    accountId: String(accountId),
    server: String(server),
    createdAt: new Date().toISOString()
  },
  warning: "This token can read telemetry for this one demo account only. It cannot ingest telemetry or place trades. Copy once into Cash Flow AI; do not commit, message, or screenshot it."
}, null, 2));

#!/usr/bin/env node
// One-time local helper. Does not upload or persist the raw bearer token.
const crypto = require("crypto");
const accountId = process.argv[2];
const server = process.argv[3];
const pepper = process.env.CF_BRIDGE_PEPPER;
if (!accountId || !server || !pepper || pepper.length < 32) {
  console.error("Usage: CF_BRIDGE_PEPPER=<secret> node provision-demo-token.js <accountId> <server>");
  process.exit(1);
}
const token = crypto.randomBytes(32).toString("base64url");
const tokenId = crypto.createHash("sha256").update(token + pepper).digest("hex");
console.log(JSON.stringify({
  oneTimeBearerTokenForEA: token,
  firestoreDocumentId: tokenId,
  firestoreDocument: {
    environment: "DEMO",
    permissions: ["ingest"],
    revoked: false,
    accountId: String(accountId),
    server: String(server),
    lastAt: 0,
    createdAt: new Date().toISOString()
  },
  warning: "Copy the bearer token into MT5 EA inputs only. Do not save, commit, send, or screenshot it. This token is displayed once by this helper."
}, null, 2));

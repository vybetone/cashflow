const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const crypto = require("crypto");
const { listProviders } = require("./universal-bridge");

admin.initializeApp();
const db = admin.firestore();
const BRIDGE_PEPPER = defineSecret("CF_BRIDGE_PEPPER");

// Public capability discovery only. Never returns account data, credentials, or token metadata.
exports.universalBrokerCapabilities = onRequest({ region: "us-central1", timeoutSeconds: 5, memory: "128MiB" }, async (req, res) => {
  res.set("Cache-Control", "public, max-age=60");
  res.set("X-Content-Type-Options", "nosniff");
  if (req.method !== "GET") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
  return res.status(200).json({
    schema: 1,
    executionEnabled: false,
    providers: listProviders()
  });
});

function sha256(s) {
  return crypto.createHash("sha256").update(s).digest("hex");
}
function safeNum(x) {
  return typeof x === "number" && Number.isFinite(x);
}
function sanitizePositions(raw) {
  if (!Array.isArray(raw)) return [];
  return raw.slice(0, 100).map(p => {
    const position = p && typeof p === "object" && !Array.isArray(p) ? p : {};
    return {
      ticket: String(position.ticket || "").slice(0, 32),
      symbol: String(position.symbol || "").slice(0, 32),
      side: ["BUY", "SELL"].includes(position.side) ? position.side : "UNKNOWN",
      volume: safeNum(position.volume) ? position.volume : null,
      openPrice: safeNum(position.openPrice) ? position.openPrice : null,
      currentPrice: safeNum(position.currentPrice) ? position.currentPrice : null,
      sl: safeNum(position.sl) ? position.sl : null,
      tp: safeNum(position.tp) ? position.tp : null,
      profit: safeNum(position.profit) ? position.profit : null
    };
  });
}

exports.mt5Telemetry = onRequest({ region: "us-central1", secrets: [BRIDGE_PEPPER], timeoutSeconds: 10, memory: "256MiB" }, async (req, res) => {
  res.set("Cache-Control", "no-store");
  res.set("X-Content-Type-Options", "nosniff");
  const auth = String(req.get("authorization") || "");
  if (req.method === "GET") {
    if (!auth.startsWith("Bearer ")) return res.status(401).json({ error: "UNAUTHORIZED" });
    const readToken = auth.slice(7).trim();
    if (readToken.length < 32 || readToken.length > 256) return res.status(401).json({ error: "UNAUTHORIZED" });
    const readTokenId = sha256(readToken + BRIDGE_PEPPER.value());
    const readTokenRef = db.collection("mt5BridgeTokens").doc(readTokenId);
    const readTokenSnap = await readTokenRef.get();
    if (!readTokenSnap.exists || readTokenSnap.data().revoked === true || !Array.isArray(readTokenSnap.data().permissions) || !readTokenSnap.data().permissions.includes("read")) {
      return res.status(403).json({ error: "READ_ACCESS_DENIED" });
    }
    const tokenData = readTokenSnap.data();
    if (tokenData.environment !== "DEMO" || !tokenData.accountId || !tokenData.server) return res.status(403).json({ error: "DEMO_SCOPE_REQUIRED" });
    const docId = sha256(String(tokenData.accountId) + "|" + String(tokenData.server)).slice(0, 40);
    const telemetrySnap = await db.collection("mt5Telemetry").doc(docId).get();
    if (!telemetrySnap.exists) return res.status(404).json({ error: "NO_TELEMETRY_YET" });
    const data = telemetrySnap.data();
    const receivedAtMs = data.receivedAt && typeof data.receivedAt.toMillis === "function"
      ? data.receivedAt.toMillis()
      : null;
    const ageSeconds = receivedAtMs === null ? null : Math.max(0, Math.floor((Date.now() - receivedAtMs) / 1000));
    return res.status(200).json({
      ok: true,
      accountId: data.accountId,
      server: data.server,
      company: data.company,
      reportedMode: data.reportedMode,
      currency: data.currency,
      balance: data.balance,
      equity: data.equity,
      margin: data.margin,
      freeMargin: data.freeMargin,
      marginLevel: data.marginLevel,
      positions: data.positions,
      receivedAt: data.receivedAt,
      receivedAtEpochMs: receivedAtMs,
      ageSeconds,
      isStale: ageSeconds === null || ageSeconds > 90,
      demoVerification: data.demoVerification,
      executionEnabled: false
    });
  }
  if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
  if (!auth.startsWith("Bearer ")) return res.status(401).json({ error: "UNAUTHORIZED" });
  const token = auth.slice(7).trim();
  if (token.length < 32 || token.length > 256) return res.status(401).json({ error: "UNAUTHORIZED" });

  // Token document ID is SHA-256(token + server-side pepper). Raw token never stored.
  const tokenId = sha256(token + BRIDGE_PEPPER.value());
  const tokenRef = db.collection("mt5BridgeTokens").doc(tokenId);
  const tokenSnap = await tokenRef.get();
  if (!tokenSnap.exists || tokenSnap.data().revoked === true) return res.status(401).json({ error: "UNAUTHORIZED" });

  const b = req.body || {};
  const accountId = String(b.accountId || "").slice(0, 32);
  const server = String(b.server || "").slice(0, 100);
  if (b.schema !== 1 || !accountId || !server || !["DEMO", "REAL", "CONTEST"].includes(b.reportedMode))
    return res.status(400).json({ error: "INVALID_PAYLOAD" });

  // Fail closed: bridge tokens are demo-scoped and REAL-mode telemetry is rejected.
  const tokenData = tokenSnap.data();
  if (!Array.isArray(tokenData.permissions) || !tokenData.permissions.includes("ingest"))
    return res.status(403).json({ error: "INGEST_ACCESS_DENIED" });
  if (tokenData.environment !== "DEMO" || b.reportedMode !== "DEMO")
    return res.status(403).json({ error: "DEMO_ONLY" });
  if (!tokenData.accountId || tokenData.accountId !== accountId)
    return res.status(403).json({ error: "ACCOUNT_MISMATCH" });
  if (!tokenData.server || tokenData.server !== server)
    return res.status(403).json({ error: "SERVER_MISMATCH" });

  const now = Date.now();
  const parsedLastAt = Number(tokenData.lastAt || 0);
  const lastAt = Number.isFinite(parsedLastAt) ? parsedLastAt : 0;
  if (now - lastAt < 10000) return res.status(429).json({ error: "RATE_LIMIT" });

  const telemetry = {
    schema: 1,
    accountId,
    server,
    company: String(b.company || "").slice(0, 120),
    reportedMode: "DEMO",
    currency: String(b.currency || "").slice(0, 8),
    leverage: safeNum(b.leverage) ? b.leverage : null,
    balance: safeNum(b.balance) ? b.balance : null,
    equity: safeNum(b.equity) ? b.equity : null,
    margin: safeNum(b.margin) ? b.margin : null,
    freeMargin: safeNum(b.freeMargin) ? b.freeMargin : null,
    marginLevel: safeNum(b.marginLevel) ? b.marginLevel : null,
    positions: sanitizePositions(b.positions),
    serverTime: safeNum(b.serverTime) ? b.serverTime : null,
    receivedAt: admin.firestore.FieldValue.serverTimestamp(),
    source: "MT5_EA_TELEMETRY",
    demoVerification: "REPORTED_BY_TERMINAL_UNVERIFIED",
    executionEnabled: false
  };
  const docId = sha256(accountId + "|" + server).slice(0, 40);
  await db.runTransaction(async tx => {
    const current = await tx.get(tokenRef);
    if (!current.exists || current.data().revoked === true) throw new Error("TOKEN_REVOKED");
    const recent = Number(current.data().lastAt || 0);
    if (now - recent < 10000) throw new Error("RATE_LIMIT");
    tx.set(tokenRef, { lastAt: now }, { merge: true });
    tx.set(db.collection("mt5Telemetry").doc(docId), telemetry);
  });
  return res.status(200).json({ ok: true, demoOnly: true, verified: false, executionEnabled: false, receivedAt: now });
});

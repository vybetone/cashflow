const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const crypto = require("crypto");

admin.initializeApp();
const db = admin.firestore();
const BRIDGE_PEPPER = defineSecret("CF_BRIDGE_PEPPER");

function sha256(s) {
  return crypto.createHash("sha256").update(s).digest("hex");
}
function safeNum(x) {
  return typeof x === "number" && Number.isFinite(x);
}
function sanitizePositions(raw) {
  if (!Array.isArray(raw)) return [];
  return raw.slice(0, 100).map(p => ({
    ticket: String(p.ticket || "").slice(0, 32),
    symbol: String(p.symbol || "").slice(0, 32),
    side: ["BUY", "SELL"].includes(p.side) ? p.side : "UNKNOWN",
    volume: safeNum(p.volume) ? p.volume : null,
    openPrice: safeNum(p.openPrice) ? p.openPrice : null,
    currentPrice: safeNum(p.currentPrice) ? p.currentPrice : null,
    sl: safeNum(p.sl) ? p.sl : null,
    tp: safeNum(p.tp) ? p.tp : null,
    profit: safeNum(p.profit) ? p.profit : null
  }));
}

exports.mt5Telemetry = onRequest({ region: "us-central1", secrets: [BRIDGE_PEPPER], timeoutSeconds: 10, memory: "256MiB" }, async (req, res) => {
  res.set("Cache-Control", "no-store");
  res.set("X-Content-Type-Options", "nosniff");
  if (req.method !== "POST") return res.status(405).json({ error: "POST_ONLY" });
  const auth = String(req.get("authorization") || "");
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
  if (b.schema !== 1 || !accountId || !server || !["DEMO", "REAL", "CONTEST"].includes(b.reportedMode) === false)
    return res.status(400).json({ error: "INVALID_PAYLOAD" });

  // Fail closed: bridge tokens are demo-scoped and REAL-mode telemetry is rejected.
  const tokenData = tokenSnap.data();
  if (tokenData.environment !== "DEMO" || b.reportedMode !== "DEMO")
    return res.status(403).json({ error: "DEMO_ONLY" });
  if (tokenData.accountId && tokenData.accountId !== accountId)
    return res.status(403).json({ error: "ACCOUNT_MISMATCH" });
  if (tokenData.server && tokenData.server !== server)
    return res.status(403).json({ error: "SERVER_MISMATCH" });

  const now = Date.now();
  const lastAt = Number(tokenData.lastAt || 0);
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
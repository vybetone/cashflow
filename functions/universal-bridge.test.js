"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const bridge = require("./universal-bridge");

test("MT5 is the only implemented read-only demo adapter", () => {
  assert.equal(bridge.canReadTelemetry("mt5", "DEMO"), true);
  assert.equal(bridge.canReadTelemetry("mt5", "LIVE"), false);
  assert.equal(bridge.canReadTelemetry("mt4", "DEMO"), false);
  assert.equal(bridge.canReadTelemetry("deriv", "DEMO"), false);
  assert.equal(bridge.canReadTelemetry("ctrader", "DEMO"), false);
});

test("provider lookup is case-insensitive and rejects unknown providers", () => {
  assert.equal(bridge.getProvider("MT5").id, "mt5");
  assert.equal(bridge.getProvider("unknown"), null);
});

test("execution remains disabled for every registered provider", () => {
  for (const provider of bridge.listProviders()) {
    assert.equal(provider.executionEnabled, false);
  }
});

test("scope guard fails closed for unimplemented and live providers", () => {
  assert.throws(() => bridge.assertReadOnlyDemoScope("mt4", "DEMO"), { code: "PROVIDER_ADAPTER_UNAVAILABLE" });
  assert.throws(() => bridge.assertReadOnlyDemoScope("mt5", "LIVE"), { code: "PROVIDER_ADAPTER_UNAVAILABLE" });
  assert.throws(() => bridge.assertReadOnlyDemoScope("unknown", "DEMO"), { code: "UNSUPPORTED_PROVIDER" });
  assert.deepEqual(bridge.assertReadOnlyDemoScope("mt5", "DEMO"), {
    providerId: "mt5",
    environment: "DEMO",
    executionEnabled: false
  });
});


test("ingest authorization requires exact demo, permission, account and server scope", () => {
  const token = {
    environment: "DEMO",
    permissions: ["ingest"],
    accountId: "4169245",
    server: "Tradeview-Demo"
  };
  const payload = { accountId: "4169245", server: "Tradeview-Demo", reportedMode: "DEMO" };
  assert.equal(bridge.isDemoIngestAuthorized(token, payload), true);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, permissions: ["read"] }, payload), false);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, permissions: undefined }, payload), false);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, environment: "LIVE" }, payload), false);
  assert.equal(bridge.isDemoIngestAuthorized(token, { ...payload, reportedMode: "REAL" }), false);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, accountId: "" }, payload), false);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, accountId: "999" }, payload), false);
  assert.equal(bridge.isDemoIngestAuthorized({ ...token, server: "Other-Demo" }, payload), false);
});

test("position sanitizer tolerates null and malformed items without inventing numeric values", () => {
  const positions = bridge.sanitizePositions([
    null,
    "not-an-object",
    { ticket: 123, symbol: "EURUSD", side: "BUY", volume: 0.1, profit: 4.5 },
    { symbol: "GBPUSD", side: "SHORT", volume: "0.5", profit: "12" }
  ]);
  assert.equal(positions.length, 4);
  assert.equal(positions[0].side, "UNKNOWN");
  assert.equal(positions[2].ticket, "123");
  assert.equal(positions[2].volume, 0.1);
  assert.equal(positions[3].side, "UNKNOWN");
  assert.equal(positions[3].volume, null);
  assert.equal(positions[3].profit, null);
  assert.equal(bridge.sanitizePositions(new Array(150).fill({})).length, 100);
});

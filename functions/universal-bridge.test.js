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

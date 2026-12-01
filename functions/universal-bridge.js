/**
 * Cash Flow AI — Universal Cloud Broker Bridge registry.
 *
 * This module is deliberately a capability registry, not a fake connector.
 * A provider is callable only when its adapter is marked IMPLEMENTED.
 * The first real adapter remains the existing MT5 demo telemetry pipeline.
 * All adapters are read-only in this release.
 */

"use strict";

const PROVIDERS = Object.freeze({
  mt5: Object.freeze({
    id: "mt5",
    label: "MetaTrader 5",
    adapterStatus: "IMPLEMENTED_READ_ONLY",
    environments: Object.freeze(["DEMO"]),
    dataPath: "mt5Telemetry",
    executionEnabled: false,
    setup: "Windows MT5 terminal + CashFlowTelemetry.mq5 on a provisioned VPS/cloud desktop."
  }),
  mt4: Object.freeze({
    id: "mt4",
    label: "MetaTrader 4",
    adapterStatus: "PLANNED",
    environments: Object.freeze([]),
    dataPath: null,
    executionEnabled: false,
    setup: "A reviewed MT4 terminal adapter and demo-only telemetry pipeline are required."
  }),
  deriv: Object.freeze({
    id: "deriv",
    label: "Deriv",
    adapterStatus: "PLANNED",
    environments: Object.freeze([]),
    dataPath: null,
    executionEnabled: false,
    setup: "An official Deriv API adapter with scoped demo authentication is required."
  }),
  ctrader: Object.freeze({
    id: "ctrader",
    label: "cTrader",
    adapterStatus: "PLANNED",
    environments: Object.freeze([]),
    dataPath: null,
    executionEnabled: false,
    setup: "A cTrader Open API adapter with scoped demo authentication is required."
  })
});

function getProvider(providerId) {
  if (typeof providerId !== "string") return null;
  return PROVIDERS[providerId.trim().toLowerCase()] || null;
}

function listProviders() {
  return Object.values(PROVIDERS).map(provider => ({ ...provider }));
}

function canReadTelemetry(providerId, environment) {
  const provider = getProvider(providerId);
  return Boolean(
    provider &&
    provider.adapterStatus === "IMPLEMENTED_READ_ONLY" &&
    provider.environments.includes(String(environment || "").trim().toUpperCase())
  );
}

function assertReadOnlyDemoScope(providerId, environment) {
  if (!getProvider(providerId)) {
    const error = new Error("UNSUPPORTED_PROVIDER");
    error.code = "UNSUPPORTED_PROVIDER";
    throw error;
  }
  if (!canReadTelemetry(providerId, environment)) {
    const error = new Error("PROVIDER_ADAPTER_UNAVAILABLE");
    error.code = "PROVIDER_ADAPTER_UNAVAILABLE";
    throw error;
  }
  return Object.freeze({ providerId: "mt5", environment: "DEMO", executionEnabled: false });
}

module.exports = {
  PROVIDERS,
  getProvider,
  listProviders,
  canReadTelemetry,
  assertReadOnlyDemoScope
};

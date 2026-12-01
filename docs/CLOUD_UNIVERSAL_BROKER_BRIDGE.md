# Cloud-Based Universal Broker Bridge

## Purpose

Provide one broker-neutral cloud bridge contract for Cash Flow AI's Android client. Provider-specific adapters translate official terminal/API data into a normalized account and position model. The Android app is the control and display surface; it does not host desktop trading terminals.

## Current verified repository state

- **MT5:** an existing Windows MT5 Expert Advisor sends DEMO-only account/position telemetry to the Firebase HTTPS function `mt5Telemetry`. A separate mobile read token retrieves telemetry. Android encrypts the endpoint and read token with Android Keystore AES-GCM.
- **MT5 execution:** disabled. The EA contains no order placement, modification, or close calls. The mobile endpoint returns `executionEnabled: false`.
- **MT4, Deriv, cTrader:** registered as planned providers only. No authentication, live data, or execution is implemented for them.
- **Cloud terminal:** the MT5 EA requires a running desktop MT5 terminal. A Windows VPS/cloud desktop must be separately provisioned and configured. This repository does not create a VPS, deploy Firebase, or sign in to a broker.

## Provider registry

The server-side registry in `functions/universal-bridge.js` is the single source of truth for adapter readiness. A provider is callable only when its status is `IMPLEMENTED_READ_ONLY` and the requested environment is DEMO.

| Provider | Status | Environment | Execution |
|---|---|---|---|
| MT5 | Implemented read-only telemetry | DEMO only | Disabled |
| MT4 | Planned | None | Disabled |
| Deriv | Planned | None | Disabled |
| cTrader | Planned | None | Disabled |

The registry intentionally fails closed for unimplemented adapters. UI labels must not imply that a planned provider is connected.

## Normalized contract target

Every future adapter must map provider data into:

- Account: provider ID, account ID, server/venue, environment, currency, balance, equity, margin, free margin, source timestamp, received timestamp, verification status.
- Position: provider position ID, symbol, side, quantity, entry/current price, stop loss, take profit, unrealized P&L.
- Connection: connected/disconnected state, last successful heartbeat, stale-data indicator, adapter version.

All values must retain source provenance. Missing or invalid numeric values remain null; never substitute zero or simulated values.

## Security and safety requirements

1. Use official broker APIs or a terminal runtime controlled by the account owner.
2. Keep raw credentials out of the Android app, logs, analytics, AI prompts, Git, and screenshots.
3. Use separate, revocable, least-privilege ingest and mobile-read tokens; store only peppered token hashes server-side.
4. Scope every token to one provider, account, server, and environment.
5. Reject LIVE and CONTEST telemetry until separately reviewed; current MT5 pipeline is DEMO-only.
6. Keep telemetry read-only. No order, modify, close, or copy-trading route is exposed.
7. Show stale/unverified status and never claim broker verification based only on terminal-reported mode.
8. Add provider-specific contract tests, rate limits, replay protection, audit trails, and disconnect/revocation tests before enabling any new adapter.

## Phone-only workflow

The user can operate Cash Flow AI from Android, but MT5 desktop execution must run elsewhere:

1. Provision a Windows VPS/cloud desktop with the user-selected provider.
2. Install the provider's official terminal and sign in there using the provider's own secure login UI.
3. For MT5 DEMO, install and configure `mt5-bridge/CashFlowTelemetry.mq5` with the deployed function URL and the terminal ingest token.
4. Configure the separate mobile READ token in Cash Flow AI.
5. Confirm that telemetry matches the terminal manually and is labelled unverified.
6. Revoke tokens to disconnect.

Do not ask the user to paste broker passwords or API secrets into chat.

## Build stages

- [x] Establish a provider-neutral server registry and fail-closed readiness checks.
- [x] Add automated Node tests proving only MT5 DEMO telemetry is enabled and execution stays disabled.
- [x] Preserve the existing MT5 read-only telemetry and Android Keystore vault.
- [ ] Add an authenticated normalized universal telemetry endpoint and provider-scoped token provisioning.
- [ ] Add MT4 adapter and demo-only tests.
- [ ] Add official Deriv API demo adapter and tests.
- [ ] Add cTrader Open API demo adapter and tests.
- [ ] Add Android provider selection/status UI backed by server capabilities.
- [ ] Provision and validate an actual Windows VPS and Firebase deployment.
- [ ] Only consider execution after a separate security review and explicit approval.

This phase is infrastructure groundwork; it does not claim that the cloud VPS or new broker adapters are already deployed or connected.

# Cash Flow AI MT5 Demo Bridge — staged, read-only integration

## Current state in app
The existing `BrokerConnectionManager` uses a paper simulator and planned connector registry. Its UI must not label simulated telemetry as broker-connected. This package adds a standalone Windows MT5 EA and Firebase Functions telemetry endpoint. It does not change Android UI or the Signal Engine.

## Architecture
MT5 demo terminal → read-only EA → HTTPS Firebase Cloud Function → Firestore telemetry → future authenticated app read adapter.

- EA posts demo account summary and positions only.
- HTTPS + unique bearer token; server stores only peppered SHA-256 token hash.
- Token is scoped to demo account/server and revocable.
- Backend rejects tokens not marked DEMO, reported REAL/CONTEST accounts, mismatched account/server, and rapid requests.
- Account mode is terminal-reported, so this stage is **not independent broker verification**.
- No trade instructions or order execution endpoints exist. Auto-trade stays OFF.

## Telemetry schema
Schema v1: accountId, server, company, reportedMode, currency, leverage, balance, equity, margin, freeMargin, marginLevel, positions(ticket/symbol/side/volume/open/current/SL/TP/profit), serverTime. Backend stamps receivedAt and labels demoVerification as unverified.

## Setup guide
See `functions/README.md` for Firebase provisioning and `mt5-bridge/CashFlowTelemetry.mq5` for EA install instructions.

## Safety checklist before expanding scope
- Test using a disposable MT5 demo account.
- Validate terminal-reported values against the MT5 terminal, including positions.
- Revoke/delete token to test disconnect.
- Confirm account mismatch/server mismatch rejection and rate limiting.
- Never use live account credentials or enable trading permissions for this EA.
- No execution capability in this release; do not infer that account data is verified just because telemetry arrives.


## Android client
A read-only HTTPS GET route now returns the scoped demo telemetry for a separate mobile token with `permissions: ["read"]`. The mobile client encrypts its endpoint/token locally with Android Keystore AES-GCM and displays account telemetry separately from the broker execution connector state. The read route always returns `executionEnabled: false`.

## Android-only operation boundary
The phone is the only required user interface, but the MT5 data source still requires a running desktop MT5 terminal. For a no-PC user workflow, that terminal plus the read-only EA must run on a Windows VPS/cloud desktop. The Android app cannot host the MQL5 terminal runtime. VPS provisioning, Firebase deployment, and broker sign-in are external setup steps and are not completed by this source change.

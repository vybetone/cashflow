# Cash Flow AI — Firebase MT5 Demo Telemetry

This function is **telemetry-only**. It never sends or executes orders. EA-reported DEMO mode is not independent proof; the backend labels it unverified. Execution stays disabled.

## Provisioning
1. Create/enable Firebase project Firestore and Functions.
2. Install Firebase CLI; run `firebase init functions` in repo root and select JavaScript/Node 20. Preserve the existing project configuration; do not overwrite unrelated files.
3. Set pepper: `firebase functions:secrets:set CF_BRIDGE_PEPPER` with a random secret of at least 32 bytes.
4. In the `functions` folder, run `CF_BRIDGE_PEPPER=<same-secret> node provision-demo-token.js 4169245 Tradeview-Demo`. The helper prints a one-time token and Firestore document payload. Manually create the `mt5BridgeTokens` document using the exact `firestoreDocumentId` and displayed fields. It does not upload or save the raw token. Keep the bearer token private; never commit or screenshot it. Replace the account/server arguments with the exact values shown in MT5.
5. Deploy: `firebase deploy --only functions:mt5Telemetry`.
6. Firebase Functions URL is the EA's CF_ENDPOINT. In MT5, Tools → Options → Expert Advisors → Allow WebRequest for listed URL; add the HTTPS function host only.

## EA install
Copy `mt5-bridge/CashFlowTelemetry.mq5` to MT5 `MQL5/Experts`, open in MetaEditor, compile, attach to one demo chart, enter endpoint/token, and leave trading disabled. No MT5 trading permissions are required by this EA.

## Verification
- Confirm account type is Demo in MT5.
- Verify Firebase receives `demoVerification=REPORTED_BY_TERMINAL_UNVERIFIED`.
- Confirm telemetry refreshes no faster than 10 seconds; EA default is 30 seconds.
- Check balance/equity/margin/positions against MT5 manually.
- Remove or revoke token to disconnect; delete Firestore telemetry as desired.
- The EA has no order-placement, modify, or close calls. A separate reviewed execution bridge must be built and tested before any trade-routing capability.


## Android-only user interface (read-only)
Cash Flow AI now includes an Android Keystore-backed client for reading demo telemetry from the HTTPS function. It uses a separate **read-only** token; the EA ingest token is not accepted by the mobile GET route.

1. Deploy the function after configuring the `CF_BRIDGE_PEPPER` secret as above.
2. Generate a mobile read token locally: `CF_BRIDGE_PEPPER=<same-secret> node provision-mobile-read-token.js 4169245 Tradeview-Demo`.
3. Create a Firestore `mt5BridgeTokens/<firestoreDocumentId>` document using the exact printed document fields. Keep the printed bearer token private.
4. In Cash Flow AI → Broker → Brokers & Connect → Android → MT5 Cloud Bridge, enter the deployed HTTPS function URL and the mobile read-only token. The app encrypts the token and endpoint with an Android Keystore AES-GCM key.
5. The Android panel reads balance, equity, free margin, and positions. Missing numeric values display as unavailable (never as a fabricated zero). Telemetry older than 90 seconds is marked stale, and timestamps/age are displayed. It is telemetry-only and cannot place, modify, or close orders.

## Critical Android-only limitation
The Android app is only the control/display interface. MetaTrader 5 for Android does not expose the desktop terminal's MQL5 Expert Advisor runtime or a general account-telemetry API for third-party apps. The existing `CashFlowTelemetry.mq5` sender therefore still needs a running MT5 desktop terminal. To avoid operating a PC yourself, that terminal and EA must run on a separately provisioned Windows VPS/cloud desktop. This repository change does **not** provision or pay for a VPS, deploy Firebase resources, or log into a broker account. Do not enter MT5 passwords into Cash Flow AI or share them in chat.


## Universal bridge capability discovery

A public, non-sensitive capability endpoint is exported as `universalBrokerCapabilities`. It returns provider names, adapter readiness, supported environments, and execution flags only. It does not return account data or credentials. Current readiness is MT5 DEMO read-only telemetry; MT4, Deriv, and cTrader are planned and cannot be connected yet.

After deployment, the endpoint is:

`https://us-central1-cash-flow-5d539.cloudfunctions.net/universalBrokerCapabilities`

## Deploy from GitHub Actions (phone-friendly)

A manual workflow is available at **Actions → Deploy CashFlow Cloud Broker Bridge → Run workflow**. Before running it, a repository administrator must add two GitHub Actions secrets:
- `FIREBASE_SERVICE_ACCOUNT_CASHFLOW`: service-account JSON for project `cash-flow-5d539`, with permissions to deploy Cloud Functions and manage Secret Manager versions.
- `CF_BRIDGE_PEPPER`: a randomly generated secret of at least 32 characters. Keep the same value stable; changing it invalidates every previously provisioned bridge token.

The workflow writes the pepper to Firebase Secret Manager without printing it, runs the bridge tests, then deploys `mt5Telemetry` and `universalBrokerCapabilities`. The Firebase project must already have Firestore and Cloud Functions enabled and billing configured as required by Firebase.

This workflow does not create a Windows VPS, sign into MT5, provision broker tokens, or enable order execution. The Windows MT5 terminal + EA and separately scoped ingest/read tokens are still required for actual telemetry.


## Security hardening and freshness
- Ingest tokens must explicitly contain the `ingest` permission, be scoped to exactly one DEMO account and server, and match the terminal-reported DEMO mode. Missing scopes are rejected.
- Read tokens must explicitly contain the `read` permission and are independently scoped to the same account/server.
- Malformed position entries are normalized safely; non-numeric financial values remain null.
- The API reports telemetry age and marks it stale after 90 seconds. The Android card warns on stale or timestamp-less data.
- The Android card displays missing balance/equity/margin as unavailable rather than showing a misleading 0.00.

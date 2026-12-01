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
5. The Android panel reads balance, equity, free margin, and positions. It is telemetry-only and cannot place, modify, or close orders.

## Critical Android-only limitation
The Android app is only the control/display interface. MetaTrader 5 for Android does not expose the desktop terminal's MQL5 Expert Advisor runtime or a general account-telemetry API for third-party apps. The existing `CashFlowTelemetry.mq5` sender therefore still needs a running MT5 desktop terminal. To avoid operating a PC yourself, that terminal and EA must run on a separately provisioned Windows VPS/cloud desktop. This repository change does **not** provision or pay for a VPS, deploy Firebase resources, or log into a broker account. Do not enter MT5 passwords into Cash Flow AI or share them in chat.


## Universal bridge capability discovery

A public, non-sensitive capability endpoint is exported as `universalBrokerCapabilities`. It returns provider names, adapter readiness, supported environments, and execution flags only. It does not return account data or credentials. Current readiness is MT5 DEMO read-only telemetry; MT4, Deriv, and cTrader are planned and cannot be connected yet.

After deployment, the endpoint is:

`https://us-central1-cash-flow-5d539.cloudfunctions.net/universalBrokerCapabilities`

## Deploy from GitHub Actions (phone-friendly)

A manual workflow is available at **Actions → Deploy CashFlow Cloud Broker Bridge → Run workflow**. Before running it, a repository administrator must add the GitHub Actions secret `FIREBASE_SERVICE_ACCOUNT_CASHFLOW` containing a Firebase service-account JSON key for project `cash-flow-5d539`, with permission to deploy Cloud Functions. The Firebase project must already have Firestore and Cloud Functions enabled, and the Firebase secret `CF_BRIDGE_PEPPER` (at least 32 random bytes) must already exist. The workflow tests the provider registry, then deploys `mt5Telemetry` and `universalBrokerCapabilities`.

This workflow does not create a Windows VPS, sign into MT5, provision broker tokens, or enable order execution. The Windows MT5 terminal + EA and separately scoped ingest/read tokens are still required for actual telemetry.

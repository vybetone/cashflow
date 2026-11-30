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

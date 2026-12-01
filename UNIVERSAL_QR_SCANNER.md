# Universal QR Scanner

## Location
Broker → Brokers & Connect → Scan QR.

## Current behavior
- Uses the device camera with CameraX and ML Kit QR-only detection.
- Recognises common provider names heuristically (Deriv, Exness, MetaTrader, cTrader, OANDA, Binance, Coinbase, Interactive Brokers, TradingView) and labels unknown payloads as custom.
- Shows the payload category and a safety message.
- Offers the existing manual broker-account form after scanning.

## Security and capability boundary
This first implementation is a **scanner and provider recogniser**, not a universal account-authentication protocol. It does not persist, display, or transmit the raw QR payload; does not extract passwords, API tokens, session cookies, or one-time codes; does not authenticate; and does not create a broker connection or execute trades. Provider recognition is heuristic and must not be treated as proof of authenticity. WalletConnect and authenticator QR payloads are identified as distinct categories and are not connected.

A real provider connection requires a separately implemented, provider-approved API or SDK, secure credential handling, explicit user consent, and server-side verification where appropriate. Unknown QR codes must never be opened automatically or trusted as credentials.

## Build
The source change adds the ML Kit barcode-scanning dependency. Android camera permission was already present in the application manifest. Build/test verification is still required in CI before merging.


## Provider-aware demo onboarding
- Provider recognition now distinguishes MT4 from MT5 when the QR text explicitly identifies the version, and recognises Deriv and cTrader links.
- Generic MetaTrader/MetaQuotes payloads remain version-ambiguous and are not guessed.
- A recognised provider preselects the matching broker type in the manual account setup form. This is a convenience only, not proof that the QR or server is authentic.
- The setup remains demo-first. The scanner does not connect, authenticate, extract tokens/passwords, or send QR payloads to a server.
- Deriv, MT4, MT5, and cTrader execution adapters remain unavailable until their official authentication/terminal bridge implementations and integration tests are completed. The app must not simulate a successful external connection or route external orders into the local paper engine.
- Authenticator and WalletConnect QR types are explicitly excluded from broker onboarding.


## Security hardening update (2026-12-01)
- The scanner remains a local QR classifier only. QR contents are not treated as authentication, and raw QR payloads are not sent to a server.
- Broker profile onboarding no longer invents `DEMO-001`, `TOKEN_SANDBOX`, or `default-server` values for external providers. External profiles require a supplied account/login ID and endpoint.
- External account profiles are stored with zero balance/equity/free margin until a verified provider adapter returns an authenticated account snapshot. User-entered balances are not represented as broker-reported values.
- The credential field has been removed from onboarding. The app warns users not to paste passwords, API tokens, session cookies, or one-time codes until encrypted credential storage and a provider adapter are implemented.
- Live mode is explicitly labelled as not enabled. Existing connector registry and connection manager continue to reject unsupported provider adapters; external accounts cannot fall through to the local paper engine.
- Paper trading remains local simulation only.

## Remaining integration gates (must not be represented as complete)
1. Implement and independently test an Android Keystore-backed encrypted credential vault, including migration and secure deletion of any legacy plaintext Room values.
2. Implement provider-specific official OAuth/API flows (Deriv, cTrader, OANDA, exchange APIs) and an independently secured MT4/MT5 terminal bridge. Never treat a generic QR payload as a credential.
3. Add provider-side authentication, account snapshot/positions/quotes retrieval, token refresh/revocation, and disconnect tests.
4. Add backend/bridge deployment and secrets management where a provider requires server-side credentials or terminal connectivity.
5. Run full unit/UI/regression tests, inspect the APK, and verify demo/live isolation on physical devices.

No external broker is authenticated or connected by this change. Existing stored legacy credentials, if any, require a dedicated migration/cleanup before claiming encrypted-at-rest protection.

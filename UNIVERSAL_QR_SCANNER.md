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

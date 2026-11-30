# Cash Flow AI — Universal Connector Architecture

Cash Flow AI is broker-neutral. AI, analysis, risk, portfolio, and journal modules use normalized domain models. Venue adapters translate normalized requests to venue APIs/protocols and normalize responses.

## Shared domain
- Markets: Forex, CFDs, stocks, options, futures, crypto, commodities.
- Order sides: BUY / SELL. Order types: market, limit, stop, stop-limit.
- Normalized order, account, and position models.
- TradingConnectorAdapter contract: connect, submit order, positions, disconnect.
- UniversalTradingConnectorRegistry stores connector capabilities and implementation state.

## Connector inventory
| Connector | Status |
|---|---|
| CashFlow Paper Engine | Available (simulation only) |
| Deriv API | Planned |
| MT4 bridge | Planned |
| MT5 bridge | Planned |
| cTrader Open API | Planned |
| OANDA v20 | Planned |
| Interactive Brokers | Planned |
| Binance | Planned |
| Coinbase | Planned |
| Generic REST API | Planned |
| TradingView Alerts | Signal-only |

Planned means no real account authentication or order execution is implemented. Placeholder entries must never be presented as connected brokers.

## Safety gate
Until a connector is implemented, the connection manager rejects it explicitly. The existing order simulator accepts only native CashFlow Paper Engine accounts (or no account, which is the native sandbox). Selecting another broker must never route into the paper simulator and appear to be that broker's execution.

## Production connector requirements
1. Official API/bridge and documented authentication with scoped permissions.
2. Credentials encrypted at rest, never logged or included in AI prompts.
3. Idempotent orders, venue IDs, actual fills/partial-fill/rejection states.
4. Account and position reconciliation plus instrument/symbol mapping.
5. Demo end-to-end tests, rate-limit handling, reconnect recovery.
6. Explicit live authorization, risk controls, and a verified emergency stop.

CI debug builds may use a clearly marked placeholder Firebase configuration when repository secrets are unavailable; that artifact cannot use Firebase-backed services until a real Firebase config is supplied.

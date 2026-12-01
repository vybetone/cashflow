# Cash Flow AI — Universal Connector Architecture

Cash Flow AI is broker-neutral. AI, analysis, risk, portfolio, and journal modules use normalized domain models. Venue adapters translate normalized requests to venue APIs/protocols and normalize responses.

## Shared domain
- Markets: Forex, CFDs, stocks, options, futures, crypto, commodities.
- Order sides: BUY / SELL. Order types: market, limit, stop, stop-limit.
- Normalized order, account, and position models.
- TradingConnectorAdapter contract: connect, submit order, positions, disconnect.
- UniversalTradingConnectorRegistry stores connector capabilities and implementation state.
- Server-side cloud readiness is separately tracked in `functions/universal-bridge.js`; a mobile UI selection is not proof of a working server adapter.

## Connector inventory
| Connector | Account telemetry status | Execution status |
|---|---|---|
| CashFlow Paper Engine | Available (simulation only) | Paper simulation only |
| MT5 cloud bridge | Implemented read-only DEMO telemetry | Disabled |
| MT4 bridge | Planned | Disabled |
| Deriv API | Planned | Disabled |
| cTrader Open API | Planned | Disabled |
| OANDA v20 | Planned | Disabled |
| Interactive Brokers | Planned | Disabled |
| Binance | Planned | Disabled |
| Coinbase | Planned | Disabled |
| Generic REST API | Planned | Disabled |
| TradingView Alerts | Signal-only | No execution |

Planned means no real account authentication, live data, or order execution is implemented. The MT5 cloud bridge currently reports terminal-sourced DEMO telemetry only; its demo mode is not independently verified. MT4, Deriv, and cTrader remain planned, not connected.

## Safety gate
Until a connector is implemented and reviewed, the connection manager rejects it explicitly. The existing order simulator accepts only native CashFlow Paper Engine accounts (or no account, which is the native sandbox). Selecting another broker must never route into the paper simulator and appear to be that broker's execution.

The cloud bridge registry fails closed: only MT5 DEMO read-only telemetry is currently enabled. LIVE and CONTEST are rejected. All provider execution flags remain false.

## Production connector requirements
1. Official API/bridge and documented authentication with scoped permissions.
2. Credentials encrypted at rest, never logged or included in AI prompts.
3. Idempotent orders, venue IDs, actual fills/partial-fill/rejection states.
4. Account and position reconciliation plus instrument/symbol mapping.
5. Demo end-to-end tests, rate-limit handling, reconnect recovery.
6. Explicit live authorization, risk controls, and a verified emergency stop.

CI debug builds may use a clearly marked placeholder Firebase configuration when repository secrets are unavailable; that artifact cannot use Firebase-backed services until a real Firebase config is supplied.

See [Cloud-Based Universal Broker Bridge](CLOUD_UNIVERSAL_BROKER_BRIDGE.md) for the phone-only cloud architecture and staged rollout.

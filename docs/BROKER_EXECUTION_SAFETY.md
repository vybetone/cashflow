# Broker execution safety status

## Current implementation

CashFlow AI's in-app broker execution manager is a **paper simulator**. Its connection flow does not authenticate against MT5, Exness, Deriv, OANDA, or another external broker. Simulated order fills, prices, P&L, ping, and positions must not be interpreted as broker-confirmed activity.

## Safety changes

- The engine starts with no fabricated open positions.
- Trade execution is serialized with a coroutine mutex to prevent concurrent duplicate taps from racing.
- Symbols and sides are normalized before matching.
- A same-account, same-symbol, same-side open position blocks another order.
- A five-second cooldown is applied after an accepted order and refreshed after closing a position (including close-all).
- The manual order dialog clearly labels orders as simulated and not transmitted to a live broker.

## Before any real-broker integration

A separate authenticated bridge is required. It must use broker-supported APIs or a locally installed MT5 terminal bridge, handle credential storage securely, report broker order IDs and actual fills, reconcile positions, and be tested end-to-end in a broker demo account. Keep live trading disabled until these checks pass.

package com.example.data

enum class TradingMarketType { FOREX, CFD, STOCKS, OPTIONS, FUTURES, CRYPTO, COMMODITIES }
enum class TradingEnvironment { DEMO, LIVE }
enum class ConnectorImplementationStatus { AVAILABLE, PLANNED, SIGNAL_ONLY }
enum class TradingOrderSide { BUY, SELL }
enum class TradingOrderType { MARKET, LIMIT, STOP, STOP_LIMIT }

data class ConnectorCapabilities(
    val markets: Set<TradingMarketType>,
    val supportsDemo: Boolean,
    val supportsLive: Boolean,
    val supportsMarketOrders: Boolean = true,
    val supportsLimitOrders: Boolean = false,
    val supportsStopOrders: Boolean = false,
    val supportsPositions: Boolean = true,
    val supportsStreamingQuotes: Boolean = false,
    val supportsWebhookSignals: Boolean = false
)

data class ConnectorDescriptor(
    val id: String, val displayName: String, val brokerTypeKey: String, val category: String,
    val implementationStatus: ConnectorImplementationStatus, val capabilities: ConnectorCapabilities,
    val connectionHint: String
)

data class NormalizedOrderRequest(
    val clientOrderId: String, val accountId: String, val symbol: String,
    val marketType: TradingMarketType, val side: TradingOrderSide, val orderType: TradingOrderType,
    val quantity: Double, val limitPrice: Double? = null, val stopPrice: Double? = null,
    val stopLoss: Double? = null, val takeProfit: Double? = null, val reduceOnly: Boolean = false
) {
    fun validate(): String? {
        if (clientOrderId.isBlank()) return "Client order ID is required."
        if (accountId.isBlank()) return "Account ID is required."
        if (symbol.isBlank()) return "Symbol is required."
        if (!quantity.isFinite() || quantity <= 0.0) return "Quantity must be positive and finite."
        if (limitPrice != null && (!limitPrice.isFinite() || limitPrice <= 0.0)) return "Limit price must be positive and finite."
        if (stopPrice != null && (!stopPrice.isFinite() || stopPrice <= 0.0)) return "Stop price must be positive and finite."
        if (stopLoss != null && (!stopLoss.isFinite() || stopLoss <= 0.0)) return "Stop-loss must be positive and finite."
        if (takeProfit != null && (!takeProfit.isFinite() || takeProfit <= 0.0)) return "Take-profit must be positive and finite."
        return null
    }
}

data class NormalizedAccountSnapshot(
    val connectorId: String, val accountId: String, val environment: TradingEnvironment,
    val currency: String, val balance: Double, val equity: Double, val availableFunds: Double
)

data class NormalizedPosition(
    val connectorId: String, val accountId: String, val brokerPositionId: String, val symbol: String,
    val marketType: TradingMarketType, val side: TradingOrderSide, val quantity: Double,
    val averageEntryPrice: Double, val currentPrice: Double, val unrealizedPnl: Double
)

sealed interface ConnectorOrderResult {
    data class Accepted(val connectorId: String, val brokerOrderId: String, val filledQuantity: Double,
        val averageFillPrice: Double?, val isSimulated: Boolean) : ConnectorOrderResult
    data class Rejected(val reason: String) : ConnectorOrderResult
    data class Unavailable(val reason: String) : ConnectorOrderResult
}

interface TradingConnectorAdapter {
    val descriptor: ConnectorDescriptor
    suspend fun connect(accountId: String, environment: TradingEnvironment): Result<NormalizedAccountSnapshot>
    suspend fun submitOrder(request: NormalizedOrderRequest): ConnectorOrderResult
    suspend fun getPositions(accountId: String): Result<List<NormalizedPosition>>
    suspend fun disconnect()
}

object UniversalTradingConnectorRegistry {
    private val forexMarkets = setOf(TradingMarketType.FOREX, TradingMarketType.CFD, TradingMarketType.COMMODITIES)
    private val cryptoMarkets = setOf(TradingMarketType.CRYPTO)
    private val broadMarkets = setOf(TradingMarketType.FOREX, TradingMarketType.CFD, TradingMarketType.STOCKS, TradingMarketType.CRYPTO, TradingMarketType.COMMODITIES)
    val descriptors: List<ConnectorDescriptor> = listOf(
        ConnectorDescriptor("cashflow-paper", "CashFlow Paper Engine", "PAPER_TRADING", "Native simulation", ConnectorImplementationStatus.AVAILABLE, ConnectorCapabilities(broadMarkets + TradingMarketType.FUTURES + TradingMarketType.OPTIONS, true, false, true, true, true), "Sandbox only; no real orders are transmitted."),
        ConnectorDescriptor("deriv-api", "Deriv API", "DERIV", "Forex / CFDs / synthetic indices", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(forexMarkets + TradingMarketType.FUTURES, true, true), "Official API adapter planned."),
        ConnectorDescriptor("mt4-bridge", "MetaTrader 4", "METATRADER_4", "Terminal bridge", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(forexMarkets, true, true), "Terminal bridge/EA adapter planned."),
        ConnectorDescriptor("mt5-bridge", "MetaTrader 5", "METATRADER_5", "Terminal bridge", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(forexMarkets + TradingMarketType.CRYPTO, true, true), "Terminal bridge/EA adapter planned."),
        ConnectorDescriptor("ctrader-api", "cTrader", "CTRADER", "Broker API", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(forexMarkets, true, true, true, true, true), "cTrader Open API adapter planned."),
        ConnectorDescriptor("oanda-v20", "OANDA v20", "OANDA", "REST API", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(forexMarkets, true, true, true, true, true), "OANDA API adapter planned."),
        ConnectorDescriptor("interactive-brokers", "Interactive Brokers", "INTERACTIVE_BROKERS", "Broker API", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(broadMarkets + TradingMarketType.OPTIONS + TradingMarketType.FUTURES, true, true, true, true, true), "IBKR Gateway/TWS API adapter planned."),
        ConnectorDescriptor("binance", "Binance", "BINANCE", "Crypto exchange", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(cryptoMarkets, true, true, true, true, true), "Exchange API adapter planned."),
        ConnectorDescriptor("coinbase", "Coinbase", "COINBASE", "Crypto exchange", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(cryptoMarkets, true, true, true, true, true), "Exchange API adapter planned."),
        ConnectorDescriptor("generic-rest", "Generic API Connector", "GENERIC_API", "Custom connector", ConnectorImplementationStatus.PLANNED, ConnectorCapabilities(broadMarkets, true, true), "Custom endpoint/auth adapter planned."),
        ConnectorDescriptor("tradingview-webhook", "TradingView Alerts", "TRADINGVIEW", "Signal relay", ConnectorImplementationStatus.SIGNAL_ONLY, ConnectorCapabilities(broadMarkets, false, false, supportsWebhookSignals = true), "Signal relay only; cannot execute orders.")
    )
    fun findByBrokerType(type: String): ConnectorDescriptor? = descriptors.firstOrNull { it.brokerTypeKey.equals(type.trim(), true) }
    fun findById(id: String): ConnectorDescriptor? = descriptors.firstOrNull { it.id.equals(id.trim(), true) }
    fun availableAdapters(): List<ConnectorDescriptor> = descriptors.filter { it.implementationStatus == ConnectorImplementationStatus.AVAILABLE }
    fun isExecutionAvailable(type: String): Boolean = findByBrokerType(type)?.implementationStatus == ConnectorImplementationStatus.AVAILABLE
    fun unavailableMessage(type: String): String {
        val d = findByBrokerType(type) ?: return "Unknown connector '$type'. It is not registered."
        return when (d.implementationStatus) {
            ConnectorImplementationStatus.AVAILABLE -> "Connector ${d.displayName} is available."
            ConnectorImplementationStatus.PLANNED -> "${d.displayName} is listed, but its adapter is not implemented. No connection or order will be simulated."
            ConnectorImplementationStatus.SIGNAL_ONLY -> "${d.displayName} is signal-only. It cannot execute broker orders."
        }
    }
}
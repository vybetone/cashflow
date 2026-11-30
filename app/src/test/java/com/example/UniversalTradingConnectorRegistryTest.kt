package com.example

import com.example.data.ConnectorImplementationStatus
import com.example.data.NormalizedOrderRequest
import com.example.data.TradingMarketType
import com.example.data.TradingOrderSide
import com.example.data.TradingOrderType
import com.example.data.UniversalTradingConnectorRegistry
import org.junit.Assert.*
import org.junit.Test

class UniversalTradingConnectorRegistryTest {
    @Test fun registryIncludesMultipleBrokerAndMarketFamilies() {
        val ids = UniversalTradingConnectorRegistry.descriptors.map { it.id }
        listOf("cashflow-paper", "deriv-api", "mt4-bridge", "mt5-bridge", "ctrader-api", "oanda-v20", "interactive-brokers", "binance", "coinbase", "tradingview-webhook", "generic-rest").forEach { assertTrue(ids.contains(it)) }
    }
    @Test fun onlyNativePaperIsCurrentlyAvailableForExecution() {
        assertEquals(listOf("cashflow-paper"), UniversalTradingConnectorRegistry.availableAdapters().map { it.id })
        assertFalse(UniversalTradingConnectorRegistry.isExecutionAvailable("METATRADER_5"))
        assertFalse(UniversalTradingConnectorRegistry.isExecutionAvailable("OANDA"))
        assertTrue(UniversalTradingConnectorRegistry.isExecutionAvailable("PAPER_TRADING"))
    }
    @Test fun tradingViewIsSignalOnly() {
        assertEquals(ConnectorImplementationStatus.SIGNAL_ONLY, UniversalTradingConnectorRegistry.findByBrokerType("TRADINGVIEW")?.implementationStatus)
        assertFalse(UniversalTradingConnectorRegistry.isExecutionAvailable("TRADINGVIEW"))
        assertTrue(UniversalTradingConnectorRegistry.unavailableMessage("TRADINGVIEW").contains("signal-only"))
    }
    @Test fun normalizedOrderRejectsMissingIdAndInvalidQuantity() {
        val order = NormalizedOrderRequest("", "", "BTC/USD", TradingMarketType.CRYPTO, TradingOrderSide.BUY, TradingOrderType.MARKET, Double.NaN)
        assertEquals("Client order ID is required.", order.validate())
    }
    @Test fun normalizedOrderAcceptsValidValues() {
        val order = NormalizedOrderRequest("cfai-1", "demo-1", "BTC/USD", TradingMarketType.CRYPTO, TradingOrderSide.BUY, TradingOrderType.LIMIT, 0.01, 50000.0, stopLoss = 49000.0, takeProfit = 52000.0)
        assertNull(order.validate())
    }
    @Test fun connectorMarketCapabilitiesAreIndependent() {
        assertTrue(UniversalTradingConnectorRegistry.findByBrokerType("INTERACTIVE_BROKERS")!!.capabilities.markets.contains(TradingMarketType.STOCKS))
        assertTrue(UniversalTradingConnectorRegistry.findByBrokerType("BINANCE")!!.capabilities.markets.contains(TradingMarketType.CRYPTO))
    }
}
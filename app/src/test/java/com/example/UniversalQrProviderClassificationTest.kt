package com.example

import com.example.ui.screens.classifyUniversalQr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UniversalQrProviderClassificationTest {
    @Test fun identifiesMt5WithoutTreatingQrAsAuthentication() {
        val result = classifyUniversalQr("https://login.example.test/connect?platform=MetaTrader%205")
        assertEquals("METATRADER_5", result.brokerTypeKey)
        assertTrue(result.provider.contains("MT5"))
        assertTrue(result.message.contains("hint only"))
    }

    @Test fun identifiesMt4() {
        val result = classifyUniversalQr("MT4 account pairing")
        assertEquals("METATRADER_4", result.brokerTypeKey)
    }

    @Test fun identifiesDerivAndCtrader() {
        assertEquals("DERIV", classifyUniversalQr("https://api.deriv.com").brokerTypeKey)
        assertEquals("CTRADER", classifyUniversalQr("https://id.ctrader.com").brokerTypeKey)
        assertEquals("CTRADER", classifyUniversalQr("spotware account link").brokerTypeKey)
    }

    @Test fun genericMetaTraderDoesNotGuessPlatformVersion() {
        val result = classifyUniversalQr("MetaQuotes account QR")
        assertNull(result.brokerTypeKey)
        assertTrue(result.message.contains("version"))
    }

    @Test fun authenticatorAndWalletConnectAreNotBrokerConnections() {
        val otp = classifyUniversalQr("otpauth://totp/example")
        assertNull(otp.brokerTypeKey)
        assertTrue(otp.kind.startsWith("Authenticator"))
        val wallet = classifyUniversalQr("wc:abc@2?relay-protocol=irn")
        assertNull(wallet.brokerTypeKey)
        assertTrue(wallet.kind.startsWith("WalletConnect"))
    }

    @Test fun rawQrPayloadIsNotReturnedOrIncludedInResult() {
        val secretLikePayload = "https://api.deriv.com/connect?token=DO_NOT_STORE_THIS"
        val result = classifyUniversalQr(secretLikePayload)
        val visibleFields = listOf(result.provider, result.kind, result.message, result.brokerTypeKey.orEmpty()).joinToString(" ")
        assertFalse(visibleFields.contains("DO_NOT_STORE_THIS"))
    }
}

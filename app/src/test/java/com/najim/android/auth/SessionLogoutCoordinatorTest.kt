package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test

class SessionLogoutCoordinatorTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private fun reply(text: String) = ExchangeResult.Received(200, text.toByteArray())
    private val active = reply("""{"action":"onStatusQuery","logged_in":"yes","username":"0012"}""")
    private val out = reply("""{"action":"onStatusQuery","logged_in":"no"}""")
    private val html = reply("<h1>Welcome, 0012!</h1><form action='/logout'></form>")
    private val htmlOut = ExchangeResult.Received(302, byteArrayOf(), "/login")
    private inner class Fixture(
        cb: List<ExchangeResult>, traditional: List<ExchangeResult> = emptyList(),
        val protocol: LoginProtocol = LoginProtocol.HTTPS_PAP,
        val consent: Boolean = protocol.requiresConsent,
        val post: ExchangeResult = ExchangeResult.Received(200, byteArrayOf())
    ) {
        val callbacks = ArrayDeque(cb)
        val pages = ArrayDeque(traditional)
        val calls = mutableListOf<String>()
        var network: DiscoveryState = wifi
        var onSubmit: () -> Unit = {}
        fun run() = SessionLogoutCoordinator(
            { calls.add("CB_STATUS"); callbacks.removeFirst() },
            { _, page -> assertEquals(GatewayPage.STATUS, page); calls.add("HTML_STATUS"); pages.removeFirst() },
            { calls.add("CB_LOGOUT"); onSubmit(); post },
            { calls.add("HTML_LOGOUT"); onSubmit(); post },
            { network }, protocol, consent
        ).logout(wifi, "0012")
    }

    @Test fun callbackContractRemainsPinnedAcrossBothTransports() {
        for (protocol in LoginProtocol.entries) {
            val f = Fixture(listOf(active, out), protocol = protocol)
            assertEquals(if (protocol.requiresConsent) LogoutResult.LEGACY_LOGGED_OUT else LogoutResult.LOGGED_OUT, f.run())
            assertEquals(listOf("CB_STATUS","CB_LOGOUT","CB_STATUS"),f.calls)
        }
    }

    @Test fun recoveredReadCanLogoutOnceButPersistentFailureCannotLogout() {
        val recovered = Fixture(listOf(ExchangeResult.TransportFailure, active, out))
        assertEquals(LogoutResult.LOGGED_OUT, recovered.run())
        assertEquals(listOf("CB_STATUS","CB_STATUS","CB_LOGOUT","CB_STATUS"), recovered.calls)
        val failed = Fixture(listOf(ExchangeResult.TransportFailure, ExchangeResult.TransportFailure))
        assertEquals(LogoutResult.PREFLIGHT_UNKNOWN, failed.run())
        assertEquals(listOf("CB_STATUS","CB_STATUS"), failed.calls)
    }

    @Test fun postLogoutTransportFailureDoesNotCauseAnotherPreflightOrLogout() {
        val f = Fixture(listOf(active, ExchangeResult.TransportFailure))
        assertEquals(LogoutResult.UNVERIFIED, f.run())
        assertEquals(listOf("CB_STATUS","CB_LOGOUT","CB_STATUS"), f.calls)
    }

    @Test fun traditionalFallbackIsChosenOnlyDuringPreflight() {
        val f = Fixture(listOf(html), listOf(html, htmlOut))
        assertEquals(LogoutResult.LOGGED_OUT,f.run())
        assertEquals(listOf("CB_STATUS","HTML_STATUS","HTML_LOGOUT","HTML_STATUS"),f.calls)
    }

    @Test fun htmlAfterCallbackLogoutDoesNotConfirmOrSwitchContract() {
        val f = Fixture(listOf(active, htmlOut))
        assertEquals(LogoutResult.UNVERIFIED,f.run())
        assertEquals(listOf("CB_STATUS","CB_LOGOUT","CB_STATUS"),f.calls)
    }

    @Test fun callbackAfterTraditionalLogoutDoesNotConfirm() {
        val f = Fixture(listOf(html),listOf(html,out))
        assertEquals(LogoutResult.UNVERIFIED,f.run())
        assertEquals(listOf("CB_STATUS","HTML_STATUS","HTML_LOGOUT","HTML_STATUS"),f.calls)
    }

    @Test fun wrongAccountOrUnrecognizedBaselineNeverSubmits() {
        for ((baseline, expected) in listOf(
            reply("""{"action":"onStatusQuery","logged_in":"yes","username":"0013"}""") to LogoutResult.ACCOUNT_CHANGED,
            reply("""{"action":"onStatusQuery","logged_in":"maybe"}""") to LogoutResult.PREFLIGHT_UNKNOWN)) {
            val f = Fixture(listOf(baseline))
            assertEquals(expected,f.run())
            assertEquals(listOf("CB_STATUS"),f.calls)
        }
    }

    @Test fun lostOrOversizedReplyStillChecksSameContractOnce() {
        for (post in listOf(ExchangeResult.TransportFailure,ExchangeResult.ResponseTooLarge)) {
            val f = Fixture(listOf(active,out),post=post)
            assertEquals(LogoutResult.LOGGED_OUT,f.run())
            assertEquals(listOf("CB_STATUS","CB_LOGOUT","CB_STATUS"),f.calls)
        }
    }

    @Test fun networkChangeAfterSubmitCannotReadNewNetwork() {
        val f = Fixture(listOf(active))
        f.onSubmit = { f.network = wifi.copy(networkId=8L) }
        assertEquals(LogoutResult.UNVERIFIED,f.run())
        assertEquals(listOf("CB_STATUS","CB_LOGOUT"),f.calls)
    }

    @Test fun deniedLegacyConsentDoesNotReadOrSubmit() {
        val f = Fixture(emptyList(),protocol=LoginProtocol.HTTP_PAP,consent=false)
        assertEquals(LogoutResult.CONSENT_REQUIRED,f.run())
        assertTrue(f.calls.isEmpty())
    }
}

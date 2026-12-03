package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test

class PortalPreflightReadTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private val other = wifi.copy(networkId = 8L)
    private val loggedOut = ExchangeResult.Received(200,
        """{"action":"onStatusQuery","logged_in":"no"}""".toByteArray())
    private val active = ExchangeResult.Received(200,
        """{"action":"onStatusQuery","logged_in":"yes","username":"0012"}""".toByteArray())

    @Test fun transientReadRecoversOnceBeforeSubmission() {
        var reads = 0
        var paused = 0L
        val result = PortalPreflightRead.callback(wifi, { wifi }, {
            assertEquals(wifi, it)
            if (++reads == 1) ExchangeResult.TransportFailure else active
        }, { paused += it }, { 0L })
        assertSame(active, result)
        assertEquals(2, reads)
        assertEquals(300L, paused)
    }

    @Test fun repeatedFailureStopsAtTwoReads() {
        var reads = 0
        assertEquals(ExchangeResult.TransportFailure,
            PortalPreflightRead.callback(wifi, { wifi }, { reads++; ExchangeResult.TransportFailure }, {}, { 0L }))
        assertEquals(2, reads)
    }

    @Test fun noRetryOnReceivedMalformedOversizedOrUnsupportedReply() {
        for (response in listOf(loggedOut, active, ExchangeResult.Received(200, "invalid".toByteArray()),
            ExchangeResult.ResponseTooLarge, ExchangeResult.UnsupportedEndpoint, ExchangeResult.NetworkChanged)) {
            var reads = 0
            assertSame(response, PortalPreflightRead.callback(wifi, { wifi },
                { reads++; response }, { error("unexpected pause") }, { 0L }))
            assertEquals(1, reads)
        }
    }

    @Test fun staleSelectionCannotReadOrRecover() {
        var current: DiscoveryState = other
        assertEquals(ExchangeResult.NetworkChanged, PortalPreflightRead.callback(wifi, { current },
            { error("unexpected read") }))
        current = wifi
        var reads = 0
        assertEquals(ExchangeResult.NetworkChanged, PortalPreflightRead.callback(wifi, { current },
            { reads++; ExchangeResult.TransportFailure }, { current = other }, { 0L }))
        assertEquals(1, reads)
    }

    @Test fun networkChangeDuringRetryDiscardsReply() {
        var current: DiscoveryState = wifi
        var reads = 0
        assertEquals(ExchangeResult.NetworkChanged, PortalPreflightRead.callback(wifi, { current }, {
            if (++reads == 1) ExchangeResult.TransportFailure else { current = other; active }
        }, {}, { 0L }))
        assertEquals(2, reads)
    }

    @Test fun slowFailureDoesNotRepeatFullTimeout() {
        var clock = 0L
        var reads = 0
        assertEquals(ExchangeResult.TransportFailure, PortalPreflightRead.callback(wifi, { wifi }, {
            reads++; clock = 2_000L; ExchangeResult.TransportFailure
        }, { error("unexpected pause") }, { clock }))
        assertEquals(1, reads)
    }

    @Test fun elapsedBudgetDuringPausePreventsSecondRead() {
        var clock = 0L
        var reads = 0
        assertEquals(ExchangeResult.TransportFailure, PortalPreflightRead.callback(wifi, { wifi }, {
            reads++; ExchangeResult.TransportFailure
        }, { clock = 2_000L }, { clock }))
        assertEquals(1, reads)
    }

    @Test fun recoveredLoggedOutBaselineSubmitsOnlyOnceAndConfirmsMatchingAccount() {
        for (password in listOf(null, "pass")) {
            val replies = ArrayDeque(listOf(ExchangeResult.TransportFailure, loggedOut, active))
            var posts = 0
            val flow = NajmCallbackFlow({ replies.removeFirst() }, { _, request ->
                posts++
                assertEquals(if (password == null) "username=0012" else "username=0012&password=pass",
                    request.formBody)
                ExchangeResult.TransportFailure
            }, { wifi }, LoginProtocol.HTTP_PAP, true, {}, { 0L })
            assertEquals(GatewayLoginResult.LEGACY_MATCHING_SESSION, flow.login(wifi, "0012", password))
            assertEquals(1, posts)
            assertTrue(replies.isEmpty())
        }
    }

    @Test fun recoveredExistingSessionAndPersistentFailureDoNotSubmit() {
        for ((second, expected) in listOf(active to GatewayLoginResult.ALREADY_CONNECTED,
            ExchangeResult.TransportFailure to GatewayLoginResult.TRANSPORT_UNAVAILABLE)) {
            val replies = ArrayDeque(listOf(ExchangeResult.TransportFailure, second))
            val flow = NajmCallbackFlow({ replies.removeFirst() }, { _, _ -> error("unexpected POST") },
                { wifi }, LoginProtocol.HTTP_PAP, true, {}, { 0L })
            assertEquals(expected, flow.login(wifi, "0012", null))
            assertTrue(replies.isEmpty())
        }
    }
}

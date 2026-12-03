package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import org.junit.Assert.*
import org.junit.Test

class GatewayReadRecoveryTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private val reply = ExchangeResult.Received(200, byteArrayOf())

    @Test fun oneTransientFailureRecoversSameRead() {
        var calls = 0
        var pauses = 0
        val result = GatewayReadRecovery.read(wifi, { wifi }, {
            if (++calls == 1) ExchangeResult.TransportFailure else reply
        }) { assertEquals(350L, it); pauses++ }
        assertSame(reply, result)
        assertEquals(2, calls)
        assertEquals(1, pauses)
    }

    @Test fun repeatedTransportFailureStopsAfterTwoReads() {
        var calls = 0
        assertEquals(ExchangeResult.TransportFailure, GatewayReadRecovery.read(wifi, { wifi }, {
            calls++; ExchangeResult.TransportFailure
        }, {}))
        assertEquals(2, calls)
    }

    @Test fun neverRetryReceivedMalformedOrOtherFailure() {
        for (first in listOf(reply, ExchangeResult.UnsupportedEndpoint, ExchangeResult.ResponseTooLarge,
            ExchangeResult.NetworkChanged)) {
            var calls = 0
            assertSame(first, GatewayReadRecovery.read(wifi, { wifi }, { calls++; first }) { error("no retry") })
            assertEquals(1, calls)
        }
    }

    @Test fun networkChangeDuringPausePreventsRetryEvenAtSameGateway() {
        var network: DiscoveryState = wifi
        var calls = 0
        assertEquals(ExchangeResult.NetworkChanged, GatewayReadRecovery.read(wifi, { network }, {
            calls++; ExchangeResult.TransportFailure
        }) { network = wifi.copy(networkId = 8L) })
        assertEquals(1, calls)
    }

    @Test fun staleReadDiscardedAndInterruptedPauseStops() {
        var network: DiscoveryState = wifi
        assertEquals(ExchangeResult.NetworkChanged, GatewayReadRecovery.read(wifi, { network }, {
            network = DiscoveryState.NoWifi; reply
        }) { error("no retry") })
        try {
            assertEquals(ExchangeResult.NetworkChanged, GatewayReadRecovery.read(wifi, { wifi },
                { ExchangeResult.TransportFailure }) { throw InterruptedException() })
            assertTrue(Thread.currentThread().isInterrupted)
        } finally { Thread.interrupted() }
    }
}

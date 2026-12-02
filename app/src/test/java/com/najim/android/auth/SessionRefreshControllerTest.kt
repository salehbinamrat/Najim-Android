package com.najim.android.auth

import com.najim.android.network.DiscoveryState
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import org.junit.Assert.*
import org.junit.Test

class SessionRefreshControllerTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private inner class Fixture {
        val work = ArrayDeque<Runnable>()
        val callbacks = ArrayDeque<() -> Unit>()
        val states = mutableListOf<SessionViewState>()
        var calls = 0
        var logouts = 0
        var mode: LoginProtocol? = null
        var approved = false
        var duringRead: (() -> Boolean) -> Unit = {}
        val controller = SessionRefreshController(Executor { work.addLast(it) },
            { callbacks.addLast(it) },
            { _, protocol, consent, cancelled ->
                calls++
                mode = protocol
                approved = consent
                duringRead(cancelled)
                SessionStatus.Active(PortalPage.AccountStatus("000123"), protocol.requiresConsent)
            }, { states.add(it) }, { _, account, _, _, _ ->
                assertEquals("000123", account)
                logouts++
                LogoutResult.LOGGED_OUT
            })
        fun finish() {
            work.removeFirst().run()
            callbacks.removeFirst().invoke()
        }
    }
    @Test fun noDuplicateRefresh() {
        val f = Fixture()
        assertTrue(f.controller.refresh(wifi, false, false))
        assertFalse(f.controller.refresh(wifi, false, false))
        assertTrue(f.controller.busy)
        f.finish()
        assertFalse(f.controller.busy)
        assertEquals(1, f.calls)
        assertEquals(LoginProtocol.HTTPS_PAP, f.mode)
        assertFalse((f.states.last() as SessionViewState.Snapshot).legacy)
    }
    @Test fun explicitLegacyConsentRequired() {
        val f = Fixture()
        assertFalse(f.controller.refresh(wifi, true, false))
        assertEquals(SessionStatus.ConsentRequired, (f.states.last() as SessionViewState.Snapshot).status)
        assertTrue(f.work.isEmpty())
        assertTrue(f.controller.refresh(wifi, true, true))
        f.finish()
        assertEquals(LoginProtocol.HTTP_PAP, f.mode)
        assertTrue(f.approved)
        assertTrue((f.states.last() as SessionViewState.Snapshot).legacy)
        assertFalse(f.controller.refresh(wifi, true, false))
    }
    @Test fun noWifiNeverStarts() {
        val f = Fixture()
        assertFalse(f.controller.refresh(DiscoveryState.NoWifi, false, false))
        assertTrue(f.work.isEmpty())
    }
    @Test fun cancellationBeforeWorkDoesNotRead() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.controller.invalidate()
        assertEquals(SessionViewState.Cancelling, f.states.last())
        assertFalse(f.controller.refresh(wifi, false, false))
        f.finish()
        assertEquals(0, f.calls)
        assertEquals(SessionViewState.Idle, f.states.last())
    }
    @Test fun lateResultAfterNetworkChangeDiscarded() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.duringRead = { cancelled ->
            f.controller.networkChanged(wifi.copy(networkId = 8))
            assertTrue(cancelled())
        }
        f.finish()
        assertEquals(SessionViewState.Idle, f.states.last())
    }
    @Test fun finishedSnapshotClearedOnNetworkChange() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.finish()
        f.controller.networkChanged(wifi.copy())
        assertTrue(f.states.last() is SessionViewState.Snapshot)
        f.controller.networkChanged(DiscoveryState.NoWifi)
        assertEquals(SessionViewState.Idle, f.states.last())
    }
    @Test fun explicitClearDiscardsSnapshot() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.finish()
        f.controller.invalidate()
        assertEquals(SessionViewState.Idle, f.states.last())
    }
    @Test fun disposalRejectsLateCallbacks() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.controller.dispose()
        f.finish()
        assertEquals(listOf(SessionViewState.Loading), f.states)
        assertFalse(f.controller.refresh(wifi, false, false))
    }
    @Test fun rejectedExecutorReleasesBusyState() {
        val states = mutableListOf<SessionViewState>()
        val controller = SessionRefreshController(Executor { throw RejectedExecutionException() },
            { it() }, { _, _, _, _ -> error("must not read") }, { states.add(it) })
        assertFalse(controller.refresh(wifi, false, false))
        assertFalse(controller.busy)
        assertEquals(SessionStatus.Unavailable, (states.last() as SessionViewState.Snapshot).status)
    }
    @Test fun maskShortAccountsCompletely() {
        for (user in listOf("1", "1234")) assertEquals("••••", SessionDisplay.maskAccount(user))
        assertEquals("•••• 0123", SessionDisplay.maskAccount("000123"))
    }
    @Test fun durationPreservesHoursBeyondOneDay() {
        assertEquals("25:01:01", SessionDisplay.duration(90061))
        assertEquals("00:00:00", SessionDisplay.duration(0))
    }
    @Test fun unknownAndNegativeDurationsAreNotInvented() {
        assertNull(SessionDisplay.duration(null))
        assertNull(SessionDisplay.duration(-1))
    }
    @Test fun logoutRequiresCurrentSnapshotAndCannotOverlap() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.finish()
        val snapshot = f.states.last() as SessionViewState.Snapshot
        assertTrue(f.controller.logout(wifi, snapshot, false))
        assertFalse(f.controller.logout(wifi, snapshot, false))
        assertFalse(f.controller.refresh(wifi, false, false))
        f.finish()
        assertEquals(1, f.logouts)
        assertEquals(SessionViewState.LogoutFinished(LogoutResult.LOGGED_OUT), f.states.last())
        assertFalse(f.controller.logout(wifi, snapshot, false))
    }
    @Test fun staleSnapshotCannotLogout() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.finish()
        val snapshot = f.states.last() as SessionViewState.Snapshot
        f.controller.invalidate()
        assertFalse(f.controller.logout(wifi, snapshot, false))
    }
    @Test fun legacyLogoutRequiresNewConsent() {
        val f = Fixture()
        f.controller.refresh(wifi, true, true)
        f.finish()
        val snapshot = f.states.last() as SessionViewState.Snapshot
        assertFalse(f.controller.logout(wifi, snapshot, false))
        assertTrue(f.controller.logout(wifi, snapshot, true))
        f.finish()
        assertEquals(1, f.logouts)
    }
    @Test fun exactDataCountersUseReadableBinaryUnitsWithoutChangingStoredValues() {
        assertNull(SessionDisplay.amount(null))
        assertEquals("0 B", SessionDisplay.amount(DataAmount("0 B", 0)))
        assertEquals("1023 B", SessionDisplay.amount(DataAmount("1023 B", 1023)))
        val exact = DataAmount("1572864 B", 1572864)
        assertEquals("1.50 MiB", SessionDisplay.amount(exact))
        assertEquals(1572864L, exact.exactBytes)
        assertEquals("2.5 GB", SessionDisplay.amount(DataAmount("2.5 GB", null)))
        assertEquals("8.00 EiB", SessionDisplay.amount(DataAmount("raw", Long.MAX_VALUE)))
    }
    @Test fun automaticBootReadsLocalHttpWithoutSendingCredentials() {
        val f = Fixture()
        assertTrue(f.controller.refreshAutomatic(wifi))
        f.finish()
        assertEquals(1, f.calls)
        assertEquals(LoginProtocol.HTTP_PAP, f.mode)
        assertTrue((f.states.last() as SessionViewState.Snapshot).legacy)
        assertEquals(0, f.logouts)
    }
    @Test fun cancelledOldReadCoalescesToNewestWifi() {
        val f = Fixture()
        val next = wifi.copy(networkId = 8)
        f.controller.refreshAutomatic(wifi)
        f.controller.networkChanged(next)
        assertTrue(f.controller.refreshAutomatic(next))
        f.finish()
        assertEquals(SessionViewState.Loading, f.states.last())
        f.finish()
        assertEquals(1, f.calls)
        assertTrue(f.states.last() is SessionViewState.Snapshot)
    }
    @Test fun backgroundInvalidationDropsQueuedAutomaticRead() {
        val f = Fixture()
        val next = wifi.copy(networkId = 8)
        f.controller.refreshAutomatic(wifi)
        f.controller.networkChanged(next)
        f.controller.refreshAutomatic(next)
        f.controller.invalidate()
        f.finish()
        assertEquals(0, f.calls)
        assertTrue(f.work.isEmpty())
        assertEquals(SessionViewState.Idle, f.states.last())
    }
    @Test fun automaticHttpFailureAllowsOneHttpsRead() {
        val calls = mutableListOf<LoginProtocol>()
        val states = mutableListOf<SessionViewState>()
        val controller = SessionRefreshController(Executor { it.run() }, { it() },
            { _, mode, _, _ ->
                calls.add(mode)
                if (mode == LoginProtocol.HTTP_PAP) SessionStatus.Unavailable
                else SessionStatus.Active(PortalPage.AccountStatus("000123"), false)
            }, { states.add(it) })
        assertTrue(controller.refreshAutomatic(wifi))
        assertEquals(listOf(LoginProtocol.HTTP_PAP, LoginProtocol.HTTPS_PAP), calls)
        assertFalse((states.last() as SessionViewState.Snapshot).legacy)
    }
    @Test fun totalUsageOnlyAddsTwoExactNonnegativeCounters() {
        val metrics = SessionMetrics(uploaded = DataAmount("12 B", 12), downloaded = DataAmount("34 B", 34))
        assertEquals(46L, SessionDisplay.total(metrics)?.exactBytes)
        assertNull(SessionDisplay.total(metrics.copy(uploaded = null)))
        assertNull(SessionDisplay.total(metrics.copy(uploaded = DataAmount("2 MB", null))))
        assertNull(SessionDisplay.total(metrics.copy(uploaded = DataAmount("overflow", Long.MAX_VALUE))))
        assertNull(SessionDisplay.total(metrics.copy(uploaded = DataAmount("negative", -1))))
    }

    @Test fun periodicReadKeepsSuccessfulProtocolWithoutFallback() {
        for (legacy in listOf(false, true)) {
            val calls = mutableListOf<LoginProtocol>()
            val states = mutableListOf<SessionViewState>()
            val controller = SessionRefreshController(Executor { it.run() }, { it() },
                { _, mode, consent, _ ->
                    calls.add(mode)
                    assertEquals(mode.requiresConsent, consent)
                    if (calls.size == 1) SessionStatus.Active(PortalPage.AccountStatus("0012"), legacy)
                    else SessionStatus.Unavailable
                }, { states.add(it) })
            assertTrue(controller.refresh(wifi, legacy, legacy))
            val snapshot = states.last() as SessionViewState.Snapshot
            assertTrue(controller.refreshPeriodic(wifi, snapshot))
            val expected = if (legacy) LoginProtocol.HTTP_PAP else LoginProtocol.HTTPS_PAP
            assertEquals(listOf(expected, expected), calls)
            val unavailable = states.last() as SessionViewState.Snapshot
            assertEquals(SessionStatus.Unavailable, unavailable.status)
            assertFalse(controller.refreshPeriodic(wifi, unavailable))
            assertFalse(controller.refreshPeriodic(wifi, snapshot))
        }
    }

    @Test fun periodicReadRejectsStaleSnapshotAndDifferentNetwork() {
        val f = Fixture()
        assertTrue(f.controller.refreshAutomatic(wifi))
        f.finish()
        val snapshot = f.states.last() as SessionViewState.Snapshot
        assertFalse(f.controller.refreshPeriodic(wifi.copy(networkId = 8L), snapshot))
        val copy = SessionViewState.Snapshot(snapshot.status, snapshot.legacy)
        assertFalse(f.controller.refreshPeriodic(wifi, copy))
        assertTrue(f.controller.refreshPeriodic(wifi, snapshot))
        assertFalse(f.controller.refreshPeriodic(wifi, snapshot))
        f.finish()
        assertEquals(2, f.calls)
        assertFalse(f.controller.refreshPeriodic(wifi, snapshot))
    }

    @Test fun periodicReadCancelledOnNetworkChangeOrClear() {
        for (changeNetwork in listOf(true, false)) {
            val f = Fixture()
            f.controller.refreshAutomatic(wifi)
            f.finish()
            val snapshot = f.states.last() as SessionViewState.Snapshot
            assertTrue(f.controller.refreshPeriodic(wifi, snapshot))
            if (changeNetwork) f.controller.networkChanged(wifi.copy(networkId = 8L))
            else f.controller.invalidate()
            f.finish()
            assertEquals(1, f.calls)
            assertEquals(SessionViewState.Idle, f.states.last())
            assertFalse(f.controller.refreshPeriodic(wifi, snapshot))
        }
    }

    @Test fun periodicReadDoesNotOverlapLogout() {
        val f = Fixture()
        f.controller.refresh(wifi, false, false)
        f.finish()
        val snapshot = f.states.last() as SessionViewState.Snapshot
        assertTrue(f.controller.logout(wifi, snapshot, false))
        assertFalse(f.controller.refreshPeriodic(wifi, snapshot))
        f.finish()
        assertEquals(1, f.calls)
        assertEquals(1, f.logouts)
    }

    @Test fun periodicPolicyOnlyArmsForCoherentActiveSnapshots() {
        assertEquals(60_000L, SessionPollPolicy.INTERVAL_MS)
        for (legacy in listOf(true, false)) {
            val active = SessionStatus.Active(PortalPage.AccountStatus("0012"), legacy)
            assertTrue(SessionPollPolicy.eligible(SessionViewState.Snapshot(active, legacy)))
            assertFalse(SessionPollPolicy.eligible(SessionViewState.Snapshot(active, !legacy)))
        }
        for (status in listOf(SessionStatus.Unknown, SessionStatus.Unavailable, SessionStatus.LoggedOut,
            SessionStatus.NetworkChanged, SessionStatus.ConsentRequired))
            assertFalse(SessionPollPolicy.eligible(SessionViewState.Snapshot(status, false)))
        assertFalse(SessionPollPolicy.eligible(SessionViewState.Idle))
        assertFalse(SessionPollPolicy.eligible(SessionViewState.Loading))
        assertFalse(SessionPollPolicy.eligible(SessionViewState.LoggingOut))
    }

    @Test fun contradictoryTransportLabelCannotPublishActiveOrAuthorizeActions() {
        for (legacy in listOf(false, true)) {
            val states = mutableListOf<SessionViewState>()
            val controller = SessionRefreshController(Executor { it.run() }, { it() },
                { _, _, _, _ -> SessionStatus.Active(PortalPage.AccountStatus("0012"), !legacy) },
                { states.add(it) })
            assertTrue(controller.refresh(wifi, legacy, legacy))
            val result = states.last() as SessionViewState.Snapshot
            assertEquals(SessionStatus.Unknown, result.status)
            assertFalse(controller.refreshPeriodic(wifi, result))
            assertFalse(controller.logout(wifi, result, true))
        }
    }


    @Test fun oldClearCannotCancelNewReadOrClearNewSnapshot() {
        val f = Fixture()
        assertTrue(f.controller.refresh(wifi, false, false))
        val oldRead = f.controller.clearAction()
        f.finish()
        val oldSnapshot = f.controller.clearAction()
        assertTrue(f.controller.refresh(wifi, false, false))
        oldRead()
        oldSnapshot()
        assertEquals(SessionViewState.Loading, f.states.last())
        f.finish()
        oldRead()
        oldSnapshot()
        assertTrue(f.states.last() is SessionViewState.Snapshot)
        f.controller.clearAction().invoke()
        assertEquals(SessionViewState.Idle, f.states.last())
        assertEquals(2, f.calls)
    }

}

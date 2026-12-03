package com.najim.android.ui

import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.SessionViewState
import com.najim.android.auth.SessionStatus
import com.najim.android.network.DiscoveryState
import com.najim.android.network.NetworkActionScope
import com.najim.android.ocr.GalleryState
import org.junit.Assert.*
import org.junit.Test

class InteractiveActionPolicyTest {
    private val wifi = DiscoveryState.Ready(7L, "10.0.0.1")
    private fun policy(network: DiscoveryState = wifi, captured: DiscoveryState = network,
                       generation: Int = 1, foreground: Boolean = true,
                       attempt: LoginAttemptState = LoginAttemptState.Idle,
                       session: SessionViewState = SessionViewState.Idle,
                       profile: Boolean = false, voice: Boolean = false,
                       gallery: GalleryState = GalleryState.Idle) =
        InteractiveActionPolicy(NetworkActionScope(captured, 1), network, generation, foreground,
            attempt, session, profile, voice, gallery)

    @Test fun offlineLocalActionsRemainAvailableWithoutNetworkPermission() {
        assertTrue(policy().networkIdle)
        val offline = policy(network = DiscoveryState.NoWifi)
        assertTrue(offline.localIdle)
        assertFalse(offline.networkIdle)
        assertFalse(offline.profileIdle)
        assertFalse(offline.cancelLogin)
    }

    @Test fun staleGenerationChangedNetworkAndBackgroundRejectActions() {
        for (state in listOf(policy(generation = 2), policy(captured = wifi.copy(networkId = 8)),
                policy(foreground = false))) {
            assertFalse(state.localIdle)
            assertFalse(state.networkIdle)
            assertFalse(state.profileIdle)
            assertFalse(state.confirmImage)
            assertFalse(state.cancelImage)
            assertFalse(state.cancelLogin)
            assertFalse(state.clearSession)
        }
        assertFalse(policy(generation = 2, attempt = LoginAttemptState.Running).cancelLogin)
        assertFalse(policy(foreground = false, gallery = GalleryState.Candidate("0012")).confirmImage)
    }

    @Test fun anyConflictingOperationBlocksNewInteractiveWork() {
        for (state in listOf(policy(attempt = LoginAttemptState.Running),
                policy(attempt = LoginAttemptState.Cancelling),
                policy(session = SessionViewState.LoggingOut),
                policy(session = SessionViewState.Cancelling),
                policy(profile = true), policy(voice = true), policy(gallery = GalleryState.Picking))) {
            assertFalse(state.localIdle)
            assertFalse(state.networkIdle)
            assertFalse(state.profileIdle)
        }
    }

    @Test fun readOnlyStatusDoesNotBlockLocalActions() {
        val read = policy(session = SessionViewState.Loading)
        assertTrue(read.localIdle)
        assertFalse(read.networkIdle)
        assertTrue(read.profileIdle)
        assertTrue(read.clearSession)
        assertFalse(policy(session = SessionViewState.Loading, generation = 2).localIdle)
        assertTrue(policy(session = SessionViewState.Loading, gallery = GalleryState.Candidate("0012")).confirmImage)
    }

    @Test fun profileOperationsRequireCurrentWifiButAllowReadOnlyStatus() {
        assertTrue(policy().profileIdle)
        assertTrue(policy(session = SessionViewState.Loading).profileIdle)
        for (p in listOf(policy(network = DiscoveryState.NoWifi),
            policy(captured = wifi.copy(networkId = 8), session = SessionViewState.Loading),
            policy(generation = 2, session = SessionViewState.Loading),
            policy(foreground = false, session = SessionViewState.Loading),
            policy(profile = true, session = SessionViewState.Loading),
            policy(voice = true, session = SessionViewState.Loading),
            policy(gallery = GalleryState.Picking, session = SessionViewState.Loading),
            policy(attempt = LoginAttemptState.Running),
            policy(session = SessionViewState.LoggingOut),
            policy(session = SessionViewState.Cancelling))) assertFalse(p.profileIdle)
    }

    @Test fun galleryOwnConfirmationAndCancellationRemainAvailable() {
        val candidate = GalleryState.Candidate("0012")
        val own = policy(network = DiscoveryState.NoWifi, gallery = candidate)
        assertTrue(own.confirmImage)
        assertTrue(own.cancelImage)
        assertFalse(own.localIdle)
        assertFalse(policy(gallery = candidate, profile = true).confirmImage)
        assertTrue(policy(gallery = candidate, profile = true).cancelImage)
        assertFalse(policy(gallery = GalleryState.Loading).confirmImage)
    }

    @Test fun cancellationIsSpecificToCurrentOperation() {
        assertTrue(policy(attempt = LoginAttemptState.Running).cancelLogin)
        assertFalse(policy(attempt = LoginAttemptState.Cancelling).cancelLogin)
        assertTrue(policy(session = SessionViewState.Loading).clearSession)
        assertTrue(policy(session = SessionViewState.Snapshot(SessionStatus.LoggedOut, false)).clearSession)
        assertFalse(policy(session = SessionViewState.LoggingOut).clearSession)
        assertFalse(policy(session = SessionViewState.Cancelling).clearSession)
        assertFalse(policy(session = SessionViewState.Loading, profile = true).clearSession)
        assertFalse(policy(session = SessionViewState.Loading, voice = true).clearSession)
    }
}

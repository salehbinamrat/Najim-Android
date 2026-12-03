package com.najim.android.ui

import com.najim.android.auth.PortalPage
import com.najim.android.auth.SessionStatus
import com.najim.android.auth.SessionViewState
import com.najim.android.auth.LogoutResult
import org.junit.Assert.*
import org.junit.Test

class HotspotHomePolicyTest {
    @Test fun activeSessionAndMutatingOrCancellingOperationHidePrimaryLogin() {
        for (legacy in listOf(false, true)) {
            assertFalse(HotspotHomePolicy.showLogin(SessionViewState.Snapshot(
                SessionStatus.Active(PortalPage.AccountStatus("0012"), legacy), legacy)))
        }
        assertFalse(HotspotHomePolicy.showLogin(SessionViewState.LoggingOut))
        assertFalse(HotspotHomePolicy.showLogin(SessionViewState.Cancelling))
    }

    @Test fun entryPointRemainsAvailableWithoutClaimingLogout() {
        for (state in listOf(SessionViewState.Idle, SessionViewState.Loading,
            SessionViewState.Snapshot(SessionStatus.LoggedOut, false),
            SessionViewState.Snapshot(SessionStatus.Unknown, false),
            SessionViewState.Snapshot(SessionStatus.Unavailable, false),
            SessionViewState.LogoutFinished(LogoutResult.UNVERIFIED),
            SessionViewState.LogoutFinished(LogoutResult.LOGGED_OUT))) {
            assertTrue(HotspotHomePolicy.showLogin(state))
        }
    }
}

package com.najim.android.ui

import com.najim.android.auth.SessionPollPolicy
import com.najim.android.auth.SessionStatus
import com.najim.android.auth.SessionViewState

/** Presentation only. Never treats an unknown state as proof of logout or authorizes a request. */
internal object HotspotHomePolicy {
    // The manual refresh uses the same exact-snapshot gate as the periodic read.
    fun activeRefreshTarget(state: SessionViewState): SessionViewState.Snapshot? =
        (state as? SessionViewState.Snapshot)?.takeIf(SessionPollPolicy::eligible)

    fun showLogin(state: SessionViewState): Boolean = when (state) {
        SessionViewState.LoggingOut, SessionViewState.Cancelling -> false
        is SessionViewState.Snapshot -> state.status !is SessionStatus.Active
        else -> true
    }
}

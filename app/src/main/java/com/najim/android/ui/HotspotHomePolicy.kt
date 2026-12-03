package com.najim.android.ui

import com.najim.android.auth.SessionStatus
import com.najim.android.auth.SessionViewState

/** Presentation only. Never treats an unknown state as proof of logout or authorizes a request. */
internal object HotspotHomePolicy {
    fun showLogin(state: SessionViewState): Boolean = when (state) {
        SessionViewState.LoggingOut, SessionViewState.Cancelling -> false
        is SessionViewState.Snapshot -> state.status !is SessionStatus.Active
        else -> true
    }
}

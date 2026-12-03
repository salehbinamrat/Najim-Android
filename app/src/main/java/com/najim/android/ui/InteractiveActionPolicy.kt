package com.najim.android.ui

import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.SessionViewState
import com.najim.android.network.DiscoveryState
import com.najim.android.network.NetworkActionScope
import com.najim.android.ocr.GalleryState

/** Recomputed on the owner thread when an action is invoked, not when drawn.
 * Controller-specific identity, validation and storage preconditions still apply.
 */
internal class InteractiveActionPolicy(
    scope: NetworkActionScope, current: DiscoveryState, generation: Int,
    foreground: Boolean, attempt: LoginAttemptState, session: SessionViewState,
    profileBusy: Boolean, voiceBusy: Boolean, gallery: GalleryState
) {
    private val local = foreground && scope.sameLifetime(current, generation)
    private val network = local && current is DiscoveryState.Ready
    private val operations = ScreenOperationState(attempt, session, profileBusy, voiceBusy, gallery)
    val localIdle = local && operations.canNavigate
    // Local vault operations require the same current Wi-Fi lifetime, but
    // do not contend with a read-only status request for network transport.
    val profileIdle = network && operations.canNavigate
    val networkIdle = network && operations.canStartNetwork
    val confirmImage = local && !operations.localBusy && gallery is GalleryState.Candidate
    val cancelImage = local && operations.galleryActive
    val cancelLogin = network && attempt == LoginAttemptState.Running
    val clearSession = network && !operations.loginBusy && !profileBusy && !voiceBusy &&
        !operations.galleryActive && (session == SessionViewState.Loading ||
            session is SessionViewState.Snapshot || session is SessionViewState.LogoutFinished)
}

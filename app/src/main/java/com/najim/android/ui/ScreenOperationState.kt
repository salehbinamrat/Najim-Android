package com.najim.android.ui

import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.SessionViewState
import com.najim.android.ocr.GalleryState

/** Shared presentation policy; not a replacement for controller-side authorization. */
internal class ScreenOperationState(attempt: LoginAttemptState, session: SessionViewState,
                                    profileBusy: Boolean, voiceBusy: Boolean, gallery: GalleryState) {
    val loginBusy = attempt == LoginAttemptState.Running || attempt == LoginAttemptState.Cancelling
    val sessionBusy = session == SessionViewState.Loading || session == SessionViewState.Cancelling ||
        session == SessionViewState.LoggingOut
    val otherBusy = loginBusy || sessionBusy || profileBusy
    val busy = otherBusy || voiceBusy
    val galleryActive = gallery != GalleryState.Idle
    val canNavigate = !busy && !galleryActive
    val canEdit = canNavigate
    val canListen = !otherBusy && !galleryActive
}

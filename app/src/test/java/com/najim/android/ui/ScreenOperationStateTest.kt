package com.najim.android.ui

import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.SessionViewState
import com.najim.android.ocr.GalleryState
import org.junit.Assert.*
import org.junit.Test

class ScreenOperationStateTest {
    private fun state(attempt: LoginAttemptState = LoginAttemptState.Idle,
                      session: SessionViewState = SessionViewState.Idle,
                      profile: Boolean = false, voice: Boolean = false,
                      gallery: GalleryState = GalleryState.Idle) =
        ScreenOperationState(attempt, session, profile, voice, gallery)

    @Test fun idleAllowsNavigationEditingAndListening() {
        assertTrue(state().canNavigate)
        assertTrue(state().canEdit)
        assertTrue(state().canListen)
    }

    @Test fun otherOperationsBlockNavigationAndListening() {
        for (value in listOf(state(attempt = LoginAttemptState.Running),
                state(attempt = LoginAttemptState.Cancelling),
                state(session = SessionViewState.Cancelling),
                state(session = SessionViewState.LoggingOut), state(profile = true))) {
            assertTrue(value.otherBusy)
            assertFalse(value.canEdit)
            assertFalse(value.canListen)
        }
    }

    @Test fun statusReadKeepsLocalActionsAvailableButBlocksNetworkActions() {
        val read = state(session = SessionViewState.Loading)
        assertTrue(read.sessionBusy)
        assertTrue(read.canNavigate)
        assertTrue(read.canEdit)
        assertTrue(read.canListen)
        assertFalse(read.canStartNetwork)
        assertFalse(state(session = SessionViewState.Loading, profile = true).canNavigate)
        assertFalse(state(session = SessionViewState.Loading, voice = true).canEdit)
    }

    @Test fun ownVoiceCaptureDoesNotDisableItsPanelAndGalleryBlocksEditing() {
        val voice = state(voice = true)
        assertFalse(voice.canNavigate)
        assertFalse(voice.canEdit)
        assertTrue(voice.canListen)
        val gallery = state(gallery = GalleryState.Picking)
        assertFalse(gallery.canNavigate)
        assertFalse(gallery.canEdit)
        assertFalse(gallery.canListen)
    }
}

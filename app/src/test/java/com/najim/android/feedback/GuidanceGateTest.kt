package com.najim.android.feedback

import com.najim.android.auth.*
import org.junit.Assert.*
import org.junit.Test

class GuidanceGateTest {
    @Test fun offByDefault() {
        val gate = GuidanceGate({ error("unexpected speech") }, { error("unexpected tone") })
        gate.foreground(true)
        gate.emit(SpeechCue.LOGIN_CONFIRMED)
    }
    @Test fun backgroundNeverPlaysOrReplays() {
        val gate = GuidanceGate({ error("unexpected speech") }, { error("unexpected tone") })
        gate.configure(true, true)
        gate.emit(SpeechCue.SCAN_ACCEPTED)
        gate.foreground(true)
        gate.foreground(false)
        gate.emit(SpeechCue.LOGOUT_FAILED)
    }
    @Test fun speechOptInUsesSpeechOnly() {
        val spoken = mutableListOf<SpeechCue>()
        val gate = GuidanceGate({ spoken.add(it); true }, { error("unexpected tone") })
        gate.foreground(true)
        gate.configure(true, true)
        gate.emit(SpeechCue.SCAN_ACCEPTED)
        assertEquals(listOf(SpeechCue.SCAN_ACCEPTED), spoken)
    }
    @Test fun unavailableSpeechFallsBackToTone() {
        val tones = mutableListOf<FeedbackCue>()
        val gate = GuidanceGate({ false }, { tones.add(it) })
        gate.foreground(true)
        gate.configure(true, true)
        gate.emit(SpeechCue.LOGIN_CAUTION)
        assertEquals(listOf(FeedbackCue.CAUTION), tones)
    }
    @Test fun toneOnlyDoesNotAccessSpeech() {
        val tones = mutableListOf<FeedbackCue>()
        val gate = GuidanceGate({ error("unexpected speech") }, { tones.add(it) })
        gate.foreground(true)
        gate.configure(true, false)
        gate.emit(SpeechCue.LOGIN_FAILED)
        assertEquals(listOf(FeedbackCue.FAILED), tones)
    }
    @Test fun loginAndLogoutHaveDifferentPhrases() {
        assertEquals(SpeechCue.LOGIN_CONFIRMED, SpeechPolicy.login(LoginAttemptState.Finished(GatewayLoginResult.MATCHING_SESSION)))
        assertEquals(SpeechCue.LOGOUT_CONFIRMED, SpeechPolicy.session(SessionViewState.LogoutFinished(LogoutResult.LOGGED_OUT)))
    }
    @Test fun legacyAndUnverifiedNeverSpeakConfirmation() {
        assertEquals(SpeechCue.LOGIN_LEGACY, SpeechPolicy.login(LoginAttemptState.Finished(GatewayLoginResult.LEGACY_MATCHING_SESSION)))
        assertEquals(SpeechCue.LOGOUT_CAUTION, SpeechPolicy.session(SessionViewState.LogoutFinished(LogoutResult.UNVERIFIED)))
    }
    @Test fun cancelledAndLoadingAreSilent() {
        assertNull(SpeechPolicy.login(LoginAttemptState.Cancelled))
        assertNull(SpeechPolicy.session(SessionViewState.Loading))
    }

    @Test fun onlyMatchingSecureEvidenceGetsConfirmedSpeechOrTone() {
        for (result in GatewayLoginResult.entries) {
            val cue = requireNotNull(SpeechPolicy.login(LoginAttemptState.Finished(result)))
            assertEquals(result == GatewayLoginResult.MATCHING_SESSION,
                SpeechPolicy.tone(cue) == FeedbackCue.CONFIRMED)
        }
        for (result in LogoutResult.entries) {
            val cue = requireNotNull(SpeechPolicy.session(SessionViewState.LogoutFinished(result)))
            assertEquals(result == LogoutResult.LOGGED_OUT,
                SpeechPolicy.tone(cue) == FeedbackCue.CONFIRMED)
        }
    }

    @Test fun quotaTimeExpiryAndRadiusHaveDistinctGuidance() {
        val expected = mapOf(
            GatewayLoginResult.ROUTER_DATA_LIMIT to SpeechCue.LOGIN_DATA_LIMIT,
            GatewayLoginResult.ROUTER_TIME_LIMIT to SpeechCue.LOGIN_TIME_LIMIT,
            GatewayLoginResult.ROUTER_ACCOUNT_EXPIRED to SpeechCue.LOGIN_EXPIRED,
            GatewayLoginResult.ROUTER_RADIUS_TIMEOUT to SpeechCue.LOGIN_RADIUS,
            GatewayLoginResult.TRANSPORT_UNAVAILABLE to SpeechCue.LOGIN_NETWORK,
            GatewayLoginResult.REQUEST_REJECTED to SpeechCue.LOGIN_FAILED
        )
        for ((result, cue) in expected)
            assertEquals(cue, SpeechPolicy.login(LoginAttemptState.Finished(result)))
    }

    @Test fun existingUnverifiedAndLegacyOutcomesHaveDistinctPhrases() {
        assertEquals(SpeechCue.LOGIN_EXISTING, SpeechPolicy.login(LoginAttemptState.Finished(GatewayLoginResult.ALREADY_CONNECTED)))
        assertEquals(SpeechCue.LOGIN_UNVERIFIED, SpeechPolicy.login(LoginAttemptState.Finished(GatewayLoginResult.SESSION_UNVERIFIED)))
        assertEquals(SpeechCue.LOGOUT_ALREADY_OUT, SpeechPolicy.session(SessionViewState.LogoutFinished(LogoutResult.ALREADY_LOGGED_OUT)))
        assertEquals(SpeechCue.LOGOUT_LEGACY, SpeechPolicy.session(SessionViewState.LogoutFinished(LogoutResult.LEGACY_LOGGED_OUT)))
        assertEquals(SpeechCue.LOGOUT_STILL_ACTIVE, SpeechPolicy.session(SessionViewState.LogoutFinished(LogoutResult.STILL_ACTIVE)))
    }


    @Test fun microphoneLeaseSuppressesSpeechToneAndExplicitOutputWithoutReplay() {
        val played = mutableListOf<FeedbackCue>()
        val spoken = mutableListOf<SpeechCue>()
        val gate = GuidanceGate({ spoken.add(it); false }, { played.add(it) })
        gate.configure(true, true)
        gate.foreground(true)
        val capture = requireNotNull(gate.beginCapture { })
        assertFalse(gate.mayOutput())
        assertNull(gate.beginCapture { })
        gate.emit(SpeechCue.LOGIN_CONFIRMED)
        assertTrue(played.isEmpty())
        assertTrue(spoken.isEmpty())
        gate.endCapture(capture)
        assertTrue(gate.mayOutput())
        assertTrue(spoken.isEmpty())
        gate.emit(SpeechCue.SCAN_ACCEPTED)
        assertEquals(listOf(SpeechCue.SCAN_ACCEPTED), spoken)
        assertEquals(listOf(FeedbackCue.SCAN_ACCEPTED), played)
    }

    @Test fun staleReleaseCannotUnmuteNewMicrophoneOwner() {
        val gate = GuidanceGate({ error("unexpected speech") }, { error("unexpected tone") })
        gate.foreground(true)
        val old = requireNotNull(gate.beginCapture { })
        gate.endCapture(old)
        val current = requireNotNull(gate.beginCapture { })
        gate.endCapture(old)
        assertFalse(gate.mayOutput())
        gate.endCapture(current)
        assertTrue(gate.mayOutput())
    }

    @Test fun cancellationKeepsLeaseUntilMatchingOwnerReleases() {
        var cancelled = 0
        val gate = GuidanceGate({ false }, { })
        gate.foreground(true)
        val lease = requireNotNull(gate.beginCapture { cancelled++ })
        gate.cancelCapture()
        assertEquals(1, cancelled)
        assertFalse(gate.mayOutput())
        assertNull(gate.beginCapture { })
        gate.endCapture(lease)
        assertTrue(gate.mayOutput())
    }

    @Test fun backgroundCannotAcquireOrResumeOutputUntilDrain() {
        val gate = GuidanceGate({ false }, { })
        assertNull(gate.beginCapture { })
        gate.foreground(true)
        val lease = requireNotNull(gate.beginCapture { })
        gate.foreground(false)
        assertFalse(gate.mayOutput())
        gate.foreground(true)
        assertFalse(gate.mayOutput())
        gate.endCapture(lease)
        assertTrue(gate.mayOutput())
    }

    @Test fun explicitOutputGateDoesNotRequireAutomaticFeedbackOptIn() {
        val gate = GuidanceGate({ error("automatic speech disabled") }, { error("automatic tone disabled") })
        gate.foreground(true)
        assertTrue(gate.mayOutput())
        val lease = requireNotNull(gate.beginCapture { })
        assertFalse(gate.mayOutput())
        gate.endCapture(lease)
        gate.emit(SpeechCue.LOGIN_CONFIRMED)
        assertTrue(gate.mayOutput())
    }
}

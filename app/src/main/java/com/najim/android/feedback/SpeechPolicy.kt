package com.najim.android.feedback

import com.najim.android.auth.LoginAttemptState
import com.najim.android.auth.GatewayLoginResult
import com.najim.android.auth.LogoutResult
import com.najim.android.auth.SessionViewState

/** Separate fixed phrases for login and logout; never interpolate any account information. */
internal enum class SpeechCue {
    LOGIN_CONFIRMED, LOGIN_CAUTION, LOGIN_FAILED,
    LOGIN_LEGACY, LOGIN_EXISTING, LOGIN_UNVERIFIED, LOGIN_INPUT,
    LOGIN_DATA_LIMIT, LOGIN_TIME_LIMIT, LOGIN_EXPIRED, LOGIN_RADIUS,
    LOGIN_NETWORK, LOGIN_SESSION_LIMIT, LOGIN_PROFILE,
    LOGOUT_CONFIRMED, LOGOUT_CAUTION, LOGOUT_FAILED,
    LOGOUT_LEGACY, LOGOUT_ALREADY_OUT, LOGOUT_STILL_ACTIVE, SCAN_ACCEPTED
}

internal object SpeechPolicy {
    fun login(state: LoginAttemptState): SpeechCue? {
        val result = (state as? LoginAttemptState.Finished)?.result ?: return null
        return when (result) {
            GatewayLoginResult.MATCHING_SESSION -> SpeechCue.LOGIN_CONFIRMED
            GatewayLoginResult.LEGACY_MATCHING_SESSION -> SpeechCue.LOGIN_LEGACY
            GatewayLoginResult.ALREADY_CONNECTED -> SpeechCue.LOGIN_EXISTING
            GatewayLoginResult.SESSION_UNVERIFIED, GatewayLoginResult.ACCOUNT_MISMATCH,
            GatewayLoginResult.BASELINE_UNKNOWN -> SpeechCue.LOGIN_UNVERIFIED
            GatewayLoginResult.INVALID_INPUT, GatewayLoginResult.ROUTER_USER_NOT_FOUND,
            GatewayLoginResult.ROUTER_INVALID_PASSWORD,
            GatewayLoginResult.ROUTER_INVALID_CREDENTIALS -> SpeechCue.LOGIN_INPUT
            GatewayLoginResult.ROUTER_DATA_LIMIT -> SpeechCue.LOGIN_DATA_LIMIT
            GatewayLoginResult.ROUTER_TIME_LIMIT -> SpeechCue.LOGIN_TIME_LIMIT
            GatewayLoginResult.ROUTER_ACCOUNT_EXPIRED -> SpeechCue.LOGIN_EXPIRED
            GatewayLoginResult.ROUTER_RADIUS_TIMEOUT -> SpeechCue.LOGIN_RADIUS
            GatewayLoginResult.NETWORK_CHANGED, GatewayLoginResult.TRANSPORT_UNAVAILABLE ->
                SpeechCue.LOGIN_NETWORK
            GatewayLoginResult.ROUTER_SESSION_LIMIT, GatewayLoginResult.ROUTER_ALREADY_LOGGED_IN ->
                SpeechCue.LOGIN_SESSION_LIMIT
            GatewayLoginResult.ROUTER_NO_VALID_PROFILE -> SpeechCue.LOGIN_PROFILE
            GatewayLoginResult.INSECURE_HTTP_NOT_APPROVED,
            GatewayLoginResult.UNSUPPORTED_PORTAL, GatewayLoginResult.REQUEST_REJECTED,
            GatewayLoginResult.ROUTER_DEVICE_RESTRICTED -> SpeechCue.LOGIN_FAILED
        }
    }

    fun session(state: SessionViewState): SpeechCue? {
        val result = (state as? SessionViewState.LogoutFinished)?.result ?: return null
        return when (result) {
            LogoutResult.LOGGED_OUT -> SpeechCue.LOGOUT_CONFIRMED
            LogoutResult.LEGACY_LOGGED_OUT -> SpeechCue.LOGOUT_LEGACY
            LogoutResult.ALREADY_LOGGED_OUT -> SpeechCue.LOGOUT_ALREADY_OUT
            LogoutResult.UNVERIFIED -> SpeechCue.LOGOUT_CAUTION
            LogoutResult.STILL_ACTIVE -> SpeechCue.LOGOUT_STILL_ACTIVE
            LogoutResult.CONSENT_REQUIRED, LogoutResult.NETWORK_CHANGED,
            LogoutResult.ACCOUNT_CHANGED, LogoutResult.PREFLIGHT_UNKNOWN -> SpeechCue.LOGOUT_FAILED
        }
    }

    fun tone(cue: SpeechCue): FeedbackCue = when (cue) {
        SpeechCue.LOGIN_CONFIRMED, SpeechCue.LOGOUT_CONFIRMED -> FeedbackCue.CONFIRMED
        SpeechCue.LOGIN_CAUTION, SpeechCue.LOGOUT_CAUTION,
        SpeechCue.LOGIN_LEGACY, SpeechCue.LOGIN_EXISTING, SpeechCue.LOGIN_UNVERIFIED,
        SpeechCue.LOGOUT_LEGACY, SpeechCue.LOGOUT_ALREADY_OUT -> FeedbackCue.CAUTION
        SpeechCue.LOGIN_FAILED, SpeechCue.LOGOUT_FAILED, SpeechCue.LOGIN_INPUT,
        SpeechCue.LOGIN_DATA_LIMIT, SpeechCue.LOGIN_TIME_LIMIT, SpeechCue.LOGIN_EXPIRED,
        SpeechCue.LOGIN_RADIUS, SpeechCue.LOGIN_NETWORK, SpeechCue.LOGIN_SESSION_LIMIT,
        SpeechCue.LOGIN_PROFILE, SpeechCue.LOGOUT_STILL_ACTIVE -> FeedbackCue.FAILED
        SpeechCue.SCAN_ACCEPTED -> FeedbackCue.SCAN_ACCEPTED
    }
}

/** No pending events. Speech is attempted only after explicit opt-in and foreground check. */
internal class GuidanceGate(
    private val speak: (SpeechCue) -> Boolean,
    private val tone: (FeedbackCue) -> Unit
) {
    private var foreground = false
    private var enabled = false
    private var speech = false

    /** Owner-thread lease. Cancellation requests teardown; only the matching
     * owner releases the lease after cancel/destroy. No queued audio.
     */
    class Capture internal constructor(internal val cancel: () -> Unit)
    private var capture: Capture? = null
    fun beginCapture(cancel: () -> Unit): Capture? {
        if (!foreground || capture != null) return null
        return Capture(cancel).also { capture = it }
    }
    fun endCapture(expected: Capture) {
        if (capture === expected) capture = null
    }
    fun cancelCapture() { capture?.cancel?.invoke() }
    fun mayOutput(): Boolean = foreground && capture == null

    fun configure(enabled: Boolean, speech: Boolean) {
        this.enabled = enabled
        this.speech = speech
    }
    fun foreground(value: Boolean) { foreground = value }

    fun emit(cue: SpeechCue?) {
        if (!mayOutput() || !enabled || cue == null) return
        if (!speech || !speak(cue)) tone(SpeechPolicy.tone(cue))
    }
}

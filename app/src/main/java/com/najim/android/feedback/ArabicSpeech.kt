package com.najim.android.feedback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.najim.android.R

/**
 * Fixed public guidance or explicitly requested typed session metrics go to the platform engine.
 * No account identifiers or passwords. No network-required voices,
 * no language-data downloads, no queued or replayed events. Engine behavior is external.
 */
internal class ArabicSpeech(context: Context, private val availability: (Boolean) -> Unit) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var generation = 0
    private var ready = false
    private var metricsSpeech = false
    private var initializationTimeout: Runnable? = null

    private fun clearInitializationTimeout() {
        initializationTimeout?.let(main::removeCallbacks)
        initializationTimeout = null
    }

    fun prepare() {
        if (engine != null) return
        val attempt = ++generation
        try {
            engine = TextToSpeech(app) { result ->
                main.post {
                    if (attempt == generation) {
                        clearInitializationTimeout()
                        val current = engine
                        ready = if (result != TextToSpeech.SUCCESS || current == null) false
                        else runCatching {
                            val candidates = current.voices.orEmpty()
                                .filter { it.locale.language == "ar" && !it.isNetworkConnectionRequired &&
                                    "notInstalled" !in it.features.orEmpty() }
                                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }
                                    .thenBy { it.latency }.thenBy { it.name })
                            LocalVoiceSelection.activate(candidates) { voice ->
                                current.setVoice(voice) == TextToSpeech.SUCCESS &&
                                    current.voice?.let { it.locale.language == "ar" && !it.isNetworkConnectionRequired &&
                                        "notInstalled" !in it.features.orEmpty() } == true
                            }
                        }.getOrDefault(false)
                        if (ready) availability(true) else stop()
                    }
                }
            }
            val deadline = Runnable { if (attempt == generation && !ready) stop() }
            initializationTimeout = deadline
            if (!main.postDelayed(deadline, 5_000L)) stop()
        } catch (_: RuntimeException) { stop() }
    }

    fun speak(cue: SpeechCue): Boolean = speakText(app.getString(phrase(cue)))

    fun speakMetrics(metrics: com.najim.android.auth.SessionMetrics, legacy: Boolean): Boolean =
        speakText(SessionSpeech.summary(metrics, legacy), metrics = true)

    fun silenceMetrics() {
        if (metricsSpeech) silence()
    }

    fun silence() {
        metricsSpeech = false
        engine?.let { runCatching { it.stop() } }
    }

    private fun speakText(text: String, metrics: Boolean = false): Boolean {
        val current = engine ?: return false
        if (!ready) return false
        return runCatching {
            val voice = current.voice
            if (voice == null || voice.locale.language != "ar" || voice.isNetworkConnectionRequired ||
                "notInstalled" in voice.features.orEmpty()) false
            else {
                val accepted = current.speak(text, TextToSpeech.QUEUE_FLUSH, null,
                    if (metrics) "najim-session-metrics" else "najim-public-guidance") == TextToSpeech.SUCCESS
                if (accepted) metricsSpeech = metrics
                accepted
            }
        }.getOrDefault(false)
    }

    fun stop() {
        generation++
        clearInitializationTimeout()
        ready = false
        metricsSpeech = false
        val old = engine
        engine = null
        if (old != null) {
            runCatching { old.stop() }
            runCatching { old.shutdown() }
        }
        availability(false)
    }

    private fun phrase(cue: SpeechCue): Int = when (cue) {
        SpeechCue.LOGIN_CONFIRMED -> R.string.speech_login_confirmed
        SpeechCue.LOGIN_CAUTION -> R.string.speech_login_caution
        SpeechCue.LOGIN_FAILED -> R.string.speech_login_failed
        SpeechCue.LOGIN_LEGACY -> R.string.speech_login_legacy
        SpeechCue.LOGIN_EXISTING -> R.string.speech_login_existing
        SpeechCue.LOGIN_UNVERIFIED -> R.string.speech_login_unverified
        SpeechCue.LOGIN_INPUT -> R.string.speech_login_input
        SpeechCue.LOGIN_DATA_LIMIT -> R.string.speech_login_data_limit
        SpeechCue.LOGIN_TIME_LIMIT -> R.string.speech_login_time_limit
        SpeechCue.LOGIN_EXPIRED -> R.string.speech_login_expired
        SpeechCue.LOGIN_RADIUS -> R.string.speech_login_radius
        SpeechCue.LOGIN_NETWORK -> R.string.speech_login_network
        SpeechCue.LOGIN_SESSION_LIMIT -> R.string.speech_login_session_limit
        SpeechCue.LOGIN_PROFILE -> R.string.speech_login_profile
        SpeechCue.LOGOUT_CONFIRMED -> R.string.speech_logout_confirmed
        SpeechCue.LOGOUT_CAUTION -> R.string.speech_logout_caution
        SpeechCue.LOGOUT_FAILED -> R.string.speech_logout_failed
        SpeechCue.LOGOUT_LEGACY -> R.string.speech_logout_legacy
        SpeechCue.LOGOUT_ALREADY_OUT -> R.string.speech_logout_already_out
        SpeechCue.LOGOUT_STILL_ACTIVE -> R.string.speech_logout_still_active
        SpeechCue.SCAN_ACCEPTED -> R.string.speech_scan_accepted
    }
}

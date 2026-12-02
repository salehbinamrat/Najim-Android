package com.najim.android.feedback

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/** Main-thread local, brief non-verbal sounds. No audio focus or volume changes.
 * Release the native tone resource after playback, even if the screen stays open.
 */
internal class AndroidTonePlayer {
    private val main = Handler(Looper.getMainLooper())
    private var player: ToneGenerator? = null
    private var release: Runnable? = null
    private var generation = 0L

    private fun cancelRelease() {
        release?.let(main::removeCallbacks)
        release = null
    }

    fun play(cue: FeedbackCue) {
        cancelRelease()
        val current = ++generation
        try {
            val generator = player ?: ToneGenerator(AudioManager.STREAM_MUSIC, 35).also { player = it }
            val tone = when (cue) {
                FeedbackCue.CONFIRMED -> ToneGenerator.TONE_PROP_ACK
                FeedbackCue.CAUTION -> ToneGenerator.TONE_PROP_BEEP2
                FeedbackCue.FAILED -> ToneGenerator.TONE_PROP_NACK
                FeedbackCue.SCAN_ACCEPTED -> ToneGenerator.TONE_PROP_BEEP
            }
            generator.stopTone()
            if (!generator.startTone(tone, 180)) {
                stop()
                return
            }
            // Give the 180ms tone a short drain margin. A stale release must
            // never interrupt a later tone or release a replacement generator.
            val task = Runnable {
                if (generation == current && player === generator) stop()
            }
            release = task
            if (!main.postDelayed(task, 300L)) stop()
        } catch (_: RuntimeException) { stop() }
    }

    fun stop() {
        generation++
        cancelRelease()
        val generator = player
        player = null
        if (generator != null) {
            try { generator.stopTone() } catch (_: RuntimeException) {}
            try { generator.release() } catch (_: RuntimeException) {}
        }
    }
}

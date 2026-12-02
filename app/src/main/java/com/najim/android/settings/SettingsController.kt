package com.najim.android.settings

import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/** Non-sensitive preference persistence. Implementations are used only on the worker. */
internal interface SettingsStore {
    fun read(): AppearanceMode
    fun write(mode: AppearanceMode): Boolean
    fun readFeedbackEnabled(): Boolean
    fun writeFeedbackEnabled(enabled: Boolean): Boolean
    fun readSpeechEnabled(): Boolean
    fun writeSpeechEnabled(enabled: Boolean): Boolean
}

/** Immutable, credential-free UI state. Effective audio permission fails silent. */
internal data class SettingsState(
    val appearance: AppearanceMode = AppearanceMode.SYSTEM,
    val appearanceReady: Boolean = false,
    val appearanceSaving: Boolean = false,
    val appearanceFailed: Boolean = false,
    val feedbackEnabled: Boolean = false,
    val feedbackReady: Boolean = false,
    val feedbackSaving: Boolean = false,
    val feedbackFailed: Boolean = false,
    val speechEnabled: Boolean = false,
    val speechSaving: Boolean = false,
    val speechFailed: Boolean = false,
    val audioAllowed: Boolean = false
) {
    val automaticSpeech: Boolean
        get() = speechEnabled && !speechFailed && !speechSaving
}

/** Owner-thread state holder. Worker executes I/O; dispatch returns to the owner.
 * It does not own an Activity, audio engine, network handle or credential.
 */
internal class SettingsController(
    private val store: SettingsStore,
    private val worker: Executor,
    private val dispatch: ((() -> Unit) -> Unit),
    private val publish: (SettingsState) -> Unit
) {
    private var state = SettingsState()
    @Volatile private var disposed = false
    private var loading = false

    fun load() {
        if (disposed || loading || state.appearanceReady) return
        loading = true
        execute({
            val appearance = runCatching { store.read() }
            val feedback = runCatching { store.readFeedbackEnabled() }
            val speech = runCatching { store.readSpeechEnabled() }
            SettingsState(
                appearance = appearance.getOrDefault(AppearanceMode.SYSTEM),
                appearanceReady = true, appearanceFailed = appearance.isFailure,
                feedbackEnabled = feedback.getOrDefault(false), feedbackReady = true,
                feedbackFailed = feedback.isFailure,
                speechEnabled = speech.getOrDefault(false), speechFailed = speech.isFailure,
                audioAllowed = feedback.getOrDefault(false) && feedback.isSuccess
            )
        }, { SettingsState(appearanceReady = true, appearanceFailed = true,
            feedbackReady = true, feedbackFailed = true, speechFailed = true) }, skipDisposedRead = true) {
            loading = false
            set(it)
        }
    }

    fun changeAppearance(mode: AppearanceMode) {
        if (disposed || !state.appearanceReady || state.appearanceSaving ||
            (mode == state.appearance && !state.appearanceFailed)) return
        set(state.copy(appearanceSaving = true, appearanceFailed = false))
        write({ store.write(mode) }) { saved ->
            set(state.copy(appearance = if (saved) mode else state.appearance,
                appearanceSaving = false, appearanceFailed = !saved))
        }
    }

    fun changeFeedback(enabled: Boolean) {
        if (disposed || !state.feedbackReady || state.feedbackSaving || state.speechSaving ||
            (enabled == state.feedbackEnabled && !state.feedbackFailed)) return
        set(state.copy(feedbackSaving = true, feedbackFailed = false,
            audioAllowed = state.audioAllowed && enabled))
        write({ store.writeFeedbackEnabled(enabled) }) { saved ->
            set(state.copy(feedbackEnabled = if (saved) enabled else state.feedbackEnabled,
                feedbackSaving = false, feedbackFailed = !saved,
                audioAllowed = saved && enabled))
        }
    }

    fun changeSpeech(enabled: Boolean) {
        if (disposed || !state.feedbackReady || !state.audioAllowed ||
            state.feedbackSaving || state.speechSaving ||
            (enabled == state.speechEnabled && !state.speechFailed)) return
        set(state.copy(speechSaving = true, speechFailed = false))
        write({ store.writeSpeechEnabled(enabled) }) { saved ->
            set(state.copy(speechEnabled = if (saved) enabled else state.speechEnabled,
                speechSaving = false, speechFailed = !saved))
        }
    }

    private fun write(work: () -> Boolean, complete: (Boolean) -> Unit) =
        execute({ runCatching(work).getOrDefault(false) }, { false }, complete = complete)

    private fun <T> execute(work: () -> T, rejected: () -> T,
                            skipDisposedRead: Boolean = false, complete: (T) -> Unit) {
        try {
            worker.execute task@{
                // Obsolete startup reads need no I/O. Accepted writes retain FIFO
                // ordering across Activity recreation and are never retried here.
                if (skipDisposedRead && disposed) return@task
                val result = work()
                dispatch { if (!disposed) complete(result) }
            }
        } catch (_: RejectedExecutionException) {
            if (!disposed) complete(rejected())
        }
    }

    private fun set(next: SettingsState) {
        state = next
        publish(next)
    }

    /** Already-started preference writes may finish; never publish to a destroyed owner. */
    fun dispose() { disposed = true }
}

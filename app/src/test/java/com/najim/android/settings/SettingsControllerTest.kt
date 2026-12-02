package com.najim.android.settings

import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import org.junit.Assert.*
import org.junit.Test

class SettingsControllerTest {
    private class Store : SettingsStore {
        var mode = AppearanceMode.DARK
        var feedback = true
        var speech = true
        var failRead = false
        var failWrite = false
        var writes = 0
        override fun read(): AppearanceMode { check(!failRead); return mode }
        override fun readFeedbackEnabled(): Boolean { check(!failRead); return feedback }
        override fun readSpeechEnabled(): Boolean { check(!failRead); return speech }
        override fun write(mode: AppearanceMode): Boolean {
            writes++
            if (failWrite) return false
            this.mode = mode
            return true
        }
        override fun writeFeedbackEnabled(enabled: Boolean): Boolean {
            writes++
            if (failWrite) return false
            feedback = enabled
            return true
        }
        override fun writeSpeechEnabled(enabled: Boolean): Boolean {
            writes++
            if (failWrite) return false
            speech = enabled
            return true
        }
    }

    private class Fixture {
        val store = Store()
        val work = ArrayDeque<Runnable>()
        val callbacks = ArrayDeque<() -> Unit>()
        var state = SettingsState()
        val controller = SettingsController(store, Executor { work.addLast(it) },
            { callbacks.addLast(it) }, { state = it })
        fun finish() { work.removeFirst().run(); callbacks.removeFirst().invoke() }
        fun load() { controller.load(); finish() }
    }

    @Test fun loadPublishesOneImmutableSnapshotOnOwner() {
        val f = Fixture()
        f.controller.load()
        f.controller.load()
        assertEquals(1, f.work.size)
        assertFalse(f.state.appearanceReady)
        f.work.removeFirst().run()
        assertFalse(f.state.appearanceReady)
        f.callbacks.removeFirst().invoke()
        assertEquals(AppearanceMode.DARK, f.state.appearance)
        assertTrue(f.state.feedbackReady)
        assertTrue(f.state.audioAllowed)
        assertTrue(f.state.automaticSpeech)
    }

    @Test fun appearanceAndAudioWritesMergeWithoutLosingOtherFields() {
        val f = Fixture()
        f.load()
        f.controller.changeAppearance(AppearanceMode.LIGHT)
        f.controller.changeFeedback(false)
        assertFalse(f.state.audioAllowed)
        assertTrue(f.state.appearanceSaving)
        f.finish()
        assertEquals(AppearanceMode.LIGHT, f.state.appearance)
        assertTrue(f.state.feedbackSaving)
        f.finish()
        assertFalse(f.state.feedbackEnabled)
        assertFalse(f.state.audioAllowed)
        assertEquals(AppearanceMode.LIGHT, f.state.appearance)
    }

    @Test fun failedDisableRemainsSilentUntilSuccessfulExplicitRetry() {
        val f = Fixture()
        f.load()
        f.store.failWrite = true
        f.controller.changeFeedback(false)
        assertFalse(f.state.audioAllowed)
        f.finish()
        assertTrue(f.state.feedbackFailed)
        assertTrue(f.state.feedbackEnabled)
        assertFalse(f.state.audioAllowed)
        f.store.failWrite = false
        f.controller.changeFeedback(true)
        f.finish()
        assertTrue(f.state.audioAllowed)
        assertFalse(f.state.feedbackFailed)
    }

    @Test fun speechChangeBlocksOtherAudioMutationAndFailsSilentForSpeech() {
        val f = Fixture()
        f.load()
        f.store.failWrite = true
        f.controller.changeSpeech(false)
        f.controller.changeFeedback(false)
        assertEquals(1, f.work.size)
        assertFalse(f.state.automaticSpeech)
        f.finish()
        assertTrue(f.state.speechFailed)
        assertFalse(f.state.automaticSpeech)
        assertTrue(f.state.audioAllowed)
    }

    @Test fun failedLoadUsesSafeDefaults() {
        val f = Fixture()
        f.store.failRead = true
        f.load()
        assertEquals(AppearanceMode.SYSTEM, f.state.appearance)
        assertTrue(f.state.appearanceFailed)
        assertTrue(f.state.feedbackFailed)
        assertTrue(f.state.speechFailed)
        assertFalse(f.state.audioAllowed)
    }

    @Test fun rejectedWorkerClearsLoadingAndSavingStates() {
        val store = Store()
        var state = SettingsState()
        var reject = false
        val controller = SettingsController(store, Executor {
            if (reject) throw RejectedExecutionException()
            it.run()
        }, { it() }, { state = it })
        controller.load()
        reject = true
        controller.changeAppearance(AppearanceMode.LIGHT)
        assertFalse(state.appearanceSaving)
        assertTrue(state.appearanceFailed)
        controller.changeFeedback(false)
        assertFalse(state.feedbackSaving)
        assertFalse(state.audioAllowed)
        assertTrue(state.feedbackFailed)
        var failedLoad = SettingsState()
        SettingsController(store, Executor { throw RejectedExecutionException() },
            { it() }, { failedLoad = it }).load()
        assertTrue(failedLoad.feedbackReady)
        assertTrue(failedLoad.feedbackFailed)
        assertFalse(failedLoad.audioAllowed)
    }

    @Test fun disposeSuppressesLatePublicationAndNewCommands() {
        val f = Fixture()
        f.load()
        f.controller.changeAppearance(AppearanceMode.LIGHT)
        f.work.removeFirst().run()
        val before = f.state
        f.controller.dispose()
        f.callbacks.removeFirst().invoke()
        f.controller.changeFeedback(false)
        assertSame(before, f.state)
        assertTrue(f.work.isEmpty())
    }

    @Test fun disposedQueuedStartupReadIsSkippedButAcceptedWriteStillFinishes() {
        val store = Store()
        val work = ArrayDeque<Runnable>()
        val callbacks = ArrayDeque<() -> Unit>()
        val first = SettingsController(store, Executor { work.addLast(it) },
            { callbacks.addLast(it) }, { error("disposed read must not publish") })
        first.load()
        first.dispose()
        work.removeFirst().run()
        assertTrue(callbacks.isEmpty())
        val second = SettingsController(store, Executor { work.addLast(it) },
            { callbacks.addLast(it) }, { })
        second.load()
        work.removeFirst().run()
        callbacks.removeFirst().invoke()
        second.changeAppearance(AppearanceMode.LIGHT)
        second.dispose()
        work.removeFirst().run()
        assertEquals(AppearanceMode.LIGHT, store.mode)
        callbacks.removeFirst().invoke()
    }
}

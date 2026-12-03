package com.najim.android.feedback

import org.junit.Assert.*
import org.junit.Test

class LocalVoiceSelectionTest {
    @Test fun rejectsFirstThenActivatesNextAndStops() {
        val tried = mutableListOf<String>()
        assertTrue(LocalVoiceSelection.activate(listOf("a", "b", "c")) {
            tried.add(it)
            it == "b"
        })
        assertEquals(listOf("a", "b"), tried)
    }

    @Test fun providerExceptionDoesNotBlockNextEligibleVoice() {
        assertTrue(LocalVoiceSelection.activate(listOf(1, 2)) {
            if (it == 1) error("activation failed")
            true
        })
    }

    @Test fun emptyOrAllRejectedNeverReportReady() {
        assertFalse(LocalVoiceSelection.activate(emptyList<String>()) { error("unexpected") })
        assertFalse(LocalVoiceSelection.activate(listOf(1, 2)) { false })
    }
}

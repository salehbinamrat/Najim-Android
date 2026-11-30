package com.najim.android.ocr

import org.junit.Assert.*
import org.junit.Test

class PickerRequestGateTest {
    @Test fun oneOutstandingPickerUntilCallback() {
        val gate = PickerRequestGate()
        assertTrue(gate.begin())
        assertFalse(gate.begin())
        assertTrue(gate.complete())
        assertTrue(gate.begin())
    }

    @Test fun cancelledPickerCannotBeReplacedBeforeCallback() {
        val gate = PickerRequestGate()
        assertTrue(gate.begin())
        gate.invalidate()
        assertFalse(gate.begin())
        assertFalse(gate.complete())
        assertTrue(gate.begin())
        assertTrue(gate.complete())
    }

    @Test fun unexpectedOrRepeatedCallbacksDoNotAuthorizeWork() {
        val gate = PickerRequestGate()
        assertFalse(gate.complete())
        assertTrue(gate.begin())
        assertTrue(gate.complete())
        assertFalse(gate.complete())
    }

    @Test fun invalidationWithoutPendingRequestDoesNotPoisonNextPicker() {
        val gate = PickerRequestGate()
        gate.invalidate()
        assertFalse(gate.complete())
        assertTrue(gate.begin())
        assertTrue(gate.complete())
    }
}

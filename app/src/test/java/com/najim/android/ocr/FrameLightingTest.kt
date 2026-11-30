package com.najim.android.ocr

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class FrameLightingTest {
    private fun uniform(value: Int) = ByteBuffer.wrap(ByteArray(144) { value.toByte() })
    private fun check(value: Int) = FrameLightingPolicy.evaluate(uniform(value), 12, 12, 12, 1)

    @Test fun onlyExtremeUniformSamplesAreRejected() {
        assertEquals(FrameLighting.TOO_DARK, check(0))
        assertEquals(FrameLighting.TOO_DARK, check(24))
        assertEquals(FrameLighting.USABLE, check(25))
        assertEquals(FrameLighting.USABLE, check(128))
        assertEquals(FrameLighting.USABLE, check(234))
        assertEquals(FrameLighting.TOO_BRIGHT, check(235))
        assertEquals(FrameLighting.TOO_BRIGHT, check(255))
    }

    @Test fun mixedDarkAndBrightIsNotRejected() {
        val buffer = uniform(0)
        buffer.put(143, 255.toByte())
        assertEquals(FrameLighting.USABLE, FrameLightingPolicy.evaluate(buffer, 12, 12, 12, 1))
    }

    @Test fun paddedRowsAndPixelStrideKeepBufferPosition() {
        val buffer = ByteBuffer.allocate(400)
        buffer.position(5)
        for (y in 0 until 12) for (x in 0 until 12)
            buffer.put(5 + y * 30 + x * 2, 240.toByte())
        assertEquals(FrameLighting.TOO_BRIGHT, FrameLightingPolicy.evaluate(buffer, 12, 12, 30, 2))
        assertEquals(5, buffer.position())
        assertEquals(400, buffer.limit())
    }

    @Test fun malformedLayoutsNeverReadOutsideBuffer() {
        val buffer = uniform(0)
        for ((row, pixel) in listOf(0 to 1, 12 to 0, 11 to 1, 12 to 2, Int.MAX_VALUE to 1))
            assertEquals(FrameLighting.UNKNOWN, FrameLightingPolicy.evaluate(buffer, 12, 12, row, pixel))
        assertEquals(FrameLighting.UNKNOWN, FrameLightingPolicy.evaluate(buffer, 11, 12, 12, 1))
        assertEquals(FrameLighting.UNKNOWN, FrameLightingPolicy.evaluate(buffer, Int.MAX_VALUE, 12, 12, 1))
        buffer.limit(143)
        assertEquals(FrameLighting.UNKNOWN, FrameLightingPolicy.evaluate(buffer, 12, 12, 12, 1))
    }

    @Test fun directReadOnlyBufferIsSupportedWithoutMutation() {
        val direct = ByteBuffer.allocateDirect(144)
        for (i in 0 until 144) direct.put(i, 16.toByte())
        val readOnly = direct.asReadOnlyBuffer()
        assertEquals(FrameLighting.TOO_DARK, FrameLightingPolicy.evaluate(readOnly, 12, 12, 12, 1))
        assertEquals(0, readOnly.position())
    }
}

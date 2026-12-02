package com.najim.android.storage

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.*
import org.junit.Test

class VaultEnvelopeReaderTest {
    @Test fun acceptsExactLengthIncludingMaximumBound() {
        val bytes = ByteArray(VaultLimits.MAX_ENVELOPE) { (it % 251).toByte() }
        assertArrayEquals(bytes, VaultEnvelopeReader.read(ByteArrayInputStream(bytes), bytes.size.toLong()))
        assertArrayEquals(ByteArray(0), VaultEnvelopeReader.read(ByteArrayInputStream(ByteArray(0)), 0L))
    }

    @Test fun supportsPartialReadsWithoutExtraBuffer() {
        val bytes = ByteArray(73) { it.toByte() }
        val source = object : ByteArrayInputStream(bytes) {
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, 3))
        }
        assertArrayEquals(bytes, VaultEnvelopeReader.read(source, bytes.size.toLong()))
    }

    @Test fun invalidLengthsRejectedBeforeReadingOrAllocation() {
        val source = object : InputStream() {
            override fun read(): Int = error("must not read")
        }
        for (size in listOf(-1L, VaultLimits.MAX_ENVELOPE.toLong() + 1, Long.MAX_VALUE))
            assertThrows(IOException::class.java) { VaultEnvelopeReader.read(source, size) }
    }

    @Test fun rejectsTruncatedAndGrownFile() {
        val bytes = byteArrayOf(1, 2, 3)
        for (size in listOf(0L, 2L, 4L))
            assertThrows(IOException::class.java) {
                VaultEnvelopeReader.read(ByteArrayInputStream(bytes), size)
            }
    }

    @Test fun zeroProgressCannotSpin() {
        val source = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        assertThrows(IOException::class.java) { VaultEnvelopeReader.read(source, 1L) }
    }
}

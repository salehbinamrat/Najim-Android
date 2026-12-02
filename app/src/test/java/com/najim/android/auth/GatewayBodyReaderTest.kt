package com.najim.android.auth

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class GatewayBodyReaderTest {
    private val limit = GatewayTransport.MAX_RESPONSE_BYTES

    @Test fun preservesExactBytesAcrossAllGrowthBoundaries() {
        for (size in listOf(0, 1, 4095, 4096, 4097, 8192, 8193, 16384, 32768, limit - 1, limit)) {
            val expected = ByteArray(size) { (it % 251).toByte() }
            assertArrayEquals(expected, GatewayBodyReader.read(ByteArrayInputStream(expected), limit) {})
        }
    }

    @Test fun shortReadsPreserveOrderWithoutTrustingAvailable() {
        val expected = ByteArray(10001) { (it % 253).toByte() }
        val stream = object : ByteArrayInputStream(expected) {
            override fun available() = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, 17))
        }
        assertArrayEquals(expected, GatewayBodyReader.read(stream, limit) {})
    }

    @Test fun oversizeStopsAfterSingleAdditionalByte() {
        val stream = ByteArrayInputStream(ByteArray(limit + 100))
        assertNull(GatewayBodyReader.read(stream, limit) {})
        assertEquals(99, stream.available())
    }

    @Test fun cancellationClearsPartialBufferAndStopsFurtherReads() {
        var observed: ByteArray? = null
        var checks = 0
        var reads = 0
        val stream = object : ByteArrayInputStream(byteArrayOf(7, 8, 9)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                observed = b
                reads++
                return super.read(b, off, len)
            }
        }
        assertThrows(IOException::class.java) {
            GatewayBodyReader.read(stream, limit) {
                if (++checks == 2) throw IOException("cancelled")
            }
        }
        assertEquals(1, reads)
        assertTrue(requireNotNull(observed).all { it == 0.toByte() })
    }

    @Test fun zeroProgressAndImpossibleReadCountAreRejected() {
        for (invalid in listOf(0, -2, 4097)) {
            val stream = object : ByteArrayInputStream(byteArrayOf(1)) {
                override fun read(b: ByteArray, off: Int, len: Int): Int = invalid
            }
            assertThrows(IOException::class.java) { GatewayBodyReader.read(stream, limit) {} }
        }
    }

    @Test fun discardedGrowthBuffersAreClearedAndChunkSizeIsBounded() {
        val expected = ByteArray(limit) { 7 }
        val buffers = mutableListOf<ByteArray>()
        val stream = object : ByteArrayInputStream(expected) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                assertTrue(len <= 4096)
                if (buffers.none { it === b }) buffers.add(b)
                return super.read(b, off, len)
            }
        }
        val result = requireNotNull(GatewayBodyReader.read(stream, limit) {})
        assertArrayEquals(expected, result)
        assertTrue(buffers.any { it === result })
        assertTrue(buffers.filterNot { it === result }.all { array -> array.all { it == 0.toByte() } })
    }
}

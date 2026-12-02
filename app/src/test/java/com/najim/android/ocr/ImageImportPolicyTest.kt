package com.najim.android.ocr

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ImageImportPolicyTest {
    @Test fun exactLimitAccepted() = assertArrayEquals(byteArrayOf(1, 2, 3),
        ImageImportPolicy.readBounded(ByteArrayInputStream(byteArrayOf(1, 2, 3)), 3))
    @Test fun oversizedRejectedNotTruncated() = assertNull(
        ImageImportPolicy.readBounded(ByteArrayInputStream(ByteArray(5)), 4))
    @Test fun emptyRejected() = assertNull(ImageImportPolicy.readBounded(ByteArrayInputStream(ByteArray(0))))
    @Test fun stalledReadFails() {
        val stream = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        assertThrows(IOException::class.java) { ImageImportPolicy.readBounded(stream) }
    }
    @Test fun smallImageUnchanged() = assertEquals(1, ImageImportPolicy.sampleSize(1280, 720))
    @Test fun largeImageSampled() = assertEquals(4, ImageImportPolicy.sampleSize(4000, 3000))
    @Test fun panoramaBounded() = assertEquals(8, ImageImportPolicy.sampleSize(16000, 200))
    @Test fun invalidOrHugeDimensionsRejected() {
        for ((w,h) in listOf(0 to 100, -1 to 50, Int.MAX_VALUE to 100, 20000 to 20000))
            assertNull(ImageImportPolicy.sampleSize(w,h))
    }
    @Test fun oddSizesUseCeilingBound() = assertEquals(2, ImageImportPolicy.sampleSize(1921, 1081))
    @Test fun exifRotations() {
        assertEquals(0, ImageImportPolicy.rotation(1))
        assertEquals(90, ImageImportPolicy.rotation(6))
        assertEquals(180, ImageImportPolicy.rotation(3))
        assertEquals(270, ImageImportPolicy.rotation(8))
    }
    @Test fun mirroredAndInvalidExifRejected() {
        for (value in listOf(2,4,5,7,9,-1)) assertNull(ImageImportPolicy.rotation(value))
    }
    @Test fun cancelledBeforeReadingDoesNotTouchProvider() {
        val stream = object : InputStream() {
            override fun read(): Int = error("must not read")
        }
        assertNull(ImageImportPolicy.readBounded(stream, cancelled = { true }))
    }

    @Test fun cancelledDuringReadDoesNotReturnPartialImage() {
        var cancelled = false
        var reads = 0
        val stream = object : InputStream() {
            override fun read(): Int = error("unexpected single-byte read")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reads++
                b[off] = 1
                cancelled = true
                return 1
            }
        }
        assertNull(ImageImportPolicy.readBounded(stream, cancelled = { cancelled }))
        assertEquals(1, reads)
    }

    @Test fun cancellationAtEofDiscardsCompletedInput() {
        var cancelled = false
        val stream = object : InputStream() {
            override fun read(): Int = -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                cancelled = true
                return -1
            }
        }
        assertNull(ImageImportPolicy.readBounded(stream, cancelled = { cancelled }))
    }

    @Test fun exactBytesAcrossGrowthBoundariesAndNonPowerOfTwoLimit() {
        for (size in listOf(1, 8191, 8192, 8193, 16384, 16385, 20003)) {
            val expected = ByteArray(size) { (it % 251).toByte() }
            assertArrayEquals(expected, ImageImportPolicy.readBounded(ByteArrayInputStream(expected), 20003))
        }
    }

    @Test fun shortReadsIgnoreAvailableAndPreserveBytes() {
        val expected = ByteArray(17001) { (it % 253).toByte() }
        val stream = object : ByteArrayInputStream(expected) {
            override fun available() = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, 13))
        }
        assertArrayEquals(expected, ImageImportPolicy.readBounded(stream))
    }

    @Test fun oversizedImageConsumesOnlyOneByteBeyondLimit() {
        val stream = ByteArrayInputStream(ByteArray(16384 + 100))
        assertNull(ImageImportPolicy.readBounded(stream, 16384))
        assertEquals(99, stream.available())
    }

    @Test fun abandonedBuffersAreClearedAndReadSizeRemainsBounded() {
        val expected = ByteArray(32768) { 7 }
        val buffers = mutableListOf<ByteArray>()
        val stream = object : ByteArrayInputStream(expected) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                assertTrue(len <= 8192)
                if (buffers.none { it === b }) buffers.add(b)
                return super.read(b, off, len)
            }
        }
        val result = requireNotNull(ImageImportPolicy.readBounded(stream))
        assertArrayEquals(expected, result)
        assertTrue(buffers.any { it === result })
        assertTrue(buffers.filterNot { it === result }.all { bytes -> bytes.all { it == 0.toByte() } })
    }

    @Test fun cancelledProbeClearsAllPartialImageBytes() {
        var cancelled = false
        val buffers = mutableListOf<ByteArray>()
        val stream = object : ByteArrayInputStream(ByteArray(8193) { 9 }) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                buffers.add(b)
                val result = super.read(b, off, len)
                if (len == 1) cancelled = true
                return result
            }
        }
        assertNull(ImageImportPolicy.readBounded(stream, cancelled = { cancelled }))
        assertEquals(2, buffers.size)
        assertTrue(buffers.all { bytes -> bytes.all { it == 0.toByte() } })
    }

    @Test fun impossibleReadCountsFailAndClearBuffer() {
        for (invalid in listOf(-2, 8193)) {
            var observed: ByteArray? = null
            val stream = object : InputStream() {
                override fun read(): Int = error("unexpected single byte method")
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    observed = b
                    b[off] = 9
                    return invalid
                }
            }
            assertThrows(IOException::class.java) { ImageImportPolicy.readBounded(stream) }
            assertTrue(requireNotNull(observed).all { it == 0.toByte() })
        }
    }

    @Test fun closeFailureClearsCompletedImageBuffer() {
        var observed: ByteArray? = null
        var closed = 0
        val stream = object : ByteArrayInputStream(ByteArray(8192) { 7 }) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 8192) observed = b
                return super.read(b, off, len)
            }
            override fun close() {
                closed++
                throw IOException("provider close failed")
            }
        }
        assertThrows(IOException::class.java) { ImageImportPolicy.readAndClose(stream) }
        assertEquals(1, closed)
        assertTrue(requireNotNull(observed).all { it == 0.toByte() })
    }

    @Test fun cancellationDuringCloseClearsCompletedImageBuffer() {
        var observed: ByteArray? = null
        var cancelled = false
        val stream = object : ByteArrayInputStream(ByteArray(8192) { 9 }) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 8192) observed = b
                return super.read(b, off, len)
            }
            override fun close() { cancelled = true }
        }
        assertNull(ImageImportPolicy.readAndClose(stream, cancelled = { cancelled }))
        assertTrue(requireNotNull(observed).all { it == 0.toByte() })
    }

    @Test fun successfulCloseTransfersUnmodifiedImageAndClosesExactlyOnce() {
        val expected = ByteArray(8192) { 3 }
        var closed = 0
        val stream = object : ByteArrayInputStream(expected) {
            override fun close() { closed++ }
        }
        assertArrayEquals(expected, ImageImportPolicy.readAndClose(stream))
        assertEquals(1, closed)
    }

    @Test fun readFailureStillClosesProviderExactlyOnce() {
        var closed = 0
        val stream = object : InputStream() {
            override fun read(): Int = throw IOException("provider read failed")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("provider read failed")
            override fun close() { closed++ }
        }
        assertThrows(IOException::class.java) { ImageImportPolicy.readAndClose(stream) }
        assertEquals(1, closed)
    }
}

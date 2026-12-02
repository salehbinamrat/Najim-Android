package com.najim.android.ocr

import java.io.InputStream
import java.io.IOException

internal object ImageImportPolicy {
    const val MAX_BYTES = 12 * 1024 * 1024
    const val MAX_PIXELS = 2_073_600L
    const val MAX_SIDE = 2048
    private const val MAX_SOURCE_PIXELS = 100_000_000L

    /** Caller closes the stream. Reject rather than truncate an oversized input.
     * Do not trust provider lengths. Read directly into a bounded growing buffer;
     * clear discarded buffers on growth, cancellation and failure (best effort).
     */
    fun readBounded(stream: InputStream, limit: Int = MAX_BYTES, cancelled: () -> Boolean = { false }): ByteArray? {
        require(limit in 1..MAX_BYTES)
        if (cancelled()) return null
        val chunk = 8192
        var buffer = ByteArray(minOf(chunk, limit))
        val probe = ByteArray(1)
        var size = 0
        var handedOff = false
        try {
            while (true) {
                if (cancelled()) return null
                if (size == buffer.size) {
                    // Confirm EOF before allocating a larger array.
                    val count = stream.read(probe, 0, 1)
                    if (cancelled()) return null
                    if (count == -1) {
                        handedOff = true
                        return buffer
                    }
                    if (count != 1) throw IOException("Invalid image stream read")
                    if (size == limit) return null
                    val previous = buffer
                    buffer = previous.copyOf(minOf(limit, previous.size * 2))
                    previous.fill(0)
                    buffer[size++] = probe[0]
                    probe.fill(0)
                } else {
                    val requested = minOf(chunk, buffer.size - size)
                    val count = stream.read(buffer, size, requested)
                    if (cancelled()) return null
                    if (count == -1) return if (size == 0) null else buffer.copyOf(size)
                    if (count !in 1..requested) throw IOException("Invalid image stream read")
                    size += count
                }
            }
        } finally {
            if (!handedOff) buffer.fill(0)
            probe.fill(0)
        }
    }

    /** Own and close the provider stream before transferring the image bytes.
     * A close failure or cancellation after EOF must not abandon a completed buffer.
     */
    fun readAndClose(stream: InputStream, limit: Int = MAX_BYTES,
                     cancelled: () -> Boolean = { false }): ByteArray? {
        var bytes: ByteArray? = null
        var transferred = false
        try {
            stream.use { bytes = readBounded(it, limit, cancelled) }
            if (cancelled()) return null
            transferred = true
            return bytes
        } finally {
            if (!transferred) bytes?.fill(0)
        }
    }

    /** Power-of-two sample size with conservative ceiling dimensions. */
    fun sampleSize(width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0 || width > 20_000 || height > 20_000 ||
            width.toLong() * height > MAX_SOURCE_PIXELS) return null
        var sample = 1
        while (true) {
            val w = (width + sample - 1) / sample
            val h = (height + sample - 1) / sample
            if (w <= MAX_SIDE && h <= MAX_SIDE && w.toLong() * h <= MAX_PIXELS) return sample
            sample *= 2
        }
    }

    // Reject mirrored or malformed EXIF values instead of guessing a transform.
    fun rotation(orientation: Int): Int? = when (orientation) {
        0, 1 -> 0
        3 -> 180
        6 -> 90
        8 -> 270
        else -> null
    }
}

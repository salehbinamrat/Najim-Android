package com.najim.android.ocr

import java.nio.ByteBuffer

internal enum class FrameLighting { UNKNOWN, USABLE, TOO_DARK, TOO_BRIGHT }

/** Very conservative luma preflight. Sample at most 144 points without copying
 * the image, mutating its buffer, or treating ordinary low contrast as failure.
 * Unknown layout is not a reason to reject an otherwise bounded image.
 */
internal object FrameLightingPolicy {
    private const val GRID = 12
    private const val DARK = 24
    private const val BRIGHT = 235

    fun evaluate(buffer: ByteBuffer, width: Int, height: Int,
                 rowStride: Int, pixelStride: Int): FrameLighting {
        if (width < GRID || height < GRID || rowStride <= 0 || pixelStride <= 0 ||
            !ScanFramePolicy.accepts(width, height, 0)) return FrameLighting.UNKNOWN
        val rowSpan = (width - 1L) * pixelStride + 1L
        val last = (height - 1L) * rowStride + rowSpan - 1L
        val start = buffer.position().toLong()
        if (rowSpan > rowStride || last >= buffer.remaining().toLong())
            return FrameLighting.UNKNOWN
        var allDark = true
        var allBright = true
        for (y in 0 until GRID) for (x in 0 until GRID) {
            val sy = (2L * y + 1L) * height / (2 * GRID)
            val sx = (2L * x + 1L) * width / (2 * GRID)
            val index = start + sy * rowStride + sx * pixelStride
            val value = buffer.get(index.toInt()).toInt() and 255
            if (value > DARK) allDark = false
            if (value < BRIGHT) allBright = false
            if (!allDark && !allBright) return FrameLighting.USABLE
        }
        return when {
            allDark -> FrameLighting.TOO_DARK
            allBright -> FrameLighting.TOO_BRIGHT
            else -> FrameLighting.USABLE
        }
    }
}

package com.najim.android.ocr

/** Bound bitmap allocation before converting CameraX buffers. */
internal object ScanFramePolicy {
    const val MAX_PIXELS = 1920L * 1080L
    const val MAX_SIDE = 2048

    fun accepts(width: Int, height: Int, rotation: Int): Boolean =
        width in 1..MAX_SIDE && height in 1..MAX_SIDE && width.toLong() * height <= MAX_PIXELS &&
            (rotation == 0 || rotation == 90 || rotation == 180 || rotation == 270)
}

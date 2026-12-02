package com.najim.android.ui

/** Layout thresholds use available content width, not physical screen pixels.
 * Conservative heuristics; actual Arabic glyph sizing requires device validation.
 */
internal object AdaptiveLayout {
    fun sidePadding(widthDp: Float): Int = if (!widthDp.isFinite() || widthDp < 360f) 12 else 20

    private fun effectiveWidth(widthDp: Float, fontScale: Float): Float =
        if (widthDp.isFinite() && widthDp > 0f && fontScale.isFinite() && fontScale > 0f)
            widthDp / maxOf(1f, fontScale) else 0f

    fun metricColumns(widthDp: Float, fontScale: Float): Int =
        if (effectiveWidth(widthDp, fontScale) >= 304f) 2 else 1

    fun navigationColumns(widthDp: Float, fontScale: Float): Int =
        if (effectiveWidth(widthDp, fontScale) >= 344f) 4 else 2

    fun actionColumns(widthDp: Float, fontScale: Float): Int =
        if (effectiveWidth(widthDp, fontScale) >= 272f) 2 else 1
}

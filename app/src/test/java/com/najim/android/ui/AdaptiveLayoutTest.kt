package com.najim.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun compactPadding() = assertEquals(12, AdaptiveLayout.sidePadding(320f))
    @Test fun regularPadding() = assertEquals(20, AdaptiveLayout.sidePadding(360f))
    @Test fun narrowMetricAreaUsesOneColumn() = assertEquals(1, AdaptiveLayout.metricColumns(288f, 1f))
    @Test fun enoughContentWidthUsesTwoColumns() = assertEquals(2, AdaptiveLayout.metricColumns(350f, 1f))
    @Test fun largerFontSwitchesToOneColumn() = assertEquals(1, AdaptiveLayout.metricColumns(350f, 1.3f))
    @Test fun wideLayoutCanFitLargerFont() = assertEquals(2, AdaptiveLayout.metricColumns(500f, 1.5f))
    @Test fun invalidInputsFailSafe() {
        assertEquals(1, AdaptiveLayout.metricColumns(Float.NaN, 1f))
        assertEquals(1, AdaptiveLayout.metricColumns(500f, 0f))
        assertEquals(1, AdaptiveLayout.metricColumns(500f, Float.POSITIVE_INFINITY))
    }

    @Test fun navigationUsesFourColumnsOnlyWithSufficientScaledWidth() {
        assertEquals(2, AdaptiveLayout.navigationColumns(308f, 1f))
        assertEquals(2, AdaptiveLayout.navigationColumns(343f, 1f))
        assertEquals(4, AdaptiveLayout.navigationColumns(344f, 1f))
        assertEquals(2, AdaptiveLayout.navigationColumns(400f, 1.5f))
        assertEquals(4, AdaptiveLayout.navigationColumns(600f, 1.5f))
    }

    @Test fun pairedActionsStackAtNarrowWidthsOrLargeFont() {
        assertEquals(1, AdaptiveLayout.actionColumns(240f, 1f))
        assertEquals(2, AdaptiveLayout.actionColumns(272f, 1f))
        assertEquals(1, AdaptiveLayout.actionColumns(360f, 2f))
        assertEquals(2, AdaptiveLayout.actionColumns(560f, 2f))
    }

    @Test fun invalidMeasurementsUseConservativeLayout() {
        for (width in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, -1f)) {
            assertEquals(2, AdaptiveLayout.navigationColumns(width, 1f))
            assertEquals(1, AdaptiveLayout.actionColumns(width, 1f))
            assertEquals(1, AdaptiveLayout.metricColumns(width, 1f))
            assertEquals(12, AdaptiveLayout.sidePadding(width))
        }
        for (scale in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, -1f)) {
            assertEquals(2, AdaptiveLayout.navigationColumns(600f, scale))
            assertEquals(1, AdaptiveLayout.actionColumns(600f, scale))
        }
    }

    @Test fun reducedFontDoesNotForceMoreColumnsOnNarrowDevice() {
        assertEquals(2, AdaptiveLayout.navigationColumns(300f, 0.8f))
        assertEquals(1, AdaptiveLayout.actionColumns(240f, 0.8f))
        assertEquals(1, AdaptiveLayout.metricColumns(280f, 0.8f))
    }
}

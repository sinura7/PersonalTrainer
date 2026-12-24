package com.sinura.personaltrainer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TrendChartAxisTest {
    @Test
    fun axisLabelsDropATrailingZeroAndKeepATenth() {
        assertEquals("0", formatTrendAxis(0.0))
        assertEquals("12", formatTrendAxis(12.0))
        assertEquals("80.5", formatTrendAxis(80.5))
    }
}

package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityComparisonTest {
    private val baseline = CapabilityScores(
        squatDepthControl = 3,
        kneeComfortUnderLoad = 3,
        lowerBackHoldLoad = 2,
        singleLegRdlBalance = 3,
        deadHangSeconds = 20,
        coreHoldSeconds = 25,
        rptTopSetKg = 60.0,
        rptTopSetReps = 5,
    )

    @Test
    fun week12ImprovementIsMarkedImproved() {
        val week12 = baseline.copy(
            squatDepthControl = 4,
            deadHangSeconds = 35,
            rptTopSetKg = 65.0,
        )
        val result = CapabilityComparison.compare(baseline, week12)
        assertEquals(
            CapabilityDelta.IMPROVED,
            result.metrics.single { it.metric == CapabilityMetric.SQUAT_DEPTH_CONTROL }.delta,
        )
        assertEquals(
            CapabilityDelta.IMPROVED,
            result.metrics.single { it.metric == CapabilityMetric.DEAD_HANG }.delta,
        )
        assertEquals(
            CapabilityDelta.IMPROVED,
            result.metrics.single { it.metric == CapabilityMetric.RPT_TOP_SET }.delta,
        )
    }

    @Test
    fun missingWeek12LeavesDeltasMissing() {
        val result = CapabilityComparison.compare(baseline, null)
        assertTrue(result.metrics.all { it.delta == CapabilityDelta.MISSING })
        assertTrue(result.weakLinks.isEmpty())
    }

    @Test
    fun weakLinksPreferRegressionsThenLowWeek12Scores() {
        val week12 = baseline.copy(
            squatDepthControl = 2,
            kneeComfortUnderLoad = 4,
            lowerBackHoldLoad = 2,
            singleLegRdlBalance = 4,
            deadHangSeconds = 15,
            coreHoldSeconds = 40,
            rptTopSetKg = 50.0,
            rptTopSetReps = 5,
        )
        val result = CapabilityComparison.compare(baseline, week12)
        assertTrue(CapabilityMetric.SQUAT_DEPTH_CONTROL in result.weakLinks)
        assertTrue(CapabilityMetric.DEAD_HANG in result.weakLinks)
        assertTrue(CapabilityMetric.RPT_TOP_SET in result.weakLinks)
        assertEquals(CapabilityMetric.SQUAT_DEPTH_CONTROL, result.weakLinks.first())
    }
}

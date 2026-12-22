package com.sinura.personaltrainer.domain

/** The seven Week 1 vs Week 12 observable metrics. */
enum class CapabilityMetric {
    SQUAT_DEPTH_CONTROL,
    KNEE_COMFORT_UNDER_LOAD,
    LOWER_BACK_HOLD_LOAD,
    SINGLE_LEG_RDL_BALANCE,
    DEAD_HANG,
    CORE_HOLDS,
    RPT_TOP_SET,
}

data class CapabilityScores(
    val squatDepthControl: Int,
    val kneeComfortUnderLoad: Int,
    val lowerBackHoldLoad: Int,
    val singleLegRdlBalance: Int,
    val deadHangSeconds: Int,
    val coreHoldSeconds: Int,
    val rptTopSetKg: Double,
    val rptTopSetReps: Int,
) {
    fun scoreOf(metric: CapabilityMetric): Double = when (metric) {
        CapabilityMetric.SQUAT_DEPTH_CONTROL -> squatDepthControl.toDouble()
        CapabilityMetric.KNEE_COMFORT_UNDER_LOAD -> kneeComfortUnderLoad.toDouble()
        CapabilityMetric.LOWER_BACK_HOLD_LOAD -> lowerBackHoldLoad.toDouble()
        CapabilityMetric.SINGLE_LEG_RDL_BALANCE -> singleLegRdlBalance.toDouble()
        CapabilityMetric.DEAD_HANG -> deadHangSeconds.toDouble()
        CapabilityMetric.CORE_HOLDS -> coreHoldSeconds.toDouble()
        CapabilityMetric.RPT_TOP_SET -> rptVolume()
    }

    /** Load times reps, so a heavier top set with fewer reps still compares. */
    fun rptVolume(): Double = rptTopSetKg * rptTopSetReps.coerceAtLeast(0)
}

enum class CapabilityDelta {
    IMPROVED,
    HELD,
    REGRESSED,
    MISSING,
}

data class CapabilityMetricCompare(
    val metric: CapabilityMetric,
    val baseline: Double?,
    val week12: Double?,
    val delta: CapabilityDelta,
)

data class CapabilityCompareResult(
    val metrics: List<CapabilityMetricCompare>,
    val weakLinks: List<CapabilityMetric>,
)

/**
 * Week 1 baseline vs Week 12, plus Cycle 2 weak-link priorities.
 *
 * A weak link is a metric that regressed, or a Week 12 score that is
 * still at the bottom of its scale. Missing Week 12 rows are not ranked.
 */
object CapabilityComparison {
    const val SCORE_MIN = 1
    const val SCORE_MAX = 5
    const val WEAK_SCORE_CEILING = 2

    fun clampScore(value: Int): Int = value.coerceIn(SCORE_MIN, SCORE_MAX)

    fun compare(baseline: CapabilityScores?, week12: CapabilityScores?): CapabilityCompareResult {
        val metrics = CapabilityMetric.entries.map { metric ->
            val left = baseline?.scoreOf(metric)
            val right = week12?.scoreOf(metric)
            CapabilityMetricCompare(
                metric = metric,
                baseline = left,
                week12 = right,
                delta = deltaOf(left, right),
            )
        }
        return CapabilityCompareResult(
            metrics = metrics,
            weakLinks = weakLinks(week12, metrics),
        )
    }

    private fun deltaOf(baseline: Double?, week12: Double?): CapabilityDelta = when {
        baseline == null || week12 == null -> CapabilityDelta.MISSING
        week12 > baseline -> CapabilityDelta.IMPROVED
        week12 < baseline -> CapabilityDelta.REGRESSED
        else -> CapabilityDelta.HELD
    }

    private fun weakLinks(
        week12: CapabilityScores?,
        metrics: List<CapabilityMetricCompare>,
    ): List<CapabilityMetric> {
        if (week12 == null) return emptyList()
        val ranked = metrics.filter { row ->
            row.delta == CapabilityDelta.REGRESSED || isLowWeek12(row.metric, week12)
        }
        return ranked
            .sortedWith(
                compareBy<CapabilityMetricCompare> { row ->
                    if (row.delta == CapabilityDelta.REGRESSED) 0 else 1
                }.thenBy { row -> week12.scoreOf(row.metric) },
            )
            .map { it.metric }
    }

    private fun isLowWeek12(metric: CapabilityMetric, week12: CapabilityScores): Boolean =
        when (metric) {
            CapabilityMetric.SQUAT_DEPTH_CONTROL,
            CapabilityMetric.KNEE_COMFORT_UNDER_LOAD,
            CapabilityMetric.LOWER_BACK_HOLD_LOAD,
            CapabilityMetric.SINGLE_LEG_RDL_BALANCE,
            -> week12.scoreOf(metric) <= WEAK_SCORE_CEILING
            CapabilityMetric.DEAD_HANG -> week12.deadHangSeconds < 20
            CapabilityMetric.CORE_HOLDS -> week12.coreHoldSeconds < 20
            CapabilityMetric.RPT_TOP_SET -> week12.rptVolume() <= 0.0
        }
}

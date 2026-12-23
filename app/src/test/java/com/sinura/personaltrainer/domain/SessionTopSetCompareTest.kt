package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTopSetCompareTest {
    @Test
    fun heavierTopSetIsBeatAndSameTopSetIsMatched() {
        val today = listOf(
            highlight("ex-incline-bench-press", "Incline Bench Press", 80.0, 5),
            highlight("ex-dip", "Dip", 0.0, 10),
        )
        val previous = mapOf(
            "ex-incline-bench-press" to record(75.0, 5),
            "ex-dip" to record(0.0, 10),
        )
        val rows = SessionTopSetCompare.compare(
            today = today,
            previousByExercise = previous,
            imageKeys = mapOf(
                "ex-incline-bench-press" to "ex_incline_bench_press",
                "ex-dip" to "ex_dip",
            ),
        )
        assertEquals(TopSetOutcome.BEAT_LAST, rows[0].outcome)
        assertEquals("Beat", SessionTopSetCompare.outcomeLabel(rows[0].outcome))
        assertEquals(TopSetOutcome.MATCHED_LAST, rows[1].outcome)
        assertEquals("Matched", SessionTopSetCompare.outcomeLabel(rows[1].outcome))
    }

    private fun highlight(id: String, name: String, kg: Double, reps: Int) = SessionHighlight(
        exerciseId = id,
        exerciseName = name,
        topSet = record(kg, reps),
        workingSets = 3,
        volumeKg = kg * reps,
        records = emptySet(),
    )

    private fun record(kg: Double, reps: Int) = ExerciseSetRecord(
        setId = "set-$kg-$reps",
        sessionId = "session",
        weightKg = kg,
        reps = reps,
        completedAt = 1L,
    )
}

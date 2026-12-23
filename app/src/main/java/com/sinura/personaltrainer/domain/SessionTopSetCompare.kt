package com.sinura.personaltrainer.domain

enum class TopSetOutcome { BEAT_LAST, MATCHED_LAST, FIRST_HERE, BEHIND_LAST }

data class TopSetCompareRow(
    val exerciseId: String,
    val exerciseName: String,
    val imageKey: String?,
    val outcome: TopSetOutcome,
    val todayLabel: String,
    val previousLabel: String?,
)

object SessionTopSetCompare {
    fun compare(
        today: List<SessionHighlight>,
        previousByExercise: Map<String, ExerciseSetRecord?>,
        imageKeys: Map<String, String?>,
    ): List<TopSetCompareRow> = today.map { highlight ->
        val previous = previousByExercise[highlight.exerciseId]
        val todayTop = highlight.topSet
        val outcome = when {
            todayTop == null -> TopSetOutcome.FIRST_HERE
            previous == null -> TopSetOutcome.FIRST_HERE
            better(todayTop, previous) -> TopSetOutcome.BEAT_LAST
            same(todayTop, previous) -> TopSetOutcome.MATCHED_LAST
            else -> TopSetOutcome.BEHIND_LAST
        }
        TopSetCompareRow(
            exerciseId = highlight.exerciseId,
            exerciseName = highlight.exerciseName,
            imageKey = imageKeys[highlight.exerciseId],
            outcome = outcome,
            todayLabel = label(todayTop),
            previousLabel = previous?.let(::label),
        )
    }

    fun outcomeLabel(outcome: TopSetOutcome): String = when (outcome) {
        TopSetOutcome.BEAT_LAST -> "Beat"
        TopSetOutcome.MATCHED_LAST -> "Matched"
        TopSetOutcome.FIRST_HERE -> "First time here"
        TopSetOutcome.BEHIND_LAST -> "Last time was higher"
    }

    private fun better(today: ExerciseSetRecord, previous: ExerciseSetRecord): Boolean =
        today.weightKg > previous.weightKg + 1e-6 ||
            (kotlin.math.abs(today.weightKg - previous.weightKg) <= 1e-6 && today.reps > previous.reps)

    private fun same(today: ExerciseSetRecord, previous: ExerciseSetRecord): Boolean =
        kotlin.math.abs(today.weightKg - previous.weightKg) <= 1e-6 && today.reps == previous.reps

    private fun label(set: ExerciseSetRecord?): String {
        if (set == null) return "—"
        return if (set.weightKg > 0.0) "${trim(set.weightKg)} kg × ${set.reps}" else "${set.reps} reps"
    }

    private fun trim(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}

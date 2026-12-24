package com.sinura.personaltrainer.domain

/**
 * The approved onboarding preview: Allen's locked-in Kinobody 12-week
 * alternating A/B plan, named from the live catalog rather than placeholder
 * sample lifts.
 */
object OnboardingKinobodyPreview {
    const val TITLE = "Kinobody 12-week alternating A/B"
    const val WEEK_LINE =
        "Week 1 is A, B, A on Monday, Wednesday, and Friday. Week 2 flips to B, A, B."
    const val DELOAD_LINE = "Deload weeks are 4, 8, and 12."
    const val WORKOUT_A = "Workout A"
    const val WORKOUT_B = "Workout B"
    const val APPLY_CAPTION =
        "Use this plan writes the week from your answers. Plan can start this 12-week cycle."

    data class LiftLine(
        val name: String,
        val sets: Int,
        val repsLabel: String,
    )

    data class WorkoutCard(
        val title: String,
        val lifts: List<LiftLine>,
    )

    fun workouts(catalog: List<Exercise>): List<WorkoutCard> = listOf(
        WorkoutCard(WORKOUT_A, liftLines(KinobodyLongTermPlanSeed.WORKOUT_A, catalog)),
        WorkoutCard(WORKOUT_B, liftLines(KinobodyLongTermPlanSeed.WORKOUT_B, catalog)),
    )

    fun liftLines(
        specs: List<KinobodyLongTermPlanSeed.LiftSpec>,
        catalog: List<Exercise>,
    ): List<LiftLine> {
        val names = catalog.associate { it.id to it.name }
        return specs.map { spec ->
            LiftLine(
                name = names[spec.exerciseId] ?: spec.exerciseId,
                sets = spec.sets,
                repsLabel = repsLabel(spec),
            )
        }
    }

    fun repsLabel(spec: KinobodyLongTermPlanSeed.LiftSpec): String {
        val holdMin = spec.holdSecondsMin
        val holdMax = spec.holdSecondsMax
        if (holdMin != null && holdMax != null) return "$holdMin to $holdMax s"
        val rpt = spec.rpt
        if (rpt.isNotEmpty()) {
            val first = rpt.first()
            return "${first.repsMin} to ${first.repsMax}"
        }
        val min = spec.repsMin
        val max = spec.repsMax
        return when {
            min != null && max != null && min != max -> "$min to $max"
            max != null -> max.toString()
            min != null -> min.toString()
            else -> KinobodyLongTermPlanSeed.targetReps(spec).toString()
        }
    }
}

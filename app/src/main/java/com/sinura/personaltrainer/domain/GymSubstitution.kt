package com.sinura.personaltrainer.domain

/**
 * Gym equipment inventory and same-pattern swaps.
 *
 * Anytime Fitness is the primary venue. Home uses the Freak Athlete
 * Hyper Pro and a slant board. Cotrelle is always spelled Cotrelle.
 */
object GymSubstitution {
    data class Swap(
        val fromExerciseId: String,
        val toExerciseId: String,
        val fromName: String,
        val toName: String,
        val gymId: String,
        val gymName: String,
        val reason: String,
    )

    private data class PairSwap(
        val anytimeId: String,
        val anytimeName: String,
        val homeId: String,
        val homeName: String,
        val reason: String,
    )

    private val PAIRS = listOf(
        PairSwap(
            anytimeId = "ex-back-extension",
            anytimeName = "Back Extension",
            homeId = "ex-hyper-pro-45-degree-back-extension",
            homeName = "Hyper Pro 45-Degree Back Extension",
            reason = "45 degree hyperextension bench and Hyper Pro back extension",
        ),
        PairSwap(
            anytimeId = "ex-bulgarian-split-squat",
            anytimeName = "Dumbbell Bulgarian Split Squat",
            homeId = "ex-hyper-pro-kot-squat",
            homeName = "Hyper Pro KOT Squat",
            reason = "wedge plate ATG split squat and slant board ATG split squat",
        ),
        PairSwap(
            anytimeId = "ex-leg-curl",
            anytimeName = "Lying Leg Curl",
            homeId = "ex-hyper-pro-hamstring-curl",
            homeName = "Hyper Pro Hamstring Curl",
            reason = "slow machine leg curl and Hyper Pro leg developer",
        ),
        PairSwap(
            anytimeId = "ex-leg-extension",
            anytimeName = "Machine Leg Extension",
            homeId = "ex-hyper-pro-leg-extension",
            homeName = "Hyper Pro Leg Extension",
            reason = "slow machine leg extension and Hyper Pro leg developer",
        ),
    )

    fun inventory(gymId: String): Set<String> = when {
        GymDisplay.isHome(gymId) -> HOME_INVENTORY
        GymDisplay.isAnytime(gymId) -> ANYTIME_INVENTORY
        gymId == GymDisplay.WORK_ID -> ANYTIME_INVENTORY
        else -> ANYTIME_INVENTORY
    }

    fun available(gymId: String, exerciseId: String): Boolean =
        exerciseId in inventory(gymId)

    fun suggest(gymId: String, exerciseId: String): Swap? {
        val gymName = GymDisplay.name(gymId)
        val pair = PAIRS.firstOrNull { it.anytimeId == exerciseId || it.homeId == exerciseId }
            ?: return null
        return if (GymDisplay.isHome(gymId) && exerciseId == pair.anytimeId) {
            Swap(
                fromExerciseId = pair.anytimeId,
                toExerciseId = pair.homeId,
                fromName = pair.anytimeName,
                toName = pair.homeName,
                gymId = gymId,
                gymName = gymName,
                reason = pair.reason,
            )
        } else if (!GymDisplay.isHome(gymId) && exerciseId == pair.homeId) {
            Swap(
                fromExerciseId = pair.homeId,
                toExerciseId = pair.anytimeId,
                fromName = pair.homeName,
                toName = pair.anytimeName,
                gymId = gymId,
                gymName = gymName,
                reason = pair.reason,
            )
        } else {
            null
        }
    }

    fun suggestAll(gymId: String, exerciseIds: List<String>): List<Swap> =
        exerciseIds.mapNotNull { suggest(gymId, it) }

    private val ANYTIME_INVENTORY: Set<String> = (
        KinobodyProgram.WORKOUT_A.map { it.exerciseId } +
            KinobodyProgram.WORKOUT_B.map { it.exerciseId } +
            KinobodyLongTermPlanSeed.WORKOUT_A.map { it.exerciseId } +
            KinobodyLongTermPlanSeed.WORKOUT_B.map { it.exerciseId } +
            PAIRS.map { it.anytimeId } +
            listOf(
                "ex-barbell-back-squat",
                "ex-barbell-bench-press",
                "ex-barbell-row",
                "ex-romanian-deadlift",
                "ex-overhead-press",
                "ex-pull-up",
                "ex-back-extension",
                "ex-leg-curl",
                "ex-leg-extension",
                "ex-bulgarian-split-squat",
            )
        ).toSet()

    private val HOME_INVENTORY: Set<String> = (
        listOf(
            "ex-barbell-back-squat",
            "ex-barbell-bench-press",
            "ex-barbell-row",
            "ex-romanian-deadlift",
            "ex-overhead-press",
            "ex-pull-up",
            "ex-bulgarian-split-squat",
            "ex-hyper-pro-45-degree-back-extension",
            "ex-hyper-pro-kot-squat",
            "ex-hyper-pro-hamstring-curl",
            "ex-hyper-pro-leg-extension",
            "ex-hyper-pro-bulgarian-split-squat",
            "ex-slant-board-atg-split-squat",
            "ex-slant-board-soleus-raise",
            "ex-slant-board-tibialis-raise",
            "ex-banded-pallof-press",
        )
        ).toSet()
}

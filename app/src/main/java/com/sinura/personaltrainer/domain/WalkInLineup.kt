package com.sinura.personaltrainer.domain

/**
 * Gym-tied walk-in lineup for Today and the pre-workout preview.
 *
 * Switching gym rewrites each lift to the equipment that gym actually
 * has. A 1-tap Swap then offers the next compatible alternative, and
 * Undo puts the previous lift back. Nothing here writes Room.
 */
data class WalkInLift(
    val exerciseId: String,
    val name: String,
    val shortName: String,
    val imageKey: String?,
    val equipment: EquipmentType,
    val equipmentLabel: String,
    val stationBadge: String,
    val targetLabel: String,
    val sets: Int,
    val reps: Int,
    val seconds: Int?,
    val swapToId: String?,
    val swapToName: String?,
    val originalExerciseId: String,
)

data class WalkInLineup(
    val gymId: String,
    val lifts: List<WalkInLift>,
    val liftCount: Int,
    val totalSets: Int,
    val estimatedMinutes: Int,
) {
    fun swap(exerciseId: String, catalog: Map<String, Exercise>, gymId: String = this.gymId): WalkInLineup {
        val next = lifts.map { lift ->
            if (lift.exerciseId != exerciseId) return@map lift
            val targetId = lift.swapToId ?: return@map lift
            val replacement = catalog[targetId] ?: return@map lift
            lift.replacedWith(replacement, gymId, catalog)
        }
        return copy(lifts = next)
    }

    fun undo(originalExerciseId: String, catalog: Map<String, Exercise>, gymId: String = this.gymId): WalkInLineup {
        val next = lifts.map { lift ->
            if (lift.originalExerciseId != originalExerciseId) return@map lift
            val original = catalog[originalExerciseId] ?: return@map lift
            lift.replacedWith(original, gymId, catalog)
        }
        return copy(lifts = next)
    }

    /** Session swaps: original routine exercise id → the lift now on the lineup. */
    fun sessionSwaps(): Map<String, String> =
        lifts.filter { it.exerciseId != it.originalExerciseId }
            .associate { it.originalExerciseId to it.exerciseId }

    companion object {
        fun fromRoutine(
            routine: Routine,
            gymId: String,
            catalog: Map<String, Exercise>,
            minutes: Int,
        ): WalkInLineup {
            val lifts = routine.exercises.sortedBy { it.sortOrder }.map { planned ->
                val gymLift = gymVariant(gymId, planned.exercise, catalog)
                val swap = alternative(gymId, gymLift.id, catalog)
                WalkInLift(
                    exerciseId = gymLift.id,
                    name = gymLift.name,
                    shortName = shortName(gymLift.name),
                    imageKey = gymLift.imageKey,
                    equipment = gymLift.equipment,
                    equipmentLabel = gymLift.equipment.label,
                    stationBadge = stationBadge(gymId, gymLift),
                    targetLabel = targetLabel(planned),
                    sets = planned.targetSets,
                    reps = planned.targetReps,
                    seconds = planned.targetSeconds,
                    swapToId = swap?.id,
                    swapToName = swap?.name,
                    originalExerciseId = planned.exercise.id,
                )
            }
            return WalkInLineup(
                gymId = gymId,
                lifts = lifts,
                liftCount = lifts.size,
                totalSets = lifts.sumOf { it.sets.coerceAtLeast(0) },
                estimatedMinutes = minutes,
            )
        }

        fun gymVariant(gymId: String, exercise: Exercise, catalog: Map<String, Exercise>): Exercise {
            GymSubstitution.suggest(gymId, exercise.id)?.toExerciseId?.let { id ->
                catalog[id]?.let { return it }
            }
            kinobodySpec(exercise.id)?.let { spec ->
                if (GymDisplay.isHome(gymId)) {
                    spec.homeSwapId?.let { id -> catalog[id]?.let { return it } }
                }
            }
            return exercise
        }

        fun alternative(gymId: String, exerciseId: String, catalog: Map<String, Exercise>): Exercise? {
            val spec = kinobodySpec(exerciseId)
                ?: KinobodyLongTermPlanSeed.WORKOUT_A.plus(KinobodyLongTermPlanSeed.WORKOUT_B)
                    .firstOrNull { it.homeSwapId == exerciseId || exerciseId in it.gymAlternateIds }
            val candidates = buildList {
                spec?.gymAlternateIds?.let(::addAll)
                spec?.homeSwapId?.let(::add)
                spec?.exerciseId?.let(::add)
                GymSubstitution.suggest(gymId, exerciseId)?.toExerciseId?.let(::add)
                GymSubstitution.suggest(
                    if (GymDisplay.isHome(gymId)) GymDisplay.COTRELLE_ID else GymDisplay.HOME_ID,
                    exerciseId,
                )?.toExerciseId?.let(::add)
            }.distinct().filter { it != exerciseId }
            return candidates.firstNotNullOfOrNull { catalog[it] }
        }

        fun shortName(name: String): String {
            MICRO_SHORT_NAMES[name]?.let { return it }
            val trimmed = name
                .removePrefix("Hyper Pro ")
                .removePrefix("Slant-Board ")
                .removePrefix("Slant-board ")
                .removePrefix("Heel-Elevated ")
            return if (trimmed.length <= 16) trimmed else trimmed.split(" ").take(2).joinToString(" ")
        }

        private val MICRO_SHORT_NAMES = mapOf(
            "Joint circles" to "Joint circles",
            "Joint Circles" to "Joint circles",
            "Ankle rocks" to "Ankle rocks",
            "Ankle Rocks" to "Ankle rocks",
            "90/90 hip switches" to "90/90",
            "90/90 Hip Switches" to "90/90",
            "90/90 hips" to "90/90 hips",
            "Couch stretch" to "Couch stretch",
            "Couch Stretch with pelvic tuck" to "Couch stretch",
            "Dead bug" to "Dead bug",
            "Dead Bug" to "Dead bug",
            "Dead hang" to "Dead hang",
            "Dead Hang" to "Dead hang",
            "Calf stretch" to "Calf",
            "Calf Stretch" to "Calf",
            "Hamstring stretch" to "Hamstring",
            "Hamstring Stretch" to "Hamstring",
            "Slant-board tibialis raise" to "Tibialis",
            "Slant-Board Tibialis Raise" to "Tibialis",
            "Copenhagen plank short-lever" to "Copenhagen",
            "Copenhagen Plank Short-Lever" to "Copenhagen",
            "Side Plank" to "Side plank",
            "Banded Standing Hip Flexion" to "Hip flexion",
        )

        fun stationBadge(gymId: String, exercise: Exercise): String {
            val gym = when {
                GymDisplay.isHome(gymId) -> "Home"
                gymId == GymDisplay.WORK_ID -> "Work"
                GymDisplay.isAnytime(gymId) -> "Anytime"
                else -> "Gym"
            }
            return "$gym · ${exercise.equipment.label}"
        }

        fun rptDropPercents(exerciseId: String, sets: Int): List<Int> {
            val spec = kinobodySpec(exerciseId) ?: return emptyList()
            if (spec.rpt.isEmpty()) return emptyList()
            return List(sets.coerceAtLeast(1)) { index -> index * 10 }
        }

        fun targetLabel(planned: RoutineExercise): String {
            planned.targetSeconds?.let { seconds ->
                return "${planned.targetSets} × ${seconds}s hold"
            }
            val rpt = kinobodySpec(planned.exercise.id)?.rpt.orEmpty()
            if (rpt.isNotEmpty()) {
                val top = rpt.first()
                return "RPT top set ${top.repsMin}–${top.repsMax}"
            }
            return "${planned.targetSets} × ${planned.targetReps}"
        }

        private fun kinobodySpec(exerciseId: String): KinobodyLongTermPlanSeed.LiftSpec? =
            (KinobodyLongTermPlanSeed.WORKOUT_A + KinobodyLongTermPlanSeed.WORKOUT_B)
                .firstOrNull { it.exerciseId == exerciseId }

        private fun WalkInLift.replacedWith(
            replacement: Exercise,
            gymId: String,
            catalog: Map<String, Exercise>,
        ): WalkInLift {
            val swap = alternative(gymId, replacement.id, catalog)
            return copy(
                exerciseId = replacement.id,
                name = replacement.name,
                shortName = shortName(replacement.name),
                imageKey = replacement.imageKey,
                equipment = replacement.equipment,
                equipmentLabel = replacement.equipment.label,
                stationBadge = stationBadge(gymId, replacement),
                swapToId = swap?.id,
                swapToName = swap?.name,
            )
        }
    }
}

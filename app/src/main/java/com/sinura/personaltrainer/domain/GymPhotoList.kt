package com.sinura.personaltrainer.domain

/**
 * Gym Detail equipment-photo list: active-plan lifts first, then the
 * rest of the catalog. Search keeps that order among matches.
 */
object GymPhotoList {
    fun planExerciseIds(gymId: String): List<String> {
        val strength = (KinobodyLongTermPlanSeed.WORKOUT_A + KinobodyLongTermPlanSeed.WORKOUT_B)
            .map { spec ->
                GymSubstitution.suggest(gymId, spec.exerciseId)?.toExerciseId ?: spec.exerciseId
            }
        val micros = (MicroRoutineCatalog.MORNING + MicroRoutineCatalog.EVENING).map { it.id }
        return (strength + micros).distinct()
    }

    fun ordered(
        exercises: List<Exercise>,
        planIds: List<String>,
        query: String,
    ): List<Exercise> {
        val needle = query.trim()
        val filtered = if (needle.isEmpty()) {
            exercises
        } else {
            exercises.filter { it.name.contains(needle, ignoreCase = true) }
        }
        val byId = filtered.associateBy { it.id }
        val plan = planIds.mapNotNull { byId[it] }
        val planSet = planIds.toSet()
        val rest = filtered
            .filter { it.id !in planSet }
            .sortedBy { it.name.lowercase() }
        return plan + rest
    }
}

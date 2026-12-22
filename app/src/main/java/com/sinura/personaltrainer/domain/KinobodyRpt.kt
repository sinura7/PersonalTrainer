package com.sinura.personaltrainer.domain

/**
 * Kinobody reverse pyramid: heavy top set, then two back-off sets at
 * minus 10 percent load and plus 2 reps each. History is filtered by
 * [GymScope] before this runs, so machine numbers never cross gyms.
 */
object KinobodyRpt {
    const val BACKOFF_FACTOR = 0.90
    const val BACKOFF_REP_STEP = 2

    data class HistoryRow(
        val sessionId: String,
        val sessionGymId: String?,
        val equipment: EquipmentType,
        val weightKg: Double,
        val reps: Int,
        val completedAt: Long,
        val finishedAt: Long,
        val rpe: Int?,
        val isWarmup: Boolean,
    )

    data class Suggestion(
        val hint: ProgressionHint,
        val topSetKg: Double,
        val topSetReps: Int,
        val backOffKg: Double,
        val backOffReps: Int,
        val lastBackOffKg: Double,
        val lastBackOffReps: Int,
        val gymId: String?,
        val gymName: String?,
        val deloadHold: Boolean,
        val sourceSets: Int,
    )

    fun scopedHistory(
        rows: List<HistoryRow>,
        equipment: EquipmentType,
        gymId: String?,
    ): List<HistoryRow> {
        val scope = GymScope.of(equipment, gymId)
        return when (scope) {
            HistoryScope.Shared -> rows.filter { !it.isWarmup }
            is HistoryScope.AtGym -> rows.filter { row ->
                !row.isWarmup &&
                    GymScope.isGymSpecific(row.equipment) &&
                    row.sessionGymId == scope.gymId
            }
        }
    }

    fun suggest(
        exerciseId: String,
        exerciseName: String,
        equipment: EquipmentType,
        loadType: LoadType?,
        gymId: String?,
        history: List<HistoryRow>,
        targetReps: Int,
        unit: WeightUnit,
        deload: Boolean,
        lighterWeek: Boolean,
        rpeEvidenceNewestFirst: List<Int?> = emptyList(),
    ): Suggestion? {
        val scoped = scopedHistory(history, equipment, gymId)
        if (scoped.isEmpty()) return null
        val lastSession = scoped
            .groupBy { it.sessionId }
            .maxByOrNull { (_, sets) -> sets.maxOf { it.finishedAt } }
            ?.value
            ?: return null
        val loadClass = LoadClass.of(loadType)
        val top = ProgressionBasis.topWorkingSet(
            lastSession.map { WorkingSetCandidate(it.weightKg, it.reps, it.completedAt) },
            loadClass.weightMeaning,
        ) ?: return null
        val hold = deload || lighterWeek
        val adjusted = ProgressionCalculator.adjusted(
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            lastWeightKg = top.weightKg,
            lastWorkingReps = top.reps,
            targetReps = targetReps,
            loadType = loadType,
            unit = unit,
            rpeEvidenceNewestFirst = rpeEvidenceNewestFirst.ifEmpty {
                listOf(lastSession.mapNotNull { it.rpe }.maxOrNull())
            },
            lighterWeek = hold,
            equipment = equipment,
        )
        val topKg = adjusted.suggestedWeightKg
        val topReps = if (hold) top.reps else adjusted.suggestedReps.coerceAtLeast(targetReps)
        val backOffKg = if (hold) top.weightKg else roundLoad(topKg * BACKOFF_FACTOR, unit)
        val lastKg = if (hold) top.weightKg else roundLoad(backOffKg * BACKOFF_FACTOR, unit)
        val gymName = gymId?.let { GymDisplay.name(it) }
        return Suggestion(
            hint = adjusted,
            topSetKg = topKg,
            topSetReps = topReps,
            backOffKg = backOffKg,
            backOffReps = topReps + BACKOFF_REP_STEP,
            lastBackOffKg = lastKg,
            lastBackOffReps = topReps + BACKOFF_REP_STEP * 2,
            gymId = gymId,
            gymName = gymName,
            deloadHold = hold,
            sourceSets = lastSession.size,
        )
    }

    internal fun roundLoad(weightKg: Double, unit: WeightUnit): Double {
        val display = WeightConverter.toDisplayValue(weightKg, unit)
        val step = if (unit == WeightUnit.KG) IncrementTable.STEP_KG else IncrementTable.STEP_LBS
        val rounded = kotlin.math.round(display / step) * step
        return WeightConverter.toKg(rounded.coerceAtLeast(0.0), unit)
    }
}

package com.sinura.personaltrainer.domain

/**
 * One lift staged on a leftover custom-week draft.
 *
 * The builder is gone. The type stays so an old private draft can still decode
 * without crashing restore.
 */
data class CustomWeekLift(
    val id: String,
    val exercise: Exercise,
    val targetSets: Int,
    val targetReps: Int,
    val restSeconds: Int,
    val targetWeightKg: Double? = null,
    val targetSeconds: Int? = null,
    val targetSecondsMax: Int? = null,
)

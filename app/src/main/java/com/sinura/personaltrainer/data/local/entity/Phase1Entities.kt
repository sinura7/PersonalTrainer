package com.sinura.personaltrainer.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Daily morning/evening 10-minute micro-routine check-in.
 *
 * Kept separate from strength workout sessions and from missed-workout
 * tracking: a skipped evening stretch is not a missed lift day.
 */
@Entity(
    tableName = "micro_routine_checkins",
    indices = [
        Index(value = ["localEpochDay", "slot"], unique = true),
        Index("updatedAtMs"),
    ],
)
data class MicroRoutineCheckinEntity(
    @PrimaryKey val id: String,
    val localEpochDay: Long,
    /** MORNING or EVENING. */
    val slot: String,
    /** PENDING, COMPLETED, or SKIPPED. */
    val status: String,
    /** JSON array of completed item ids for this 10-minute slot. */
    val completedItemsJson: String,
    val zoneId: String,
    val offsetSeconds: Int,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * Structured 12-week program cycle (Kinobody A/B, blocks 1–3, deload
 * weeks 4/8/12). History may be shared or scoped to one gym.
 */
@Entity(
    tableName = "program_cycles",
    indices = [Index("startEpochDay"), Index("gymId"), Index("updatedAtMs")],
)
data class ProgramCycleEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** KINOBODY_AB for the alternating A/B split. */
    val splitKind: String,
    val startEpochDay: Long,
    val weeks: Int,
    val currentWeek: Int,
    /** 1, 2, or 3. */
    val blockIndex: Int,
    val isDeload: Boolean,
    /** SHARED or PER_GYM. */
    val historyScope: String,
    val gymId: String?,
    /** ACTIVE, COMPLETED, or ARCHIVED. */
    val status: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * Week 1 baseline vs Week 12 diagnostic across the seven observable
 * metrics. One row per cycle and week kind.
 */
@Entity(
    tableName = "capability_benchmarks",
    indices = [
        Index(value = ["cycleId", "weekKind"], unique = true),
        Index("updatedAtMs"),
    ],
)
data class CapabilityBenchmarkEntity(
    @PrimaryKey val id: String,
    val cycleId: String,
    /** BASELINE or WEEK_12. */
    val weekKind: String,
    val localEpochDay: Long,
    val squatDepthControl: Int,
    val kneeComfortUnderLoad: Int,
    val lowerBackHoldLoad: Int,
    val singleLegRdlBalance: Int,
    val deadHangSeconds: Int,
    val coreHoldSeconds: Int,
    val rptTopSetKg: Double,
    val rptTopSetReps: Int,
    val notes: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

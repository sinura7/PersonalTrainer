package com.sinura.personaltrainer.domain

/**
 * Consecutive local civil days with a completed micro-routine check-in.
 *
 * A day counts when at least one slot is [MicroRoutineStatus.COMPLETED].
 * Skipped and pending rows do not count. A missed day resets the streak
 * with no prompt. Today still open does not break yesterday's run.
 *
 * These days never enter workout volume, progression, or missed-work.
 */
object MicroRoutineStreak {
    fun completedDays(
        rows: List<MicroRoutineCheckinDay>,
    ): Set<Long> = rows
        .filter { it.status == MicroRoutineStatus.COMPLETED }
        .map { it.localEpochDay }
        .toSet()

    fun consecutiveDays(completedDays: Set<Long>, todayEpochDay: Long): Int {
        val start = when {
            todayEpochDay in completedDays -> todayEpochDay
            (todayEpochDay - 1) in completedDays -> todayEpochDay - 1
            else -> return 0
        }
        var day = start
        var count = 0
        while (day in completedDays) {
            count += 1
            day -= 1
        }
        return count
    }
}

/** Minimal check-in projection for streak math. */
data class MicroRoutineCheckinDay(
    val localEpochDay: Long,
    val slot: MicroRoutineSlot,
    val status: MicroRoutineStatus,
)

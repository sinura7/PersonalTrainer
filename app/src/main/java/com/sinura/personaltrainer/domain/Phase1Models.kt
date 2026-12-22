package com.sinura.personaltrainer.domain

/** Morning or evening 10-minute micro-routine slot. */
enum class MicroRoutineSlot {
    MORNING,
    EVENING,
    ;

    companion object {
        fun fromStorage(raw: String?): MicroRoutineSlot =
            entries.firstOrNull { it.name == raw } ?: MORNING
    }
}

enum class MicroRoutineStatus {
    PENDING,
    COMPLETED,
    SKIPPED,
    ;

    companion object {
        fun fromStorage(raw: String?): MicroRoutineStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ProgramSplitKind {
    KINOBODY_AB,
    ;

    companion object {
        fun fromStorage(raw: String?): ProgramSplitKind =
            entries.firstOrNull { it.name == raw } ?: KINOBODY_AB
    }
}

enum class ProgramHistoryScope {
    SHARED,
    PER_GYM,
    ;

    companion object {
        fun fromStorage(raw: String?): ProgramHistoryScope =
            entries.firstOrNull { it.name == raw } ?: SHARED
    }
}

enum class ProgramCycleStatus {
    /** Assigned from chat or built on the phone; waiting for Plan review. */
    PROPOSED,
    ACTIVE,
    COMPLETED,
    ARCHIVED,
    ;

    companion object {
        fun fromStorage(raw: String?): ProgramCycleStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CapabilityWeekKind {
    BASELINE,
    WEEK_12,
    ;

    companion object {
        fun fromStorage(raw: String?): CapabilityWeekKind =
            entries.firstOrNull { it.name == raw } ?: BASELINE
    }
}

/** Deload weeks of a 12-week cycle. */
object ProgramCycleWeeks {
    const val LENGTH = 12
    val DELOAD_WEEKS = setOf(4, 8, 12)

    fun isDeload(week: Int): Boolean = week in DELOAD_WEEKS

    fun blockIndex(week: Int): Int = when {
        week <= 4 -> 1
        week <= 8 -> 2
        else -> 3
    }
}

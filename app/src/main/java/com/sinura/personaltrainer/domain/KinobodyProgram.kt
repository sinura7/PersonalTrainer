package com.sinura.personaltrainer.domain

/**
 * The 12-week Kinobody alternating A/B split.
 *
 * Week 1 is A-B-A on Monday, Wednesday, Friday. Week 2 is B-A-B.
 * Blocks 1, 2 and 3 each end on a deload week (4, 8, 12). Saturday is
 * one 40 minute Zone 2 session. Weekday lunch Zone 2 is gone.
 */
object KinobodyProgram {
    const val NAME = "Kinobody A/B"
    const val ROUTINE_A_ID = "routine-kinobody-a"
    const val ROUTINE_B_ID = "routine-kinobody-b"
    const val RULE_PREFIX = "program-"
    const val ZONE2_HOUR = 7
    const val STRENGTH_HOUR = 18
    const val INTENSIVE_HOUR = 10
    const val ZONE2_MINUTES = 40
    const val INTENSIVE_MINUTES = 20

    enum class LiftDay { A, B }

    data class LiftSpec(
        val exerciseId: String,
        val sets: Int,
        val reps: Int,
        val restSeconds: Int,
        val rpt: Boolean,
    )

    data class PlannedDay(
        val epochDay: Long,
        val week: Int,
        val weekday: Weekday,
        val deload: Boolean,
        val blockIndex: Int,
        val lift: LiftDay?,
        val intensiveCardio: Boolean,
        val zone2: Boolean,
    )

    val WORKOUT_A: List<LiftSpec> = listOf(
        LiftSpec(exerciseId = "ex-barbell-back-squat", sets = 3, reps = 5, restSeconds = 180, rpt = true),
        LiftSpec(exerciseId = "ex-barbell-bench-press", sets = 3, reps = 5, restSeconds = 180, rpt = true),
        LiftSpec(exerciseId = "ex-barbell-row", sets = 3, reps = 6, restSeconds = 150, rpt = true),
        LiftSpec(exerciseId = "ex-back-extension", sets = 3, reps = 10, restSeconds = 90, rpt = false),
        LiftSpec(exerciseId = "ex-leg-curl", sets = 3, reps = 10, restSeconds = 90, rpt = false),
    )

    val WORKOUT_B: List<LiftSpec> = listOf(
        LiftSpec(exerciseId = "ex-romanian-deadlift", sets = 3, reps = 6, restSeconds = 180, rpt = true),
        LiftSpec(exerciseId = "ex-overhead-press", sets = 3, reps = 5, restSeconds = 180, rpt = true),
        LiftSpec(exerciseId = "ex-pull-up", sets = 3, reps = 6, restSeconds = 150, rpt = true),
        LiftSpec(exerciseId = "ex-leg-extension", sets = 3, reps = 10, restSeconds = 90, rpt = false),
        LiftSpec(exerciseId = "ex-back-extension", sets = 3, reps = 10, restSeconds = 90, rpt = false),
    )

    fun lifts(day: LiftDay): List<LiftSpec> = when (day) {
        LiftDay.A -> WORKOUT_A
        LiftDay.B -> WORKOUT_B
    }

    fun liftOn(week: Int, weekday: Weekday): LiftDay? {
        if (weekday != Weekday.MONDAY && weekday != Weekday.WEDNESDAY && weekday != Weekday.FRIDAY) {
            return null
        }
        val oddWeek = week % 2 == 1
        return when (weekday) {
            Weekday.MONDAY -> if (oddWeek) LiftDay.A else LiftDay.B
            Weekday.WEDNESDAY -> if (oddWeek) LiftDay.B else LiftDay.A
            Weekday.FRIDAY -> if (oddWeek) LiftDay.A else LiftDay.B
            else -> null
        }
    }

    fun days(startEpochDay: Long): List<PlannedDay> {
        val start = CivilDate.fromEpochDay(startEpochDay).previousOrSame(Weekday.MONDAY)
        return (0 until ProgramCycleWeeks.LENGTH * 7).map { offset ->
            val date = start.plusDays(offset.toLong())
            val week = (offset / 7) + 1
            PlannedDay(
                epochDay = date.epochDay,
                week = week,
                weekday = date.dayOfWeek,
                deload = ProgramCycleWeeks.isDeload(week),
                blockIndex = ProgramCycleWeeks.blockIndex(week),
                lift = liftOn(week, date.dayOfWeek),
                intensiveCardio = false,
                zone2 = date.dayOfWeek == Weekday.SATURDAY,
            )
        }
    }

    fun ruleId(cycleId: String, epochDay: Long, slot: String): String =
        "$RULE_PREFIX$cycleId:$epochDay:$slot"

    fun isProgramRule(ruleId: String): Boolean = ruleId.startsWith(RULE_PREFIX)

    fun cycleIdOf(ruleId: String): String? {
        if (!isProgramRule(ruleId)) return null
        val rest = ruleId.removePrefix(RULE_PREFIX)
        val cut = rest.indexOf(':')
        if (cut <= 0) return null
        return rest.substring(0, cut)
    }

    fun slotOf(ruleId: String): String? {
        if (!isProgramRule(ruleId)) return null
        return ruleId.substringAfterLast(':', missingDelimiterValue = "").ifBlank { null }
    }

    fun weekOf(startEpochDay: Long, epochDay: Long): Int {
        val start = CivilDate.fromEpochDay(startEpochDay).previousOrSame(Weekday.MONDAY).epochDay
        if (epochDay < start) return 0
        return ((epochDay - start) / 7).toInt() + 1
    }
}

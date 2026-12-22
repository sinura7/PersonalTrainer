package com.sinura.personaltrainer.domain

/**
 * Planned deload weeks 4, 8 and 12. Dose is a placeholder hold of last
 * week's load, the same behaviour [LighterWeek] already uses.
 */
object ProgramDeload {
    fun isDeloadWeek(week: Int): Boolean = ProgramCycleWeeks.isDeload(week)

    fun holdLoad(week: Int, lighterWeekMarked: Boolean): Boolean =
        isDeloadWeek(week) || lighterWeekMarked

    fun caption(week: Int): String? =
        if (isDeloadWeek(week)) ProgramCopy.DELOAD_WEEK else null

    fun apply(hint: ProgressionHint, week: Int, lighterWeekMarked: Boolean): ProgressionHint =
        LighterWeekModifier.apply(hint, holdLoad(week, lighterWeekMarked))
}

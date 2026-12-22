package com.sinura.personaltrainer.domain

/**
 * Plan week row words for a materialised Kinobody program.
 *
 * Generic agenda titles fall back to Strength / Workout when a routine
 * name is missing, and cardio uses the same type word twice. Program
 * rows name Kinobody A or B, Zone 2, or intensive cardio, and a deload
 * week adds a Deload subtitle on the strength row.
 */
object ProgramPlanLabels {
    data class RowCopy(
        val title: String,
        val caption: String,
    )

    fun rowCopy(item: AgendaItem, deload: Boolean): RowCopy {
        val rule = item.rule
        if (rule == null || !KinobodyProgram.isProgramRule(rule.id)) {
            return RowCopy(title = item.title, caption = item.kindCaption)
        }
        return when (KinobodyProgram.slotOf(rule.id)) {
            "strength" -> RowCopy(
                title = strengthTitle(item),
                caption = if (deload) ProgramCopy.DELOAD_BADGE else ProgramCopy.WORKOUT,
            )
            "zone2" -> RowCopy(
                title = ProgramCopy.ZONE2,
                caption = ProgramCopy.WALK,
            )
            "intensive" -> RowCopy(
                title = ProgramCopy.INTENSIVE,
                caption = ProgramCopy.RUN,
            )
            else -> RowCopy(title = item.title, caption = item.kindCaption)
        }
    }

    fun isDeloadDay(startEpochDay: Long?, epochDay: Long): Boolean {
        val start = startEpochDay ?: return false
        val week = KinobodyProgram.weekOf(start, epochDay)
        return week in 1..ProgramCycleWeeks.LENGTH && ProgramDeload.isDeloadWeek(week)
    }

    private fun strengthTitle(item: AgendaItem): String {
        item.routineName?.takeIf { it.isNotBlank() }?.let { return it }
        return when (item.rule?.routineId) {
            KinobodyProgram.ROUTINE_A_ID -> "Kinobody A"
            KinobodyProgram.ROUTINE_B_ID -> "Kinobody B"
            else -> item.title
        }
    }
}

package com.sinura.personaltrainer.domain

/**
 * Picks leftover standalone weekly strength that a Kinobody A/B cycle
 * should retire.
 *
 * Accepting a program used to skip only the previous program cycle.
 * Pre-existing Upper / Lower pins stayed enabled, so Plan kept minting
 * them beside Kinobody A/B. Cutoff is the program's own materialise
 * time: rules created after that are intentional ad-hoc work and stay.
 */
object ProgramStandaloneCleanup {
    fun isStandaloneWeeklyStrength(rule: ScheduleRule): Boolean {
        if (KinobodyProgram.isProgramRule(rule.id)) return false
        if (rule.modality != ScheduleModality.STRENGTH) return false
        if (ScheduleKind.isAux(rule.templateId)) return false
        if (ScheduleKind.cardioType(rule.templateId) != null) return false
        return rule.routineId != null || rule.focusKind != null
    }

    fun cutoffMs(
        cycleId: String,
        rules: List<ScheduleRule>,
        occurrences: List<ScheduleOccurrence>,
        fallbackMs: Long,
    ): Long {
        val fromRules = rules
            .filter { KinobodyProgram.cycleIdOf(it.id) == cycleId }
            .minOfOrNull { it.createdAtMs }
        val fromOccurrences = occurrences
            .filter { KinobodyProgram.cycleIdOf(it.ruleId) == cycleId }
            .minOfOrNull { it.createdAtMs }
        return listOfNotNull(fromRules, fromOccurrences).minOrNull() ?: fallbackMs
    }

    fun leftoverRules(
        rules: List<ScheduleRule>,
        cutoffMs: Long,
    ): List<ScheduleRule> =
        rules.filter { isStandaloneWeeklyStrength(it) && it.createdAtMs <= cutoffMs }

    fun leftoverSlots(
        slots: List<ScheduleSlot>,
        cutoffMs: Long,
    ): List<ScheduleSlot> =
        slots.filter { slot ->
            slot.createdAt <= cutoffMs && (slot.routineId != null || slot.focusKind != null)
        }

    fun isCompletedHistory(occurrence: ScheduleOccurrence): Boolean =
        occurrence.status == OccurrenceStatus.DONE || occurrence.completedActivityId != null
}

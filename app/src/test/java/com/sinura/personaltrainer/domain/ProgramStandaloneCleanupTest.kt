package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramStandaloneCleanupTest {
    @Test
    fun leftoverStrengthIsStandaloneRoutineWorkBeforeCutoff() {
        val leftover = rule("rule-upper-a", createdAtMs = 10, routineId = "upper-a")
        val duplicate = rule("rule-upper-a-2", createdAtMs = 11, routineId = "upper-a")
        val laterAdHoc = rule("rule-later", createdAtMs = 50, routineId = "upper-a")
        val program = rule(
            KinobodyProgram.ruleId("cycle-1", 20_000, "strength"),
            createdAtMs = 20,
            routineId = KinobodyProgram.ROUTINE_A_ID,
        )
        val aux = rule("rule-aux", createdAtMs = 10, routineId = null, templateId = ScheduleKind.aux("golf"))
        val cardio = rule(
            "rule-zone2",
            createdAtMs = 10,
            routineId = null,
            modality = ScheduleModality.CARDIO,
            templateId = ScheduleKind.cardio(CardioType.WALK),
        )
        val leftovers = ProgramStandaloneCleanup.leftoverRules(
            listOf(leftover, duplicate, laterAdHoc, program, aux, cardio),
            cutoffMs = 20,
        )
        assertEquals(listOf("rule-upper-a", "rule-upper-a-2"), leftovers.map { it.id })
        assertFalse(ProgramStandaloneCleanup.isStandaloneWeeklyStrength(program))
        assertFalse(ProgramStandaloneCleanup.isStandaloneWeeklyStrength(aux))
        assertFalse(ProgramStandaloneCleanup.isStandaloneWeeklyStrength(cardio))
    }

    @Test
    fun cutoffUsesProgramMaterialiseTimeAndKeepsCompletedHistory() {
        val cycleId = "cycle-1"
        val programRule = rule(
            KinobodyProgram.ruleId(cycleId, 20_000, "strength"),
            createdAtMs = 40,
            routineId = KinobodyProgram.ROUTINE_A_ID,
        )
        val cutoff = ProgramStandaloneCleanup.cutoffMs(
            cycleId = cycleId,
            rules = listOf(programRule),
            occurrences = emptyList(),
            fallbackMs = 99,
        )
        assertEquals(40L, cutoff)
        val done = occurrence(status = OccurrenceStatus.DONE, completedActivityId = "session-1")
        val skipped = occurrence(status = OccurrenceStatus.SKIPPED, completedActivityId = null)
        assertTrue(ProgramStandaloneCleanup.isCompletedHistory(done))
        assertFalse(ProgramStandaloneCleanup.isCompletedHistory(skipped))
    }

    @Test
    fun leftoverSlotsArePreCutoffPins() {
        val old = ScheduleSlot(
            id = "slot-old",
            position = 0,
            routineId = "upper-a",
            focusKind = null,
            anchorDay = Weekday.MONDAY,
            createdAt = 10,
            updatedAt = 10,
        )
        val later = ScheduleSlot(
            id = "slot-later",
            position = 1,
            routineId = "extra",
            focusKind = null,
            anchorDay = Weekday.MONDAY,
            createdAt = 50,
            updatedAt = 50,
        )
        val leftovers = ProgramStandaloneCleanup.leftoverSlots(listOf(old, later), cutoffMs = 20)
        assertEquals(listOf("slot-old"), leftovers.map { it.id })
    }

    private fun rule(
        id: String,
        createdAtMs: Long,
        routineId: String?,
        modality: ScheduleModality = ScheduleModality.STRENGTH,
        templateId: String? = null,
    ) = ScheduleRule(
        id = id,
        weekday = Weekday.MONDAY,
        hour = 18,
        minute = 0,
        modality = modality,
        routineId = routineId,
        templateId = templateId,
        createdAtMs = createdAtMs,
        updatedAtMs = createdAtMs,
    )

    private fun occurrence(
        status: OccurrenceStatus,
        completedActivityId: String?,
    ) = ScheduleOccurrence(
        id = "occ-1",
        ruleId = "rule-upper-a",
        status = status,
        captured = CapturedCivilTime(
            instantMillis = 1L,
            zoneId = "UTC",
            offsetSeconds = 0,
            localEpochDay = 20_000,
        ),
        hour = 18,
        minute = 0,
        completedActivityId = completedActivityId,
        createdAtMs = 1L,
        updatedAtMs = 1L,
    )
}

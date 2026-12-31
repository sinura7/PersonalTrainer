package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramPlanLabelsTest {
    @Test
    fun strengthRowsNameKinobodyAOrBAndMarkDeload() {
        val monday = occurrence("program-cycle:20000:strength")
        val named = AgendaItem(
            occurrence = monday,
            rule = strengthRule("program-cycle:20000:strength", KinobodyProgram.ROUTINE_A_ID),
            routineName = "Kinobody A",
        )
        assertEquals("Kinobody A", ProgramPlanLabels.rowCopy(named, deload = false).title)
        assertEquals(ProgramCopy.WORKOUT, ProgramPlanLabels.rowCopy(named, deload = false).caption)
        assertEquals(ProgramCopy.DELOAD_BADGE, ProgramPlanLabels.rowCopy(named, deload = true).caption)

        val unnamed = named.copy(routineName = null)
        assertEquals("Kinobody A", ProgramPlanLabels.rowCopy(unnamed, deload = false).title)
        val workoutB = unnamed.copy(
            rule = strengthRule("program-cycle:20000:strength", KinobodyProgram.ROUTINE_B_ID),
        )
        assertEquals("Kinobody B", ProgramPlanLabels.rowCopy(workoutB, deload = false).title)
    }

    @Test
    fun cardioRowsNameZone2AndIntensiveInsteadOfRepeatingTheType() {
        val zone2 = AgendaItem(
            occurrence = occurrence("program-cycle:20000:zone2"),
            rule = cardioRule("program-cycle:20000:zone2", CardioType.WALK),
        )
        assertEquals(ProgramCopy.ZONE2, ProgramPlanLabels.rowCopy(zone2, deload = false).title)
        assertEquals(ProgramCopy.ZONE2_CAPTION, ProgramPlanLabels.rowCopy(zone2, deload = false).caption)

        val intensive = AgendaItem(
            occurrence = occurrence("program-cycle:20005:intensive"),
            rule = cardioRule("program-cycle:20005:intensive", CardioType.RUN),
        )
        assertEquals(ProgramCopy.INTENSIVE, ProgramPlanLabels.rowCopy(intensive, deload = false).title)
        assertEquals(ProgramCopy.RUN, ProgramPlanLabels.rowCopy(intensive, deload = false).caption)
    }

    @Test
    fun deloadDaysFollowWeeksFourEightAndTwelve() {
        val start = 20_000L
        assertFalse(ProgramPlanLabels.isDeloadDay(start, start))
        assertTrue(ProgramPlanLabels.isDeloadDay(start, start + 21))
        assertTrue(ProgramPlanLabels.isDeloadDay(start, start + 49))
        assertTrue(ProgramPlanLabels.isDeloadDay(start, start + 77))
        assertFalse(ProgramPlanLabels.isDeloadDay(null, start + 21))
    }

    @Test
    fun homeSwapCopyUsesAShortNameAndAHomeChip() {
        assertEquals(
            "Back Extension to Hyper Pro back extension",
            ProgramCopy.swapLine("Back Extension", "Hyper Pro 45-Degree Back Extension"),
        )
        assertEquals(ProgramCopy.HOME_CHIP, ProgramCopy.gymChip(GymDisplay.HOME_ID))
        assertEquals(ProgramCopy.COTRELLE_CHIP, ProgramCopy.gymChip(GymDisplay.COTRELLE_ID))
    }

    private fun occurrence(ruleId: String) = ScheduleOccurrence(
        id = "occ-$ruleId",
        ruleId = ruleId,
        status = OccurrenceStatus.PLANNED,
        captured = CapturedCivilTime(0L, "UTC", 0, 20_000L),
        hour = 7,
        minute = 0,
        completedActivityId = null,
        createdAtMs = 0L,
        updatedAtMs = 0L,
    )

    private fun strengthRule(id: String, routineId: String) = ScheduleRule(
        id = id,
        weekday = Weekday.MONDAY,
        hour = 18,
        minute = 0,
        modality = ScheduleModality.STRENGTH,
        zonePolicy = ZonePolicy.FOLLOW_DEVICE,
        routineId = routineId,
        reminderOffsetMinutes = 0,
        enabled = true,
        createdAtMs = 0L,
        updatedAtMs = 0L,
    )

    private fun cardioRule(id: String, type: CardioType) = ScheduleRule(
        id = id,
        weekday = Weekday.MONDAY,
        hour = 7,
        minute = 0,
        modality = ScheduleModality.CARDIO,
        zonePolicy = ZonePolicy.FOLLOW_DEVICE,
        templateId = ScheduleKind.cardio(type),
        reminderOffsetMinutes = 0,
        enabled = true,
        createdAtMs = 0L,
        updatedAtMs = 0L,
    )
}

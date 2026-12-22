package com.sinura.personaltrainer.domain

import com.sinura.personaltrainer.util.JvmTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramMissedWorkTest {
    private val start = CivilDate(2026, 8, 17)
    private val monday = start.epochDay
    private val tuesday = start.plusDays(1).epochDay
    private val zone = "UTC"
    private val cycleId = "cycle-1"

    @Test
    fun microRoutineMissesAreNeverMissedWorkouts() {
        assertFalse(ProgramMissedWork.isMicroRoutineMiss())
        val stretchOnly = occ("m1", "rule-stretch", monday, OccurrenceStatus.PLANNED)
        assertTrue(ProgramMissedWork.overdueProgram(listOf(stretchOnly), tuesday).isEmpty())
    }

    @Test
    fun skipMarksTheMissedProgramDayWithoutMovingDates() {
        val missed = programOcc("o1", monday, "strength")
        val later = programOcc("o2", start.plusDays(2).epochDay, "strength")
        val proposal = ProgramMissedWork.propose(
            choice = ProgramMissedWork.ProgramMissChoice.SKIP,
            occurrences = listOf(missed, later),
            todayEpochDay = tuesday,
            nowMs = NOW,
            time = JvmTime,
            deviceZoneId = zone,
            cycleStartEpochDay = monday,
        )
        assertTrue(proposal.requiresConfirm)
        assertEquals(
            OccurrenceStatus.SKIPPED,
            proposal.occurrencesAfter.first { it.id == "o1" }.status,
        )
        assertEquals(later.localEpochDay, proposal.occurrencesAfter.first { it.id == "o2" }.localEpochDay)
        assertEquals(MissedWorkChoice.SKIP_MISSED, proposal.policyChoice)
    }

    @Test
    fun slideMovesRemainingProgramDaysForwardAndAsksFirst() {
        val missed = programOcc("o1", monday, "strength")
        val later = programOcc("o2", start.plusDays(2).epochDay, "strength")
        val proposal = ProgramMissedWork.propose(
            choice = ProgramMissedWork.ProgramMissChoice.SLIDE,
            occurrences = listOf(missed, later),
            todayEpochDay = tuesday,
            nowMs = NOW,
            time = JvmTime,
            deviceZoneId = zone,
            cycleStartEpochDay = monday,
        )
        assertTrue(ProgramMissedWork.confirmRequired())
        assertEquals(OccurrenceStatus.MOVED, proposal.occurrencesAfter.first { it.id == "o1" }.status)
        assertTrue(proposal.created.any { it.localEpochDay == tuesday })
        assertEquals(MissedWorkChoice.MOVE_REMAINING, proposal.policyChoice)
    }

    @Test
    fun slideWarnsWhenALoadingSessionWouldLandInADeloadWeek() {
        val week3Friday = start.plusDays(18).epochDay
        val week4Monday = start.plusDays(21).epochDay
        val missed = programOcc("o1", week3Friday, "strength")
        val warning = ProgramMissedWork.slideDeloadWarning(
            created = listOf(programOcc("n1", week4Monday, "strength")),
            cycleStartEpochDay = monday,
        )
        assertEquals(ProgramCopy.DELOAD_SLIDE_WARNING, warning)
        val loadingLanding = ProgramMissedWork.slideDeloadWarning(
            created = listOf(programOcc("n2", start.plusDays(2).epochDay, "strength")),
            cycleStartEpochDay = monday,
        )
        assertNull(loadingLanding)
        assertNotNull(missed)
    }

    @Test
    fun swapExchangesTheMissedDayWithTheNextProgramDay() {
        val missed = programOcc("o1", monday, "strength")
        val next = programOcc("o2", start.plusDays(2).epochDay, "strength")
        val proposal = ProgramMissedWork.propose(
            choice = ProgramMissedWork.ProgramMissChoice.SWAP,
            occurrences = listOf(missed, next),
            todayEpochDay = tuesday,
            nowMs = NOW,
            time = JvmTime,
            deviceZoneId = zone,
            cycleStartEpochDay = monday,
        )
        assertEquals(MissedWorkChoice.ADAPT_WEEK, proposal.policyChoice)
        assertTrue(proposal.created.any { it.localEpochDay == next.localEpochDay })
        assertTrue(proposal.created.any { it.localEpochDay == missed.localEpochDay })
    }

    private fun programOcc(id: String, epochDay: Long, slot: String) = occ(
        id = id,
        ruleId = KinobodyProgram.ruleId(cycleId, epochDay, slot),
        epochDay = epochDay,
        status = OccurrenceStatus.PLANNED,
    )

    private fun occ(
        id: String,
        ruleId: String,
        epochDay: Long,
        status: OccurrenceStatus,
    ) = ScheduleOccurrence(
        id = id,
        ruleId = ruleId,
        status = status,
        captured = CapturedCivilTime(NOW, zone, 0, epochDay),
        hour = 18,
        minute = 0,
        createdAtMs = NOW,
        updatedAtMs = NOW,
    )

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}

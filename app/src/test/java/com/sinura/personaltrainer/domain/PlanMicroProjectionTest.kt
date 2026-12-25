package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanMicroProjectionTest {
    private val today = 20_010L

    @Test
    fun todayIsInteractiveAndPastUnloggedDoesNotLookSkipped() {
        val morningToday = PlanMicroProjection.morning(today, today, emptyList())
        val eveningPast = PlanMicroProjection.evening(today - 1, today, emptyList())
        val morningFuture = PlanMicroProjection.morning(today + 1, today, emptyList())
        assertEquals(Phase1Copy.MORNING_TITLE, morningToday.title)
        assertEquals("Morning (6 min)", morningToday.title)
        assertFalse(morningToday.title.contains("10 min"))
        assertEquals(PlanMicroProjection.PLANNED, morningToday.caption)
        assertTrue(morningToday.interactive)
        assertEquals(PlanMicroProjection.NOT_LOGGED, eveningPast.caption)
        assertFalse(eveningPast.interactive)
        assertEquals(PlanMicroProjection.PLANNED, morningFuture.caption)
        assertFalse(morningFuture.interactive)
        assertFalse(morningToday.caption.contains("skip", ignoreCase = true))
        assertFalse(eveningPast.caption.contains("skip", ignoreCase = true))
    }

    @Test
    fun completedCheckinShowsDoneWithoutBecomingAWorkout() {
        val checkins = listOf(
            MicroRoutineCheckinDay(today, MicroRoutineSlot.MORNING, MicroRoutineStatus.COMPLETED),
        )
        val morning = PlanMicroProjection.morning(today, today, checkins)
        val evening = PlanMicroProjection.evening(today, today, checkins)
        assertTrue(morning.completed)
        assertEquals(PlanMicroProjection.DONE, morning.caption)
        assertFalse(evening.completed)
        assertEquals(PlanMicroProjection.PLANNED, evening.caption)
        val week = WeekBoard.forWeek(today, emptyList(), emptyList())
        assertEquals("0 planned · 0 completed · 0 skipped this week", WeekBoard.summary(week))
    }
}

package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MicroRoutineStreakTest {
    @Test
    fun consecutiveCompletedDaysCountBackFromToday() {
        val days = setOf(10L, 11L, 12L)
        assertEquals(3, MicroRoutineStreak.consecutiveDays(days, todayEpochDay = 12L))
    }

    @Test
    fun openTodayKeepsYesterdaysRun() {
        val days = setOf(10L, 11L)
        assertEquals(2, MicroRoutineStreak.consecutiveDays(days, todayEpochDay = 12L))
    }

    @Test
    fun missedDayResetsWithoutAPrompt() {
        val days = setOf(8L, 9L, 11L)
        assertEquals(1, MicroRoutineStreak.consecutiveDays(days, todayEpochDay = 11L))
        assertEquals(0, MicroRoutineStreak.consecutiveDays(days, todayEpochDay = 13L))
    }

    @Test
    fun skippedRowsDoNotCount() {
        val rows = listOf(
            MicroRoutineCheckinDay(11L, MicroRoutineSlot.MORNING, MicroRoutineStatus.SKIPPED),
            MicroRoutineCheckinDay(12L, MicroRoutineSlot.EVENING, MicroRoutineStatus.COMPLETED),
        )
        assertEquals(setOf(12L), MicroRoutineStreak.completedDays(rows))
        assertEquals(1, MicroRoutineStreak.consecutiveDays(MicroRoutineStreak.completedDays(rows), 12L))
    }

    @Test
    fun jsonRoundTripKeepsItemIds() {
        val encoded = MicroRoutineItemsJson.encode(listOf("ex-plank", "ex-dead-hang"))
        assertEquals(listOf("ex-plank", "ex-dead-hang"), MicroRoutineItemsJson.decode(encoded))
        assertEquals(emptyList<String>(), MicroRoutineItemsJson.decode("[]"))
    }
}

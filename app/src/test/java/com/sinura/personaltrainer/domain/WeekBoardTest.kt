package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekBoardTest {
    @Test
    fun emptyDayIsRest() {
        assertEquals(DayFill.EMPTY, DayFill.of(emptyList()))
        assertEquals(WeekBoard.REST, WeekBoard.caption(emptyList()))
    }

    @Test
    fun offPlanLoggedDayShowsTrainedTodayOnRestCell() {
        val restDay = WeekBoardCell(
            epochDay = 99L,
            weekday = Weekday.MONDAY,
            fill = DayFill.EMPTY,
            caption = WeekBoard.REST,
            plannedCount = 0,
            resolvedCount = 0,
            completedCount = 0,
            skippedCount = 0,
            missedCount = 0,
        )
        val updated = WeekBoard.withLoggedDays(listOf(restDay), loggedEpochDays = setOf(99L)).single()
        assertEquals(WeekBoard.TRAINED_TODAY, updated.caption)
        assertEquals(DayFill.ALL, updated.fill)
    }

    @Test
    fun noneSomeAllCountResolvedBlocks() {
        val planned = item("a", OccurrenceStatus.PLANNED)
        val done = item("b", OccurrenceStatus.DONE)
        val skipped = item("c", OccurrenceStatus.SKIPPED)
        assertEquals(DayFill.NONE, DayFill.of(listOf(planned, planned.copy(occurrence = planned.occurrence.copy(id = "d")))))
        assertEquals(DayFill.PARTIAL, DayFill.of(listOf(planned, done)))
        assertEquals(DayFill.ALL, DayFill.of(listOf(done, skipped)))
    }

    @Test
    fun singleBlockCaptionIsTheKindNeverTheRoutineName() {
        val fridayNamed = item(
            id = "s",
            status = OccurrenceStatus.PLANNED,
            modality = ScheduleModality.STRENGTH,
            routineName = "Friday",
        )
        assertEquals("Workout", WeekBoard.caption(listOf(fridayNamed)))
        val walk = item(
            id = "c",
            status = OccurrenceStatus.PLANNED,
            modality = ScheduleModality.CARDIO,
            templateId = ScheduleKind.cardio(CardioType.WALK),
        )
        assertEquals("Walk", WeekBoard.caption(listOf(walk)))
        val zone2 = item(
            id = "z",
            status = OccurrenceStatus.PLANNED,
            modality = ScheduleModality.CARDIO,
            templateId = ScheduleKind.cardio(CardioType.WALK),
            ruleId = "program-cycle:20687:zone2",
        )
        assertEquals("Zone 2", WeekBoard.caption(listOf(zone2)))
        assertEquals("Zone 2", zone2.title)
        val stretch = item(
            id = "a",
            status = OccurrenceStatus.PLANNED,
            modality = ScheduleModality.STRENGTH,
            templateId = ScheduleKind.aux("stretch"),
        )
        assertEquals("Stretch", WeekBoard.caption(listOf(stretch)))
    }

    @Test
    fun twoBlocksCaptionCountsActivities() {
        val walk = item("c", OccurrenceStatus.PLANNED, ScheduleModality.CARDIO)
        val lift = item("s", OccurrenceStatus.PLANNED, ScheduleModality.STRENGTH)
        assertEquals("2 activities", WeekBoard.caption(listOf(walk, lift)))
    }

    @Test
    fun forWeekNeverLabelsSaturdayFriday() {
        val friday = 20_000L
        assertEquals(Weekday.FRIDAY, Weekday.fromEpochDay(friday))
        val saturday = friday + 1
        val weekStart = friday - 4
        val rule = ScheduleRule(
            id = "rule-fri",
            weekday = Weekday.FRIDAY,
            hour = 18,
            minute = 0,
            modality = ScheduleModality.STRENGTH,
            routineId = "r-friday",
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val occ = ScheduleOccurrence(
            id = "occ-fri",
            ruleId = rule.id,
            status = OccurrenceStatus.PLANNED,
            captured = CapturedCivilTime(1L, "UTC", 0, friday),
            hour = 18,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val cells = WeekBoard.forWeek(
            weekStart,
            listOf(occ),
            listOf(rule),
            mapOf("r-friday" to "Friday"),
        )
        val sat = cells.single { it.epochDay == saturday }
        val fri = cells.single { it.epochDay == friday }
        assertEquals(WeekBoard.REST, sat.caption)
        assertEquals(DayFill.EMPTY, sat.fill)
        assertEquals("Workout", fri.caption)
        assertFalse(sat.caption.equals("Friday", ignoreCase = true))
    }

    @Test
    fun leftoverFridayDoesNotBelongOnSaturday() {
        val friday = 20_000L
        val saturday = friday + 1
        val leftover = SuggestedTrainingDay(
            epochDay = saturday,
            dayOfWeek = Weekday.SATURDAY,
            isRest = false,
            focusKind = SessionFocusKind.LEGS,
            focusTitle = "Legs",
            routineId = "r-friday",
            routineName = "Friday",
            reason = "Pinned to your week.",
            emphasisMuscles = emptyList(),
            confidence = ScheduleConfidence.HIGH,
        )
        val rule = ScheduleRule(
            id = "rule-fri",
            weekday = Weekday.FRIDAY,
            hour = 18,
            minute = 0,
            modality = ScheduleModality.STRENGTH,
            routineId = "r-friday",
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val occ = ScheduleOccurrence(
            id = "occ-fri",
            ruleId = rule.id,
            status = OccurrenceStatus.PLANNED,
            captured = CapturedCivilTime(1L, "UTC", 0, friday),
            hour = 18,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        assertFalse(WeekBoard.leftoverBelongsOn(saturday, leftover, listOf(occ), listOf(rule)))
        assertTrue(
            WeekBoard.leftoverBelongsOn(
                friday,
                leftover.copy(epochDay = friday, dayOfWeek = Weekday.FRIDAY),
                listOf(occ),
                listOf(rule),
            ),
        )
    }

    @Test
    fun summaryCountsBlocksNotLeftoverPins() {
        val weekStart = 20_000L
        val rule = ScheduleRule(
            id = "r",
            weekday = Weekday.MONDAY,
            hour = 18,
            minute = 0,
            modality = ScheduleModality.STRENGTH,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val planned = ScheduleOccurrence(
            id = "p",
            ruleId = "r",
            status = OccurrenceStatus.PLANNED,
            captured = CapturedCivilTime(1L, "UTC", 0, weekStart),
            hour = 18,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val done = planned.copy(
            id = "d",
            captured = planned.captured.copy(localEpochDay = weekStart + 1),
            status = OccurrenceStatus.DONE,
        )
        val cells = WeekBoard.forWeek(weekStart, listOf(planned, done), listOf(rule))
        assertEquals("2 planned · 1 completed · 0 skipped this week", WeekBoard.summary(cells))
    }

    @Test
    fun aMovedRowVacatesItsDay() {
        val weekStart = 20_000L
        val rule = ScheduleRule(
            id = "r",
            weekday = Weekday.MONDAY,
            hour = 18,
            minute = 0,
            modality = ScheduleModality.STRENGTH,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        // Friday's block moved onto Saturday (ADR-019): old row MOVED, new PLANNED.
        val moved = ScheduleOccurrence(
            id = "occ-r-fri",
            ruleId = "r",
            status = OccurrenceStatus.MOVED,
            captured = CapturedCivilTime(1L, "UTC", 0, weekStart + 4),
            hour = 18,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val relocated = moved.copy(
            id = "occ-r-sat",
            status = OccurrenceStatus.PLANNED,
            captured = moved.captured.copy(localEpochDay = weekStart + 5),
        )
        val cells = WeekBoard.forWeek(weekStart, listOf(moved, relocated), listOf(rule))
        // One block in the week, not two — and the vacated Friday reads rest,
        // never a permanently red "none done".
        assertEquals("1 planned · 0 completed · 0 skipped this week", WeekBoard.summary(cells))
        assertEquals(DayFill.EMPTY, cells[4].fill)
        assertEquals(WeekBoard.REST, cells[4].caption)
        assertEquals(DayFill.NONE, cells[5].fill)
    }

    @Test
    fun twoADayLosesItsMarkWhenOneRowMovesAway() {
        val day = 20_000L
        val cardio = ScheduleOccurrence(
            id = "c",
            ruleId = "rc",
            status = OccurrenceStatus.PLANNED,
            captured = CapturedCivilTime(1L, "UTC", 0, day),
            hour = 7,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val movedLift = cardio.copy(id = "s", ruleId = "rs", status = OccurrenceStatus.MOVED, hour = 18)
        assertEquals(setOf(day), DailyAgenda.twoADayEpochDays(listOf(cardio, movedLift, movedLift.copy(id = "s2", status = OccurrenceStatus.PLANNED))))
        assertEquals(emptySet<Long>(), DailyAgenda.twoADayEpochDays(listOf(cardio, movedLift)))
    }

    @Test
    fun resolvedBlocksKeepCompletedAndSkippedExerciseDistinct() {
        val items = listOf(item("done", OccurrenceStatus.DONE), item("skip", OccurrenceStatus.SKIPPED))
        val cells = WeekBoard.forWeek(
            weekStartEpochDay = 20_000L,
            occurrences = items.map { it.occurrence },
            rules = items.mapNotNull { it.rule },
        )
        val day = cells.first()
        assertEquals(DayFill.ALL, day.fill)
        assertEquals(2, day.plannedCount)
        assertEquals(2, day.resolvedCount)
        assertEquals(1, day.completedCount)
        assertEquals(1, day.skippedCount)
        assertEquals(0, day.missedCount)
        assertEquals("2 activities", day.caption)
        assertEquals("1 completed · 1 skipped", WeekBoard.status(day))
        assertEquals("2 planned · 1 completed · 1 skipped this week", WeekBoard.summary(cells))
    }

    @Test
    fun allSkippedIsResolvedWithoutClaimingCompletedExercise() {
        val items = listOf(item("skip-a", OccurrenceStatus.SKIPPED), item("skip-b", OccurrenceStatus.SKIPPED))
        val cells = WeekBoard.forWeek(
            weekStartEpochDay = 20_000L,
            occurrences = items.map { it.occurrence },
            rules = items.mapNotNull { it.rule },
        )
        val day = cells.first()
        assertEquals(DayFill.ALL, day.fill)
        assertEquals(2, day.resolvedCount)
        assertEquals(0, day.completedCount)
        assertEquals("2 skipped", WeekBoard.status(day))
        assertEquals("2 planned · 0 completed · 2 skipped this week", WeekBoard.summary(cells))
    }

    @Test
    fun missedAndRemainingWorkStayUnresolvedWhileMovedWorkVacatesTheCount() {
        val items = listOf(
            item("missed", OccurrenceStatus.MISSED),
            item("remaining", OccurrenceStatus.PLANNED),
            item("moved", OccurrenceStatus.MOVED),
        )
        val cells = WeekBoard.forWeek(
            weekStartEpochDay = 20_000L,
            occurrences = items.map { it.occurrence },
            rules = items.mapNotNull { it.rule },
        )
        val day = cells.first()
        assertEquals(DayFill.NONE, day.fill)
        assertEquals(2, day.plannedCount)
        assertEquals(0, day.resolvedCount)
        assertEquals(0, day.completedCount)
        assertEquals(0, day.skippedCount)
        assertEquals(1, day.missedCount)
        assertEquals("1 missed · 1 planned", WeekBoard.status(day))
        assertEquals("2 planned · 0 completed · 0 skipped this week", WeekBoard.summary(cells))
        assertEquals(WeekBoard.REST, WeekBoard.status(cells[1]))
    }

    private fun item(
        id: String,
        status: OccurrenceStatus,
        modality: ScheduleModality = ScheduleModality.STRENGTH,
        routineName: String? = null,
        templateId: String? = null,
        ruleId: String = "r-$id",
    ) = AgendaItem(
        occurrence = ScheduleOccurrence(
            id = id,
            ruleId = ruleId,
            status = status,
            captured = CapturedCivilTime(1L, "UTC", 0, 20_000L),
            hour = 18,
            minute = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        ),
        rule = ScheduleRule(
            id = ruleId,
            weekday = Weekday.MONDAY,
            hour = 18,
            minute = 0,
            modality = modality,
            templateId = templateId,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        ),
        routineName = routineName,
    )
}

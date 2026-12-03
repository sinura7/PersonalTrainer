package com.sinura.personaltrainer.ui.home

import androidx.compose.ui.test.onFirst
import com.sinura.personaltrainer.ui.start.RecordingStartGate
import com.sinura.personaltrainer.ui.start.StartChooser
import com.sinura.personaltrainer.ui.start.StartTags
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sinura.personaltrainer.data.local.GymSeed
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.AgendaItem
import com.sinura.personaltrainer.domain.CapturedCivilTime
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.ExtraEquipment
import com.sinura.personaltrainer.domain.HomeStartCopy
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.PlanDayCopy
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.RoutineExercise
import com.sinura.personaltrainer.domain.ScheduleConfidence
import com.sinura.personaltrainer.domain.ScheduleKind
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.ScheduleOccurrence
import com.sinura.personaltrainer.domain.ScheduleRule
import com.sinura.personaltrainer.domain.SessionFocusKind
import com.sinura.personaltrainer.domain.HistoryKind
import com.sinura.personaltrainer.domain.SessionOrderCopy
import com.sinura.personaltrainer.domain.SessionSummary
import com.sinura.personaltrainer.domain.SuggestedTrainingDay
import com.sinura.personaltrainer.domain.WeekTwoCopy
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.components.ConfirmActionTags
import com.sinura.personaltrainer.ui.components.GymTags
import com.sinura.personaltrainer.ui.plan.ExtraEquipmentTags
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P9.6 Home / FND-021 / FND-022: Start and last-session tiles stay named
 * at 360 dp through font 2.0. TalkBack reads the merged tile, not a
 * silent numeral. Home does not repeat tab destinations.
 */
@RunWith(AndroidJUnit4::class)
class HomePassInstrumentedTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun mastheadHasNoSettingsGear() {
        setConstrainedContent(fontScale = 1f) {
            HomeMasthead(epochDay = TODAY, headline = "Push day")
        }
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.onNodeWithText("Push day").assertIsDisplayed()
    }

    @Test
    fun startAndFreeStayNamedAt360Font2() {
        setConstrainedContent(fontScale = 2f) {
            ThisWeekCard(
                day = TODAY_DAY,
                nextDay = null,
                loggedToday = false,
                lifts = listOf("Bench press", "Chest-supported row", "Cable fly"),
                reason = "Chest is due.",
                sessionLive = false,
                hasRoutines = true,
                onPrimary = {},
                onStartFree = {},
            )
        }
        compose.onNodeWithTag(HomeTags.SESSION).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start today's planned session").assertIsDisplayed()
        compose.onNodeWithText("Start").assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
    }

    @Test
    fun fallbackVoltOpensStartConfirmAndDoesNotStartUntilConfirm() {
        var started = false
        setConstrainedContent(fontScale = 1f) {
            ThisWeekCard(
                day = TODAY_DAY,
                nextDay = null,
                loggedToday = false,
                lifts = listOf("Squat", "Row"),
                reason = null,
                sessionLive = false,
                hasRoutines = true,
                routines = listOf(PUSH_ROUTINE),
                onPrimary = { started = true },
                onStartFree = {},
            )
        }
        compose.onNodeWithText("Start Upper strength?").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.SESSION).performClick()
        compose.onNodeWithText("Start Upper strength?").assertIsDisplayed()
        assertLiftLineVisible("1 Squat")
        assertLiftLineVisible("2 Row")
        assertConfirmLineVisible("2 lifts · about 13 min")
        org.junit.Assert.assertFalse(started)
        compose.onNodeWithTag(ConfirmActionTags.CONFIRM).performClick()
        org.junit.Assert.assertTrue(started)
    }

    @Test
    fun fallbackStartConfirmCancelDoesNotStart() {
        var started = false
        setConstrainedContent(fontScale = 1f) {
            ThisWeekCard(
                day = TODAY_DAY,
                nextDay = null,
                loggedToday = false,
                lifts = listOf("Squat", "Row"),
                reason = null,
                sessionLive = false,
                hasRoutines = true,
                routines = listOf(PUSH_ROUTINE),
                onPrimary = { started = true },
                onStartFree = {},
            )
        }
        compose.onNodeWithTag(HomeTags.START).performClick()
        compose.onNodeWithText("Start Upper strength?").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.SESSION).performClick()
        compose.onNodeWithText("Start Upper strength?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Start Upper strength?").assertDoesNotExist()
        org.junit.Assert.assertFalse(started)
    }

    @Test
    fun agendaStartAndFreeStayNamedAt360Font2() {
        setConstrainedContent(fontScale = 2f) {
            DailyAgendaCard(
                items = listOf(STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
        compose.onNodeWithText(SessionOrderCopy.AGENDA_SEPARATE).assertDoesNotExist()
    }

    @Test
    fun twoADayKeepsOneVoltAndShowsTheLiftOrder() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(CARDIO_ITEM, STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
        compose.onNodeWithText("Start Push").assertDoesNotExist()
        compose.onNodeWithText("Start Cardio").assertDoesNotExist()
        compose.onNodeWithText(SessionOrderCopy.AGENDA_SEPARATE).assertIsDisplayed()
        compose.onNodeWithText("1 Squat").assertIsDisplayed()
        compose.onNodeWithText("2 Row").assertIsDisplayed()
    }

    @Test
    fun dayStackKeepsOneVoltOnTheFirstStrength() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(CARDIO_ITEM, STRENGTH_ITEM, EXTRA_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE, EXTRA_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithText(SessionOrderCopy.FREE_WORKOUT).assertIsDisplayed()
        compose.onNodeWithText("Start Cardio").assertDoesNotExist()
        compose.onNodeWithText("Start Monday extra").assertDoesNotExist()
        compose.onNodeWithText(SessionOrderCopy.AGENDA_SEPARATE).assertIsDisplayed()
        compose.onNodeWithText("1 Reverse hyper").assertIsDisplayed()
    }

    @Test
    fun agendaRowsOmitClocksAndOfferReorderWhenTheDayCanBeEdited() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(CARDIO_ITEM, STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
                canEditDay = true,
            )
        }
        compose.onNodeWithText("Push").assertIsDisplayed()
        compose.onNodeWithText("Cardio").assertIsDisplayed()
        compose.onNodeWithText("6 PM", substring = true).assertDoesNotExist()
        compose.onNodeWithText("7 AM", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Move Cardio down").assertIsDisplayed()
        compose.onNodeWithContentDescription("Move Push up").assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithText(PlanDayCopy.ADD).assertDoesNotExist()
    }

    @Test
    fun startSheetOffersFreeRoutinesCardioAndExtra() {
        val gate = RecordingStartGate()
        setConstrainedContent(fontScale = 1f) {
            StartChooser(
                onDismiss = {},
                onWorkoutStarted = {},
                gate = gate,
                gyms = SEEDED_GYMS,
            )
        }
        compose.onNodeWithTag(StartTags.SHEET).assertIsDisplayed()
        // Empty stays shut until a gym. Cardio, Extra, and Mixed are tiles and do not wait.
        compose.onNodeWithTag(StartTags.START_EMPTY).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag(StartTags.START_TILE_CARDIO).performScrollTo().assertIsEnabled()
        compose.onNodeWithTag(StartTags.START_TILE_WARMUP).performScrollTo().assertIsEnabled()
        compose.onNodeWithTag(StartTags.LOG_MIXED).performScrollTo().assertIsEnabled()
        pickRequiredGym(gate)
        compose.onNodeWithTag(StartTags.START_EMPTY).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Routine", ignoreCase = true).onFirst().performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(StartTags.START_TILE_CARDIO).performScrollTo().performClick()
        compose.onNodeWithTag(StartTags.CARDIO_PAGE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(StartTags.OTHER_BACK).performScrollTo().performClick()
        compose.onNodeWithTag(StartTags.START_TILE_WARMUP).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(PlanDayCopy.ADD).assertDoesNotExist()
    }

    @Test
    fun startSheetFreeStartsImmediately() {
        val gate = RecordingStartGate()
        setConstrainedContent(fontScale = 1f) {
            StartChooser(
                onDismiss = {},
                onWorkoutStarted = {},
                gate = gate,
                gyms = SEEDED_GYMS,
            )
        }
        pickRequiredGym(gate)
        org.junit.Assert.assertTrue(gate.starts.isEmpty())
        compose.onNodeWithTag(StartTags.START_EMPTY).performScrollTo().performClick()
        org.junit.Assert.assertEquals(listOf("free:$westonId"), gate.starts)
    }

    @Test
    fun startSheetExtraShowsPackPictures() {
        val gate = RecordingStartGate()
        setConstrainedContent(fontScale = 1f) {
            StartChooser(
                onDismiss = {},
                onWorkoutStarted = {},
                gate = gate,
                gyms = SEEDED_GYMS,
            )
        }
        compose.onNodeWithTag(StartTags.START_TILE_WARMUP).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(ExtraEquipment.PICK.uppercase()).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(ExtraEquipment.NONE.label).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(ExtraEquipment.MACHINES.label).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(ExtraEquipment.MIXED.label).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Golf warm-up").assertDoesNotExist()
        compose.onNodeWithTag(ExtraEquipmentTags.choice(ExtraEquipment.MIXED)).performClick()
        // Expand the native sheet before traversing the longer pack list.
        compose.onNodeWithTag(StartTags.SHEET).performTouchInput { swipeUp() }
        compose.onNodeWithText("Golf warm-up").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Lower-body warm-up").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Shoulder warm-up").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Stretch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun startSheetExtraNoneHidesMachineCore() {
        val gate = RecordingStartGate()
        setConstrainedContent(fontScale = 1f) {
            StartChooser(
                onDismiss = {},
                onWorkoutStarted = {},
                gate = gate,
                gyms = SEEDED_GYMS,
            )
        }
        compose.onNodeWithTag(StartTags.START_TILE_WARMUP).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag(ExtraEquipmentTags.choice(ExtraEquipment.NONE)).performClick()
        compose.onNodeWithText("Dead bugs, planks, an ab wheel. No machine.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Crunches and leg raises. Not a static hold.", substring = true)
            .assertDoesNotExist()
    }

    @Test
    fun emptyDayBoardKeepsStartAWorkout() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
    }

    @Test
    fun emptyEditableDayHasNoAddRow() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                today = TODAY,
                canEditDay = true,
            )
        }
        compose.onNodeWithText(PlanDayCopy.ADD).assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
        compose.onNodeWithText(HomeStartCopy.EMPTY_BODY).assertIsDisplayed()
    }

    @Test
    fun weekStripCaptionsSaturdayRestWhenFridayHoldsTheWorkout() {
        val friday = 20_000L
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
        val cells = com.sinura.personaltrainer.domain.WeekBoard.forWeek(
            weekStart,
            listOf(occ),
            listOf(rule),
            mapOf("r-friday" to "Friday"),
        )
        setConstrainedContent(fontScale = 1f) {
            com.sinura.personaltrainer.ui.components.WeekStrip(
                cells = cells,
                today = saturday,
                selected = saturday,
                onSelectDay = {},
            )
        }
        compose.onNodeWithTag(
            com.sinura.personaltrainer.ui.components.WeekStripTags.cell(saturday),
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(
            com.sinura.personaltrainer.ui.components.WeekStripTags.cell(saturday),
        ).assertTextContains("Rest", substring = true)
        compose.onNodeWithTag(
            com.sinura.personaltrainer.ui.components.WeekStripTags.cell(friday),
        ).performScrollTo().assertIsDisplayed().assertTextContains("Workout", substring = true)
    }

    @Test
    fun emptyWeekReplayStaysNamedAt360Font2() {
        setConstrainedContent(fontScale = 2f) {
            ThisWeekCard(
                day = null,
                nextDay = null,
                loggedToday = false,
                lifts = emptyList(),
                reason = null,
                sessionLive = false,
                hasRoutines = true,
                onPrimary = {},
                onStartFree = {},
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithContentDescription("Start a workout").assertIsDisplayed()
    }

    @Test
    fun offPlanLoggedShowsDoneRowAndHidesEmptyCopy() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                offPlanLogged = listOf(OFF_PLAN_SUMMARY),
            )
        }
        compose.onNodeWithText(PlanDayCopy.EMPTY).assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.loggedSession(OFF_PLAN_SUMMARY.id)).assertIsDisplayed()
        compose.onNodeWithText("Push").assertIsDisplayed()
    }

    @Test
    fun offPlanLoggedTapCallsOnOpenSession() {
        var opened: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                offPlanLogged = listOf(OFF_PLAN_SUMMARY),
                onOpenSession = { opened = it },
            )
        }
        compose.onNodeWithTag(HomeTags.loggedSession(OFF_PLAN_SUMMARY.id)).performClick()
        org.junit.Assert.assertEquals(OFF_PLAN_SUMMARY.id, opened)
    }

    @Test
    fun donePlannedRowTapOpensCompletedSession() {
        var opened: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(DONE_STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                summariesById = mapOf("session-done" to OFF_PLAN_SUMMARY.copy(id = "session-done")),
                onOpenSession = { opened = it },
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.agendaRow("occ-done")).performClick()
        org.junit.Assert.assertEquals("session-done", opened)
    }

    @Test
    fun plannedRowOpensStartConfirmAndDoesNotStartUntilConfirm() {
        var started: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = { started = it },
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithText("Start Push?").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).performClick()
        compose.onNodeWithText("Start Push?").assertIsDisplayed()
        assertLiftLineVisible("1 Squat")
        assertLiftLineVisible("2 Row")
        assertConfirmLineVisible("2 lifts · about 13 min")
        org.junit.Assert.assertNull(started)
        compose.onNodeWithTag(ConfirmActionTags.CONFIRM).performClick()
        org.junit.Assert.assertEquals("occ-pm", started)
    }

    @Test
    fun startConfirmCancelDoesNotStart() {
        var started: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = { started = it },
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).performClick()
        compose.onNodeWithText("Start Push?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Start Push?").assertDoesNotExist()
        org.junit.Assert.assertNull(started)
    }

    @Test
    fun plannedRowStartDoesNotUseTheFreestyleVolt() {
        var started: String? = null
        var free = false
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(CARDIO_ITEM, STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = { started = it },
                onStartFree = { free = true },
                routines = listOf(PUSH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).performClick()
        compose.onNodeWithText("Start Push?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag(HomeTags.START).performClick()
        org.junit.Assert.assertTrue(free)
        org.junit.Assert.assertNull(started)
    }

    @Test
    fun dayStackPrefersWorkoutOverStretchOnTheVolt() {
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(CARDIO_ITEM, STRENGTH_ITEM, STRETCH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE, STRETCH_ROUTINE),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.START).assertIsDisplayed()
        compose.onNodeWithText(SessionOrderCopy.FREE_WORKOUT).assertIsDisplayed()
        compose.onNodeWithText("Start Stretch").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.agendaRow("occ-stretch")).assertIsDisplayed()
    }

    @Test
    fun stillOpenLeftoverConfirmsAsDoItToday() {
        var started: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = { started = it },
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                stillOpen = listOf(STRENGTH_ITEM),
                today = TODAY + 1,
            )
        }
        compose.onNodeWithTag(HomeTags.STILL_OPEN).assertIsDisplayed()
        compose.onNodeWithText(com.sinura.personaltrainer.domain.MoveToToday.STILL_OPEN_BODY).assertIsDisplayed()
        compose.onNodeWithText("Friday  ·  Push").assertIsDisplayed()
        compose.onNodeWithText(com.sinura.personaltrainer.domain.MoveToToday.DO_IT_TODAY).assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.skipRow("occ-pm")).assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).performClick()
        compose.onNodeWithText("Do Push today?").assertIsDisplayed()
        compose.onNodeWithText("This was Friday", substring = true).fetchSemanticsNode()
        org.junit.Assert.assertNull(started)
        compose.onNodeWithTag(ConfirmActionTags.CONFIRM).performClick()
        org.junit.Assert.assertEquals("occ-pm", started)
    }

    @Test
    fun stillOpenSkipLeavesTheLeftover() {
        var skipped: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = emptyList(),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                stillOpen = listOf(STRENGTH_ITEM),
                today = TODAY + 1,
                onSkipOccurrence = { skipped = it },
            )
        }
        compose.onNodeWithTag(HomeTags.skipRow("occ-pm")).performClick()
        org.junit.Assert.assertEquals("occ-pm", skipped)
    }

    @Test
    fun leftoverOnPastDayBoardConfirmsAsDoItToday() {
        var started: String? = null
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = { started = it },
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE),
                today = TODAY + 1,
            )
        }
        compose.onNodeWithText(com.sinura.personaltrainer.domain.MoveToToday.DO_IT_TODAY).assertIsDisplayed()
        compose.onNodeWithText("Start Push").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).performClick()
        compose.onNodeWithText("Do Push today?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        org.junit.Assert.assertNull(started)
        compose.onNodeWithText("Do Push today?").assertDoesNotExist()
    }

    @Test
    fun todayWorkoutKeepsStartWhileStillOpenShowsLeftover() {
        val leftover = EXTRA_ITEM.copy(
            occurrence = EXTRA_ITEM.occurrence.copy(
                id = "occ-leftover",
                captured = EXTRA_ITEM.occurrence.captured.copy(localEpochDay = TODAY - 1),
            ),
        )
        setConstrainedContent(fontScale = 1f) {
            DailyAgendaCard(
                items = listOf(STRENGTH_ITEM),
                sessionLive = false,
                onStartOccurrence = {},
                onStartFree = {},
                routines = listOf(PUSH_ROUTINE, EXTRA_ROUTINE),
                stillOpen = listOf(leftover),
                today = TODAY,
            )
        }
        compose.onNodeWithTag(HomeTags.agendaRow("occ-pm")).assertIsDisplayed()
        compose.onNodeWithText("Do Push today").assertDoesNotExist()
        compose.onNodeWithTag(HomeTags.STILL_OPEN).assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.agendaRow("occ-leftover")).assertIsDisplayed()
        compose.onNodeWithTag(HomeTags.skipRow("occ-leftover")).assertIsDisplayed()
    }

    /**
     * Confirm re-lists the same numbered lifts the card already shows.
     * Compose 1.11's [assertIsDisplayed] refuses a matcher that hits two
     * nodes, so presence of the line is the assertion.
     */
    /**
     * The confirm's own copy of a line. The day block under the dialog now says the same
     * `2 lifts · about 13 min` on purpose (one `DayBlockCopy.meta` for both), so a bare text
     * match finds two nodes; the assertion is about the dialog.
     */
    private fun assertConfirmLineVisible(line: String) {
        compose.onAllNodesWithText(line, substring = true)
            .filterToOne(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    /**
     * Empty workout stays disabled until the sheet's gym list calls
     * [RecordingStartGate.setChooserGym]. Cardio does not. The pick is the seeded Weston row.
     */
    private fun pickRequiredGym(gate: RecordingStartGate) {
        compose.onNodeWithTag(StartTags.GYM_GROUP).performScrollTo().assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(GymTags.row(westonId)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(StartTags.START_EMPTY).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag(StartTags.START_TILE_CARDIO).performScrollTo().assertIsEnabled()
        org.junit.Assert.assertNull(gate.chooserGymId.value)
        compose.onNodeWithTag(GymTags.row(westonId)).performScrollTo().performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(westonId, gate.chooserGymId.value)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(StartTags.START_EMPTY) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(StartTags.START_EMPTY).performScrollTo().assertIsEnabled()
    }

    private fun assertLiftLineVisible(line: String) {
        org.junit.Assert.assertTrue(
            "$line missing from confirm",
            compose.onAllNodesWithText(line, substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun setConstrainedContent(fontScale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            PersonalTrainerTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale = fontScale),
                    LocalWeightUnit provides WeightUnit.KG,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.size(360.dp, 800.dp)) {
                            Column { content() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val TODAY = 20_000L
        val westonId: String = GymSeed.ROWS.first { it.id == "gym-af-weston" }.id
        val SEEDED_GYMS = GymSeed.ROWS.map {
            Gym(id = it.id, name = it.name, shortName = it.shortName, badge = it.badge, sortOrder = it.sortOrder, archived = false)
        }
        val OFF_PLAN_SUMMARY = SessionSummary(
            id = "session-off-plan",
            routineId = "r-push",
            routineName = "Push",
            date = 1L,
            finishedAt = 2L,
            durationMinutes = 45,
            workingSets = 12,
            volumeKg = 8000.0,
            localEpochDay = TODAY,
            kind = HistoryKind.WORKOUT,
        )
        val DONE_STRENGTH_ITEM = AgendaItem(
            occurrence = ScheduleOccurrence(
                id = "occ-done",
                ruleId = "rule-lift",
                status = OccurrenceStatus.DONE,
                captured = CapturedCivilTime(1L, "UTC", 0, TODAY),
                hour = 18,
                minute = 0,
                completedActivityId = "session-done",
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            rule = ScheduleRule(
                id = "rule-lift",
                weekday = Weekday.MONDAY,
                hour = 18,
                minute = 0,
                modality = ScheduleModality.STRENGTH,
                focusKind = SessionFocusKind.PUSH,
                routineId = "r-push",
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            routineName = "Push",
        )
        val STRENGTH_ITEM = AgendaItem(
            occurrence = ScheduleOccurrence(
                id = "occ-pm",
                ruleId = "rule-lift",
                status = OccurrenceStatus.PLANNED,
                captured = CapturedCivilTime(1L, "UTC", 0, TODAY),
                hour = 18,
                minute = 0,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            rule = ScheduleRule(
                id = "rule-lift",
                weekday = Weekday.MONDAY,
                hour = 18,
                minute = 0,
                modality = ScheduleModality.STRENGTH,
                focusKind = SessionFocusKind.PUSH,
                routineId = "r-push",
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
        val CARDIO_ITEM = AgendaItem(
            occurrence = ScheduleOccurrence(
                id = "occ-am",
                ruleId = "rule-cardio",
                status = OccurrenceStatus.PLANNED,
                captured = CapturedCivilTime(1L, "UTC", 0, TODAY),
                hour = 7,
                minute = 0,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            rule = ScheduleRule(
                id = "rule-cardio",
                weekday = Weekday.MONDAY,
                hour = 7,
                minute = 0,
                modality = ScheduleModality.CARDIO,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
        val EXTRA_ITEM = AgendaItem(
            occurrence = ScheduleOccurrence(
                id = "occ-extra",
                ruleId = "rule-extra",
                status = OccurrenceStatus.PLANNED,
                captured = CapturedCivilTime(1L, "UTC", 0, TODAY),
                hour = 20,
                minute = 0,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            rule = ScheduleRule(
                id = "rule-extra",
                weekday = Weekday.MONDAY,
                hour = 20,
                minute = 0,
                modality = ScheduleModality.STRENGTH,
                routineId = "r-extra",
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            routineName = "Monday extra",
        )
        val STRETCH_ITEM = AgendaItem(
            occurrence = ScheduleOccurrence(
                id = "occ-stretch",
                ruleId = "rule-stretch",
                status = OccurrenceStatus.PLANNED,
                captured = CapturedCivilTime(1L, "UTC", 0, TODAY),
                hour = 20,
                minute = 0,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            rule = ScheduleRule(
                id = "rule-stretch",
                weekday = Weekday.MONDAY,
                hour = 20,
                minute = 0,
                modality = ScheduleModality.STRENGTH,
                routineId = "r-stretch",
                templateId = ScheduleKind.aux("stretch"),
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            routineName = "Stretch",
        )
        val PUSH_ROUTINE = Routine(
            id = "r-push",
            name = "Push",
            notes = "",
            createdAt = 0L,
            updatedAt = 0L,
            exercises = listOf("Squat", "Row").mapIndexed { index, name ->
                RoutineExercise(
                    id = "item-$index",
                    routineId = "r-push",
                    exercise = Exercise(
                        id = "ex-$index",
                        name = name,
                        muscleGroup = "Quads",
                        notes = "",
                        isCustom = false,
                    ),
                    sortOrder = index,
                    targetSets = 3,
                    targetReps = 5,
                    targetWeightKg = null,
                    restSeconds = 90,
                )
            },
        )
        val EXTRA_ROUTINE = Routine(
            id = "r-extra",
            name = "Monday extra",
            notes = "",
            createdAt = 0L,
            updatedAt = 0L,
            exercises = listOf("Reverse hyper").mapIndexed { index, name ->
                RoutineExercise(
                    id = "extra-$index",
                    routineId = "r-extra",
                    exercise = Exercise(
                        id = "ex-extra-$index",
                        name = name,
                        muscleGroup = "Lower back",
                        notes = "",
                        isCustom = false,
                    ),
                    sortOrder = index,
                    targetSets = 3,
                    targetReps = 10,
                    targetWeightKg = null,
                    restSeconds = 90,
                )
            },
        )
        val STRETCH_ROUTINE = Routine(
            id = "r-stretch",
            name = "Stretch",
            notes = "",
            createdAt = 0L,
            updatedAt = 0L,
            exercises = listOf("Calf stretch", "Couch stretch").mapIndexed { index, name ->
                RoutineExercise(
                    id = "stretch-$index",
                    routineId = "r-stretch",
                    exercise = Exercise(
                        id = "ex-stretch-$index",
                        name = name,
                        muscleGroup = "Hips",
                        notes = "",
                        isCustom = false,
                    ),
                    sortOrder = index,
                    targetSets = 1,
                    targetReps = 8,
                    targetWeightKg = null,
                    restSeconds = 20,
                )
            },
        )
        val TODAY_DAY = SuggestedTrainingDay(
            epochDay = TODAY,
            dayOfWeek = Weekday.MONDAY,
            isRest = false,
            focusKind = SessionFocusKind.PUSH,
            focusTitle = "Push",
            routineId = "r-push",
            routineName = "Upper strength",
            reason = "Chest is due.",
            emphasisMuscles = emptyList(),
            confidence = ScheduleConfidence.HIGH,
        )
    }
}

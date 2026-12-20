package com.sinura.personaltrainer.ui.workout

import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sinura.personaltrainer.testutil.openFinishFromOverflow
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.data.local.dao.WorkoutDao
import com.sinura.personaltrainer.data.local.entity.SetLogEntity
import com.sinura.personaltrainer.domain.SetStopwatchCopy
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.RestHonestyCopy
import com.sinura.personaltrainer.domain.RestNotificationCopy
import com.sinura.personaltrainer.domain.RestTimer
import com.sinura.personaltrainer.domain.RpeCopy
import com.sinura.personaltrainer.domain.SetMicroRecCopy
import com.sinura.personaltrainer.domain.TrainingGoal
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.testutil.TestSetInput
import com.sinura.personaltrainer.testutil.seedTestWorkout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * The floor's rest, effort and coach wiring, proved by tapping it: ActiveWorkoutScreen
 * through the real ViewModel, Room and rest timer, as FloorScreenWiringRenderTest composes
 * it. Each wire is a tap and the state it reaches: Start rest runs the clock, the idle
 * card's sheet names the next rest, ±15 and Skip reach the running rest, Time set runs the
 * set stopwatch, an effort chip writes the draft, Apply copies the coach's call into it.
 *
 * These were lines of ActiveWorkoutScreen.kt and WorkoutDock.kt (`onStartRest =
 * viewModel::startSelectedRest`, `onSelectRestDuration = viewModel::selectRestDuration`,
 * `onNudgeRest = viewModel::nudgeRest`, `onRpe = viewModel::setRpe`, `recommendedRpe =
 * microRec?.nextRpe`, `onApply = viewModel::applyMicroRec`, `compact = coachCompact`,
 * `BackHandler(…) { keepAndExit() }`). A renamed reference failed those lines while a broken
 * tap passed; W1b reworded the rest controls and wired the coach goal against these taps.
 *
 * The phone check of 12 September rides along as behaviour, beside its source bans: the
 * header's X and system Back leave with the session kept and no popup, Finish owns the end,
 * and no idle "Start next" is offered anywhere on the floor.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class FloorRestAndCoachWiringRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var deps: FakeAppDependencies
    private val viewModels = mutableListOf<ActiveWorkoutViewModel>()
    private var exits = 0

    /** When set, a set's row waits here before it is written: a save the lifter is waiting on. */
    private var insertGate: CompletableDeferred<Unit>? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher(scheduler = TestCoroutineScheduler()))
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            workoutDaoDecorator = { real -> GatedInserts(real) },
        )
        runBlocking { deps.preferencesRepository.setWeightUnit(WeightUnit.LBS) }
    }

    @After
    fun tearDown() {
        insertGate?.complete(Unit)
        runBlocking { viewModels.forEach { it.clearAndJoinForTest() } }
        viewModels.clear()
        deps.restTimerController.stop()
        deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun startRestOnTheIdleCardRunsTheRestClockAndNothingOffersStartNext() {
        batteryRuleAlreadyRead()
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertIsDisplayed()
        assertNoStartNext()
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.running }
        compose.onNodeWithTag(WorkoutTestTags.REST_BAR).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertDoesNotExist()
    }

    @Test
    fun aRunningRestIsTheCurrentLiftsAloneInTheSwitcher() {
        // The switcher's rows through the real screen: the current lift's rest is the one
        // running, and says so; every other lift names its own planned rest.
        batteryRuleAlreadyRead()
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1), withNextLift = true)
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.awaitThat(what = "the rest runs", now = vm.restTimerState::value) { vm.restTimerState.value.running }
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onNodeWithText(com.sinura.personaltrainer.domain.CurrentLiftCopy.SWITCH).performClick()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_SWITCHER).assertIsDisplayed()
        val current = compose.onNodeWithTag(WorkoutTestTags.liftRest(FLOOR_LIFT_ID), useUnmergedTree = true).mergedTexts().single()
        assertTrue("the current lift's rest is running, was \"$current\"", current.startsWith("Rest remaining: "))
        val other = compose.onNodeWithTag(WorkoutTestTags.liftRest(FLOOR_NEXT_LIFT_ID), useUnmergedTree = true).mergedTexts().single()
        assertEquals("the next lift names its planned rest", "Rest: ${RestTimer.formatClock(NEXT_LIFT_REST_S)}", other)
    }

    @Test
    fun withThePlannedSetsDoneTheFloorStillOffersNoStartNext() {
        // The idle "Start next" used to stand here, once the plan was met and rest was idle.
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(3), withNextLift = true)
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.primaryAction.value.kind == WorkoutPrimaryKind.NEXT_EXERCISE }
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.NEXT).assertIsDisplayed()
        assertNoStartNext()
    }

    @Test
    fun theIdleCardsSheetNamesTheNextRest() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        // A length the rest is not already set to, so the pick has to travel to count.
        assertTrue(vm.restTimerState.value.totalSeconds != 180)
        idleTile().performClick()
        compose.onNodeWithTag(SHEET).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasTestTag(SHEET))).performScrollToNode(hasText("3:00"))
        compose.onNode(hasText("3:00") and hasClickAction() and hasAnyAncestor(hasTestTag(SHEET))).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.totalSeconds == 180 }
        compose.waitForIdle()
        compose.onNodeWithTag(SHEET).assertDoesNotExist()
        idleTile(clock = "3:00").assertIsDisplayed()
        assertTrue("a preset names the rest; it does not start it", !vm.restTimerState.value.running)
    }

    @Test
    fun theSheetsStepAndCustomLengthWriteThePlannedRest() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        val planned = vm.restTimerState.value.totalSeconds
        idleTile().performClick()
        // The sheet's +15 steps the planned rest through the ViewModel's nudge.
        compose.onNodeWithTag("workout-rest-sheet-plus").performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.totalSeconds == planned + 15 }
        // Off the presets now, the Custom chip (at the end of the preset row) carries the
        // stepped length.
        val stepped = RestTimer.formatClock(planned + 15)
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasTestTag(SHEET))).performScrollToNode(hasText(stepped))
        compose.onNode(hasText(stepped) and hasClickAction() and hasAnyAncestor(hasTestTag(SHEET))).assertIsDisplayed()
        compose.holdingTheClock {
            compose.onNode(hasText(stepped) and hasClickAction() and hasAnyAncestor(hasTestTag(SHEET))).performSemanticsAction(SemanticsActions.OnClick)
            compose.settle()
            compose.onNode(hasSetTextAction()).performTextReplacement("2:30")
            compose.settle()
            compose.onNodeWithText("Set").performSemanticsAction(SemanticsActions.OnClick)
            compose.settle()
        }
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.totalSeconds == 150 }
        compose.onNodeWithTag(SHEET).assertDoesNotExist()
    }

    @Test
    fun theRunningRestStepsSkipsAndOpensTheLengthSheet() {
        batteryRuleAlreadyRead()
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.running }
        val started = vm.restTimerState.value.remainingSeconds
        compose.onNodeWithTag(WorkoutTestTags.REST_PLUS).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.remainingSeconds == started + 15 }
        compose.onNodeWithTag(WorkoutTestTags.REST_SKIP).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.restTimerState.value.running }
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertIsDisplayed()
        // v4: no rest page. The running bar's clock opens the length sheet in place.
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.running }
        compose.onNodeWithTag(WorkoutTestTags.REST_CLOCK).performClick()
        compose.settle()
        compose.onNodeWithTag(SHEET).assertIsDisplayed()
    }

    @Test
    fun theFirstRestNamesTheBatteryRuleUntilItIsAcknowledged() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.batteryHint }
        compose.onNodeWithTag("workout-rest-battery").assertIsDisplayed()
        compose.onNode(hasText("Got it") and hasClickAction()).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.restTimerState.value.batteryHint }
        compose.onNodeWithTag(WorkoutTestTags.REST_BAR).assertIsDisplayed()
    }

    @Test
    fun timeSetRunsTheSetStopwatchAndStopEndsIt() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.START_SET_CLOCK).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.setStopwatch.value.running }
        compose.onNodeWithTag(WorkoutTestTags.HOLD_CLOCK).assertIsDisplayed()
        compose.onNode(hasText("SET TIME"), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertDoesNotExist()
        compose.onNodeWithTag(STOP).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.setStopwatch.value.running }
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertIsDisplayed()
    }

    @Test
    fun aHoldLiftOffersNoTimeSetAndItsClockCountsDownInTheDock() {
        val vm = openPlank()
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.START_SET_CLOCK).assertDoesNotExist()
        val target = checkNotNull(vm.uiState.value.draft.durationSeconds)
        vm.pickEffortIfNeeded()
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.holdTimer.value.running }
        compose.waitForIdle()
        // The tap starts GET READY first (P2b): the bar counts the lead-in down with Cancel in its
        // Stop slot, and the hold's own countdown follows it; the characterisation tests hold the
        // hand-over on a controllable clock, the render holds what the dock draws at the tap.
        compose.onNodeWithTag(WorkoutTestTags.HOLD_CLOCK).assertIsDisplayed()
        compose.onNode(hasText(HoldWork.LEAD_IN_KICKER), useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodes(hasText("HOLD"), useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag(STOP).assertIsDisplayed().assert(hasText(SetStopwatchCopy.CANCEL_LEAD_IN))
        assertTrue("the hold's target is armed behind the lead-in", vm.holdTimer.value.totalSeconds == target)
    }

    /**
     * Audit DM-1: a hold is logged in seconds with no reps, and the coach counts reps. Before
     * the first hold its card offered "1 rep" with Apply. The card is not shown for a hold, and
     * Apply cannot give it a rep.
     */
    @Test
    fun beforeTheFirstHoldTheLogOffersNoRepAndApplyGivesNone() {
        val vm = openBodyweightPlank(loggedHold = false, heldLastTime = true)
        // Tall enough that the whole Log is composed, so an absent card is absent, not unscrolled.
        show(vm, heightDp = 1600)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        compose.waitForIdle()
        assertOnlyTheHoldHidesTheCard(vm)
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).assertDoesNotExist()
        compose.onAllNodesWithTag(WorkoutTestTags.TEMPO_LINE).assertCountEquals(0)

        vm.applyMicroRec()
        compose.waitForIdle()

        assertEquals("a hold's entry counts no reps", 0, vm.uiState.value.draft.reps)
    }

    /** After the first hold the card said "Hold 0 reps". It says nothing in reps now. */
    @Test
    fun afterAHoldTheLogSaysNothingInReps() {
        val vm = openBodyweightPlank(loggedHold = true, heldLastTime = false)
        show(vm, heightDp = 1600)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        compose.waitForIdle()
        assertOnlyTheHoldHidesTheCard(vm)
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).assertDoesNotExist()
        compose.onAllNodesWithTag(WorkoutTestTags.TEMPO_LINE).assertCountEquals(0)
        compose.onNodeWithTag(WorkoutTestTags.REPS_STEPPER).assertDoesNotExist()
    }

    /** The call would show on any other lift: a visible call, an entry that is not locked. */
    private fun assertOnlyTheHoldHidesTheCard(vm: ActiveWorkoutViewModel) {
        val call = checkNotNull(vm.microRec.value)
        assertTrue("the call itself is one the card shows", SetMicroRecCopy.visibleOnEntry(call))
        assertTrue("the entry is not locked", !vm.uiState.value.entryLocked)
    }

    @Test
    fun withRestAlertsOffTheDockSaysSo() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm, notificationsEnabled = false)
        compose.onNodeWithTag("workout-notif-recovery").assertIsDisplayed()
        compose.onNodeWithText(RestNotificationCopy.RECOVERY_TITLE, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertDoesNotExist()
    }

    @Test
    fun theRestAlertsFixOpensTheAppsNotificationSettings() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm, notificationsEnabled = false)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).clearNextStartedActivities()
        compose.onNodeWithTag("workout-notif-recovery").performClick()
        compose.waitForIdle()
        val opened = checkNotNull(shadowOf(app).nextStartedActivity) { "the fix opened nothing" }
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, opened.action)
        assertEquals(app.packageName, opened.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun aRunningRestThatMayNotSurviveLeavingTheAppSaysSo() {
        batteryRuleAlreadyRead()
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.START_REST).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.restTimerState.value.running }
        compose.onNodeWithTag(HONESTY).assertDoesNotExist()
        // The rest's row did not reach storage: the floor says the rest may be lost.
        deps.setRestPersistenceHealthy(false)
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.restTimerState.value.persistenceHealthy }
        compose.waitForIdle()
        compose.onNodeWithTag(HONESTY).assertIsDisplayed()
        compose.onNodeWithText(RestHonestyCopy.PERSISTENCE).assertIsDisplayed()
    }

    @Test
    fun afterAWarmupTheIdleCardSaysWarmupsDoNotStartRest() {
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(TestSetInput(weightKg = FLOOR_KG70, reps = 8, isWarmup = true)))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.REST_IDLE).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.START_REST).assertIsDisplayed()
        // After a warm-up the idle card says why rest did not start in place of "Planned".
        onIdleCard("Warm-ups do not start rest").assertIsDisplayed()
        assertTrue("a warm-up does not start rest", !vm.restTimerState.value.running)
    }

    @Test
    fun whileASaveIsUnderwayTheEffortChoicesAreLocked() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        scrollTo(WorkoutTestTags.RPE_TRACK)
        RpeCopy.VALUES.forEach { compose.onNodeWithTag(WorkoutTestTags.rpeChoice(it)).assertIsEnabled() }
        val gate = CompletableDeferred<Unit>().also { insertGate = it }
        vm.pickEffortIfNeeded()
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.entryLocked }
        compose.waitForIdle()
        scrollTo(WorkoutTestTags.RPE_TRACK)
        RpeCopy.VALUES.forEach { compose.onNodeWithTag(WorkoutTestTags.rpeChoice(it)).assertIsNotEnabled() }
        gate.complete(Unit)
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.uiState.value.entryLocked && vm.uiState.value.session?.sets?.size == 2 }
    }

    @Test
    fun whileASaveIsUnderwayTheCoachsCardDisablesInPlace() {
        // The card's rule, rewritten in W2b-4 to share shownNextSet with the rest page: the Log
        // keeps its entry lock on top, so the coach's call stands down while a set is being saved
        // and comes back when it lands (W2b-4 review, T2).
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        assertTempoCoachCardOnScreen(vm)
        val gate = CompletableDeferred<Unit>().also { insertGate = it }
        vm.pickEffortIfNeeded()
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.entryLocked }
        compose.waitForIdle()
        val call = vm.microRec.value
        assertTrue("the coach still has a call behind the lock", call != null)
        // A call the card would show anywhere else: the lock is the only reason it stands down.
        assertTrue("the call is one the card shows on entry", SetMicroRecCopy.visibleOnEntry(call!!))
        // Look where the card would be: the effort track sits just above it.
        assertTempoCoachCardOnScreen(vm)
        val tempoAction = compose.onNode(
            hasTestTag(WorkoutTestTags.MICRO_REC_WHY) or hasTestTag("workout-tempo-undo"),
            useUnmergedTree = true,
        )
        tempoAction.assertIsNotEnabled()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).assertIsNotEnabled()
        gate.complete(Unit)
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.uiState.value.entryLocked && vm.uiState.value.session?.sets?.size == 2 }
        compose.waitForIdle()
        assertTempoCoachCardOnScreen(vm)
    }

    @Test
    fun anEffortChipWritesTheDraftAndAWarmupHidesTheTrack() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        val choice = if (vm.uiState.value.draft.rpe == 9) 7 else 9
        compose.scrollFloorTo(WorkoutTestTags.RPE_TRACK, clearTempo = true)
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(choice)).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.rpe == choice }
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(choice)).assertIsSelected()
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(choice)).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.rpe == null }
        compose.scrollFloorTo(WorkoutTestTags.WARMUP_CHIP)
        compose.onNodeWithTag(WorkoutTestTags.WARMUP_CHIP).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.isWarmup }
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.RPE_TRACK).assertDoesNotExist()
        compose.scrollFloorTo(WorkoutTestTags.RPE_WARMUP_REASON, clearTempo = true)
        compose.onNodeWithTag(WorkoutTestTags.RPE_WARMUP_REASON).assertIsDisplayed()
    }

    @Test
    fun theCoachsLastEffortIsAHintUnderTheTrackNotAChosenChip() {
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 9, rpe = 8)))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value?.nextRpe != null }
        vm.setRpe(null)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.rpe == null && vm.microRec.value?.nextRpe != null }
        compose.waitForIdle()
        val recommended = checkNotNull(vm.microRec.value?.nextRpe)
        scrollTo(WorkoutTestTags.RPE_TRACK)
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(recommended)).assertIsNotSelected()
        compose.onNodeWithTag(WorkoutTestTags.RPE_LAST_HINT).assert(hasText("Last time $recommended"))
    }

    @Test
    fun applyCopiesTheCoachsCallIntoTheDraftAndTheCardStandsDown() {
        // Nine of ten: the coach calls one more rep at the same weight.
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 9, rpe = 8)))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        vm.setReps(8)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.reps == 8 }
        compose.waitForIdle()
        val rec = checkNotNull(vm.microRec.value)
        assertTempoCoachCardOnScreen(vm)
        compose.onNodeWithTag(WorkoutTestTags.MICRO_REC_WHY).performClick()
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_WHY_USE).assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.reps == rec.nextReps }
        val draft = vm.uiState.value.draft
        assertEquals(rec.nextWeightKg, draft.weightKg, 1e-6)
        assertEquals("Apply copies coach load and effort (R1 COACH)", rec.nextRpe, draft.rpe)
        assertTrue("Apply fills the entry; it never logs", vm.uiState.value.session?.sets?.size == 1)
        val appliedRpe = checkNotNull(rec.nextRpe)
        compose.scrollFloorTo(WorkoutTestTags.RPE_TRACK, clearTempo = true)
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(appliedRpe)).assertIsSelected()
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(appliedRpe))
            .assert(hasContentDescription("Effort $appliedRpe selected"))
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).assertDoesNotExist()
    }

    @Test
    fun tempoLineApplySelectsCoachEffortChipWithoutOpeningWhy() {
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 9, rpe = 8)))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value?.nextRpe == 8 }
        vm.setRpe(null)
        vm.setReps(8)
        compose.waitUntil(timeoutMillis = WAIT_MS) {
            vm.uiState.value.draft.rpe == null && vm.microRec.value?.nextRpe == 8
        }
        assertTempoCoachCardOnScreen(vm)
        compose.onNodeWithTag(WorkoutTestTags.MICRO_REC_APPLY).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.rpe == 8 }
        compose.scrollFloorTo(WorkoutTestTags.RPE_TRACK, clearTempo = true)
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(8)).assertIsSelected()
        compose.onNodeWithTag(WorkoutTestTags.rpeChoice(8))
            .assert(hasContentDescription("Effort 8 selected"))
    }

    @Test
    @Config(qualifiers = "w360dp-h1600dp-xhdpi")
    fun theCoachsCardSitsAfterTheEntryAndTheEffort() {
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 9, rpe = 8)))
        show(vm, heightDp = 1600)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        vm.setReps(8)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.reps == 8 }
        compose.waitForIdle()
        compose.awaitFloorTag(WorkoutTestTags.SET_HISTORY)
        assertTempoCoachCardOnScreen(vm)
        val entry = compose.onNodeWithTag(WorkoutTestTags.SET_ENTRY).fetchSemanticsNode().boundsInRoot
        val tempo = compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).fetchSemanticsNode().boundsInRoot
        val effort = compose.onNodeWithTag(WorkoutTestTags.RPE_TRACK).fetchSemanticsNode().boundsInRoot
        val savedWork = compose.onNodeWithTag(WorkoutTestTags.SET_HISTORY).fetchSemanticsNode().boundsInRoot
        assertTrue("entry sits above inline tempo", entry.bottom <= tempo.top + 1f)
        assertTrue("inline tempo sits above effort", tempo.bottom <= effort.top + 1f)
        assertTrue("effort sits above saved work", effort.bottom <= savedWork.top + 1f)
        compose.onAllNodes(
            hasTestTag(WorkoutTestTags.TEMPO_COACH_CARD) and hasAnyAncestor(hasTestTag(WorkoutTestTags.FLOOR_DOCK)),
        ).assertCountEquals(0)
    }

    @Test
    fun beforeTheFirstWorkingSetTheCoachIsTheCompactStripAndAWarmupHidesIt() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList())
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        assertTempoCoachCardOnScreen(vm)
        compose.revealWorkoutSetOption(WorkoutTestTags.WARMUP_CHIP)
        compose.onNodeWithTag(WorkoutTestTags.WARMUP_CHIP).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.draft.isWarmup }
        compose.waitForIdle()
        // Look where the card would be: the effort track's warm-up line sits just above it,
        // so the card's place is composed and a card there would be found.
        scrollTo(WorkoutTestTags.RPE_WARMUP_REASON)
        compose.onNodeWithTag(WorkoutTestTags.RPE_WARMUP_REASON).assertIsDisplayed()
        compose.onAllNodesWithTag(WorkoutTestTags.TEMPO_LINE).assertCountEquals(0)
    }

    @Test
    fun theFloorsCoachSpeaksWithTheTrainingGoal() {
        runBlocking { deps.preferencesRepository.setTrainingGoal(TrainingGoal.STRENGTH) }
        // Ten of ten at RPE 7: reps in the tank, add weight.
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 10, rpe = 7)))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) {
            vm.microRec.value?.explanation?.contains("strength goal holds two reps in reserve") == true
        }
        vm.setWeight(FLOOR_KG70)
        compose.waitForIdle()
        assertTempoCoachCardOnScreen(vm)
        // The card keeps the rule and Target RPE, drawn whole: text found by its words can
        // still be cut on screen, so the last drawn line is checked too.
        // The goal set in Settings reaches the floor (audit C-1, W1b): a Strength lifter reads
        // the strength reason on the Why sheet, not the goal-free one it used to get.
        compose.onNodeWithTag(WorkoutTestTags.MICRO_REC_WHY).performClick()
        compose.onNode(
            hasText("Had more in you — add weight · strength goal holds two reps in reserve", substring = true) and
                hasAnyAncestor(hasTestTag(WorkoutTestTags.TEMPO_WHY_SHEET)),
        ).assertIsDisplayed()
    }

    @Test
    fun aGeneralGoalKeepsThePlainReason() {
        // The default goal adds nothing, so the card's reason is the rule alone.
        val vm = openLegExtension(deps, viewModels, loggedSets = listOf(set(reps = 10, rpe = 7)))
        show(vm)
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.microRec.value != null }
        vm.setWeight(FLOOR_KG70)
        compose.waitForIdle()
        assertTempoCoachCardOnScreen(vm)
        val draft = vm.uiState.value.draft
        val original = runBlocking { deps.workoutRepository.getSession(checkNotNull(vm.uiState.value.session).id) }
        compose.revealWorkoutSetOption(WorkoutTestTags.SET_OPTIONS_TEMPO)
        compose.onNodeWithTag(WorkoutTestTags.SET_OPTIONS_TEMPO).performClick()
        compose.onNodeWithTag(WorkoutTestTags.SET_OPTIONS_SHEET).assertDoesNotExist()
        compose.onNode(
            hasText("Had more in you — add weight", substring = true) and
                hasAnyAncestor(hasTestTag(WorkoutTestTags.TEMPO_WHY_SHEET)),
        ).assertIsDisplayed()
        compose.onAllNodesWithText("strength goal holds two reps in reserve", substring = true, useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_WHY_KEEP).performClick()
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_WHY_SHEET).assertDoesNotExist()
        assertEquals(draft, vm.uiState.value.draft)
        compose.revealWorkoutSetOption(WorkoutTestTags.TEMPO_COACH_DISMISS_MENU)
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_COACH_DISMISS_MENU).performClick()
        compose.onNodeWithTag(WorkoutTestTags.SET_OPTIONS_SHEET).assertDoesNotExist()
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).assertDoesNotExist()
        assertEquals(draft, vm.uiState.value.draft)
        assertEquals(original, runBlocking { deps.workoutRepository.getSession(checkNotNull(vm.uiState.value.session).id) })
    }

    private fun assertReasonDrawnWhole(reason: String) {
        val layout = compose.onNode(hasText(reason), useUnmergedTree = true).assertIsDisplayed().textLayout()
        assertTrue("\"$reason\" is not cut short", !layout.isLineEllipsized(layout.lineCount - 1))
        assertTrue("\"$reason\" is laid out whole", !layout.hasVisualOverflow)
    }

    @Test
    fun theHeadersXAndSystemBackLeaveWithTheSessionKeptAndNoPopup() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertEquals(1, exits)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(2, exits)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertTrue("leaving keeps the session live", vm.uiState.value.session?.finishedAt == null)
    }

    @Test
    fun finishOwnsTheEndOfTheWorkout() {
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.openFinishFromOverflow()
        compose.onNodeWithTag(WorkoutTestTags.FINISH_SHEET).assertIsDisplayed()
        compose.onNodeWithText("Finish workout?").assertIsDisplayed()
        assertEquals("Finish is not an exit", 0, exits)
    }

    @Test
    fun finishWaitsWhileASetIsStillBeingSaved() {
        // The header's Finish follows the ViewModel's canFinish: a set is saved and nothing is
        // being written. Mid-save it waits, so a workout cannot be ended over a write in flight.
        val vm = openLegExtension(deps, viewModels, loggedSets = sets(1))
        show(vm)
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onNodeWithTag(WorkoutTestTags.FINISH).assertIsEnabled()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        val gate = CompletableDeferred<Unit>().also { insertGate = it }
        vm.pickEffortIfNeeded()
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.entryLocked }
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onAllNodesWithTag(WorkoutTestTags.FINISH).assertCountEquals(0)
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onAllNodesWithTag(WorkoutTestTags.FINISH_SHEET).assertCountEquals(0)
        gate.complete(Unit)
        compose.waitUntil(timeoutMillis = WAIT_MS) { !vm.uiState.value.entryLocked && vm.uiState.value.session?.sets?.size == 2 }
        compose.waitForIdle()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onNodeWithTag(WorkoutTestTags.FINISH).assertIsEnabled()
    }

    /** No "Start next" anywhere: not a word on screen, not a control's spoken name. */
    private fun assertNoStartNext() {
        compose.onAllNodesWithText("Start next", substring = true, ignoreCase = true, useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("Start next", substring = true, ignoreCase = true), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    private fun idleTile(clock: String? = null) = compose.onNode(
        hasClickAction() and hasAnyAncestor(hasTestTag(WorkoutTestTags.REST_IDLE)) and
            (if (clock == null) hasText("Planned rest") else hasText(clock)),
    )

    /** A word drawn on the idle rest card, found where it is drawn rather than in the merged tile. */
    private fun onIdleCard(text: String) =
        compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(WorkoutTestTags.REST_IDLE)), useUnmergedTree = true)

    private fun scrollTo(tag: String) {
        compose.onNodeWithTag(WorkoutTestTags.CONTENT).performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
    }

    private fun waitForTempoCoachTip(vm: ActiveWorkoutViewModel) {
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.tempoCoachTip.value != null }
    }

    private fun assertTempoCoachCardOnScreen(vm: ActiveWorkoutViewModel) {
        waitForTempoCoachTip(vm)
        compose.scrollFloorTo(WorkoutTestTags.TEMPO_LINE)
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_LINE).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.TEMPO_SUGGESTION_LABEL).assertIsDisplayed()
        compose.onAllNodesWithTag(WorkoutTestTags.TEMPO_LINE).assertCountEquals(1)
        compose.onAllNodes(
            hasTestTag(WorkoutTestTags.TEMPO_COACH_CARD) and hasAnyAncestor(hasTestTag(WorkoutTestTags.FLOOR_DOCK)),
        ).assertCountEquals(0)
    }

    private fun show(vm: ActiveWorkoutViewModel, notificationsEnabled: Boolean = true, heightDp: Int = 800) {
        compose.showFloor {
            Box(modifier = Modifier.width(360.dp).height(heightDp.dp)) {
                ActiveWorkoutScreen(
                    onExit = { exits += 1 },
                    onFinished = {},
                    viewModel = vm,
                    restNotificationsEnabledOverride = notificationsEnabled,
                )
            }
        }
        compose.waitUntil(timeoutMillis = WAIT_MS) { vm.uiState.value.loadState == SessionLoadState.FOUND }
        // Found is not ready: while the lift's numbers are still being filled in, the commit
        // cannot log and a tap on it is dropped, so wait for the lift itself to be ready.
        compose.awaitThat(what = "the lift is ready to log", now = vm.uiState::value) { FLOOR_LIFT_READY(vm.uiState.value) }
        compose.waitForIdle()
    }

    /** The first rest's battery sentence takes the card's place; one test reads it, the rest have. */
    private fun batteryRuleAlreadyRead() {
        runBlocking { deps.preferencesRepository.markRestBatteryHintShown() }
    }

    private fun set(reps: Int, rpe: Int?) = TestSetInput(weightKg = FLOOR_KG70, reps = reps, rpe = rpe)

    private fun sets(count: Int) = (1..count).map { set(reps = 10, rpe = 8) }

    /** A plank first: a hold, timed against its target rather than counted in reps. */
    private fun openPlank(): ActiveWorkoutViewModel {
        val sessionId = runBlocking {
            seedTestWorkout(
                deps = deps,
                exerciseId = "plank",
                exerciseName = "Plank",
                routineName = "Core",
                targetSets = 3,
                targetReps = 1,
                targetWeightKg = null,
                restSeconds = 60,
            ).session.id
        }
        return viewModel(sessionId)
    }

    /**
     * A plank as the catalog has it, a bodyweight hold. Each hold is logged as the Log writes
     * it, 30 s at RPE 8 with no weight and no reps: with [heldLastTime] in a finished session
     * before this one, and with [loggedHold] already in this one.
     */
    private fun openBodyweightPlank(loggedHold: Boolean, heldLastTime: Boolean): ActiveWorkoutViewModel {
        val sessionId = runBlocking {
            val seeded = seedTestWorkout(
                deps = deps,
                exerciseId = "plank",
                exerciseName = "Plank",
                routineName = "Core",
                targetSets = 3,
                targetReps = 1,
                targetWeightKg = null,
                restSeconds = 60,
            )
            // Before the Log opens the session, so it reads the lift as the catalog has it.
            deps.database.openHelper.writableDatabase
                .execSQL("UPDATE exercises SET loadType = 'BODYWEIGHT' WHERE id = 'plank'")
            var session = seeded.session
            if (heldLastTime) {
                logHold(session.id)
                deps.workoutRepository.finishSession(session.id, notes = "")
                session = deps.workoutRepository.startRoutine(seeded.routine, gymId = "gym-af-weston")
            }
            if (loggedHold) logHold(session.id)
            session.id
        }
        return viewModel(sessionId)
    }

    private suspend fun logHold(sessionId: String) {
        deps.workoutRepository.logSet(
            sessionId = sessionId,
            exerciseId = "plank",
            weightKg = 0.0,
            reps = 0,
            rpe = 8,
            isWarmup = false,
            durationSeconds = 30,
        )
    }

    private fun viewModel(sessionId: String) = ActiveWorkoutViewModel(
        application = ApplicationProvider.getApplicationContext(),
        savedStateHandle = SavedStateHandle(mapOf("sessionId" to sessionId)),
        container = deps,
        undoTimeout = { it.toLong() },
    ).also(viewModels::add)

    /** Every write the floor makes, except that a set's row first waits for [insertGate]. */
    private inner class GatedInserts(private val real: WorkoutDao) : WorkoutDao by real {
        override suspend fun insertSet(set: SetLogEntity) {
            insertGate?.await()
            real.insertSet(set)
        }
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val HONESTY = "workout-rest-honesty"
        const val SHEET = "workout-rest-duration-sheet"
        const val STOP = "workout-stop-set-clock"

        /** The kit's next lift rests 90 s between its sets. */
        const val NEXT_LIFT_REST_S = 90
    }
}

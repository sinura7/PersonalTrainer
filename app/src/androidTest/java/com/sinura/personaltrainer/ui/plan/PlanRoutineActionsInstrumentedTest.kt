package com.sinura.personaltrainer.ui.plan

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sinura.personaltrainer.AppContainer
import com.sinura.personaltrainer.MainActivity
import com.sinura.personaltrainer.PersonalTrainerApp
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.SavePosture
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.testutil.NativeArtifacts
import com.sinura.personaltrainer.ui.components.ConfirmActionTags
import com.sinura.personaltrainer.ui.home.HomeTags
import com.sinura.personaltrainer.ui.routines.RoutineEditorTags
import com.sinura.personaltrainer.ui.routines.RoutinesTags
import com.sinura.personaltrainer.ui.workout.NativeWorkoutFixtureEnvironment
import java.io.FileInputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Real MainActivity/NavHost, actual system font 2, Room and native text/touch actions. */
@RunWith(AndroidJUnit4::class)
class PlanRoutineActionsInstrumentedTest {
    private lateinit var container: AppContainer
    private lateinit var routine: Routine
    private lateinit var other: Routine
    private var savedId: String? = null
    private var originalFont: String? = null
    private val extraRoutineIds = mutableListOf<String>()
    private val environment = NativeWorkoutFixtureEnvironment(PREFIX)
    private val seedRule = object : ExternalResource() {
        override fun before() {
            container = ApplicationProvider.getApplicationContext<PersonalTrainerApp>().container
            environment.prepare(container)
            try {
                originalFont = shell("settings get system font_scale").trim().also {
                    check(it == "null" || it.toFloatOrNull() != null)
                }
                shell("settings put system font_scale 2.0")
                runBlocking(Dispatchers.IO) { withTimeout(30_000) { seed() } }
            } catch (failure: Throwable) {
                try { cleanup() } catch (secondary: Throwable) { failure.addSuppressed(secondary) }
                throw failure
            }
        }
        override fun after() { cleanup() }
    }
    private val scenarioRule = ActivityScenarioRule<MainActivity>(
        Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java),
    )
    private val compose = AndroidComposeTestRule(scenarioRule) { rule ->
        lateinit var activity: MainActivity
        rule.scenario.onActivity { activity = it }
        activity
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(seedRule).around(compose)

    @Test
    fun optionsEditRenamesOnlyChosenTemplateAndKeepsCapturedWorkout() {
        openRoutines()
        val historyBefore = history()
        val otherBefore = read { container.routineRepository.getById(other.id) }
        options(routine.id)
        capture("plan-routine-options-edit-font20")
        tap(PlanTags.routineEdit(routine.id))
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(RoutineEditorTags.SAVE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(RoutineEditorTags.SCOPE).assertIsDisplayed()
        compose.onNodeWithText(com.sinura.personaltrainer.domain.RoutineSaveCopy.SCOPE).assertIsDisplayed()
        capture("plan-routine-editor-scope-font20")
        val renamed = "${routine.name} revised"
        compose.onNode(hasSetTextAction() and hasText(routine.name)).performTextReplacement(renamed)
        tap(RoutineEditorTags.SAVE)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(RoutinesTags.CONTENT).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(renamed, read { container.routineRepository.getById(routine.id) }?.name)
        assertEquals(otherBefore, read { container.routineRepository.getById(other.id) })
        assertEquals(historyBefore, history())
        assertNull(read { container.workoutRepository.getInProgress() })
        capture("plan-routine-edit-return-font20")
    }

    @Test fun equalTimeUpActionChangesHomeAndPlanOrderWithoutChangingHistory() {
        val today = screenToday()
        val ownedRules = read { container.plannerRepository.rules().filter { it.routineId in setOf(routine.id, other.id) }.map { it.id } }
        val before = read { container.plannerRepository.occurrencesBetween(today, today).filter { it.ruleId in ownedRules } }
        assertEquals(2, before.size)
        assertEquals(before[0].minutesOfDay, before[1].minutesOfDay)
        val historyBefore = history()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("navigation-home").fetchSemanticsNodes().isNotEmpty() }
        tap("navigation-home")
        if (compose.onAllNodesWithTag(HomeTags.BACK_TO_TODAY).fetchSemanticsNodes().isNotEmpty()) tap(HomeTags.BACK_TO_TODAY)
        val target = before.last()
        compose.waitUntil(15_000) {
            runCatching {
                compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                    .performScrollToNode(hasTestTag(PlanDayTags.moveUp(target.id)))
                true
            }.getOrDefault(false)
        }
        tap(PlanDayTags.moveUp(target.id))
        compose.waitUntil(15_000) {
            read { container.plannerRepository.occurrencesBetween(today, today).filter { it.ruleId in ownedRules }.firstOrNull()?.id == target.id }
        }
        assertEquals(before.reversed().map { it.id }, read {
            container.plannerRepository.occurrencesBetween(today, today).filter { it.ruleId in ownedRules }.map { it.id } })
        compose.onNodeWithTag(HomeTags.agendaRow(target.id)).performScrollTo().assertIsDisplayed()
        capture("same-time-order-home-font20")
        tap("navigation-routines")
        compose.waitUntil(15_000) {
            runCatching { compose.onNodeWithTag(PlanTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.agenda(target.id))); true }.getOrDefault(false)
        }
        compose.onNodeWithTag(PlanTags.agenda(target.id)).assertIsDisplayed()
        assertEquals(historyBefore, history())
        capture("same-time-order-plan-font20")
    }

    @Test
    fun optionsDeleteCancelAndConfirmKeepHistoryAndOtherPlannedBlock() {
        openRoutines()
        val before = inventory()
        options(routine.id)
        tap(PlanTags.routineDelete(routine.id))
        compose.onNodeWithText("Delete ${routine.name}?").assertIsDisplayed()
        capture("plan-routine-delete-confirm-font20")
        compose.onNodeWithText("Cancel").performTouchInput { click(center) }
        assertEquals(before, inventory())
        val expectedHistory = read {
            container.workoutRepository.observeHistory().first().map {
                if (it.routineId == routine.id) it.copy(routineId = null) else it
            }
        }
        val otherBefore = read { container.routineRepository.getById(other.id) }
        val otherPins = read { container.scheduleRepository.slots().filter { it.routineId == other.id } }
        options(routine.id)
        tap(PlanTags.routineDelete(routine.id))
        tap(ConfirmActionTags.CONFIRM)
        compose.waitUntil(15_000) { read { container.routineRepository.getById(routine.id) } == null }
        assertEquals(expectedHistory, history())
        assertEquals(otherBefore, read { container.routineRepository.getById(other.id) })
        assertEquals(otherPins, read { container.scheduleRepository.slots().filter { it.routineId == other.id } })
        assertTrue(read { container.scheduleRepository.slots() }.none { it.routineId == routine.id })
        assertNull(read { container.workoutRepository.getInProgress() })
        capture("plan-routine-delete-return-font20")
    }

    @Test
    fun weeklyRemoveExplainsScopeAndKeepsRoutineAndCapturedWorkout() {
        openPlan()
        compose.onNodeWithTag(PlanTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.dayAdd(screenToday())))
        tap(PlanTags.dayAdd(screenToday()))
        val weekday = Weekday.fromEpochDay(screenToday())
        compose.onNodeWithText(com.sinura.personaltrainer.domain.PlanDayCopy.addScope(weekday)).assertIsDisplayed()
        capture("plan-weekly-add-scope-font20")
        compose.onNodeWithTag(PickerHeaderTags.CANCEL).performScrollTo()
        tap(PickerHeaderTags.CANCEL)
        val before = inventory()
        val rule = read { container.plannerRepository.rules().single { it.routineId == routine.id } }
        val removeTag = PlanDayTags.remove(rule.id)
        compose.onNodeWithTag(removeTag).performScrollTo()
        tap(removeTag)
        compose.onNodeWithText(com.sinura.personaltrainer.domain.PlanDayCopy.removeBody(weekday, true)).assertIsDisplayed()
        capture("plan-weekly-remove-scope-font20")
        compose.onNodeWithText("Cancel").performTouchInput { click(center) }
        assertEquals(before, inventory())
        val historyBefore = history()
        val routinesBefore = read { container.routineRepository.observeAll().first() }
        val otherPins = read { container.scheduleRepository.slots().filter { it.routineId == other.id } }
        compose.onNodeWithTag(removeTag).performScrollTo()
        tap(removeTag)
        tap(ConfirmActionTags.CONFIRM)
        compose.waitUntil(15_000) {
            read { container.scheduleRepository.slots().none { it.routineId == routine.id } }
        }
        assertEquals(historyBefore, history())
        assertEquals(routinesBefore, read { container.routineRepository.observeAll().first() })
        assertEquals(otherPins, read { container.scheduleRepository.slots().filter { it.routineId == other.id } })
        assertTrue(read { container.plannerRepository.rules() }.none { it.id == rule.id && it.enabled })
        assertTrue(read { container.plannerRepository.observeOccurrences().first() }.none {
            it.ruleId == rule.id && it.status == com.sinura.personaltrainer.domain.OccurrenceStatus.PLANNED
        })
        capture("plan-weekly-remove-return-font20")
    }

    @Test
    fun workoutAddDuplicateTouchSavesOnceAndReturnsFromItsExactRoutineEditor() {
        openPlan()
        val added = read {
            val created = container.routineRepository.create("Plan recovery ${UUID.randomUUID().toString().take(8)}")
            extraRoutineIds += created.id
            container.routineRepository.addExercise(created.id, routine.exercises.single().exercise, 3, 8, 50.0, 90)
            checkNotNull(container.routineRepository.getById(created.id))
        }
        val historyBefore = history()
        val slotsBefore = read { container.scheduleRepository.slots() }
        val today = screenToday()
        compose.onNodeWithTag(PlanTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.dayAdd(screenToday())))
        tap(PlanTags.dayAdd(screenToday()))
        compose.onNodeWithText(com.sinura.personaltrainer.domain.PlanDayCopy.WORKOUT).performScrollTo()
            .performTouchInput { click(center) }
        compose.waitForIdle()
        val choice = compose.onNodeWithText(added.name).performScrollTo().assertIsDisplayed()
        assertEquals(2f, choice.fetchSemanticsNode().layoutInfo.density.fontScale, .001f)
        choice.performTouchInput { click(center); click(center) }
        compose.waitUntil(15_000) {
            read {
                val matches = container.plannerRepository.rules().filter { it.routineId == added.id }
                matches.size == 1 && container.plannerRepository.occurrencesBetween(today, today)
                    .count { it.ruleId == matches.single().id } == 1
            } && compose.onAllNodesWithTag(PlanDayTags.ADD).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithTag(PickerHeaderTags.CANCEL).fetchSemanticsNodes().isEmpty()
        }
        val rule = read { container.plannerRepository.rules().single { it.routineId == added.id } }
        val occurrence = read { container.plannerRepository.occurrencesBetween(today, today).single { it.ruleId == rule.id } }
        assertEquals(slotsBefore, read { container.scheduleRepository.slots() })
        assertEquals(historyBefore, history())
        assertNull(read { container.workoutRepository.getInProgress() })
        capture("plan-workout-add-completed-font20")
        compose.onNodeWithTag(PlanDayTags.block(occurrence.id)).performScrollTo()
        tap(PlanDayTags.block(occurrence.id))
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(RoutineEditorTags.SAVE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText(added.name)).assertIsDisplayed()
        tap(RoutineEditorTags.SAVE)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(PlanDayTags.ADD).fetchSemanticsNodes().isNotEmpty()
        }
        val after = read { checkNotNull(container.routineRepository.getById(added.id)) }
        assertEquals(added.id, after.id)
        assertEquals(added.name, after.name)
        assertEquals(added.exercises, after.exercises)
        assertEquals(added.notes, after.notes)
        assertEquals(rule.id, read { container.plannerRepository.rules().single { it.routineId == added.id } }.id)
        assertEquals(historyBefore, history())
        capture("plan-workout-editor-return-font20")
        tap(PlanDayTags.ADD)
        compose.onNodeWithTag(PickerHeaderTags.CANCEL).performScrollTo()
        tap(PickerHeaderTags.CANCEL)
        assertEquals(1, read { container.plannerRepository.rules().count { it.routineId == added.id } })
        assertEquals(historyBefore, history())
    }

    /** The civil day the screen itself uses (AppNav's rememberTodayEpochDay over container.time). */
    private fun screenToday(): Long = com.sinura.personaltrainer.domain.todayEpochDay(
        nowMs = container.time.nowMillis(), time = container.time, zoneId = container.time.defaultZoneId(),
    )

    private fun openPlan() {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("navigation-routines").fetchSemanticsNodes().isNotEmpty()
        }
        tap("navigation-routines")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(PlanTags.CONTENT).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(PlanTags.ROUTINES).assertDoesNotExist()
    }

    private fun openRoutines() {
        openPlan()
        compose.onNodeWithTag(PlanTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.ROUTINES_ENTRY))
        tap(PlanTags.ROUTINES_ENTRY)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(RoutinesTags.CONTENT).fetchSemanticsNodes().isNotEmpty()
        }
        val heading = compose.onNodeWithTag(PlanTags.ROUTINES, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        assertTrue("the Routines heading is not a disclosure action",
            !heading.config.contains(SemanticsActions.OnClick))
        compose.onNodeWithText("Show routines").assertDoesNotExist()
        compose.onNodeWithTag(RoutinesTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.routine(routine.id)))
        compose.onNodeWithTag(PlanTags.routine(routine.id)).performScrollTo().assertIsDisplayed()
        compose.waitForIdle()
    }

    private fun options(id: String) {
        compose.onNodeWithTag(RoutinesTags.CONTENT).performScrollToNode(hasTestTag(PlanTags.routineOptions(id)))
        val button = compose.onNodeWithTag(PlanTags.routineOptions(id)).performScrollTo().assertIsDisplayed()
        val node = button.fetchSemanticsNode()
        assertEquals(2f, node.layoutInfo.density.fontScale, .001f)
        assertEquals(listOf("Options for ${routine.name}"), node.config[SemanticsProperties.ContentDescription])
        assertTrue(node.boundsInWindow.width >= 48f * node.layoutInfo.density.density - 1f)
        assertTrue(node.boundsInWindow.height >= 48f * node.layoutInfo.density.density - 1f)
        button.performTouchInput { click(center) }
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).assertIsDisplayed().performTouchInput { click(center) }
        compose.waitForIdle()
    }

    private suspend fun seed() {
        container.preferencesRepository.setOnboardingComplete(true)
        container.preferencesRepository.setSavePosture(SavePosture.LOCAL)
        container.preferencesRepository.setLaunchPermissionsAsked(true)
        container.preferencesRepository.markRestBatteryHintShown()
        container.preferencesRepository.markRestAlertsAsked()
        val exercise = container.exerciseRepository.observeAll().first { rows ->
            rows.any { it.id == "ex-barbell-back-squat" }
        }.single { it.id == "ex-barbell-back-squat" }
        val name = "$PREFIX upper ${UUID.randomUUID().toString().take(8)}"
        val created = container.routineRepository.create(name)
        container.routineRepository.addExercise(created.id, exercise, 3, 8, 72.5, 90)
        routine = checkNotNull(container.routineRepository.getById(created.id))
        other = container.routineRepository.create(name)
        val session = container.workoutRepository.startRoutine(routine, gymId = "gym-af-weston")
        savedId = session.id
        container.workoutRepository.logSet(session.id, exercise.id, 72.5, 9, 8, false)
        container.workoutRepository.finishSession(session.id, "Synthetic preserved result")
        val weekday = Weekday.fromEpochDay(screenToday())
        container.scheduleRepository.pin(routine.id, null, weekday)
        container.scheduleRepository.pin(other.id, null, weekday)
        container.plannerRepository.publishPinnedWeek(
            container.preferencesRepository.schedulePreferences.first().weekStart,
            screenToday(),
        )
    }

    private fun history() = read {
        container.workoutRepository.observeHistory().first()
    }
    private fun inventory(): List<Any?> = read {
        listOf(history(), container.routineRepository.observeAll().first(), container.scheduleRepository.slots(),
            container.plannerRepository.rules(), container.plannerRepository.observeOccurrences().first())
    }
    private fun <T> read(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { withTimeout(15_000) { block() } }

    private fun cleanup() {
        try {
            if (::container.isInitialized) read {
                savedId?.let { container.workoutRepository.deleteFinishedSession(it) }
                extraRoutineIds.forEach { container.routineRepository.delete(it) }
                if (::routine.isInitialized) container.routineRepository.delete(routine.id)
                if (::other.isInitialized) container.routineRepository.delete(other.id)
            }
        } finally {
            try {
                originalFont?.let {
                    shell(if (it == "null") "settings delete system font_scale" else "settings put system font_scale $it")
                    check(shell("settings get system font_scale").trim() == it)
                }
            } finally { environment.restore() }
        }
    }
    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        // Compose semantics can settle before the platform paints the same state.
        // Wait for a bounded quiet accessibility window before reading screen pixels.
        instrumentation.uiAutomation.waitForIdle(100, 5_000)
        val frame = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try { NativeArtifacts.write(name, frame) } finally { frame.recycle() }
    }
    private fun shell(command: String): String = InstrumentationRegistry.getInstrumentation().uiAutomation
        .executeShellCommand(command).use { pipe -> FileInputStream(pipe.fileDescriptor).use { it.readBytes().toString(Charsets.UTF_8) } }
    private companion object { const val PREFIX = "Plan actions" }
}

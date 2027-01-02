package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.SetStopwatchCopy
import com.sinura.personaltrainer.domain.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Focus floor keeps Swap lift, Workout guide, and Change gym in the header menu. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class LiftOptionsRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var deps: FakeAppDependencies
    private val viewModels = mutableListOf<ActiveWorkoutViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher(scheduler = TestCoroutineScheduler()))
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        runBlocking { deps.preferencesRepository.setWeightUnit(WeightUnit.LBS) }
    }

    @After
    fun tearDown() {
        runBlocking { viewModels.forEach { it.clearAndJoinForTest() } }
        viewModels.clear()
        deps.restTimerController.stop()
        deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun theMenuHoldsSwapGuideAndChangeGym() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList(), withNextLift = true)
        compose.showWorkoutScreen(vm)
        openOptions()
        compose.onNodeWithText("Swap lift").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Workout guide").assertIsDisplayed()
        compose.onNodeWithText("Change gym").assertIsDisplayed()
        compose.onNodeWithText("Switch exercise").assertIsDisplayed().performClick()
        compose.onNodeWithTag(WorkoutTestTags.LIFT_SWITCHER).assertIsDisplayed()
    }

    @Test
    fun openingWorkoutGuideFromTheMenuShowsTheSheet() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList())
        compose.showWorkoutScreen(vm)
        openOptions()
        compose.onNodeWithTag(WorkoutGuideTags.TOGGLE).performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(WorkoutGuideTags.DRAWER).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(WorkoutGuideTags.DRAWER).assertIsDisplayed()
        compose.onNodeWithText("Hide workout guide").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(WorkoutGuideTags.DRAWER).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun aLiftWithSavedSetsKeepsSwapInViewAndSaysWhyItWaits() {
        val vm = openLegExtension(deps, viewModels, loggedSets = floorSets(1))
        compose.showWorkoutScreen(vm)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isNotEmpty() ||
                vm.uiState.value.session?.sets?.isNotEmpty() == true
        }
        if (compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag(WorkoutTestTags.RPE_CLEAR).performClick()
        }
        openOptions()
        compose.onNodeWithText("Swap lift").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Delete its sets first").assertIsDisplayed()
    }

    @Test
    fun switchingLiftWhileTheSetClockRunsAsksFirstAndStopsIt() {
        val vm = openLegExtension(deps, viewModels, loggedSets = floorSets(1), withNextLift = true)
        compose.showWorkoutScreen(vm)
        if (compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag(WorkoutTestTags.RPE_CLEAR).performClick()
        }
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.onNodeWithText("Set options").performClick()
        compose.onNodeWithTag(WorkoutTestTags.START_SET_CLOCK).performClick()
        compose.waitUntil(timeoutMillis = FLOOR_WAIT_MS) { vm.setStopwatch.value.running }
        openOptions()
        compose.onNodeWithText("Switch exercise").performClick()
        compose.onNodeWithTag(WorkoutTestTags.liftSwitcherRow(FLOOR_NEXT_LIFT_ID)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(SetStopwatchCopy.SWITCH_TITLE).assertIsDisplayed()
        assertEquals("asked, not yet switched", FLOOR_LIFT_ID, vm.uiState.value.selectedExerciseId)
        assertTrue(vm.setStopwatch.value.running)
        compose.onNodeWithText(SetStopwatchCopy.SWITCH_CONFIRM).performClick()
        compose.waitUntil(timeoutMillis = FLOOR_WAIT_MS) { vm.uiState.value.selectedExerciseId == FLOOR_NEXT_LIFT_ID }
        assertTrue("switching stopped the clock", !vm.setStopwatch.value.running)
    }

    private fun openOptions() {
        compose.onNodeWithTag(WorkoutTestTags.LIFT_OPTIONS).performClick()
        compose.waitForIdle()
    }
}

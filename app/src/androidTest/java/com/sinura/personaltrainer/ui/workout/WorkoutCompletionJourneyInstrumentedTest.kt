package com.sinura.personaltrainer.ui.workout

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.testutil.GoldenCapture
import com.sinura.personaltrainer.ui.theme.LocalReducedMotion
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Native buttons drive the durable completion journey; no automatic exercise advance. */
@RunWith(AndroidJUnit4::class)
class WorkoutCompletionJourneyInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val fixture = WorkoutEntryFixture()
    @After fun cleanup() = fixture.close()

    private fun mount() {
        GoldenCapture.mountDevice(compose) {
            CompositionLocalProvider(LocalWeightUnit provides WeightUnit.KG, LocalReducedMotion provides true) {
                Scaffold(bottomBar = { Column {} }) { padding ->
                    Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
                        ActiveWorkoutScreen(onExit = {}, onFinished = {}, viewModel = fixture.vm, restNotificationsEnabledOverride = true)
                    }
                }
            }
        }
        compose.waitUntil(15_000) { fixture.vm.uiState.value.canLog && fixture.vm.uiState.value.draft.weightKg == fixture.expectedWeightKg }
    }

    private fun session() = runBlocking(Dispatchers.IO) { checkNotNull(fixture.container.workoutRepository.getSession(fixture.sessionId)) }
    private fun awaitSets(count: Int) {
        compose.waitUntil(15_000) { session().sets.size == count && !fixture.vm.uiState.value.logging }
        // A new deliberate action is separated from the platform double-tap interval.
        SystemClock.sleep(android.view.ViewConfiguration.getDoubleTapTimeout().toLong() + 20)
    }

    /** A working set logs only with its effort (P2a): the journey picks 8 through the ViewModel, as the layout tests log. */
    private fun pickEffort() {
        compose.runOnIdle { fixture.vm.setRpe(8) }
        compose.waitUntil(5_000) { fixture.vm.uiState.value.draft.rpe == 8 }
    }

    @Test fun logExtraAdvanceAndFinishKeepTheCorrectExerciseAndTotals() {
        fixture.seed(targetSets = 1)
        val next = fixture.addNextExercise()
        mount()
        val first = fixture.vm.uiState.value.selectedExerciseId
        pickEffort()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        awaitSets(1)
        // Next needs a tap, and the commit names where it goes.
        compose.waitUntil(15_000) {
            fixture.vm.primaryAction.value.kind == WorkoutPrimaryKind.NEXT_EXERCISE
        }
        compose.onNodeWithTag(WorkoutTestTags.CONTENT)
            .performScrollToNode(hasTestTag(WorkoutTestTags.ANOTHER_SET))
        compose.onNodeWithTag(WorkoutTestTags.ANOTHER_SET).assertIsDisplayed().performClick()
        pickEffort()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        awaitSets(2)
        assertTrue(session().sets.all { it.exerciseId == first })
        compose.waitUntil(15_000) {
            fixture.vm.primaryAction.value.kind == WorkoutPrimaryKind.NEXT_EXERCISE
        }
        compose.onNodeWithTag(WorkoutTestTags.NEXT).performClick()
        compose.waitUntil(15_000) { fixture.vm.liftTransitionNextId.value == next.id }
        compose.onNodeWithTag(WorkoutTestTags.LIFT_TRANSITION).assertIsDisplayed()
        compose.onNodeWithTag(WorkoutTestTags.NEXT).performClick()
        compose.waitUntil(15_000) {
            fixture.vm.liftTransitionNextId.value == null &&
                fixture.vm.uiState.value.selectedExerciseId == next.id &&
                fixture.vm.uiState.value.draft.weightKg == 40.0
        }
        SystemClock.sleep(android.view.ViewConfiguration.getDoubleTapTimeout().toLong() + 20)
        pickEffort()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        awaitSets(3)
        compose.waitUntil(15_000) {
            fixture.vm.primaryAction.value.kind == WorkoutPrimaryKind.FINISH
        }
        compose.onNodeWithTag(WorkoutTestTags.DOCK_FINISH).assertIsDisplayed().performClick()
        compose.onNodeWithTag(WorkoutTestTags.FINISH_SHEET).assertIsDisplayed()
        assertFalse(session().isFinished)
        compose.onNodeWithTag(com.sinura.personaltrainer.ui.components.EndWorkoutTags.SAVE).performClick()
        compose.waitUntil(15_000) { session().isFinished }
        assertEquals(3, session().sets.size)
        assertEquals(1, session().sets.count { it.exerciseId == next.id })
    }

    @Test fun deletingAndUndoingTheTargetSetRecomputeCompletionWithoutAddingASet() {
        fixture.seed(targetSets = 1)
        mount()
        pickEffort()
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        awaitSets(1)
        val original = session().sets.single()
        // Latest edits in one tap; All exposes destructive actions for the exact saved ID.
        compose.onNodeWithTag(WorkoutTestTags.CONTENT).performScrollToNode(hasTestTag(WorkoutTestTags.VIEW_SETS))
        compose.revealFloorControlAboveTempo(WorkoutTestTags.VIEW_SETS)
        compose.onNodeWithTag(WorkoutTestTags.VIEW_SETS).assertIsDisplayed().performClick()
        compose.onNodeWithTag("workout-saved-sets-list").performScrollToNode(hasTestTag(WorkoutTestTags.setOptions(original.id)))
        compose.onNodeWithTag(WorkoutTestTags.setOptions(original.id)).assertIsDisplayed().performClick()
        compose.onNodeWithText("Delete set").performClick()
        awaitSets(0)
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        awaitSets(1)
        compose.onNodeWithTag(WorkoutTestTags.DOCK_FINISH).assertIsDisplayed()
        assertEquals(original, session().sets.single())
    }

    @Test fun holdTargetDoesNotCommitUntilTheLogHoldActionIsTapped() {
        fixture.seed(exerciseId = "ex-plank", targetSets = 1)
        mount()
        compose.runOnIdle { fixture.vm.setHoldSeconds(com.sinura.personaltrainer.domain.HoldWork.MIN_SECONDS) }
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).assertIsDisplayed().assertTextContains("Start hold")
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
        compose.waitUntil(15_000) { fixture.vm.holdTimer.value.targetReached }
        assertTrue(session().sets.isEmpty())
        assertEquals(WorkoutPrimaryKind.LOG_HOLD, fixture.vm.primaryAction.value.kind)
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).assertTextContains("Log hold").performClick()
        awaitSets(1)
        assertTrue(checkNotNull(session().sets.single().durationSeconds) >= com.sinura.personaltrainer.domain.HoldWork.MIN_SECONDS)
        assertEquals(0, session().sets.single().reps)
        compose.onNodeWithTag(WorkoutTestTags.DOCK_FINISH).assertIsDisplayed()
    }
}

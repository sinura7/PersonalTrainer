package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sinura.personaltrainer.domain.DefaultExercises
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.SessionExercise
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class LiftSwitcherStripRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun chipsShowLiftOrderAndSetCounts() {
        var picked: String? = null
        val incline = exercise("ex-incline-bench-press")
        val press = exercise("ex-overhead-press")
        compose.setContent {
            PersonalTrainerTheme {
                LiftSwitcherStrip(
                    lifts = listOf(
                        sessionLift("lift-1", incline, 0, 3),
                        sessionLift("lift-2", press, 1, 3),
                    ),
                    selectedId = incline.id,
                    loggedByExercise = mapOf(incline.id to 1, press.id to 0),
                    sessionLoggedSets = 1,
                    sessionPlannedSets = 6,
                    onSelect = { picked = it },
                )
            }
        }
        compose.onNodeWithTag(LiftSwitcherStripTags.STRIP).assertIsDisplayed()
        compose.onNodeWithText("1 Barbell Incline 1/3").assertIsDisplayed()
        compose.onNodeWithText("2 Barbell Overhead 0/3").assertIsDisplayed()
        compose.onNodeWithTag(LiftSwitcherStripTags.STRIP)
            .assert(hasContentDescription("1 of 6 sets logged"))
        compose.onNodeWithTag(LiftSwitcherStripTags.chip(press.id)).performClick()
        assertEquals(press.id, picked)
    }

    private fun exercise(id: String): Exercise {
        val seed = DefaultExercises.catalog().first { it.id == id }
        return Exercise(
            id = seed.id,
            name = seed.name,
            muscleGroup = seed.muscleGroup,
            notes = "",
            isCustom = false,
            equipment = seed.equipment,
            loadType = seed.loadType,
            movementKey = seed.movementKey,
            imageKey = seed.imageKey,
        )
    }

    private fun sessionLift(
        id: String,
        exercise: Exercise,
        sortOrder: Int,
        sets: Int,
    ) = SessionExercise(
        id = id,
        sessionId = "session",
        exercise = exercise,
        sortOrder = sortOrder,
        targetSets = sets,
        targetReps = 6,
        targetWeightKg = null,
        restSeconds = 180,
    )
}

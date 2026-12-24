package com.sinura.personaltrainer.ui.home

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sinura.personaltrainer.domain.DefaultExercises
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.RoutineExercise
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class WalkInTodayRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun gymPillsHeroStripAndStartAreReachable() {
        var started = 0
        var picked: String? = null
        val catalog = catalog()
        val routine = routine(catalog)
        val lineup = WalkInLineup.fromRoutine(routine, GymDisplay.COTRELLE_ID, catalog, 45)
        compose.setContent {
            PersonalTrainerTheme {
                androidx.compose.foundation.layout.Column {
                    WalkInGymPills(
                        gyms = listOf(
                            Gym(GymDisplay.COTRELLE_ID, GymDisplay.COTRELLE_NAME, "Cotrelle", "CT", 1, false),
                            Gym(GymDisplay.HOME_ID, "Home Gym", "Home Gym", "HM", 2, false),
                        ),
                        selectedId = GymDisplay.COTRELLE_ID,
                        onPick = { picked = it },
                    )
                    WalkInHeroCard(
                        title = "Kinobody A",
                        phaseLabel = "Week 1",
                        lineup = lineup,
                        onStart = { started++ },
                    )
                }
            }
        }
        compose.onNodeWithTag(WalkInTags.GYM_PILLS).assertIsDisplayed()
        compose.onNodeWithTag(WalkInTags.gymPill(GymDisplay.COTRELLE_ID)).assertIsDisplayed()
        compose.onNodeWithText(GymDisplay.COTRELLE_NAME).assertIsDisplayed()
        compose.onNodeWithTag(WalkInTags.HERO).assertIsDisplayed()
        compose.onNodeWithTag(WalkInTags.STRIP).assertIsDisplayed()
        compose.onNodeWithText("Kinobody A").assertIsDisplayed()
        compose.onNodeWithText("Today's workout").assertIsDisplayed()
        compose.onNodeWithText("Start Kinobody A").assertIsDisplayed()
        compose.onNodeWithTag(WalkInTags.START).assertIsDisplayed().performClick()
        compose.onNodeWithTag(WalkInTags.gymPill(GymDisplay.HOME_ID)).performClick()
        assertEquals(1, started)
        assertEquals(GymDisplay.HOME_ID, picked)
    }

    private fun catalog(): Map<String, Exercise> = DefaultExercises.catalog().associate { seed ->
        seed.id to Exercise(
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

    private fun routine(catalog: Map<String, Exercise>): Routine {
        val exercise = catalog.getValue("ex-incline-bench-press")
        return Routine(
            id = "routine-kinobody-a",
            name = "Kinobody A",
            notes = "",
            createdAt = 0L,
            updatedAt = 0L,
            exercises = listOf(
                RoutineExercise(
                    id = "item-1",
                    routineId = "routine-kinobody-a",
                    exercise = exercise,
                    sortOrder = 0,
                    targetSets = 3,
                    targetReps = 6,
                    targetWeightKg = null,
                    restSeconds = 180,
                ),
            ),
        )
    }
}

package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sinura.personaltrainer.domain.DefaultExercises
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class WorkoutGuideDrawerRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showAndHideWorkoutGuideDrawer() {
        val seed = DefaultExercises.catalog().first { it.id == "ex-incline-bench-press" }
        val exercise = Exercise(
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
        compose.setContent {
            PersonalTrainerTheme {
                var open by remember { mutableStateOf(false) }
                WorkoutGuideDrawer(
                    exercise = exercise,
                    expanded = open,
                    onToggle = { open = !open },
                )
            }
        }
        compose.onNodeWithTag(WorkoutGuideTags.TOGGLE).assertIsDisplayed()
        compose.onNodeWithText("Workout guide").assertIsDisplayed()
        compose.onNodeWithText("Show").assertIsDisplayed()
        compose.onNodeWithTag(WorkoutGuideTags.TOGGLE).performClick()
        compose.onNodeWithTag(WorkoutGuideTags.DRAWER).assertIsDisplayed()
        compose.onNodeWithText("Setup").assertIsDisplayed()
        compose.onNodeWithText("Form cues").assertIsDisplayed()
        compose.onNodeWithText("Tempo and breathing").assertIsDisplayed()
        compose.onNodeWithText("Hide workout guide").performClick()
        compose.onNodeWithTag(WorkoutGuideTags.DRAWER).assertDoesNotExist()
    }
}

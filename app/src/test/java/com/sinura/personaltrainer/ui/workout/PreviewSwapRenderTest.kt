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
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w412dp-h840dp-xhdpi")
class PreviewSwapRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun oneTapSwapThenUndo() {
        var swaps = 0
        var undos = 0
        compose.setContent {
            PersonalTrainerTheme {
                var swapped by remember { mutableStateOf(false) }
                WorkoutPreviewContent(
                    model = WorkoutPreviewModel(
                        title = "Kinobody A",
                        minutes = 40,
                        lifts = listOf(
                            PreviewLift(
                                name = if (swapped) "Banded Pallof Press" else "Suitcase Carry",
                                sets = 3,
                                reps = 8,
                                seconds = null,
                                startWeightKg = null,
                                hint = PreviewHint.FirstTime,
                                warmup = false,
                                exerciseId = if (swapped) "ex-banded-pallof-press" else "ex-suitcase-carry",
                                imageKey = if (swapped) "ex_banded_pallof_press" else "ex_suitcase_carry",
                                equipmentLabel = if (swapped) "Band" else "Dumbbell",
                                stationBadge = "Anytime · Dumbbell",
                                swapToName = "Banded Pallof Press",
                                swapped = swapped,
                            ),
                        ),
                        hintsLoading = false,
                    ),
                    unit = WeightUnit.KG,
                    onBegin = {},
                    onBack = {},
                    onReorder = {},
                    onAddLift = {},
                    onSwap = {
                        swaps++
                        swapped = true
                    },
                    onUndoSwap = {
                        undos++
                        swapped = false
                    },
                )
            }
        }
        compose.onNodeWithText("Swap to Banded Pallof Press").assertIsDisplayed()
        compose.onNodeWithTag(WorkoutPreviewTags.swap("ex-suitcase-carry")).assertIsDisplayed().performClick()
        compose.onNodeWithTag(WorkoutPreviewTags.UNDO).assertIsDisplayed().performClick()
        assertEquals(1, swaps)
        assertEquals(1, undos)
    }
}

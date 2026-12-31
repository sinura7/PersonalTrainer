package com.sinura.personaltrainer.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class MicroRoutineCardsRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun eveningCardShowsWholeWordShortNamesAndComputedTitle() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCards(
                        ui = homeUi(),
                        onOpenSlot = {},
                    )
                }
            }
        }
        compose.onNodeWithTag(MicroRoutineTags.EVENING).assertIsDisplayed()
        val copenhagen = compose.onNodeWithText("Copenhagen")
        copenhagen.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        copenhagen.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertTrue("Copenhagen stays one whole word, not a mid-word wrap", layouts.single().lineCount == 1)
        assertTrue("Copenhagen is fully laid out", !layouts.single().hasVisualOverflow)
        compose.onNodeWithText("Hamstring").assertIsDisplayed()
        compose.onNodeWithText("Tibialis").assertIsDisplayed()
        compose.onNodeWithText("Calf").assertIsDisplayed()
        compose.onAllNodesWithText("0 of 6").fetchSemanticsNodes().let { nodes ->
            assertTrue(nodes.isNotEmpty())
        }
        compose.onAllNodesWithText("0 of 7").fetchSemanticsNodes().let { nodes ->
            assertTrue(nodes.isNotEmpty())
        }
        compose.onNodeWithText("Side plank").assertIsDisplayed()
        compose.onNodeWithText("Hip flexion").assertIsDisplayed()
        compose.onNodeWithText(Phase1Copy.EVENING_TITLE).assertIsDisplayed()
        compose.onNodeWithText(Phase1Copy.MORNING_TITLE).assertIsDisplayed()
        capture("today-cards")
    }

    @Test
    fun morningSheetShowsStillGuideTimerAndComputedProgress() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = slot(
                            MicroRoutineSlot.MORNING,
                            Phase1Copy.MORNING_TITLE,
                            MicroRoutineCatalog.MORNING,
                        ),
                        onToggle = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MicroRoutineTags.CLOSE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.SHEET).assertIsDisplayed()
        compose.onAllNodesWithText("Morning").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onNodeWithText("8 min · 0 of 6 done").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.STRIP).assertIsDisplayed()
        compose.onNodeWithText("Step 1 of 6").assertIsDisplayed()
        compose.onAllNodesWithText("Joint Circles").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onNodeWithText(Phase1Copy.HOW_TO).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Stand tall with space around you.").assertIsDisplayed()
        compose.onNodeWithText("1. Circle the wrists, elbows, shoulders, hips, and ankles in turn.")
            .assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.START_TIMER).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.MARK_DONE).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.CLOSE).assertIsDisplayed()
        compose.onAllNodesWithText("Ankle rocks").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onAllNodesWithText("60s").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-banded-standing-hip-flexion")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-banded-standing-hip-flexion"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Step 6 of 6").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("10 reps per side · Mini band").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithText(Phase1Copy.perSideReps(10)).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.START_TIMER).assertDoesNotExist()
        capture("morning-guide-sheet")
    }

    @Test
    fun tappingAStepFocusesItsGuideAndPerSideTimerLabel() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = slot(
                            MicroRoutineSlot.EVENING,
                            Phase1Copy.EVENING_TITLE,
                            MicroRoutineCatalog.EVENING,
                        ),
                        onToggle = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MicroRoutineTags.CLOSE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("7 min · 0 of 7 done").assertIsDisplayed()
        compose.onNodeWithText("Step 1 of 7").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-copenhagen-plank-short-lever")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-copenhagen-plank-short-lever"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Step 4 of 7").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Step 4 of 7").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("20s per side (40s total) · Bench").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithText(Phase1Copy.START_TIMER).assertIsDisplayed()
        compose.onNodeWithText("Set a bench beside you and rest the top knee on the pad.")
            .assertIsDisplayed()
        capture("evening-copenhagen-guide")
    }

    private fun homeUi() = MicroRoutineHomeUi(
        morning = slot(MicroRoutineSlot.MORNING, Phase1Copy.MORNING_TITLE, MicroRoutineCatalog.MORNING),
        evening = slot(MicroRoutineSlot.EVENING, Phase1Copy.EVENING_TITLE, MicroRoutineCatalog.EVENING),
        streakDays = 0,
        streakLabel = Phase1Copy.STREAK_NONE,
    )

    private fun slot(
        slot: MicroRoutineSlot,
        title: String,
        items: List<com.sinura.personaltrainer.domain.MicroRoutineItem>,
    ) = MicroRoutineSlotUi(
        slot = slot,
        title = title,
        items = items,
        completedIds = emptySet(),
        status = MicroRoutineStatus.PENDING,
    )

    private fun capture(name: String) {
        val bitmap = compose.runOnIdle {
            val decor = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
                ?: compose.activity.window.decorView
            val out = Bitmap.createBitmap(
                decor.width.coerceAtLeast(1),
                decor.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            decor.draw(Canvas(out))
            out
        }
        try {
            val dir = File("build/screen-renders/micro-routine-guide").apply { mkdirs() }
            FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
        } finally {
            bitmap.recycle()
        }
    }
}

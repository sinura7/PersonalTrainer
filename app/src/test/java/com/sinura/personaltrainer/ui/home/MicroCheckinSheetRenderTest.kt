package com.sinura.personaltrainer.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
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
class MicroCheckinSheetRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun morningStepOneShowsStripMediaAndPinnedTimer() {
        showMorning(completed = emptySet())
        waitForSheet()
        compose.onNodeWithText("Step 1 of 6").assertIsDisplayed()
        compose.onNodeWithText("Joint Circles").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.STRIP).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.START_TIMER).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.CLOSE).assertIsDisplayed()
        capture("morning-step-1")
    }

    @Test
    fun morningStepSixIsTheRepStepWithEarlierStepsDone() {
        val done = MicroRoutineCatalog.MORNING.take(5).map { it.id }.toSet()
        showMorning(completed = done)
        waitForSheet()
        compose.onNodeWithText("Step 6 of 6").assertIsDisplayed()
        compose.onNodeWithText("Banded Standing Hip Flexion").assertIsDisplayed()
        compose.onNodeWithText("8 min · 5 of 6 done").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.MARK_DONE).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.START_TIMER).assertDoesNotExist()
        capture("morning-step-6")
    }

    @Test
    fun eveningSheetOpensOnStepOneWithTheSelectedChipVisible() {
        showEvening()
        waitForSheet()
        compose.onNodeWithText("Step 1 of 7").assertIsDisplayed()
        compose.onNodeWithText("Couch Stretch with pelvic tuck").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-couch-stretch"))
            .assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.FOCUSED).assertIsDisplayed()
        capture("evening-open-step-1")
    }

    @Test
    fun eveningStripScrolledToTheLastStep() {
        showEvening()
        waitForSheet()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-hamstring-stretch")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-hamstring-stretch"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Step 7 of 7").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Hamstring Stretch").assertIsDisplayed()
        capture("strip-scrolled")
    }

    @Test
    fun eveningStepFourShowsCopenhagenAndPerSideTimer() {
        showEvening()
        waitForSheet()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-copenhagen-plank-short-lever")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-copenhagen-plank-short-lever"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Step 4 of 7").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Copenhagen Plank Short-Lever").assertIsDisplayed()
        compose.onNodeWithText("Copenhagen").assertIsDisplayed()
        compose.onNodeWithText(Phase1Copy.START_TIMER).assertIsDisplayed()
        capture("evening-step-4")
    }

    @Test
    fun completedStepShowsUndo() {
        showMorning(completed = emptySet(), interactive = true)
        waitForSheet()
        compose.onNodeWithTag(MicroRoutineTags.MARK_DONE).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Step 2 of 6").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-joint-circles"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(Phase1Copy.UNDO).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(Phase1Copy.UNDO).assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.CLOSE).assertIsDisplayed()
        capture("completed-step-undo")
    }

    private fun showMorning(completed: Set<String>, interactive: Boolean = false) {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    var done by remember { mutableStateOf(completed) }
                    MicroRoutineCheckinSheet(
                        slot = MicroRoutineSlotUi(
                            slot = MicroRoutineSlot.MORNING,
                            title = Phase1Copy.MORNING_TITLE,
                            items = MicroRoutineCatalog.MORNING,
                            completedIds = done,
                            status = MicroRoutineStatus.PENDING,
                        ),
                        onToggle = { id ->
                            if (interactive) {
                                done = if (id in done) done - id else done + id
                            }
                        },
                        onDismiss = {},
                    )
                }
            }
        }
    }

    private fun showEvening() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = MicroRoutineSlotUi(
                            slot = MicroRoutineSlot.EVENING,
                            title = Phase1Copy.EVENING_TITLE,
                            items = MicroRoutineCatalog.EVENING,
                            completedIds = emptySet(),
                            status = MicroRoutineStatus.PENDING,
                        ),
                        onToggle = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    private fun waitForSheet() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MicroRoutineTags.CLOSE).fetchSemanticsNodes().isNotEmpty()
        }
    }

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
            val dir = File("build/screen-renders/micro-checkin-sheet").apply { mkdirs() }
            FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
        } finally {
            bitmap.recycle()
        }
    }
}

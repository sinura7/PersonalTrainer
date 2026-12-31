package com.sinura.personaltrainer.ui.components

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
import com.sinura.personaltrainer.domain.DefaultExercises
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.LegalCopy
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.home.MicroRoutineCheckinSheet
import com.sinura.personaltrainer.ui.home.MicroRoutineSlotUi
import com.sinura.personaltrainer.ui.home.MicroRoutineTags
import com.sinura.personaltrainer.ui.settings.AboutSection
import com.sinura.personaltrainer.ui.settings.SettingsTags
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.workout.WorkoutGuideDrawer
import com.sinura.personaltrainer.ui.workout.WorkoutGuideTags
import java.io.File
import java.io.FileOutputStream
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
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
class MoveKitPreviewRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun resetRuntime() {
        MoveKitPreviewRuntime.forceOffline = false
        MoveKitPreviewRuntime.testFramePath = null
    }

    @After
    fun clearRuntime() {
        MoveKitPreviewRuntime.forceOffline = false
        MoveKitPreviewRuntime.testFramePath = null
    }

    @Test
    fun previewThumbAloneShowsThePreviewTag() {
        MoveKitPreviewRuntime.testFramePath = frame("dead-bug-frame.png")
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MoveKitPreviewThumb(
                        exerciseId = "ex-dead-bug",
                        imageKey = "ex_dead_bug",
                        size = ThumbSize.guide,
                    )
                }
            }
        }
        compose.onNodeWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true).assertIsDisplayed()
        capture("preview-thumb-alone")
    }

    @Test
    fun morningGuideShowsMoveKitPreviewOnDeadBug() {
        MoveKitPreviewRuntime.testFramePath = frame("dead-bug-frame.png")
        showMorningSheet()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-dead-bug")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-dead-bug"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Dead Bug").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.FOCUSED).performScrollTo()
        compose.onNodeWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("Dead Bug").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        capture("morning-movekit-preview")
    }

    @Test
    fun morningGuideKeepsTemperStillOnJointCircles() {
        showMorningSheet()
        compose.onNodeWithText("Step 1 of 6").assertIsDisplayed()
        compose.onAllNodesWithText("Joint Circles").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onNodeWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true).assertDoesNotExist()
        capture("morning-keep-temper-still")
    }

    @Test
    fun morningGuideFallsBackToPosterWhenOffline() {
        MoveKitPreviewRuntime.forceOffline = true
        showMorningSheet()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-dead-bug")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-dead-bug"))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Dead Bug").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MoveKitPreviewTags.FALLBACK, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.FOCUSED).performScrollTo()
        compose.onNodeWithTag(MoveKitPreviewTags.FALLBACK, useUnmergedTree = true).assertIsDisplayed()
        capture("morning-offline-fallback")
    }

    @Test
    fun workoutGuideShowsRenamedInclinePress() {
        MoveKitPreviewRuntime.testFramePath = frame("incline-frame.png")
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
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    var open by remember { mutableStateOf(true) }
                    WorkoutGuideDrawer(
                        exercise = exercise,
                        expanded = open,
                        onToggle = { open = !open },
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Barbell Incline Bench Press").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(WorkoutGuideTags.DRAWER).assertIsDisplayed()
        compose.onNodeWithText("Barbell Incline Bench Press").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MoveKitPreviewTags.PREVIEW, useUnmergedTree = true).assertIsDisplayed()
        capture("renamed-incline-guide")
    }

    @Test
    fun aboutShowsMoveKitAttribution() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    AboutSection()
                }
            }
        }
        compose.onNodeWithTag(SettingsTags.ABOUT_MOVEKIT).assertIsDisplayed()
        compose.onNodeWithText(LegalCopy.MOVEKIT_ATTRIBUTION_ROW).assertIsDisplayed()
        compose.onNodeWithText(LegalCopy.MOVEKIT_ATTRIBUTION).assertIsDisplayed()
        capture("about-movekit-attribution")
    }

    private fun showMorningSheet() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = MicroRoutineSlotUi(
                            slot = MicroRoutineSlot.MORNING,
                            title = Phase1Copy.MORNING_TITLE,
                            items = MicroRoutineCatalog.MORNING,
                            completedIds = emptySet(),
                            status = MicroRoutineStatus.PENDING,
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
    }

    private fun frame(name: String): String {
        val file = listOf(
            File("src/test/resources/movekit/$name"),
            File("app/src/test/resources/movekit/$name"),
        ).first { it.isFile }
        return file.absolutePath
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
            val dir = File("build/screen-renders/movekit-preview").apply { mkdirs() }
            FileOutputStream(File(dir, "$name.png")).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
        } finally {
            bitmap.recycle()
        }
    }
}

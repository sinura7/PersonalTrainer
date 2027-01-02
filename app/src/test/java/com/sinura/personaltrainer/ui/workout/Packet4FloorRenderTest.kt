package com.sinura.personaltrainer.ui.workout

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Packet 4 native frames of the live strength floor. Writes PNGs under
 * `packet4.out` (default `build/packet4-renders`) for before/after review.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w412dp-h840dp-xhdpi")
class Packet4FloorRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var deps: FakeAppDependencies
    private val viewModels = mutableListOf<ActiveWorkoutViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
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
    fun startOfExerciseAt412() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList())
        render("start-412", vm)
    }

    @Test
    fun midSetAt412() {
        val vm = openLegExtension(deps, viewModels, loggedSets = twoWorkingSetsLogged())
        render("mid-412", vm)
    }

    @Test
    fun rightAfterLoggingAt412() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList())
        render("after-log-412", vm) {
            compose.waitUntil(timeoutMillis = 20_000) { FLOOR_LIFT_READY(vm.uiState.value) }
            vm.logSet()
            compose.waitUntil(timeoutMillis = 20_000) {
                (vm.uiState.value.session?.sets?.size ?: 0) >= 1
            }
            compose.onNodeWithTag(WorkoutTestTags.CONTENT)
                .performScrollToNode(hasTestTag(WorkoutTestTags.LOGGED_EFFORT))
        }
        assertTrue((vm.uiState.value.session?.sets?.size ?: 0) >= 1)
        assertTrue(vm.uiState.value.session?.sets?.single()?.rpe == null)
    }

    @Test
    fun settingEffortAt412() {
        val vm = openLegExtension(deps, viewModels, loggedSets = emptyList())
        render("effort-412", vm) {
            compose.waitUntil(timeoutMillis = 20_000) { FLOOR_LIFT_READY(vm.uiState.value) }
            vm.logSet()
            compose.waitUntil(timeoutMillis = 20_000) {
                (vm.uiState.value.session?.sets?.size ?: 0) >= 1
            }
            compose.onNodeWithTag(WorkoutTestTags.CONTENT)
                .performScrollToNode(hasTestTag(WorkoutTestTags.LOGGED_EFFORT))
            compose.onNodeWithTag(WorkoutTestTags.LOGGED_EFFORT).performClick()
            compose.waitUntil(timeoutMillis = 20_000) {
                compose.onAllNodesWithTag(WorkoutTestTags.rpeChoice(8)).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun lastSetFinishAt412() {
        val vm = openLegExtension(
            deps,
            viewModels,
            loggedSets = twoWorkingSetsLogged() + twoWorkingSetsLogged().take(1),
            targetSets = 3,
        )
        render("finish-412", vm) {
            compose.waitUntil(timeoutMillis = 20_000) {
                vm.primaryAction.value.kind == WorkoutPrimaryKind.NEXT_EXERCISE ||
                    vm.primaryAction.value.kind == WorkoutPrimaryKind.FINISH
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun midSetAt360() {
        val vm = openLegExtension(deps, viewModels, loggedSets = twoWorkingSetsLogged())
        render("mid-360", vm, widthDp = 360, heightDp = 800) {
            compose.onNodeWithTag(WorkoutTestTags.CONTENT)
                .performScrollToNode(hasTestTag(WorkoutTestTags.SET_HISTORY))
        }
    }

    @Test
    fun midSetAt412Font16() {
        val vm = openLegExtension(deps, viewModels, loggedSets = twoWorkingSetsLogged())
        render("mid-412-font16", vm, fontScale = 1.6f) {
            compose.onNodeWithTag(WorkoutTestTags.CONTENT)
                .performScrollToNode(hasTestTag(WorkoutTestTags.TEMPO_LINE))
        }
    }

    private fun render(
        name: String,
        vm: ActiveWorkoutViewModel,
        widthDp: Int = 412,
        heightDp: Int = 840,
        fontScale: Float = 1f,
        drive: () -> Unit = {},
    ) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalWeightUnit provides WeightUnit.LBS,
                LocalDensity provides Density(density = base.density, fontScale = fontScale),
            ) {
                PersonalTrainerTheme {
                    Box(
                        Modifier
                            .width(widthDp.dp)
                            .height(heightDp.dp)
                            .background(Pit),
                    ) {
                        ActiveWorkoutScreen(
                            onExit = {},
                            onFinished = {},
                            viewModel = vm,
                            restNotificationsEnabledOverride = true,
                        )
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 20_000) { vm.uiState.value.loadState == SessionLoadState.FOUND }
        compose.waitUntil(timeoutMillis = 20_000) { vm.uiState.value.session?.exercises?.isNotEmpty() == true }
        compose.waitForIdle()
        drive()
        compose.waitForIdle()
        val bitmap = compose.runOnIdle {
            val activity = compose.activity.window.decorView
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
                ?.takeIf { it.isShowing }
                ?.window
                ?.decorView
            val width = maxOf(activity.width, dialog?.width ?: 0).coerceAtLeast(1)
            val height = maxOf(activity.height, dialog?.height ?: 0).coerceAtLeast(1)
            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            activity.draw(canvas)
            dialog?.draw(canvas)
            out
        }
        val dir = File("build/packet4-renders").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        assertTrue(bitmap.width > 0 && bitmap.height > 0)
        compose.onNodeWithTag(WorkoutTestTags.PROGRESS_LINE).assertExists()
    }
}

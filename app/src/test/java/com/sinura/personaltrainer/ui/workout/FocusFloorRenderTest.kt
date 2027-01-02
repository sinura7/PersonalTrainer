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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.WeightConverter
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.testutil.TestSetInput
import com.sinura.personaltrainer.testutil.insertTestExercise
import com.sinura.personaltrainer.testutil.seedTestWorkout
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Motion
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class FocusFloorRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var deps: FakeAppDependencies
    private val dispatcher = UnconfinedTestDispatcher()
    private val viewModels = mutableListOf<ActiveWorkoutViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        runBlocking { deps.preferencesRepository.setWeightUnit(WeightUnit.LBS) }
    }

    @After
    fun tearDown() {
        runBlocking { viewModels.forEach { it.clearAndJoinForTest() } }
        deps.restTimerController.stop()
        deps.close()
        Dispatchers.resetMain()
    }

    @Test fun start412() = render("start-412", open())

    @Test fun after412() {
        val vm = open()
        render("after-412", vm) {
            logAndSkip(vm)
            compose.waitUntil(20_000) { vm.restTimerState.value.running }
            compose.waitUntil(20_000) { vm.uiState.value.draft.reps == 7 }
            dismissBatteryHint(vm)
        }
    }

    @Test fun effort412() {
        val vm = open()
        render("effort-412", vm) {
            compose.waitUntil(20_000) { vm.uiState.value.canLog }
            compose.onNodeWithTag(WorkoutTestTags.LOG_SET).performClick()
            compose.waitUntil(20_000) {
                compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test fun done412() {
        val vm = open()
        render("done-412", vm) {
            logAndSaveEffort(vm)
            compose.waitUntil(20_000) { vm.uiState.value.draft.reps == 7 }
            advancePastDoubleTap()
            logAndSkip(vm)
            compose.waitUntil(20_000) { vm.uiState.value.draft.reps == 9 }
            advancePastDoubleTap()
            logAndSkip(vm)
            compose.waitUntil(20_000) { vm.primaryAction.value.kind == WorkoutPrimaryKind.NEXT_EXERCISE }
            compose.waitUntil(20_000) { vm.restTimerState.value.running }
            dismissBatteryHint(vm)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun start360() = render("start-360", open(), 360, 800)

    @Test
    fun startLargeFont() = render("start-412-font16", open(), fontScale = 1.6f)

    private fun dismissBatteryHint(vm: ActiveWorkoutViewModel) {
        if (!vm.restTimerState.value.batteryHint) return
        val gotIt = compose.onAllNodes(hasText("Got it") and hasClickAction())
        if (gotIt.fetchSemanticsNodes().isNotEmpty()) {
            gotIt[0].performClick()
        } else {
            vm.acknowledgeRestBatteryHint()
        }
        compose.waitUntil(20_000) { !vm.restTimerState.value.batteryHint }
        compose.waitForIdle()
    }

    private fun logAndSaveEffort(vm: ActiveWorkoutViewModel) {
        logSet(vm)
        compose.onNodeWithTag(WorkoutTestTags.EFFORT_SAVE).performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isEmpty()
        }
        settleAfterLog(vm)
    }

    private fun logAndSkip(vm: ActiveWorkoutViewModel) {
        logSet(vm)
        compose.dismissEffortSheetIfOpen()
        settleAfterLog(vm)
    }

    private fun logSet(vm: ActiveWorkoutViewModel) {
        val before = vm.uiState.value.session?.sets?.count { !it.isWarmup } ?: 0
        compose.waitUntil(20_000) { vm.uiState.value.canLog }
        compose.onNodeWithTag(WorkoutTestTags.LOG_SET).assertIsDisplayed().assertIsEnabled().performClick()
        try {
            compose.waitUntil(20_000) { (vm.uiState.value.session?.sets?.count { !it.isWarmup } ?: 0) > before }
        } catch (timedOut: Throwable) {
            val state = vm.uiState.value
            throw AssertionError(
                "log did not land: before=$before sets=${state.session?.sets?.size} canLog=${state.canLog} logging=${state.logging} locked=${state.entryLocked} draft=${state.draft} error=${state.error}",
                timedOut,
            )
        }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(WorkoutTestTags.EFFORT_SAVE).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun settleAfterLog(vm: ActiveWorkoutViewModel) {
        dispatcher.scheduler.advanceTimeBy(Motion.ROW_SETTLE_MS.toLong() + 1)
        dispatcher.scheduler.runCurrent()
        compose.waitForIdle()
        if (vm.personalRecord.value != null) vm.onPersonalRecordShown()
        compose.waitForIdle()
    }

    private fun advancePastDoubleTap() {
        compose.mainClock.advanceTimeBy(500)
        dispatcher.scheduler.advanceTimeBy(500)
        dispatcher.scheduler.runCurrent()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        compose.waitForIdle()
    }

    private fun open(): ActiveWorkoutViewModel {
        val sessionId = runBlocking {
            seedTestWorkout(
                deps = deps,
                exerciseId = "ex-incline-bench-press",
                exerciseName = "Incline press",
                routineId = "routine-kinobody-a-prior",
                routineName = "Kinobody A",
                targetSets = 3,
                targetReps = 5,
                targetWeightKg = WeightConverter.lbsToKg(180.0),
                restSeconds = 180,
                loggedSets = listOf(TestSetInput(weightKg = WeightConverter.lbsToKg(180.0), reps = 5, rpe = 8)),
                finish = true,
                imageKey = "ex_incline_bench_press",
            )
            val id = seedTestWorkout(
                deps = deps,
                exerciseId = "ex-incline-bench-press",
                exerciseName = "Incline press",
                routineId = "routine-kinobody-a",
                routineName = "Kinobody A",
                targetSets = 3,
                targetReps = 5,
                targetWeightKg = WeightConverter.lbsToKg(185.0),
                restSeconds = 180,
                imageKey = "ex_incline_bench_press",
            ).session.id
            val remaining = listOf(
                Triple("ex-overhead-press", "Overhead press", "ex_overhead_press") to 3,
                Triple("ex-dip", "Dip", "ex_dip") to 3,
                Triple("ex-lateral-raise", "Lateral raise", "ex_lateral_raise") to 3,
                Triple("ex-tricep-pushdown", "Tricep pushdown", "ex_tricep_pushdown") to 3,
                Triple("ex-suitcase-carry", "Suitcase carry", "ex_suitcase_carry") to 3,
                Triple("ex-dead-hang", "Dead hang", "ex_dead_hang") to 2,
            )
            remaining.forEach { (lift, sets) ->
                val exercise = insertTestExercise(
                    deps = deps,
                    id = lift.first,
                    name = lift.second,
                    imageKey = lift.third,
                )
                deps.workoutRepository.addExerciseToSession(
                    id,
                    exercise,
                    targetSets = sets,
                    targetReps = 8,
                    targetWeightKg = 40.0,
                    restSeconds = 180,
                )
            }
            val row = checkNotNull(deps.database.workoutDao().getSessionRow(id))
            deps.database.workoutDao().updateSession(
                row.copy(startedAt = System.currentTimeMillis() - 18 * 60_000L),
            )
            id
        }
        return floorViewModel(deps, sessionId).also(viewModels::add)
    }

    private fun render(
        name: String,
        vm: ActiveWorkoutViewModel,
        widthDp: Int = 412,
        heightDp: Int = 915,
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
                    Box(Modifier.width(widthDp.dp).height(heightDp.dp).background(Pit)) {
                        ActiveWorkoutScreen(onExit = {}, onFinished = {}, viewModel = vm, restNotificationsEnabledOverride = true)
                    }
                }
            }
        }
        compose.waitUntil(20_000) { vm.uiState.value.session?.exercises?.size == 7 }
        compose.waitUntil(20_000) { vm.uiState.value.lastPerformance?.topSet?.reps == 5 }
        compose.waitForIdle()
        drive()
        compose.waitForIdle()
        val bitmap = compose.runOnIdle {
            val view = compose.activity.window.decorView
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
            val out = Bitmap.createBitmap(maxOf(view.width, dialog?.width ?: 0).coerceAtLeast(1), maxOf(view.height, dialog?.height ?: 0).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            view.draw(canvas)
            dialog?.draw(canvas)
            out
        }
        val dir = File("build/floor-focus").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val publishedRoot = File("/opt/cursor/artifacts")
        if (publishedRoot.isDirectory || publishedRoot.mkdirs()) {
            val published = File(publishedRoot, "floor-focus").apply { mkdirs() }
            FileOutputStream(File(published, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

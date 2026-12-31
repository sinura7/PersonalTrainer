package com.sinura.personaltrainer.ui.plan

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.domain.ProgramCopy
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.testutil.FrozenTime
import com.sinura.personaltrainer.ui.home.MicroRoutineCheckinSheet
import com.sinura.personaltrainer.ui.home.MicroRoutineSlotUi
import com.sinura.personaltrainer.ui.home.MicroRoutineTags
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import com.sinura.personaltrainer.ui.workout.showFloor
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class WeeklyPlanRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private val week1Monday = LocalDate.of(2026, 8, 17)
    private lateinit var deps: FakeAppDependencies
    private var viewModel: PlanViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun weekOnePlanShowsAbaAndSaturdayZone2() {
        openAcceptedPlan(week1Monday)
        showPlan()
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.day(week1Monday.toEpochDay())))
        compose.onNodeWithText("Kinobody A").assertIsDisplayed()
        capture("plan-week-1")
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.day(week1Monday.toEpochDay() + 5)))
        compose.onNodeWithText(ProgramCopy.ZONE2).assertIsDisplayed()
        compose.onNodeWithText(ProgramCopy.ZONE2_CAPTION).assertIsDisplayed()
        capture("saturday-cardio-row")
    }

    @Test
    fun weekTwoPlanShowsBab() {
        val week2Monday = week1Monday.plusDays(7)
        openAcceptedPlan(week2Monday)
        showPlan()
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.day(week2Monday.toEpochDay())))
        compose.onNodeWithText("Kinobody B").assertIsDisplayed()
        capture("plan-week-2")
    }

    @Test
    fun morningAndEveningSheetsShowNewSteps() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = slot(MicroRoutineSlot.MORNING, Phase1Copy.MORNING_TITLE, MicroRoutineCatalog.MORNING),
                        onToggle = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MicroRoutineTags.CLOSE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("8 min · 0 of 6 done").assertIsDisplayed()
        capture("morning-sheet")
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-banded-standing-hip-flexion")))
        compose.onNodeWithTag(
            MicroRoutineTags.chipTag(MicroRoutineSlot.MORNING, "ex-banded-standing-hip-flexion"),
        ).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Banded Standing Hip Flexion").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.FOCUSED).performScrollTo()
        compose.onAllNodesWithText("Banded Standing Hip Flexion").fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithText("1. Drive one knee up toward hip height.").assertIsDisplayed()
        capture("hip-flexion-guide")
    }

    @Test
    fun eveningSheetShowsSevenSteps() {
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    MicroRoutineCheckinSheet(
                        slot = slot(MicroRoutineSlot.EVENING, Phase1Copy.EVENING_TITLE, MicroRoutineCatalog.EVENING),
                        onToggle = {},
                        onDismiss = {},
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Couch Stretch with pelvic tuck").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("7 min · 0 of 7 done").assertIsDisplayed()
        compose.onNodeWithTag(MicroRoutineTags.STRIP)
            .performScrollToNode(hasTestTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-side-plank")))
        compose.onNodeWithTag(MicroRoutineTags.chipTag(MicroRoutineSlot.EVENING, "ex-side-plank")).assertIsDisplayed()
        capture("evening-sheet")
    }

    private fun openAcceptedPlan(today: LocalDate) {
        val noon = today.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            insights = MutableStateFlow(TrainingInsights()),
            scheduler = dispatcher,
            time = FrozenTime(noon, "UTC"),
        )
        runBlocking {
            deps.dbMaintenance.seedCatalog()
            val proposed = deps.programRepository.proposeKinobody(
                startEpochDay = week1Monday.toEpochDay(),
                gymId = GymDisplay.COTRELLE_ID,
            )
            deps.programRepository.accept(proposed.id, sessionLive = false)
        }
        viewModel = PlanViewModel(ApplicationProvider.getApplicationContext(), deps)
    }

    private fun showPlan() {
        val today = deps.time.civilDate(deps.time.nowMillis()).epochDay
        compose.showFloor {
            CompositionLocalProvider(LocalTodayEpochDay provides today) {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    PlanScreen(
                        onOpenRoutine = {},
                        onOpenRoutines = {},
                        onOpenDay = { _, _ -> },
                        viewModel = checkNotNull(viewModel),
                    )
                }
            }
        }
        compose.waitUntil(20_000) { viewModel?.uiState?.value?.isLoading == false }
        compose.waitForIdle()
    }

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
            val dir = File("build/screen-renders/weekly-plan").apply { mkdirs() }
            FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(bitmap.width > 0 && bitmap.height > 0)
        } finally {
            bitmap.recycle()
        }
    }
}

package com.sinura.personaltrainer.ui.plan

import android.app.Application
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
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.domain.PlanMicroProjection
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.domain.WeekBoard
import com.sinura.personaltrainer.testutil.FrozenTime
import com.sinura.personaltrainer.ui.home.MicroRoutineTags
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import com.sinura.personaltrainer.ui.workout.showFloor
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class PlanMicroRoutineRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.of(2026, 12, 24)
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
    fun planShowsMorningAndEveningAndTodayOpensCheckinSheet() {
        openPlan()
        showPlan()
        val todayEpoch = today.toEpochDay()
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.micro(todayEpoch, MicroRoutineSlot.MORNING.name)))
        compose.onNodeWithTag(PlanTags.micro(todayEpoch, MicroRoutineSlot.MORNING.name)).assertIsDisplayed()
        compose.onNodeWithTag(PlanTags.micro(todayEpoch, MicroRoutineSlot.EVENING.name)).assertIsDisplayed()
        compose.onAllNodesWithText(Phase1Copy.MORNING_TITLE).fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithTag(PlanTags.micro(todayEpoch, MicroRoutineSlot.MORNING.name)).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MicroRoutineTags.MARK_DONE).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MicroRoutineTags.SHEET).assertIsDisplayed()
        repeat(6) {
            compose.onNodeWithTag(MicroRoutineTags.MARK_DONE).performClick()
            compose.waitForIdle()
        }
        compose.waitUntil(10_000) {
            runBlocking {
                deps.phase1Repository.checkin(todayEpoch, MicroRoutineSlot.MORNING)?.status ==
                    MicroRoutineStatus.COMPLETED.name
            }
        }
        compose.waitUntil(10_000) {
            viewModel?.uiState?.value?.microCheckins?.any {
                it.localEpochDay == todayEpoch &&
                    it.slot == MicroRoutineSlot.MORNING &&
                    it.status == MicroRoutineStatus.COMPLETED
            } == true
        }
    }

    @Test
    fun pastUnloggedMicroRoutinesDoNotInflateSkippedCount() {
        openPlan()
        showPlan()
        val yesterday = today.toEpochDay() - 1
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.micro(yesterday, MicroRoutineSlot.EVENING.name)))
        compose.onNodeWithTag(PlanTags.micro(yesterday, MicroRoutineSlot.EVENING.name)).assertIsDisplayed()
        compose.onAllNodesWithText(PlanMicroProjection.NOT_LOGGED).fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        compose.onNodeWithTag(PlanTags.micro(yesterday, MicroRoutineSlot.MORNING.name)).performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag(MicroRoutineTags.SHEET).fetchSemanticsNodes().isEmpty())
        val state = checkNotNull(viewModel).uiState.value
        val weekStart = WeekBoard.weekStartEpochDay(today.toEpochDay(), state.preferences.weekStart)
        val cells = WeekBoard.forWeek(weekStart, state.occurrences, state.rules)
        assertEquals(0, cells.sumOf { it.skippedCount })
        assertTrue(WeekBoard.summary(cells).contains("0 skipped"))
    }

    private fun openPlan() {
        val noon = today.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            insights = MutableStateFlow(TrainingInsights()),
            scheduler = dispatcher,
            time = FrozenTime(noon, "UTC"),
        )
        viewModel = PlanViewModel(ApplicationProvider.getApplicationContext(), deps)
    }

    private fun showPlan() {
        val todayEpoch = deps.time.civilDate(deps.time.nowMillis()).epochDay
        compose.showFloor {
            CompositionLocalProvider(LocalTodayEpochDay provides todayEpoch) {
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
}

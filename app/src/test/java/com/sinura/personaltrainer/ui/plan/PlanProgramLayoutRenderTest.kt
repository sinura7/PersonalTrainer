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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.GymSubstitution
import com.sinura.personaltrainer.domain.ProgramCopy
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.testutil.FrozenTime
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Phase 3 Plan layout: named program rows, hidden empty week during review, Home swap chips. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class PlanProgramLayoutRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private val startMonday = LocalDate.of(2026, 8, 17)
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
    fun reviewHidesEmptyWeekAndShowsHomeSwapChips() {
        openPlan(startMonday)
        runBlocking {
            deps.dbMaintenance.seedCatalog()
            deps.programRepository.proposeKinobody(
                startEpochDay = startMonday.toEpochDay(),
                gymId = GymDisplay.HOME_ID,
            )
        }
        showPlan()
        compose.waitUntil(20_000) { viewModel?.uiState?.value?.programReviewNeeded == true }
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.PROGRAM_ACCEPT))
        compose.onNodeWithText("New program from chat").assertIsDisplayed()
        compose.onNodeWithText("Back Extension to Hyper Pro back extension").assertIsDisplayed()
        compose.onAllNodesWithText(ProgramCopy.HOME_CHIP).fetchSemanticsNodes().let {
            assertTrue(it.isNotEmpty())
        }
        assertTrue(compose.onAllNodesWithText("No week yet").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Build the week").fetchSemanticsNodes().isEmpty())
        assertTrue(
            compose.onAllNodesWithText("at Home workout", substring = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }

    @Test
    fun acceptedWeekNamesKinobodyAndZone2() {
        openPlan(startMonday)
        runBlocking {
            deps.dbMaintenance.seedCatalog()
            val proposed = deps.programRepository.proposeKinobody(
                startEpochDay = startMonday.toEpochDay(),
                gymId = GymDisplay.COTRELLE_ID,
            )
            deps.programRepository.accept(proposed.id, sessionLive = false)
        }
        showPlan()
        compose.waitUntil(20_000) { viewModel?.uiState?.value?.activeProgramWeekLine != null }
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.PROGRAM_WEEK_STRIP))
        compose.onNodeWithTag(PlanTags.PROGRAM_WEEK_STRIP).assertIsDisplayed()
        compose.onNodeWithTag(PlanTags.programWeekSegment(1)).assertIsDisplayed()
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.day(startMonday.toEpochDay())))
        compose.onNodeWithText("Kinobody A").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText(ProgramCopy.ZONE2).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag(PlanTags.CONTENT)
            .performScrollToNode(hasTestTag(PlanTags.day(startMonday.toEpochDay() + 5)))
        compose.onNodeWithText(ProgramCopy.ZONE2).assertIsDisplayed()
        compose.onNodeWithText(ProgramCopy.ZONE2_CAPTION).assertIsDisplayed()
    }

    @Test
    fun reviewCardDrawsSwapLineWithoutGymSentence() {
        compose.setContent {
            PersonalTrainerTheme {
                ProgramReviewCard(
                    programName = "Kinobody A/B",
                    gymName = GymDisplay.HOME_NAME,
                    sessionLive = false,
                    substitutions = listOf(
                        checkNotNull(
                            GymSubstitution.suggest(
                                gymId = GymDisplay.HOME_ID,
                                exerciseId = "ex-back-extension",
                            ),
                        ),
                    ),
                    mutationEnabled = true,
                    onAccept = {},
                    onKeepCurrent = {},
                )
            }
        }
        compose.onNodeWithText("Back Extension to Hyper Pro back extension").assertIsDisplayed()
        compose.onNodeWithText(ProgramCopy.HOME_CHIP).assertIsDisplayed()
    }

    private fun openPlan(today: LocalDate) {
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
}

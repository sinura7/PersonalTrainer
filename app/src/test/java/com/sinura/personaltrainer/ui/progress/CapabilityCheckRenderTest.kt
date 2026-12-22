package com.sinura.personaltrainer.ui.progress

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.workout.awaitThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Week 12 form loads saved scores and keeps them through a save. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w412dp-h840dp-xhdpi")
class CapabilityCheckRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private lateinit var vm: CapabilityCheckViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() {
        if (::vm.isInitialized) runBlocking { vm.clearAndJoinForTest() }
        deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun savedWeek12ScoresFillTheFormAndSurviveSave() {
        seedWeek12()
        show()
        compose.awaitThat("saved Week 12 scores", vm.ui::value) { vm.ui.value.ready && vm.ui.value.week12 != null }
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.SQUAT)).assertTextEquals("2")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.HANG)).assertTextEquals("15")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.CORE)).assertTextEquals("40")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.KG)).assertTextEquals("50")
        compose.onNodeWithText(Phase1Copy.CAPABILITY_SUBTITLE).assertIsDisplayed()
        compose.onNodeWithText("Lower Lower back hold and load").assertDoesNotExist()
        compose.onNodeWithTag(CapabilityCheckTags.SAVE_WEEK12).performScrollTo().performClick()
        compose.awaitThat("Week 12 save finished", vm.ui::value) { !vm.ui.value.saving && vm.ui.value.week12 != null }
        val saved = runBlocking {
            deps.phase1Repository.observeBenchmarks().first()
                .single { it.weekKind == CapabilityWeekKind.WEEK_12.name }
        }
        assertEquals(2, saved.squatDepthControl)
        assertEquals(15, saved.deadHangSeconds)
        assertEquals(40, saved.coreHoldSeconds)
        assertEquals(50.0, saved.rptTopSetKg, 0.0)
        assertEquals(5, saved.rptTopSetReps)
    }

    @Test
    fun week1BaselineFillsTheFormWhenWeek12IsMissing() {
        runBlocking {
            deps.phase1Repository.upsertBenchmark(
                cycleId = Phase1Copy.LOCAL_CYCLE_ID,
                weekKind = CapabilityWeekKind.BASELINE,
                localEpochDay = 20_000,
                squatDepthControl = 4,
                kneeComfortUnderLoad = 3,
                lowerBackHoldLoad = 2,
                singleLegRdlBalance = 3,
                deadHangSeconds = 25,
                coreHoldSeconds = 35,
                rptTopSetKg = 60.0,
                rptTopSetReps = 5,
            )
        }
        show()
        compose.awaitThat("saved Week 1 scores", vm.ui::value) { vm.ui.value.ready && vm.ui.value.baseline != null }
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.SQUAT)).assertTextEquals("4")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.HANG)).assertTextEquals("25")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.CORE)).assertTextEquals("35")
        compose.onNodeWithTag(CapabilityCheckTags.value(CapabilityCheckTags.KG)).assertTextEquals("60")
    }

    private fun seedWeek12() {
        runBlocking {
            deps.phase1Repository.upsertBenchmark(
                cycleId = Phase1Copy.LOCAL_CYCLE_ID,
                weekKind = CapabilityWeekKind.BASELINE,
                localEpochDay = 20_000,
                squatDepthControl = 3,
                kneeComfortUnderLoad = 3,
                lowerBackHoldLoad = 2,
                singleLegRdlBalance = 3,
                deadHangSeconds = 20,
                coreHoldSeconds = 25,
                rptTopSetKg = 60.0,
                rptTopSetReps = 5,
            )
            deps.phase1Repository.upsertBenchmark(
                cycleId = Phase1Copy.LOCAL_CYCLE_ID,
                weekKind = CapabilityWeekKind.WEEK_12,
                localEpochDay = 20_084,
                squatDepthControl = 2,
                kneeComfortUnderLoad = 4,
                lowerBackHoldLoad = 2,
                singleLegRdlBalance = 4,
                deadHangSeconds = 15,
                coreHoldSeconds = 40,
                rptTopSetKg = 50.0,
                rptTopSetReps = 5,
            )
        }
    }

    private fun show() {
        vm = CapabilityCheckViewModel(
            application = ApplicationProvider.getApplicationContext(),
            container = deps,
        )
        compose.setContent {
            PersonalTrainerTheme {
                CapabilityCheckScreen(onBack = {}, viewModel = vm)
            }
        }
    }
}

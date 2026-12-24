package com.sinura.personaltrainer.ui.history

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.WorkoutSession
import com.sinura.personaltrainer.testutil.TestGymIds
import com.sinura.personaltrainer.testutil.TestSetInput
import com.sinura.personaltrainer.testutil.seedTestWorkout
import com.sinura.personaltrainer.ui.components.GymTags
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import com.sinura.personaltrainer.ui.workout.awaitThat
import com.sinura.personaltrainer.ui.workout.settle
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

/** Session Detail must show the gym saved on the session, not Unassigned. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w412dp-h840dp-xhdpi")
class SessionDetailGymRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var vm: SessionDetailViewModel? = null
    private lateinit var session: WorkoutSession

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        session = runBlocking {
            seedTestWorkout(
                deps = deps,
                loggedSets = listOf(TestSetInput(weightKg = 100.0, reps = 5, rpe = 8)),
                finish = true,
                gymId = TestGymIds.WESTON,
            ).session
        }
    }

    @After fun tearDown() {
        try {
            runBlocking { vm?.clearAndJoinForTest() }
        } finally {
            deps.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun savedWestonSessionShowsWestonRatherThanUnassigned() {
        val model = SessionDetailViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to session.id)),
            container = deps,
        ).also { vm = it }
        compose.setContent {
            CompositionLocalProvider(LocalWeightUnit provides WeightUnit.KG) {
                PersonalTrainerTheme {
                    SessionDetailScreen(onBack = {}, onOpenExercise = {}, onOpenActiveSession = {}, viewModel = model)
                }
            }
        }
        val detailState: () -> Any? = { model.uiState.value }
        compose.awaitThat(what = "detail loads", now = detailState) {
            !model.uiState.value.isLoading && model.uiState.value.gymsReady
        }
        compose.settle()
        compose.onNodeWithTag(SessionDetailTestTags.GYM_ROW).assertIsDisplayed()
        compose.onNodeWithText("Anytime Fitness Weston").assertIsDisplayed()
        compose.onNodeWithTag(GymTags.tag(TestGymIds.WESTON)).assertIsDisplayed()
        compose.onNodeWithTag(GymTags.TAG_UNASSIGNED).assertDoesNotExist()
        compose.onNodeWithText("Unassigned").assertDoesNotExist()
    }
}

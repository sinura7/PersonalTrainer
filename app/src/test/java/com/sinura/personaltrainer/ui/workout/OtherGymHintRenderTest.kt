package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.data.local.entity.ExerciseEntity
import com.sinura.personaltrainer.data.local.entity.GymEntity
import com.sinura.personaltrainer.data.repository.StartSessionOutcome
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.LoadType
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.testutil.TestGymIds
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

/** A machine first seen at this gym still names the other gym's last weight. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class OtherGymHintRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var deps: FakeAppDependencies
    private val viewModels = mutableListOf<ActiveWorkoutViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        runBlocking { deps.preferencesRepository.setWeightUnit(WeightUnit.KG) }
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
    fun pecDeckAtWestonShowsTheMajorMacWeight() {
        val sessionId = runBlocking {
            deps.database.gymDao().upsertAll(
                listOf(
                    gym(TestGymIds.WESTON, "Weston", "WS", 1),
                    gym("gym-af-major-mackenzie", "Major Mac", "MM", 2),
                ),
            )
            deps.database.exerciseDao().insertAll(
                listOf(
                    ExerciseEntity(
                        id = "ex-pec-deck",
                        name = "Machine Pec Fly",
                        muscleGroup = "Chest",
                        notes = "",
                        isCustom = false,
                        equipment = EquipmentType.MACHINE.name,
                        loadType = LoadType.STACK.name,
                        nameKey = "machine pec fly",
                    ),
                ),
            )
            val history = deps.workoutRepository.startFreeWorkoutSafely(gymId = "gym-af-major-mackenzie")
                as StartSessionOutcome.Started
            deps.workoutRepository.addExerciseToSession(
                history.session.id,
                checkNotNull(deps.exerciseRepository.getById("ex-pec-deck")),
                targetSets = 2,
                targetReps = 10,
                targetWeightKg = null,
                restSeconds = 60,
            )
            deps.workoutRepository.logSet(history.session.id, "ex-pec-deck", 45.0, 12, null, false)
            deps.workoutRepository.finishSession(history.session.id, "")
            val live = deps.workoutRepository.startFreeWorkoutSafely(gymId = TestGymIds.WESTON)
                as StartSessionOutcome.Started
            deps.workoutRepository.addExerciseToSession(
                live.session.id,
                checkNotNull(deps.exerciseRepository.getById("ex-pec-deck")),
                targetSets = 2,
                targetReps = 10,
                targetWeightKg = null,
                restSeconds = 60,
            )
            live.session.id
        }
        val vm = floorViewModel(deps, sessionId).also(viewModels::add)
        compose.showWorkoutScreen(vm)
        compose.waitUntil(20_000) { vm.uiState.value.otherGymHint != null }
        compose.onNodeWithText("At Major Mac:", substring = true).assertIsDisplayed()
    }

    private fun gym(id: String, short: String, badge: String, order: Int) = GymEntity(
        id = id,
        name = short,
        shortName = short,
        badge = badge,
        sortOrder = order,
        archivedAtMs = null,
        createdAtMs = 0L,
        updatedAtMs = 0L,
    )
}

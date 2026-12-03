package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.data.local.entity.ExerciseEntity
import com.sinura.personaltrainer.data.repository.AuxiliaryBlocks
import com.sinura.personaltrainer.data.repository.StartSessionOutcome
import com.sinura.personaltrainer.domain.AuxiliaryPack
import com.sinura.personaltrainer.domain.AuxiliaryPacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A warm-up or stretch never asks for a gym. A strength session with none still does. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PackGymUpgradeViewModelTest {
    private lateinit var deps: FakeAppDependencies
    private val models = mutableListOf<ActiveWorkoutViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
    }

    @After
    fun tearDown() = runBlocking {
        models.forEach { it.clearAndJoinForTest() }
        models.clear()
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun aWarmUpDoesNotOpenTheGymSheet() = runBlocking {
        assertFalse(sheetOpens(AuxiliaryPacks.Golf))
    }

    @Test
    fun aStretchDoesNotOpenTheGymSheet() = runBlocking {
        assertFalse(sheetOpens(AuxiliaryPacks.Stretch))
    }

    @Test
    fun nullGymStrengthStillOpensTheGymSheet() = runBlocking {
        val routine = deps.routineRepository.create("Push")
        val loaded = checkNotNull(deps.routineRepository.getById(routine.id))
        val started = deps.workoutRepository.startUngymedRoutine(loaded) as StartSessionOutcome.Started
        val model = viewModel(started.session.id)
        withTimeout(5_000) {
            while (!model.showGymUpgrade.value) yield()
        }
        assertTrue(model.showGymUpgrade.value)
    }

    private suspend fun sheetOpens(pack: AuxiliaryPack): Boolean {
        val existing = deps.database.exerciseDao().getAll().map { it.id }.toSet()
        pack.lifts.map { it.exerciseId }.filterNot { it in existing }.forEach { id ->
            deps.database.exerciseDao().insertAll(
                listOf(
                    ExerciseEntity(
                        id = id,
                        name = id,
                        muscleGroup = "Core",
                        notes = "",
                        isCustom = false,
                    ),
                ),
            )
        }
        val routineId = AuxiliaryBlocks.ensureRoutine(
            pack = pack,
            routines = deps.routineRepository,
            exercises = deps.exerciseRepository,
        )
        val routine = checkNotNull(deps.routineRepository.getById(routineId))
        val started = deps.workoutRepository.startUngymedRoutine(routine) as StartSessionOutcome.Started
        val model = viewModel(started.session.id)
        withTimeout(5_000) {
            while (model.uiState.value.loadState != SessionLoadState.FOUND) yield()
        }
        yield()
        return model.showGymUpgrade.value
    }

    private fun viewModel(sessionId: String) = ActiveWorkoutViewModel(
        application = ApplicationProvider.getApplicationContext(),
        savedStateHandle = SavedStateHandle(mapOf("sessionId" to sessionId)),
        container = deps,
    ).also { models += it }
}

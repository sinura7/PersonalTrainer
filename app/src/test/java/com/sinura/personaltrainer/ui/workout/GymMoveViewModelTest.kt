package com.sinura.personaltrainer.ui.workout

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.data.local.entity.GymEntity
import com.sinura.personaltrainer.data.repository.StartSessionOutcome
import com.sinura.personaltrainer.testutil.TestGymIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Mid-workout move: confirm, refresh, and keep a weight the lifter already typed. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GymMoveViewModelTest {
    @Test
    fun confirmMoveRefreshesPrefillAndKeepsTypedWeight() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Application>()
        val deps = FakeAppDependencies(context)
        deps.database.gymDao().upsertAll(
            listOf(
                gym(TestGymIds.WESTON, "Weston", "WS", 1),
                gym("gym-af-major-mackenzie", "Major Mac", "MM", 2),
            ),
        )
        val started = deps.workoutRepository.startFreeWorkoutSafely(gymId = TestGymIds.WESTON) as StartSessionOutcome.Started
        val model = ActiveWorkoutViewModel(
            application = context,
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to started.session.id)),
            container = deps,
        )
        model.setWeight(42.5)
        model.requestGymMove("missing-gym")
        withTimeout(5_000) {
            while (model.gymMovePrompt.value == null && model.uiState.value.error == null) yield()
        }
        assertNull(model.gymMovePrompt.value)
        model.requestGymMove("gym-af-major-mackenzie")
        withTimeout(5_000) {
            while (model.gymMovePrompt.value == null) yield()
        }
        val prompt = model.gymMovePrompt.value
        assertNotNull(prompt)
        assertEquals("gym-af-major-mackenzie", prompt!!.targetGymId)
        model.confirmGymMove()
        withTimeout(5_000) {
            while (deps.workoutRepository.getSession(started.session.id)?.gymId != "gym-af-major-mackenzie") yield()
        }
        assertEquals("gym-af-major-mackenzie", deps.workoutRepository.getSession(started.session.id)?.gymId)
        assertEquals(42.5, model.uiState.value.draft.weightKg, 0.0)
        Dispatchers.resetMain()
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

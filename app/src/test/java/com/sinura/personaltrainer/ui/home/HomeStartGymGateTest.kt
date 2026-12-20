package com.sinura.personaltrainer.ui.home

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.domain.CardioType
import com.sinura.personaltrainer.testutil.TestGymIds
import com.sinura.personaltrainer.testutil.awaitFirst
import com.sinura.personaltrainer.ui.start.StartCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Strength asks for a gym. Cardio, and a cardio occurrence, do not. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HomeStartGymGateTest {
    @Test
    fun strengthNeedsAGymAndCardioDoesNot() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
            val model = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
            model.uiState.awaitFirst { it.readState == HomeReadState.CURRENT }
            assertFalse(model.requestStart(StartCommand.Free(gymId = null)))
            assertTrue(model.pendingGymCommand.value is StartCommand.Free)
            model.clearPendingGymPick()
            val cardio = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
            cardio.uiState.awaitFirst { it.readState == HomeReadState.CURRENT }
            assertTrue(cardio.requestStart(StartCommand.Cardio(CardioType.RUN)))
            assertNull(cardio.pendingGymCommand.value)
            val admitted = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
            admitted.uiState.awaitFirst { it.readState == HomeReadState.CURRENT }
            assertTrue(admitted.requestStart(StartCommand.Free(gymId = TestGymIds.WESTON)))
            assertNull(admitted.pendingGymCommand.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun reminderOccurrenceAsksOnlyWhenTheDayIsStrength() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            val deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
            val model = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
            model.uiState.awaitFirst { it.readState == HomeReadState.CURRENT }
            assertFalse(
                model.requestStart(
                    StartCommand.Occurrence(occurrenceId = "occ-strength", gymId = null, needsGym = true),
                ),
            )
            assertTrue(model.pendingGymCommand.value is StartCommand.Occurrence)
            model.clearPendingGymPick()
            assertTrue(
                model.requestStart(
                    StartCommand.Occurrence(occurrenceId = "occ-cardio", gymId = null, needsGym = false),
                ),
            )
            assertNull(model.pendingGymCommand.value)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

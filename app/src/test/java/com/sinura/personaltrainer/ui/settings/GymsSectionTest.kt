package com.sinura.personaltrainer.ui.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.data.repository.GymRestoreOutcome
import com.sinura.personaltrainer.data.repository.GymSaveOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GymsSectionTest {

    @Test
    fun saveNewRejectsOverlongNameAndShortName() = runBlocking {
        val deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        val vm = GymsViewModel(ApplicationProvider.getApplicationContext(), deps)
        assertEquals(GymSaveOutcome.Invalid, vm.saveNew("n".repeat(61), "OK", "OK"))
        assertEquals(GymSaveOutcome.Invalid, vm.saveNew("OK", "s".repeat(13), "OK"))
        deps.close()
    }

    @Test
    fun restoreSurfacesBadgeTakenWithoutNameMapping() = runBlocking {
        val deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        val vm = GymsViewModel(ApplicationProvider.getApplicationContext(), deps)
        val repo = deps.gymRepository
        val saved = repo.add("Archive Me", "Archive", "AR")
        assertTrue(saved is GymSaveOutcome.Saved)
        val gymId = (saved as GymSaveOutcome.Saved).gym.id
        repo.archive(gymId)
        repo.add("Other", "Other", "AR")
        val outcome = vm.restore(gymId)
        assertTrue(outcome is GymRestoreOutcome.BadgeTaken)
        deps.close()
    }
}
package com.sinura.personaltrainer.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.testutil.TestGymIds
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GymRepositoryTest {

    private lateinit var db: TemperDatabase
    private lateinit var repo: GymRepository

    @Before
    fun setUp() {
        db = TemperDatabase.inMemoryBuilder(ApplicationProvider.getApplicationContext())
            .allowMainThreadQueries()
            .build()
        repo = GymRepository(db, db.gymDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addValidatesUniqueness() = runBlocking {
        val first = repo.add("Alpha Gym", "Alpha", "AL")
        assertTrue(first is GymSaveOutcome.Saved)
        val dup = repo.add("alpha gym", "Other", "OT")
        assertEquals(GymSaveOutcome.NameTaken, dup)
    }

    @Test
    fun addRejectsOverlengthFields() = runBlocking {
        assertEquals(GymSaveOutcome.Invalid, repo.add("n".repeat(61), "ok", "OK"))
        assertEquals(GymSaveOutcome.Invalid, repo.add("ok", "s".repeat(13), "OK"))
    }

    @Test
    fun restoreRejectsBadgeClash() = runBlocking {
        val archived = repo.add("Soon archived", "Soon", "SZ")
        val gymId = (archived as GymSaveOutcome.Saved).gym.id
        repo.archive(gymId)
        repo.add("Keeper", "Keep", "SZ")
        val outcome = repo.restore(gymId)
        assertTrue(outcome is GymRestoreOutcome.BadgeTaken)
    }

    @Test
    fun archiveRefusesGymHeldByLiveWorkout() = runBlocking {
        val deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        deps.workoutRepository.startFreeWorkoutSafely(gymId = TestGymIds.WESTON)
        assertEquals(GymArchiveOutcome.InUseByLiveWorkout, deps.gymRepository.archive(TestGymIds.WESTON))
        deps.close()
    }

    @Test
    fun archiveRefusesLastActive() = runBlocking {
        val gyms = db.gymDao().getAll().filter { it.archivedAtMs == null }
        assertEquals(5, gyms.size)
        gyms.drop(1).forEach { runBlocking { repo.archive(it.id) } }
        val last = db.gymDao().getAll().single { it.archivedAtMs == null }
        assertEquals(GymArchiveOutcome.LastActiveGym, repo.archive(last.id))
    }
}

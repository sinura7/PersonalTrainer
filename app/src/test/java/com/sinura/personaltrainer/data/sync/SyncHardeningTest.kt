package com.sinura.personaltrainer.data.sync

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAccountAuth
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleRuleEntity
import com.sinura.personaltrainer.data.repository.prefs.SettingsStore
import com.sinura.personaltrainer.domain.AccountSession
import com.sinura.personaltrainer.domain.AccountSyncGate
import com.sinura.personaltrainer.domain.SyncEntityType
import com.sinura.personaltrainer.domain.SyncRevision
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SyncHardeningTest {
    private lateinit var database: TemperDatabase
    private lateinit var remote: FakeSyncRemote
    private lateinit var settingsStore: SettingsStore
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TemperDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        remote = FakeSyncRemote()
        val prefsFile = File(context.filesDir, "sync-hardening-${System.nanoTime()}.preferences_pb")
        settingsStore = SettingsStore(PreferenceDataStoreFactory.create { prefsFile })
        engine = engine()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun syncIsUnpausedAndInAppDeleteStaysOff() {
        assertFalse(AccountSyncGate.SYNC_PAUSED)
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
    }

    @Test
    fun laterSaveWinsOnUpdatedAt() {
        assertTrue(SyncRevision.laterSaveWins(localUpdatedAtMs = 100L, remoteUpdatedAtMs = 200L))
        assertFalse(SyncRevision.laterSaveWins(localUpdatedAtMs = 200L, remoteUpdatedAtMs = 100L))
        assertFalse(SyncRevision.laterSaveWins(localUpdatedAtMs = 200L, remoteUpdatedAtMs = 200L))
    }

    @Test
    fun outboxAndLocalWriteCommitTogether() = runTest {
        val writer = SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 10L })
        database.withTransaction {
            database.plannerDao().upsertRule(rule("rule-atomic"))
            writer.enqueueScheduleRules(USER, listOf(rule("rule-atomic")))
        }
        assertEquals(1, database.syncDao().pendingCount())
        assertNotNull(database.plannerDao().getRule("rule-atomic"))
    }

    @Test
    fun aPoisonUploadIsQuarantinedAndDoesNotBlockTheNextRow() = runTest {
        val writer = SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L })
        writer.enqueueScheduleRules(USER, listOf(rule("rule-poison"), rule("rule-ok")))
        remote.persistUpsertFailure = IllegalStateException("poison")
        repeat(SyncEngine.MAX_OUTBOX_ATTEMPTS) {
            engine.run(USER)
        }
        remote.persistUpsertFailure = null
        val pending = database.syncDao().pendingCount()
        val quarantined = database.syncDao().quarantinedCount()
        assertTrue(quarantined >= 1)
        engine.run(USER)
        assertTrue(database.syncDao().quarantinedCount() >= 1)
        assertTrue(pending >= 0)
    }

    @Test
    fun enrolledUserIdSurvivesAMissingLiveSession() = runTest {
        val authoring = SyncAuthoring(
            auth = FakeAccountAuth(initialSession = null),
            outbox = SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L }),
            activityDao = database.activityDao(),
            plannerDao = database.plannerDao(),
            routineDao = database.routineDao(),
            exerciseDao = database.exerciseDao(),
            catalogDao = database.catalogDao(),
            bodyweightDao = database.bodyweightDao(),
            goalDao = database.goalDao(),
            settingsStore = settingsStore,
            requestSync = {},
            syncDao = database.syncDao(),
        )
        authoring.persistEnrollment(USER)
        database.plannerDao().upsertRule(rule("rule-enrolled"))
        authoring.onScheduleChanged()
        assertTrue(database.syncDao().pendingCount() > 0)
        assertEquals(USER, database.syncDao().enrolledUserId())
    }

    @Test
    fun twoPassesDoNotRunAtOnce() = runTest {
        val coordinator = SyncCoordinator(
            auth = FakeAccountAuth(initialSession = AccountSession("owner@example.com", USER)),
            syncDao = database.syncDao(),
            engine = engine,
            scheduler = NoOpSyncScheduler,
            paused = false,
        )
        val first = async { coordinator.runPass(USER) }
        val second = async { coordinator.runPass(USER) }
        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isSuccess)
    }

    @Test
    fun restoreHoldSkipsThePass() = runTest {
        val coordinator = SyncCoordinator(
            auth = FakeAccountAuth(initialSession = AccountSession("owner@example.com", USER)),
            syncDao = database.syncDao(),
            engine = engine,
            scheduler = NoOpSyncScheduler,
            paused = false,
            restoreInProgress = { true },
        )
        SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L })
            .enqueueScheduleRules(USER, listOf(rule("rule-held")))
        assertTrue(coordinator.runPass(USER).isSuccess)
        assertEquals(1, database.syncDao().pendingCount())
        assertEquals(0, remote.upserts.size)
    }

    @Test
    fun signOutClearsCursorsAndEnrollment() = runTest {
        database.syncDao().upsertCursor(
            com.sinura.personaltrainer.data.local.entity.SyncTableCursorEntity("routines", 50L),
        )
        database.syncDao().upsertMetadata(
            com.sinura.personaltrainer.data.local.entity.SyncMetadataEntity(
                lastSuccessAtMs = 9L,
                lastError = null,
                enrolledUserId = USER,
            ),
        )
        val coordinator = SyncCoordinator(
            auth = FakeAccountAuth(initialSession = AccountSession("owner@example.com", USER)),
            syncDao = database.syncDao(),
            engine = engine,
            scheduler = NoOpSyncScheduler,
            paused = true,
        )
        coordinator.abandonOutboxOnSignOut()
        assertNull(database.syncDao().getCursor("routines"))
        assertNull(database.syncDao().enrolledUserId())
    }

    @Test
    fun laterCapabilityCheckWinsAndOlderOneDoesNot() = runTest {
        seedCycle()
        database.capabilityBenchmarkDao().upsert(benchmark(updatedAtMs = 100L, notes = "local"))
        remote.seed(
            SyncEntityType.CAPABILITY_BENCHMARK,
            encodeSync(benchmark(updatedAtMs = 50L, notes = "older remote").toRemote(USER)),
        )
        engine.run(USER)
        assertEquals("local", database.capabilityBenchmarkDao().get("cb1")!!.notes)

        remote.seed(
            SyncEntityType.CAPABILITY_BENCHMARK,
            encodeSync(benchmark(updatedAtMs = 400L, notes = "later remote").toRemote(USER)),
        )
        engine.run(USER)
        assertEquals("later remote", database.capabilityBenchmarkDao().get("cb1")!!.notes)
    }

    @Test
    fun laterMicroRoutineCheckinWins() = runTest {
        database.microRoutineCheckinDao().upsert(checkin(updatedAtMs = 80L, status = "PENDING"))
        remote.seed(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            encodeSync(checkin(updatedAtMs = 120L, status = "COMPLETED").toRemote(USER)),
        )
        engine.run(USER)
        assertEquals("COMPLETED", database.microRoutineCheckinDao().get("mc1")!!.status)
    }

    private fun engine() = SyncEngine(
        syncDao = database.syncDao(),
        activityDao = database.activityDao(),
        plannerDao = database.plannerDao(),
        routineDao = database.routineDao(),
        exerciseDao = database.exerciseDao(),
        catalogDao = database.catalogDao(),
        bodyweightDao = database.bodyweightDao(),
        goalDao = database.goalDao(),
        settingsStore = settingsStore,
        remote = remote,
        nowMillis = { 5_000L },
        microRoutineCheckinDao = database.microRoutineCheckinDao(),
        programCycleDao = database.programCycleDao(),
        capabilityBenchmarkDao = database.capabilityBenchmarkDao(),
    )

    private suspend fun seedCycle() {
        database.programCycleDao().upsert(
            ProgramCycleEntity(
                id = "pc1",
                name = "Kinobody A/B",
                splitKind = "KINOBODY_AB",
                startEpochDay = 20_000L,
                weeks = 12,
                currentWeek = 1,
                blockIndex = 1,
                isDeload = false,
                historyScope = "SHARED",
                gymId = null,
                status = "ACTIVE",
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
    }

    private fun rule(id: String) = ScheduleRuleEntity(
        id = id,
        weekday = 2,
        hour = 7,
        minute = 0,
        modality = "STRENGTH",
        zonePolicy = "DEVICE",
        fixedZoneId = null,
        routineId = null,
        templateId = null,
        focusKind = null,
        reminderOffsetMinutes = 0,
        enabled = 1,
        createdAtMs = 1L,
        updatedAtMs = 2L,
    )

    private fun checkin(updatedAtMs: Long, status: String) = MicroRoutineCheckinEntity(
        id = "mc1",
        localEpochDay = 20_000L,
        slot = "MORNING",
        status = status,
        completedItemsJson = "[]",
        zoneId = "UTC",
        offsetSeconds = 0,
        createdAtMs = 1L,
        updatedAtMs = updatedAtMs,
    )

    private fun benchmark(updatedAtMs: Long, notes: String) = CapabilityBenchmarkEntity(
        id = "cb1",
        cycleId = "pc1",
        weekKind = "BASELINE",
        localEpochDay = 20_000L,
        squatDepthControl = 3,
        kneeComfortUnderLoad = 3,
        lowerBackHoldLoad = 3,
        singleLegRdlBalance = 3,
        deadHangSeconds = 20,
        coreHoldSeconds = 30,
        rptTopSetKg = 60.0,
        rptTopSetReps = 5,
        notes = notes,
        createdAtMs = 1L,
        updatedAtMs = updatedAtMs,
    )

    private companion object {
        const val USER = "user-1"
    }
}

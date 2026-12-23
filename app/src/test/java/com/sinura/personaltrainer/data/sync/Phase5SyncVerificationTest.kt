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
import com.sinura.personaltrainer.data.local.entity.SyncOutboxEntity
import com.sinura.personaltrainer.data.repository.Phase1Repository
import com.sinura.personaltrainer.data.repository.prefs.SettingsStore
import com.sinura.personaltrainer.domain.AccountSession
import com.sinura.personaltrainer.domain.AccountSyncGate
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.SyncEntityType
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

/**
 * Phase 5 evidence for ADR-031: transactional outbox, five-failure
 * quarantine, single-flight lock, enrolled user id, last-write-wins, and
 * the shipped sync gate after the 23 December 2026 resume.
 */
@RunWith(RobolectricTestRunner::class)
class Phase5SyncVerificationTest {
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
        val prefsFile = File(context.filesDir, "phase5-sync-${System.nanoTime()}.preferences_pb")
        settingsStore = SettingsStore(PreferenceDataStoreFactory.create { prefsFile })
        engine = engine()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun shippedGateIsUnpausedAndRunsNetworkSync() = runTest {
        assertFalse(AccountSyncGate.SYNC_PAUSED)
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
        val scheduler = RecordingScheduler()
        val shippedScheduler = PausableSyncScheduler(
            delegate = scheduler,
            paused = AccountSyncGate.SYNC_PAUSED,
        )
        shippedScheduler.enqueueOneShot()
        assertEquals(1, scheduler.enqueues)

        val coordinator = coordinator(
            paused = AccountSyncGate.SYNC_PAUSED,
            scheduler = shippedScheduler,
        )
        SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L })
            .enqueueScheduleRules(USER, listOf(rule("rule-resumed")))
        coordinator.requestSync()
        assertTrue(coordinator.runPass(USER).isSuccess)
        assertEquals(0, database.syncDao().pendingCount())
        assertEquals(1, remote.upserts.size)
        assertEquals(2, scheduler.enqueues)
    }

    @Test
    fun pauseFlagStillBlocksNetworkWhenHeld() = runTest {
        val scheduler = RecordingScheduler()
        val pausedScheduler = PausableSyncScheduler(
            delegate = scheduler,
            paused = true,
        )
        pausedScheduler.enqueueOneShot()
        assertEquals(0, scheduler.enqueues)

        val coordinator = coordinator(paused = true, scheduler = pausedScheduler)
        SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L })
            .enqueueScheduleRules(USER, listOf(rule("rule-paused")))
        coordinator.requestSync()
        assertTrue(coordinator.runPass(USER).isSuccess)
        assertEquals(1, database.syncDao().pendingCount())
        assertEquals(0, remote.upserts.size)
        assertEquals(0, scheduler.enqueues)
    }

    @Test
    fun outboxAndPhase1WriteCommitTogetherAndRollBackTogether() = runTest {
        val authoring = authoring(liveSession = true)
        val repo = Phase1Repository(
            database = database,
            syncAuthoring = authoring,
            nowMillis = { 10L },
        )
        repo.upsertCheckin(
            localEpochDay = 20_000L,
            slot = MicroRoutineSlot.MORNING,
            status = MicroRoutineStatus.COMPLETED,
            completedItemsJson = "[\"stretch\"]",
            zoneId = "UTC",
            offsetSeconds = 0,
            id = "mc-atomic",
        )
        assertNotNull(database.microRoutineCheckinDao().get("mc-atomic"))
        assertEquals(1, database.syncDao().pendingCount())

        val writer = SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 11L })
        try {
            database.withTransaction {
                database.plannerDao().upsertRule(rule("rule-rollback"))
                writer.enqueueScheduleRules(USER, listOf(rule("rule-rollback")))
                error("forced rollback")
            }
        } catch (expected: IllegalStateException) {
            assertEquals("forced rollback", expected.message)
        }
        assertNull(database.plannerDao().getRule("rule-rollback"))
        assertEquals(1, database.syncDao().pendingCount())
    }

    @Test
    fun poisonRowQuarantinesAfterFiveFailuresAndDoesNotStallTheNextRow() = runTest {
        val poison = rule("rule-poison")
        val ok = rule("rule-ok")
        database.syncDao().insertOutbox(
            outboxRow("ob-poison", poison, createdAtMs = 1L),
        )
        database.syncDao().insertOutbox(
            outboxRow("ob-ok", ok, createdAtMs = 2L),
        )
        remote.failUpsertIf = { _, json -> json.contains("rule-poison") }

        repeat(SyncEngine.MAX_OUTBOX_ATTEMPTS - 1) {
            val result = engine.run(USER)
            assertTrue(result.isFailure)
            assertEquals(0, database.syncDao().quarantinedCount())
        }
        val last = engine.run(USER)
        assertTrue(last.isSuccess)
        assertEquals(1, database.syncDao().quarantinedCount())
        assertEquals(0, database.syncDao().pendingCount())
        assertEquals(1, remote.upserts.size)
        assertTrue(remote.upserts.single().second.contains("rule-ok"))
        assertFalse(remote.upserts.single().second.contains("rule-poison"))
    }

    @Test
    fun concurrentPassesShareASingleFlightLock() = runTest {
        remote.remoteYields = 8
        val coordinator = coordinator(paused = false)
        SyncOutboxWriter(syncDao = database.syncDao(), nowMillis = { 1L })
            .enqueueScheduleRules(USER, listOf(rule("rule-lock")))
        val first = async { coordinator.runPass(USER) }
        val second = async { coordinator.runPass(USER) }
        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isSuccess)
        assertEquals(1, remote.maxConcurrentCalls)
        assertEquals(0, database.syncDao().pendingCount())
    }

    @Test
    fun enrolledUserIdBindsPhase1WritesWhenTheLiveSessionIsMissing() = runTest {
        val authoring = authoring(liveSession = false)
        authoring.persistEnrollment(USER)
        val repo = Phase1Repository(
            database = database,
            syncAuthoring = authoring,
            nowMillis = { 20L },
        )
        repo.upsertCheckin(
            localEpochDay = 20_001L,
            slot = MicroRoutineSlot.EVENING,
            status = MicroRoutineStatus.PENDING,
            completedItemsJson = "[]",
            zoneId = "UTC",
            offsetSeconds = 0,
            id = "mc-enrolled",
        )
        repo.upsertBenchmark(
            cycleId = seedCycle(),
            weekKind = CapabilityWeekKind.BASELINE,
            localEpochDay = 20_001L,
            squatDepthControl = 3,
            kneeComfortUnderLoad = 3,
            lowerBackHoldLoad = 3,
            singleLegRdlBalance = 3,
            deadHangSeconds = 20,
            coreHoldSeconds = 30,
            rptTopSetKg = 60.0,
            rptTopSetReps = 5,
            id = "cb-enrolled",
        )
        assertEquals(USER, database.syncDao().enrolledUserId())
        assertTrue(database.syncDao().pendingCount() >= 2)
        val pending = database.syncDao().pendingOfType(SyncEntityType.MICRO_ROUTINE_CHECKIN.name)
        assertTrue(pending.single().payloadJson!!.contains("\"user_id\":\"$USER\""))
    }

    @Test
    fun laterSaveWinsOnMicroRoutineCheckinsAndCapabilityBenchmarks() = runTest {
        seedCycle()
        database.microRoutineCheckinDao().upsert(checkin(updatedAtMs = 200L, status = "COMPLETED"))
        remote.seed(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            encodeSync(checkin(updatedAtMs = 150L, status = "PENDING").toRemote(USER)),
        )
        engine.run(USER)
        assertEquals("COMPLETED", database.microRoutineCheckinDao().get("mc1")!!.status)

        remote.seed(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            encodeSync(checkin(updatedAtMs = 300L, status = "SKIPPED").toRemote(USER)),
        )
        engine.run(USER)
        assertEquals("SKIPPED", database.microRoutineCheckinDao().get("mc1")!!.status)

        database.capabilityBenchmarkDao().upsert(benchmark(updatedAtMs = 200L, notes = "local"))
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
    fun pullIgnoresRowsForADifferentUserId() = runTest {
        remote.seed(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            encodeSync(checkin(updatedAtMs = 120L, status = "COMPLETED").toRemote("other-user")),
        )
        engine.run(USER)
        assertNull(database.microRoutineCheckinDao().get("mc1"))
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

    private fun coordinator(
        paused: Boolean,
        scheduler: SyncScheduler = NoOpSyncScheduler,
    ) = SyncCoordinator(
        auth = FakeAccountAuth(initialSession = AccountSession("owner@example.com", USER)),
        syncDao = database.syncDao(),
        engine = engine,
        scheduler = scheduler,
        paused = paused,
    )

    private fun authoring(liveSession: Boolean) = SyncAuthoring(
        auth = FakeAccountAuth(
            initialSession = if (liveSession) AccountSession("owner@example.com", USER) else null,
        ),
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
        microRoutineCheckinDao = database.microRoutineCheckinDao(),
        programCycleDao = database.programCycleDao(),
        capabilityBenchmarkDao = database.capabilityBenchmarkDao(),
    )

    private suspend fun seedCycle(): String {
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
        return "pc1"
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

    private fun outboxRow(id: String, rule: ScheduleRuleEntity, createdAtMs: Long) = SyncOutboxEntity(
        id = id,
        entityType = SyncEntityType.SCHEDULE_RULE.name,
        entityId = rule.id,
        operation = "UPSERT",
        payloadJson = encodeSync(rule.toRemote(USER)),
        createdAtMs = createdAtMs,
        attempts = 0,
        lastError = null,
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

    private class RecordingScheduler : SyncScheduler {
        var enqueues = 0
        override fun enqueueOneShot() {
            enqueues += 1
        }
    }

    private companion object {
        const val USER = "user-1"
    }
}

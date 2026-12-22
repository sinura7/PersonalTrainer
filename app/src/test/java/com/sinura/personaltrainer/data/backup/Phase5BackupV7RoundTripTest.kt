package com.sinura.personaltrainer.data.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.data.local.GymSeed
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.ExerciseEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.local.entity.WorkoutSessionEntity
import com.sinura.personaltrainer.data.repository.LocalBackupRepository
import com.sinura.personaltrainer.data.repository.PreferencesRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Phase 5 evidence: backup format 7 export and restore keep Phase 1 rows
 * and gym-scoped sessions. Older files still import.
 */
@RunWith(RobolectricTestRunner::class)
class Phase5BackupV7RoundTripTest {
    private lateinit var database: TemperDatabase
    private lateinit var local: LocalBackupRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = TemperDatabase.inMemoryBuilder(context)
            .allowMainThreadQueries()
            .build()
        local = LocalBackupRepository(
            database = database,
            preferencesRepository = PreferencesRepository(context),
            activityDao = database.activityDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun v7ExportRestoreKeepsPhase1RowsAndGymScopedSessions() = runBlocking {
        seedGymFloorAndPhase1()

        val snapshot = local.createSnapshot()
        assertEquals(7, snapshot.version)
        assertEquals(5, snapshot.gyms.size)
        assertEquals("gym-af-contrelle", snapshot.sessions.single { it.id == COTRELLE_SESSION }.gymId)
        assertNull(snapshot.sessions.single { it.id == UNASSIGNED_SESSION }.gymId)
        assertEquals("EVENING", snapshot.microRoutineCheckins.single().slot)
        assertEquals("gym-af-contrelle", snapshot.programCycles.single().gymId)
        assertEquals("WEEK_12", snapshot.capabilityBenchmarks.single().weekKind)

        val json = BackupJson.encode(snapshot)
        val decoded = BackupJson.decode(json)
        assertTrue(
            BackupValidator.validate(
                document = decoded,
                localHasData = true,
                allowEmptyDestructiveRestore = true,
            ) is BackupValidation.Valid,
        )

        database.microRoutineCheckinDao().upsert(
            decodedCheckin().copy(status = "SKIPPED", updatedAtMs = 99L),
        )
        database.programCycleDao().delete("pc1")
        database.capabilityBenchmarkDao().deleteAll()
        database.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = COTRELLE_SESSION,
                routineId = null,
                routineName = "Cable day",
                date = STAMP,
                notes = "mutated",
                durationMinutes = 35,
                startedAt = STAMP,
                finishedAt = STAMP + 700,
                gymId = "gym-af-weston",
            ),
        )

        local.replaceWith(decoded)

        assertEquals(5, database.gymDao().getAll().size)
        assertEquals(
            "Anytime Fitness Cotrelle",
            database.gymDao().get("gym-af-contrelle")!!.name,
        )
        assertEquals("gym-af-contrelle", database.workoutDao().getSessionRow(COTRELLE_SESSION)!!.gymId)
        assertEquals("cotrelle session", database.workoutDao().getSessionRow(COTRELLE_SESSION)!!.notes)
        assertNull(database.workoutDao().getSessionRow(UNASSIGNED_SESSION)!!.gymId)
        val checkin = database.microRoutineCheckinDao().get("mc1")!!
        assertEquals("COMPLETED", checkin.status)
        assertEquals("[\"stretch\"]", checkin.completedItemsJson)
        val cycle = database.programCycleDao().get("pc1")!!
        assertEquals("PER_GYM", cycle.historyScope)
        assertEquals("gym-af-contrelle", cycle.gymId)
        val benchmark = database.capabilityBenchmarkDao().get("cb1")!!
        assertEquals("WEEK_12", benchmark.weekKind)
        assertEquals(70.0, benchmark.rptTopSetKg, 0.0001)
    }

    @Test
    fun v7RestoreOntoAFreshPhoneKeepsTheSameRows() = runBlocking {
        seedGymFloorAndPhase1()
        val decoded = BackupJson.decode(BackupJson.encode(local.createSnapshot()))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val fresh = TemperDatabase.inMemoryBuilder(context)
            .allowMainThreadQueries()
            .build()
        try {
            val freshLocal = LocalBackupRepository(
                database = fresh,
                preferencesRepository = PreferencesRepository(context),
                activityDao = fresh.activityDao(),
            )
            freshLocal.replaceWith(decoded)
            assertEquals("COMPLETED", fresh.microRoutineCheckinDao().get("mc1")!!.status)
            assertEquals("gym-af-contrelle", fresh.programCycleDao().get("pc1")!!.gymId)
            assertEquals("WEEK_12", fresh.capabilityBenchmarkDao().get("cb1")!!.weekKind)
            assertEquals("gym-af-contrelle", fresh.workoutDao().getSessionRow(COTRELLE_SESSION)!!.gymId)
            assertNull(fresh.workoutDao().getSessionRow(UNASSIGNED_SESSION)!!.gymId)
            assertEquals(GymSeed.ROWS.map { it.id }.toSet(), fresh.gymDao().getAll().map { it.id }.toSet())
        } finally {
            fresh.close()
        }
    }

    @Test
    fun legacyV6BackupImportsGymScopedSessionsAndClearsPhase1Tables() = runBlocking {
        seedGymFloorAndPhase1()
        val v6 = BackupDocument(
            version = 6,
            exportedAt = "2026-11-09T12:00:00Z",
            preferences = BackupPreferences(weightUnit = "kg"),
            exercises = listOf(
                BackupExercise(
                    id = "ex-cable",
                    name = "Cable fly",
                    muscleGroup = "Chest",
                    notes = "",
                    isCustom = false,
                ),
            ),
            routines = emptyList(),
            routineExercises = emptyList(),
            sessions = listOf(
                BackupSession(
                    id = "s-v6",
                    routineId = null,
                    routineName = "Weston day",
                    date = STAMP,
                    notes = "from v6",
                    durationMinutes = 30,
                    startedAt = STAMP,
                    finishedAt = STAMP + 1_000,
                    gymId = "gym-af-weston",
                ),
            ),
            sessionExercises = emptyList(),
            setLogs = emptyList(),
            gyms = gymBackups(),
        )
        val decoded = BackupJson.decode(BackupJson.encode(v6))
        assertEquals(6, decoded.version)
        assertTrue(decoded.microRoutineCheckins.isEmpty())
        assertTrue(
            BackupValidator.validate(
                document = decoded,
                localHasData = true,
                allowEmptyDestructiveRestore = true,
            ) is BackupValidation.Valid,
        )

        local.replaceWith(decoded)

        assertEquals("from v6", database.workoutDao().getSessionRow("s-v6")!!.notes)
        assertEquals("gym-af-weston", database.workoutDao().getSessionRow("s-v6")!!.gymId)
        assertEquals(5, database.gymDao().getAll().size)
        assertEquals(0, database.microRoutineCheckinDao().count())
        assertEquals(0, database.programCycleDao().count())
        assertEquals(0, database.capabilityBenchmarkDao().count())
        assertNull(database.workoutDao().getSessionRow(COTRELLE_SESSION))
    }

    @Test
    fun legacyV5BackupImportsCleanlyAndLeavesSessionsUnassigned() = runBlocking {
        seedGymFloorAndPhase1()
        val v5Json =
            """
            {"version": 5, "app": "personal-trainer", "exportedAt": "2026-08-24T12:00:00Z",
             "preferences": {"weightUnit": "kg"},
             "exercises": [{"id": "ex-old", "name": "Squat", "muscleGroup": "Quads", "notes": "", "isCustom": false}],
             "routines": [], "routineExercises": [],
             "sessions": [{"id": "s-v5", "routineId": null, "routineName": "Old", "date": $STAMP,
               "notes": "from v5", "durationMinutes": 20, "startedAt": $STAMP, "finishedAt": ${STAMP + 500}}],
             "sessionExercises": [], "setLogs": []}
            """.trimIndent()
        val decoded = BackupJson.decode(v5Json)
        assertEquals(5, decoded.version)
        assertTrue(decoded.gyms.isEmpty())
        assertTrue(decoded.microRoutineCheckins.isEmpty())
        assertTrue(
            BackupValidator.validate(
                document = decoded,
                localHasData = true,
                allowEmptyDestructiveRestore = true,
            ) is BackupValidation.Valid,
        )

        local.replaceWith(decoded)

        assertEquals("from v5", database.workoutDao().getSessionRow("s-v5")!!.notes)
        assertNull(database.workoutDao().getSessionRow("s-v5")!!.gymId)
        assertEquals(5, database.gymDao().getAll().size)
        assertEquals(0, database.microRoutineCheckinDao().count())
        assertEquals(0, database.programCycleDao().count())
        assertEquals(0, database.capabilityBenchmarkDao().count())
    }

    private suspend fun seedGymFloorAndPhase1() {
        database.exerciseDao().insert(
            ExerciseEntity(
                id = "ex-cable",
                name = "Cable fly",
                muscleGroup = "Chest",
                notes = "",
                isCustom = false,
                nameKey = "cable fly",
            ),
        )
        database.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = COTRELLE_SESSION,
                routineId = null,
                routineName = "Cable day",
                date = STAMP,
                notes = "cotrelle session",
                durationMinutes = 35,
                startedAt = STAMP,
                finishedAt = STAMP + 700,
                gymId = "gym-af-contrelle",
            ),
        )
        database.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = UNASSIGNED_SESSION,
                routineId = null,
                routineName = "Old log",
                date = STAMP,
                notes = "unassigned session",
                durationMinutes = 20,
                startedAt = STAMP,
                finishedAt = STAMP + 400,
                gymId = null,
            ),
        )
        database.microRoutineCheckinDao().upsert(decodedCheckin())
        database.programCycleDao().upsert(
            ProgramCycleEntity(
                id = "pc1",
                name = "Kinobody A/B",
                splitKind = "KINOBODY_AB",
                startEpochDay = 20_000L,
                weeks = 12,
                currentWeek = 12,
                blockIndex = 3,
                isDeload = true,
                historyScope = "PER_GYM",
                gymId = "gym-af-contrelle",
                status = "ACTIVE",
                createdAtMs = 1L,
                updatedAtMs = 2L,
            ),
        )
        database.capabilityBenchmarkDao().upsert(
            CapabilityBenchmarkEntity(
                id = "cb1",
                cycleId = "pc1",
                weekKind = "WEEK_12",
                localEpochDay = 20_084L,
                squatDepthControl = 4,
                kneeComfortUnderLoad = 4,
                lowerBackHoldLoad = 4,
                singleLegRdlBalance = 4,
                deadHangSeconds = 40,
                coreHoldSeconds = 45,
                rptTopSetKg = 70.0,
                rptTopSetReps = 5,
                notes = "",
                createdAtMs = 1L,
                updatedAtMs = 2L,
            ),
        )
    }

    private fun decodedCheckin() = MicroRoutineCheckinEntity(
        id = "mc1",
        localEpochDay = 20_000L,
        slot = "EVENING",
        status = "COMPLETED",
        completedItemsJson = "[\"stretch\"]",
        zoneId = "UTC",
        offsetSeconds = 0,
        createdAtMs = 1L,
        updatedAtMs = 2L,
    )

    private fun gymBackups(): List<BackupGym> = GymSeed.ROWS.map { row ->
        BackupGym(
            id = row.id,
            name = row.name,
            shortName = row.shortName,
            badge = row.badge,
            sortOrder = row.sortOrder,
            archivedAtMs = null,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
    }

    private companion object {
        const val COTRELLE_SESSION = "s-cotrelle"
        const val UNASSIGNED_SESSION = "s-unassigned"
        const val STAMP = 1_700_000_000_000L
    }
}

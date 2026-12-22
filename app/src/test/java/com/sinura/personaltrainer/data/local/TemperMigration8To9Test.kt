package com.sinura.personaltrainer.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** v8 → v9 adds Phase 1 tables and ADR-031 sync columns. */
@RunWith(RobolectricTestRunner::class)
class TemperMigration8To9Test {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TemperDatabase::class.java,
    )

    @Test
    fun migratesEmptyV8() {
        helper.createDatabase(DB, 8).close()
        helper.runMigrationsAndValidate(DB, 9, true, MIGRATION_TEMPER_8_9).close()
    }

    @Test
    fun seededHistoryStaysIntactAndNewTablesAreEmpty() {
        helper.createDatabase(DB_POPULATED, 8).use { db ->
            seedFinishedWorkout(db)
            db.execSQL(
                "INSERT INTO gyms (id, name, shortName, badge, sortOrder, archivedAtMs, createdAtMs, updatedAtMs) " +
                    "VALUES ('gym-af-contrelle', 'Anytime Fitness Cotrelle', 'Cotrelle', 'CT', 1, NULL, " +
                    "$SEED_STAMP_MS, $SEED_STAMP_MS)",
            )
            db.execSQL(
                "INSERT INTO workout_sessions " +
                    "(id, routineId, routineName, date, notes, durationMinutes, startedAt, finishedAt, gymId) VALUES " +
                    "('s2', NULL, 'Gym day', $SEED_STAMP_MS, '', 30, $SEED_STAMP_MS, ${SEED_STAMP_MS + 500}, " +
                    "'gym-af-contrelle')",
            )
            db.execSQL(
                "INSERT INTO session_exercises " +
                    "(id, sessionId, exerciseId, sort_order, targetSets, targetReps, targetWeightKg, restSeconds) VALUES " +
                    "('se2', 's2', 'ex1', 0, 3, 10, 45.0, 90)",
            )
            db.execSQL(
                "INSERT INTO set_logs " +
                    "(id, sessionId, exerciseId, setNumber, weightKg, reps, isWarmup, completedAt) VALUES " +
                    "('sl2', 's2', 'ex1', 1, 45.0, 10, 0, $SEED_STAMP_MS)",
            )
            db.execSQL(
                "INSERT INTO sync_outbox (id, entityType, entityId, operation, payloadJson, createdAtMs, attempts, lastError) " +
                    "VALUES ('ob1', 'ROUTINE', 'r1', 'UPSERT', '{}', $SEED_STAMP_MS, 1, NULL)",
            )
            db.execSQL(
                "INSERT OR IGNORE INTO sync_metadata (id, lastSuccessAtMs, lastError) VALUES (0, $SEED_STAMP_MS, NULL)",
            )
        }
        val db = helper.runMigrationsAndValidate(DB_POPULATED, 9, true, MIGRATION_TEMPER_8_9)
        db.query("SELECT routineId, routineName, finishedAt FROM workout_sessions WHERE id = 's1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("r1", cursor.getString(0))
            assertEquals("Lower", cursor.getString(1))
            assertEquals(SEED_STAMP_MS + 1_000, cursor.getLong(2))
        }
        db.query("SELECT weightKg, reps FROM set_logs WHERE id = 'sl1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(100.0, cursor.getDouble(0), 0.0001)
            assertEquals(5, cursor.getInt(1))
        }
        db.query("SELECT gymId FROM workout_sessions WHERE id = 's2'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("gym-af-contrelle", cursor.getString(0))
        }
        db.query("SELECT name FROM gyms WHERE id = 'gym-af-contrelle'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Anytime Fitness Cotrelle", cursor.getString(0))
        }
        assertEquals(0, countOf(db, "micro_routine_checkins"))
        assertEquals(0, countOf(db, "program_cycles"))
        assertEquals(0, countOf(db, "capability_benchmarks"))
        db.query("SELECT quarantinedAtMs FROM sync_outbox WHERE id = 'ob1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        db.query("SELECT enrolledUserId FROM sync_metadata WHERE id = 0").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        db.close()
    }

    @Test
    fun migratedDatabaseAcceptsPhase1Rows() {
        helper.createDatabase(DB_WRITE, 8).close()
        val db = helper.runMigrationsAndValidate(DB_WRITE, 9, true, MIGRATION_TEMPER_8_9)
        db.execSQL(
            "INSERT INTO micro_routine_checkins " +
                "(id, localEpochDay, slot, status, completedItemsJson, zoneId, offsetSeconds, createdAtMs, updatedAtMs) " +
                "VALUES ('mc1', 20000, 'MORNING', 'COMPLETED', '[\"stretch\"]', 'UTC', 0, $SEED_STAMP_MS, $SEED_STAMP_MS)",
        )
        db.execSQL(
            "INSERT INTO program_cycles " +
                "(id, name, splitKind, startEpochDay, weeks, currentWeek, blockIndex, isDeload, historyScope, gymId, status, createdAtMs, updatedAtMs) " +
                "VALUES ('pc1', 'Kinobody A/B', 'KINOBODY_AB', 20000, 12, 1, 1, 0, 'PER_GYM', 'gym-af-contrelle', 'ACTIVE', " +
                "$SEED_STAMP_MS, $SEED_STAMP_MS)",
        )
        db.execSQL(
            "INSERT INTO capability_benchmarks " +
                "(id, cycleId, weekKind, localEpochDay, squatDepthControl, kneeComfortUnderLoad, lowerBackHoldLoad, " +
                "singleLegRdlBalance, deadHangSeconds, coreHoldSeconds, rptTopSetKg, rptTopSetReps, notes, createdAtMs, updatedAtMs) " +
                "VALUES ('cb1', 'pc1', 'BASELINE', 20000, 3, 3, 3, 3, 20, 30, 60.0, 5, '', $SEED_STAMP_MS, $SEED_STAMP_MS)",
        )
        assertEquals(1, countOf(db, "micro_routine_checkins"))
        assertEquals(1, countOf(db, "program_cycles"))
        assertEquals(1, countOf(db, "capability_benchmarks"))
        db.close()
    }

    private companion object {
        const val DB = "temper-empty-v8"
        const val DB_POPULATED = "temper-populated-v8"
        const val DB_WRITE = "temper-write-v8"
    }
}

package com.sinura.personaltrainer.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Phase 5 evidence: Room v8 to v9 keeps every seeded gym and every
 * Unassigned session. Zero data loss on the gym-floor history.
 */
@RunWith(RobolectricTestRunner::class)
class Phase5MigrationE2ETest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TemperDatabase::class.java,
    )

    @Test
    fun v8ToV9KeepsAllFiveGymsAndUnassignedSessions() {
        helper.createDatabase(DB, 8).use { db ->
            seedFinishedWorkout(db)
            GymSeed.ROWS.forEach { row ->
                db.execSQL(
                    "INSERT INTO gyms (id, name, shortName, badge, sortOrder, archivedAtMs, createdAtMs, updatedAtMs) " +
                        "VALUES ('${row.id}', '${row.name}', '${row.shortName}', '${row.badge}', ${row.sortOrder}, " +
                        "NULL, $SEED_STAMP_MS, $SEED_STAMP_MS)",
                )
            }
            db.execSQL(
                "INSERT INTO workout_sessions " +
                    "(id, routineId, routineName, date, notes, durationMinutes, startedAt, finishedAt, gymId) VALUES " +
                    "('s-cotrelle', NULL, 'Cable day', $SEED_STAMP_MS, 'cotrelle session', 35, $SEED_STAMP_MS, " +
                    "${SEED_STAMP_MS + 700}, 'gym-af-contrelle')",
            )
            db.execSQL(
                "INSERT INTO workout_sessions " +
                    "(id, routineId, routineName, date, notes, durationMinutes, startedAt, finishedAt, gymId) VALUES " +
                    "('s-unassigned', NULL, 'Old log', $SEED_STAMP_MS, 'unassigned session', 20, $SEED_STAMP_MS, " +
                    "${SEED_STAMP_MS + 400}, NULL)",
            )
            db.execSQL(
                "INSERT INTO session_exercises " +
                    "(id, sessionId, exerciseId, sort_order, targetSets, targetReps, targetWeightKg, restSeconds) VALUES " +
                    "('se-cotrelle', 's-cotrelle', 'ex1', 0, 3, 10, 25.0, 90)",
            )
            db.execSQL(
                "INSERT INTO set_logs " +
                    "(id, sessionId, exerciseId, setNumber, weightKg, reps, isWarmup, completedAt) VALUES " +
                    "('sl-cotrelle', 's-cotrelle', 'ex1', 1, 25.0, 10, 0, $SEED_STAMP_MS)",
            )
            db.execSQL(
                "INSERT INTO activity_sessions " +
                    "(id, status, origin, source, title, notes, performedStartInstantMs, " +
                    "performedStartZoneId, performedStartOffsetSeconds, performedStartLocalEpochDay, " +
                    "createdAtMs, updatedAtMs, revision, liveToken, gymId) VALUES " +
                    "('a-weston', 'COMPLETED', 'BACKDATED', 'TEMPER', 'Weston run', '', $SEED_STAMP_MS, " +
                    "'UTC', 0, 20000, $SEED_STAMP_MS, $SEED_STAMP_MS, 1, NULL, 'gym-af-weston')",
            )
            db.execSQL(
                "INSERT INTO activity_sessions " +
                    "(id, status, origin, source, title, notes, performedStartInstantMs, " +
                    "performedStartZoneId, performedStartOffsetSeconds, performedStartLocalEpochDay, " +
                    "createdAtMs, updatedAtMs, revision, liveToken, gymId) VALUES " +
                    "('a-unassigned', 'COMPLETED', 'BACKDATED', 'TEMPER', 'Old run', '', $SEED_STAMP_MS, " +
                    "'UTC', 0, 20000, $SEED_STAMP_MS, $SEED_STAMP_MS, 1, NULL, NULL)",
            )
        }

        val db = helper.runMigrationsAndValidate(DB, 9, true, MIGRATION_TEMPER_8_9)

        assertEquals(5, countOf(db, "gyms"))
        GymSeed.ROWS.forEach { row ->
            db.query("SELECT name, shortName, badge FROM gyms WHERE id = '${row.id}'").use { cursor ->
                assertTrue("missing gym ${row.id}", cursor.moveToFirst())
                assertEquals(row.name, cursor.getString(0))
                assertEquals(row.shortName, cursor.getString(1))
                assertEquals(row.badge, cursor.getString(2))
            }
        }
        db.query("SELECT name FROM gyms WHERE id = 'gym-af-contrelle'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Anytime Fitness Cotrelle", cursor.getString(0))
        }

        db.query("SELECT gymId, notes FROM workout_sessions WHERE id = 's1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertEquals("", cursor.getString(1))
        }
        db.query("SELECT gymId, notes FROM workout_sessions WHERE id = 's-unassigned'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertEquals("unassigned session", cursor.getString(1))
        }
        db.query("SELECT gymId, notes FROM workout_sessions WHERE id = 's-cotrelle'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("gym-af-contrelle", cursor.getString(0))
            assertEquals("cotrelle session", cursor.getString(1))
        }
        db.query("SELECT weightKg, reps FROM set_logs WHERE id = 'sl-cotrelle'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(25.0, cursor.getDouble(0), 0.0001)
            assertEquals(10, cursor.getInt(1))
        }
        db.query("SELECT gymId FROM activity_sessions WHERE id = 'a-weston'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("gym-af-weston", cursor.getString(0))
        }
        db.query("SELECT gymId FROM activity_sessions WHERE id = 'a-unassigned'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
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
        assertEquals(2, countOf(db, "session_exercises"))
        assertEquals(2, countOf(db, "set_logs"))
        assertEquals(0, countOf(db, "micro_routine_checkins"))
        assertEquals(0, countOf(db, "program_cycles"))
        assertEquals(0, countOf(db, "capability_benchmarks"))
        db.close()
    }

    private companion object {
        const val DB = "temper-phase5-gyms-v8"
    }
}

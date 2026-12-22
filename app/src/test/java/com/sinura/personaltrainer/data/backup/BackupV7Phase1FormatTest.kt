package com.sinura.personaltrainer.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupV7Phase1FormatTest {
    @Test
    fun decodesV6DocumentWithEmptyPhase1Tables() {
        val parsed = BackupJson.decode(
            """{"version": 6, "app": "personal-trainer", "preferences": {"weightUnit": "kg"}, "gyms": []}""",
        )
        assertEquals(6, parsed.version)
        assertTrue(parsed.microRoutineCheckins.isEmpty())
        assertTrue(parsed.programCycles.isEmpty())
        assertTrue(parsed.capabilityBenchmarks.isEmpty())
    }

    @Test
    fun encodeDecodeRoundTripsPhase1Rows() {
        val original = BackupDocument(
            version = 7,
            exportedAt = "2026-12-22T12:00:00Z",
            preferences = BackupPreferences(weightUnit = "kg"),
            exercises = emptyList(),
            routines = emptyList(),
            routineExercises = emptyList(),
            sessions = emptyList(),
            sessionExercises = emptyList(),
            setLogs = emptyList(),
            gyms = BackupTestFixtures.v6Gyms(),
            microRoutineCheckins = listOf(
                BackupMicroRoutineCheckin(
                    id = "mc1",
                    localEpochDay = 20_000L,
                    slot = "EVENING",
                    status = "COMPLETED",
                    completedItemsJson = "[\"stretch\"]",
                    zoneId = "UTC",
                    offsetSeconds = 0,
                    createdAtMs = 1L,
                    updatedAtMs = 2L,
                ),
            ),
            programCycles = listOf(
                BackupProgramCycle(
                    id = "pc1",
                    name = "Kinobody A/B",
                    splitKind = "KINOBODY_AB",
                    startEpochDay = 20_000L,
                    weeks = 12,
                    currentWeek = 4,
                    blockIndex = 1,
                    isDeload = true,
                    historyScope = "PER_GYM",
                    gymId = "gym-af-contrelle",
                    status = "ACTIVE",
                    createdAtMs = 1L,
                    updatedAtMs = 2L,
                ),
            ),
            capabilityBenchmarks = listOf(
                BackupCapabilityBenchmark(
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
            ),
        )
        val parsed = BackupJson.decode(BackupJson.encode(original))
        assertEquals(7, parsed.version)
        assertEquals("EVENING", parsed.microRoutineCheckins.single().slot)
        assertEquals("gym-af-contrelle", parsed.programCycles.single().gymId)
        assertEquals("WEEK_12", parsed.capabilityBenchmarks.single().weekKind)
        assertTrue(BackupValidator.validate(parsed, localHasData = false) is BackupValidation.Valid)
    }
}

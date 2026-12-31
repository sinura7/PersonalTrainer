package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkInLineupTest {
    private val catalog = DefaultExercises.catalog().associate { seed ->
        seed.id to Exercise(
            id = seed.id,
            name = seed.name,
            muscleGroup = seed.muscleGroup,
            notes = "",
            isCustom = false,
            equipment = seed.equipment,
            loadType = seed.loadType,
            movementKey = seed.movementKey,
            imageKey = seed.imageKey,
            muscles = seed.credits,
        )
    }

    @Test
    fun microRoutineShortNamesDoNotBreakMidWord() {
        assertEquals("Hamstring", WalkInLineup.shortName("Hamstring stretch"))
        assertEquals("Tibialis", WalkInLineup.shortName("Slant-board tibialis raise"))
        assertEquals("Copenhagen", WalkInLineup.shortName("Copenhagen plank short-lever"))
        assertEquals("Calf", WalkInLineup.shortName("Calf stretch"))
        assertEquals("Dead hang", WalkInLineup.shortName("Dead hang"))
        assertEquals("Joint circles", WalkInLineup.shortName("Joint circles"))
    }

    @Test
    fun homeGymRewritesBackExtensionToHyperPro() {
        val routine = routineOf("ex-back-extension")
        val lineup = WalkInLineup.fromRoutine(routine, GymDisplay.HOME_ID, catalog, 40)
        assertEquals("ex-hyper-pro-45-degree-back-extension", lineup.lifts.single().exerciseId)
    }

    @Test
    fun anytimeGymKeepsTheGymLift() {
        val routine = routineOf("ex-back-extension")
        val lineup = WalkInLineup.fromRoutine(routine, GymDisplay.COTRELLE_ID, catalog, 40)
        assertEquals("ex-back-extension", lineup.lifts.single().exerciseId)
        assertEquals("gym-af-contrelle", lineup.gymId)
    }

    @Test
    fun swapThenUndoRestoresTheOriginalLift() {
        val routine = routineOf("ex-suitcase-carry")
        val start = WalkInLineup.fromRoutine(routine, GymDisplay.COTRELLE_ID, catalog, 30)
        val swapTo = start.lifts.single().swapToId
        assertTrue(swapTo != null)
        val swapped = start.swap("ex-suitcase-carry", catalog)
        assertEquals(swapTo, swapped.lifts.single().exerciseId)
        assertEquals(mapOf("ex-suitcase-carry" to swapTo), swapped.sessionSwaps())
        val undone = swapped.undo("ex-suitcase-carry", catalog)
        assertEquals("ex-suitcase-carry", undone.lifts.single().exerciseId)
        assertTrue(undone.sessionSwaps().isEmpty())
    }

    @Test
    fun everyCatalogV11LiftHasItsOwnImageKey() {
        val v11 = listOf(
            "ex-hyper-pro-45-degree-back-extension-hold",
            "ex-hyper-pro-ql-side-bend",
            "ex-slant-board-patrick-step-up",
            "ex-slant-board-atg-split-squat",
            "ex-heel-elevated-atg-split-squat",
            "ex-slant-board-soleus-raise",
            "ex-slant-board-tibialis-raise",
            "ex-heel-elevated-soleus-raise",
            "ex-heel-elevated-tibialis-raise",
            "ex-copenhagen-plank-short-lever",
            "ex-copenhagen-plank-full-lever",
            "ex-suitcase-carry",
            "ex-banded-pallof-press",
            "ex-cable-pallof-press",
        )
        val keys = DefaultExercises.catalog().associate { it.id to it.imageKey }
        v11.forEach { id ->
            assertEquals(id.replace('-', '_'), keys[id])
        }
        assertEquals(v11.size, v11.map { keys[it] }.toSet().size)
        assertNotEquals(keys["ex-suitcase-carry"], keys["ex-farmer-s-carry"])
        assertNotEquals(keys["ex-copenhagen-plank-full-lever"], keys["ex-plank"])
    }

    @Test
    fun kinobodyInclineUsesTenPercentRptDrops() {
        assertEquals(listOf(0, 10, 20), WalkInLineup.rptDropPercents("ex-incline-bench-press", 3))
        assertEquals(emptyList<Int>(), WalkInLineup.rptDropPercents("ex-suitcase-carry", 3))
    }

    private fun routineOf(exerciseId: String): Routine {
        val exercise = catalog.getValue(exerciseId)
        return Routine(
            id = "routine-test",
            name = "Kinobody A",
            notes = "",
            createdAt = 0L,
            updatedAt = 0L,
            exercises = listOf(
                RoutineExercise(
                    id = "item-1",
                    routineId = "routine-test",
                    exercise = exercise,
                    sortOrder = 0,
                    targetSets = 3,
                    targetReps = 8,
                    targetWeightKg = null,
                    restSeconds = 60,
                ),
            ),
        )
    }
}

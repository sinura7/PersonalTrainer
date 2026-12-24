package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutGuideCatalogTest {
    @Test
    fun everyBuiltInLiftHasSetupCuesAndTempo() {
        DefaultExercises.catalog().forEach { seed ->
            val exercise = Exercise(
                id = seed.id,
                name = seed.name,
                muscleGroup = seed.muscleGroup,
                notes = "",
                isCustom = false,
                equipment = seed.equipment,
                loadType = seed.loadType,
                movementKey = seed.movementKey,
                imageKey = seed.imageKey,
            )
            val guide = WorkoutGuideCatalog.guideFor(exercise)
            assertTrue(seed.id, guide.setup.isNotBlank())
            assertTrue(seed.id, guide.cues.size in 2..4)
            assertTrue(seed.id, guide.tempo.isNotBlank())
        }
    }

    @Test
    fun suitcaseCarryGuideNamesOneBell() {
        val seed = DefaultExercises.catalog().first { it.id == "ex-suitcase-carry" }
        val guide = WorkoutGuideCatalog.guideFor(
            Exercise(
                id = seed.id,
                name = seed.name,
                muscleGroup = seed.muscleGroup,
                notes = "",
                isCustom = false,
                equipment = seed.equipment,
                loadType = seed.loadType,
            ),
        )
        assertTrue(guide.setup.contains("one dumbbell"))
        assertEquals(3, guide.cues.size)
    }

    @Test
    fun everyLockedInPlanAndMicroLiftHasADedicatedGuide() {
        val ids = buildSet {
            addAll(KinobodyLongTermPlanSeed.referencedExerciseIds())
            KinobodyLongTermPlanSeed.WORKOUT_A.forEach { add(it.exerciseId) }
            KinobodyLongTermPlanSeed.WORKOUT_B.forEach { add(it.exerciseId) }
            MicroRoutineCatalog.MORNING.forEach { add(it.id) }
            MicroRoutineCatalog.EVENING.forEach { add(it.id) }
        }
        val missing = ids.filterNot { WorkoutGuideCatalog.hasDedicatedGuide(it) }
        assertTrue("plan lifts still on generic guide text: $missing", missing.isEmpty())
        ids.forEach { id ->
            val seed = DefaultExercises.catalog().first { it.id == id }
            val guide = WorkoutGuideCatalog.guideFor(
                Exercise(
                    id = seed.id,
                    name = seed.name,
                    muscleGroup = seed.muscleGroup,
                    notes = "",
                    isCustom = false,
                    equipment = seed.equipment,
                    loadType = seed.loadType,
                ),
            )
            assertTrue(id, guide.setup.isNotBlank())
            assertTrue(id, guide.cues.size in 2..4)
            assertTrue(id, guide.tempo.isNotBlank())
        }
    }
}

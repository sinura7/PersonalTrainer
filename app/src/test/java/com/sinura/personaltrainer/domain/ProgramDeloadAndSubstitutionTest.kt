package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramDeloadAndSubstitutionTest {
    @Test
    fun deloadWeeksAreFourEightTwelveAndHoldLoad() {
        assertTrue(ProgramDeload.isDeloadWeek(4))
        assertTrue(ProgramDeload.isDeloadWeek(8))
        assertTrue(ProgramDeload.isDeloadWeek(12))
        assertFalse(ProgramDeload.isDeloadWeek(3))
        assertTrue(ProgramDeload.holdLoad(4, lighterWeekMarked = false))
        assertEquals(ProgramCopy.DELOAD_WEEK, ProgramDeload.caption(8))
        assertNull(ProgramDeload.caption(2))
        val hint = ProgressionHint(
            exerciseId = "ex-barbell-back-squat",
            exerciseName = "Barbell Back Squat",
            lastWeightKg = 100.0,
            lastReps = 5,
            targetReps = 5,
            suggestedWeightKg = 102.5,
            action = ProgressionAction.INCREASE,
        )
        val held = ProgramDeload.apply(hint, week = 4, lighterWeekMarked = false)
        assertEquals(ProgressionAction.HOLD, held.action)
        assertEquals(100.0, held.suggestedWeightKg, 0.001)
        assertTrue(held.lighterHold)
    }

    @Test
    fun cotrelleDisplayKeepsStableIdAndCorrectSpelling() {
        assertEquals("gym-af-contrelle", GymDisplay.COTRELLE_ID)
        assertEquals("Anytime Fitness Cotrelle", GymDisplay.name(GymDisplay.COTRELLE_ID))
        assertEquals(
            "Anytime Fitness Cotrelle",
            GymDisplay.name(GymDisplay.COTRELLE_ID, storedName = "Anytime Fitness Contrelle"),
        )
    }

    @Test
    fun homeSwapsAnytimeMachinesForHyperPro() {
        val back = GymSubstitution.suggest(GymDisplay.HOME_ID, "ex-back-extension")
        assertNotNull(back)
        assertEquals("ex-hyper-pro-45-degree-back-extension", back!!.toExerciseId)
        val curl = GymSubstitution.suggest(GymDisplay.HOME_ID, "ex-leg-curl")
        assertEquals("ex-hyper-pro-hamstring-curl", curl!!.toExerciseId)
        val extension = GymSubstitution.suggest(GymDisplay.HOME_ID, "ex-leg-extension")
        assertEquals("ex-hyper-pro-leg-extension", extension!!.toExerciseId)
        val split = GymSubstitution.suggest(GymDisplay.HOME_ID, "ex-bulgarian-split-squat")
        assertEquals("ex-hyper-pro-kot-squat", split!!.toExerciseId)
        assertEquals("Home workout", back.gymName)
    }

    @Test
    fun cotrelleSwapsHyperProMovesBackToGymMachines() {
        val back = GymSubstitution.suggest(
            GymDisplay.COTRELLE_ID,
            "ex-hyper-pro-45-degree-back-extension",
        )
        assertEquals("ex-back-extension", back!!.toExerciseId)
        assertEquals("Anytime Fitness Cotrelle", back.gymName)
        assertNull(GymSubstitution.suggest(GymDisplay.COTRELLE_ID, "ex-back-extension"))
    }
}

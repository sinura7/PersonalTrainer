package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KinobodyRptTest {
    @Test
    fun machineHistoryNeverCrossesGyms() {
        val cotrelle = row("s1", GymDisplay.COTRELLE_ID, 40.0, 8, 10)
        val weston = row("s2", GymDisplay.WESTON_ID, 70.0, 8, 20)
        val scoped = KinobodyRpt.scopedHistory(
            listOf(cotrelle, weston),
            EquipmentType.MACHINE,
            GymDisplay.COTRELLE_ID,
        )
        assertEquals(listOf(cotrelle), scoped)
        val suggestion = KinobodyRpt.suggest(
            exerciseId = "ex-leg-curl",
            exerciseName = "Leg Curl",
            equipment = EquipmentType.MACHINE,
            loadType = LoadType.STACK,
            gymId = GymDisplay.COTRELLE_ID,
            history = listOf(cotrelle, weston),
            targetReps = 10,
            unit = WeightUnit.KG,
            deload = false,
            lighterWeek = false,
        )
        assertNotNull(suggestion)
        assertEquals(40.0, suggestion!!.hint.lastWeightKg, 0.001)
        assertEquals(GymDisplay.COTRELLE_ID, suggestion.gymId)
    }

    @Test
    fun missingGymHistoryYieldsNoSuggestion() {
        val weston = row("s2", GymDisplay.WESTON_ID, 70.0, 8, 20)
        val suggestion = KinobodyRpt.suggest(
            exerciseId = "ex-leg-curl",
            exerciseName = "Leg Curl",
            equipment = EquipmentType.MACHINE,
            loadType = LoadType.STACK,
            gymId = GymDisplay.COTRELLE_ID,
            history = listOf(weston),
            targetReps = 10,
            unit = WeightUnit.KG,
            deload = false,
            lighterWeek = false,
        )
        assertNull(suggestion)
    }

    @Test
    fun freeWeightHistoryIsSharedAcrossGyms() {
        val home = row("s1", GymDisplay.HOME_ID, 100.0, 5, 10, EquipmentType.BARBELL)
        val scoped = KinobodyRpt.scopedHistory(
            listOf(home),
            EquipmentType.BARBELL,
            GymDisplay.COTRELLE_ID,
        )
        assertEquals(1, scoped.size)
    }

    @Test
    fun rptUsesTenPercentBackOffAndTwoExtraReps() {
        val last = row("s1", GymDisplay.COTRELLE_ID, 100.0, 5, 10, EquipmentType.BARBELL)
        val suggestion = KinobodyRpt.suggest(
            exerciseId = "ex-barbell-back-squat",
            exerciseName = "Barbell Back Squat",
            equipment = EquipmentType.BARBELL,
            loadType = LoadType.EXTERNAL,
            gymId = GymDisplay.COTRELLE_ID,
            history = listOf(last),
            targetReps = 5,
            unit = WeightUnit.KG,
            deload = false,
            lighterWeek = false,
        )!!
        assertEquals(ProgressionAction.INCREASE, suggestion.hint.action)
        assertTrue(suggestion.topSetKg > 100.0)
        assertEquals(suggestion.topSetReps + 2, suggestion.backOffReps)
        assertEquals(suggestion.topSetReps + 4, suggestion.lastBackOffReps)
        assertTrue(suggestion.backOffKg < suggestion.topSetKg)
        assertTrue(suggestion.lastBackOffKg < suggestion.backOffKg)
    }

    @Test
    fun deloadHoldsLastLoad() {
        val last = row("s1", GymDisplay.COTRELLE_ID, 100.0, 5, 10, EquipmentType.BARBELL)
        val suggestion = KinobodyRpt.suggest(
            exerciseId = "ex-barbell-back-squat",
            exerciseName = "Barbell Back Squat",
            equipment = EquipmentType.BARBELL,
            loadType = LoadType.EXTERNAL,
            gymId = GymDisplay.COTRELLE_ID,
            history = listOf(last),
            targetReps = 5,
            unit = WeightUnit.KG,
            deload = true,
            lighterWeek = false,
        )!!
        assertTrue(suggestion.deloadHold)
        assertEquals(100.0, suggestion.topSetKg, 0.001)
        assertEquals(100.0, suggestion.backOffKg, 0.001)
        assertEquals(ProgressionAction.HOLD, suggestion.hint.action)
    }

    private fun row(
        sessionId: String,
        gymId: String,
        kg: Double,
        reps: Int,
        finishedAt: Long,
        equipment: EquipmentType = EquipmentType.MACHINE,
    ) = KinobodyRpt.HistoryRow(
        sessionId = sessionId,
        sessionGymId = gymId,
        equipment = equipment,
        weightKg = kg,
        reps = reps,
        completedAt = finishedAt,
        finishedAt = finishedAt,
        rpe = 7,
        isWarmup = false,
    )
}

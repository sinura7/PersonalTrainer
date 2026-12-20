package com.sinura.personaltrainer.ui.workout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A machine that is new at this gym stays blank, and Log stays off, until a weight is typed.
 * A warm-up does not ask (the same blank must not block it).
 */
class MachineWeightCommitTest {
    @Test
    fun blankMachineWeightDisablesLog() {
        val blocked = state(weightKg = 0.0, warmup = false, unset = true)
        assertTrue(blocked.machineWeightBlocksCommit)
        assertFalse(blocked.logCommitReady)
    }

    @Test
    fun typedWeightOrWarmupReleasesLog() {
        assertFalse(state(weightKg = 40.0, warmup = false, unset = true).machineWeightBlocksCommit)
        assertFalse(state(weightKg = 0.0, warmup = true, unset = true).machineWeightBlocksCommit)
        assertFalse(state(weightKg = 0.0, warmup = false, unset = false).machineWeightBlocksCommit)
    }

    private fun state(weightKg: Double, warmup: Boolean, unset: Boolean) = ActiveWorkoutUiState(
        machineWeightUnset = unset,
        draft = ActiveExerciseDraft(weightKg = weightKg, reps = 8, isWarmup = warmup),
    )
}

package com.sinura.personaltrainer.ui.home

import com.sinura.personaltrainer.domain.ScheduleModality
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannedConfirmNeedsGymTest {
    @Test
    fun aHeldCardioRetryDoesNotAskForAGym() {
        assertFalse(
            plannedConfirmNeedsGym(
                heldNeedsGym = false,
                hasPreviewRoutine = false,
                pendingPresent = false,
                pendingModality = null,
                pendingTemplateId = null,
            ),
        )
    }

    @Test
    fun aHeldStrengthRetryStillAsks() {
        assertTrue(
            plannedConfirmNeedsGym(
                heldNeedsGym = true,
                hasPreviewRoutine = false,
                pendingPresent = false,
                pendingModality = null,
                pendingTemplateId = null,
            ),
        )
    }

    @Test
    fun aFreshCardioRowDoesNotAskAndAStrengthRowDoes() {
        assertFalse(
            plannedConfirmNeedsGym(
                heldNeedsGym = null,
                hasPreviewRoutine = false,
                pendingPresent = true,
                pendingModality = ScheduleModality.CARDIO,
                pendingTemplateId = "cardio:RUN",
            ),
        )
        assertTrue(
            plannedConfirmNeedsGym(
                heldNeedsGym = null,
                hasPreviewRoutine = false,
                pendingPresent = true,
                pendingModality = ScheduleModality.STRENGTH,
                pendingTemplateId = null,
            ),
        )
        assertTrue(
            plannedConfirmNeedsGym(
                heldNeedsGym = null,
                hasPreviewRoutine = true,
                pendingPresent = true,
                pendingModality = ScheduleModality.STRENGTH,
                pendingTemplateId = null,
            ),
        )
    }
}

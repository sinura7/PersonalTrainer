package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingPreviewCopyTest {
    @Test
    fun anExistingProgramSaysWhatAcceptingWillDo() {
        val line = OnboardingPreviewCopy.EXISTING_PROGRAM
        assertTrue(line.contains("History stays"))
        assertTrue(line.contains("Kinobody"))
        assertFalse(line.contains("added alongside"))
    }

    @Test
    fun preparingPlanCopyStaysPlain() {
        assertEquals("Preparing your plan", OnboardingPreviewCopy.PREPARING_PLAN)
        assertEquals("Use this plan", OnboardingPreviewCopy.FULL_WEEK_CONFIRM_PLAN)
    }
}

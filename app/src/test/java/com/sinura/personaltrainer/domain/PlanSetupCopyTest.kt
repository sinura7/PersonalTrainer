package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSetupCopyTest {
    @Test
    fun rerunCopySaysItAddsABlockAndDoesNotDeleteHistory() {
        assertTrue(PlanSetupCopy.CAPTION.contains("Kinobody"))
        assertTrue(PlanSetupCopy.CAPTION.contains("It does not delete history."))
        assertEquals("Start the 12-week plan", PlanSetupCopy.ROW_TITLE)
    }
}

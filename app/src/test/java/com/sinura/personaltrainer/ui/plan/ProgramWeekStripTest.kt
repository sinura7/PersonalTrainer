package com.sinura.personaltrainer.ui.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgramWeekStripTest {
    @Test
    fun weekLineYieldsTheCurrentWeekAndIdleCopyDoesNot() {
        assertEquals(1, programWeekNumber("Week 1 of 12. Loading week."))
        assertEquals(4, programWeekNumber("Week 4 of 12. Deload week."))
        assertEquals(12, programWeekNumber("Week 12 of 12. Deload week."))
        assertNull(programWeekNumber("No 12 week program is active."))
    }
}

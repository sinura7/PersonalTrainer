package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KinobodyProgramTest {
    private val monday = CivilDate(2026, 8, 17).epochDay

    @Test
    fun weekOneIsAbaAndWeekTwoIsBab() {
        assertEquals(KinobodyProgram.LiftDay.A, KinobodyProgram.liftOn(1, Weekday.MONDAY))
        assertEquals(KinobodyProgram.LiftDay.B, KinobodyProgram.liftOn(1, Weekday.WEDNESDAY))
        assertEquals(KinobodyProgram.LiftDay.A, KinobodyProgram.liftOn(1, Weekday.FRIDAY))
        assertEquals(KinobodyProgram.LiftDay.B, KinobodyProgram.liftOn(2, Weekday.MONDAY))
        assertEquals(KinobodyProgram.LiftDay.A, KinobodyProgram.liftOn(2, Weekday.WEDNESDAY))
        assertEquals(KinobodyProgram.LiftDay.B, KinobodyProgram.liftOn(2, Weekday.FRIDAY))
        assertNull(KinobodyProgram.liftOn(1, Weekday.SATURDAY))
    }

    @Test
    fun twelveWeeksCarryDeloadOnFourEightTwelveAndSaturdayZoneTwo() {
        val days = KinobodyProgram.days(monday)
        assertEquals(84, days.size)
        assertEquals(36, days.count { it.lift != null })
        assertEquals(0, days.count { it.intensiveCardio })
        assertEquals(12, days.count { it.zone2 })
        assertTrue(days.filter { it.zone2 }.all { it.weekday == Weekday.SATURDAY })
        assertEquals(setOf(4, 8, 12), days.filter { it.deload }.map { it.week }.toSet())
        assertEquals(1, days.first { it.week == 4 }.blockIndex)
        assertEquals(2, days.first { it.week == 8 }.blockIndex)
        assertEquals(3, days.first { it.week == 12 }.blockIndex)
        val week1 = days.filter { it.week == 1 && it.lift != null }.map { it.lift }
        assertEquals(
            listOf(KinobodyProgram.LiftDay.A, KinobodyProgram.LiftDay.B, KinobodyProgram.LiftDay.A),
            week1,
        )
        val week2 = days.filter { it.week == 2 && it.lift != null }.map { it.lift }
        assertEquals(
            listOf(KinobodyProgram.LiftDay.B, KinobodyProgram.LiftDay.A, KinobodyProgram.LiftDay.B),
            week2,
        )
    }

    @Test
    fun programRuleIdsRoundTripTheCycle() {
        val id = KinobodyProgram.ruleId("cycle-abc", monday, "strength")
        assertTrue(KinobodyProgram.isProgramRule(id))
        assertEquals("cycle-abc", KinobodyProgram.cycleIdOf(id))
        assertEquals("strength", KinobodyProgram.slotOf(id))
        assertFalse(KinobodyProgram.isProgramRule("rule-slot-1"))
    }
}

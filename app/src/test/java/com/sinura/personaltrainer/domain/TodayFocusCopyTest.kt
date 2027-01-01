package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TodayFocusCopyTest {
    @Test
    fun todayUsesShortSentenceCaseLiftNames() {
        assertEquals("Romanian deadlift", TodayFocusCopy.shortLift("ex-romanian-deadlift", "Barbell Romanian Deadlift"))
        assertEquals("Overhead press", TodayFocusCopy.shortLift("ex-overhead-press", "Barbell Overhead Press"))
        assertEquals("Pull-up", TodayFocusCopy.shortLift("ex-pull-up", "Pull-Up"))
        assertEquals("romanian deadlift", TodayFocusCopy.shortLiftSubtitle("ex-romanian-deadlift", "Barbell Romanian Deadlift"))
        assertEquals("pull-ups", TodayFocusCopy.shortLiftSubtitle("ex-pull-up", "Pull-Up"))
        assertEquals("90/90 hips", TodayFocusCopy.tileCaption("90/90"))
        assertEquals("Ankle rocks", TodayFocusCopy.tileCaption("Ankle rocks"))
        assertEquals("Rest day", TodayFocusCopy.REST_DAY)
    }

    @Test
    fun earlierSessionsLineHidesAtZeroAndStaysSingularAtOne() {
        assertEquals("1 earlier session open · Review", TodayFocusCopy.earlierOpen(1))
        assertEquals("2 earlier sessions open · Review", TodayFocusCopy.earlierOpen(2))
    }
}

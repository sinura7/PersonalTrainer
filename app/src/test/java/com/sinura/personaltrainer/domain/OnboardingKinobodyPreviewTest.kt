package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingKinobodyPreviewTest {
    @Test
    fun previewNamesTheLockedInPlanAndCatalogLifts() {
        val catalog = DefaultExercises.catalog().map { seed ->
            Exercise(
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
        }
        val workouts = OnboardingKinobodyPreview.workouts(catalog)
        assertEquals(OnboardingKinobodyPreview.WORKOUT_A, workouts[0].title)
        assertEquals(OnboardingKinobodyPreview.WORKOUT_B, workouts[1].title)
        assertEquals("Barbell Incline Bench Press", workouts[0].lifts.first().name)
        assertEquals("Chin-Up", workouts[1].lifts.first().name)
        assertTrue(workouts[0].lifts.any { it.name == "Dead Hang" })
        assertTrue(OnboardingKinobodyPreview.TITLE.contains("12-week"))
        assertTrue(OnboardingKinobodyPreview.WEEK_LINE.contains("A, B, A"))
    }

    @Test
    fun copyStaysSentenceCase() {
        listOf(
            OnboardingKinobodyPreview.TITLE,
            OnboardingKinobodyPreview.WEEK_LINE,
            OnboardingKinobodyPreview.DELOAD_LINE,
            OnboardingKinobodyPreview.WORKOUT_A,
            OnboardingKinobodyPreview.WORKOUT_B,
            OnboardingKinobodyPreview.APPLY_CAPTION,
        ).forEach { line ->
            assertTrue(line, line != line.uppercase())
        }
    }
}

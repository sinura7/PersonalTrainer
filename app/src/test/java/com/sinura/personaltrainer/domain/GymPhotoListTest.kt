package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GymPhotoListTest {
    @Test
    fun planLiftsComeFirstAndSearchKeepsThatOrder() {
        val incline = exercise("ex-incline-bench-press", "Incline Bench Press")
        val squat = exercise("ex-barbell-back-squat", "Barbell Back Squat")
        val curl = exercise("ex-incline-dumbbell-curl", "Incline Dumbbell Curl")
        val plan = GymPhotoList.planExerciseIds("gym-af-contrelle")
        assertTrue(plan.contains("ex-incline-bench-press"))
        assertTrue(plan.contains("ex-incline-dumbbell-curl"))

        val ordered = GymPhotoList.ordered(
            exercises = listOf(squat, curl, incline),
            planIds = plan,
            query = "",
        )
        assertEquals(
            listOf("ex-incline-bench-press", "ex-incline-dumbbell-curl", "ex-barbell-back-squat"),
            ordered.map { it.id },
        )

        val searched = GymPhotoList.ordered(
            exercises = listOf(squat, curl, incline),
            planIds = plan,
            query = "incline",
        )
        assertEquals(
            listOf("ex-incline-bench-press", "ex-incline-dumbbell-curl"),
            searched.map { it.id },
        )
    }

    @Test
    fun homePlanUsesHyperProSwaps() {
        val plan = GymPhotoList.planExerciseIds("gym-home")
        assertTrue(plan.contains("ex-hyper-pro-45-degree-back-extension"))
        assertTrue(plan.none { it == "ex-back-extension" })
    }

    private fun exercise(id: String, name: String) = Exercise(
        id = id,
        name = name,
        muscleGroup = "Chest",
        notes = "",
        isCustom = false,
    )
}

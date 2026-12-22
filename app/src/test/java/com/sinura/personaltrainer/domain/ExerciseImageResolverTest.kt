package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseImageResolverTest {
    @Test
    fun gymFileWinsOverExerciseAndCatalog() {
        val resolved = ExerciseImageResolver.resolve(
            gymFileExists = true,
            gymFilePath = "/media/ex-leg-press__gym-af-contrelle.webp",
            exerciseFileExists = true,
            exerciseFilePath = "/media/ex-leg-press.webp",
            catalogKey = "ex_leg_press",
        )
        assertEquals(ExerciseImageSource.GYM, resolved.source)
        assertEquals("/media/ex-leg-press__gym-af-contrelle.webp", resolved.filePath)
    }

    @Test
    fun missingGymFileFallsBackToExerciseThenCatalog() {
        val exercise = ExerciseImageResolver.resolve(
            gymFileExists = false,
            gymFilePath = "/missing-gym.webp",
            exerciseFileExists = true,
            exerciseFilePath = "/media/ex-leg-press.webp",
            catalogKey = "ex_leg_press",
        )
        assertEquals(ExerciseImageSource.EXERCISE, exercise.source)

        val catalog = ExerciseImageResolver.resolve(
            gymFileExists = false,
            gymFilePath = null,
            exerciseFileExists = false,
            exerciseFilePath = null,
            catalogKey = "ex_leg_press",
        )
        assertEquals(ExerciseImageSource.CATALOG, catalog.source)
        assertEquals("ex_leg_press", catalog.catalogKey)
        assertNull(catalog.filePath)
    }

    @Test
    fun missingEverythingUsesFallback() {
        val resolved = ExerciseImageResolver.resolve(
            gymFileExists = false,
            gymFilePath = null,
            exerciseFileExists = false,
            exerciseFilePath = null,
            catalogKey = null,
        )
        assertEquals(ExerciseImageSource.FALLBACK, resolved.source)
    }
}

package com.sinura.personaltrainer.data.repository

import com.sinura.personaltrainer.domain.ExerciseImageSource
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExerciseMediaStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun writeOverwriteDeleteAndRevision() = runBlocking {
        val store = ExerciseMediaStore(folder.newFolder("exercise-media"))
        val start = store.revision.value
        store.writeGymImage("ex-leg-press", "gym-af-contrelle", byteArrayOf(1, 2, 3))
        assertTrue(store.hasGymImage("ex-leg-press", "gym-af-contrelle"))
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            store.gymFile("ex-leg-press", "gym-af-contrelle").readBytes(),
        )
        assertEquals(start + 1L, store.revision.value)

        store.writeGymImage("ex-leg-press", "gym-af-contrelle", byteArrayOf(9, 8))
        assertArrayEquals(
            byteArrayOf(9, 8),
            store.gymFile("ex-leg-press", "gym-af-contrelle").readBytes(),
        )
        assertEquals(start + 2L, store.revision.value)

        assertTrue(store.deleteGymImage("ex-leg-press", "gym-af-contrelle"))
        assertFalse(store.hasGymImage("ex-leg-press", "gym-af-contrelle"))
        assertEquals(start + 3L, store.revision.first())
        assertFalse(store.deleteGymImage("ex-leg-press", "gym-af-contrelle"))
        assertEquals(start + 3L, store.revision.value)
    }

    @Test
    fun gymPhotoWinsThenFallsBackAfterDelete() {
        val store = ExerciseMediaStore(folder.newFolder("media-fallback"))
        store.writeExerciseImage("ex-leg-press", byteArrayOf(4))
        store.writeGymImage("ex-leg-press", "gym-af-contrelle", byteArrayOf(5))
        val gym = store.resolve("ex-leg-press", "gym-af-contrelle", "ex_leg_press")
        assertEquals(ExerciseImageSource.GYM, gym.source)

        store.deleteGymImage("ex-leg-press", "gym-af-contrelle")
        val exercise = store.resolve("ex-leg-press", "gym-af-contrelle", "ex_leg_press")
        assertEquals(ExerciseImageSource.EXERCISE, exercise.source)

        File(exercise.filePath!!).delete()
        val catalog = store.resolve("ex-leg-press", "gym-af-contrelle", "ex_leg_press")
        assertEquals(ExerciseImageSource.CATALOG, catalog.source)
        assertEquals("ex_leg_press", catalog.catalogKey)
    }
}

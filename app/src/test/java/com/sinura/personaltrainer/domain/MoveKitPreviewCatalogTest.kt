package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveKitPreviewCatalogTest {
    @Test
    fun previewRowsAreExactlyTheApprovedUseMoveKitIds() {
        val catalogIds = DefaultExercises.catalog().map { it.id }.toSet()
        val previewIds = MoveKitPreviewCatalog.knownIds()
        assertEquals(106, previewIds.size)
        assertTrue(previewIds.all { it in catalogIds })
        assertEquals(157, catalogIds.size)
        assertEquals(51, catalogIds.size - previewIds.size)
    }

    @Test
    fun keepTemperRowsHaveNoPreviewAndUseRowsKeepFrozenIds() {
        assertNull(MoveKitPreviewCatalog.previewFor("ex-joint-circles"))
        assertNull(MoveKitPreviewCatalog.previewFor("ex-couch-stretch"))
        assertNull(MoveKitPreviewCatalog.previewFor("ex-hyper-pro-hip-thrust"))
        val deadBug = MoveKitPreviewCatalog.previewFor("ex-dead-bug")
        assertNotNull(deadBug)
        assertEquals(255, deadBug!!.moveKitId)
        assertEquals("dead-bug", deadBug.slug)
        assertEquals(
            "https://previews.movekit.com/exercises/dead-bug/video.mp4",
            deadBug.previewUrl,
        )
        val incline = DefaultExercises.catalog().first { it.id == "ex-incline-bench-press" }
        assertEquals("Barbell Incline Bench Press", incline.name)
        assertEquals("ex-incline-bench-press", incline.id)
        assertTrue(MoveKitPreviewCatalog.hasPreview(incline.id))
        assertFalse(MoveKitPreviewCatalog.hasPreview("ex-joint-circles"))
    }

    @Test
    fun everyUseMoveKitDisplayNameMatchesTheCatalog() {
        val byId = DefaultExercises.catalog().associateBy { it.id }
        MoveKitPreviewCatalog.knownIds().forEach { id ->
            val seed = byId.getValue(id)
            assertTrue(seed.name.isNotBlank())
            assertEquals(id.replace('-', '_'), seed.imageKey)
        }
    }
}

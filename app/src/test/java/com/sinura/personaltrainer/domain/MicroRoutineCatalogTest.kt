package com.sinura.personaltrainer.domain

import com.sinura.personaltrainer.ui.components.KEYED_STILL_KEYS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicroRoutineCatalogTest {
    private val catalog = DefaultExercises.catalog().associateBy { it.id }

    @Test
    fun morningAndEveningMatchLockedInPlanAndCatalogV11() {
        assertEquals(MicroRoutineCatalog.TARGET_MINUTES, KinobodyLongTermPlanSeed.MORNING_MICRO.targetMinutes)
        assertEquals(MicroRoutineCatalog.TARGET_MINUTES, KinobodyLongTermPlanSeed.EVENING_MICRO.targetMinutes)
        assertSlotMatches(MicroRoutineCatalog.MORNING, KinobodyLongTermPlanSeed.MORNING_MICRO)
        assertSlotMatches(MicroRoutineCatalog.EVENING, KinobodyLongTermPlanSeed.EVENING_MICRO)
        assertTrue(MicroRoutineCatalog.EVENING.any { it.id == "ex-copenhagen-plank-short-lever" })
        assertFalse(MicroRoutineCatalog.EVENING.any { it.id == "ex-side-plank" })
    }

    private fun assertSlotMatches(
        items: List<MicroRoutineItem>,
        seed: KinobodyLongTermPlanSeed.MicroRoutine,
    ) {
        assertEquals(seed.items.map { it.exerciseId }, items.map { it.id })
        assertEquals(seed.items.map { it.seconds }, items.map { it.seconds })
        assertEquals(seed.items.map { it.label }, items.map { it.name })
        items.forEach { item ->
            val row = catalog.getValue(item.id)
            assertEquals(row.imageKey, item.imageKey)
            assertTrue("${item.id} missing Catalog v11 still", item.imageKey in KEYED_STILL_KEYS)
            assertTrue(item.seconds != null && item.seconds!! > 0)
        }
    }
}

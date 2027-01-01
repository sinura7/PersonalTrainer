package com.sinura.personaltrainer.domain

import com.sinura.personaltrainer.ui.components.KEYED_STILL_KEYS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MicroRoutineCatalogTest {
    private val catalog = DefaultExercises.catalog().associateBy { it.id }

    @Test
    fun morningAndEveningMatchLockedInPlanAndCatalogV13() {
        assertEquals(
            MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.MORNING),
            KinobodyLongTermPlanSeed.MORNING_MICRO.targetMinutes,
        )
        assertEquals(
            MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.EVENING),
            KinobodyLongTermPlanSeed.EVENING_MICRO.targetMinutes,
        )
        assertSlotMatches(MicroRoutineCatalog.MORNING, KinobodyLongTermPlanSeed.MORNING_MICRO)
        assertSlotMatches(MicroRoutineCatalog.EVENING, KinobodyLongTermPlanSeed.EVENING_MICRO)
        assertTrue(MicroRoutineCatalog.EVENING.any { it.id == "ex-copenhagen-plank-short-lever" })
        assertTrue(MicroRoutineCatalog.EVENING.any { it.id == "ex-side-plank" })
        assertTrue(MicroRoutineCatalog.MORNING.any { it.id == "ex-banded-standing-hip-flexion" })
        assertEquals(
            listOf(
                "ex-joint-circles",
                "ex-ankle-rocks",
                "ex-90-90-hips",
                "ex-couch-stretch",
                "ex-dead-bug",
                "ex-banded-standing-hip-flexion",
            ),
            MicroRoutineCatalog.MORNING.map { it.id },
        )
        assertEquals(
            listOf(
                "ex-couch-stretch",
                "ex-dead-hang",
                "ex-slant-board-tibialis-raise",
                "ex-copenhagen-plank-short-lever",
                "ex-side-plank",
                "ex-calf-stretch",
                "ex-hamstring-stretch",
            ),
            MicroRoutineCatalog.EVENING.map { it.id },
        )
    }

    @Test
    fun everyMorningAndEveningItemHasAStillAndADedicatedGuide() {
        (MicroRoutineCatalog.MORNING + MicroRoutineCatalog.EVENING).forEach { item ->
            assertTrue("${item.id} missing Catalog v13 still", item.imageKey in KEYED_STILL_KEYS)
            val guide = WorkoutGuideCatalog.dedicatedGuide(item.id)
            assertNotNull("${item.id} missing dedicated guide", guide)
            assertTrue(item.id, guide!!.setup.isNotBlank())
            assertEquals(item.id, 3, guide.cues.size)
            assertTrue(item.id, guide.tempo.isNotBlank())
        }
    }

    @Test
    fun computedDurationsFollowTimedWorkAndLeadInsNeverTenMinutes() {
        assertEquals(410, MicroRoutineCatalog.totalWorkSeconds(MicroRoutineCatalog.MORNING))
        assertEquals(335, MicroRoutineCatalog.totalWorkSeconds(MicroRoutineCatalog.EVENING))
        assertEquals(8, MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.MORNING))
        assertEquals(7, MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.EVENING))
        assertEquals("Morning (8 min)", Phase1Copy.MORNING_TITLE)
        assertEquals("Evening (7 min)", Phase1Copy.EVENING_TITLE)
        assertFalse(Phase1Copy.MORNING_TITLE.contains("10 min"))
        assertFalse(Phase1Copy.EVENING_TITLE.contains("10 min"))
        assertEquals(8, KinobodyLongTermPlanSeed.MORNING_MICRO.targetMinutes)
        assertEquals(7, KinobodyLongTermPlanSeed.EVENING_MICRO.targetMinutes)
    }

    @Test
    fun perSideItemsCountBothSidesAndNameTheSplit() {
        val ankle = MicroRoutineCatalog.MORNING.first { it.id == "ex-ankle-rocks" }
        val couch = MicroRoutineCatalog.MORNING.first { it.id == "ex-couch-stretch" }
        val hip = MicroRoutineCatalog.MORNING.first { it.id == "ex-banded-standing-hip-flexion" }
        val calf = MicroRoutineCatalog.EVENING.first { it.id == "ex-calf-stretch" }
        val hang = MicroRoutineCatalog.EVENING.first { it.id == "ex-dead-hang" }
        val copenhagen = MicroRoutineCatalog.EVENING.first { it.id == "ex-copenhagen-plank-short-lever" }
        val side = MicroRoutineCatalog.EVENING.first { it.id == "ex-side-plank" }
        assertFalse(ankle.perSide)
        assertEquals(60, ankle.seconds)
        assertEquals(60, ankle.totalSeconds)
        assertEquals("60s", MicroRoutineCatalog.timingLabel(ankle))
        assertTrue(couch.perSide)
        assertEquals(45, couch.seconds)
        assertEquals(90, couch.totalSeconds)
        assertEquals("45s per side (90s total)", MicroRoutineCatalog.timingLabel(couch))
        assertTrue(hip.isReps)
        assertEquals(10, hip.reps)
        assertEquals(80, hip.totalSeconds)
        assertEquals("10 reps per side · Mini band", MicroRoutineCatalog.timingLabel(hip))
        assertEquals("10 reps / side", MicroRoutineCatalog.listDurationLabel(hip))
        assertTrue(calf.perSide)
        assertEquals(30, calf.seconds)
        assertEquals(60, calf.totalSeconds)
        assertEquals("30s per side (60s total)", MicroRoutineCatalog.timingLabel(calf))
        assertFalse(hang.perSide)
        assertEquals(30, hang.totalSeconds)
        assertEquals("30s hold · Pull-up bar", MicroRoutineCatalog.timingLabel(hang))
        assertEquals("20s per side (40s total) · Bench", MicroRoutineCatalog.timingLabel(copenhagen))
        assertEquals("20s per side (40s total)", MicroRoutineCatalog.timingLabel(side))
        assertEquals("Start timer", MicroRoutineCatalog.startTimerLabel(ankle))
        assertEquals("Start timer · 45s / side", MicroRoutineCatalog.startTimerLabel(couch))
        assertEquals("Start timer", MicroRoutineCatalog.startTimerLabel(hang))
    }

    @Test
    fun todayCardShortNamesStayWholeWords() {
        val expected = mapOf(
            "ex-joint-circles" to "Joint circles",
            "ex-ankle-rocks" to "Ankle rocks",
            "ex-90-90-hips" to "90/90",
            "ex-couch-stretch" to "Couch stretch",
            "ex-dead-bug" to "Dead bug",
            "ex-banded-standing-hip-flexion" to "Hip flexion",
            "ex-dead-hang" to "Dead hang",
            "ex-calf-stretch" to "Calf",
            "ex-hamstring-stretch" to "Hamstring",
            "ex-slant-board-tibialis-raise" to "Tibialis",
            "ex-copenhagen-plank-short-lever" to "Copenhagen",
            "ex-side-plank" to "Side plank",
        )
        (MicroRoutineCatalog.MORNING + MicroRoutineCatalog.EVENING).forEach { item ->
            assertEquals(expected.getValue(item.id), item.shortName)
            assertEquals(item.shortName, WalkInLineup.shortName(item.name))
            assertFalse(item.shortName.contains('\n'))
        }
    }

    private fun assertSlotMatches(
        items: List<MicroRoutineItem>,
        seed: KinobodyLongTermPlanSeed.MicroRoutine,
    ) {
        assertEquals(seed.items.map { it.exerciseId }, items.map { it.id })
        assertEquals(seed.items.map { it.seconds }, items.map { it.seconds })
        assertEquals(seed.items.map { it.reps }, items.map { it.reps })
        assertEquals(seed.items.map { it.perSide }, items.map { it.perSide })
        assertEquals(seed.items.map { it.equipmentNote }, items.map { it.equipmentNote })
        assertEquals(seed.items.map { it.label }, items.map { it.name })
        items.forEach { item ->
            val row = catalog.getValue(item.id)
            assertEquals(row.imageKey, item.imageKey)
            assertTrue("${item.id} missing Catalog v13 still", item.imageKey in KEYED_STILL_KEYS)
            assertTrue(item.seconds != null && item.seconds!! > 0 || item.reps != null && item.reps!! > 0)
        }
    }
}

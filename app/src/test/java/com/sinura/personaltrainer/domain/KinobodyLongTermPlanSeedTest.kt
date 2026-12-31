package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KinobodyLongTermPlanSeedTest {
    private val catalog = DefaultExercises.catalog().associateBy { it.id }

    @Test
    fun everyReferencedExerciseIdExistsInTheCatalog() {
        val missing = KinobodyLongTermPlanSeed.referencedExerciseIds().filter { it !in catalog }
        assertTrue("preset names missing catalog ids: $missing", missing.isEmpty())
    }

    @Test
    fun gymScopePutsHyperProMachineAndCableAtGymAndFreeWeightsShared() {
        val gymId = KinobodyLongTermPlanSeed.PRIMARY_GYM_ID
        KinobodyLongTermPlanSeed.referencedExerciseIds().forEach { id ->
            val seed = catalog.getValue(id)
            val scope = GymScope.of(seed.equipment, gymId)
            when (seed.equipment) {
                EquipmentType.HYPER_PRO, EquipmentType.MACHINE, EquipmentType.CABLE ->
                    assertEquals("$id should be AtGym", HistoryScope.AtGym(gymId), scope)
                EquipmentType.BARBELL, EquipmentType.DUMBBELL, EquipmentType.BODYWEIGHT,
                EquipmentType.BAND, EquipmentType.KETTLEBELL, EquipmentType.OTHER,
                ->
                    assertEquals("$id should be Shared", HistoryScope.Shared, scope)
                EquipmentType.SMITH ->
                    assertEquals("$id should be AtGym", HistoryScope.AtGym(gymId), scope)
            }
        }
        assertEquals(
            HistoryScope.AtGym(gymId),
            GymScope.of(EquipmentType.HYPER_PRO, gymId),
        )
        assertEquals(
            HistoryScope.AtGym(gymId),
            GymScope.of(EquipmentType.MACHINE, gymId),
        )
        assertEquals(
            HistoryScope.AtGym(gymId),
            GymScope.of(EquipmentType.CABLE, gymId),
        )
        assertEquals(HistoryScope.Shared, GymScope.of(EquipmentType.DUMBBELL, gymId))
        assertEquals(HistoryScope.Shared, GymScope.of(EquipmentType.BODYWEIGHT, gymId))
        assertEquals(HistoryScope.Shared, GymScope.of(EquipmentType.BARBELL, gymId))
        assertEquals(HistoryScope.Shared, GymScope.of(EquipmentType.BAND, gymId))
    }

    @Test
    fun twelveWeeksAlternateAAndBCleanly() {
        (1..12).forEach { week ->
            val monday = KinobodyLongTermPlanSeed.liftOn(week, Weekday.MONDAY)
            val wednesday = KinobodyLongTermPlanSeed.liftOn(week, Weekday.WEDNESDAY)
            val friday = KinobodyLongTermPlanSeed.liftOn(week, Weekday.FRIDAY)
            if (week % 2 == 1) {
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.A, monday)
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.B, wednesday)
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.A, friday)
            } else {
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.B, monday)
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.A, wednesday)
                assertEquals(KinobodyLongTermPlanSeed.LiftDay.B, friday)
            }
            listOf(
                Weekday.TUESDAY, Weekday.THURSDAY, Weekday.SATURDAY, Weekday.SUNDAY,
            ).forEach { day ->
                assertNull("week $week $day should not lift", KinobodyLongTermPlanSeed.liftOn(week, day))
            }
        }
        val days = KinobodyLongTermPlanSeed.days()
        assertEquals(84, days.size)
        assertEquals(36, days.count { it.lift != null })
    }

    @Test
    fun deloadWeeksAreFourEightAndTwelve() {
        val deloadWeeks = KinobodyLongTermPlanSeed.days()
            .filter { it.weekKind == KinobodyLongTermPlanSeed.WeekKind.DELOAD }
            .map { it.week }
            .toSet()
        assertEquals(setOf(4, 8, 12), deloadWeeks)
        assertEquals(setOf(4, 8, 12), ProgramCycleWeeks.DELOAD_WEEKS)
        assertEquals(1, KinobodyLongTermPlanSeed.blockFor(4).index)
        assertEquals(2, KinobodyLongTermPlanSeed.blockFor(8).index)
        assertEquals(3, KinobodyLongTermPlanSeed.blockFor(12).index)
        assertEquals(7, KinobodyLongTermPlanSeed.CAPABILITY_BENCHMARK.size)
    }

    @Test
    fun noHardcodedWorkingWeightsAndGymDefaultsStayOnFixedIds() {
        (KinobodyLongTermPlanSeed.WORKOUT_A + KinobodyLongTermPlanSeed.WORKOUT_B).forEach { spec ->
            assertNull("${spec.exerciseId} must not hardcode a working weight", spec.targetWeightKg)
        }
        KinobodyLongTermPlanSeed.days().flatMap { it.lifts }.forEach { spec ->
            assertNull("${spec.exerciseId} deload copy hardcoded a weight", spec.targetWeightKg)
        }
        assertEquals("gym-af-contrelle", KinobodyLongTermPlanSeed.PRIMARY_GYM_ID)
        assertEquals("Anytime Fitness Cotrelle", KinobodyLongTermPlanSeed.PRIMARY_GYM_NAME)
        assertEquals("gym-home", KinobodyLongTermPlanSeed.HOME_GYM_ID)
        assertEquals("gym-work", KinobodyLongTermPlanSeed.WORK_GYM_ID)
        assertEquals(
            listOf("gym-af-contrelle", "gym-af-major-mackenzie", "gym-af-weston"),
            KinobodyLongTermPlanSeed.ANYTIME_GYM_IDS,
        )
        assertEquals(6, KinobodyLongTermPlanSeed.MORNING_MICRO.items.size)
        assertEquals(7, KinobodyLongTermPlanSeed.EVENING_MICRO.items.size)
        assertEquals(
            MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.MORNING),
            KinobodyLongTermPlanSeed.MORNING_MICRO.targetMinutes,
        )
        assertEquals(
            MicroRoutineCatalog.estimatedMinutes(MicroRoutineSlot.EVENING),
            KinobodyLongTermPlanSeed.EVENING_MICRO.targetMinutes,
        )
        assertEquals(8, KinobodyLongTermPlanSeed.MORNING_MICRO.targetMinutes)
        assertEquals(7, KinobodyLongTermPlanSeed.EVENING_MICRO.targetMinutes)
        assertTrue(KinobodyLongTermPlanSeed.MORNING_MICRO.items.any { it.perSide })
        assertTrue(KinobodyLongTermPlanSeed.EVENING_MICRO.items.any { it.equipmentNote == "Pull-up bar" })
        val tuesday = KinobodyLongTermPlanSeed.day(1, Weekday.TUESDAY)
        val thursday = KinobodyLongTermPlanSeed.day(1, Weekday.THURSDAY)
        val saturday = KinobodyLongTermPlanSeed.day(1, Weekday.SATURDAY)
        val sunday = KinobodyLongTermPlanSeed.day(1, Weekday.SUNDAY)
        assertTrue(tuesday.eveningFree)
        assertTrue(thursday.eveningFree)
        assertNull(tuesday.lunchCardio)
        assertNull(thursday.lunchCardio)
        assertNull(saturday.intensiveCardio)
        assertEquals(40, saturday.saturdayCardio?.minutesMin)
        assertEquals(40, saturday.saturdayCardio?.minutesMax)
        assertTrue(saturday.saturdayCardio!!.notes.contains("full sentences"))
        assertEquals(KinobodyLongTermPlanSeed.MORNING_MICRO, tuesday.morningMicro)
        assertEquals(KinobodyLongTermPlanSeed.EVENING_MICRO, tuesday.eveningMicro)
        assertEquals(KinobodyLongTermPlanSeed.EVENING_MICRO, thursday.eveningMicro)
        assertEquals(KinobodyLongTermPlanSeed.MORNING_MICRO, sunday.morningMicro)
        assertEquals(KinobodyLongTermPlanSeed.EVENING_MICRO, sunday.eveningMicro)
        assertNull(sunday.saturdayCardio)
        assertNull(sunday.lift)
        assertFalse(AccountSyncGate.SYNC_PAUSED)
        assertFalse(AccountSyncGate.IN_APP_DELETE_AVAILABLE)
    }

    @Test
    fun userFacingStringsHaveNoEmDashEnDashOrTilde() {
        val banned = listOf('\u2014', '\u2013', '~')
        KinobodyLongTermPlanSeed.userFacingStrings().forEach { text ->
            banned.forEach { mark ->
                assertFalse("'$text' contains $mark", text.contains(mark))
            }
        }
        DefaultExercises.catalog()
            .filter { it.id in KinobodyLongTermPlanSeed.referencedExerciseIds() }
            .forEach { seed ->
                banned.forEach { mark ->
                    assertFalse("${seed.name} contains $mark", seed.name.contains(mark))
                }
            }
    }
}

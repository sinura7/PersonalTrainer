package com.sinura.personaltrainer.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.ScheduleOccurrenceEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleRuleEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleSlotEntity
import com.sinura.personaltrainer.data.local.entity.WorkoutSessionEntity
import com.sinura.personaltrainer.domain.CardioType
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.KinobodyLongTermPlanSeed
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.ProgramCycleStatus
import com.sinura.personaltrainer.domain.ProgramMissedWork
import com.sinura.personaltrainer.domain.ScheduleKind
import com.sinura.personaltrainer.reminder.NoOpReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ProgramRepositoryTest {
    private lateinit var db: TemperDatabase
    private lateinit var programs: ProgramRepository
    private lateinit var routines: RoutineRepository
    private lateinit var exercises: ExerciseRepository
    private val startMonday = java.time.LocalDate.of(2026, 8, 17).toEpochDay()

    @Before
    fun setUp() {
        db = TemperDatabase.inMemoryBuilder(ApplicationProvider.getApplicationContext())
            .allowMainThreadQueries()
            .build()
        runBlocking { DbMaintenance(db).seedCatalog() }
        val planner = PlannerRepository(db, NoOpReminderScheduler())
        routines = RoutineRepository(
            routineDao = db.routineDao(),
            database = db,
            planner = planner,
        )
        exercises = ExerciseRepository(
            exerciseDao = db.exerciseDao(),
            routineDao = db.routineDao(),
            workoutDao = db.workoutDao(),
            catalogDao = db.catalogDao(),
            database = db,
        )
        programs = ProgramRepository(
            database = db,
            routines = routines,
            exercises = exercises,
            planner = planner,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun proposeDoesNotActivateAndAcceptMaterialisesTwelveWeeks() = runBlocking {
        val proposed = programs.proposeKinobody(startMonday, gymId = GymDisplay.COTRELLE_ID)
        assertEquals(ProgramCycleStatus.PROPOSED.name, proposed.status)
        assertEquals(0, db.plannerDao().getAllOccurrences().size)

        val blocked = programs.accept(proposed.id, sessionLive = true)
        assertEquals(ProgramRepository.AcceptOutcome.LiveSession, blocked)
        assertEquals(ProgramCycleStatus.PROPOSED.name, db.programCycleDao().get(proposed.id)!!.status)

        val accepted = programs.accept(proposed.id, sessionLive = false)
        assertTrue(accepted is ProgramRepository.AcceptOutcome.Accepted)
        val outcome = accepted as ProgramRepository.AcceptOutcome.Accepted
        assertEquals(ProgramCycleStatus.ACTIVE.name, outcome.cycle.status)
        assertEquals(48, outcome.occurrenceCount)
        val occ = db.plannerDao().getAllOccurrences()
        assertEquals(48, occ.size)
        assertTrue(occ.all { it.status == OccurrenceStatus.PLANNED.name })
        val week1Monday = occ.filter { it.localEpochDay == startMonday }
        assertTrue(week1Monday.any { KinobodyProgram.slotOf(it.ruleId) == "strength" })
        assertTrue(week1Monday.none { KinobodyProgram.slotOf(it.ruleId) == "zone2" })
        val week1Saturday = occ.filter { it.localEpochDay == startMonday + 5 }
        assertTrue(week1Saturday.any { KinobodyProgram.slotOf(it.ruleId) == "zone2" })
        assertTrue(week1Saturday.none { KinobodyProgram.slotOf(it.ruleId) == "intensive" })
        val rules = db.plannerDao().getRules()
        assertTrue(rules.filter { KinobodyProgram.isProgramRule(it.id) }.all { it.enabled == 0 })
        assertEquals("Kinobody A", db.routineDao().getById(KinobodyProgram.ROUTINE_A_ID)!!.routine.name)
        assertSeededKinobodyRoutinesMatchPlan()
    }

    @Test
    fun seededKinobodyRoutinesMatchLockedInPlanAndStayIdempotent() = runBlocking {
        val proposed = programs.proposeKinobody(startMonday, gymId = GymDisplay.COTRELLE_ID)
        programs.accept(proposed.id, sessionLive = false)
        assertSeededKinobodyRoutinesMatchPlan()
        val firstA = routineIds(KinobodyProgram.ROUTINE_A_ID)
        val firstB = routineIds(KinobodyProgram.ROUTINE_B_ID)
        val cycle = db.programCycleDao().get(proposed.id)!!
        programs.materialise(cycle)
        assertEquals(firstA, routineIds(KinobodyProgram.ROUTINE_A_ID))
        assertEquals(firstB, routineIds(KinobodyProgram.ROUTINE_B_ID))
        assertSeededKinobodyRoutinesMatchPlan()
    }

    @Test
    fun reconcileRewritesPlannedCardioAndKeepsCompletedHistory() = runBlocking {
        val proposed = programs.proposeKinobody(startMonday, gymId = GymDisplay.COTRELLE_ID)
        programs.accept(proposed.id, sessionLive = false)
        val cycleId = proposed.id
        val tuesday = startMonday + 1
        val saturday = startMonday + 5
        val weekdayZone2 = KinobodyProgram.ruleId(cycleId, tuesday, "zone2")
        val intensive = KinobodyProgram.ruleId(cycleId, saturday, "intensive")
        seedProgramCardio(weekdayZone2, tuesday, OccurrenceStatus.PLANNED.name)
        seedProgramCardio(
            KinobodyProgram.ruleId(cycleId, startMonday, "zone2"),
            startMonday,
            OccurrenceStatus.DONE.name,
        )
        seedProgramCardio(intensive, saturday, OccurrenceStatus.PLANNED.name)
        assertTrue(programs.reconcileActiveKinobodyCardio())
        val occ = db.plannerDao().getAllOccurrences()
        assertTrue(occ.none { it.ruleId == weekdayZone2 })
        assertTrue(occ.none { it.ruleId == intensive && it.status == OccurrenceStatus.PLANNED.name })
        assertEquals(
            OccurrenceStatus.DONE.name,
            occ.single { it.ruleId == KinobodyProgram.ruleId(cycleId, startMonday, "zone2") }.status,
        )
        assertTrue(occ.any { it.ruleId == KinobodyProgram.ruleId(cycleId, saturday, "zone2") })
        assertEquals(49, occ.size)
    }

    @Test
    fun legacyGenericKinobodyRoutinesRewriteToLockedInPlan() = runBlocking {
        seedLegacyRoutine(KinobodyProgram.ROUTINE_A_ID, "Kinobody A", KinobodyProgram.WORKOUT_A)
        seedLegacyRoutine(KinobodyProgram.ROUTINE_B_ID, "Kinobody B", KinobodyProgram.WORKOUT_B)
        val proposed = programs.proposeKinobody(startMonday, gymId = GymDisplay.COTRELLE_ID)
        programs.accept(proposed.id, sessionLive = false)
        assertSeededKinobodyRoutinesMatchPlan()
        assertTrue(routineIds(KinobodyProgram.ROUTINE_A_ID).none { it == "ex-barbell-back-squat" })
        assertTrue(routineIds(KinobodyProgram.ROUTINE_B_ID).none { it == "ex-pull-up" })
    }

    @Test
    fun acceptingASecondProgramArchivesTheFirstWithoutSilentOverwrite() = runBlocking {
        val first = programs.proposeKinobody(startMonday, id = "cycle-one")
        programs.accept(first.id, sessionLive = false)
        val second = programs.proposeKinobody(startMonday + 84, id = "cycle-two")
        assertEquals(ProgramCycleStatus.ACTIVE.name, db.programCycleDao().get("cycle-one")!!.status)
        assertEquals(ProgramCycleStatus.PROPOSED.name, second.status)
        programs.accept(second.id, sessionLive = false)
        assertEquals(ProgramCycleStatus.ARCHIVED.name, db.programCycleDao().get("cycle-one")!!.status)
        assertEquals(ProgramCycleStatus.ACTIVE.name, db.programCycleDao().get("cycle-two")!!.status)
    }

    @Test
    fun missedProgramSkipRequiresConfirmPathAndDoesNotTouchMicroSlots() = runBlocking {
        val proposed = programs.proposeKinobody(startMonday, id = "cycle-miss")
        programs.accept(proposed.id, sessionLive = false)
        val preview = programs.previewMissed(
            choice = ProgramMissedWork.ProgramMissChoice.SKIP,
            todayEpochDay = startMonday + 1,
        )
        assertTrue(preview!!.requiresConfirm)
        assertTrue(preview.overdue.isNotEmpty())
        programs.confirmMissed(
            choice = ProgramMissedWork.ProgramMissChoice.SKIP,
            todayEpochDay = startMonday + 1,
            weekStartEpochDay = startMonday,
        )
        val monday = db.plannerDao().getOccurrencesBetween(startMonday, startMonday)
        assertTrue(monday.all { it.status == OccurrenceStatus.SKIPPED.name })
        assertEquals(0, db.microRoutineCheckinDao().count())
    }

    @Test
    fun acceptRetiresLeftoverUpperLowerRulesAndKeepsCompletedHistory() = runBlocking {
        val upper = routines.create(name = "Upper A", id = "routine-upper-a")
        seedStandaloneStrength(
            ruleId = "rule-upper-a",
            routineId = upper.id,
            weekday = 1,
            epochDay = startMonday,
            createdAtMs = 1_000L,
            status = OccurrenceStatus.SKIPPED.name,
        )
        seedStandaloneStrength(
            ruleId = "rule-upper-a-dup",
            routineId = upper.id,
            weekday = 1,
            epochDay = startMonday,
            createdAtMs = 1_001L,
            status = OccurrenceStatus.PLANNED.name,
        )
        seedStandaloneStrength(
            ruleId = "rule-lower-a",
            routineId = routines.create(name = "Lower A", id = "routine-lower-a").id,
            weekday = 2,
            epochDay = startMonday + 1,
            createdAtMs = 1_002L,
            status = OccurrenceStatus.PLANNED.name,
        )
        db.workoutDao().upsertSession(
            WorkoutSessionEntity(
                id = "session-upper-done",
                routineId = upper.id,
                routineName = "Upper A",
                date = 2_000L,
                notes = "",
                durationMinutes = 40,
                startedAt = 2_000L,
                finishedAt = 3_000L,
            ),
        )
        seedStandaloneStrength(
            ruleId = "rule-upper-b-done",
            routineId = routines.create(name = "Upper B", id = "routine-upper-b").id,
            weekday = 4,
            epochDay = startMonday + 3,
            createdAtMs = 1_003L,
            status = OccurrenceStatus.DONE.name,
            completedActivityId = "session-upper-done",
        )
        db.scheduleDao().upsert(
            ScheduleSlotEntity(
                id = "slot-upper-a",
                position = 0,
                routineId = upper.id,
                focusKind = null,
                anchorDay = 0,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
        )
        db.plannerDao().upsertRule(
            ScheduleRuleEntity(
                id = "rule-aux-golf",
                weekday = 6,
                hour = 9,
                minute = 0,
                modality = "STRENGTH",
                zonePolicy = "FOLLOW_DEVICE",
                fixedZoneId = null,
                routineId = null,
                templateId = ScheduleKind.aux("golf"),
                focusKind = null,
                reminderOffsetMinutes = 0,
                enabled = 1,
                createdAtMs = 1_004L,
                updatedAtMs = 1_004L,
            ),
        )

        val proposed = programs.proposeKinobody(startMonday, id = "cycle-clean")
        programs.accept(proposed.id, sessionLive = false)

        assertNull(db.plannerDao().getRule("rule-upper-a"))
        assertNull(db.plannerDao().getRule("rule-upper-a-dup"))
        assertNull(db.plannerDao().getRule("rule-lower-a"))
        assertTrue(db.plannerDao().getOccurrencesForRule("rule-upper-a").isEmpty())
        assertTrue(db.plannerDao().getOccurrencesForRule("rule-upper-a-dup").isEmpty())
        assertTrue(db.plannerDao().getOccurrencesForRule("rule-lower-a").isEmpty())
        val kept = db.plannerDao().getRule("rule-upper-b-done")
        assertNotNull(kept)
        assertEquals(0, kept!!.enabled)
        assertEquals(OccurrenceStatus.DONE.name, db.plannerDao().getOccurrencesForRule("rule-upper-b-done").single().status)
        assertEquals("session-upper-done", db.workoutDao().getSessionRow("session-upper-done")!!.id)
        assertNull(db.scheduleDao().getById("slot-upper-a"))
        assertEquals(1, db.plannerDao().getRule("rule-aux-golf")!!.enabled)
        assertTrue(db.plannerDao().getRules().any { KinobodyProgram.isProgramRule(it.id) })
    }

    @Test
    fun reconcileClearsAlreadyActiveLeftoversAndKeepsLaterAdHocWork() = runBlocking {
        val proposed = programs.proposeKinobody(startMonday, id = "cycle-live")
        programs.accept(proposed.id, sessionLive = false)
        val programCreated = db.plannerDao().getRules()
            .filter { KinobodyProgram.isProgramRule(it.id) }
            .minOf { it.createdAtMs }
        val upper = routines.create(name = "Upper A", id = "routine-upper-a")
        seedStandaloneStrength(
            ruleId = "rule-upper-a",
            routineId = upper.id,
            weekday = 1,
            epochDay = startMonday,
            createdAtMs = programCreated - 5_000L,
            status = OccurrenceStatus.PLANNED.name,
        )
        seedStandaloneStrength(
            ruleId = "rule-lower-b",
            routineId = routines.create(name = "Lower B", id = "routine-lower-b").id,
            weekday = 5,
            epochDay = startMonday + 4,
            createdAtMs = programCreated - 4_000L,
            status = OccurrenceStatus.SKIPPED.name,
        )
        val adHoc = routines.create(name = "Arms extra", id = "routine-arms-extra")
        seedStandaloneStrength(
            ruleId = "rule-arms-extra",
            routineId = adHoc.id,
            weekday = 2,
            epochDay = startMonday + 1,
            createdAtMs = programCreated + 5_000L,
            status = OccurrenceStatus.PLANNED.name,
        )

        assertTrue(programs.reconcileActiveStandaloneSchedule())
        programs.reconcileActiveStandaloneSchedule()

        assertNull(db.plannerDao().getRule("rule-upper-a"))
        assertNull(db.plannerDao().getRule("rule-lower-b"))
        assertTrue(db.plannerDao().getOccurrencesForRule("rule-upper-a").isEmpty())
        assertTrue(db.plannerDao().getOccurrencesForRule("rule-lower-b").isEmpty())
        assertEquals(1, db.plannerDao().getRule("rule-arms-extra")!!.enabled)
        assertEquals(1, db.plannerDao().getOccurrencesForRule("rule-arms-extra").size)
        assertTrue(db.plannerDao().getRules().any { KinobodyProgram.slotOf(it.id) == "strength" })
    }

    private suspend fun seedLegacyRoutine(
        routineId: String,
        name: String,
        lifts: List<KinobodyProgram.LiftSpec>,
    ) {
        routines.create(name = name, id = routineId)
        for (lift in lifts) {
            val exercise = exercises.getById(lift.exerciseId) ?: continue
            routines.addExercise(
                routineId = routineId,
                exercise = exercise,
                targetSets = lift.sets,
                targetReps = lift.reps,
                targetWeightKg = null,
                restSeconds = lift.restSeconds,
            )
        }
    }

    private suspend fun routineIds(routineId: String): List<String> =
        db.routineDao().getById(routineId)!!.items
            .sortedBy { it.item.sortOrder }
            .map { it.item.exerciseId }

    private suspend fun assertSeededKinobodyRoutinesMatchPlan() {
        assertEquals(
            KinobodyLongTermPlanSeed.WORKOUT_A.map { it.exerciseId },
            routineIds(KinobodyProgram.ROUTINE_A_ID),
        )
        assertEquals(
            KinobodyLongTermPlanSeed.WORKOUT_B.map { it.exerciseId },
            routineIds(KinobodyProgram.ROUTINE_B_ID),
        )
        val hang = db.routineDao().getById(KinobodyProgram.ROUTINE_A_ID)!!
            .items.single { it.item.exerciseId == "ex-dead-hang" }
        assertEquals(20, hang.item.targetSeconds)
        assertEquals(40, hang.item.targetSecondsMax)
        val copenhagen = db.routineDao().getById(KinobodyProgram.ROUTINE_B_ID)!!
            .items.single { it.item.exerciseId == "ex-copenhagen-plank-short-lever" }
        assertEquals(15, copenhagen.item.targetSeconds)
        assertEquals(30, copenhagen.item.targetSecondsMax)
    }

    private suspend fun seedProgramCardio(ruleId: String, epochDay: Long, status: String) {
        db.plannerDao().upsertRule(
            ScheduleRuleEntity(
                id = ruleId,
                weekday = 1,
                hour = 7,
                minute = 0,
                modality = "CARDIO",
                zonePolicy = "FOLLOW_DEVICE",
                fixedZoneId = null,
                routineId = null,
                templateId = ScheduleKind.cardio(CardioType.WALK),
                focusKind = null,
                reminderOffsetMinutes = 0,
                enabled = 0,
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L,
            ),
        )
        db.plannerDao().upsertOccurrence(
            ScheduleOccurrenceEntity(
                id = "occ-$ruleId-$epochDay",
                ruleId = ruleId,
                status = status,
                instantMs = 1_000L,
                zoneId = "UTC",
                offsetSeconds = 0,
                localEpochDay = epochDay,
                hour = 7,
                minute = 0,
                completedActivityId = null,
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L,
            ),
        )
    }

    private suspend fun seedStandaloneStrength(
        ruleId: String,
        routineId: String,
        weekday: Int,
        epochDay: Long,
        createdAtMs: Long,
        status: String,
        completedActivityId: String? = null,
    ) {
        db.plannerDao().upsertRule(
            ScheduleRuleEntity(
                id = ruleId,
                weekday = weekday,
                hour = 18,
                minute = 0,
                modality = "STRENGTH",
                zonePolicy = "FOLLOW_DEVICE",
                fixedZoneId = null,
                routineId = routineId,
                templateId = null,
                focusKind = null,
                reminderOffsetMinutes = 0,
                enabled = 1,
                createdAtMs = createdAtMs,
                updatedAtMs = createdAtMs,
            ),
        )
        db.plannerDao().upsertOccurrence(
            ScheduleOccurrenceEntity(
                id = "occ-$ruleId-$epochDay",
                ruleId = ruleId,
                status = status,
                instantMs = createdAtMs,
                zoneId = "UTC",
                offsetSeconds = 0,
                localEpochDay = epochDay,
                hour = 18,
                minute = 0,
                completedActivityId = completedActivityId,
                createdAtMs = createdAtMs,
                updatedAtMs = createdAtMs,
            ),
        )
    }
}

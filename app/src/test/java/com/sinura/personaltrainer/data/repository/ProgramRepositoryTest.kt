package com.sinura.personaltrainer.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.KinobodyLongTermPlanSeed
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.ProgramCycleStatus
import com.sinura.personaltrainer.domain.ProgramMissedWork
import com.sinura.personaltrainer.reminder.NoOpReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
        programs = ProgramRepository(db, routines, exercises)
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
        assertEquals(132, outcome.occurrenceCount)
        val occ = db.plannerDao().getAllOccurrences()
        assertEquals(132, occ.size)
        assertTrue(occ.all { it.status == OccurrenceStatus.PLANNED.name })
        val week1Monday = occ.filter { it.localEpochDay == startMonday }
        assertTrue(week1Monday.any { KinobodyProgram.slotOf(it.ruleId) == "strength" })
        assertTrue(week1Monday.any { KinobodyProgram.slotOf(it.ruleId) == "zone2" })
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
}

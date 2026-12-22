package com.sinura.personaltrainer.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.domain.GymDisplay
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
    private val startMonday = java.time.LocalDate.of(2026, 8, 17).toEpochDay()

    @Before
    fun setUp() {
        db = TemperDatabase.inMemoryBuilder(ApplicationProvider.getApplicationContext())
            .allowMainThreadQueries()
            .build()
        runBlocking { DbMaintenance(db).seedCatalog() }
        val planner = PlannerRepository(db, NoOpReminderScheduler())
        val routines = RoutineRepository(
            routineDao = db.routineDao(),
            database = db,
            planner = planner,
        )
        val exercises = ExerciseRepository(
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
}

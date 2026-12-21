package com.sinura.personaltrainer.data.repository

import androidx.room.withTransaction
import com.sinura.personaltrainer.data.backup.RestoreJournal
import com.sinura.personaltrainer.data.draft.CompletedNoteRecord
import com.sinura.personaltrainer.data.local.AppRoomDatabase
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.dao.WorkoutDao
import com.sinura.personaltrainer.data.local.entity.SessionExerciseEntity
import com.sinura.personaltrainer.data.local.entity.SetLogEntity
import com.sinura.personaltrainer.data.local.entity.WorkoutSessionEntity
import com.sinura.personaltrainer.data.mapper.toDomain
import com.sinura.personaltrainer.data.mapper.toExerciseSetEntry
import com.sinura.personaltrainer.data.mapper.toHistoryStills
import com.sinura.personaltrainer.data.mapper.toRecordSet
import com.sinura.personaltrainer.data.mapper.toSummary
import com.sinura.personaltrainer.data.local.dao.FinishedWorkingSetRow
import com.sinura.personaltrainer.data.local.dao.WorkingSetCountRow
import com.sinura.personaltrainer.data.local.entity.ExerciseRecordPriorsRow
import com.sinura.personaltrainer.data.local.entity.FinishedWorkContentRow
import com.sinura.personaltrainer.domain.RecordSet
import com.sinura.personaltrainer.data.local.entity.SessionSummaryRow
import com.sinura.personaltrainer.data.local.relation.SessionWithDetails
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.ExerciseHistoryBuilder
import com.sinura.personaltrainer.domain.ExerciseSessionSummary
import com.sinura.personaltrainer.domain.ExerciseSetEntry
import com.sinura.personaltrainer.domain.ExerciseSetRecord
import com.sinura.personaltrainer.domain.FinishedSessionEdits
import com.sinura.personaltrainer.domain.HistoryKind
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.LoadClass
import com.sinura.personaltrainer.domain.LoadType
import com.sinura.personaltrainer.domain.PersonalRecordKind
import com.sinura.personaltrainer.domain.PersonalRecords
import com.sinura.personaltrainer.domain.RecordsCalculator
import com.sinura.personaltrainer.domain.SessionSummary
import com.sinura.personaltrainer.domain.ProgressionAction
import com.sinura.personaltrainer.domain.ProgressionBasis
import com.sinura.personaltrainer.domain.ProgressionCalculator
import com.sinura.personaltrainer.domain.ProgressionHint
import com.sinura.personaltrainer.domain.GymScope
import com.sinura.personaltrainer.domain.HistoryScope
import com.sinura.personaltrainer.domain.OtherGymHint
import com.sinura.personaltrainer.domain.RepeatSessionPlan
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.RoutineExercise
import com.sinura.personaltrainer.domain.RpeModifier
import com.sinura.personaltrainer.domain.DataHealth
import com.sinura.personaltrainer.domain.DataHealthCopy
import com.sinura.personaltrainer.domain.SessionActivity
import com.sinura.personaltrainer.domain.SessionEditRules
import com.sinura.personaltrainer.logging.AppLog
import com.sinura.personaltrainer.domain.SetLogRules
import com.sinura.personaltrainer.domain.IdPort
import com.sinura.personaltrainer.domain.TimePort
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.WorkingSetCandidate
import com.sinura.personaltrainer.domain.WorkoutSession
import com.sinura.personaltrainer.domain.WorkoutSetSave
import com.sinura.personaltrainer.domain.WorkoutSetValues
import com.sinura.personaltrainer.domain.WorkoutSetSaveResolution
import kotlinx.coroutines.CancellationException
import com.sinura.personaltrainer.util.IdFactory
import com.sinura.personaltrainer.util.JvmTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

sealed interface RepeatOutcome {
    data class Started(val sessionId: String) : RepeatOutcome

    /** A session is already running; the caller offers to resume or discard it explicitly. */
    data class Blocked(val inProgressSessionId: String, val inProgressName: String?) :
        RepeatOutcome

    data class Failed(val message: String) : RepeatOutcome
}

/** Transactional answer to "start this exact thing", never a silent resume. */
sealed interface StartSessionOutcome {
    data class Started(val session: WorkoutSession) : StartSessionOutcome
    data class Blocked(val inProgress: WorkoutSession) : StartSessionOutcome
    data class Unavailable(val message: String) : StartSessionOutcome
}

class WorkoutRepository(
    private val database: AppRoomDatabase,
    private val workoutDao: WorkoutDao,
    private val dbMaintenance: DbMaintenance? = null,
    /**
     * True while a restore journal is in a phase that is about to replace Room. From
     * `room` on the training data is final and a start is allowed; see
     * [RestoreJournal.blocksStart].
     */
    private val restoreBlocksStart: () -> Boolean = { false },
    /**
     * The clock every write here stamps from, and the source of every id it mints.
     *
     * Defaulted in the data layer because naming [JvmTime] is this layer's job — `domain/`
     * used to carry the same default and so could not be compiled without the Android-backed
     * adapter behind it. Injected rather than called directly so a test can decide what "now"
     * is: fourteen sites in this file reached for `time.nowMillis()` and
     * `UUID.randomUUID()` on their own, which is why nothing about a logged set's stamp or a
     * session's id was reproducible.
     */
    private val time: TimePort = JvmTime,
    private val ids: IdPort = IdFactory.Uuid,
) {
    private val auxiliaryResolver = AuxiliaryRoutineResolver(database)

    /** JVM tests only: runs after [removeExerciseFromSession] commits, before its caller resumes. */
    internal var afterRemoveExerciseCommitForTest: (suspend () -> Unit)? = null
    /** Private draft fences precede destructive changes; no portable/schema contract changes. */
    internal var beforeWorkoutDestruction: suspend (String) -> Unit = {}

    /** Fired when a new strength session row is inserted (not when blocked by an in-progress one). */
    internal var onWorkoutSessionStarted: () -> Unit = {}
    private suspend fun fenceWorkoutDrafts() {
        kotlin.coroutines.coroutineContext[com.sinura.personaltrainer.workout.WorkoutMutationPermit]?.requireAllowed()
        beforeWorkoutDestruction("workout-change:${java.util.UUID.randomUUID()}")
    }
    private suspend fun <T> serialized(block: suspend () -> T): T =
        dbMaintenance?.withMaintenanceLock(block) ?: block()

    private fun refuseIfRestoreOpen(): StartSessionOutcome.Unavailable? =
        if (restoreBlocksStart()) {
            StartSessionOutcome.Unavailable(RestoreJournal.INTERRUPTED)
        } else {
            null
        }

    private suspend fun hasLiveActivity(): Boolean {
        val temper = database as? TemperDatabase ?: return false
        return temper.activityDao().getLive() != null
    }

    private suspend fun refuseIfOtherLive(): StartSessionOutcome.Unavailable? =
        if (hasLiveActivity()) {
            StartSessionOutcome.Unavailable("One live activity at a time.")
        } else {
            null
        }
    fun observeHistoryHealth(): Flow<DataHealth<List<WorkoutSession>>> =
        workoutDao.observeFinishedSessions().map { list -> list.map { it.toDomain() } }
            .observeHealth("workout history")

    fun observeHistory(): Flow<List<WorkoutSession>> =
        observeHistoryHealth().presentValues()

    /**
     * Light history rows. [SessionSummary.localEpochDay] is derived from
     * [SessionSummary.date] in the device default zone at read time. That is
     * the documented leftover until a freeze-legal ADR-011 column exists on
     * `workout_sessions`. Do not "fix" it by switching to [SessionSummary.finishedAt].
     *
     * Gated on the exact typed finished-work read token:
     * logging a set on an in-progress session must not re-aggregate every
     * finished session.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSessionSummaries(): Flow<List<SessionSummary>> =
        observeFinishedWorkRevision()
            .distinctUntilChanged()
            .mapLatest {
                val stills = workoutDao.sessionStills().toHistoryStills()
                workoutDao.sessionSummaries().map { row ->
                    row.toDomainSummary(stills[row.id].orEmpty())
                }
            }

    /**
     * The only way out of the summaries read. The raw flow throws whatever Room throws, and a
     * collector with nowhere to put that closes the app (audit DB-1); Home takes
     * `presentValues()` of this, History reads its health.
     */
    fun observeSessionSummariesHealth(): Flow<DataHealth<List<SessionSummary>>> =
        observeSessionSummaries().observeHealth("workout history")

    fun observeLastLogged(): Flow<Map<String, Long>> =
        workoutDao.observeLastLogged().map { rows ->
            rows.associate { it.exerciseId to it.lastLoggedAt }
        }

    /**
     * Recency for insights: finished sessions only, gated so a live set does
     * not re-aggregate every lift. The picker keeps [observeLastLogged].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeFinishedLastLoggedHealth(): Flow<DataHealth<Map<String, Long>>> =
        observeFinishedWorkRevision()
            .distinctUntilChanged()
            .mapLatest {
                workoutDao.finishedLastLogged().associate { it.exerciseId to it.lastLoggedAt }
            }
            .distinctUntilChanged()
            .observeHealth("when each lift was last logged")

    fun observeFinishedLastLogged(): Flow<Map<String, Long>> =
        observeFinishedLastLoggedHealth().presentValues()

    fun observeBestWorkingWeights(): Flow<Map<String, Double>> =
        workoutDao.observeBestWorkingWeights().map { rows ->
            rows.associate { it.exerciseId to it.bestKg }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeFinishedSinceHealth(minDateMs: Long): Flow<DataHealth<List<WorkoutSession>>> =
        observeFinishedWorkRevision()
            .distinctUntilChanged()
            .mapLatest {
                workoutDao.getFinishedSessionsSince(minDateMs).map { it.toDomain() }
            }
            .observeHealth("recent finished workouts")

    fun observeFinishedSince(minDateMs: Long): Flow<List<WorkoutSession>> =
        observeFinishedSinceHealth(minDateMs).presentValues()

    suspend fun sessionsBetween(minDateMs: Long, maxDateMs: Long): List<WorkoutSession> =
        workoutDao.getFinishedSessionsBetween(minDateMs, maxDateMs).map { it.toDomain() }

    /**
     * The finished-work fingerprint as an opaque revision token.
     *
     * Hashes raw typed session, set, planned-lift and referenced catalog fields. Restore
     * can replace individual weights while preserving every ID, date, count and total,
     * so aggregate sums cannot identify the contents. Live sessions are excluded by the
     * DAO; logging a live set still does not reread all finished session graphs.
     *
     * A string rather than the entity so callers outside the data layer do not learn the
     * fingerprint's shape; equality is the whole contract.
     */
    private fun observeFinishedWorkRevision(): Flow<String> =
        workoutDao.observeFinishedWorkContents()
            .map { rows -> rows.revisionToken() }
            .distinctUntilChanged()

    /** The only way out of the revision read, as for the summaries (audit DB-1, UI-17). */
    fun observeFinishedWorkRevisionHealth(): Flow<DataHealth<String>> =
        observeFinishedWorkRevision().observeHealth("the finished-work revision")

    /**
     * Every finished working set with its lift's name and class, for the lifetime records
     * list. Gated on the same fingerprint, so a live set does not re-read the whole log; a
     * renamed lift and restored values move the same typed content token.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecordSetsHealth(): Flow<DataHealth<List<RecordSet>>> =
        observeFinishedWorkRevision()
            .distinctUntilChanged()
            .mapLatest {
                workoutDao.finishedWorkingSetRecords()
                    .filterNot { row ->
                        auxiliaryResolver.excludeFromAuxiliaryVolume(
                            row.sessionRoutineId,
                            row.sessionRoutineName,
                        )
                    }
                    .mapNotNull { it.toRecordSet() }
            }
            .observeHealth("standing records")

    private fun List<FinishedWorkContentRow>.revisionToken(): String {
        val digest = ReadContentRevision()
        digest.part(size)
        forEach { row ->
            with(digest) {
                part(row.session.id)
                part(row.session.routineId)
                part(row.session.routineName)
                part(row.session.date)
                part(row.session.notes)
                part(row.session.durationMinutes)
                part(row.session.startedAt)
                part(row.session.finishedAt)
                part(row.set != null)
                row.set?.let { set ->
                    part(set.id)
                    part(set.sessionId)
                    part(set.exerciseId)
                    part(set.setNumber)
                    part(set.weightKg)
                    part(set.reps)
                    part(set.rpe)
                    part(set.isWarmup)
                    part(set.completedAt)
                    part(set.durationSeconds)
                }
                part(row.slot != null)
                row.slot?.let { slot ->
                    part(slot.id)
                    part(slot.sessionId)
                    part(slot.exerciseId)
                    part(slot.sortOrder)
                    part(slot.targetSets)
                    part(slot.targetReps)
                    part(slot.targetWeightKg)
                    part(slot.restSeconds)
                    part(slot.targetSeconds)
                    part(slot.targetSecondsMax)
                }
                part(row.exercise != null)
                row.exercise?.let { exercise ->
                    part(exercise.id)
                    part(exercise.name)
                    part(exercise.muscleGroup)
                    part(exercise.notes)
                    part(exercise.isCustom)
                    part(exercise.equipment)
                    part(exercise.loadType)
                    part(exercise.movementKey)
                    part(exercise.imageKey)
                    part(exercise.nameKey)
                    part(exercise.updatedAtMs)
                }
            }
        }
        return digest.token()
    }

    fun observeSession(id: String): Flow<WorkoutSession?> =
        workoutDao.observeSession(id).map { it?.toDomain() }
            .observeHealth("the active session")
            .presentValues()

    /**
     * The session row as [DataHealth], so session detail can tell a thrown
     * read from a row that is not there. [observeSession] still swallows
     * [DataHealth.Unavailable] for callers that only want present values.
     */
    fun observeSessionHealth(id: String): Flow<DataHealth<WorkoutSession?>> =
        workoutDao.observeSession(id).map { it?.toDomain() }
            .observeHealth("this session")

    fun observeInProgressHealth(): Flow<DataHealth<WorkoutSession?>> =
        workoutDao.observeInProgressSession().map { it?.toSummary() }
            .observeHealth("the in-progress session")

    fun observeInProgress(): Flow<WorkoutSession?> = observeInProgressHealth().presentValues()

    suspend fun getInProgress(): WorkoutSession? =
        workoutDao.getInProgressSession()?.toSummary()

    /** Live set counters for the session bar; degrades to zeroes rather than throwing. */
    fun observeSessionActivity(sessionId: String): Flow<SessionActivity> =
        workoutDao.observeSessionActivity(sessionId)
            .map { SessionActivity(it.totalSets, it.workingSets, it.lastCompletedAt) }
            .observeHealth("session activity")
            .presentValues()

    suspend fun getSession(id: String): WorkoutSession? = workoutDao.getSession(id)?.toDomain()

    suspend fun startRoutine(routine: Routine, gymId: String): WorkoutSession =
        when (val outcome = startRoutineSafely(routine, gymId)) {
            is StartSessionOutcome.Started -> outcome.session
            is StartSessionOutcome.Blocked -> outcome.inProgress
            is StartSessionOutcome.Unavailable -> error(outcome.message)
        }

    suspend fun startRoutineSafely(routine: Routine, gymId: String): StartSessionOutcome {
        return startRoutineAt(routine, gymId)
    }

    /** Warm-up and stretch packs are not strength starts and do not name a gym. */
    internal suspend fun startUngymedRoutine(routine: Routine): StartSessionOutcome =
        startRoutineAt(routine, gymId = null)

    private suspend fun startRoutineAt(routine: Routine, gymId: String?): StartSessionOutcome {
        return try {
            serialized {
            refuseIfRestoreOpen()?.let { return@serialized it }
            refuseIfOtherLive()?.let { return@serialized it }
            val now = time.nowMillis()
            val session = WorkoutSessionEntity(
                id = ids.newId(),
                routineId = routine.id,
                routineName = routine.name,
                date = now,
                notes = "",
                durationMinutes = 0,
                startedAt = now,
                finishedAt = null,
                gymId = gymId,
            )
            val exercises = routine.exercises.mapIndexed { index, item ->
                SessionExerciseEntity(
                    id = ids.newId(),
                    sessionId = session.id,
                    exerciseId = item.exercise.id,
                    sortOrder = index,
                    targetSets = item.targetSets,
                    targetReps = item.targetReps,
                    targetWeightKg = GymScope.targetWeightFor(
                        equipment = item.exercise.equipment,
                        routineKg = item.targetWeightKg,
                        sameGymAsSource = false,
                        sourceKg = null,
                    ),
                    restSeconds = item.restSeconds,
                    targetSeconds = item.targetSeconds,
                    targetSecondsMax = item.targetSecondsMax,
                )
            }
            startInserted(session, exercises)
            }
        } catch (thrown: kotlinx.coroutines.CancellationException) {
            throw thrown
        } catch (thrown: Exception) {
            AppLog.e(TAG, "startRoutineSafely failed closed", thrown)
            StartSessionOutcome.Unavailable(DataHealthCopy.START_UNAVAILABLE)
        }
    }

    private suspend fun materializeStart(result: SessionInsert): StartSessionOutcome {
        val loaded = workoutDao.getSession(result.sessionId)?.toDomain()
            ?: error("Could not start that workout.")
        return if (result.inserted) {
            StartSessionOutcome.Started(loaded)
        } else {
            StartSessionOutcome.Blocked(loaded)
        }
    }

    suspend fun startFreeWorkout(focusTitle: String? = null, gymId: String): WorkoutSession =
        when (val outcome = startFreeWorkoutSafely(focusTitle, gymId)) {
            is StartSessionOutcome.Started -> outcome.session
            is StartSessionOutcome.Blocked -> outcome.inProgress
            is StartSessionOutcome.Unavailable -> error(outcome.message)
        }

    internal suspend fun startUnassignedFree(focusTitle: String? = null): StartSessionOutcome =
        insertFreeWorkout(focusTitle, gymId = null)

    suspend fun startFreeWorkoutSafely(focusTitle: String? = null, gymId: String): StartSessionOutcome =
        insertFreeWorkout(focusTitle, gymId)

    private suspend fun insertFreeWorkout(focusTitle: String?, gymId: String?): StartSessionOutcome {
        return try {
            serialized {
            refuseIfRestoreOpen()?.let { return@serialized it }
            refuseIfOtherLive()?.let { return@serialized it }
            val now = time.nowMillis()
            val focus = focusTitle?.trim().orEmpty()
            val session = WorkoutSessionEntity(
                id = ids.newId(),
                routineId = null,
                routineName = focus.ifBlank { "Free workout" },
                date = now,
                notes = if (focus.isBlank()) "" else "Suggested focus: $focus",
                durationMinutes = 0,
                startedAt = now,
                finishedAt = null,
                gymId = gymId,
            )
            startInserted(session, emptyList())
            }
        } catch (thrown: kotlinx.coroutines.CancellationException) {
            throw thrown
        } catch (thrown: Exception) {
            AppLog.e(TAG, "startFreeWorkoutSafely failed closed", thrown)
            StartSessionOutcome.Unavailable(DataHealthCopy.START_UNAVAILABLE)
        }
    }

    /**
     * Starts a new session shaped like a finished one.
     *
     * Routed through the same single-in-progress transaction as every other start, and it
     * reports [RepeatOutcome.Blocked] rather than quietly handing back the session that is
     * already running — silently resuming a different workout than the one tapped is the
     * behaviour this app is trying to get rid of.
     */
    suspend fun repeatSession(sourceSessionId: String, gymId: String): RepeatOutcome {
        val source = workoutDao.getSession(sourceSessionId)?.toDomain()
            ?: return RepeatOutcome.Failed("That session is no longer available.")
        if (!source.isFinished) {
            return RepeatOutcome.Failed("That session is still in progress.")
        }

        val now = time.nowMillis()
        val newId = ids.newId()
        val session = WorkoutSessionEntity(
            id = newId,
            // Never carry a dangling foreign key: the routine may have been deleted since.
            routineId = source.routineId?.takeIf { routineExists(it) },
            routineName = source.routineName,
            date = now,
            notes = "",
            durationMinutes = 0,
            startedAt = now,
            finishedAt = null,
            gymId = gymId,
        )
        val sameGym = gymId != null && gymId == source.gymId
        val plannedById = source.exercises.associateBy { it.exercise.id }
        val exercises = RepeatSessionPlan.from(source).mapIndexed { index, item ->
            val exercise = plannedById[item.exerciseId]?.exercise
            val sourceKg = source.sets
                .filter { it.exerciseId == item.exerciseId && !it.isWarmup }
                .maxByOrNull { it.completedAt }
                ?.weightKg
            SessionExerciseEntity(
                id = ids.newId(),
                sessionId = newId,
                exerciseId = item.exerciseId,
                sortOrder = index,
                targetSets = item.targetSets,
                targetReps = item.targetReps,
                targetWeightKg = exercise?.let { ex ->
                    GymScope.targetWeightFor(
                        equipment = ex.equipment,
                        routineKg = null,
                        sameGymAsSource = sameGym,
                        sourceKg = sourceKg,
                    )
                },
                restSeconds = item.restSeconds,
                targetSeconds = item.targetSeconds,
                targetSecondsMax = item.targetSecondsMax,
            )
        }

        val inserted = serialized {
            if (restoreBlocksStart()) null
            else insertSessionIfIdle(session, exercises)
        } ?: return RepeatOutcome.Failed(
            if (restoreBlocksStart()) RestoreJournal.INTERRUPTED
            else "One live activity at a time.",
        )
        if (!inserted.inserted) {
            val running = workoutDao.getSessionRow(inserted.sessionId)
            return RepeatOutcome.Blocked(inserted.sessionId, running?.routineName)
        }
        return RepeatOutcome.Started(newId)
    }

    private suspend fun routineExists(routineId: String): Boolean =
        database.routineDao().getById(routineId) != null

    private suspend fun insertSessionIfIdle(
        session: WorkoutSessionEntity,
        exercises: List<SessionExerciseEntity>,
    ): SessionInsert? {
        val insert = database.withTransaction {
            workoutDao.getInProgressSession()?.id?.let {
                return@withTransaction SessionInsert(it, inserted = false)
            }
            if (hasLiveActivity()) return@withTransaction null
            workoutDao.upsertSession(session)
            if (exercises.isNotEmpty()) {
                workoutDao.insertSessionExercises(exercises)
            }
            SessionInsert(session.id, inserted = true)
        }
        if (insert?.inserted == true) onWorkoutSessionStarted()
        return insert
    }

    private suspend fun startInserted(
        session: WorkoutSessionEntity,
        exercises: List<SessionExerciseEntity>,
    ): StartSessionOutcome {
        val insert = insertSessionIfIdle(session, exercises)
            ?: return StartSessionOutcome.Unavailable("One live activity at a time.")
        return materializeStart(insert)
    }

    private data class SessionInsert(val sessionId: String, val inserted: Boolean)

    /**
     * Adds a lift to a live session with targets suited to it.
     *
     * The defaults are gone on purpose. `targetSets = 3, targetReps = 5` as parameter defaults
     * meant every caller that omitted them silently got a barbell scheme, including the ones
     * adding a cable fly — and a default is invisible at the call site, so nobody saw it happen.
     * The caller now names what it wants, and [AddDefaults] is where "what it wants" is decided.
     */
    suspend fun addExerciseToSession(
        sessionId: String,
        exercise: Exercise,
        targetSets: Int,
        targetReps: Int,
        targetWeightKg: Double?,
        restSeconds: Int,
        targetSeconds: Int? = null,
        targetSecondsMax: Int? = null,
    ) {
        database.withTransaction {
            val current = workoutDao.getSession(sessionId) ?: return@withTransaction
            if (current.session.finishedAt != null) return@withTransaction
            if (current.exercises.any { it.exercise.id == exercise.id }) return@withTransaction
            val nextOrder = workoutDao.maxSessionExerciseOrder(sessionId) + 1
            val hold = HoldWork.isHold(exercise)
            workoutDao.upsertSessionExercise(
                SessionExerciseEntity(
                    id = ids.newId(),
                    sessionId = sessionId,
                    exerciseId = exercise.id,
                    sortOrder = nextOrder,
                    targetSets = targetSets.coerceAtLeast(1),
                    targetReps = if (hold) HoldWork.HOLD_REPS_PLACEHOLDER else targetReps.coerceAtLeast(1),
                    targetWeightKg = targetWeightKg?.takeIf { it > 0.0 },
                    restSeconds = restSeconds.coerceAtLeast(0),
                    targetSeconds = if (hold) HoldWork.countdownSeconds(targetSeconds) else null,
                    targetSecondsMax = if (hold) targetSecondsMax else null,
                ),
            )
        }
    }

    /**
     * Takes a lift out of a live session, provided nothing has been logged against it.
     *
     * Returns the row that left so the caller can offer Undo for ~6s. The
     * guards are in [SessionEditRules], and the check and the delete run in
     * one transaction so a set cannot land between them.
     */
    suspend fun removeExerciseFromSession(sessionId: String, itemId: String): RemovedLift = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        return@serialized database.withTransaction {
            val current = workoutDao.getSession(sessionId) ?: error(SessionEditRules.ITEM_MISSING)
            val row = current.exercises.firstOrNull { it.item.id == itemId }
            val refusal = SessionEditRules.refusalForRemove(
                sessionFinished = current.session.finishedAt != null,
                itemExists = row != null,
                loggedSetCount = current.sets.count { it.set.exerciseId == row?.item?.exerciseId },
            )
            if (refusal != null) error(refusal)
            val existing = row!!.item
            val name = row.exercise.name
            workoutDao.deleteSessionExercise(itemId)
            RemovedLift(item = existing, name = name)
        }.also { afterRemoveExerciseCommitForTest?.invoke() }
    }

    /**
     * Puts a removed lift back with the same id and sort order.
     *
     * No-ops if the session has since finished or gone, if this row is
     * already there, or if that lift is already on the session under a
     * new row (the lifter added it again during the undo window).
     */
    suspend fun restoreExerciseToSession(removed: RemovedLift) = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        database.withTransaction {
            val current = workoutDao.getSession(removed.item.sessionId) ?: return@withTransaction
            if (current.session.finishedAt != null) return@withTransaction
            if (current.exercises.any { it.item.id == removed.item.id }) return@withTransaction
            if (current.exercises.any { it.item.exerciseId == removed.item.exerciseId }) {
                return@withTransaction
            }
            workoutDao.upsertSessionExercise(removed.item)
        }
    }

    /**
     * Exchanges one lift for another in the same position.
     *
     * The plan travels and the log does not: sortOrder, target sets, target reps and rest all
     * carry over so the session keeps its shape, while `targetWeightKg` is dropped because a
     * weight chosen for a different lift is meaningless on this one — the progression prefill
     * will suggest a real number instead.
     */
    suspend fun swapExerciseInSession(sessionId: String, itemId: String, replacement: Exercise) = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        database.withTransaction {
            val current = workoutDao.getSession(sessionId) ?: error(SessionEditRules.ITEM_MISSING)
            val item = current.exercises.firstOrNull { it.item.id == itemId }
            val refusal = SessionEditRules.refusalForSwap(
                sessionFinished = current.session.finishedAt != null,
                itemExists = item != null,
                loggedSetCount = current.sets.count { it.set.exerciseId == item?.item?.exerciseId },
                replacementAlreadyPresent = current.exercises.any {
                    it.item.exerciseId == replacement.id
                },
            )
            if (refusal != null) error(refusal)
            val existing = item!!.item
            workoutDao.deleteSessionExercise(itemId)
            workoutDao.upsertSessionExercise(
                SessionExerciseEntity(
                    id = ids.newId(),
                    sessionId = sessionId,
                    exerciseId = replacement.id,
                    sortOrder = existing.sortOrder,
                    targetSets = existing.targetSets,
                    targetReps = if (HoldWork.isHold(replacement)) {
                        HoldWork.HOLD_REPS_PLACEHOLDER
                    } else {
                        existing.targetReps
                    },
                    targetWeightKg = null,
                    restSeconds = existing.restSeconds,
                    targetSeconds = if (HoldWork.isHold(replacement)) {
                        existing.targetSeconds ?: HoldWork.DEFAULT_SECONDS
                    } else {
                        null
                    },
                    targetSecondsMax = if (HoldWork.isHold(replacement)) existing.targetSecondsMax else null,
                ),
            )
        }
    }

    /** Prepare only; the owning private checkpoint must admit this command before commit. */
    internal suspend fun preparePickerSwap(sessionId: String, itemId: String, replacement: Exercise,
        resultId: String): WorkoutPickerSwap = serialized {
        preparePickerSwapLocked(sessionId, itemId, replacement, resultId)
    }

    /** Caller already owns DbMaintenance; never acquire the non-reentrant coordinator twice. */
    internal suspend fun preparePickerSwapLocked(sessionId: String, itemId: String, replacement: Exercise,
        resultId: String): WorkoutPickerSwap {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        return database.withTransaction {
            val current = workoutDao.getSession(sessionId) ?: error(SessionEditRules.ITEM_MISSING)
            val before = current.exercises.firstOrNull { it.item.id == itemId }?.item ?: error(SessionEditRules.ITEM_MISSING)
            val actual = database.exerciseDao().getById(replacement.id) ?: error("The replacement lift is no longer available.")
            val load = LoadType.fromStorage(actual.loadType)
            val isHold = HoldWork.isHold(actual.id, actual.name, actual.movementKey)
            check(load == replacement.loadType && isHold == HoldWork.isHold(replacement)) { "The replacement lift changed." }
            val command = WorkoutPickerSwap(sessionStartedAt = current.session.startedAt, before = before,
                after = pickerSwapReplacement(before, resultId, replacement.id, isHold), replacementLoadType = load,
                replacementIsHold = isHold)
            command.validate()
            check(inspectPickerSwapLocked(command) == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED) {
                "This swap is no longer available."
            }
            command
        }
    }

    internal suspend fun inspectPickerSwap(command: WorkoutPickerSwap): com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome =
        database.withTransaction { inspectPickerSwapLocked(command) }

    private suspend fun inspectPickerSwapLocked(command: WorkoutPickerSwap): com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome {
        command.validate()
        val current = workoutDao.getSession(command.before.sessionId)
            ?: return com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.CONFLICT
        if (current.session.startedAt != command.sessionStartedAt) return com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.CONFLICT
        val source = current.exercises.firstOrNull { it.item.id == command.before.id }?.item
        val saved = current.exercises.firstOrNull { it.item.id == command.after.id }?.item
        if (source == null && saved == command.after) return com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.EXACT_SAVED
        if (source != command.before || saved != null) return com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.CONFLICT
        val foreignIdentity = database.query("SELECT id FROM session_exercises WHERE id = ?", arrayOf(command.after.id)).use { it.moveToFirst() }
        val replacement = database.exerciseDao().getById(command.after.exerciseId)
        val load = replacement?.loadType?.let(LoadType::fromStorage)
        val isHold = replacement?.let { HoldWork.isHold(it.id, it.name, it.movementKey) }
        val refusal = SessionEditRules.refusalForSwap(sessionFinished = current.session.finishedAt != null,
            itemExists = true, loggedSetCount = current.sets.count { it.set.exerciseId == command.before.exerciseId },
            replacementAlreadyPresent = current.exercises.any { it.item.exerciseId == command.after.exerciseId })
        return if (foreignIdentity || load != command.replacementLoadType || isHold != command.replacementIsHold || refusal != null)
            com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.CONFLICT
        else com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED
    }

    internal suspend fun commitPickerSwap(command: WorkoutPickerSwap, canCommit: () -> Boolean): SessionExerciseEntity = serialized {
        commitPickerSwapLocked(command, canCommit)
    }

    /** Caller already owns DbMaintenance. Admission is rechecked in the Room transaction. */
    internal suspend fun commitPickerSwapLocked(command: WorkoutPickerSwap, canCommit: () -> Boolean): SessionExerciseEntity {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        val prior = inspectPickerSwap(command)
        if (prior == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.EXACT_SAVED) return command.after
        check(prior == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED && canCommit()) { "This swap needs checking." }
        fenceWorkoutDrafts()
        return database.withTransaction {
            val checked = inspectPickerSwapLocked(command)
            if (checked == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.EXACT_SAVED) return@withTransaction command.after
            check(checked == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED && canCommit()) { "This swap needs checking." }
            workoutDao.deleteSessionExercise(command.before.id)
            workoutDao.upsertSessionExercise(command.after)
            command.after
        }
    }

    suspend fun logSet(
        sessionId: String,
        exerciseId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
        durationSeconds: Int? = null,
    ): LoggedSet {
        val saved = saveSet(WorkoutSetSave(
            sessionId = sessionId,
            exerciseId = exerciseId,
            setId = ids.newId(),
            completedAt = time.nowMillis(),
            values = WorkoutSetValues(weightKg, reps, rpe, isWarmup, durationSeconds),
        ), requireExerciseMembership = false)
        return LoggedSet(setId = saved.row.id, records = saved.records)
    }

    /**
     * The existing primary key is the operation identity. Count, ownership check,
     * insert/edit and ordinal calculation share a transaction. A repeated command
     * acknowledges its row; equal values with a different ID remain a new set.
     */
    suspend fun saveSet(command: WorkoutSetSave): SavedWorkoutSet =
        saveSet(command, requireExerciseMembership = true)

    // The legacy importer/fixture facade also supports historical sets without a plan row.
    // Interactive pending commands require the selected lift to remain in the live session.
    private suspend fun saveSet(command: WorkoutSetSave, requireExerciseMembership: Boolean): SavedWorkoutSet {
        val saved = database.withTransaction {
            val existing = workoutDao.getSet(command.setId)
            val current = workoutDao.getSession(command.sessionId)
                ?: error("This workout is no longer available.")
            if (existing != null && matchesSavedCommand(existing, command, current)) {
                return@withTransaction savedResult(existing, current, alreadySaved = true)
            }
            if (existing != null && (!command.editing || !matchesOriginal(existing, command))) {
                throw SetSaveConflict()
            }
            if (command.editing && existing == null) throw SetSaveConflict()
            if (existing == null && requireExerciseMembership &&
                current.exercises.none { it.exercise.id == command.exerciseId }
            ) throw SetSaveConflict()
            if (!command.editing && current.session.finishedAt != null) {
                error("This workout is already finished.")
            }
            val values = command.values
            val hold = current.exercises.any {
                it.exercise.id == command.exerciseId &&
                    HoldWork.isHold(it.exercise.id, it.exercise.name, it.exercise.movementKey)
            }
            val duration = values.durationSeconds?.takeIf { it > 0 }
                ?: existing?.durationSeconds
            val load = liftLoadOf(current, command.exerciseId)
            SetLogRules.validate(
                weightKg = values.weightKg,
                reps = values.reps,
                isWarmup = values.isWarmup,
                loadType = load.loadType,
                durationSeconds = duration,
                isHold = hold,
                equipment = load.equipment,
                movementKey = load.movementKey,
            )?.let { error(it) }
            val row = SetLogEntity(
                id = command.setId,
                sessionId = command.sessionId,
                exerciseId = command.exerciseId,
                setNumber = existing?.setNumber
                    ?: (current.sets.count { it.set.exerciseId == command.exerciseId } + 1),
                weightKg = values.weightKg,
                reps = if (hold) 0 else values.reps,
                rpe = values.rpe,
                isWarmup = values.isWarmup,
                completedAt = existing?.completedAt ?: command.completedAt,
                durationSeconds = duration,
            )
            if (existing == null) workoutDao.insertSet(row) else workoutDao.updateSet(row)
            savedResult(row, current, alreadySaved = false)
        }
        // Enrichment is not persistence. A failed record query after commit must
        // never turn a durable set into a failed save or invite a second insert.
        val row = saved.row
        val records = if (saved.alreadySaved || command.editing || row.isWarmup || row.reps < 1) {
            emptySet()
        } else {
            try {
                recordsBrokenBy(
                    exerciseId = row.exerciseId,
                    sessionId = row.sessionId,
                    weightKg = row.weightKg,
                    reps = row.reps,
                    completedAt = row.completedAt,
                    setNumber = row.setNumber,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLog.w("PT/WorkoutRepo", "Set saved; record feedback could not be read", failure)
                emptySet()
            }
        }
        return saved.copy(records = records)
    }

    /**
     * The saved set as [saveSet] will see it, for an edit about to be opened.
     *
     * An edit carries the values it found, and [matchesOriginal] compares them against the
     * row. A caller that reads its original from an observed session instead is reading a
     * Flow's cached copy, which can still be a revision behind its own write: correct a set
     * and immediately correct it again, and the second command carries the values from before
     * the first, so a save that should land is refused as a conflict it is not. The row is the
     * only source that cannot disagree with the check.
     */
    suspend fun editableSet(sessionId: String, setId: String): WorkoutSetSave? {
        val row = workoutDao.getSet(setId)?.takeIf { it.sessionId == sessionId } ?: return null
        return WorkoutSetSave(
            sessionId = row.sessionId,
            exerciseId = row.exerciseId,
            setId = row.id,
            completedAt = row.completedAt,
            values = valuesOf(row),
        )
    }

    /** A read error propagates; it must not be interpreted as an absent set. */
    suspend fun inspectSetSave(command: WorkoutSetSave): WorkoutSetSaveResolution = database.withTransaction {
        val existing = workoutDao.getSet(command.setId)
        val current = workoutDao.getSession(command.sessionId)
        if (existing != null) {
            if (matchesSavedCommand(existing, command, current)) return@withTransaction WorkoutSetSaveResolution.SAVED
            return@withTransaction if (command.editing && matchesOriginal(existing, command)) {
                WorkoutSetSaveResolution.UNSAVED
            } else {
                WorkoutSetSaveResolution.CONFLICT
            }
        }
        if (command.editing || current == null || current.session.finishedAt != null ||
            current.exercises.none { it.exercise.id == command.exerciseId }
        ) {
            WorkoutSetSaveResolution.CONFLICT
        } else {
            WorkoutSetSaveResolution.UNSAVED
        }
    }

    /** Read-only acknowledgement. A known accepted command can never recreate a deleted row. */
    internal suspend fun acknowledgeSavedSet(command: WorkoutSetSave): SavedWorkoutSet = database.withTransaction {
        val current = workoutDao.getSession(command.sessionId) ?: throw SetSaveConflict()
        val row = workoutDao.getSet(command.setId) ?: throw SetSaveConflict()
        if (!matchesSavedCommand(row, command, current)) throw SetSaveConflict()
        savedResult(row, current, alreadySaved = true)
    }

    private fun matchesSavedCommand(row: SetLogEntity, command: WorkoutSetSave, current: SessionWithDetails?): Boolean {
        val hold = current?.exercises?.any {
            it.exercise.id == command.exerciseId &&
                HoldWork.isHold(it.exercise.id, it.exercise.name, it.exercise.movementKey)
        } == true
        val storedValues = command.values.copy(
            reps = if (hold) 0 else command.values.reps,
            durationSeconds = command.values.durationSeconds?.takeIf { it > 0 }
                ?: row.durationSeconds.takeIf { command.editing },
        )
        return row.sessionId == command.sessionId && row.exerciseId == command.exerciseId &&
            row.completedAt == command.completedAt && valuesOf(row) == storedValues
    }

    private fun matchesOriginal(row: SetLogEntity, command: WorkoutSetSave): Boolean =
        row.sessionId == command.sessionId && row.exerciseId == command.exerciseId &&
            row.completedAt == command.completedAt && valuesOf(row) == command.original

    private fun valuesOf(row: SetLogEntity) = WorkoutSetValues(
        weightKg = row.weightKg, reps = row.reps, rpe = row.rpe,
        isWarmup = row.isWarmup, durationSeconds = row.durationSeconds,
    )

    private fun savedResult(
        row: SetLogEntity,
        current: SessionWithDetails,
        alreadySaved: Boolean,
    ): SavedWorkoutSet {
        val preceding = current.sets.map { it.set }.filter {
            it.exerciseId == row.exerciseId && it.id != row.id && it.setNumber < row.setNumber
        }
        return SavedWorkoutSet(
            row = row,
            workingOrdinal = preceding.count { !it.isWarmup } + if (row.isWarmup) 0 else 1,
            warmupOrdinal = preceding.count { it.isWarmup } + if (row.isWarmup) 1 else 0,
            targetSets = current.exercises.firstOrNull { it.exercise.id == row.exerciseId }?.item?.targetSets ?: 0,
            alreadySaved = alreadySaved,
        )
    }

    data class SavedWorkoutSet(
        val row: SetLogEntity,
        val workingOrdinal: Int,
        val warmupOrdinal: Int,
        val targetSets: Int,
        val alreadySaved: Boolean,
        val records: Set<PersonalRecordKind> = emptySet(),
    )

    class SetSaveConflict : IllegalStateException("This set changed or was removed. Review your saved sets before continuing.")

    /** History retries use the same identity and original values as their first Save tap. */
    internal suspend fun saveFinishedSet(command: WorkoutSetSave): SavedWorkoutSet = serialized { saveFinishedSetLocked(command) }

    /** Internal private-draft adapter already holds the same maintenance lock. */
    internal suspend fun saveFinishedSetLocked(command: WorkoutSetSave): SavedWorkoutSet {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        return database.withTransaction {
        val current = workoutDao.getSession(command.sessionId) ?: throw SetSaveConflict()
        if (current.session.finishedAt == null) throw SetSaveConflict()
        val existing = workoutDao.getSet(command.setId)
        val values = finishedSaveValues(command, current)
        // An untouched accepted historical row is not permission to bypass the
        // editor's current recording rules (for example zero loaded working weight).
        finishedSaveViolation(command, values, current)?.let { error(it) }
        if (existing != null && matchesFinishedSave(existing, command, values)) {
            return@withTransaction savedResult(existing, current, alreadySaved = true)
        }
        if (command.editing) {
            if (existing == null || !matchesOriginal(existing, command)) throw SetSaveConflict()
            SetLogRules.validateEffort(values.rpe, values.isWarmup,
                existing.reps < 1 && (existing.durationSeconds ?: 0) > 0 || values.reps == 0,
            )?.let { error(it) }
            updateSetWithPermit(existing.id, values.weightKg, values.reps, values.rpe, values.isWarmup, values.durationSeconds)
        } else {
            if (existing != null || !hasFinishedLift(current, command.exerciseId)) throw SetSaveConflict()
            if (command.completedAt !in current.session.startedAt..checkNotNull(current.session.finishedAt)) {
                throw SetSaveConflict()
            }
            SetLogRules.validateEffort(rpe = values.rpe, isWarmup = values.isWarmup, isHold = false)?.let { error(it) }
            insertFinishedSet(current, command.exerciseId, values, command.setId, command.completedAt)
        }
        savedResult(checkNotNull(workoutDao.getSet(command.setId)), current, alreadySaved = false)
        }
    }

    /** A confirmed identity can be acknowledged without issuing a second mutation. */
    internal suspend fun readFinishedSetSaveResult(command: WorkoutSetSave): SavedWorkoutSet = database.withTransaction {
        val current = workoutDao.getSession(command.sessionId) ?: throw SetSaveConflict()
        val row = workoutDao.getSet(command.setId) ?: throw SetSaveConflict()
        if (current.session.finishedAt == null || !matchesFinishedSave(row, command, finishedSaveValues(command, current))) throw SetSaveConflict()
        savedResult(row, current, alreadySaved = true)
    }

    /** A failed read leaves the outcome unknown; it never authorizes another insertion. */
    internal data class FinishedSetInspection(
        val resolution: WorkoutSetSaveResolution,
        val row: SetLogEntity? = null,
    )

    internal suspend fun inspectFinishedSetSave(command: WorkoutSetSave): WorkoutSetSaveResolution =
        inspectFinishedSetSaveReceipt(command).resolution

    /** Exact saved row and resolution come from the same transaction, including recovery. */
    internal suspend fun inspectFinishedSetSaveReceipt(command: WorkoutSetSave): FinishedSetInspection = database.withTransaction {
        val current = workoutDao.getSession(command.sessionId)
        if (current == null || current.session.finishedAt == null) return@withTransaction FinishedSetInspection(resolution = WorkoutSetSaveResolution.CONFLICT)
        val existing = workoutDao.getSet(command.setId)
        if (existing != null) {
            val values = finishedSaveValues(command, current)
            if (matchesFinishedSave(existing, command, values)) {
                // An invalid unchanged legacy row was already there before Save. It
                // cannot acknowledge a refused submission or prevent Edit values.
                if (matchesOriginal(existing, command) && finishedSaveViolation(command, values, current) != null) {
                    return@withTransaction FinishedSetInspection(resolution = WorkoutSetSaveResolution.UNSAVED)
                }
                return@withTransaction FinishedSetInspection(resolution = WorkoutSetSaveResolution.SAVED, row = existing)
            }
            return@withTransaction FinishedSetInspection(resolution =
                if (command.editing && matchesOriginal(existing, command)) WorkoutSetSaveResolution.UNSAVED
                else WorkoutSetSaveResolution.CONFLICT,
            )
        }
        FinishedSetInspection(resolution =
            if (command.editing || !hasFinishedLift(current, command.exerciseId)) WorkoutSetSaveResolution.CONFLICT
            else WorkoutSetSaveResolution.UNSAVED,
        )
    }

    private fun hasFinishedLift(current: SessionWithDetails, exerciseId: String): Boolean =
        current.exercises.any { it.exercise.id == exerciseId } || current.sets.any { it.set.exerciseId == exerciseId }

    private fun finishedSaveViolation(command: WorkoutSetSave, values: WorkoutSetValues, current: SessionWithDetails): String? {
        val load = liftLoadOf(current, command.exerciseId)
        val hold = command.editing && values.reps < 1
        return SetLogRules.validate(values.weightKg, values.reps, values.isWarmup, load.loadType,
            durationSeconds = values.durationSeconds, isHold = hold,
            equipment = load.equipment, movementKey = load.movementKey,
        ) ?: SetLogRules.validateEffort(values.rpe, values.isWarmup, hold)
    }

    private fun finishedSaveValues(command: WorkoutSetSave, current: SessionWithDetails): WorkoutSetValues {
        val original = command.original ?: return command.values
        val timed = (original.durationSeconds ?: 0) > 0
        val plannedHold = current.exercises.any {
            it.exercise.id == command.exerciseId && HoldWork.isHold(it.exercise.id, it.exercise.name, it.exercise.movementKey)
        }
        return command.values.copy(
            reps = if (timed && original.reps < 1) original.reps else if (!timed && plannedHold) 0 else command.values.reps,
            durationSeconds = command.values.durationSeconds?.takeIf { it > 0 } ?: original.durationSeconds,
        )
    }

    private fun matchesFinishedSave(row: SetLogEntity, command: WorkoutSetSave, values: WorkoutSetValues): Boolean =
        row.sessionId == command.sessionId && row.exerciseId == command.exerciseId &&
            row.completedAt == command.completedAt && valuesOf(row) == values

    suspend fun updateSet(
        setId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
        durationSeconds: Int? = null,
    ) = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        updateSetWithPermit(setId, weightKg, reps, rpe, isWarmup, durationSeconds)
    }

    private suspend fun updateSetWithPermit(
        setId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
        durationSeconds: Int? = null,
    ) {
        val current = workoutDao.getSet(setId) ?: error("That set is no longer available.")
        // Deliberately no finished-guard: correcting a mistyped weight in last week's
        // session is the point. The copy below touches neither completedAt nor setNumber,
        // so the set keeps the day it happened on and its place in the exercise — which is
        // what stops an edit from re-dating a personal record or heating the wrong week.
        val timedSeconds = durationSeconds?.takeIf { it > 0 } ?: current.durationSeconds
        val session = workoutDao.getSession(current.sessionId)
        // A restored timed original may no longer have a prescription. Use the same
        // saved-row distinction as work()/SetCopy: stopwatch strength still has reps.
        // Classify before applying the draft, so its rep controls cannot change the type.
        val storedHold = current.reps < 1 && (current.durationSeconds ?: 0) > 0
        val storedStopwatchStrength = current.reps > 0 && (current.durationSeconds ?: 0) > 0
        // A supported restored repetition result can sit under a hold prescription.
        // The plan must not turn its saved reps into zero when only effort is corrected.
        val holdLift = storedHold || (!storedStopwatchStrength && session?.exercises?.any {
            it.exercise.id == current.exerciseId &&
                HoldWork.isHold(it.exercise.id, it.exercise.name, it.exercise.movementKey)
        } == true)
        if (!holdLift && reps < 1) error("Reps must be at least 1.")
        val load = liftLoadOf(session, current.exerciseId)
        val violation = SetLogRules.validate(
            weightKg,
            reps,
            isWarmup,
            load.loadType,
            durationSeconds = timedSeconds,
            isHold = holdLift,
            equipment = load.equipment,
            movementKey = load.movementKey,
        )
        if (violation != null) error(violation)
        val safeWeight = if (weightKg.isFinite()) weightKg.coerceAtLeast(0.0) else current.weightKg
        workoutDao.updateSet(
            current.copy(
                weightKg = safeWeight,
                // Supported older timed rows can carry negative reps; retain that exact
                // representation rather than normalizing an unrelated field on correction.
                reps = if (storedHold) current.reps else if (holdLift) 0 else reps.coerceAtLeast(1),
                rpe = rpe,
                isWarmup = isWarmup,
                durationSeconds = timedSeconds,
            ),
        )
    }

    /**
     * Deletes a set and renumbers the ones after it, returning what was removed so the
     * caller can offer an undo. Deleting is now immediate rather than dialog-guarded: a
     * confirm on every delete taxes the common case to prevent the rare one, and an undo
     * costs nothing until it is needed.
     */
    /** D7: History refuses to delete the only set of a session; the session delete owns that. */
    class LastSetOfSessionException : IllegalStateException("Delete the session instead")

    /**
     * [keepLastSetOfSession] refuses (throws [LastSetOfSessionException]) when the set is the
     * session's only one, counted inside the delete's transaction so two quick deletes cannot
     * both pass a stale check.
     */
    suspend fun deleteSet(setId: String, keepLastSetOfSession: Boolean = false): DeletedSet? = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        // Delete and renumber are one write. A committed delete with a half-applied
        // renumber left a gap that the next logSet would then share a number with.
        return@serialized database.withTransaction {
            val deleted = workoutDao.getSet(setId) ?: return@withTransaction null
            if (keepLastSetOfSession && workoutDao.countSetsForSession(deleted.sessionId) <= 1) {
                throw LastSetOfSessionException()
            }
            workoutDao.deleteSet(setId)
            renumber(deleted.sessionId, deleted.exerciseId)
            DeletedSet(
                setId = deleted.id,
                sessionId = deleted.sessionId,
                exerciseId = deleted.exerciseId,
                setNumber = deleted.setNumber,
                weightKg = deleted.weightKg,
                reps = deleted.reps,
                rpe = deleted.rpe,
                isWarmup = deleted.isWarmup,
                completedAt = deleted.completedAt,
                durationSeconds = deleted.durationSeconds,
            )
        }
    }

    /**
     * Puts a deleted set back with its original id and timestamp, then renumbers.
     *
     * Restoring the original `completedAt` is what makes undo a true reversal: a set
     * re-inserted with a fresh timestamp would land on today's body map and could re-date a
     * record. A missing owner is a conflict, so Undo cannot announce an unsaved restoration.
     */
    suspend fun restoreSet(set: DeletedSet) = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        database.withTransaction {
            if (workoutDao.getSessionRow(set.sessionId) == null) throw SetSaveConflict()
            workoutDao.getSet(set.setId)?.let { row ->
                if (row.sessionId != set.sessionId || row.exerciseId != set.exerciseId || row.completedAt != set.completedAt ||
                    row.weightKg != set.weightKg || row.reps != set.reps || row.rpe != set.rpe || row.isWarmup != set.isWarmup || row.durationSeconds != set.durationSeconds) throw SetSaveConflict()
                return@withTransaction
            }
            workoutDao.insertSet(
                SetLogEntity(
                    id = set.setId,
                    sessionId = set.sessionId,
                    exerciseId = set.exerciseId,
                    setNumber = set.setNumber,
                    weightKg = set.weightKg,
                    reps = set.reps,
                    rpe = set.rpe,
                    isWarmup = set.isWarmup,
                    completedAt = set.completedAt,
                    durationSeconds = set.durationSeconds,
                ),
            )
            renumber(set.sessionId, set.exerciseId)
        }
    }

    private suspend fun renumber(sessionId: String, exerciseId: String) {
        workoutDao.setsForExercise(sessionId, exerciseId)
            .forEachIndexed { index, set ->
                val nextNumber = index + 1
                if (set.setNumber != nextNumber) {
                    workoutDao.updateSet(set.copy(setNumber = nextNumber))
                }
            }
    }

    /**
     * Adds a set to a session that is already finished.
     *
     * Deliberately not [logSet]: the live-logging path detects personal records and drives
     * the rest timer, neither of which belongs to an edit made days later. The timestamp
     * comes from [FinishedSessionEdits] so the set lands inside the session's own lifetime.
     */
    suspend fun addSetToFinishedSession(
        sessionId: String,
        exerciseId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
    ) {
        database.withTransaction {
            val current = workoutDao.getSession(sessionId)
                ?: error("This workout is no longer available.")
            val session = current.session
            val finishedAt = session.finishedAt ?: error("This workout is still in progress.")
            insertFinishedSet(current, exerciseId, WorkoutSetValues(weightKg, reps, rpe, isWarmup, null), ids.newId(),
                FinishedSessionEdits.timestampForAddedSet(session.startedAt, finishedAt, current.sets.maxOfOrNull { it.set.completedAt }),
            )
        }
    }

    private suspend fun insertFinishedSet(
        current: SessionWithDetails, exerciseId: String, values: WorkoutSetValues, setId: String, completedAt: Long,
    ) {
        if (values.reps < 1) error("Reps must be at least 1.")
        val load = liftLoadOf(current, exerciseId)
        SetLogRules.validate(values.weightKg, values.reps, values.isWarmup, load.loadType,
            equipment = load.equipment, movementKey = load.movementKey,
        )?.let { error(it) }
        workoutDao.insertSet(SetLogEntity(
            id = setId, sessionId = current.session.id, exerciseId = exerciseId,
            setNumber = current.sets.count { it.set.exerciseId == exerciseId } + 1,
            weightKg = if (values.weightKg.isFinite()) values.weightKg.coerceAtLeast(0.0) else 0.0,
            reps = values.reps, rpe = values.rpe, isWarmup = values.isWarmup, completedAt = completedAt,
        ))
    }

    /**
     * Deletes a finished session and everything under it.
     *
     * Separate from [discardSession] on purpose: discard belongs to the live-workout use
     * case and is guarded by the single-caller rule, while this is a deliberate act on
     * history. The check keeps the two from overlapping.
     */
    suspend fun deleteFinishedSession(sessionId: String) {
        deleteFinishedSessionAcknowledged(sessionId)
    }

    internal suspend fun deleteFinishedSessionAcknowledged(sessionId: String): Boolean {
        val deleted = workoutDao.deleteFinishedSessionRow(sessionId)
        if (deleted > 0) return true
        val current = workoutDao.getSessionRow(sessionId) ?: return false
        check(current.finishedAt != null) {
            "Only finished sessions can be deleted; discard owns in-progress."
        }
        return false
    }

    /**
     * Writes `notes` and nothing else, on finished and in-progress sessions alike.
     *
     * Notes carry no timestamp, record or heat semantics, so unlike the set fields there is
     * nothing downstream for a late edit to disturb — and a typo in what you wrote about a
     * session is the same class of permanent annoyance the set edits exist to fix.
     */
    suspend fun updateSessionNotes(sessionId: String, notes: String) {
        // One column, written where it sits. This read the whole row and wrote it back, so a
        // Finish that landed between the read and the write was undone by a row that still
        // remembered the session as running — see WorkoutDao.updateSessionNotes. A row that is
        // no longer there matches nothing and the statement is a no-op, which is what the
        // early return did.
        workoutDao.updateSessionNotes(id = sessionId, notes = notes.trim())
    }

    /** An admitted live-note command compares the row again inside the write transaction. */
    internal suspend fun updateLiveNotesIfUnchanged(sessionId: String, before: String, intended: String) = database.withTransaction {
        val row = workoutDao.getSessionRow(sessionId) ?: throw SetSaveConflict()
        if (row.finishedAt != null || row.notes.trim() != before) throw SetSaveConflict()
        workoutDao.updateSessionNotes(id = sessionId, notes = intended)
    }

    /** Private completed-note admission owns maintenance; compare again inside the transaction. */
    internal suspend fun updateCompletedNotesIfUnchanged(sessionId: String, before: CompletedNoteRecord, intended: String) = database.withTransaction {
        val row = workoutDao.getSessionRow(sessionId) ?: throw SetSaveConflict()
        if (row.finishedAt == null || row.notes.trim() != before.notes ||
            CompletedNoteRecord.strengthIdentity(row.id, row.date, row.startedAt, row.finishedAt) != before.identity) {
            throw SetSaveConflict()
        }
        workoutDao.updateSessionNotes(id = sessionId, notes = intended)
    }

    suspend fun finishSession(sessionId: String, notes: String) {
        // One targeted UPDATE, for the reason WorkoutDao.updateSessionNotes gives: reading the
        // whole row and writing it all back makes every column a hostage to whatever wrote in
        // between. Only startedAt is read, and it never changes once the session exists.
        val startedAt = workoutDao.sessionStartedAt(sessionId)
            ?: error("This workout is no longer available.")
        val finishedAt = time.nowMillis()
        val duration = TimeUnit.MILLISECONDS.toMinutes(finishedAt - startedAt)
            .toInt()
            .coerceAtLeast(1)
        workoutDao.finishSession(
            id = sessionId,
            notes = notes.trim(),
            durationMinutes = duration,
            finishedAt = finishedAt,
        )
    }

    /**
     * How a lift in this session is loaded, for the zero-weight rule.
     *
     * Read off the session relation the caller already loaded rather than a fresh query: the
     * lift is right there, and a second round trip to learn something already in hand is how a
     * validation check becomes a reason not to validate. Null when the session or the lift is
     * gone, which [SetLogRules] treats as externally loaded — the stricter reading.
     */
    private fun liftLoadOf(session: SessionWithDetails?, exerciseId: String): LiftLoad {
        val row = session?.exercises
            ?.firstOrNull { it.item.exerciseId == exerciseId }
            ?.exercise
            ?: return LiftLoad(null, null, null)
        return LiftLoad(
            loadType = LoadType.fromStorage(row.loadType),
            equipment = EquipmentType.fromStorage(row.equipment),
            movementKey = row.movementKey,
        )
    }

    private data class LiftLoad(
        val loadType: LoadType?,
        val equipment: EquipmentType?,
        val movementKey: String?,
    )

    private val loadClassByExercise = mutableMapOf<String, LoadClass>()

    /**
     * How a lift is measured, read from the library.
     *
     * Needed by everything that summarises a lift's history: reps for a push-up, kilograms for
     * a bench. A missing row falls back to loaded, the safer wrong answer — see [LoadClass.of].
     */
    private suspend fun loadClassOf(exerciseId: String): LoadClass {
        loadClassByExercise[exerciseId]?.let { return it }
        val resolved = LoadClass.of(
            database.exerciseDao().getById(exerciseId)?.loadType?.let(LoadType::fromStorage),
        )
        loadClassByExercise[exerciseId] = resolved
        return resolved
    }

    /**
     * Last finished sessions that contain this lift, newest first.
     *
     * One batched read shared by the hint, the RPE window, and last
     * performance so a lift switch is not ten small queries. The default
     * is [RpeModifier.RPE_HOLD_SESSIONS]. [StallSignal] reads finished
     * history itself — it needs [StallSignal.STALL_SESSIONS], which is
     * larger — rather than raising this default.
     */
    private suspend fun lastFinishedWork(
        exerciseId: String,
        excludeSessionId: String,
        equipment: EquipmentType,
        gymId: String?,
        limit: Int = RpeModifier.RPE_HOLD_SESSIONS,
    ): List<List<FinishedWorkingSetRow>> {
        val scope = GymScope.of(equipment, gymId)
        val rows = ScopedRows.keepTyped(
            workoutDao.finishedWorkingSetsForExercises(listOf(exerciseId)),
            scope,
        ).filter { it.sessionId != excludeSessionId }
        return rows.groupBy { it.sessionId }
            .entries
            .sortedByDescending { (_, sets) -> sets.first().sessionFinishedAt }
            .take(limit)
            .map { it.value }
    }

    /**
     * Deletes an in-progress session and everything under it.
     *
     * The delete itself is `WHERE finishedAt IS NULL`, so a Finish that
     * commits first leaves history in place. A stale Active Workout
     * screen must not delete logged work. [deleteFinishedSession] is the
     * deliberate act on history, behind its own confirm.
     */
    suspend fun discardSession(sessionId: String) = serialized {
        check(!restoreBlocksStart()) { RestoreJournal.INTERRUPTED }
        fenceWorkoutDrafts()
        workoutDao.deleteInProgressSession(sessionId)
    }

    /**
     * The progression hint for one exercise, judged on the TOP set of the last finished
     * session containing it — see [ProgressionBasis] for the rule and the back-off-set bug it
     * fixes. Every progression surface goes through here or [readyForProgression]; there is no
     * other path to a suggested weight.
     */
    suspend fun progressionFor(
        exerciseId: String,
        exerciseName: String,
        targetReps: Int,
        excludeSessionId: String,
        loadType: LoadType?,
        unit: WeightUnit,
        lighterWeek: Boolean = false,
        equipment: EquipmentType? = null,
        gymId: String? = null,
    ): ProgressionHint? {
        val resolvedEquipment = equipment ?: database.exerciseDao().getById(exerciseId)?.equipment
            ?.let(EquipmentType::fromStorage) ?: EquipmentType.OTHER
        val sessions = lastFinishedWork(
            exerciseId,
            excludeSessionId,
            resolvedEquipment,
            gymId,
        )
        val lastSessionSets = sessions.firstOrNull() ?: return null
        val loadClass = LoadClass.of(loadType)
        val topSet = ProgressionBasis.topWorkingSet(
            lastSessionSets.map { WorkingSetCandidate(it.weightKg, it.reps, it.completedAt) },
            loadClass.weightMeaning,
        ) ?: return null
        val resolvedTarget = targetReps.takeIf { it > 0 }
            ?: workoutDao.lastTargetReps(exerciseId)
            ?: topSet.reps
        // Hitting the target reps at RPE 9 and hitting them at RPE 6 are the same event to the
        // calculator, and only one of them means "ready for more".
        return ProgressionCalculator.adjusted(
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            lastWeightKg = topSet.weightKg,
            lastWorkingReps = topSet.reps,
            targetReps = resolvedTarget,
            loadType = loadType,
            unit = unit,
            rpeEvidenceNewestFirst = sessions.map { sets -> rpeOfTopSet(sets, loadClass) },
            lighterWeek = lighterWeek,
            equipment = equipment,
        )
    }

    /**
     * Every finished working set of one exercise, as the history builder wants it.
     *
     * Degrades to an empty history rather than throwing into the collector, the same way the
     * other observed reads do.
     */
    fun observeExerciseSets(exerciseId: String): Flow<List<ExerciseSetEntry>> =
        workoutDao.observeFinishedWorkingSets(exerciseId)
            .map { rows -> rows.map { row -> row.toExerciseSetEntry(kind = HistoryKind.WORKOUT) } }
            .observeHealth("the history for this exercise")
            .presentValues()

    /**
     * What this lift looked like the last time it was trained, for the values shown beside the
     * inputs while logging. Excludes the session being logged right now.
     */
    suspend fun lastPerformance(
        exerciseId: String,
        equipment: EquipmentType,
        gymId: String?,
        excludeSessionId: String = "",
    ): ExerciseSessionSummary? {
        val lastSession = lastFinishedWork(exerciseId, excludeSessionId, equipment, gymId, limit = 1)
            .firstOrNull()
            ?: return null
        val entries = lastSession.map { set ->
            ExerciseSetEntry(
                record = ExerciseSetRecord(
                    setId = set.setId,
                    sessionId = set.sessionId,
                    weightKg = set.weightKg,
                    reps = set.reps,
                    completedAt = set.completedAt,
                    rpe = set.rpe,
                ),
                sessionName = set.sessionName,
                sessionPerformedAtMs = set.sessionDate,
            )
        }
        if (entries.isEmpty()) return null
        return ExerciseHistoryBuilder
            .fromEntries(exerciseId, entries, loadClassOf(exerciseId), time)
            .sessions
            .firstOrNull()
    }

    /**
     * Which records a set breaks, judged against everything logged before it.
     *
     * "Before" is by completion time, not by id, so a set can never be its own prior history.
     *
     * The current session's own earlier sets count. They are not in the finished-history query
     * — that session has not finished — but a lifter who works up 100, then 105, then repeats
     * 102.5 has not just set a weight record, and saying so would be obviously wrong to the
     * person holding the phone.
     */
    suspend fun recordsBrokenBy(
        exerciseId: String,
        sessionId: String,
        weightKg: Double,
        reps: Int,
        completedAt: Long,
        setNumber: Int,
    ): Set<PersonalRecordKind> {
        val sessionRow = workoutDao.getSession(sessionId) ?: return emptySet()
        val session = sessionRow.toDomain()
        if (auxiliaryResolver.isAuxiliarySession(session)) return emptySet()
        val equipment = database.exerciseDao().getById(exerciseId)?.equipment
            ?.let(EquipmentType::fromStorage) ?: EquipmentType.OTHER
        val sessionGym = sessionRow.session.gymId
        val (scopeShared, scopeGymId) = GymScope.run { GymScope.of(equipment, sessionGym).sqlArgs() }
        val auxIds = auxiliaryResolver.auxiliaryRoutineIds().toList()
        val row = if (auxIds.isEmpty()) {
            workoutDao.recordPriorsBefore(
                exerciseId = exerciseId,
                sessionId = sessionId,
                weightKg = weightKg,
                completedAt = completedAt,
                setNumber = setNumber,
                scopeShared = scopeShared,
                scopeGymId = scopeGymId,
            )
        } else {
            workoutDao.recordPriorsBeforeExcludingAuxiliary(
                exerciseId = exerciseId,
                sessionId = sessionId,
                weightKg = weightKg,
                completedAt = completedAt,
                setNumber = setNumber,
                scopeShared = scopeShared,
                scopeGymId = scopeGymId,
                excludeRoutineIds = auxIds,
            )
        }
        return RecordsCalculator.detect(
            candidate = ExerciseSetRecord(
                setId = "",
                sessionId = "",
                weightKg = weightKg,
                reps = reps,
                completedAt = completedAt,
            ),
            priors = row.toPriors(),
            loadClass = loadClassOf(exerciseId),
        )
    }

    /**
     * Every working set of each exercise in [sessionId], logged in any *other* session.
     *
     * Excluded by session id rather than by timestamp: the session is finished by the time
     * this runs, so its own sets are in the finished-history query, and a set cannot be part
     * of the history it is judged against.
     */
    suspend fun countOtherFinishedSessions(sessionId: String): Int =
        workoutDao.countOtherFinishedSessions(sessionId)

    suspend fun historyBefore(sessionId: String, exerciseIds: Collection<String>): Map<String, List<ExerciseSetRecord>> {
        val ids = exerciseIds.distinct()
        if (ids.isEmpty()) return emptyMap()
        val sessionGym = workoutDao.getSession(sessionId)?.session?.gymId
        val rows = workoutDao.finishedWorkingSetsForExercises(ids)
        return ids.associateWith { exerciseId ->
            val equipment = database.exerciseDao().getById(exerciseId)?.equipment
                ?.let(EquipmentType::fromStorage) ?: EquipmentType.OTHER
            val scope = GymScope.of(equipment, sessionGym)
            ScopedRows.keepTyped(rows, scope).asSequence()
                .filter { it.exerciseId == exerciseId && it.sessionId != sessionId }
                .map { row ->
                    ExerciseSetRecord(
                        setId = row.setId,
                        sessionId = row.sessionId,
                        weightKg = row.weightKg,
                        reps = row.reps,
                        completedAt = row.completedAt,
                        rpe = row.rpe,
                    )
                }
                .toList()
        }
    }

    /** The outcome of logging one set: what was written, and what it beat. */
    data class LoggedSet(
        val setId: String,
        val records: Set<PersonalRecordKind>,
    )

    /** Everything needed to put a removed lift back in the same slot. */
    data class RemovedLift(
        val item: SessionExerciseEntity,
        val name: String,
    )

    /** Everything needed to put a deleted set back exactly as it was. */
    data class DeletedSet(
        val setId: String,
        val sessionId: String,
        val exerciseId: String,
        val setNumber: Int,
        val weightKg: Double,
        val reps: Int,
        val rpe: Int?,
        val isWarmup: Boolean,
        val completedAt: Long,
        val durationSeconds: Int? = null,
    )

    suspend fun readyForProgression(
        routines: List<Routine>,
        unit: WeightUnit,
        lighterWeek: Boolean = false,
    ): List<ProgressionHint> {
        val items = linkedMapOf<String, RoutineExercise>()
        routines.forEach { routine ->
            routine.exercises.forEach { item ->
                // A hold is logged in seconds with no reps, and this counts reps: a plank with a
                // rep on record (older holds carried one) read as "ready to progress" (audit DM-1).
                if (!HoldWork.isHold(item.exercise)) items.putIfAbsent(item.exercise.id, item)
            }
        }
        if (items.isEmpty()) return emptyList()
        val rows = workoutDao.finishedWorkingSetsForExercises(items.keys.toList())
        val byExercise = rows.groupBy { it.exerciseId }
        val hints = mutableListOf<ProgressionHint>()
        items.values.forEach { item ->
            val equipment = item.exercise.equipment
            val scopedRows = if (GymScope.isGymSpecific(equipment)) {
                val exerciseRows = byExercise[item.exercise.id].orEmpty()
                if (exerciseRows.isEmpty()) return@forEach
                val recentGym = exerciseRows.maxByOrNull { it.sessionFinishedAt }?.sessionGymId
                ScopedRows.keepTyped(
                    exerciseRows,
                    GymScope.of(equipment, recentGym),
                )
            } else {
                ScopedRows.keepTyped(
                    byExercise[item.exercise.id].orEmpty(),
                    HistoryScope.Shared,
                )
            }
            val sessionsNewestFirst = scopedRows
                .groupBy { it.sessionId }
                .entries
                .sortedByDescending { (_, sets) -> sets.first().sessionFinishedAt }
            if (sessionsNewestFirst.isEmpty()) return@forEach
            val loadClass = LoadClass.of(item.exercise.loadType)
            val lastSessionSets = sessionsNewestFirst.first().value
            val topSet = ProgressionBasis.topWorkingSet(
                lastSessionSets.map { WorkingSetCandidate(it.weightKg, it.reps, it.completedAt) },
                loadClass.weightMeaning,
            ) ?: return@forEach
            // The RPE rule downgrades a grinding lift to HOLD, which drops it out of
            // this list automatically — "ready to progress" must not name a lift the
            // in-workout strip is simultaneously telling you to hold.
            val adjusted = ProgressionCalculator.adjusted(
                exerciseId = item.exercise.id,
                exerciseName = item.exercise.name,
                lastWeightKg = topSet.weightKg,
                lastWorkingReps = topSet.reps,
                targetReps = item.targetReps,
                loadType = item.exercise.loadType,
                unit = unit,
                rpeEvidenceNewestFirst = sessionsNewestFirst.take(RpeModifier.RPE_HOLD_SESSIONS)
                    .map { (_, sets) -> rpeOfTopSet(sets, loadClass) },
                lighterWeek = lighterWeek,
                equipment = item.exercise.equipment,
            )
            if (adjusted.action == ProgressionAction.INCREASE) {
                hints += adjusted
            }
        }
        return hints
    }

    private fun rpeOfTopSet(
        sets: List<FinishedWorkingSetRow>,
        loadClass: LoadClass,
    ): Int? {
        val top = ProgressionBasis.topWorkingSet(
            sets.map { WorkingSetCandidate(it.weightKg, it.reps, it.completedAt) },
            loadClass.weightMeaning,
        ) ?: return null
        return sets.firstOrNull {
            it.weightKg == top.weightKg && it.reps == top.reps && it.completedAt == top.completedAt
        }?.rpe
    }

    private fun SessionSummaryRow.toDomainSummary(
        stills: List<Exercise> = emptyList(),
    ): SessionSummary = SessionSummary(
        id = id,
        routineId = routineId,
        routineName = routineName,
        date = date,
        finishedAt = finishedAt,
        durationMinutes = durationMinutes,
        workingSets = workingSets,
        volumeKg = volumeKg,
        localEpochDay = com.sinura.personaltrainer.util.JvmTime.civilDate(date).epochDay,
        stills = stills,
        gymId = gymId,
    )

    private fun ExerciseRecordPriorsRow.toPriors(): PersonalRecords.RecordPriors =
        PersonalRecords.RecordPriors(
            priorSetCount = priorSetCount,
            maxWeightKg = maxWeightKg,
            maxReps = maxReps,
            maxRepsAtCandidateWeight = maxRepsAtWeight,
            maxEstimatedOneRepMaxKg = maxEstimatedOneRepMaxKg,
            maxRepsAtEqualOrMoreAssistance = maxRepsAtEqualOrMoreAssistance,
        )

    /** v4 V7: per-session working-set counts since [sinceMs], for Body's weekly sets per muscle. */
    suspend fun workingSetCountsSince(sinceMs: Long): List<WorkingSetCountRow> =
        workoutDao.workingSetCountsSince(sinceMs)
            .filterNot { row ->
                auxiliaryResolver.excludeFromAuxiliaryVolume(row.routineId, row.routineName)
            }

    suspend fun excludeAuxiliaryVolume(routineId: String?, routineName: String?): Boolean =
        auxiliaryResolver.excludeFromAuxiliaryVolume(routineId, routineName)

    suspend fun auxiliaryRoutineIds(): Set<String> = auxiliaryResolver.auxiliaryRoutineIds()

    suspend fun otherGymHint(exerciseId: String, gymId: String): OtherGymHint? {
        val equipment = database.exerciseDao().getById(exerciseId)?.equipment
            ?.let(EquipmentType::fromStorage) ?: return null
        if (!GymScope.isGymSpecific(equipment)) return null
        val scopedEmpty = lastFinishedWork(exerciseId, "", equipment, gymId, limit = 1).isEmpty()
        if (!scopedEmpty) return null
        val row = workoutDao.latestOtherGymTopSet(exerciseId, gymId) ?: return null
        val shortName = (database as? TemperDatabase)?.gymDao()?.get(row.gymId)?.shortName
            ?: row.gymShortName.takeIf { it.isNotBlank() }
            ?: return null
        return OtherGymHint(
            gymShortName = shortName,
            weightKg = row.weightKg,
            reps = row.reps,
            dateMs = row.sessionFinishedAt,
        )
    }

    sealed interface MoveGymOutcome {
        data object Moved : MoveGymOutcome
        data class Refused(val reason: String) : MoveGymOutcome
    }

    suspend fun moveSessionToGym(sessionId: String, gymId: String?): MoveGymOutcome = serialized {
        workoutDao.setSessionGym(sessionId, gymId)
        MoveGymOutcome.Moved
    }

    suspend fun machineSetCountForSession(sessionId: String): Int =
        workoutDao.machineSetCountForSession(
            sessionId = sessionId,
            gymSpecificEquipment = GymScope.GYM_SPECIFIC.map { it.name },
        )
}

private const val TAG = "PT/WorkoutRepository"

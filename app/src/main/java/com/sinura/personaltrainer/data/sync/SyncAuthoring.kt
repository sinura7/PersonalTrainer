package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.data.local.dao.ActivityDao
import com.sinura.personaltrainer.data.local.dao.BodyweightDao
import com.sinura.personaltrainer.data.local.dao.CapabilityBenchmarkDao
import com.sinura.personaltrainer.data.local.dao.CatalogDao
import com.sinura.personaltrainer.data.local.dao.ExerciseDao
import com.sinura.personaltrainer.data.local.dao.GoalDao
import com.sinura.personaltrainer.data.local.dao.MicroRoutineCheckinDao
import com.sinura.personaltrainer.data.local.dao.PlannerDao
import com.sinura.personaltrainer.data.local.dao.ProgramCycleDao
import com.sinura.personaltrainer.data.local.dao.RoutineDao
import com.sinura.personaltrainer.data.local.dao.SyncDao
import com.sinura.personaltrainer.data.local.entity.BodyweightEntryEntity
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.MeasurableGoalEntity
import com.sinura.personaltrainer.data.repository.prefs.SettingsStore
import com.sinura.personaltrainer.data.local.entity.ExerciseEntity
import com.sinura.personaltrainer.data.local.entity.ExerciseMuscleEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.local.entity.RoutineExerciseEntity
import com.sinura.personaltrainer.data.local.relation.RoutineWithExercises
import com.sinura.personaltrainer.domain.AccountAuthPort
import com.sinura.personaltrainer.domain.ActivityStatus
import kotlinx.coroutines.flow.first

/**
 * Enqueues outbox rows after local commits when Temper Account is signed in.
 *
 * The enrolled user id is stored on the phone so a change made while the
 * session is still loading still queues for the right account (ADR-031).
 */
class SyncAuthoring(
    private val auth: AccountAuthPort,
    private val outbox: SyncOutboxWriter,
    private val activityDao: ActivityDao,
    private val plannerDao: PlannerDao,
    private val routineDao: RoutineDao,
    private val exerciseDao: ExerciseDao,
    private val catalogDao: CatalogDao,
    private val bodyweightDao: BodyweightDao,
    private val goalDao: GoalDao,
    private val settingsStore: SettingsStore,
    private val requestSync: () -> Unit,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val syncDao: SyncDao? = null,
    private val microRoutineCheckinDao: MicroRoutineCheckinDao? = null,
    private val programCycleDao: ProgramCycleDao? = null,
    private val capabilityBenchmarkDao: CapabilityBenchmarkDao? = null,
) {
    suspend fun enrolledUserId(): String? {
        val live = auth.session.first()?.userId
        if (live != null) {
            persistEnrollment(live)
            return live
        }
        return syncDao?.enrolledUserId()
    }

    suspend fun persistEnrollment(userId: String) {
        val dao = syncDao ?: return
        if (dao.getMetadata() == null) {
            dao.upsertMetadata(
                com.sinura.personaltrainer.data.local.entity.SyncMetadataEntity(
                    lastSuccessAtMs = null,
                    lastError = null,
                    enrolledUserId = userId,
                ),
            )
        } else {
            dao.setEnrolledUserId(userId)
        }
    }

    suspend fun clearEnrollment() {
        syncDao?.setEnrolledUserId(null)
    }

    fun requestSyncAfterCommit() {
        requestSync()
    }

    suspend fun onActivitySessionCommitted(sessionId: String, status: ActivityStatus) {
        if (status == ActivityStatus.ACTIVE) return
        val userId = enrolledUserId() ?: return
        outbox.enqueueCompletedSession(activityDao, sessionId, userId)
    }

    suspend fun onActivityDeleted(sessionId: String, revision: Long, updatedAtMs: Long) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueSessionDelete(
            userId = userId,
            sessionId = sessionId,
            revision = revision,
            updatedAtMs = updatedAtMs,
            deletedAtMs = nowMillis(),
        )
    }

    suspend fun onScheduleChanged() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueScheduleRules(userId, plannerDao.getRules())
        outbox.enqueueScheduleOccurrences(userId, plannerDao.getAllOccurrences())
    }

    suspend fun onRoutinesChanged() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueAllRoutines(
            userId = userId,
            routines = routineDao.getAllRoutines(),
            exercises = routineDao.getAllRoutineExercises(),
        )
    }

    suspend fun onRoutineDeleted(beforeDelete: RoutineWithExercises?) {
        val userId = enrolledUserId() ?: return
        val deletedAtMs = nowMillis()
        val routine = beforeDelete?.routine ?: return
        beforeDelete.items.forEach { row ->
            outbox.enqueueRoutineExerciseDelete(
                userId = userId,
                item = row.item,
                updatedAtMs = routine.updatedAt,
                deletedAtMs = deletedAtMs,
            )
        }
        outbox.enqueueRoutineDelete(userId, routine, deletedAtMs)
    }

    suspend fun onRoutineExerciseRemoved(item: RoutineExerciseEntity, routineUpdatedAtMs: Long) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueRoutineExerciseDelete(
            userId = userId,
            item = item,
            updatedAtMs = routineUpdatedAtMs,
            deletedAtMs = nowMillis(),
        )
    }

    suspend fun onTemplatesChanged() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueAllTemplates(userId, activityDao.getAllTemplateGraphs())
    }

    suspend fun onCustomExerciseCommitted(exercise: ExerciseEntity, muscles: List<ExerciseMuscleEntity>) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueCustomExerciseUpsert(
            userId = userId,
            exercise = exercise,
            muscles = muscles,
            createdAtMs = exercise.updatedAtMs,
        )
    }

    suspend fun onCustomExerciseDeleted(exercise: ExerciseEntity, muscles: List<ExerciseMuscleEntity>) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueCustomExerciseDelete(
            userId = userId,
            exercise = exercise,
            muscles = muscles,
            deletedAtMs = nowMillis(),
        )
    }

    suspend fun onCustomExercisesChanged() {
        val userId = enrolledUserId() ?: return
        val customs = exerciseDao.getAllCustom()
        val customIds = customs.map { it.id }.toSet()
        val muscles = catalogDao.getAllCredits().filter { it.exerciseId in customIds }
        outbox.enqueueAllCustomExercises(userId, customs, muscles)
    }

    suspend fun onBodyweightChanged() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueAllBodyweightEntries(userId, bodyweightDao.getAll())
    }

    suspend fun onBodyweightRestored(publishedAtMs: Long) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueRestoredBodyweight(userId, bodyweightDao.getAll(), publishedAtMs)
    }

    suspend fun onBodyweightDeleted(entry: BodyweightEntryEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueBodyweightDelete(userId, entry, deletedAtMs = nowMillis())
    }

    /** One day just written. Clears a tombstone on that day only. */
    suspend fun onBodyweightRecorded(entry: BodyweightEntryEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueBodyweightUpsert(userId, entry)
    }

    suspend fun onGoalUpserted(goal: MeasurableGoalEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueMeasurableGoalUpsert(userId, goal)
    }

    suspend fun onGoalDeleted(goal: MeasurableGoalEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueMeasurableGoalDelete(userId, goal, deletedAtMs = nowMillis())
    }

    suspend fun onGoalsChanged() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueAllMeasurableGoals(userId, goalDao.getAll())
    }

    suspend fun onAccountPrefsChanged() {
        val userId = enrolledUserId() ?: return
        enqueueAccountPrefSnapshots(userId)
    }

    suspend fun onMicroRoutineCheckinUpserted(row: MicroRoutineCheckinEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueMicroRoutineCheckin(userId, row)
    }

    suspend fun onMicroRoutineCheckinDeleted(row: MicroRoutineCheckinEntity, deletedAtMs: Long) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueMicroRoutineCheckinDelete(userId, row, deletedAtMs)
    }

    suspend fun onProgramCycleUpserted(row: ProgramCycleEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueProgramCycle(userId, row)
    }

    suspend fun onCapabilityBenchmarkUpserted(row: CapabilityBenchmarkEntity) {
        val userId = enrolledUserId() ?: return
        outbox.enqueueCapabilityBenchmark(userId, row)
    }

    suspend fun onPhase1Changed() {
        val userId = enrolledUserId() ?: return
        outbox.enqueueAllPhase1(
            userId = userId,
            checkins = microRoutineCheckinDao?.getAll().orEmpty(),
            cycles = programCycleDao?.getAll().orEmpty(),
            benchmarks = capabilityBenchmarkDao?.getAll().orEmpty(),
        )
    }

    private suspend fun enqueueAccountPrefSnapshots(userId: String) {
        val prefs = settingsStore.snapshot()
        outbox.enqueueCoachPrefs(userId, SyncAccountPrefs.coachToRemote(userId, prefs))
        outbox.enqueueReminderPrefs(userId, SyncAccountPrefs.reminderToRemote(userId, prefs))
        outbox.enqueueDisplayPrefs(userId, SyncAccountPrefs.displayToRemote(userId, prefs))
        outbox.enqueueAccountProfile(userId, SyncAccountPrefs.accountProfileToRemote(userId, prefs))
    }

    /** After sign-in, queue custom lifts and weigh-ins that may predate the account. */
    suspend fun bootstrapLocalSnapshot() {
        val userId = enrolledUserId() ?: return
        persistEnrollment(userId)
        val customs = exerciseDao.getAllCustom()
        val customIds = customs.map { it.id }.toSet()
        val muscles = catalogDao.getAllCredits().filter { it.exerciseId in customIds }
        outbox.enqueueAllCustomExercises(userId, customs, muscles)
        outbox.enqueueAllBodyweightEntries(userId, bodyweightDao.getAll())
        outbox.enqueueAllMeasurableGoals(userId, goalDao.getAll())
        enqueueAccountPrefSnapshots(userId)
        outbox.enqueueAllPhase1(
            userId = userId,
            checkins = microRoutineCheckinDao?.getAll().orEmpty(),
            cycles = programCycleDao?.getAll().orEmpty(),
            benchmarks = capabilityBenchmarkDao?.getAll().orEmpty(),
        )
        enqueueCompletedActivitySessions(userId)
        requestSync()
    }

    /** Re-queue finished sessions so a newly added remote gym_id column can fill in. */
    private suspend fun enqueueCompletedActivitySessions(userId: String) {
        activityDao.getAllGraphs()
            .map { it.session }
            .filter { it.status == "COMPLETED" }
            .forEach { session ->
                outbox.enqueueCompletedSession(activityDao, session.id, userId)
            }
    }
}

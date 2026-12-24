package com.sinura.personaltrainer.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.sinura.personaltrainer.data.backup.RestoreJournal
import com.sinura.personaltrainer.data.draft.CompletedNoteRecord
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.dao.ActivityDao
import com.sinura.personaltrainer.data.local.dao.WorkingSetCountRow
import com.sinura.personaltrainer.data.mapper.toDomain
import com.sinura.personaltrainer.data.mapper.toEntity
import com.sinura.personaltrainer.data.mapper.toExerciseSetEntry
import com.sinura.personaltrainer.data.mapper.toHistoryStills
import com.sinura.personaltrainer.data.mapper.toRecordSet
import com.sinura.personaltrainer.data.mapper.toSummary
import com.sinura.personaltrainer.domain.ActivityBlock
import com.sinura.personaltrainer.domain.ActivityDraft
import com.sinura.personaltrainer.domain.ActivityEditCopy
import com.sinura.personaltrainer.domain.ActivityOrigin
import com.sinura.personaltrainer.domain.ActivityQueries
import com.sinura.personaltrainer.domain.ActivityRules
import com.sinura.personaltrainer.domain.ActivitySession
import com.sinura.personaltrainer.domain.ActivityStatus
import com.sinura.personaltrainer.domain.ActivityTemplate
import com.sinura.personaltrainer.domain.ActivityWrite
import com.sinura.personaltrainer.domain.CapturedCivilTime
import com.sinura.personaltrainer.domain.DataHealth
import com.sinura.personaltrainer.domain.ExerciseSetEntry
import com.sinura.personaltrainer.domain.HistoryKind
import com.sinura.personaltrainer.domain.IdPort
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.RecordSet
import com.sinura.personaltrainer.domain.SessionSummary
import com.sinura.personaltrainer.domain.TimePort
import com.sinura.personaltrainer.data.sync.SyncAuthoring
import com.sinura.personaltrainer.logging.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

class ActivityRepository(
    private val database: TemperDatabase,
    private val dao: ActivityDao = database.activityDao(),
    private val dbMaintenance: DbMaintenance? = null,
    /**
     * Called with the occurrence id after a completion commits, so its reminders can be
     * cancelled and anything already in the shade dismissed.
     *
     * A callback rather than a [PlannerRepository] handle, for two reasons. The status write
     * has to stay inside the activity transaction — a completed session with a still-planned
     * day is the state this whole packet is about — while cancelling reminders reaches
     * WorkManager and the notification manager, which must not happen inside one. And the
     * dependency would otherwise run backwards through the container. Defaults to doing
     * nothing so a test can construct this repository with a database and no scheduler.
     */
    private val onOccurrenceCompleted: suspend (String) -> Unit = {},
    /**
     * Mirrors WorkoutRepository: a confirm that lands while a restore journal is in
     * `staged` or `wiping` would write into tables about to be replaced. Recovery on the
     * next launch resolves such a journal before any screen can reach here, so this is
     * the same belt-and-braces refusal strength starts already had.
     */
    private val restoreBlocksStart: () -> Boolean = { false },
    private val syncAuthoring: SyncAuthoring? = null,
    /**
     * Where [observeLiveHealth] is shared from, so its graph query runs once per emission
     * rather than once per collector.
     *
     * Six places watch the live activity: Home, the live bar, its ViewModel again, the start
     * sheet, Plan, and the backup coordinator. Each collection ran `observeLive` *and* a
     * second `getSessionGraph` on every emission, so one row changing cost six graph reads.
     * Same shape [com.sinura.personaltrainer.insights.TrainingInsightsSource] uses for the
     * same reason.
     */
    sharedScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private suspend fun <T> serialized(block: suspend () -> T): T =
        dbMaintenance?.withMaintenanceLock(block) ?: block()

    /**
     * The live row as [DataHealth], the contract the strength paths already have: a read
     * fault is logged and reported, never thrown into a collector. [observeLive] is the
     * values-only view of the same flow, so a failure stops it rather than crashing whoever
     * combined it.
     */
    private val liveHealth = SharedReadRecovery(
        scope = sharedScope,
        graceMs = SHARE_GRACE_MS,
        what = "the live activity",
    ) {
        dao.observeLive()
            // The row before the graph. Room re-emits on any write to activity_sessions, so
            // without this a set logged into a live session re-read its whole graph for every
            // collector even when the row itself had not moved.
            .distinctUntilChanged()
            .map { row -> row?.let { dao.getSessionGraph(it.id)?.toDomain() } }
            .observeHealth("the live activity")
    }

    fun observeLiveHealth(): Flow<DataHealth<ActivitySession?>> = liveHealth.observe()

    fun retryLiveHealth(): Flow<DataHealth<ActivitySession?>> = liveHealth.retry()

    fun observeLive(): Flow<ActivitySession?> = observeLiveHealth().presentValues()

    suspend fun getLive(): ActivitySession? =
        dao.getLive()?.let { dao.getSessionGraph(it.id)?.toDomain() }

    suspend fun get(id: String): ActivitySession? =
        dao.getSessionGraph(id)?.toDomain()

    /**
     * The session this id already names, if the write landed.
     *
     * A second confirm, a repeated tap, or a process that died after the row
     * committed must see this session and must not insert another. Sync is
     * asked again so a death between the commit and the outbox still publishes
     * the one row.
     */
    suspend fun reconcileSaved(id: String): ActivitySession? {
        val existing = get(id) ?: return null
        try {
            syncAuthoring?.onActivitySessionCommitted(existing.id, existing.status)
            syncAuthoring?.requestSyncAfterCommit()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (thrown: Exception) {
            AppLog.w(TAG, "Sync after a reconciled activity save failed; the row is saved", thrown)
        }
        return existing
    }

    suspend fun all(): List<ActivitySession> =
        dao.getAllGraphs().map { it.toDomain() }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeCompletedSummaries(): Flow<List<SessionSummary>> =
        dao.observeCompletedSummaries().mapLatest { rows ->
            val stills = dao.completedSessionStills().toHistoryStills()
            rows.map { row -> row.toSummary(stills[row.id].orEmpty()) }
        }

    /** The only way out of the summaries read, as for the workout summaries (audit DB-1). */
    fun observeCompletedSummariesHealth(): Flow<DataHealth<List<SessionSummary>>> =
        observeCompletedSummaries().observeHealth("activity history")

    /** Every completed strength set with the block's snapshot of its lift, for lifetime records. */
    fun observeRecordSetsHealth(): Flow<DataHealth<List<RecordSet>>> =
        dao.observeCompletedStrengthSetRecords()
            .map { rows -> rows.mapNotNull { it.toRecordSet() } }
            .observeHealth("activity records")

    /**
     * Finished working sets of one lift from the activity store. Exercise detail
     * unions this with the strength session query through
     * [CompletedTrainingRepository.observeExerciseSets].
     */
    fun observeExerciseSets(exerciseId: String): Flow<List<ExerciseSetEntry>> =
        dao.observeFinishedWorkingSets(exerciseId)
            .map { rows -> rows.map { row -> row.toExerciseSetEntry(kind = HistoryKind.ACTIVITY) } }
            .observeHealth("the activity history for this exercise")
            .presentValues()

    fun observeCompletedGraphsSinceHealth(minPerformedAtMs: Long): Flow<DataHealth<List<ActivitySession>>> =
        dao.observeCompletedGraphsSince(minPerformedAtMs).map { rows -> rows.map { it.toDomain() } }
            .observeHealth("the activity history")

    fun observeCompletedGraphsSince(minPerformedAtMs: Long): Flow<List<ActivitySession>> =
        observeCompletedGraphsSinceHealth(minPerformedAtMs).presentValues()

    suspend fun workingSetCountsSince(sinceMs: Long): List<WorkingSetCountRow> =
        dao.workingSetCountsSince(sinceMs)

    suspend fun onLocalDate(localEpochDay: Long): List<ActivitySession> =
        dao.graphsOnLocalDate(localEpochDay).map { it.toDomain() }

    suspend fun completedOn(localEpochDay: Long): List<ActivitySession> =
        ActivityQueries.completedOn(onLocalDate(localEpochDay), localEpochDay)

    /**
     * The only durable write. Domain rules run inside the same
     * transaction as the insert so a second live start cannot land.
     * The maintenance lock is the same lock strength starts take, so a
     * cardio confirm and a routine start cannot both pass the idle check.
     */
    suspend fun confirm(
        draft: ActivityDraft,
        now: CapturedCivilTime,
        ids: IdPort,
        clock: TimePort,
    ): ActivityWrite = serialized {
        if (restoreBlocksStart()) return@serialized ActivityWrite.Rejected(RestoreJournal.INTERRUPTED)
        var completedOccurrenceId: String? = null
        val result = database.withTransaction {
            if ((draft.origin == ActivityOrigin.LIVE || draft.status == ActivityStatus.ACTIVE) &&
                database.workoutDao().getInProgressSession() != null
            ) {
                return@withTransaction ActivityWrite.Rejected("One live activity at a time.")
            }
            val existing = listOfNotNull(getLive())
            val written = when (val write = ActivityRules.confirm(draft, existing, now, ids, clock)) {
                is ActivityWrite.Rejected -> write
                is ActivityWrite.Accepted -> {
                    val already = draft.id?.let { get(it) }
                    if (already != null) {
                        ActivityWrite.Accepted(already)
                    } else {
                        try {
                            ActivityBackupIo.insertSession(dao, write.session)
                            if (write.session.status == ActivityStatus.COMPLETED) {
                                write.session.occurrenceId?.let { occId ->
                                    completedOccurrenceId = occId
                                    database.plannerDao().getOccurrence(occId)?.let { row ->
                                        database.plannerDao().upsertOccurrence(
                                            row.copy(
                                                status = OccurrenceStatus.DONE.name,
                                                completedActivityId = write.session.id,
                                                updatedAtMs = clock.nowMillis(),
                                            ),
                                        )
                                    }
                                }
                            }
                            write
                        } catch (_: SQLiteConstraintException) {
                            val raced = draft.id?.let { get(it) }
                            if (raced != null) {
                                ActivityWrite.Accepted(raced)
                            } else {
                                ActivityWrite.Rejected("One live activity at a time.")
                            }
                        }
                    }
                }
            }
            if (written is ActivityWrite.Accepted) {
                syncAuthoring?.onActivitySessionCommitted(written.session.id, written.session.status)
            }
            written
        }
        // After the commit, never inside it: this reaches WorkManager and the notification
        // manager. Only for a session this call actually completed, so a rejected write cannot
        // silently clear a reminder for a day that is still planned. It fires even when the
        // occurrence row has since been deleted — cancelling a job and dismissing a
        // notification that are not there costs nothing, and a stale notification for a
        // deleted day is exactly what this packet is about.
        afterCommit(completedOccurrenceId)
        if (result is ActivityWrite.Accepted) {
            syncAuthoring?.requestSyncAfterCommit()
        }
        result
    }

    /**
     * Runs the reminder cleanup after a commit, and never lets it change the answer.
     *
     * The activity is durable by the time this runs. A throw from the cleanup used to escape
     * the call and reach the screen as "Could not save that session. Try again." — with the
     * composer still holding its plan link, so the retry wrote a second completed activity for
     * the same day; live cardio's retry was told the session was already finished. Nothing is
     * queued: cancellation is idempotent, a delivery whose occurrence is no longer planned is
     * dropped at fire time by ReminderPolicy, and Skip and Move refuse a DONE row. Cancellation
     * of the caller is not a cleanup failure and still propagates.
     */
    private suspend fun afterCommit(occurrenceId: String?) {
        occurrenceId ?: return
        try {
            onOccurrenceCompleted(occurrenceId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (thrown: Exception) {
            AppLog.w(TAG, "Reminder cleanup after an activity commit failed; the row is saved", thrown)
        }
    }

    suspend fun discard(sessionId: String) {
        serialized {
            database.withTransaction {
                val row = dao.getSessionRow(sessionId) ?: return@withTransaction
                if (row.status == "ACTIVE") dao.deleteSession(sessionId)
            }
        }
    }

    /**
     * Removes one completed activity and its blocks. A planner day that pointed at
     * the row keeps its DONE status, exactly as deleting a finished strength session does.
     * A live row is refused: discard owns that exit.
     */
    suspend fun deleteCompleted(sessionId: String): ActivityWrite = serialized {
        val result = database.withTransaction {
            val row = dao.getSessionRow(sessionId)
                ?: return@withTransaction ActivityWrite.Rejected(ActivityEditCopy.GONE)
            if (row.status != "COMPLETED") {
                return@withTransaction ActivityWrite.Rejected(ActivityEditCopy.DELETE_LIVE_REFUSED)
            }
            val graph = dao.getSessionGraph(sessionId)?.toDomain()
            dao.deleteSession(sessionId)
            if (graph != null) {
                syncAuthoring?.onActivityDeleted(
                    sessionId = graph.id,
                    revision = graph.revision,
                    updatedAtMs = graph.updatedAtMs,
                )
                ActivityWrite.Accepted(graph)
            } else {
                ActivityWrite.Rejected(ActivityEditCopy.GONE)
            }
        }
        if (result is ActivityWrite.Accepted) {
            syncAuthoring?.requestSyncAfterCommit()
        }
        result
    }

    /**
     * Writes notes on a completed activity. The completed row is updated in one
     * transaction and the revision is bumped, same as [completeLive]. Blocks stay the
     * snapshot they were. An active row is refused: live cardio owns that draft.
     */
    suspend fun updateCompletedNotes(
        sessionId: String,
        notes: String,
        nowMs: Long,
    ): ActivityWrite = serialized { updateCompletedNotesLocked(sessionId, notes, nowMs, null) }

    /** The private draft adapter holds maintenance; its frozen owner/notes are checked atomically. */
    internal suspend fun updateCompletedNotesLocked(
        sessionId: String, notes: String, nowMs: Long, expected: CompletedNoteRecord?,
    ): ActivityWrite =
        database.withTransaction {
            val graph = dao.getSessionGraph(sessionId)
                ?: return@withTransaction ActivityWrite.Rejected(ActivityEditCopy.GONE)
            val session = graph.toDomain()
            if (session.status != ActivityStatus.COMPLETED) {
                return@withTransaction ActivityWrite.Rejected(ActivityEditCopy.NOTES_LIVE_REFUSED)
            }
            if (expected != null && CompletedNoteRecord.activity(session) != expected) {
                return@withTransaction ActivityWrite.Rejected("Saved notes changed. Review them before saving.")
            }
            val trimmed = notes.trim()
            if (session.notes == trimmed) return@withTransaction ActivityWrite.Accepted(session)
            val updated = session.copy(
                notes = trimmed,
                updatedAtMs = nowMs,
                revision = session.revision + 1,
            )
            dao.updateSession(updated.toEntity())
            syncAuthoring?.onActivitySessionCommitted(updated.id, updated.status)
            ActivityWrite.Accepted(updated)
        }.also { write ->
            if (write is ActivityWrite.Accepted) {
                syncAuthoring?.requestSyncAfterCommit()
            }
        }

    /**
     * Activity blocks are snapshots. Set repair is a strength-session capability
     * until an ADR reopens that (completed-training-convergence.md §2 step 4).
     */
    suspend fun updateStrengthSet(
        setId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
    ): ActivityWrite = ActivityWrite.Rejected(ActivityEditCopy.SET_REPAIR_REFUSED)

    /** Repeat-as-live stays strength only until live activities carry strength. */
    suspend fun repeatCompleted(sessionId: String): ActivityWrite =
        ActivityWrite.Rejected(ActivityEditCopy.REPEAT_REFUSED)

    /**
     * Completes a live session in place. Used by live cardio: the ACTIVE
     * row keeps its id so process-death recovery can find it, then this
     * writes the final blocks and clears [liveToken].
     */
    suspend fun completeLive(
        sessionId: String,
        now: CapturedCivilTime,
        clock: TimePort,
        blocks: List<ActivityBlock>? = null,
    ): ActivityWrite = serialized {
        var completedOccurrenceId: String? = null
        val result = database.withTransaction {
            val graph = dao.getSessionGraph(sessionId)
                ?: return@withTransaction ActivityWrite.Rejected("That session is gone.")
            val session = graph.toDomain()
            if (session.status != ActivityStatus.ACTIVE) {
                return@withTransaction ActivityWrite.Rejected("That session is already finished.")
            }
            val completed = session.copy(
                status = ActivityStatus.COMPLETED,
                blocks = blocks ?: session.blocks,
                performedEnd = now,
                updatedAtMs = clock.nowMillis(),
                revision = session.revision + 1,
            )
            dao.deleteSession(sessionId)
            ActivityBackupIo.insertSession(dao, completed)
            completed.occurrenceId?.let { occId ->
                completedOccurrenceId = occId
                database.plannerDao().getOccurrence(occId)?.let { row ->
                    database.plannerDao().upsertOccurrence(
                        row.copy(
                            status = OccurrenceStatus.DONE.name,
                            completedActivityId = completed.id,
                            updatedAtMs = clock.nowMillis(),
                        ),
                    )
                }
            }
            syncAuthoring?.onActivitySessionCommitted(completed.id, completed.status)
            ActivityWrite.Accepted(completed)
        }
        afterCommit(completedOccurrenceId)
        if (result is ActivityWrite.Accepted) {
            syncAuthoring?.requestSyncAfterCommit()
        }
        result
    }

    suspend fun templates(): List<ActivityTemplate> =
        dao.getAllTemplateGraphs().map { it.toDomain() }

    suspend fun moveSessionToGym(sessionId: String, gymId: String?) {
        val existing = dao.getSessionRow(sessionId) ?: return
        val nowMs = System.currentTimeMillis()
        dao.updateSession(
            existing.copy(
                gymId = gymId,
                updatedAtMs = nowMs,
                revision = existing.revision + 1,
            ),
        )
        if (existing.status != "ACTIVE") {
            syncAuthoring?.onActivitySessionCommitted(sessionId, ActivityStatus.COMPLETED)
            syncAuthoring?.requestSyncAfterCommit()
        }
    }

    private companion object {
        const val TAG = "PT/ActivityRepository"

        /** Long enough to survive a rotation or a tab switch, short enough not to hold work. */
        const val SHARE_GRACE_MS = 5_000L
    }
}

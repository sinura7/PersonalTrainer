package com.sinura.personaltrainer.data.sync

import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.preferences.core.edit
import com.sinura.personaltrainer.data.repository.prefs.BODYWEIGHT_KG
import com.sinura.personaltrainer.data.repository.prefs.BODYWEIGHT_LOG
import com.sinura.personaltrainer.domain.BodyweightEntry
import com.sinura.personaltrainer.domain.BodyweightLog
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
import com.sinura.personaltrainer.data.repository.prefs.SettingsStore
import com.sinura.personaltrainer.data.local.entity.SyncMetadataEntity
import com.sinura.personaltrainer.data.local.entity.SyncTableCursorEntity
import com.sinura.personaltrainer.domain.ProgramAcceptPolicy
import com.sinura.personaltrainer.domain.ProgramCycleStatus
import com.sinura.personaltrainer.domain.SyncChildRow
import com.sinura.personaltrainer.domain.SyncCopy
import com.sinura.personaltrainer.domain.SyncEntityType
import com.sinura.personaltrainer.domain.SyncEntityVersion
import com.sinura.personaltrainer.domain.SyncOutboxOperation
import com.sinura.personaltrainer.domain.SyncRevision
import com.sinura.personaltrainer.logging.AppLog
import kotlinx.coroutines.CancellationException

class SyncEngine(
    private val syncDao: SyncDao,
    private val activityDao: ActivityDao,
    private val plannerDao: PlannerDao,
    private val routineDao: RoutineDao,
    private val exerciseDao: ExerciseDao,
    private val catalogDao: CatalogDao,
    private val bodyweightDao: BodyweightDao,
    private val goalDao: GoalDao,
    private val settingsStore: SettingsStore,
    private val remote: SyncRemotePort,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val onDownloadedBodyweightDelete: (suspend (epochDay: Long, deletedAtMs: Long) -> Unit)? = null,
    private val microRoutineCheckinDao: MicroRoutineCheckinDao? = null,
    private val programCycleDao: ProgramCycleDao? = null,
    private val capabilityBenchmarkDao: CapabilityBenchmarkDao? = null,
) {
    private var activeUserId: String? = null

    suspend fun run(userId: String): Result<Unit> {
        activeUserId = userId
        var pushError: Exception? = null
        var pullError: Exception? = null
        try {
            pushOutbox()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "Sync push failed", error)
            pushError = error
        }
        try {
            pullAll()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "Sync pull failed", error)
            pullError = error
        }
        val previousSuccess = syncDao.getMetadata()?.lastSuccessAtMs
        return when {
            pushError != null && pullError != null -> {
                val message = listOf(pushError!!.message, pullError!!.message)
                    .filterNot { it.isNullOrBlank() }
                    .joinToString(" ")
                recordFailure(previousSuccess, message.ifBlank { "Sync failed." })
                Result.failure(pushError!!)
            }
            pushError != null -> {
                recordFailure(previousSuccess, pushError!!.message)
                Result.failure(pushError!!)
            }
            pullError != null -> {
                recordFailure(previousSuccess, pullError!!.message)
                Result.failure(pullError!!)
            }
            else -> {
                syncDao.upsertMetadata(
                    SyncMetadataEntity(
                        lastSuccessAtMs = nowMillis(),
                        lastError = null,
                    ),
                )
                Result.success(Unit)
            }
        }
    }

    private suspend fun recordFailure(previousSuccess: Long?, rawMessage: String?) {
        syncDao.upsertMetadata(
            SyncMetadataEntity(
                lastSuccessAtMs = previousSuccess,
                lastError = SyncCopy.ownerFacingError(rawMessage),
            ),
        )
    }

    private suspend fun pushOutbox() {
        while (true) {
            val batch = syncDao.peekOutbox(BATCH_SIZE)
            if (batch.isEmpty()) return
            for (row in batch) {
                val type = SyncEntityType.valueOf(row.entityType)
                val payload = row.payloadJson ?: error("Outbox row ${row.id} missing payload")
                try {
                    when (SyncOutboxOperation.valueOf(row.operation)) {
                        SyncOutboxOperation.UPSERT -> {
                            val sending = if (type == SyncEntityType.BODYWEIGHT_ENTRY) {
                                bodyweightUpsertPayload(payload)
                            } else {
                                payload
                            }
                            if (sending == null) {
                                syncDao.deleteOutbox(row.id)
                                continue
                            }
                            remote.upsert(type, sending)
                        }
                        SyncOutboxOperation.DELETE -> {
                            if (type == SyncEntityType.BODYWEIGHT_ENTRY) {
                                val queued = decodeSync<RemoteBodyweightEntryRow>(payload)
                                val stored = bodyweightDao.getAll().firstOrNull { it.epochDay == queued.epochDay }
                                if (stored == null) {
                                    val deleteAt = queued.deletedAtMs ?: queued.updatedAtMs
                                    val server = currentBodyweightRemote(queued.epochDay)
                                    val serverDelete = server?.deletedAtMs
                                    if (server == null) {
                                        remote.tombstone(type, payload)
                                    } else if (serverDelete != null && serverDelete >= deleteAt) {
                                        syncDao.deleteOutbox(row.id)
                                        continue
                                    } else if (server.deletedAtMs == null && server.updatedAtMs > deleteAt) {
                                        adoptRemoteBodyweight(server)
                                        syncDao.deleteOutbox(row.id)
                                        continue
                                    } else {
                                        remote.tombstone(type, payload)
                                    }
                                } else {
                                    val sending = bodyweightUpsertPayload(encodeSync(stored.toRemote(queued.userId)))
                                    if (sending == null) {
                                        syncDao.deleteOutbox(row.id)
                                        continue
                                    }
                                    remote.upsert(type, sending)
                                }
                            } else {
                                remote.tombstone(type, payload)
                            }
                        }
                    }
                    syncDao.deleteOutbox(row.id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (pushError: Exception) {
                    val attempts = row.attempts + 1
                    syncDao.markOutboxAttempt(row.id, attempts, pushError.message)
                    if (attempts >= MAX_OUTBOX_ATTEMPTS) {
                        syncDao.quarantineOutbox(row.id, nowMillis(), pushError.message)
                        AppLog.w(TAG, "Quarantined outbox row ${row.id} after $attempts failures")
                        continue
                    }
                    throw pushError
                }
            }
        }
    }

    private suspend fun pullAll() {
        // Custom lifts whose server delete this phone refused mid-pass; see applyCustomExercise.
        // Local to the pass: nothing serialises two passes yet (S1).
        val keptCustomLifts = mutableSetOf<String>()
        pullTable(SyncEntityType.MEASURABLE_GOAL, ::applyMeasurableGoal)
        pullTable(SyncEntityType.COACH_PREFS, ::applyCoachPrefs)
        pullTable(SyncEntityType.REMINDER_PREFS, ::applyReminderPrefs)
        pullTable(SyncEntityType.DISPLAY_PREFS, ::applyDisplayPrefs)
        pullTable(SyncEntityType.ACCOUNT_PROFILE, ::applyAccountProfile)
        pullTable(SyncEntityType.CUSTOM_EXERCISE) { applyCustomExercise(it, keptCustomLifts) }
        pullTable(SyncEntityType.EXERCISE_MUSCLE) { applyExerciseMuscle(it, keptCustomLifts) }
        pullTable(SyncEntityType.BODYWEIGHT_ENTRY, ::applyBodyweightEntry)
        pullTable(SyncEntityType.ACTIVITY_SESSION, ::applyActivitySession)
        pullTable(SyncEntityType.ACTIVITY_TEMPLATE, ::applyActivityTemplate)
        pullTable(SyncEntityType.ACTIVITY_BLOCK, ::applyActivityBlock)
        pullTable(SyncEntityType.ACTIVITY_STRENGTH_SET, ::applyStrengthSet)
        pullTable(SyncEntityType.ACTIVITY_CARDIO_INTERVAL, ::applyCardioInterval)
        pullTable(SyncEntityType.SCHEDULE_RULE, ::applyScheduleRule)
        pullTable(SyncEntityType.SCHEDULE_OCCURRENCE, ::applyScheduleOccurrence)
        pullTable(SyncEntityType.ROUTINE, ::applyRoutine)
        pullTable(SyncEntityType.ROUTINE_EXERCISE, ::applyRoutineExercise)
        pullTable(SyncEntityType.PROGRAM_CYCLE, ::applyProgramCycle)
        pullTable(SyncEntityType.MICRO_ROUTINE_CHECKIN, ::applyMicroRoutineCheckin)
        pullTable(SyncEntityType.CAPABILITY_BENCHMARK, ::applyCapabilityBenchmark)
        retryKeptCustomLiftDeletes(keptCustomLifts)
    }

    /**
     * A lift deleted on another phone was first taken out of every routine there (the app
     * refuses the delete otherwise), but routine lifts are pulled after custom lifts. So a
     * delete refused mid-pass is usually refused only by a routine lift whose own delete was
     * still to come, and it is tried once more here. Only a lift this phone's history still
     * uses stays. Its muscle credits go with it when it goes (ON DELETE CASCADE).
     */
    private suspend fun retryKeptCustomLiftDeletes(kept: Set<String>) {
        for (exerciseId in kept) {
            if (!deleteCustomUnlessUsed(exerciseId)) {
                AppLog.w(TAG, "Kept custom exercise $exerciseId: this phone's history still uses it")
            }
        }
    }

    /**
     * Deletes a custom lift, or keeps it when a row on this phone still points at it: finished
     * sets, session cards and routine lifts hold RESTRICT keys to `exercises`. Returns whether
     * the lift is gone. Any other constraint failure still throws.
     */
    private suspend fun deleteCustomUnlessUsed(exerciseId: String): Boolean = try {
        exerciseDao.deleteCustom(exerciseId)
        true
    } catch (refused: SQLiteConstraintException) {
        if (refused.message?.contains(FOREIGN_KEY, ignoreCase = true) != true) throw refused
        false
    }

    private suspend fun pullTable(
        type: SyncEntityType,
        apply: suspend (String) -> Long,
    ) {
        val initialCursor = syncDao.getCursor(type.remoteTable)?.lastPulledUpdatedAtMs ?: 0L
        var watermark = initialCursor
        while (true) {
            val rows = remote.pullUpdatedSince(type, watermark, activeUserId)
            if (rows.isEmpty()) break
            for (json in rows) {
                val appliedAt = apply(json)
                if (appliedAt > watermark) watermark = appliedAt
            }
            if (rows.size < SYNC_PULL_PAGE_SIZE) break
        }
        if (watermark > initialCursor) {
            syncDao.upsertCursor(
                SyncTableCursorEntity(tableName = type.remoteTable, lastPulledUpdatedAtMs = watermark),
            )
        }
    }

    /**
     * A routine upload of a live weigh-in omits the delete column. PostgREST then
     * rewrites the row clock and leaves a cloud delete in place, and the next pull
     * can erase the newer local day. The queued JSON can also be older than the
     * day now stored (a restore queues the pre-restore snapshot). Read the cloud
     * day, then send the day actually stored. A newer delete is applied here,
     * because the pull cursor may already be past it. An older delete is cleared
     * explicitly.
     */
    private suspend fun bodyweightUpsertPayload(payload: String): String? {
        val queued = decodeSync<RemoteBodyweightEntryRow>(payload)
        val stored = bodyweightDao.getAll().firstOrNull { it.epochDay == queued.epochDay }
        val server = currentBodyweightRemote(queued.epochDay)
        if (stored == null) {
            // The day was removed after this upload was queued. Dropping it lets the
            // next pull put the cloud day back. A newer cloud day is kept instead.
            if (server == null || server.deletedAtMs != null) return null
            if (server.updatedAtMs > queued.updatedAtMs) {
                adoptRemoteBodyweight(server)
                return null
            }
            val deletedAtMs = nowMillis().coerceAtLeast(server.updatedAtMs + 1L)
            return encodeSyncKeepingNulls(
                queued.copy(updatedAtMs = deletedAtMs, deletedAtMs = deletedAtMs),
            )
        }
        // A restore queues a publish time later than the original weigh-in, so the
        // decision is not stuck on the old recorded clock.
        val publishAt = maxOf(stored.recordedAtMs, queued.updatedAtMs)
        val deletedAtMs = server?.deletedAtMs
        if (deletedAtMs != null && !SyncRevision.recordedWeighInBeatsDelete(publishAt, deletedAtMs)) {
            applyBodyweightDeleteNow(queued.epochDay, deletedAtMs)
            return null
        }
        if (server != null && deletedAtMs == null && server.updatedAtMs > publishAt) {
            adoptRemoteBodyweight(server)
            return null
        }
        val updatedAtMs = if (server == null || publishAt > server.updatedAtMs) {
            publishAt
        } else {
            server.updatedAtMs + 1L
        }
        return encodeSyncKeepingNulls(
            stored.toRemote(queued.userId).copy(updatedAtMs = updatedAtMs, deletedAtMs = null),
        )
    }

    private suspend fun currentBodyweightRemote(epochDay: Long): RemoteBodyweightEntryRow? =
        remote.fetchEq(SyncEntityType.BODYWEIGHT_ENTRY, "epoch_day", epochDay.toString())
            .map { decodeSync<RemoteBodyweightEntryRow>(it) }
            .maxByOrNull { it.updatedAtMs }

    private suspend fun adoptRemoteBodyweight(remote: RemoteBodyweightEntryRow) {
        bodyweightDao.upsert(remote.toEntity())
        val remaining = bodyweightDao.getAll().map { row ->
            BodyweightEntry(row.epochDay, row.kg, row.recordedAtMs, row.zoneId, row.offsetSeconds)
        }
        settingsStore.data.edit { prefs ->
            prefs[BODYWEIGHT_LOG] = BodyweightLog.encode(remaining)
            if (prefs.contains(BODYWEIGHT_KG)) {
                val current = BodyweightLog.latest(remaining)?.kg
                if (current == null) prefs.remove(BODYWEIGHT_KG) else prefs[BODYWEIGHT_KG] = current
            }
        }
    }

    private suspend fun applyBodyweightDeleteNow(epochDay: Long, deletedAtMs: Long) {
        onDownloadedBodyweightDelete?.let { handler ->
            handler(epochDay, deletedAtMs)
            return
        }
        val local = bodyweightDao.getAll().firstOrNull { it.epochDay == epochDay }
        if (local != null && SyncRevision.recordedWeighInBeatsDelete(local.recordedAtMs, deletedAtMs)) return
        bodyweightDao.deleteDay(epochDay)
        val remaining = bodyweightDao.getAll().map { row ->
            BodyweightEntry(row.epochDay, row.kg, row.recordedAtMs, row.zoneId, row.offsetSeconds)
        }
        settingsStore.data.edit { prefs ->
            prefs[BODYWEIGHT_LOG] = BodyweightLog.encode(remaining)
            if (prefs.contains(BODYWEIGHT_KG)) {
                val current = BodyweightLog.latest(remaining)?.kg
                if (current == null) prefs.remove(BODYWEIGHT_KG) else prefs[BODYWEIGHT_KG] = current
            }
        }
    }

    private suspend fun hasPendingChild(type: SyncEntityType, entityId: String): Boolean =
        syncDao.hasPendingForEntity(type.name, entityId)

    private suspend fun activityBlockParentExists(remote: RemoteActivityBlockRow): Boolean {
        remote.sessionId?.let { return activityDao.getSessionRow(it) != null }
        remote.templateId?.let { return activityDao.getTemplateRow(it) != null }
        return false
    }

    private suspend fun applyActivitySession(json: String): Long {
        val remote = decodeSync<RemoteActivitySessionRow>(json)
        if (remote.deletedAtMs != null) {
            activityDao.deleteSession(remote.id)
            return remote.updatedAtMs
        }
        if (remote.status == "ACTIVE") return remote.updatedAtMs
        val local = activityDao.getSessionRow(remote.id)
        val localVersion = SyncEntityVersion(
            revision = local?.revision ?: -1L,
            updatedAtMs = local?.updatedAtMs ?: -1L,
        )
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        // Remote gym_id wins when present. A null remote value keeps the local
        // assignment so older cloud rows, written before the column existed,
        // cannot wipe a gym already stored on the phone.
        val merged = remote.toEntity().copy(gymId = remote.gymId ?: local?.gymId)
        activityDao.upsertSessionInPlace(merged)
        return remote.updatedAtMs
    }

    private suspend fun applyActivityBlock(json: String): Long {
        val remote = decodeSync<RemoteActivityBlockRow>(json)
        val queued = hasPendingChild(SyncEntityType.ACTIVITY_BLOCK, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            activityDao.deleteBlock(remote.id)
            return remote.updatedAtMs
        }
        if (!activityBlockParentExists(remote)) {
            return remote.updatedAtMs
        }
        activityDao.upsertBlockInPlace(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyStrengthSet(json: String): Long {
        val remote = decodeSync<RemoteStrengthSetRow>(json)
        val queued = hasPendingChild(SyncEntityType.ACTIVITY_STRENGTH_SET, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            activityDao.deleteStrengthSet(remote.id)
            return remote.updatedAtMs
        }
        if (activityDao.getBlock(remote.blockId) == null) {
            return remote.updatedAtMs
        }
        activityDao.upsertStrengthSetInPlace(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyCardioInterval(json: String): Long {
        val remote = decodeSync<RemoteCardioIntervalRow>(json)
        val queued = hasPendingChild(SyncEntityType.ACTIVITY_CARDIO_INTERVAL, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            activityDao.deleteCardioInterval(remote.id)
            return remote.updatedAtMs
        }
        if (activityDao.getBlock(remote.blockId) == null) {
            return remote.updatedAtMs
        }
        activityDao.upsertCardioIntervalInPlace(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyScheduleRule(json: String): Long {
        val remote = decodeSync<RemoteScheduleRuleRow>(json)
        if (remote.deletedAtMs != null) {
            plannerDao.deleteRule(remote.id)
            return remote.updatedAtMs
        }
        val local = plannerDao.getRule(remote.id)
        val localVersion = SyncEntityVersion(0L, local?.updatedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        plannerDao.upsertRule(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyScheduleOccurrence(json: String): Long {
        val remote = decodeSync<RemoteScheduleOccurrenceRow>(json)
        if (remote.deletedAtMs != null) {
            plannerDao.deleteOccurrence(remote.id)
            return remote.updatedAtMs
        }
        val local = plannerDao.getOccurrence(remote.id)
        val localVersion = SyncEntityVersion(0L, local?.updatedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        plannerDao.upsertOccurrence(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyActivityTemplate(json: String): Long {
        val remote = decodeSync<RemoteActivityTemplateRow>(json)
        if (remote.deletedAtMs != null) {
            activityDao.deleteTemplate(remote.id)
            return remote.updatedAtMs
        }
        val local = activityDao.getTemplateRow(remote.id)
        val localVersion = SyncEntityVersion(0L, local?.updatedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        activityDao.upsertTemplateInPlace(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyRoutine(json: String): Long {
        val remote = decodeSync<RemoteRoutineRow>(json)
        if (remote.deletedAtMs != null) {
            routineDao.deleteRoutine(remote.id)
            return remote.updatedAtMs
        }
        val local = routineDao.getById(remote.id)?.routine
        val localVersion = SyncEntityVersion(0L, local?.updatedAt ?: -1L)
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        routineDao.upsertRoutineInPlace(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyRoutineExercise(json: String): Long {
        val remote = decodeSync<RemoteRoutineExerciseRow>(json)
        val queued = hasPendingChild(SyncEntityType.ROUTINE_EXERCISE, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            routineDao.deleteRoutineExercise(remote.id)
            return remote.updatedAtMs
        }
        if (routineDao.getById(remote.routineId) == null) {
            return remote.updatedAtMs
        }
        routineDao.upsertRoutineExercise(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyCustomExercise(json: String, keptCustomLifts: MutableSet<String>): Long {
        val remote = decodeSync<RemoteCustomExerciseRow>(json)
        val queued = hasPendingChild(SyncEntityType.CUSTOM_EXERCISE, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            // A refusal used to throw here, which stopped every table after this one on every
            // pass. The lift stays for now and is tried again once routine lifts are pulled.
            if (!deleteCustomUnlessUsed(remote.id)) keptCustomLifts += remote.id
            return remote.updatedAtMs
        }
        val local = exerciseDao.getById(remote.id)
        if (local != null && !local.isCustom) {
            return remote.updatedAtMs
        }
        val localVersion = SyncEntityVersion(0L, local?.updatedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(remote.revision, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        if (local == null) {
            exerciseDao.insert(remote.toEntity())
        } else {
            exerciseDao.update(remote.toEntity())
        }
        return remote.updatedAtMs
    }

    private suspend fun applyExerciseMuscle(json: String, keptCustomLifts: Set<String>): Long {
        val remote = decodeSync<RemoteExerciseMuscleRow>(json)
        val entityId = syncExerciseMuscleEntityId(remote.exerciseId, remote.muscleKey)
        val queued = hasPendingChild(SyncEntityType.EXERCISE_MUSCLE, entityId)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            // A lift delete sends its credit deletes with it. A lift this phone kept keeps its
            // credits, or it would stay in history crediting no muscle; if the end-of-pass
            // retry deletes it, they cascade away with it.
            if (remote.exerciseId !in keptCustomLifts) {
                catalogDao.deleteCredit(remote.exerciseId, remote.muscleKey)
            }
            return remote.updatedAtMs
        }
        val parent = exerciseDao.getById(remote.exerciseId)
        if (parent == null || !parent.isCustom) {
            return remote.updatedAtMs
        }
        catalogDao.insertCredits(listOf(remote.toEntity()))
        return remote.updatedAtMs
    }

    private suspend fun applyMeasurableGoal(json: String): Long {
        val remote = decodeSync<RemoteMeasurableGoalRow>(json)
        val queued = hasPendingChild(SyncEntityType.MEASURABLE_GOAL, remote.id)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            goalDao.delete(remote.id)
            return remote.updatedAtMs
        }
        val local = goalDao.getAll().firstOrNull { it.id == remote.id }
        val localVersion = SyncEntityVersion(0L, local?.updatedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(0L, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        goalDao.upsert(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyCoachPrefs(json: String): Long {
        val remote = decodeSync<RemoteCoachPrefsRow>(json)
        return applySingletonPrefs(
            type = SyncEntityType.COACH_PREFS,
            userId = remote.userId,
            remoteUpdatedAtMs = remote.updatedAtMs,
            localUpdatedAtMs = SyncAccountPrefs.coachUpdatedAtMs(settingsStore.snapshot()),
        ) {
            SyncAccountPrefs.applyCoachRemote(settingsStore, remote)
        }
    }

    private suspend fun applyReminderPrefs(json: String): Long {
        val remote = decodeSync<RemoteReminderPrefsRow>(json)
        return applySingletonPrefs(
            type = SyncEntityType.REMINDER_PREFS,
            userId = remote.userId,
            remoteUpdatedAtMs = remote.updatedAtMs,
            localUpdatedAtMs = SyncAccountPrefs.reminderUpdatedAtMs(settingsStore.snapshot()),
        ) {
            SyncAccountPrefs.applyReminderRemote(settingsStore, remote)
        }
    }

    private suspend fun applyDisplayPrefs(json: String): Long {
        val remote = decodeSync<RemoteDisplayPrefsRow>(json)
        return applySingletonPrefs(
            type = SyncEntityType.DISPLAY_PREFS,
            userId = remote.userId,
            remoteUpdatedAtMs = remote.updatedAtMs,
            localUpdatedAtMs = SyncAccountPrefs.displayUpdatedAtMs(settingsStore.snapshot()),
        ) {
            SyncAccountPrefs.applyDisplayRemote(settingsStore, remote)
        }
    }

    private suspend fun applyAccountProfile(json: String): Long {
        val remote = decodeSync<RemoteAccountProfileRow>(json)
        return applySingletonPrefs(
            type = SyncEntityType.ACCOUNT_PROFILE,
            userId = remote.userId,
            remoteUpdatedAtMs = remote.updatedAtMs,
            localUpdatedAtMs = SyncAccountPrefs.accountProfileUpdatedAtMs(settingsStore.snapshot()),
        ) {
            SyncAccountPrefs.applyAccountProfileRemote(settingsStore, remote)
        }
    }

    private suspend fun applySingletonPrefs(
        type: SyncEntityType,
        userId: String,
        remoteUpdatedAtMs: Long,
        localUpdatedAtMs: Long,
        apply: suspend () -> Unit,
    ): Long {
        val entityId = syncAccountPrefsEntityId(userId)
        val queued = hasPendingChild(type, entityId)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remoteUpdatedAtMs
        }
        val localVersion = SyncEntityVersion(0L, localUpdatedAtMs)
        val remoteVersion = SyncEntityVersion(0L, remoteUpdatedAtMs)
        if (localUpdatedAtMs > 0L && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remoteUpdatedAtMs
        }
        apply()
        return remoteUpdatedAtMs
    }

    private suspend fun applyBodyweightEntry(json: String): Long {
        val remote = decodeSync<RemoteBodyweightEntryRow>(json)
        val entityId = syncBodyweightEntityId(remote.epochDay)
        val queued = hasPendingChild(SyncEntityType.BODYWEIGHT_ENTRY, entityId)
        if (!SyncChildRow.remoteAppliesWhenNotLocallyQueued(queued)) {
            return remote.updatedAtMs
        }
        if (remote.deletedAtMs != null) {
            applyBodyweightDeleteNow(remote.epochDay, remote.deletedAtMs)
            return remote.updatedAtMs
        }
        val local = bodyweightDao.getAll().firstOrNull { it.epochDay == remote.epochDay }
        val localVersion = SyncEntityVersion(0L, local?.recordedAtMs ?: -1L)
        val remoteVersion = SyncEntityVersion(0L, remote.updatedAtMs)
        if (local != null && !SyncRevision.remoteWins(localVersion, remoteVersion)) {
            return remote.updatedAtMs
        }
        bodyweightDao.upsert(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyProgramCycle(json: String): Long {
        val remote = decodeSync<RemoteProgramCycleRow>(json)
        if (!belongsToActiveUser(remote.userId)) return remote.updatedAtMs
        val dao = programCycleDao ?: return remote.updatedAtMs
        if (remote.deletedAtMs != null) {
            val localActive = dao.get(remote.id)
            if (localActive != null &&
                ProgramCycleStatus.fromStorage(localActive.status) == ProgramCycleStatus.ACTIVE
            ) {
                return remote.updatedAtMs
            }
            dao.delete(remote.id)
            return remote.updatedAtMs
        }
        val local = dao.get(remote.id)
        if (local != null && !SyncRevision.laterSaveWins(local.updatedAtMs, remote.updatedAtMs)) {
            return remote.updatedAtMs
        }
        val incoming = remote.toEntity()
        val storedStatus = ProgramAcceptPolicy.storedStatus(
            incoming = ProgramAcceptPolicy.Incoming(
                id = incoming.id,
                status = ProgramCycleStatus.fromStorage(incoming.status),
            ),
            localSameId = local?.let {
                ProgramAcceptPolicy.Local(
                    it.id,
                    ProgramCycleStatus.fromStorage(it.status),
                )
            },
            active = dao.getActive()?.let {
                ProgramAcceptPolicy.Local(
                    it.id,
                    ProgramCycleStatus.fromStorage(it.status),
                )
            },
        )
        dao.upsert(incoming.copy(status = storedStatus.name))
        return remote.updatedAtMs
    }

    private suspend fun applyMicroRoutineCheckin(json: String): Long {
        val remote = decodeSync<RemoteMicroRoutineCheckinRow>(json)
        if (!belongsToActiveUser(remote.userId)) return remote.updatedAtMs
        val dao = microRoutineCheckinDao ?: return remote.updatedAtMs
        if (remote.deletedAtMs != null) {
            dao.delete(remote.id)
            return remote.updatedAtMs
        }
        val local = dao.get(remote.id)
        if (local != null && !SyncRevision.laterSaveWins(local.updatedAtMs, remote.updatedAtMs)) {
            return remote.updatedAtMs
        }
        dao.upsert(remote.toEntity())
        return remote.updatedAtMs
    }

    private suspend fun applyCapabilityBenchmark(json: String): Long {
        val remote = decodeSync<RemoteCapabilityBenchmarkRow>(json)
        if (!belongsToActiveUser(remote.userId)) return remote.updatedAtMs
        val dao = capabilityBenchmarkDao ?: return remote.updatedAtMs
        val cycleDao = programCycleDao
        if (remote.deletedAtMs != null) {
            dao.delete(remote.id)
            return remote.updatedAtMs
        }
        if (cycleDao != null && cycleDao.get(remote.cycleId) == null) {
            return remote.updatedAtMs
        }
        val local = dao.get(remote.id)
        if (local != null && !SyncRevision.laterSaveWins(local.updatedAtMs, remote.updatedAtMs)) {
            return remote.updatedAtMs
        }
        dao.upsert(remote.toEntity())
        return remote.updatedAtMs
    }

    private fun belongsToActiveUser(rowUserId: String): Boolean {
        val expected = activeUserId ?: return true
        return rowUserId == expected
    }

    companion object {
        const val MAX_OUTBOX_ATTEMPTS = 5
        private const val TAG = "PT/Sync"
        private const val BATCH_SIZE = 32

        // In SQLite's message for a foreign-key refusal on the framework driver and Robolectric.
        private const val FOREIGN_KEY = "FOREIGN KEY"
    }
}

package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.data.local.dao.ActivityDao
import com.sinura.personaltrainer.data.local.dao.SyncDao
import com.sinura.personaltrainer.data.local.entity.BodyweightEntryEntity
import com.sinura.personaltrainer.data.local.entity.ExerciseEntity
import com.sinura.personaltrainer.data.local.entity.ExerciseMuscleEntity
import com.sinura.personaltrainer.data.local.entity.RoutineEntity
import com.sinura.personaltrainer.data.local.entity.RoutineExerciseEntity
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.MeasurableGoalEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleOccurrenceEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleRuleEntity
import com.sinura.personaltrainer.data.local.entity.SyncOutboxEntity
import com.sinura.personaltrainer.data.local.relation.ActivityTemplateGraph
import com.sinura.personaltrainer.domain.SyncEntityType
import com.sinura.personaltrainer.domain.SyncOutboxOperation
import java.util.UUID

/**
 * Enqueues durable sync work. Called after local commits; never throws into UI paths.
 */
class SyncOutboxWriter(
    private val syncDao: SyncDao,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun enqueueCompletedSession(activityDao: ActivityDao, sessionId: String, userId: String) {
        val graph = activityDao.getSessionGraph(sessionId) ?: return
        val session = graph.session
        if (session.status == "ACTIVE") return
        val sessionRow = session.toRemote(userId)
        enqueue(
            SyncEntityType.ACTIVITY_SESSION,
            session.id,
            SyncOutboxOperation.UPSERT,
            encodeSyncKeepingNulls(sessionRow),
        )
        val updatedAtMs = session.updatedAtMs
        graph.blocks.forEach { blockGraph ->
            val block = blockGraph.block
            enqueue(
                SyncEntityType.ACTIVITY_BLOCK,
                block.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(block.toRemote(userId, updatedAtMs)),
            )
            blockGraph.strengthSets.forEach { set ->
                enqueue(
                    SyncEntityType.ACTIVITY_STRENGTH_SET,
                    set.id,
                    SyncOutboxOperation.UPSERT,
                    encodeSync(set.toRemote(userId, set.completedAtMs)),
                )
            }
            blockGraph.cardioIntervals.forEach { interval ->
                enqueue(
                    SyncEntityType.ACTIVITY_CARDIO_INTERVAL,
                    interval.id,
                    SyncOutboxOperation.UPSERT,
                    encodeSync(interval.toRemote(userId, updatedAtMs)),
                )
            }
        }
    }

    suspend fun enqueueSessionDelete(
        userId: String,
        sessionId: String,
        revision: Long,
        updatedAtMs: Long,
        deletedAtMs: Long,
    ) {
        val tombstone = RemoteActivitySessionRow(
            id = sessionId,
            userId = userId,
            status = "COMPLETED",
            origin = "",
            source = "",
            title = "",
            notes = "",
            performedStartInstantMs = 0L,
            performedStartZoneId = "UTC",
            performedStartOffsetSeconds = 0,
            performedStartLocalEpochDay = 0L,
            performedEndInstantMs = null,
            performedEndZoneId = null,
            performedEndOffsetSeconds = null,
            performedEndLocalEpochDay = null,
            templateId = null,
            occurrenceId = null,
            createdAtMs = deletedAtMs,
            updatedAtMs = updatedAtMs,
            revision = revision,
            gymId = null,
            deletedAtMs = deletedAtMs,
        )
        enqueue(
            SyncEntityType.ACTIVITY_SESSION,
            sessionId,
            SyncOutboxOperation.DELETE,
            encodeSync(tombstone),
        )
    }

    suspend fun enqueueScheduleRules(userId: String, rules: List<ScheduleRuleEntity>) {
        rules.forEach { rule ->
            enqueue(
                SyncEntityType.SCHEDULE_RULE,
                rule.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(rule.toRemote(userId)),
            )
        }
    }

    suspend fun enqueueScheduleOccurrences(userId: String, rows: List<ScheduleOccurrenceEntity>) {
        rows.forEach { row ->
            enqueue(
                SyncEntityType.SCHEDULE_OCCURRENCE,
                row.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(row.toRemote(userId)),
            )
        }
    }

    suspend fun enqueueRuleDelete(userId: String, rule: ScheduleRuleEntity, deletedAtMs: Long) {
        enqueue(
            SyncEntityType.SCHEDULE_RULE,
            rule.id,
            SyncOutboxOperation.DELETE,
            encodeSync(rule.toRemote(userId, deletedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueOccurrenceDelete(userId: String, row: ScheduleOccurrenceEntity, deletedAtMs: Long) {
        enqueue(
            SyncEntityType.SCHEDULE_OCCURRENCE,
            row.id,
            SyncOutboxOperation.DELETE,
            encodeSync(row.toRemote(userId, deletedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueAllRoutines(
        userId: String,
        routines: List<RoutineEntity>,
        exercises: List<RoutineExerciseEntity>,
    ) {
        val updatedAtByRoutine = routines.associate { it.id to it.updatedAt }
        routines.forEach { routine ->
            enqueue(
                SyncEntityType.ROUTINE,
                routine.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(routine.toRemote(userId)),
            )
        }
        exercises.forEach { item ->
            val parentUpdatedAt = updatedAtByRoutine[item.routineId] ?: nowMillis()
            enqueue(
                SyncEntityType.ROUTINE_EXERCISE,
                item.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(item.toRemote(userId, updatedAtMs = parentUpdatedAt)),
            )
        }
    }

    suspend fun enqueueRoutineDelete(userId: String, routine: RoutineEntity, deletedAtMs: Long) {
        enqueue(
            SyncEntityType.ROUTINE,
            routine.id,
            SyncOutboxOperation.DELETE,
            encodeSync(routine.toRemote(userId, deletedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueRoutineExerciseDelete(
        userId: String,
        item: RoutineExerciseEntity,
        updatedAtMs: Long,
        deletedAtMs: Long,
    ) {
        enqueue(
            SyncEntityType.ROUTINE_EXERCISE,
            item.id,
            SyncOutboxOperation.DELETE,
            encodeSync(item.toRemote(userId, updatedAtMs = updatedAtMs, deletedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueAllTemplates(userId: String, templates: List<ActivityTemplateGraph>) {
        templates.forEach { graph ->
            val template = graph.template
            enqueue(
                SyncEntityType.ACTIVITY_TEMPLATE,
                template.id,
                SyncOutboxOperation.UPSERT,
                encodeSync(template.toRemote(userId)),
            )
            graph.blocks.forEach { blockGraph ->
                val block = blockGraph.block
                enqueue(
                    SyncEntityType.ACTIVITY_BLOCK,
                    block.id,
                    SyncOutboxOperation.UPSERT,
                    encodeSync(block.toRemote(userId, template.updatedAtMs)),
                )
                blockGraph.strengthSets.forEach { set ->
                    enqueue(
                        SyncEntityType.ACTIVITY_STRENGTH_SET,
                        set.id,
                        SyncOutboxOperation.UPSERT,
                        encodeSync(set.toRemote(userId, set.completedAtMs)),
                    )
                }
                blockGraph.cardioIntervals.forEach { interval ->
                    enqueue(
                        SyncEntityType.ACTIVITY_CARDIO_INTERVAL,
                        interval.id,
                        SyncOutboxOperation.UPSERT,
                        encodeSync(interval.toRemote(userId, template.updatedAtMs)),
                    )
                }
            }
        }
    }

    suspend fun enqueueCustomExerciseUpsert(
        userId: String,
        exercise: ExerciseEntity,
        muscles: List<ExerciseMuscleEntity>,
        createdAtMs: Long,
    ) {
        val updatedAtMs = exercise.updatedAtMs
        enqueue(
            SyncEntityType.CUSTOM_EXERCISE,
            exercise.id,
            SyncOutboxOperation.UPSERT,
            encodeSync(exercise.toCustomRemote(userId, createdAtMs)),
        )
        muscles.forEach { muscle ->
            enqueue(
                SyncEntityType.EXERCISE_MUSCLE,
                syncExerciseMuscleEntityId(muscle.exerciseId, muscle.muscleKey),
                SyncOutboxOperation.UPSERT,
                encodeSync(muscle.toRemote(userId, updatedAtMs)),
            )
        }
    }

    suspend fun enqueueAllCustomExercises(
        userId: String,
        exercises: List<ExerciseEntity>,
        muscles: List<ExerciseMuscleEntity>,
    ) {
        val creditsByExercise = muscles.groupBy { it.exerciseId }
        exercises.forEach { exercise ->
            enqueueCustomExerciseUpsert(
                userId = userId,
                exercise = exercise,
                muscles = creditsByExercise[exercise.id].orEmpty(),
                createdAtMs = exercise.updatedAtMs,
            )
        }
    }

    suspend fun enqueueCustomExerciseDelete(
        userId: String,
        exercise: ExerciseEntity,
        muscles: List<ExerciseMuscleEntity>,
        deletedAtMs: Long,
    ) {
        val updatedAtMs = deletedAtMs
        muscles.forEach { muscle ->
            enqueue(
                SyncEntityType.EXERCISE_MUSCLE,
                syncExerciseMuscleEntityId(muscle.exerciseId, muscle.muscleKey),
                SyncOutboxOperation.DELETE,
                encodeSync(muscle.toRemote(userId, updatedAtMs, deletedAtMs)),
            )
        }
        enqueue(
            SyncEntityType.CUSTOM_EXERCISE,
            exercise.id,
            SyncOutboxOperation.DELETE,
            encodeSync(
                exercise.copy(updatedAtMs = updatedAtMs).toCustomRemote(
                    userId,
                    createdAtMs = exercise.updatedAtMs,
                    deletedAtMs = deletedAtMs,
                ),
            ),
        )
    }

    suspend fun enqueueBodyweightUpsert(userId: String, entry: BodyweightEntryEntity) {
        enqueue(
            SyncEntityType.BODYWEIGHT_ENTRY,
            syncBodyweightEntityId(entry.epochDay),
            SyncOutboxOperation.UPSERT,
            encodeSyncKeepingNulls(entry.toRemote(userId)),
        )
    }

    suspend fun enqueueAllBodyweightEntries(userId: String, entries: List<BodyweightEntryEntity>) {
        entries.forEach { entry ->
            enqueueIfAbsent(
                SyncEntityType.BODYWEIGHT_ENTRY,
                syncBodyweightEntityId(entry.epochDay),
                SyncOutboxOperation.UPSERT,
                encodeSync(entry.toRemote(userId)),
            )
        }
    }

    /**
     * A restore is a new decision to keep these days, even when the weigh-in itself
     * is older than a delete that already synced. The publish time is that decision.
     * Pending deletes for those days are replaced.
     */
    suspend fun enqueueRestoredBodyweight(
        userId: String,
        entries: List<BodyweightEntryEntity>,
        publishedAtMs: Long,
    ) {
        val keep = entries.map { it.epochDay }.toSet()
        syncDao.pendingOfType(SyncEntityType.BODYWEIGHT_ENTRY.name).forEach { pending ->
            val day = pending.entityId.toLongOrNull() ?: return@forEach
            if (day in keep) return@forEach
            val queued = pending.payloadJson?.let { decodeSync<RemoteBodyweightEntryRow>(it) }
            val deletedAtMs = maxOf(queued?.deletedAtMs ?: 0L, queued?.updatedAtMs ?: 0L, publishedAtMs)
            val tombstone = (queued ?: RemoteBodyweightEntryRow(
                epochDay = day,
                userId = userId,
                kg = 0.0,
                recordedAtMs = publishedAtMs,
                zoneId = "UTC",
                offsetSeconds = 0,
                updatedAtMs = publishedAtMs,
            )).copy(updatedAtMs = deletedAtMs, deletedAtMs = deletedAtMs)
            enqueue(
                SyncEntityType.BODYWEIGHT_ENTRY,
                pending.entityId,
                SyncOutboxOperation.DELETE,
                encodeSyncKeepingNulls(tombstone),
            )
        }
        entries.forEach { entry ->
            val row = entry.toRemote(userId).copy(
                updatedAtMs = maxOf(entry.recordedAtMs, publishedAtMs),
                deletedAtMs = null,
            )
            enqueue(
                SyncEntityType.BODYWEIGHT_ENTRY,
                syncBodyweightEntityId(entry.epochDay),
                SyncOutboxOperation.UPSERT,
                encodeSyncKeepingNulls(row),
            )
        }
    }

    suspend fun enqueueBodyweightDelete(userId: String, entry: BodyweightEntryEntity, deletedAtMs: Long) {
        enqueue(
            SyncEntityType.BODYWEIGHT_ENTRY,
            syncBodyweightEntityId(entry.epochDay),
            SyncOutboxOperation.DELETE,
            encodeSyncKeepingNulls(entry.toRemote(userId, deletedAtMs)),
        )
    }

    suspend fun enqueueMeasurableGoalUpsert(userId: String, goal: MeasurableGoalEntity) {
        enqueue(
            SyncEntityType.MEASURABLE_GOAL,
            goal.id,
            SyncOutboxOperation.UPSERT,
            encodeSync(goal.toRemote(userId)),
        )
    }

    suspend fun enqueueAllMeasurableGoals(userId: String, goals: List<MeasurableGoalEntity>) {
        goals.forEach { enqueueMeasurableGoalUpsert(userId, it) }
    }

    suspend fun enqueueMeasurableGoalDelete(userId: String, goal: MeasurableGoalEntity, deletedAtMs: Long) {
        enqueue(
            SyncEntityType.MEASURABLE_GOAL,
            goal.id,
            SyncOutboxOperation.DELETE,
            encodeSync(goal.toRemote(userId, deletedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueCoachPrefs(userId: String, row: RemoteCoachPrefsRow) {
        enqueue(
            SyncEntityType.COACH_PREFS,
            syncAccountPrefsEntityId(userId),
            SyncOutboxOperation.UPSERT,
            encodeSync(row),
        )
    }

    suspend fun enqueueReminderPrefs(userId: String, row: RemoteReminderPrefsRow) {
        enqueue(
            SyncEntityType.REMINDER_PREFS,
            syncAccountPrefsEntityId(userId),
            SyncOutboxOperation.UPSERT,
            encodeSync(row),
        )
    }

    suspend fun enqueueDisplayPrefs(userId: String, row: RemoteDisplayPrefsRow) {
        enqueue(
            SyncEntityType.DISPLAY_PREFS,
            syncAccountPrefsEntityId(userId),
            SyncOutboxOperation.UPSERT,
            encodeSync(row),
        )
    }

    suspend fun enqueueAccountProfile(userId: String, row: RemoteAccountProfileRow) {
        enqueue(
            SyncEntityType.ACCOUNT_PROFILE,
            syncAccountPrefsEntityId(userId),
            SyncOutboxOperation.UPSERT,
            encodeSync(row),
        )
    }

    suspend fun enqueueMicroRoutineCheckin(userId: String, row: MicroRoutineCheckinEntity) {
        enqueue(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            row.id,
            SyncOutboxOperation.UPSERT,
            encodeSync(row.toRemote(userId)),
        )
    }

    suspend fun enqueueMicroRoutineCheckinDelete(
        userId: String,
        row: MicroRoutineCheckinEntity,
        deletedAtMs: Long,
    ) {
        enqueue(
            SyncEntityType.MICRO_ROUTINE_CHECKIN,
            row.id,
            SyncOutboxOperation.DELETE,
            encodeSync(row.toRemote(userId, deletedAtMs = deletedAtMs).copy(updatedAtMs = deletedAtMs)),
        )
    }

    suspend fun enqueueProgramCycle(userId: String, row: ProgramCycleEntity) {
        enqueue(
            SyncEntityType.PROGRAM_CYCLE,
            row.id,
            SyncOutboxOperation.UPSERT,
            encodeSync(row.toRemote(userId)),
        )
    }

    suspend fun enqueueCapabilityBenchmark(userId: String, row: CapabilityBenchmarkEntity) {
        enqueue(
            SyncEntityType.CAPABILITY_BENCHMARK,
            row.id,
            SyncOutboxOperation.UPSERT,
            encodeSync(row.toRemote(userId)),
        )
    }

    suspend fun enqueueAllPhase1(
        userId: String,
        checkins: List<MicroRoutineCheckinEntity>,
        cycles: List<ProgramCycleEntity>,
        benchmarks: List<CapabilityBenchmarkEntity>,
    ) {
        checkins.forEach { enqueueMicroRoutineCheckin(userId, it) }
        cycles.forEach { enqueueProgramCycle(userId, it) }
        benchmarks.forEach { enqueueCapabilityBenchmark(userId, it) }
    }

    suspend fun enqueueTemplateDelete(userId: String, templateId: String, updatedAtMs: Long, deletedAtMs: Long) {
        val tombstone = RemoteActivityTemplateRow(
            id = templateId,
            userId = userId,
            title = "",
            notes = "",
            createdAtMs = deletedAtMs,
            updatedAtMs = updatedAtMs,
            revision = 0L,
            deletedAtMs = deletedAtMs,
        )
        enqueue(
            SyncEntityType.ACTIVITY_TEMPLATE,
            templateId,
            SyncOutboxOperation.DELETE,
            encodeSync(tombstone),
        )
    }

    private suspend fun enqueueIfAbsent(
        type: SyncEntityType,
        entityId: String,
        operation: SyncOutboxOperation,
        payloadJson: String,
    ) {
        if (syncDao.hasPendingForEntity(type.name, entityId)) return
        enqueue(type, entityId, operation, payloadJson)
    }

    private suspend fun enqueue(
        type: SyncEntityType,
        entityId: String,
        operation: SyncOutboxOperation,
        payloadJson: String,
    ) {
        syncDao.deletePendingForEntity(type.name, entityId)
        syncDao.insertOutbox(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = type.name,
                entityId = entityId,
                operation = operation.name,
                payloadJson = payloadJson,
                createdAtMs = nowMillis(),
                attempts = 0,
                lastError = null,
            ),
        )
    }
}

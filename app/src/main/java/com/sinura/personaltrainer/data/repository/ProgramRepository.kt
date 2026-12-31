package com.sinura.personaltrainer.data.repository

import androidx.room.withTransaction
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.mapper.toDomain
import com.sinura.personaltrainer.data.mapper.toEntity
import com.sinura.personaltrainer.data.sync.SyncAuthoring
import com.sinura.personaltrainer.domain.CardioType
import com.sinura.personaltrainer.domain.CivilDate
import com.sinura.personaltrainer.domain.CivilDateTime
import com.sinura.personaltrainer.domain.DstGapPolicy
import com.sinura.personaltrainer.domain.DstOverlapChoice
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.GymSubstitution
import com.sinura.personaltrainer.domain.KinobodyLongTermPlanSeed
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.KinobodyRpt
import com.sinura.personaltrainer.domain.MissedWorkDecision
import com.sinura.personaltrainer.domain.OccurrenceGenerator
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.ProgramAcceptPolicy
import com.sinura.personaltrainer.domain.ProgramCycleStatus
import com.sinura.personaltrainer.domain.ProgramCycleWeeks
import com.sinura.personaltrainer.domain.ProgramDeload
import com.sinura.personaltrainer.domain.ProgramHistoryScope
import com.sinura.personaltrainer.domain.ProgramMissedWork
import com.sinura.personaltrainer.domain.ProgramSplitKind
import com.sinura.personaltrainer.domain.ProgramStandaloneCleanup
import com.sinura.personaltrainer.domain.ScheduleKind
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.ScheduleOccurrence
import com.sinura.personaltrainer.domain.ScheduleRule
import com.sinura.personaltrainer.domain.TimePort
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.ZonePolicy
import com.sinura.personaltrainer.util.IdFactory
import com.sinura.personaltrainer.util.JvmTime
import kotlinx.coroutines.flow.Flow

/**
 * Phone program builder on Room v9. Cycles live in `program_cycles`.
 * Dated work is written as schedule rules and occurrences. Accept never
 * runs while a session is live, and a proposed cycle never silently
 * replaces an active one.
 */
class ProgramRepository(
    private val database: TemperDatabase,
    private val routines: RoutineRepository,
    private val exercises: ExerciseRepository,
    private val time: TimePort = JvmTime,
    private val syncAuthoring: SyncAuthoring? = null,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val planner: PlannerRepository? = null,
) {
    fun observeCycles(): Flow<List<ProgramCycleEntity>> =
        database.programCycleDao().observeAll()

    suspend fun cycles(): List<ProgramCycleEntity> = database.programCycleDao().getAll()

    suspend fun active(): ProgramCycleEntity? = database.programCycleDao().getActive()

    suspend fun proposed(): ProgramCycleEntity? = database.programCycleDao().getProposed()

    suspend fun receiveAssigned(row: ProgramCycleEntity): ProgramCycleEntity {
        val stored = ProgramAcceptPolicy.storedStatus(
            incoming = ProgramAcceptPolicy.Incoming(
                id = row.id,
                status = ProgramCycleStatus.fromStorage(row.status),
            ),
            localSameId = database.programCycleDao().get(row.id)?.let {
                ProgramAcceptPolicy.Local(it.id, ProgramCycleStatus.fromStorage(it.status))
            },
            active = database.programCycleDao().getActive()?.let {
                ProgramAcceptPolicy.Local(it.id, ProgramCycleStatus.fromStorage(it.status))
            },
        )
        val next = row.copy(status = stored.name, updatedAtMs = nowMillis())
        database.withTransaction {
            database.programCycleDao().upsert(next)
            syncAuthoring?.onProgramCycleUpserted(next)
        }
        syncAuthoring?.requestSyncAfterCommit()
        return next
    }

    suspend fun proposeKinobody(
        startEpochDay: Long,
        gymId: String? = GymDisplay.COTRELLE_ID,
        id: String? = null,
    ): ProgramCycleEntity {
        val start = CivilDate.fromEpochDay(startEpochDay).previousOrSame(Weekday.MONDAY).epochDay
        val now = nowMillis()
        val row = ProgramCycleEntity(
            id = id ?: "cycle-${IdFactory.Uuid.newId()}",
            name = KinobodyProgram.NAME,
            splitKind = ProgramSplitKind.KINOBODY_AB.name,
            startEpochDay = start,
            weeks = ProgramCycleWeeks.LENGTH,
            currentWeek = 1,
            blockIndex = 1,
            isDeload = false,
            historyScope = ProgramHistoryScope.PER_GYM.name,
            gymId = gymId,
            status = ProgramCycleStatus.PROPOSED.name,
            createdAtMs = now,
            updatedAtMs = now,
        )
        return receiveAssigned(row)
    }

    suspend fun keepCurrent(proposedId: String) {
        val proposed = database.programCycleDao().get(proposedId) ?: return
        if (ProgramCycleStatus.fromStorage(proposed.status) != ProgramCycleStatus.PROPOSED) return
        val archived = proposed.copy(
            status = ProgramCycleStatus.ARCHIVED.name,
            updatedAtMs = nowMillis(),
        )
        database.withTransaction {
            database.programCycleDao().upsert(archived)
            syncAuthoring?.onProgramCycleUpserted(archived)
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    sealed interface AcceptOutcome {
        data class Accepted(val cycle: ProgramCycleEntity, val occurrenceCount: Int) : AcceptOutcome
        data object LiveSession : AcceptOutcome
        data object MissingProposal : AcceptOutcome
    }

    suspend fun accept(
        proposedId: String,
        sessionLive: Boolean,
        deviceZoneId: String = time.defaultZoneId(),
    ): AcceptOutcome {
        if (ProgramAcceptPolicy.acceptBlocked(sessionLive)) return AcceptOutcome.LiveSession
        val proposed = database.programCycleDao().get(proposedId)
            ?: return AcceptOutcome.MissingProposal
        if (ProgramCycleStatus.fromStorage(proposed.status) != ProgramCycleStatus.PROPOSED) {
            return AcceptOutcome.MissingProposal
        }
        val now = nowMillis()
        val accepted = proposed.copy(
            status = ProgramCycleStatus.ACTIVE.name,
            currentWeek = 1,
            blockIndex = 1,
            isDeload = false,
            updatedAtMs = now,
        )
        database.withTransaction {
            database.programCycleDao().getActive()?.let { current ->
                if (current.id != accepted.id) {
                    val archived = current.copy(
                        status = ProgramCycleStatus.ARCHIVED.name,
                        updatedAtMs = now,
                    )
                    database.programCycleDao().upsert(archived)
                    syncAuthoring?.onProgramCycleUpserted(archived)
                    skipFutureProgramWork(current.id, now)
                }
            }
            database.programCycleDao().upsert(accepted)
            syncAuthoring?.onProgramCycleUpserted(accepted)
        }
        val count = materialise(accepted, deviceZoneId, now)
        retireStandaloneStrength(cutoffMs = now)
        syncAuthoring?.requestSyncAfterCommit()
        return AcceptOutcome.Accepted(accepted, count)
    }

    /**
     * Idempotent cleanup for phones that already accepted Kinobody A/B
     * before leftover Upper / Lower rules were retired on accept.
     */
    suspend fun reconcileActiveStandaloneSchedule(): Boolean {
        val cycle = active() ?: return false
        if (ProgramSplitKind.fromStorage(cycle.splitKind) != ProgramSplitKind.KINOBODY_AB) {
            return false
        }
        val rules = database.plannerDao().getRules().map { it.toDomain() }
        val occurrences = database.plannerDao().getAllOccurrences().map { it.toDomain() }
        val cutoff = ProgramStandaloneCleanup.cutoffMs(
            cycleId = cycle.id,
            rules = rules,
            occurrences = occurrences,
            fallbackMs = cycle.updatedAtMs,
        )
        return retireStandaloneStrength(cutoffMs = cutoff)
    }

    suspend fun materialise(
        cycle: ProgramCycleEntity,
        deviceZoneId: String = time.defaultZoneId(),
        nowMs: Long = nowMillis(),
    ): Int {
        ensureRoutines(cycle.gymId)
        val days = KinobodyProgram.days(cycle.startEpochDay)
        val rules = mutableListOf<ScheduleRule>()
        val occurrences = mutableListOf<ScheduleOccurrence>()
        for (day in days) {
            if (day.zone2) {
                rules += zone2Rule(cycle.id, day, nowMs)
                occurrences += occurrence(rules.last(), day.epochDay, deviceZoneId, nowMs)
            }
            if (day.lift != null) {
                rules += strengthRule(cycle.id, day, nowMs)
                occurrences += occurrence(rules.last(), day.epochDay, deviceZoneId, nowMs)
            }
            if (day.intensiveCardio) {
                rules += intensiveRule(cycle.id, day, nowMs)
                occurrences += occurrence(rules.last(), day.epochDay, deviceZoneId, nowMs)
            }
        }
        val disabled = rules.map { it.copy(enabled = false, updatedAtMs = nowMs) }
        database.withTransaction {
            database.plannerDao().upsertRules(disabled.map { it.toEntity() })
            database.plannerDao().upsertOccurrences(occurrences.map { it.toEntity() })
            syncAuthoring?.onScheduleChanged()
        }
        return occurrences.size
    }

    /**
     * Phones that already accepted Kinobody still have weekday lunch
     * Zone 2 and Saturday intensive rows. Rewrite planned cardio to the
     * current seed. Done, skipped, missed, and moved rows stay.
     */
    suspend fun reconcileActiveKinobodyCardio(
        deviceZoneId: String = time.defaultZoneId(),
        nowMs: Long = nowMillis(),
    ): Boolean {
        val cycle = active() ?: return false
        if (ProgramSplitKind.fromStorage(cycle.splitKind) != ProgramSplitKind.KINOBODY_AB) {
            return false
        }
        val days = KinobodyProgram.days(cycle.startEpochDay)
        val desiredRules = mutableListOf<ScheduleRule>()
        val desiredOccurrences = mutableListOf<ScheduleOccurrence>()
        for (day in days) {
            if (day.zone2) {
                desiredRules += zone2Rule(cycle.id, day, nowMs)
                desiredOccurrences += occurrence(desiredRules.last(), day.epochDay, deviceZoneId, nowMs)
            }
            if (day.lift != null) {
                desiredRules += strengthRule(cycle.id, day, nowMs)
                desiredOccurrences += occurrence(desiredRules.last(), day.epochDay, deviceZoneId, nowMs)
            }
            if (day.intensiveCardio) {
                desiredRules += intensiveRule(cycle.id, day, nowMs)
                desiredOccurrences += occurrence(desiredRules.last(), day.epochDay, deviceZoneId, nowMs)
            }
        }
        val desiredIds = desiredRules.map { it.id }.toSet()
        val prefix = KinobodyProgram.RULE_PREFIX + cycle.id
        val existingOccurrences = database.plannerDao().getAllOccurrences().map { it.toDomain() }
        val existingRules = database.plannerDao().getRules().map { it.toDomain() }
        val existingById = existingOccurrences.associateBy { it.id }
        var changed = false
        database.withTransaction {
            existingOccurrences.forEach { occurrence ->
                if (!occurrence.ruleId.startsWith(prefix)) return@forEach
                if (occurrence.ruleId in desiredIds) return@forEach
                if (occurrence.status != OccurrenceStatus.PLANNED) return@forEach
                database.plannerDao().deleteOccurrence(occurrence.id)
                changed = true
            }
            val remaining = database.plannerDao().getAllOccurrences()
            existingRules.forEach { rule ->
                if (!rule.id.startsWith(prefix)) return@forEach
                if (rule.id in desiredIds) return@forEach
                if (remaining.none { it.ruleId == rule.id }) {
                    database.plannerDao().deleteRule(rule.id)
                    changed = true
                }
            }
            desiredRules.forEachIndexed { index, rule ->
                val occurrence = desiredOccurrences[index]
                val stored = existingById[occurrence.id]
                if (stored == null) {
                    database.plannerDao().upsertRule(rule.copy(enabled = false).toEntity())
                    database.plannerDao().upsertOccurrence(occurrence.toEntity())
                    changed = true
                }
            }
            if (changed) syncAuthoring?.onScheduleChanged()
        }
        return changed
    }

    suspend fun rptSuggestion(
        exerciseId: String,
        gymId: String?,
        unit: WeightUnit,
        todayEpochDay: Long,
        lighterWeek: Boolean,
    ): KinobodyRpt.Suggestion? {
        val cycle = active() ?: return null
        val exercise = exercises.getById(exerciseId) ?: return null
        val week = KinobodyProgram.weekOf(cycle.startEpochDay, todayEpochDay)
            .coerceIn(1, ProgramCycleWeeks.LENGTH)
        val rows = database.workoutDao().finishedWorkingSetsForExercises(listOf(exerciseId))
        val history = rows.map { row ->
            KinobodyRpt.HistoryRow(
                sessionId = row.sessionId,
                sessionGymId = row.sessionGymId,
                equipment = exercise.equipment,
                weightKg = row.weightKg,
                reps = row.reps,
                completedAt = row.completedAt,
                finishedAt = row.sessionFinishedAt,
                rpe = row.rpe,
                isWarmup = false,
            )
        }
        val spec = KinobodyLongTermPlanSeed.specMatching(exerciseId)
        val target = spec?.let { KinobodyLongTermPlanSeed.targetReps(it) } ?: 5
        return KinobodyRpt.suggest(
            exerciseId = exerciseId,
            exerciseName = exercise.name,
            equipment = exercise.equipment,
            loadType = exercise.loadType,
            gymId = gymId ?: cycle.gymId,
            history = history,
            targetReps = target,
            unit = unit,
            deload = ProgramDeload.isDeloadWeek(week),
            lighterWeek = lighterWeek,
        )
    }

    fun substitutions(gymId: String, exerciseIds: List<String>): List<GymSubstitution.Swap> =
        GymSubstitution.suggestAll(gymId, exerciseIds)

    suspend fun previewMissed(
        choice: ProgramMissedWork.ProgramMissChoice,
        todayEpochDay: Long,
        swapWithEpochDay: Long? = null,
        deviceZoneId: String = time.defaultZoneId(),
    ): ProgramMissedWork.Proposal? {
        val cycle = active() ?: return null
        val occurrences = database.plannerDao().getAllOccurrences().map { it.toDomain() }
        return ProgramMissedWork.propose(
            choice = choice,
            occurrences = occurrences,
            todayEpochDay = todayEpochDay,
            nowMs = nowMillis(),
            time = time,
            deviceZoneId = deviceZoneId,
            cycleStartEpochDay = cycle.startEpochDay,
            swapWithEpochDay = swapWithEpochDay,
        )
    }

    suspend fun confirmMissed(
        choice: ProgramMissedWork.ProgramMissChoice,
        todayEpochDay: Long,
        weekStartEpochDay: Long,
        swapWithEpochDay: Long? = null,
        deviceZoneId: String = time.defaultZoneId(),
    ): ProgramMissedWork.Proposal? {
        val proposal = previewMissed(choice, todayEpochDay, swapWithEpochDay, deviceZoneId)
            ?: return null
        val now = nowMillis()
        database.withTransaction {
            database.plannerDao().upsertOccurrences(proposal.occurrencesAfter.map { it.toEntity() })
            database.plannerDao().upsertDecision(
                MissedWorkDecision(
                    weekStartEpochDay = weekStartEpochDay,
                    choice = proposal.policyChoice,
                    decidedAtMs = now,
                ).toEntity(),
            )
            syncAuthoring?.onScheduleChanged()
        }
        syncAuthoring?.requestSyncAfterCommit()
        return proposal
    }

    private suspend fun retireStandaloneStrength(cutoffMs: Long): Boolean {
        val rules = database.plannerDao().getRules().map { it.toDomain() }
        val leftover = ProgramStandaloneCleanup.leftoverRules(rules, cutoffMs)
        val slots = database.scheduleDao().getAll().mapNotNull { it.toDomain() }
        val leftoverSlots = ProgramStandaloneCleanup.leftoverSlots(slots, cutoffMs)
        if (leftover.isEmpty() && leftoverSlots.isEmpty()) return false
        val now = nowMillis()
        val plannerRepo = planner
        if (plannerRepo != null) {
            plannerRepo.retireLeftoverStandaloneStrength(leftover.map { it.id }, now)
        } else {
            retireLeftoverWithoutPlanner(leftover.map { it.id }, now)
        }
        if (leftoverSlots.isNotEmpty()) {
            database.withTransaction {
                leftoverSlots.forEach { slot ->
                    database.scheduleDao().deleteById(slot.id)
                }
            }
        }
        return true
    }

    /**
     * Test fallback when [planner] is omitted. Production always injects
     * [PlannerRepository] so leftover reminders cancel with the rows.
     */
    private suspend fun retireLeftoverWithoutPlanner(ruleIds: List<String>, nowMs: Long) {
        if (ruleIds.isEmpty()) return
        database.withTransaction {
            for (ruleId in ruleIds.distinct()) {
                val occs = database.plannerDao().getOccurrencesForRule(ruleId)
                var keptHistory = false
                for (row in occs) {
                    if (ProgramStandaloneCleanup.isCompletedHistory(row.toDomain())) {
                        keptHistory = true
                        continue
                    }
                    database.plannerDao().deleteOccurrence(row.id)
                }
                if (keptHistory) {
                    val current = database.plannerDao().getRule(ruleId) ?: continue
                    if (current.enabled != 0) {
                        database.plannerDao().upsertRule(
                            current.copy(enabled = 0, updatedAtMs = nowMs),
                        )
                    }
                } else {
                    database.plannerDao().deleteRule(ruleId)
                }
            }
            syncAuthoring?.onScheduleChanged()
        }
    }

    private suspend fun skipFutureProgramWork(cycleId: String, nowMs: Long) {
        val rows = database.plannerDao().getAllOccurrences()
        val updated = rows.mapNotNull { entity ->
            val row = entity.toDomain()
            if (KinobodyProgram.cycleIdOf(row.ruleId) == cycleId &&
                row.status == OccurrenceStatus.PLANNED
            ) {
                row.copy(status = OccurrenceStatus.SKIPPED, updatedAtMs = nowMs).toEntity()
            } else {
                null
            }
        }
        if (updated.isNotEmpty()) {
            database.plannerDao().upsertOccurrences(updated)
        }
    }

    private suspend fun ensureRoutines(gymId: String?) {
        fill(
            routineId = KinobodyProgram.ROUTINE_A_ID,
            name = "Kinobody A",
            lifts = KinobodyLongTermPlanSeed.WORKOUT_A,
            legacyIds = KinobodyProgram.WORKOUT_A.map { it.exerciseId },
            gymId = gymId,
        )
        fill(
            routineId = KinobodyProgram.ROUTINE_B_ID,
            name = "Kinobody B",
            lifts = KinobodyLongTermPlanSeed.WORKOUT_B,
            legacyIds = KinobodyProgram.WORKOUT_B.map { it.exerciseId },
            gymId = gymId,
        )
    }

    private suspend fun fill(
        routineId: String,
        name: String,
        lifts: List<KinobodyLongTermPlanSeed.LiftSpec>,
        legacyIds: List<String>,
        gymId: String?,
    ) {
        routines.create(name = name, id = routineId)
        val desired = lifts.map { spec ->
            DesiredLift(spec = spec, exerciseId = resolvedExerciseId(spec, gymId))
        }
        val current = routines.getById(routineId)?.exercises.orEmpty().sortedBy { it.sortOrder }
        val currentIds = current.map { it.exercise.id }
        val desiredIds = desired.map { it.exerciseId }
        if (currentIds == desiredIds) return
        val legacy = legacyIds.toSet()
        val swappedLegacy = legacyIds.map { id ->
            gymId?.let { GymSubstitution.suggest(it, id)?.toExerciseId } ?: id
        }.toSet()
        val rewrite = current.isEmpty() ||
            currentIds.toSet() == legacy ||
            currentIds.toSet() == swappedLegacy
        if (rewrite) {
            current.forEach { routines.removeExercise(it.id, routineId) }
        }
        val existing = if (rewrite) {
            emptySet()
        } else {
            currentIds.toSet()
        }
        for (item in desired) {
            if (item.exerciseId in existing) continue
            val exercise = exercises.getById(item.exerciseId) ?: continue
            routines.addExercise(
                routineId = routineId,
                exercise = exercise,
                targetSets = item.spec.sets,
                targetReps = KinobodyLongTermPlanSeed.targetReps(item.spec),
                targetWeightKg = null,
                restSeconds = item.spec.restSeconds,
                targetSeconds = item.spec.holdSecondsMin,
                targetSecondsMax = item.spec.holdSecondsMax,
            )
        }
    }

    private fun resolvedExerciseId(
        spec: KinobodyLongTermPlanSeed.LiftSpec,
        gymId: String?,
    ): String {
        val sourceId = spec.exerciseId
        gymId?.let { GymSubstitution.suggest(it, sourceId)?.toExerciseId }?.let { return it }
        if (gymId != null && GymDisplay.isHome(gymId)) {
            spec.homeSwapId?.let { return it }
        }
        return sourceId
    }

    private data class DesiredLift(
        val spec: KinobodyLongTermPlanSeed.LiftSpec,
        val exerciseId: String,
    )

    private fun strengthRule(cycleId: String, day: KinobodyProgram.PlannedDay, nowMs: Long) =
        ScheduleRule(
            id = KinobodyProgram.ruleId(cycleId, day.epochDay, "strength"),
            weekday = day.weekday,
            hour = KinobodyProgram.STRENGTH_HOUR,
            minute = 0,
            modality = ScheduleModality.STRENGTH,
            zonePolicy = ZonePolicy.FOLLOW_DEVICE,
            routineId = if (day.lift == KinobodyProgram.LiftDay.A) {
                KinobodyProgram.ROUTINE_A_ID
            } else {
                KinobodyProgram.ROUTINE_B_ID
            },
            reminderOffsetMinutes = 0,
            enabled = true,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )

    private fun zone2Rule(cycleId: String, day: KinobodyProgram.PlannedDay, nowMs: Long) =
        ScheduleRule(
            id = KinobodyProgram.ruleId(cycleId, day.epochDay, "zone2"),
            weekday = day.weekday,
            hour = KinobodyProgram.ZONE2_HOUR,
            minute = 0,
            modality = ScheduleModality.CARDIO,
            zonePolicy = ZonePolicy.FOLLOW_DEVICE,
            templateId = ScheduleKind.cardio(CardioType.WALK),
            reminderOffsetMinutes = 0,
            enabled = true,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )

    private fun intensiveRule(cycleId: String, day: KinobodyProgram.PlannedDay, nowMs: Long) =
        ScheduleRule(
            id = KinobodyProgram.ruleId(cycleId, day.epochDay, "intensive"),
            weekday = day.weekday,
            hour = KinobodyProgram.INTENSIVE_HOUR,
            minute = 0,
            modality = ScheduleModality.CARDIO,
            zonePolicy = ZonePolicy.FOLLOW_DEVICE,
            templateId = ScheduleKind.cardio(CardioType.RUN),
            reminderOffsetMinutes = 0,
            enabled = true,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )

    private fun occurrence(
        rule: ScheduleRule,
        epochDay: Long,
        deviceZoneId: String,
        nowMs: Long,
    ): ScheduleOccurrence {
        val date = CivilDate.fromEpochDay(epochDay)
        val captured = time.resolveLocal(
            CivilDateTime(date, rule.hour, rule.minute),
            rule.resolveZoneId(deviceZoneId),
            overlap = DstOverlapChoice.EARLIER,
            gap = DstGapPolicy.SHIFT_FORWARD,
        )
        return ScheduleOccurrence(
            id = OccurrenceGenerator.occurrenceId(rule.id, epochDay),
            ruleId = rule.id,
            status = OccurrenceStatus.PLANNED,
            captured = captured,
            hour = rule.hour,
            minute = rule.minute,
            completedActivityId = null,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
    }
}

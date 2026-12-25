package com.sinura.personaltrainer.data.repository

import androidx.room.withTransaction
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.dao.PlannerDao
import com.sinura.personaltrainer.data.mapper.toDomain
import com.sinura.personaltrainer.data.mapper.toEntity
import com.sinura.personaltrainer.domain.DataHealth
import com.sinura.personaltrainer.domain.CapturedCivilTime
import com.sinura.personaltrainer.domain.CivilDate
import com.sinura.personaltrainer.domain.CivilDateTime
import com.sinura.personaltrainer.domain.DayBlockOrder
import com.sinura.personaltrainer.domain.MissedWorkChoice
import com.sinura.personaltrainer.domain.MissedWorkDecision
import com.sinura.personaltrainer.domain.MissedWorkPolicy
import com.sinura.personaltrainer.domain.MoveToToday
import com.sinura.personaltrainer.domain.OccurrenceGenerator
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.ProgramStandaloneCleanup
import com.sinura.personaltrainer.domain.ReminderDecision
import com.sinura.personaltrainer.domain.ReminderDelivery
import com.sinura.personaltrainer.domain.ReminderDeliveryStatus
import com.sinura.personaltrainer.domain.ReminderPolicy
import com.sinura.personaltrainer.domain.ReminderPreferences
import com.sinura.personaltrainer.domain.ReminderRebuildAction
import com.sinura.personaltrainer.domain.ReminderScheduler
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.ScheduleOccurrence
import com.sinura.personaltrainer.domain.ScheduleRule
import com.sinura.personaltrainer.domain.SlotRuleImport
import com.sinura.personaltrainer.domain.TimePort
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.domain.ZonePolicy
import com.sinura.personaltrainer.data.sync.SyncAuthoring
import com.sinura.personaltrainer.util.JvmTime
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PlannerRepository(
    private val database: TemperDatabase,
    private val scheduler: ReminderScheduler,
    private val time: TimePort = JvmTime,
    private val syncAuthoring: SyncAuthoring? = null,
    /** The database's own; a test hands in one that fails, as it does for the other DAOs. */
    private val dao: PlannerDao = database.plannerDao(),
) {

    private suspend fun notifyScheduleSync() {
        syncAuthoring?.onScheduleChanged()
    }

    /** Local schedule write and its outbox row share one Room transaction. */
    private suspend fun commitSchedule(block: suspend () -> Unit) {
        database.withTransaction {
            block()
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    fun observeRulesHealth(): Flow<DataHealth<List<ScheduleRule>>> =
        dao.observeRules().map { rows -> rows.map { it.toDomain() } }
            .observeHealth("the schedule rules")

    fun observeRules(): Flow<List<ScheduleRule>> = observeRulesHealth().presentValues()

    fun observeOccurrencesHealth(): Flow<DataHealth<List<ScheduleOccurrence>>> =
        dao.observeOccurrences().map { rows -> rows.map { it.toDomain() } }
            .observeHealth("the planned week")

    fun observeOccurrences(): Flow<List<ScheduleOccurrence>> = observeOccurrencesHealth().presentValues()

    fun observeDecisionsHealth(): Flow<DataHealth<List<MissedWorkDecision>>> =
        dao.observeDecisions().map { rows -> rows.map { it.toDomain() } }
            .observeHealth("the missed-work decisions")

    fun observeDecisions(): Flow<List<MissedWorkDecision>> = observeDecisionsHealth().presentValues()

    suspend fun rules(): List<ScheduleRule> = dao.getRules().map { it.toDomain() }

    suspend fun occurrencesBetween(startEpochDay: Long, endEpochDay: Long): List<ScheduleOccurrence> =
        dao.getOccurrencesBetween(startEpochDay, endEpochDay).map { it.toDomain() }

    suspend fun decisionFor(weekStartEpochDay: Long): MissedWorkDecision? =
        dao.getDecision(weekStartEpochDay)?.toDomain()

    suspend fun getRule(id: String): ScheduleRule? = dao.getRule(id)?.toDomain()

    suspend fun getOccurrence(id: String): ScheduleOccurrence? = dao.getOccurrence(id)?.toDomain()

    /**
     * One-shot: empty rule table plus existing pins becomes evening-strength rules.
     * Later pins sync through [syncSlotsToRules].
     */
    suspend fun importSlotsIfNeeded(nowMs: Long = time.nowMillis()) {
        if (dao.ruleCount() > 0) return
        val slots = database.scheduleDao().getAll().mapNotNull { it.toDomain() }
        val imported = SlotRuleImport.rulesFromSlots(slots, nowMs)
        if (imported.isNotEmpty()) {
            commitSchedule {
                dao.upsertRules(imported.map { it.toEntity() })
            }
        }
    }

    suspend fun syncSlotsToRules() {
        commitSchedule {
            val slots = database.scheduleDao().getAll().mapNotNull { it.toDomain() }
            val rules = dao.getRules().map { it.toDomain() }
            val now = time.nowMillis()
            val slotIds = slots.map { it.id }.toSet()
            val byId = rules.associateBy { it.id }
            val toUpsert = slots.mapNotNull { slot ->
                SlotRuleImport.upsertFromSlot(byId[SlotRuleImport.ruleIdForSlot(slot.id)], slot, now)
            }
            if (toUpsert.isNotEmpty()) dao.upsertRules(toUpsert.map { it.toEntity() })
            val importedIds = rules.map { it.id }.filter { SlotRuleImport.isImportedSlotRule(it) }.toSet()
            for (ruleId in importedIds) {
                val slotId = ruleId.removePrefix("rule-")
                if (slotId !in slotIds && rules.firstOrNull { it.id == ruleId }?.modality == ScheduleModality.STRENGTH) {
                    retireOrDeleteRuleLocked(ruleId)
                }
            }
        }
    }

    suspend fun upsertRule(rule: ScheduleRule) {
        commitSchedule {
            dao.upsertRule(rule.toEntity())
        }
    }

    /**
     * Hour on an existing block. Planned occurrences for the rule move with
     * it so Home and reminders do not keep the old clock.
     */
    suspend fun setRuleHour(ruleId: String, hour: Int) {
        val nextHour = hour.coerceIn(0, 23)
        val nowMs = time.nowMillis()
        database.withTransaction {
            val current = dao.getRule(ruleId)?.toDomain() ?: return@withTransaction
            val rule = current.copy(hour = nextHour, updatedAtMs = nowMs)
            dao.upsertRule(rule.toEntity())
            val zoneId = rule.resolveZoneId(time.defaultZoneId())
            val updated = mutableListOf<ScheduleOccurrence>()
            for (row in dao.getOccurrencesForRule(ruleId)) {
                if (row.status != OccurrenceStatus.PLANNED.name) continue
                val captured = time.resolveLocal(
                    com.sinura.personaltrainer.domain.CivilDateTime(
                        CivilDate.fromEpochDay(row.localEpochDay),
                        nextHour,
                        row.minute,
                    ),
                    zoneId,
                )
                val next = row.toDomain().copy(
                    hour = nextHour,
                    captured = captured,
                    updatedAtMs = nowMs,
                )
                cancelReminders(row.id)
                dao.upsertOccurrence(next.toEntity())
                updated.add(next)
            }
            scheduleRemindersLocked(updated, listOf(rule), nowMs)
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    /**
     * Permute stored clock slots so Home/Plan order matches [moves]. Equal slots
     * separate by the minimum minute adjustment; clocks stay hidden (ADR-020).
     */
    suspend fun applyDayOrder(moves: List<DayBlockOrder.HourMove>) {
        if (moves.isEmpty()) return
        val nowMs = time.nowMillis()
        database.withTransaction {
            // Public callers may supply moves in source-row order; the requested hours
            // establish order, with input order breaking ties. Settled rows can anchor
            // future-rule changes but their saved occurrences are never rewritten.
            val orderedMoves = moves.sortedBy { it.hour }
            val selected = orderedMoves.map { move ->
                checkNotNull(dao.getOccurrence(move.occurrenceId)) { "The selected session no longer exists" }
                    .also { check(it.ruleId == move.ruleId) {
                        "The selected session changed; review the day again"
                    } }
            }
            check(moves.map { it.occurrenceId }.distinct().size == moves.size)
            check(selected.map { it.localEpochDay }.distinct().size == 1)
            val originalMinutes = selected.map { it.hour * 60 + it.minute }.sorted()
            val slots = DayBlockOrder.distinctMinutes(orderedMoves.mapIndexed { index, move ->
                move.hour.coerceIn(0, 23) * 60 + originalMinutes[index] % 60
            })
            val updated = mutableListOf<ScheduleOccurrence>()
            val touchedRules = mutableListOf<ScheduleRule>()
            for ((index, move) in orderedMoves.withIndex()) {
                val nextHour = slots[index] / 60
                val nextMinute = slots[index] % 60
                val occRow = selected[index]
                val ruleRow = checkNotNull(dao.getRule(move.ruleId)) { "The weekly session no longer exists" }
                var rule = ruleRow.toDomain()
                if (rule.hour != nextHour || rule.minute != nextMinute) {
                    rule = rule.copy(hour = nextHour, minute = nextMinute, updatedAtMs = nowMs)
                    dao.upsertRule(rule.toEntity())
                }
                touchedRules.add(rule)
                val zoneId = rule.resolveZoneId(time.defaultZoneId())
                // The selected day establishes the forward scope. Already generated future
                // occurrences must agree with the updated rule, while every settled row
                // retains its captured time, status and completed-activity identity.
                for (row in dao.getOccurrencesForRule(rule.id)) {
                    if (row.status != OccurrenceStatus.PLANNED.name || row.localEpochDay < occRow.localEpochDay) continue
                    val captured = time.resolveLocal(
                        CivilDateTime(CivilDate.fromEpochDay(row.localEpochDay), nextHour, nextMinute),
                        zoneId,
                    )
                    val next = row.toDomain().copy(hour = nextHour, minute = nextMinute, captured = captured, updatedAtMs = nowMs)
                    cancelReminders(row.id)
                    dao.upsertOccurrence(next.toEntity())
                    updated.add(next)
                }
            }
            scheduleRemindersLocked(updated, touchedRules.distinctBy { it.id }, nowMs)
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    suspend fun setRuleEnabled(ruleId: String, enabled: Boolean) {
        val current = dao.getRule(ruleId)?.toDomain() ?: return
        if (current.enabled == enabled) return
        commitSchedule {
            dao.upsertRule(
                current.copy(enabled = enabled, updatedAtMs = time.nowMillis()).toEntity(),
            )
        }
    }

    suspend fun addTimedRule(
        weekday: Weekday,
        hour: Int,
        minute: Int,
        modality: ScheduleModality,
        routineId: String? = null,
        templateId: String? = null,
        nowMs: Long = time.nowMillis(),
    ): ScheduleRule {
        val rule = ScheduleRule(
            id = "rule-${modality.name.lowercase()}-${weekday.isoValue}-${UUID.randomUUID()}",
            weekday = weekday,
            hour = hour,
            minute = minute,
            modality = modality,
            zonePolicy = ZonePolicy.FOLLOW_DEVICE,
            routineId = routineId,
            templateId = templateId,
            reminderOffsetMinutes = 0,
            enabled = true,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        dao.upsertRule(rule.toEntity())
        return rule
    }

    /**
     * Drops a user-added timed rule (morning cardio, later strength).
     * Imported evening pins stay on Unpin. Planned occurrences for the
     * rule go with it. A rule that still has DONE / SKIPPED / MISSED /
     * MOVED rows is retired (`enabled = false`) so CASCADE cannot wipe
     * history.
     */
    suspend fun removeTimedRule(ruleId: String) {
        if (!SlotRuleImport.isUserTimedRule(ruleId)) return
        database.withTransaction {
            retireOrDeleteRuleLocked(ruleId)
        }
    }

    /**
     * Stops a deleted routine from minting sessions. Same transaction as
     * [RoutineRepository.delete].
     */
    suspend fun onRoutineDeleted(routineId: String) {
        database.withTransaction {
            val matching = dao.getRules().map { it.toDomain() }
                .filter { it.routineId == routineId }
            for (rule in matching) {
                retireOrDeleteRuleLocked(rule.id)
            }
        }
    }

    private suspend fun retireOrDeleteRuleLocked(ruleId: String) {
        val occs = dao.getOccurrencesForRule(ruleId)
        val hasHistory = occs.any { it.status != OccurrenceStatus.PLANNED.name }
        for (row in occs) {
            if (row.status == OccurrenceStatus.PLANNED.name) {
                cancelReminders(row.id)
                dao.deleteOccurrence(row.id)
            }
        }
        commitSchedule {
            if (hasHistory) {
                val current = dao.getRule(ruleId)?.toDomain() ?: return@commitSchedule
                dao.upsertRule(
                    current.copy(enabled = false, updatedAtMs = time.nowMillis()).toEntity(),
                )
            } else {
                dao.deleteRule(ruleId)
            }
        }
    }

    /**
     * Retires leftover standalone weekly strength after a Kinobody cycle
     * is active. Completed occurrences stay so CASCADE cannot wipe logged
     * history. Uncompleted rows, including skipped leftovers, are removed
     * so Plan no longer lists them.
     */
    suspend fun retireLeftoverStandaloneStrength(
        ruleIds: Collection<String>,
        nowMs: Long = time.nowMillis(),
    ) {
        if (ruleIds.isEmpty()) return
        database.withTransaction {
            for (ruleId in ruleIds.distinct()) {
                val occs = dao.getOccurrencesForRule(ruleId)
                var keptHistory = false
                for (row in occs) {
                    val occurrence = row.toDomain()
                    if (ProgramStandaloneCleanup.isCompletedHistory(occurrence)) {
                        keptHistory = true
                        continue
                    }
                    cancelReminders(row.id)
                    dao.deleteOccurrence(row.id)
                }
                val current = dao.getRule(ruleId)?.toDomain() ?: continue
                if (keptHistory) {
                    if (current.enabled) {
                        dao.upsertRule(current.copy(enabled = false, updatedAtMs = nowMs).toEntity())
                    }
                } else {
                    dao.deleteRule(ruleId)
                }
            }
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    suspend fun ensureWeek(
        weekStart: CivilDate,
        deviceZoneId: String = time.defaultZoneId(),
        nowMs: Long = time.nowMillis(),
    ): List<ScheduleOccurrence> {
        var wrote = false
        val week = database.withTransaction {
            val rules = dao.getRules().map { it.toDomain() }
            val existing = dao.getOccurrencesBetween(weekStart.epochDay, weekStart.epochDay + 6)
                .map { it.toDomain() }
            val generatedWeek = OccurrenceGenerator.generateWeek(
                weekStart = weekStart,
                rules = rules,
                existing = existing,
                time = time,
                deviceZoneId = deviceZoneId,
                nowMs = nowMs,
                todayEpochDay = time.civilDate(nowMs, deviceZoneId).epochDay,
                nowMinutes = time.wallMinutesOfDay(nowMs, deviceZoneId),
            )
            val existingIds = existing.map { it.id }.toSet()
            val generated = generatedWeek.filter { it.id !in existingIds }
            if (generated.isNotEmpty()) {
                wrote = true
                dao.upsertOccurrences(generated.map { it.toEntity() })
                scheduleRemindersLocked(generatedWeek, rules, nowMs)
            }
            if (wrote) notifyScheduleSync()
            generatedWeek
        }
        if (wrote) syncAuthoring?.requestSyncAfterCommit()
        return week
    }

    suspend fun publishPinnedWeek(weekStart: Weekday, todayEpochDay: Long) {
        syncSlotsToRules()
        ensureWeek(CivilDate.fromEpochDay(todayEpochDay).previousOrSame(weekStart))
    }

    /** Finish one accepted Plan addition even if retry crosses midnight (ADR-011).
     * Ordinary week generation keeps its anti-backfill policy. Only this rule/day
     * is eligible at the captured admission time; stamps and reminders use now.
     */
    internal suspend fun ensureAcceptedRuleDay(ruleId: String, epochDay: Long, acceptedAt: CapturedCivilTime) {
        require(epochDay >= acceptedAt.localEpochDay)
        val nowMs = time.nowMillis()
        var wrote = false
        database.withTransaction {
            val rule = checkNotNull(dao.getRule(ruleId)?.toDomain())
            val existing = dao.getOccurrencesBetween(epochDay, epochDay).map { it.toDomain() }
            // Keep completed, skipped and moved rows as well as planned work.
            if (existing.any { it.ruleId == ruleId }) return@withTransaction
            val date = CivilDate.fromEpochDay(epochDay)
            check(rule.enabled && rule.weekday == date.dayOfWeek)
            val row = OccurrenceGenerator.generateWeek(
                weekStart = date, rules = listOf(rule), existing = emptyList(), time = time,
                deviceZoneId = acceptedAt.zoneId, nowMs = nowMs,
                todayEpochDay = acceptedAt.localEpochDay,
            ).single { it.ruleId == ruleId && it.localEpochDay == epochDay }
            dao.upsertOccurrence(row.toEntity())
            scheduleRemindersLocked(listOf(row), listOf(rule), nowMs)
            wrote = true
            if (wrote) notifyScheduleSync()
        }
        if (wrote) syncAuthoring?.requestSyncAfterCommit()
    }

    suspend fun applyMissedWork(
        choice: MissedWorkChoice,
        weekStart: CivilDate,
        todayEpochDay: Long,
        nowMinutesOfDay: Int,
        deviceZoneId: String = time.defaultZoneId(),
        nowMs: Long = time.nowMillis(),
    ) {
        database.withTransaction {
            val rules = dao.getRules().map { it.toDomain() }
            val existing = dao.getOccurrencesBetween(weekStart.epochDay, weekStart.epochDay + 6)
                .map { it.toDomain() }
            val result = MissedWorkPolicy.apply(
                choice = choice,
                occurrences = existing,
                weekStart = weekStart,
                todayEpochDay = todayEpochDay,
                nowMinutesOfDay = nowMinutesOfDay,
                nowMs = nowMs,
                time = time,
                deviceZoneId = deviceZoneId,
                rules = rules,
            )
            // Adapt can retire rows (a removed rule's future PLANNED days); their
            // reminder deliveries cascade with them.
            result.removed.forEach { dao.deleteOccurrence(it) }
            dao.upsertOccurrences(result.occurrences.map { it.toEntity() })
            dao.upsertDecision(
                MissedWorkDecision(
                    weekStartEpochDay = weekStart.epochDay,
                    choice = choice,
                    decidedAtMs = nowMs,
                ).toEntity(),
            )
            scheduleRemindersLocked(result.occurrences, rules, nowMs)
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    /** Read-only policy preview; opening or closing it never decides the week. */
    internal suspend fun previewMissedWork(
        choice: MissedWorkChoice,
        weekStart: CivilDate,
        todayEpochDay: Long,
        nowMinutesOfDay: Int,
        deviceZoneId: String,
        nowMs: Long,
    ): MissedWorkProposal = database.withTransaction {
        require(todayEpochDay in weekStart.epochDay..weekStart.epochDay + 6)
        require(nowMinutesOfDay in 0..1439)
        check(dao.getDecision(weekStart.epochDay) == null) { "This week already has a decision" }
        val rules = dao.getRules().map { it.toDomain() }.sortedBy { it.id }
        val before = dao.getOccurrencesBetween(weekStart.epochDay, weekStart.epochDay + 6)
            .map { it.toDomain() }.sortedBy { it.id }
        check(MissedWorkPolicy.overdue(before, todayEpochDay).isNotEmpty()) { "No missed work remains" }
        val result = MissedWorkPolicy.apply(choice, before, weekStart, todayEpochDay,
            nowMinutesOfDay, nowMs, time, deviceZoneId, rules)
        MissedWorkProposal(weekStart.epochDay, todayEpochDay, nowMinutesOfDay, deviceZoneId,
            nowMs, choice, rules, before, result.occurrences.sortedBy { it.id }, result.removed.sorted())
    }

    /** Stable readback distinguishes an accepted command from an unchanged or changed week. */
    internal suspend fun inspectMissedWork(proposal: MissedWorkProposal): com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome =
        database.withTransaction { inspectMissedWorkLocked(proposal) }

    private suspend fun inspectMissedWorkLocked(proposal: MissedWorkProposal): com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome {
        val actual = dao.getOccurrencesBetween(proposal.weekStartEpochDay, proposal.weekStartEpochDay + 6)
            .map { it.toDomain() }.sortedBy { it.id }
        val decision = dao.getDecision(proposal.weekStartEpochDay)?.toDomain()
        val rules = dao.getRules().map { it.toDomain() }.sortedBy { it.id }
        return when {
            decision == proposal.decision && actual == proposal.occurrencesAfter ->
                com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.EXACT_SAVED
            decision == null && rules == proposal.rulesBefore && actual == proposal.occurrencesBefore ->
                com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED
            else -> com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.CONFLICT
        }
    }

    /** The private command owner holds maintenance. CAS and all business rows share one transaction. */
    internal suspend fun commitMissedWorkLocked(proposal: MissedWorkProposal) {
        proposal.validate(time)
        database.withTransaction {
            check(inspectMissedWorkLocked(proposal) == com.sinura.personaltrainer.data.draft.DraftRecoveryOutcome.UNCOMMITTED) {
                "The preview no longer matches the schedule"
            }
            val originalIds = proposal.occurrencesBefore.map { it.id }.toSet()
            proposal.occurrencesAfter.filter { it.id !in originalIds }.forEach {
                check(dao.getOccurrence(it.id) == null) { "A proposed occurrence already exists" }
            }
            proposal.removedIds.forEach { dao.deleteOccurrence(it) }
            dao.upsertOccurrences(proposal.occurrencesAfter.map { it.toEntity() })
            dao.upsertDecision(proposal.decision.toEntity())
            scheduleRemindersLocked(proposal.occurrencesAfter, proposal.rulesBefore, proposal.atMs)
            notifyScheduleSync()
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    suspend fun markOccurrenceDone(occurrenceId: String, activityId: String, nowMs: Long = time.nowMillis()) {
        val current = dao.getOccurrence(occurrenceId) ?: return
        commitSchedule {
            dao.upsertOccurrence(
                current.copy(
                    status = OccurrenceStatus.DONE.name,
                    completedActivityId = activityId,
                    updatedAtMs = nowMs,
                ),
            )
        }
        cancelReminders(occurrenceId)
    }

    /**
     * Reopens a plan row this session had just credited. Only when it is still DONE for
     * [activityId]; other completions are left alone.
     */
    suspend fun undoOccurrenceDone(occurrenceId: String, activityId: String, nowMs: Long = time.nowMillis()) {
        val current = dao.getOccurrence(occurrenceId) ?: return
        if (current.status != OccurrenceStatus.DONE.name) return
        if (current.completedActivityId != activityId) return
        commitSchedule {
            dao.upsertOccurrence(
                current.copy(
                    status = OccurrenceStatus.PLANNED.name,
                    completedActivityId = null,
                    updatedAtMs = nowMs,
                ),
            )
        }
    }

    /**
     * Mark a planned day skipped.
     *
     * Refuses anything that is not still ahead of the user. You did the session, the reminder
     * stayed in the shade for hours, and tidying it away with **Skip** marked the workout you
     * had already finished as skipped — the day lost its credit and the week said you did
     * nothing. DONE, SKIPPED and MOVED are all settled; a stale notification must not be able
     * to unsettle them. A refused call returns quietly, as the other guards here do: the
     * button came from a notification the user has every right to press.
     *
     * Returns the previous skippable status so a caller can offer Undo.
     * Null when the row was missing or already settled (those calls still
     * cancel leftover reminders).
     */
    suspend fun skipOccurrence(occurrenceId: String, nowMs: Long = time.nowMillis()): OccurrenceStatus? {
        val current = dao.getOccurrence(occurrenceId) ?: return null
        if (current.status !in SKIPPABLE) {
            cancelReminders(occurrenceId)
            return null
        }
        val previous = OccurrenceStatus.valueOf(current.status)
        commitSchedule {
            dao.upsertOccurrence(
                current.copy(status = OccurrenceStatus.SKIPPED.name, updatedAtMs = nowMs),
            )
        }
        cancelReminders(occurrenceId)
        return previous
    }

    /**
     * Reverses a skip: the row must still be SKIPPED, and [previousStatus]
     * must still be skippable (PLANNED or MISSED). Does not re-arm reminders
     * — leftover Skip cancelled them on purpose, and a six-second undo
     * must not invent a ping the lifter already dismissed.
     */
    suspend fun restoreSkippedOccurrence(
        occurrenceId: String,
        previousStatus: OccurrenceStatus,
        nowMs: Long = time.nowMillis(),
    ) {
        if (previousStatus.name !in SKIPPABLE) return
        val current = dao.getOccurrence(occurrenceId) ?: return
        if (current.status != OccurrenceStatus.SKIPPED.name) return
        commitSchedule {
            dao.upsertOccurrence(
                current.copy(status = previousStatus.name, updatedAtMs = nowMs),
            )
        }
    }

    /** Reminders belong to one occurrence; a caller that settles it elsewhere clears them here. */
    suspend fun cancelRemindersFor(occurrenceId: String) = cancelReminders(occurrenceId)

    /**
     * [occurrenceId]'s session has opened, or its mixed day's composer: the reminder showing for
     * it goes, so its Snooze, Move and Skip leave the shade (audit X6, R4). Its deliveries stay. One due while the session
     * runs is not shown ([processDueDelivery]); one still ahead after a discard is, since the day
     * is still to train.
     */
    fun dismissShownReminder(occurrenceId: String) = scheduler.dismissShown(occurrenceId)

    suspend fun getDelivery(id: String): ReminderDelivery? = dao.getDelivery(id)?.toDomain()

    suspend fun processDueDelivery(
        deliveryId: String,
        prefs: ReminderPreferences,
        nowLocalMinutes: Int,
        nowMs: Long = time.nowMillis(),
        /** Whether the planned day is being trained now: nothing to remind of then. */
        trainedNow: suspend (occurrenceId: String) -> Boolean = { false },
        onDeliver: (ScheduleOccurrence, ReminderDelivery) -> Unit,
    ) {
        val delivery = dao.getDelivery(deliveryId)?.toDomain() ?: return
        val occurrence = dao.getOccurrence(delivery.occurrenceId)?.toDomain()
        when (
            val decision = ReminderPolicy.decide(
                delivery,
                occurrence,
                nowMs,
                prefs,
                nowLocalMinutes,
            )
        ) {
            ReminderDecision.DELIVER -> {
                if (occurrence != null && trainedNow(occurrence.id)) {
                    // Its session is running: its Move and Skip would act on the day being
                    // trained (audit X6, R4).
                    dao.upsertDelivery(
                        delivery.toEntity().copy(
                            status = ReminderDeliveryStatus.CANCELLED.name,
                            updatedAtMs = nowMs,
                        ),
                    )
                } else if (occurrence != null) {
                    dao.upsertDelivery(
                        delivery.toEntity().copy(
                            status = ReminderDeliveryStatus.DELIVERED.name,
                            updatedAtMs = nowMs,
                        ),
                    )
                    onDeliver(occurrence, delivery)
                }
            }
            ReminderDecision.STALE -> dao.upsertDelivery(
                delivery.toEntity().copy(
                    status = ReminderDeliveryStatus.STALE.name,
                    updatedAtMs = nowMs,
                ),
            )
            ReminderDecision.SKIP -> Unit
            ReminderDecision.TOO_EARLY -> scheduler.schedule(delivery)
            ReminderDecision.DEFER_QUIET -> {
                val delayMin = ReminderPolicy.minutesUntilQuietEnd(nowLocalMinutes, prefs.quietEndHour)
                val deferred = delivery.copy(
                    scheduledAtMs = nowMs + delayMin * 60_000L,
                    updatedAtMs = nowMs,
                )
                dao.upsertDelivery(deferred.toEntity())
                scheduler.schedule(deferred)
            }
        }
    }

    suspend fun snoozeDelivery(deliveryId: String, nowMs: Long = time.nowMillis()) {
        val current = dao.getDelivery(deliveryId)?.toDomain() ?: return
        dao.upsertDelivery(
            current.toEntity().copy(
                status = ReminderDeliveryStatus.SNOOZED.name,
                updatedAtMs = nowMs,
            ),
        )
        scheduler.cancel(deliveryId)
        val snoozed = ReminderDelivery(
            id = "rem-${current.occurrenceId}-${nowMs}",
            occurrenceId = current.occurrenceId,
            scheduledAtMs = nowMs + ReminderPolicy.SNOOZE_MINUTES * 60_000L,
            status = ReminderDeliveryStatus.PENDING,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        dao.upsertDelivery(snoozed.toEntity())
        scheduler.schedule(snoozed)
    }

    suspend fun markDeliveryStatus(
        deliveryId: String,
        status: ReminderDeliveryStatus,
        nowMs: Long = time.nowMillis(),
    ) {
        val current = dao.getDelivery(deliveryId) ?: return
        dao.upsertDelivery(current.copy(status = status.name, updatedAtMs = nowMs))
        if (status != ReminderDeliveryStatus.PENDING) scheduler.cancel(deliveryId)
    }

    /**
     * Push a planned day to the next free slot for its rule.
     *
     * PLANNED only, and for a worse reason than [skipOccurrence]'s: this both restamps the row
     * and mints a second one. Pressing **Move** on the hours-old notification of a session you
     * already finished marked that finished day MOVED and created a duplicate for tomorrow —
     * a workout invented out of a tidy-up. MISSED is excluded too: the weekly missed-work
     * decision owns those, and moving one behind its back desynchronises the two.
     */
    suspend fun moveOccurrenceForward(occurrenceId: String, nowMs: Long = time.nowMillis()) {
        val pending = ReminderSideEffects()
        database.withTransaction {
            val current = getOccurrence(occurrenceId) ?: return@withTransaction
            if (current.status != OccurrenceStatus.PLANNED) {
                cancelRemindersLocked(occurrenceId, pending)
                return@withTransaction
            }
            val rule = getRule(current.ruleId)
            var day = current.localEpochDay + 1
            val existing = dao.getOccurrencesBetween(day, day + 13).map { it.toDomain() }
            val occupied = existing.map { it.ruleId to it.localEpochDay }.toSet()
            while ((current.ruleId to day) in occupied && day < current.localEpochDay + 14) {
                day += 1
            }
            dao.upsertOccurrence(
                current.copy(status = OccurrenceStatus.MOVED, updatedAtMs = nowMs).toEntity(),
            )
            cancelRemindersLocked(occurrenceId, pending)
            val zoneId = rule?.resolveZoneId(time.defaultZoneId()) ?: current.captured.zoneId
            val captured = time.resolveLocal(
                com.sinura.personaltrainer.domain.CivilDateTime(
                    CivilDate.fromEpochDay(day),
                    current.hour,
                    current.minute,
                ),
                zoneId,
            )
            val moved = ScheduleOccurrence(
                id = OccurrenceGenerator.occurrenceId(current.ruleId, day),
                ruleId = current.ruleId,
                status = OccurrenceStatus.PLANNED,
                captured = captured,
                hour = current.hour,
                minute = current.minute,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
            dao.upsertOccurrence(moved.toEntity())
            scheduleIfPendingLocked(moved, rule, nowMs, pending)
            notifyScheduleSync()
        }
        pending.flush(scheduler)
        syncAuthoring?.requestSyncAfterCommit()
    }

    /**
     * Put one leftover occurrence on [todayEpochDay] (ADR-019). Recurrence
     * does not change. Returns null when the id is gone.
     */
    suspend fun moveOccurrenceToDay(
        occurrenceId: String,
        todayEpochDay: Long,
        nowMs: Long = time.nowMillis(),
    ): MoveToToday.Outcome? {
        val pending = ReminderSideEffects()
        val outcome = database.withTransaction {
            val current = getOccurrence(occurrenceId) ?: return@withTransaction null
            val rule = getRule(current.ruleId)
            val onToday = dao.getOccurrencesBetween(todayEpochDay, todayEpochDay).map { it.toDomain() }
            val decided = MoveToToday.decide(
                current = current,
                todayEpochDay = todayEpochDay,
                existingOnToday = onToday,
                rule = rule,
                nowMs = nowMs,
                time = time,
                deviceZoneId = time.defaultZoneId(),
            )
            if (decided is MoveToToday.Outcome.Relocate) {
                dao.upsertOccurrence(decided.vacated.toEntity())
                cancelRemindersLocked(current.id, pending)
                dao.upsertOccurrence(decided.created.toEntity())
                scheduleIfPendingLocked(decided.created, rule, nowMs, pending)
            }
            if (decided != null) notifyScheduleSync()
            decided
        }
        pending.flush(scheduler)
        if (outcome != null) syncAuthoring?.requestSyncAfterCommit()
        return outcome
    }

    private suspend fun scheduleIfPendingLocked(
        occurrence: ScheduleOccurrence,
        rule: ScheduleRule?,
        nowMs: Long,
        pending: ReminderSideEffects,
    ) {
        val delivery = ReminderDelivery(
            id = "rem-${occurrence.id}",
            occurrenceId = occurrence.id,
            scheduledAtMs = ReminderPolicy.scheduledAtMillis(
                occurrence,
                rule?.reminderOffsetMinutes ?: 0,
            ),
            status = ReminderDeliveryStatus.PENDING,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        if (delivery.scheduledAtMs >= nowMs) {
            dao.upsertDelivery(delivery.toEntity())
            pending.schedule(delivery)
        }
    }

    suspend fun rebuildReminders(nowMs: Long = time.nowMillis()) {
        val deliveries = dao.getDeliveries()
        for (row in deliveries) {
            when (ReminderPolicy.rebuildAction(row.toDomain(), nowMs)) {
                ReminderRebuildAction.RESCHEDULE -> scheduler.schedule(row.toDomain())
                ReminderRebuildAction.MARK_STALE -> {
                    dao.upsertDelivery(
                        row.copy(status = ReminderDeliveryStatus.STALE.name, updatedAtMs = nowMs),
                    )
                    scheduler.cancel(row.id)
                }
                ReminderRebuildAction.IGNORE -> Unit
            }
        }
    }

    private suspend fun scheduleRemindersLocked(
        occurrences: List<ScheduleOccurrence>,
        rules: List<ScheduleRule>,
        nowMs: Long,
    ) {
        val rulesById = rules.associateBy { it.id }
        for (occurrence in occurrences) {
            val existing = dao.getDeliveriesForOccurrence(occurrence.id)
            if (occurrence.status != OccurrenceStatus.PLANNED) {
                for (row in existing) {
                    dao.upsertDelivery(
                        row.copy(status = ReminderDeliveryStatus.CANCELLED.name, updatedAtMs = nowMs),
                    )
                    scheduler.cancel(row.id)
                }
                continue
            }
            if (existing.any { it.status == ReminderDeliveryStatus.PENDING.name }) continue
            val rule = rulesById[occurrence.ruleId]
            val scheduledAt = ReminderPolicy.scheduledAtMillis(
                occurrence,
                rule?.reminderOffsetMinutes ?: 0,
            )
            if (scheduledAt < nowMs) continue
            val delivery = ReminderDelivery(
                id = "rem-${occurrence.id}",
                occurrenceId = occurrence.id,
                scheduledAtMs = scheduledAt,
                status = ReminderDeliveryStatus.PENDING,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
            dao.upsertDelivery(delivery.toEntity())
            scheduler.schedule(delivery)
        }
    }

    private suspend fun cancelReminders(occurrenceId: String) {
        val pending = ReminderSideEffects()
        cancelRemindersLocked(occurrenceId, pending)
        pending.flush(scheduler)
    }

    private suspend fun cancelRemindersLocked(
        occurrenceId: String,
        pending: ReminderSideEffects,
    ) {
        val existing = dao.getDeliveriesForOccurrence(occurrenceId)
        val now = time.nowMillis()
        for (row in existing) {
            if (row.status == ReminderDeliveryStatus.PENDING.name) {
                dao.upsertDelivery(
                    row.copy(status = ReminderDeliveryStatus.CANCELLED.name, updatedAtMs = now),
                )
            }
            pending.cancel(row.id)
        }
        pending.cancelForOccurrence(occurrenceId)
    }
}

private class ReminderSideEffects {
    private val cancelIds = linkedSetOf<String>()
    private val cancelOccurrenceIds = linkedSetOf<String>()
    private val schedules = mutableListOf<ReminderDelivery>()

    fun cancel(deliveryId: String) {
        cancelIds += deliveryId
    }

    fun cancelForOccurrence(occurrenceId: String) {
        cancelOccurrenceIds += occurrenceId
    }

    fun schedule(delivery: ReminderDelivery) {
        schedules += delivery
    }

    fun flush(scheduler: ReminderScheduler) {
        for (id in cancelIds) scheduler.cancel(id)
        for (occurrenceId in cancelOccurrenceIds) scheduler.cancelForOccurrence(occurrenceId)
        for (delivery in schedules) scheduler.schedule(delivery)
    }
}

/**
 * Statuses still ahead of the user, and so still theirs to skip.
 *
 * MISSED is included — the whole point of the weekly missed-work prompt is to let a past-due
 * day be written off deliberately. DONE, SKIPPED and MOVED are settled, and a notification
 * that has been sitting in the shade since before they were settled must not undo them.
 */
private val SKIPPABLE = setOf(OccurrenceStatus.PLANNED.name, OccurrenceStatus.MISSED.name)

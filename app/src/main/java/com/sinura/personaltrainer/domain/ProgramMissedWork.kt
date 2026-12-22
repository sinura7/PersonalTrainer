package com.sinura.personaltrainer.domain

/**
 * Missed program days reuse [MissedWorkPolicy] choices. Nothing moves
 * until the lifter confirms. Micro-routine misses are not workouts.
 */
object ProgramMissedWork {
    enum class ProgramMissChoice {
        SLIDE,
        SWAP,
        SKIP,
    }

    data class Proposal(
        val choice: ProgramMissChoice,
        val policyChoice: MissedWorkChoice,
        val overdue: List<ScheduleOccurrence>,
        val occurrencesAfter: List<ScheduleOccurrence>,
        val created: List<ScheduleOccurrence>,
        val deloadWarning: String?,
        val requiresConfirm: Boolean = true,
    )

    fun overdueProgram(
        occurrences: List<ScheduleOccurrence>,
        todayEpochDay: Long,
    ): List<ScheduleOccurrence> = MissedWorkPolicy.overdue(occurrences, todayEpochDay)
        .filter { KinobodyProgram.isProgramRule(it.ruleId) }

    fun isMicroRoutineMiss(): Boolean = false

    fun policyChoice(choice: ProgramMissChoice): MissedWorkChoice = when (choice) {
        ProgramMissChoice.SLIDE -> MissedWorkChoice.MOVE_REMAINING
        ProgramMissChoice.SWAP -> MissedWorkChoice.ADAPT_WEEK
        ProgramMissChoice.SKIP -> MissedWorkChoice.SKIP_MISSED
    }

    fun propose(
        choice: ProgramMissChoice,
        occurrences: List<ScheduleOccurrence>,
        todayEpochDay: Long,
        nowMs: Long,
        time: TimePort,
        deviceZoneId: String,
        cycleStartEpochDay: Long,
        swapWithEpochDay: Long? = null,
    ): Proposal {
        val overdue = overdueProgram(occurrences, todayEpochDay)
        val applied = when (choice) {
            ProgramMissChoice.SKIP -> skip(occurrences, overdue, nowMs)
            ProgramMissChoice.SLIDE -> slide(
                occurrences = occurrences,
                overdue = overdue,
                todayEpochDay = todayEpochDay,
                nowMs = nowMs,
                time = time,
                deviceZoneId = deviceZoneId,
            )
            ProgramMissChoice.SWAP -> swap(
                occurrences = occurrences,
                overdue = overdue,
                swapWithEpochDay = swapWithEpochDay,
                nowMs = nowMs,
                time = time,
                deviceZoneId = deviceZoneId,
            )
        }
        val warning = if (choice == ProgramMissChoice.SLIDE) {
            slideDeloadWarning(
                created = applied.created,
                cycleStartEpochDay = cycleStartEpochDay,
            )
        } else {
            null
        }
        return Proposal(
            choice = choice,
            policyChoice = policyChoice(choice),
            overdue = overdue,
            occurrencesAfter = applied.occurrences,
            created = applied.created,
            deloadWarning = warning,
        )
    }

    fun slideDeloadWarning(
        created: List<ScheduleOccurrence>,
        cycleStartEpochDay: Long,
    ): String? {
        val crosses = created.any { row ->
            val week = KinobodyProgram.weekOf(cycleStartEpochDay, row.localEpochDay)
            ProgramDeload.isDeloadWeek(week) &&
                KinobodyProgram.slotOf(row.ruleId) == "strength"
        }
        return if (crosses) ProgramCopy.DELOAD_SLIDE_WARNING else null
    }

    fun confirmRequired(): Boolean = true

    private data class Applied(
        val occurrences: List<ScheduleOccurrence>,
        val created: List<ScheduleOccurrence> = emptyList(),
    )

    private fun skip(
        occurrences: List<ScheduleOccurrence>,
        overdue: List<ScheduleOccurrence>,
        nowMs: Long,
    ): Applied {
        val dueIds = overdue.map { it.id }.toSet()
        return Applied(
            occurrences = occurrences.map { item ->
                if (item.id in dueIds) {
                    item.copy(status = OccurrenceStatus.SKIPPED, updatedAtMs = nowMs)
                } else {
                    item
                }
            },
        )
    }

    private fun slide(
        occurrences: List<ScheduleOccurrence>,
        overdue: List<ScheduleOccurrence>,
        todayEpochDay: Long,
        nowMs: Long,
        time: TimePort,
        deviceZoneId: String,
    ): Applied {
        if (overdue.isEmpty()) return Applied(occurrences)
        val earliest = overdue.minOf { it.localEpochDay }
        val shift = (todayEpochDay - earliest).coerceAtLeast(1)
        val working = occurrences.toMutableList()
        val created = mutableListOf<ScheduleOccurrence>()
        val dueIds = overdue.map { it.id }.toSet()
        for (item in working.toList()) {
            if (!KinobodyProgram.isProgramRule(item.ruleId)) continue
            if (item.status != OccurrenceStatus.PLANNED) continue
            if (item.localEpochDay < earliest) continue
            val index = working.indexOfFirst { it.id == item.id }
            if (item.id in dueIds || item.localEpochDay >= earliest) {
                if (index >= 0 && item.id in dueIds) {
                    working[index] = item.copy(status = OccurrenceStatus.MOVED, updatedAtMs = nowMs)
                } else if (index >= 0 && item.localEpochDay >= todayEpochDay) {
                    working[index] = item.copy(status = OccurrenceStatus.MOVED, updatedAtMs = nowMs)
                } else if (index >= 0 && item.localEpochDay >= earliest && item.localEpochDay < todayEpochDay) {
                    working[index] = item.copy(status = OccurrenceStatus.MOVED, updatedAtMs = nowMs)
                }
                val target = item.localEpochDay + shift
                val moved = relocate(item, target, working.map { it.id }, nowMs, time, deviceZoneId)
                working += moved
                created += moved
            }
        }
        return Applied(occurrences = working, created = created)
    }

    private fun swap(
        occurrences: List<ScheduleOccurrence>,
        overdue: List<ScheduleOccurrence>,
        swapWithEpochDay: Long?,
        nowMs: Long,
        time: TimePort,
        deviceZoneId: String,
    ): Applied {
        val missed = overdue.minByOrNull { it.localEpochDay } ?: return Applied(occurrences)
        val partnerDay = swapWithEpochDay
            ?: occurrences
                .filter {
                    KinobodyProgram.isProgramRule(it.ruleId) &&
                        it.status == OccurrenceStatus.PLANNED &&
                        it.localEpochDay > missed.localEpochDay
                }
                .minOfOrNull { it.localEpochDay }
            ?: return Applied(occurrences)
        val partners = occurrences.filter {
            KinobodyProgram.isProgramRule(it.ruleId) &&
                it.status == OccurrenceStatus.PLANNED &&
                it.localEpochDay == partnerDay
        }
        val missedDayRows = occurrences.filter {
            KinobodyProgram.isProgramRule(it.ruleId) &&
                it.status == OccurrenceStatus.PLANNED &&
                it.localEpochDay == missed.localEpochDay
        }
        val working = occurrences.toMutableList()
        val created = mutableListOf<ScheduleOccurrence>()
        fun moveAll(rows: List<ScheduleOccurrence>, target: Long) {
            for (item in rows) {
                val index = working.indexOfFirst { it.id == item.id }
                if (index >= 0) {
                    working[index] = item.copy(status = OccurrenceStatus.MOVED, updatedAtMs = nowMs)
                }
                val moved = relocate(item, target, working.map { it.id }, nowMs, time, deviceZoneId)
                working += moved
                created += moved
            }
        }
        moveAll(missedDayRows, partnerDay)
        moveAll(partners, missed.localEpochDay)
        return Applied(occurrences = working, created = created)
    }

    private fun relocate(
        item: ScheduleOccurrence,
        targetEpochDay: Long,
        takenIds: List<String>,
        nowMs: Long,
        time: TimePort,
        deviceZoneId: String,
    ): ScheduleOccurrence {
        val date = CivilDate.fromEpochDay(targetEpochDay)
        val captured = time.resolveLocal(
            CivilDateTime(date, item.hour, item.minute),
            item.captured.zoneId.ifBlank { deviceZoneId },
            overlap = DstOverlapChoice.EARLIER,
            gap = DstGapPolicy.SHIFT_FORWARD,
        )
        return ScheduleOccurrence(
            id = OccurrenceGenerator.unusedOccurrenceId(
                ruleId = item.ruleId,
                epochDay = targetEpochDay,
                takenIds = takenIds,
                fromEpochDay = item.localEpochDay,
            ),
            ruleId = item.ruleId,
            status = OccurrenceStatus.PLANNED,
            captured = captured,
            hour = item.hour,
            minute = item.minute,
            completedActivityId = null,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
    }
}

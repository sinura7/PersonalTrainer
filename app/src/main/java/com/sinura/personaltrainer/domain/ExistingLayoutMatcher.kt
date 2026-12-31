package com.sinura.personaltrainer.domain

/**
 * Turns a generated blueprint into proposals that point at routines already on the phone.
 *
 * Deliberately inert: nothing here is written. Plan fills its proposals list with the
 * result and the existing "Use this week" path is the only write. Creating a routine here
 * would be the Settings rebuild, which is the thing this exists to avoid.
 *
 * Matching is name first (setup names the focus — `Upper`, `Pull`, `Full Body A`), then a
 * unique [SessionFocusKind] among what is left. Two customs of the same kind are not guessed.
 */
object ExistingLayoutMatcher {

    /**
     * Pins routines already on the phone onto remaining days of this week.
     * Kinobody A and B take Monday, Wednesday, and Friday when both exist.
     */
    fun matchExisting(
        existing: List<Routine>,
        weekStartEpochDay: Long,
        todayEpochDay: Long = Long.MIN_VALUE,
    ): List<SuggestedTrainingDay> {
        if (existing.isEmpty()) return emptyList()
        val weekStart = CivilDate.fromEpochDay(weekStartEpochDay)
        val kinobodyA = existing.firstOrNull {
            it.id == KinobodyProgram.ROUTINE_A_ID || it.name.equals("Kinobody A", ignoreCase = true)
        }
        val kinobodyB = existing.firstOrNull {
            it.id == KinobodyProgram.ROUTINE_B_ID || it.name.equals("Kinobody B", ignoreCase = true)
        }
        val proposals = ArrayList<SuggestedTrainingDay>()
        if (kinobodyA != null && kinobodyB != null) {
            val slots = listOf(
                Weekday.MONDAY to kinobodyA,
                Weekday.WEDNESDAY to kinobodyB,
                Weekday.FRIDAY to kinobodyA,
            )
            for ((day, routine) in slots) {
                val date = dateOn(weekStart, day)
                if (date.epochDay < todayEpochDay) continue
                proposals += proposal(date, day, routine)
            }
            return proposals
        }
        val named = Weekday.entries.mapNotNull { day ->
            existing.firstOrNull {
                WeekdayRoutineCopy.routineName(day).equals(it.name, ignoreCase = true)
            }?.let { day to it }
        }
        if (named.isNotEmpty()) {
            for ((day, routine) in named) {
                val date = dateOn(weekStart, day)
                if (date.epochDay < todayEpochDay) continue
                proposals += proposal(date, day, routine)
            }
            return proposals
        }
        val remaining = (0 until 7).map { weekStart.plusDays(it.toLong()) }
            .filter { it.epochDay >= todayEpochDay }
        remaining.forEachIndexed { index, date ->
            val routine = existing[index % existing.size]
            proposals += proposal(date, date.dayOfWeek, routine)
        }
        return proposals
    }

    private fun proposal(
        date: CivilDate,
        day: Weekday,
        routine: Routine,
    ): SuggestedTrainingDay = SuggestedTrainingDay(
        epochDay = date.epochDay,
        dayOfWeek = day,
        isRest = false,
        focusKind = WeeklySchedulePlanner.classifyRoutine(routine),
        focusTitle = routine.name,
        routineId = routine.id,
        routineName = routine.name,
        reason = WeekTwoCopy.PROPOSAL_REASON,
        emphasisMuscles = emptyList(),
        confidence = ScheduleConfidence.HIGH,
    )

    fun match(
        blueprint: PlanBlueprint,
        existing: List<Routine>,
        weekStartEpochDay: Long,
        todayEpochDay: Long = Long.MIN_VALUE,
    ): List<SuggestedTrainingDay> {
        val unused = existing.toMutableList()
        val claimedByKey = LinkedHashMap<String, Routine>()
        val weekStart = CivilDate.fromEpochDay(weekStartEpochDay)
        val proposals = ArrayList<SuggestedTrainingDay>(blueprint.trainingDayCount)
        for (day in blueprint.days) {
            if (day.isRest) continue
            val planned = blueprint.routineFor(day) ?: continue
            val claimed = claim(planned, unused, claimedByKey) ?: continue
            val date = dateOn(weekStart, day.dayOfWeek)
            if (date.epochDay < todayEpochDay) continue
            proposals += SuggestedTrainingDay(
                epochDay = date.epochDay,
                dayOfWeek = day.dayOfWeek,
                isRest = false,
                focusKind = planned.focusKind,
                focusTitle = planned.name,
                routineId = claimed.id,
                routineName = claimed.name,
                reason = WeekTwoCopy.PROPOSAL_REASON,
                emphasisMuscles = emptyList(),
                confidence = ScheduleConfidence.HIGH,
            )
        }
        return proposals
    }

    private fun claim(
        planned: BlueprintRoutine,
        unused: MutableList<Routine>,
        claimedByKey: MutableMap<String, Routine>,
    ): Routine? {
        // A four-day upper/lower week is two routines used twice. The second Upper day
        // must get the same id, not fail because we already "used" it.
        claimedByKey[planned.key]?.let { return it }
        val byName = unused.filter { routine ->
            routine.name.trim().equals(planned.name.trim(), ignoreCase = true)
        }
        val hit = when {
            byName.isNotEmpty() -> byName.first()
            else -> unused.filter { routine ->
                WeeklySchedulePlanner.classifyRoutine(routine) == planned.focusKind
            }.singleOrNull()
        } ?: return null
        unused.removeAll { it.id == hit.id }
        claimedByKey[planned.key] = hit
        return hit
    }

    private fun dateOn(weekStart: CivilDate, day: Weekday): CivilDate {
        var cursor = weekStart
        repeat(7) {
            if (cursor.dayOfWeek == day) return cursor
            cursor = cursor.plusDays(1)
        }
        return weekStart
    }
}

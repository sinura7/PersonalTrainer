package com.sinura.personaltrainer.domain

/** What the Today hero is asking the lifter to start. */
enum class TodayFocusKind { CARDIO, LIFT, ROUTINE, FREE }

data class TodayFocusTile(
    val imageKey: String?,
    val exerciseId: String?,
    val caption: String,
)

data class TodayFocusHeroModel(
    val kind: TodayFocusKind,
    val kicker: String,
    val meta: String,
    val title: String,
    val body: String,
    val stats: List<Pair<String, String>>,
    val tiles: List<TodayFocusTile>,
    val startLabel: String,
    val occurrenceId: String?,
    val routineSlot: MicroRoutineSlot?,
    val showLocation: Boolean,
)

data class TodayRoutineRowModel(
    val slot: MicroRoutineSlot,
    val title: String,
    val detail: String,
    val done: Boolean,
    val imageKey: String?,
    val exerciseId: String?,
)

/**
 * Builds the Today hero and routine rows from the day's real plan.
 * Counts come from the routine and the micro catalog, not from a mockup.
 */
object TodayFocusModel {
    fun hero(
        selectedEpochDay: Long,
        todayEpochDay: Long,
        agenda: List<AgendaItem>,
        routines: List<Routine>,
        morning: TodayRoutineProgress,
        evening: TodayRoutineProgress,
        catalog: Map<String, Exercise> = emptyMap(),
        leftoverTitle: String? = null,
        leftoverRoutineId: String? = null,
    ): TodayFocusHeroModel {
        val planned = agenda.firstOrNull { DailyAgenda.canOpenStart(it, selectedEpochDay) }
        if (planned != null) {
            val modality = planned.rule?.modality ?: ScheduleModality.STRENGTH
            return if (modality == ScheduleModality.CARDIO) {
                cardioHero(planned)
            } else {
                liftHero(planned, routines, catalog)
            }
        }
        if (!leftoverTitle.isNullOrBlank()) {
            val lifts = sessionLifts(leftoverRoutineId, routines).ifEmpty { programLifts(leftoverRoutineId, catalog) }
            val minutes = sessionMinutes(leftoverRoutineId, routines) ?: 0
            return TodayFocusHeroModel(
                kind = TodayFocusKind.LIFT,
                kicker = TodayFocusCopy.UP_NEXT,
                meta = TodayFocusCopy.liftsLine(minutes, lifts.size),
                title = leftoverTitle,
                body = liftSubtitle(lifts).ifBlank { leftoverTitle },
                stats = emptyList(),
                tiles = lifts.take(3).map { TodayFocusTile(it.imageKey, it.id, TodayFocusCopy.shortLift(it.id, it.name)) },
                startLabel = TodayFocusCopy.startNamed(leftoverTitle),
                occurrenceId = null,
                routineSlot = null,
                showLocation = true,
            )
        }
        val nextRoutine = when {
            !morning.done -> morning
            !evening.done -> evening
            else -> morning
        }
        val restDay = agenda.isEmpty()
        return routineHero(nextRoutine, restDay = restDay, selectedEpochDay = selectedEpochDay, todayEpochDay = todayEpochDay)
    }

    fun routineRows(
        hero: TodayFocusHeroModel,
        morning: TodayRoutineProgress,
        evening: TodayRoutineProgress,
        restLike: Boolean,
    ): Pair<String, List<TodayRoutineRowModel>> {
        val rows = listOf(morning, evening).map { progress ->
            TodayRoutineRowModel(
                slot = progress.slot,
                title = progress.title,
                detail = if (progress.done) {
                    TodayFocusCopy.doneSteps(progress.doneCount, progress.total)
                } else {
                    TodayFocusCopy.stepsLine(progress.minutes, progress.doneCount, progress.total)
                },
                done = progress.done,
                imageKey = progress.imageKey,
                exerciseId = progress.exerciseId,
            )
        }
        if (restLike && hero.routineSlot != null) {
            val remaining = rows.filter { it.slot != hero.routineSlot }
            return TodayFocusCopy.LATER_TONIGHT to remaining
        }
        val done = rows.count { it.done }
        val label = if (done == 0) {
            TodayFocusCopy.homeTotal(morning.minutes + evening.minutes)
        } else {
            TodayFocusCopy.routinesDone(done, rows.size)
        }
        return label to rows
    }

    private fun liftSubtitle(lifts: List<Exercise>): String =
        lifts.take(3).mapIndexed { index, lift ->
            val short = TodayFocusCopy.shortLiftSubtitle(lift.id, lift.name)
            if (index == 0) short.replaceFirstChar { it.titlecase() } else short
        }.joinToString(", ")

    private fun programLifts(routineId: String?, catalog: Map<String, Exercise>): List<Exercise> {
        val day = when (routineId) {
            KinobodyProgram.ROUTINE_A_ID -> KinobodyProgram.LiftDay.A
            KinobodyProgram.ROUTINE_B_ID -> KinobodyProgram.LiftDay.B
            else -> return emptyList()
        }
        return KinobodyProgram.lifts(day).mapNotNull { spec -> catalog[spec.exerciseId] }
    }

    fun programWeek(occurrences: List<ScheduleOccurrence>, rules: List<ScheduleRule>, epochDay: Long): Pair<Int, Boolean>? {
        val programRuleIds = rules.filter { KinobodyProgram.isProgramRule(it.id) }.map { it.id }.toSet()
        if (programRuleIds.isEmpty()) return null
        val start = occurrences.filter { it.ruleId in programRuleIds }.minOfOrNull { it.localEpochDay } ?: return null
        val monday = CivilDate.fromEpochDay(start).previousOrSame(Weekday.MONDAY).epochDay
        val week = KinobodyProgram.weekOf(monday, epochDay)
        return week to ProgramCycleWeeks.isDeload(week)
    }

    private fun cardioHero(item: AgendaItem): TodayFocusHeroModel {
        val zone2 = item.title.contains(ProgramCopy.ZONE2, ignoreCase = true) ||
            item.rule?.templateId?.contains("zone2") == true
        val title = if (zone2) TodayFocusCopy.ZONE2_TITLE else item.title
        val minutes = if (zone2) KinobodyProgram.ZONE2_MINUTES else KinobodyProgram.INTENSIVE_MINUTES
        return TodayFocusHeroModel(
            kind = TodayFocusKind.CARDIO,
            kicker = TodayFocusCopy.UP_NEXT,
            meta = if (Weekday.fromEpochDay(item.occurrence.localEpochDay) == Weekday.SATURDAY) {
                TodayFocusCopy.SATURDAY_MORNING
            } else {
                TodayFocusCopy.minutes(minutes)
            },
            title = title,
            body = if (zone2) TodayFocusCopy.ZONE2_BODY else ProgramCopy.ZONE2_CAPTION,
            stats = listOf(
                TodayFocusCopy.TARGET_TIME to TodayFocusCopy.minutes(minutes),
                TodayFocusCopy.EFFORT_CHECK to TodayFocusCopy.TALK_TEST,
            ),
            tiles = emptyList(),
            startLabel = TodayFocusCopy.startNamed(if (zone2) ProgramCopy.ZONE2 else item.title),
            occurrenceId = item.occurrence.id,
            routineSlot = null,
            showLocation = true,
        )
    }

    private fun liftHero(
        item: AgendaItem,
        routines: List<Routine>,
        catalog: Map<String, Exercise>,
    ): TodayFocusHeroModel {
        val routineId = item.rule?.routineId
        val fromRoutine = sessionLifts(routineId, routines)
        val lifts = fromRoutine.ifEmpty { programLifts(routineId, catalog) }
        val minutes = sessionMinutes(routineId, routines)
            ?: lifts.size.takeIf { it > 0 }?.let { (it * 8).coerceAtLeast(1) }
            ?: 0
        val subtitle = if (lifts.isEmpty()) item.kindCaption else liftSubtitle(lifts)
        return TodayFocusHeroModel(
            kind = TodayFocusKind.LIFT,
            kicker = TodayFocusCopy.UP_NEXT,
            meta = TodayFocusCopy.liftsLine(minutes, lifts.size),
            title = item.title,
            body = subtitle,
            stats = emptyList(),
            tiles = lifts.take(3).map { lift ->
                TodayFocusTile(
                    imageKey = lift.imageKey,
                    exerciseId = lift.id,
                    caption = TodayFocusCopy.shortLift(lift.id, lift.name),
                )
            },
            startLabel = TodayFocusCopy.startNamed(item.title),
            occurrenceId = item.occurrence.id,
            routineSlot = null,
            showLocation = true,
        )
    }

    private fun routineHero(
        progress: TodayRoutineProgress,
        restDay: Boolean,
        selectedEpochDay: Long,
        todayEpochDay: Long,
    ): TodayFocusHeroModel = TodayFocusHeroModel(
        kind = if (restDay) TodayFocusKind.ROUTINE else TodayFocusKind.FREE,
        kicker = TodayFocusCopy.RECOVERY_DAY,
        meta = "${progress.minutes} min, ${progress.total} steps",
        title = progress.title,
        body = if (Weekday.fromEpochDay(selectedEpochDay) == Weekday.SUNDAY) {
            TodayFocusCopy.REST_BODY
        } else {
            TodayFocusCopy.FREE_BODY
        },
        stats = emptyList(),
        tiles = progress.tiles,
        startLabel = TodayFocusCopy.startNamed(progress.title),
        occurrenceId = null,
        routineSlot = progress.slot,
        showLocation = false,
    )
}

data class TodayRoutineProgress(
    val slot: MicroRoutineSlot,
    val title: String,
    val minutes: Int,
    val doneCount: Int,
    val total: Int,
    val done: Boolean,
    val imageKey: String?,
    val exerciseId: String?,
    val tiles: List<TodayFocusTile>,
)

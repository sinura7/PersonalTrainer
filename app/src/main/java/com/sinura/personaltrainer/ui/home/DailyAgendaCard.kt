package com.sinura.personaltrainer.ui.home

import com.sinura.personaltrainer.domain.SCHEDULE_ORDER_COPY

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sinura.personaltrainer.domain.AgendaItem
import com.sinura.personaltrainer.domain.FreeStartRank
import com.sinura.personaltrainer.domain.AuxiliaryPacks
import com.sinura.personaltrainer.domain.DailyAgenda
import com.sinura.personaltrainer.domain.HomeStartCopy
import com.sinura.personaltrainer.domain.HomeToday
import com.sinura.personaltrainer.domain.MoveToToday
import com.sinura.personaltrainer.domain.PlanDayCopy
import com.sinura.personaltrainer.domain.ProgramPlanLabels
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.ScheduleKind
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.SessionOrderCopy
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.domain.DayBlockCopy
import com.sinura.personaltrainer.domain.HomeLogged
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.SessionSummary
import com.sinura.personaltrainer.domain.sessionLifts
import com.sinura.personaltrainer.domain.sessionMinutes
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/**
 * Today's occurrences — Home's only today-surface when the planner
 * generated any row (P7.5). ThisWeekCard is the empty-agenda leftover.
 *
 * Planned rows start that session (confirm). The filled Volt is
 * Start a workout and opens the start sheet (free / routine / cardio /
 * Extra). Plan still adds sessions. Still open leftovers can skip (ADR-021).
 *
 * Each session is its own [DayBlock] — still beside number and name,
 * estimate, Start beside the title — with rules between sessions: a
 * day's sessions are separate things, and the block is the control
 * (ADR-021 §1).
 */
@Composable
fun DailyAgendaCard(
    items: List<AgendaItem>,
    sessionLive: Boolean,
    onStartOccurrence: (String) -> Unit,
    onStartFree: () -> Unit,
    routines: List<Routine> = emptyList(),
    kicker: String = "Today",
    stillOpen: List<AgendaItem> = emptyList(),
    today: Long = com.sinura.personaltrainer.ui.units.LocalTodayEpochDay.current,
    quietStart: Boolean = false,
    canEditDay: Boolean = false,
    onMoveOccurrence: (String, Int) -> Unit = { _, _ -> },
    onSkipOccurrence: (String) -> Unit = {},
    confirmOccurrenceId: String? = null,
    onConfirmOccurrenceConsumed: () -> Unit = {},
    offPlanLogged: List<SessionSummary> = emptyList(),
    summariesById: Map<String, SessionSummary> = emptyMap(),
    onOpenSession: (String) -> Unit = {},
    onOpenActivity: (String) -> Unit = {},
    mutationEnabled: Boolean = true,
    onStartOccurrenceAccepted: ((String) -> Boolean)? = null,
    recoveryContent: (@Composable () -> Unit)? = null,
    /** Home owns its modal outside the virtualized board; standalone callers stay local. */
    onOpenStartConfirm: ((String) -> Unit)? = null,
    showStartAction: Boolean = true,
) {
    val catalog = items + stillOpen
    var pendingOccurrenceId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingItem = catalog.firstOrNull { item ->
        item.occurrence.id == pendingOccurrenceId && DailyAgenda.canOpenStart(item, today)
    }?.takeUnless { sessionLive }

    LaunchedEffect(pendingOccurrenceId, items, stillOpen, sessionLive, today) {
        val id = pendingOccurrenceId ?: return@LaunchedEffect
        if (sessionLive) {
            pendingOccurrenceId = null
            return@LaunchedEffect
        }
        val still = catalog.any { it.occurrence.id == id && DailyAgenda.canOpenStart(it, today) }
        if (!still) pendingOccurrenceId = null
    }
    LaunchedEffect(confirmOccurrenceId, items, stillOpen, sessionLive, today) {
        val id = confirmOccurrenceId ?: return@LaunchedEffect
        if (sessionLive) {
            onConfirmOccurrenceConsumed()
            return@LaunchedEffect
        }
        val still = catalog.any { it.occurrence.id == id && DailyAgenda.canOpenStart(it, today) }
        if (!still) return@LaunchedEffect
        pendingOccurrenceId = id
        onConfirmOccurrenceConsumed()
    }

    if (pendingItem != null) {
        val confirm = HomeToday.startConfirm(pendingItem, routines, today)
        ConfirmActionDialog(
            title = confirm.heading,
            body = confirm.body,
            confirmLabel = confirm.confirmLabel,
            onConfirm = {
                val id = pendingItem.occurrence.id
                val accepted = onStartOccurrenceAccepted?.invoke(id) ?: run {
                    onStartOccurrence(id)
                    true
                }
                if (accepted) pendingOccurrenceId = null
            },
            onDismiss = { pendingOccurrenceId = null },
            confirmEnabled = mutationEnabled,
            recoveryContent = recoveryContent,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space3)) {
        Kicker(kicker)
        if (HomeLogged.showEmptyCopy(items, stillOpen, offPlanLogged)) {
            Text(
                PlanDayCopy.EMPTY,
                style = InstrumentType.body,
                color = TextPrimary,
            )
            Text(
                HomeStartCopy.EMPTY_BODY,
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        } else if (items.size > 1) {
            Text(
                SessionOrderCopy.AGENDA_SEPARATE,
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
        if (items.isNotEmpty()) {
            val planned = items.filter { it.occurrence.status == OccurrenceStatus.PLANNED }
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.cardGap)) {
                items.forEach { item ->
                    AgendaRow(
                        item = item,
                        routines = routines,
                        todayEpochDay = today,
                        sessionLive = sessionLive,
                        leftoverLabel = false,
                        showReorder = canEditDay && planned.size > 1 && item.occurrence.status == OccurrenceStatus.PLANNED,
                        index = planned.indexOf(item),
                        lastIndex = planned.lastIndex,
                        onMove = onMoveOccurrence,
                        onOpen = {
                            onOpenStartConfirm?.invoke(item.occurrence.id)
                                ?: run { pendingOccurrenceId = item.occurrence.id }
                        },
                        summariesById = summariesById,
                        onOpenSession = onOpenSession,
                        onOpenActivity = onOpenActivity,
                        mutationEnabled = mutationEnabled,
                    )
                }
            }
            if (canEditDay && planned.size > 1) Text(SCHEDULE_ORDER_COPY, style = InstrumentType.caption, color = TextSecondary)
        }
        if (stillOpen.isNotEmpty()) {
            Kicker(MoveToToday.STILL_OPEN)
            Text(
                MoveToToday.STILL_OPEN_BODY,
                style = InstrumentType.caption,
                color = TextSecondary,
            )
            Column(
                modifier = Modifier.testTag(HomeTags.STILL_OPEN),
                verticalArrangement = Arrangement.spacedBy(Metrics.cardGap),
            ) {
                stillOpen.forEachIndexed { index, item ->
                    AgendaRow(
                        item = item,
                        routines = routines,
                        todayEpochDay = today,
                        sessionLive = sessionLive,
                        leftoverLabel = true,
                        showReorder = false,
                        index = index,
                        lastIndex = stillOpen.lastIndex,
                        onMove = { _, _ -> },
                        onOpen = {
                            onOpenStartConfirm?.invoke(item.occurrence.id)
                                ?: run { pendingOccurrenceId = item.occurrence.id }
                        },
                        onSkip = { onSkipOccurrence(item.occurrence.id) },
                        summariesById = summariesById,
                        onOpenSession = onOpenSession,
                        onOpenActivity = onOpenActivity,
                        mutationEnabled = mutationEnabled,
                    )
                }
            }
        }
        if (offPlanLogged.isNotEmpty()) {
            Kicker(HomeLogged.SECTION)
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.cardGap)) {
                offPlanLogged.forEach { summary ->
                    HomeLoggedBlock(
                        summary = summary,
                        onClick = {
                            HomeLogged.openSummary(summary, onOpenSession, onOpenActivity)
                        },
                    )
                }
            }
        }
        if (sessionLive) {
            Text(
                "Finish or discard the live session first.",
                style = InstrumentType.body,
                color = TextPrimary,
            )
        } else if (showStartAction) {
            HomeStartAction(
                rank = if (quietStart) FreeStartRank.SECONDARY else FreeStartRank.PRIMARY,
                onStartFree = onStartFree,
            )
        }
    }
}

/** Leftover sessions that used to sit under Today. The missed-week sheet hosts them now. */
@Composable
fun StillOpenLeftoverList(
    items: List<AgendaItem>,
    routines: List<Routine>,
    today: Long,
    sessionLive: Boolean,
    mutationEnabled: Boolean,
    onOpen: (String) -> Unit,
    onSkip: (String) -> Unit,
) {
    if (items.isEmpty()) return
    Kicker(MoveToToday.STILL_OPEN)
    Text(
        MoveToToday.STILL_OPEN_BODY,
        style = InstrumentType.caption,
        color = TextSecondary,
    )
    Column(
        modifier = Modifier.testTag(HomeTags.STILL_OPEN),
        verticalArrangement = Arrangement.spacedBy(Metrics.cardGap),
    ) {
        items.forEachIndexed { index, item ->
            AgendaRow(
                item = item,
                routines = routines,
                todayEpochDay = today,
                sessionLive = sessionLive,
                leftoverLabel = true,
                showReorder = false,
                index = index,
                lastIndex = items.lastIndex,
                onMove = { _, _ -> },
                onOpen = { onOpen(item.occurrence.id) },
                onSkip = { onSkip(item.occurrence.id) },
                mutationEnabled = mutationEnabled,
            )
        }
    }
}

@Composable
internal fun AgendaRow(
    item: AgendaItem,
    routines: List<Routine>,
    todayEpochDay: Long,
    sessionLive: Boolean,
    leftoverLabel: Boolean,
    showReorder: Boolean,
    index: Int,
    lastIndex: Int,
    onMove: (String, Int) -> Unit,
    onOpen: () -> Unit,
    onSkip: (() -> Unit)? = null,
    summariesById: Map<String, SessionSummary> = emptyMap(),
    onOpenSession: (String) -> Unit = {},
    onOpenActivity: (String) -> Unit = {},
    mutationEnabled: Boolean = true,
) {
    val routineId = item.rule?.routineId
    val lifts = sessionLifts(routineId, routines)
    val title = if (leftoverLabel) {
        "${Weekday.fromEpochDay(item.occurrence.localEpochDay).titleLabel()}  ·  ${item.title}"
    } else {
        item.title
    }
    val openable = DailyAgenda.canOpenStart(item, todayEpochDay)
    val pack = ScheduleKind.auxPackId(item.rule?.templateId)?.let { AuxiliaryPacks.byId(it) }
    val lines = DayBlockCopy.lines(
        names = lifts.map { it.name },
        status = item.occurrence.status,
        modality = item.rule?.modality ?: ScheduleModality.STRENGTH,
        minutes = sessionMinutes(routineId, routines),
        caption = pack?.caption ?: item.rule?.takeIf { KinobodyProgram.isProgramRule(it.id) }?.let {
            ProgramPlanLabels.rowCopy(item, deload = false).caption
        },
        startable = openable,
    )
    val canStart = openable && !sessionLive
    val completedId = item.occurrence.completedActivityId
    val canOpenDone = item.occurrence.status == OccurrenceStatus.DONE && completedId != null
    val openDone: (() -> Unit)? = if (canOpenDone) {
        {
            HomeLogged.openCompletedId(
                activityId = completedId!!,
                summariesById = summariesById,
                modality = item.rule?.modality,
                onOpenSession = onOpenSession,
                onOpenActivity = onOpenActivity,
            )
        }
    } else {
        null
    }
    val leftover = MoveToToday.isLeftover(item.occurrence, todayEpochDay)
    val showSkip = onSkip != null && leftover && !sessionLive
    DayBlock(
        title = title,
        lines = lines,
        exercises = lifts,
        action = when {
            !canStart -> null
            leftover -> MoveToToday.DO_IT_TODAY
            else -> SessionOrderCopy.START_ROW
        },
        onOpen = when {
            canStart -> onOpen
            openDone != null -> openDone
            else -> null
        },
        modifier = Modifier.testTag(HomeTags.agendaRow(item.occurrence.id)),
        enabled = !canStart || mutationEnabled,
        controls = if (!showSkip && !showReorder) {
            null
        } else {
            {
                if (showSkip && onSkip != null) {
                    TextButton(
                        onClick = onSkip,
                        enabled = mutationEnabled,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Metrics.touchMin)
                            .testTag(HomeTags.skipRow(item.occurrence.id))
                            .semantics { contentDescription = "${MoveToToday.SKIP} ${item.title}" },
                    ) {
                        Text(
                            MoveToToday.SKIP,
                            style = InstrumentType.bodyStrong,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showReorder) {
                    com.sinura.personaltrainer.ui.plan.ReorderRow(
                        title = item.title,
                        occurrenceId = item.occurrence.id,
                        index = index,
                        lastIndex = lastIndex,
                        onMove = onMove,
                        enabled = mutationEnabled,
                    )
                }
            }
        },
    )
}

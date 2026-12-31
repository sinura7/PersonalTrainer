package com.sinura.personaltrainer.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout as expandInPlace
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.domain.AnalyticsHorizon
import com.sinura.personaltrainer.ui.start.GymPickSheet
import com.sinura.personaltrainer.ui.start.GymPickMode
import com.sinura.personaltrainer.ui.workout.WorkoutPreview
import com.sinura.personaltrainer.ui.workout.WorkoutPreviewScreen
import com.sinura.personaltrainer.domain.CivilYearMonth
import com.sinura.personaltrainer.domain.DataHealthCopy
import com.sinura.personaltrainer.domain.EmptyScene
import com.sinura.personaltrainer.domain.HistoryCopy
import com.sinura.personaltrainer.domain.HistoryKind
import com.sinura.personaltrainer.domain.HistoryPeriodMath
import com.sinura.personaltrainer.domain.HistoryPeriodRange
import com.sinura.personaltrainer.domain.HorizonProgress
import com.sinura.personaltrainer.domain.HorizonTotals
import com.sinura.personaltrainer.domain.LiveBarCopy
import com.sinura.personaltrainer.domain.LiveBarKind
import com.sinura.personaltrainer.domain.SetCopy
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.components.ActionState
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.EmptyState
import com.sinura.personaltrainer.ui.components.GymChip
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.GymPickerList
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.QuietButton
import com.sinura.personaltrainer.ui.components.SessionLogRow
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.components.rememberWeekStripState
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.Haptics
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.theme.instrumentAnimateItem
import com.sinura.personaltrainer.ui.units.DateCopy
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import com.sinura.personaltrainer.ui.start.StartSheetOpener
import com.sinura.personaltrainer.util.toYearMonth
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    onOpenSession: (String) -> Unit,
    onOpenActiveSession: (String) -> Unit,
    onOpenActivity: (String) -> Unit = {},
    onOpenStartSheet: () -> Unit = {},
    /** D10: records live on Body; History only counts them and links there. */
    onOpenBodyRecords: () -> Unit = {},
    viewModel: HistoryViewModel = viewModel(),
) {
    // Deferred list content must use the same emission as its captured read-health flags.
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val memory by viewModel.periodMemory.snapshot.collectAsStateWithLifecycle()
    val requestedPeriod by viewModel.requestedPeriod.collectAsStateWithLifecycle()
    val navigationReady by viewModel.periodNavigationReady.collectAsStateWithLifecycle()
    val resumedPeriod by viewModel.resumedPeriod.collectAsStateWithLifecycle()
    var resetPeriodConfirm by rememberSaveable { mutableStateOf(false) }
    val navigateToSession by viewModel.navigateToSession.collectAsStateWithLifecycle()
    val blockedRepeat by viewModel.blockedRepeat.collectAsStateWithLifecycle()
    val repeatGymPick by viewModel.repeatGymPick.collectAsStateWithLifecycle()
    val repeatGyms by viewModel.gymsForRepeat.collectAsStateWithLifecycle()
    val repeatGymVisits by viewModel.gymVisitsForRepeat.collectAsStateWithLifecycle()
    val repeatPreview by viewModel.repeatPreviewSession.collectAsStateWithLifecycle()
    var pickedRepeatGymId by rememberSaveable { mutableStateOf<String?>(null) }
    var showRepeatGymSheet by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(repeatGymPick) {
        if (repeatGymPick == null) {
            pickedRepeatGymId = null
            showRepeatGymSheet = false
        }
    }
    val error by viewModel.error.collectAsStateWithLifecycle()
    val gymsById by viewModel.gymsById.collectAsStateWithLifecycle()
    val unit = state.unit
    val today = LocalTodayEpochDay.current
    // Own exploration before a required-read retry can temporarily remove the calendar.
    val calendarState = rememberWeekStripState()
    var secondary by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDay = HistoryPeriodMath.anchor(
        selection = state.selection, today = state.today, weekStart = state.weekStart,
        completedEpochDays = state.completedEpochDays,
    ).epochDay

    LaunchedEffect(today) { viewModel.updateToday(today) }
    LaunchedEffect(navigateToSession) {
        val target = navigateToSession ?: return@LaunchedEffect
        onOpenActiveSession(target)
        viewModel.onNavigationHandled()
    }
    Box(Modifier.fillMaxSize().background(Pit)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag(HistoryTags.LIST),
            contentPadding = PaddingValues(
                start = Metrics.gutter, end = Metrics.gutter,
                top = Metrics.space2, bottom = Metrics.space7,
            ),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            item(key = "heading") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                ) {
                    Text("History", style = InstrumentType.display, color = TextPrimary,
                        modifier = Modifier.semantics { heading() })
                    StartSheetOpener(onOpen = onOpenStartSheet,
                        modifier = Modifier.testTag(HistoryTags.START_SHEET))
                }
            }
            if (memory.saving || memory.error != null || resumedPeriod == state.selection) {
                item(key = "period-memory") {
                    Column(
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                    ) {
                        if (memory.saving) Text("Keeping your period…", style = InstrumentType.caption,
                            color = TextSecondary, modifier = Modifier.testTag(HistoryPeriodMemoryTags.KEEPING))
                        if (resumedPeriod != null && resumedPeriod == state.selection) {
                            Text("Selected period restored.", style = InstrumentType.caption, color = TextSecondary,
                                modifier = Modifier.testTag(HistoryPeriodMemoryTags.RESUMED))
                        }
                        memory.error?.let { message ->
                            Text(message, style = InstrumentType.caption, color = TextSecondary,
                                modifier = Modifier.testTag(HistoryPeriodMemoryTags.ERROR))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                                TextButton(onClick = viewModel.periodMemory::retry, enabled = !memory.saving,
                                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(HistoryPeriodMemoryTags.RETRY)) {
                                    Text("Try again", style = InstrumentType.bodyStrong, color = TextSecondary)
                                }
                                if (memory.needsReset) TextButton(onClick = { resetPeriodConfirm = true },
                                    enabled = !memory.saving,
                                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(HistoryPeriodMemoryTags.RESET)) {
                                    Text("Reset remembered period", style = InstrumentType.bodyStrong, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
            when {
                state.isLoading || !navigationReady || state.selection != requestedPeriod ->
                    item(key = "loading") {
                        Text(
                            "Loading history",
                            style = InstrumentType.body,
                            color = TextSecondary,
                            modifier = Modifier.testTag(HistoryTags.LOADING),
                        )
                    }
                state.unavailable -> item(key = "unavailable") {
                    EmptyState(
                        scene = EmptyScene.RETRY,
                        title = DataHealthCopy.HISTORY_TITLE, body = DataHealthCopy.HISTORY_BODY,
                        actionLabel = DataHealthCopy.RETRY, onAction = viewModel::retryHistory,
                        compact = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    if (state.stale) item(key = "stale") {
                        HistoryRetryNotice(viewModel::retryHistory, HistoryTags.STALE_RETRY)
                    }
                    item(key = "horizon") {
                        HorizonPicker(
                            horizon = state.horizon, totals = state.horizonTotals,
                            progress = state.horizonProgress, onSelect = viewModel::setHorizon,
                            range = state.periodRange, progressLoading = state.progressLoading,
                            progressFailed = state.progressFailed, onRetry = viewModel::retryHistory,
                            onOpenBodyRecords = onOpenBodyRecords,
                        )
                    }
                    item(key = "period-controls") {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                        ) {
                            if (state.horizon != AnalyticsHorizon.ALL_TIME) {
                                QuietButton(text = "Previous", onClick = viewModel::showPreviousPeriod, plain = true,
                                    modifier = Modifier.testTag(HistoryTags.PREVIOUS))
                                QuietButton(text = "Next", onClick = viewModel::showNextPeriod, enabled = state.canGoNext, plain = true,
                                    modifier = Modifier.testTag(HistoryTags.NEXT))
                            }
                            QuietButton(text = "Current", onClick = viewModel::showCurrentPeriod, plain = true,
                                modifier = Modifier.testTag(HistoryTags.CURRENT))
                            QuietButton(text = HistoryCopy.LIFETIME_BLOCKS, onClick = { secondary = BLOCKS },
                                plain = true, maxLines = Int.MAX_VALUE,
                                modifier = Modifier.testTag(HistoryTags.LIFETIME_BLOCKS))
                        }
                    }
                    when (state.horizon) {
                        AnalyticsHorizon.DAY, AnalyticsHorizon.WEEK, AnalyticsHorizon.MONTH ->
                            item(key = "calendar") {
                                TrainingCalendarCard(
                                    month = state.calendar, weekStart = state.weekStart,
                                    today = LocalDate.ofEpochDay(state.today.epochDay),
                                    selectedEpochDay = selectedDay, horizon = state.horizon,
                                    onSelectDay = viewModel::selectDay, unit = unit,
                                    stripState = calendarState,
                                    completedEpochDays = state.completedEpochDays,
                                    modifier = Modifier.drawIntoHistoryGutter(),
                                )
                            }
                        AnalyticsHorizon.YEAR -> item(key = "year-months") {
                            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                                val year = LocalDate.ofEpochDay(selectedDay).year
                                for (number in 1..12) {
                                    val month = CivilYearMonth(year, number)
                                    val count = state.summaries.count {
                                        val day = LocalDate.ofEpochDay(it.localEpochDay)
                                        day.year == year && day.monthValue == number
                                    }
                                    SecondaryGymButton(
                                        text = "${DateCopy.monthYear(month.toYearMonth())} · $count ${HistoryCopy.sessionsLabel(count)}",
                                        onClick = { viewModel.selectMonth(month) },
                                        enabled = HistoryPeriodMath.canSelectMonth(
                                            month = month, today = state.today,
                                            completedEpochDays = state.completedEpochDays,
                                        ),
                                        modifier = Modifier.fillMaxWidth().testTag(HistoryTags.month(month)),
                                    )
                                }
                            }
                        }
                        AnalyticsHorizon.ALL_TIME -> Unit
                    }
                    if (state.summaries.isEmpty()) item(key = "empty-period") {
                        EmptyState(
                            scene = EmptyScene.LOG, title = HistoryCopy.EMPTY_PERIOD_TITLE,
                            body = HistoryCopy.EMPTY_PERIOD, compact = true,
                            modifier = Modifier.fillMaxWidth().testTag(HistoryTags.EMPTY),
                        )
                    }
                    state.monthGroups.forEach { group ->
                        stickyHeader(key = "month-${group.month}") {
                            Text(
                                text = DateCopy.monthYear(group.month.toYearMonth()),
                                style = InstrumentType.caption,
                                color = TextTertiary,
                                modifier = Modifier.fillMaxWidth().background(Pit)
                                    .testTag(HistoryTags.monthHeader(group.month))
                                    .padding(top = Metrics.space2, bottom = Metrics.space1),
                            )
                        }
                        itemsIndexed(group.entries, key = { _, entry -> "${entry.kind}:${entry.id}" }) { index, entry ->
                            Column(
                                modifier = instrumentAnimateItem()
                                    .testTag(HistoryTags.row(entry.kind, entry.id)),
                            ) {
                                if (index > 0) HairlineDivider(startIndent = 0.dp)
                                val gym = entry.gymId?.let { gymsById[it] }
                                val showGym = entry.workingSets > 0 ||
                                    entry.kind == com.sinura.personaltrainer.domain.HistoryKind.WORKOUT
                                SessionLogRow(
                                    title = entry.title, dateLabel = DateCopy.civilDate(entry.localEpochDay),
                                    workingSets = entry.workingSets, work = entry.work,
                                    durationMinutes = entry.durationMinutes, stills = entry.stills,
                                    gym = gym,
                                    showGymTag = showGym && !(entry.workingSets == 0 && entry.kind == com.sinura.personaltrainer.domain.HistoryKind.ACTIVITY),
                                    onClick = {
                                        if (entry.kind == HistoryKind.ACTIVITY) onOpenActivity(entry.id)
                                        else onOpenSession(entry.id)
                                    },
                                    onRepeat = if (entry.kind == HistoryKind.WORKOUT)
                                        { { viewModel.repeatSession(entry.id) } } else null,
                                    reflowContent = true,
                                    durationLabel = HistoryCopy.activeDuration(entry.durationMinutes),
                                    unit = unit,
                                )
                            }
                        }
                    }
                }
            }
        }
        error?.let { message ->
            GymErrorBanner(message = message, onDismiss = viewModel::onErrorShown,
                modifier = Modifier.align(Alignment.BottomCenter).padding(Metrics.gutter))
        }
    }
    if (resetPeriodConfirm) ConfirmActionDialog(
        title = "Reset the remembered period?",
        body = "History will open on the current month. Your recorded activities stay saved.",
        confirmLabel = "Reset period",
        onConfirm = { resetPeriodConfirm = false; viewModel.periodMemory.reset() },
        onDismiss = { resetPeriodConfirm = false },
        confirmEnabled = !memory.saving,
        canConfirm = { !viewModel.periodMemory.snapshot.value.saving },
    )
    // D10: blocks are the only lifetime sheet left; records live on Body.
    if (secondary == BLOCKS) {
        val successfulEmpty = !state.blocksLoading && !state.blocksUnavailable && !state.blocksStale
        HistoryLifetimeSheet(
            title = HistoryCopy.LIFETIME_BLOCKS,
            loading = state.blocksLoading, unavailable = state.blocksUnavailable, stale = state.blocksStale,
            onRetry = viewModel::retryHistory, onDismiss = { secondary = null },
        ) {
            if (successfulEmpty && state.pastBlocks.isEmpty()) item(key = "empty-blocks") {
                Text("No completed blocks yet.", style = InstrumentType.body, color = TextSecondary)
            }
            items(state.pastBlocks, key = { it.block.startEpochDay }) { FinishedBlockCard(it, unit) }
        }
    }
    val previewSession = repeatPreview?.takeIf { it.id == repeatGymPick }
    if (previewSession != null) {
        val pickedGym = repeatGyms.firstOrNull { it.id == pickedRepeatGymId }
        WorkoutPreviewScreen(
            model = WorkoutPreview.fromSession(
                session = previewSession,
                fallbackTitle = stringResource(R.string.preview_workout_title),
            ),
            unit = unit,
            onBegin = {
                val gym = pickedRepeatGymId ?: return@WorkoutPreviewScreen
                viewModel.fulfillRepeatGym(gym)
            },
            onBack = viewModel::dismissRepeatGymPick,
            onReorder = {},
            onAddLift = viewModel::dismissRepeatGymPick,
            showReorder = false,
            beginState = if (pickedRepeatGymId == null) ActionState.Disabled else ActionState.Enabled,
            gymShortName = pickedGym?.shortName,
            onChangeGym = { showRepeatGymSheet = true },
            contextContent = {
                if (pickedGym == null) {
                    GymPickerList(
                        gyms = repeatGyms,
                        visits = repeatGymVisits,
                        selectedId = null,
                        onPick = { pickedRepeatGymId = it },
                    )
                } else {
                    GymChip(gym = pickedGym, onClick = { showRepeatGymSheet = true })
                }
            },
        )
    }
    GymPickSheet(
        visible = showRepeatGymSheet,
        mode = GymPickMode.SELECT_ONLY,
        title = stringResource(R.string.gym_pick_sheet_title),
        caption = stringResource(R.string.gym_step_caption),
        gyms = repeatGyms,
        visits = repeatGymVisits,
        selectedId = pickedRepeatGymId,
        pendingGymId = null,
        loading = false,
        error = null,
        onRetry = {},
        onPick = { id ->
            showRepeatGymSheet = false
            pickedRepeatGymId = id
        },
        onCancel = { showRepeatGymSheet = false },
    )
    if (blockedRepeat != null) {
        ConfirmActionDialog(
            title = "Session in progress",
            body = "Finish or discard the current session before starting another.",
            confirmLabel = LiveBarCopy.resumeLabel(LiveBarKind.WORKOUT),
            onConfirm = viewModel::resumeBlockedSession, onDismiss = viewModel::dismissBlockedRepeat,
        )
    }
}

@Composable
private fun HistoryRetryNotice(onRetry: () -> Unit, tag: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
        Text(HistoryCopy.STALE_LIST, style = InstrumentType.caption, color = TextSecondary)
        QuietButton(text = DataHealthCopy.RETRY, onClick = onRetry, plain = true, modifier = Modifier.testTag(tag))
    }
}

/** Values share the selected range; pending and failed progress never become computed zero. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun HorizonPicker(
    horizon: AnalyticsHorizon,
    totals: HorizonTotals?,
    onSelect: (AnalyticsHorizon) -> Unit,
    modifier: Modifier = Modifier,
    progress: HorizonProgress? = null,
    range: HistoryPeriodRange? = null,
    progressLoading: Boolean = false,
    progressFailed: Boolean = false,
    onRetry: () -> Unit = {},
    onOpenBodyRecords: () -> Unit = {},
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            AnalyticsHorizon.entries.forEach { entry ->
                HistoryPeriodChoice(entry = entry, selected = horizon == entry, onSelect = { onSelect(entry) })
            }
        }
        totals?.let { numbers ->
            val title = range?.let(DateCopy::periodRange) ?: HistoryCopy.windowTitle(horizon)
            val dayLabel = if (numbers.trainedDays == 1) "day" else "days"
            val spoken = buildList {
                add(title)
                add("${numbers.sessionCount} ${HistoryCopy.sessionsLabel(numbers.sessionCount)}")
                add("${numbers.trainedDays} $dayLabel")
                add("${numbers.workingSets} sets")
                add(HistoryCopy.activeDuration(numbers.activeMinutes))
                if (!progressLoading && !progressFailed && progress != null) add("${progress.recordsBroken} PRs")
                if (progressFailed) add(HistoryCopy.PROGRESS_FAILED)
                else if (progressLoading || progress == null) add(HistoryCopy.PROGRESS_LOADING)
            }.joinToString(", ")
            Column(
                modifier = Modifier.fillMaxWidth().testTag(HistoryTags.READOUT)
                    .semantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(title, style = InstrumentType.title, color = TextPrimary,
                    modifier = Modifier.testTag(HistoryTags.RANGE_TITLE).semantics { heading() })
                FlowRow(
                    modifier = Modifier.fillMaxWidth().testTag(HistoryTags.FACTS),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
                    verticalArrangement = Arrangement.spacedBy(Metrics.space2),
                ) {
                    HistoryMetric(value = numbers.sessionCount.toString(), label = HistoryCopy.sessionsLabel(numbers.sessionCount),
                        modifier = Modifier.testTag(HistoryTags.SESSION_COUNT), prominent = true)
                    HistoryMetric(value = numbers.trainedDays.toString(), label = dayLabel,
                        modifier = Modifier.testTag(HistoryTags.TRAINED_DAYS), prominent = true)
                    HistoryMetric(value = numbers.workingSets.toString(), label = "sets",
                        modifier = Modifier.testTag(HistoryTags.WORKING_SETS), prominent = true)
                    HistoryMetric(value = HistoryCopy.activeDuration(numbers.activeMinutes), label = "active time",
                        modifier = Modifier.testTag(HistoryTags.ACTIVE_TIME), prominent = true)
                    if (!progressLoading && !progressFailed && progress != null)
                        HistoryMetric(value = progress.recordsBroken.toString(), label = "PRs",
                            modifier = Modifier.testTag(HistoryTags.RECORD_COUNT), prominent = true)
                }
                if (!progressLoading && !progressFailed && progress != null) {
                    QuietButton(text = stringResource(R.string.history_records_on_body), onClick = onOpenBodyRecords,
                        plain = true, modifier = Modifier.testTag(HistoryTags.RECORDS_ON_BODY))
                }
                when {
                    progressFailed -> Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                        Text(HistoryCopy.PROGRESS_FAILED, style = InstrumentType.body, color = TextSecondary,
                            modifier = Modifier.testTag(HistoryTags.PROGRESS_FAILED))
                        QuietButton(text = DataHealthCopy.RETRY, onClick = onRetry, plain = true,
                            modifier = Modifier.testTag(HistoryTags.PROGRESS_RETRY))
                    }
                    progressLoading || progress == null ->
                        Text(HistoryCopy.PROGRESS_LOADING, style = InstrumentType.body, color = TextSecondary,
                            modifier = Modifier.testTag(HistoryTags.PROGRESS_LOADING))
                    else -> progress.movedMost?.let { moved ->
                        Column(Modifier.fillMaxWidth().testTag(HistoryTags.MOVED_MOST),
                            verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                            Text(HistoryCopy.MOVED_MOST, style = InstrumentType.caption, color = TextTertiary)
                            Text(moved.exerciseName, style = InstrumentType.body, color = TextSecondary)
                            Text("${moved.fromLabel} → ${moved.toLabel}", style = InstrumentType.numeralSm, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

/** Lets the month calendar use 8 dp of each 16 dp History gutter so seven 48 dp days fit. */
private fun Modifier.drawIntoHistoryGutter(): Modifier =
    expandInPlace { measurable, constraints ->
        val extra = Metrics.space2.roundToPx()
        val expandedMax = if (constraints.hasBoundedWidth) {
            constraints.maxWidth + extra * 2
        } else {
            constraints.maxWidth
        }
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth + extra * 2).coerceAtMost(expandedMax),
                maxWidth = expandedMax,
            ),
        )
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
        layout(width, placeable.height) {
            placeable.placeRelative(if (constraints.hasBoundedWidth) -extra else 0, 0)
        }
    }

@Composable
private fun HistoryPeriodChoice(entry: AnalyticsHorizon, selected: Boolean, onSelect: () -> Unit) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .widthIn(min = Metrics.touchMin)
            .heightIn(min = Metrics.touchMin)
            .drawBehind {
                val stroke = if (selected) Metrics.emphasisBorder.toPx() else Metrics.hairline.toPx()
                val y = size.height - stroke / 2
                drawLine(
                    color = if (selected) Volt else Hairline,
                    start = Offset(x = Metrics.space2.toPx(), y = y),
                    end = Offset(x = size.width - Metrics.space2.toPx(), y = y),
                    strokeWidth = stroke,
                )
            }
            .selectable(selected = selected, role = Role.RadioButton, onClick = {
                Haptics.tickLight(view)
                onSelect()
            })
            .testTag(HistoryTags.horizon(entry))
            .padding(horizontal = Metrics.space2),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = entry.label, style = InstrumentType.bodyStrong,
            color = if (selected) TextPrimary else TextSecondary)
    }
}

@Composable
private fun HistoryMetric(value: String, label: String, modifier: Modifier = Modifier, prominent: Boolean = false) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
        verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = if (prominent) InstrumentType.bodyStrong else InstrumentType.caption,
            color = if (prominent) TextPrimary else TextSecondary)
        Text(label, style = InstrumentType.caption, color = TextSecondary)
    }
}

internal object HistoryPeriodMemoryTags {
    const val KEEPING = "history-period-keeping"
    const val RESUMED = "history-period-resumed"
    const val ERROR = "history-period-memory-error"
    const val RETRY = "history-period-memory-retry"
    const val RESET = "history-period-memory-reset"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryLifetimeSheet(
    title: String,
    loading: Boolean,
    unavailable: Boolean,
    stale: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface3,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().testTag(HistoryTags.SECONDARY_LIST),
            contentPadding = PaddingValues(horizontal = Metrics.gutter, vertical = Metrics.space3),
            verticalArrangement = Arrangement.spacedBy(Metrics.space3),
        ) {
            item(key = "title") {
                Text(title, style = InstrumentType.title, color = TextPrimary,
                    modifier = Modifier.semantics { heading() })
            }
            item(key = "close") {
                QuietButton(text = "Close", onClick = onDismiss, modifier = Modifier.testTag(HistoryTags.SECONDARY_CLOSE))
            }
            if (loading) item(key = "loading") {
                Text("Loading $title…", style = InstrumentType.body, color = TextSecondary,
                    modifier = Modifier.testTag(HistoryTags.SECONDARY_LOADING))
            }
            if (unavailable || stale) item(key = "health") {
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text(if (unavailable) "$title could not be loaded." else "$title is behind. Retry to refresh.",
                        style = InstrumentType.body, color = TextSecondary,
                        modifier = Modifier.testTag(HistoryTags.SECONDARY_FAILED))
                    QuietButton(text = DataHealthCopy.RETRY, onClick = onRetry,
                        modifier = Modifier.testTag(HistoryTags.SECONDARY_RETRY))
                }
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishedBlockCard(finished: FinishedBlock, unit: WeightUnit) {
    val review = finished.review
    val span = "${DateCopy.civilDate(finished.block.startEpochDay)} – ${DateCopy.civilDate(finished.block.endExclusiveEpochDay - 1)}"
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        HairlineDivider(startIndent = 0.dp)
        Text("${review.weeks} weeks · $span", style = InstrumentType.title, color = TextPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
            HistoryMetric(review.daysTrained.toString(), "days")
            HistoryMetric(review.workingSets.toString(), "sets")
            val work = SetCopy.workColumn(review.work, unit)
            HistoryMetric(work.value, work.label)
            HistoryMetric(review.recordsBroken.toString(), "PRs")
        }
        SetCopy.bodyweightLine(review.bodyweight, unit)?.let { line ->
            Text("Bodyweight · $line", style = InstrumentType.body, color = TextSecondary)
        }
        review.movers.forEach { mover ->
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                Text(mover.exerciseName, style = InstrumentType.body, color = TextSecondary)
                Text("${mover.fromLabel} → ${mover.toLabel}", style = InstrumentType.numeralSm, color = TextSecondary)
            }
        }
    }
}

private const val BLOCKS = "blocks"

object HistoryTags {
    const val RECORDS_ON_BODY = "history-records-on-body"
    const val LIST = "history-period-list"
    const val LOADING = "history-period-loading"
    const val STALE_RETRY = "history-stale-retry"
    const val DAY = "history-horizon-day"
    const val WEEK = "history-horizon-week"
    const val MONTH = "history-horizon-month"
    const val YEAR = "history-horizon-year"
    const val ALL = "history-horizon-all"
    const val READOUT = "history-horizon-readout"
    const val RANGE_TITLE = "history-period-range"
    const val FACTS = "history-recorded-facts"
    const val SESSION_COUNT = "history-recorded-session-count"
    const val TRAINED_DAYS = "history-recorded-days"
    const val WORKING_SETS = "history-recorded-sets"
    const val ACTIVE_TIME = "history-recorded-active-time"
    const val RECORD_COUNT = "history-recorded-prs"
    const val MOVED_MOST = "history-moved-most"
    const val EMPTY = "history-empty-log"
    const val START_SHEET = "history-start-sheet"
    const val PREVIOUS = "history-period-previous"
    const val NEXT = "history-period-next"
    const val CURRENT = "history-period-current"
    const val CALENDAR = "history-period-calendar"
    const val CALENDAR_SCROLL = "history-calendar-scroll"
    const val LIFETIME_BLOCKS = "history-lifetime-blocks"
    const val SECONDARY_LIST = "history-secondary-list"
    const val SECONDARY_CLOSE = "history-secondary-close"
    const val SECONDARY_RETRY = "history-secondary-retry"
    const val SECONDARY_LOADING = "history-secondary-loading"
    const val SECONDARY_FAILED = "history-secondary-failed"
    const val PROGRESS_LOADING = "history-progress-loading"
    const val PROGRESS_FAILED = "history-progress-failed"
    const val PROGRESS_RETRY = "history-progress-retry"
    const val MONTH_HEADER_PREFIX = "history-month-header-"

    fun row(kind: HistoryKind, id: String) = "history-row-$kind-$id"
    fun monthHeader(month: CivilYearMonth) = "$MONTH_HEADER_PREFIX$month"
    fun month(month: CivilYearMonth) = "history-year-month-$month"
    fun day(epochDay: Long) = "history-day-$epochDay"
    fun date(epochDay: Long) = "history-date-$epochDay"
    fun weekday(column: Int) = "history-weekday-$column"
    fun horizon(horizon: AnalyticsHorizon): String = when (horizon) {
        AnalyticsHorizon.DAY -> DAY
        AnalyticsHorizon.WEEK -> WEEK
        AnalyticsHorizon.MONTH -> MONTH
        AnalyticsHorizon.YEAR -> YEAR
        AnalyticsHorizon.ALL_TIME -> ALL
    }
}

package com.sinura.personaltrainer.ui.home

import com.sinura.personaltrainer.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.data.draft.RememberedHomeDay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.DailyAgenda
import com.sinura.personaltrainer.domain.GymAdmission
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.CanonicalMuscle
import com.sinura.personaltrainer.domain.HomeToday
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.LighterWeek
import com.sinura.personaltrainer.domain.MastheadCopy
import com.sinura.personaltrainer.domain.PlanDayCopy
import com.sinura.personaltrainer.domain.ScheduleConfidence
import com.sinura.personaltrainer.domain.SessionFocusKind
import com.sinura.personaltrainer.domain.SuggestedTrainingDay
import com.sinura.personaltrainer.domain.StartSessionConfirm
import com.sinura.personaltrainer.domain.UndoHostCopy
import com.sinura.personaltrainer.domain.WeekBoard
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.domain.WeightConverter
import com.sinura.personaltrainer.domain.HomeLogged
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.TodayFocusCopy
import com.sinura.personaltrainer.domain.TodayFocusModel
import com.sinura.personaltrainer.domain.TodayFocusTile
import com.sinura.personaltrainer.domain.TodayRoutineProgress
import com.sinura.personaltrainer.domain.featuredSession
import com.sinura.personaltrainer.domain.leftoverLiftNames
import com.sinura.personaltrainer.domain.nextSessionReason
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.LocalExerciseGymId
import com.sinura.personaltrainer.ui.plan.MissedWorkPreviewSheet
import com.sinura.personaltrainer.ui.plan.MissedWorkRetainedCard
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.FieldComplaint
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.GymUndoHost
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.NumberEntryDialog
import com.sinura.personaltrainer.ui.components.ResumeOrDiscardDialog
import com.sinura.personaltrainer.ui.components.ScreenLoading
import com.sinura.personaltrainer.ui.components.WeekStrip
import com.sinura.personaltrainer.ui.components.rememberWeekStripState
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import com.sinura.personaltrainer.ui.units.DateCopy
import com.sinura.personaltrainer.ui.update.DebugUpdateBanner
import com.sinura.personaltrainer.ui.update.rememberDebugUpdatePort
import java.time.LocalDate
import java.util.UUID

@Composable
fun HomeScreen(
    onResumeWorkout: (String) -> Unit,
    /** False while another tab is current; AppNav then consumes gate navigation instead. */
    isCurrent: Boolean = true,
    onOpenPlan: () -> Unit,
    onOpenRoutine: (String) -> Unit = {},
    onOpenSession: (String) -> Unit = {},
    onOpenActivity: (String) -> Unit = {},
    onLogActivity: (String) -> Unit = {},
    onOpenLiveCardio: (String) -> Unit = {},
    /** Opens the shared [com.sinura.personaltrainer.ui.start.StartChooser], the one Start path. */
    onOpenStartSheet: () -> Unit = {},
    /** Opens the chooser naming the selected day when it is not today (V2 date line). */
    onOpenStartSheetFrom: ((Long?) -> Unit)? = null,
    pendingOccurrenceStartId: String? = null,
    /** The delivery behind a reminder's Start, marked used only once the start opens. */
    pendingOccurrenceDeliveryId: String? = null,
    /** One intentional reminder tap; retained while the required reads are waiting. */
    pendingOccurrenceRequestId: String? = null,
    onPendingOccurrenceConsumed: () -> Unit = {},
    pendingOccurrenceReviewId: String? = null,
    onPendingOccurrenceReviewConsumed: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val missedWork by viewModel.missedWork.snapshot.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.missedWork.readRetained() }
    val dayMemory by viewModel.rememberedDay.snapshot.collectAsStateWithLifecycle()
    val microUi by viewModel.microRoutines.ui.collectAsStateWithLifecycle()
    var microSlot by rememberSaveable { mutableStateOf<String?>(null) }
    val starting by viewModel.startState.collectAsStateWithLifecycle()
    // Capture the action that this frame actually presents. A delegated State read
    // inside an old callback would otherwise turn its Start into a later Retry.
    val renderedStartAttemptId = starting.attemptId
    val renderedCanRetry = starting.canRetry
    val renderedOccurrenceId = starting.occurrenceId
    val startedSessionId by viewModel.navigateToSession.collectAsStateWithLifecycle()
    val cardioId by viewModel.navigateToCardio.collectAsStateWithLifecycle()
    val composerMode by viewModel.navigateToComposer.collectAsStateWithLifecycle()
    val editorId by viewModel.navigateToEditor.collectAsStateWithLifecycle()
    LaunchedEffect(editorId) {
        val id = editorId ?: return@LaunchedEffect
        onOpenRoutine(id)
        viewModel.onEditorNavigationHandled()
    }
    LaunchedEffect(
        pendingOccurrenceStartId,
        pendingOccurrenceDeliveryId,
        pendingOccurrenceRequestId,
        state.readState,
        state.retryPending,
    ) {
        val id = pendingOccurrenceStartId ?: return@LaunchedEffect
        if (viewModel.dispatchPendingOccurrenceStart(id, pendingOccurrenceDeliveryId, pendingOccurrenceRequestId)) {
            onPendingOccurrenceConsumed()
        }
    }
    LaunchedEffect(pendingOccurrenceReviewId) {
        val id = pendingOccurrenceReviewId ?: return@LaunchedEffect
        viewModel.reviewOccurrence(id)
        onPendingOccurrenceReviewConsumed()
    }
    val blocked by viewModel.blockedByInProgress.collectAsStateWithLifecycle()
    val blockedOwner = blocked
    val skippedDay by viewModel.skippedDay.collectAsStateWithLifecycle()
    val unit = LocalWeightUnit.current
    val sessionLive = state.sessionLive
    var weighingIn by rememberSaveable { mutableStateOf(false) }
    val bodyweightSaved by viewModel.bodyweightSaved.collectAsStateWithLifecycle()
    LaunchedEffect(bodyweightSaved) {
        if (bodyweightSaved) {
            weighingIn = false
            viewModel.onBodyweightSaveHandled()
        }
    }
    val today = LocalTodayEpochDay.current
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today) }
    var selectedByUser by rememberSaveable { mutableStateOf(selectedEpochDay != today) }
    var dayMemoryApplied by rememberSaveable { mutableStateOf(false) }
    var dayResumed by rememberSaveable { mutableStateOf(false) }
    var dayPicker by remember { mutableStateOf(false) }
    var resetDayConfirm by remember { mutableStateOf(false) }
    val selectDay: (Long) -> Unit = { day ->
        if (viewModel.canEditStartChoice() &&
            viewModel.rememberedDay.choose(RememberedHomeDay(day, today))
        ) {
            selectedEpochDay = day
            selectedByUser = true
            dayResumed = false
            dayPicker = false
        }
    }
    val weekStripState = rememberWeekStripState()
    var lastToday by rememberSaveable { mutableLongStateOf(today) }
    // Modal ownership must outlive a LazyColumn item leaving composition. Inserting the
    // recovery banner or scrolling the underlying board must never dismiss a pending start.
    var plannedStartPending by rememberSaveable(stateSaver = HomePlannedStartSaver) {
        mutableStateOf<HomePlannedStart?>(null)
    }
    var fallbackStartPending by rememberSaveable(stateSaver = HomeFallbackStartSaver) {
        mutableStateOf<HomeFallbackStart?>(null)
    }
    // Admission keeps the authored surface. Only an actual open/conflict outcome releases it.
    LaunchedEffect(startedSessionId) {
        val id = startedSessionId ?: return@LaunchedEffect
        plannedStartPending = null
        fallbackStartPending = null
        onResumeWorkout(id)
        viewModel.onSessionNavigationHandled()
    }
    LaunchedEffect(cardioId) {
        val id = cardioId ?: return@LaunchedEffect
        plannedStartPending = null
        fallbackStartPending = null
        onOpenLiveCardio(id)
        viewModel.onCardioNavigationHandled()
    }
    LaunchedEffect(composerMode, isCurrent) {
        val mode = composerMode ?: return@LaunchedEffect
        // Off Home the AppNav host consumes it; consuming here too would open it twice.
        if (!isCurrent) return@LaunchedEffect
        plannedStartPending = null
        fallbackStartPending = null
        onLogActivity(mode)
        viewModel.onComposerNavigationHandled()
    }
    LaunchedEffect(blocked) {
        if (blocked != null) {
            plannedStartPending = null
            fallbackStartPending = null
        }
    }
    val reviewOccurrenceId by viewModel.reviewOccurrenceId.collectAsStateWithLifecycle()
    val focusEpochDay by viewModel.focusEpochDay.collectAsStateWithLifecycle()
    val recoveryContent: (@Composable () -> Unit)? = if (state.readProblem != null) {
        { HomeReadRecovery(state = state, onRetry = { viewModel.retryRead() }) }
    } else {
        null
    }
    // Saveable selection and modal state stay mounted even before a usable board exists.
    // Temporary unread/default week values never clamp a chosen day.
    LaunchedEffect(today) {
        if (selectedEpochDay == lastToday) {
            selectedEpochDay = today
            if (dayMemoryApplied && today != lastToday) {
                viewModel.rememberedDay.choose(RememberedHomeDay(today, today))
            }
        }
        lastToday = today
    }
    LaunchedEffect(dayMemory.loaded, dayMemory.restored, dayMemory.error, state.readState, state.weekStartEpochDay) {
        if (dayMemoryApplied || !dayMemory.loaded || dayMemory.error != null ||
            state.readState != HomeReadState.CURRENT
        ) return@LaunchedEffect
        val remembered = dayMemory.restored
        if (!selectedByUser && remembered != null) {
            val restored = if (remembered.selectedEpochDay == remembered.todayEpochDay) today else remembered.selectedEpochDay
            selectedEpochDay = restored.takeIf { it in state.weekStartEpochDay..(state.weekStartEpochDay + 6) }
                ?: today.coerceIn(state.weekStartEpochDay, state.weekStartEpochDay + 6)
            dayResumed = restored == selectedEpochDay
        }
        dayMemoryApplied = true
    }
    LaunchedEffect(dayMemory.resetSerial) {
        if (viewModel.rememberedDay.consumeReset(dayMemory.resetSerial)) {
            selectedEpochDay = today
            selectedByUser = false
            dayResumed = false
        }
    }
    LaunchedEffect(state.readState, state.weekStartEpochDay, today) {
        if (state.readState != HomeReadState.CURRENT) return@LaunchedEffect
        val start = state.weekStartEpochDay
        val end = start + 6
        if (selectedEpochDay !in start..end) {
            selectedEpochDay = today.coerceIn(start, end)
            dayResumed = false
            if (dayMemoryApplied) viewModel.rememberedDay.choose(RememberedHomeDay(selectedEpochDay, today))
        }
    }
    LaunchedEffect(focusEpochDay, starting.pending) {
        if (starting.pending) return@LaunchedEffect
        val day = focusEpochDay ?: return@LaunchedEffect
        selectedEpochDay = day
        selectedByUser = true
        dayResumed = false
        viewModel.rememberedDay.choose(RememberedHomeDay(day, today))
        viewModel.onFocusEpochDayHandled()
    }

    // Starting a planned day while another session is live is a question, not something the
    // app answers on the user's behalf. Composed before the loading return so it survives a
    // recomposition that briefly reports loading.
    if (blockedOwner != null) {
        ResumeOrDiscardDialog(
            onResume = {
                viewModel.resumeBlocked(expectedBlocked = blockedOwner, expectedAttemptId = renderedStartAttemptId)
            },
            onDiscardAndStart = {
                if (viewModel.blockedByInProgress.value == blockedOwner &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId
                ) {
                    if (renderedCanRetry) viewModel.retryStart(expectedAttemptId = renderedStartAttemptId)
                    else viewModel.discardBlockedAndStart(
                        expectedBlocked = blockedOwner,
                        expectedAttemptId = renderedStartAttemptId,
                    )
                }
            },
            onDismiss = {
                viewModel.dismissBlockedStart(expectedBlocked = blockedOwner, expectedAttemptId = renderedStartAttemptId)
            },
            discardEnabled = state.mutationEnabled && !starting.pending &&
                (starting.error == null || starting.canRetry),
            recoveryContent = {
                HomeStartRecovery(startStatus = starting, retryEnabled = false, onRetry = {})
                recoveryContent?.invoke()
            },
            title = if (starting.discardedOriginal) "Start the selected workout" else "A workout is already in progress",
            body = if (starting.discardedOriginal) {
                "The previous workout was discarded. The selected workout has not opened yet."
            } else "Pick one — this one, or the session you were in the middle of.",
            discardLabel = when {
                starting.pending -> "Starting…"
                starting.canRetry -> "Retry start"
                starting.discardedOriginal -> "Start unavailable"
                else -> "Discard it and start this"
            },
            resumeVisible = !starting.discardedOriginal,
            dismissEnabled = !starting.pending,
            canDismiss = {
                viewModel.blockedByInProgress.value == blockedOwner &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId && viewModel.canDismissStart()
            },
            canResume = {
                viewModel.blockedByInProgress.value == blockedOwner &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId && viewModel.canResumeBlockedStart()
            },
            actionKey = Triple(blockedOwner, renderedStartAttemptId, renderedCanRetry),
        )
    }

    if (weighingIn) {
        NumberEntryDialog(
            title = "Bodyweight",
            unitLabel = unit.suffix,
            initial = (state.bodyweightDraftKg ?: state.latestBodyweightKg)
                ?.let {
                    WeightConverter.formatDisplayNumber(
                        WeightConverter.toDisplayValue(it, unit),
                    )
                }
                .orEmpty(),
            decimal = true,
            helper = "Weekly check-in. One a day is kept — the last one you type.",
            parse = { com.sinura.personaltrainer.domain.NumericEntry.parseWeightKg(it, unit) },
            onConfirm = {},
            // Admission starts a write. The field closes only when the actual repository
            // call succeeds, so a failed write keeps the exact authored text for another Set.
            onConfirmAccepted = {
                viewModel.recordBodyweight(it)
                false
            },
            confirmEnabled = state.mutationEnabled && !state.bodyweightSavePending && !bodyweightSaved,
            dismissEnabled = !state.bodyweightSavePending && !bodyweightSaved,
            inputEnabled = !state.bodyweightSavePending && !bodyweightSaved,
            onInputAllowed = viewModel::canEditBodyweightDraft,
            recoveryContent = {
                if (state.bodyweightSavePending) {
                    Text(
                        "Saving weight…",
                        modifier = Modifier
                            .testTag(HomeTags.BODYWEIGHT_SAVING)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        style = InstrumentType.caption,
                        color = TextSecondary,
                    )
                }
                state.bodyweightSaveError?.let { message ->
                    FieldComplaint(message = message, modifier = Modifier.testTag(HomeTags.BODYWEIGHT_SAVE_ERROR))
                }
                recoveryContent?.invoke()
            },
            onDismiss = { if (viewModel.discardBodyweightDraft()) weighingIn = false },
        )
    }

    val openMicroSlot = microSlot?.let { name ->
        runCatching { MicroRoutineSlot.valueOf(name) }.getOrNull()
    }
    MicroRoutineCheckinSheet(
        slot = when (openMicroSlot) {
            MicroRoutineSlot.MORNING -> microUi.morning
            MicroRoutineSlot.EVENING -> microUi.evening
            null -> null
        },
        onToggle = { itemId ->
            openMicroSlot?.let { viewModel.microRoutines.toggleItem(it, itemId) }
        },
        onDismiss = { microSlot = null },
    )

    if (state.isLoading) {
        ScreenLoading()
        return
    }
    if (state.readState == HomeReadState.UNAVAILABLE) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Metrics.gutter),
        ) {
            GymCard {
                HomeReadRecovery(state = state, onRetry = { viewModel.retryRead() })
            }
        }
        return
    }

    val weekStart = state.weekStartEpochDay.takeIf { it != 0L }
        ?: today
    val debugUpdate = rememberDebugUpdatePort()
    val updateUi by debugUpdate.ui.collectAsStateWithLifecycle()
    val plan = state.weekPlan
    val names = remember(state.routines) { state.routines.associate { it.id to it.name } }
    val selectedAgenda = remember(selectedEpochDay, state.occurrences, state.rules, names) {
        DailyAgenda.forDay(
            selectedEpochDay,
            state.occurrences,
            state.rules,
            names,
        )
    }
    var plannedPreviewGymId by rememberSaveable { mutableStateOf<String?>(null) }
    var fallbackPreviewGymId by rememberSaveable { mutableStateOf<String?>(null) }
    val gyms by viewModel.activeGyms.collectAsStateWithLifecycle()
    val gymVisits by viewModel.gymVisits.collectAsStateWithLifecycle()
    val catalogExercises by viewModel.catalogExercises.collectAsStateWithLifecycle()
    var walkInGymChoice by rememberSaveable { mutableStateOf<String?>(null) }
    var gymSheetOpen by rememberSaveable { mutableStateOf(false) }
    var missedReviewOpen by rememberSaveable { mutableStateOf(false) }
    var missedChoicesOpen by rememberSaveable { mutableStateOf(false) }
    val walkInGymId = walkInGymChoice
        ?: gymVisits.maxByOrNull { it.value.lastAtMs ?: 0L }?.key?.takeIf { id -> gyms.any { it.id == id } }
        ?: gyms.firstOrNull { it.id == GymDisplay.COTRELLE_ID }?.id
        ?: gyms.firstOrNull()?.id
    val leftoverSlot = plan?.dayOn(selectedEpochDay)
    val leftoverBelongs = remember(selectedEpochDay, leftoverSlot, state.occurrences, state.rules) {
        WeekBoard.leftoverBelongsOn(
            selectedEpochDay,
            leftoverSlot,
            state.occurrences,
            state.rules,
        )
    }
    val leftoverDay = leftoverSlot.takeIf { leftoverBelongs }
    val loggedSelected = selectedEpochDay in state.loggedEpochDays
    val hasPlan = remember(plan) { plan?.days?.any { !it.isRest } == true }
    val liftCount = remember(selectedAgenda, leftoverDay, state.routines) {
        MastheadCopy.headlineLiftCount(selectedAgenda, leftoverDay, state.routines)
    }
    val nextDay = remember(plan, selectedEpochDay) { plan?.nextTrainingOnOrAfter(selectedEpochDay) }
    val featured = remember(leftoverDay, nextDay) {
        featuredSession(today = leftoverDay, next = nextDay)
    }
    val mastheadDay = leftoverDay ?: leftoverSlot?.copy(
        isRest = true,
        routineId = null,
        routineName = null,
    )
    val weekCells = remember(weekStart, state.occurrences, state.rules, names, state.loggedEpochDays) {
        WeekBoard.withLoggedDays(
            WeekBoard.forWeek(weekStart, state.occurrences, state.rules, names),
            state.loggedEpochDays,
        )
    }
    if (dayPicker && plannedStartPending == null && fallbackStartPending == null &&
        blockedOwner == null && !weighingIn && !starting.pending && !resetDayConfirm
    ) {
        HomeDayPicker(
            cells = weekCells, selected = selectedEpochDay, today = today,
            enabled = state.mutationEnabled && !dayMemory.resetting,
            canSelect = { viewModel.canEditStartChoice() && !viewModel.rememberedDay.snapshot.value.resetting },
            onSelect = selectDay, onDismiss = { dayPicker = false },
            recovery = recoveryContent,
        )
    }
    if (resetDayConfirm) {
        ConfirmActionDialog(
            title = "Reset the remembered day?",
            body = "Home will open on today. Your workouts and schedule stay saved.",
            confirmLabel = "Reset day",
            onConfirm = {
                resetDayConfirm = false
                dayPicker = false
                viewModel.rememberedDay.reset()
            },
            onDismiss = { resetDayConfirm = false },
            confirmEnabled = !dayMemory.saving,
            canConfirm = { !viewModel.rememberedDay.snapshot.value.saving },
        )
    }
    val dayKicker = if (selectedEpochDay == today) {
        "Today"
    } else {
        PlanDayCopy.weekdayTitle(Weekday.fromEpochDay(selectedEpochDay))
    }
    val daySummaries = state.loggedByDay[selectedEpochDay].orEmpty()
    val summariesById = remember(state.loggedByDay) {
        state.loggedByDay.values.flatten().associateBy { it.id }
    }
    val offPlanLogged = remember(selectedEpochDay, selectedAgenda, daySummaries) {
        HomeLogged.offPlanForDay(selectedEpochDay, selectedAgenda, daySummaries)
    }
    val stillOpen = remember(selectedEpochDay, today, weekStart, state.occurrences, state.rules, names) {
        if (selectedEpochDay == today) {
            DailyAgenda.stillOpen(
                today,
                weekStart,
                state.occurrences,
                state.rules,
                names,
            )
        } else {
            emptyList()
        }
    }
    val confirmCatalog = selectedAgenda + stillOpen
    val plannedOwner = plannedStartPending
    val pendingItem = confirmCatalog.firstOrNull { item ->
        item.occurrence.id == plannedOwner?.occurrenceId && DailyAgenda.canOpenStart(item, today)
    }?.takeUnless { sessionLive }
    val heldPlanned = plannedOwner?.takeIf { owner ->
        owner.accepted && starting.occurrenceId == owner.occurrenceId && (starting.pending || starting.error != null)
    }
    val confirmFallback = fallbackStartPending?.takeIf { pending ->
        fallbackTargetMatches(state = state, day = pending.day, today = today) ||
            (pending.accepted && (starting.pending || starting.error != null))
    }
    LaunchedEffect(plannedOwner, selectedAgenda, stillOpen, sessionLive, today, state.readState, starting) {
        // Only confirmed current data may invalidate an authored choice. The last complete
        // catalog and the modal remain intact through a failed read and a held Retry.
        if (state.readState == HomeReadState.CURRENT && plannedOwner != null && pendingItem == null &&
            heldPlanned == null && plannedStartPending == plannedOwner
        ) {
            plannedStartPending = null
        }
    }
    LaunchedEffect(fallbackStartPending, state, today, starting) {
        if (fallbackStartPending == null) return@LaunchedEffect
        if (state.readState == HomeReadState.CURRENT && confirmFallback == null) {
            fallbackStartPending = null
        }
    }
    LaunchedEffect(reviewOccurrenceId, selectedAgenda, stillOpen, sessionLive, today, starting.pending) {
        if (starting.pending) return@LaunchedEffect
        val id = reviewOccurrenceId ?: return@LaunchedEffect
        if (sessionLive) {
            viewModel.onReviewOccurrenceHandled()
        } else if (confirmCatalog.any { it.occurrence.id == id && DailyAgenda.canOpenStart(it, today) } &&
            viewModel.canEditStartChoice() && viewModel.dismissStart()
        ) {
            fallbackStartPending = null
            plannedStartPending = HomePlannedStart(requestId = UUID.randomUUID().toString(), occurrenceId = id)
            viewModel.onReviewOccurrenceHandled()
        }
    }
    if (plannedOwner != null && (pendingItem != null || heldPlanned != null)) {
        val confirm = heldPlanned?.confirm ?: pendingItem?.let { item ->
            HomeToday.startConfirm(item, state.routines, today)
        }
        if (confirm != null) {
            val plannedDay = heldPlanned?.plannedEpochDay ?: pendingItem?.occurrence?.localEpochDay ?: today
            val previewRoutine = heldPlanned?.routineId?.let { id -> state.routines.firstOrNull { it.id == id } }
                ?: pendingItem?.let { HomeToday.previewRoutine(it, state.routines) }
            val plannedNeedsGym = plannedConfirmNeedsGym(
                heldNeedsGym = heldPlanned?.needsGym,
                hasPreviewRoutine = previewRoutine != null,
                pendingPresent = pendingItem != null,
                pendingModality = pendingItem?.rule?.modality,
                pendingTemplateId = pendingItem?.rule?.templateId,
            )
            LaunchedEffect(plannedOwner.requestId) { plannedPreviewGymId = walkInGymId }
            HomeStartPrompt(
                routine = previewRoutine,
                unit = unit,
                loadWeights = viewModel::previewWeights,
                gyms = gyms,
                gymVisits = gymVisits,
                pickedGymId = plannedPreviewGymId,
                onPickGym = { plannedPreviewGymId = it },
                onEditRoutine = onOpenRoutine,
                pending = starting.pending,
                labelOverridden = starting.pending || starting.error != null,
                title = confirm.heading,
                body = confirm.body,
                confirmLabel = when {
                    starting.pending -> "Starting…"
                    starting.canRetry -> "Retry start"
                    starting.error != null -> "Start unavailable"
                    else -> confirm.confirmLabel
                },
                requiresGym = plannedNeedsGym,
                initialGymId = walkInGymId,
                catalog = catalogExercises,
                onLineupSwaps = viewModel::rememberLineupSwaps,
                onConfirm = {
                    if (plannedNeedsGym && plannedPreviewGymId == null) return@HomeStartPrompt
                    if (plannedStartPending?.requestId == plannedOwner.requestId &&
                        viewModel.startState.value.attemptId == renderedStartAttemptId
                    ) {
                        val accepted = if (renderedCanRetry && renderedOccurrenceId == plannedOwner.occurrenceId) {
                            viewModel.retryStart(expectedAttemptId = renderedStartAttemptId)
                        } else viewModel.startOccurrence(
                            plannedOwner.occurrenceId,
                            gymId = plannedPreviewGymId.takeIf { plannedNeedsGym },
                        )
                        if (accepted && plannedStartPending?.requestId == plannedOwner.requestId) {
                            plannedStartPending = plannedOwner.copy(
                                accepted = true, confirm = confirm, plannedEpochDay = plannedDay,
                                routineId = previewRoutine?.id,
                                needsGym = plannedNeedsGym,
                            )
                        }
                    }
                },
                onDismiss = {
                    if (plannedStartPending?.requestId == plannedOwner.requestId &&
                        viewModel.blockedByInProgress.value == null &&
                        viewModel.dismissStart(expectedAttemptId = renderedStartAttemptId)
                    ) plannedStartPending = null
                },
                confirmEnabled = state.mutationEnabled && (starting.error == null || starting.canRetry),
                dismissEnabled = !starting.pending,
                canDismiss = {
                    plannedStartPending?.requestId == plannedOwner.requestId &&
                        viewModel.startState.value.attemptId == renderedStartAttemptId &&
                        viewModel.blockedByInProgress.value == null && viewModel.canDismissStart()
                },
                canConfirm = {
                    plannedStartPending?.requestId == plannedOwner.requestId &&
                        viewModel.startState.value.attemptId == renderedStartAttemptId && viewModel.canEditStartChoice()
                },
                contextContent = {
                    HomeStartDate(plannedEpochDay = plannedDay, today = today)
                    HomeStartRecovery(startStatus = starting, retryEnabled = false, onRetry = {})
                    recoveryContent?.invoke()
                },
                actionKey = renderedStartAttemptId to renderedCanRetry,
            )
        }
    }
    if (confirmFallback != null) {
        val confirm = confirmFallback.confirm ?: HomeToday.fallbackStartConfirm(confirmFallback.day, state.routines)
        val fallbackRoutine = HomeToday.previewRoutine(confirmFallback.day, state.routines)
        val fallbackNeedsGym = fallbackRoutine != null || confirmFallback.day.routineId != null || !confirmFallback.day.isRest
        LaunchedEffect(confirmFallback.requestId) { fallbackPreviewGymId = walkInGymId }
        HomeStartPrompt(
            routine = fallbackRoutine,
            unit = unit,
            loadWeights = viewModel::previewWeights,
            gyms = gyms,
            gymVisits = gymVisits,
            pickedGymId = fallbackPreviewGymId,
            onPickGym = { fallbackPreviewGymId = it },
            onEditRoutine = onOpenRoutine,
            pending = starting.pending,
            labelOverridden = starting.pending || starting.error != null,
            title = confirm.heading,
            body = confirm.body,
            confirmLabel = when {
                starting.pending -> "Starting…"
                starting.canRetry -> "Retry start"
                starting.error != null -> "Start unavailable"
                else -> confirm.confirmLabel
            },
            requiresGym = fallbackNeedsGym,
            initialGymId = walkInGymId,
            catalog = catalogExercises,
            onLineupSwaps = viewModel::rememberLineupSwaps,
            onConfirm = {
                if (fallbackNeedsGym && fallbackPreviewGymId == null) return@HomeStartPrompt
                if (fallbackStartPending?.requestId == confirmFallback.requestId &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId
                ) {
                    val gymForStart = fallbackPreviewGymId ?: return@HomeStartPrompt
                    val accepted = if (confirmFallback.accepted && renderedCanRetry) {
                        viewModel.retryStart(expectedAttemptId = renderedStartAttemptId)
                    } else if (fallbackTargetMatches(state = viewModel.uiState.value, day = confirmFallback.day, today = today)) {
                        viewModel.startSuggestedDay(confirmFallback.day, gymId = gymForStart)
                    } else false
                    if (accepted && fallbackStartPending?.requestId == confirmFallback.requestId) {
                        fallbackStartPending = confirmFallback.copy(accepted = true, confirm = confirm)
                    }
                }
            },
            onDismiss = {
                if (fallbackStartPending?.requestId == confirmFallback.requestId &&
                    viewModel.blockedByInProgress.value == null &&
                    viewModel.dismissStart(expectedAttemptId = renderedStartAttemptId)
                ) fallbackStartPending = null
            },
            confirmEnabled = state.mutationEnabled && (starting.error == null || starting.canRetry),
            dismissEnabled = !starting.pending,
            canDismiss = {
                fallbackStartPending?.requestId == confirmFallback.requestId &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId &&
                    viewModel.blockedByInProgress.value == null && viewModel.canDismissStart()
            },
            canConfirm = {
                fallbackStartPending?.requestId == confirmFallback.requestId &&
                    viewModel.startState.value.attemptId == renderedStartAttemptId && viewModel.canEditStartChoice()
            },
            contextContent = {
                HomeStartDate(plannedEpochDay = confirmFallback.day.epochDay, today = today)
                HomeStartRecovery(startStatus = starting, retryEnabled = false, onRetry = {})
                recoveryContent?.invoke()
            },
            actionKey = renderedStartAttemptId to renderedCanRetry,
        )
    }

    val daySurface = HomeToday.surface(selectedAgenda, leftoverBelongs, stillOpen, offPlanLogged)
    val trainingToday = leftoverDay?.takeUnless { it.isRest } != null
    val openStartSheet = {
        if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
            val from = selectedEpochDay.takeIf { it != today }
            onOpenStartSheetFrom?.invoke(from) ?: onOpenStartSheet()
        }
    }
    val todaySheetStart = if (selectedEpochDay == today && !sessionLive && state.readState == HomeReadState.CURRENT) {
        HomeToday.sheetStart(selectedAgenda, leftoverDay, state.routines)
    } else null
    val todayStartRoutine = todaySheetStart?.let { start ->
        start.occurrenceId?.let { id -> selectedAgenda.firstOrNull { it.occurrence.id == id } }
            ?.let { HomeToday.previewRoutine(it, state.routines) }
            ?: start.leftover?.let { HomeToday.previewRoutine(it, state.routines) }
    }
    val windowHeight = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    }
    val compactHome = windowHeight < 480.dp
    val walkInHeroVisible = selectedEpochDay == today &&
        todayStartRoutine != null &&
        walkInGymId != null &&
        !sessionLive &&
        !compactHome &&
        state.readState == HomeReadState.CURRENT
    val openTodayLineup = {
        val start = todaySheetStart
        if (start != null && viewModel.canEditStartChoice() && viewModel.dismissStart()) {
            when {
                start.occurrenceId != null -> {
                    fallbackStartPending = null
                    plannedStartPending = HomePlannedStart(
                        requestId = UUID.randomUUID().toString(),
                        occurrenceId = start.occurrenceId,
                    )
                }
                start.leftover != null -> {
                    plannedStartPending = null
                    fallbackStartPending = HomeFallbackStart(
                        requestId = UUID.randomUUID().toString(),
                        day = start.leftover,
                    )
                }
            }
        }
    }
    val todayDockStart = if (todaySheetStart != null && todayStartRoutine != null && !walkInHeroVisible) {
        TodayDockStart(
            dayName = todayStartRoutine.name,
            liftCount = todayStartRoutine.exercises.size,
            firstTime = state.loggedEpochDays.isEmpty(),
            onStart = openStartSheet,
        )
    } else null
    val liveSessionId = state.inProgress?.id
    CompositionLocalProvider(LocalExerciseGymId provides walkInGymId) {
    HomeBoardLayout(
        todayStart = todayDockStart,
        onResume = liveSessionId?.let { id -> { onResumeWorkout(id) } },
        onBuildWeek = onOpenPlan.takeIf {
            selectedEpochDay == today && !sessionLive && state.readState == HomeReadState.CURRENT &&
                state.rules.isEmpty() && selectedAgenda.isEmpty() && !trainingToday && nextDay == null
        },
        startRank = homeStartRank(
            surface = daySurface, sessionLive = sessionLive,
            quietStart = state.missedWorkPrompt, trainingToday = trainingToday,
            hasPlan = trainingToday || nextDay != null, loggedToday = loggedSelected,
            setupComplete = state.setupComplete,
            hasPlannedStart = (selectedAgenda + stillOpen).any { DailyAgenda.canOpenStart(it, selectedEpochDay) },
        ),
        onStartFree = openStartSheet,
        walkInHeroVisible = walkInHeroVisible,
        hideDock = true,
        focusFooter = {
            val earlier = (
                state.occurrences.filter {
                    it.status == com.sinura.personaltrainer.domain.OccurrenceStatus.PLANNED &&
                        it.localEpochDay < today
                }.map { it.id } + stillOpen.map { it.occurrence.id }
                ).toSet().size
            val restLike = selectedAgenda.none { DailyAgenda.canOpenStart(it, selectedEpochDay) }
            TodayFocusFooter(
                earlierOpen = earlier,
                otherLabel = when {
                    restLike && Weekday.fromEpochDay(selectedEpochDay) == Weekday.SUNDAY ->
                        TodayFocusCopy.LOG_OPTIONAL_WALK
                    restLike -> TodayFocusCopy.LOG_ANOTHER
                    else -> TodayFocusCopy.OTHER_WORKOUT
                },
                onReview = { missedReviewOpen = true },
                onOtherWorkout = openStartSheet,
            )
        },
    ) {
        if (state.readProblem != null) {
            item(key = "home-read-recovery") {
                GymCard { HomeReadRecovery(state = state, onRetry = { viewModel.retryRead() }) }
            }
        }
        item(key = "home-masthead") {
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
                HomeMasthead(
                    epochDay = selectedEpochDay,
                    // The masthead describes the DAY, never the session. The live bar owns
                    // live, and a masthead that switched to narrating the workout would be a
                    // second answer to "where is my workout" on the screen that had three.
                    headline = if (
                        Weekday.fromEpochDay(selectedEpochDay) == Weekday.SUNDAY &&
                        selectedAgenda.isEmpty()
                    ) {
                        TodayFocusCopy.REST_DAY
                    } else {
                        TodayFocusModel.programWeek(state.occurrences, state.rules, selectedEpochDay)
                            ?.let { (week, deload) -> TodayFocusCopy.weekContext(week, deload) }
                            .orEmpty()
                    },
                    onBackToToday = MastheadCopy.backToTodayTarget(
                        selectedEpochDay = selectedEpochDay,
                        todayEpochDay = today,
                        weekStartEpochDay = weekStart,
                    )?.let { target -> { selectDay(target) } },
                    onChooseDay = { if (viewModel.canEditStartChoice() && !dayMemory.resetting) dayPicker = true },
                    dateSelectionEnabled = state.mutationEnabled && !dayMemory.resetting,
                )
                WeekStrip(
                    cells = weekCells,
                    today = today,
                    selected = selectedEpochDay,
                    onSelectDay = selectDay,
                    stripState = weekStripState,
                    flat = true,
                    focus = true,
                )
                if (dayResumed) Text("Selected day restored.", style = InstrumentType.caption, color = TextSecondary)
                if (dayMemory.saving) {
                    Text("Keeping your day…", style = InstrumentType.caption, color = TextSecondary,
                        modifier = Modifier.testTag(HomeDayTags.SAVING))
                }
                dayMemory.error?.let { message ->
                    Column(modifier = Modifier.testTag(HomeDayTags.ERROR)) {
                        Text(message, style = InstrumentType.caption, color = TextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                            TextButton(onClick = viewModel.rememberedDay::retry, enabled = !dayMemory.saving,
                                modifier = Modifier.testTag(HomeDayTags.RETRY)) {
                                Text("Try again", style = InstrumentType.bodyStrong, color = TextSecondary)
                            }
                            if (dayMemory.needsReset) {
                                TextButton(onClick = { resetDayConfirm = true }, enabled = !dayMemory.saving,
                                    modifier = Modifier.testTag(HomeDayTags.RESET)) {
                                    Text("Reset remembered day", style = InstrumentType.bodyStrong, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        state.error?.let { message ->
            item(key = "home-action-error") {
                // Dismissable: the flow only cleared this on a later SUCCESSFUL
                // action, so a one-off failure pinned a red card to Home forever.
                key(renderedStartAttemptId, message) {
                    GymErrorBanner(
                        message = message,
                        onDismiss = {
                            if (viewModel.uiState.value.error == message &&
                                viewModel.startState.value.attemptId == renderedStartAttemptId
                            ) viewModel.dismissError()
                        },
                    )
                }
            }
        }
        skippedDay?.let { skipped ->
            item(key = "home-skip-undo") {
                if (state.mutationEnabled) {
                    GymUndoHost(
                        message = UndoHostCopy.daySkipped(skipped.title),
                        onUndo = { viewModel.undoSkipOccurrence() },
                        onDismissed = viewModel::onUndoOfferHandled,
                        modifier = Modifier.testTag(HomeTags.SKIP_UNDO),
                    )
                } else {
                    GymCard(modifier = Modifier.testTag(HomeTags.SKIP_UNDO)) {
                        Text(UndoHostCopy.daySkipped(skipped.title), style = InstrumentType.body, color = TextSecondary)
                        TextButton(onClick = {}, enabled = false) {
                            Text("Undo", style = InstrumentType.bodyStrong, color = TextSecondary)
                        }
                    }
                }
            }
        }
        if (missedWork.retained || missedWork.error != null || missedWork.receipt != null) {
            item(key = "home-retained-missed-work") { MissedWorkRetainedCard(viewModel.missedWork) }
        }
        if (
            (state.missedWorkPrompt || stillOpen.isNotEmpty()) &&
            !missedWork.retained &&
            (missedReviewOpen || missedChoicesOpen)
        ) {
            item(key = "home-missed-work") {
                com.sinura.personaltrainer.ui.plan.MissedWorkCard(
                    overdueCount = state.overdueCount,
                    showBanner = false,
                    requestedOpen = missedReviewOpen,
                    onRequestedOpenConsumed = {
                        missedReviewOpen = false
                        missedChoicesOpen = true
                    },
                    onChoicesClosed = { missedChoicesOpen = false },
                    mutationEnabled = state.mutationEnabled && !missedWork.busy,
                    onMoveRemaining = {
                        viewModel.applyMissedWork(
                            com.sinura.personaltrainer.domain.MissedWorkChoice.MOVE_REMAINING,
                        )
                    },
                    onAdaptWeek = {
                        viewModel.applyMissedWork(
                            com.sinura.personaltrainer.domain.MissedWorkChoice.ADAPT_WEEK,
                        )
                    },
                    onKeepDates = {
                        viewModel.applyMissedWork(
                            com.sinura.personaltrainer.domain.MissedWorkChoice.KEEP_DATES,
                        )
                    },
                    onSkipMissed = {
                        viewModel.applyMissedWork(
                            com.sinura.personaltrainer.domain.MissedWorkChoice.SKIP_MISSED,
                        )
                    },
                    sheetExtra = { closeSheet ->
                        StillOpenLeftoverList(
                            items = stillOpen,
                            routines = state.routines,
                            today = today,
                            sessionLive = sessionLive,
                            mutationEnabled = state.mutationEnabled,
                            onOpen = { id ->
                                closeSheet()
                                if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                    fallbackStartPending = null
                                    plannedStartPending = HomePlannedStart(
                                        requestId = UUID.randomUUID().toString(),
                                        occurrenceId = id,
                                    )
                                }
                            },
                            onSkip = { id ->
                                closeSheet()
                                viewModel.skipOccurrence(id)
                            },
                        )
                    },
                )
            }
        }
        if (updateUi.showBanner) {
            item(key = "home-debug-update") {
                DebugUpdateBanner(
                    ui = updateUi,
                    onInstall = debugUpdate::install,
                    onDismiss = debugUpdate::dismissBanner,
                )
            }
        }
        if (sessionLive && liveSessionId != null) {
            item(key = "home-focus-resume") {
                PrimaryGymButton(
                    text = "Resume workout",
                    onClick = { onResumeWorkout(liveSessionId) },
                    modifier = Modifier.fillMaxWidth().testTag(HomeTags.TODAY_RESUME),
                )
            }
        }
        if (!sessionLive) {
            item(key = "home-focus-hero") {
                val morning = microUi.morning.toFocusProgress()
                val evening = microUi.evening.toFocusProgress()
                val hero = TodayFocusModel.hero(
                    selectedEpochDay = selectedEpochDay,
                    todayEpochDay = today,
                    agenda = selectedAgenda,
                    routines = state.routines,
                    morning = morning,
                    evening = evening,
                    catalog = catalogExercises.associateBy { it.id },
                    leftoverTitle = leftoverDay?.takeUnless { it.isRest }?.let { day ->
                        state.routines.firstOrNull { it.id == day.routineId }?.name ?: day.focusTitle
                    },
                    leftoverRoutineId = leftoverDay?.routineId,
                )
                val gymName = walkInGymId?.let { id ->
                    GymDisplay.name(id, gyms.firstOrNull { it.id == id }?.name)
                }
                TodayFocusHero(
                    model = hero,
                    gymName = gymName,
                    startEnabled = state.mutationEnabled,
                    onStart = {
                        val occurrenceId = hero.occurrenceId
                        val slot = hero.routineSlot
                        when {
                            occurrenceId != null -> {
                                if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                    fallbackStartPending = null
                                    plannedStartPending = HomePlannedStart(
                                        requestId = UUID.randomUUID().toString(),
                                        occurrenceId = occurrenceId,
                                    )
                                }
                            }
                            slot != null && leftoverDay?.takeUnless { it.isRest } == null -> microSlot = slot.name
                            leftoverDay?.takeUnless { it.isRest } != null -> {
                                if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                    plannedStartPending = null
                                    fallbackStartPending = HomeFallbackStart(
                                        requestId = UUID.randomUUID().toString(),
                                        day = leftoverDay,
                                    )
                                }
                            }
                            else -> openStartSheet()
                        }
                    },
                    onChangeGym = { gymSheetOpen = true },
                )
            }
        }
        val heroOccurrence = selectedAgenda.firstOrNull { DailyAgenda.canOpenStart(it, selectedEpochDay) }?.occurrence?.id
        val agendaBesideHero = selectedAgenda.filter { it.occurrence.id != heroOccurrence }
        val hideHeroDuplicateAgenda = agendaBesideHero.isEmpty() && offPlanLogged.isEmpty()
        val showDayBoard = daySurface == HomeToday.Surface.AGENDA && !hideHeroDuplicateAgenda
        if (showDayBoard) {
        item(key = "home-day-board") {
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                when (daySurface) {
                    HomeToday.Surface.AGENDA -> if (!hideHeroDuplicateAgenda) DailyAgendaCard(
                        items = agendaBesideHero,
                        sessionLive = sessionLive,
                        onStartOccurrence = { id ->
                            if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                fallbackStartPending = null
                                plannedStartPending = HomePlannedStart(
                                    requestId = UUID.randomUUID().toString(),
                                    occurrenceId = id,
                                )
                                true
                            } else false
                        },
                        onStartOccurrenceAccepted = { id ->
                            if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                fallbackStartPending = null
                                plannedStartPending = HomePlannedStart(
                                    requestId = UUID.randomUUID().toString(),
                                    occurrenceId = id,
                                )
                                true
                            } else false
                        },
                        mutationEnabled = state.mutationEnabled,
                        recoveryContent = recoveryContent,
                        onOpenStartConfirm = { id ->
                            if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                fallbackStartPending = null
                                plannedStartPending = HomePlannedStart(requestId = UUID.randomUUID().toString(), occurrenceId = id)
                            }
                        },
                        onStartFree = openStartSheet,
                        showStartAction = false,
                        routines = state.routines,
                        kicker = if (walkInHeroVisible) "Also today" else dayKicker,
                        stillOpen = if (state.missedWorkPrompt && !missedWork.retained) {
                            emptyList()
                        } else {
                            stillOpen
                        },
                        today = today,
                        quietStart = state.missedWorkPrompt,
                        canEditDay = selectedEpochDay >= today,
                        onMoveOccurrence = { occurrenceId, delta ->
                            viewModel.moveDayBlock(selectedAgenda, occurrenceId, delta)
                        },
                        onSkipOccurrence = { viewModel.skipOccurrence(it) },
                        offPlanLogged = offPlanLogged,
                        summariesById = summariesById,
                        onOpenSession = onOpenSession,
                        onOpenActivity = onOpenActivity,
                    )
                    HomeToday.Surface.WEEK_FALLBACK -> if (false && !walkInHeroVisible) ThisWeekCard(
                        day = leftoverDay,
                        nextDay = nextDay,
                        loggedToday = loggedSelected,
                        sessionLive = sessionLive,
                        hasRoutines = state.routines.isNotEmpty(),
                        lifts = leftoverLiftNames(featured, state.routines),
                        reason = nextSessionReason(featured, state.recommendations),
                        routines = state.routines,
                        quietStart = state.missedWorkPrompt,
                        setupComplete = state.setupComplete,
                        onPrimary = {
                            leftoverDay?.takeUnless { it.isRest }?.let { day ->
                                if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                    plannedStartPending = null
                                    fallbackStartPending = HomeFallbackStart(
                                        requestId = UUID.randomUUID().toString(),
                                        day = day,
                                    )
                                }
                            }
                        },
                        onPrimaryAccepted = { false },
                        mutationEnabled = state.mutationEnabled,
                        recoveryContent = recoveryContent,
                        onOpenStartConfirm = {
                            leftoverDay?.takeUnless { it.isRest }?.let { day ->
                                if (viewModel.canEditStartChoice() && viewModel.dismissStart()) {
                                    plannedStartPending = null
                                    fallbackStartPending = HomeFallbackStart(requestId = UUID.randomUUID().toString(), day = day)
                                }
                            }
                        },
                        onStartFree = openStartSheet,
                        showStartAction = false,
                        onOpenPlan = onOpenPlan,
                    )
                }
            }
        }
        }
        if (selectedEpochDay == today) {
            item(key = "home-micro-routines") {
                val morning = microUi.morning.toFocusProgress()
                val evening = microUi.evening.toFocusProgress()
                val hero = TodayFocusModel.hero(
                    selectedEpochDay = selectedEpochDay,
                    todayEpochDay = today,
                    agenda = selectedAgenda,
                    routines = state.routines,
                    morning = morning,
                    evening = evening,
                    catalog = catalogExercises.associateBy { it.id },
                )
                val restLike = hero.kind == com.sinura.personaltrainer.domain.TodayFocusKind.ROUTINE ||
                    hero.kind == com.sinura.personaltrainer.domain.TodayFocusKind.FREE
                val (trailing, rows) = TodayFocusModel.routineRows(hero, morning, evening, restLike)
                val heading = if (restLike && hero.routineSlot != null) {
                    TodayFocusCopy.LATER_TONIGHT
                } else {
                    TodayFocusCopy.DAILY_ROUTINES
                }
                Spacer(modifier = Modifier.height(Metrics.space2))
                TodayRoutineSection(
                    heading = heading,
                    trailing = if (restLike) "Home" else trailing,
                    rows = rows,
                    onOpen = { slot -> microSlot = slot.name },
                )
                if (restLike) {
                    val next = state.occurrences
                        .filter { it.localEpochDay > selectedEpochDay }
                        .minByOrNull { it.localEpochDay }
                    val nextEpoch = next?.localEpochDay ?: ((1..7).map { selectedEpochDay + it }.firstOrNull { day ->
                        val weekday = Weekday.fromEpochDay(day)
                        state.rules.any { rule ->
                            rule.weekday == weekday && rule.modality == ScheduleModality.STRENGTH
                        }
                    })
                    val nextRule = next?.let { occ -> state.rules.firstOrNull { it.id == occ.ruleId } }
                        ?: nextEpoch?.let { day ->
                            state.rules.firstOrNull { rule ->
                                rule.weekday == Weekday.fromEpochDay(day) && rule.modality == ScheduleModality.STRENGTH
                            }
                        }
                    val nextTitle = nextRule?.let { rule ->
                        state.routines.firstOrNull { it.id == rule.routineId }?.name
                            ?: when (rule.routineId) {
                                KinobodyProgram.ROUTINE_A_ID -> "Kinobody A"
                                KinobodyProgram.ROUTINE_B_ID -> "Kinobody B"
                                else -> rule.templateId
                            }
                    }
                    if (nextEpoch != null && nextTitle != null) {
                        Spacer(modifier = Modifier.height(Metrics.space4))
                        TodayNextLiftRow(
                            label = TodayFocusCopy.nextLifting(
                                Weekday.fromEpochDay(nextEpoch).titleLabel(),
                                nextTitle,
                            ),
                            onPlan = onOpenPlan,
                        )
                    }
                }
            }
        }
        if (state.bodyweightCheckInDue) {
            item(key = "home-bodyweight-check-in") {
                GymCard(modifier = Modifier.testTag(HomeTags.BODYWEIGHT_CHECK_IN)) {
                    Kicker("Weekly weigh-in")
                    Text(
                        "Log this week's weight.",
                        style = InstrumentType.body,
                        color = TextSecondary,
                    )
                    androidx.compose.material3.TextButton(onClick = { weighingIn = true }) {
                        Text(
                            "Log weight",
                            style = InstrumentType.bodyStrong,
                            color = com.sinura.personaltrainer.ui.theme.Volt,
                        )
                    }
                }
            }
        }
        if (state.lighterWeek) {
            item(key = "home-lighter-week") {
                Text(
                    LighterWeek.CAPTION,
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
        }
    }
    MissedWorkPreviewSheet(form = viewModel.missedWork,
        routines = state.routines, onReviewCurrent = viewModel::reviewMissedWork)
    }
    TodayGymSheet(
        visible = gymSheetOpen,
        gyms = gyms,
        selectedId = walkInGymId,
        onPick = { walkInGymChoice = it },
        onDismiss = { gymSheetOpen = false },
    )
}

private fun MicroRoutineSlotUi.toFocusProgress(): TodayRoutineProgress {
    val first = items.firstOrNull()
    return TodayRoutineProgress(
        slot = slot,
        title = if (slot == MicroRoutineSlot.MORNING) TodayFocusCopy.MORNING_ROUTINE else TodayFocusCopy.EVENING_ROUTINE,
        minutes = MicroRoutineCatalog.estimatedMinutes(items),
        doneCount = doneCount,
        total = items.size,
        done = complete,
        imageKey = first?.imageKey,
        exerciseId = first?.id,
        tiles = items.take(3).map { item ->
            TodayFocusTile(
                imageKey = item.imageKey,
                exerciseId = item.id,
                caption = TodayFocusCopy.tileCaption(item.shortName),
            )
        },
    )
}

/**
 * A held retry has no agenda row left to read. The gym need is the one Confirm
 * already used. A fresh row uses the day's rule, and a routine preview is strength.
 */
internal fun plannedConfirmNeedsGym(
    heldNeedsGym: Boolean?,
    hasPreviewRoutine: Boolean,
    pendingPresent: Boolean,
    pendingModality: ScheduleModality?,
    pendingTemplateId: String?,
): Boolean = when {
    heldNeedsGym != null -> heldNeedsGym
    !pendingPresent -> false
    else -> hasPreviewRoutine || GymAdmission.plannedNeedsGym(pendingModality, pendingTemplateId)
}

/** An explicit target and owner token prevent a selected day or refreshed plan retargeting a modal. */
private data class HomeFallbackStart(
    val requestId: String,
    val day: SuggestedTrainingDay,
    val accepted: Boolean = false,
    val confirm: StartSessionConfirm? = null,
)

private data class HomePlannedStart(
    val requestId: String,
    val occurrenceId: String,
    val accepted: Boolean = false,
    val confirm: StartSessionConfirm? = null,
    val plannedEpochDay: Long? = null,
    /** The routine the preview showed when Begin was accepted; kept through a held Retry. */
    val routineId: String? = null,
    /** Whether Confirm still needs a gym after a failed start. Cardio and stretch stay false. */
    val needsGym: Boolean = true,
)

private val HomePlannedStartSaver = mapSaver<HomePlannedStart?>(
    save = { pending ->
        if (pending == null) emptyMap() else mapOf(
            "requestId" to pending.requestId,
            "occurrenceId" to pending.occurrenceId,
            "accepted" to pending.accepted,
            "plannedEpochDay" to pending.plannedEpochDay,
            "routineId" to pending.routineId,
            "needsGym" to pending.needsGym,
        ) + saveStartConfirm(pending.confirm)
    },
    restore = { saved ->
        if (saved.isEmpty()) null else HomePlannedStart(
            requestId = saved["requestId"] as String,
            occurrenceId = saved["occurrenceId"] as String,
            accepted = saved["accepted"] as? Boolean ?: false,
            confirm = restoreStartConfirm(saved),
            plannedEpochDay = saved["plannedEpochDay"] as? Long,
            routineId = saved["routineId"] as? String,
            needsGym = saved["needsGym"] as? Boolean ?: true,
        )
    },
)

private val HomeFallbackStartSaver = mapSaver<HomeFallbackStart?>(
    save = { pending ->
        if (pending == null) emptyMap() else with(pending.day) {
            mapOf(
                "requestId" to pending.requestId,
                "epochDay" to epochDay,
                "dayOfWeek" to dayOfWeek.name,
                "isRest" to isRest,
                "focusKind" to focusKind.name,
                "focusTitle" to focusTitle,
                "routineId" to routineId,
                "routineName" to routineName,
                "reason" to reason,
                "emphasisMuscles" to ArrayList(emphasisMuscles.map { it.name }),
                "confidence" to confidence.name,
                "slotId" to slotId,
                "accepted" to pending.accepted,
            ) + saveStartConfirm(pending.confirm)
        }
    },
    restore = { saved ->
        if (saved.isEmpty()) null else HomeFallbackStart(
            requestId = saved["requestId"] as String,
            accepted = saved["accepted"] as? Boolean ?: false,
            confirm = restoreStartConfirm(saved),
            day = SuggestedTrainingDay(
                epochDay = saved["epochDay"] as Long,
                dayOfWeek = Weekday.valueOf(saved["dayOfWeek"] as String),
                isRest = saved["isRest"] as Boolean,
                focusKind = SessionFocusKind.valueOf(saved["focusKind"] as String),
                focusTitle = saved["focusTitle"] as String,
                routineId = saved["routineId"] as String?,
                routineName = saved["routineName"] as String?,
                reason = saved["reason"] as String,
                emphasisMuscles = (saved["emphasisMuscles"] as List<*>).map { CanonicalMuscle.valueOf(it as String) },
                confidence = ScheduleConfidence.valueOf(saved["confidence"] as String),
                slotId = saved["slotId"] as String?,
            ),
        )
    },
)

private fun saveStartConfirm(confirm: StartSessionConfirm?): Map<String, Any?> = if (confirm == null) emptyMap() else mapOf(
    "confirmHeading" to confirm.heading,
    "confirmBody" to confirm.body,
    "confirmLabel" to confirm.confirmLabel,
    "confirmLeftover" to confirm.leftover,
)

private fun restoreStartConfirm(saved: Map<String, Any?>): StartSessionConfirm? {
    val heading = saved["confirmHeading"] as? String ?: return null
    val body = saved["confirmBody"] as? String ?: return null
    val label = saved["confirmLabel"] as? String ?: return null
    return StartSessionConfirm(heading = heading, body = body, confirmLabel = label, leftover = saved["confirmLeftover"] as? Boolean ?: false)
}

@Composable
internal fun HomeStartDate(plannedEpochDay: Long, today: Long) {
    Text(
        stringResource(R.string.start_planned_starts_now, DateCopy.civilDate(plannedEpochDay), DateCopy.civilDate(today)),
        modifier = Modifier.testTag(HomeStartTags.DATE),
        style = InstrumentType.caption,
        color = TextSecondary,
    )
}

@Composable
internal fun HomeStartRecovery(startStatus: HomeStartState, retryEnabled: Boolean, onRetry: () -> Unit) {
    if (!startStatus.pending && startStatus.error == null) return
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        if (startStatus.pending) {
            Text(
                "Starting…",
                modifier = Modifier.testTag(HomeStartTags.PENDING).semantics { liveRegion = LiveRegionMode.Polite },
                style = InstrumentType.bodyStrong,
                color = TextPrimary,
            )
        }
        startStatus.error?.let { message ->
            FieldComplaint(
                message = message,
                modifier = Modifier.testTag(HomeStartTags.ERROR).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (retryEnabled) {
            key(startStatus.attemptId) {
                TextButton(
                    onClick = onRetry,
                    enabled = !startStatus.pending,
                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(HomeStartTags.RETRY),
                ) {
                    Text("Retry start", style = InstrumentType.bodyStrong, color = TextSecondary)
                }
            }
        }
    }
}

private fun fallbackTargetMatches(state: HomeUiState, day: SuggestedTrainingDay, today: Long): Boolean {
    if (day.isRest || state.sessionLive || day.epochDay in state.loggedEpochDays || state.weekPlan?.dayOn(day.epochDay) != day) {
        return false
    }
    val names = state.routines.associate { it.id to it.name }
    val agenda = DailyAgenda.forDay(day.epochDay, state.occurrences, state.rules, names)
    val stillOpen = if (day.epochDay == today) {
        DailyAgenda.stillOpen(today, state.weekStartEpochDay, state.occurrences, state.rules, names)
    } else emptyList()
    val leftover = WeekBoard.leftoverBelongsOn(day.epochDay, day, state.occurrences, state.rules)
    val offPlan = HomeLogged.offPlanForDay(day.epochDay, agenda, state.loggedByDay[day.epochDay].orEmpty())
    return HomeToday.surface(agenda, leftover, stillOpen, offPlan) == HomeToday.Surface.WEEK_FALLBACK
}

/** The same required-read explanation accompanies the board and any authored modal draft. */
@Composable
internal fun HomeReadRecovery(state: HomeUiState, onRetry: () -> Unit) {
    val problem = state.readProblem ?: return
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        Text(
            text = stringResource(R.string.today_error),
            modifier = Modifier.testTag(HomeTags.TODAY_ERROR),
            style = InstrumentType.bodyStrong,
            color = TextPrimary,
        )
        Text(
            problem,
            modifier = Modifier
                .testTag(HomeTags.READ_PROBLEM)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = InstrumentType.body,
            color = TextPrimary,
        )
        TextButton(
            onClick = onRetry,
            enabled = !state.retryPending,
            modifier = Modifier
                .heightIn(min = Metrics.touchMin)
                .testTag(HomeTags.RETRY),
        ) {
            Text(
                if (state.retryPending) "Reading again…" else stringResource(R.string.today_error_retry),
                style = InstrumentType.bodyStrong,
                color = TextSecondary,
            )
        }
    }
}

/**
 * The date, then the one thing the user opened the app to find out.
 *
 * What this replaces led with the app's own name under a greeting, with the unit preference
 * as a third line and a settings gear nested in the masthead. Settings is a tab now.
 * A product's face states today's answer; its name is on the launcher icon.
 */
@Composable
internal fun HomeMasthead(
    epochDay: Long,
    headline: String,
    onBackToToday: (() -> Unit)? = null,
    onChooseDay: (() -> Unit)? = null,
    dateSelectionEnabled: Boolean = true,
) {
    val dateLine = remember(epochDay) {
        DateCopy.focusTitle(LocalDate.ofEpochDay(epochDay))
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dateText: @Composable (Modifier) -> Unit = { textModifier -> Text(
                text = dateLine,
                style = InstrumentType.display,
                color = TextPrimary,
                modifier = textModifier
                    .testTag(HomeTags.DATE)
                    .semantics {
                        heading()
                        contentDescription = dateLine
                    },
            ) }
            if (onChooseDay == null) dateText(Modifier.align(Alignment.CenterVertically)) else {
                TextButton(
                    onClick = onChooseDay, enabled = dateSelectionEnabled,
                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(HomeDayTags.CHOOSE)
                        .semantics { contentDescription = "Choose a day in this week" },
                ) {
                    dateText(Modifier.weight(1f, fill = false))
                }
            }
            if (headline.isNotBlank()) {
                Text(
                    text = headline,
                    style = InstrumentType.caption,
                    color = TextSecondary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            if (onBackToToday != null) {
                TextButton(
                    onClick = onBackToToday,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .heightIn(min = Metrics.touchMin)
                        .testTag(HomeTags.BACK_TO_TODAY),
                ) {
                    Text(
                        text = MastheadCopy.BACK_TO_TODAY,
                        style = InstrumentType.bodyStrong,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

object HomeTags {
    const val BOARD = "home-board"
    const val TODAY_START = "today_start_cta"
    const val TODAY_RESUME = "today_resume_cta"
    const val TODAY_BUILD_WEEK = "today_build_week_cta"
    const val TODAY_HERO = "today_hero"
    const val TODAY_ERROR = "today_error"
    const val DATE = "home-selected-date"
    const val READ_PROBLEM = "home-read-problem"
    const val RETRY = "home-read-retry"
    const val BACK_TO_TODAY = "home-back-to-today"
    const val START = "home-start"
    const val FREE = "home-free-start"
    const val BODYWEIGHT_CHECK_IN = "home-bodyweight-check-in"
    const val BODYWEIGHT_SAVING = "home-bodyweight-saving"
    const val BODYWEIGHT_SAVE_ERROR = "home-bodyweight-save-error"
    const val SKIP_UNDO = "home-skip-undo"
    const val STILL_OPEN = "home-still-open"
    const val SESSION = "home-session-start"

    fun agendaRow(occurrenceId: String): String = "home-agenda-$occurrenceId"

    fun skipRow(occurrenceId: String): String = "home-skip-$occurrenceId"

    fun loggedSession(sessionId: String): String = "home-logged-$sessionId"
}

private const val NO_VALUE = "—"

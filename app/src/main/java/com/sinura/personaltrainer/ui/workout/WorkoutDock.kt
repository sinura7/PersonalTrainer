package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.FloorTimedMode
import com.sinura.personaltrainer.domain.FloorTimerSurface
import com.sinura.personaltrainer.domain.LogCommitCopy
import com.sinura.personaltrainer.domain.RestHonestyCopy
import com.sinura.personaltrainer.domain.RestTimer
import com.sinura.personaltrainer.ui.components.GymDialog
import com.sinura.personaltrainer.ui.components.GymUndoHost
import com.sinura.personaltrainer.ui.components.PinnedDock
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.RestDurationSheet
import com.sinura.personaltrainer.ui.components.RestHonestyRow
import com.sinura.personaltrainer.ui.components.SetWorkDock
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.workout.WorkoutNumberField

/** The clocks the dock can show. One of them at a time; [FloorTimerSurface.mode] decides. */
internal data class WorkoutDockTimer(
    val show: Boolean,
    val restRemainingSeconds: Int = 0,
    val restTotalSeconds: Int = 0,
    val restSourceTag: String = "Default",
    val restRunning: Boolean = false,
    val restCompletedTimerId: String? = null,
    val hideIdleRest: Boolean = false,
    val afterWarmup: Boolean = false,
    val batteryHint: Boolean = false,
    val holdRunning: Boolean = false,
    val holdElapsedSeconds: Int = 0,
    val holdRemainingSeconds: Int = 0,
    val holdTotalSeconds: Int = 0,
    val holdTargetReached: Boolean = false,
    /** GET READY before the hold clock runs (P2b). */
    val holdGettingReady: Boolean = false,
    val holdLeadInRemainingSeconds: Int = 0,
    val stopwatchRunning: Boolean = false,
    val stopwatchElapsedSeconds: Int = 0,
    val offerSetClock: Boolean = false,
    val persistenceHealthy: Boolean = true,
    val notificationsEnabled: Boolean = true,
)

internal data class WorkoutDockState(
    val primaryAction: WorkoutPrimaryAction,
    /** First line of the commit: `Log set`, `Next exercise`. */
    val verb: String,
    /**
     * Second line: what will be written (`70 lbs × 10`), or, in portrait once the planned
     * sets are done, the next lift's name. Null when there is nothing to draw.
     */
    val payload: String?,
    /** What the second line says to TalkBack when the screen has no room to draw it (landscape's next lift). */
    val spokenPayload: String? = null,
    val editing: Boolean,
    val logging: Boolean,
    val canLog: Boolean,
    val effortMissingForCommit: Boolean = false,
    val savePending: Boolean,
    val error: String?,
    val suggestionUnavailable: Boolean,
    val showAnother: Boolean,
    val undoMessage: String?,
    val undoKey: String?,
    val undoDwellMs: Long,
    val timer: WorkoutDockTimer,
    val keepEntry: Boolean = false,
    val keepingEntry: Boolean = false,
    /** v4 V4: the inline rest bar owns rest, so the companion hides the dock rest card. */
    val restImmersion: Boolean = false,
    val hideFocusIdleRest: Boolean = false,
    /** v4 V4: bumped by the rest bar's clock to open the duration sheet. */
    val restDurationRequest: Int = 0,
    /** What-next sheet owns Next / Finish; hide the dock duplicate. */
    val hideAdvancePrimary: Boolean = false,
)

internal data class WorkoutDockEvents(
    val onPrimary: (WorkoutPrimaryAction) -> Boolean,
    val onEditFailedSave: () -> Unit,
    val onCancelEdit: () -> Unit,
    val onDismissError: () -> Unit,
    val onAnotherSet: () -> Unit,
    val onUndo: () -> Unit,
    val onUndoDismissed: () -> Unit,
    val onSkipRest: () -> Unit,
    val onStartRest: () -> Unit,
    val onSelectRestDuration: (Int) -> Unit,
    val onNudgeRest: (Int) -> Unit,
    val onCustomRest: (String) -> Boolean,
    val onStartSetClock: () -> Unit,
    val onStopSetClock: () -> Unit,
    /** Ends GET READY before a hold; no hold starts (P2b). */
    val onCancelLeadIn: () -> Unit = {},
    val onDismissRestBatteryHint: () -> Unit,
    val onOpenNotifications: () -> Unit,
    val onKeepEntry: () -> Boolean = { false },
)

/**
 * The anchored bottom of the floor: one companion slot and the 72 dp commit.
 *
 * The companion is the rest card while resting, the hold or set clock while one runs,
 * and otherwise whichever of error, undo, Cancel edit or timer honesty needs the room —
 * with a compact clock kept reachable beside it. The slot never drops below the 56 dp
 * instrument row (the rest card asks for 72 dp on its own), so the Volt's bottom edge
 * does not jump as the slot changes hands. Save receipts live in the set history, not here.
 */
@Composable
internal fun WorkoutDock(
    state: WorkoutDockState,
    events: WorkoutDockEvents,
) {
    var saveDetails by rememberSaveable { mutableStateOf(false) }
    var durationSheet by rememberSaveable { mutableStateOf(false) }
    var timingDetails by rememberSaveable { mutableStateOf(false) }
    val retainedRest = retainedNumber(WorkoutNumberField.REST_SECONDS)
    LaunchedEffect(retainedRest?.open) { if (retainedRest?.open == true) durationSheet = true }
    LaunchedEffect(state.restDurationRequest) { if (state.restDurationRequest > 0) durationSheet = true }
    val timer = state.timer
    val action = state.primaryAction
    LaunchedEffect(timer.show, timer.restRunning) {
        if (!timer.show || timer.restRunning) durationSheet = false
    }
    val nextAct = action.kind == WorkoutPrimaryKind.NEXT_EXERCISE && !state.editing
    val finishAct = action.kind == WorkoutPrimaryKind.FINISH && !state.editing
    val holdActive = timer.holdRunning || timer.holdTargetReached
    val timedActive = timer.restRunning || holdActive || timer.stopwatchRunning
    val completeDock = nextAct || finishAct
    val honesty = if (timer.show) {
        RestHonestyCopy.pick(
            persistenceHealthy = timer.persistenceHealthy,
            restRunning = timer.restRunning,
            notificationsEnabled = timer.notificationsEnabled,
            batteryHint = timer.batteryHint,
            // The exact-alarm caveat is the rest page's alone; the floor never says it.
            exactBestEffort = false,
            onRestPage = false,
        )
    } else {
        null
    }
    val contextVisible = state.error != null || !state.undoMessage.isNullOrBlank() || state.editing ||
        (!completeDock && (honesty != null || state.suggestionUnavailable))
    val clockLabel = when {
        timer.holdGettingReady -> "Get ready ${RestTimer.formatClock(timer.holdLeadInRemainingSeconds)}"
        holdActive -> "Hold ${RestTimer.formatClock(timer.holdElapsedSeconds)}"
        timer.stopwatchRunning -> "Set time ${RestTimer.formatClock(timer.stopwatchElapsedSeconds)}"
        timer.restRunning -> "Rest ${RestTimer.formatClock(timer.restRemainingSeconds)}"
        else -> "Timers"
    }
    LaunchedEffect(timedActive) { if (!timedActive) timingDetails = false }
    val restImmersion = state.restImmersion
    val mode = FloorTimerSurface.mode(
        holdRunning = timer.holdRunning,
        stopwatchRunning = timer.stopwatchRunning,
        hasLifts = timer.show,
        restRunning = timer.restRunning,
        restComplete = !timer.restCompletedTimerId.isNullOrBlank() && !timer.restRunning,
        holdActive = holdActive,
        holdGettingReady = timer.holdGettingReady,
    )
    val timerSurface: @Composable () -> Unit = {
        when (mode) {
            FloorTimedMode.NONE -> Unit
            FloorTimedMode.HOLD_LEAD_IN -> SetWorkDock(
                elapsedSeconds = 0,
                remainingSeconds = timer.holdRemainingSeconds,
                totalSeconds = timer.holdTotalSeconds,
                hold = true,
                targetReached = false,
                running = true,
                onStop = events.onCancelLeadIn,
                gettingReady = true,
                leadInRemainingSeconds = timer.holdLeadInRemainingSeconds,
                modifier = Modifier.fillMaxWidth(),
            )
            FloorTimedMode.HOLD_RUNNING,
            FloorTimedMode.STOPWATCH_RUNNING,
            -> SetWorkDock(
                elapsedSeconds = if (holdActive) timer.holdElapsedSeconds else timer.stopwatchElapsedSeconds,
                remainingSeconds = if (holdActive) timer.holdRemainingSeconds else 0,
                totalSeconds = if (holdActive) timer.holdTotalSeconds else 0,
                hold = holdActive,
                targetReached = timer.holdTargetReached,
                running = timer.holdRunning || timer.stopwatchRunning,
                onStop = events.onStopSetClock.takeIf { timer.stopwatchRunning && !holdActive },
                modifier = Modifier.fillMaxWidth(),
            )
            FloorTimedMode.REST_IDLE -> {
                if (!restImmersion && !state.hideFocusIdleRest) {
                    RestTimerCard(
                        remainingSeconds = timer.restRemainingSeconds,
                        totalSeconds = timer.restTotalSeconds,
                        restSourceTag = timer.restSourceTag,
                        running = timer.restRunning,
                        completedTimerId = timer.restCompletedTimerId,
                        afterWarmup = timer.afterWarmup,
                        offerSetClock = timer.offerSetClock,
                        onSkip = events.onSkipRest,
                        onStart = events.onStartRest,
                        onNudge = events.onNudgeRest,
                        onEditDuration = { durationSheet = true },
                        onStartSetClock = events.onStartSetClock,
                        focused = true,
                    )
                }
            }
            FloorTimedMode.REST_RUNNING,
            FloorTimedMode.REST_COMPLETE,
            -> {
                if (!restImmersion) {
                    RestTimerCard(
                        remainingSeconds = timer.restRemainingSeconds,
                        totalSeconds = timer.restTotalSeconds,
                        restSourceTag = timer.restSourceTag,
                        running = timer.restRunning,
                        completedTimerId = timer.restCompletedTimerId,
                        afterWarmup = timer.afterWarmup,
                        offerSetClock = timer.offerSetClock,
                        onSkip = events.onSkipRest,
                        onStart = events.onStartRest,
                        onNudge = events.onNudgeRest,
                        onEditDuration = { durationSheet = true },
                        onStartSetClock = events.onStartSetClock,
                        focused = true,
                    )
                }
            }
        }
    }
    val clockButton: @Composable () -> Unit = {
        TextButton(
            onClick = {
                when {
                    holdActive || timer.stopwatchRunning -> timingDetails = true
                    else -> durationSheet = true
                }
            },
            modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(WorkoutTestTags.COMPANION_CLOCK),
        ) { Text(clockLabel, style = InstrumentType.caption, color = TextPrimary) }
    }
    val companionEmpty = restImmersion && !contextVisible && state.undoMessage.isNullOrBlank()
    val companion: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (companionEmpty) Modifier else Modifier.heightIn(min = Metrics.logFloorTimerRow))
                    .testTag(WorkoutTestTags.TIMER_ROW),
            ) {
                when {
                    restImmersion && (contextVisible || !state.undoMessage.isNullOrBlank()) -> FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                    ) {
                        if (!state.undoMessage.isNullOrBlank()) {
                            GymUndoHost(
                                message = state.undoMessage,
                                onUndo = events.onUndo,
                                onDismissed = events.onUndoDismissed,
                                offerKey = state.undoKey ?: state.undoMessage,
                                dwellMs = state.undoDwellMs,
                            )
                        } else if (honesty != null) {
                            RestHonestyRow(
                                honesty = honesty,
                                onDismissBatteryHint = events.onDismissRestBatteryHint,
                                onOpenNotifications = events.onOpenNotifications,
                            )
                        }
                    }
                    contextVisible -> FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.6f) 1 else 2,
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            when {
                                state.error != null -> TextButton(
                                    onClick = { saveDetails = true },
                                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(WorkoutTestTags.ERROR_DETAILS),
                                ) {
                                    Text(
                                        if (state.savePending) "Save needs attention ›" else "Action needs attention ›",
                                        style = InstrumentType.bodyStrong,
                                    )
                                }
                                !state.undoMessage.isNullOrBlank() -> GymUndoHost(
                                    message = state.undoMessage,
                                    onUndo = events.onUndo,
                                    onDismissed = events.onUndoDismissed,
                                    offerKey = state.undoKey ?: state.undoMessage,
                                    dwellMs = state.undoDwellMs,
                                )
                                // An edit in progress must always be able to stand down, so Cancel edit
                                // outranks the rest-alert honesty row (rest is not running mid-edit).
                                state.editing -> TextButton(
                                    onClick = events.onCancelEdit,
                                    modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(WorkoutTestTags.CANCEL_EDIT),
                                ) {
                                    Text("Cancel edit", style = InstrumentType.bodyStrong, color = TextSecondary)
                                }
                                honesty != null -> RestHonestyRow(
                                    honesty = honesty,
                                    onDismissBatteryHint = events.onDismissRestBatteryHint,
                                    onOpenNotifications = events.onOpenNotifications,
                                )
                                state.suggestionUnavailable -> Text(
                                    LogCommitCopy.SUGGESTION_UNAVAILABLE,
                                    style = InstrumentType.caption,
                                    color = TextTertiary,
                                )
                            }
                        }
                        if (timer.show && !state.hideFocusIdleRest) clockButton()
                    }
                    completeDock -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                    ) {
                        if (state.showAnother) {
                            TextButton(
                                onClick = events.onAnotherSet,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = Metrics.touchMin)
                                    .testTag(WorkoutTestTags.ANOTHER_SET),
                            ) {
                                Text("Add another set", style = InstrumentType.bodyStrong, color = TextSecondary)
                            }
                        }
                        if (timer.show && !state.hideFocusIdleRest) clockButton()
                    }
                    timer.show && timer.hideIdleRest && !timedActive -> TextButton(
                        onClick = { durationSheet = true },
                        modifier = Modifier.heightIn(min = Metrics.touchMin).testTag(WorkoutTestTags.COMPANION_CLOCK),
                    ) { Text("Timer controls ›", style = InstrumentType.bodyStrong, color = TextSecondary) }
                    restImmersion -> Unit
                    else -> timerSurface()
                }
            }
    }
    PinnedDock(
        modifier = if (companionEmpty) Modifier.testTag(WorkoutTestTags.TIMER_ROW) else Modifier,
        hairline = false,
        verticalPadding = Metrics.space1,
        prelude = companion.takeUnless { companionEmpty },
        volt = {
            if (state.hideAdvancePrimary && completeDock) {
                Unit
            } else key(action.identity) {
                val verb = if (state.keepEntry) "Keep entry" else state.verb
                val payload = state.payload.takeUnless { state.keepEntry }
                val spokenAction = listOfNotNull(verb, (state.spokenPayload ?: payload).takeUnless { state.keepEntry }).joinToString(" · ")
                val primaryHeight =
                    if (state.keepEntry || nextAct || finishAct || action.kind != WorkoutPrimaryKind.LOG_SET) {
                        Metrics.commit
                    } else {
                        Metrics.logFloorCommit
                    }
                run {
                    PrimaryGymButton(
                        text = verb,
                        supporting = payload,
                        textStyle = InstrumentType.commit,
                        onClick = {
                            val accepted = if (state.keepEntry) events.onKeepEntry() else events.onPrimary(action)
                            if (accepted && action.kind == WorkoutPrimaryKind.REVIEW_SAVE) saveDetails = true
                        },
                        enabled = if (state.keepEntry) !state.keepingEntry else action.enabled,
                        disabledReason = if (state.keepEntry) "Keeping entry…" else LogCommitCopy.disabledReason(
                            logging = state.logging,
                            liftReady = state.canLog || state.logging,
                            effortMissing = state.effortMissingForCommit && !state.logging,
                        ),
                        modifier = Modifier
                            .testTag(
                                when {
                                    state.keepEntry -> "workout-keep-entry"
                                    nextAct -> WorkoutTestTags.NEXT
                                    finishAct -> WorkoutTestTags.DOCK_FINISH
                                    else -> WorkoutTestTags.LOG_SET
                                },
                            )
                            .semantics { contentDescription = spokenAction },
                        height = primaryHeight,
                        hapticFeedback = false,
                    )
                }
            }
        },
    )
    if (saveDetails && state.error != null) {
        GymDialog(
            title = if (state.savePending) "Save needs attention" else "Action needs attention",
            body = state.error,
            confirmLabel = if (state.savePending) "Return to entry" else "Dismiss",
            onConfirm = {
                saveDetails = false
                if (state.savePending) events.onEditFailedSave() else events.onDismissError()
            },
            onDismiss = { saveDetails = false },
            dismissLabel = "Close",
        )
    }
    if (timingDetails) {
        GymDialog(
            title = if (holdActive) "Hold" else "Set time",
            body = clockLabel,
            confirmLabel = if (timer.stopwatchRunning) "Stop timing" else "Return to workout",
            onConfirm = {
                if (timer.stopwatchRunning) events.onStopSetClock()
                timingDetails = false
            },
            onDismiss = { timingDetails = false },
            dismissLabel = if (timer.stopwatchRunning) "Keep timing" else null,
        )
    }
    if (durationSheet) {
        WorkoutNumberEntry(field = WorkoutNumberField.REST_SECONDS) {
        RestDurationSheet(
            selectedSeconds = timer.restTotalSeconds,
            onSelect = { seconds ->
                events.onSelectRestDuration(seconds)
                durationSheet = false
            },
            onNudge = events.onNudgeRest,
            onCustomRest = events.onCustomRest,
            onDismiss = { durationSheet = false },
            onStartRest = {
                durationSheet = false
                events.onStartRest()
            },
            offerSetClock = timer.offerSetClock,
            onTimeSet = {
                durationSheet = false
                events.onStartSetClock()
            },
        )
        }
    }
}

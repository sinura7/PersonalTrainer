package com.sinura.personaltrainer.ui.routines

import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.DataHealthCopy
import com.sinura.personaltrainer.domain.EmptyScene
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.ExercisePickerEvent
import com.sinura.personaltrainer.domain.ExercisePickerMode
import com.sinura.personaltrainer.domain.ExercisePickerState
import com.sinura.personaltrainer.domain.LoadTypeCopy
import com.sinura.personaltrainer.domain.PastedUnmatched
import com.sinura.personaltrainer.domain.RoutineSaveCopy
import com.sinura.personaltrainer.domain.SessionOrderCopy
import com.sinura.personaltrainer.domain.WorkoutPasteCopy
import com.sinura.personaltrainer.data.draft.RoutineNumberDraft
import com.sinura.personaltrainer.data.draft.RoutineNumberField
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.NotesBlock
import com.sinura.personaltrainer.ui.components.NotesKind
import com.sinura.personaltrainer.ui.components.EmptyState
import com.sinura.personaltrainer.ui.components.RecoverableExercisePickerSheet
import com.sinura.personaltrainer.ui.components.ExerciseRow
import com.sinura.personaltrainer.ui.components.FieldComplaint
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.InstrumentRow
import com.sinura.personaltrainer.ui.components.PinnedDock
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.ScreenHeader
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.Volt

@Composable
fun RoutineEditorScreen(
    onBack: () -> Unit,
    viewModel: RoutineEditorViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recovery by viewModel.recovery.collectAsStateWithLifecycle()
    val numbers by viewModel.retainedNumbers.collectAsStateWithLifecycle()
    val imports by viewModel.imports.collectAsStateWithLifecycle()
    val pasteText by viewModel.pasteEntry.collectAsStateWithLifecycle()
    var pendingRemoveId by rememberSaveable { mutableStateOf<String?>(null) }
    var discardDraft by rememberSaveable { mutableStateOf(false) }
    var reviewDraft by rememberSaveable { mutableStateOf(false) }
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    var expandedLiftRequest by rememberSaveable { mutableStateOf<String?>(null) }
    // Picker -> Set targets (blueprint 5, Plan builder): the lifts the last Add N brought in,
    // one sheet each, by exercise id. Back or swipe drops the rest of the queue.
    var targetsQueue by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var pickerBaseline by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(state.showExercisePicker) {
        if (state.showExercisePicker) pickerBaseline = state.pickedIds
    }
    val exitRequested by viewModel.exitRequested.collectAsStateWithLifecycle()

    // Back is state, not a callback: leaving first deletes the empty stub routine, and if the
    // Activity is recreated in that window the captured NavController is already gone. Acks
    // BEFORE popping — a duplicate pop would eat an extra screen.
    LaunchedEffect(exitRequested) {
        if (!exitRequested) return@LaunchedEffect
        viewModel.onExitHandled()
        onBack()
    }

    BackHandler { viewModel.leave() }

    Scaffold(
        topBar = {
            RoutineEditorHeader(onBack = { viewModel.leave() })
        },
        bottomBar = {
            val lifts = state.routine?.exercises.orEmpty()
            if (!state.isLoading && !state.failed && !state.missing && lifts.isNotEmpty()) {
                RoutineSaveDock(
                    enabled = !state.addingLifts,
                    saving = state.saving,
                    error = state.saveError,
                    onSave = viewModel::saveAndLeave,
                )
            }
        },
    ) { padding ->
        if (state.isLoading) {
            RoutineEditorLoading(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        if (state.failed) {
            val selectedLiftMissing = viewModel.initialExerciseUnavailable
            Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(Metrics.gutter), verticalArrangement = Arrangement.spacedBy(Metrics.space3)) {
                EmptyState(
                    scene = EmptyScene.RETRY,
                    title = when {
                        selectedLiftMissing -> RoutineSaveCopy.SELECTED_LIFT_MISSING_TITLE
                        viewModel.startsWithSelectedExercise -> RoutineSaveCopy.PREPARE_FAILED_TITLE
                        else -> DataHealthCopy.ROUTINE_EDITOR_TITLE
                    },
                    body = when {
                        selectedLiftMissing -> RoutineSaveCopy.SELECTED_LIFT_MISSING_BODY
                        viewModel.startsWithSelectedExercise -> RoutineSaveCopy.PREPARE_FAILED_BODY
                        else -> DataHealthCopy.ROUTINE_EDITOR_BODY
                    },
                    actionLabel = if (selectedLiftMissing) RoutineSaveCopy.BACK_TO_LIBRARY else DataHealthCopy.RETRY,
                    onAction = {
                        if (selectedLiftMissing) viewModel.leave() else viewModel.retryHydration()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryGymButton(text = "Back · keep unfinished fields", onClick = viewModel::leaveAnyway,
                    height = Metrics.touchMin)
                SecondaryGymButton(text = "Discard unfinished fields", onClick = { discardDraft = true },
                    height = Metrics.touchMin, modifier = Modifier.testTag(RoutineEditorTags.DRAFT_DISCARD))
            }
            return@Scaffold
        }
        if (state.missing) {
            if (recovery.fields != null) {
                Column(modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(Metrics.gutter), verticalArrangement = Arrangement.spacedBy(Metrics.space3)) {
                    Text(stringResource(R.string.routine_original_missing), style = InstrumentType.title, color = TextPrimary)
                    Text("Your unfinished fields remain on this device. No routine has been recreated.",
                        style = InstrumentType.caption, color = TextTertiary)
                    Text(recovery.fields?.name.orEmpty(), style = InstrumentType.bodyStrong, color = TextPrimary)
                    Text(recovery.fields?.notes.orEmpty(), style = InstrumentType.body, color = TextPrimary)
                    SecondaryGymButton(text = "Read again", onClick = viewModel::readRecovery, height = Metrics.touchMin)
                    SecondaryGymButton(text = "Back · keep unfinished fields", onClick = viewModel::leaveAnyway, height = Metrics.touchMin)
                    SecondaryGymButton(text = "Discard unfinished fields", onClick = { discardDraft = true }, height = Metrics.touchMin)
                }
                return@Scaffold
            }
            EmptyState(
                scene = EmptyScene.GONE,
                title = stringResource(R.string.routine_missing),
                body = "This routine was deleted. Create a new one from the list.",
                actionLabel = "Back to routines",
                onAction = { viewModel.leave() },
                modifier = Modifier
                    .padding(padding)
                    .padding(Metrics.gutter),
            )
            return@Scaffold
        }

        val exercises = state.routine?.exercises.orEmpty()
        // Derived, not corrected after the fact. This was a LaunchedEffect keyed on
        // `exercises.map { it.id }` that nulled the request once the lift it named had gone —
        // a new list allocated on every recomposition to drive a side effect whose whole job
        // was to undo state that should never have been readable. A row that is not in the
        // list cannot be the expanded one, so it is not one.
        val expandedLiftId = (expandedLiftRequest ?: numbers.firstOrNull { it.open }?.itemId)
            ?.takeIf { id -> exercises.any { it.id == id } }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = Metrics.gutter,
                end = Metrics.gutter,
                top = Metrics.space2,
                bottom = Metrics.space7,
            ),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            item(key = "name") {
                RoutineTitleField(name = state.name, onNameChange = viewModel::onNameChange)
            }
            if (recovery.resumed || recovery.problem != null) {
                item(key = "recovery") {
                    RoutineRecoveryBanner(resumed = recovery.resumed)
                    recovery.problem?.let { message ->
                        Text(message, style = InstrumentType.caption, color = TextTertiary)
                        SecondaryGymButton(text = "Read saved result", onClick = viewModel::readRecovery,
                            height = Metrics.touchMin, modifier = Modifier.testTag(RoutineEditorTags.RECOVERY_READ))
                        if (imports.preview == null) SecondaryGymButton(text = "Review current routine",
                            onClick = { reviewDraft = true }, height = Metrics.touchMin)
                    }
                    SecondaryGymButton(text = "Discard unfinished fields", onClick = { discardDraft = true },
                        enabled = !state.saving && !state.pasting, height = Metrics.touchMin,
                        modifier = Modifier.testTag(RoutineEditorTags.DRAFT_DISCARD))
                }
            }
            state.createdFromPaste.takeIf { it.isNotEmpty() }?.let { names ->
                item(key = "paste-created") {
                    Text(
                        WorkoutPasteCopy.alsoCreated(names),
                        style = InstrumentType.caption,
                        color = TextTertiary,
                        modifier = Modifier.padding(top = Metrics.space2),
                    )
                }
            }
            if (exercises.isEmpty()) {
                item(key = "paste") {
                    PasteWorkoutBlock(
                        text = pasteText,
                        enabled = !state.addingLifts && !state.pasting,
                        pasting = state.pasting,
                        onTextChange = viewModel::onPasteTextChange,
                        onConfirm = { viewModel.importPaste(pasteText) },
                    )
                }
                if (imports.preview != null) {
                    item(key = "kept-import-preview") {
                        SecondaryGymButton(text = "Review import preview", onClick = viewModel::showImportPreview,
                            enabled = !state.pasting, height = Metrics.touchMin,
                            modifier = Modifier.testTag(RoutineEditorTags.IMPORT_RESUME))
                    }
                }
            }
            // Every complaint this screen can raise goes to the banner, which owns the only
            // dismiss on the screen.
            //
            // This used to route by matching the substring "name" and put the match under the
            // ROUTINE's title field instead. Nothing in the view model raises a complaint about
            // the routine's name, so the match had no true case to serve — but "That name is
            // already in your library" and "Lift name is required." are both about a LIFT being
            // created in the picker, and both matched. Closing the sheet left them printed under
            // the routine's own title, saying the routine was a duplicate, with no dismiss on
            // them at all: the banner that owns `dismissError` had been suppressed by the same
            // match. It cleared only when an add succeeded or the screen was left.
            //
            // If a routine-name complaint is ever added it gets a typed field on the state and
            // is routed by the family that raised it. A message is not a place.
            state.error
                ?.takeUnless { state.showExercisePicker }
                ?.let { message ->
                    item(key = "error") {
                        GymErrorBanner(
                            message = message,
                            onDismiss = viewModel::dismissError,
                            title = if (state.unmatched.isNotEmpty()) {
                                WorkoutPasteCopy.ISSUE_TITLE
                            } else {
                                "Something failed"
                            },
                        )
                    }
                }

            if (exercises.isEmpty()) {
                item(key = "empty") {
                    val selectedId = recovery.fields?.initialExerciseId?.takeUnless { recovery.fields?.initialExerciseAdded == true }
                    val selected = state.catalog.firstOrNull { it.id == selectedId }
                    val addExercise = stringResource(R.string.routine_add_exercise)
                    EmptyState(
                        scene = EmptyScene.RACK,
                        title = stringResource(R.string.routine_add_first),
                        body = SessionOrderCopy.EMPTY_EDITOR_BODY,
                        actionLabel = selected?.let { "Add ${it.name}" } ?: addExercise,
                        onAction = { if (selected != null) viewModel.resumeSelectedLift() else viewModel.setPickerVisible(true) },
                        compact = true,
                        actionEnabled = !state.addingLifts,
                        actionTag = RoutineEditorTags.ADD_LIFTS,
                        modifier = Modifier.padding(top = Metrics.space4),
                    )
                }
            } else {
                item(key = "lifts-label") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Metrics.space4, bottom = Metrics.space1),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Session",
                            modifier = Modifier.weight(1f),
                            style = InstrumentType.caption,
                            color = TextSecondary,
                        )
                        Text(
                            liftCountLabel(exercises.size),
                            style = InstrumentType.caption,
                            color = TextTertiary,
                        )
                    }
                }
                item(key = "lifts-strip") {
                    val targetExerciseId = exercises.firstOrNull { it.id == expandedLiftId }?.exercise?.id
                    val numberPort = remember(viewModel, expandedLiftId, targetExerciseId) { object : RoutineNumberEntries {
                        override val itemId = expandedLiftId
                        override val exerciseId = targetExerciseId
                        override val entries = viewModel.retainedNumbers
                        override val target get() = viewModel.recovery.value.fields?.targets?.firstOrNull {
                            it.itemId == itemId && it.exerciseId == exerciseId
                        }
                        override fun put(value: RoutineNumberDraft) = viewModel.putNumberDraft(value)
                        override fun clear(field: RoutineNumberField) { itemId?.let { viewModel.clearNumberDraft(it, field) } }
                        override fun allowsInput() = viewModel.allowsNumberInput(itemId, exerciseId)
                    } }
                    CompositionLocalProvider(LocalRoutineNumbers provides numberPort) {
                    SessionLiftStrip(
                        lifts = exercises.map { item ->
                            SessionLiftItem(
                                id = item.id,
                                exercise = item.exercise,
                                sets = item.targetSets,
                                reps = item.targetReps,
                                restSeconds = item.restSeconds,
                                targetWeightKg = item.targetWeightKg,
                                targetSeconds = item.targetSeconds,
                                targetSecondsMax = item.targetSecondsMax,
                            )
                        },
                        selectedId = expandedLiftId,
                        onSelect = { id ->
                            viewModel.selectedLiftChanged()
                            expandedLiftRequest = if (expandedLiftId == id) null else id
                        },
                        onMoveEarlier = { id -> viewModel.moveExercise(id, -1) },
                        onMoveLater = { id -> viewModel.moveExercise(id, 1) },
                        onRemove = { id -> pendingRemoveId = id },
                        canSwap = { id ->
                            val exerciseId = exercises.firstOrNull { it.id == id }?.exercise?.id
                            exerciseId != null && state.swapCandidates(exerciseId).isNotEmpty()
                        },
                        onSwap = { id -> viewModel.requestSwap(id) },
                        onStageTargets = { id, sets, reps, rest, kg, invalid, seconds, secondsMax ->
                            viewModel.stageTargets(id, sets, reps, kg, rest, invalid, seconds, secondsMax)
                        },
                        onCommitTargets = { id -> viewModel.commitTargets(id) },
                        onForgetTargetRule = { id -> viewModel.forgetTargetRule(id) },
                    )
                    }
                }
            }
            if (exercises.isNotEmpty()) {
                // Quiet, after the program. The empty state's filled action is the first add.
                item(key = "add") {
                    SecondaryGymButton(
                        text = if (state.addingLifts) stringResource(R.string.routine_adding) else stringResource(R.string.routine_add_exercise),
                        onClick = { viewModel.setPickerVisible(true) },
                        enabled = !state.addingLifts,
                        modifier = Modifier
                            .padding(top = Metrics.space2)
                            .testTag(RoutineEditorTags.ADD_LIFTS),
                        height = Metrics.touchMin,
                    )
                }
            }
            if (state.unmatched.isNotEmpty()) {
                item(key = "unmatched") {
                    UnmatchedPasteBlock(
                        items = state.unmatched,
                        enabled = !state.addingLifts,
                        onPick = viewModel::requestUnmatchedPick,
                    )
                }
            }
            item(key = "notes") {
                NotesBlock(
                    notes = state.notes,
                    expanded = notesOpen,
                    onToggle = { notesOpen = !notesOpen },
                    onChange = viewModel::onNotesChange,
                    kind = NotesKind.PROGRAM,
                    modifier = Modifier.padding(top = Metrics.space4),
                )
            }
        }
    }

    if (state.showExercisePicker) {
        RecoverableExercisePickerSheet(
            recovery = viewModel.recoveryForPicker(),
            canDismiss = viewModel::canDismissPicker,
            state = ExercisePickerState(
                query = state.searchQuery,
                progress = state.pickerProgress,
                results = state.searchResults,
                title = if (state.unmatchedPick != null) WorkoutPasteCopy.PICK else "Add lifts",
                mode = if (state.unmatchedPick != null) {
                    ExercisePickerMode.SINGLE_ADD
                } else {
                    ExercisePickerMode.MULTI_ADD
                },
                selectedOrder = state.pickedIds,
                catalog = state.catalog,
            ),
            onEvent = { event ->
                when (event) {
                    is ExercisePickerEvent.QueryChanged -> viewModel.onSearchQuery(event.query)
                    is ExercisePickerEvent.Selected -> viewModel.resolveUnmatched(event.exercise)
                    is ExercisePickerEvent.Created ->
                        viewModel.createAndSelect(event.name, event.muscleGroup, event.loadType)
                    is ExercisePickerEvent.Toggled -> viewModel.togglePicked(event.exercise)
                    ExercisePickerEvent.Dismissed -> {
                        val added = state.pickedIds - pickerBaseline.toSet()
                        // Only a picker that may close hands its lifts to Set targets.
                        val closing = viewModel.canDismissPicker()
                        viewModel.setPickerVisible(false)
                        if (closing && added.isNotEmpty()) targetsQueue = added
                    }
                    ExercisePickerEvent.ErrorDismissed -> viewModel.dismissPickerError()
                    ExercisePickerEvent.Retry -> viewModel.retryPicker()
                }
            },
        )
    }

    targetsQueue.firstOrNull()?.let { exerciseId ->
        val row = state.routine?.exercises?.lastOrNull { it.exercise.id == exerciseId }
        if (row == null) {
            // Not written yet, or gone: wait for the routine to show it rather than drop it.
            if (!state.addingLifts && state.routine != null) targetsQueue = targetsQueue.drop(1)
        } else {
            val hold = HoldWork.isHold(row.exercise)
            val save by viewModel.targetsSheetSave.collectAsStateWithLifecycle()
            val mine = save.itemId == row.id
            // Move on only once the commit has landed; a refusal stays on this lift.
            LaunchedEffect(save.savedItemId) {
                if (save.savedItemId == row.id) {
                    targetsQueue = targetsQueue.drop(1)
                    viewModel.targetsSheetHandled()
                }
            }
            TargetsSheet(
                liftName = row.exercise.name,
                initial = TargetsValues(
                    sets = row.targetSets,
                    reps = if (hold) row.targetSeconds ?: HoldWork.DEFAULT_SECONDS else row.targetReps,
                    restSeconds = row.restSeconds,
                ),
                hold = hold,
                saving = mine && save.saving,
                error = save.error.takeIf { mine },
                onSave = { values ->
                    viewModel.saveTargetsFromSheet(
                        itemId = row.id,
                        targetSets = values.sets,
                        targetReps = if (hold) row.targetReps else values.reps,
                        targetWeightKg = row.targetWeightKg,
                        restSeconds = values.restSeconds,
                        targetSeconds = if (hold) values.reps else row.targetSeconds,
                        targetSecondsMax = row.targetSecondsMax,
                    )
                },
                onDismiss = {
                    targetsQueue = emptyList()
                    viewModel.targetsSheetHandled()
                },
            )
        }
    }

    state.swapItemId?.let { itemId ->
        val row = state.routine?.exercises?.firstOrNull { it.id == itemId }
        if (row != null) {
            SwapExerciseSheet(
                current = row.exercise,
                siblings = state.swapCandidates(row.exercise.id),
                onSelect = viewModel::swapExercise,
                onDismiss = viewModel::dismissSwap,
            )
        }
    }

    pendingRemoveId?.let { itemId ->
        val name = state.routine?.exercises?.firstOrNull { it.id == itemId }?.exercise?.name ?: "this lift"
        ConfirmActionDialog(
            title = "Remove $name?",
            body = "This takes it off the routine. Workout history stays saved.",
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = {
                // No need to clear the expanded row: it is derived from the list, so a lift
                // that is no longer on the routine is no longer the expanded one.
                viewModel.removeExercise(itemId)
                pendingRemoveId = null
            },
            onDismiss = { pendingRemoveId = null },
        )
    }

    // Back could not land something Save is responsible for. Leaving is the destructive
    // choice here — it drops the draft — so it is the red one, and "Try again" is the plain
    // dismissal, which also covers a tap outside the dialog: retrying is never the wrong
    // default when the alternative is losing work.
    state.unsavedOnBack?.let { unsaved ->
        RoutineUnsavedDialog(
            body = unsaved.backPromptBody,
            keepsFields = recovery.fields != null,
            onDiscard = viewModel::leaveAnyway,
            onKeepEditing = viewModel::keepEditing,
        )
    }
    if (discardDraft) ConfirmActionDialog(title = "Discard unfinished fields?",
        body = "Only unfinished fields and pending private commands are abandoned. Already saved lifts, targets, order, imported routines and workout history stay saved.",
        confirmLabel = "Discard unfinished fields", destructive = true,
        onConfirm = { discardDraft = false; viewModel.discardUnfinishedFields() }, onDismiss = { discardDraft = false })
    if (reviewDraft) ConfirmActionDialog(title = "Review current routine",
        body = "The saved routine is ${state.routine?.name ?: "unavailable"}. Saved notes: ${state.routine?.notes.orEmpty()}\n\nSaved lift targets appear in the row summaries; unfinished values remain in the expanded fields. Keeping these fields for the current routine submits nothing. Save must be pressed again.",
        confirmLabel = "Keep my fields for this routine", destructive = false,
        onConfirm = { reviewDraft = false; viewModel.reviewCurrentRoutine() }, onDismiss = { reviewDraft = false })
    RoutineImportSheet(state = imports, catalog = state.catalog,
        onConfirm = viewModel::confirmImport, onClose = viewModel::closeImportPreview, onRead = viewModel::readRecovery)
}

/**
 * Back and a label. Save sits in the dock when the routine has lifts.
 *
 * Lifts, reorder, and targets still write through as they land. Save
 * flushes the name and notes and keeps the program (ADR-021), and stays
 * on the screen if any of that did not land.
 */
@Composable
internal fun RoutineEditorHeader(onBack: () -> Unit) {
    ScreenHeader(
        title = "Routine",
        subtitle = RoutineSaveCopy.SCOPE,
        subtitleModifier = Modifier.testTag(RoutineEditorTags.SCOPE),
        onBack = onBack,
        backTag = RoutineEditorTags.BACK,
        kickerTitle = false,
    )
}

object RoutineEditorTags {
    const val NAME = "routine-name"
    const val NAME_PURPOSE = "routine-name-purpose"
    const val BACK = "routine-editor-back"
    const val SCOPE = "routine-editor-scope"
    const val ADD_LIFTS = "routine-editor-add-lifts"
    const val SAVE = "routine-editor-save"
    const val SAVE_ERROR = "routine-editor-save-error"
    const val PASTE_FIELD = "routine-editor-paste-field"
    const val PASTE_CONFIRM = "routine-editor-paste-confirm"
    const val UNMATCHED = "routine-editor-unmatched"
    const val RECOVERY_READ = "routine-editor-recovery-read"
    const val IMPORT_PREVIEW = "routine-editor-import-preview"
    const val IMPORT_CONFIRM = "routine-editor-import-confirm"
    const val IMPORT_CLOSE = "routine-editor-import-close"
    const val IMPORT_RESUME = "routine-editor-import-resume"
    const val DRAFT_DISCARD = "routine-editor-draft-discard"
}

@Composable
private fun PasteWorkoutBlock(
    text: String,
    enabled: Boolean,
    pasting: Boolean,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(top = Metrics.space4),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text(WorkoutPasteCopy.FIELD_LABEL, style = InstrumentType.caption, color = TextSecondary)
        Text(WorkoutPasteCopy.HINT, style = InstrumentType.caption, color = TextTertiary)
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(RoutineEditorTags.PASTE_FIELD),
            enabled = enabled,
            minLines = 6,
        )
        PrimaryGymButton(
            text = if (pasting) WorkoutPasteCopy.PASTING else "Preview import",
            onClick = onConfirm,
            enabled = enabled,
            height = Metrics.touchMin,
            modifier = Modifier.testTag(RoutineEditorTags.PASTE_CONFIRM),
        )
    }
}

@Composable
private fun UnmatchedPasteBlock(
    items: List<PastedUnmatched>,
    enabled: Boolean,
    onPick: (PastedUnmatched) -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(top = Metrics.space4)
            .testTag(RoutineEditorTags.UNMATCHED),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text(WorkoutPasteCopy.UNMATCHED, style = InstrumentType.caption, color = TextSecondary)
        Text(WorkoutPasteCopy.UNMATCHED_BODY, style = InstrumentType.caption, color = TextTertiary)
        items.forEach { item ->
            InstrumentRow(
                title = item.displayLine(),
                subtitle = item.reason,
                onClick = if (enabled && item.canPick) ({ onPick(item) }) else null,
                trailing = if (item.canPick) {
                    {
                        Text(WorkoutPasteCopy.PICK, style = InstrumentType.bodyStrong, color = Volt)
                    }
                } else {
                    null
                },
            )
        }
    }
}

/**
 * The Save dock, and the one place the write-through model is explained.
 *
 * The caption sits above the button because the button's label — "Save" — is otherwise a
 * small lie about the lifts, which are already saved. A failed Save says why directly above
 * the button that was pressed, not in the banner at the top of the list the owner has
 * scrolled past; while the attempt runs the label reads "Saving…" and the button is off,
 * so a second press cannot start a second exit.
 */
@Composable
internal fun RoutineSaveDock(
    enabled: Boolean,
    saving: Boolean,
    error: String?,
    onSave: () -> Unit,
) {
    PinnedDock(
        prelude = {
            Text(
                text = RoutineSaveCopy.WRITE_THROUGH,
                style = InstrumentType.caption,
                color = TextTertiary,
            )
            if (error != null) {
                FieldComplaint(
                    message = error,
                    modifier = Modifier.testTag(RoutineEditorTags.SAVE_ERROR),
                )
            }
        },
        volt = {
            PrimaryGymButton(
                text = when {
                    saving -> RoutineSaveCopy.SAVING
                    error != null -> stringResource(R.string.routine_try_again)
                    else -> stringResource(R.string.routine_save)
                },
                onClick = onSave,
                modifier = Modifier.testTag(RoutineEditorTags.SAVE),
                enabled = enabled && !saving,
                height = Metrics.commit,
            )
        },
    )
}

/**
 * The routine's name as the screen's title instead of the first field of a form.
 *
 * Still a plain text field bound to the same name flow — the underline and the volt caret are
 * what say so, since a title with a box drawn around it is form chrome again.
 */
@Composable
internal fun RoutineTitleField(
    name: String,
    onNameChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        Text(
            "Routine name",
            style = InstrumentType.caption,
            color = TextTertiary,
            modifier = Modifier.testTag(RoutineEditorTags.NAME_PURPOSE),
        )
        BasicTextField(
            value = name,
            onValueChange = onNameChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(RoutineEditorTags.NAME),
            textStyle = InstrumentType.display.copy(color = TextPrimary),
            singleLine = true,
            cursorBrush = SolidColor(Volt),
            decorationBox = { field ->
                Box {
                    if (name.isEmpty()) {
                        Text(
                            "Name this routine",
                            style = InstrumentType.display,
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        HairlineDivider(startIndent = 0.dp)
    }
}

/**
 * Same movement, different kit.
 *
 * Deliberately not the full picker: this is not "add a lift", it is "the bench is taken". A
 * search field would invite the user to leave the family, which is what Add exercise is for,
 * and the whole value here is that the list is already the four or five right answers.
 *
 * Targets and position stay put, and the sheet says so — the alternative reading, that a swap
 * resets the row, is the one that would stop people using it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwapExerciseSheet(
    current: Exercise,
    siblings: List<Exercise>,
    onSelect: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .padding(horizontal = Metrics.gutter)
                    .padding(bottom = Metrics.space3),
                verticalArrangement = Arrangement.spacedBy(Metrics.space1),
            ) {
                Text("Swap ${current.name}", style = InstrumentType.title, color = TextPrimary)
                Text(
                    RoutineSaveCopy.SWAP_SCOPE,
                    style = InstrumentType.caption,
                    color = TextTertiary,
                )
            }
            HairlineDivider(startIndent = 0.dp)
            LazyColumn(contentPadding = PaddingValues(bottom = Metrics.space7)) {
                itemsIndexed(siblings, key = { _, exercise -> exercise.id }) { index, exercise ->
                    Column {
                        ExerciseRow(
                            exercise = exercise,
                            onClick = { onSelect(exercise) },
                            tag = LoadTypeCopy.rowTag(exercise),
                        )
                        if (index < siblings.lastIndex) HairlineDivider()
                    }
                }
            }
        }
    }
}

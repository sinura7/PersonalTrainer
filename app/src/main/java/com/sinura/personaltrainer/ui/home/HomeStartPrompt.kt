package com.sinura.personaltrainer.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymVisit
import com.sinura.personaltrainer.domain.Routine
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.estimatedSessionMinutes
import com.sinura.personaltrainer.ui.components.ActionState
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.GymPickerList
import com.sinura.personaltrainer.ui.components.LocalExerciseGymId
import com.sinura.personaltrainer.ui.start.GymPickMode
import com.sinura.personaltrainer.ui.start.GymPickSheet
import com.sinura.personaltrainer.ui.workout.WorkoutPreview
import com.sinura.personaltrainer.ui.workout.WorkoutPreviewScreen
import com.sinura.personaltrainer.ui.workout.PreviewWeights

/**
 * One prompt in front of every Home start. Strength routines show the preview (D6) with a required
 * gym pick (D5) before weights load and Begin is enabled.
 */
@Composable
internal fun HomeStartPrompt(
    routine: Routine?,
    unit: WeightUnit,
    loadWeights: suspend (Routine, String) -> PreviewWeights,
    gyms: List<Gym>,
    gymVisits: Map<String?, GymVisit>,
    pickedGymId: String?,
    onPickGym: (String) -> Unit,
    onEditRoutine: (String) -> Unit,
    title: String,
    body: String,
    confirmLabel: String,
    pending: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean,
    dismissEnabled: Boolean,
    canDismiss: () -> Boolean,
    canConfirm: () -> Boolean,
    contextContent: @Composable () -> Unit,
    actionKey: Any?,
    labelOverridden: Boolean,
    /** Strength, including a day with no routine yet. Cardio, warm-up, and stretch pass false. */
    requiresGym: Boolean = routine != null,
    initialGymId: String? = null,
    catalog: List<Exercise> = emptyList(),
    onLineupSwaps: (Map<String, String>) -> Unit = {},
) {
    if (routine == null) {
        val gymReady = !requiresGym || pickedGymId != null
        ConfirmActionDialog(
            title = title, body = body, confirmLabel = confirmLabel, onConfirm = onConfirm,
            onDismiss = onDismiss,
            confirmEnabled = confirmEnabled && gymReady,
            dismissEnabled = dismissEnabled,
            canDismiss = canDismiss,
            canConfirm = { canConfirm() && gymReady },
            contextContent = {
                contextContent()
                if (requiresGym) {
                    GymPickerList(
                        gyms = gyms.filterNot { it.archived },
                        visits = gymVisits,
                        selectedId = pickedGymId,
                        onPick = onPickGym,
                    )
                }
            },
            actionKey = actionKey,
        )
        return
    }
    var weights by remember(routine.id, pickedGymId) { mutableStateOf<PreviewWeights?>(null) }
    var showGymSheet by remember { mutableStateOf(false) }
    val catalogById = remember(catalog, routine.id) {
        (catalog + routine.exercises.map { it.exercise }).associateBy { it.id }
    }
    var lineup by remember(routine.id, pickedGymId, catalogById) {
        mutableStateOf(
            pickedGymId?.let {
                WalkInLineup.fromRoutine(routine, it, catalogById, estimatedSessionMinutes(routine))
            },
        )
    }
    val pickedGym = gyms.firstOrNull { it.id == pickedGymId }
    LaunchedEffect(initialGymId) {
        if (pickedGymId == null && initialGymId != null) onPickGym(initialGymId)
    }
    LaunchedEffect(routine.id, pickedGymId) {
        weights = if (pickedGymId != null) loadWeights(routine, pickedGymId) else null
        lineup = pickedGymId?.let {
            WalkInLineup.fromRoutine(routine, it, catalogById, estimatedSessionMinutes(routine))
        }
        onLineupSwaps(emptyMap())
    }
    val built = WorkoutPreview.build(
        title = routine.name,
        routine = routine,
        minutes = estimatedSessionMinutes(routine),
        lastWeightKg = weights?.lastKg,
        unit = unit,
        suggestedWeightKg = weights?.suggestedKg.orEmpty(),
        otherGymHint = weights?.otherGymHint.orEmpty(),
    )
    val model = built.copy(
        lifts = built.lifts.mapIndexed { index, lift ->
            val walk = lineup?.lifts?.getOrNull(index) ?: return@mapIndexed lift
            lift.copy(
                name = walk.name,
                exerciseId = walk.exerciseId,
                imageKey = walk.imageKey,
                equipmentLabel = walk.equipmentLabel,
                stationBadge = walk.stationBadge,
                swapToName = walk.swapToName,
                swapped = walk.exerciseId != walk.originalExerciseId,
            )
        },
    )
    val leave = { if (canDismiss()) onDismiss() }
    val edit = {
        if (canDismiss()) {
            onDismiss()
            onEditRoutine(routine.id)
        }
    }
    val gymReady = pickedGymId != null
    CompositionLocalProvider(LocalExerciseGymId provides pickedGymId) {
    WorkoutPreviewScreen(
        model = model,
        unit = unit,
        onBegin = { if (canConfirm() && gymReady) onConfirm() },
        onBack = leave,
        backEnabled = dismissEnabled,
        onReorder = edit,
        onAddLift = edit,
        beginState = when {
            pending -> ActionState.Loading
            !confirmEnabled || !gymReady -> ActionState.Disabled
            else -> ActionState.Enabled
        },
        beginLabel = when {
            labelOverridden -> confirmLabel
            pickedGym != null -> stringResource(R.string.preview_begin_at, pickedGym.shortName) + " · Go to first lift"
            else -> "Go to first lift"
        },
        onSwap = { exerciseId ->
            val gymId = pickedGymId
            val next = if (gymId != null) lineup?.swap(exerciseId, catalogById, gymId) else null
            if (next != null) {
                lineup = next
                onLineupSwaps(next.sessionSwaps())
            }
        },
        onUndoSwap = { exerciseId ->
            val gymId = pickedGymId
            val current = lineup
            val original = current?.lifts?.firstOrNull { it.exerciseId == exerciseId }?.originalExerciseId
            if (gymId != null && current != null && original != null) {
                val next = current.undo(original, catalogById, gymId)
                lineup = next
                onLineupSwaps(next.sessionSwaps())
            }
        },
        contextContent = {
            contextContent()
            if (pickedGym == null) {
                GymPickerList(
                    gyms = gyms.filterNot { it.archived },
                    visits = gymVisits,
                    selectedId = null,
                    onPick = onPickGym,
                )
            }
        },
        actionKey = actionKey,
        gymShortName = pickedGym?.shortName,
        onChangeGym = { showGymSheet = true },
    )
    GymPickSheet(
        visible = showGymSheet,
        mode = GymPickMode.SELECT_ONLY,
        title = title,
        caption = null,
        gyms = gyms.filterNot { it.archived },
        visits = gymVisits,
        selectedId = pickedGymId,
        pendingGymId = null,
        loading = false,
        error = null,
        onRetry = {},
        onPick = { id ->
            showGymSheet = false
            onPickGym(id)
        },
        onCancel = { showGymSheet = false },
    )
    }
}

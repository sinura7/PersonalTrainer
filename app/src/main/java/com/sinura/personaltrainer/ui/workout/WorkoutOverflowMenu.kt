package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.sinura.personaltrainer.domain.CurrentLiftCopy
import com.sinura.personaltrainer.domain.EndWorkoutCopy
import com.sinura.personaltrainer.domain.LogBarCopy
import com.sinura.personaltrainer.ui.components.InstrumentMenu
import com.sinura.personaltrainer.ui.components.InstrumentMenuItem
import com.sinura.personaltrainer.ui.components.OutlinedMarks
import com.sinura.personaltrainer.ui.components.TemperIcons
import com.sinura.personaltrainer.ui.theme.Danger
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/** No lift selected: Finish (when allowed) and Discard (empty session, P-6) live in one overflow. */
@Composable
internal fun SessionOverflowMenu(
    showDiscardWorkout: Boolean,
    onDiscardWorkout: () -> Unit,
    canFinish: Boolean = false,
    onFinish: () -> Unit = {},
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier
                .size(Metrics.touchMin)
                .testTag(WorkoutTestTags.LIFT_OPTIONS),
        ) {
            Icon(OutlinedMarks.MoreVert, contentDescription = "Workout options")
        }
        InstrumentMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (canFinish) {
                InstrumentMenuItem(
                    spokenLabel = LogBarCopy.FINISH_WORKOUT,
                    leadingIcon = TemperIcons.Check,
                    onClick = {
                        menuOpen = false
                        onFinish()
                    },
                    modifier = Modifier.testTag(WorkoutTestTags.FINISH),
                )
            }
            if (showDiscardWorkout) {
                InstrumentMenuItem(
                    spokenLabel = EndWorkoutCopy.HEADER_DISCARD,
                    leadingIcon = TemperIcons.Delete,
                    iconTint = Danger,
                    onClick = {
                        menuOpen = false
                        onDiscardWorkout()
                    },
                    text = {
                        Text(
                            EndWorkoutCopy.HEADER_DISCARD,
                            style = InstrumentType.bodyStrong,
                            color = Danger,
                        )
                    },
                )
            }
        }
    }
}

/**
 * The session's secondary actions, behind one ⋮ in the header.
 *
 * Packet G: every row stays visible. Skip parks the lift and moves on without deleting;
 * Swap and Remove on a logged lift are disabled with the reason, never silently gone —
 * the lift is part of what happened, and vanishing the control would read as permission.
 */
@Composable
internal fun LiftOverflowMenu(
    liftId: String,
    canEdit: Boolean,
    onSwap: () -> Unit,
    onSwitch: () -> Unit,
    onSetOptions: (() -> Unit)? = null,
    onNotes: (() -> Unit)? = null,
    enabled: Boolean = true,
    showDiscardWorkout: Boolean = false,
    onDiscardWorkout: () -> Unit = {},
    canFinish: Boolean = false,
    onFinish: () -> Unit = {},
    onGuide: (() -> Unit)? = null,
    onChangeGym: (() -> Unit)? = null,
) {
    var menuOpen by rememberSaveable(liftId) { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) menuOpen = false }
    Box {
        IconButton(
            enabled = enabled,
            onClick = { menuOpen = true },
            modifier = Modifier
                .size(Metrics.touchMin)
                .testTag(WorkoutTestTags.LIFT_OPTIONS),
        ) {
            Icon(
                TemperIcons.More,
                contentDescription = "Workout options",
                tint = TextSecondary,
            )
        }
        InstrumentMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            InstrumentMenuItem(
                spokenLabel = CurrentLiftCopy.SWAP,
                leadingIcon = OutlinedMarks.PlaylistAdd,
                enabled = canEdit,
                onClick = {
                    menuOpen = false
                    onSwap()
                },
                text = {
                    Column {
                        Text(CurrentLiftCopy.SWAP, style = InstrumentType.bodyStrong, color = TextPrimary)
                        if (!canEdit) {
                            Text(CurrentLiftCopy.EDIT_BLOCKED_REASON, style = InstrumentType.caption, color = TextSecondary)
                        }
                    }
                },
            )
            onGuide?.let { open ->
                InstrumentMenuItem(
                    spokenLabel = "Workout guide",
                    leadingIcon = TemperIcons.Body,
                    onClick = { menuOpen = false; open() },
                    modifier = Modifier.testTag(WorkoutGuideTags.TOGGLE),
                )
            }
            InstrumentMenuItem(
                spokenLabel = "Switch exercise",
                leadingIcon = TemperIcons.ChevronDown,
                onClick = { menuOpen = false; onSwitch() },
            )
            InstrumentMenuItem(
                spokenLabel = "Set options",
                leadingIcon = TemperIcons.Edit,
                onClick = { menuOpen = false; onSetOptions?.invoke() },
            )
            onNotes?.let { open ->
                InstrumentMenuItem(
                    spokenLabel = CurrentLiftCopy.SESSION_NOTES,
                    leadingIcon = TemperIcons.Log,
                    onClick = { menuOpen = false; open() },
                )
            }
            onChangeGym?.let { open ->
                InstrumentMenuItem(
                    spokenLabel = "Change gym",
                    leadingIcon = TemperIcons.Body,
                    onClick = { menuOpen = false; open() },
                )
            }
            if (canFinish) {
                InstrumentMenuItem(
                    spokenLabel = LogBarCopy.FINISH_WORKOUT,
                    leadingIcon = TemperIcons.Check,
                    onClick = {
                        menuOpen = false
                        onFinish()
                    },
                    modifier = Modifier.testTag(WorkoutTestTags.FINISH),
                )
            }
            if (showDiscardWorkout) {
                InstrumentMenuItem(
                    spokenLabel = EndWorkoutCopy.HEADER_DISCARD,
                    leadingIcon = TemperIcons.Delete,
                    iconTint = Danger,
                    onClick = {
                        menuOpen = false
                        onDiscardWorkout()
                    },
                    text = {
                        Text(
                            EndWorkoutCopy.HEADER_DISCARD,
                            style = InstrumentType.bodyStrong,
                            color = Danger,
                        )
                    },
                )
            }
        }
    }
}

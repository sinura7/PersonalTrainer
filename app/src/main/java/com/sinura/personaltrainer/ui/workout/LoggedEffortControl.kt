package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.RpeCopy
import com.sinura.personaltrainer.domain.SetLog
import com.sinura.personaltrainer.ui.components.EffortChips
import com.sinura.personaltrainer.ui.components.GymDialog
import com.sinura.personaltrainer.ui.components.QuietButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextSecondary

/** Quiet tap on the latest logged working set. Effort is never required to log. */
@Composable
internal fun LoggedEffortControl(
    set: SetLog,
    enabled: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = set.rpe?.let { "Effort $it" } ?: "Effort"
    TextButton(
        onClick = onOpen,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = Metrics.touchMin)
            .testTag(WorkoutTestTags.LOGGED_EFFORT)
            .semantics { contentDescription = if (set.rpe == null) "Add effort" else "Effort ${set.rpe}" },
    ) {
        Text(text = label, style = InstrumentType.caption, color = TextSecondary)
    }
}

@Composable
internal fun LoggedEffortDialog(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    GymDialog(
        title = RpeCopy.LABEL,
        body = "Optional. How hard did that set feel?",
        confirmLabel = "Done",
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        dismissLabel = null,
        contextContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                EffortChips(
                    selected = selected,
                    prefilled = null,
                    onSelect = { value ->
                        onSelect(if (selected == value) null else value)
                    },
                    showHeading = false,
                )
                if (selected != null) {
                    QuietButton(
                        text = RpeCopy.CLEAR,
                        onClick = { onSelect(null) },
                        modifier = Modifier.fillMaxWidth().testTag(WorkoutTestTags.RPE_CLEAR),
                    )
                }
            }
        },
    )
}

package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.sinura.personaltrainer.domain.RpeCopy
import com.sinura.personaltrainer.ui.components.EffortChips
import com.sinura.personaltrainer.ui.components.QuietButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/** Optional effort for a logged working set. Effort is never required to log. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoggedEffortDialog(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface3,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Metrics.gutter)
                .padding(bottom = Metrics.space7),
            verticalArrangement = Arrangement.spacedBy(Metrics.space3),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = RpeCopy.LABEL,
                    modifier = Modifier.weight(1f),
                    style = InstrumentType.title,
                    color = TextPrimary,
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = Metrics.touchMin),
                ) {
                    Text("Done", style = InstrumentType.bodyStrong, color = TextPrimary)
                }
            }
            Text(
                text = "Optional. How hard did that set feel?",
                style = InstrumentType.body,
                color = TextSecondary,
            )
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
    }
}

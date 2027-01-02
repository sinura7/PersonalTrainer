package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.sinura.personaltrainer.domain.RpeCopy
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/** Optional effort for a logged working set. The set is already saved before this opens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoggedEffortDialog(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Effort",
    detail: String = "Optional.",
) {
    var choice by remember(selected) { mutableIntStateOf(selected ?: 8) }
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
            verticalArrangement = Arrangement.spacedBy(Metrics.space4),
        ) {
            Text(title, style = InstrumentType.heroTitle, color = TextPrimary)
            Text(detail, style = InstrumentType.body, color = TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().testTag(WorkoutTestTags.RPE_TRACK),
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                RpeCopy.VALUES.forEach { value ->
                    val on = choice == value
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = Metrics.space9)
                            .clip(RoundedCornerShape(Radius.sm))
                            .background(if (on) TextPrimary else Surface2)
                            .border(Metrics.hairline, if (on) TextPrimary else Hairline, RoundedCornerShape(Radius.sm))
                            .clickable(role = Role.Button) { choice = value }
                            .testTag(WorkoutTestTags.rpeChoice(value)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            value.toString(),
                            style = InstrumentType.title,
                            color = if (on) Surface3 else TextPrimary,
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("6, easy", style = InstrumentType.caption, color = TextSecondary)
                Text("8, 2 reps left", style = InstrumentType.caption, color = TextSecondary)
                Text("10, max", style = InstrumentType.caption, color = TextSecondary)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Metrics.touchMin)
                        .clip(RoundedCornerShape(Radius.md))
                        .border(Metrics.hairline, Hairline, RoundedCornerShape(Radius.md))
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .testTag(WorkoutTestTags.RPE_CLEAR),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Skip", style = InstrumentType.bodyStrong, color = TextPrimary)
                }
                PrimaryGymButton(
                    text = "Save effort $choice",
                    onClick = {
                        onSelect(choice)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.4f).testTag(WorkoutTestTags.EFFORT_SAVE),
                    height = Metrics.touchMin,
                )
            }
        }
    }
}

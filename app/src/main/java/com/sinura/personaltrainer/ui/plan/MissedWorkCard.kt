package com.sinura.personaltrainer.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.MissedWorkCopy
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/**
 * One missed-work prompt (FND-017). Never guilt-repeats. Recurrence stays put;
 * the gym-floor copy never teaches that word. The banner stays slim so today's
 * planned row and its Start stay the dominant element. Keep the dates is quiet.
 * Move / Adapt / Skip sit behind Other choices.
 */
@Composable
fun MissedWorkCard(
    overdueCount: Int,
    onMoveRemaining: () -> Unit,
    onAdaptWeek: () -> Unit,
    onKeepDates: () -> Unit,
    onSkipMissed: () -> Unit,
    mutationEnabled: Boolean = true,
) {
    var otherChoices by rememberSaveable { mutableStateOf(false) }
    GymCard(contentPadding = Metrics.space3) {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(
                    MissedWorkCopy.BANNER,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = MissedWorkCopy.body(overdueCount) },
                    style = InstrumentType.body,
                    color = TextPrimary,
                )
                TextButton(
                    onClick = onKeepDates,
                    enabled = mutationEnabled,
                    modifier = Modifier
                        .heightIn(min = Metrics.touchMin)
                        .testTag(MissedWorkTags.KEEP),
                ) {
                    Text(
                        MissedWorkCopy.KEEP,
                        style = InstrumentType.bodyStrong,
                        color = TextSecondary,
                    )
                }
            }
            TextButton(
                onClick = { otherChoices = !otherChoices },
                modifier = Modifier
                    .heightIn(min = Metrics.touchMin)
                    .testTag(MissedWorkTags.OTHER),
            ) {
                Text(
                    MissedWorkCopy.OTHER,
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
            if (otherChoices) {
                SecondaryGymButton(
                    text = MissedWorkCopy.MOVE,
                    onClick = onMoveRemaining,
                    enabled = mutationEnabled,
                    modifier = Modifier.testTag(MissedWorkTags.MOVE),
                )
                SecondaryGymButton(
                    text = MissedWorkCopy.ADAPT,
                    onClick = onAdaptWeek,
                    enabled = mutationEnabled,
                )
                SecondaryGymButton(
                    text = MissedWorkCopy.SKIP,
                    onClick = onSkipMissed,
                    enabled = mutationEnabled,
                )
            }
        }
    }
}

object MissedWorkTags {
    const val KEEP = "missed-work-keep"
    const val OTHER = "missed-work-other"
    internal const val MOVE = "missed-work-move"
}

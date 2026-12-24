package com.sinura.personaltrainer.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.GymSubstitution
import com.sinura.personaltrainer.domain.ProgramCopy
import com.sinura.personaltrainer.domain.ProgramMissedWork
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.theme.VoltDim

private val WEEK_OF_TWELVE = Regex("""Week (\d+) of 12""")

internal fun programWeekNumber(weekLine: String): Int? =
    WEEK_OF_TWELVE.find(weekLine)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 12)

@Composable
private fun PlanSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = InstrumentType.caption,
        color = TextSecondary,
    )
}

@Composable
internal fun ProgramReviewCard(
    programName: String,
    gymName: String,
    sessionLive: Boolean,
    substitutions: List<GymSubstitution.Swap>,
    mutationEnabled: Boolean,
    onAccept: () -> Unit,
    onKeepCurrent: () -> Unit,
) {
    GymCard {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
            PlanSectionLabel(ProgramCopy.NEW_FROM_CHAT)
            Text(programName, style = InstrumentType.title, color = TextPrimary)
            Text(
                ProgramCopy.ACTIVE_STAYS,
                style = InstrumentType.body,
                color = TextSecondary,
            )
            Text(gymName, style = InstrumentType.caption, color = TextSecondary)
            substitutions.take(3).forEach { swap ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                ) {
                    Text(
                        ProgramCopy.swapLine(swap.fromName, swap.toName),
                        style = InstrumentType.caption,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        ProgramCopy.gymChip(swap.gymId),
                        style = InstrumentType.caption,
                        color = TextPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(Surface3)
                            .padding(horizontal = Metrics.space2, vertical = Metrics.space1)
                            .testTag(PlanTags.PROGRAM_SWAP_CHIP),
                    )
                }
            }
            if (sessionLive) {
                Text(
                    ProgramCopy.LIVE_SESSION_BLOCKS,
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
            PrimaryGymButton(
                text = ProgramCopy.ACCEPT,
                onClick = onAccept,
                enabled = mutationEnabled && !sessionLive,
                modifier = Modifier.testTag(PlanTags.PROGRAM_ACCEPT),
            )
            SecondaryGymButton(
                text = ProgramCopy.KEEP_CURRENT,
                onClick = onKeepCurrent,
                enabled = mutationEnabled,
                modifier = Modifier.testTag(PlanTags.PROGRAM_KEEP),
            )
        }
    }
}

@Composable
internal fun ProgramWeekCard(
    weekLine: String,
    gymName: String?,
    onBuild: (() -> Unit)?,
) {
    val week = programWeekNumber(weekLine)
    GymCard {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
            PlanSectionLabel("Program")
            Text(weekLine, style = InstrumentType.body, color = TextPrimary)
            if (week != null) {
                ProgramWeekStrip(currentWeek = week)
            }
            gymName?.let {
                Text(it, style = InstrumentType.caption, color = TextSecondary)
            }
            if (onBuild != null) {
                SecondaryGymButton(
                    text = ProgramCopy.BUILD_KINOBODY,
                    onClick = onBuild,
                    modifier = Modifier.testTag(PlanTags.PROGRAM_BUILD),
                )
            }
        }
    }
}

@Composable
internal fun ProgramWeekStrip(currentWeek: Int) {
    val week = currentWeek.coerceIn(1, 12)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PlanTags.PROGRAM_WEEK_STRIP)
            .semantics { contentDescription = "Week $week of 12" },
        horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(12) { index ->
            val segmentWeek = index + 1
            val shape = RoundedCornerShape(Radius.xs)
            val fill = when {
                segmentWeek < week -> VoltDim
                segmentWeek == week -> Volt
                else -> Surface3
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Metrics.space1)
                    .clip(shape)
                    .background(fill)
                    .then(
                        if (segmentWeek > week) {
                            Modifier.border(Metrics.hairline, Hairline, shape)
                        } else {
                            Modifier
                        },
                    )
                    .testTag(PlanTags.programWeekSegment(segmentWeek)),
            )
        }
    }
}

@Composable
internal fun ProgramMissedCard(
    overdueCount: Int,
    warning: String?,
    mutationEnabled: Boolean,
    onSlide: () -> Unit,
    onSwap: () -> Unit,
    onSkip: () -> Unit,
) {
    GymCard {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
            PlanSectionLabel("Missed program day")
            Text(
                if (overdueCount == 1) {
                    "One planned program session was not done."
                } else {
                    "$overdueCount planned program sessions were not done."
                },
                style = InstrumentType.body,
                color = TextPrimary,
            )
            Text(
                ProgramCopy.MICRO_NOT_MISSED,
                style = InstrumentType.caption,
                color = TextSecondary,
            )
            warning?.let {
                Text(it, style = InstrumentType.caption, color = TextSecondary)
            }
            PrimaryGymButton(
                text = ProgramCopy.SLIDE,
                onClick = onSlide,
                enabled = mutationEnabled,
                modifier = Modifier.testTag(PlanTags.PROGRAM_SLIDE),
            )
            SecondaryGymButton(
                text = ProgramCopy.SWAP,
                onClick = onSwap,
                enabled = mutationEnabled,
                modifier = Modifier.testTag(PlanTags.PROGRAM_SWAP),
            )
            SecondaryGymButton(
                text = ProgramCopy.SKIP,
                onClick = onSkip,
                enabled = mutationEnabled,
                modifier = Modifier.testTag(PlanTags.PROGRAM_SKIP),
            )
        }
    }
}

internal fun missedChoiceLabel(choice: ProgramMissedWork.ProgramMissChoice): String =
    when (choice) {
        ProgramMissedWork.ProgramMissChoice.SLIDE -> ProgramCopy.SLIDE
        ProgramMissedWork.ProgramMissChoice.SWAP -> ProgramCopy.SWAP
        ProgramMissedWork.ProgramMissChoice.SKIP -> ProgramCopy.SKIP
    }

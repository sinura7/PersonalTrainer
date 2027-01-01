package com.sinura.personaltrainer.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

/**
 * One missed-work prompt (FND-017). Never guilt-repeats. Recurrence stays put;
 * the gym-floor copy never teaches that word. The banner is one 48 dp row so
 * today's planned row and its Start stay the dominant element. Keep dates is
 * quiet. Move / Adapt / Skip, and any leftover sessions, sit in the sheet
 * opened by tapping the row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissedWorkCard(
    overdueCount: Int,
    onMoveRemaining: () -> Unit,
    onAdaptWeek: () -> Unit,
    onKeepDates: () -> Unit,
    onSkipMissed: () -> Unit,
    mutationEnabled: Boolean = true,
    sheetExtra: @Composable (closeSheet: () -> Unit) -> Unit = {},
    showBanner: Boolean = true,
    requestedOpen: Boolean = false,
    onRequestedOpenConsumed: () -> Unit = {},
    onChoicesClosed: () -> Unit = {},
) {
    var otherChoices by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(requestedOpen) {
        if (requestedOpen) {
            otherChoices = true
            onRequestedOpenConsumed()
        }
    }
    val banner = MissedWorkCopy.banner(overdueCount)
    if (showBanner) Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Metrics.touchMin)
            .clickable { otherChoices = true }
            .testTag(MissedWorkTags.OTHER)
            .semantics {
                contentDescription = "$banner. ${MissedWorkCopy.OTHER}"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text(
            banner,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = MissedWorkCopy.body(overdueCount) },
            style = InstrumentType.body,
            color = TextSecondary,
        )
        TextButton(
            onClick = onKeepDates,
            enabled = mutationEnabled,
            contentPadding = PaddingValues(horizontal = Metrics.space2, vertical = Metrics.space1),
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
    if (otherChoices) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                otherChoices = false
                onChoicesClosed()
            },
            sheetState = sheet,
            containerColor = Surface3,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Metrics.gutter)
                    .padding(bottom = Metrics.space5)
                    .testTag(MissedWorkTags.SHEET),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(MissedWorkCopy.OTHER, style = InstrumentType.title, color = TextPrimary)
                Text(MissedWorkCopy.CAPTION, style = InstrumentType.caption, color = TextSecondary)
                SecondaryGymButton(
                    text = MissedWorkCopy.KEEP,
                    onClick = {
                        otherChoices = false
                        onChoicesClosed()
                        onKeepDates()
                    },
                    enabled = mutationEnabled,
                    modifier = Modifier.testTag(MissedWorkTags.KEEP),
                )
                SecondaryGymButton(
                    text = MissedWorkCopy.MOVE,
                    onClick = {
                        otherChoices = false
                        onChoicesClosed()
                        onMoveRemaining()
                    },
                    enabled = mutationEnabled,
                    modifier = Modifier.testTag(MissedWorkTags.MOVE),
                )
                SecondaryGymButton(
                    text = MissedWorkCopy.ADAPT,
                    onClick = {
                        otherChoices = false
                        onChoicesClosed()
                        onAdaptWeek()
                    },
                    enabled = mutationEnabled,
                )
                SecondaryGymButton(
                    text = MissedWorkCopy.SKIP,
                    onClick = {
                        otherChoices = false
                        onChoicesClosed()
                        onSkipMissed()
                    },
                    enabled = mutationEnabled,
                )
                sheetExtra {
                    otherChoices = false
                    onChoicesClosed()
                }
            }
        }
    }
}

object MissedWorkTags {
    const val KEEP = "missed-work-keep"
    const val OTHER = "missed-work-other"
    const val MOVE = "missed-work-move"
    const val SHEET = "missed-work-choices"
}

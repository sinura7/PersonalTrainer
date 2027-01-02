package com.sinura.personaltrainer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.theme.VoltContainer

enum class SetPillState {
    Done,
    Now,
    Next,
    WarmUp,
    Extra,
    Selected,
}

@Composable
fun SetPill(
    state: SetPillState,
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    effortLabel: String? = null,
    onEffortClick: (() -> Unit)? = null,
    effortEnabled: Boolean = true,
    effortTestTag: String? = null,
    effortContentDescription: String? = null,
) {
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val labelsOnly = fontScale >= 1.3f
    val shape = RoundedCornerShape(Radius.xs)
    val borderColor = when (state) {
        SetPillState.Done -> Color.Transparent
        SetPillState.Now -> TextPrimary
        SetPillState.Next -> Color.Transparent
        SetPillState.WarmUp -> Color.Transparent
        SetPillState.Extra -> TextTertiary
        SetPillState.Selected -> Volt
    }
    val borderWidth = when (state) {
        SetPillState.Done -> 0.dp
        SetPillState.Now -> Metrics.emphasisBorder
        SetPillState.Next -> 0.dp
        SetPillState.WarmUp -> 0.dp
        SetPillState.Extra -> Metrics.hairline
        SetPillState.Selected -> Metrics.emphasisBorder
    }
    val background = when (state) {
        SetPillState.Done -> VoltContainer
        SetPillState.Now -> Surface2
        SetPillState.Next -> Surface2
        SetPillState.WarmUp -> Surface2
        SetPillState.Extra -> Surface2
        SetPillState.Selected -> Surface2
    }
    val labelColor = when (state) {
        SetPillState.Done -> Volt
        SetPillState.Now -> TextPrimary
        SetPillState.Next -> TextSecondary
        SetPillState.WarmUp -> TextTertiary
        SetPillState.Extra -> TextPrimary
        SetPillState.Selected -> TextPrimary
    }
    val valueColor = when (state) {
        SetPillState.Done -> Volt
        SetPillState.Now -> TextPrimary
        SetPillState.Next -> TextPrimary
        SetPillState.WarmUp -> TextPrimary
        SetPillState.Extra -> TextPrimary
        SetPillState.Selected -> TextPrimary
    }
    val effortTap = onEffortClick
    val effortText = effortLabel
    val showEffort = effortTap != null && !effortText.isNullOrBlank()
    Row(
        modifier = Modifier
            .widthIn(min = Metrics.touchMin + Metrics.space1)
            .heightIn(min = Metrics.touchMin)
            .clip(shape)
            .then(
                if (state == SetPillState.Extra) {
                    Modifier.border(
                        width = borderWidth,
                        color = borderColor,
                        shape = shape,
                    )
                } else {
                    Modifier
                        .background(background)
                        .border(borderWidth, borderColor, shape)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = modifier
                .heightIn(min = Metrics.touchMin)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = Metrics.space2, vertical = Metrics.space1)
                .semantics {
                    this.contentDescription = contentDescription ?: buildString {
                        append(label)
                        if (!value.isNullOrBlank()) append(" $value")
                    }
                },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = InstrumentType.kicker,
                color = labelColor,
                maxLines = 1,
            )
            if (!labelsOnly && !value.isNullOrBlank()) {
                Text(
                    text = value,
                    style = InstrumentType.numeralSm,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
        if (showEffort) {
            Text(
                text = checkNotNull(effortText),
                style = InstrumentType.caption,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier
                    .widthIn(min = Metrics.touchMin)
                    .heightIn(min = Metrics.touchMin)
                    .clickable(enabled = effortEnabled, onClick = checkNotNull(effortTap))
                    .padding(horizontal = Metrics.space2, vertical = Metrics.space1)
                    .then(if (effortTestTag != null) Modifier.testTag(effortTestTag) else Modifier)
                    .semantics {
                        this.contentDescription = effortContentDescription ?: effortText.orEmpty()
                    },
            )
        }
    }
}

@Composable
fun SetPillRow(
    pills: List<SetPillModel>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Metrics.gutter),
) {
    // Effort on each chip makes the row wider than a phone. Anchor the row on
    // the newest chip so the set just logged, and Add effort, stay on screen.
    val newestFirst = pills.asReversed()
    LazyRow(
        reverseLayout = true,
        modifier = modifier.testTag("workout-set-pill-row"),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        items(newestFirst, key = { pill -> pill.key }) { pill ->
            SetPill(
                state = pill.state,
                label = pill.label,
                value = pill.value,
                onClick = pill.onClick,
                enabled = pill.enabled,
                contentDescription = pill.contentDescription,
                effortLabel = pill.effortLabel,
                onEffortClick = pill.onEffortClick,
                effortEnabled = pill.effortEnabled,
                effortTestTag = pill.effortTestTag,
                effortContentDescription = pill.effortContentDescription,
                modifier = Modifier.testTag(pill.testTag),
            )
        }
    }
}

data class SetPillModel(
    val key: String,
    val state: SetPillState,
    val label: String,
    val value: String?,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val testTag: String = "workout-set-pill-$key",
    val contentDescription: String? = null,
    val effortLabel: String? = null,
    val onEffortClick: (() -> Unit)? = null,
    val effortEnabled: Boolean = true,
    val effortTestTag: String? = null,
    val effortContentDescription: String? = null,
)

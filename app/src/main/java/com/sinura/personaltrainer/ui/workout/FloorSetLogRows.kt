package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.ui.components.TemperIcons
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt

@Composable
fun FloorSetLogRows(
    plannedSets: Int,
    loggedSets: Int,
    targetLabel: String,
    onLogCurrent: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    rptDropPercents: List<Int> = emptyList(),
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        repeat(plannedSets.coerceAtLeast(1)) { index ->
            val logged = index < loggedSets
            val current = index == loggedSets
            val drop = rptDropPercents.getOrNull(index)
            val label = when {
                drop != null && index == 0 -> "Top set · $targetLabel"
                drop != null -> "Drop $drop% · $targetLabel"
                else -> "Set ${index + 1} · $targetLabel"
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Metrics.touchMin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    style = InstrumentType.body,
                    color = if (logged) TextSecondary else TextPrimary,
                )
                IconButton(
                    onClick = onLogCurrent,
                    enabled = enabled && current,
                    modifier = Modifier
                        .size(Metrics.touchMin)
                        .then(if (current) Modifier.testTag(WorkoutTestTags.SET_CHECK) else Modifier)
                        .semantics { contentDescription = if (logged) "Logged" else "Log set ${index + 1}" },
                ) {
                    Icon(
                        TemperIcons.Check,
                        contentDescription = null,
                        tint = if (logged || current) Volt else TextSecondary,
                    )
                }
            }
        }
    }
}

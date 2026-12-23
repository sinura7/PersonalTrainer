package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.WorkoutGuideCatalog
import com.sinura.personaltrainer.ui.components.QuietButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

object WorkoutGuideTags {
    const val TOGGLE = "workout-guide-toggle"
    const val DRAWER = "workout-guide-drawer"
}

@Composable
fun WorkoutGuideDrawer(
    exercise: Exercise,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val guide = WorkoutGuideCatalog.guideFor(exercise)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        QuietButton(
            text = if (expanded) "Hide workout guide" else "Show workout guide",
            onClick = onToggle,
            modifier = Modifier
                .heightIn(min = Metrics.touchMin)
                .testTag(WorkoutGuideTags.TOGGLE),
        )
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(WorkoutGuideTags.DRAWER)
                    .padding(bottom = Metrics.space2),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text("Setup", style = InstrumentType.caption, color = TextSecondary)
                Text(guide.setup, style = InstrumentType.body, color = TextPrimary)
                Text("Form cues", style = InstrumentType.caption, color = TextSecondary)
                guide.cues.forEachIndexed { index, cue ->
                    Text("${index + 1}. $cue", style = InstrumentType.body, color = TextPrimary)
                }
                Text("Tempo and breathing", style = InstrumentType.caption, color = TextSecondary)
                Text(guide.tempo, style = InstrumentType.body, color = TextPrimary)
            }
        }
    }
}

package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.WorkoutGuideCatalog
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.SectionEdge
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

object WorkoutGuideTags {
    const val TOGGLE = "workout-guide-toggle"
    const val DRAWER = "workout-guide-drawer"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutGuideDrawer(
    exercise: Exercise,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val guide = WorkoutGuideCatalog.guideFor(exercise)
    GymCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(WorkoutGuideTags.TOGGLE),
        onClick = onToggle,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CatalogStillThumb(
                imageKey = exercise.imageKey,
                size = ThumbSize.row,
                exerciseId = exercise.id,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                Text("Workout guide", style = InstrumentType.bodyStrong, color = TextPrimary)
                Text("Setup, form cues, tempo", style = InstrumentType.caption, color = TextSecondary)
            }
            Text(
                if (expanded) "Hide" else "Show",
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
    }
    if (expanded) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetShape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)
        ModalBottomSheet(
            onDismissRequest = onToggle,
            sheetState = sheetState,
            containerColor = Surface3,
            tonalElevation = 0.dp,
            shape = sheetShape,
            modifier = Modifier.testTag(WorkoutGuideTags.DRAWER),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(Metrics.hairline, SectionEdge, sheetShape)
                    .clip(sheetShape)
                    .padding(horizontal = Metrics.gutter)
                    .padding(bottom = Metrics.space7),
                verticalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatalogStillThumb(
                        imageKey = exercise.imageKey,
                        size = ThumbSize.header,
                        exerciseId = exercise.id,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                        Text("Workout guide", style = InstrumentType.caption, color = TextSecondary)
                        Text(exercise.name, style = InstrumentType.heroTitle, color = TextPrimary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Setup", style = InstrumentType.caption, color = TextSecondary)
                    Text(guide.setup, style = InstrumentType.body, color = TextPrimary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Form cues", style = InstrumentType.caption, color = TextSecondary)
                    guide.cues.forEachIndexed { index, cue ->
                        Text("${index + 1}. $cue", style = InstrumentType.body, color = TextPrimary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Tempo and breathing", style = InstrumentType.caption, color = TextSecondary)
                    Text(guide.tempo, style = InstrumentType.body, color = TextPrimary)
                }
                GhostButton(label = "Hide workout guide", onClick = onToggle)
            }
        }
    }
}

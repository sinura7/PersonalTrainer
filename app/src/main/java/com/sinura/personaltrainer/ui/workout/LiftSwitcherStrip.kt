package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.SessionExercise
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.ui.components.InstrumentChip
import com.sinura.personaltrainer.ui.theme.Metrics

object LiftSwitcherStripTags {
    const val STRIP = "workout-lift-switcher-strip"
    fun chip(exerciseId: String) = "workout-lift-chip-$exerciseId"
}

@Composable
fun LiftSwitcherStrip(
    lifts: List<SessionExercise>,
    selectedId: String?,
    loggedByExercise: Map<String, Int>,
    sessionLoggedSets: Int,
    sessionPlannedSets: Int,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag(LiftSwitcherStripTags.STRIP)
            .semantics { contentDescription = "$sessionLoggedSets of $sessionPlannedSets sets logged" },
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lifts.forEachIndexed { index, lift ->
            val short = WalkInLineup.shortName(lift.exercise.name)
            val logged = loggedByExercise[lift.exercise.id] ?: 0
            InstrumentChip(
                label = "${index + 1} $short $logged/${lift.targetSets}",
                selected = lift.exercise.id == selectedId,
                onClick = { onSelect(lift.exercise.id) },
                modifier = Modifier.testTag(LiftSwitcherStripTags.chip(lift.exercise.id)),
                accentSelected = false,
            )
        }
    }
}

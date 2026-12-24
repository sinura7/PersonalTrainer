package com.sinura.personaltrainer.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.WalkInLift
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.InstrumentChip
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryButton
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary

object WalkInTags {
    const val GYM_PILLS = "home-walkin-gym-pills"
    const val HERO = "home-walkin-hero"
    const val STRIP = "home-walkin-strip"
    const val START = "home-walkin-start"
    fun gymPill(gymId: String) = "home-walkin-gym-$gymId"
    fun stripLift(exerciseId: String) = "home-walkin-lift-$exerciseId"
}

@Composable
fun WalkInGymPills(
    gyms: List<Gym>,
    selectedId: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = gyms.filter { !it.archived }.sortedBy { it.sortOrder }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag(WalkInTags.GYM_PILLS),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        owner.forEach { gym ->
            val selected = gym.id == selectedId
            val label = GymDisplay.name(gym.id, gym.name)
            InstrumentChip(
                label = label,
                selected = selected,
                onClick = { onPick(gym.id) },
                modifier = Modifier
                    .testTag(WalkInTags.gymPill(gym.id))
                    .semantics { contentDescription = label },
            )
        }
    }
}

@Composable
fun WalkInHeroCard(
    title: String,
    phaseLabel: String?,
    lineup: WalkInLineup,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GymCard(modifier = modifier.testTag(WalkInTags.HERO)) {
        Kicker(text = "Today's workout", asHeading = false)
        Text(title, style = InstrumentType.heroTitle, color = TextPrimary)
        phaseLabel?.let {
            Text(it, style = InstrumentType.caption, color = TextSecondary)
        }
        WalkInMovementStrip(lifts = lineup.lifts)
        Text(
            "${lineup.liftCount} lifts · ${lineup.totalSets} sets · about ${lineup.estimatedMinutes} min",
            style = InstrumentType.caption,
            color = TextSecondary,
        )
        PrimaryButton(
            label = "Start $title",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().testTag(WalkInTags.START),
        )
    }
}

@Composable
fun WalkInMovementStrip(
    lifts: List<WalkInLift>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag(WalkInTags.STRIP),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        lifts.forEach { lift ->
            Column(
                modifier = Modifier
                    .width(ThumbSize.picker)
                    .testTag(WalkInTags.stripLift(lift.exerciseId)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Metrics.space1),
            ) {
                CatalogStillThumb(
                    imageKey = lift.imageKey,
                    size = ThumbSize.header,
                    exerciseId = lift.exerciseId,
                )
                Text(
                    lift.shortName,
                    style = InstrumentType.caption,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

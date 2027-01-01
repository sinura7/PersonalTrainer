package com.sinura.personaltrainer.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.TodayFocusCopy
import com.sinura.personaltrainer.domain.TodayFocusHeroModel
import com.sinura.personaltrainer.domain.TodayFocusTile
import com.sinura.personaltrainer.domain.TodayRoutineRowModel
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.OutlinedMarks
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.HairlineStrong
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.MoveKitStudio
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt

object TodayFocusTags {
    const val HERO = "today-focus-hero"
    const val START = "today-focus-start"
    const val LOCATION = "today-focus-location"
    const val CHANGE = "today-focus-change"
    const val GYM_SHEET = "today-focus-gym-sheet"
    const val ROUTINES = "today-focus-routines"
    const val FOOTER = "today-focus-footer"
    const val REVIEW = "today-focus-review"
    const val NEXT_LIFT = "today-focus-next-lift"
    fun routine(slot: String): String = "today-focus-routine-$slot"
    fun gym(gymId: String): String = "today-focus-gym-$gymId"
}

@Composable
fun TodayFocusHero(
    model: TodayFocusHeroModel,
    gymName: String?,
    startEnabled: Boolean,
    onStart: () -> Unit,
    onChangeGym: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, HairlineStrong, shape)
            .padding(Metrics.space4)
            .testTag(TodayFocusTags.HERO),
        verticalArrangement = Arrangement.spacedBy(Metrics.space4),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(model.kicker, style = InstrumentType.caption, color = TextSecondary)
            Text(model.meta, style = InstrumentType.caption, color = TextSecondary)
        }
        Text(model.title, style = InstrumentType.heroTitle, color = TextPrimary)
        Text(model.body, style = InstrumentType.body, color = TextSecondary)
        if (model.stats.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space2), modifier = Modifier.fillMaxWidth()) {
                model.stats.forEach { (label, value) ->
                    StatTile(label = label, value = value, modifier = Modifier.weight(1f))
                }
            }
        }
        if (model.tiles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space2), modifier = Modifier.fillMaxWidth()) {
                model.tiles.forEach { tile ->
                    ExerciseTile(tile = tile, modifier = Modifier.weight(1f))
                }
            }
        }
        if (model.showLocation && gymName != null) {
            LocationRow(gymName = gymName, onChange = onChangeGym)
        }
        PrimaryGymButton(
            text = model.startLabel,
            onClick = onStart,
            enabled = startEnabled,
            modifier = Modifier.fillMaxWidth().testTag(TodayFocusTags.START),
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.sm)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Surface3)
            .border(Metrics.hairline, Hairline, shape)
            .padding(Metrics.space4),
        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
    ) {
        Text(label, style = InstrumentType.caption, color = TextSecondary)
        Text(value, style = InstrumentType.title, color = TextPrimary)
    }
}

@Composable
private fun ExerciseTile(tile: TodayFocusTile, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Metrics.space9 + Metrics.space8)
                .clip(RoundedCornerShape(Radius.sm))
                .background(MoveKitStudio),
            contentAlignment = Alignment.Center,
        ) {
            CatalogStillThumb(
                imageKey = tile.imageKey,
                exerciseId = tile.exerciseId,
                modifier = Modifier.fillMaxSize(),
                framed = false,
                fill = true,
                contentScale = ContentScale.Crop,
                trimLetterbox = true,
            )
        }
        Text(
            tile.caption,
            style = InstrumentType.caption,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun LocationRow(gymName: String, onChange: () -> Unit) {
    val shape = RoundedCornerShape(Radius.sm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .clip(shape)
            .border(Metrics.hairline, Hairline, shape)
            .clickable(role = Role.Button, onClick = onChange)
            .padding(horizontal = Metrics.space4)
            .testTag(TodayFocusTags.LOCATION),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Icon(OutlinedMarks.Place, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(Metrics.icon))
        Text(
            gymName,
            style = InstrumentType.body,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
        Text(
            TodayFocusCopy.CHANGE,
            style = InstrumentType.bodyStrong,
            color = TextSecondary,
            modifier = Modifier.testTag(TodayFocusTags.CHANGE),
        )
        Icon(OutlinedMarks.ExpandMore, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(Metrics.chevron))
    }
}

@Composable
fun TodayRoutineSection(
    heading: String,
    trailing: String,
    rows: List<TodayRoutineRowModel>,
    onOpen: (com.sinura.personaltrainer.domain.MicroRoutineSlot) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag(TodayFocusTags.ROUTINES),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(heading, style = InstrumentType.bodyStrong, color = TextSecondary)
            Text(trailing, style = InstrumentType.bodyStrong, color = TextSecondary)
        }
        rows.forEach { row ->
            TodayRoutineRow(row = row, onOpen = { onOpen(row.slot) })
        }
    }
}

@Composable
private fun TodayRoutineRow(row: TodayRoutineRowModel, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, Hairline, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(Metrics.space4)
            .alpha(if (row.done) 0.72f else 1f)
            .testTag(TodayFocusTags.routine(row.slot.name)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
    ) {
        Box(
            modifier = Modifier
                .size(Metrics.touchMin)
                .clip(RoundedCornerShape(Radius.sm))
                .background(MoveKitStudio),
        ) {
            CatalogStillThumb(
                imageKey = row.imageKey,
                exerciseId = row.exerciseId,
                modifier = Modifier.fillMaxSize(),
                framed = false,
                fill = true,
                contentScale = ContentScale.Crop,
                trimLetterbox = true,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
            Text(row.title, style = InstrumentType.bodyStrong, color = TextPrimary)
            Text(row.detail, style = InstrumentType.caption, color = TextSecondary)
        }
        if (row.done) {
            Box(
                modifier = Modifier.size(Metrics.space6).clip(Radius.full).border(Metrics.hairline, Volt, Radius.full),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", color = Volt, style = InstrumentType.bodyStrong)
            }
        } else {
            Icon(OutlinedMarks.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(Metrics.chevron))
        }
    }
}

@Composable
fun TodayNextLiftRow(label: String, onPlan: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .clip(shape)
            .border(Metrics.hairline, Hairline, shape)
            .clickable(role = Role.Button, onClick = onPlan)
            .padding(Metrics.space4)
            .testTag(TodayFocusTags.NEXT_LIFT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(TodayFocusCopy.NEXT_LIFTING_DAY, style = InstrumentType.caption, color = TextSecondary)
            Text(label, style = InstrumentType.body, color = TextPrimary)
        }
        Text(TodayFocusCopy.PLAN, style = InstrumentType.bodyStrong, color = TextSecondary)
    }
}

@Composable
fun TodayFocusFooter(
    earlierOpen: Int,
    otherLabel: String,
    onReview: () -> Unit,
    onOtherWorkout: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .testTag(TodayFocusTags.FOOTER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (earlierOpen > 0) {
            Text(
                TodayFocusCopy.earlierOpen(earlierOpen),
                style = InstrumentType.caption,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onReview)
                    .testTag(TodayFocusTags.REVIEW),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        Text(
            otherLabel,
            style = InstrumentType.bodyStrong,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onOtherWorkout)
                .padding(Metrics.space2)
                .testTag(HomeTags.START),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayGymSheet(
    visible: Boolean,
    gyms: List<Gym>,
    selectedId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Surface3) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Metrics.gutter)
                .padding(bottom = Metrics.space5)
                .testTag(TodayFocusTags.GYM_SHEET),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            Text(TodayFocusCopy.CHOOSE_GYM, style = InstrumentType.title, color = TextPrimary)
            gyms.filter { !it.archived }.sortedBy { it.sortOrder }.forEach { gym ->
                val label = GymDisplay.name(gym.id, gym.name)
                val selected = gym.id == selectedId
                Text(
                    label,
                    style = InstrumentType.bodyStrong,
                    color = if (selected) TextPrimary else TextSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Metrics.touchMin)
                        .clickable {
                            onPick(gym.id)
                            onDismiss()
                        }
                        .padding(vertical = Metrics.space3)
                        .testTag(TodayFocusTags.gym(gym.id)),
                )
            }
        }
    }
}


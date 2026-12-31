package com.sinura.personaltrainer.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineItem
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.domain.WorkoutGuideCatalog
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.PrimaryButton
import com.sinura.personaltrainer.ui.components.SecondaryButton
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt
import kotlinx.coroutines.delay

object MicroRoutineTags {
    const val BOARD = "home-micro-routines"
    const val MORNING = "home-micro-morning"
    const val EVENING = "home-micro-evening"
    const val SHEET = "home-micro-sheet"
    const val MARK_ALL = "home-micro-mark-all"
    const val STREAK = "home-micro-streak"
    const val FOCUSED = "home-micro-focused"
    const val START_TIMER = "home-micro-start-timer"
    const val MARK_DONE = "home-micro-mark-done"
    const val GUIDE = "home-micro-guide"
    const val ALL_STEPS = "home-micro-all-steps"
    const val CLOSE = "home-micro-close"
    fun itemTag(slot: MicroRoutineSlot, itemId: String): String = "home-micro-${slot.name}-$itemId"
}

@Composable
fun MicroRoutineCards(
    ui: MicroRoutineHomeUi,
    onOpenSlot: (MicroRoutineSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(MicroRoutineTags.BOARD),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text(
            ui.streakLabel,
            style = InstrumentType.caption,
            color = TextSecondary,
            modifier = Modifier.testTag(MicroRoutineTags.STREAK),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            SlotCard(
                slot = ui.morning,
                tag = MicroRoutineTags.MORNING,
                onOpen = { onOpenSlot(MicroRoutineSlot.MORNING) },
                modifier = Modifier.weight(1f),
            )
            SlotCard(
                slot = ui.evening,
                tag = MicroRoutineTags.EVENING,
                onOpen = { onOpenSlot(MicroRoutineSlot.EVENING) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SlotCard(
    slot: MicroRoutineSlotUi,
    tag: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, Hairline, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(Metrics.space2)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                slot.title,
                style = InstrumentType.bodyStrong,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (slot.complete) Phase1Copy.CHECKIN_DONE else "${slot.doneCount} of ${slot.items.size}",
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
        slot.items.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
            ) {
                rowItems.forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                    ) {
                        CatalogStillThumb(
                            imageKey = item.imageKey,
                            size = ThumbSize.row,
                            exerciseId = item.id,
                        )
                        Text(
                            item.shortName,
                            style = InstrumentType.roleTag,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(3 - rowItems.size) {
                    Column(modifier = Modifier.weight(1f)) {}
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicroRoutineCheckinSheet(
    slot: MicroRoutineSlotUi?,
    onToggle: (String) -> Unit,
    onMarkAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (slot == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var focusedId by remember(slot.slot) { mutableStateOf<String?>(null) }
    var timerRunning by remember(slot.slot) { mutableStateOf(false) }
    val focused = focusedItem(slot, focusedId)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface3,
        sheetState = sheetState,
        modifier = Modifier.testTag(MicroRoutineTags.SHEET),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Metrics.gutter)
                .padding(bottom = Metrics.space7),
            verticalArrangement = Arrangement.spacedBy(Metrics.space4),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                Text(
                    Phase1Copy.slotName(slot.slot),
                    style = InstrumentType.heroTitle,
                    color = TextPrimary,
                )
                Text(
                    Phase1Copy.slotProgress(slot.slot, slot.doneCount, slot.items.size),
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
            if (focused != null) {
                FocusedStepCard(
                    slot = slot,
                    item = focused,
                    timerRunning = timerRunning,
                    onTimerRunning = { timerRunning = it },
                    onComplete = {
                        onToggle(focused.id)
                        timerRunning = false
                        focusedId = nextIncompleteId(slot, focused.id)
                    },
                    onUndo = {
                        onToggle(focused.id)
                        timerRunning = false
                    },
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MicroRoutineTags.ALL_STEPS),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(Phase1Copy.ALL_STEPS, style = InstrumentType.bodyStrong, color = TextPrimary)
                Text(Phase1Copy.ALL_STEPS_HINT, style = InstrumentType.caption, color = TextSecondary)
                slot.items.forEach { item ->
                    StepRow(
                        slot = slot.slot,
                        item = item,
                        done = item.id in slot.completedIds,
                        viewing = item.id == focused?.id,
                        onFocus = {
                            focusedId = item.id
                            timerRunning = false
                        },
                    )
                }
            }
            SecondaryButton(
                label = Phase1Copy.MARK_ALL_DONE,
                onClick = onMarkAll,
                modifier = Modifier.testTag(MicroRoutineTags.MARK_ALL),
            )
            GhostButton(
                label = "Close",
                onClick = onDismiss,
                modifier = Modifier.testTag(MicroRoutineTags.CLOSE),
            )
        }
    }
}

@Composable
private fun FocusedStepCard(
    slot: MicroRoutineSlotUi,
    item: MicroRoutineItem,
    timerRunning: Boolean,
    onTimerRunning: (Boolean) -> Unit,
    onComplete: () -> Unit,
    onUndo: () -> Unit,
) {
    val done = item.id in slot.completedIds
    val index = slot.items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
    val guide = WorkoutGuideCatalog.dedicatedGuide(item.id)
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, Volt, shape)
            .padding(Metrics.cardPadding)
            .testTag(MicroRoutineTags.FOCUSED),
        verticalArrangement = Arrangement.spacedBy(Metrics.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatalogStillThumb(
            imageKey = item.imageKey,
            size = ThumbSize.guide,
            exerciseId = item.id,
            playPreview = true,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            Text(
                Phase1Copy.stepLabel(index, slot.items.size),
                style = InstrumentType.caption,
                color = TextSecondary,
            )
            Text(item.name, style = InstrumentType.title, color = TextPrimary)
            Text(
                MicroRoutineCatalog.timingLabel(item),
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
        if (guide != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MicroRoutineTags.GUIDE),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                Text(Phase1Copy.HOW_TO, style = InstrumentType.bodyStrong, color = TextPrimary)
                Text(guide.setup, style = InstrumentType.body, color = TextPrimary)
                guide.cues.forEachIndexed { cueIndex, cue ->
                    Text(
                        "${cueIndex + 1}. $cue",
                        style = InstrumentType.body,
                        color = TextPrimary,
                    )
                }
                Text(guide.tempo, style = InstrumentType.caption, color = TextSecondary)
            }
        }
        if (item.isHold && !done) {
            HoldCheckinClock(
                item = item,
                running = timerRunning,
                onRunningChange = onTimerRunning,
                onFinished = onComplete,
            )
        }
        if (item.isReps && !done) {
            Text(
                "Do the reps slowly, then mark done.",
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
        if (done) {
            SecondaryButton(
                label = Phase1Copy.UNDO,
                onClick = onUndo,
                modifier = Modifier.testTag(MicroRoutineTags.MARK_DONE),
            )
        } else {
            SecondaryButton(
                label = Phase1Copy.MARK_DONE,
                onClick = onComplete,
                modifier = Modifier.testTag(MicroRoutineTags.MARK_DONE),
            )
        }
    }
}

@Composable
private fun StepRow(
    slot: MicroRoutineSlot,
    item: MicroRoutineItem,
    done: Boolean,
    viewing: Boolean,
    onFocus: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.md)
    val border = if (viewing) Volt else Hairline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, border, shape)
            .clickable(role = Role.Button, onClick = onFocus)
            .padding(Metrics.space3)
            .testTag(MicroRoutineTags.itemTag(slot, item.id)),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatalogStillThumb(
            imageKey = item.imageKey,
            size = ThumbSize.row,
            exerciseId = item.id,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            Text(item.name, style = InstrumentType.bodyStrong, color = TextPrimary)
            Text(
                MicroRoutineCatalog.timingLabel(item),
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
        Text(
            when {
                done -> Phase1Copy.CHECKIN_DONE
                viewing -> Phase1Copy.VIEWING
                else -> MicroRoutineCatalog.listDurationLabel(item)
            },
            style = InstrumentType.caption,
            color = if (done || viewing) Volt else TextSecondary,
        )
    }
}

@Composable
private fun HoldCheckinClock(
    item: MicroRoutineItem,
    running: Boolean,
    onRunningChange: (Boolean) -> Unit,
    onFinished: () -> Unit,
) {
    val target = item.seconds ?: HoldWork.DEFAULT_SECONDS
    val sides = if (item.perSide) 2 else 1
    var leadIn by remember(item.id) { mutableIntStateOf(HoldWork.LEAD_IN_DEFAULT_SECONDS) }
    var remaining by remember(item.id) { mutableIntStateOf(target) }
    var sideIndex by remember(item.id) { mutableIntStateOf(0) }
    var awaitingSwitch by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, running, sideIndex, awaitingSwitch) {
        if (!running || awaitingSwitch) return@LaunchedEffect
        while (leadIn > 0) {
            delay(1_000)
            leadIn -= 1
        }
        while (remaining > 0) {
            delay(1_000)
            remaining -= 1
        }
        if (sideIndex + 1 < sides) {
            awaitingSwitch = true
            onRunningChange(false)
        } else {
            onFinished()
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        if (running || awaitingSwitch) {
            Text(
                clockCaption(
                    item = item,
                    running = running,
                    awaitingSwitch = awaitingSwitch,
                    leadIn = leadIn,
                    remaining = remaining,
                    sideIndex = sideIndex,
                    sides = sides,
                ),
                style = InstrumentType.body,
                color = TextPrimary,
            )
        }
        when {
            awaitingSwitch -> {
                PrimaryButton(
                    label = Phase1Copy.START_OTHER_SIDE,
                    onClick = {
                        sideIndex = 1
                        leadIn = HoldWork.LEAD_IN_DEFAULT_SECONDS
                        remaining = target
                        awaitingSwitch = false
                        onRunningChange(true)
                    },
                    modifier = Modifier.testTag(MicroRoutineTags.START_TIMER),
                )
            }
            !running -> {
                PrimaryButton(
                    label = MicroRoutineCatalog.startTimerLabel(item),
                    onClick = {
                        leadIn = HoldWork.LEAD_IN_DEFAULT_SECONDS
                        remaining = target
                        onRunningChange(true)
                    },
                    modifier = Modifier.testTag(MicroRoutineTags.START_TIMER),
                )
            }
        }
        if (running || awaitingSwitch) {
            GhostButton(label = Phase1Copy.HOLD_SKIP, onClick = onFinished)
        }
    }
}

private fun focusedItem(slot: MicroRoutineSlotUi, focusedId: String?): MicroRoutineItem? {
    focusedId?.let { id -> slot.items.firstOrNull { it.id == id } }?.let { return it }
    return slot.items.firstOrNull { it.id !in slot.completedIds } ?: slot.items.firstOrNull()
}

private fun nextIncompleteId(slot: MicroRoutineSlotUi, completedId: String): String? {
    val remaining = slot.items.filter { it.id != completedId && it.id !in slot.completedIds }
    return remaining.firstOrNull()?.id
}

private fun clockCaption(
    item: MicroRoutineItem,
    running: Boolean,
    awaitingSwitch: Boolean,
    leadIn: Int,
    remaining: Int,
    sideIndex: Int,
    sides: Int,
): String {
    val side = if (sides > 1) " · side ${sideIndex + 1} of $sides" else ""
    return when {
        awaitingSwitch -> Phase1Copy.SWITCH_SIDES
        !running -> MicroRoutineCatalog.timingLabel(item)
        leadIn > 0 -> "${HoldWork.LEAD_IN_KICKER} $leadIn$side"
        else -> "${remaining}s$side"
    }
}

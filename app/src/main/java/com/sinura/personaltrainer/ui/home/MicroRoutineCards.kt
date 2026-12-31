package com.sinura.personaltrainer.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MoveKitPreviewCatalog
import com.sinura.personaltrainer.domain.MicroRoutineItem
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.domain.WorkoutGuideCatalog
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.SurfacePressed
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

object MicroRoutineTags {
    const val BOARD = "home-micro-routines"
    const val MORNING = "home-micro-morning"
    const val EVENING = "home-micro-evening"
    const val SHEET = "home-micro-sheet"
    const val STREAK = "home-micro-streak"
    const val FOCUSED = "home-micro-focused"
    const val START_TIMER = "home-micro-start-timer"
    const val MARK_DONE = "home-micro-mark-done"
    const val GUIDE = "home-micro-guide"
    const val CLOSE = "home-micro-close"
    const val STRIP = "home-micro-strip"
    const val PROGRESS = "home-micro-progress"
    fun itemTag(slot: MicroRoutineSlot, itemId: String): String = "home-micro-${slot.name}-$itemId"
    fun chipTag(slot: MicroRoutineSlot, itemId: String): String = "home-micro-chip-${slot.name}-$itemId"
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
    onDismiss: () -> Unit,
) {
    if (slot == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val startIndex = slot.items.indexOfFirst { it.id !in slot.completedIds }.let { index ->
        if (index >= 0) index else 0
    }
    var selectedIndex by remember(slot.slot) { mutableIntStateOf(startIndex) }
    var timerRunning by remember(slot.slot) { mutableStateOf(false) }
    var awaitingSwitch by remember(slot.slot) { mutableStateOf(false) }
    var clockCaption by remember(slot.slot) { mutableStateOf<String?>(null) }
    val selected = slot.items.getOrNull(selectedIndex) ?: return
    val done = selected.id in slot.completedIds
    val pagerState = rememberPagerState(initialPage = startIndex) { slot.items.size }
    val stripState = rememberLazyListState()

    LaunchedEffect(selectedIndex) {
        if (pagerState.currentPage != selectedIndex) {
            pagerState.animateScrollToPage(selectedIndex)
        }
        stripState.animateScrollToItem(selectedIndex)
        timerRunning = false
        awaitingSwitch = false
        clockCaption = null
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { page ->
            if (page != selectedIndex) selectedIndex = page
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface3,
        sheetState = sheetState,
        modifier = Modifier.testTag(MicroRoutineTags.SHEET),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val sheetHeight = if (maxHeight.value.isFinite()) maxHeight * 0.94f else maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight),
        ) {
            SheetHeader(slot = slot)
            StepStrip(
                slot = slot,
                selectedIndex = selectedIndex,
                listState = stripState,
                onSelect = { index -> selectedIndex = index },
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) { page ->
                val item = slot.items[page]
                StepPage(
                    slot = slot,
                    item = item,
                    index = page,
                    focused = page == selectedIndex,
                    clockCaption = if (page == selectedIndex) clockCaption else null,
                    timerRunning = page == selectedIndex && timerRunning,
                    awaitingSwitch = page == selectedIndex && awaitingSwitch,
                    onTimerRunning = { timerRunning = it },
                    onAwaitingSwitch = { awaitingSwitch = it },
                    onClockCaption = { clockCaption = it },
                    onFinished = {
                        onToggle(item.id)
                        timerRunning = false
                        awaitingSwitch = false
                        selectedIndex = nextIncompleteIndex(slot, item.id)
                    },
                )
            }
            SheetActions(
                item = selected,
                done = done,
                timerRunning = timerRunning,
                awaitingSwitch = awaitingSwitch,
                onClose = onDismiss,
                onMarkDone = {
                    onToggle(selected.id)
                    timerRunning = false
                    awaitingSwitch = false
                    selectedIndex = nextIncompleteIndex(slot, selected.id)
                },
                onUndo = {
                    onToggle(selected.id)
                    timerRunning = false
                    awaitingSwitch = false
                },
                onStartTimer = { timerRunning = true },
                onStartOtherSide = {
                    awaitingSwitch = false
                    timerRunning = true
                },
            )
        }
        }
    }
}

@Composable
private fun SheetHeader(slot: MicroRoutineSlotUi) {
    val fraction = if (slot.items.isEmpty()) 0f else slot.doneCount / slot.items.size.toFloat()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Metrics.gutter)
            .padding(bottom = Metrics.space3),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Metrics.space1)
                .clip(Radius.full)
                .background(SurfacePressed)
                .testTag(MicroRoutineTags.PROGRESS),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(Volt),
            )
        }
    }
}

@Composable
private fun StepStrip(
    slot: MicroRoutineSlotUi,
    selectedIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .background(Pit)
            .padding(vertical = Metrics.space2)
            .testTag(MicroRoutineTags.STRIP),
        contentPadding = PaddingValues(horizontal = Metrics.gutter),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        itemsIndexed(slot.items, key = { _, item -> item.id }) { index, item ->
            StepChip(
                slot = slot.slot,
                item = item,
                index = index,
                selected = index == selectedIndex,
                done = item.id in slot.completedIds,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
private fun StepChip(
    slot: MicroRoutineSlot,
    item: MicroRoutineItem,
    index: Int,
    selected: Boolean,
    done: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.sm)
    val border = if (selected) Volt else Hairline
    Column(
        modifier = Modifier
            .width(Metrics.space9 + Metrics.space9 + Metrics.space4)
            .clip(shape)
            .background(Surface2)
            .border(if (selected) Metrics.emphasisBorder else Metrics.hairline, border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(Metrics.space2)
            .testTag(MicroRoutineTags.chipTag(slot, item.id)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Metrics.space9)
                .clip(RoundedCornerShape(Radius.xs))
                .background(Pit),
        ) {
            CatalogStillThumb(
                imageKey = item.imageKey,
                modifier = Modifier.fillMaxSize(),
                exerciseId = item.id,
                framed = false,
                fill = true,
                contentScale = ContentScale.Crop,
            )
            Text(
                text = "${index + 1}",
                style = InstrumentType.caption,
                color = if (selected) Pit else TextPrimary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(Radius.full)
                    .background(if (selected) Volt else Surface3)
                    .padding(horizontal = Metrics.space1),
            )
            if (done) {
                Text(
                    text = "✓",
                    style = InstrumentType.caption,
                    color = Pit,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(Radius.full)
                        .background(Volt)
                        .padding(horizontal = Metrics.space1),
                )
            }
        }
        Text(
            chipLabel(item),
            style = InstrumentType.caption,
            color = if (selected) TextPrimary else TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StepPage(
    slot: MicroRoutineSlotUi,
    item: MicroRoutineItem,
    index: Int,
    focused: Boolean,
    clockCaption: String?,
    timerRunning: Boolean,
    awaitingSwitch: Boolean,
    onTimerRunning: (Boolean) -> Unit,
    onAwaitingSwitch: (Boolean) -> Unit,
    onClockCaption: (String?) -> Unit,
    onFinished: () -> Unit,
) {
    val done = item.id in slot.completedIds
    val guide = WorkoutGuideCatalog.dedicatedGuide(item.id)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Metrics.gutter)
            .padding(bottom = Metrics.space7)
            .then(if (focused) Modifier.testTag(MicroRoutineTags.FOCUSED) else Modifier),
        verticalArrangement = Arrangement.spacedBy(Metrics.space3),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(Radius.md))
                .background(Pit),
        ) {
            val moveKit = MoveKitPreviewCatalog.hasPreview(item.id)
            CatalogStillThumb(
                imageKey = item.imageKey,
                modifier = Modifier.fillMaxSize(),
                exerciseId = item.id,
                playPreview = true,
                framed = false,
                fill = true,
                contentScale = if (moveKit) ContentScale.Crop else ContentScale.Fit,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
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
            val sideLine = when {
                item.perSide && item.seconds != null -> Phase1Copy.perSideHold(item.seconds!!)
                item.perSide && item.reps != null -> Phase1Copy.perSideReps(item.reps!!)
                item.isReps -> Phase1Copy.DO_REPS
                else -> null
            }
            if (sideLine != null) {
                Text(sideLine, style = InstrumentType.caption, color = TextSecondary)
            }
            if (clockCaption != null) {
                Text(clockCaption, style = InstrumentType.body, color = TextPrimary)
            }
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
                awaitingSwitch = awaitingSwitch,
                onRunningChange = onTimerRunning,
                onAwaitingSwitch = onAwaitingSwitch,
                onCaption = onClockCaption,
                onFinished = onFinished,
            )
        }
    }
}

@Composable
private fun SheetActions(
    item: MicroRoutineItem,
    done: Boolean,
    timerRunning: Boolean,
    awaitingSwitch: Boolean,
    onClose: () -> Unit,
    onMarkDone: () -> Unit,
    onUndo: () -> Unit,
    onStartTimer: () -> Unit,
    onStartOtherSide: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface3)
            .padding(horizontal = Metrics.gutter)
            .padding(top = Metrics.space2, bottom = Metrics.space4),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SheetBarButton(
            label = Phase1Copy.CLOSE,
            onClick = onClose,
            filled = false,
            modifier = Modifier.testTag(MicroRoutineTags.CLOSE),
        )
        when {
            done -> {
                SheetBarButton(
                    label = Phase1Copy.UNDO,
                    onClick = onUndo,
                    filled = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MicroRoutineTags.MARK_DONE),
                )
            }
            item.isReps -> {
                SheetBarButton(
                    label = Phase1Copy.MARK_DONE,
                    onClick = onMarkDone,
                    filled = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MicroRoutineTags.MARK_DONE),
                )
            }
            else -> {
                SheetBarButton(
                    label = Phase1Copy.MARK_DONE,
                    onClick = onMarkDone,
                    filled = false,
                    modifier = Modifier.testTag(MicroRoutineTags.MARK_DONE),
                )
                val primaryLabel = when {
                    awaitingSwitch -> Phase1Copy.START_OTHER_SIDE
                    timerRunning -> Phase1Copy.HOLD_SKIP
                    else -> Phase1Copy.START_TIMER
                }
                SheetBarButton(
                    label = primaryLabel,
                    onClick = {
                        when {
                            awaitingSwitch -> onStartOtherSide()
                            timerRunning -> onMarkDone()
                            else -> onStartTimer()
                        }
                    },
                    filled = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(MicroRoutineTags.START_TIMER),
                )
            }
        }
    }
}

@Composable
private fun SheetBarButton(
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.md)
    Box(
        modifier = modifier
            .height(Metrics.rowMin)
            .clip(shape)
            .background(if (filled) Volt else Surface2)
            .border(Metrics.hairline, if (filled) Volt else Hairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Metrics.space3),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = InstrumentType.bodyStrong,
            color = if (filled) Pit else TextPrimary,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HoldCheckinClock(
    item: MicroRoutineItem,
    running: Boolean,
    awaitingSwitch: Boolean,
    onRunningChange: (Boolean) -> Unit,
    onAwaitingSwitch: (Boolean) -> Unit,
    onCaption: (String?) -> Unit,
    onFinished: () -> Unit,
) {
    val target = item.seconds ?: HoldWork.DEFAULT_SECONDS
    val sides = if (item.perSide) 2 else 1
    var leadIn by remember(item.id) { mutableIntStateOf(HoldWork.LEAD_IN_DEFAULT_SECONDS) }
    var remaining by remember(item.id) { mutableIntStateOf(target) }
    var sideIndex by remember(item.id) { mutableIntStateOf(0) }
    LaunchedEffect(item.id, running, sideIndex, awaitingSwitch) {
        if (!running || awaitingSwitch) {
            if (!running && !awaitingSwitch) onCaption(null)
            return@LaunchedEffect
        }
        while (leadIn > 0) {
            onCaption(
                clockCaption(
                    item = item,
                    running = true,
                    awaitingSwitch = false,
                    leadIn = leadIn,
                    remaining = remaining,
                    sideIndex = sideIndex,
                    sides = sides,
                ),
            )
            delay(1_000)
            leadIn -= 1
        }
        while (remaining > 0) {
            onCaption(
                clockCaption(
                    item = item,
                    running = true,
                    awaitingSwitch = false,
                    leadIn = 0,
                    remaining = remaining,
                    sideIndex = sideIndex,
                    sides = sides,
                ),
            )
            delay(1_000)
            remaining -= 1
        }
        if (sideIndex + 1 < sides) {
            onAwaitingSwitch(true)
            onRunningChange(false)
            onCaption(Phase1Copy.SWITCH_SIDES)
        } else {
            onFinished()
        }
    }
    LaunchedEffect(awaitingSwitch) {
        if (awaitingSwitch) {
            sideIndex = 1
            leadIn = HoldWork.LEAD_IN_DEFAULT_SECONDS
            remaining = target
        }
    }
}

private fun chipLabel(item: MicroRoutineItem): String =
    if (item.id == "ex-copenhagen-plank-short-lever") "Copenhagen" else item.shortName

private fun nextIncompleteIndex(slot: MicroRoutineSlotUi, completedId: String): Int {
    val next = slot.items.indexOfFirst { it.id != completedId && it.id !in slot.completedIds }
    if (next >= 0) return next
    return slot.items.indexOfFirst { it.id == completedId }.coerceAtLeast(0)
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

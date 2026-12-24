package com.sinura.personaltrainer.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.MicroRoutineItem
import com.sinura.personaltrainer.domain.MicroRoutineItemKind
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.components.InstrumentRow
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryButton
import com.sinura.personaltrainer.ui.components.SecondaryButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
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
    GymCard(
        modifier = modifier.testTag(tag),
        onClick = onOpen,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Kicker(text = slot.title, asHeading = false, modifier = Modifier.weight(1f))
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
                            WalkInLineup.shortName(item.name),
                            style = InstrumentType.caption,
                            color = TextSecondary,
                            maxLines = 2,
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
    var holdItemId by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface3,
        sheetState = sheetState,
        modifier = Modifier.testTag(MicroRoutineTags.SHEET),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Metrics.gutter)
                .padding(bottom = Metrics.space7),
            verticalArrangement = Arrangement.spacedBy(Metrics.space3),
        ) {
            Text(slot.title, style = InstrumentType.heroTitle, color = TextPrimary)
            slot.items.forEach { item ->
                val done = item.id in slot.completedIds
                InstrumentRow(
                    title = item.name,
                    subtitle = itemCaption(item),
                    checked = done,
                    onCheckedChange = {
                        if (item.isHold && !done) holdItemId = item.id else onToggle(item.id)
                    },
                    leading = { MicroRoutineKindMark(kind = item.kind, done = done) },
                    modifier = Modifier.testTag(MicroRoutineTags.itemTag(slot.slot, item.id)),
                )
            }
            val hold = slot.items.firstOrNull { it.id == holdItemId }
            if (hold != null) {
                HoldCheckinClock(
                    item = hold,
                    onFinished = {
                        onToggle(hold.id)
                        holdItemId = null
                    },
                    onSkip = {
                        onToggle(hold.id)
                        holdItemId = null
                    },
                )
            }
            PrimaryButton(
                label = Phase1Copy.MARK_ALL_DONE,
                onClick = onMarkAll,
                modifier = Modifier.testTag(MicroRoutineTags.MARK_ALL),
            )
            GhostButton(label = "Close", onClick = onDismiss)
        }
    }
}

@Composable
private fun HoldCheckinClock(
    item: MicroRoutineItem,
    onFinished: () -> Unit,
    onSkip: () -> Unit,
) {
    val target = item.seconds ?: HoldWork.DEFAULT_SECONDS
    var leadIn by remember(item.id) { mutableIntStateOf(HoldWork.LEAD_IN_DEFAULT_SECONDS) }
    var remaining by remember(item.id) { mutableIntStateOf(target) }
    var started by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, started) {
        if (!started) return@LaunchedEffect
        while (leadIn > 0) {
            delay(1_000)
            leadIn -= 1
        }
        while (remaining > 0) {
            delay(1_000)
            remaining -= 1
        }
        onFinished()
    }
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        Text(
            when {
                !started -> "${item.name}: ${target}s"
                leadIn > 0 -> "${HoldWork.LEAD_IN_KICKER} $leadIn"
                else -> "${item.name}: ${remaining}s"
            },
            style = InstrumentType.body,
            color = TextPrimary,
        )
        if (!started) {
            SecondaryButton(label = Phase1Copy.HOLD_START, onClick = { started = true })
        }
        GhostButton(label = Phase1Copy.HOLD_SKIP, onClick = onSkip)
    }
}

@Composable
fun MicroRoutineKindMark(
    kind: MicroRoutineItemKind,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = if (done) Volt else TextSecondary
    Canvas(
        modifier = modifier
            .size(Metrics.icon)
            .semantics {
                contentDescription = kind.name.lowercase()
                role = Role.Image
            },
    ) {
        val w = size.width
        val h = size.height
        when (kind) {
            MicroRoutineItemKind.STRETCH -> {
                drawLine(ink, Offset(w * 0.2f, h * 0.7f), Offset(w * 0.8f, h * 0.3f), strokeWidth = w * 0.12f)
            }
            MicroRoutineItemKind.CORE -> {
                drawRect(ink, topLeft = Offset(w * 0.28f, h * 0.28f), size = Size(w * 0.44f, h * 0.44f))
            }
            MicroRoutineItemKind.HOLD -> {
                drawCircle(ink, radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.5f))
            }
            MicroRoutineItemKind.MOBILITY -> {
                drawLine(ink, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), strokeWidth = w * 0.12f)
                drawLine(ink, Offset(w * 0.15f, h * 0.5f), Offset(w * 0.85f, h * 0.5f), strokeWidth = w * 0.12f)
            }
        }
    }
}

private fun itemCaption(item: MicroRoutineItem): String = when {
    item.seconds != null -> "${item.seconds}s"
    item.reps != null -> "${item.reps} reps"
    else -> ""
}

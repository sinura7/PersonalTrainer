package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.sinura.personaltrainer.domain.KinobodyLongTermPlanSeed
import com.sinura.personaltrainer.domain.LoadClass
import com.sinura.personaltrainer.domain.SessionExercise
import com.sinura.personaltrainer.domain.SetCopy
import com.sinura.personaltrainer.domain.SetLog
import com.sinura.personaltrainer.domain.WalkInLineup
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.toWeightLabel
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.OutlinedMarks
import com.sinura.personaltrainer.ui.components.TemperIcons
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.MoveKitStudio
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt

internal object FocusFloorCopy {
    fun elapsed(startedAtMs: Long, nowMs: Long): String {
        val minutes = ((nowMs - startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()
        return if (minutes == 1) "1 min elapsed" else "$minutes min elapsed"
    }

    fun exerciseLine(number: Int, count: Int, done: Boolean): String {
        val base = "Exercise $number of $count"
        return if (done) "$base done" else base
    }

    fun setsDoneLine(done: Int, planned: Int): String =
        if (planned > 0) "$done of $planned sets done" else "$done sets done"

    fun scheme(exerciseId: String, targetSets: Int, complete: Boolean): String {
        val spec = KinobodyLongTermPlanSeed.specMatching(exerciseId)
        val sets = if (targetSets == 1) "1 set" else "$targetSets sets"
        return when {
            spec?.rpt?.isNotEmpty() == true && complete -> "Reverse pyramid, all $sets done"
            spec?.rpt?.isNotEmpty() == true -> "Reverse pyramid, $sets"
            complete -> "All $sets done"
            else -> sets
        }
    }

    fun setLine(weightKg: Double, reps: Int, loadClass: LoadClass, unit: WeightUnit): String =
        SetCopy.setLine(weightKg, reps, loadClass, unit).replace(" × ", " x ")

    fun lastTime(weightKg: Double, reps: Int, loadClass: LoadClass, unit: WeightUnit): String =
        "Last time ${setLine(weightKg, reps, loadClass, unit)}"

    fun nextRptReps(exerciseId: String, workingLogged: Int): Int? {
        val rpt = KinobodyLongTermPlanSeed.specMatching(exerciseId)?.rpt?.getOrNull(workingLogged) ?: return null
        return ((rpt.repsMin + rpt.repsMax) / 2).coerceAtLeast(1)
    }

    fun repTarget(exerciseId: String, workingLogged: Int, fallbackReps: Int): String {
        val spec = KinobodyLongTermPlanSeed.specMatching(exerciseId)
        val rpt = spec?.rpt?.getOrNull(workingLogged)
        return when {
            rpt != null -> "${rpt.repsMin} to ${rpt.repsMax}"
            spec?.repsMin != null && spec.repsMax != null && spec.repsMin != spec.repsMax ->
                "${spec.repsMin} to ${spec.repsMax}"
            else -> fallbackReps.toString()
        }
    }

    fun setTarget(exerciseId: String, setIndex: Int, targetSets: Int, fallbackReps: Int): String {
        val range = repTarget(exerciseId, setIndex, fallbackReps)
        val spec = KinobodyLongTermPlanSeed.specMatching(exerciseId)
        if (spec?.rpt.isNullOrEmpty()) return range
        return when (setIndex) {
            0 -> "Top set, $range reps"
            targetSets - 1 -> "Final drop, $range reps"
            else -> {
                val drops = WalkInLineup.rptDropPercents(exerciseId, targetSets)
                val drop = drops.getOrNull(setIndex)
                if (drop != null && drop > 0) "Drop $drop%, $range reps" else range
            }
        }
    }

    fun coach(exerciseId: String, workingLogged: Int, targetSets: Int, fallbackReps: Int): String? {
        val spec = KinobodyLongTermPlanSeed.specMatching(exerciseId) ?: return null
        if (spec.rpt.isEmpty() || workingLogged >= targetSets) return null
        val range = repTarget(exerciseId, workingLogged, fallbackReps)
        if (workingLogged == 0) return "Top set. Aim for $range reps, leave 1 in reserve."
        val drop = WalkInLineup.rptDropPercents(exerciseId, targetSets).getOrNull(workingLogged)
        return if (drop != null && drop > 0) "Drop $drop%, aim for $range." else "Aim for $range reps."
    }

    fun weightDrop(previousKg: Double, currentKg: Double, unit: WeightUnit): String? {
        if (currentKg <= 0.0 || previousKg <= currentKg) return null
        val delta = previousKg - currentKg
        return "Down ${delta.toWeightLabel(unit)}"
    }
}

@Composable
internal fun FocusExerciseCard(
    lift: SessionExercise,
    scheme: String,
    lastTime: String?,
    complete: Boolean,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.md)
    Box(modifier = modifier.fillMaxWidth().testTag(WorkoutTestTags.liftCard(lift.exercise.id))) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, Hairline, shape)
            .clickable(role = Role.Button, onClick = onDetails)
            .padding(Metrics.space4)
            .testTag(WorkoutTestTags.CURRENT_LIFT),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(Metrics.space9 + Metrics.space9)
                .clip(RoundedCornerShape(Radius.sm))
                .background(MoveKitStudio),
            contentAlignment = Alignment.Center,
        ) {
            CatalogStillThumb(
                imageKey = lift.exercise.imageKey,
                exerciseId = lift.exercise.id,
                modifier = Modifier.fillMaxSize().padding(Metrics.space1),
                framed = false,
                fill = true,
                contentScale = ContentScale.Fit,
                trimLetterbox = true,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            Text(
                lift.exercise.name,
                modifier = Modifier.testTag(WorkoutTestTags.liftCard(lift.exercise.id)),
                style = if (complete) InstrumentType.title else InstrumentType.heroTitle,
                color = TextPrimary,
                maxLines = 1,
            )
            Text(
                scheme,
                style = if (complete) InstrumentType.caption else InstrumentType.body,
                color = TextSecondary,
                maxLines = if (complete) 1 else 2,
            )
            if (lastTime != null && !complete) {
                Text(lastTime, style = InstrumentType.caption, color = TextSecondary)
            }
        }
        if (complete) {
            Box(
                modifier = Modifier
                    .size(Metrics.space7)
                    .border(Metrics.emphasisBorder, Volt, Radius.full),
                contentAlignment = Alignment.Center,
            ) {
                Icon(TemperIcons.Check, contentDescription = "Exercise done", tint = Volt, modifier = Modifier.size(Metrics.icon))
            }
        }
    }
    }
}

@Composable
internal fun FocusCoachLine(message: String, onInfo: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .clickable(enabled = enabled, role = Role.Button, onClick = onInfo)
            .testTag(WorkoutTestTags.TEMPO_LINE),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(Metrics.icon)
                .border(Metrics.hairline, TextSecondary, Radius.full),
            contentAlignment = Alignment.Center,
        ) {
            Text("i", style = InstrumentType.caption, color = TextSecondary)
        }
        Text(
            message,
            modifier = Modifier.testTag(WorkoutTestTags.TEMPO_SUGGESTION_LABEL),
            style = InstrumentType.body,
            color = TextSecondary,
        )
    }
}

@Composable
internal fun FocusSetsSection(
    sets: List<SetLog>,
    targetSets: Int,
    exerciseId: String,
    fallbackReps: Int,
    loadClass: LoadClass,
    unit: WeightUnit,
    showNow: Boolean,
    enabled: Boolean,
    onEffort: (String) -> Unit,
    onEdit: (String) -> Unit = {},
    onOpenAll: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val working = sets.filter { !it.isWarmup }
    val done = working.size
    val planned = maxOf(targetSets, done)
    Column(modifier = modifier.fillMaxWidth().testTag(WorkoutTestTags.SECTION_SET_HISTORY)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Metrics.touchMin)
                .padding(bottom = Metrics.space2),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = Metrics.touchMin)
                    .widthIn(min = Metrics.touchMin)
                    .clickable(role = Role.Button, onClick = onOpenAll)
                    .testTag(WorkoutTestTags.VIEW_SETS),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("Sets", style = InstrumentType.bodyStrong, color = TextPrimary)
            }
            Text("$done of $planned done", style = InstrumentType.caption, color = TextSecondary)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.md))
                .background(Surface2)
                .border(Metrics.hairline, Hairline, RoundedCornerShape(Radius.md))
                .testTag(WorkoutTestTags.SET_HISTORY),
        ) {
            val warmups = sets.filter { it.isWarmup }
            warmups.forEachIndexed { warmupIndex, saved ->
                if (warmupIndex > 0) SetRowDivider()
                FocusSetRow(
                    index = warmupIndex,
                    saved = saved,
                    target = "Warm-up",
                    current = false,
                    loadClass = loadClass,
                    unit = unit,
                    latestWorkingId = null,
                    enabled = enabled,
                    onEffort = onEffort,
                    onEdit = onEdit,
                    title = "Warm-up ${warmupIndex + 1}",
                )
            }
            val rows = planned.coerceAtLeast(if (showNow) done + 1 else done)
            repeat(rows) { index ->
                if (warmups.isNotEmpty() || index > 0) SetRowDivider()
                val saved = working.getOrNull(index)
                FocusSetRow(
                    index = index,
                    saved = saved,
                    target = FocusFloorCopy.setTarget(exerciseId, index, targetSets, fallbackReps),
                    current = showNow && saved == null && index == done,
                    loadClass = loadClass,
                    unit = unit,
                    latestWorkingId = working.lastOrNull()?.id,
                    enabled = enabled,
                    onEffort = onEffort,
                    onEdit = onEdit,
                )
            }
        }
    }
}

@Composable
private fun SetRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Metrics.space4)
            .height(Metrics.hairline)
            .background(Hairline),
    )
}

@Composable
private fun FocusSetRow(
    index: Int,
    saved: SetLog?,
    target: String,
    current: Boolean,
    loadClass: LoadClass,
    unit: WeightUnit,
    latestWorkingId: String?,
    enabled: Boolean,
    onEffort: (String) -> Unit,
    onEdit: (String) -> Unit = {},
    title: String = "Set ${index + 1}",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (saved != null) Modifier.clickable(enabled = enabled) { onEdit(saved.id) }
                else Modifier,
            )
            .heightIn(min = Metrics.touchMin)
            .padding(horizontal = Metrics.space4, vertical = Metrics.space2)
            .then(if (saved != null) Modifier.testTag(WorkoutTestTags.setChip(saved.id)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        StatusMark(done = saved != null, number = index + 1, current = current)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = InstrumentType.bodyStrong, color = TextPrimary)
            Text(target, style = InstrumentType.caption, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Clip)
        }
        if (saved != null) {
            Text(
                FocusFloorCopy.setLine(saved.weightKg, saved.reps, loadClass, unit),
                style = InstrumentType.bodyStrong,
                color = TextPrimary,
            )
            val effort = saved.rpe?.let { "Effort $it" } ?: "Add effort"
            Text(
                effort,
                modifier = Modifier
                    .heightIn(min = Metrics.touchMin)
                    .clickable(enabled = enabled, role = Role.Button) { onEffort(saved.id) }
                    .padding(horizontal = Metrics.space2, vertical = Metrics.space3)
                    .then(
                        if (saved.id == latestWorkingId) Modifier.testTag(WorkoutTestTags.LOGGED_EFFORT)
                        else Modifier,
                    )
                    .semantics { contentDescription = effort },
                style = InstrumentType.caption,
                color = if (saved.rpe == null) TextSecondary else TextPrimary,
            )
        } else if (current) {
            Text("Now", style = InstrumentType.bodyStrong, color = TextPrimary)
        }
    }
}

@Composable
private fun StatusMark(done: Boolean, number: Int, current: Boolean) {
    val ring = if (done) Volt else if (current) TextPrimary else TextSecondary
    Box(
        modifier = Modifier
            .size(Metrics.space7)
            .border(Metrics.emphasisBorder, ring, Radius.full),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(TemperIcons.Check, contentDescription = null, tint = Volt, modifier = Modifier.size(Metrics.space4))
        } else {
            Text(number.toString(), style = InstrumentType.caption, color = if (current) TextPrimary else TextSecondary)
        }
    }
}

@Composable
internal fun FocusRestStrip(
    clock: String,
    fraction: Float,
    onPlus: () -> Unit,
    onSkip: () -> Unit,
    onClock: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface2)
            .border(Metrics.hairline, Hairline, shape)
            .padding(horizontal = Metrics.space4, vertical = Metrics.space2)
            .testTag(WorkoutTestTags.REST_BAR),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            Text("Rest", style = InstrumentType.caption, color = TextSecondary)
            Text(
                clock,
                style = InstrumentType.bodyStrong,
                color = TextPrimary,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onClock)
                    .testTag(WorkoutTestTags.REST_CLOCK),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Metrics.space1)
                    .clip(Radius.full)
                    .background(Surface3),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(Metrics.space1)
                        .background(TextPrimary),
                )
            }
            Text(
                "+15 s",
                modifier = Modifier
                    .heightIn(min = Metrics.touchMin)
                    .clickable(role = Role.Button, onClick = onPlus)
                    .padding(horizontal = Metrics.space2, vertical = Metrics.space3)
                    .testTag(WorkoutTestTags.REST_PLUS),
                style = InstrumentType.body,
                color = TextPrimary,
            )
            Text(
                "Skip rest",
                modifier = Modifier
                    .heightIn(min = Metrics.touchMin)
                    .clickable(role = Role.Button, onClick = onSkip)
                    .padding(horizontal = Metrics.space2, vertical = Metrics.space3)
                    .testTag(WorkoutTestTags.REST_SKIP),
                style = InstrumentType.body,
                color = TextPrimary,
            )
        }
    }
}

@Composable
internal fun FocusNextExerciseCard(
    lift: SessionExercise,
    indexLabel: String,
    scheme: String,
    target: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Next exercise", style = InstrumentType.bodyStrong, color = TextPrimary)
            Text(indexLabel, style = InstrumentType.caption, color = TextSecondary)
        }
        val shape = RoundedCornerShape(Radius.md)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Surface2)
                .border(Metrics.hairline, Hairline, shape)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(Metrics.space4),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(Metrics.space9 + Metrics.space8)
                    .clip(RoundedCornerShape(Radius.sm))
                    .background(MoveKitStudio),
                contentAlignment = Alignment.Center,
            ) {
                CatalogStillThumb(
                    imageKey = lift.exercise.imageKey,
                    exerciseId = lift.exercise.id,
                    modifier = Modifier.fillMaxSize().padding(Metrics.space2),
                    framed = false,
                    fill = true,
                    contentScale = ContentScale.Fit,
                    trimLetterbox = true,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(lift.exercise.name, style = InstrumentType.title, color = TextPrimary)
                Text(scheme, style = InstrumentType.caption, color = TextSecondary)
                Text(target, style = InstrumentType.caption, color = TextSecondary)
            }
            Icon(OutlinedMarks.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

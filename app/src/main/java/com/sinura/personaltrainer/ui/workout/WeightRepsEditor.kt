package com.sinura.personaltrainer.ui.workout

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.FloorStepper
import com.sinura.personaltrainer.domain.FloorWeightPresets
import com.sinura.personaltrainer.domain.HoldWork
import com.sinura.personaltrainer.domain.IncrementTable
import com.sinura.personaltrainer.domain.LoadClass
import com.sinura.personaltrainer.domain.LoadType
import com.sinura.personaltrainer.domain.NumericEntry
import com.sinura.personaltrainer.domain.PlateMath
import com.sinura.personaltrainer.domain.SetCopy
import com.sinura.personaltrainer.domain.UnloadedLoad
import com.sinura.personaltrainer.domain.WarmupSet
import com.sinura.personaltrainer.domain.WeightConverter
import com.sinura.personaltrainer.domain.WeightMeaning
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.workout.WorkoutNumberField
import com.sinura.personaltrainer.domain.toWeightLabel
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.InstrumentPreset
import com.sinura.personaltrainer.ui.components.NumberEntryDialog
import com.sinura.personaltrainer.ui.components.StepperButton
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.HairlineStrong
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.LogLoopScale
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Motion
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.TextDisabled
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.instrumentTween

/**
 * The two numbers about to be logged, as the loudest things on the floor.
 *
 * Weight on the left, reps (or hold time) on the right, split by a hairline. The numeral
 * is the hero and the field: tap it to type, or nudge it with the round plates, which
 * repeat under a held thumb ([StepperButton]). The plates sit beside the numeral when
 * the column can hold a four-digit value with them, and drop beneath it when it cannot,
 * decided from a fixed sample rather than the live value so nothing jumps as digits
 * come and go. Large system text stacks the two columns.
 *
 * A bodyweight lift has no weight column at all; a hold shows its time where reps
 * would be. Increments come from [IncrementTable] through [FloorStepper], the same
 * rule every other weight field obeys.
 */
@Composable
internal fun WeightRepsEditor(
    enabled: Boolean,
    weightKg: Double,
    reps: Int,
    unit: WeightUnit,
    loadClass: LoadClass,
    loadType: LoadType,
    equipment: EquipmentType?,
    movementKey: String?,
    plated: Boolean,
    hold: Boolean,
    holdSeconds: Int?,
    holdRunning: Boolean,
    holdRemainingSeconds: Int,
    onWeightKgChange: (Double) -> Unit,
    onRepsChange: (Int) -> Unit,
    onSecondsChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    plannedKg: Double? = null,
    lastKg: Double? = null,
    focused: Boolean = false,
    loadedWeightUnset: Boolean = false,
    otherGymCaption: String? = null,
    weightHint: String? = null,
    repsHint: String? = null,
) {
    val meaning = loadClass.weightMeaning
    val showWeight = meaning != WeightMeaning.NONE
    val stack = LogLoopScale.stackEntryWells(LocalDensity.current.fontScale)
    val numberPort = LocalWorkoutNumbers.current
    val numberOwner = numberPort?.exerciseId
    var typingWeight by rememberSaveable(numberOwner) { mutableStateOf(false) }
    var typingReps by rememberSaveable(numberOwner) { mutableStateOf(false) }
    var typingHold by rememberSaveable(numberOwner) { mutableStateOf(false) }
    val retainedWeight = retainedNumber(WorkoutNumberField.WEIGHT)
    val retainedReps = retainedNumber(WorkoutNumberField.REPS)
    val retainedHold = retainedNumber(WorkoutNumberField.HOLD_SECONDS)
    LaunchedEffect(numberPort, numberOwner, enabled, retainedWeight?.open, retainedReps?.open, retainedHold?.open) {
        if (numberPort != null) {
            // Cancel can clear retention before an effect from the preceding frame runs.
            // Consult the current record so that stale open state cannot reopen the keypad.
            val current = numberPort.entries.value.filter { it.exerciseId == numberPort.exerciseId }
            typingWeight = enabled && current.any { it.field == WorkoutNumberField.WEIGHT && it.open }
            typingReps = enabled && current.any { it.field == WorkoutNumberField.REPS && it.open }
            typingHold = enabled && current.any { it.field == WorkoutNumberField.HOLD_SECONDS && it.open }
        }
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            typingWeight = false
            typingReps = false
            typingHold = false
        }
    }
    val stepShown = IncrementTable.displayStep(loadType, unit, equipment)
        ?.let { WeightConverter.formatDisplayNumber(it) }
        ?: unit.stepLabel
    val weightHero = SetCopy.weightEntryHero(meaning, weightKg, unit, loadedWeightUnset = loadedWeightUnset)
    val plates = if (plated && meaning == WeightMeaning.LIFTED) PlateMath.load(weightKg, unit)?.caption() else null
    val weightField = meaning.fieldLabel.lowercase()
    // Plan / Last as one-tap fills, only while the entry holds something else.
    val quickFills = FloorWeightPresets.quickFills(currentKg = weightKg, plannedKg = plannedKg, lastKg = lastKg)
    val weightColumn: @Composable (Modifier, Dp, TextStyle) -> Unit = { columnModifier, columnWidth, heroStyle ->
        HeroNumeral(
            modifier = columnModifier,
            availableWidth = columnWidth,
            style = heroStyle,
            enabled = enabled,
            fieldLabel = if (focused) meaning.fieldLabel else null,
            below = quickFills.takeIf { !focused && it.isNotEmpty() }?.let { fills ->
                {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                    ) {
                        fills.forEach { fill ->
                            InstrumentPreset(
                                label = fill.chipLabel(unit),
                                onClick = { onWeightKgChange(fill.weightKg) },
                                modifier = Modifier.weight(1f).testTag(WorkoutTestTags.weightPreset(fill.source)),
                                enabled = enabled,
                                compact = true,
                            )
                        }
                    }
                }
            },
            unitLabel = weightHero.unitSuffix,
            value = weightHero.value,
            sample = weightHero.layoutSample,
            spoken = weightHero.spoken,
            typeLabel = "Type ${if (meaning == WeightMeaning.LIFTED) "a weight" else weightField}",
            decrementSpoken = "Decrease $weightField by $stepShown ${unit.suffix}",
            incrementSpoken = "Increase $weightField by $stepShown ${unit.suffix}",
            onDecrement = {
                onWeightKgChange(FloorStepper.nextWeightKg(weightKg, unit, -1, loadType, equipment))
            },
            onIncrement = {
                onWeightKgChange(FloorStepper.nextWeightKg(weightKg, unit, 1, loadType, equipment))
            },
            onType = { typingWeight = true },
            // Only the bar's loading earns this line. The source label said "Plan" to
            // confirm a weight the entry already showed; the quick fills below are what
            // matter when it does not match.
            caption = weightHint ?: otherGymCaption ?: plates ?: weightHero.caption,
            tag = WorkoutTestTags.WEIGHT_STEPPER,
        )
    }
    val holdShown = if (holdRunning) holdRemainingSeconds else holdSeconds ?: HoldWork.DEFAULT_SECONDS
    val workColumn: @Composable (Modifier, Dp, TextStyle) -> Unit = { columnModifier, columnWidth, heroStyle ->
        if (hold) {
            val seconds = holdShown.coerceAtLeast(0)
            HeroNumeral(
                modifier = columnModifier,
                availableWidth = columnWidth,
                style = heroStyle,
                enabled = enabled && !holdRunning,
                value = HoldWork.clock(seconds),
                sample = TIME_SAMPLE,
                spoken = if (holdRunning) "Hold, ${HoldWork.clock(seconds)} remaining" else "Time ${HoldWork.clock(seconds)}",
                typeLabel = "Type hold seconds",
                decrementSpoken = "Decrease time by ${HoldWork.STEP_SECONDS} seconds",
                incrementSpoken = "Increase time by ${HoldWork.STEP_SECONDS} seconds",
                onDecrement = { onSecondsChange(FloorStepper.nextHoldSeconds(seconds, -1)) },
                onIncrement = { onSecondsChange(FloorStepper.nextHoldSeconds(seconds, 1)) },
                onType = { typingHold = true },
                caption = null,
                tag = WorkoutTestTags.HOLD_STEPPER,
                fieldLabel = if (focused) "Time" else null,
            )
        } else {
            HeroNumeral(
                modifier = columnModifier,
                availableWidth = columnWidth,
                style = heroStyle,
                enabled = enabled,
                value = reps.toString(),
                sample = REPS_SAMPLE,
                spoken = "Reps $reps",
                typeLabel = "Type a rep count",
                decrementSpoken = "Decrease reps by 1",
                incrementSpoken = "Increase reps by 1",
                onDecrement = { onRepsChange(FloorStepper.nextReps(reps, -1)) },
                onIncrement = { onRepsChange(FloorStepper.nextReps(reps, 1)) },
                onType = { typingReps = true },
                caption = repsHint,
                tag = WorkoutTestTags.REPS_STEPPER,
                unitLabel = if (focused) "reps" else null,
                fieldLabel = if (focused) "Reps" else null,
            )
        }
    }
    // The one constraints read on the editor: each numeral learns its column width from
    // here, so nothing beneath asks a lazy parent for intrinsic sizes.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Read once here: the Row and Column scopes below cannot see this scope's maxWidth.
        val fullWidth = maxWidth
        val columnWidth = if (showWeight && !stack && !focused) fullWidth / 2 - Metrics.space2 else fullWidth
        // The largest numeral whose widest sample (a decimal weight with its unit, or a long
        // hold) fits the column: decided from fixed samples, so the size never jumps as the
        // value changes, and a 102.5 lbs never crosses the divider on a narrow phone. Only a
        // value wider than the sample steps down from it (HeroNumeral), on the sample's line.
        val heroStyle = remember(columnWidth, density, hold, unit, focused) {
            val textWidth = columnWidth - Metrics.space1 * 2
            val unitWidth = with(density) {
                measurer.measure(unit.suffix, style = InstrumentType.unit, softWrap = false).size.width.toDp()
            } + Metrics.space1
            fun widest(style: TextStyle): Dp = with(density) {
                val weightSample = if (showWeight) weightHero.layoutSample else WEIGHT_SAMPLE
                val weight = measurer.measure(weightSample, style = style, softWrap = false).size.width.toDp() +
                    if (weightHero.unitSuffix != null) unitWidth else 0.dp
                val work = measurer.measure(if (hold) TIME_SAMPLE else REPS_SAMPLE, style = style, softWrap = false).size.width.toDp()
                maxOf(weight, work)
            }
            val ramp = if (focused) listOf(InstrumentType.numeralLg.copy(fontWeight = FontWeight.Bold))
                else listOf(InstrumentType.numeralXl, InstrumentType.numeralLg)
            ramp.firstOrNull { widest(it) <= textWidth }
                ?: InstrumentType.numeralMd
        }
        if (showWeight && !stack && !focused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // The hairline between the numerals, inset from the row's ends.
                        val inset = Metrics.space3.toPx()
                        val x = size.width / 2f
                        drawLine(
                            color = Hairline,
                            start = Offset(x, inset),
                            end = Offset(x, size.height - inset),
                            strokeWidth = Metrics.hairline.toPx(),
                        )
                    }
                    .testTag(WorkoutTestTags.SET_ENTRY),
            ) {
                weightColumn(Modifier.weight(1f).padding(end = Metrics.space2), columnWidth, heroStyle)
                workColumn(Modifier.weight(1f).padding(start = Metrics.space2), columnWidth, heroStyle)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(WorkoutTestTags.SET_ENTRY),
                verticalArrangement = Arrangement.spacedBy(if (focused) 0.dp else Metrics.space3),
            ) {
                if (showWeight) {
                    weightColumn(Modifier.fillMaxWidth(), fullWidth, heroStyle)
                    HairlineDivider(startIndent = if (focused) 0.dp else Metrics.space7)
                }
                workColumn(Modifier.fillMaxWidth(), fullWidth, heroStyle)
            }
        }
    }
    if (typingWeight) {
        val entryUnit = retainedWeight?.weightUnit ?: unit
        val keypadClass = when (meaning) {
            WeightMeaning.ADDED -> LoadClass.BODYWEIGHT_ADDED
            WeightMeaning.ASSISTANCE -> LoadClass.BODYWEIGHT_ASSISTED
            WeightMeaning.LIFTED, WeightMeaning.NONE -> LoadClass.LOADED
        }
        WorkoutNumberEntry(field = WorkoutNumberField.WEIGHT, unit = entryUnit) { NumberEntryDialog(
            title = meaning.fieldLabel,
            unitLabel = entryUnit.suffix,
            // Seeded at display precision: what the parser reads and what Set would write.
            initial = WeightConverter.formatDisplayNumber(WeightConverter.toDisplayValue(weightKg, unit)),
            decimal = true,
            helper = SetCopy.weightKeypadHelper(
                keypadClass,
                UnloadedLoad.allowsZeroWorkingWeight(loadType, equipment, movementKey),
            ),
            parse = { NumericEntry.parseWeightKg(it, entryUnit) },
            appliedValueLabel = { WeightConverter.formatLabel(it, entryUnit) },
            onConfirm = { onWeightKgChange(it) },
            onDismiss = { typingWeight = false },
        ) }
    }
    if (typingReps) {
        WorkoutNumberEntry(field = WorkoutNumberField.REPS) { NumberEntryDialog(
            title = "Reps",
            unitLabel = null,
            initial = reps.toString(),
            decimal = false,
            helper = "A whole number, 1 to ${NumericEntry.MAX_REPS}.",
            parse = { NumericEntry.parseReps(it) },
            onConfirm = { onRepsChange(it) },
            onDismiss = { typingReps = false },
        ) }
    }
    if (typingHold) {
        WorkoutNumberEntry(field = WorkoutNumberField.HOLD_SECONDS) { NumberEntryDialog(
            title = "Time",
            unitLabel = "s",
            initial = holdShown.coerceAtLeast(0).toString(),
            decimal = false,
            helper = "Seconds or mm:ss, 5 to ${HoldWork.MAX_SECONDS}.",
            parse = { NumericEntry.parseHoldSeconds(it) },
            onConfirm = { onSecondsChange(it) },
            onDismiss = { typingHold = false },
        ) }
    }
}

/**
 * One labelled hero numeral with a round plate on each side, or beneath it when the
 * column is too narrow for the widest value it may have to show.
 */
@Composable
private fun HeroNumeral(
    modifier: Modifier,
    availableWidth: Dp,
    style: TextStyle,
    enabled: Boolean,
    value: String,
    sample: String,
    spoken: String,
    typeLabel: String,
    decrementSpoken: String,
    incrementSpoken: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onType: () -> Unit,
    caption: String?,
    tag: String,
    unitLabel: String? = null,
    below: (@Composable () -> Unit)? = null,
    fieldLabel: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Box(modifier = modifier) {
        // The unit rides the numeral's baseline, so it counts toward the widest sample too.
        val sampleLayout = remember(sample, style, density) { measurer.measure(sample, style = style, softWrap = false) }
        val numeralWidth = with(density) { sampleLayout.size.width.toDp() }
        val unitWidth = if (unitLabel == null) {
            0.dp
        } else {
            Metrics.space1 + with(density) {
                measurer.measure(unitLabel, style = InstrumentType.unit, softWrap = false).size.width.toDp()
            }
        }
        val sampleWidth = numeralWidth + unitWidth
        val flat = fieldLabel != null
        val labelWidth = fieldLabel?.let { label ->
            val labelPx = measurer.measure(label, style = InstrumentType.body, softWrap = false).size.width
            val captionPx = caption?.let {
                measurer.measure(it, style = InstrumentType.caption, softWrap = false).size.width
            } ?: 0
            with(density) { maxOf(labelPx, captionPx).toDp() }
        } ?: 0.dp
        val stackWells = LogLoopScale.stackEntryWells(density.fontScale)
        val platesFitBeside = sampleWidth + (Metrics.control + Metrics.space2) * 2 <= availableWidth
        val inlineLabel = flat && !stackWells &&
            sampleWidth + labelWidth + Metrics.space2 + (Metrics.control + Metrics.space2) * 2 <= availableWidth
        val labelReserve = if (inlineLabel) labelWidth + Metrics.space2 else 0.dp
        // Large system text stacks wells; −/+ sit under the numeral so the unit keeps its width.
        val inline = platesFitBeside && !stackWells
        // The sample's one line, held by the field whatever size a value is drawn at, so a value
        // that steps down below does not pull the plates beneath it up (ADR-027 decision 7).
        val sampleLine = with(density) { sampleLayout.size.height.toDp() }
        // What the digits have once the field's padding, the plates beside it and the unit have
        // theirs, in whole pixels as the layout hands them out, less one for the rounding of a
        // shared row. The unit's width comes off first, so a fitted value always leaves it whole.
        val numeralRoomPx = with(density) {
            availableWidth.roundToPx() -
                (if (inline) (Metrics.control.roundToPx() + Metrics.space2.roundToPx()) * 2 else 0) -
                labelReserve.roundToPx() -
                Metrics.space1.roundToPx() * 2 -
                unitWidth.roundToPx() - 1
        }
        val numeral: @Composable (Modifier) -> Unit = { numeralModifier ->
            Box(
                modifier = numeralModifier
                    .heightIn(min = maxOf(Metrics.control, sampleLine))
                    .clip(RoundedCornerShape(Radius.sm))
                    .testTag(tag)
                    // The numeral is a field, and it looks like one (design audit D10): a quiet
                    // underline says "type here" where a readout said nothing, so a lifter no
                    // longer spends ten taps on ± to reach a number they could type.
                    .drawBehind {
                        if (enabled && !flat) {
                            val stroke = Metrics.emphasisBorder.toPx()
                            val y = size.height - stroke / 2
                            drawLine(
                                color = HairlineStrong,
                                start = Offset(x = 0f, y = y),
                                end = Offset(x = size.width, y = y),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    .clickable(enabled = enabled, role = Role.Button, onClick = onType, onClickLabel = typeLabel)
                    // The spoken value is the whole announcement; the digits under it are not
                    // read a second time.
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        customActions = if (!enabled) emptyList() else listOf(
                            CustomAccessibilityAction(decrementSpoken) { onDecrement(); true },
                            CustomAccessibilityAction(incrementSpoken) { onIncrement(); true },
                            CustomAccessibilityAction(typeLabel) { onType(); true },
                        )
                    }
                    .padding(horizontal = Metrics.space1),
                contentAlignment = Alignment.Center,
            ) {
                // A changed value fades in over one tap's worth of motion (nothing under
                // reduced motion). No ellipsis: this is the exact payload about to be committed.
                Crossfade(
                    targetState = value,
                    animationSpec = instrumentTween(Motion.TAP),
                    label = "hero-numeral",
                ) { shown ->
                    // Sized from the sample so nothing jumps, and stepped down the ramp only for a
                    // value wider than the sample would otherwise cut, drawn past its field and
                    // leave its unit no room (99,999.99 kg at 360 dp and font 2.0; 1102.5 lb at
                    // 412 dp) — packet W1d.
                    val shownStyle = remember(shown, style, numeralRoomPx, density) {
                        LogLoopScale.fittedNumeral(shown, style, numeralRoomPx) { text, candidate ->
                            measurer.measure(text, style = candidate, softWrap = false).size.width
                        }
                    }
                    Row(horizontalArrangement = Arrangement.Center) {
                        Text(
                            shown,
                            modifier = Modifier.alignByBaseline(),
                            style = shownStyle,
                            color = if (enabled) TextPrimary else TextDisabled,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                            textAlign = TextAlign.Center,
                        )
                        if (unitLabel != null) {
                            Text(
                                unitLabel,
                                modifier = Modifier
                                    .alignByBaseline()
                                    .padding(start = Metrics.space1),
                                style = InstrumentType.unit,
                                color = if (enabled) TextSecondary else TextDisabled,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            // No gap of its own. The plate's touch box is 12 dp wider than the circle it
            // draws, so the whitespace between the numeral and the plates is already there;
            // adding a second helping only pushed the pair apart.
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            fieldLabel?.takeIf { !inlineLabel }?.let { label ->
                Text(
                    label,
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                    style = InstrumentType.caption,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                )
            }
            // Focus adds visible field labels. The numeral's own spoken form still names
            // the field, so the decorative label does not create a second focus stop.
            if (flat) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Metrics.space1),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (inlineLabel) {
                        Column(
                            modifier = Modifier.width(labelWidth).clearAndSetSemantics {
                                // The field name stays decorative. The other-gym caption is
                                // the load hint, so TalkBack and the walkthrough still hear it.
                                if (caption != null) contentDescription = caption
                            },
                        ) {
                            Text(
                                text = checkNotNull(fieldLabel),
                                style = InstrumentType.body,
                                color = TextSecondary,
                            )
                            if (caption != null) {
                                Text(
                                    caption,
                                    style = InstrumentType.caption,
                                    color = TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    }
                    numeral(Modifier.weight(1f))
                    RoundPlate(label = "−", spoken = decrementSpoken, enabled = enabled, onClick = onDecrement)
                    RoundPlate(label = "+", spoken = incrementSpoken, enabled = enabled, onClick = onIncrement)
                }
            } else if (inline) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundPlate(label = "−", spoken = decrementSpoken, enabled = enabled, onClick = onDecrement)
                    numeral(Modifier.weight(1f))
                    RoundPlate(label = "+", spoken = incrementSpoken, enabled = enabled, onClick = onIncrement)
                }
            } else {
                numeral(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    // Likewise between the two plates: each already carries 6 dp of its own.
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space2, Alignment.CenterHorizontally),
                ) {
                    RoundPlate(label = "−", spoken = decrementSpoken, enabled = enabled, onClick = onDecrement)
                    RoundPlate(label = "+", spoken = incrementSpoken, enabled = enabled, onClick = onIncrement)
                }
            }
            if (caption != null && !(flat && inlineLabel)) {
                Text(
                    caption,
                    modifier = Modifier.fillMaxWidth(),
                    style = InstrumentType.caption,
                    color = TextTertiary,
                    textAlign = if (flat) TextAlign.Start else TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            below?.invoke()
        }
    }
}

@Composable
private fun RoundPlate(
    label: String,
    spoken: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    StepperButton(
        label = label,
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = spoken },
        enabled = enabled,
        plateWidth = Metrics.control,
        plateHeight = Metrics.control,
        // Layout math in HeroNumeral still reserves [Metrics.control]; the drawn plate is 56 dp.
        shape = Radius.full,
        // The glyph carries the emphasis the fill cannot: a heavier − / + on a smaller
        // circle reads as a control, where a quiet one on a large circle read as a gap.
        textStyle = InstrumentType.commit,
        plateInset = Metrics.stepperPlateInset,
        emphasis = true,
    )
}

/**
 * Warm-up ladder off the working weight, as value-application presets:
 * `Use 40 lbs · 40%`. Sets the draft; never logs.
 */
@Composable
internal fun WarmupRampRow(
    enabled: Boolean,
    ramp: List<WarmupSet>,
    emphasisIndex: Int,
    unit: WeightUnit,
    onApplyRamp: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (ramp.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = ramp.maxOf {
        measurer.measure("Use ${it.weightKg.toWeightLabel(unit)}", style = InstrumentType.bodyStrong, softWrap = false).size.width
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val minimum = with(density) { widest.toDp() } + Metrics.space3 * 2
        val columns = ((maxWidth + Metrics.space2) / (minimum + Metrics.space2)).toInt().coerceIn(1, ramp.size)
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag(WorkoutTestTags.WARMUP_RAMP),
            maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            ramp.forEachIndexed { index, step ->
                InstrumentPreset(
                    enabled = enabled,
                    label = "Use ${step.weightKg.toWeightLabel(unit)}",
                    compact = true,
                    supporting = "${step.percent}%" + if (index == emphasisIndex) " · Suggested" else "",
                    onClick = { onApplyRamp(step.weightKg) },
                    modifier = Modifier.weight(1f).testTag("workout-warmup-preset-$index"),
                )
            }
        }
    }
}

/** Widest values a column must hold without moving its plates: four digits with a half, three reps, a long hold. */
private const val WEIGHT_SAMPLE = "888.8"
private const val REPS_SAMPLE = "888"
private const val TIME_SAMPLE = "88:88"

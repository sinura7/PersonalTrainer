package com.sinura.personaltrainer.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.sinura.personaltrainer.domain.BodyHeatCopy
import com.sinura.personaltrainer.domain.SetCopy
import com.sinura.personaltrainer.domain.BodyHeatSnapshot
import com.sinura.personaltrainer.domain.CanonicalMuscle
import com.sinura.personaltrainer.domain.HeatWindow
import com.sinura.personaltrainer.domain.MuscleLoadCalculator
import com.sinura.personaltrainer.domain.MuscleLoadSummary
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.components.BodyView
import com.sinura.personaltrainer.ui.components.FIGURE_ASPECT
import com.sinura.personaltrainer.ui.components.InstrumentChoiceChip
import com.sinura.personaltrainer.ui.components.InstrumentChoiceGroup
import com.sinura.personaltrainer.ui.components.InstrumentRow
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.MetricCluster
import com.sinura.personaltrainer.ui.components.MuscleStill
import com.sinura.personaltrainer.ui.components.FigureBox
import com.sinura.personaltrainer.ui.components.drawTemperFigure
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.HairlineStrong
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.SteelDim
import com.sinura.personaltrainer.ui.theme.Surface1
import com.sinura.personaltrainer.ui.theme.SurfacePressed
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.theme.heatColor
import com.sinura.personaltrainer.ui.units.LocalWeightUnit

@Composable
fun BodyMapCard(
    snapshot: BodyHeatSnapshot,
    view: BodyView,
    onViewChange: (BodyView) -> Unit,
    selected: CanonicalMuscle?,
    onSelect: (CanonicalMuscle) -> Unit,
    modifier: Modifier = Modifier,
    /** [BodyHeatCopy.facts]; null before anything has finished. */
    facts: String? = null,
) {
    val panelHeight = BodyViewport.figureHeightDp(
        LocalWindowInfo.current.containerDpSize.height.value.roundToInt(),
    ).dp
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        HeatLegend()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
                .clip(RoundedCornerShape(Radius.lg))
                .background(Surface1)
                .border(Metrics.hairline, Hairline, RoundedCornerShape(Radius.lg))
                .testTag(BodyTags.MAP)
                .semantics {
                    contentDescription = BodyTags.MAP_SPOKEN
                },
            contentAlignment = Alignment.Center,
        ) {
            // The figure owns a fixed ratio rather than the card's width. Every plate below is
            // a fraction of this box, so letting the box stretch with the device stretched the
            // anatomy with it: on a wide phone the body came out squat and the plates drifted
            // off the muscles they name.
            //
            // Anatomy sizes the plates, so an arm or a calf lands under the 48dp touch floor
            // and cannot be padded out without covering its neighbour. The muscle rows under
            // the map select the same muscles at full row height, and are the reliable target.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = Metrics.space4)
                    .aspectRatio(FIGURE_ASPECT, matchHeightConstraintsFirst = true),
            ) {
                // One box, in pixels, for the still, the heat wash, the selection stroke and the tap.
                var measure by remember { mutableStateOf(FigureBox(width = 1f, height = 1f)) }
                val selectMuscle = rememberUpdatedState(onSelect)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { size ->
                            if (size.width > 0 && size.height > 0) {
                                measure = FigureBox(
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                )
                            }
                        }
                        .pointerInput(view, measure) {
                            detectTapGestures { offset ->
                                measure.muscleAt(view, offset.x, offset.y)?.let { muscle ->
                                    selectMuscle.value(muscle)
                                }
                            }
                        },
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            // SrcAtop clips to this canvas, not to the card behind it.
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                    ) {
                        drawTemperFigure(
                            view = view,
                            fill = { plate ->
                                plate.muscle?.let { heatColor(snapshot.load(it).heat) } ?: SteelDim
                            },
                            selected = selected,
                            selectedStroke = Volt,
                            edge = HairlineStrong,
                        )
                    }
                }
            }
        }
        // The view switch used to float over the figure's top-left corner and read as part
        // of the drawing (DESIGN_AUDIT B-05). A control that changes the whole picture gets
        // its own strip under the panel, beside what the picture was built from.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            InstrumentChoiceGroup {
                BodyView.entries.forEach { option ->
                    InstrumentChoiceChip(
                        label = option.label,
                        selected = view == option,
                        onClick = { onViewChange(option) },
                        modifier = Modifier.testTag(
                            if (option == BodyView.FRONT) BodyTags.VIEW_FRONT else BodyTags.VIEW_BACK,
                        ),
                    )
                }
            }
            if (facts != null) {
                Text(
                    facts,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(BodyTags.FACTS),
                    style = InstrumentType.caption,
                    color = TextSecondary,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

/**
 * Colour is never the only channel here: each swatch carries its band as a kicker, and the
 * rows below state the volume as a numeral. "No work" is explicit because the empty colour
 * says nothing about recovery or readiness.
 */
@Composable
fun HeatLegend(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendSwatch("No work", heatColor(0f))
            LegendSwatch("Low", heatColor(MuscleLoadCalculator.FRACTION_TOUCHED))
            LegendSwatch(
                "Productive",
                heatColor(MuscleLoadCalculator.FRACTION_PRODUCTIVE),
            )
            LegendSwatch("High", heatColor(MuscleLoadCalculator.FRACTION_HIGH))
        }
        Text(
            BodyHeatCopy.WINDOW_CAPTION,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(BodyTags.WINDOW_CAPTION)
                .semantics {
                    contentDescription =
                        "${BodyHeatCopy.WINDOW_CAPTION} ${BodyHeatCopy.LEGEND_CAPTION}"
                },
            style = InstrumentType.caption,
            color = TextSecondary,
            maxLines = 2,
        )
    }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = LEGEND_DOT, height = LEGEND_DOT)
                .background(color),
        )
        Kicker(label, color = TextTertiary)
    }
}

/**
 * One muscle, as a readout.
 *
 * The leading still is that body part on the Temper figure. Live load stays
 * on the silhouette and in the trailing numerals. First launch keeps
 * [BodyHeatCopy.SEE_LIFTS] on the trailing edge.
 */
@Composable
fun MuscleHeatRow(
    load: MuscleLoadSummary,
    window: HeatWindow,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unit: WeightUnit = LocalWeightUnit.current,
    /**
     * First launch: the row is a doorway to the lifts that train this muscle,
     * not a 0/0 readout that looks broken.
     */
    doorway: Boolean = false,
) {
    val spoken = muscleRowSpoken(load, window, unit, doorway)
    InstrumentRow(
        title = load.muscle.displayName,
        modifier = modifier
            .background(if (selected) SurfacePressed else Color.Transparent)
            .testTag(BodyTags.muscle(load.muscle))
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        subtitle = muscleRowSubtitle(load, window),
        onClick = onClick,
        leading = {
            MuscleStill(muscle = load.muscle)
        },
    ) {
        if (doorway) {
            Text(
                text = BodyHeatCopy.SEE_LIFTS,
                style = InstrumentType.bodyStrong,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            MetricCluster(value = load.workingSets.toString(), label = "sets")
            // Reps for a muscle trained only with bodyweight lifts. "0 kg" beside a real set
            // count would read as the app having failed to notice the work.
            val column = SetCopy.workColumn(load.work, unit)
            MetricCluster(value = column.value, label = column.label)
        }
    }
}

fun recencyLabel(load: MuscleLoadSummary): String = when (val days = load.daysSinceLastTrained) {
    null -> "Not trained yet"
    0 -> "Trained today"
    1 -> "1 day ago"
    else -> "$days days ago"
}

/** Keeps period load and lifetime recency visibly separate in the same compact row. */
fun muscleRowSubtitle(load: MuscleLoadSummary, window: HeatWindow): String =
    "${window.shortLabel}: ${load.band.legendLabel.lowercase()} · ${recencyLabel(load)}"

/** One TalkBack name for the reliable 48 dp muscle row (FND-023). */
fun muscleRowSpoken(
    load: MuscleLoadSummary,
    window: HeatWindow,
    unit: WeightUnit,
    doorway: Boolean = false,
): String {
    if (doorway) {
        return "${load.muscle.displayName}, ${window.label}: no work, ${recencyLabel(load)}. " +
            "Tap to see the lifts that train it."
    }
    val column = SetCopy.workColumn(load.work, unit)
    return "${load.muscle.displayName}, ${window.label}: " +
        "${load.band.legendLabel.lowercase()} load, ${load.workingSets} credited sets, " +
        "${column.value} ${column.label}, ${recencyLabel(load)}"
}

object BodyTags {
    const val MAP = "body-map"
    const val LOADING = "body-map-loading"
    const val MAP_SPOKEN =
        "Body map illustration. Use the muscle list below to open a muscle."
    const val MUSCLES = "body-muscles"
    const val WINDOW_DAY = "body-window-day"
    const val WINDOW_WEEK = "body-window-week"
    const val WINDOW_MONTH = "body-window-month"
    const val FIND_LIFTS = "body-find-lifts"
    const val VIEW_FRONT = "body-view-front"
    const val VIEW_BACK = "body-view-back"
    const val EMPTY = "body-empty-window"
    const val START_SHEET = "body-start-sheet"
    const val FACTS = "body-facts"
    const val WINDOW_CAPTION = "body-window-caption"
    const val SHOW_MONTH = "body-show-month"
    const val FIRST_LIFTS = "body-first-lifts"

    fun muscle(muscle: CanonicalMuscle): String = "body-muscle-${muscle.name}"

    fun explorerLift(exerciseId: String): String = "body-explorer-lift-$exerciseId"

    fun window(window: HeatWindow): String = when (window) {
        HeatWindow.DAY -> WINDOW_DAY
        HeatWindow.CURRENT_WEEK -> WINDOW_WEEK
        HeatWindow.CURRENT_MONTH -> WINDOW_MONTH
    }
}

private val LEGEND_DOT = 10.dp

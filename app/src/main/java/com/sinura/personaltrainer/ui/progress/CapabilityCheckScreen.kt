package com.sinura.personaltrainer.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.CapabilityComparison
import com.sinura.personaltrainer.domain.CapabilityMetric
import com.sinura.personaltrainer.domain.CapabilityScores
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.components.ActionState
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryButton
import com.sinura.personaltrainer.ui.components.SecondaryButton
import com.sinura.personaltrainer.ui.components.StepperButton
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt

object CapabilityCheckTags {
    const val SCREEN = "capability-check"
    const val SAVE_BASELINE = "capability-save-baseline"
    const val SAVE_WEEK12 = "capability-save-week12"
    const val WEAK = "capability-weak-links"
    const val SQUAT = "capability-squat"
    const val KNEE = "capability-knee"
    const val BACK = "capability-back"
    const val RDL = "capability-rdl"
    const val HANG = "capability-hang"
    const val CORE = "capability-core"
    const val KG = "capability-kg"
    const val REPS = "capability-reps"
    fun value(row: String): String = "$row-value"
    fun lower(row: String): String = "$row-lower"
    fun raise(row: String): String = "$row-raise"
}

private val DEFAULT_SCORES = CapabilityScores(
    squatDepthControl = 3,
    kneeComfortUnderLoad = 3,
    lowerBackHoldLoad = 3,
    singleLegRdlBalance = 3,
    deadHangSeconds = 30,
    coreHoldSeconds = 30,
    rptTopSetKg = 0.0,
    rptTopSetReps = 5,
)

@Composable
fun CapabilityCheckScreen(
    onBack: () -> Unit,
    viewModel: CapabilityCheckViewModel = viewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var squat by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.squatDepthControl) }
    var knee by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.kneeComfortUnderLoad) }
    var back by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.lowerBackHoldLoad) }
    var rdl by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.singleLegRdlBalance) }
    var hang by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.deadHangSeconds) }
    var core by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.coreHoldSeconds) }
    var kg by rememberSaveable { mutableDoubleStateOf(DEFAULT_SCORES.rptTopSetKg) }
    var reps by rememberSaveable { mutableIntStateOf(DEFAULT_SCORES.rptTopSetReps) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var hydrated by rememberSaveable { mutableStateOf(false) }

    fun apply(scores: CapabilityScores) {
        squat = scores.squatDepthControl
        knee = scores.kneeComfortUnderLoad
        back = scores.lowerBackHoldLoad
        rdl = scores.singleLegRdlBalance
        hang = scores.deadHangSeconds
        core = scores.coreHoldSeconds
        kg = scores.rptTopSetKg
        reps = scores.rptTopSetReps
    }

    LaunchedEffect(ui.ready, ui.baseline, ui.week12, dirty) {
        if (!ui.ready || dirty) return@LaunchedEffect
        apply(ui.week12 ?: ui.baseline ?: DEFAULT_SCORES)
        hydrated = true
    }

    fun markDirty() {
        dirty = true
    }

    fun draft(): CapabilityScores = CapabilityScores(
        squatDepthControl = squat,
        kneeComfortUnderLoad = knee,
        lowerBackHoldLoad = back,
        singleLegRdlBalance = rdl,
        deadHangSeconds = hang,
        coreHoldSeconds = core,
        rptTopSetKg = kg,
        rptTopSetReps = reps,
    )

    val canSave = ui.ready && hydrated && !ui.saving
    val saveState = if (canSave) ActionState.Enabled else ActionState.Disabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Pit)
            .verticalScroll(rememberScrollState())
            .padding(Metrics.gutter)
            .testTag(CapabilityCheckTags.SCREEN),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text(Phase1Copy.CAPABILITY_TITLE, style = InstrumentType.heroTitle, color = TextPrimary)
        Text(
            Phase1Copy.CAPABILITY_SUBTITLE,
            style = InstrumentType.caption,
            color = TextSecondary,
        )
        if (ui.ready && hydrated) {
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.SQUAT_DEPTH_CONTROL),
                unit = Phase1Copy.CAPABILITY_SCORE_UNIT,
                valueText = squat.toString(),
                tag = CapabilityCheckTags.SQUAT,
                canLower = squat > CapabilityComparison.SCORE_MIN,
                canRaise = squat < CapabilityComparison.SCORE_MAX,
                onLower = {
                    markDirty()
                    squat = CapabilityComparison.clampScore(squat - 1)
                },
                onRaise = {
                    markDirty()
                    squat = CapabilityComparison.clampScore(squat + 1)
                },
            )
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.KNEE_COMFORT_UNDER_LOAD),
                unit = Phase1Copy.CAPABILITY_SCORE_UNIT,
                valueText = knee.toString(),
                tag = CapabilityCheckTags.KNEE,
                canLower = knee > CapabilityComparison.SCORE_MIN,
                canRaise = knee < CapabilityComparison.SCORE_MAX,
                onLower = {
                    markDirty()
                    knee = CapabilityComparison.clampScore(knee - 1)
                },
                onRaise = {
                    markDirty()
                    knee = CapabilityComparison.clampScore(knee + 1)
                },
            )
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.LOWER_BACK_HOLD_LOAD),
                unit = Phase1Copy.CAPABILITY_SCORE_UNIT,
                valueText = back.toString(),
                tag = CapabilityCheckTags.BACK,
                canLower = back > CapabilityComparison.SCORE_MIN,
                canRaise = back < CapabilityComparison.SCORE_MAX,
                onLower = {
                    markDirty()
                    back = CapabilityComparison.clampScore(back - 1)
                },
                onRaise = {
                    markDirty()
                    back = CapabilityComparison.clampScore(back + 1)
                },
            )
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.SINGLE_LEG_RDL_BALANCE),
                unit = Phase1Copy.CAPABILITY_SCORE_UNIT,
                valueText = rdl.toString(),
                tag = CapabilityCheckTags.RDL,
                canLower = rdl > CapabilityComparison.SCORE_MIN,
                canRaise = rdl < CapabilityComparison.SCORE_MAX,
                onLower = {
                    markDirty()
                    rdl = CapabilityComparison.clampScore(rdl - 1)
                },
                onRaise = {
                    markDirty()
                    rdl = CapabilityComparison.clampScore(rdl + 1)
                },
            )
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.DEAD_HANG),
                unit = Phase1Copy.CAPABILITY_SECONDS_UNIT,
                valueText = hang.toString(),
                tag = CapabilityCheckTags.HANG,
                canLower = hang > 0,
                canRaise = hang < 180,
                onLower = {
                    markDirty()
                    hang = (hang - 5).coerceAtLeast(0)
                },
                onRaise = {
                    markDirty()
                    hang = (hang + 5).coerceAtMost(180)
                },
            )
            ScoreStepper(
                title = Phase1Copy.metricLabel(CapabilityMetric.CORE_HOLDS),
                unit = Phase1Copy.CAPABILITY_SECONDS_UNIT,
                valueText = core.toString(),
                tag = CapabilityCheckTags.CORE,
                canLower = core > 0,
                canRaise = core < 180,
                onLower = {
                    markDirty()
                    core = (core - 5).coerceAtLeast(0)
                },
                onRaise = {
                    markDirty()
                    core = (core + 5).coerceAtMost(180)
                },
            )
            ScoreStepper(
                title = "RPT top-set kg",
                unit = Phase1Copy.CAPABILITY_KG_UNIT,
                valueText = formatKg(kg),
                tag = CapabilityCheckTags.KG,
                canLower = kg > 0.0,
                canRaise = kg < 500.0,
                onLower = {
                    markDirty()
                    kg = (kg - 2.5).coerceAtLeast(0.0)
                },
                onRaise = {
                    markDirty()
                    kg = (kg + 2.5).coerceAtMost(500.0)
                },
            )
            ScoreStepper(
                title = "RPT top-set reps",
                unit = Phase1Copy.CAPABILITY_REPS_UNIT,
                valueText = reps.toString(),
                tag = CapabilityCheckTags.REPS,
                canLower = reps > 0,
                canRaise = reps < 20,
                onLower = {
                    markDirty()
                    reps = (reps - 1).coerceAtLeast(0)
                },
                onRaise = {
                    markDirty()
                    reps = (reps + 1).coerceAtMost(20)
                },
            )
        }
        PrimaryButton(
            label = Phase1Copy.SAVE_WEEK12,
            onClick = { viewModel.save(CapabilityWeekKind.WEEK_12, draft()) },
            state = saveState,
            modifier = Modifier.testTag(CapabilityCheckTags.SAVE_WEEK12),
        )
        SecondaryButton(
            label = Phase1Copy.SAVE_BASELINE,
            onClick = { viewModel.save(CapabilityWeekKind.BASELINE, draft()) },
            enabled = canSave,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(CapabilityCheckTags.SAVE_BASELINE),
        )
        GymCard {
            Kicker(text = "Compare", asHeading = false)
            ui.comparison.metrics.forEach { row ->
                Text(
                    "${Phase1Copy.metricLabel(row.metric)}: ${formatScore(row.baseline)} to ${formatScore(row.week12)} (${Phase1Copy.deltaLabel(row.delta)})",
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
        }
        if (ui.comparison.weakLinks.isNotEmpty()) {
            GymCard(modifier = Modifier.testTag(CapabilityCheckTags.WEAK)) {
                Kicker(text = Phase1Copy.WEAK_LINKS, asHeading = false)
                ui.comparison.weakLinks.forEach { metric ->
                    Text(Phase1Copy.metricLabel(metric), style = InstrumentType.body, color = Volt)
                }
            }
        }
        ui.error?.let { Text(it, style = InstrumentType.caption, color = TextSecondary) }
        GhostButton(label = "Back", onClick = onBack)
    }
}

@Composable
private fun ScoreStepper(
    title: String,
    unit: String,
    valueText: String,
    tag: String,
    canLower: Boolean,
    canRaise: Boolean,
    onLower: () -> Unit,
    onRaise: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Metrics.touchMin)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = InstrumentType.bodyStrong, color = TextPrimary)
            Text(unit, style = InstrumentType.caption, color = TextSecondary)
        }
        StepperButton(
            label = "-",
            onClick = onLower,
            enabled = canLower,
            plateWidth = Metrics.touchMin,
            plateHeight = Metrics.touchMin,
            modifier = Modifier
                .testTag(CapabilityCheckTags.lower(tag))
                .semantics { contentDescription = "Lower $title" },
        )
        Text(
            valueText,
            style = InstrumentType.numeralSm,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = Metrics.touchMin)
                .testTag(CapabilityCheckTags.value(tag)),
        )
        StepperButton(
            label = "+",
            onClick = onRaise,
            enabled = canRaise,
            plateWidth = Metrics.touchMin,
            plateHeight = Metrics.touchMin,
            modifier = Modifier
                .testTag(CapabilityCheckTags.raise(tag))
                .semantics { contentDescription = "Raise $title" },
        )
    }
}

private fun formatScore(value: Double?): String =
    if (value == null) "none" else if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

private fun formatKg(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

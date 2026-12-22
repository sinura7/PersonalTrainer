package com.sinura.personaltrainer.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.CapabilityComparison
import com.sinura.personaltrainer.domain.CapabilityScores
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryButton
import com.sinura.personaltrainer.ui.components.SecondaryButton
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
}

@Composable
fun CapabilityCheckScreen(
    onBack: () -> Unit,
    viewModel: CapabilityCheckViewModel = viewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var squat by rememberSaveable { mutableIntStateOf(ui.week12?.squatDepthControl ?: ui.baseline?.squatDepthControl ?: 3) }
    var knee by rememberSaveable { mutableIntStateOf(ui.week12?.kneeComfortUnderLoad ?: ui.baseline?.kneeComfortUnderLoad ?: 3) }
    var back by rememberSaveable { mutableIntStateOf(ui.week12?.lowerBackHoldLoad ?: ui.baseline?.lowerBackHoldLoad ?: 3) }
    var rdl by rememberSaveable { mutableIntStateOf(ui.week12?.singleLegRdlBalance ?: ui.baseline?.singleLegRdlBalance ?: 3) }
    var hang by rememberSaveable { mutableIntStateOf(ui.week12?.deadHangSeconds ?: ui.baseline?.deadHangSeconds ?: 30) }
    var core by rememberSaveable { mutableIntStateOf(ui.week12?.coreHoldSeconds ?: ui.baseline?.coreHoldSeconds ?: 30) }
    var kgText by rememberSaveable { mutableStateOf((ui.week12?.rptTopSetKg ?: ui.baseline?.rptTopSetKg ?: 0.0).toString()) }
    var reps by rememberSaveable { mutableIntStateOf(ui.week12?.rptTopSetReps ?: ui.baseline?.rptTopSetReps ?: 5) }

    fun draft(): CapabilityScores = CapabilityScores(
        squatDepthControl = squat,
        kneeComfortUnderLoad = knee,
        lowerBackHoldLoad = back,
        singleLegRdlBalance = rdl,
        deadHangSeconds = hang,
        coreHoldSeconds = core,
        rptTopSetKg = kgText.toDoubleOrNull() ?: 0.0,
        rptTopSetReps = reps,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Pit)
            .verticalScroll(rememberScrollState())
            .padding(Metrics.gutter)
            .testTag(CapabilityCheckTags.SCREEN),
        verticalArrangement = Arrangement.spacedBy(Metrics.space3),
    ) {
        Text(Phase1Copy.CAPABILITY_TITLE, style = InstrumentType.heroTitle, color = TextPrimary)
        Text(
            "Week 1 baseline against Week 12. Scores are 1 to 5.",
            style = InstrumentType.caption,
            color = TextSecondary,
        )
        ScoreStepper(label = "Squat depth and control", value = squat, onChange = { squat = CapabilityComparison.clampScore(it) })
        ScoreStepper(label = "Knee comfort under load", value = knee, onChange = { knee = CapabilityComparison.clampScore(it) })
        ScoreStepper(label = "Lower back hold and load", value = back, onChange = { back = CapabilityComparison.clampScore(it) })
        ScoreStepper(label = "Single-leg RDL balance", value = rdl, onChange = { rdl = CapabilityComparison.clampScore(it) })
        ScoreStepper(label = "Dead hang seconds", value = hang, step = 5, min = 0, max = 180, onChange = { hang = it })
        ScoreStepper(label = "Core hold seconds", value = core, step = 5, min = 0, max = 180, onChange = { core = it })
        ScoreStepper(label = "RPT top-set reps", value = reps, min = 0, max = 20, onChange = { reps = it })
        Text("RPT top-set kg: $kgText", style = InstrumentType.body, color = TextPrimary)
        SecondaryButton(label = "Add 2.5 kg", onClick = {
            val next = (kgText.toDoubleOrNull() ?: 0.0) + 2.5
            kgText = next.toString()
        })
        PrimaryButton(
            label = Phase1Copy.SAVE_WEEK12,
            onClick = { viewModel.save(CapabilityWeekKind.WEEK_12, draft()) },
            modifier = Modifier.testTag(CapabilityCheckTags.SAVE_WEEK12),
        )
        SecondaryButton(
            label = Phase1Copy.SAVE_BASELINE,
            onClick = { viewModel.save(CapabilityWeekKind.BASELINE, draft()) },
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
    label: String,
    value: Int,
    step: Int = 1,
    min: Int = CapabilityComparison.SCORE_MIN,
    max: Int = CapabilityComparison.SCORE_MAX,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
        Text("$label: $value", style = InstrumentType.body, color = TextPrimary)
        SecondaryButton(label = "Lower $label", onClick = { onChange((value - step).coerceAtLeast(min)) })
        SecondaryButton(label = "Raise $label", onClick = { onChange((value + step).coerceAtMost(max)) })
    }
}

private fun formatScore(value: Double?): String =
    if (value == null) "none" else if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

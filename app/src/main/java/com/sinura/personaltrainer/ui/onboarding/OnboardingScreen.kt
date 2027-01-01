package com.sinura.personaltrainer.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.OnboardingAnswers
import com.sinura.personaltrainer.domain.OnboardingKinobodyPreview
import com.sinura.personaltrainer.domain.OnboardingPreviewCopy
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.components.ScreenHeader
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary

/**
 * First launch: optional bodyweight, then the Kinobody preview.
 *
 * Opened from Settings, Your plan. Nothing is written until "Use this plan".
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    LaunchedEffect(finished) {
        if (finished) onFinished()
    }
    BackHandler { if (!viewModel.back()) onFinished() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Metrics.gutter),
        verticalArrangement = Arrangement.spacedBy(Metrics.space4),
    ) {
        OnboardingHeader(
            state = state,
            onBack = { if (!viewModel.back()) onFinished() },
        )
        state.error?.let { message ->
            GymErrorBanner(
                message,
                onRetry = if (!state.catalogReady) viewModel::retryCatalog else null,
                onDismiss = viewModel::dismissError,
            )
        }

        val body = Modifier.weight(1f)
        when (state.step) {
            OnboardingStep.BODYWEIGHT -> BodyweightStep(
                answers = state.answers,
                unit = state.weightUnit,
                onSet = viewModel::setBodyweight,
                onUnitChange = viewModel::setWeightUnit,
                onNext = viewModel::next,
                modifier = body,
            )
            OnboardingStep.PREVIEW -> PreviewStep(
                state = state,
                onApply = viewModel::applyPlan,
                modifier = body,
            )
        }
    }
}

@Composable
private fun OnboardingHeader(state: OnboardingUiState, onBack: () -> Unit) {
    ScreenHeader(
        title = if (state.step.isQuestion) {
            "Question ${state.questionNumber} of ${state.questionCount}"
        } else {
            ""
        },
        onBack = onBack,
        kickerTitle = state.step.isQuestion,
        paintBackground = false,
    )
}

@Composable
private fun BodyweightStep(
    answers: OnboardingAnswers,
    unit: WeightUnit,
    onSet: (Double?) -> Unit,
    onUnitChange: (WeightUnit) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        QuestionTitle(
            "Roughly what do you weigh?",
            "Recorded so the end of your block can say what your weight did over twelve weeks. " +
                "Nothing else reads it. Bodyweight lifts are counted in reps. Skip it if you'd rather not.",
        )
        BodyweightWheel(
            kg = answers.bodyweightKg,
            unit = unit,
            onKgChange = onSet,
            onUnitChange = onUnitChange,
        )
        PrimaryGymButton(
            text = if (answers.bodyweightKg == null) "Skip this" else "Continue",
            onClick = onNext,
        )
        if (answers.bodyweightKg != null) {
            SecondaryGymButton(
                text = "Skip this",
                onClick = {
                    onSet(null)
                    onNext()
                },
            )
        }
    }
}

@Composable
private fun PreviewStep(
    state: OnboardingUiState,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = Metrics.space9),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        item {
            QuestionTitle(
                "Here's your block",
                if (state.catalogReady) {
                    "${OnboardingKinobodyPreview.TITLE}. ${OnboardingKinobodyPreview.WEEK_LINE}"
                } else {
                    when {
                        state.error != null -> state.error
                        state.preparingPlan -> OnboardingPreviewCopy.PREPARING_PLAN
                        else -> "Preparing your plan"
                    }
                },
            )
        }
        if (state.catalogReady) {
            item { KinobodyPreviewBlock(catalog = state.catalog) }
            item {
                Text(
                    OnboardingPreviewCopy.FOOTER,
                    style = InstrumentType.caption,
                    color = TextTertiary,
                )
            }
        }
        if (state.existingProgram) {
            item {
                Text(
                    OnboardingPreviewCopy.EXISTING_PROGRAM,
                    style = InstrumentType.caption,
                    color = TextTertiary,
                )
            }
        }
        item {
            PrimaryGymButton(
                text = if (state.applying) "Building…" else "Use this plan",
                modifier = Modifier.testTag(OnboardingTags.USE_PLAN),
                onClick = onApply,
                enabled = state.catalogReady && !state.applying,
            )
        }
    }
}

@Composable
private fun KinobodyPreviewBlock(catalog: List<Exercise>) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
        Text(
            OnboardingKinobodyPreview.TITLE,
            style = InstrumentType.title,
            color = TextPrimary,
        )
        Text(
            OnboardingKinobodyPreview.WEEK_LINE,
            style = InstrumentType.body,
            color = TextSecondary,
        )
        Text(
            OnboardingKinobodyPreview.DELOAD_LINE,
            style = InstrumentType.caption,
            color = TextTertiary,
        )
        OnboardingKinobodyPreview.workouts(catalog).forEach { workout ->
            GymCard {
                Kicker(workout.title)
                workout.lifts.forEach { lift ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            lift.name,
                            modifier = Modifier.weight(1f),
                            style = InstrumentType.body,
                            color = TextPrimary,
                            maxLines = 2,
                        )
                        Text(
                            "${lift.sets} × ${lift.repsLabel}",
                            style = InstrumentType.caption,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
        Text(
            OnboardingKinobodyPreview.APPLY_CAPTION,
            style = InstrumentType.caption,
            color = TextTertiary,
        )
    }
}

@Composable
private fun QuestionTitle(title: String, blurb: String) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(title) {
        runCatching { focus.requestFocus() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
        Text(
            title,
            modifier = Modifier
                .focusRequester(focus)
                .focusable()
                .semantics { heading() },
            style = InstrumentType.title,
            color = TextPrimary,
        )
        Text(blurb, style = InstrumentType.body, color = TextSecondary)
    }
}

object OnboardingTags {
    const val USE_PLAN = "onboarding-use-plan"
}

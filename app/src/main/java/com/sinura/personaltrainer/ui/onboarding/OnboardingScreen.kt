package com.sinura.personaltrainer.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.domain.BlueprintRoutine
import com.sinura.personaltrainer.domain.CustomWeekPolicy
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.OnboardingAnswers
import com.sinura.personaltrainer.domain.OnboardingKinobodyPreview
import com.sinura.personaltrainer.domain.OnboardingPreviewCopy
import com.sinura.personaltrainer.domain.PlanBlueprint
import com.sinura.personaltrainer.domain.SchedulePreferences
import com.sinura.personaltrainer.domain.TrainingAge
import com.sinura.personaltrainer.domain.TrainingBlock
import com.sinura.personaltrainer.domain.TrainingEmphasis
import com.sinura.personaltrainer.domain.TrainingFocus
import com.sinura.personaltrainer.domain.TrainingGoal
import com.sinura.personaltrainer.domain.TrainingPlace
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.GroupedList
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.InstrumentChip
import com.sinura.personaltrainer.ui.components.InstrumentRow
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.components.ScreenHeader
import com.sinura.personaltrainer.ui.theme.Haptics
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.theme.VoltDim
import com.sinura.personaltrainer.domain.Weekday

/**
 * The guided setup: questions, then the actual week.
 *
 * Opened from Home's get-started sheet or Settings → Add a new block. Home is
 * the front door; this screen is the generated-schedule path. The split is
 * never asked — it is derived. Nothing is written until "Use this plan".
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onBuildMyOwn: (answers: OnboardingAnswers?, weightUnit: WeightUnit?) -> Unit,
    viewModel: OnboardingViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    LaunchedEffect(finished) {
        if (finished) onFinished()
    }
    BackHandler { if (!viewModel.back()) onFinished() }

    // Inside the app NavHost, so the parent Scaffold already owns the status-bar
    // inset. A second Scaffold here used to double it when this was a pushed route.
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
                    onRetry = if (state.preview == null) viewModel::retryCatalog else null,
                    onDismiss = viewModel::dismissError,
                )
            }

            val body = Modifier.weight(1f)
            when (state.step) {
                OnboardingStep.FOCUS -> ChoiceStep(
                    title = "What do you want to record?",
                    blurb = "Strength, cardio, or both. Nothing is written until you accept a plan.",
                    options = TrainingFocus.entries.map { focus ->
                        Choice(focus.displayName, focus.blurb, focus == state.answers.focus) {
                            viewModel.setFocus(focus)
                        }
                    },
                    modifier = body,
                )
                OnboardingStep.EXPERIENCE -> ExperienceStep(
                    selected = state.answers.trainingAge,
                    onSelect = viewModel::setExperience,
                    modifier = body,
                )
                OnboardingStep.DAYS_PER_WEEK -> DaysPerWeekStep(
                    selected = state.answers.daysPerWeek,
                    onSelect = viewModel::setDaysPerWeek,
                    onNext = viewModel::next,
                    modifier = body,
                )
                OnboardingStep.WHICH_DAYS -> WhichDaysStep(
                    answers = state.answers,
                    onToggle = viewModel::toggleDay,
                    onNext = viewModel::next,
                    modifier = body,
                )
                OnboardingStep.PLACE -> PlaceStep(
                    selected = state.answers.resolvedPlaces(),
                    onToggle = viewModel::togglePlace,
                    onNext = viewModel::next,
                    modifier = body,
                )
                OnboardingStep.GOAL -> ChoiceStep(
                    title = "What are you training for?",
                    blurb = "This changes the lifts in the week, and what the coach mentions first.",
                    options = TrainingGoal.entries.map { goal ->
                        Choice(goal.displayName, goal.blurb, goal == state.answers.goal) {
                            viewModel.setGoal(goal)
                        }
                    },
                    modifier = body,
                )
                OnboardingStep.EMPHASIS -> ChoiceStep(
                    title = "Where do you want the work?",
                    blurb = "This changes the week you see. Rest days stay rest days.",
                    options = TrainingEmphasis.entries.map { emphasis ->
                        Choice(emphasis.displayName, emphasis.blurb, emphasis == state.answers.emphasis) {
                            viewModel.setEmphasis(emphasis)
                        }
                    },
                    modifier = body,
                )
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
                    onOwn = { onBuildMyOwn(state.answers, state.weightUnit) },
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

/** One tappable answer. Selecting it also advances — a single choice needs no second tap. */
private data class Choice(
    val label: String,
    val blurb: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun ChoiceStep(title: String, blurb: String, options: List<Choice>, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = Metrics.space9),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        item { QuestionTitle(title, blurb) }
        item {
            GroupedList {
                options.forEachIndexed { index, option ->
                    if (index > 0) HairlineDivider()
                    InstrumentRow(
                        title = option.label,
                        subtitle = option.blurb,
                        selected = option.selected,
                        onClick = option.onClick,
                    ) {
                        RadioButton(selected = option.selected, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExperienceStep(selected: TrainingAge, onSelect: (TrainingAge) -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = Metrics.space9),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        item {
            QuestionTitle(
                "How much lifting have you done?",
                "This sets how much work a session carries, and how fast the weight climbs.",
            )
        }
        items(TrainingAge.entries.toList(), key = { it.name }) { age ->
            val on = age == selected
            val shape = RoundedCornerShape(Radius.md)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (on) VoltDim else Surface2)
                    .border(
                        if (on) Metrics.emphasisBorder else Metrics.hairline,
                        if (on) Volt else Hairline,
                        shape,
                    )
                    .selectable(
                        selected = on,
                        role = Role.RadioButton,
                        onClick = {
                            Haptics.tick(view)
                            onSelect(age)
                        },
                    )
                    .padding(Metrics.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                ) {
                    Text(age.displayName, style = InstrumentType.title, color = TextPrimary)
                    Text(age.blurb, style = InstrumentType.body, color = TextSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        age.liftsPerSession.toString(),
                        style = InstrumentType.numeralLg,
                        color = if (on) Volt else TextPrimary,
                    )
                    Kicker("Lifts", asHeading = false)
                }
            }
        }
    }
}

@Composable
private fun PlaceStep(
    selected: Set<TrainingPlace>,
    onToggle: (TrainingPlace) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        QuestionTitle(
            "Where will you train?",
            TrainingPlace.STEP_BLURB,
        )
        TrainingPlace.entries.forEach { place ->
            val on = place in selected
            val shape = RoundedCornerShape(Radius.md)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (on) VoltDim else Surface2)
                    .border(
                        if (on) Metrics.emphasisBorder else Metrics.hairline,
                        if (on) Volt else Hairline,
                        shape,
                    )
                    .clickable {
                        Haptics.tick(view)
                        onToggle(place)
                    }
                    .padding(Metrics.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Metrics.space1),
                ) {
                    Text(place.displayName, style = InstrumentType.title, color = TextPrimary)
                    Text(place.blurb, style = InstrumentType.body, color = TextSecondary)
                }
                if (on) {
                    Text("Selected", style = InstrumentType.caption, color = TextTertiary)
                }
            }
        }
        Text(
            TrainingPlace.mixCaption(selected),
            style = InstrumentType.caption,
            color = TextTertiary,
        )
        PrimaryGymButton(text = "Continue", onClick = onNext)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun DaysPerWeekStep(selected: Int, onSelect: (Int) -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        QuestionTitle(
            "How many days a week can you train?",
            "Be honest about the bad weeks, not hopeful about the good ones — this decides the whole shape of the plan.",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
        ) {
            Text(selected.toString(), style = InstrumentType.numeralXl, color = TextPrimary)
            Text(
                if (selected == 1) "day" else "days",
                style = InstrumentType.unit,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = Metrics.space2),
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            (SchedulePreferences.MIN_DAYS..SchedulePreferences.MAX_DAYS).forEach { days ->
                InstrumentChip(
                    label = days.toString(),
                    selected = days == selected,
                    onClick = { onSelect(days) },
                )
            }
        }
        PrimaryGymButton(text = "Continue", onClick = onNext)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun WhichDaysStep(
    answers: OnboardingAnswers,
    onToggle: (Weekday) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val remaining = answers.daysPerWeek - answers.preferredDays.size
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        QuestionTitle(
            "Which days suit you?",
            when {
                remaining > 0 -> "Pick $remaining more, or skip and they'll be spaced out for you."
                else -> "That's your week. Tap one again to change it."
            },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Metrics.space1),
            verticalArrangement = Arrangement.spacedBy(Metrics.space1),
        ) {
            Weekday.entries.forEach { day ->
                InstrumentChip(
                    label = day.shortLabel().take(2),
                    selected = day in answers.preferredDays,
                    onClick = { onToggle(day) },
                )
            }
        }
        PrimaryGymButton(
            text = if (answers.preferredDays.isEmpty()) "Space them out for me" else "Continue",
            onClick = onNext,
        )
    }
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
                "Nothing else reads it — bodyweight lifts are counted in reps. Skip it if you'd rather not.",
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
    onOwn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = state.preview
    var pendingFullWeek by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = Metrics.space9),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        item {
            QuestionTitle(
                "Here's your block",
                plan?.let {
                    if (state.answers.focus != TrainingFocus.CARDIO) {
                        "${OnboardingKinobodyPreview.TITLE}. ${OnboardingKinobodyPreview.WEEK_LINE}"
                    } else {
                        buildString {
                            append(OnboardingPreviewCopy.headline(state.answers, it))
                            append(". ")
                            append("${TrainingBlock.DEFAULT_WEEKS} weeks of ${it.splitStyle.displayName}.")
                            val why = OnboardingPreviewCopy.why(state.answers, it)
                            if (why.isNotBlank()) {
                                append(" ")
                                append(why)
                            }
                        }
                    }
                } ?: when {
                    state.error != null -> state.error
                    state.preparingPlan -> OnboardingPreviewCopy.PREPARING_PLAN
                    else -> "Building it…"
                },
            )
        }
        if (plan != null) {
            if (state.answers.focus != TrainingFocus.CARDIO) {
                item { KinobodyPreviewBlock(catalog = state.catalog) }
            } else {
                item { WeekLine(plan) }
                items(plan.routines, key = { it.key }) { routine ->
                    RoutineCard(routine)
                }
            }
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
                // Setup is reachable again from Settings, and nothing here deletes: a lifter
                // with weeks of history pointing at their routines must not lose them to a
                // second run.
                Text(
                    OnboardingPreviewCopy.EXISTING_PROGRAM,
                    style = InstrumentType.caption,
                    color = TextTertiary,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                PrimaryGymButton(
                    text = if (state.applying) "Building…" else "Use this plan",
                    modifier = Modifier.testTag(OnboardingTags.USE_PLAN),
                    onClick = {
                        if (CustomWeekPolicy.isFullWeek(state.answers.daysPerWeek)) {
                            pendingFullWeek = true
                        } else {
                            onApply()
                        }
                    },
                    enabled = plan != null && !state.applying,
                )
                SecondaryGymButton(text = "I'll build my own", onClick = onOwn)
            }
        }
    }
    if (pendingFullWeek) {
        ConfirmActionDialog(
            title = OnboardingPreviewCopy.FULL_WEEK_TITLE,
            body = OnboardingPreviewCopy.FULL_WEEK_BODY,
            confirmLabel = OnboardingPreviewCopy.FULL_WEEK_CONFIRM_PLAN,
            onConfirm = {
                pendingFullWeek = false
                onApply()
            },
            onDismiss = { pendingFullWeek = false },
        )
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
private fun WeekLine(plan: PlanBlueprint) {
    GroupedList {
        plan.days.forEachIndexed { index, day ->
            if (index > 0) HairlineDivider()
            val (title, subtitle) = OnboardingPreviewCopy.dayLine(day, plan.routineFor(day))
            InstrumentRow(title = title, subtitle = subtitle)
        }
    }
}

@Composable
private fun RoutineCard(routine: BlueprintRoutine) {
    GymCard {
        Kicker(routine.name)
        routine.lifts.forEach { lift ->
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${lift.targets.sets} × ${lift.targets.reps}",
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
        }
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

package com.sinura.personaltrainer.ui.summary

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.ui.findActivity
import com.sinura.personaltrainer.domain.DataHealthCopy
import com.sinura.personaltrainer.domain.EarlyFinishCopy
import com.sinura.personaltrainer.domain.EmptyScene
import com.sinura.personaltrainer.domain.PlanCreditCopy
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.SessionHighlight
import com.sinura.personaltrainer.domain.LoadClass
import com.sinura.personaltrainer.domain.SetCopy
import com.sinura.personaltrainer.domain.PersonalRecordCopy
import com.sinura.personaltrainer.domain.WeightConverter
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.domain.CooldownCopy
import com.sinura.personaltrainer.domain.RestTimer
import com.sinura.personaltrainer.domain.RestTimerMarkers
import com.sinura.personaltrainer.domain.RestTimerSnapshot
import com.sinura.personaltrainer.domain.SummaryCopy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.WorkoutSummary
import com.sinura.personaltrainer.domain.SessionTopSetCompare
import com.sinura.personaltrainer.domain.TopSetCompareRow
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.LocalExerciseGymId
import com.sinura.personaltrainer.ui.components.EmptyState
import com.sinura.personaltrainer.ui.components.ExerciseThumb
import com.sinura.personaltrainer.ui.components.GymSectionHeader
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.components.OutlinedMarks
import com.sinura.personaltrainer.ui.components.PinnedDock
import com.sinura.personaltrainer.ui.components.PrimaryGymButton
import com.sinura.personaltrainer.ui.components.ScreenLoading
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.components.StatTile
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.sinura.personaltrainer.ui.theme.GoldContainer
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Motion
import com.sinura.personaltrainer.ui.theme.LocalReducedMotion
import com.sinura.personaltrainer.ui.theme.instrumentTween
import com.sinura.personaltrainer.ui.theme.recordEnter
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.PrGold
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.TextTertiary
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** A compact receipt of saved work, with matching exercise identity and pinned exit actions. */
@Composable
fun WorkoutSummaryScreen(
    onDone: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenPlanDay: (Long?) -> Unit = {},
    onStartToday: (com.sinura.personaltrainer.domain.TodaySheetStart) -> Unit = {},
    viewModel: WorkoutSummaryViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val unit = LocalWeightUnit.current

    // The first moment this workout exists in a form a backup would contain, and one of the
    // few places an Activity is reachable — Drive authorization needs one. Fires once per
    // summary entry; the ViewModel is idempotent across a process-death rebuild.
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(Unit) { viewModel.maybeAutoBackup(activity) }

    CompositionLocalProvider(LocalExerciseGymId provides state.sessionGymId) {
    WorkoutSummaryContent(
        state = state,
        unit = unit,
        onRetry = viewModel::retry,
        onOpenSession = onOpenSession,
        onDone = onDone,
        onOpenPlanDay = onOpenPlanDay,
        onStartToday = onStartToday,
        onSkipCooldown = { timerId -> viewModel.skipCooldown(timerId) },
        onCountForPlan = viewModel::countForTodayPlan,
        onKeepPlanSeparate = viewModel::keepPlanSeparate,
        onUndoPlanCredit = viewModel::undoPlanCredit,
        restSnapshot = viewModel.restTimerSnapshot,
        restRemaining = viewModel.restRemainingSeconds,
    )
    }
}

@Composable
internal fun WorkoutSummaryContent(
    state: WorkoutSummaryUiState,
    unit: WeightUnit,
    onRetry: () -> Unit,
    onOpenSession: (String) -> Unit,
    onDone: () -> Unit,
    onOpenPlanDay: (Long?) -> Unit = {},
    onStartToday: (com.sinura.personaltrainer.domain.TodaySheetStart) -> Unit = {},
    onSkipCooldown: (String) -> Unit = {},
    onCountForPlan: () -> Unit = {},
    onKeepPlanSeparate: () -> Unit = {},
    onUndoPlanCredit: () -> Unit = {},
    restSnapshot: StateFlow<RestTimerSnapshot>? = null,
    restRemaining: Flow<Int>? = null,
) {
    val summary = state.summary

    // Back is Done. The workout behind this screen is finished and gone from the stack, so
    // there is nowhere else back could sensibly lead.
    BackHandler(enabled = !state.isLoading) { onDone() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Pit),
    ) {
        val scrollBodyModifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag(SummaryTags.CONTENT)
            .verticalScroll(rememberScrollState())
            .padding(Metrics.gutter)

        when {
            state.isLoading -> ScreenLoading(modifier = Modifier.weight(1f))

            // Before the missing branch on purpose: a failed read also has no summary, and it
            // must not be shown as a deleted session — nor, unless the row was read, as a saved
            // one. Retry re-reads; it never writes.
            state.failed -> SummaryUnavailable(
                savedConfirmed = state.savedConfirmed,
                onRetry = onRetry,
                onOpenSession = { onOpenSession(state.sessionId) },
                onDone = onDone,
                modifier = scrollBodyModifier,
            )

            state.missing -> EmptyState(
                scene = EmptyScene.GONE,
                title = SummaryCopy.MISSING_TITLE,
                body = SummaryCopy.MISSING_BODY,
                actionLabel = SummaryCopy.DONE,
                onAction = onDone,
                actionTag = SummaryTags.DONE,
                modifier = scrollBodyModifier,
            )

            !summary.hasWork -> {
                // The row was read and holds only warm-ups. "Saved" is earned here by the
                // finished row being the evidence, not by this route having been reached; a
                // row that is somehow not finished gets the same facts without that word.
                EmptyState(
                    scene = EmptyScene.LOG,
                    title = if (state.savedConfirmed) SummaryCopy.SAVED_NO_WORK_TITLE else SummaryCopy.NO_WORK_TITLE,
                    body = if (state.savedConfirmed) SummaryCopy.SAVED_NO_WORK_BODY else SummaryCopy.NO_WORK_BODY,
                    actionLabel = SummaryCopy.DONE,
                    onAction = onDone,
                    actionTag = SummaryTags.DONE,
                    modifier = scrollBodyModifier,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.weight(1f).testTag(SummaryTags.CONTENT),
                contentPadding = PaddingValues(
                    start = Metrics.gutter,
                    end = Metrics.gutter,
                    top = Metrics.space4,
                    bottom = Metrics.space6,
                ),
                verticalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                item(key = "receipt") {
                    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
                        SummaryHeading(summary)
                        state.liftCompletion?.let { completion ->
                            Text(
                                stringResource(R.string.summary_finished_early),
                                style = InstrumentType.bodyStrong,
                                color = TextPrimary,
                                modifier = Modifier.testTag(SummaryTags.FINISHED_EARLY),
                            )
                            Text(
                                EarlyFinishCopy.SKIPPED_LIFTS + ": " + completion.skippedLiftNames.joinToString(", "),
                                style = InstrumentType.body,
                                color = TextSecondary,
                                modifier = Modifier.testTag(SummaryTags.SKIPPED_LIFTS),
                            )
                        }
                        when (val credit = state.planCredit) {
                            is com.sinura.personaltrainer.domain.PlanCreditUiState.Credited -> {
                                Text(
                                    PlanCreditCopy.CREDITED,
                                    style = InstrumentType.body,
                                    color = TextSecondary,
                                    modifier = Modifier.testTag(SummaryTags.PLAN_CREDITED),
                                )
                                TextButton(onClick = onUndoPlanCredit, modifier = Modifier.testTag(SummaryTags.PLAN_UNDO)) {
                                    Text(stringResource(R.string.summary_plan_credit_undo))
                                }
                            }
                            is com.sinura.personaltrainer.domain.PlanCreditUiState.NeedsChoice -> {
                                Text(
                                    PlanCreditCopy.countPrompt(credit.dayTitle),
                                    style = InstrumentType.body,
                                    color = TextPrimary,
                                    modifier = Modifier.testTag(SummaryTags.PLAN_PROMPT),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                                    PrimaryGymButton(
                                        text = PlanCreditCopy.COUNT,
                                        onClick = onCountForPlan,
                                        modifier = Modifier.testTag(SummaryTags.PLAN_COUNT),
                                    )
                                    SecondaryGymButton(
                                        text = PlanCreditCopy.KEEP_SEPARATE,
                                        onClick = onKeepPlanSeparate,
                                        modifier = Modifier.testTag(SummaryTags.PLAN_KEEP),
                                    )
                                }
                            }
                            is com.sinura.personaltrainer.domain.PlanCreditUiState.Error -> {
                                Text(
                                    credit.message,
                                    style = InstrumentType.body,
                                    color = TextSecondary,
                                    modifier = Modifier.testTag(SummaryTags.PLAN_ERROR),
                                )
                                if (credit.occurrenceId != null) {
                                    TextButton(
                                        onClick = onCountForPlan,
                                        modifier = Modifier.testTag(SummaryTags.PLAN_COUNT),
                                    ) {
                                        Text(PlanCreditCopy.COUNT)
                                    }
                                }
                            }
                            null -> Unit
                        }
                        SummaryFacts(summary, unit)
                        if (state.topSetCompare.isNotEmpty()) {
                            SummaryTopSetCompare(rows = state.topSetCompare)
                        }
                        state.microReminder?.let { reminder ->
                            Text(
                                reminder,
                                style = InstrumentType.caption,
                                color = TextSecondary,
                                modifier = Modifier.testTag(SummaryTags.MICRO_REMINDER),
                            )
                        }
                        // Hidden until the plan read settles, with its row height reserved
                        // so the receipt does not jump when it lands.
                        val upNext = state.upNext
                        if (upNext != null) {
                            UpNextLine(
                                upNext = upNext,
                                todayEpochDay = state.todayEpochDay,
                                onOpenPlanDay = onOpenPlanDay,
                                onStartToday = onStartToday,
                            )
                        } else {
                            Spacer(Modifier.height(Metrics.rowMin))
                        }
                    }
                }

                if (summary.recordCount > 0) {
                    item(key = "records") {
                        PersonalRecordPanel(summary = summary, exercises = state.highlightExercises)
                    }
                }

                if (state.tempoNextTime.isNotEmpty()) {
                    item(key = "tempo-next") {
                        SummaryTempoNextTimeCard(lines = state.tempoNextTime)
                    }
                }

                if (state.firstWorkoutSaved) {
                    item(key = "first-workout") {
                        Text(
                            stringResource(R.string.summary_first),
                            style = InstrumentType.caption,
                            color = TextTertiary,
                            modifier = Modifier.testTag(SummaryTags.FIRST_WORKOUT),
                        )
                    }
                }

                item(key = "lifts-label") {
                    GymSectionHeader(
                        title = "Lifts",
                        modifier = Modifier.padding(top = Metrics.space2),
                    )
                }
                item(key = "lifts") {
                    LiftBreakdown(summary = summary, unit = unit, exercises = state.highlightExercises)
                }

                if (summary.notes.isNotBlank()) {
                    item(key = "notes") {
                        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space2)) {
                            HairlineDivider(startIndent = 0.dp)
                            Kicker("Notes")
                            Text(summary.notes, style = InstrumentType.body, color = TextSecondary)
                        }
                    }
                }

                // A caption, not a card: an automatic copy is housekeeping, and the
                // records above are the only thing on this screen allowed to be an event.
                state.autoBackup?.let { line ->
                    item(key = "auto-backup") {
                        Text(
                            text = line,
                            style = InstrumentType.caption,
                            color = TextTertiary,
                        )
                    }
                }
            }
        }

        if (!state.isLoading && restSnapshot != null && restRemaining != null) {
            SummaryCooldownStrip(
                restSnapshot = restSnapshot,
                restRemaining = restRemaining,
                onSkip = onSkipCooldown,
            )
        }
        if (summary.hasWork && !state.isLoading && !state.failed && !state.missing) {
            HairlineDivider(startIndent = 0.dp)
            SummaryActions(
                onDone = onDone,
                onOpenSession = { onOpenSession(summary.sessionId) },
            )
        }
    }
}

@Composable
private fun SummaryCooldownStrip(
    restSnapshot: StateFlow<RestTimerSnapshot>,
    restRemaining: Flow<Int>,
    onSkip: (String) -> Unit,
) {
    val snapshot by restSnapshot.collectAsStateWithLifecycle()
    val shownTimerId = snapshot.timerId
    if (!RestTimerMarkers.isCooldown(snapshot) || !snapshot.running) return
    val remaining by restRemaining.collectAsStateWithLifecycle(
        initialValue = snapshot.remainingSeconds(android.os.SystemClock.elapsedRealtime()),
    )
    val reducedMotion = LocalReducedMotion.current
    val shownSeconds = if (reducedMotion) {
        remaining
    } else {
        val animated by animateIntAsState(remaining, animationSpec = instrumentTween(Motion.DRAW), label = "cooldown")
        animated
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SummaryTags.COOLDOWN)
            .padding(horizontal = Metrics.gutter, vertical = Metrics.space3),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
            Kicker(CooldownCopy.KICKER)
            Text(
                RestTimer.formatClock(shownSeconds),
                style = InstrumentType.title,
                color = TextPrimary,
                modifier = Modifier.testTag(SummaryTags.COOLDOWN_CLOCK),
            )
        }
        TextButton(
            onClick = { onSkip(shownTimerId) },
            modifier = Modifier.testTag(SummaryTags.COOLDOWN_SKIP),
        ) {
            Text(CooldownCopy.SKIP, style = InstrumentType.bodyStrong, color = TextSecondary)
        }
    }
}

@Composable
private fun SummaryTempoNextTimeCard(lines: List<SummaryTempoLine>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SummaryTags.TEMPO_NEXT),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Kicker(stringResource(R.string.summary_tempo_kicker))
        lines.forEach { line ->
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                Text(line.exerciseName, style = InstrumentType.title, color = TextPrimary)
                Text(line.message, style = InstrumentType.body, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SummaryHeading(summary: WorkoutSummary) {
    val dateLabel = remember(summary.performedAtMs) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(summary.performedAtMs))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
        Text(
            stringResource(R.string.summary_kicker),
            style = InstrumentType.caption,
            color = TextTertiary,
        )
        Text(summary.title, style = InstrumentType.display, color = TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space2)) {
            Text(dateLabel, style = InstrumentType.caption, color = TextTertiary)
            summary.gymShortName?.let { gym ->
                Text(
                    stringResource(R.string.gym_summary_at, gym),
                    style = InstrumentType.caption,
                    color = TextTertiary,
                    modifier = Modifier.testTag(SummaryTags.GYM_AT),
                )
            }
        }
    }
}

/**
 * The same recorded measures in a wrapping result line. Each fact owns its label and
 * settled spoken value; the count-up uses the existing reduced-motion policy and does
 * not replay simply because the receipt recomposes or its activity is recreated.
 */
@Composable
private fun SummaryFacts(summary: WorkoutSummary, unit: WeightUnit) {
  val auxiliary = summary.isAuxiliaryPack
  if (auxiliary) {
    FlowRow(
      modifier = Modifier.fillMaxWidth().testTag(SummaryTags.FACTS),
      horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
      verticalArrangement = Arrangement.spacedBy(Metrics.space3),
    ) {
      StatTile(
        label = SummaryCopy.DURATION,
        value = summary.durationMinutes.coerceAtLeast(1).toString(),
        unit = "min",
        modifier = Modifier.testTag(SummaryTags.DURATION),
      )
      if (summary.auxiliaryHoldSets > 0) {
        StatTile(
          label = "Holds",
          value = summary.auxiliaryHoldSets.toString(),
          spokenOverride = pluralStringResource(
            R.plurals.summary_auxiliary_holds,
            summary.auxiliaryHoldSets,
            summary.auxiliaryHoldSets,
          ),
          modifier = Modifier.testTag(SummaryTags.WORKING_SETS),
        )
      }
    }
    return
  }
    val volumeWhole = WeightConverter.formatVolumeNumber(summary.volumeKg, unit)
    val prLabel = summary.recordCount.toString()
    FlowRow(
        modifier = Modifier.fillMaxWidth().testTag(SummaryTags.FACTS),
        horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        SummaryFact(
            label = stringResource(R.string.summary_sets),
            value = summary.workingSets.toString(),
            tag = SummaryTags.WORKING_SETS,
        )
        if (summary.volumeKg > 0.0) {
            SummaryFact(
                label = stringResource(R.string.summary_volume),
                value = volumeWhole,
                unit = unit.suffix,
                tag = SummaryTags.HEADLINE,
            )
        }
        if (summary.bodyweightReps > 0) {
            SummaryFact(
                label = stringResource(R.string.summary_bodyweight_reps),
                value = summary.bodyweightReps.toString(),
                tag = SummaryTags.BODYWEIGHT_REPS,
                spoken = "Bodyweight reps ${summary.bodyweightReps}",
            )
        }
        SummaryFact(
            label = stringResource(
                if (summary.recordCount == 1) R.string.summary_prs else R.string.summary_prs_plural,
            ),
            value = prLabel,
            tag = SummaryTags.PR_COUNT,
            valueColor = if (summary.recordCount > 0) PrGold else TextPrimary,
        )
    }
}

@Composable
private fun SummaryFact(
    label: String,
    value: String,
    tag: String,
    unit: String? = null,
    spoken: String? = null,
    valueColor: Color = TextPrimary,
) {
    val description = spoken ?: buildString {
        append(label)
        append(", ")
        append(value)
        if (!unit.isNullOrBlank()) {
            append(' ')
            append(unit)
        }
    }
    Column(
        modifier = Modifier.testTag(tag).semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(Metrics.space1),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = InstrumentType.numeralMd, color = valueColor)
            if (!unit.isNullOrBlank()) {
                Text(
                    unit,
                    modifier = Modifier.padding(start = Metrics.space1),
                    style = InstrumentType.unit,
                    color = TextSecondary,
                )
            }
        }
        Text(label, style = InstrumentType.caption, color = TextTertiary)
    }
}

/**
 * The summary could not be built. Two different sentences, by what the read established:
 * with the finished row in hand the workout is saved and only the summary is missing; without
 * it nothing is known, and the screen says so instead of guessing either way. Retry re-reads
 * and never writes; Done goes Home exactly as it does from the receipt.
 */
@Composable
private fun SummaryUnavailable(
    savedConfirmed: Boolean,
    onRetry: () -> Unit,
    onOpenSession: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Metrics.space3),
    ) {
        EmptyState(
            scene = EmptyScene.RETRY,
            title = if (savedConfirmed) {
                SummaryCopy.SAVED_SUMMARY_UNAVAILABLE_TITLE
            } else {
                SummaryCopy.UNAVAILABLE_TITLE
            },
            body = if (savedConfirmed) {
                SummaryCopy.SAVED_SUMMARY_UNAVAILABLE_BODY
            } else {
                SummaryCopy.UNAVAILABLE_BODY
            },
            actionLabel = DataHealthCopy.RETRY,
            onAction = onRetry,
            actionTag = SummaryTags.RETRY,
        )
        if (savedConfirmed) {
            SecondaryGymButton(
                text = SummaryCopy.OPEN_SESSION,
                onClick = onOpenSession,
                modifier = Modifier.testTag(SummaryTags.OPEN_SESSION),
            )
        }
        SecondaryGymButton(
            text = SummaryCopy.DONE,
            onClick = onDone,
            modifier = Modifier.testTag(SummaryTags.DONE),
        )
    }
}

/**
 * The records, in gold, as their own object.
 *
 * These used to be a `primaryContainer` card — the same anatomy, radius and container colour
 * as every other card on the screen and as the error banner elsewhere in the product, so the
 * app's best news and its failures were drawn identically. Gold belongs to records and to
 * nothing else, and the entrance is staggered because three records landing at once read as
 * one paragraph while three landing in sequence read as three events.
 */
@Composable
private fun PersonalRecordPanel(
    summary: WorkoutSummary,
    exercises: Map<String, Exercise>,
    modifier: Modifier = Modifier,
) {
    val lines = remember(summary) {
        summary.highlights
            .filter { it.records.isNotEmpty() }
    }
    var revealed by rememberSaveable { mutableIntStateOf(0) }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(lines.size, reduced) {
        if (reduced) {
            revealed = lines.size
            return@LaunchedEffect
        }
        while (revealed < lines.size) {
            delay(Motion.RECORD_STAGGER_MS)
            revealed += 1
        }
    }

    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GoldContainer, shape)
            .border(Metrics.hairline, PrGold.copy(alpha = RECORD_BORDER_ALPHA), shape)
            .padding(Metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(Metrics.space3),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(OutlinedMarks.EmojiEvents, contentDescription = null, tint = PrGold)
            Text(
                if (summary.recordCount == 1) {
                    "1 personal record"
                } else {
                    "${summary.recordCount} personal records"
                },
                style = InstrumentType.title,
                color = PrGold,
            )
        }
        lines.forEachIndexed { index, highlight ->
            AnimatedVisibility(
                visible = index < revealed,
                enter = recordEnter(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    SummaryLiftIdentity(highlight, exercises, artTag = SummaryTags.recordArt(highlight.exerciseId))
                    val machine = exercises[highlight.exerciseId]?.equipment == EquipmentType.MACHINE
                    val gymShort = summary.gymShortName
                    val prAtGym = gymShort?.let { stringResource(R.string.gym_pr_at, it) }
                    Text(
                        highlight.records.joinToString(" · ") { kind ->
                            if (machine && prAtGym != null) prAtGym
                            else PersonalRecordCopy.celebration(kind)
                        },
                        style = InstrumentType.caption,
                        color = PrGold,
                    )
                }
            }
        }
    }
}

/**
 * The recorded receipt, with matching exercise identity and complete values.
 * Names and values wrap independently of the artwork and metrics, so larger text does
 * not turn a receipt into an abbreviation or crowd out its saved result.
 */
@Composable
private fun LiftBreakdown(summary: WorkoutSummary, unit: WeightUnit, exercises: Map<String, Exercise>) {
    Column {
        summary.highlights.forEachIndexed { index, highlight ->
            if (index > 0) HairlineDivider(startIndent = 0.dp)
            Column(
                modifier = Modifier.fillMaxWidth().testTag(SummaryTags.lift(highlight.exerciseId))
                    .padding(vertical = Metrics.space3),
                verticalArrangement = Arrangement.spacedBy(Metrics.space2),
            ) {
                SummaryLiftIdentity(highlight, exercises, artTag = SummaryTags.art(highlight.exerciseId))
                highlight.topSet?.let { top ->
                    // Through SetCopy, not raw tonnage: the highlight already knows how this
                    // lift is measured, and a set of push-ups read "Top set 0 kg × 20" here
                    // long after every other surface had stopped saying that.
                    Text(
                        (if (top.reps < 1 && (top.durationSeconds ?: 0) > 0) "Recorded hold " else "Top set ") +
                            SetCopy.setLine(
                                weightKg = top.weightKg, reps = top.reps,
                                loadClass = highlight.loadClass, unit = unit,
                                durationSeconds = top.durationSeconds,
                                loadedWeightUnset = highlight.loadClass == LoadClass.LOADED &&
                                    top.weightKg <= 0.0 && top.reps > 0 &&
                                    (top.durationSeconds ?: 0) < 1,
                            ),
                        style = InstrumentType.body,
                        color = TextSecondary,
                    )
                }
                if (highlight.records.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RecordMark(record = true)
                        Text(
                            stringResource(R.string.summary_pr_kicker),
                            style = InstrumentType.caption,
                            color = PrGold,
                        )
                    }
                }
                val column = SetCopy.workColumn(highlight.work, unit)
                Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space3)) {
                    ReceiptMetric(highlight.workingSets.toString(), "sets", Modifier.weight(1f))
                    if (highlight.volumeKg > 0.0 || highlight.bodyweightReps > 0) {
                        ReceiptMetric(column.value, column.label, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryLiftIdentity(
    highlight: SessionHighlight,
    exercises: Map<String, Exercise>,
    artTag: String,
) {
    val exercise = exercises[highlight.exerciseId]?.copy(name = highlight.exerciseName) ?: Exercise(
        id = highlight.exerciseId,
        name = highlight.exerciseName,
        muscleGroup = "",
        notes = "",
        isCustom = true,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.testTag(artTag)) { ExerciseThumb(exercise, size = ThumbSize.header) }
        Text(
            highlight.exerciseName,
            modifier = Modifier.weight(1f),
            style = InstrumentType.bodyStrong,
            color = TextPrimary,
        )
    }
}

@Composable
private fun ReceiptMetric(value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
        Text(value, style = InstrumentType.numeralSm, color = TextPrimary)
        Text(label, style = InstrumentType.kicker, color = TextTertiary)
    }
}

/** Decorative accent beside the explicit, readable Personal record label. */
@Composable
private fun RecordMark(record: Boolean) {
    Box(
        modifier = Modifier
            .size(Metrics.space2)
            .background(if (record) PrGold else Color.Transparent)
    )
}

/** Pinned, so leaving the reward screen never requires scrolling past the reward.
 *  Owns the system-nav inset: this route has no tab bar. */
@Composable
internal fun SummaryActions(onDone: () -> Unit, onOpenSession: () -> Unit) {
    PinnedDock(
        volt = {
            PrimaryGymButton(
                text = stringResource(R.string.summary_done),
                onClick = onDone,
                modifier = Modifier.testTag(SummaryTags.DONE),
            )
        },
        secondary = {
            SecondaryGymButton(
                text = stringResource(R.string.summary_history),
                onClick = onOpenSession,
                modifier = Modifier.testTag(SummaryTags.OPEN_SESSION),
            )
        },
    )
}

object SummaryTags {
    const val CONTENT = "summary-content"
    const val FACTS = "summary-facts"
    const val UP_NEXT = "summary-up-next"
    const val WORKING_SETS = "summary-working-sets"
    const val DURATION = "summary-duration"
    const val HEADLINE = "summary-headline"
    const val BODYWEIGHT_REPS = "summary-bodyweight-reps"
    const val COOLDOWN = "summary-cooldown"
    const val COOLDOWN_CLOCK = "summary-cooldown-clock"
    const val COOLDOWN_SKIP = "summary-cooldown-skip"
    const val DONE = "summary-done"
    const val OPEN_SESSION = "summary-open-session"
    const val RETRY = "summary-retry"
    const val PR_COUNT = "summary-pr-count"
    const val GYM_AT = "summary-gym-at"
    const val TEMPO_NEXT = "summary-tempo-next"
    const val FIRST_WORKOUT = "summary-first-workout"
    const val FINISHED_EARLY = "summary-finished-early"
    const val SKIPPED_LIFTS = "summary-skipped-lifts"
    const val PLAN_CREDITED = "summary-plan-credited"
    const val PLAN_UNDO = "summary-plan-undo"
    const val PLAN_PROMPT = "summary-plan-prompt"
    const val PLAN_COUNT = "summary-plan-count"
    const val PLAN_KEEP = "summary-plan-keep"
    const val PLAN_ERROR = "summary-plan-error"
    const val UP_NEXT_START = "summary-up-next-start"
    const val TOP_SET_COMPARE = "summary-top-set-compare"
    const val MICRO_REMINDER = "summary-micro-reminder"
    fun lift(exerciseId: String) = "summary-lift-$exerciseId"
    fun art(exerciseId: String) = "summary-art-$exerciseId"
    fun recordArt(exerciseId: String) = "summary-record-art-$exerciseId"
}


@Composable
private fun SummaryTopSetCompare(rows: List<TopSetCompareRow>) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag(SummaryTags.TOP_SET_COMPARE),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Text("Against last time at this gym", style = InstrumentType.caption, color = TextSecondary)
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatalogStillThumb(
                    imageKey = row.imageKey,
                    size = ThumbSize.row,
                    exerciseId = row.exerciseId,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.exerciseName, style = InstrumentType.bodyStrong, color = TextPrimary)
                    Text(row.todayLabel, style = InstrumentType.caption, color = TextSecondary)
                }
                Text(
                    SessionTopSetCompare.outcomeLabel(row.outcome),
                    style = InstrumentType.bodyStrong,
                    color = TextPrimary,
                )
            }
        }
    }
}

private const val RECORD_BORDER_ALPHA = 0.35f

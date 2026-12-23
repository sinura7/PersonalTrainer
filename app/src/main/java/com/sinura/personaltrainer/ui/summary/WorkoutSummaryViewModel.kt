package com.sinura.personaltrainer.ui.summary

import android.app.Activity
import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.domain.DataHealth
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.SessionTopSetCompare
import com.sinura.personaltrainer.domain.TopSetCompareRow
import com.sinura.personaltrainer.domain.ProgressionCopy
import com.sinura.personaltrainer.domain.ProgressionHint
import com.sinura.personaltrainer.domain.RestTimerSnapshot
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.workout.AuxiliarySessionRules
import com.sinura.personaltrainer.domain.DailyAgenda
import com.sinura.personaltrainer.domain.PlanCreditApplyResult
import com.sinura.personaltrainer.domain.PlanCreditCopy
import com.sinura.personaltrainer.domain.TodaySheetStart
import com.sinura.personaltrainer.domain.EarlyFinish
import com.sinura.personaltrainer.domain.LiftCompletion
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.PlanCreditUiState
import com.sinura.personaltrainer.workout.PlanCreditOnFinish
import com.sinura.personaltrainer.workout.PlanCreditSummary
import com.sinura.personaltrainer.domain.ScheduleModality
import com.sinura.personaltrainer.domain.WorkoutSession
import com.sinura.personaltrainer.domain.WorkoutSummary
import com.sinura.personaltrainer.domain.WorkoutSummaryBuilder
import com.sinura.personaltrainer.logging.AppLog
import com.sinura.personaltrainer.ui.workout.ProgressionHintLoader
import com.sinura.personaltrainer.util.runCatchingCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "PT/WorkoutSummaryVM"

/**
 * Four answers, each tied to what the read established.
 *
 * [missing] is a read that succeeded and found no row: the session is not on this phone.
 * [failed] is a read or a computation that threw: the session may well be there. They used to
 * be one flag, and the screen said "Workout saved. It is in your history." for both — which
 * for a missing row was untrue, and for a Room fault was a guess dressed as a receipt.
 *
 * [savedConfirmed] is the evidence for the word "saved": the finished row was read back from
 * Room during this load. It is true alongside [failed] when the row came back but the
 * history read or the summary build threw, which is the one case where "saved, summary
 * unavailable" is both honest and useful.
 */
data class WorkoutSummaryUiState(
    val isLoading: Boolean = true,
    val sessionId: String = "",
    val missing: Boolean = false,
    val failed: Boolean = false,
    val savedConfirmed: Boolean = false,
    val summary: WorkoutSummary = WorkoutSummary(),
    /** Identity from the same session read, keyed by ID rather than a possibly duplicate name. */
    val highlightExercises: Map<String, Exercise> = emptyMap(),
    /** One quiet line about the unattended Drive copy, or null when there is nothing to say. */
    val autoBackup: String? = null,
    val tempoNextTime: List<SummaryTempoLine> = emptyList(),
    val firstWorkoutSaved: Boolean = false,
    /** Blueprint 3.6. Null until the plan read settles, and on a failed read (line hidden). */
    val upNext: SummaryUpNext? = null,
    val todayEpochDay: Long = 0L,
    val liftCompletion: LiftCompletion? = null,
    val planCredit: PlanCreditUiState? = null,
    /** Gym of the finished session; "Start today" on the receipt reuses it for [StartGate]. */
    val sessionGymId: String? = null,
    val topSetCompare: List<TopSetCompareRow> = emptyList(),
    val microReminder: String? = null,
)

data class SummaryTempoLine(
    val exerciseName: String,
    val message: String,
)

/**
 * Reads on entry and after an acknowledged same-session correction, not as a live flow.
 *
 * The record check behind the receipt walks each lift's whole history — re-running that on every unrelated database
 * write would be pure waste. [retry] re-runs the same read; nothing here ever writes, so a
 * retry can never finish a workout twice or create one.
 */
class WorkoutSummaryViewModel @JvmOverloads constructor(
    application: Application,
    savedStateHandle: SavedStateHandle,
    container: AppDependencies = application.appContainer(),
) : AppViewModel(application, container) {
    private val sessionId: String = savedStateHandle.get<String>("sessionId").orEmpty()

    private val _uiState = MutableStateFlow(WorkoutSummaryUiState(sessionId = sessionId))

    /** Watches the automatic backup's line; the copy itself belongs to the app. */
    private var autoBackupWatch: Job? = null
    val uiState: StateFlow<WorkoutSummaryUiState> = _uiState.asStateFlow()

    val restTimerSnapshot: StateFlow<RestTimerSnapshot> = container.restTimerController.snapshot
    val restRemainingSeconds: Flow<Int> = container.restTimerController.remainingSeconds

    private var loading: Job? = null

    init {
        load()
    }

    /**
     * Reads the plan once for the "Up next" line. Owned outside [settle] like the backup
     * line: a summary Retry never erases it, and a failed plan read only hides the row.
     */
    /**
     * Null hides the row: a plan that could not be read must never claim "nothing planned".
     * On the week's last day the current plan has nothing after today, so the enabled weekly
     * rules supply the next week's first day.
     */
    private suspend fun readUpNext(today: Long, session: WorkoutSession?): SummaryUpNext? {
        if (session != null && AuxiliarySessionRules.isAuxiliarySession(container, session)) {
            val occurrences = container.plannerRepository.occurrencesBetween(today, today)
            val open = DailyAgenda.forDay(today, occurrences, container.plannerRepository.rules())
                .firstOrNull { item ->
                    item.occurrence.status == OccurrenceStatus.PLANNED &&
                        (item.rule?.modality ?: ScheduleModality.STRENGTH) == ScheduleModality.STRENGTH
                }
            if (open != null) {
                return SummaryUpNext(
                    epochDay = today,
                    routineName = open.title,
                    startToday = true,
                    todayStart = TodaySheetStart(
                        title = open.title,
                        occurrenceId = open.occurrence.id,
                    ),
                )
            }
        }
        val health = container.trainingInsights.observeSharedHealth().first()
        // Available with no week plan is not a readable plan either: hide rather than guess.
        val plan = (health as? DataHealth.Available)?.value?.weekPlan ?: return null
        val next = plan.nextTrainingOnOrAfter(today + 1)
        if (next != null) {
            return SummaryUpNext(epochDay = next.epochDay, routineName = next.routineName ?: next.focusTitle)
        }
        // Nothing left in this plan week: the enabled weekly rules supply next week's first day.
        val weekEnds = plan.days.maxOfOrNull { it.epochDay } ?: today
        val from = maxOf(weekEnds, today) + 1
        val rules = container.plannerRepository.rules().filter { it.enabled }
        val day = (from until from + 7).firstOrNull { d -> rules.any { it.weekday == Weekday.fromEpochDay(d) } }
            ?: return SummaryUpNext(epochDay = null, routineName = null)
        val rule = rules.filter { it.weekday == Weekday.fromEpochDay(day) }.minBy { it.minutesOfDay }
        val name = rule.routineId?.let { container.routineRepository.getById(it)?.name }
        return SummaryUpNext(epochDay = day, routineName = name, nextWeek = true)
    }

    /** Re-read after a failed load. A no-op unless the last read actually threw. */
    fun retry() {
        if (!_uiState.value.failed) return
        load()
    }

    /** Navigation consumes its result only after this matching receipt accepts a reload. */
    internal fun refreshAfterCorrection(correctedSessionId: String): Boolean {
        if (correctedSessionId != sessionId || sessionId.isBlank()) return false
        load()
        return true
    }

    /**
     * Every outcome of a read is written as a whole state, so no flag from the previous
     * answer can survive into the next one — that is what keeps missing, failed and
     * "saved, summary unavailable" three distinct states rather than a smear of leftovers.
     *
     * The one field carried across is [WorkoutSummaryUiState.autoBackup]. It does not belong
     * to the read at all: [maybeAutoBackup] owns it from its own coroutine, and a Retry of
     * the summary must not silently erase what the Drive copy last reported.
     */
    private fun settle(
        isLoading: Boolean = false,
        missing: Boolean = false,
        failed: Boolean = false,
        savedConfirmed: Boolean = false,
        summary: WorkoutSummary = WorkoutSummary(),
        highlightExercises: Map<String, Exercise> = emptyMap(),
        tempoNextTime: List<SummaryTempoLine> = emptyList(),
        firstWorkoutSaved: Boolean = false,
        liftCompletion: LiftCompletion? = null,
        planCredit: PlanCreditUiState? = null,
        upNext: SummaryUpNext? = null,
        todayEpochDay: Long = 0L,
        sessionGymId: String? = null,
        topSetCompare: List<TopSetCompareRow> = emptyList(),
        microReminder: String? = null,
    ) {
        // update, not read-then-write: the backup's line arrives from its own thread and must
        // not be lost to a settle landing at the same moment, or overwrite one.
        _uiState.update { current ->
            WorkoutSummaryUiState(
                isLoading = isLoading,
                sessionId = sessionId,
                missing = missing,
                failed = failed,
                savedConfirmed = savedConfirmed,
                summary = summary,
                highlightExercises = highlightExercises,
                autoBackup = current.autoBackup,
                upNext = upNext ?: current.upNext,
                todayEpochDay = todayEpochDay.takeIf { it != 0L } ?: current.todayEpochDay,
                liftCompletion = liftCompletion ?: current.liftCompletion,
                planCredit = planCredit ?: current.planCredit,
                tempoNextTime = tempoNextTime,
                firstWorkoutSaved = firstWorkoutSaved,
                sessionGymId = sessionGymId ?: current.sessionGymId,
                topSetCompare = topSetCompare.ifEmpty { current.topSetCompare },
                microReminder = microReminder ?: current.microReminder,
            )
        }
    }

    // D11: a line only when the numbers move; a HOLD or a changed action alone is not a change.
    private fun progressionShowsChange(hint: ProgressionHint): Boolean =
        kotlin.math.abs(hint.suggestedWeightKg - hint.lastWeightKg) > 1e-6 ||
            hint.suggestedReps != hint.lastReps

    private fun load() {
        loading?.cancel()
        settle(isLoading = true)
        loading = viewModelScope.launch {
            // Blank means the route was reached with no id at all. There is nothing to read
            // and so nothing to claim; the honest answer is the same as a row that is not there.
            if (sessionId.isBlank()) {
                settle(missing = true)
                return@launch
            }
            val session = runCatchingCancellable { container.workoutRepository.getSession(sessionId) }
                .getOrElse { thrown ->
                    AppLog.w(TAG, "Reading the finished session failed", thrown)
                    settle(failed = true, savedConfirmed = false)
                    return@launch
                }
            if (session == null) {
                settle(missing = true)
                return@launch
            }
            // The row is in hand: from here on "saved" is a fact, whatever the summary does.
            val saved = session.isFinished
            val exerciseIds = session.sets.filterNot { it.isWarmup }.map { it.exerciseId }
            val prior = runCatchingCancellable {
                container.workoutRepository.historyBefore(sessionId, exerciseIds)
            }.getOrElse { thrown ->
                AppLog.w(TAG, "Reading lift history before the summary failed", thrown)
                settle(failed = true, savedConfirmed = saved)
                return@launch
            }
            val routine = session.routineId?.let { container.routineRepository.getById(it) }
            runCatchingCancellable {
                withContext(container.computeDispatcher) {
                    WorkoutSummaryBuilder.build(session, prior, routine)
                }
            }.onSuccess { built ->
                val gymShortName = session.gymId?.let { gymId ->
                    container.gymRepository.observeGyms().first()
                        .firstOrNull { it.id == gymId }?.shortName
                }
                val summary = built.copy(gymShortName = gymShortName)
                val readExercises = session.exercises.associate { it.exercise.id to it.exercise }
                val identities = summary.highlights.associate { highlight ->
                    highlight.exerciseId to (readExercises[highlight.exerciseId] ?: Exercise(
                        id = highlight.exerciseId,
                        name = highlight.exerciseName,
                        muscleGroup = "",
                        notes = "",
                        isCustom = true,
                    ))
                }
                val tempoLines = runCatchingCancellable {
                    val hintLoader = ProgressionHintLoader(container, sessionId)
                    val settings = hintLoader.settings().first()
                    session.exercises.mapNotNull { item ->
                        val exerciseId = item.exercise.id
                        val loggedWorking = session.sets.any { !it.isWarmup && it.exerciseId == exerciseId }
                        if (!loggedWorking) return@mapNotNull null
                        val hint = hintLoader.progression(exerciseId, item, settings) ?: return@mapNotNull null
                        if (!progressionShowsChange(hint)) return@mapNotNull null
                        SummaryTempoLine(
                            exerciseName = item.exercise.name,
                            message = ProgressionCopy.stripReason(hint, settings.unit),
                        )
                    }
                }.getOrElse { thrown ->
                    AppLog.w(TAG, "Reading tempo hints for the summary failed", thrown)
                    emptyList()
                }
                val otherFinished = runCatchingCancellable {
                    container.workoutRepository.countOtherFinishedSessions(sessionId)
                }.getOrElse { thrown ->
                    // The first-workout line is a nicety; a failed count never blocks the receipt.
                    AppLog.w(TAG, "Reading finished-session history failed", thrown)
                    null
                }
                val firstSaved = otherFinished == 0
                val previousTops = summary.highlights.associate { highlight ->
                    val exercise = identities[highlight.exerciseId]
                    val last = if (exercise != null) {
                        runCatchingCancellable {
                            container.workoutRepository.lastPerformance(
                                exerciseId = highlight.exerciseId,
                                equipment = exercise.equipment,
                                gymId = session.gymId,
                                excludeSessionId = sessionId,
                            )?.topSet
                        }.getOrNull()
                    } else {
                        null
                    }
                    highlight.exerciseId to last
                }
                val compare = SessionTopSetCompare.compare(
                    today = summary.highlights,
                    previousByExercise = previousTops,
                    imageKeys = identities.mapValues { it.value.imageKey },
                )
                settle(
                    savedConfirmed = saved,
                    summary = summary,
                    highlightExercises = identities,
                    tempoNextTime = tempoLines,
                firstWorkoutSaved = firstSaved,
                liftCompletion = EarlyFinish.liftCompletion(session).takeIf { it.finishedEarly },
                planCredit = PlanCreditSummary.resolve(container, session, todayEpochDay()),
                upNext = readUpNext(todayEpochDay(), session),
                todayEpochDay = todayEpochDay(),
                sessionGymId = session.gymId,
                topSetCompare = compare,
                microReminder = "Morning and evening micro-routines are still on Today.",
            )
        }.onFailure { thrown ->
                AppLog.w(TAG, "Building the workout summary failed", thrown)
                // Never strand the user on a spinner because a summary would not compute — but
                // never call the row missing either. It was just read.
                settle(failed = true, savedConfirmed = saved)
            }
        }
    }

    /**
     * Starts this finished workout's copy to Drive, if the owner armed that; the app, not
     * this screen, owns the copy ([com.sinura.personaltrainer.data.repository.AfterWorkoutBackup]).
     * It ran on this ViewModel's scope, so Done or Back a few seconds after finishing
     * cancelled it silently (audit BK-4). Called once from the screen, which is the only place
     * an Activity is reachable; a second call while the copy runs does nothing.
     *
     * It runs after the finish is committed, which is the only correct moment: the snapshot
     * behind a backup keeps finished sessions only, so a copy taken any earlier would omit
     * the very workout being celebrated. Its line reaches [WorkoutSummaryUiState.autoBackup]
     * only, never isLoading or missing: a Drive failure must not render "Nothing to
     * summarise" over a workout that happened.
     */
    fun maybeAutoBackup(activity: Activity) {
        val backup = container.afterWorkoutBackup
        backup.start(sessionId, activity)
        if (autoBackupWatch?.isActive == true) return
        autoBackupWatch = viewModelScope.launch {
            backup.status(sessionId).collect { line ->
                _uiState.update { it.copy(autoBackup = line) }
            }
        }
    }

    /** Ends the cool-down strip the summary drew as [timerId], not a newer rest. */
    fun skipCooldown(timerId: String) {
        if (timerId.isNotBlank()) {
            container.restTimerController.skipIfShown(timerId)
        }
    }

    fun countForTodayPlan() {
        val (occurrenceId, dayTitle) = when (val credit = _uiState.value.planCredit) {
            is PlanCreditUiState.NeedsChoice -> credit.occurrenceId to credit.dayTitle
            is PlanCreditUiState.Error -> credit.occurrenceId?.let { it to credit.dayTitle } ?: return
            else -> return
        }
        if (occurrenceId.isBlank()) return
        viewModelScope.launch {
            when (
                PlanCreditOnFinish.applyChoice(container, occurrenceId, sessionId, countForPlan = true)
            ) {
                PlanCreditApplyResult.Applied ->
                    _uiState.update {
                        it.copy(planCredit = PlanCreditUiState.Credited(occurrenceId, dayTitle.orEmpty()))
                    }
                PlanCreditApplyResult.AlreadyDone -> _uiState.update { it.copy(planCredit = null) }
                PlanCreditApplyResult.Failed ->
                    _uiState.update {
                        it.copy(
                            planCredit = PlanCreditUiState.Error(
                                message = PlanCreditCopy.APPLY_FAILED,
                                occurrenceId = occurrenceId,
                                dayTitle = dayTitle,
                            ),
                        )
                    }
                PlanCreditApplyResult.Declined -> Unit
            }
        }
    }

    fun keepPlanSeparate() {
        val choice = _uiState.value.planCredit as? PlanCreditUiState.NeedsChoice ?: return
        viewModelScope.launch {
            PlanCreditOnFinish.applyChoice(container, choice.occurrenceId, sessionId, countForPlan = false)
            _uiState.update { it.copy(planCredit = null) }
        }
    }

    fun undoPlanCredit() {
        val credited = _uiState.value.planCredit as? PlanCreditUiState.Credited ?: return
        viewModelScope.launch {
            PlanCreditOnFinish.undoCredit(container, credited.occurrenceId, sessionId)
            _uiState.update { it.copy(planCredit = null) }
        }
    }
}

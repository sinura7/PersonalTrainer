package com.sinura.personaltrainer.ui.onboarding

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.data.repository.ApplyPlanResult
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.OnboardingAnswers
import com.sinura.personaltrainer.domain.PlanBlueprint
import com.sinura.personaltrainer.domain.RoutineGenerator
import com.sinura.personaltrainer.domain.SchedulePreferences
import com.sinura.personaltrainer.domain.TrainingAge
import com.sinura.personaltrainer.domain.TrainingEmphasis
import com.sinura.personaltrainer.domain.TrainingFocus
import com.sinura.personaltrainer.domain.TrainingGoal
import com.sinura.personaltrainer.domain.TrainingPlace
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.logging.AppLog
import com.sinura.personaltrainer.testonly.WalkthroughOnboardingNavHook
import com.sinura.personaltrainer.util.ErrorSlot
import com.sinura.personaltrainer.util.runCatchingCancellable
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.util.toLocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import kotlinx.coroutines.launch

private const val TAG = "PT/OnboardingVM"

/** [ErrorSlot] families: a success may clear only its own family's refusal. */
private const val ERR_CATALOG = "catalog"
private const val ERR_PLAN = "plan"

internal const val CATALOG_MISSING_MESSAGE =
    "Couldn't load the lift catalog. Try again, or build your own."

/**
 * The questions, in order.
 *
 * An enum rather than an index so the screen cannot be on step 7 of 6, and so the order is
 * stated in one readable place instead of emerging from a `when` on an Int.
 */
enum class OnboardingStep {
    FOCUS,
    EXPERIENCE,
    DAYS_PER_WEEK,
    WHICH_DAYS,
    PLACE,
    GOAL,
    EMPHASIS,
    BODYWEIGHT,
    PREVIEW,
    ;

    val isQuestion: Boolean get() = this != PREVIEW

    companion object {
        private val LIFT_ONLY = setOf(EXPERIENCE, GOAL, EMPHASIS)

        fun questionsFor(focus: TrainingFocus): List<OnboardingStep> =
            entries.filter { it.isQuestion }.filter { focus != TrainingFocus.CARDIO || it !in LIFT_ONLY }

        fun path(focus: TrainingFocus): List<OnboardingStep> =
            questionsFor(focus) + listOf(PREVIEW)
    }
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.FOCUS,
    val answers: OnboardingAnswers = OnboardingAnswers(),
    /** Rebuilt on every answer, so the preview is never stale. Null until the catalog loads. */
    val preview: PlanBlueprint? = null,
    val applying: Boolean = false,
    val existingProgram: Boolean = false,
    val error: String? = null,
    /** Lift catalog still empty on preview — seed in flight, not a silent disabled button. */
    val preparingPlan: Boolean = false,
    /** Display unit for the bodyweight wheel. Pending until apply; abandon leaves DataStore. */
    val weightUnit: WeightUnit = WeightUnit.LBS,
    /** Live catalog so the Kinobody preview can name lifts instead of placeholder ids. */
    val catalog: List<Exercise> = emptyList(),
) {
    val questionNumber: Int
        get() {
            if (!step.isQuestion) return 0
            val index = OnboardingStep.questionsFor(answers.focus).indexOf(step)
            return if (index >= 0) index + 1 else 0
        }

    val questionCount: Int get() = OnboardingStep.questionsFor(answers.focus).size
}

/**
 * The guided setup.
 *
 * Holds the answers, regenerates the preview on every change, and applies it once. It never
 * writes anything until "Use this plan" — so backing out of setup leaves an app that is exactly
 * as it was, and the lifter can see the actual lifts before a single routine exists.
 */
class OnboardingViewModel @JvmOverloads constructor(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
    container: AppDependencies = application.appContainer(),
) : AppViewModel(application, container) {
    /**
     * The step and the answers are mirrored into [SavedStateHandle] on every change.
     *
     * Rotation kept this ViewModel; ordinary background reclaim did not, and setup then
     * reopened on question one with every answer gone — seven taps of the lifter's own
     * information lost to a phone call. The draft is a few enum names and a number, encoded
     * with the same codec AppNav already uses to carry answers across the custom-week fork,
     * so it is bounded by construction. Restoring it writes nothing: [applyPlan] is still
     * the only method here that touches the database, and it still waits for the tap.
     */
    private val step = MutableStateFlow(
        savedStateHandle.get<String>(KEY_STEP)
            ?.let { raw -> OnboardingStep.entries.firstOrNull { it.name == raw } }
            ?: OnboardingStep.FOCUS,
    )
    private val restoredAnswers: OnboardingAnswers? =
        savedStateHandle.get<String>(KEY_ANSWERS)?.let { OnboardingAnswers.decodeDraft(it) }
    private val answers = MutableStateFlow(restoredAnswers ?: OnboardingAnswers())
    private val applying = MutableStateFlow(false)
    private val error = ErrorSlot()
    private val existingProgram = MutableStateFlow(false)
    /**
     * Always subscribed to Room so a seed that finishes after setup opens still reaches the
     * preview combine. A side collect into a MutableStateFlow could lag behind what the DB
     * already holds (flow-2 harness: rowCount=143 while preview stayed null).
     */
    private val catalog: StateFlow<List<Exercise>> = container.exerciseRepository.observeAll()
        .catch { thrown ->
            AppLog.w(TAG, "Reading the catalog for setup failed", thrown)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * The lifter's stored first day of the week.
     *
     * Setup never asks about it and must never write it, but it does have to *read* it: the
     * generator lays the week out starting from this day, so a Sunday-week lifter generating
     * against a Monday default gets their sessions on the wrong weekdays.
     */
    private val weekStart = MutableStateFlow(SchedulePreferences.DEFAULT_WEEK_START)
    private val storedWeightUnit = MutableStateFlow(WeightUnit.LBS)
    private val pendingWeightUnit = MutableStateFlow<WeightUnit?>(
        savedStateHandle.get<String>(KEY_WEIGHT_UNIT)
            ?.let { raw -> WeightUnit.entries.firstOrNull { it.name == raw } },
    )
    /**
     * True once the user has answered a question this session. Init seed must not clobber
     * that — and a draft restored after process death counts as answered, or the seed from
     * stored preferences would overwrite exactly what the restore just brought back.
     */
    private var answersDirty = restoredAnswers != null

    val uiState: StateFlow<OnboardingUiState> = combine(
        step,
        answers,
        catalog,
        combine(
            combine(applying, error.messages, existingProgram, weekStart) { busy, err, existing, start ->
                Quad(busy, err, existing, start)
            },
            storedWeightUnit,
            pendingWeightUnit,
        ) { quad, stored, pending ->
            Flags(
                applying = quad.applying,
                error = quad.error,
                existingProgram = quad.existingProgram,
                weekStart = quad.weekStart,
                weightUnit = pending ?: stored,
            )
        },
    ) { currentStep, currentAnswers, exercises, flags ->
        val preparingPlan = currentStep == OnboardingStep.PREVIEW &&
            currentAnswers.focus != TrainingFocus.CARDIO &&
            exercises.isEmpty() &&
            flags.error == null
        OnboardingUiState(
            step = currentStep,
            answers = currentAnswers,
            // Regenerated rather than cached: it is cheap, and a preview that lags one answer
            // behind is worse than no preview, because it is confidently wrong.
            preview = when {
                currentAnswers.focus == TrainingFocus.CARDIO ->
                    RoutineGenerator.generate(currentAnswers, exercises, flags.weekStart)
                exercises.isEmpty() -> null
                else -> RoutineGenerator.generate(currentAnswers, exercises, flags.weekStart)
            },
            applying = flags.applying,
            error = flags.error,
            preparingPlan = preparingPlan,
            existingProgram = flags.existingProgram,
            weightUnit = flags.weightUnit,
            catalog = exercises,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(),
    )

    /** Set once the plan is written, so the host can leave. Held as state, not a callback. */
    private val _finished = MutableStateFlow(false)
    val finished: StateFlow<Boolean> = _finished.asStateFlow()

    init {
        WalkthroughOnboardingNavHook.consumeForcePreview()?.let { forced ->
            answersDirty = true
            answers.value = forced
            step.value = OnboardingStep.PREVIEW
            rememberDraft()
        }
        viewModelScope.launch {
            existingProgram.value = runCatchingCancellable { container.onboardingApplier.hasExistingProgram() }
                .getOrDefault(false)
        }
        viewModelScope.launch {
            // Collected rather than snapshotted, so that a week start changed in Settings while
            // setup is open regenerates the preview instead of leaving it a day out.
            container.preferencesRepository.schedulePreferences
                .catch { thrown ->
                    AppLog.w(TAG, "Reading the week start for setup failed", thrown)
                }
                .collect { preferences -> weekStart.value = preferences.weekStart }
        }
        viewModelScope.launch {
            container.preferencesRepository.weightUnit
                .catch { thrown ->
                    AppLog.w(TAG, "Reading the weight unit for setup failed", thrown)
                }
                .collect { unit -> storedWeightUnit.value = unit }
        }
        viewModelScope.launch {
            runCatchingCancellable { container.preferencesRepository.storedOnboardingAnswers() }
                .onSuccess { stored ->
                    if (!answersDirty) answers.value = stored
                }
                .onFailure { AppLog.w(TAG, "Seeding setup from stored answers failed", it) }
        }
    }

    fun back(): Boolean {
        val path = OnboardingStep.path(answers.value.focus)
        val index = path.indexOf(step.value)
        if (index <= 0) {
            // First question: pop back to Home. If Settings left complete=false with
            // a program already on the phone, restore the flag so Home does not keep
            // offering a first-visit sheet over an existing week.
            leaveExistingProgram()
            return false
        }
        step.value = path[index - 1]
        rememberDraft()
        return true
    }

    private fun leaveExistingProgram() {
        viewModelScope.launch {
            val exists = runCatchingCancellable { container.onboardingApplier.hasExistingProgram() }
                .getOrDefault(existingProgram.value)
            if (!exists) return@launch
            runCatchingCancellable { container.preferencesRepository.setOnboardingComplete(true) }
                .onFailure { AppLog.w(TAG, "Restoring setup complete failed", it) }
            _finished.value = true
        }
    }

    fun next() {
        val path = OnboardingStep.path(answers.value.focus)
        val index = path.indexOf(step.value)
        val nextStep = when {
            index < 0 -> path.firstOrNull { it.ordinal > step.value.ordinal } ?: path.last()
            index < path.lastIndex -> path[index + 1]
            else -> step.value
        }
        step.value = nextStep
        rememberDraft()
        // Cardio preview does not need the lift catalog. Retrying the seed
        // here showed the catalog-missing banner over a valid cardio plan.
        if (step.value == OnboardingStep.PREVIEW &&
            catalog.value.isEmpty() &&
            answers.value.focus != TrainingFocus.CARDIO
        ) {
            retryCatalog()
        }
    }

    /**
     * Re-runs the catalog seed and waits for Room to emit what it now holds.
     *
     * Setup can open before Application finishes seeding. That is normal, and
     * collecting `observeAll()` fills the preview when the rows arrive. A seed
     * that failed is not normal: the preview stays null and "Use this plan"
     * stays disabled. This is the recovery — not a timeout that guesses.
     */
    fun retryCatalog() {
        viewModelScope.launch {
            error.clearFrom(source = ERR_CATALOG)
            val seeded = runCatchingCancellable {
                container.dbMaintenance.seedCatalog()
                container.exerciseRepository.observeAll().first()
            }
            seeded.onSuccess { exercises ->
                if (exercises.isEmpty() && answers.value.focus != TrainingFocus.CARDIO) {
                    error.fail(source = ERR_CATALOG, message = CATALOG_MISSING_MESSAGE)
                }
            }.onFailure { thrown ->
                AppLog.w(TAG, "Retrying the catalog seed failed", thrown)
                if (answers.value.focus != TrainingFocus.CARDIO) {
                    error.fail(source = ERR_CATALOG, message = CATALOG_MISSING_MESSAGE)
                }
            }
        }
    }

    fun dismissError() {
        error.dismiss()
    }

    fun setFocus(value: TrainingFocus) = advance { it.copy(focus = value) }

    fun setExperience(value: TrainingAge) = advance { it.copy(trainingAge = value) }

    fun setDaysPerWeek(value: Int) = update { it.withDaysPerWeek(value, weekStart.value) }

    fun toggleDay(day: Weekday) = update { current ->
        val picked = current.preferredDays
        when {
            day in picked -> current.copy(preferredDays = picked - day)
            // Silently dropping the oldest pick would make the taps feel broken. Refusing the
            // extra one is honest, and the count beside the question says why.
            picked.size >= current.daysPerWeek -> current
            else -> current.copy(preferredDays = picked + day)
        }
    }

    fun togglePlace(value: TrainingPlace) = update { it.withToggledPlace(value) }

    fun setWeightUnit(unit: WeightUnit) {
        pendingWeightUnit.value = unit
        savedStateHandle[KEY_WEIGHT_UNIT] = unit.name
    }

    fun setGoal(value: TrainingGoal) = advance { it.copy(goal = value) }

    fun setEmphasis(value: TrainingEmphasis) = advance { it.copy(emphasis = value) }

    fun setBodyweight(kg: Double?) = update { it.copy(bodyweightKg = kg) }

    /**
     * Writes the plan.
     *
     * The only method here that touches the database. A second tap on this visit does not
     * add another week: the visit id is stable, and the applier refuses that id once it
     * has landed. A later setup visit gets a new id and may add a week.
     */
    fun applyPlan() {
        val started = error.mark()
        if (applying.value) return
        val blueprint = uiState.value.preview ?: return
        applying.value = true
        viewModelScope.launch {
            val result = try {
                runCatchingCancellable {
                    container.onboardingApplier.apply(
                        answers = answers.value,
                        blueprint = blueprint,
                        catalog = catalog.value,
                        weekStart = weekStart.value,
                        today = civilToday().toLocalDate(),
                        acceptanceId = acceptanceId,
                    )
                }.getOrElse {
                    ApplyPlanResult.Failed("Couldn’t build that plan. Your answers are saved — try again.")
                }
            } finally {
                applying.value = false
            }
            when (result) {
                is ApplyPlanResult.Applied -> {
                    pendingWeightUnit.value?.let { unit ->
                        runCatchingCancellable { container.preferencesRepository.setWeightUnit(unit) }
                            .onFailure { AppLog.w(TAG, "Saving the weight unit failed", it) }
                    }
                    runCatchingCancellable {
                        container.plannerRepository.publishPinnedWeek(
                            weekStart.value,
                            todayEpochDay(),
                        )
                    }.onFailure { AppLog.w(TAG, "Publishing the plan to Home failed", it) }
                    error.clearFrom(source = ERR_PLAN, before = started)
                    _finished.value = true
                }
                is ApplyPlanResult.Failed -> error.fail(source = ERR_PLAN, message = result.message)
            }
        }
    }

    private fun update(transform: (OnboardingAnswers) -> OnboardingAnswers) {
        answersDirty = true
        answers.value = transform(answers.value)
        error.dismiss()
        rememberDraft()
    }

    /** Mirror the step and the answers so a recreated process reopens where setup left off. */
    private val acceptanceId: String = savedStateHandle.get<String>(KEY_ACCEPTANCE)
        ?: UUID.randomUUID().toString().also { savedStateHandle[KEY_ACCEPTANCE] = it }

    private fun rememberDraft() {
        savedStateHandle[KEY_STEP] = step.value.name
        savedStateHandle[KEY_ANSWERS] = OnboardingAnswers.encodeDraft(answers.value)
    }

    /** Answer and move on. Single-choice questions do not need a separate Next tap. */
    private fun advance(transform: (OnboardingAnswers) -> OnboardingAnswers) {
        update(transform)
        next()
    }

    private data class Quad(
        val applying: Boolean,
        val error: String?,
        val existingProgram: Boolean,
        val weekStart: Weekday,
    )

    private companion object {
        const val KEY_STEP = "onboarding.step"
        const val KEY_ANSWERS = "onboarding.answers"
        const val KEY_WEIGHT_UNIT = "onboarding.weightUnit"
        const val KEY_ACCEPTANCE = "onboarding.acceptanceId"
    }

    /**
     * The flags that ride alongside the answers. A named type rather than a Triple, because
     * `flags.first` said nothing about which of three booleans it was.
     */
    private data class Flags(
        val applying: Boolean,
        val error: String?,
        val existingProgram: Boolean,
        val weekStart: Weekday,
        val weightUnit: WeightUnit,
    )
}

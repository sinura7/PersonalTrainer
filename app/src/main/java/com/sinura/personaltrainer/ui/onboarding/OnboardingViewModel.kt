package com.sinura.personaltrainer.ui.onboarding

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.data.repository.ProgramRepository
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.OnboardingAnswers
import com.sinura.personaltrainer.domain.ProgramCopy
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.logging.AppLog
import com.sinura.personaltrainer.testonly.WalkthroughOnboardingNavHook
import com.sinura.personaltrainer.util.ErrorSlot
import com.sinura.personaltrainer.util.runCatchingCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "PT/OnboardingVM"

/** [ErrorSlot] families: a success may clear only its own family's refusal. */
private const val ERR_CATALOG = "catalog"
private const val ERR_PLAN = "plan"

internal const val CATALOG_MISSING_MESSAGE =
    "Couldn't load the lift catalog. Try again."

/**
 * First launch is two steps: an optional weigh-in, then the Kinobody preview.
 *
 * An enum rather than an index so the screen cannot be on step 3 of 2.
 */
enum class OnboardingStep {
    BODYWEIGHT,
    PREVIEW,
    ;

    val isQuestion: Boolean get() = this != PREVIEW

    companion object {
        fun questionsFor(): List<OnboardingStep> = listOf(BODYWEIGHT)

        fun path(): List<OnboardingStep> = listOf(BODYWEIGHT, PREVIEW)
    }
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.BODYWEIGHT,
    val answers: OnboardingAnswers = OnboardingAnswers(),
    val applying: Boolean = false,
    val existingProgram: Boolean = false,
    val error: String? = null,
    /** Lift catalog still empty on preview. Seed in flight, not a silent disabled button. */
    val preparingPlan: Boolean = false,
    val catalogReady: Boolean = false,
    /** Display unit for the bodyweight wheel. Pending until apply; abandon leaves DataStore. */
    val weightUnit: WeightUnit = WeightUnit.LBS,
    /** Live catalog so the Kinobody preview can name lifts instead of placeholder ids. */
    val catalog: List<Exercise> = emptyList(),
) {
    val questionNumber: Int
        get() = if (step.isQuestion) 1 else 0

    val questionCount: Int get() = 1
}

/**
 * First launch writes the locked-in Kinobody 12-week plan.
 *
 * Nothing is written until "Use this plan". Backing out leaves the phone as it was.
 */
class OnboardingViewModel @JvmOverloads constructor(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
    container: AppDependencies = application.appContainer(),
) : AppViewModel(application, container) {
    private val step = MutableStateFlow(
        savedStateHandle.get<String>(KEY_STEP)
            ?.let { raw -> OnboardingStep.entries.firstOrNull { it.name == raw } }
            ?: OnboardingStep.BODYWEIGHT,
    )
    private val restoredAnswers: OnboardingAnswers? =
        savedStateHandle.get<String>(KEY_ANSWERS)?.let { OnboardingAnswers.decodeDraft(it) }
    private val answers = MutableStateFlow(restoredAnswers ?: OnboardingAnswers())
    private val applying = MutableStateFlow(false)
    private val error = ErrorSlot()
    private val existingProgram = MutableStateFlow(false)
    private val catalog: StateFlow<List<Exercise>> = container.exerciseRepository.observeAll()
        .catch { thrown ->
            AppLog.w(TAG, "Reading the catalog for setup failed", thrown)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val storedWeightUnit = MutableStateFlow(WeightUnit.LBS)
    private val pendingWeightUnit = MutableStateFlow<WeightUnit?>(
        savedStateHandle.get<String>(KEY_WEIGHT_UNIT)
            ?.let { raw -> WeightUnit.entries.firstOrNull { it.name == raw } },
    )
    private var answersDirty = restoredAnswers != null

    /** Test hook. Thrown before Kinobody is accepted so the screen can clear Building. */
    var throwBeforeAccept: Boolean = false

    val uiState: StateFlow<OnboardingUiState> = combine(
        step,
        answers,
        catalog,
        combine(
            combine(applying, error.messages, existingProgram) { busy, err, existing ->
                Triple(busy, err, existing)
            },
            storedWeightUnit,
            pendingWeightUnit,
        ) { triple, stored, pending ->
            Flags(
                applying = triple.first,
                error = triple.second,
                existingProgram = triple.third,
                weightUnit = pending ?: stored,
            )
        },
    ) { currentStep, currentAnswers, exercises, flags ->
        val preparingPlan = currentStep == OnboardingStep.PREVIEW &&
            exercises.isEmpty() &&
            flags.error == null
        OnboardingUiState(
            step = currentStep,
            answers = currentAnswers,
            applying = flags.applying,
            error = flags.error,
            preparingPlan = preparingPlan,
            catalogReady = exercises.isNotEmpty(),
            existingProgram = flags.existingProgram,
            weightUnit = flags.weightUnit,
            catalog = exercises,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(),
    )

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
        val path = OnboardingStep.path()
        val index = path.indexOf(step.value)
        if (index <= 0) {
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
        val path = OnboardingStep.path()
        val index = path.indexOf(step.value)
        val nextStep = when {
            index < 0 -> path.first()
            index < path.lastIndex -> path[index + 1]
            else -> step.value
        }
        step.value = nextStep
        rememberDraft()
        if (step.value == OnboardingStep.PREVIEW && catalog.value.isEmpty()) {
            retryCatalog()
        }
    }

    fun retryCatalog() {
        viewModelScope.launch {
            error.clearFrom(source = ERR_CATALOG)
            val seeded = runCatchingCancellable {
                container.dbMaintenance.seedCatalog()
                container.exerciseRepository.observeAll().first()
            }
            seeded.onSuccess { exercises ->
                if (exercises.isEmpty()) {
                    error.fail(source = ERR_CATALOG, message = CATALOG_MISSING_MESSAGE)
                }
            }.onFailure { thrown ->
                AppLog.w(TAG, "Retrying the catalog seed failed", thrown)
                error.fail(source = ERR_CATALOG, message = CATALOG_MISSING_MESSAGE)
            }
        }
    }

    fun dismissError() {
        error.dismiss()
    }

    fun setWeightUnit(unit: WeightUnit) {
        pendingWeightUnit.value = unit
        savedStateHandle[KEY_WEIGHT_UNIT] = unit.name
    }

    fun setBodyweight(kg: Double?) {
        answersDirty = true
        answers.value = answers.value.copy(bodyweightKg = kg)
        error.dismiss()
        rememberDraft()
    }

    /**
     * Writes the Kinobody cycle. A second tap on this visit does not start a second cycle.
     */
    fun applyPlan() {
        val started = error.mark()
        if (applying.value) return
        if (!uiState.value.catalogReady) return
        applying.value = true
        viewModelScope.launch {
            val result = try {
                runCatchingCancellable { acceptKinobody() }.getOrElse {
                    "Couldn't start that plan. Your answers are saved. Try again."
                }
            } finally {
                applying.value = false
            }
            if (result == null) {
                pendingWeightUnit.value?.let { unit ->
                    runCatchingCancellable { container.preferencesRepository.setWeightUnit(unit) }
                        .onFailure { AppLog.w(TAG, "Saving the weight unit failed", it) }
                }
                runCatchingCancellable {
                    val weekStart = container.preferencesRepository.schedulePreferences.first().weekStart
                    container.plannerRepository.publishPinnedWeek(weekStart, todayEpochDay())
                }.onFailure { AppLog.w(TAG, "Publishing the plan to Home failed", it) }
                error.clearFrom(source = ERR_PLAN, before = started)
                _finished.value = true
            } else {
                error.fail(source = ERR_PLAN, message = result)
            }
        }
    }

    private suspend fun acceptKinobody(): String? {
        if (throwBeforeAccept) error("accept threw before it could catch")
        if (catalog.value.isEmpty()) {
            container.dbMaintenance.seedCatalog()
        }
        val today = todayEpochDay()
        answers.value.bodyweightKg?.let { kg ->
            container.preferencesRepository.recordBodyweight(kg, today)
        }
        val active = container.programRepository.active()
        if (active == null) {
            val proposed = container.programRepository.proposeKinobody(
                startEpochDay = today,
                gymId = GymDisplay.COTRELLE_ID,
            )
            when (container.programRepository.accept(proposed.id, sessionLive = false)) {
                is ProgramRepository.AcceptOutcome.Accepted -> Unit
                ProgramRepository.AcceptOutcome.LiveSession ->
                    return ProgramCopy.LIVE_SESSION_BLOCKS
                ProgramRepository.AcceptOutcome.MissingProposal ->
                    return "That plan is no longer waiting. Try again."
            }
        }
        container.preferencesRepository.setOnboardingComplete(true)
        return null
    }

    private fun rememberDraft() {
        savedStateHandle[KEY_STEP] = step.value.name
        savedStateHandle[KEY_ANSWERS] = OnboardingAnswers.encodeDraft(answers.value)
    }

    private data class Flags(
        val applying: Boolean,
        val error: String?,
        val existingProgram: Boolean,
        val weightUnit: WeightUnit,
    )

    private companion object {
        const val KEY_STEP = "onboarding.step"
        const val KEY_ANSWERS = "onboarding.answers"
        const val KEY_WEIGHT_UNIT = "onboarding.weightUnit"
    }
}

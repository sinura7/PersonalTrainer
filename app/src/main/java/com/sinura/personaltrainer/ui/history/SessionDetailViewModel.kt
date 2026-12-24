package com.sinura.personaltrainer.ui.history

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.AppContainer
import com.sinura.personaltrainer.data.draft.FinishedSetDraft
import com.sinura.personaltrainer.data.draft.FinishedSetDrafts
import com.sinura.personaltrainer.data.draft.CompletedNoteKind
import com.sinura.personaltrainer.data.draft.CompletedNoteOwner
import com.sinura.personaltrainer.data.draft.CompletedNotesDrafts
import com.sinura.personaltrainer.ui.components.CompletedNotesForm
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.data.local.entity.SetLogEntity
import com.sinura.personaltrainer.data.repository.RepeatOutcome
import com.sinura.personaltrainer.data.repository.WorkoutRepository
import com.sinura.personaltrainer.domain.CompletedTrainingDetailLoad
import com.sinura.personaltrainer.domain.SetLogRules
import com.sinura.personaltrainer.domain.SetLog
import com.sinura.personaltrainer.domain.FinishedSessionEdits
import com.sinura.personaltrainer.domain.WorkoutSetSave
import com.sinura.personaltrainer.domain.WorkoutSetValues
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymVisit
import com.sinura.personaltrainer.domain.WorkoutSession
import com.sinura.personaltrainer.logging.AppLog
import com.sinura.personaltrainer.ui.components.NotesSaveState
import com.sinura.personaltrainer.ui.workout.FloorSessionNotes
import com.sinura.personaltrainer.ui.workout.FloorSetSaves
import com.sinura.personaltrainer.ui.workout.WorkoutSaveState
import com.sinura.personaltrainer.workout.SavedStateWorkoutSave
import com.sinura.personaltrainer.workout.WorkoutDraftCache
import com.sinura.personaltrainer.util.ErrorSlot
import com.sinura.personaltrainer.util.runCatchingCancellable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.UUID

private const val TAG = "PT/SessionDetailViewModel"

/** [ErrorSlot] families: a success may clear only its own family's refusal. */
private const val ERR_REPEAT = "repeat"
private const val ERR_DETAIL = "detail"
private const val ERR_SET_SAVE = "set-save"

data class SessionDetailUiState(
    val isLoading: Boolean = true,
    val missing: Boolean = false,
    val failed: Boolean = false,
    val session: WorkoutSession? = null,
    val notes: String = "",
    val notesSave: NotesSaveState = NotesSaveState(),
    val notesExiting: Boolean = false,
    val pendingGymEdit: PendingGymEdit = PendingGymEdit.Unchanged,
    val gyms: List<Gym> = emptyList(),
    val gymsReady: Boolean = false,
)

sealed interface PendingGymEdit {
    data object Unchanged : PendingGymEdit
    data class Selected(val gymId: String?) : PendingGymEdit
}

internal fun effectiveSessionGymId(sessionGymId: String?, pending: PendingGymEdit): String? = when (pending) {
    PendingGymEdit.Unchanged -> sessionGymId
    is PendingGymEdit.Selected -> pending.gymId
}

/**
 * Resolve the gym a saved session should show. A missing catalog row is not Unassigned:
 * Unassigned is only the honest label when the session itself has no gym id.
 */
internal fun resolvedSessionGym(gymId: String?, gyms: List<Gym>): Gym? =
    gymId?.let { id -> gyms.firstOrNull { it.id == id } }

internal fun sessionGymDisplayName(gymId: String?, gym: Gym?, unassignedLabel: String): String = when {
    gymId == null -> unassignedLabel
    gym != null -> gym.name
    else -> gymId
}

/**
 * A finished session, now writable.
 *
 * Every write here is deliberately narrow — set fields, notes, the session's existence — and
 * every one of them goes through a repository method that refuses to touch a timestamp. What
 * the screen can change is what a lifter can get wrong; what it cannot change is when any of
 * it happened.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionDetailViewModel internal constructor(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
    container: AppDependencies,
    private val drafts: CompletedNotesDrafts?,
    private val setDrafts: FinishedSetDrafts? = (container as? AppContainer)?.finishedSetDrafts,
) : AppViewModel(application, container) {
    @JvmOverloads constructor(application: Application, savedStateHandle: SavedStateHandle, container: AppDependencies = application.appContainer()) :
        this(application, savedStateHandle, container, (container as? AppContainer)?.completedNotesDrafts)
    private val sessionId: String = savedStateHandle.get<String>("sessionId").orEmpty()
    private var completedOwnerVerified = savedStateHandle.get<Boolean>("completed.notes.ownerVerified.v1") == true

    private fun retainCompletedOwner() {
        completedOwnerVerified = true
        savedStateHandle["completed.notes.ownerVerified.v1"] = true
    }

    internal val summaryNeedsRefresh: Boolean
        get() = savedStateHandle.get<Boolean>("history.summaryDirty.v1") == true

    private fun markSummaryChanged() {
        savedStateHandle["history.summaryDirty.v1"] = true
    }

    private fun acknowledgeNotesChange() {
        markSummaryChanged()
        savedStateHandle.remove<String>("history.notesChangeBaseline.v1")
    }

    private fun acknowledgeSetCorrection(command: WorkoutSetSave, row: SetLogEntity) {
        if (command.sessionId != sessionId || row.sessionId != sessionId || row.id != command.setId) return
        val stored = WorkoutSetValues(
            weightKg = row.weightKg, reps = row.reps, rpe = row.rpe,
            isWarmup = row.isWarmup, durationSeconds = row.durationSeconds,
        )
        if (command.original != stored) markSummaryChanged()
    }

    private val retryNonce = MutableStateFlow(0)

    private val load: StateFlow<CompletedTrainingDetailLoad<WorkoutSession>> =
        retryNonce.flatMapLatest {
            flow {
                emit(CompletedTrainingDetailLoad.loading())
                emitAll(
                    container.workoutRepository.observeSessionHealth(sessionId)
                        .map { health -> CompletedTrainingDetailLoad.from(health) },
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CompletedTrainingDetailLoad.loading(),
        )

    private val notesOwner = Any()
    private val sessionNotes: FloorSessionNotes = FloorSessionNotes(
        sessionId = sessionId,
        write = { notes ->
            if (completedOwnerVerified && drafts != null) completedNotes.save(notes)
            else container.workoutDraftCache.withNotesWrite(sessionId) {
                container.workoutRepository.updateSessionNotes(sessionId, notes)
            }
        },
        readStored = { container.workoutRepository.getSession(sessionId)?.notes },
        onConfirmedChange = ::acknowledgeNotesChange,
        onChangeAttempt = { baseline ->
            if (!summaryNeedsRefresh && savedStateHandle.get<String>("history.notesChangeBaseline.v1") == null) {
                savedStateHandle["history.notesChangeBaseline.v1"] = baseline
            }
        },
        onUnconfirmed = { pending, busy, notes ->
            val live = !completedOwnerVerified && load.value.value?.isFinished != true
            if (live && pending) container.workoutDraftCache.putSessionNotes(sessionId, notes)
            container.workoutDraftCache.markNotesPending(
                sessionId = sessionId, owner = notesOwner, pending = live && pending, busy = busy, notes = notes,
            )
        },
    )
    private val completedNotes: CompletedNotesForm = CompletedNotesForm(
        store = drafts.takeIf { sessionId.isNotBlank() }, owner = CompletedNoteOwner(CompletedNoteKind.STRENGTH, sessionId),
        saved = savedStateHandle, scope = viewModelScope,
        restoreText = sessionNotes::restore,
        resetText = sessionNotes::resetAfterPrivateDiscard,
        onRecoveredSaved = ::acknowledgeNotesChange,
        onRecoveredDraft = ::retainCompletedOwner,
    )
    internal val notesRecovery = completedNotes.state
    internal val durableCompletedNotes: Boolean get() = drafts != null && completedOwnerVerified
    internal fun retryPrivateNotes() { if (!notesExitIsActive()) completedNotes.retryPrivate() }
    internal fun discardPrivateNotes() {
        if (!canBeginNotesExit() || sessionNotes.saveState.value.busy || !completedNotes.beginDiscard()) return
        sessionNotes.abandonPendingWrites()
        viewModelScope.launch {
            if (!completedNotes.discard()) sessionNotes.resumeAfterFailedDiscard()
        }
    }

    private val errors = ErrorSlot()
    val error: StateFlow<String?> = errors.messages

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private val _navigateToSession = MutableStateFlow<String?>(null)
    val navigateToSession: StateFlow<String?> = _navigateToSession.asStateFlow()

    private val _blockedRepeat = MutableStateFlow<RepeatOutcome.Blocked?>(null)
    val blockedRepeat: StateFlow<RepeatOutcome.Blocked?> = _blockedRepeat.asStateFlow()

    private val _deletedSet = MutableStateFlow<WorkoutRepository.DeletedSet?>(null)
    private val mutating = AtomicBoolean(false)
    val deletedSet: StateFlow<WorkoutRepository.DeletedSet?> = _deletedSet.asStateFlow()
    // History has its own operation owner; it never borrows a live workout's pending save.
    private val savedSetExit = SavedStateWorkoutSave(savedStateHandle, "history.setExit.v1")
    private val _setEditorExit = MutableStateFlow(savedSetExit.read(sessionId))
    internal val setEditorExit: StateFlow<WorkoutSetSave?> = _setEditorExit.asStateFlow()
    private var cancelPendingSet = false
    private val savedEditOriginal = SavedStateWorkoutSave(savedStateHandle, "history.editorOriginal.v1")
    private val _editorOriginal = MutableStateFlow(savedEditOriginal.read(sessionId))
    internal val editorOriginal: StateFlow<WorkoutSetSave?> = _editorOriginal.asStateFlow()
    internal val finishedSetForm: FinishedSetForm? = setDrafts?.let { store ->
        FinishedSetForm(store = store, sessionId = sessionId, scope = viewModelScope,
            operationPending = { historySaves.pending || notesExitIsActive() || mutating.get() },
            onPending = { command ->
                try { historySaves.restorePrivate(command) } catch (failure: Exception) {
                    historySaves.restorationUnavailable()
                    throw failure
                }
                viewModelScope.launch { historySaves.reconcile(command, retryWrite = false) }
            })
    }
    internal val finishedSetState: StateFlow<FinishedSetFormState> = finishedSetForm?.recovery
        ?: MutableStateFlow(FinishedSetFormState(ready = true))
    private val historySaves: FloorSetSaves = FloorSetSaves(
        sessionId = sessionId,
        cache = WorkoutDraftCache(),
        saved = SavedStateWorkoutSave(savedStateHandle, "history.pendingSet.v1"),
        write = { command -> finishedSetForm?.write(command) ?: container.workoutRepository.saveFinishedSet(command) },
        inspect = { command ->
            val receipt = container.workoutRepository.inspectFinishedSetSaveReceipt(command)
            receipt.row?.let { acknowledgeSetCorrection(command, it) }
            finishedSetForm?.inspect(command) ?: receipt.resolution
        },
        // Inspection establishes the finished owner from Room, and the write checks
        // it again transactionally. A degraded display observer cannot block Retry.
        sessionFound = { true },
        onSaved = { command, result, _ ->
            result?.row?.let { acknowledgeSetCorrection(command, it) }
            finishedSetForm?.acknowledgeSaved()
            finishSetEditor(command)
        },
        onReleased = { command, conflict -> if (cancelPendingSet || conflict) {
            finishedSetForm?.hideKept()
            finishSetEditor(command)
        } },
        onRejected = {},
        beforeRelease = { command -> finishedSetForm?.release(command) },
        afterSaved = { command -> finishedSetForm?.settle(command) },
        onSettlementUnavailable = { finishedSetForm?.cleanupFailed() },
    )
    internal val setSave: StateFlow<WorkoutSaveState> = historySaves.operation
    private val notesExitPending = MutableStateFlow(false)
    private val _notesExitRequested = MutableStateFlow(false)
    val notesExitRequested: StateFlow<Boolean> = _notesExitRequested.asStateFlow()
    private val notesExiting = combine(notesExitPending, _notesExitRequested, _navigateToSession) { pending, back, target ->
        pending || back || target != null
    }
    private val pendingGymEdit = MutableStateFlow<PendingGymEdit>(PendingGymEdit.Unchanged)

    private data class GymCatalog(val gyms: List<Gym> = emptyList(), val ready: Boolean = false)

    private val gymCatalog: StateFlow<GymCatalog> =
        container.gymRepository.observeGyms()
            .map { GymCatalog(gyms = it, ready = true) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GymCatalog())

    val gyms: StateFlow<List<Gym>> =
        gymCatalog.map { it.gyms }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val repeatGymId = MutableStateFlow<String?>(null)
    val pickedRepeatGymId: StateFlow<String?> = repeatGymId.asStateFlow()
    private val repeatGyms = MutableStateFlow<List<Gym>>(emptyList())
    val gymsForRepeat: StateFlow<List<Gym>> = repeatGyms.asStateFlow()
    private val repeatGymVisits = MutableStateFlow<Map<String?, GymVisit>>(emptyMap())
    val gymVisitsForRepeat: StateFlow<Map<String?, GymVisit>> = repeatGymVisits.asStateFlow()

    fun pickRepeatGym(gymId: String) {
        repeatGymId.value = gymId
    }

    fun clearRepeatGymPick() {
        repeatGymId.value = null
    }

    val uiState: StateFlow<SessionDetailUiState> = combine(
        load, sessionNotes.text, sessionNotes.saveState, notesExiting, pendingGymEdit,
    ) { load, typed, save, exiting, pendingGym ->
        SessionDetailUiState(
            isLoading = load.isLoading,
            missing = load.missing,
            failed = load.failed,
            session = load.value,
            notes = typed,
            notesSave = save,
            notesExiting = exiting,
            pendingGymEdit = pendingGym,
        )
    }.combine(container.workoutDraftCache.finishing) { state, finishing ->
        state.copy(notesExiting = state.notesExiting || sessionId in finishing)
    }.combine(gymCatalog) { state, catalog ->
        state.copy(
            gyms = catalog.gyms,
            gymsReady = catalog.ready,
            isLoading = state.isLoading || (!state.failed && !state.missing && state.session != null && !catalog.ready),
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SessionDetailUiState(),
        )

    init {
        viewModelScope.launch {
            container.gymRepository.observeActiveGyms().collect { repeatGyms.value = it }
        }
        viewModelScope.launch {
            container.gymRepository.observeVisits().collect { repeatGymVisits.value = it }
        }
        finishedSetForm?.start()
        finishedSetForm?.let { form ->
            viewModelScope.launch {
                form.awaitInitial()
                historySaves.keepRestored()?.takeIf { !form.privateCommandRestored }?.let { command ->
                    runCatchingCancellable {
                        form.recoverFramework(command)
                        historySaves.reconcile(command, retryWrite = false)
                    }.onFailure { historySaves.restorationUnavailable() }
                }
            }
        }
        if (completedOwnerVerified) completedNotes.start()
        val completed = _setEditorExit.value
        if (completed != null) historySaves.clear(completed)
        else if (finishedSetForm == null) historySaves.keepRestored()?.let { command ->
            // Inspect on recreation; restoring state never silently repeats a write.
            viewModelScope.launch { historySaves.reconcile(command, retryWrite = false) }
        }
        viewModelScope.launch {
            load.collect { load ->
                if (load.missing || load.failed) {
                    // A fresh entry may have no framework state. Inspect private completed
                    // notes read-only so a missing/unavailable owner cannot hide the draft.
                    completedNotes.start()
                    completedNotes.awaitInitial()
                }
                if (load.missing) sessionNotes.sessionMissing()
                val current = load.value ?: return@collect
                if (current.isFinished) {
                    retainCompletedOwner()
                    completedNotes.start()
                    completedNotes.awaitInitial()
                    completedNotes.dataAvailable()
                }
                sessionNotes.sessionRead(current.notes)
                // Room may acknowledge a committed write after its direct readback failed.
                // The token also survives owner reconstruction; ordinary hydration is not a change.
                val baseline = savedStateHandle.get<String>("history.notesChangeBaseline.v1")
                if (!load.failed && current.id == sessionId && baseline != null &&
                    baseline != current.notes.trim()) acknowledgeNotesChange()
            }
        }
        viewModelScope.launch { sessionNotes.writeOnTypingPause() }
    }

    fun setNotes(value: String) {
        if (notesExitIsActive()) return
        if (durableCompletedNotes) {
            if (!notesRecovery.value.ready) return
            if (!completedNotes.edit(value)) return
        }
        container.workoutDraftCache.editSessionNotes(sessionId) { sessionNotes.edit(value) }
    }

    /** Flushes the debounce tail before this back-stack entry is removed. */
    fun persistNotesForExit() {
        viewModelScope.launch { sessionNotes.writeNow() }
    }

    fun retryNotesSave() {
        if (sessionNotes.beginRetry()) viewModelScope.launch { sessionNotes.retryNow() }
    }

    private val _notesExitBlocked = MutableStateFlow(false)
    val notesExitBlocked: StateFlow<Boolean> = _notesExitBlocked.asStateFlow()
    private var pendingNotesExit: NotesExitIntent? = null

    private sealed class NotesExitIntent {
        object Back : NotesExitIntent()
        object Repeat : NotesExitIntent()
        data class Resume(val sessionId: String) : NotesExitIntent()
    }

    fun requestNotesExit(leaveWithoutChanges: Boolean = false) {
        beginNotesExit(pendingNotesExit ?: NotesExitIntent.Back, leaveWithoutChanges)
    }

    private fun notesExitIsActive(): Boolean =
        notesExitPending.value || _notesExitRequested.value || _navigateToSession.value != null

    private fun canBeginNotesExit(): Boolean = !notesExitIsActive() && !mutating.get() && !setOperationOwned()

    /** Retry keeps the original destination; no new session or navigation precedes notes. */
    private fun beginNotesExit(intent: NotesExitIntent, leaveWithoutChanges: Boolean = false) {
        if (!canBeginNotesExit() || completedNotes.isDiscarding) return
        if (leaveWithoutChanges && sessionNotes.saveState.value.busy) return
        if (leaveWithoutChanges && intent == NotesExitIntent.Back && !durableCompletedNotes) {
            if (!sessionNotes.abandonPendingWrites()) return
            pendingNotesExit = null
            _notesExitBlocked.value = false
            _notesExitRequested.value = true
            return
        }
        pendingNotesExit = intent
        _notesExitBlocked.value = false
        notesExitPending.value = true
        viewModelScope.launch {
            try {
                val saved = if (leaveWithoutChanges && !durableCompletedNotes) sessionNotes.discardDraftForForward()
                    else if (leaveWithoutChanges) false else sessionNotes.writeNow()
                val ready = if (durableCompletedNotes && (!saved || completedNotes.hasUnfinished))
                    completedNotes.keepForExit(sessionNotes.text.value) else saved
                if (ready) {
                    pendingNotesExit = null
                    when (intent) {
                        NotesExitIntent.Back -> _notesExitRequested.value = true
                        NotesExitIntent.Repeat -> repeatAfterNotes()
                        is NotesExitIntent.Resume -> {
                            notesExitPending.value = false
                            _navigateToSession.value = intent.sessionId
                        }
                    }
                } else {
                    _notesExitBlocked.value = true
                }
            } finally {
                notesExitPending.value = false
            }
        }
    }

    fun onNotesExitHandled() {
        _notesExitRequested.value = false
    }

    fun keepEditingNotes() {
        if (notesExitPending.value) return
        pendingNotesExit = null
        _notesExitBlocked.value = false
    }

    /** Re-subscribe after a failed load. A no-op unless the last read actually threw. */
    fun retry() {
        if (!load.value.failed) return
        retryNonce.value += 1
    }

    internal fun saveCorrection(
        setId: String, weightKg: Double, reps: Int, rpe: Int?, isWarmup: Boolean, durationSeconds: Int?,
    ) {
        if (!canSaveSet() || finishedSetForm?.allowsInput() == false) return
        val displayed = uiState.value.session?.sets?.firstOrNull { it.id == setId }
        val snapshot = finishedSetState.value.draft?.original?.takeIf { it.editing && it.setId == setId }
            ?: _editorOriginal.value?.takeIf { it.setId == setId }
        val original = displayed?.let { row -> snapshot?.let { frozen ->
            row.copy(sessionId = frozen.sessionId, exerciseId = frozen.exerciseId,
                weightKg = frozen.values.weightKg, reps = frozen.values.reps, rpe = frozen.values.rpe,
                isWarmup = frozen.values.isWarmup, completedAt = frozen.completedAt, durationSeconds = frozen.values.durationSeconds)
        } ?: row }
        if (original == null) {
            errors.fail(ERR_SET_SAVE, "That set is no longer available.")
            return
        }
        val timed = original.reps < 1 && (original.durationSeconds ?: 0) > 0
        if (!validEditorEffort(rpe, isWarmup, timed || reps == 0)) return
        val values = WorkoutSetValues(weightKg, if (timed) original.reps else reps, rpe, isWarmup, durationSeconds ?: original.durationSeconds)
        finishedSetForm?.update(values)
        startSetSave(WorkoutSetSave(
            sessionId = sessionId, exerciseId = original.exerciseId, setId = original.id, completedAt = original.completedAt,
            values = values,
            original = WorkoutSetValues.from(original),
        ))
    }

    /** Freeze the row the editor actually opened, before any later observation replaces it. */
    internal fun beginSetEdit(set: SetLog): Boolean {
        if (!canSaveSet() || set.sessionId != sessionId) return false
        val original = WorkoutSetSave(set.sessionId, set.exerciseId, set.id, set.completedAt, WorkoutSetValues.from(set))
        val session = uiState.value.session ?: return false
        val owned = original.copy(original = original.values)
        if (finishedSetForm?.begin(FinishedSetDraft(FinishedSetDrafts.stamp(session), owned, owned.values)) == false) return false
        savedEditOriginal.write(original)
        _editorOriginal.value = original
        return true
    }

    internal fun beginAdditionalSet(exerciseId: String): Boolean {
        if (!canSaveSet()) return false
        val session = uiState.value.session?.takeIf { it.isFinished } ?: return false
        val retained = finishedSetState.value.draft?.takeIf { !it.original.editing && it.original.exerciseId == exerciseId }
        if (retained != null) return finishedSetForm?.begin(retained) != false
        val previous = session.setsFor(exerciseId).lastOrNull()
        val original = WorkoutSetSave(sessionId = sessionId, exerciseId = exerciseId, setId = UUID.randomUUID().toString(),
            completedAt = FinishedSessionEdits.timestampForAddedSet(session.startedAt, checkNotNull(session.finishedAt), session.sets.maxOfOrNull { it.completedAt }),
            values = WorkoutSetValues(previous?.weightKg ?: 0.0, previous?.reps ?: 5, null, false, null))
        return finishedSetForm?.begin(FinishedSetDraft(FinishedSetDrafts.stamp(session), original, original.values)) != false
    }

    internal fun closeHistoricalEditor(onKept: () -> Unit) {
        val form = finishedSetForm
        if (form == null) onKept() else {
            if (historySaves.operation.value.busy || notesExitIsActive() || mutating.get() || form.isClosing) return
            val pending = historySaves.operation.value.command
            val kept: () -> Unit = {
                pending?.let { historySaves.clear(it) }
                onKept()
            }
            form.close(onKept = kept, pending = pending)
        }
    }
    internal fun discardHistoricalEditor(onDiscarded: () -> Unit) {
        val form = finishedSetForm
        if (form == null) { onDiscarded(); return }
        if (historySaves.operation.value.busy || notesExitIsActive() || form.isClosing || !mutating.compareAndSet(false, true)) return
        viewModelScope.launch {
            var accepted = false
            try {
                val framework = historySaves.operation.value.command
                val private = form.retainedCommand
                // Explicit abandonment is private-only. Establish both uncertain identities
                // first, so unavailable reads cannot masquerade as unsaved training.
                for (command in listOfNotNull(framework, private).distinct()) {
                    val receipt = container.workoutRepository.inspectFinishedSetSaveReceipt(command)
                    receipt.row?.let { acknowledgeSetCorrection(command, it) }
                }
                form.discardAfterInspection()
                framework?.let { historySaves.clear(it) }
                savedEditOriginal.clear()
                _editorOriginal.value = null
                accepted = true
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                form.recoveryFailed("Could not confirm the saved sets. Your unfinished edit is retained. Read again before discarding.")
                historySaves.restorationUnavailable()
            } finally { mutating.set(false) }
            if (accepted) onDiscarded()
        }
    }
    internal fun retryHistoricalDraft() {
        if (historySaves.operation.value.busy || notesExitIsActive() || mutating.get()) return
        finishedSetForm?.readAgain(allowPending = true)
    }


    internal fun dismissSetEdit(setId: String) {
        if (historySaves.pending || _editorOriginal.value?.setId != setId) return
        savedEditOriginal.clear()
        _editorOriginal.value = null
        errors.clearFrom(ERR_SET_SAVE)
    }

    internal fun saveAdditionalSet(exerciseId: String, weightKg: Double, reps: Int, rpe: Int?, isWarmup: Boolean) {
        if (!canSaveSet() || finishedSetForm?.allowsInput() == false) return
        val session = uiState.value.session?.takeIf { it.isFinished } ?: return
        if (!validEditorEffort(rpe, isWarmup, isHold = false)) return
        finishedSetForm?.let { form ->
            val draft = form.recovery.value.draft ?: return
            if (draft.original.editing || draft.original.exerciseId != exerciseId) return
            val values = WorkoutSetValues(weightKg, reps, rpe, isWarmup, null)
            form.update(values)
            startSetSave(draft.original.copy(values = values))
            return
        }
        startSetSave(WorkoutSetSave(
            sessionId, exerciseId, UUID.randomUUID().toString(),
            FinishedSessionEdits.timestampForAddedSet(session.startedAt, checkNotNull(session.finishedAt), session.sets.maxOfOrNull { it.completedAt }),
            WorkoutSetValues(weightKg, reps, rpe, isWarmup, null),
        ))
    }

    private fun canSaveSet(): Boolean = !historySaves.pending && _setEditorExit.value == null &&
        !mutating.get() && !notesExitIsActive() && finishedSetForm?.canBegin() != false

    private fun setOperationOwned(): Boolean = historySaves.pending || _setEditorExit.value != null || finishedSetForm?.isClosing == true

    private fun validEditorEffort(rpe: Int?, isWarmup: Boolean, isHold: Boolean): Boolean {
        val violation = SetLogRules.validateEffort(rpe, isWarmup, isHold) ?: return true
        errors.fail(ERR_SET_SAVE, violation)
        return false
    }

    private fun startSetSave(command: WorkoutSetSave) {
        errors.clearFrom(ERR_SET_SAVE)
        cancelPendingSet = false
        historySaves.freeze(command)
        viewModelScope.launch { historySaves.persist(command) }
    }

    internal fun retrySetSave() {
        if (finishedSetForm?.isClosing == true || notesExitIsActive() || mutating.get()) return
        val command = historySaves.beginRetry() ?: return
        cancelPendingSet = false
        viewModelScope.launch { historySaves.reconcile(command, retryWrite = true) }
    }

    /** Cancel/Edit first establish whether the frozen write already committed. */
    internal fun releaseSetSave(cancel: Boolean) {
        if (finishedSetForm?.isClosing == true || notesExitIsActive() || mutating.get()) return
        val command = historySaves.beginEdit() ?: return
        cancelPendingSet = cancel
        viewModelScope.launch { historySaves.reconcile(command, retryWrite = false, releaseUnwritten = true) }
    }

    private fun finishSetEditor(command: WorkoutSetSave) {
        // Persist acknowledgement before clearing the pending command: recreation in this
        // window must close the same editor rather than insert an additional set again.
        // Clear the pending command before publishing the exit. Observers of the exit
        // (the next delete, a recreated screen) otherwise still see the save as owned.
        savedSetExit.write(command)
        historySaves.clear(command)
        _setEditorExit.value = command
        errors.clearFrom(ERR_SET_SAVE)
    }

    internal fun onSetEditorExitHandled(command: WorkoutSetSave) {
        if (_setEditorExit.value != command) return
        savedSetExit.clear()
        _setEditorExit.value = null
        if (_editorOriginal.value?.setId == command.setId) {
            savedEditOriginal.clear()
            _editorOriginal.value = null
        }
    }

    fun updateSet(
        setId: String,
        weightKg: Double,
        reps: Int,
        rpe: Int?,
        isWarmup: Boolean,
        durationSeconds: Int? = null,
    ) {
        if (setOperationOwned()) return
        // Effort follows the original timed type, even if the generic rep editor was
        // nudged. Supported older timed rows can have a nonpositive rep representation.
        val original = uiState.value.session?.sets?.firstOrNull { it.id == setId }
        val timedOriginal = original != null && original.reps < 1 && (original.durationSeconds ?: 0) > 0
        SetLogRules.validateEffort(rpe = rpe, isWarmup = isWarmup, isHold = timedOriginal || reps == 0)?.let { missing ->
            report(IllegalArgumentException(missing), missing)
            return
        }
        viewModelScope.launch {
            runCatchingCancellable {
                container.workoutRepository.updateSet(
                    setId = setId,
                    weightKg = weightKg,
                    reps = reps,
                    rpe = rpe,
                    isWarmup = isWarmup,
                    durationSeconds = durationSeconds,
                )
            }.onFailure { report(it, "Could not save that set. Try again.") }
        }
    }

    private val inlinePending = linkedMapOf<String, InlineSetEdit>()
    private val inlineJobs = mutableMapOf<String, Job>()
    private val inlineWriting = mutableSetOf<String>()
    private val _inlinePendingIds = MutableStateFlow<Set<String>>(emptySet())

    /** Sets with a nudge not yet written; their rows keep the shown value instead of resyncing. */
    val inlinePendingIds: StateFlow<Set<String>> = _inlinePendingIds.asStateFlow()

    /**
     * v4 V5: a stepper nudge on a saved set. The newest value wins and is written through the
     * repository's updateSet after [INLINE_DEBOUNCE_MS], one write per set per pause.
     */
    internal fun nudgeSet(set: SetLog, weightKg: Double, reps: Int) {
        inlineJobs.remove(set.id)?.cancel()
        inlinePending[set.id] = InlineSetEdit(set.id, weightKg, reps, set.rpe, set.isWarmup, set.durationSeconds)
        retainInlinePending()
        inlineJobs[set.id] = viewModelScope.launch {
            delay(INLINE_DEBOUNCE_MS)
            inlineJobs.remove(set.id)
            writeInline(set.id)
        }
    }

    /** Done, leaving the screen (ON_STOP) or a restore after process death writes every pending nudge at once. */
    fun pickGym(gymId: String?) {
        pendingGymEdit.value = PendingGymEdit.Selected(gymId)
    }

    fun commitPendingGym() {
        val session = uiState.value.session ?: return
        val pending = pendingGymEdit.value
        if (pending is PendingGymEdit.Unchanged) return
        val target = (pending as PendingGymEdit.Selected).gymId
        if (target == session.gymId) {
            pendingGymEdit.value = PendingGymEdit.Unchanged
            return
        }
        viewModelScope.launch {
            runCatchingCancellable {
                container.workoutRepository.moveSessionToGym(session.id, target)
            }.onSuccess {
                pendingGymEdit.value = PendingGymEdit.Unchanged
                markSummaryChanged()
            }.onFailure {
                report(it, "Could not change the gym. Try again.")
            }
        }
    }

    internal fun flushInlineEdits() {
        inlineJobs.values.forEach { it.cancel() }
        inlineJobs.clear()
        inlinePending.keys.toList().forEach(::writeInline)
    }

    /** A delete is starting: stop the timer so the nudge cannot write mid-delete, but keep it. */
    private fun pauseInline(setId: String) {
        inlineJobs.remove(setId)?.cancel()
    }

    /** The delete landed: a nudge pending on the set must not write after it is gone. */
    private fun dropInline(setId: String) {
        inlineJobs.remove(setId)?.cancel()
        if (inlinePending.remove(setId) != null) retainInlinePending()
    }

    private fun writeInline(setId: String) {
        val edit = inlinePending[setId] ?: return
        // One write per set at a time; the running write re-checks for a newer nudge when it returns.
        if (setId in inlineWriting) return
        // Another save owns the screen: keep the nudge pending so the next flush writes it.
        if (setOperationOwned()) {
            errors.fail(source = ERR_DETAIL, message = getApplication<Application>().getString(R.string.session_set_save_failed))
            return
        }
        val original = uiState.value.session?.sets?.firstOrNull { it.id == setId }
        val timedOriginal = original != null && original.reps < 1 && (original.durationSeconds ?: 0) > 0
        val violation = SetLogRules.validateEffort(
            rpe = edit.rpe, isWarmup = edit.isWarmup, isHold = timedOriginal || edit.reps == 0,
        )
        if (violation != null) {
            inlinePending.remove(setId)
            retainInlinePending()
            // Retrying cannot fix the effort rule, so the nudge is dropped and the rule is said.
            report(IllegalArgumentException(violation), violation)
            return
        }
        // Not a child of viewModelScope: a flush from onDispose or ON_STOP still lands when the
        // view model is cleared right after.
        // The nudge stays pending (rows keep the shown value, process death keeps it) until
        // updateSet returns.
        inlineWriting += setId
        viewModelScope.launch(NonCancellable) {
            runCatchingCancellable {
                container.workoutRepository.updateSet(
                    setId = edit.setId,
                    weightKg = edit.weightKg,
                    reps = edit.reps,
                    rpe = edit.rpe,
                    isWarmup = edit.isWarmup,
                    durationSeconds = edit.durationSeconds,
                )
            }.onSuccess {
                inlineWriting -= setId
                if (inlinePending[setId] == edit) {
                    inlinePending.remove(setId)
                    retainInlinePending()
                } else if (setId in inlinePending && setId !in inlineJobs) {
                    // A newer nudge arrived and its timer already fired while this one ran.
                    writeInline(setId)
                }
            }.onFailure { thrown ->
                inlineWriting -= setId
                // The set was deleted (its nudge dropped) while this write ran: nothing to retry or report.
                if (setId !in inlinePending) return@onFailure
                // The edit (or a newer nudge) is still pending, so the next flush retries it.
                report(thrown, getApplication<Application>().getString(R.string.session_set_save_failed))
            }
        }
    }

    private fun retainInlinePending() {
        savedStateHandle[INLINE_PENDING_KEY] = ArrayList(inlinePending.values.map(InlineSetEdit::encode))
        _inlinePendingIds.value = inlinePending.keys.toSet()
    }

    private fun restoreInlinePending() {
        val saved = savedStateHandle.get<ArrayList<String>>(INLINE_PENDING_KEY).orEmpty()
        saved.mapNotNull(InlineSetEdit::decode).forEach { inlinePending[it.setId] = it }
        if (inlinePending.isNotEmpty()) flushInlineEdits()
    }

    // After the inline fields above exist: a restored process writes what the last one left pending.
    init {
        restoreInlinePending()
    }

    fun addSet(exerciseId: String, weightKg: Double, reps: Int, rpe: Int?, isWarmup: Boolean) {
        if (setOperationOwned()) return
        SetLogRules.validateEffort(rpe = rpe, isWarmup = isWarmup, isHold = reps == 0)?.let { missing ->
            report(IllegalArgumentException(missing), missing)
            return
        }
        if (!mutating.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                runCatchingCancellable {
                    container.workoutRepository.addSetToFinishedSession(
                        sessionId = sessionId,
                        exerciseId = exerciseId,
                        weightKg = weightKg,
                        reps = reps,
                        rpe = rpe,
                        isWarmup = isWarmup,
                    )
                }.onFailure { report(it, "Could not add that set. Try again.") }
            } finally {
                mutating.set(false)
            }
        }
    }

    fun deleteSet(setId: String) {
        if (setOperationOwned()) return
        pauseInline(setId)
        // D7: the last set of the whole session is never deleted here; DELETE session owns that.
        // The repository enforces it in the delete's own transaction; this is the early answer.
        val sets = uiState.value.session?.sets.orEmpty()
        if (sets.size == 1 && sets.single().id == setId) {
            errors.fail(source = ERR_DETAIL, message = getApplication<Application>().getString(R.string.session_last_set_blocked))
            return
        }
        if (!mutating.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                runCatchingCancellable { container.workoutRepository.deleteSet(setId, keepLastSetOfSession = true) }
                    .onSuccess { deleted ->
                        dropInline(setId)
                        if (deleted?.sessionId == sessionId) markSummaryChanged()
                        _deletedSet.value = deleted
                    }
                    .onFailure { thrown ->
                        if (thrown is WorkoutRepository.LastSetOfSessionException) {
                            errors.fail(source = ERR_DETAIL, message = getApplication<Application>().getString(R.string.session_last_set_blocked))
                        } else {
                            report(thrown, "Could not delete that set. Try again.")
                        }
                    }
            } finally {
                mutating.set(false)
            }
        }
    }

    fun undoDeleteSet() {
        if (setOperationOwned()) return
        val pending = _deletedSet.value ?: return
        _deletedSet.value = null
        viewModelScope.launch {
            runCatchingCancellable { container.workoutRepository.restoreSet(pending) }
                .onFailure { report(it, "Could not restore that set. Try again.") }
        }
    }

    fun onUndoOfferHandled() {
        _deletedSet.value = null
    }

    fun deleteSession() {
        if (setOperationOwned()) return
        if (!mutating.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                runCatchingCancellable { container.workoutRepository.deleteFinishedSessionAcknowledged(sessionId) }
                    .onSuccess { changed ->
                        if (changed) {
                            container.preferencesRepository.setPlanCreditKeptSeparate(sessionId, kept = false)
                            markSummaryChanged()
                        }
                        _deleted.value = true
                    }
                    .onFailure { report(it, "Could not delete that session. Try again.") }
            } finally {
                mutating.set(false)
            }
        }
    }

    fun repeatSession() {
        if (pendingNotesExit != null) return
        beginNotesExit(NotesExitIntent.Repeat)
    }

    private suspend fun repeatAfterNotes() {
        val gymId = repeatGymId.value
        if (gymId == null) {
            errors.fail(source = ERR_REPEAT, message = getApplication<Application>().getString(R.string.gym_pick_first))
            notesExitPending.value = false
            return
        }
        if (!mutating.compareAndSet(false, true)) return
        val outcome = try {
            runCatchingCancellable { container.workoutRepository.repeatSession(sessionId, gymId) }
        } finally {
            mutating.set(false)
        }
        // Notes stay locked for the database call. Resume reads this flag, so it
        // drops in the same step that publishes the blocked or started result.
        notesExitPending.value = false
        outcome.onSuccess { result ->
            when (result) {
                is RepeatOutcome.Started -> {
                    clearRepeatGymPick()
                    _navigateToSession.value = result.sessionId
                }
                is RepeatOutcome.Blocked -> _blockedRepeat.value = result
                is RepeatOutcome.Failed ->
                    errors.fail(source = ERR_REPEAT, message = result.message)
            }
        }.onFailure { report(it, "Could not repeat that workout. Try again.") }
    }

    fun resumeBlockedSession() {
        val blocked = _blockedRepeat.value ?: return
        if (pendingNotesExit != null || !canBeginNotesExit()) return
        _blockedRepeat.value = null
        beginNotesExit(NotesExitIntent.Resume(blocked.inProgressSessionId))
    }

    fun dismissBlockedRepeat() {
        _blockedRepeat.value = null
    }

    fun onNavigationHandled() {
        _navigateToSession.value = null
    }

    fun onErrorShown() {
        errors.dismiss()
    }

    private fun report(thrown: Throwable, fallback: String) {
        AppLog.w(TAG, fallback, thrown)
        errors.fail(
            source = ERR_DETAIL,
            message = thrown.message?.takeIf { SetLogRules.isUserMessage(it) } ?: fallback,
        )
    }

}


internal const val INLINE_DEBOUNCE_MS = 400L
internal const val INLINE_PENDING_KEY = "history.inlinePending.v1"

/** One stepper nudge not yet written; [encode] keeps it in saved state as plain text. */
internal data class InlineSetEdit(
    val setId: String,
    val weightKg: Double,
    val reps: Int,
    val rpe: Int?,
    val isWarmup: Boolean,
    val durationSeconds: Int?,
) {
    fun encode(): String = listOf(setId, weightKg, reps, rpe ?: "", isWarmup, durationSeconds ?: "").joinToString("\t")

    companion object {
        fun decode(raw: String): InlineSetEdit? {
            val parts = raw.split("\t")
            if (parts.size != 6) return null
            return InlineSetEdit(
                setId = parts[0],
                weightKg = parts[1].toDoubleOrNull() ?: return null,
                reps = parts[2].toIntOrNull() ?: return null,
                rpe = parts[3].toIntOrNull(),
                isWarmup = parts[4].toBooleanStrictOrNull() ?: return null,
                durationSeconds = parts[5].toIntOrNull(),
            )
        }
    }
}

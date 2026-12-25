package com.sinura.personaltrainer

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.sinura.personaltrainer.data.repository.AfterWorkoutBackup
import com.sinura.personaltrainer.data.repository.AfterWorkoutUpload
import com.sinura.personaltrainer.data.repository.prefs.userSettingsCorruptionHandler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import com.sinura.personaltrainer.data.backup.DriveAuthClient
import com.sinura.personaltrainer.data.security.BackupPassphraseSealer
import com.sinura.personaltrainer.data.backup.DriveRestClient
import com.sinura.personaltrainer.data.backup.NetworkChecker
import com.sinura.personaltrainer.data.backup.RestoreJournalStore
import com.sinura.personaltrainer.activity.ConfirmActivity
import com.sinura.personaltrainer.activity.DiscardActivity
import com.sinura.personaltrainer.activity.FinishActivity
import com.sinura.personaltrainer.activity.StartLiveActivity
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.dao.ActivityDao
import com.sinura.personaltrainer.data.local.dao.BodyweightDao
import com.sinura.personaltrainer.data.local.dao.PlannerDao
import com.sinura.personaltrainer.data.local.dao.TrainingBlockDao
import com.sinura.personaltrainer.data.local.dao.WorkoutDao
import com.sinura.personaltrainer.data.repository.ActivityRepository
import com.sinura.personaltrainer.data.repository.BackupService
import com.sinura.personaltrainer.data.repository.CompletedTrainingRepository
import com.sinura.personaltrainer.timer.CardioTimerPersistence
import com.sinura.personaltrainer.timer.PersistedCardioTimer
import com.sinura.personaltrainer.util.IdFactory
import com.sinura.personaltrainer.util.JvmTime
import com.sinura.personaltrainer.data.repository.DbMaintenance
import com.sinura.personaltrainer.data.repository.ExerciseMediaStore
import com.sinura.personaltrainer.data.repository.ExerciseRepository
import com.sinura.personaltrainer.data.repository.Phase1Repository
import com.sinura.personaltrainer.data.repository.LocalBackupRepository
import com.sinura.personaltrainer.data.repository.OnboardingApplier
import com.sinura.personaltrainer.data.repository.GoalRepository
import com.sinura.personaltrainer.data.repository.PlannerRepository
import com.sinura.personaltrainer.data.repository.ProgramRepository
import com.sinura.personaltrainer.data.repository.PreferencesRepository
import com.sinura.personaltrainer.data.repository.RoutineRepository
import com.sinura.personaltrainer.data.repository.ScheduleRepository
import com.sinura.personaltrainer.data.repository.GymRepository
import com.sinura.personaltrainer.data.repository.WorkoutRepository
import com.sinura.personaltrainer.data.repository.observeHealth
import com.sinura.personaltrainer.domain.ReminderScheduler
import com.sinura.personaltrainer.reminder.NoOpReminderScheduler
import com.sinura.personaltrainer.domain.AccountAuthPort
import com.sinura.personaltrainer.domain.DisabledSyncStatusPort
import com.sinura.personaltrainer.domain.SyncStatusPort
import com.sinura.personaltrainer.domain.AlarmScheduleResult
import com.sinura.personaltrainer.domain.ExactAlarmAttempt
import com.sinura.personaltrainer.domain.HeatWindow
import com.sinura.personaltrainer.domain.DataHealth
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.insights.TrainingInsightsPublisher
import com.sinura.personaltrainer.domain.PhoneCapabilityPort
import com.sinura.personaltrainer.timer.AndroidPhoneCapabilities
import com.sinura.personaltrainer.timer.RestTimerGateway
import com.sinura.personaltrainer.timer.RestTimerStatePersistence
import com.sinura.personaltrainer.timer.RestTimerStore
import com.sinura.personaltrainer.timer.SharedPrefsRestTimerStatePersistence
import com.sinura.personaltrainer.workout.CompleteTraining
import com.sinura.personaltrainer.workout.DiscardWorkout
import com.sinura.personaltrainer.workout.FinishWorkout
import com.sinura.personaltrainer.workout.StartLiveCardio
import com.sinura.personaltrainer.workout.StartOccurrence
import com.sinura.personaltrainer.workout.StartTrainingDay
import com.sinura.personaltrainer.workout.WorkoutDraftCache
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import com.sinura.personaltrainer.domain.RestTimerSnapshot

/**
 * Real repositories on an in-memory database, plus a controllable insights stream.
 *
 * ViewModel tests assert projections and actions, not [TrainingInsightsCalculator].
 */
class FakeAppDependencies(
    context: Context,
    insights: Flow<TrainingInsights> = MutableStateFlow(TrainingInsights()),
    override val accountAuth: AccountAuthPort = FakeAccountAuth(),
    override val syncStatus: SyncStatusPort = DisabledSyncStatusPort,
    val safetySnapshotDir: File = File(context.cacheDir, "safety-snapshots-${System.nanoTime()}")
        .also { it.mkdirs() },
    /**
     * When set, DataStore, [ioDispatcher] and [computeDispatcher] all run here.
     *
     * Left null by default, which keeps those hops on real threads the test scheduler cannot
     * see: a view model coroutine that suspends on a preferences read parks until something pumps the scheduler again, so a
     * test that waits on the resulting write never sees it. The poll loops this packet is
     * removing were doing that pumping as a side effect of waiting, which is why deleting one
     * without passing a test dispatcher here hangs.
     *
     * Pass the test's own dispatcher to put those hops on the scheduler, and
     * `advanceUntilIdle()` then drives the whole read-compute-write chain to completion.
     *
     * Room stays on real threads. `UnconfinedTestDispatcher.dispatch` throws unless the
     * caller is `yield`, so it cannot be an `Executor`; a `StandardTestDispatcher`
     * executor queues work that `runBlocking` never pumps. Tests wait on Room with
     * `first { }` on the Flow. The transaction executor is a separate single thread —
     * putting it on the test dispatcher deadlocks `withTransaction`, and setting only
     * the query executor would assign both to the same pool.
     */
    scheduler: CoroutineDispatcher? = null,
    prefsDispatcher: CoroutineDispatcher = scheduler ?: Dispatchers.IO,
    override val ioDispatcher: CoroutineDispatcher = scheduler ?: Dispatchers.IO,
    override val computeDispatcher: CoroutineDispatcher = scheduler ?: Dispatchers.Default,
    override val time: com.sinura.personaltrainer.domain.TimePort = JvmTime,
    override val phoneCapabilities: PhoneCapabilityPort = AndroidPhoneCapabilities(context),
    /**
     * Wraps the preferences store before the repository sees it. Restore-recovery tests
     * hand in a store whose writes fail on demand, which is the only way to reach the
     * "Room committed, preferences did not" branch without a seam in production code.
     */
    prefsStoreDecorator: (DataStore<Preferences>) -> DataStore<Preferences> = { it },
    /**
     * Runs on the settings file before its store first opens. Corruption tests write bytes
     * that are not a preferences file there, as a damaged phone would have.
     */
    prefsFileBeforeOpen: (File) -> Unit = {},
    /**
     * Wraps the activity DAO before the repository sees it. Read-fault tests hand in a
     * delegate whose one read throws on demand, the same seam the routine editor's
     * hydration tests use, so a screen can be shown a Room failure without one.
     */
    activityDaoDecorator: (ActivityDao) -> ActivityDao = { it },
    /**
     * Wraps the workout DAO before the repository sees it. Session-detail
     * read-fault tests hand in a delegate whose observe throws on demand.
     */
    workoutDaoDecorator: (WorkoutDao) -> WorkoutDao = { it },
    /**
     * Wraps the finished-blocks DAO before the settings repository sees it, for the same
     * read-fault tests as the two above.
     */
    trainingBlockDaoDecorator: (TrainingBlockDao) -> TrainingBlockDao = { it },
    /** Wraps the weigh-ins DAO before the settings repository sees it, as above. */
    bodyweightDaoDecorator: (BodyweightDao) -> BodyweightDao = { it },
    /** Wraps the planner DAO before the planner repository sees it, as above. */
    plannerDaoDecorator: (PlannerDao) -> PlannerDao = { it },
    /**
     * Replaces the reminder cleanup that runs after an activity commits. Null keeps the
     * production wiring; a throwing one reproduces the cleanup failure R06 is about.
     */
    occurrenceCleanup: (suspend (String) -> Unit)? = null,
    /**
     * The planner's reminder scheduler. A throwing one makes marking a planned session done
     * fail after its row is written, as WorkManager refusing a cancel would.
     */
    reminderScheduler: ReminderScheduler = NoOpReminderScheduler(),
    /**
     * Replaces the Drive upload behind the after-workout copy. Null keeps the production
     * wiring, which needs Google Play services a JVM test does not have.
     */
    afterWorkoutUpload: AfterWorkoutUpload? = null,
) : AppDependencies {
    /**
     * Real threads, not the test scheduler. See the constructor KDoc on why Room stays
     * off that dispatcher.
     */
    private val queryExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "room-query-test").apply { isDaemon = true }
    }
    private val transactionExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "room-txn-test").apply { isDaemon = true }
    }

    val database: TemperDatabase = TemperDatabase.inMemoryBuilder(context)
        .allowMainThreadQueries()
        .setQueryExecutor(queryExecutor)
        .setTransactionExecutor(transactionExecutor)
        .build()

    override val dbMaintenance: DbMaintenance = DbMaintenance(database)
    override val exerciseRepository: ExerciseRepository = ExerciseRepository(
        exerciseDao = database.exerciseDao(),
        routineDao = database.routineDao(),
        workoutDao = database.workoutDao(),
        catalogDao = database.catalogDao(),
        database = database,
    )
    override val plannerRepository: PlannerRepository = PlannerRepository(
        database = database,
        scheduler = reminderScheduler,
        time = time,
        dao = plannerDaoDecorator(database.plannerDao()),
    )
    override val routineRepository: RoutineRepository = RoutineRepository(
        routineDao = database.routineDao(),
        database = database,
        planner = plannerRepository,
    )
    override val programRepository: ProgramRepository = ProgramRepository(
        database = database,
        routines = routineRepository,
        exercises = exerciseRepository,
        time = time,
        planner = plannerRepository,
    )
    override val scheduleRepository: ScheduleRepository = ScheduleRepository(database.scheduleDao())
    override val goalRepository: GoalRepository = GoalRepository(database.goalDao())
    override val pendingOccurrenceId = MutableStateFlow<String?>(null)
    override val workoutRepository: WorkoutRepository =
        WorkoutRepository(
            database,
            workoutDaoDecorator(database.workoutDao()),
            dbMaintenance,
            restoreBlocksStart = { backupService.restoreBlocksStart() },
        )
    override val gymRepository: GymRepository = GymRepository(database, database.gymDao())
    // Lazy: eager setup after ProgramRepository landed stuck some workout prefills.
    override val phase1Repository: Phase1Repository by lazy { Phase1Repository(database) }
    override val exerciseMediaStore: ExerciseMediaStore by lazy {
        ExerciseMediaStore(File(context.cacheDir, "exercise-media-${System.nanoTime()}").also { it.mkdirs() })
    }
    private val prefsContext = IsolatedAppContext(context.applicationContext)
    private val prefsScope = CoroutineScope(SupervisorJob() + prefsDispatcher)
    private val rawPrefsStore = PreferenceDataStoreFactory.create(
        // The app's own handler, so a corruption test exercises what the phone runs.
        corruptionHandler = userSettingsCorruptionHandler(),
        scope = prefsScope,
        produceFile = {
            File(prefsContext.filesDir, "datastore/user_settings.preferences_pb")
                .also(prefsFileBeforeOpen)
        },
    )
    private val prefsStore = prefsStoreDecorator(rawPrefsStore)

    /** Undecorated isolated store, for read-fault tests to prove that refusal wrote nothing. */
    suspend fun rawPreferenceValues(): Map<String, Any> =
        rawPrefsStore.data.first().asMap().mapKeys { it.key.name }
    override val preferencesRepository: PreferencesRepository =
        PreferencesRepository(
            prefsContext,
            prefsStore,
            bodyweightDao = bodyweightDaoDecorator(database.bodyweightDao()),
            trainingBlockDao = trainingBlockDaoDecorator(database.trainingBlockDao()),
        )
    override val activityRepository: ActivityRepository = ActivityRepository(
        database = database,
        dao = activityDaoDecorator(database.activityDao()),
        dbMaintenance = dbMaintenance,
        onOccurrenceCompleted = { occurrenceId ->
            occurrenceCleanup?.invoke(occurrenceId)
                ?: plannerRepository.cancelRemindersFor(occurrenceId)
        },
        restoreBlocksStart = { backupService.restoreBlocksStart() },
    )
    override val completedTrainingRepository: CompletedTrainingRepository =
        CompletedTrainingRepository(workoutRepository, activityRepository, time)
    override val confirmActivity: ConfirmActivity =
        ConfirmActivity(activityRepository, IdFactory.Uuid, time)
    override val startLiveActivity: StartLiveActivity =
        StartLiveActivity(activityRepository, IdFactory.Uuid, time)
    override var discardActivity: DiscardActivity = DiscardActivity(activityRepository)
    override val finishActivity: FinishActivity = FinishActivity(activityRepository, time)
    override val cardioTimerPersistence: CardioTimerPersistence = InMemoryCardioTimerPersistence()
    override val backupPassphraseSealer: BackupPassphraseSealer = InMemoryBackupPassphraseSealer()
    override val startLiveCardio: StartLiveCardio = StartLiveCardio(
        startLiveActivity = startLiveActivity,
        cardioTimerPersistence = cardioTimerPersistence,
    )
    override val onboardingApplier: OnboardingApplier = OnboardingApplier(
        database = database,
        routineRepository = routineRepository,
        scheduleRepository = scheduleRepository,
        preferencesRepository = preferencesRepository,
    )
    override val restTimerStatePersistence: RestTimerStatePersistence =
        SharedPrefsRestTimerStatePersistence(context)
    override val restTimerStore: RestTimerStore = RestTimerStore()
    private val inMemoryRestTimer = InMemoryRestTimerGateway(restTimerStore)
    override val restTimerController: RestTimerGateway = inMemoryRestTimer

    init {
        workoutRepository.onWorkoutSessionStarted = { restTimerController.stopIfCooldown() }
    }

    fun setExactAlarmAttempt(attempt: ExactAlarmAttempt) {
        inMemoryRestTimer.setAttempt(attempt)
    }

    /** What the production controller publishes after a rest row failed to commit. */
    fun setRestPersistenceHealthy(healthy: Boolean) {
        inMemoryRestTimer.setPersistenceHealthy(healthy)
    }
    override val workoutDraftCache: WorkoutDraftCache = WorkoutDraftCache()
    override val finishWorkout: FinishWorkout = FinishWorkout(
        workoutRepository = workoutRepository,
        restTimer = restTimerController,
        draftCache = workoutDraftCache,
    )
    override val completeTraining: CompleteTraining = CompleteTraining(
        strengthFinish = finishWorkout,
        activityConfirm = confirmActivity,
        activityFinish = finishActivity,
        cardioTimerPersistence = cardioTimerPersistence,
    )
    override val discardWorkout: DiscardWorkout = DiscardWorkout(
        workoutRepository = workoutRepository,
        restTimer = restTimerController,
        draftCache = workoutDraftCache,
    )
    override val trainingInsights: TrainingInsightsPublisher = object : TrainingInsightsPublisher {
        override fun observeShared(includeWeekPlan: Boolean): Flow<TrainingInsights> = insights
        override fun observeSharedHealth(includeWeekPlan: Boolean): Flow<DataHealth<TrainingInsights>> =
            insights.observeHealth("test training insights")
        // This fixture has no shared producer: collection really reopens its controlled input.
        override fun retrySharedHealth(includeWeekPlan: Boolean): Flow<DataHealth<TrainingInsights>> = flow {
            emitAll(insights.observeHealth("test training insights"))
        }
        override fun observe(
            window: Flow<HeatWindow>,
            refresh: Flow<Any?>,
            includeWeekPlan: Boolean,
        ): Flow<TrainingInsights> = insights
    }
    override val pendingWeekSuggestion = MutableStateFlow(false)
    override val pendingAnswerReplay = MutableStateFlow(false)
    override val pendingCustomWeek =
        MutableStateFlow<com.sinura.personaltrainer.domain.CustomWeekLaunch?>(null)
    override val startTrainingDay: StartTrainingDay = StartTrainingDay(
        workoutRepository = workoutRepository,
        routineRepository = routineRepository,
    )
    override val startOccurrence: StartOccurrence = StartOccurrence(
        plannerRepository = plannerRepository,
        routineRepository = routineRepository,
        startTrainingDay = startTrainingDay,
        startLiveCardio = startLiveCardio,
    )
    /** Exposed so a fault-matrix test can delete one journal file, as a crash would leave it. */
    val restoreJournalDir: File =
        File(context.cacheDir, "restore-journal-${System.nanoTime()}").also { it.mkdirs() }
    val restoreJournal = RestoreJournalStore(restoreJournalDir)
    val localBackupRepository = LocalBackupRepository(
        database = database,
        activityDao = database.activityDao(),
        plannerDao = database.plannerDao(),
        goalDao = database.goalDao(),
        preferencesRepository = preferencesRepository,
        onBeforeRestore = {},
        safetySnapshotDir = safetySnapshotDir,
    )
    override val backupService: BackupService = BackupService(
        localBackupRepository = localBackupRepository,
        preferencesRepository = preferencesRepository,
        dbMaintenance = dbMaintenance,
        driveAuthClient = DriveAuthClient(),
        driveRestClient = DriveRestClient(),
        networkChecker = NetworkChecker(context),
        restoreJournal = restoreJournal,
        ioDispatcher = ioDispatcher,
    )
    private val afterWorkoutScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    override val afterWorkoutBackup: AfterWorkoutBackup = AfterWorkoutBackup(
        prefs = preferencesRepository,
        sealer = backupPassphraseSealer,
        scope = afterWorkoutScope,
        upload = afterWorkoutUpload ?: AfterWorkoutUpload { activity, launchResolution, password ->
            backupService.createBackup(activity = activity, launchResolution = launchResolution, password = password)
        },
    )

    fun close() {
        val afterWorkoutJob = afterWorkoutScope.coroutineContext[Job]
        afterWorkoutJob?.cancel()
        runBlocking { afterWorkoutJob?.join() }
        val preferencesJob = prefsScope.coroutineContext[Job]
        preferencesJob?.cancel()
        runBlocking { preferencesJob?.join() }
        database.close()
        queryExecutor.shutdown()
        transactionExecutor.shutdown()
    }
}

/** Cancels [viewModelScope] so collectors do not outlive the test. */
fun ViewModel.clearForTest() {
    viewModelScope.cancel()
}

/** Cancels and awaits every ViewModel child before a test resets Dispatchers.Main. */
suspend fun ViewModel.clearAndJoinForTest() {
    viewModelScope.coroutineContext[Job]?.cancelAndJoin()
}

/**
 * Each fake graph gets its own DataStore file *and* its own
 * [PreferenceDataStoreFactory] instance. A unique `filesDir` is not enough:
 * [androidx.datastore.preferences.preferencesDataStore] is a process singleton.
 */
private class IsolatedAppContext(base: Context) : ContextWrapper(base) {
    private val root = File(base.cacheDir, "fake-prefs-${System.nanoTime()}").also { it.mkdirs() }

    override fun getApplicationContext(): Context = this

    override fun getFilesDir(): File = File(root, "files").also { it.mkdirs() }
}

/**
 * No Context, service, AlarmManager, or wall time. ViewModel tests assert the
 * contract and store; Android delivery is exercised by connected tests.
 */
private class InMemoryRestTimerGateway(
    private val store: RestTimerStore,
) : RestTimerGateway {
    private var elapsedRealtimeMs: Long = 0L
    private val _lastAlarmSchedule = MutableStateFlow(AlarmScheduleResult.EXACT)
    private val _exactAlarmAttempt = MutableStateFlow(ExactAlarmAttempt.EXACT)
    private val _persistenceHealthy = MutableStateFlow(true)

    override val snapshot: StateFlow<RestTimerSnapshot> = store.snapshot
    override val remainingSeconds: Flow<Int> = snapshot
        .map { state -> if (state.running) state.remainingSeconds(elapsedRealtimeMs) else 0 }
        .distinctUntilChanged()
    override val runningSessionId: Flow<String?> = snapshot
        .map { state -> state.sessionId.takeIf { state.running } }
        .distinctUntilChanged()
    private val _lastCompletedTimerId = MutableStateFlow<String?>(null)
    private val _lastCompletedWasCooldown = MutableStateFlow(false)
    override val lastCompletedTimerId: StateFlow<String?> = _lastCompletedTimerId
    override val lastCompletedWasCooldown: StateFlow<Boolean> = _lastCompletedWasCooldown
    override val lastAlarmSchedule: StateFlow<AlarmScheduleResult> = _lastAlarmSchedule
    override val exactAlarmAttempt: StateFlow<ExactAlarmAttempt> = _exactAlarmAttempt
    override val persistenceHealthy: StateFlow<Boolean> = _persistenceHealthy

    fun setAttempt(attempt: ExactAlarmAttempt) {
        _exactAlarmAttempt.value = attempt
    }

    fun setPersistenceHealthy(healthy: Boolean) {
        _persistenceHealthy.value = healthy
    }

    override fun markCompleted(timerId: String) {
        if (timerId.isBlank()) return
        _lastCompletedTimerId.value = timerId
    }

    override fun start(totalSeconds: Int, sessionId: String?, sourceTag: String) {
        _lastCompletedTimerId.value = null
        _lastCompletedWasCooldown.value = false
        store.start(totalSeconds, sessionId, elapsedRealtimeMs, sourceTag = sourceTag)
    }

    override fun startCooldown() {
        if (!store.startCooldownIfIdle(elapsedRealtimeMs)) return
        _lastCompletedTimerId.value = null
        _lastCompletedWasCooldown.value = false
    }

    override fun stopIfCooldown(fromService: Boolean) {
        val current = store.current()
        if (current.sourceTag != com.sinura.personaltrainer.domain.RestTimerMarkers.COOLDOWN) return
        stopIfCurrent(current.timerId, fromService)
    }

    override fun adjust(deltaSeconds: Int) {
        store.adjust(deltaSeconds, elapsedRealtimeMs)
    }

    override fun stop(fromService: Boolean) {
        _lastCompletedTimerId.value = null
        _lastCompletedWasCooldown.value = false
        store.clear()
    }

    override fun completeIfCurrent(timerId: String, fromService: Boolean): Boolean {
        val current = store.current()
        if (current.running && current.timerId != timerId) return false
        if (!current.running && store.hasHeld(timerId)) return false
        val completingCooldown =
            com.sinura.personaltrainer.domain.RestTimerMarkers.isCooldown(current)
        _lastCompletedWasCooldown.value = completingCooldown
        markCompleted(timerId)
        val cleared = store.clearIfCurrent(timerId)
        if (cleared == null || (!cleared.running && store.hasHeld(timerId))) {
            if (_lastCompletedTimerId.compareAndSet(timerId, null)) {
                _lastCompletedWasCooldown.value = false
            }
            return false
        }
        return true
    }

    /**
     * The controller's compare-and-set stop: only the rest [timerId] names, and never a finish's
     * "rest done". The interface's default is a plain stop, which would let a test that pins
     * the dock's plain stop pass for a named one too.
     */
    override fun stopIfCurrent(timerId: String, fromService: Boolean): Boolean =
        store.clearIfCurrent(timerId) != null

    /** The controller's named skip on the same store: its ±15 memory, its compare-and-set. */
    override fun skipIfShown(timerId: String, fromService: Boolean): Boolean {
        while (true) {
            val current = store.current()
            if (!current.running || !store.isSameRest(timerId, current.timerId)) return false
            val cleared = store.clearIfCurrent(current.timerId) ?: continue
            return cleared.running
        }
    }

    override fun rehydrate(): Boolean = false
}

private class InMemoryCardioTimerPersistence : CardioTimerPersistence {
    private var stored: PersistedCardioTimer? = null

    override fun save(state: PersistedCardioTimer): Boolean {
        stored = state
        return true
    }

    override fun load(): PersistedCardioTimer? = stored

    override fun clear(): Boolean {
        stored = null
        return true
    }
}

/**
 * Reversible, not secure — the JVM has no AndroidKeyStore. It exists so tests exercise the
 * seal/open round trip and the wipe discipline; it deliberately does not model a Keystore
 * that has forgotten its key. A test wanting that path passes a blob this cannot decode.
 */
private class InMemoryBackupPassphraseSealer : BackupPassphraseSealer {
    override fun seal(passphrase: CharArray): String =
        java.util.Base64.getEncoder().encodeToString(String(passphrase).toByteArray())

    override fun open(sealed: String): CharArray? = try {
        String(java.util.Base64.getDecoder().decode(sealed)).toCharArray()
    } catch (_: IllegalArgumentException) {
        null
    }
}

package com.sinura.personaltrainer

import com.sinura.personaltrainer.data.draft.FinishedSetDrafts
import android.content.Context
import com.sinura.personaltrainer.data.repository.AfterWorkoutBackup
import com.sinura.personaltrainer.data.repository.AfterWorkoutUpload
import com.sinura.personaltrainer.data.draft.CustomExerciseDrafts
import com.sinura.personaltrainer.data.draft.DurableWorkoutDrafts
import com.sinura.personaltrainer.data.draft.PickerSwapDrafts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import com.sinura.personaltrainer.update.AndroidDebugApkInstaller
import com.sinura.personaltrainer.update.DataStoreDebugUpdateCache
import com.sinura.personaltrainer.update.DebugUpdateChecker
import com.sinura.personaltrainer.update.DebugUpdateMonitor
import com.sinura.personaltrainer.update.DebugUpdatePort
import com.sinura.personaltrainer.update.DisabledDebugUpdate
import com.sinura.personaltrainer.update.HttpUrlConnectionDebugApkFetcher
import com.sinura.personaltrainer.update.HttpUrlConnectionDebugUpdateHttp
import com.sinura.personaltrainer.update.debugUpdateDataStore
import com.sinura.personaltrainer.data.auth.AccountAuthFactory
import com.sinura.personaltrainer.data.auth.UnconfiguredAccountAuth
import com.sinura.personaltrainer.data.sync.NoOpSyncRemote
import com.sinura.personaltrainer.data.sync.PausableSyncScheduler
import com.sinura.personaltrainer.data.sync.SyncAuthoring
import com.sinura.personaltrainer.data.sync.SyncCoordinator
import com.sinura.personaltrainer.data.sync.SyncEngine
import com.sinura.personaltrainer.data.sync.SyncOutboxWriter
import com.sinura.personaltrainer.data.sync.SyncScheduler
import com.sinura.personaltrainer.data.sync.WorkManagerSyncScheduler
import com.sinura.personaltrainer.domain.AccountSyncGate
import com.sinura.personaltrainer.domain.DisabledSyncStatusPort
import com.sinura.personaltrainer.data.backup.DriveAuthClient
import com.sinura.personaltrainer.data.backup.DriveRestClient
import com.sinura.personaltrainer.data.backup.NetworkChecker
import com.sinura.personaltrainer.data.security.BackupPassphraseSealer
import com.sinura.personaltrainer.data.security.KeystoreBackupPassphraseSealer
import com.sinura.personaltrainer.data.backup.RestoreJournalStore
import com.sinura.personaltrainer.activity.ConfirmActivity
import com.sinura.personaltrainer.activity.DiscardActivity
import com.sinura.personaltrainer.activity.FinishActivity
import com.sinura.personaltrainer.activity.StartLiveActivity
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.BodyweightEntryEntity
import com.sinura.personaltrainer.data.local.entity.MeasurableGoalEntity
import com.sinura.personaltrainer.data.repository.ActivityRepository
import com.sinura.personaltrainer.timer.SharedPrefsCardioTimerPersistence
import com.sinura.personaltrainer.util.IdFactory
import com.sinura.personaltrainer.util.JvmTime
import com.sinura.personaltrainer.data.repository.BackupService
import com.sinura.personaltrainer.data.repository.CompletedTrainingRepository
import com.sinura.personaltrainer.data.repository.DbMaintenance
import com.sinura.personaltrainer.data.draft.MissedWorkDrafts
import com.sinura.personaltrainer.data.draft.RoutineDrafts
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
import com.sinura.personaltrainer.reminder.WorkManagerReminderScheduler
import com.sinura.personaltrainer.insights.TrainingInsightsSource
import com.sinura.personaltrainer.timer.AndroidPhoneCapabilities
import com.sinura.personaltrainer.timer.RestTimerController
import com.sinura.personaltrainer.timer.RestTimerStatePersistence
import com.sinura.personaltrainer.timer.RestTimerStore
import com.sinura.personaltrainer.timer.SharedPrefsRestTimerStatePersistence
import com.sinura.personaltrainer.domain.PhoneCapabilityPort
import com.sinura.personaltrainer.workout.CompleteTraining
import com.sinura.personaltrainer.workout.DiscardWorkout
import com.sinura.personaltrainer.workout.FinishWorkout
import com.sinura.personaltrainer.workout.StartLiveCardio
import com.sinura.personaltrainer.workout.StartOccurrence
import com.sinura.personaltrainer.workout.StartTrainingDay
import com.sinura.personaltrainer.workout.WorkoutDraftCache

class AppContainer(context: Context) : AppDependencies {
    override val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    override val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
    // Local staged fields/commands never enter exported backups or redirect app startup.
    internal val durableDrafts: com.sinura.personaltrainer.data.draft.DurableDraftStore by lazy {
        com.sinura.personaltrainer.data.draft.DurableDraftStore(
            java.io.File(context.applicationContext.noBackupFilesDir, "draft-checkpoints"),
            ioDispatcher,
        )
    }
    internal val customExerciseDrafts: CustomExerciseDrafts by lazy {
        CustomExerciseDrafts(
            store = durableDrafts, repository = exerciseRepository, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() }, dispatcher = ioDispatcher,
        )
    }
    internal val homeDayDrafts: com.sinura.personaltrainer.data.draft.HomeDayDrafts by lazy {
        com.sinura.personaltrainer.data.draft.HomeDayDrafts(durableDrafts)
    }
    internal val historyPeriodDrafts: com.sinura.personaltrainer.data.draft.HistoryPeriodDrafts by lazy {
        com.sinura.personaltrainer.data.draft.HistoryPeriodDrafts(durableDrafts)
    }
    internal val libraryBrowseDrafts: com.sinura.personaltrainer.data.draft.LibraryBrowseDrafts by lazy {
        com.sinura.personaltrainer.data.draft.LibraryBrowseDrafts(durableDrafts)
    }
    internal val pickerContextDrafts: com.sinura.personaltrainer.data.draft.PickerContextDrafts by lazy {
        com.sinura.personaltrainer.data.draft.PickerContextDrafts(durableDrafts)
    }
    internal val stagedPickerForms: com.sinura.personaltrainer.data.draft.StagedPickerForms by lazy {
        com.sinura.personaltrainer.data.draft.StagedPickerForms(durableDrafts, dbMaintenance)
    }
    internal val pickerSwapDrafts: PickerSwapDrafts by lazy {
        PickerSwapDrafts(store = durableDrafts,
            repository = workoutRepository, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() }, dispatcher = ioDispatcher)
    }
    internal val missedWorkDrafts: MissedWorkDrafts by lazy {
        MissedWorkDrafts(
            store = durableDrafts, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() }, time = time,
            preview = plannerRepository::previewMissedWork,
            inspectSaved = plannerRepository::inspectMissedWork,
            commitLocked = plannerRepository::commitMissedWorkLocked, dispatcher = ioDispatcher,
        )
    }
    internal val routineDrafts: RoutineDrafts by lazy {
        RoutineDrafts(
            store = durableDrafts, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() },
            readRecord = routineRepository::editorRecord,
            inspectSaved = routineRepository::inspectEditorCommand,
            commitLocked = routineRepository::commitEditorCommandLocked, dispatcher = ioDispatcher,
        )
    }
    internal val finishedSetDrafts: FinishedSetDrafts by lazy {
        FinishedSetDrafts(
            store = durableDrafts, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() }, dispatcher = ioDispatcher,
            readSession = workoutRepository::getSession,
            inspectSaved = workoutRepository::inspectFinishedSetSave,
            readSaved = workoutRepository::readFinishedSetSaveResult,
            writeLocked = workoutRepository::saveFinishedSetLocked,
        )
    }
    internal val completedNotesDrafts: com.sinura.personaltrainer.data.draft.CompletedNotesDrafts by lazy {
        com.sinura.personaltrainer.data.draft.completedNotesDrafts(durableDrafts, this) { backupService.restoreInProgress() }
    }
    private var openedWorkoutDrafts: DurableWorkoutDrafts? = null
    internal val durableWorkoutDrafts: DurableWorkoutDrafts by lazy {
        DurableWorkoutDrafts(
            store = durableDrafts, repository = workoutRepository, maintenance = dbMaintenance,
            restoreOpen = { backupService.restoreInProgress() }, dispatcher = ioDispatcher,
        ).also { openedWorkoutDrafts = it }
    }

    private suspend fun invalidatePrivateDrafts(event: String) {
        check(durableDrafts.invalidateOnce(event) is com.sinura.personaltrainer.data.draft.DraftGenerationChange.Changed)
        if (!event.startsWith("workout-change:")) openedWorkoutDrafts?.invalidateEntries()
    }
    override val time: com.sinura.personaltrainer.domain.TimePort = JvmTime
    override val phoneCapabilities: PhoneCapabilityPort = AndroidPhoneCapabilities(context)

    /**
     * Temper Debug only. Gym-floor is [DisabledDebugUpdate]: it never talks to
     * GitHub and never nags. The tap path downloads the debug APK and hands it
     * to Android's installer; it does not skip the system install sheet.
     */
    val debugUpdate: DebugUpdatePort = if (BuildConfig.DEBUG) {
        val cache = DataStoreDebugUpdateCache(context.debugUpdateDataStore)
        DebugUpdateMonitor(
            checker = DebugUpdateChecker(
                http = HttpUrlConnectionDebugUpdateHttp(),
                cache = cache,
                enabled = true,
                installedVersionCode = BuildConfig.VERSION_CODE,
                nowMillis = { System.currentTimeMillis() },
                isOnline = { NetworkChecker(context).isOnline() },
            ),
            cache = cache,
            fetcher = HttpUrlConnectionDebugApkFetcher(),
            installer = AndroidDebugApkInstaller(context),
            scope = CoroutineScope(SupervisorJob() + ioDispatcher),
            ioDispatcher = ioDispatcher,
        )
    } else {
        DisabledDebugUpdate
    }

    private val database: TemperDatabase = TemperDatabase.create(context)
    override val gymRepository: GymRepository = GymRepository(database, database.gymDao())
    override val exerciseMediaStore: ExerciseMediaStore =
        ExerciseMediaStore(java.io.File(context.filesDir, "exercise-media"))

    private val supabaseRuntime = AccountAuthFactory.createRuntime()
    private val syncOutboxWriter = SyncOutboxWriter(database.syncDao())
    private val syncScheduler: SyncScheduler = PausableSyncScheduler(
        delegate = WorkManagerSyncScheduler(context),
        paused = AccountSyncGate.SYNC_PAUSED,
    )
    private val syncAuthoringBridge = SyncAuthoringBridge()

    override val preferencesRepository: PreferencesRepository = PreferencesRepository(
        context,
        bodyweightDao = database.bodyweightDao(),
        trainingBlockDao = database.trainingBlockDao(),
        database = database,
        onBodyweightChanged = syncAuthoringBridge::notifyBodyweightChanged,
        onBodyweightDeleted = syncAuthoringBridge::notifyBodyweightDeleted,
        onBodyweightRecorded = syncAuthoringBridge::notifyBodyweightRecorded,
        onBodyweightRestored = syncAuthoringBridge::notifyBodyweightRestored,
        onAccountPrefsChanged = syncAuthoringBridge::notifyAccountPrefsChanged,
        onSyncCommitted = syncAuthoringBridge::notifySyncCommitted,
    )

    private val syncAuthoring: SyncAuthoring? = supabaseRuntime?.let { runtime ->
        val created = SyncAuthoring(
            auth = runtime.auth,
            outbox = syncOutboxWriter,
            activityDao = database.activityDao(),
            plannerDao = database.plannerDao(),
            routineDao = database.routineDao(),
            exerciseDao = database.exerciseDao(),
            catalogDao = database.catalogDao(),
            bodyweightDao = database.bodyweightDao(),
            goalDao = database.goalDao(),
            settingsStore = preferencesRepository.accountSyncSettingsStore,
            requestSync = syncScheduler::enqueueOneShot,
            syncDao = database.syncDao(),
            microRoutineCheckinDao = database.microRoutineCheckinDao(),
            programCycleDao = database.programCycleDao(),
            capabilityBenchmarkDao = database.capabilityBenchmarkDao(),
        )
        syncAuthoringBridge.authoring = created
        created
    }
    override val phase1Repository: Phase1Repository = Phase1Repository(
        database = database,
        syncAuthoring = syncAuthoring,
    )
    val syncCoordinator: SyncCoordinator = SyncCoordinator(
        auth = supabaseRuntime?.auth ?: UnconfiguredAccountAuth(),
        syncDao = database.syncDao(),
        engine = SyncEngine(
            syncDao = database.syncDao(),
            activityDao = database.activityDao(),
            plannerDao = database.plannerDao(),
            routineDao = database.routineDao(),
            exerciseDao = database.exerciseDao(),
            catalogDao = database.catalogDao(),
            bodyweightDao = database.bodyweightDao(),
            goalDao = database.goalDao(),
            settingsStore = preferencesRepository.accountSyncSettingsStore,
            remote = supabaseRuntime?.syncRemote ?: NoOpSyncRemote,
            onDownloadedBodyweightDelete = preferencesRepository::applyDownloadedBodyweightDelete,
            microRoutineCheckinDao = database.microRoutineCheckinDao(),
            programCycleDao = database.programCycleDao(),
            capabilityBenchmarkDao = database.capabilityBenchmarkDao(),
        ),
        scheduler = syncScheduler,
        authoring = syncAuthoring,
        paused = AccountSyncGate.SYNC_PAUSED,
        restoreInProgress = { backupService.restoreInProgress() },
    )
    override val syncStatus = if (supabaseRuntime != null) syncCoordinator else DisabledSyncStatusPort

    private class SyncAuthoringBridge {
        var authoring: SyncAuthoring? = null

        suspend fun notifyBodyweightChanged() {
            authoring?.onBodyweightChanged()
        }

        suspend fun notifyBodyweightDeleted(entry: BodyweightEntryEntity) {
            authoring?.onBodyweightDeleted(entry)
        }

        suspend fun notifyBodyweightRecorded(entry: BodyweightEntryEntity) {
            authoring?.onBodyweightRecorded(entry)
        }

        suspend fun notifyBodyweightRestored(publishedAtMs: Long) {
            authoring?.onBodyweightRestored(publishedAtMs)
        }

        suspend fun notifyAccountPrefsChanged() {
            authoring?.onAccountPrefsChanged()
            authoring?.requestSyncAfterCommit()
        }

        suspend fun notifyGoalUpserted(goal: MeasurableGoalEntity) {
            authoring?.onGoalUpserted(goal)
        }

        suspend fun notifyGoalDeleted(goal: MeasurableGoalEntity) {
            authoring?.onGoalDeleted(goal)
        }

        fun notifySyncCommitted() {
            authoring?.requestSyncAfterCommit()
        }
    }

    /**
     * One lock over every wholesale rewrite of the catalog. The startup seed and a restore both
     * pass through here, so they queue instead of racing each other across the same tables.
     * Live activity confirm uses the same lock as a strength start.
     */
    override val dbMaintenance: DbMaintenance = DbMaintenance(database)
    override val activityRepository: ActivityRepository = ActivityRepository(
        database,
        dbMaintenance = dbMaintenance,
        // Finishing a cardio session settles its planned day, so its reminder — and any
        // notification already in the shade offering Skip and Move for it — has to go with it.
        // A lambda because plannerRepository is built further down this file; it is only ever
        // called long after construction.
        onOccurrenceCompleted = { plannerRepository.cancelRemindersFor(it) },
        restoreBlocksStart = { backupService.restoreBlocksStart() },
        syncAuthoring = syncAuthoring,
    )

    override val exerciseRepository: ExerciseRepository = ExerciseRepository(
        exerciseDao = database.exerciseDao(),
        routineDao = database.routineDao(),
        workoutDao = database.workoutDao(),
        catalogDao = database.catalogDao(),
        database = database,
        syncAuthoring = syncAuthoring,
    ).also {
        it.customWriteCoordinator = dbMaintenance
        it.customWriteBlocked = { backupService.restoreInProgress() }
        it.beforeCustomDestruction = ::invalidatePrivateDrafts
    }
    override val plannerRepository: PlannerRepository = PlannerRepository(
        database = database,
        scheduler = WorkManagerReminderScheduler(context),
        time = time,
        syncAuthoring = syncAuthoring,
    )
    override val routineRepository: RoutineRepository = RoutineRepository(
        routineDao = database.routineDao(),
        database = database,
        planner = plannerRepository,
        syncAuthoring = syncAuthoring,
    )
    override val programRepository: ProgramRepository = ProgramRepository(
        database = database,
        routines = routineRepository,
        exercises = exerciseRepository,
        time = time,
        syncAuthoring = syncAuthoring,
        planner = plannerRepository,
    )
    /** The week the user pinned. Nothing else in the app is allowed to write it. */
    override val scheduleRepository: ScheduleRepository = ScheduleRepository(database.scheduleDao())
    override val goalRepository: GoalRepository = GoalRepository(
        dao = database.goalDao(),
        onGoalUpserted = syncAuthoringBridge::notifyGoalUpserted,
        onGoalDeleted = syncAuthoringBridge::notifyGoalDeleted,
        database = database,
        onCommitted = syncAuthoringBridge::notifySyncCommitted,
    )
    override val pendingOccurrenceId = MutableStateFlow<String?>(null)
    override val workoutRepository: WorkoutRepository = WorkoutRepository(
        database,
        database.workoutDao(),
        dbMaintenance,
        restoreBlocksStart = { backupService.restoreBlocksStart() },
    ).also { it.beforeWorkoutDestruction = ::invalidatePrivateDrafts }
    override val completedTrainingRepository: CompletedTrainingRepository =
        CompletedTrainingRepository(workoutRepository, activityRepository, time)
    /**
     * The one writer that spans preferences, routines and the schedule together. Constructed
     * here rather than in the view model because that ordering is a property of the app, not
     * of a screen.
     */
    override val onboardingApplier: OnboardingApplier = OnboardingApplier(
        database = database,
        routineRepository = routineRepository,
        scheduleRepository = scheduleRepository,
        preferencesRepository = preferencesRepository,
    )
    // Exposed so the alarm receiver can read timer state after a process death, before any
    // ViewModel exists.
    override val restTimerStatePersistence: RestTimerStatePersistence =
        SharedPrefsRestTimerStatePersistence(context)
    override val restTimerStore: RestTimerStore = RestTimerStore()
    override val restTimerController: RestTimerController =
        RestTimerController(
            context,
            restTimerStore,
            restTimerStatePersistence,
            ioDispatcher = ioDispatcher,
        ).also { controller ->
            workoutRepository.onWorkoutSessionStarted = { controller.stopIfCooldown() }
        }
    override val workoutDraftCache: WorkoutDraftCache = WorkoutDraftCache().also {
        it.persistence = durableWorkoutDrafts
    }

    // Every finish and every discard in the app routes through these two, so no surface can
    // end a workout while leaving a rest timer running or a draft pointing at a dead session.
    override val finishWorkout: FinishWorkout = FinishWorkout(
        workoutRepository = workoutRepository,
        restTimer = restTimerController,
        draftCache = workoutDraftCache,
    )
    override val discardWorkout: DiscardWorkout = DiscardWorkout(
        workoutRepository = workoutRepository,
        restTimer = restTimerController,
        draftCache = workoutDraftCache,
    )

    /** One analytics pipeline behind Home, Schedule and Progress. */
    override val trainingInsights: TrainingInsightsSource = TrainingInsightsSource(
        workoutRepository = workoutRepository,
        routineRepository = routineRepository,
        exerciseRepository = exerciseRepository,
        preferencesRepository = preferencesRepository,
        scheduleRepository = scheduleRepository,
        activityRepository = activityRepository,
    )

    /**
     * A one-shot request to preview a suggested week, handed from Home's empty hero to the Plan
     * tab. App-scoped state rather than a nav argument or a captured lambda for the usual
     * reason: the tap and the arrival are separated by a navigation, and an Activity recreated
     * in between would drop a callback. The Plan tab consumes it exactly once and writes false
     * back; nothing is persisted by the deep link.
     */
    override val pendingWeekSuggestion = MutableStateFlow(false)

    override val pendingAnswerReplay = MutableStateFlow(false)

    override val pendingCustomWeek =
        MutableStateFlow<com.sinura.personaltrainer.domain.CustomWeekLaunch?>(null)

    override val startTrainingDay: StartTrainingDay = StartTrainingDay(
        workoutRepository = workoutRepository,
        routineRepository = routineRepository,
    )
    override val confirmActivity: ConfirmActivity =
        ConfirmActivity(activityRepository, IdFactory.Uuid, time)
    override val startLiveActivity: StartLiveActivity =
        StartLiveActivity(activityRepository, IdFactory.Uuid, time)
    override val discardActivity: DiscardActivity = DiscardActivity(activityRepository)
    override val finishActivity: FinishActivity = FinishActivity(activityRepository, time)
    override val cardioTimerPersistence: SharedPrefsCardioTimerPersistence =
        SharedPrefsCardioTimerPersistence(context)
    override val completeTraining: CompleteTraining = CompleteTraining(
        strengthFinish = finishWorkout,
        activityConfirm = confirmActivity,
        activityFinish = finishActivity,
        cardioTimerPersistence = cardioTimerPersistence,
    )
    override val startLiveCardio: StartLiveCardio = StartLiveCardio(
        startLiveActivity = startLiveActivity,
        cardioTimerPersistence = cardioTimerPersistence,
        onSessionStarted = { restTimerController.stopIfCooldown() },
    )
    override val startOccurrence: StartOccurrence = StartOccurrence(
        plannerRepository = plannerRepository,
        routineRepository = routineRepository,
        startTrainingDay = startTrainingDay,
        startLiveCardio = startLiveCardio,
    )
    override val backupPassphraseSealer: BackupPassphraseSealer =
        KeystoreBackupPassphraseSealer()

    override val accountAuth = supabaseRuntime?.auth ?: UnconfiguredAccountAuth()

    override val backupService: BackupService = BackupService(
        localBackupRepository = LocalBackupRepository(
            database = database,
            activityDao = database.activityDao(),
            plannerDao = database.plannerDao(),
            goalDao = database.goalDao(),
            preferencesRepository = preferencesRepository,
            // Runs at the wipe choke point: both of these hold a session id that is about to
            // stop existing, and a running rest timer would keep counting for a dead workout.
            onBeforeRestore = {
                restTimerController.stop()
                workoutDraftCache.clearAll()
            },
            onPlanDataRestored = {
                syncAuthoring?.onRoutinesChanged()
                syncAuthoring?.onTemplatesChanged()
                syncAuthoring?.onCustomExercisesChanged()
                syncAuthoring?.onBodyweightChanged()
                syncAuthoring?.onGoalsChanged()
                syncAuthoring?.onAccountPrefsChanged()
                syncAuthoring?.onPhase1Changed()
                syncAuthoring?.requestSyncAfterCommit()
                syncCoordinator.resetCursorsAfterRestore()
            },
            safetySnapshotDir = java.io.File(context.filesDir, "safety-snapshots"),
        ),
        preferencesRepository = preferencesRepository,
        dbMaintenance = dbMaintenance,
        driveAuthClient = DriveAuthClient(),
        driveRestClient = DriveRestClient(),
        networkChecker = NetworkChecker(context),
        restoreJournal = RestoreJournalStore(java.io.File(context.filesDir, "restore-journal")),
        plannerRepository = plannerRepository,
        ioDispatcher = ioDispatcher,
    ).also { it.invalidatePrivateDrafts = ::invalidatePrivateDrafts }
    override val afterWorkoutBackup: AfterWorkoutBackup = AfterWorkoutBackup(
        prefs = preferencesRepository,
        sealer = backupPassphraseSealer,
        scope = CoroutineScope(SupervisorJob() + ioDispatcher),
        upload = AfterWorkoutUpload { activity, launchResolution, password ->
            backupService.createBackup(activity = activity, launchResolution = launchResolution, password = password)
        },
    )
}

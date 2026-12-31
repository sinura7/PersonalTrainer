package com.sinura.personaltrainer.ui.settings


import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.res.stringResource
import com.sinura.personaltrainer.BuildConfig
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.diagnostics.DiagnosticMetadata
import com.sinura.personaltrainer.data.backup.BackupJson
import com.sinura.personaltrainer.domain.ClockFormat
import com.sinura.personaltrainer.domain.CoachPreferences
import com.sinura.personaltrainer.domain.PlanSetupCopy
import com.sinura.personaltrainer.domain.SchedulePreferences
import com.sinura.personaltrainer.domain.AccountAuthCopy
import com.sinura.personaltrainer.domain.LegalCopy
import com.sinura.personaltrainer.domain.SavePosture
import com.sinura.personaltrainer.domain.SavePostureCopy
import com.sinura.personaltrainer.domain.CapabilityState
import com.sinura.personaltrainer.domain.PhoneCapabilities
import com.sinura.personaltrainer.domain.PhoneCapability
import com.sinura.personaltrainer.domain.SettingsHomeCopy
import com.sinura.personaltrainer.domain.TrainingAge
import com.sinura.personaltrainer.domain.TrainingPlace
import com.sinura.personaltrainer.domain.Weekday
import com.sinura.personaltrainer.ui.units.DateCopy
import com.sinura.personaltrainer.ui.findActivity
import com.sinura.personaltrainer.ui.components.ConfirmActionDialog
import com.sinura.personaltrainer.ui.components.GymErrorBanner
import com.sinura.personaltrainer.ui.components.GymNoticeBanner
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.reminders.ReminderPrefsSection
import com.sinura.personaltrainer.ui.reminders.openAppNotificationSettings
import com.sinura.personaltrainer.ui.reminders.rememberNotificationsEnabled
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.update.DebugUpdateBanner
import com.sinura.personaltrainer.ui.update.debugUpdateSettingsSummary
import com.sinura.personaltrainer.ui.update.rememberDebugUpdatePort

@Composable
fun SettingsScreen(
    onOpenGuidedSetup: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(),
) {
    val prefs by viewModel.uiState.collectAsStateWithLifecycle()
    val gymCount by viewModel.activeGymCount.collectAsStateWithLifecycle(initialValue = 0)
    val backup by viewModel.backup.uiState.collectAsStateWithLifecycle()
    val account by viewModel.account.uiState.collectAsStateWithLifecycle()
    val savePosture by viewModel.savePostureState.collectAsStateWithLifecycle()
    val pendingSubpage by viewModel.pendingSettingsSubpage.collectAsStateWithLifecycle()
    val settingsError by viewModel.settingsError.collectAsStateWithLifecycle()
    val selectedUnit = prefs.weightUnit
    val clockFormat = prefs.clockFormat
    val schedulePrefs = prefs.schedule
    val reminderPrefs = prefs.reminders
    val restPrefs = prefs.restTimer
    val offerExactAlarmAccess = prefs.offerExactAlarmAccess
    val phoneSnapshot = rememberPhoneCapabilitySnapshot(viewModel.phoneCapabilities())
    val permissionsSummary = SettingsHomeCopy.permissionsSummary(
        PhoneCapabilities.missingCount(phoneSnapshot.states),
    )
    val coachPrefs = prefs.coach
    val bodyweightKg = prefs.bodyweightKg
    val preferredDays = prefs.preferredDays
    val checkInWeekday = prefs.bodyweightCheckInWeekday
    val trainingAge = prefs.trainingAge
    val trainingPlace = prefs.trainingPlace
    val generateNotice by viewModel.generateNotice.collectAsStateWithLifecycle()
    val generateConfirm by viewModel.generateConfirm.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()
    val debugUpdate = rememberDebugUpdatePort()
    val notice by debugUpdate.ui.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(viewModel.openPage.value) }
    var detailGymId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingDetailGym by rememberSaveable { mutableStateOf(false) }
    var pendingAccountDelete by rememberSaveable { mutableStateOf(false) }
    var pendingSignOut by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = page != SettingsPage.HOME) {
        page = if (page == SettingsPage.GYM_DETAIL) SettingsPage.GYMS else SettingsPage.HOME
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAlarmCapability()
        debugUpdate.onSettingsOpened()
    }

    LaunchedEffect(page) {
        viewModel.rememberPage(page)
    }

    LaunchedEffect(pendingSubpage) {
        pendingSubpage?.let {
            page = it
            viewModel.consumePendingSettingsSubpage()
        }
    }

    val resolutionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.backup.onResolutionFinished(result.resultCode == Activity.RESULT_OK)
    }

    // The lock-screen challenge before the backup password is shown.
    val revealLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.backup.onPasswordRevealAuthenticated(result.resultCode == Activity.RESULT_OK)
    }

    // Local file export/import. Deliberately independent of Google: if the OAuth client or
    // the signing key is ever lost, this is still a complete way in and out of the data.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BackupJson.MIME_TYPE),
    ) { uri ->
        if (uri != null) viewModel.backup.exportToFile(uri) else viewModel.backup.cancelProtect()
    }

    LaunchedEffect(backup.launchExportPicker) {
        if (backup.launchExportPicker) {
            exportLauncher.launch(viewModel.backup.exportFileName())
            viewModel.backup.onExportPickerLaunched()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.backup.requestFileRestore(it) } }

    var pendingSafetyExportId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSafetyDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val exportSafetyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BackupJson.MIME_TYPE),
    ) { uri ->
        val id = pendingSafetyExportId
        pendingSafetyExportId = null
        if (uri != null && id != null) {
            viewModel.backup.exportSafetySnapshot(id, uri)
        } else {
            viewModel.backup.cancelProtect()
        }
    }

    LaunchedEffect(backup.launchSafetyExportPicker) {
        if (backup.launchSafetyExportPicker) {
            exportSafetyLauncher.launch(viewModel.backup.exportSafetyFileName())
            viewModel.backup.onSafetyExportPickerLaunched()
        }
    }

    // State, not an event: a consent request raised while this screen was recomposing or
    // rotating used to be dropped, leaving the backup UI stuck busy forever.
    val pendingResolution by viewModel.backup.pendingResolution.collectAsStateWithLifecycle()
    LaunchedEffect(pendingResolution) {
        val sender = pendingResolution ?: return@LaunchedEffect
        resolutionLauncher.launch(IntentSenderRequest.Builder(sender).build())
        viewModel.backup.onResolutionLaunched()
    }

    val pendingPasswordReveal by viewModel.backup.pendingPasswordReveal.collectAsStateWithLifecycle()
    LaunchedEffect(pendingPasswordReveal) {
        val challenge = pendingPasswordReveal ?: return@LaunchedEffect
        revealLauncher.launch(challenge)
        viewModel.backup.onPasswordRevealLaunched()
    }

    val revealedPassword by viewModel.backup.revealedPassword.collectAsStateWithLifecycle()
    revealedPassword?.let { shown ->
        RevealedPasswordDialog(
            password = shown,
            onDismiss = viewModel.backup::dismissRevealedPassword,
        )
    }

    val goHome = { page = SettingsPage.HOME }
    val openGymDetail: (String) -> Unit = { gymId ->
        detailGymId = gymId
        page = SettingsPage.GYM_DETAIL
    }
    Column(modifier = Modifier.fillMaxSize()) {
        settingsError?.let { message ->
            GymErrorBanner(
                message = message,
                onRetry = viewModel::retrySettingsSave,
            )
        }
        Box(modifier = Modifier.weight(1f)) {
    when (page) {
            SettingsPage.HOME -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsHeader()
                    if (BuildConfig.DEBUG && notice.showBanner) {
                        DebugUpdateBanner(
                            ui = notice,
                            onInstall = debugUpdate::install,
                            onDismiss = debugUpdate::dismissBanner,
                            modifier = Modifier.padding(
                                horizontal = Metrics.gutter,
                                vertical = Metrics.space2,
                            ),
                        )
                    }
                    SettingsHome(
                        gymsSummary = SettingsHomeCopy.gymsSummary(gymCount),
                        displaySummary = SettingsHomeCopy.displaySummary(
                            unit = selectedUnit,
                            clock = clockFormat,
                            distance = prefs.distanceUnit,
                        ),
                        remindersSummary = SettingsHomeCopy.remindersSummary(
                            reminderPrefs,
                            clockFormat,
                        ),
                        generatorSummary = SettingsHomeCopy.generatorSummary(
                            daysPerWeek = schedulePrefs.trainingDaysPerWeek,
                            preferredDays = preferredDays,
                            split = schedulePrefs.splitStyle,
                            goal = coachPrefs.goal,
                        ),
                        restSummary = SettingsHomeCopy.restSummary(restPrefs),
                        permissionsSummary = permissionsSummary,
                        bodyweightSummary = SettingsHomeCopy.bodyweightSummary(
                            bodyweightKg = bodyweightKg,
                            unit = selectedUnit,
                            checkIn = checkInWeekday,
                        ),
                        savePostureSummary = SavePostureCopy.settingsSummary(savePosture.posture),
                        accountSummary = SettingsHomeCopy.accountSummary(
                            signedIn = account.signedIn,
                            syncPaused = account.sync.paused,
                        ),
                        onOpen = { page = it },
                        updateSummary = if (BuildConfig.DEBUG) {
                            debugUpdateSettingsSummary(notice)
                        } else {
                            null
                        },
                        onOpenUpdate = debugUpdate::install,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SettingsPage.GYMS -> SettingsSubpage(
                title = stringResource(R.string.gym_settings_title),
                onBack = goHome,
            ) {
                GymsSection(onOpenGym = openGymDetail)
            }
            SettingsPage.GYM_DETAIL -> {
                val gymsViewModel: GymsViewModel = viewModel()
                val detailViewModel: GymDetailViewModel = viewModel()
                val gymsState by gymsViewModel.uiState.collectAsStateWithLifecycle()
                val detailState by detailViewModel.uiState.collectAsStateWithLifecycle()
                val wantedGymId = detailGymId
                val detailGym = if (wantedGymId == null) {
                    detailState.gym
                } else {
                    gymsState.gyms.firstOrNull { it.id == wantedGymId } ?: detailState.gym
                }
                SettingsSubpage(
                    title = detailGym?.name ?: stringResource(R.string.gym_settings_title),
                    onBack = { page = SettingsPage.GYMS },
                ) {
                    val id = detailGymId
                    if (id != null) {
                        GymDetailSection(
                            gymId = id,
                            onEditGym = { editingDetailGym = true },
                            viewModel = detailViewModel,
                        )
                    }
                }
                if (editingDetailGym && detailGym != null) {
                    GymEditSheet(
                        gym = detailGym,
                        viewModel = gymsViewModel,
                        onDismiss = { editingDetailGym = false },
                    )
                }
            }
            SettingsPage.DISPLAY -> SettingsSubpage(
                title = SettingsHomeCopy.DISPLAY,
                onBack = goHome,
            ) {
                DisplayPrefsSection(
                    selectedUnit = selectedUnit,
                    distanceUnit = prefs.distanceUnit,
                    clockFormat = clockFormat,
                    onSelectUnit = viewModel::setWeightUnit,
                    onSelectDistance = viewModel::setDistanceUnit,
                    onSelectClock = viewModel::setClockFormat,
                )
            }
            SettingsPage.REMINDERS -> SettingsSubpage(
                title = SettingsHomeCopy.REMINDERS,
                onBack = goHome,
                scroll = false,
            ) {
                ReminderPrefsSection(
                    preferences = reminderPrefs,
                    clockFormat = clockFormat,
                    notificationsEnabled = rememberNotificationsEnabled(),
                    onOptOut = viewModel::setReminderOptOut,
                    onQuietHours = viewModel::setReminderQuietHours,
                    onSetDayAlarm = viewModel::setDayAlarm,
                    onClearDayAlarm = viewModel::clearDayAlarm,
                    onOpenNotificationSettings = {
                        openAppNotificationSettings(context)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            SettingsPage.GENERATOR -> SettingsSubpage(
                title = SettingsHomeCopy.GENERATOR,
                onBack = goHome,
            ) {
                SettingsGeneratorPane(
                    schedulePrefs = schedulePrefs,
                    preferredDays = preferredDays,
                    trainingAge = trainingAge,
                    trainingPlace = trainingPlace,
                    coachPrefs = coachPrefs,
                    generateNotice = generateNotice,
                    generateConfirm = generateConfirm,
                    viewModel = viewModel,
                )
            }
            SettingsPage.REST -> SettingsSubpage(
                title = SettingsHomeCopy.REST,
                onBack = goHome,
            ) {
                RestTimerPrefsSection(
                    preferences = restPrefs,
                    offerExactAlarmAccess = offerExactAlarmAccess,
                    onAllowPreciseRestAlerts = {
                        viewModel.exactAlarmSettingsIntent()?.let { context.startActivity(it) }
                    },
                    onSound = viewModel::setRestSoundEnabled,
                    onVibrate = viewModel::setRestVibrationEnabled,
                    onPreview = viewModel::previewRestCompleteCue,
                    onTick = viewModel::setRestTickEnabled,
                    onDefaultRest = viewModel::setDefaultRestSeconds,
                    onCustomDefault = viewModel::setDefaultRestCustom,
                    onLeadIn = viewModel::setHoldLeadInSeconds,
                )
            }
            SettingsPage.PERMISSIONS -> SettingsSubpage(
                title = SettingsHomeCopy.PERMISSIONS_SUBTITLE,
                onBack = goHome,
            ) {
                PermissionsSection(snapshot = phoneSnapshot)
            }
            SettingsPage.BODYWEIGHT -> SettingsSubpage(
                title = SettingsHomeCopy.BODYWEIGHT,
                onBack = goHome,
            ) {
                BodyweightPrefsSection(
                    bodyweightKg = bodyweightKg,
                    unit = selectedUnit,
                    weekStart = schedulePrefs.weekStart,
                    daysPerWeek = schedulePrefs.trainingDaysPerWeek,
                    preferredDays = preferredDays,
                    checkInOverride = checkInWeekday,
                    onRecordBodyweight = viewModel::recordBodyweight,
                    onClearBodyweight = viewModel::clearBodyweight,
                    onCheckInDay = viewModel::setBodyweightCheckInWeekday,
                    history = prefs.bodyweightLog,
                    onCorrectDay = viewModel::correctBodyweight,
                    onDeleteDay = viewModel::deleteBodyweightDay,
                )
            }
            SettingsPage.SAVE_POSTURE -> SettingsSubpage(
                title = SavePostureCopy.SETTINGS_TITLE,
                onBack = goHome,
            ) {
                SavePostureSection(
                    posture = savePosture.posture,
                    syncPaused = account.sync.paused,
                    onUseAccount = {
                        viewModel.chooseSavePosture(SavePosture.ACCOUNT)
                        page = SettingsPage.ACCOUNT
                    },
                    onUseLocal = {
                        viewModel.chooseSavePosture(SavePosture.LOCAL)
                    },
                    onOpenAccount = { page = SettingsPage.ACCOUNT },
                    onOpenBackup = { page = SettingsPage.BACKUP },
                )
            }
            SettingsPage.ACCOUNT -> SettingsSubpage(
                title = SettingsHomeCopy.ACCOUNT,
                onBack = goHome,
            ) {
                AccountSection(
                    state = account,
                    onSignIn = viewModel.account::signIn,
                    onSignUp = viewModel.account::signUp,
                    onSignOut = {
                        if (account.sync.active && account.sync.pendingCount > 0) {
                            pendingSignOut = true
                        } else {
                            viewModel.account.signOut()
                        }
                    },
                    onDeleteAccount = { pendingAccountDelete = true },
                    onClearError = viewModel.account::clearError,
                    onLeaveAccount = goHome,
                    onOpenPrivacy = { openLegalUrl(context, LegalCopy.PRIVACY_POLICY_URL) },
                )
            }
            SettingsPage.BACKUP -> SettingsSubpage(
                title = SettingsHomeCopy.BACKUP,
                onBack = goHome,
            ) {
                SettingsBackupPane(
                    backup = backup,
                    clockFormat = clockFormat,
                    viewModel = viewModel,
                    activity = activity,
                    onImportFile = {
                        importLauncher.launch(arrayOf(BackupJson.MIME_TYPE, "text/plain", "*/*"))
                    },
                    onExportSafety = {
                        pendingSafetyExportId = it
                        viewModel.backup.beginSafetyExport()
                    },
                    onDeleteSafety = { pendingSafetyDeleteId = it },
                )
            }
            SettingsPage.PLAN -> SettingsSubpage(
                title = SettingsHomeCopy.PLAN,
                onBack = goHome,
            ) {
                PlanSetupSection(onRerun = onOpenGuidedSetup)
            }
            SettingsPage.LOG -> SettingsSubpage(
                title = SettingsHomeCopy.LOG,
                onBack = goHome,
            ) {
                if (BuildConfig.DEBUG) LogRedactSection()
            }
            SettingsPage.FOUNDATION -> SettingsSubpage(
                title = SettingsHomeCopy.FOUNDATION,
                onBack = goHome,
            ) {
                if (BuildConfig.DEBUG) FoundationGenerationSection()
            }
            SettingsPage.DIAGNOSTICS -> SettingsSubpage(
                title = SettingsHomeCopy.DIAGNOSTICS,
                onBack = goHome,
            ) {
                DiagnosticsSection(
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Temper diagnostics")
                            putExtra(Intent.EXTRA_TEXT, DiagnosticMetadata.bundle(context))
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(send, "Share diagnostics"))
                        }
                    },
                    onClear = { DiagnosticMetadata.clear(context) },
                )
            }
            SettingsPage.ABOUT -> SettingsSubpage(
                title = SettingsHomeCopy.ABOUT,
                onBack = goHome,
            ) {
                AboutSection(
                    onOpenLog = { page = SettingsPage.LOG },
                    onOpenFoundation = { page = SettingsPage.FOUNDATION },
                    onOpenPrivacy = { openLegalUrl(context, LegalCopy.PRIVACY_POLICY_URL) },
                )
            }
        }
        }
    }

    backup.pendingPreview?.let { preview ->
        ConfirmActionDialog(
            title = "Replace all training data?",
            body = preview.body,
            confirmLabel = "Restore backup",
            destructive = true,
            onConfirm = { viewModel.backup.confirmRestore() },
            onDismiss = viewModel.backup::cancelRestore,
        )
    }

    backup.pendingProtect?.let { kind ->
        ProtectBackupDialog(
            drive = kind == BackupProtectKind.DRIVE_BACKUP,
            onConfirm = { password, confirm ->
                viewModel.backup.submitProtect(password, confirm, activity)
            },
            onAdvanced = viewModel.backup::beginPlaintextExport,
            onDismiss = viewModel.backup::cancelProtect,
        )
    }

    if (backup.pendingAutoBackupArm) {
        ProtectBackupDialog(
            drive = true,
            onConfirm = { password, confirm ->
                viewModel.backup.submitAutoBackupPassphrase(password, confirm)
            },
            onAdvanced = null,
            onDismiss = viewModel.backup::cancelAutoBackupArm,
            arming = true,
        )
    }

    if (backup.pendingUnlock) {
        UnlockBackupDialog(
            onConfirm = viewModel.backup::unlockPending,
            onDismiss = viewModel.backup::cancelUnlock,
        )
    }

    if (backup.pendingPlaintextWarning) {
        ConfirmActionDialog(
            title = "Export without a password?",
            body = "Anyone who can read this file can read your training history " +
                "and bodyweight. A password is the only thing that keeps it from " +
                "being readable.",
            confirmLabel = "Export anyway",
            destructive = true,
            onConfirm = { viewModel.backup.confirmPlaintextWarning(activity) },
            onDismiss = viewModel.backup::cancelPlaintextWarning,
        )
    }

    if (pendingSignOut && account.signedIn) {
        ConfirmActionDialog(
            title = AccountAuthCopy.SIGN_OUT_PENDING_TITLE,
            body = AccountAuthCopy.signOutPendingBody(account.sync.pendingCount),
            confirmLabel = AccountAuthCopy.SIGN_OUT_PENDING_CONFIRM,
            destructive = true,
            onConfirm = {
                pendingSignOut = false
                viewModel.account.signOut()
            },
            onDismiss = { pendingSignOut = false },
        )
    }

    if (pendingAccountDelete && account.signedIn && account.deleteAvailable) {
        DeleteAccountDialog(
            accountEmail = account.session!!.email,
            busy = account.busy == AccountBusyKind.DELETE_ACCOUNT,
            onConfirm = {
                pendingAccountDelete = false
                viewModel.account.deleteAccount()
            },
            onDismiss = { pendingAccountDelete = false },
        )
    }

    backup.safetySnapshots.firstOrNull { it.id == pendingSafetyDeleteId }?.let { snap ->
        ConfirmActionDialog(
            title = "Delete this safety copy?",
            body = "This removes the copy made on " +
                DateCopy.dateTime(snap.createdAtMillis, clockFormat) +
                ". Training data on this phone is unchanged.",
            confirmLabel = "Delete copy",
            destructive = true,
            onConfirm = {
                pendingSafetyDeleteId = null
                viewModel.backup.deleteSafetySnapshot(snap.id)
            },
            onDismiss = { pendingSafetyDeleteId = null },
        )
    }
}

@Composable
internal fun SettingsGeneratorPane(
    schedulePrefs: SchedulePreferences,
    preferredDays: Set<Weekday>,
    trainingAge: TrainingAge,
    trainingPlace: TrainingPlace?,
    coachPrefs: CoachPreferences,
    generateNotice: String?,
    generateConfirm: Boolean,
    viewModel: SettingsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap)) {
        SchedulePrefsSection(
            preferences = schedulePrefs,
            preferredDays = preferredDays,
            trainingAge = trainingAge,
            trainingPlace = trainingPlace,
            onDays = viewModel::setTrainingDays,
            onSplit = viewModel::setSplitStyle,
            onWeekStart = viewModel::setWeekStart,
            onTogglePreferredDay = viewModel::togglePreferredDay,
            onTrainingAge = viewModel::setTrainingAge,
            onTrainingPlace = viewModel::setTrainingPlace,
        )
        CoachingSection(
            preferences = coachPrefs,
            onGoal = viewModel::setTrainingGoal,
            onEmphasis = viewModel::setTrainingEmphasis,
            onToggleEquipment = viewModel::toggleEquipment,
        )
        generateNotice?.let { notice ->
            GymNoticeBanner(
                title = notice,
                body = "Home and Plan show the new week.",
                actionLabel = "OK",
                onAction = viewModel::dismissGenerateNotice,
            )
        }
        SecondaryGymButton(
            text = "Generate a week",
            onClick = viewModel::requestGenerateWeek,
            height = Metrics.touchMin,
        )
    }
    if (generateConfirm) {
        ConfirmActionDialog(
            title = PlanSetupCopy.GENERATE_TITLE,
            body = PlanSetupCopy.GENERATE_BODY,
            confirmLabel = PlanSetupCopy.GENERATE_CONFIRM,
            onConfirm = viewModel::generateWeek,
            onDismiss = viewModel::cancelGenerateWeek,
        )
    }
}

@Composable
private fun SettingsBackupPane(
    backup: BackupUiState,
    clockFormat: ClockFormat,
    viewModel: SettingsViewModel,
    activity: Activity,
    onImportFile: () -> Unit,
    onExportSafety: (String) -> Unit,
    onDeleteSafety: (String) -> Unit,
) {
    BackupRestoreSection(
        state = backup,
        clock = clockFormat,
        onSignIn = { viewModel.backup.signIn(activity) },
        onSignOut = { viewModel.backup.signOut(activity) },
        onCreateBackup = { viewModel.backup.beginDriveBackup() },
        onAutoBackupChange = viewModel.backup::setAutoBackupEnabled,
        onShowBackupPassword = viewModel.backup::beginRevealBackupPassword,
        onRefresh = { viewModel.backup.refreshBackups(activity) },
        onRestore = { file -> viewModel.backup.requestRestore(activity, file) },
        onExportFile = { viewModel.backup.beginFileExport() },
        onExportPlaintext = { viewModel.backup.beginPlaintextExport() },
        onImportFile = onImportFile,
        onExportSafety = onExportSafety,
        onRestoreSafety = viewModel.backup::requestSafetyRestore,
        onDeleteSafety = onDeleteSafety,
        onDismissError = viewModel.backup::dismissError,
        onFinishRestore = viewModel.backup::finishRestore,
        onDismissRestoreNote = viewModel.backup::dismissRestoreNote,
    )
}

object SettingsTags {
    const val EXPORT_FILE = "settings-export-file"
    /** One GET READY length on the Rest timer page (P2b). */
    fun leadInChoice(seconds: Int): String = "settings-lead-in-$seconds"
    const val SHARE_DIAGNOSTICS = "settings-share-diagnostics"
    const val CLEAR_DIAGNOSTICS = "settings-clear-diagnostics"
    const val DISPLAY = "settings-display"
    const val BODYWEIGHT = "settings-bodyweight"
    const val REDACT_LOGS = "settings-redact-logs"
    const val AUTO_BACKUP = "settings-auto-backup"
    const val SHOW_BACKUP_PASSWORD = "settings-show-backup-password"
    const val PLAY_COMPLETE_CUE = "settings-play-complete-cue"
    const val HOME = "settings-home"
    const val ROW_GYMS = "settings-row-gyms"
    const val ROW_DISPLAY = "settings-row-display"
    const val ROW_REMINDERS = "settings-row-reminders"
    const val ROW_GENERATOR = "settings-row-generator"
    const val ROW_REST = "settings-row-rest"
    const val ROW_PERMISSIONS = "settings-row-permissions"
    const val ROW_BODYWEIGHT = "settings-row-bodyweight"
    const val PERMISSIONS = "settings-permissions"
    fun permissionRow(capability: PhoneCapability): String =
        "settings-permission-${capability.name.lowercase()}"
    fun permissionFix(capability: PhoneCapability): String =
        "settings-permission-fix-${capability.name.lowercase()}"
    fun permissionChip(state: CapabilityState): String = when (state) {
        CapabilityState.GRANTED -> "settings-permission-chip-granted"
        CapabilityState.MISSING -> "settings-permission-chip-missing"
        CapabilityState.NOT_ON_THIS_PHONE -> "settings-permission-chip-not_on_this_phone"
    }
    const val ROW_SAVE_POSTURE = "settings-row-save-posture"
    const val SAVE_POSTURE = "settings-save-posture"
    const val SAVE_POSTURE_CURRENT = "settings-save-posture-current"
    const val SAVE_POSTURE_USE_ACCOUNT = "settings-save-posture-use-account"
    const val SAVE_POSTURE_USE_LOCAL = "settings-save-posture-use-local"
    const val SAVE_POSTURE_OPEN_ACCOUNT = "settings-save-posture-open-account"
    const val SAVE_POSTURE_OPEN_BACKUP = "settings-save-posture-open-backup"
    const val ROW_ACCOUNT = "settings-row-account"
    const val ROW_BACKUP = "settings-row-backup"
    const val ACCOUNT = "settings-account"
    const val ACCOUNT_ENTRY = "settings-account-entry"
    const val ACCOUNT_ENTRY_OPEN = "settings-account-entry-open"
    const val ACCOUNT_ENTRY_DISMISS = "settings-account-entry-dismiss"
    const val ACCOUNT_CREDENTIALS = "settings-account-credentials"
    const val ACCOUNT_CREDENTIALS_BACK = "settings-account-credentials-back"
    const val ACCOUNT_EMAIL = "settings-account-email"
    const val ACCOUNT_EMAIL_FIELD = "settings-account-email-field"
    const val ACCOUNT_PASSWORD_FIELD = "settings-account-password-field"
    const val ACCOUNT_SIGN_IN = "settings-account-sign-in"
    const val ACCOUNT_SIGN_UP = "settings-account-sign-up"
    const val ACCOUNT_SIGN_OUT = "settings-account-sign-out"
    const val ACCOUNT_DELETE = "settings-account-delete"
    const val ACCOUNT_DELETE_UNAVAILABLE = "settings-account-delete-unavailable"
    const val ACCOUNT_DELETE_EMAIL_FIELD = "settings-account-delete-email-field"
    const val ACCOUNT_DELETE_CONFIRM = "settings-account-delete-confirm"
    const val ACCOUNT_PRIVACY = "settings-account-privacy"
    const val ABOUT_PRIVACY = "settings-about-privacy"
    const val ABOUT_MOVEKIT = "settings-about-movekit"
    const val ACCOUNT_ERROR = "settings-account-error"
    const val ACCOUNT_SYNC = "settings-account-sync"
    const val ACCOUNT_SYNC_PAUSED = "settings-account-sync-paused"
    const val ACCOUNT_SYNC_QUARANTINE = "settings-account-sync-quarantine"
    const val SAVE_POSTURE_SYNC_PAUSED = "settings-save-posture-sync-paused"
    const val ROW_PLAN = "settings-row-plan"
    const val ROW_DIAGNOSTICS = "settings-row-diagnostics"
    const val ROW_ABOUT = "settings-row-about"
    const val ROW_UPDATE = "settings-row-update"
    const val ROW_LOG = "settings-row-log"
    const val ROW_FOUNDATION = "settings-row-foundation"
}

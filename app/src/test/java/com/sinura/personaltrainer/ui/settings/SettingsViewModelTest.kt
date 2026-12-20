package com.sinura.personaltrainer.ui.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.data.backup.SafetySnapshot
import com.sinura.personaltrainer.data.backup.SafetySnapshotMeta
import com.sinura.personaltrainer.domain.BackupPrompt
import com.sinura.personaltrainer.domain.ExactAlarmAttempt
import com.sinura.personaltrainer.testutil.TestSetInput
import com.sinura.personaltrainer.testutil.TestWaits
import com.sinura.personaltrainer.testutil.awaitFirst
import com.sinura.personaltrainer.testutil.catchingUncaught
import com.sinura.personaltrainer.testutil.seedTestWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restore is disabled while a session is live — strength or cardio.
 * That flag must come from the live row, not from a remembered backup status.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: SettingsViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        dispatcher.scheduler.advanceUntilIdle()
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun inProgressSessionMarksRestoreBlocked() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        val idle = withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }
        assertFalse(idle.sessionLive)

        deps.workoutRepository.startFreeWorkout("Legs", gymId = "gym-af-weston")
        val live = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.sessionLive }
        }
        assertTrue(live.sessionLive)
    }

    @Test
    fun turningAutomaticBackupOnAsksForAPassphraseBeforeArming() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        val idle = withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }
        assertFalse(idle.autoBackupEnabled)
        assertFalse(idle.pendingAutoBackupArm)

        viewModel!!.backup.setAutoBackupEnabled(true)

        // The toggle alone must not arm anything: without a sealed passphrase the only
        // copy an unattended path could write would be plaintext.
        val asking = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.pendingAutoBackupArm }
        }
        assertFalse(asking.autoBackupEnabled)
        assertNull(deps.preferencesRepository.autoBackupSettings().sealedPassphrase)
    }

    @Test
    fun aConfirmedPassphraseArmsAutomaticBackupAndSurvivesAsCiphertext() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.setAutoBackupEnabled(true)
        assertTrue(viewModel!!.backup.submitAutoBackupPassphrase("correct horse", "correct horse"))

        val armed = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.autoBackupEnabled }
        }
        assertFalse(armed.pendingAutoBackupArm)

        val settings = deps.preferencesRepository.autoBackupSettings()
        assertTrue(settings.enabled)
        val sealed = settings.sealedPassphrase
        assertNotNull(sealed)
        // What is stored is not the passphrase. The sealer is the only thing that reads it.
        assertFalse(sealed!!.contains("correct horse"))
        assertEquals("correct horse", String(deps.backupPassphraseSealer.open(sealed)!!))
    }

    @Test
    fun aMismatchedConfirmationArmsNothing() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.setAutoBackupEnabled(true)
        assertFalse(viewModel!!.backup.submitAutoBackupPassphrase("correct horse", "clopper horse"))

        assertFalse(deps.preferencesRepository.autoBackupSettings().enabled)
        assertNull(deps.preferencesRepository.autoBackupSettings().sealedPassphrase)
    }

    @Test
    fun aFailedLockScreenRevealsNothing() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.setAutoBackupEnabled(true)
        viewModel!!.backup.submitAutoBackupPassphrase("correct horse", "correct horse")
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first { it.autoBackupEnabled } }

        viewModel!!.backup.onPasswordRevealAuthenticated(false)

        assertNull(viewModel!!.backup.revealedPassword.value)
    }

    @Test
    fun aPassedLockScreenShowsTheStoredPassword() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.setAutoBackupEnabled(true)
        viewModel!!.backup.submitAutoBackupPassphrase("correct horse", "correct horse")
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first { it.autoBackupEnabled } }

        viewModel!!.backup.onPasswordRevealAuthenticated(true)

        // This is the whole point of the row: arming stopped the app asking again, so the
        // sealed copy has to be readable back or a forgotten password seals Drive for good.
        val shown = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.revealedPassword.first { it != null }
        }
        assertEquals("correct horse", shown)

        viewModel!!.backup.dismissRevealedPassword()
        assertNull(viewModel!!.backup.revealedPassword.value)
    }

    @Test
    fun revealingWithNothingStoredSaysSoInsteadOfShowingBlank() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.onPasswordRevealAuthenticated(true)

        assertNull(viewModel!!.backup.revealedPassword.value)
        val failed = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.error != null }
        }
        assertTrue(failed.error!!.contains("No backup password"))
    }

    @Test
    fun turningItOffForgetsThePassphrase() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }

        viewModel!!.backup.setAutoBackupEnabled(true)
        viewModel!!.backup.submitAutoBackupPassphrase("correct horse", "correct horse")
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first { it.autoBackupEnabled } }

        viewModel!!.backup.setAutoBackupEnabled(false)

        withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first { !it.autoBackupEnabled } }
        // An unopenable secret for a feature that is off helps nobody, so it goes too.
        assertNull(deps.preferencesRepository.autoBackupSettings().sealedPassphrase)
    }

    @Test
    fun liveCardioMarksRestoreBlocked() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        val idle = withTimeout(TestWaits.FLOW_MS) { viewModel!!.backup.uiState.first() }
        assertFalse(idle.sessionLive)

        val now = com.sinura.personaltrainer.util.JvmTime.captureNow()
        val started = deps.startLiveActivity(
            "Easy run",
            listOf(
                com.sinura.personaltrainer.domain.CardioBlock(
                    id = "blk-live",
                    sortOrder = 0,
                    type = com.sinura.personaltrainer.domain.CardioType.RUN,
                    indoor = false,
                    elapsedSeconds = 0,
                    movingSeconds = 0,
                    distanceMeters = null,
                    elevationMeters = null,
                    heartRateBpm = null,
                    energyKj = null,
                    rpe = null,
                    routeRef = null,
                ),
            ),
            now,
        )
        assertTrue(started is com.sinura.personaltrainer.domain.ActivityWrite.Accepted)
        val live = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.sessionLive }
        }
        assertTrue(live.sessionLive)
    }

    @Test
    fun backupOlderThanFourteenDaysSurfacesThePrompt() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        val now = System.currentTimeMillis()
        val old = now - BackupPrompt.STALE_AFTER_MS - 1_000L
        deps.preferencesRepository.setLastBackup("personal-trainer-backup-old.json", old)
        deps.preferencesRepository.setLastVerifiedBackup("personal-trainer-backup-old.json", old)
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        val stale = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.lastBackupAt != null }
        }
        assertTrue(stale.backupStale)

        // A fresh upload alone is NOT freshness any more. Nothing has read this file back, so
        // the prompt stays up — and says so, rather than claiming there was no backup.
        deps.preferencesRepository.setLastBackup("personal-trainer-backup-now.json", now)
        val written = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.lastBackupAt == now }
        }
        assertTrue(written.backupStale)
        assertEquals(BackupPrompt.UNVERIFIED_CAPTION, written.backupCaption)

        // Read back and proven: only now does the nag clear.
        deps.preferencesRepository.setLastVerifiedBackup("personal-trainer-backup-now.json", now)
        val verified = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.lastVerifiedBackupAt == now }
        }
        assertFalse(verified.backupStale)
        assertEquals(BackupPrompt.FRESH_CAPTION, verified.backupCaption)
    }

    @Test
    fun configuringRestMarksExactAlarmPromptEligible() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        viewModel!!.uiState.first()
        viewModel!!.uiState.awaitFirst { !it.offerExactAlarmAccess }
        viewModel!!.refreshAlarmCapability()
        assertFalse(deps.preferencesRepository.restAlarmEligible.first())

        viewModel!!.setDefaultRestSeconds(75)
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.restTimer.defaultRestSeconds == 75 }
        }
        assertTrue(deps.preferencesRepository.restAlarmEligible.first())
        assertFalse(viewModel!!.uiState.value.offerExactAlarmAccess)
    }

    /** The third rest toggle writes the device-local key and counts as configuring rest. */
    @Test
    fun tickToggleWritesThePreferenceAndMarksExactAlarmPromptEligible() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        assertTrue(viewModel!!.uiState.first().restTimer.tickEnabled)
        assertFalse(deps.preferencesRepository.restAlarmEligible.first())
        viewModel!!.setRestTickEnabled(false)
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { !it.restTimer.tickEnabled }
        }
        assertTrue(deps.preferencesRepository.restAlarmEligible.first())
    }

    /**
     * The "Rest alerts" answer (audit RT-2): unknown until the saved one is read, so the sentence
     * never goes up on a guess, and kept once given.
     */
    @Test
    fun theRestAlertsAnswerIsReadBeforeItIsUsedAndKeptOnceGiven() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        assertNull("nothing is known before the settings file is read", viewModel!!.restAlertsAsked.value)
        assertEquals(false, viewModel!!.restAlertsAsked.awaitFirst { it != null })
        viewModel!!.markRestAlertsAsked()
        viewModel!!.restAlertsAsked.awaitFirst { it == true }
        assertTrue(deps.preferencesRepository.restAlertsAsked.first())
    }

    /** Given, the answer counts at once, before it is saved and even when it cannot be. */
    @Test
    fun theRestAlertsAnswerCountsBeforeItIsSaved() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
            prefsStoreDecorator = { UnreadableSettings },
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        assertEquals(false, viewModel!!.restAlertsAsked.awaitFirst { it != null })

        viewModel!!.markRestAlertsAsked()
        assertEquals(true, viewModel!!.restAlertsAsked.awaitFirst { it == true })
        assertFalse("nothing could be saved", deps.preferencesRepository.restAlertsAsked.first())
    }

    @Test
    fun aSettingsFileThatCannotBeWrittenDoesNotCrashOnTheRestAlertsAnswer() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
            prefsStoreDecorator = { UnreadableSettings },
        )
        val uncaught = catchingUncaught {
            viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
            viewModel!!.markRestAlertsAsked()
            dispatcher.scheduler.advanceUntilIdle()
        }
        assertNull(uncaught)
    }

    @Test
    fun playCompleteCueHandsLivePrefsToThePreview() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        viewModel!!.uiState.first()
        viewModel!!.setRestSoundEnabled(false)
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { !it.restTimer.soundEnabled }
        }
        var seenSound: Boolean? = null
        var seenVibrate: Boolean? = null
        viewModel!!.previewRestCompleteCue { _, prefs ->
            seenSound = prefs.soundEnabled
            seenVibrate = prefs.vibrationEnabled
        }
        assertEquals(false, seenSound)
        assertEquals(true, seenVibrate)
    }

    @Test
    fun playCompleteCueOnTheRealPathDoesNotThrow() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.uiState.first()
        viewModel!!.previewRestCompleteCue()
    }

    @Test
    fun bestEffortAndEligibleOffersExactAlarmSettings() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.setExactAlarmAttempt(ExactAlarmAttempt.BEST_EFFORT)
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        // Keep the DataStore-backed rest prefs flowing. first { !it } on the
        // offer flag alone can complete on the stateIn initial value before
        // setRestSoundEnabled's edit is observed.
        viewModel!!.uiState.first()
        viewModel!!.uiState.awaitFirst { !it.offerExactAlarmAccess }
        viewModel!!.setRestSoundEnabled(false)
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { !it.restTimer.soundEnabled }
        }
        assertTrue(deps.preferencesRepository.restAlarmEligible.first())
        val offered = withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.offerExactAlarmAccess } }
        assertTrue(offered.offerExactAlarmAccess)
    }

    @Test
    fun bestEffortWithoutEligibilityDoesNotOfferExactAlarmSettings() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.setExactAlarmAttempt(ExactAlarmAttempt.BEST_EFFORT)
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        viewModel!!.uiState.awaitFirst { !it.offerExactAlarmAccess }
        assertFalse(deps.preferencesRepository.restAlarmEligible.first())
        assertFalse(viewModel!!.uiState.value.offerExactAlarmAccess)
    }

    @Test
    fun commitRestoreSurfacesSafetyCopyThenDeleteRemovesIt() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        seedTestWorkout(
            deps,
            finish = true,
            loggedSets = listOf(TestSetInput(100.0, 5)),
        )
        val json = deps.backupService.exportJson()
        deps.backupService.restoreFromJson(json, sourceName = "phone.json")

        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        val listed = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.safetySnapshots.isNotEmpty() }
        }
        assertEquals(1, listed.safetySnapshots.size)
        val snap = listed.safetySnapshots.single()
        assertEquals(SafetySnapshotMeta.TITLE, snap.title)
        assertTrue(SafetySnapshot.isSafeId(snap.id))
        assertFalse(snap.id.contains("/"))
        assertTrue(snap.authored.sessions >= 1)

        viewModel!!.backup.deleteSafetySnapshot(snap.id)
        val empty = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first {
                it.safetySnapshots.isEmpty() && it.status?.contains("deleted") == true
            }
        }
        assertTrue(empty.safetySnapshots.isEmpty())
    }

    @Test
    fun safetyCopyRestoreGoesThroughPreview() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        seedTestWorkout(
            deps,
            finish = true,
            loggedSets = listOf(TestSetInput(100.0, 5)),
        )
        val json = deps.backupService.exportJson()
        deps.backupService.restoreFromJson(json, sourceName = "phone.json")
        val id = deps.backupService.listSafetySnapshots().single().id

        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.backup.uiState.awaitFirst { it.safetySnapshots.isNotEmpty() }
        viewModel!!.backup.requestSafetyRestore(id)
        val preview = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.pendingPreview != null }
        }
        assertEquals(SafetySnapshotMeta.TITLE, preview.pendingPreview?.sourceName)
        assertTrue(preview.pendingPreview?.body?.contains("This file:") == true)
        assertTrue(preview.pendingPreview?.body?.contains("saved first") == true)
    }

    @Test
    fun fileExportAsksForAPasswordThenOpensThePicker() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(
            ApplicationProvider.getApplicationContext<Application>(),
            deps,
            envelopeIterations = 1_000,
        )
        viewModel!!.backup.uiState.first()
        viewModel!!.backup.beginFileExport()
        val protect = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.pendingProtect == BackupProtectKind.FILE_EXPORT }
        }
        assertEquals(BackupProtectKind.FILE_EXPORT, protect.pendingProtect)
        assertFalse(viewModel!!.backup.submitProtect("short", "short"))
        assertTrue(viewModel!!.backup.submitProtect("long-enough", "long-enough"))
        val picker = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.launchExportPicker }
        }
        assertTrue(picker.launchExportPicker)
        assertFalse(picker.pendingProtect != null)
    }

    @Test
    fun plaintextExportWarnsBeforeOpeningThePicker() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.backup.uiState.first()
        viewModel!!.backup.beginFileExport()
        viewModel!!.backup.beginPlaintextExport()
        val warned = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.pendingPlaintextWarning }
        }
        assertTrue(warned.pendingPlaintextWarning)
        viewModel!!.backup.confirmPlaintextWarning()
        val picker = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.backup.uiState.first { it.launchExportPicker }
        }
        assertTrue(picker.launchExportPicker)
    }

    @Test
    fun shrinkingTrainingDaysTrimsPreferredDays() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.preferencesRepository.setPreferredDays(
            setOf(
                com.sinura.personaltrainer.domain.Weekday.MONDAY,
                com.sinura.personaltrainer.domain.Weekday.TUESDAY,
                com.sinura.personaltrainer.domain.Weekday.WEDNESDAY,
                com.sinura.personaltrainer.domain.Weekday.THURSDAY,
                com.sinura.personaltrainer.domain.Weekday.FRIDAY,
            ),
        )
        deps.preferencesRepository.setWeekStart(com.sinura.personaltrainer.domain.Weekday.MONDAY)
        withTimeout(TestWaits.FLOW_MS) {
            deps.preferencesRepository.preferredDays.first { it.size == 5 }
        }
        deps.preferencesRepository.setTrainingDaysPerWeek(3)
        val days = withTimeout(TestWaits.FLOW_MS) {
            deps.preferencesRepository.preferredDays.first { it.size == 3 }
        }
        assertEquals(
            setOf(
                com.sinura.personaltrainer.domain.Weekday.MONDAY,
                com.sinura.personaltrainer.domain.Weekday.TUESDAY,
                com.sinura.personaltrainer.domain.Weekday.WEDNESDAY,
            ),
            days,
        )
    }

    @Test
    fun dayAlarmPersistsPerWeekday() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.uiState.awaitFirst { true }
        viewModel!!.setDayAlarm(com.sinura.personaltrainer.domain.Weekday.SATURDAY, 19, 30)
        val stored = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first {
                it.reminders.dayAlarms[com.sinura.personaltrainer.domain.Weekday.SATURDAY] != null
            }
        }
        val alarm = stored.reminders.dayAlarms.getValue(com.sinura.personaltrainer.domain.Weekday.SATURDAY)
        assertEquals(19, alarm.hour)
        assertEquals(30, alarm.minute)
    }

    @Test
    fun launchPermissionsStayAskedAfterASecondSession() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        assertFalse(viewModel!!.launchPermissionsAsked.value)
        viewModel!!.markLaunchPermissionsAsked()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.launchPermissionsAsked.first { it } }
        viewModel!!.clearAndJoinForTest()
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.launchPermissionsAsked.first { it } }
        assertTrue(viewModel!!.launchPermissionsAsked.value)
    }

    @Test
    fun generateWeekReadsEquipmentFromSettings() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.setTrainingPlace(com.sinura.personaltrainer.domain.TrainingPlace.BODYWEIGHT_ONLY)
        viewModel!!.setTrainingGoal(com.sinura.personaltrainer.domain.TrainingGoal.STRENGTH)
        withTimeout(TestWaits.FLOW_MS) {
            deps.preferencesRepository.trainingPlace.first {
                it == com.sinura.personaltrainer.domain.TrainingPlace.BODYWEIGHT_ONLY
            }
        }
        viewModel!!.generateWeek()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.generateNotice.first { it != null } }
        val routines = withTimeout(TestWaits.FLOW_MS) {
            deps.routineRepository.observeAll().first { it.isNotEmpty() }
        }
        val lifts = routines.flatMap { routine -> routine.exercises.map { it.exercise.equipment } }
        assertTrue(lifts.isNotEmpty())
        lifts.forEach { equipment ->
            assertTrue(
                equipment in com.sinura.personaltrainer.domain.TrainingPlace.BODYWEIGHT_ONLY.equipment,
            )
        }
    }

    @Test
    fun generateWeekReadsCoachingGoalFromSettings() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        viewModel!!.setTrainingPlace(com.sinura.personaltrainer.domain.TrainingPlace.FULL_GYM)
        viewModel!!.setTrainingGoal(com.sinura.personaltrainer.domain.TrainingGoal.STRENGTH)
        withTimeout(TestWaits.FLOW_MS) {
            deps.preferencesRepository.coachPreferences.first {
                it.goal == com.sinura.personaltrainer.domain.TrainingGoal.STRENGTH
            }
        }
        viewModel!!.generateWeek()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.generateNotice.first { it != null } }
        val answers = deps.preferencesRepository.storedOnboardingAnswers()
        assertEquals(com.sinura.personaltrainer.domain.TrainingGoal.STRENGTH, answers.goal)
        val catalog = deps.exerciseRepository.observeAll().first()
        val weekStart = deps.preferencesRepository.schedulePreferences.first().weekStart
        val split = deps.preferencesRepository.schedulePreferences.first().splitStyle
        val plan = com.sinura.personaltrainer.domain.RoutineGenerator.generate(
            answers,
            catalog,
            weekStart,
            split,
        )
        assertTrue(plan.routines.isNotEmpty())
        val names = plan.routines.flatMap { it.lifts }.map { it.name }
        assertTrue(
            "strength gym week should name a barbell or squat: $names",
            names.any { it.contains("Squat") || it.contains("Deadlift") || it.contains("Bench") },
        )
    }

    @Test
    fun generatingAWeekKeepsTheBlockAlreadyRunningAndItsWeighIns() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        val today = java.time.LocalDate.now().toEpochDay()
        val running = com.sinura.personaltrainer.domain.TrainingBlock(startEpochDay = today - 21, weeks = 12)
        deps.preferencesRepository.beginBlock(running, todayEpochDay = today)
        deps.preferencesRepository.recordBodyweight(80.0, epochDay = today - 7)
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        viewModel!!.generateWeek()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.generateNotice.first { it != null } }

        // Settings' Generate a week re-plans the week; it is not setup starting a new block.
        assertEquals(running, deps.preferencesRepository.trainingBlock.first())
        // No weigh-in today: the week-old 80 kg is not re-logged as today's reading.
        val log = deps.preferencesRepository.bodyweightLog.first()
        assertEquals(listOf(today - 7), log.map { it.epochDay })
        assertTrue(deps.routineRepository.observeAll().first().isNotEmpty())
    }

    @Test
    fun generatingAWeekWithNoBlockYetStartsOne() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
        assertNull(deps.preferencesRepository.trainingBlock.first())
        val today = java.time.LocalDate.now().toEpochDay()
        deps.preferencesRepository.recordBodyweight(80.0, epochDay = today - 30)

        viewModel!!.generateWeek()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.generateNotice.first { it != null } }

        assertNotNull(deps.preferencesRepository.trainingBlock.first())
        // Starting the block here is not setup: the month-old reading stays the only one.
        assertEquals(listOf(today - 30), deps.preferencesRepository.bodyweightLog.first().map { it.epochDay })
    }

    @Test
    fun aSecondConfirmWhileAWeekIsBeingGeneratedAddsNothing() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)

        viewModel!!.generateWeek()
        viewModel!!.requestGenerateWeek()
        // The button does not even ask again while the first run is writing.
        assertFalse(viewModel!!.generateConfirm.value)
        viewModel!!.generateWeek()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.generateNotice.first { it != null } }

        assertFalse(viewModel!!.generateConfirm.value)
        val names = deps.routineRepository.observeAll().first().map { it.name }
        assertTrue(names.isNotEmpty())
        assertEquals("one set of routines, not two: $names", names.distinct(), names)
    }

    @Test
    fun aSettingsFileThatCannotBeReadNeverRaisesTheSaveQuestionAndChoosingDoesNotCrash() = runBlocking {
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
            prefsStoreDecorator = { UnreadableSettings },
        )
        val uncaught = catchingUncaught {
            viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
            viewModel!!.ensureSavePostureReady()
            val ui = withTimeout(TestWaits.FLOW_MS) { viewModel!!.savePostureUi.first { it.loaded } }

            // The front door shows "Settings unavailable" with Retry; the chooser stays off it.
            assertFalse(ui.needsChooser)
            viewModel!!.chooseSavePosture(com.sinura.personaltrainer.domain.SavePosture.LOCAL)
        }
        assertNull(uncaught)
    }

    @Test
    fun aSignedInLaunchOnASettingsFileThatCannotBeReadDoesNotCrash() = runBlocking {
        // Signed in, the launch-time migration picks the Account posture and writes it.
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
            accountAuth = com.sinura.personaltrainer.FakeAccountAuth(
                initialSession = com.sinura.personaltrainer.domain.AccountSession("owner@example.com", "uid-1"),
            ),
            prefsStoreDecorator = { UnreadableSettings },
        )
        val uncaught = catchingUncaught {
            viewModel = SettingsViewModel(ApplicationProvider.getApplicationContext<Application>(), deps)
            viewModel!!.ensureSavePostureReady()
            withTimeout(TestWaits.FLOW_MS) { viewModel!!.savePostureUi.first { it.loaded } }
        }
        assertNull(uncaught)
    }

    /** A settings file that cannot be read or written, for any reason but corruption. */
    private object UnreadableSettings :
        androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
        override val data: kotlinx.coroutines.flow.Flow<androidx.datastore.preferences.core.Preferences> =
            kotlinx.coroutines.flow.flow { throw java.io.IOException("settings unreadable") }

        override suspend fun updateData(
            transform: suspend (
                androidx.datastore.preferences.core.Preferences,
            ) -> androidx.datastore.preferences.core.Preferences,
        ): androidx.datastore.preferences.core.Preferences = throw java.io.IOException("settings unreadable")
    }
}

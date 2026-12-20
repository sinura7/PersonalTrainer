package com.sinura.personaltrainer.reminder

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.PendingOccurrence
import com.sinura.personaltrainer.data.repository.StartSessionOutcome
import com.sinura.personaltrainer.data.local.entity.ReminderDeliveryEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleOccurrenceEntity
import com.sinura.personaltrainer.data.local.entity.ScheduleRuleEntity
import com.sinura.personaltrainer.domain.CivilDate
import com.sinura.personaltrainer.domain.CivilDateTime
import com.sinura.personaltrainer.domain.OccurrenceStatus
import com.sinura.personaltrainer.domain.ReminderDeliveryStatus
import com.sinura.personaltrainer.domain.ReminderPreferences
import com.sinura.personaltrainer.domain.ScheduleOccurrence
import com.sinura.personaltrainer.util.JvmTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Reminder Start/Snooze/Move/Skip, reboot rebuild, and the worker's
 * reread-then-maybe-notify path. A defect here is silent on the phone:
 * the tap dismisses and nothing is written, or a stale worker fires a
 * catch-up notification after a reboot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ReminderReceiversAndWorkerTest {
    private lateinit var deps: FakeAppDependencies
    private val cancelled = mutableListOf<String>()

    @Before
    fun setUp() {
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext())
        cancelled.clear()
    }

    @After
    fun tearDown() {
        deps.close()
    }

    @Test
    fun startRecordsStartedAndCancelsWithoutOpeningTheApp() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        ReminderActionApply.apply(
            action = ReminderNotifications.ACTION_START,
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = { cancelled.add(it) },
        )
        assertEquals(ReminderDeliveryStatus.STARTED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(OccurrenceStatus.PLANNED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    @Test
    fun snoozeMarksTheOldDeliveryAndSchedulesANewPendingOne() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        ReminderActionApply.apply(
            action = ReminderNotifications.ACTION_SNOOZE,
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = { cancelled.add(it) },
        )
        assertEquals(ReminderDeliveryStatus.SNOOZED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        val remaining = deps.database.plannerDao().getDeliveriesForOccurrence(OCCURRENCE)
        assertTrue(remaining.any { it.status == ReminderDeliveryStatus.PENDING.name && it.id != DELIVERY })
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    @Test
    fun moveMarksTheDayMovedAndLeavesAPlannedCopyForward() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        ReminderActionApply.apply(
            action = ReminderNotifications.ACTION_MOVE,
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = { cancelled.add(it) },
        )
        assertEquals(ReminderDeliveryStatus.MOVED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(OccurrenceStatus.MOVED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
        val later = deps.database.plannerDao().getOccurrencesForRule(RULE)
        assertTrue(later.any { it.status == OccurrenceStatus.PLANNED.name && it.id != OCCURRENCE })
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    @Test
    fun skipMarksTheOccurrenceSkipped() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        ReminderActionApply.apply(
            action = ReminderNotifications.ACTION_SKIP,
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = { cancelled.add(it) },
        )
        assertEquals(ReminderDeliveryStatus.SKIPPED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(OccurrenceStatus.SKIPPED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    @Test
    fun unknownActionIsANoOp() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        ReminderActionApply.apply(
            action = "com.sinura.personaltrainer.REMINDER_OPEN",
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = { cancelled.add(it) },
        )
        assertEquals(ReminderDeliveryStatus.PENDING, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertTrue(cancelled.isEmpty())
    }

    @Test
    fun actionReceiverWithoutTheAppClassIsANoOp() {
        val receiver = ReminderActionReceiver()
        val intent = Intent(ReminderNotifications.ACTION_START)
            .putExtra(ReminderNotifications.EXTRA_OCCURRENCE_ID, OCCURRENCE)
            .putExtra(ReminderNotifications.EXTRA_DELIVERY_ID, DELIVERY)
        receiver.onReceive(ApplicationProvider.getApplicationContext(), intent)
    }

    @Test
    fun rebuildOnlyHandlesBootTimezoneAndTimeChanged() {
        assertTrue(ReminderRebuild.shouldHandle(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(ReminderRebuild.shouldHandle(Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(ReminderRebuild.shouldHandle(Intent.ACTION_TIME_CHANGED))
        assertFalse(ReminderRebuild.shouldHandle(Intent.ACTION_DATE_CHANGED))
        assertFalse(ReminderRebuild.shouldHandle(null))
        assertFalse(ReminderRebuild.shouldHandle("android.intent.action.MY_PACKAGE_REPLACED"))
    }

    @Test
    fun rebuildMarksPastDuePendingDeliveriesStale() = runBlocking {
        seed(
            occurrenceStatus = OccurrenceStatus.PLANNED,
            deliveryStatus = ReminderDeliveryStatus.PENDING,
            scheduledAtMs = NOW.instantMillis - 60_000L,
        )
        deps.plannerRepository.rebuildReminders(nowMs = NOW.instantMillis)
        assertEquals(ReminderDeliveryStatus.STALE, deps.plannerRepository.getDelivery(DELIVERY)?.status)
    }

    @Test
    fun workerDoesNotNotifyAStaleOrMissingDelivery() = runBlocking {
        val shown = mutableListOf<String>()
        seed(
            occurrenceStatus = OccurrenceStatus.DONE,
            deliveryStatus = ReminderDeliveryStatus.PENDING,
            scheduledAtMs = NOW.instantMillis - 1_000L,
        )
        ReminderWork.run(
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            prefs = ReminderPreferences.DEFAULT,
            now = NOW,
            notify = { occurrence, _, _ -> shown.add(occurrence.id) },
        )
        assertTrue(shown.isEmpty())
        assertEquals(ReminderDeliveryStatus.STALE, deps.plannerRepository.getDelivery(DELIVERY)?.status)

        ReminderWork.run(
            deliveryId = "missing",
            planner = deps.plannerRepository,
            prefs = ReminderPreferences.DEFAULT,
            now = NOW,
            notify = { occurrence, _, _ -> shown.add(occurrence.id) },
        )
        ReminderWork.run(
            deliveryId = null,
            planner = deps.plannerRepository,
            prefs = ReminderPreferences.DEFAULT,
            now = NOW,
            notify = { occurrence, _, _ -> shown.add(occurrence.id) },
        )
        assertTrue(shown.isEmpty())
    }

    @Test
    fun workerNotifiesADuePlannedDeliveryAndMarksItDelivered() = runBlocking {
        val shown = mutableListOf<Pair<String, String>>()
        seed(
            occurrenceStatus = OccurrenceStatus.PLANNED,
            deliveryStatus = ReminderDeliveryStatus.PENDING,
            scheduledAtMs = NOW.instantMillis - 1_000L,
        )
        ReminderWork.run(
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            prefs = ReminderPreferences.DEFAULT,
            now = NOW,
            notify = { occurrence: ScheduleOccurrence, deliveryId, title ->
                shown.add(occurrence.id to deliveryId)
                assertEquals("Strength", title)
            },
        )
        assertEquals(listOf(OCCURRENCE to DELIVERY), shown)
        assertEquals(ReminderDeliveryStatus.DELIVERED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
    }

    /**
     * Audit X6, R4: a reminder whose day is being trained is not shown. Its Move and Skip would
     * move or skip the day under the lifter. It is cancelled, not left to come later.
     */
    @Test
    fun workerDoesNotNotifyADayBeingTrained() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        val shown = runWorkerWhileTraining(day = OCCURRENCE)
        assertTrue(shown.isEmpty())
        assertEquals(ReminderDeliveryStatus.CANCELLED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(OccurrenceStatus.PLANNED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
    }

    /** The worker's own pass asks the app whether the day is being trained. */
    @Test
    fun theWorkersPassHoldsTheReminderOfADayBeingTrained() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        val live = (deps.workoutRepository.startFreeWorkoutSafely("Legs", gymId = "gym-af-weston") as StartSessionOutcome.Started).session.id
        PendingOccurrence.bindForSession(deps, OCCURRENCE, live)
        val shown = mutableListOf<String>()
        val notify: (ScheduleOccurrence, String, String) -> Unit = { occurrence, _, _ -> shown.add(occurrence.id) }

        ReminderWork.runFor(deps = deps, deliveryId = DELIVERY, now = NOW, notify = notify)

        assertTrue(shown.isEmpty())
        assertEquals(ReminderDeliveryStatus.CANCELLED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
    }

    /** Another planned day being trained is no reason to hold this one's reminder. */
    @Test
    fun workerNotifiesWhileAnotherDayIsTrained() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.PENDING)
        val shown = runWorkerWhileTraining(day = "occ-other")
        assertEquals(listOf(OCCURRENCE), shown)
        assertEquals(ReminderDeliveryStatus.DELIVERED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
    }

    /** A reminder not yet due is left to its time, whatever is being trained now. */
    @Test
    fun workerLeavesAReminderNotYetDueWhileItsDayIsTrained() = runBlocking {
        seed(
            occurrenceStatus = OccurrenceStatus.PLANNED,
            deliveryStatus = ReminderDeliveryStatus.PENDING,
            scheduledAtMs = NOW.instantMillis + 60 * 60_000L,
        )
        val shown = runWorkerWhileTraining(day = OCCURRENCE)
        assertTrue("not due yet", shown.isEmpty())
        assertEquals(ReminderDeliveryStatus.PENDING, deps.plannerRepository.getDelivery(DELIVERY)?.status)
    }

    /**
     * Audit X6, R4: Move on the reminder of a day being trained moved that day away and left a
     * copy on a later day; finishing then marked it done over MOVED, and the copy stayed.
     */
    @Test
    fun moveOnADayBeingTrainedLeavesTheDayAndTakesTheReminderDown() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.DELIVERED)
        applyWhileTrained(ReminderNotifications.ACTION_MOVE)

        assertEquals(OccurrenceStatus.PLANNED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
        assertEquals(listOf(OCCURRENCE), deps.database.plannerDao().getOccurrencesForRule(RULE).map { it.id })
        assertEquals(ReminderDeliveryStatus.DELIVERED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    @Test
    fun skipOnADayBeingTrainedLeavesTheDayAndTakesTheReminderDown() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.DELIVERED)
        applyWhileTrained(ReminderNotifications.ACTION_SKIP)

        assertEquals(OccurrenceStatus.PLANNED, deps.plannerRepository.getOccurrence(OCCURRENCE)?.status)
        assertEquals(ReminderDeliveryStatus.DELIVERED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    /** Snooze on a day being trained would bring the reminder back mid-session. */
    @Test
    fun snoozeOnADayBeingTrainedBringsNothingBack() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.DELIVERED)
        applyWhileTrained(ReminderNotifications.ACTION_SNOOZE)

        assertEquals(
            listOf(DELIVERY),
            deps.database.plannerDao().getDeliveriesForOccurrence(OCCURRENCE).map { it.id },
        )
        assertEquals(ReminderDeliveryStatus.DELIVERED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    /** Start still records itself: the lifter is opening the very day being trained. */
    @Test
    fun startOnADayBeingTrainedStillRecordsTheStart() = runBlocking {
        seed(occurrenceStatus = OccurrenceStatus.PLANNED, deliveryStatus = ReminderDeliveryStatus.DELIVERED)
        applyWhileTrained(ReminderNotifications.ACTION_START)

        assertEquals(ReminderDeliveryStatus.STARTED, deps.plannerRepository.getDelivery(DELIVERY)?.status)
        assertEquals(listOf(OCCURRENCE), cancelled)
    }

    /** The worker's pass while the planned day [day] is being trained; what it showed. */
    private suspend fun runWorkerWhileTraining(day: String): List<String> {
        val shown = mutableListOf<String>()
        val trainedNow: suspend (String) -> Boolean = { it == day }
        val notify: (ScheduleOccurrence, String, String) -> Unit = { occurrence, _, _ -> shown.add(occurrence.id) }
        ReminderWork.run(
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            prefs = ReminderPreferences.DEFAULT,
            now = NOW,
            trainedNow = trainedNow,
            notify = notify,
        )
        return shown
    }

    private suspend fun applyWhileTrained(action: String) {
        val cancel: (String) -> Unit = { cancelled.add(it) }
        val trainedNow: suspend (String) -> Boolean = { it == OCCURRENCE }
        ReminderActionApply.apply(
            action = action,
            occurrenceId = OCCURRENCE,
            deliveryId = DELIVERY,
            planner = deps.plannerRepository,
            cancelNotification = cancel,
            trainedNow = trainedNow,
        )
    }

    @Test
    fun uniqueWorkNameIsReminderDashDeliveryId() {
        assertEquals("reminder-rem-occ-1", WorkManagerReminderScheduler.uniqueWorkName("rem-occ-1"))
        assertEquals(
            WorkManagerReminderScheduler.uniqueWorkName("rem-$OCCURRENCE"),
            WorkManagerReminderScheduler.uniqueWorkName("rem-$OCCURRENCE"),
        )
    }

    private suspend fun seed(
        occurrenceStatus: OccurrenceStatus,
        deliveryStatus: ReminderDeliveryStatus,
        scheduledAtMs: Long = NOW.instantMillis - 1_000L,
    ) {
        deps.database.plannerDao().upsertRule(
            ScheduleRuleEntity(
                id = RULE,
                weekday = 5,
                hour = 12,
                minute = 0,
                modality = "STRENGTH",
                zonePolicy = "FOLLOW_DEVICE",
                fixedZoneId = null,
                routineId = null,
                templateId = null,
                focusKind = null,
                reminderOffsetMinutes = 0,
                enabled = 1,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
        deps.database.plannerDao().upsertOccurrence(
            ScheduleOccurrenceEntity(
                id = OCCURRENCE,
                ruleId = RULE,
                status = occurrenceStatus.name,
                instantMs = NOW.instantMillis,
                zoneId = NOW.zoneId,
                offsetSeconds = NOW.offsetSeconds,
                localEpochDay = NOW.localEpochDay,
                hour = 12,
                minute = 0,
                completedActivityId = null,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
        deps.database.plannerDao().upsertDelivery(
            ReminderDeliveryEntity(
                id = DELIVERY,
                occurrenceId = OCCURRENCE,
                scheduledAtMs = scheduledAtMs,
                status = deliveryStatus.name,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
        )
    }

    private companion object {
        const val RULE = "rule-1"
        const val OCCURRENCE = "occ-1"
        const val DELIVERY = "rem-occ-1"
        val NOW = JvmTime.resolveLocal(
            CivilDateTime(CivilDate(2026, 8, 21), hour = 12, minute = 0),
            "UTC",
        )
    }
}

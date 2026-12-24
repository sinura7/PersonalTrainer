package com.sinura.personaltrainer.data.sync

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.ActivitySessionEntity
import com.sinura.personaltrainer.data.repository.prefs.SettingsStore
import com.sinura.personaltrainer.domain.SyncEntityType
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * activity_sessions.gymId travels as remote gym_id. A missing or null remote
 * value must not wipe a gym already stored on the phone.
 */
@RunWith(RobolectricTestRunner::class)
class ActivitySessionGymIdSyncTest {
    private lateinit var database: TemperDatabase
    private lateinit var remote: FakeSyncRemote
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TemperDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        remote = FakeSyncRemote()
        val prefsFile = File(context.filesDir, "gym-id-sync-test-${System.nanoTime()}.preferences_pb")
        engine = SyncEngine(
            syncDao = database.syncDao(),
            activityDao = database.activityDao(),
            plannerDao = database.plannerDao(),
            routineDao = database.routineDao(),
            exerciseDao = database.exerciseDao(),
            catalogDao = database.catalogDao(),
            bodyweightDao = database.bodyweightDao(),
            goalDao = database.goalDao(),
            settingsStore = SettingsStore(PreferenceDataStoreFactory.create { prefsFile }),
            remote = remote,
            nowMillis = { 5_000L },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun mapperRoundTripKeepsANonNullGymId() {
        val entity = session(gymId = "gym-af-contrelle")
        val json = encodeSyncKeepingNulls(entity.toRemote(userId = USER))
        assertTrue(json.contains("\"gym_id\":\"gym-af-contrelle\""))
        val back = decodeSync<RemoteActivitySessionRow>(json).toEntity()
        assertEquals("gym-af-contrelle", back.gymId)
        assertEquals(entity.copy(liveToken = null), back)
    }

    @Test
    fun mapperRoundTripKeepsANullGymId() {
        val entity = session(gymId = null)
        val json = encodeSyncKeepingNulls(entity.toRemote(userId = USER))
        assertTrue(json.contains("\"gym_id\":null"))
        val decoded = decodeSync<RemoteActivitySessionRow>(json)
        assertNull(decoded.gymId)
        assertNull(decoded.toEntity().gymId)
    }

    @Test
    fun pullAppliesARemoteGymId() = runTest {
        database.activityDao().insertSession(session(gymId = null))
        val remoteRow = session(gymId = "gym-af-weston").copy(revision = 2L, updatedAtMs = 900L)
        remote.seed(SyncEntityType.ACTIVITY_SESSION, encodeSyncKeepingNulls(remoteRow.toRemote(userId = USER)))

        assertTrue(engine.run(USER).isSuccess)

        assertEquals("gym-af-weston", database.activityDao().getSessionRow(SESSION)!!.gymId)
    }

    @Test
    fun pullKeepsLocalGymWhenRemoteGymIdIsNull() = runTest {
        database.activityDao().insertSession(session(gymId = "gym-af-contrelle"))
        val remoteRow = session(gymId = null).copy(
            notes = "from older cloud row",
            revision = 2L,
            updatedAtMs = 900L,
        )
        remote.seed(SyncEntityType.ACTIVITY_SESSION, encodeSync(remoteRow.toRemote(userId = USER)))

        assertTrue(engine.run(USER).isSuccess)

        val stored = database.activityDao().getSessionRow(SESSION)!!
        assertEquals("from older cloud row", stored.notes)
        assertEquals("gym-af-contrelle", stored.gymId)
    }

    @Test
    fun pushIncludesGymIdOnTheOutboxPayload() = runTest {
        val writer = SyncOutboxWriter(database.syncDao(), nowMillis = { 1_000L })
        database.activityDao().insertSession(session(gymId = "gym-home"))
        writer.enqueueCompletedSession(database.activityDao(), SESSION, userId = USER)
        val payload = database.syncDao().peekOutbox(10)
            .first { it.entityType == SyncEntityType.ACTIVITY_SESSION.name }
            .payloadJson
        assertTrue(payload!!.contains("\"gym_id\":\"gym-home\""))
    }

    private fun session(gymId: String?) = ActivitySessionEntity(
        id = SESSION,
        status = "COMPLETED",
        origin = "LIVE",
        source = "STRENGTH",
        title = "Lift",
        notes = "",
        performedStartInstantMs = 100L,
        performedStartZoneId = "UTC",
        performedStartOffsetSeconds = 0,
        performedStartLocalEpochDay = 0L,
        performedEndInstantMs = 200L,
        performedEndZoneId = "UTC",
        performedEndOffsetSeconds = 0,
        performedEndLocalEpochDay = 0L,
        templateId = null,
        occurrenceId = null,
        createdAtMs = 100L,
        updatedAtMs = 200L,
        revision = 1L,
        liveToken = null,
        gymId = gymId,
    )

    private companion object {
        const val USER = "user-1"
        const val SESSION = "sess-gym"
    }
}

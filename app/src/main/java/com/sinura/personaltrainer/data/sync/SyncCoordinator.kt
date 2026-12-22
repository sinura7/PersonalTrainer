package com.sinura.personaltrainer.data.sync

import com.sinura.personaltrainer.data.local.dao.SyncDao
import com.sinura.personaltrainer.domain.AccountAuthPort
import com.sinura.personaltrainer.domain.SyncStatus
import com.sinura.personaltrainer.domain.SyncStatusPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncCoordinator(
    private val auth: AccountAuthPort,
    private val syncDao: SyncDao,
    private val engine: SyncEngine,
    private val scheduler: SyncScheduler,
    private val authoring: SyncAuthoring? = null,
    /**
     * [com.sinura.personaltrainer.domain.AccountSyncGate.SYNC_PAUSED], read once by the
     * container. While true no pass reaches [engine]; the upload queue keeps filling.
     */
    private val paused: Boolean = false,
    private val restoreInProgress: () -> Boolean = { false },
) : SyncStatusPort {
    private val passLock = Mutex()

    override val status: Flow<SyncStatus> = combine(
        auth.session,
        syncDao.observePendingCount(),
        syncDao.observeMetadata(),
        syncDao.observeQuarantinedCount(),
    ) { session, pending, metadata, quarantined ->
        SyncStatus(
            active = auth.configured && session != null,
            pendingCount = pending,
            lastSuccessAtMs = metadata?.lastSuccessAtMs,
            lastError = metadata?.lastError,
            paused = paused,
            quarantinedCount = quarantined,
        )
    }

    override fun requestSync() {
        if (paused) return
        scheduler.enqueueOneShot()
    }

    override suspend fun abandonOutboxOnSignOut() {
        syncDao.clearOutbox()
        syncDao.clearCursors()
        authoring?.clearEnrollment()
        val previous = syncDao.getMetadata()?.lastSuccessAtMs
        syncDao.upsertMetadata(
            com.sinura.personaltrainer.data.local.entity.SyncMetadataEntity(
                lastSuccessAtMs = previous,
                lastError = null,
                enrolledUserId = null,
            ),
        )
    }

    /**
     * One push-then-pull pass, or nothing while [paused]. A pass WorkManager queued before the
     * pause shipped still runs this, so the guard lives here and not only in the scheduler;
     * it reports success so WorkManager drops the job instead of retrying it.
     *
     * [passLock] is the single-flight lock: two callers never run [engine] at once.
     * Restore holds the same door by reporting [restoreInProgress].
     */
    suspend fun runPass(userId: String): Result<Unit> {
        if (paused) return Result.success(Unit)
        if (restoreInProgress()) return Result.success(Unit)
        return passLock.withLock {
            if (restoreInProgress()) return@withLock Result.success(Unit)
            authoring?.persistEnrollment(userId)
            engine.run(userId)
        }
    }

    override suspend fun bootstrapAfterSignIn() {
        authoring?.bootstrapLocalSnapshot()
    }

    /** After restore, pull cursors restart so the next pass re-reads the cloud. */
    suspend fun resetCursorsAfterRestore() {
        syncDao.clearCursors()
    }
}

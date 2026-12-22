package com.sinura.personaltrainer.data.repository

import androidx.room.withTransaction
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import com.sinura.personaltrainer.data.sync.SyncAuthoring
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.ProgramCycleStatus
import com.sinura.personaltrainer.domain.ProgramCycleWeeks
import com.sinura.personaltrainer.domain.ProgramHistoryScope
import com.sinura.personaltrainer.domain.ProgramSplitKind
import com.sinura.personaltrainer.util.IdFactory
import kotlinx.coroutines.flow.Flow

/**
 * Writes for the Phase 1 tables. Each mutation and its upload-queue row
 * commit in the same Room transaction (ADR-031).
 */
class Phase1Repository(
    private val database: TemperDatabase,
    private val syncAuthoring: SyncAuthoring? = null,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    fun observeCheckins(): Flow<List<MicroRoutineCheckinEntity>> =
        database.microRoutineCheckinDao().observeAll()

    suspend fun checkin(localEpochDay: Long, slot: MicroRoutineSlot): MicroRoutineCheckinEntity? =
        database.microRoutineCheckinDao().getByDayAndSlot(localEpochDay, slot.name)

    suspend fun activeCycleId(): String? =
        database.programCycleDao().getActive()?.id

    fun observeCycles(): Flow<List<ProgramCycleEntity>> =
        database.programCycleDao().observeAll()

    fun observeBenchmarks(): Flow<List<CapabilityBenchmarkEntity>> =
        database.capabilityBenchmarkDao().observeAll()

    suspend fun upsertCheckin(
        localEpochDay: Long,
        slot: MicroRoutineSlot,
        status: MicroRoutineStatus,
        completedItemsJson: String,
        zoneId: String,
        offsetSeconds: Int,
        id: String? = null,
    ): MicroRoutineCheckinEntity {
        val now = nowMillis()
        return database.withTransaction {
            val existing = database.microRoutineCheckinDao().getByDayAndSlot(localEpochDay, slot.name)
            val row = MicroRoutineCheckinEntity(
                id = existing?.id ?: id ?: "micro-${IdFactory.Uuid.newId()}",
                localEpochDay = localEpochDay,
                slot = slot.name,
                status = status.name,
                completedItemsJson = completedItemsJson,
                zoneId = zoneId,
                offsetSeconds = offsetSeconds,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now,
            )
            database.microRoutineCheckinDao().upsert(row)
            syncAuthoring?.onMicroRoutineCheckinUpserted(row)
            row
        }.also { syncAuthoring?.requestSyncAfterCommit() }
    }

    suspend fun deleteCheckin(id: String) {
        database.withTransaction {
            val existing = database.microRoutineCheckinDao().get(id) ?: return@withTransaction
            database.microRoutineCheckinDao().delete(id)
            syncAuthoring?.onMicroRoutineCheckinDeleted(existing, deletedAtMs = nowMillis())
        }
        syncAuthoring?.requestSyncAfterCommit()
    }

    suspend fun upsertCycle(
        name: String,
        startEpochDay: Long,
        currentWeek: Int,
        historyScope: ProgramHistoryScope,
        gymId: String?,
        status: ProgramCycleStatus = ProgramCycleStatus.ACTIVE,
        splitKind: ProgramSplitKind = ProgramSplitKind.KINOBODY_AB,
        id: String? = null,
    ): ProgramCycleEntity {
        val now = nowMillis()
        val week = currentWeek.coerceIn(1, ProgramCycleWeeks.LENGTH)
        return database.withTransaction {
            val existing = id?.let { database.programCycleDao().get(it) }
            val row = ProgramCycleEntity(
                id = existing?.id ?: id ?: "cycle-${IdFactory.Uuid.newId()}",
                name = name,
                splitKind = splitKind.name,
                startEpochDay = startEpochDay,
                weeks = ProgramCycleWeeks.LENGTH,
                currentWeek = week,
                blockIndex = ProgramCycleWeeks.blockIndex(week),
                isDeload = ProgramCycleWeeks.isDeload(week),
                historyScope = historyScope.name,
                gymId = if (historyScope == ProgramHistoryScope.PER_GYM) gymId else null,
                status = status.name,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now,
            )
            database.programCycleDao().upsert(row)
            syncAuthoring?.onProgramCycleUpserted(row)
            row
        }.also { syncAuthoring?.requestSyncAfterCommit() }
    }

    suspend fun upsertBenchmark(
        cycleId: String,
        weekKind: CapabilityWeekKind,
        localEpochDay: Long,
        squatDepthControl: Int,
        kneeComfortUnderLoad: Int,
        lowerBackHoldLoad: Int,
        singleLegRdlBalance: Int,
        deadHangSeconds: Int,
        coreHoldSeconds: Int,
        rptTopSetKg: Double,
        rptTopSetReps: Int,
        notes: String = "",
        id: String? = null,
    ): CapabilityBenchmarkEntity {
        val now = nowMillis()
        return database.withTransaction {
            val existing = database.capabilityBenchmarkDao().getByCycleAndWeek(cycleId, weekKind.name)
            val row = CapabilityBenchmarkEntity(
                id = existing?.id ?: id ?: "bench-${IdFactory.Uuid.newId()}",
                cycleId = cycleId,
                weekKind = weekKind.name,
                localEpochDay = localEpochDay,
                squatDepthControl = squatDepthControl,
                kneeComfortUnderLoad = kneeComfortUnderLoad,
                lowerBackHoldLoad = lowerBackHoldLoad,
                singleLegRdlBalance = singleLegRdlBalance,
                deadHangSeconds = deadHangSeconds,
                coreHoldSeconds = coreHoldSeconds,
                rptTopSetKg = rptTopSetKg,
                rptTopSetReps = rptTopSetReps,
                notes = notes,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now,
            )
            database.capabilityBenchmarkDao().upsert(row)
            syncAuthoring?.onCapabilityBenchmarkUpserted(row)
            row
        }.also { syncAuthoring?.requestSyncAfterCommit() }
    }
}

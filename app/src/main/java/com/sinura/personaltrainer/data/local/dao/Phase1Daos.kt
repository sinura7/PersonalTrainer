package com.sinura.personaltrainer.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.data.local.entity.ProgramCycleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MicroRoutineCheckinDao {
    @Query("SELECT * FROM micro_routine_checkins ORDER BY localEpochDay ASC, slot ASC")
    fun observeAll(): Flow<List<MicroRoutineCheckinEntity>>

    @Query("SELECT * FROM micro_routine_checkins ORDER BY localEpochDay ASC, slot ASC")
    suspend fun getAll(): List<MicroRoutineCheckinEntity>

    @Query("SELECT * FROM micro_routine_checkins WHERE id = :id")
    suspend fun get(id: String): MicroRoutineCheckinEntity?

    @Query(
        "SELECT * FROM micro_routine_checkins WHERE localEpochDay = :localEpochDay AND slot = :slot LIMIT 1",
    )
    suspend fun getByDayAndSlot(localEpochDay: Long, slot: String): MicroRoutineCheckinEntity?

    @Query("SELECT COUNT(*) FROM micro_routine_checkins")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(row: MicroRoutineCheckinEntity)

    @Upsert
    suspend fun upsertAll(rows: List<MicroRoutineCheckinEntity>)

    @Query("DELETE FROM micro_routine_checkins WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM micro_routine_checkins")
    suspend fun deleteAll()
}

@Dao
interface ProgramCycleDao {
    @Query("SELECT * FROM program_cycles ORDER BY startEpochDay ASC, id ASC")
    fun observeAll(): Flow<List<ProgramCycleEntity>>

    @Query("SELECT * FROM program_cycles ORDER BY startEpochDay ASC, id ASC")
    suspend fun getAll(): List<ProgramCycleEntity>

    @Query("SELECT * FROM program_cycles WHERE id = :id")
    suspend fun get(id: String): ProgramCycleEntity?

    @Query("SELECT * FROM program_cycles WHERE status = 'ACTIVE' ORDER BY startEpochDay DESC LIMIT 1")
    suspend fun getActive(): ProgramCycleEntity?

    @Query("SELECT * FROM program_cycles WHERE status = 'PROPOSED' ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getProposed(): ProgramCycleEntity?

    @Query("SELECT COUNT(*) FROM program_cycles")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(row: ProgramCycleEntity)

    @Upsert
    suspend fun upsertAll(rows: List<ProgramCycleEntity>)

    @Query("DELETE FROM program_cycles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM program_cycles")
    suspend fun deleteAll()
}

@Dao
interface CapabilityBenchmarkDao {
    @Query("SELECT * FROM capability_benchmarks ORDER BY localEpochDay ASC, id ASC")
    fun observeAll(): Flow<List<CapabilityBenchmarkEntity>>

    @Query("SELECT * FROM capability_benchmarks ORDER BY localEpochDay ASC, id ASC")
    suspend fun getAll(): List<CapabilityBenchmarkEntity>

    @Query("SELECT * FROM capability_benchmarks WHERE id = :id")
    suspend fun get(id: String): CapabilityBenchmarkEntity?

    @Query(
        "SELECT * FROM capability_benchmarks WHERE cycleId = :cycleId AND weekKind = :weekKind LIMIT 1",
    )
    suspend fun getByCycleAndWeek(cycleId: String, weekKind: String): CapabilityBenchmarkEntity?

    @Query("SELECT COUNT(*) FROM capability_benchmarks")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(row: CapabilityBenchmarkEntity)

    @Upsert
    suspend fun upsertAll(rows: List<CapabilityBenchmarkEntity>)

    @Query("DELETE FROM capability_benchmarks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM capability_benchmarks")
    suspend fun deleteAll()
}

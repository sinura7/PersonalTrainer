package com.sinura.personaltrainer.data.repository

import androidx.room.withTransaction
import com.sinura.personaltrainer.data.local.TemperDatabase
import com.sinura.personaltrainer.data.local.dao.GoalDao
import com.sinura.personaltrainer.data.local.entity.MeasurableGoalEntity
import com.sinura.personaltrainer.data.mapper.toDomain
import com.sinura.personaltrainer.data.mapper.toEntity
import com.sinura.personaltrainer.domain.GoalKind
import com.sinura.personaltrainer.domain.GoalPeriod
import com.sinura.personaltrainer.domain.MeasurableGoal
import com.sinura.personaltrainer.util.IdFactory
import com.sinura.personaltrainer.util.JvmTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GoalRepository(
    private val dao: GoalDao,
    private val onGoalUpserted: suspend (MeasurableGoalEntity) -> Unit = {},
    private val onGoalDeleted: suspend (MeasurableGoalEntity) -> Unit = {},
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val database: TemperDatabase? = null,
    private val onCommitted: () -> Unit = {},
) {
    fun observeAll(): Flow<List<MeasurableGoal>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }
            .observeHealth("the goals")
            .presentValues()

    suspend fun all(): List<MeasurableGoal> = dao.getAll().map { it.toDomain() }

    suspend fun upsert(goal: MeasurableGoal) {
        val entity = goal.copy(updatedAtMs = nowMillis()).toEntity()
        commit {
            dao.upsert(entity)
            onGoalUpserted(entity)
        }
    }

    suspend fun add(
        kind: GoalKind,
        targetValue: Double,
        period: GoalPeriod,
        exerciseId: String? = null,
        exerciseName: String? = null,
        nowMs: Long = JvmTime.nowMillis(),
    ): MeasurableGoal {
        val now = JvmTime.captureNow()
        val goal = MeasurableGoal(
            id = "goal-${kind.name.lowercase()}-${IdFactory.Uuid.newId()}",
            kind = kind,
            targetValue = targetValue,
            exerciseId = exerciseId,
            exerciseName = exerciseName,
            period = period,
            captured = now,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
        )
        val entity = goal.toEntity()
        commit {
            dao.upsert(entity)
            onGoalUpserted(entity)
        }
        return goal
    }

    suspend fun delete(id: String) {
        commit {
            val existing = dao.getAll().firstOrNull { it.id == id }
            if (existing != null) {
                onGoalDeleted(existing)
            }
            dao.delete(id)
        }
    }

    private suspend fun commit(block: suspend () -> Unit) {
        val db = database
        if (db != null) db.withTransaction { block() } else block()
        onCommitted()
    }
}

package com.sinura.personaltrainer.ui.home

import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.data.local.entity.MicroRoutineCheckinEntity
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineCheckinDay
import com.sinura.personaltrainer.domain.MicroRoutineItem
import com.sinura.personaltrainer.domain.MicroRoutineItemsJson
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.MicroRoutineStreak
import com.sinura.personaltrainer.domain.Phase1Copy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MicroRoutineSlotUi(
    val slot: MicroRoutineSlot,
    val title: String,
    val items: List<MicroRoutineItem>,
    val completedIds: Set<String>,
    val status: MicroRoutineStatus,
) {
    val doneCount: Int get() = items.count { it.id in completedIds }
    val complete: Boolean get() = status == MicroRoutineStatus.COMPLETED
}

data class MicroRoutineHomeUi(
    val morning: MicroRoutineSlotUi,
    val evening: MicroRoutineSlotUi,
    val streakDays: Int,
    val streakLabel: String,
)

/**
 * Today-tab micro-routine reads and writes.
 *
 * Check-ins stay in `micro_routine_checkins`. They never open a
 * workout session and never feed missed-work.
 */
class MicroRoutineHome(
    private val container: AppDependencies,
    private val scope: CoroutineScope,
    private val todayEpochDay: () -> Long,
) {
    val ui: StateFlow<MicroRoutineHomeUi> = container.phase1Repository.observeCheckins()
        .map { rows -> project(rows, todayEpochDay()) }
        .stateIn(
            scope,
            SharingStarted.WhileSubscribed(5_000),
            project(emptyList(), todayEpochDay()),
        )

    fun toggleItem(slot: MicroRoutineSlot, itemId: String) {
        scope.launch { writeToggle(slot, itemId) }
    }

    fun markAllDone(slot: MicroRoutineSlot) {
        scope.launch { writeAll(slot) }
    }

    private suspend fun writeToggle(slot: MicroRoutineSlot, itemId: String) {
        val today = todayEpochDay()
        val current = currentCompleted(today, slot)
        val next = if (itemId in current) current - itemId else current + itemId
        persist(today, slot, next)
    }

    private suspend fun writeAll(slot: MicroRoutineSlot) {
        val today = todayEpochDay()
        persist(today, slot, MicroRoutineCatalog.itemsFor(slot).map { it.id }.toSet())
    }

    private suspend fun currentCompleted(today: Long, slot: MicroRoutineSlot): Set<String> {
        val row = container.phase1Repository.checkin(today, slot)
        return MicroRoutineItemsJson.decode(row?.completedItemsJson).toSet()
    }

    private suspend fun persist(today: Long, slot: MicroRoutineSlot, completed: Set<String>) {
        val items = MicroRoutineCatalog.itemsFor(slot)
        val allDone = items.isNotEmpty() && items.all { it.id in completed }
        val captured = container.time.captureNow()
        container.phase1Repository.upsertCheckin(
            localEpochDay = today,
            slot = slot,
            status = if (allDone) MicroRoutineStatus.COMPLETED else MicroRoutineStatus.PENDING,
            completedItemsJson = MicroRoutineItemsJson.encode(completed),
            zoneId = captured.zoneId,
            offsetSeconds = captured.offsetSeconds,
        )
    }

    companion object {
        fun project(rows: List<MicroRoutineCheckinEntity>, today: Long): MicroRoutineHomeUi {
            val morning = slotUi(MicroRoutineSlot.MORNING, Phase1Copy.MORNING_TITLE, rows, today)
            val evening = slotUi(MicroRoutineSlot.EVENING, Phase1Copy.EVENING_TITLE, rows, today)
            val streak = MicroRoutineStreak.consecutiveDays(
                completedDays = MicroRoutineStreak.completedDays(
                    rows.map {
                        MicroRoutineCheckinDay(
                            localEpochDay = it.localEpochDay,
                            slot = MicroRoutineSlot.fromStorage(it.slot),
                            status = MicroRoutineStatus.fromStorage(it.status),
                        )
                    },
                ),
                todayEpochDay = today,
            )
            return MicroRoutineHomeUi(
                morning = morning,
                evening = evening,
                streakDays = streak,
                streakLabel = Phase1Copy.streakLabel(streak),
            )
        }

        private fun slotUi(
            slot: MicroRoutineSlot,
            title: String,
            rows: List<MicroRoutineCheckinEntity>,
            today: Long,
        ): MicroRoutineSlotUi {
            val row = rows.firstOrNull { it.localEpochDay == today && it.slot == slot.name }
            return MicroRoutineSlotUi(
                slot = slot,
                title = title,
                items = MicroRoutineCatalog.itemsFor(slot),
                completedIds = MicroRoutineItemsJson.decode(row?.completedItemsJson).toSet(),
                status = MicroRoutineStatus.fromStorage(row?.status),
            )
        }
    }
}

package com.sinura.personaltrainer.domain

import kotlin.math.ceil

/** Icon family for a morning or evening micro-routine item. */
enum class MicroRoutineItemKind {
    STRETCH,
    CORE,
    HOLD,
    MOBILITY,
}

/**
 * One prescribed item in a morning or evening slot.
 *
 * Holds store [seconds]; reps work stores [reps]. When [perSide] is true,
 * [seconds] is the hold for one side and [totalSeconds] doubles it.
 * Catalog ids reuse existing stills so a missing picture never blocks a
 * check-in.
 */
data class MicroRoutineItem(
    val id: String,
    val name: String,
    val kind: MicroRoutineItemKind,
    val seconds: Int? = null,
    val reps: Int? = null,
    val imageKey: String,
    val perSide: Boolean = false,
    val equipmentNote: String? = null,
    val shortName: String = name,
) {
    val isHold: Boolean get() = seconds != null

    /** Timed work for this item, counting both sides when [perSide] is true. */
    val totalSeconds: Int
        get() {
            val bout = seconds ?: return 0
            return if (perSide) bout * 2 else bout
        }
}

/**
 * Default morning and evening routines.
 *
 * There is no items table on Room v9. These catalog rows follow
 * [KinobodyLongTermPlanSeed] morning and evening micros. Item ids are
 * Catalog v11 exercise ids so check-ins, stills, and guides share one key.
 *
 * [estimatedMinutes] is work seconds plus a 5 s lead-in per item, rounded
 * up to the next whole minute. Morning is 6 min; evening is 6 min.
 */
object MicroRoutineCatalog {
    const val LEAD_IN_SECONDS = HoldWork.LEAD_IN_DEFAULT_SECONDS

    val MORNING: List<MicroRoutineItem> = listOf(
        item("ex-joint-circles", "Joint circles", "Joint circles", MicroRoutineItemKind.MOBILITY, 60),
        item(
            "ex-ankle-rocks",
            "Ankle rocks",
            "Ankle rocks",
            MicroRoutineItemKind.MOBILITY,
            30,
            perSide = true,
        ),
        item(
            "ex-90-90-hips",
            "90/90 hip switches",
            "90/90",
            MicroRoutineItemKind.MOBILITY,
            30,
            perSide = true,
        ),
        item(
            "ex-couch-stretch",
            "Couch stretch",
            "Couch stretch",
            MicroRoutineItemKind.STRETCH,
            30,
            perSide = true,
        ),
        item("ex-dead-bug", "Dead bug", "Dead bug", MicroRoutineItemKind.CORE, 60),
    )

    val EVENING: List<MicroRoutineItem> = listOf(
        item(
            "ex-dead-hang",
            "Dead hang",
            "Dead hang",
            MicroRoutineItemKind.HOLD,
            30,
            equipmentNote = "Pull-up bar",
        ),
        item(
            "ex-calf-stretch",
            "Calf stretch",
            "Calf",
            MicroRoutineItemKind.STRETCH,
            45,
            perSide = true,
        ),
        item(
            "ex-hamstring-stretch",
            "Hamstring stretch",
            "Hamstring",
            MicroRoutineItemKind.STRETCH,
            45,
            perSide = true,
        ),
        item(
            "ex-slant-board-tibialis-raise",
            "Slant-board tibialis raise",
            "Tibialis",
            MicroRoutineItemKind.MOBILITY,
            40,
            equipmentNote = "Slant board",
        ),
        item(
            "ex-copenhagen-plank-short-lever",
            "Copenhagen plank short-lever",
            "Copenh",
            MicroRoutineItemKind.HOLD,
            20,
            perSide = true,
            equipmentNote = "Bench",
        ),
    )

    fun itemsFor(slot: MicroRoutineSlot): List<MicroRoutineItem> = when (slot) {
        MicroRoutineSlot.MORNING -> MORNING
        MicroRoutineSlot.EVENING -> EVENING
    }

    fun itemById(slot: MicroRoutineSlot, itemId: String): MicroRoutineItem? =
        itemsFor(slot).firstOrNull { it.id == itemId }

    fun totalWorkSeconds(items: List<MicroRoutineItem>): Int =
        items.sumOf { it.totalSeconds }

    fun estimatedMinutes(items: List<MicroRoutineItem>): Int {
        if (items.isEmpty()) return 0
        val total = totalWorkSeconds(items) + items.size * LEAD_IN_SECONDS
        return ceil(total / 60.0).toInt().coerceAtLeast(1)
    }

    fun estimatedMinutes(slot: MicroRoutineSlot): Int = estimatedMinutes(itemsFor(slot))

    fun timingLabel(item: MicroRoutineItem): String {
        val seconds = item.seconds
        val time = when {
            seconds == null && item.reps != null -> "${item.reps} reps"
            seconds == null -> ""
            item.perSide -> "${seconds}s per side (${item.totalSeconds}s total)"
            item.kind == MicroRoutineItemKind.HOLD -> "${seconds}s hold"
            else -> "${seconds}s"
        }
        val equipment = item.equipmentNote
        return when {
            time.isEmpty() -> equipment.orEmpty()
            equipment.isNullOrBlank() -> time
            else -> "$time · $equipment"
        }
    }

    fun listDurationLabel(item: MicroRoutineItem): String {
        val seconds = item.seconds ?: return item.reps?.let { "$it reps" }.orEmpty()
        return if (item.perSide) "${seconds}s / side" else "${seconds}s"
    }

    fun startTimerLabel(item: MicroRoutineItem): String {
        val seconds = item.seconds ?: return Phase1Copy.START_TIMER
        return if (item.perSide) {
            "${Phase1Copy.START_TIMER} · ${seconds}s / side"
        } else {
            Phase1Copy.START_TIMER
        }
    }

    private fun item(
        exerciseId: String,
        name: String,
        shortName: String,
        kind: MicroRoutineItemKind,
        seconds: Int,
        perSide: Boolean = false,
        equipmentNote: String? = null,
    ): MicroRoutineItem = MicroRoutineItem(
        id = exerciseId,
        name = name,
        kind = kind,
        seconds = seconds,
        imageKey = exerciseId.replace('-', '_'),
        perSide = perSide,
        equipmentNote = equipmentNote,
        shortName = shortName,
    )
}

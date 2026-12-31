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
    val isReps: Boolean get() = seconds == null && reps != null

    /** Timed work for this item, counting both sides when [perSide] is true. */
    val totalSeconds: Int
        get() {
            val sides = if (perSide) 2 else 1
            seconds?.let { return it * sides }
            val count = reps ?: return 0
            return count * MicroRoutineCatalog.SECONDS_PER_SLOW_REP * sides
        }
}

/**
 * Default morning and evening routines.
 *
 * There is no items table on Room v9. These catalog rows follow
 * [KinobodyLongTermPlanSeed] morning and evening micros. Item ids are
 * Catalog v13 exercise ids so check-ins, stills, and guides share one key.
 *
 * [estimatedMinutes] is work seconds plus a 5 s lead-in per item, rounded
 * up to the next whole minute. Slow reps count as 4 s each. Morning is
 * 8 min; evening is 7 min.
 */
object MicroRoutineCatalog {
    const val LEAD_IN_SECONDS = HoldWork.LEAD_IN_DEFAULT_SECONDS
    const val SECONDS_PER_SLOW_REP = 4

    val MORNING: List<MicroRoutineItem> = listOf(
        item("ex-joint-circles", "Joint Circles", "Joint circles", MicroRoutineItemKind.MOBILITY, 60),
        item(
            "ex-ankle-rocks",
            "Ankle Rocks",
            "Ankle rocks",
            MicroRoutineItemKind.MOBILITY,
            60,
        ),
        item(
            "ex-90-90-hips",
            "90/90 Hip Switches",
            "90/90",
            MicroRoutineItemKind.MOBILITY,
            60,
        ),
        item(
            "ex-couch-stretch",
            "Couch Stretch with pelvic tuck",
            "Couch stretch",
            MicroRoutineItemKind.STRETCH,
            45,
            perSide = true,
        ),
        item("ex-dead-bug", "Dead Bug", "Dead bug", MicroRoutineItemKind.CORE, 60),
        repsItem(
            "ex-banded-standing-hip-flexion",
            "Banded Standing Hip Flexion",
            "Hip flexion",
            MicroRoutineItemKind.MOBILITY,
            10,
            perSide = true,
            equipmentNote = "Mini band",
        ),
    )

    val EVENING: List<MicroRoutineItem> = listOf(
        item(
            "ex-couch-stretch",
            "Couch Stretch with pelvic tuck",
            "Couch stretch",
            MicroRoutineItemKind.STRETCH,
            30,
            perSide = true,
        ),
        item(
            "ex-dead-hang",
            "Dead Hang",
            "Dead hang",
            MicroRoutineItemKind.HOLD,
            30,
            equipmentNote = "Pull-up bar",
        ),
        item(
            "ex-slant-board-tibialis-raise",
            "Slant-Board Tibialis Raise",
            "Tibialis",
            MicroRoutineItemKind.MOBILITY,
            45,
            equipmentNote = "Slant board",
        ),
        item(
            "ex-copenhagen-plank-short-lever",
            "Copenhagen Plank Short-Lever",
            "Copenhagen",
            MicroRoutineItemKind.HOLD,
            20,
            perSide = true,
            equipmentNote = "Bench",
        ),
        item(
            "ex-side-plank",
            "Side Plank",
            "Side plank",
            MicroRoutineItemKind.HOLD,
            20,
            perSide = true,
        ),
        item(
            "ex-calf-stretch",
            "Calf Stretch",
            "Calf",
            MicroRoutineItemKind.STRETCH,
            30,
            perSide = true,
        ),
        item(
            "ex-hamstring-stretch",
            "Hamstring Stretch",
            "Hamstring",
            MicroRoutineItemKind.STRETCH,
            30,
            perSide = true,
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
            seconds == null && item.reps != null && item.perSide ->
                "${item.reps} reps per side"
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
        val seconds = item.seconds
        if (seconds == null) {
            val reps = item.reps ?: return ""
            return if (item.perSide) "$reps reps / side" else "$reps reps"
        }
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

    private fun repsItem(
        exerciseId: String,
        name: String,
        shortName: String,
        kind: MicroRoutineItemKind,
        reps: Int,
        perSide: Boolean = false,
        equipmentNote: String? = null,
    ): MicroRoutineItem = MicroRoutineItem(
        id = exerciseId,
        name = name,
        kind = kind,
        reps = reps,
        imageKey = exerciseId.replace('-', '_'),
        perSide = perSide,
        equipmentNote = equipmentNote,
        shortName = shortName,
    )
}

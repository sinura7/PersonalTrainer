package com.sinura.personaltrainer.domain

/** Icon family for a 10-minute micro-routine item. */
enum class MicroRoutineItemKind {
    STRETCH,
    CORE,
    HOLD,
    MOBILITY,
}

/**
 * One prescribed item in a morning or evening 10-minute slot.
 *
 * Holds store [seconds]; reps work stores [reps]. Catalog ids reuse
 * existing stills so a missing picture never blocks a check-in.
 */
data class MicroRoutineItem(
    val id: String,
    val name: String,
    val kind: MicroRoutineItemKind,
    val seconds: Int? = null,
    val reps: Int? = null,
    val imageKey: String,
) {
    val isHold: Boolean get() = seconds != null
}

/**
 * Default morning and evening 10-minute routines.
 *
 * There is no items table on Room v9. These catalog rows follow
 * [KinobodyLongTermPlanSeed] morning and evening micros. Item ids are
 * Catalog v11 exercise ids so check-ins, stills, and guides share one key.
 */
object MicroRoutineCatalog {
    const val TARGET_MINUTES = 10

    val MORNING: List<MicroRoutineItem> = listOf(
        item("ex-joint-circles", "Joint circles", MicroRoutineItemKind.MOBILITY, 60),
        item("ex-ankle-rocks", "Ankle rocks", MicroRoutineItemKind.MOBILITY, 60),
        item("ex-90-90-hips", "90/90 hips", MicroRoutineItemKind.MOBILITY, 60),
        item("ex-couch-stretch", "Couch stretch", MicroRoutineItemKind.STRETCH, 60),
        item("ex-dead-bug", "Dead bug", MicroRoutineItemKind.CORE, 60),
    )

    val EVENING: List<MicroRoutineItem> = listOf(
        item("ex-dead-hang", "Dead hang", MicroRoutineItemKind.HOLD, 30),
        item("ex-calf-stretch", "Calf stretch", MicroRoutineItemKind.STRETCH, 45),
        item("ex-hamstring-stretch", "Hamstring stretch", MicroRoutineItemKind.STRETCH, 45),
        item("ex-slant-board-tibialis-raise", "Slant-board tibialis raise", MicroRoutineItemKind.MOBILITY, 40),
        item("ex-copenhagen-plank-short-lever", "Copenhagen plank short-lever", MicroRoutineItemKind.HOLD, 20),
    )

    fun itemsFor(slot: MicroRoutineSlot): List<MicroRoutineItem> = when (slot) {
        MicroRoutineSlot.MORNING -> MORNING
        MicroRoutineSlot.EVENING -> EVENING
    }

    fun itemById(slot: MicroRoutineSlot, itemId: String): MicroRoutineItem? =
        itemsFor(slot).firstOrNull { it.id == itemId }

    private fun item(
        exerciseId: String,
        name: String,
        kind: MicroRoutineItemKind,
        seconds: Int,
    ): MicroRoutineItem = MicroRoutineItem(
        id = exerciseId,
        name = name,
        kind = kind,
        seconds = seconds,
        imageKey = exerciseId.replace('-', '_'),
    )
}

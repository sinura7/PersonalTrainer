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
 * There is no items table on Room v9. These catalog rows are the
 * phone's starter set until chat can rewrite them. Copenhagen plank
 * is not in the catalog, so evening uses Side Plank for that hold.
 */
object MicroRoutineCatalog {
    const val TARGET_MINUTES = 10

    val MORNING: List<MicroRoutineItem> = listOf(
        MicroRoutineItem(
            id = "ex-couch-stretch",
            name = "Couch stretch",
            kind = MicroRoutineItemKind.STRETCH,
            seconds = 30,
            imageKey = "ex_couch_stretch",
        ),
        MicroRoutineItem(
            id = "ex-dead-bug",
            name = "Dead bug",
            kind = MicroRoutineItemKind.CORE,
            reps = 8,
            imageKey = "ex_dead_bug",
        ),
        MicroRoutineItem(
            id = "ex-plank",
            name = "Plank",
            kind = MicroRoutineItemKind.HOLD,
            seconds = 30,
            imageKey = "ex_plank",
        ),
        MicroRoutineItem(
            id = "ex-90-90-hips",
            name = "90/90 hips",
            kind = MicroRoutineItemKind.MOBILITY,
            seconds = 30,
            imageKey = "ex_90_90_hips",
        ),
    )

    val EVENING: List<MicroRoutineItem> = listOf(
        MicroRoutineItem(
            id = "ex-hamstring-stretch",
            name = "Hamstring stretch",
            kind = MicroRoutineItemKind.STRETCH,
            seconds = 30,
            imageKey = "ex_hamstring_stretch",
        ),
        MicroRoutineItem(
            id = "ex-dead-hang",
            name = "Dead hang",
            kind = MicroRoutineItemKind.HOLD,
            seconds = 30,
            imageKey = "ex_dead_hang",
        ),
        MicroRoutineItem(
            id = "ex-side-plank",
            name = "Side plank",
            kind = MicroRoutineItemKind.HOLD,
            seconds = 20,
            imageKey = "ex_side_plank",
        ),
        MicroRoutineItem(
            id = "ex-back-extension",
            name = "Back extension hold",
            kind = MicroRoutineItemKind.HOLD,
            seconds = 20,
            imageKey = "ex_back_extension",
        ),
        MicroRoutineItem(
            id = "ex-pigeon-stretch",
            name = "Pigeon stretch",
            kind = MicroRoutineItemKind.MOBILITY,
            seconds = 30,
            imageKey = "ex_pigeon_stretch",
        ),
    )

    fun itemsFor(slot: MicroRoutineSlot): List<MicroRoutineItem> = when (slot) {
        MicroRoutineSlot.MORNING -> MORNING
        MicroRoutineSlot.EVENING -> EVENING
    }

    fun itemById(slot: MicroRoutineSlot, itemId: String): MicroRoutineItem? =
        itemsFor(slot).firstOrNull { it.id == itemId }
}

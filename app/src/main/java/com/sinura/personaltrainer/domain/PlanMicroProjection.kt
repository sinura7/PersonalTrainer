package com.sinura.personaltrainer.domain

/**
 * Plan-tab projection of the daily 10-minute Morning and Evening
 * micro-routines.
 *
 * These rows are not schedule occurrences and never become strength
 * sessions. Past unlogged slots stay "Not logged" so they cannot inflate
 * the week's skipped-workout count.
 */
data class PlanMicroItem(
    val epochDay: Long,
    val slot: MicroRoutineSlot,
    val title: String,
    val caption: String,
    val completed: Boolean,
    val interactive: Boolean,
)

object PlanMicroProjection {
    const val PLANNED = "Planned"
    const val NOT_LOGGED = "Not logged"
    const val DONE = Phase1Copy.CHECKIN_DONE

    fun forDay(
        epochDay: Long,
        todayEpochDay: Long,
        checkins: List<MicroRoutineCheckinDay>,
    ): List<PlanMicroItem> = listOf(
        item(epochDay, todayEpochDay, MicroRoutineSlot.MORNING, Phase1Copy.MORNING_TITLE, checkins),
        item(epochDay, todayEpochDay, MicroRoutineSlot.EVENING, Phase1Copy.EVENING_TITLE, checkins),
    )

    fun morning(
        epochDay: Long,
        todayEpochDay: Long,
        checkins: List<MicroRoutineCheckinDay>,
    ): PlanMicroItem = forDay(epochDay, todayEpochDay, checkins).first()

    fun evening(
        epochDay: Long,
        todayEpochDay: Long,
        checkins: List<MicroRoutineCheckinDay>,
    ): PlanMicroItem = forDay(epochDay, todayEpochDay, checkins).last()

    private fun item(
        epochDay: Long,
        todayEpochDay: Long,
        slot: MicroRoutineSlot,
        title: String,
        checkins: List<MicroRoutineCheckinDay>,
    ): PlanMicroItem {
        val row = checkins.firstOrNull { it.localEpochDay == epochDay && it.slot == slot }
        val completed = row?.status == MicroRoutineStatus.COMPLETED
        val caption = when {
            completed -> DONE
            epochDay < todayEpochDay -> NOT_LOGGED
            else -> PLANNED
        }
        return PlanMicroItem(
            epochDay = epochDay,
            slot = slot,
            title = title,
            caption = caption,
            completed = completed,
            interactive = epochDay == todayEpochDay,
        )
    }
}

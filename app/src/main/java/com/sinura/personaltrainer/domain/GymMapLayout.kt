package com.sinura.personaltrainer.domain

/**
 * Offline schematic pins for the five owner gyms.
 *
 * Fractions are 0..1 on a north-up plate. They are a picker, not a
 * survey: Home and Work have no street address on file, so they sit
 * as labelled places beside the three Anytime Fitness clubs.
 *
 * Display spelling is Cotrelle. The stable id stays `gym-af-contrelle`.
 */
data class GymMapPin(
    val gymId: String,
    val x: Float,
    val y: Float,
    val role: String,
)

data class GymMapSelection(
    val selectedId: String?,
    val previewId: String?,
) {
    val activeId: String? get() = previewId ?: selectedId

    fun preview(gymId: String): GymMapSelection = copy(previewId = gymId)

    fun confirm(gymId: String): GymMapSelection = GymMapSelection(selectedId = gymId, previewId = gymId)

    fun clearPreview(): GymMapSelection = copy(previewId = selectedId)
}

object GymMapLayout {
    const val HOME_ID = "gym-home"
    const val WORK_ID = "gym-work"
    const val COTRELLE_ID = "gym-af-contrelle"
    const val MAJOR_MACKENZIE_ID = "gym-af-major-mackenzie"
    const val WESTON_ID = "gym-af-weston"

    val PINS: List<GymMapPin> = listOf(
        GymMapPin(gymId = MAJOR_MACKENZIE_ID, x = 0.58f, y = 0.18f, role = "Anytime club. Machine and cable history stays here."),
        GymMapPin(gymId = COTRELLE_ID, x = 0.42f, y = 0.34f, role = "Anytime club. Machine and cable history stays here."),
        GymMapPin(gymId = HOME_ID, x = 0.22f, y = 0.48f, role = "Home setup. Bench, free weights, holds."),
        GymMapPin(gymId = WORK_ID, x = 0.78f, y = 0.52f, role = "Work gym. Machine and cable history stays here."),
        GymMapPin(gymId = WESTON_ID, x = 0.50f, y = 0.78f, role = "Anytime club. Machine and cable history stays here."),
    )

    val OWNER_IDS: Set<String> = PINS.map { it.gymId }.toSet()

    fun pin(gymId: String): GymMapPin? = PINS.firstOrNull { it.gymId == gymId }

    fun roleOf(gymId: String): String = pin(gymId)?.role ?: "Machine and cable history stays at this gym."

    fun historyBadge(sessions: Int): String = when {
        sessions <= 0 -> "No machine log yet"
        sessions == 1 -> "1 session here"
        else -> "$sessions sessions here"
    }
}

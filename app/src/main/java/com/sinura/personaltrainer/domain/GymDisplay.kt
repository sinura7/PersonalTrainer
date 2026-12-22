package com.sinura.personaltrainer.domain

/**
 * Owner-facing gym names. The Cotrelle id keeps the older `contrelle`
 * spelling; the words on screen are always Cotrelle.
 */
object GymDisplay {
    const val HOME_ID = "gym-home"
    const val COTRELLE_ID = "gym-af-contrelle"
    const val MAJOR_MACKENZIE_ID = "gym-af-major-mackenzie"
    const val WESTON_ID = "gym-af-weston"
    const val WORK_ID = "gym-work"

    const val COTRELLE_NAME = "Anytime Fitness Cotrelle"
    const val HOME_NAME = "Home workout"

    val ANYTIME_IDS: Set<String> = setOf(
        COTRELLE_ID,
        MAJOR_MACKENZIE_ID,
        WESTON_ID,
    )

    fun name(gymId: String?, storedName: String? = null): String = when (gymId) {
        COTRELLE_ID -> COTRELLE_NAME
        HOME_ID -> storedName?.takeIf { it.isNotBlank() } ?: HOME_NAME
        else -> storedName?.takeIf { it.isNotBlank() } ?: gymId.orEmpty()
    }

    fun isAnytime(gymId: String?): Boolean = gymId != null && gymId in ANYTIME_IDS

    fun isHome(gymId: String?): Boolean = gymId == HOME_ID
}

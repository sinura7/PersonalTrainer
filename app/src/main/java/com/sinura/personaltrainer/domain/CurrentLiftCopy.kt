package com.sinura.personaltrainer.domain

/**
 * Packet C current-lift card and lift switcher copy.
 *
 * The floor shows one lift. TalkBack must still say it is current, how far
 * through the session, and working-set progress. Pictures stay decorative.
 */
object CurrentLiftCopy {
    const val CURRENT = "Current"
    const val SWITCHER_TITLE = "Lifts"
    const val SESSION_NOTES = "Session notes"
    const val SWAP = "Swap lift"
    const val SWAP_CHOOSE = "Choose from alternatives"

    fun swapHint(swapToName: String?): String =
        swapToName?.takeIf { it.isNotBlank() } ?: SWAP_CHOOSE
    const val REMOVE = "Remove lift"
    const val SKIP = "Skip for now"
    const val SWITCH = "Switch exercise"

    /** The picture's spoken name: it opens the lift's own screen. */
    const val DETAILS_SPOKEN = "Exercise details"

    /** What "double-tap to …" says on the picture. */
    const val OPEN_DETAILS = "Open exercise details"

    /** The visible switch: where this lift sits, on the control that opens the list. */
    fun switchLabel(number: Int, total: Int): String = SessionOrderCopy.liftIndex(number, total)

    /**
     * Packet G: swap/remove stay visible on a logged lift, disabled with this reason.
     * The lift is part of what happened — take its sets out first, or skip it for now.
     */
    const val EDIT_BLOCKED_REASON = "Delete its sets first"

    /** Skip asked to go nowhere: every other lift already met its target. */
    const val SKIP_NOWHERE = "Every other lift is already finished."

    fun workingProgress(workingLogged: Int, targetSets: Int): String =
        SessionOrderCopy.filledCount(workingLogged.coerceAtLeast(0), targetSets)

    fun secondaryLine(equipmentLabel: String, meaning: WeightMeaning): String {
        val kit = equipmentLabel.trim()
        return when (meaning) {
            WeightMeaning.LIFTED -> kit.ifBlank { meaning.fieldLabel }
            WeightMeaning.NONE -> kit.ifBlank { "Bodyweight" }
            WeightMeaning.ADDED -> if (kit.isBlank()) meaning.fieldLabel else "$kit · ${meaning.fieldLabel}"
            WeightMeaning.ASSISTANCE -> if (kit.isBlank()) meaning.fieldLabel else "$kit · ${meaning.fieldLabel}"
        }
    }

    fun switcherSpoken(
        name: String,
        number: Int,
        total: Int,
        workingLogged: Int,
        targetSets: Int,
        restClock: String?,
        restLive: Boolean,
        current: Boolean,
    ): String = buildString {
        if (current) {
            append(CURRENT)
            append(". ")
        }
        append(name)
        append(". ")
        append(SessionOrderCopy.liftIndex(number, total))
        append(". Working ")
        append(workingProgress(workingLogged, targetSets))
        if (!restClock.isNullOrBlank()) {
            append(". ")
            append(if (restLive) LiftChipCopy.REST_REMAINING else LiftChipCopy.REST)
            append(" ")
            append(restClock)
        }
    }
}

package com.sinura.personaltrainer.domain

/** Plan and program sentences. No dashes or tildes in these strings. */
object ProgramCopy {
    const val NEW_FROM_CHAT = "New program from chat"
    const val REVIEW = "Review"
    const val ACCEPT = "Accept program"
    const val KEEP_CURRENT = "Keep current program"
    const val BUILD_KINOBODY = "Build 12 week Kinobody"
    const val LIVE_SESSION_BLOCKS =
        "Finish or discard the live session before accepting a program."
    const val ACTIVE_STAYS =
        "The current program stays until you accept the new one."
    const val DELOAD_WEEK = "Deload week"
    const val LOADING_WEEK = "Loading week"
    const val SLIDE = "Slide remaining sessions"
    const val SWAP = "Swap with another day"
    const val SKIP = "Skip the missed day"
    const val CONFIRM = "Confirm"
    const val DELOAD_SLIDE_WARNING =
        "This slide would push a loading session into a deload week."
    const val MICRO_NOT_MISSED =
        "A missed stretch check-in is not a missed workout."
    const val SUBSTITUTE = "Swap for this gym"
    const val NO_GYM_HISTORY = "No history at this gym yet"
    const val RPT_CAPTION = "Heavy top set, then two lighter back off sets"
    const val ZONE2 = "Zone 2"
    const val ZONE2_CAPTION = "40 min, talk test"
    const val INTENSIVE = "Intensive cardio"
    const val DELOAD_BADGE = "Deload"
    const val WORKOUT = "Workout"
    const val HOME_CHIP = "Home"
    const val COTRELLE_CHIP = "Cotrelle"
    const val WALK = "Walk"
    const val RUN = "Run"

    fun weekLine(week: Int, deload: Boolean): String {
        val kind = if (deload) DELOAD_WEEK else LOADING_WEEK
        return "Week $week of 12. $kind."
    }

    fun basedOn(gymName: String, sets: Int, reps: Int, weightLabel: String): String =
        "Based on $gymName, last time ${sets}x$reps @ $weightLabel"

    fun rptLine(topKg: String, backOffKg: String, lastKg: String, topReps: Int): String =
        "Top set $topKg x $topReps, then $backOffKg x ${topReps + 2}, then $lastKg x ${topReps + 4}"

    fun swapLine(fromName: String, toName: String): String =
        "$fromName to ${shortSwapName(toName)}"

    fun shortSwapName(toName: String): String = when (toName) {
        "Hyper Pro 45-Degree Back Extension" -> "Hyper Pro back extension"
        "Hyper Pro Hamstring Curl" -> "Hyper Pro hamstring curl"
        "Hyper Pro Leg Extension" -> "Hyper Pro leg extension"
        "Hyper Pro KOT Squat" -> "Hyper Pro KOT squat"
        else -> toName
    }

    fun gymChip(gymId: String): String = when {
        GymDisplay.isHome(gymId) -> HOME_CHIP
        gymId == GymDisplay.COTRELLE_ID -> COTRELLE_CHIP
        else -> GymDisplay.name(gymId)
    }
}

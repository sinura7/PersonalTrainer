package com.sinura.personaltrainer.domain

/** Gym-floor sentences for the Today focus hero. No dashes or tildes. */
object TodayFocusCopy {
    const val UP_NEXT = "Up next"
    const val RECOVERY_DAY = "Recovery day"
    const val REST_DAY = "Rest day"
    const val SATURDAY_MORNING = "Saturday morning"
    const val TARGET_TIME = "Target time"
    const val EFFORT_CHECK = "Effort check"
    const val TALK_TEST = "Talk test"
    const val CHANGE = "Change"
    const val DAILY_ROUTINES = "Daily routines"
    const val MORNING_ROUTINE = "Morning routine"
    const val EVENING_ROUTINE = "Evening routine"
    const val LATER_TONIGHT = "Later tonight"
    const val NEXT_LIFTING_DAY = "Next lifting day"
    const val PLAN = "Plan"
    const val OTHER_WORKOUT = "Other workout"
    const val REVIEW = "Review"
    const val ZONE2_TITLE = "Zone 2 cardio"
    const val ZONE2_BODY = "40 min at conversational pace, full sentences"
    const val REST_BODY = "No lifting or cardio scheduled. Keep joints moving at home."
    const val FREE_BODY = "Nothing scheduled. Keep joints moving at home."
    const val LOG_OPTIONAL_WALK = "Log optional walk"
    const val LOG_ANOTHER = "Log another workout"
    const val CHOOSE_GYM = "Choose a gym"

    fun startNamed(name: String): String = "Start $name"

    fun minutes(count: Int): String = "$count min"

    fun liftsLine(minutes: Int, lifts: Int): String =
        "$minutes min, $lifts ${if (lifts == 1) "lift" else "lifts"}"

    fun stepsLine(minutes: Int, done: Int, total: Int): String =
        "$minutes min, $done of $total steps"

    fun doneSteps(done: Int, total: Int): String = "Done, $done of $total steps"

    fun homeTotal(minutes: Int): String = "Home, $minutes min total"

    fun routinesDone(done: Int, total: Int): String = "$done of $total done"

    fun earlierOpen(count: Int): String =
        if (count == 1) "1 earlier session open · $REVIEW" else "$count earlier sessions open · $REVIEW"

    fun weekContext(week: Int, deload: Boolean): String {
        val kind = if (deload) ProgramCopy.DELOAD_WEEK else ProgramCopy.HARD_WEEK
        return "Week $week, $kind"
    }

    fun nextLifting(weekday: String, title: String): String = "$weekday, $title"

    fun shortLift(exerciseId: String, fallback: String): String = when (exerciseId) {
        "ex-romanian-deadlift" -> "Romanian deadlift"
        "ex-overhead-press" -> "Overhead press"
        "ex-pull-up" -> "Pull-up"
        "ex-barbell-back-squat" -> "Back squat"
        "ex-barbell-bench-press" -> "Bench press"
        "ex-barbell-row" -> "Barbell row"
        "ex-leg-curl" -> "Leg curl"
        "ex-leg-extension" -> "Leg extension"
        "ex-back-extension" -> "Back extension"
        else -> fallback
    }

    fun shortLiftSubtitle(exerciseId: String, fallback: String): String = when (exerciseId) {
        "ex-pull-up" -> "pull-ups"
        else -> shortLift(exerciseId, fallback).replaceFirstChar { it.lowercase() }
    }

    fun tileCaption(shortName: String): String =
        if (shortName == "90/90") "90/90 hips" else shortName
}

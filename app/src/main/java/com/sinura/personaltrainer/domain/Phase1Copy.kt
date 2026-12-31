package com.sinura.personaltrainer.domain

/** User-facing Phase 4 strings. No em dashes, en dashes, or tildes. */
object Phase1Copy {
    val MORNING_TITLE: String
        get() = slotTitle(MicroRoutineSlot.MORNING)
    val EVENING_TITLE: String
        get() = slotTitle(MicroRoutineSlot.EVENING)
    const val CHECKIN_DONE = "Done"
    const val MARK_DONE = "Mark done"
    const val UNDO = "Undo"
    const val START_TIMER = "Start timer"
    const val HOW_TO = "How to do it"
    const val CLOSE = "Close"
    const val DO_REPS = "Do the reps slowly, then mark done."
    const val SWITCH_SIDES = "Switch sides"
    const val START_OTHER_SIDE = "Start other side"
    const val STREAK_NONE = "No streak yet"
    const val MAP_KICKER = "Map"
    const val LIST_KICKER = "List"
    const val CAPABILITY_TITLE = "Week 12 capability check"
    const val CAPABILITY_ENTRY = "Week 12 capability check"
    const val CAPABILITY_SUBTITLE =
        "Week 1 against Week 12. Scores are 1 to 5. Hang and core are seconds. RPT is kg and reps."
    const val CAPABILITY_BASELINE = "Week 1 baseline"
    const val CAPABILITY_WEEK12 = "Week 12"
    const val CAPABILITY_SCORE_UNIT = "Score 1 to 5"
    const val CAPABILITY_SECONDS_UNIT = "Seconds"
    const val CAPABILITY_KG_UNIT = "kg"
    const val CAPABILITY_REPS_UNIT = "reps"
    const val WEAK_LINKS = "Cycle 2 weak links"
    const val SAVE_BASELINE = "Save Week 1"
    const val SAVE_WEEK12 = "Save Week 12"
    const val HOLD_START = "Start hold"
    const val HOLD_SKIP = "Mark hold done"

    fun slotName(slot: MicroRoutineSlot): String = when (slot) {
        MicroRoutineSlot.MORNING -> "Morning"
        MicroRoutineSlot.EVENING -> "Evening"
    }

    fun slotTitle(slot: MicroRoutineSlot): String =
        "${slotName(slot)} (${MicroRoutineCatalog.estimatedMinutes(slot)} min)"

    fun slotProgress(slot: MicroRoutineSlot, done: Int, total: Int): String =
        "${durationLabel(slot)} · ${doneLabel(done, total)}"

    fun durationLabel(slot: MicroRoutineSlot): String =
        "${MicroRoutineCatalog.estimatedMinutes(slot)} min"

    fun doneLabel(done: Int, total: Int): String = "$done of $total done"

    fun perSideHold(seconds: Int): String =
        "Hold on one side for ${seconds}s, then switch to the other side."

    fun perSideReps(reps: Int): String =
        "Do $reps reps on one side, then switch to the other side."

    fun stepLabel(index: Int, total: Int): String = "Step ${index + 1} of $total"

    const val LOCAL_CYCLE_ID = "cycle-local"

    fun streakLabel(days: Int): String = when {
        days <= 0 -> STREAK_NONE
        days == 1 -> "1 day streak"
        else -> "$days day streak"
    }

    fun metricLabel(metric: CapabilityMetric): String = when (metric) {
        CapabilityMetric.SQUAT_DEPTH_CONTROL -> "Squat depth and control"
        CapabilityMetric.KNEE_COMFORT_UNDER_LOAD -> "Knee comfort under load"
        CapabilityMetric.LOWER_BACK_HOLD_LOAD -> "Lower back hold and load"
        CapabilityMetric.SINGLE_LEG_RDL_BALANCE -> "Single-leg RDL balance"
        CapabilityMetric.DEAD_HANG -> "Dead hang"
        CapabilityMetric.CORE_HOLDS -> "Core holds"
        CapabilityMetric.RPT_TOP_SET -> "RPT top-set strength"
    }

    fun deltaLabel(delta: CapabilityDelta): String = when (delta) {
        CapabilityDelta.IMPROVED -> "Improved"
        CapabilityDelta.HELD -> "Held"
        CapabilityDelta.REGRESSED -> "Down"
        CapabilityDelta.MISSING -> "Not logged"
    }
}

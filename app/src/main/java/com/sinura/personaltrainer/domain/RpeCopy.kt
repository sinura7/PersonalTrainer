package com.sinura.personaltrainer.domain

/**
 * What the RPE chips mean, in gym English.
 *
 * Five equal values, 6–10. Optional on a working set (owner decision of
 * 31 December 2026): the set logs with weight and reps, and effort can be
 * added afterwards. Warm-ups and holds log without one. Warm-up is
 * not an RPE value — that chip lives outside this track. A recommendation may outline a
 * chip; it never selects one. On the live floor the last session effort is a
 * plain "Last: n" hint under the track, not an outlined chip (UX blueprint R5).
 */
object RpeCopy {
    /** Under the track before a value is chosen: why the set is waiting. */
    const val NEEDED = "Optional after the set is logged."
    /**
     * The track's heading. "RPE" alone was unfamiliar (design audit D12); effort is the word
     * a lifter uses. It said "· optional" until P2a made a working set wait for it.
     */
    const val LABEL = "Effort"

    /**
     * The heading where [LABEL] would not fit beside the help mark and Clear: large text or a
     * small phone. TalkBack still hears [LABEL_SPOKEN].
     */
    const val SHORT_LABEL = "Effort"
    const val LABEL_SPOKEN = "Effort, optional"
    const val HELP_SPOKEN = "Effort help"
    const val CLEAR = "Clear"
    const val HELPER = "6 = four reps left · 10 = max"
    const val HELPER_DISMISS = "Got it"
    const val WARMUP_REASON = "Warm-up"
    /** Ends of the 6–10 track. Only the ends: every value already has a spoken meaning. */
    const val EASY_END = "Easy"
    const val MAX_END = "Max effort"
    const val HELP_TITLE = "Effort (RPE)"
    const val HELP_INTRO =
        "How hard did that working set feel? Effort is optional. Log the set first, then add it on the saved row. Tap the selected value again or Clear to remove it."
    val VALUES: IntRange = 6..10

    /** The help sheet body: one line per value, in gym English. */
    fun helpBody(): String = HELP_INTRO + "\n\n" + VALUES.joinToString("\n") { "$it · ${meaning(it)}" }

    fun blurb(lastRpe: Int?): String {
        val history = lastRpe?.let { "Last time RPE $it. " }.orEmpty()
        return history + NEEDED
    }

    fun recommended(lastRpe: Int?): Int? = lastRpe?.takeIf { it in VALUES }

    /** Visible hint under the effort track; never a pre-selected chip. */
    fun lastHint(lastRpe: Int?): String? = lastRpe?.takeIf { it in VALUES }?.let { "Last: $it" }

    /**
     * How many reps are still in the tank at this number.
     *
     * Ten is max, not "zero reps left" — that phrasing sounds like a
     * failed set. Six is four left. The first-use helper quotes the ends.
     */
    fun meaning(value: Int): String? = when (value) {
        6 -> "four reps left"
        7 -> "three reps left"
        8 -> "two reps left"
        9 -> "one rep left"
        10 -> "max"
        else -> null
    }

    /**
     * Under the track once a value is chosen, in place of its Easy / Max effort ends: what the
     * choice means, so it can be read without opening the help (D12). The same row, so it
     * costs no height on every set.
     */
    fun selectedLine(value: Int): String? = when (val body = meaning(value)) {
        null -> null
        "max" -> "RPE $value · max effort"
        else -> "RPE $value · about $body"
    }

    /**
     * TalkBack for one chip: `RPE 8, about two reps left`.
     *
     * The chip is a radio button, so its Selected state already says "selected" or "not
     * selected"; saying it in the words as well read it out twice (W1a).
     *
     * The last-session hint lives in [lastHint], not on a chip.
     */
    fun spoken(value: Int, selected: Boolean, @Suppress("UNUSED_PARAMETER") recommended: Boolean = false): String {
        val effort = when (val body = meaning(value)) {
            null -> ""
            "max" -> ", max"
            else -> ", about $body"
        }
        return "RPE $value$effort"
    }

    fun helperSpoken(): String = "$HELPER. $HELPER_DISMISS."
}

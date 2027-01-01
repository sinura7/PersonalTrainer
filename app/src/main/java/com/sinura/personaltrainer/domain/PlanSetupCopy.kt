package com.sinura.personaltrainer.domain

/**
 * The Settings door back into guided setup.
 *
 * Kept as words a test can pin, because "rebuild my plan" is the phrase someone would
 * expect to replace what they have — and it does not. [OnboardingApplier] adds a block
 * alongside; the title and caption say so before they tap.
 */
object PlanSetupCopy {
    const val CAPTION =
        "This starts the 12-week Kinobody cycle. It does not delete history."

    const val ROW_TITLE = "Start the 12-week plan"

    const val ROW_SUBTITLE = "Bodyweight, then a preview before anything changes"

}

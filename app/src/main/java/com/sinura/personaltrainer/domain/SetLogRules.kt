package com.sinura.personaltrainer.domain

object SetLogRules {
    const val ZERO_WORKING_WEIGHT =
        "Enter a weight for working sets. Use warm-up for 0 kg."
    const val INVALID_WEIGHT = "Weight must be zero or greater."
    const val INVALID_REPS = "Reps must be at least 1."
    const val INVALID_HOLD = "Hold at least 1 second."
    const val EFFORT_MISSING = "Pick your effort first. A working set needs one; warm-ups and holds don't."

    /**
     * @param loadType how the lift is loaded. Null — a custom, or a row from a backup this
     * build predates — is treated as externally loaded, which is the stricter reading.
     *
     * The zero-weight rule is about EXTERNALLY loaded lifts. A barbell set at 0 kg is a typo
     * or a warm-up, and catching it saves a corrupted log. A push-up at 0 kg is a push-up:
     * there is nothing to load and no other number the user could enter. Refusing it made 18
     * of the catalog's 98 lifts impossible to record, and told the user to use warm-up mode
     * instead — which would have silently excluded the set from every volume total.
     */
    fun validate(
        weightKg: Double,
        reps: Int,
        isWarmup: Boolean,
        loadType: LoadType? = null,
        durationSeconds: Int? = null,
        isHold: Boolean = false,
        equipment: EquipmentType? = null,
        movementKey: String? = null,
    ): String? {
        if (!weightKg.isFinite() || weightKg < 0.0) return INVALID_WEIGHT
        if (
            !isWarmup &&
            weightKg == 0.0 &&
            requiresWeight(loadType, equipment, movementKey)
        ) {
            return ZERO_WORKING_WEIGHT
        }
        if (isHold) {
            val held = durationSeconds ?: 0
            if (held < 1) return INVALID_HOLD
            return null
        }
        if (reps < 1) return INVALID_REPS
        return null
    }

    /**
     * Whether a working set of this lift must carry a weight.
     *
     * BODYWEIGHT has nothing to add. BODYWEIGHT_PLUS *can* take added load but does not have
     * to — an unweighted pull-up is a complete set. ASSISTED counts assistance subtracted, so
     * zero assistance is the hardest version, not a missing entry. EXTERNAL dumbbell lunges
     * and step-ups are the same lift with empty hands — see [UnloadedLoad].
     */
    fun requiresWeight(
        loadType: LoadType?,
        equipment: EquipmentType? = null,
        movementKey: String? = null,
    ): Boolean = !UnloadedLoad.allowsZeroWorkingWeight(loadType, equipment, movementKey)

    /**
     * Whether a set must carry an effort (RPE) before it is saved.
     *
     * None do. Owner decision of 31 December 2026: a working set logs with weight and
     * reps, and effort is optional afterwards. Warm-ups and holds were already optional.
     * Supersedes the 29 September 2026 requirement (P2a).
     */
    fun requiresEffort(isWarmup: Boolean, isHold: Boolean): Boolean = false

    /**
     * [EFFORT_MISSING] when a set that [requiresEffort] has none, else null. Separate from
     * [validate] so that callers which never see the effort (the routine editor's targets,
     * a backup's rows) are not asked for it by a defaulted parameter.
     */
    fun validateEffort(rpe: Int?, isWarmup: Boolean, isHold: Boolean): String? =
        if (rpe == null && requiresEffort(isWarmup, isHold)) EFFORT_MISSING else null

    fun isFieldMessage(message: String): Boolean =
        message == ZERO_WORKING_WEIGHT ||
            message == INVALID_WEIGHT ||
            message == INVALID_REPS ||
            message == INVALID_HOLD ||
            message == EFFORT_MISSING

    fun isUserMessage(message: String): Boolean =
        isFieldMessage(message) ||
            message.startsWith("This workout")
}
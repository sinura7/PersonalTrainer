package com.sinura.personaltrainer.domain

/**
 * Which starts must name a gym before they open (D5, B2).
 *
 * Cardio never asks. Warm-up packs and stretch packs never ask. A strength day
 * asks even when it has no routine yet. Mixed logging carries its own gym field.
 */
object GymAdmission {
    fun packSkipsGym(packId: String): Boolean {
        val pack = AuxiliaryPacks.byId(packId) ?: return false
        return pack.kind == AuxiliaryKind.WARMUP || pack.family == "stretch"
    }

    fun plannedNeedsGym(modality: ScheduleModality?, templateId: String?): Boolean {
        if (modality == ScheduleModality.CARDIO || modality == ScheduleModality.MIXED) return false
        val packId = ScheduleKind.auxPackId(templateId)
        if (packId != null) return !packSkipsGym(packId)
        return true
    }

    /** A live warm-up or stretch pack. Those sessions stay unassigned on purpose. */
    fun sessionSkipsGym(session: WorkoutSession, routine: Routine?): Boolean {
        val pack = packFor(session, routine) ?: return false
        return packSkipsGym(pack.id)
    }

    private fun packFor(session: WorkoutSession, routine: Routine?): AuxiliaryPack? {
        val name = (routine?.name ?: session.routineName)?.trim().orEmpty()
        if (name.isEmpty()) return null
        val ids = when {
            routine != null && routine.exercises.isNotEmpty() ->
                routine.exercises.sortedBy { it.sortOrder }.map { it.exercise.id }
            session.exercises.isNotEmpty() ->
                session.exercises.sortedBy { it.sortOrder }.map { it.exercise.id }
            else -> emptyList()
        }
        return if (ids.isEmpty()) {
            AuxiliaryPacks.all.firstOrNull { it.title.equals(name, ignoreCase = true) }
        } else {
            AuxiliaryPacks.all.firstOrNull { pack ->
                pack.title.equals(name, ignoreCase = true) &&
                    AuxiliaryRoutineMatch.packExerciseIds(pack) == ids
            }
        }
    }
}

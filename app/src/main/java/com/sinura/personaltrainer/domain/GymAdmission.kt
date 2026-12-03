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
}

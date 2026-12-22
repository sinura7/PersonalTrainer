package com.sinura.personaltrainer.data.local

/**
 * The one authorized database generation (ADR-010).
 *
 * Phase 5 cuts from [TrainerDatabase] (`personal_trainer.db`, v2) to
 * [TemperDatabase] (`temper.db`, v1). After P5.7 this generation is
 * frozen: a second wipe is a defect. Later schema changes migrate
 * `TemperDatabase` with generated artifacts and tests. P6.1 is v1 → v2.
 * P7.1 is v2 → v3 (schedule rules and occurrences). P8.1 is v3 → v4
 * (measurable goals and bodyweight four-tuple). Hold prescriptions are
 * v4 → v5. P-gyms is v7 → v8 (gyms and session gymId). Phase 1 is v8 → v9
 * (micro-routine check-ins, program cycles, capability benchmarks, and
 * sync enrollment / quarantine columns). Not a `TrainerDatabase` v3.
 */
object FoundationGeneration {
    const val NAME = "temper"
    const val DATABASE_FILE = "temper.db"
    const val VERSION = 9
    const val LEGACY_DATABASE_FILE = "personal_trainer.db"

    /**
     * Set true at P5.7. When frozen, [FoundationReset] may delete a leftover
     * legacy file but must not wipe the foundation database.
     */
    const val FROZEN = true
}

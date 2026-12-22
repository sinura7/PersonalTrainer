package com.sinura.personaltrainer.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Temper v1 → v2: bodyweight entries and training blocks leave encoded
 * DataStore strings and become Room tables (P6.1 / FND-019).
 *
 * Additive only. Existing v1 history is untouched. The migration creates
 * empty tables; DataStore → Room import is an app-layer one-shot after
 * open, because a Room [Migration] cannot read DataStore.
 *
 * `fallbackToDestructiveMigration` remains banned. After foundation
 * freeze, this is the only legal way the schema may change.
 */
val MIGRATION_TEMPER_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bodyweight_entries` (" +
                "`epochDay` INTEGER NOT NULL, " +
                "`kg` REAL NOT NULL, " +
                "`recordedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`epochDay`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `training_blocks` (" +
                "`id` TEXT NOT NULL, " +
                "`startEpochDay` INTEGER NOT NULL, " +
                "`weeks` INTEGER NOT NULL, " +
                "`isCurrent` INTEGER NOT NULL, " +
                "`archivedAtMs` INTEGER, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_training_blocks_startEpochDay` " +
                "ON `training_blocks` (`startEpochDay`)",
        )
    }
}

/**
 * Temper v2 → v3: schedule rules, dated occurrences, one missed-work
 * decision, and reminder delivery records (P7.1). Additive empty tables.
 * Slot → rule import is app-layer after open. Recurrence rules are not
 * rewritten here.
 */
val MIGRATION_TEMPER_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `schedule_rules` (" +
                "`id` TEXT NOT NULL, " +
                "`weekday` INTEGER NOT NULL, " +
                "`hour` INTEGER NOT NULL, " +
                "`minute` INTEGER NOT NULL, " +
                "`modality` TEXT NOT NULL, " +
                "`zonePolicy` TEXT NOT NULL, " +
                "`fixedZoneId` TEXT, " +
                "`routineId` TEXT, " +
                "`templateId` TEXT, " +
                "`focusKind` TEXT, " +
                "`reminderOffsetMinutes` INTEGER NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_rules_weekday` " +
                "ON `schedule_rules` (`weekday`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_rules_enabled` " +
                "ON `schedule_rules` (`enabled`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `schedule_occurrences` (" +
                "`id` TEXT NOT NULL, " +
                "`ruleId` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`instantMs` INTEGER NOT NULL, " +
                "`zoneId` TEXT NOT NULL, " +
                "`offsetSeconds` INTEGER NOT NULL, " +
                "`localEpochDay` INTEGER NOT NULL, " +
                "`hour` INTEGER NOT NULL, " +
                "`minute` INTEGER NOT NULL, " +
                "`completedActivityId` TEXT, " +
                "`createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`ruleId`) REFERENCES `schedule_rules`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_occurrences_ruleId` " +
                "ON `schedule_occurrences` (`ruleId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_occurrences_localEpochDay` " +
                "ON `schedule_occurrences` (`localEpochDay`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_schedule_occurrences_ruleId_localEpochDay` " +
                "ON `schedule_occurrences` (`ruleId`, `localEpochDay`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `missed_work_decisions` (" +
                "`weekStartEpochDay` INTEGER NOT NULL, " +
                "`choice` TEXT NOT NULL, " +
                "`decidedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`weekStartEpochDay`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminder_deliveries` (" +
                "`id` TEXT NOT NULL, " +
                "`occurrenceId` TEXT NOT NULL, " +
                "`scheduledAtMs` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`occurrenceId`) REFERENCES `schedule_occurrences`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_deliveries_occurrenceId` " +
                "ON `reminder_deliveries` (`occurrenceId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_deliveries_status` " +
                "ON `reminder_deliveries` (`status`)",
        )
    }
}

/**
 * Temper v3 → v4: measurable goals with captured civil time, and the
 * four-tuple on bodyweight entries (P8.1 / P8.2 / ADR-011). Additive.
 */
val MIGRATION_TEMPER_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `measurable_goals` (" +
                "`id` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`targetValue` REAL NOT NULL, " +
                "`exerciseId` TEXT, " +
                "`exerciseName` TEXT, " +
                "`period` TEXT NOT NULL, " +
                "`instantMs` INTEGER NOT NULL, " +
                "`zoneId` TEXT NOT NULL, " +
                "`offsetSeconds` INTEGER NOT NULL, " +
                "`localEpochDay` INTEGER NOT NULL, " +
                "`paused` INTEGER NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_measurable_goals_kind` " +
                "ON `measurable_goals` (`kind`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_measurable_goals_period` " +
                "ON `measurable_goals` (`period`)",
        )
        db.execSQL(
            "ALTER TABLE `bodyweight_entries` ADD COLUMN `zoneId` TEXT NOT NULL DEFAULT 'UTC'",
        )
        db.execSQL(
            "ALTER TABLE `bodyweight_entries` ADD COLUMN `offsetSeconds` INTEGER NOT NULL DEFAULT 0",
        )
    }
}

/**
 * Temper v4 → v5: hold prescriptions and logged hold duration.
 *
 * Additive nullable columns. Existing rows stay rep-based until the
 * editor writes seconds. `fallbackToDestructiveMigration` remains banned.
 */
val MIGRATION_TEMPER_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `routine_exercises` ADD COLUMN `targetSeconds` INTEGER")
        db.execSQL("ALTER TABLE `routine_exercises` ADD COLUMN `targetSecondsMax` INTEGER")
        db.execSQL("ALTER TABLE `session_exercises` ADD COLUMN `targetSeconds` INTEGER")
        db.execSQL("ALTER TABLE `session_exercises` ADD COLUMN `targetSecondsMax` INTEGER")
        db.execSQL("ALTER TABLE `set_logs` ADD COLUMN `durationSeconds` INTEGER")
    }
}

/**
 * Temper v5 → v6: sync outbox, pull cursors, and sync metadata for Temper Account replication.
 */
val MIGRATION_TEMPER_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_outbox` (
                `id` TEXT NOT NULL,
                `entityType` TEXT NOT NULL,
                `entityId` TEXT NOT NULL,
                `operation` TEXT NOT NULL,
                `payloadJson` TEXT,
                `createdAtMs` INTEGER NOT NULL,
                `attempts` INTEGER NOT NULL,
                `lastError` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_entityType_entityId` ON `sync_outbox` (`entityType`, `entityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_createdAtMs` ON `sync_outbox` (`createdAtMs`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_table_cursors` (
                `tableName` TEXT NOT NULL,
                `lastPulledUpdatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`tableName`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_metadata` (
                `id` INTEGER NOT NULL,
                `lastSuccessAtMs` INTEGER,
                `lastError` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "INSERT OR IGNORE INTO `sync_metadata` (`id`, `lastSuccessAtMs`, `lastError`) VALUES (0, NULL, NULL)",
        )
    }
}

/** Temper v6 → v7: per-row sync timestamps for custom exercises (Packet 2 account sync). */
val MIGRATION_TEMPER_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `exercises` ADD COLUMN `updatedAtMs` INTEGER NOT NULL DEFAULT 0",
        )
    }
}

/** Temper v7 → v8: gyms table, nullable gymId on workout and activity sessions (Packet G1). */
val MIGRATION_TEMPER_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val nowMs = System.currentTimeMillis()
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `gyms` (
              `id` TEXT NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT NOT NULL, `badge` TEXT NOT NULL,
              `sortOrder` INTEGER NOT NULL, `archivedAtMs` INTEGER, `createdAtMs` INTEGER NOT NULL,
              `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_gyms_sortOrder` ON `gyms` (`sortOrder`)")
        db.execSQL("ALTER TABLE `workout_sessions` ADD COLUMN `gymId` TEXT")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_sessions_gymId` ON `workout_sessions` (`gymId`)",
        )
        db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `gymId` TEXT")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_activity_sessions_gymId` ON `activity_sessions` (`gymId`)",
        )
        GymSeed.insertAll(db, nowMs)
    }
}

/**
 * Temper v8 → v9: Phase 1 schema foundation (ADR-035).
 *
 * Additive empty tables for micro-routine check-ins, 12-week program
 * cycles, and Week 1 / Week 12 capability benchmarks. Sync metadata
 * gains the enrolled user id; the outbox gains a quarantine stamp so a
 * poison upload cannot block the queue forever. Existing v8 history is
 * untouched. `fallbackToDestructiveMigration` remains banned.
 */
val MIGRATION_TEMPER_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `micro_routine_checkins` (
                `id` TEXT NOT NULL,
                `localEpochDay` INTEGER NOT NULL,
                `slot` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `completedItemsJson` TEXT NOT NULL,
                `zoneId` TEXT NOT NULL,
                `offsetSeconds` INTEGER NOT NULL,
                `createdAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_micro_routine_checkins_localEpochDay_slot` " +
                "ON `micro_routine_checkins` (`localEpochDay`, `slot`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_micro_routine_checkins_updatedAtMs` " +
                "ON `micro_routine_checkins` (`updatedAtMs`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `program_cycles` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `splitKind` TEXT NOT NULL,
                `startEpochDay` INTEGER NOT NULL,
                `weeks` INTEGER NOT NULL,
                `currentWeek` INTEGER NOT NULL,
                `blockIndex` INTEGER NOT NULL,
                `isDeload` INTEGER NOT NULL,
                `historyScope` TEXT NOT NULL,
                `gymId` TEXT,
                `status` TEXT NOT NULL,
                `createdAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_program_cycles_startEpochDay` " +
                "ON `program_cycles` (`startEpochDay`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_program_cycles_gymId` ON `program_cycles` (`gymId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_program_cycles_updatedAtMs` " +
                "ON `program_cycles` (`updatedAtMs`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `capability_benchmarks` (
                `id` TEXT NOT NULL,
                `cycleId` TEXT NOT NULL,
                `weekKind` TEXT NOT NULL,
                `localEpochDay` INTEGER NOT NULL,
                `squatDepthControl` INTEGER NOT NULL,
                `kneeComfortUnderLoad` INTEGER NOT NULL,
                `lowerBackHoldLoad` INTEGER NOT NULL,
                `singleLegRdlBalance` INTEGER NOT NULL,
                `deadHangSeconds` INTEGER NOT NULL,
                `coreHoldSeconds` INTEGER NOT NULL,
                `rptTopSetKg` REAL NOT NULL,
                `rptTopSetReps` INTEGER NOT NULL,
                `notes` TEXT NOT NULL,
                `createdAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_capability_benchmarks_cycleId_weekKind` " +
                "ON `capability_benchmarks` (`cycleId`, `weekKind`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_capability_benchmarks_updatedAtMs` " +
                "ON `capability_benchmarks` (`updatedAtMs`)",
        )
        db.execSQL("ALTER TABLE `sync_outbox` ADD COLUMN `quarantinedAtMs` INTEGER")
        db.execSQL("ALTER TABLE `sync_metadata` ADD COLUMN `enrolledUserId` TEXT")
    }
}

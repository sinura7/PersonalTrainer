package com.sinura.personaltrainer.data.backup

import com.sinura.personaltrainer.domain.ActivitySource
import com.sinura.personaltrainer.domain.CardioType
import com.sinura.personaltrainer.domain.EquipmentType
import com.sinura.personaltrainer.domain.GoalKind
import com.sinura.personaltrainer.domain.GoalPeriod
import com.sinura.personaltrainer.domain.LoadType
import com.sinura.personaltrainer.domain.SessionFocusKind

/** Counts shown to the user before they agree to overwrite everything. */
data class BackupSummary(
    val exercises: Int,
    val routines: Int,
    val sessions: Int,
    val setLogs: Int,
) {
    val isEmpty: Boolean get() = exercises == 0 && routines == 0 && sessions == 0 && setLogs == 0

    fun describe(): String =
        "$sessions workout${plural(sessions)}, $setLogs set${plural(setLogs)}, " +
            "$exercises exercise${plural(exercises)}, $routines routine${plural(routines)}"

    private fun plural(n: Int) = if (n == 1) "" else "s"
}

sealed interface BackupValidation {
    data class Valid(val summary: BackupSummary) : BackupValidation

    /** [reason] is user-facing copy; it is the only thing the UI ever shows. */
    data class Invalid(val reason: String) : BackupValidation
}

/**
 * Decides whether a decoded backup is safe to write over the phone's training history.
 *
 * This is the last line of defence before an irreversible wipe, and it exists because
 * decoding alone proves almost nothing: Gson builds these data classes through Unsafe, so a
 * missing JSON field lands as `null` inside a non-null Kotlin `String` and a missing number
 * silently becomes `0`. A file can therefore decode "successfully" and still be junk. Every
 * string here is read through nullable helpers on purpose — the declared types are lying.
 *
 * Pure and dependency-free so it can be exhaustively unit-tested on the JVM.
 */
object BackupValidator {
    /** Sanity bound: rules out 0/garbage timestamps without guessing the user's clock. */
    private const val MIN_PLAUSIBLE_EPOCH_MS = 946_684_800_000L // 2000-01-01T00:00:00Z

    private val EQUIPMENT_STORAGE: Set<String> = EquipmentType.entries.map { it.name }.toSet()
    private val LOAD_TYPE_STORAGE: Set<String> = LoadType.entries.map { it.name }.toSet()
    private val GOAL_KIND_STORAGE: Set<String> = GoalKind.entries.map { it.name }.toSet()
    private val GOAL_PERIOD_STORAGE: Set<String> = GoalPeriod.entries.map { it.name }.toSet()
    private val FOCUS_KIND_STORAGE: Set<String> = SessionFocusKind.entries.map { it.name }.toSet()
    private val CARDIO_TYPE_STORAGE: Set<String> = CardioType.entries.map { it.name }.toSet()
    private val ACTIVITY_SOURCE_STORAGE: Set<String> = ActivitySource.entries.map { it.name }.toSet()

    private const val GENERIC_CORRUPT =
        "This backup file is damaged or incomplete, so nothing was changed."

    /**
     * @param localAuthored authored rows currently on the phone. A document with no
     * authored data — including a catalog-only file of built-in exercises — would
     * erase that state, so it is refused unless [allowEmptyDestructiveRestore] is
     * set by a test that is deliberately wiping.
     */
    fun validate(
        document: BackupDocument,
        localAuthored: AuthoredInventory,
        allowEmptyDestructiveRestore: Boolean = false,
    ): BackupValidation = try {
        validateChecked(document, localAuthored, allowEmptyDestructiveRestore)
    } catch (_: NullPointerException) {
        // Gson constructs these DTOs reflectively, so a hand-edited file can
        // leave a non-null field null; any such read below is corruption.
        BackupValidation.Invalid(GENERIC_CORRUPT)
    }

    private fun validateChecked(
        document: BackupDocument,
        localAuthored: AuthoredInventory,
        allowEmptyDestructiveRestore: Boolean,
    ): BackupValidation {
        identityProblem(document)?.let { return BackupValidation.Invalid(it) }

        val exerciseIds = HashSet<String>(document.exercises.size)
        document.exercises.forEach { exercise ->
            if (isBlank(exercise.id) || isBlank(exercise.name)) {
                return invalid("an exercise is missing its name or id")
            }
            if (!exerciseIds.add(exercise.id)) {
                return invalid("two exercises share the id \"${exercise.id}\"")
            }
            // Normalization in decode() should have filled both, so a null here means the
            // document did not come through decode() — refuse rather than silently default,
            // because silently defaulting is how a corrupt file passes as a good one.
            if (exercise.equipment !in EQUIPMENT_STORAGE) {
                return invalid("an exercise has an unknown equipment type")
            }
            if (exercise.loadType !in LOAD_TYPE_STORAGE) {
                return invalid("an exercise has an unknown load type")
            }
        }

        val routineIds = HashSet<String>(document.routines.size)
        document.routines.forEach { routine ->
            if (isBlank(routine.id) || isBlank(routine.name)) {
                return invalid("a routine is missing its name or id")
            }
            if (!routineIds.add(routine.id)) {
                return invalid("two routines share the id \"${routine.id}\"")
            }
        }

        val sessionIds = HashSet<String>(document.sessions.size)
        document.sessions.forEach { session ->
            if (isBlank(session.id)) return invalid("a workout is missing its id")
            if (!sessionIds.add(session.id)) {
                return invalid("two workouts share the id \"${session.id}\"")
            }
            if (session.startedAt < MIN_PLAUSIBLE_EPOCH_MS) {
                return invalid("a workout has an impossible start time")
            }
            val finishedAt = session.finishedAt
            if (finishedAt != null && finishedAt < session.startedAt) {
                return invalid("a workout finishes before it starts")
            }
            if (session.durationMinutes < 0) return invalid("a workout has a negative duration")
            // routineId is nullable by design (the routine may have been deleted since), but a
            // non-null one must resolve or history would restore pointing at nothing.
            val routineId = session.routineId
            if (routineId != null && routineId !in routineIds) {
                return invalid("a workout references a routine that is not in this file")
            }
        }

        val ids = HashSet<String>()
        document.routineExercises.forEach { line ->
            if (isBlank(line.id)) return invalid("a routine entry is missing its id")
            if (!ids.add("re:${line.id}")) {
                return invalid("two routine entries share the id \"${line.id}\"")
            }
            if (line.routineId !in routineIds) {
                return invalid("a routine entry belongs to a routine that is not in this file")
            }
            if (line.exerciseId !in exerciseIds) {
                return invalid("a routine entry uses an exercise that is not in this file")
            }
            if (line.targetSets < 0 || line.restSeconds < 0) {
                return invalid("a routine entry has negative targets")
            }
            val holdSeconds = line.targetSeconds
            if (holdSeconds != null) {
                if (holdSeconds < 1) {
                    return invalid("a routine entry has an impossible hold")
                }
            } else if (line.targetReps < 1) {
                return invalid("a routine entry targets fewer than one rep")
            }
            if (!isPlausibleWeight(line.targetWeightKg)) {
                return invalid("a routine entry has an impossible target weight")
            }
        }

        document.sessionExercises.forEach { line ->
            if (isBlank(line.id)) return invalid("a workout entry is missing its id")
            if (!ids.add("se:${line.id}")) {
                return invalid("two workout entries share the id \"${line.id}\"")
            }
            if (line.sessionId !in sessionIds) {
                return invalid("a workout entry belongs to a workout that is not in this file")
            }
            if (line.exerciseId !in exerciseIds) {
                return invalid("a workout entry uses an exercise that is not in this file")
            }
            if (line.targetSets < 0 || line.restSeconds < 0) {
                return invalid("a workout entry has negative targets")
            }
            val holdSeconds = line.targetSeconds
            if (holdSeconds != null) {
                if (holdSeconds < 1) {
                    return invalid("a workout entry has an impossible hold")
                }
            } else if (line.targetReps < 1) {
                return invalid("a workout entry targets fewer than one rep")
            }
            if (!isPlausibleWeight(line.targetWeightKg)) {
                return invalid("a workout entry has an impossible target weight")
            }
        }

        document.setLogs.forEach { set ->
            if (isBlank(set.id)) return invalid("a logged set is missing its id")
            if (!ids.add("sl:${set.id}")) {
                return invalid("two logged sets share the id \"${set.id}\"")
            }
            if (set.sessionId !in sessionIds) {
                return invalid("a logged set belongs to a workout that is not in this file")
            }
            if (set.exerciseId !in exerciseIds) {
                return invalid("a logged set uses an exercise that is not in this file")
            }
            if (set.setNumber < 1) return invalid("a logged set has an invalid set number")
            val held = set.durationSeconds
            if (held != null) {
                if (held < 1) return invalid("a logged set has an impossible hold")
            } else if (set.reps < 1) {
                return invalid("a logged set has fewer than one rep")
            }
            if (!isPlausibleWeight(set.weightKg) || set.weightKg < 0.0) {
                return invalid("a logged set has an impossible weight")
            }
            val rpe = set.rpe
            if (rpe != null && rpe !in 1..10) return invalid("a logged set has an RPE outside 1–10")
            if (set.completedAt < MIN_PLAUSIBLE_EPOCH_MS) {
                return invalid("a logged set has an impossible timestamp")
            }
        }

        val creditPairs = HashSet<String>(document.exerciseMuscles.size)
        document.exerciseMuscles.forEach { credit ->
            if (isBlank(credit.muscleKey)) {
                return invalid("a muscle credit is missing its muscle")
            }
            if (credit.exerciseId !in exerciseIds) {
                return invalid("a muscle credit belongs to an exercise that is not in this file")
            }
            if (!creditPairs.add("${credit.exerciseId}|${credit.muscleKey}")) {
                return invalid("an exercise credits the same muscle twice")
            }
            val weight = credit.weight
            if (weight.isNaN() || weight.isInfinite() || weight <= 0.0 || weight > 1.0) {
                return invalid("a muscle credit has a weight outside 0–1")
            }
        }

        val slotIds = HashSet<String>(document.scheduleSlots.size)
        document.scheduleSlots.forEach { slot ->
            if (isBlank(slot.id)) return invalid("a schedule slot is missing its id")
            if (!slotIds.add(slot.id)) {
                return invalid("two schedule slots share the id \"${slot.id}\"")
            }
            if (slot.position < 0) return invalid("a schedule slot has a negative position")
            val anchorDay = slot.anchorDay
            if (anchorDay != null && anchorDay !in 0..6) {
                return invalid("a schedule slot anchors to a day that does not exist")
            }
            val routineId = slot.routineId
            if (routineId != null && routineId !in routineIds) {
                return invalid("a schedule slot points at a routine that is not in this file")
            }
            // An unknown focus decodes fine but is dropped by ScheduleSlotEntity.toDomain() at
            // read time (it matches SessionFocusKind by exact name), so a "successful" restore
            // would silently lose the pin later. Fail loudly here against the real enum names.
            val focusKind = slot.focusKind
            if (!isBlank(focusKind) && focusKind !in FOCUS_KIND_STORAGE) {
                return invalid("a schedule slot has an unknown focus")
            }
            // The pin API requires exactly one of routineId/focusKind (XOR; see
            // ScheduleRepository.pin). A slot that sets both is a state the model has no meaning
            // for, and a slot that sets neither is not "rest" — rest is the absence of a slot.
            // Either can only be corruption.
            if (routineId != null && !isBlank(focusKind)) {
                return invalid("a schedule slot is both a routine and a focus")
            }
            if (routineId == null && isBlank(focusKind)) {
                return invalid("a schedule slot has neither a routine nor a focus")
            }
            if (slot.createdAt < MIN_PLAUSIBLE_EPOCH_MS || slot.updatedAt < MIN_PLAUSIBLE_EPOCH_MS) {
                return invalid("a schedule slot has an impossible timestamp")
            }
        }

        val ruleIds = HashSet<String>(document.scheduleRules.size)
        document.scheduleRules.forEach { rule ->
            if (isBlank(rule.id)) return invalid("a schedule rule is missing its id")
            if (!ruleIds.add(rule.id)) {
                return invalid("two schedule rules share the id \"${rule.id}\"")
            }
            if (rule.weekday !in 1..7) return invalid("a schedule rule has a weekday that does not exist")
            if (rule.hour !in 0..23 || rule.minute !in 0..59) {
                return invalid("a schedule rule has an impossible time")
            }
        }
        val occurrenceIds = HashSet<String>(document.scheduleOccurrences.size)
        document.scheduleOccurrences.forEach { occurrence ->
            if (isBlank(occurrence.id)) return invalid("a schedule occurrence is missing its id")
            if (!occurrenceIds.add(occurrence.id)) {
                return invalid("two schedule occurrences share the id \"${occurrence.id}\"")
            }
            if (occurrence.ruleId !in ruleIds) {
                return invalid("a schedule occurrence points at a rule that is not in this file")
            }
            if (occurrence.hour !in 0..23 || occurrence.minute !in 0..59) {
                return invalid("a schedule occurrence has an impossible time")
            }
        }
        document.reminderDeliveries.forEach { delivery ->
            if (isBlank(delivery.id)) return invalid("a reminder delivery is missing its id")
            if (delivery.occurrenceId !in occurrenceIds) {
                return invalid("a reminder delivery points at an occurrence that is not in this file")
            }
        }

        val activityIds = HashSet<String>(document.activities.size)
        val activityBlockIds = HashSet<String>()
        val activitySetIds = HashSet<String>()
        val activityIntervalIds = HashSet<String>()
        document.activities.forEach { activity ->
            if (isBlank(activity.id)) return invalid("an activity is missing its id")
            if (!activityIds.add(activity.id)) {
                return invalid("two activities share the id \"${activity.id}\"")
            }
            if (activity.status !in setOf("ACTIVE", "COMPLETED")) {
                return invalid("an activity has an unknown status")
            }
            if (activity.origin !in setOf("LIVE", "BACKDATED", "IMPORTED")) {
                return invalid("an activity has an unknown origin")
            }
            if (activity.source !in ACTIVITY_SOURCE_STORAGE) {
                return invalid("an activity has an unknown source")
            }
            if (isBlank(activity.performedStart.zoneId)) {
                return invalid("an activity is missing its time zone")
            }
            if (activity.blocks.isEmpty()) {
                return invalid("an activity has no blocks")
            }
            activity.blocks.forEach { block ->
                if (isBlank(block.id)) return invalid("an activity block is missing its id")
                if (!activityBlockIds.add(block.id)) {
                    return invalid("two activity blocks share the id \"${block.id}\"")
                }
                block.loadType?.let {
                    if (it !in LOAD_TYPE_STORAGE) return invalid("an activity block has an unknown load type")
                }
                block.equipment?.let {
                    if (it !in EQUIPMENT_STORAGE) return invalid("an activity block has unknown equipment")
                }
                block.cardioType?.let {
                    if (it !in CARDIO_TYPE_STORAGE) return invalid("an activity block has an unknown cardio type")
                }
                if (block.kind == "STRENGTH") {
                    if (isBlank(block.exerciseName) && isBlank(block.exerciseId)) {
                        return invalid("a strength block is missing its exercise")
                    }
                    block.sets.forEach { set ->
                        if (isBlank(set.id)) return invalid("a strength set is missing its id")
                        if (!activitySetIds.add(set.id)) {
                            return invalid("two strength sets share the id \"${set.id}\"")
                        }
                        if (set.setNumber < 1) return invalid("a strength set has an invalid set number")
                        if (set.reps < 0) return invalid("a strength set has negative reps")
                    }
                } else if (block.kind == "CARDIO") {
                    if ((block.elapsedSeconds ?: 0L) < 0L) {
                        return invalid("a cardio block has a negative duration")
                    }
                    if (block.sets.isNotEmpty()) {
                        return invalid("a cardio block carries strength sets")
                    }
                    block.intervals.forEach { interval ->
                        if (isBlank(interval.id)) return invalid("a cardio interval is missing its id")
                        if (!activityIntervalIds.add(interval.id)) {
                            return invalid("two cardio intervals share the id \"${interval.id}\"")
                        }
                    }
                } else {
                    return invalid("an activity block has an unknown kind")
                }
            }
        }

        val goalIds = HashSet<String>(document.measurableGoals.size)
        document.measurableGoals.forEach { goal ->
            if (isBlank(goal.id)) return invalid("a goal is missing its id")
            if (!goalIds.add(goal.id)) {
                return invalid("two goals share the id \"${goal.id}\"")
            }
            if (goal.kind !in GOAL_KIND_STORAGE) {
                return invalid("a goal has an unknown kind")
            }
            if (goal.period !in GOAL_PERIOD_STORAGE) {
                return invalid("a goal has an unknown period")
            }
            if (goal.targetValue.isNaN() || goal.targetValue.isInfinite() || goal.targetValue <= 0.0) {
                return invalid("a goal has an invalid target")
            }
            if (isBlank(goal.zoneId)) return invalid("a goal is missing its time zone")
            if (goal.instantMs < MIN_PLAUSIBLE_EPOCH_MS) {
                return invalid("a goal has an implausible timestamp")
            }
        }

        if (document.version >= 7) {
            document.microRoutineCheckins.forEach { row ->
                if (isBlank(row.id)) return invalid("a micro-routine check-in is missing its id")
                if (row.slot != "MORNING" && row.slot != "EVENING") {
                    return invalid("a micro-routine check-in has an unknown slot")
                }
            }
            val cycleIds = document.programCycles.mapTo(HashSet()) { it.id }
            document.programCycles.forEach { cycle ->
                if (isBlank(cycle.id)) return invalid("a program cycle is missing its id")
                if (cycle.weeks != 12) return invalid("a program cycle is not twelve weeks")
            }
            document.capabilityBenchmarks.forEach { row ->
                if (isBlank(row.id)) return invalid("a capability check is missing its id")
                if (row.cycleId !in cycleIds) {
                    return invalid("a capability check names a cycle this backup does not contain")
                }
                if (row.weekKind != "BASELINE" && row.weekKind != "WEEK_12") {
                    return invalid("a capability check has an unknown week")
                }
            }
        }

        if (document.version >= 6) {
            if (document.gyms.isEmpty()) {
                return invalid("a v6 backup must include at least one gym")
            }
            val gymIds = document.gyms.mapTo(HashSet()) { it.id }
            document.sessions.forEach { session ->
                val gymId = session.gymId
                if (gymId != null && gymId !in gymIds) {
                    return invalid("This backup names a gym it does not contain.")
                }
            }
            document.activities.forEach { activity ->
                val gymId = activity.gymId
                if (gymId != null && gymId !in gymIds) {
                    return invalid("This backup names a gym it does not contain.")
                }
            }
        }

        val summary = BackupSummary(
            exercises = document.exercises.size,
            routines = document.routines.size,
            sessions = document.sessions.size,
            setLogs = document.setLogs.size,
        )
        val incoming = AuthoredInventory.fromDocument(document)

        if (incoming.isEmpty && !localAuthored.isEmpty && !allowEmptyDestructiveRestore) {
            return BackupValidation.Invalid(AuthoredInventory.EMPTY_INCOMING_REFUSED)
        }

        return BackupValidation.Valid(summary)
    }

    /** Compatibility for callers that only know whether the phone has authored data. */
    fun validate(
        document: BackupDocument,
        localHasData: Boolean,
        allowEmptyDestructiveRestore: Boolean = false,
    ): BackupValidation = validate(
        document = document,
        localAuthored = if (localHasData) AuthoredInventory.PRESENT else AuthoredInventory.EMPTY,
        allowEmptyDestructiveRestore = allowEmptyDestructiveRestore,
    )

    private fun identityProblem(document: BackupDocument): String? {
        if (document.version < 1) return "This backup file is missing a valid version."
        if (document.version > BackupJson.CURRENT_VERSION) {
            return "This backup was made with a newer app version and can’t be opened here."
        }
        val app = document.app
        if (!isBlank(app) && app != BackupJson.APP_ID) {
            return "This file is not a Personal Trainer backup."
        }
        return null
    }

    private fun invalid(detail: String) = BackupValidation.Invalid("$GENERIC_CORRUPT ($detail)")

    /** Gson can leave `null` in a non-null String, so every read goes through here. */
    private fun isBlank(value: String?): Boolean = value.isNullOrBlank()

    private fun isPlausibleWeight(value: Double?): Boolean {
        if (value == null) return true
        return !value.isNaN() && !value.isInfinite() && value >= 0.0 && value < 10_000.0
    }
}

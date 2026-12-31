package com.sinura.personaltrainer.domain

/**
 * Allen's locked-in 12-week Kinobody alternating A/B preset.
 *
 * Standalone seed data: later Plan and Today packets read this object.
 * Working weights stay null so every lift starts from the user's
 * per-gym or shared history. Gym ids match [GymSeed] fixed ids; the
 * Cotrelle display name stays Anytime Fitness Cotrelle.
 */
object KinobodyLongTermPlanSeed {
    const val ID = "kinobody-ab-12"
    const val NAME = "Kinobody 12-Week Alternating A/B"
    const val SPLIT_KIND = "KINOBODY_AB"
    const val WEEKS = ProgramCycleWeeks.LENGTH

    const val PRIMARY_GYM_ID = "gym-af-contrelle"
    const val PRIMARY_GYM_NAME = "Anytime Fitness Cotrelle"
    const val HOME_GYM_ID = "gym-home"
    const val HOME_GYM_NAME = "Home workout"
    const val WORK_GYM_ID = "gym-work"
    const val WORK_GYM_NAME = "Work gym"

    val ANYTIME_GYM_IDS: List<String> = listOf(
        "gym-af-contrelle",
        "gym-af-major-mackenzie",
        "gym-af-weston",
    )

    val ANYTIME_GYM_NAMES: List<String> = listOf(
        "Anytime Fitness Cotrelle",
        "Anytime Fitness Major Mackenzie",
        "Anytime Fitness Weston",
    )

    enum class LiftDay { A, B }

    enum class WeekKind { LOADING, DELOAD }

    data class RptSet(
        val repsMin: Int,
        val repsMax: Int,
    )

    data class LiftSpec(
        val exerciseId: String,
        val gymAlternateIds: List<String> = emptyList(),
        val homeSwapId: String? = null,
        val sets: Int,
        val repsMin: Int? = null,
        val repsMax: Int? = null,
        val rpt: List<RptSet> = emptyList(),
        val holdSecondsMin: Int? = null,
        val holdSecondsMax: Int? = null,
        val restSeconds: Int,
        val eccentricSeconds: Int? = null,
        val pairWithExerciseId: String? = null,
        val notes: String,
        /** Always null: history, never a hardcoded working weight. */
        val targetWeightKg: Double? = null,
    )

    data class CardioSpec(
        val title: String,
        val minutesMin: Int,
        val minutesMax: Int,
        val gymId: String,
        val notes: String,
    )

    data class MicroItem(
        val id: String,
        val exerciseId: String,
        val seconds: Int? = null,
        val reps: Int? = null,
        val label: String,
        val perSide: Boolean = false,
        val equipmentNote: String? = null,
    ) {
        val totalSeconds: Int
            get() {
                val sides = if (perSide) 2 else 1
                seconds?.let { return it * sides }
                val count = reps ?: return 0
                return count * MicroRoutineCatalog.SECONDS_PER_SLOW_REP * sides
            }
    }

    data class MicroRoutine(
        val slot: MicroRoutineSlot,
        val title: String,
        val targetMinutes: Int,
        val items: List<MicroItem>,
    )

    data class BlockSpec(
        val index: Int,
        val weeks: IntRange,
        val title: String,
        val focus: String,
        val deloadWeek: Int,
    )

    data class CapabilityMetric(
        val key: String,
        val label: String,
        val unit: String,
    )

    data class PlannedDay(
        val week: Int,
        val weekday: Weekday,
        val blockIndex: Int,
        val weekKind: WeekKind,
        val lift: LiftDay?,
        val lifts: List<LiftSpec>,
        val lunchCardio: CardioSpec?,
        val intensiveCardio: CardioSpec?,
        val saturdayCardio: CardioSpec?,
        val eveningFree: Boolean,
        val morningMicro: MicroRoutine,
        val eveningMicro: MicroRoutine,
        val plannedGymId: String?,
    )

    val BLOCKS: List<BlockSpec> = listOf(
        BlockSpec(
            index = 1,
            weeks = 1..4,
            title = "Block 1",
            focus = "Tendon prep and control",
            deloadWeek = 4,
        ),
        BlockSpec(
            index = 2,
            weeks = 5..8,
            title = "Block 2",
            focus = "Loaded range and stability",
            deloadWeek = 8,
        ),
        BlockSpec(
            index = 3,
            weeks = 9..12,
            title = "Block 3",
            focus = "Full-depth strength and integration",
            deloadWeek = 12,
        ),
    )

    val CAPABILITY_BENCHMARK: List<CapabilityMetric> = listOf(
        CapabilityMetric("squatDepthControl", "Squat depth and control", "score"),
        CapabilityMetric("kneeComfortUnderLoad", "Knee comfort under load", "score"),
        CapabilityMetric("lowerBackHoldLoad", "Lower-back hold and load", "score"),
        CapabilityMetric("singleLegRdlBalance", "Single-leg RDL balance", "score"),
        CapabilityMetric("deadHangSeconds", "Dead hang", "seconds"),
        CapabilityMetric("coreHoldSeconds", "Core holds", "seconds"),
        CapabilityMetric("rptTopSet", "RPT top-set strength", "kg and reps"),
    )

    val SATURDAY_ZONE_2 = CardioSpec(
        title = "Saturday Zone 2",
        minutesMin = 40,
        minutesMax = 40,
        gymId = PRIMARY_GYM_ID,
        notes = "40 min Zone 2 on bike, incline walk, or elliptical. Talk test: can speak in full sentences.",
    )

    val MORNING_MICRO = microRoutine(
        slot = MicroRoutineSlot.MORNING,
        name = "Morning",
        items = listOf(
            MicroItem(id = "morning-joint-circles", exerciseId = "ex-joint-circles", seconds = 60, label = "Joint Circles"),
            MicroItem(id = "morning-ankle-rocks", exerciseId = "ex-ankle-rocks", seconds = 60, label = "Ankle Rocks"),
            MicroItem(id = "morning-90-90", exerciseId = "ex-90-90-hips", seconds = 60, label = "90/90 Hip Switches"),
            MicroItem(
                id = "morning-couch",
                exerciseId = "ex-couch-stretch",
                seconds = 45,
                label = "Couch Stretch with pelvic tuck",
                perSide = true,
            ),
            MicroItem(id = "morning-dead-bug", exerciseId = "ex-dead-bug", seconds = 60, label = "Dead Bug"),
            MicroItem(
                id = "morning-hip-flexion",
                exerciseId = "ex-banded-standing-hip-flexion",
                reps = 10,
                label = "Banded Standing Hip Flexion",
                perSide = true,
                equipmentNote = "Mini band",
            ),
        ),
    )

    val EVENING_MICRO = microRoutine(
        slot = MicroRoutineSlot.EVENING,
        name = "Evening",
        items = listOf(
            MicroItem(
                id = "evening-couch",
                exerciseId = "ex-couch-stretch",
                seconds = 30,
                label = "Couch Stretch with pelvic tuck",
                perSide = true,
            ),
            MicroItem(
                id = "evening-dead-hang",
                exerciseId = "ex-dead-hang",
                seconds = 30,
                label = "Dead Hang",
                equipmentNote = "Pull-up bar",
            ),
            MicroItem(
                id = "evening-tibialis",
                exerciseId = "ex-slant-board-tibialis-raise",
                seconds = 45,
                label = "Slant-Board Tibialis Raise",
                equipmentNote = "Slant board",
            ),
            MicroItem(
                id = "evening-copenhagen",
                exerciseId = "ex-copenhagen-plank-short-lever",
                seconds = 20,
                label = "Copenhagen Plank Short-Lever",
                perSide = true,
                equipmentNote = "Bench",
            ),
            MicroItem(
                id = "evening-side-plank",
                exerciseId = "ex-side-plank",
                seconds = 20,
                label = "Side Plank",
                perSide = true,
            ),
            MicroItem(
                id = "evening-calf",
                exerciseId = "ex-calf-stretch",
                seconds = 30,
                label = "Calf Stretch",
                perSide = true,
            ),
            MicroItem(
                id = "evening-hamstring",
                exerciseId = "ex-hamstring-stretch",
                seconds = 30,
                label = "Hamstring Stretch",
                perSide = true,
            ),
        ),
    )

    val WORKOUT_A: List<LiftSpec> = listOf(
        LiftSpec(
            exerciseId = "ex-incline-bench-press",
            sets = 3,
            rpt = listOf(RptSet(4, 6), RptSet(6, 8), RptSet(8, 10)),
            restSeconds = 180,
            notes = "Incline press, reverse pyramid",
        ),
        LiftSpec(
            exerciseId = "ex-overhead-press",
            sets = 3,
            rpt = listOf(RptSet(6, 8), RptSet(8, 10), RptSet(10, 12)),
            restSeconds = 180,
            notes = "Standing overhead press, reverse pyramid",
        ),
        LiftSpec(
            exerciseId = "ex-dip",
            gymAlternateIds = listOf("ex-machine-chest-press"),
            sets = 3,
            repsMin = 8,
            repsMax = 10,
            restSeconds = 120,
            notes = "Weighted dips or machine chest press",
        ),
        LiftSpec(
            exerciseId = "ex-lateral-raise",
            sets = 3,
            repsMin = 12,
            repsMax = 15,
            restSeconds = 75,
            notes = "Lateral raises",
        ),
        LiftSpec(
            exerciseId = "ex-tricep-pushdown",
            gymAlternateIds = listOf("ex-overhead-cable-triceps-extension"),
            sets = 3,
            repsMin = 10,
            repsMax = 12,
            restSeconds = 75,
            notes = "Tricep pushdown or overhead extension",
        ),
        LiftSpec(
            exerciseId = "ex-suitcase-carry",
            gymAlternateIds = listOf("ex-cable-pallof-press", "ex-banded-pallof-press"),
            homeSwapId = "ex-banded-pallof-press",
            sets = 3,
            repsMin = 8,
            repsMax = 12,
            restSeconds = 60,
            pairWithExerciseId = "ex-dead-hang",
            notes = "Suitcase carry or Pallof press, paired with dead hang",
        ),
        LiftSpec(
            exerciseId = "ex-dead-hang",
            sets = 2,
            holdSecondsMin = 20,
            holdSecondsMax = 40,
            restSeconds = 60,
            notes = "Dead hang finisher, timed hold",
        ),
    )

    val WORKOUT_B: List<LiftSpec> = listOf(
        LiftSpec(
            exerciseId = "ex-chin-up",
            sets = 3,
            rpt = listOf(RptSet(4, 6), RptSet(6, 8), RptSet(8, 10)),
            restSeconds = 180,
            notes = "Weighted chin-ups, reverse pyramid",
        ),
        LiftSpec(
            exerciseId = "ex-single-leg-romanian-deadlift",
            gymAlternateIds = listOf("ex-romanian-deadlift"),
            sets = 3,
            rpt = listOf(RptSet(6, 8), RptSet(8, 10), RptSet(10, 12)),
            restSeconds = 150,
            notes = "Single-leg dumbbell RDL or RDL, reverse pyramid",
        ),
        LiftSpec(
            exerciseId = "ex-seated-cable-row",
            gymAlternateIds = listOf("ex-chest-supported-dumbbell-row"),
            sets = 3,
            repsMin = 8,
            repsMax = 10,
            restSeconds = 120,
            notes = "Seated cable row or chest-supported row",
        ),
        LiftSpec(
            exerciseId = "ex-back-extension",
            homeSwapId = "ex-hyper-pro-45-degree-back-extension",
            sets = 3,
            repsMin = 8,
            repsMax = 12,
            restSeconds = 75,
            pairWithExerciseId = "ex-heel-elevated-atg-split-squat",
            notes = "45-degree hyperextension bench, home swap Hyper Pro back extension",
        ),
        LiftSpec(
            exerciseId = "ex-heel-elevated-atg-split-squat",
            homeSwapId = "ex-slant-board-atg-split-squat",
            sets = 3,
            repsMin = 8,
            repsMax = 10,
            restSeconds = 75,
            notes = "Heel-elevated ATG split squat, home swap slant board",
        ),
        LiftSpec(
            exerciseId = "ex-seated-leg-curl",
            gymAlternateIds = listOf("ex-leg-extension"),
            homeSwapId = "ex-hyper-pro-hamstring-curl",
            sets = 3,
            repsMin = 8,
            repsMax = 12,
            restSeconds = 75,
            eccentricSeconds = 3,
            pairWithExerciseId = "ex-heel-elevated-soleus-raise",
            notes = "Slow 3 second eccentric machine leg curl or extension, home swap Hyper Pro leg developer",
        ),
        LiftSpec(
            exerciseId = "ex-leg-extension",
            homeSwapId = "ex-hyper-pro-leg-extension",
            sets = 3,
            repsMin = 8,
            repsMax = 12,
            restSeconds = 75,
            eccentricSeconds = 3,
            notes = "Slow 3 second eccentric leg extension, home swap Hyper Pro leg extension",
        ),
        LiftSpec(
            exerciseId = "ex-heel-elevated-soleus-raise",
            homeSwapId = "ex-slant-board-soleus-raise",
            gymAlternateIds = listOf("ex-heel-elevated-tibialis-raise"),
            sets = 3,
            repsMin = 10,
            repsMax = 15,
            restSeconds = 60,
            notes = "Heel-elevated soleus raise, home swap slant-board soleus raise",
        ),
        LiftSpec(
            exerciseId = "ex-heel-elevated-tibialis-raise",
            homeSwapId = "ex-slant-board-tibialis-raise",
            sets = 2,
            repsMin = 10,
            repsMax = 15,
            restSeconds = 45,
            notes = "Heel-elevated tibialis raise, home swap slant-board tibialis raise",
        ),
        LiftSpec(
            exerciseId = "ex-incline-dumbbell-curl",
            gymAlternateIds = listOf("ex-cable-curl"),
            sets = 3,
            repsMin = 8,
            repsMax = 12,
            restSeconds = 75,
            pairWithExerciseId = "ex-copenhagen-plank-short-lever",
            notes = "Incline or cable curl, paired with Copenhagen plank",
        ),
        LiftSpec(
            exerciseId = "ex-copenhagen-plank-short-lever",
            gymAlternateIds = listOf("ex-copenhagen-plank-full-lever"),
            sets = 2,
            holdSecondsMin = 15,
            holdSecondsMax = 30,
            restSeconds = 45,
            notes = "Copenhagen plank, short-lever then full-lever as the block allows",
        ),
    )

    fun lifts(day: LiftDay): List<LiftSpec> = when (day) {
        LiftDay.A -> WORKOUT_A
        LiftDay.B -> WORKOUT_B
    }

    fun specMatching(exerciseId: String): LiftSpec? =
        (WORKOUT_A + WORKOUT_B).firstOrNull { spec ->
            spec.exerciseId == exerciseId ||
                spec.homeSwapId == exerciseId ||
                exerciseId in spec.gymAlternateIds
        }

    fun targetReps(spec: LiftSpec): Int =
        spec.rpt.firstOrNull()?.repsMax
            ?: spec.repsMax
            ?: spec.repsMin
            ?: 8

    fun liftOn(week: Int, weekday: Weekday): LiftDay? {
        require(week in 1..WEEKS) { "week must be 1..$WEEKS, was $week" }
        if (weekday != Weekday.MONDAY && weekday != Weekday.WEDNESDAY && weekday != Weekday.FRIDAY) {
            return null
        }
        val oddWeek = week % 2 == 1
        return when (weekday) {
            Weekday.MONDAY -> if (oddWeek) LiftDay.A else LiftDay.B
            Weekday.WEDNESDAY -> if (oddWeek) LiftDay.B else LiftDay.A
            Weekday.FRIDAY -> if (oddWeek) LiftDay.A else LiftDay.B
            else -> null
        }
    }

    fun weekKind(week: Int): WeekKind =
        if (ProgramCycleWeeks.isDeload(week)) WeekKind.DELOAD else WeekKind.LOADING

    fun blockFor(week: Int): BlockSpec = BLOCKS.first { week in it.weeks }

    fun days(): List<PlannedDay> = (1..WEEKS).flatMap { week ->
        Weekday.entries.map { weekday -> day(week, weekday) }
    }

    fun day(week: Int, weekday: Weekday): PlannedDay {
        val lift = liftOn(week, weekday)
        val kind = weekKind(week)
        val deload = kind == WeekKind.DELOAD
        val prescribed = lift?.let { lifts(it).map { spec -> if (deload) spec.asDeload() else spec } }
            .orEmpty()
        return PlannedDay(
            week = week,
            weekday = weekday,
            blockIndex = ProgramCycleWeeks.blockIndex(week),
            weekKind = kind,
            lift = lift,
            lifts = prescribed,
            lunchCardio = null,
            intensiveCardio = null,
            saturdayCardio = if (weekday == Weekday.SATURDAY) SATURDAY_ZONE_2 else null,
            eveningFree = weekday == Weekday.TUESDAY || weekday == Weekday.THURSDAY,
            morningMicro = MORNING_MICRO,
            eveningMicro = EVENING_MICRO,
            plannedGymId = when {
                lift != null -> PRIMARY_GYM_ID
                weekday == Weekday.SATURDAY -> PRIMARY_GYM_ID
                else -> WORK_GYM_ID
            },
        )
    }

    fun referencedExerciseIds(): Set<String> = buildSet {
        (WORKOUT_A + WORKOUT_B).forEach { spec ->
            add(spec.exerciseId)
            addAll(spec.gymAlternateIds)
            spec.homeSwapId?.let(::add)
            spec.pairWithExerciseId?.let(::add)
        }
        MORNING_MICRO.items.forEach { add(it.exerciseId) }
        EVENING_MICRO.items.forEach { add(it.exerciseId) }
        add("ex-hyper-pro-45-degree-back-extension-hold")
        add("ex-hyper-pro-reverse-hyper")
        add("ex-hyper-pro-ql-side-bend")
        add("ex-slant-board-patrick-step-up")
        add("ex-hyper-pro-leg-extension")
        add("ex-hyper-pro-hamstring-curl")
    }

    fun userFacingStrings(): List<String> = buildList {
        add(NAME)
        add(PRIMARY_GYM_NAME)
        add(HOME_GYM_NAME)
        add(WORK_GYM_NAME)
        addAll(ANYTIME_GYM_NAMES)
        BLOCKS.forEach {
            add(it.title)
            add(it.focus)
        }
        CAPABILITY_BENCHMARK.forEach {
            add(it.label)
            add(it.unit)
        }
        add(SATURDAY_ZONE_2.title)
        add(SATURDAY_ZONE_2.notes)
        add(MORNING_MICRO.title)
        MORNING_MICRO.items.forEach { add(it.label) }
        add(EVENING_MICRO.title)
        EVENING_MICRO.items.forEach { add(it.label) }
        (WORKOUT_A + WORKOUT_B).forEach { add(it.notes) }
        add("Home is the quick-session and longevity hub")
        add("Work is backup")
        add("Tuesday and Thursday evenings stay free of lifting")
        add("Sunday is rest apart from the two micro routines and an optional easy walk")
        add("Week 12 capability benchmark")
    }

    private fun microRoutine(
        slot: MicroRoutineSlot,
        name: String,
        items: List<MicroItem>,
    ): MicroRoutine {
        val minutes = MicroRoutineCatalog.estimatedMinutes(
            items.map { item ->
                MicroRoutineItem(
                    id = item.exerciseId,
                    name = item.label,
                    kind = MicroRoutineItemKind.HOLD,
                    seconds = item.seconds,
                    reps = item.reps,
                    imageKey = item.exerciseId.replace('-', '_'),
                    perSide = item.perSide,
                    equipmentNote = item.equipmentNote,
                )
            },
        )
        return MicroRoutine(
            slot = slot,
            title = "$name ${minutes}-min micro-routine",
            targetMinutes = minutes,
            items = items,
        )
    }

    private fun LiftSpec.asDeload(): LiftSpec = copy(
        sets = if (rpt.isNotEmpty()) sets else (sets - 1).coerceAtLeast(1),
        notes = "$notes. Deload week: keep the same lifts and hold the load",
        targetWeightKg = null,
    )
}

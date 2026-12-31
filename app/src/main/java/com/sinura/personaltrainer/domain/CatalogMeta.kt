package com.sinura.personaltrainer.domain

/**
 * Catalog metadata that is deliberately NOT in the database.
 *
 * `sortRank` and `searchTerms` describe how the built-in catalog should be *presented* and
 * *found*. Neither is a property of the lift the way its equipment or its muscles are, and
 * neither is ever edited by the user — so putting them in `exercises` would mean a schema
 * migration every time a lift moves up the list or gains a nickname, and would leave two
 * copies of the same judgment call: one in the seed source, one in whatever the last seeder
 * run happened to write. Here there is one copy, in code, versioned with the app.
 *
 * The cost is that this table and [DefaultExercises] can drift apart. That is paid for by an
 * invariant test asserting every built-in id has exactly one entry here and every rank is
 * unique, so drift is a build failure rather than a lift that silently sorts last.
 *
 * Customs are absent by design: [sortRank] returns [Int.MAX_VALUE] so they sort after every
 * built-in, and [searchTerms] returns nothing so they match on their name alone.
 */
object CatalogMeta {
    private data class Entry(val sortRank: Int, val searchTerms: Set<String>)

    private fun meta(id: String, sortRank: Int, searchTerms: Set<String>) =
        id to Entry(sortRank, searchTerms)

    private val ROWS: Map<String, Entry> = mapOf(
        meta("ex-barbell-back-squat", 100, setOf("squat", "back squat")),   // Barbell Back Squat
        meta("ex-conventional-deadlift", 105, setOf("deadlift", "dl")),   // Conventional Deadlift
        meta("ex-barbell-bench-press", 110, setOf("bench", "bp")),   // Barbell Bench Press
        meta("ex-overhead-press", 115, setOf("ohp", "military press", "strict press", "overhead press")),   // Barbell Overhead Press
        meta("ex-barbell-row", 120, setOf("barbell row")),   // Barbell Bent-Over Row
        meta("ex-pull-up", 125, setOf("weighted pull-up", "weighted pullup")),   // Pull-Up
        // Directly behind the lift it leads to, and one rank apart rather than the usual
        // five: the assisted machines were added after the ladder was laid out, and moving
        // ninety-eight ranks to keep the spacing tidy would change the order of every
        // screen that reads it for no gain the owner can see.
        meta("ex-assisted-pull-up", 126, setOf("assisted", "machine pull-up")),   // Assisted Pull-Up
        meta("ex-romanian-deadlift", 130, setOf("rdl", "romanian deadlift")),   // Barbell Romanian Deadlift
        meta("ex-front-squat", 135, emptySet()),   // Front Squat
        meta("ex-incline-bench-press", 140, setOf("incline bench press")),   // Barbell Incline Bench Press
        meta("ex-dumbbell-bench-press", 145, emptySet()),   // Dumbbell Bench Press
        meta("ex-lat-pulldown", 150, setOf("pulldown")),   // Lat Pulldown
        meta("ex-seated-cable-row", 155, emptySet()),   // Seated Cable Row
        meta("ex-chin-up", 160, emptySet()),   // Chin-Up
        meta("ex-assisted-chin-up", 161, setOf("assisted", "machine chin-up")),   // Assisted Chin-Up
        meta("ex-hip-thrust", 165, setOf("hip thrust")),   // Barbell Hip Thrust
        meta("ex-leg-press", 170, setOf("leg press")),   // Machine Leg Press
        meta("ex-bulgarian-split-squat", 175, setOf("bulgarian split squat")),   // Dumbbell Bulgarian Split Squat
        meta("ex-walking-lunge", 180, setOf("walking lunge")),   // Dumbbell Walking Lunges
        meta("ex-goblet-squat", 185, setOf("goblet squat")),   // Dumbbell Goblet Squat
        meta("ex-trap-bar-deadlift", 190, emptySet()),   // Trap Bar Deadlift
        meta("ex-seated-dumbbell-press", 195, setOf("db shoulder press", "dumbbell shoulder press", "db press", "seated dumbbell press")),   // Dumbbell Seated Overhead Press
        meta("ex-lateral-raise", 200, setOf("lateral raise")),   // Dumbbell Lateral Raise
        meta("ex-face-pull", 205, setOf("face pulls", "face pull")),   // Cable Rope Face Pull
        meta("ex-pendlay-row", 210, emptySet()),   // Pendlay Row
        meta("ex-one-arm-dumbbell-row", 215, setOf("one-arm dumbbell row")),   // Dumbbell Single-Arm Row
        meta("ex-leg-curl", 220, setOf("leg curl")),   // Lying Leg Curl
        meta("ex-leg-extension", 225, setOf("leg extension")),   // Machine Leg Extension
        meta("ex-standing-calf-raise", 230, emptySet()),   // Standing Calf Raise
        meta("ex-barbell-curl", 235, setOf("curl")),   // Barbell Curl
        meta("ex-dumbbell-curl", 240, emptySet()),   // Dumbbell Curl
        meta("ex-tricep-pushdown", 245, setOf("rope pushdown", "cable pushdown", "triceps pushdown", "tricep pushdown")),   // Cable Bar Pushdown
        meta("ex-skull-crusher", 250, setOf("lying triceps extension", "french press", "skull crusher")),   // Barbell Skull Crusher
        meta("ex-close-grip-bench-press", 255, setOf("close-grip bench press")),   // Barbell Close-Grip Bench Press
        meta("ex-chest-fly", 260, setOf("chest fly")),   // Dumbbell Chest Fly
        meta("ex-push-up", 265, emptySet()),   // Push-Up
        meta("ex-plank", 270, setOf("weighted plank", "plank")),   // Front Plank on Elbows
        meta("ex-hanging-leg-raise", 275, setOf("hlr", "hanging knee raise", "knee raise")),   // Hanging Leg Raise
        meta("ex-cable-crunch", 280, setOf("cable crunch")),   // Kneeling Cable Crunch
        meta("ex-incline-dumbbell-bench-press", 300, setOf("incline db press", "incline dumbbell bench press")),   // Dumbbell Incline Bench Press
        meta("ex-machine-chest-press", 305, setOf("chest press machine")),   // Machine Chest Press
        meta("ex-dip", 310, setOf("chest dip", "weighted dip", "dip")),   // Parallel Bar Dip
        meta("ex-assisted-dip", 311, setOf("assisted", "machine dip", "assisted dip")),   // Assisted Dip Machine
        meta("ex-cable-fly", 315, setOf("cable crossover", "cable fly")),   // Cable Pec Fly
        meta("ex-pec-deck", 320, setOf("seated fly", "butterfly", "pec deck")),   // Machine Pec Fly
        meta("ex-decline-bench-press", 325, setOf("decline bench press")),   // Decline Barbell Bench Press
        meta("ex-smith-machine-bench-press", 330, setOf("smith bench")),   // Smith Machine Bench Press
        meta("ex-t-bar-row", 335, setOf("tbar", "t-bar row")),   // Landmine T-Bar Row
        meta("ex-machine-seated-row", 340, setOf("row machine", "machine seated row")),   // Machine Neutral Row
        meta("ex-chest-supported-dumbbell-row", 345, setOf("seal row", "chest-supported row", "chest supported row")),   // Chest-Supported Dumbbell Row
        meta("ex-inverted-row", 350, setOf("bodyweight row")),   // Inverted Row
        meta("ex-close-grip-lat-pulldown", 355, setOf("neutral grip pulldown", "close-grip lat pulldown")),   // Narrow-Grip Lat Pulldown
        meta("ex-straight-arm-pulldown", 360, setOf("lat prayer", "straight-arm pulldown")),   // Straight-Arm Lat Pulldown
        meta("ex-barbell-shrug", 365, setOf("traps")),   // Barbell Shrug
        meta("ex-dumbbell-shrug", 370, emptySet()),   // Dumbbell Shrug
        meta("ex-push-press", 375, emptySet()),   // Push Press
        meta("ex-arnold-press", 380, emptySet()),   // Arnold Press
        meta("ex-machine-shoulder-press", 385, setOf("shoulder press machine")),   // Machine Shoulder Press
        meta("ex-cable-lateral-raise", 390, setOf("side raise", "cable lateral raise")),   // Single-Arm Cable Lateral Raise
        meta("ex-machine-lateral-raise", 395, emptySet()),   // Machine Lateral Raise
        meta("ex-reverse-pec-deck", 400, setOf("reverse fly machine")),   // Reverse Pec Deck
        meta("ex-dumbbell-rear-delt-fly", 405, setOf("reverse fly", "bent over fly")),   // Dumbbell Rear-Delt Fly
        meta("ex-ez-bar-curl", 410, setOf("ez curl")),   // EZ-Bar Curl
        meta("ex-hammer-curl", 415, setOf("hammer curl")),   // Dumbbell Hammer Curl
        meta("ex-preacher-curl", 420, setOf("preacher curl")),   // EZ-Bar Preacher Curl
        meta("ex-incline-dumbbell-curl", 425, setOf("incline dumbbell curl")),   // Dumbbell Incline Curl
        meta("ex-cable-curl", 430, setOf("cable curl")),   // Cable Bar Curl
        meta("ex-machine-bicep-curl", 435, setOf("preacher machine", "machine bicep curl")),   // Machine Preacher Curl
        meta("ex-overhead-cable-triceps-extension", 440, setOf("overhead extension", "overhead cable triceps extension")),   // Cable Rope Overhead Tricep Extension
        meta("ex-overhead-dumbbell-triceps-extension", 445, setOf("french press")),   // Overhead Dumbbell Triceps Extension
        meta("ex-machine-triceps-extension", 450, emptySet()),   // Machine Triceps Extension
        meta("ex-diamond-push-up", 455, setOf("close grip pushup")),   // Diamond Push-Up
        meta("ex-bench-dip", 460, emptySet()),   // Bench Dip
        meta("ex-hack-squat", 500, setOf("hack squat")),   // Machine Hack Squat
        meta("ex-smith-machine-squat", 505, setOf("smith squat")),   // Smith Machine Squat
        meta("ex-reverse-lunge", 510, setOf("reverse lunge")),   // Dumbbell Reverse Lunge
        meta("ex-dumbbell-step-up", 515, setOf("step up")),   // Dumbbell Step-Up
        meta("ex-bodyweight-squat", 520, setOf("air squat")),   // Bodyweight Squat
        meta("ex-sumo-deadlift", 525, setOf("sumo")),   // Sumo Deadlift
        meta("ex-kettlebell-swing", 530, setOf("kb swing")),   // Kettlebell Swing
        meta("ex-back-extension", 535, setOf("hyperextension")),   // Back Extension
        meta("ex-seated-leg-curl", 540, emptySet()),   // Seated Leg Curl
        meta("ex-dumbbell-romanian-deadlift", 545, setOf("db rdl")),   // Dumbbell Romanian Deadlift
        meta("ex-single-leg-romanian-deadlift", 550, setOf("single leg rdl", "single-leg romanian deadlift")),   // Single-Leg Dumbbell Romanian Deadlift
        meta("ex-good-morning", 555, setOf("good morning")),   // Barbell Good Morning
        meta("ex-nordic-ham-curl", 560, setOf("nordic curl", "nordic ham curl")),   // Nordic Hamstring Curl
        meta("ex-barbell-glute-bridge", 565, setOf("glute bridge")),   // Barbell Glute Bridge
        meta("ex-machine-hip-thrust", 570, emptySet()),   // Machine Hip Thrust
        meta("ex-hip-abduction-machine", 575, setOf("abductor", "hip abduction machine")),   // Machine Hip Abduction
        meta("ex-cable-kickback", 580, setOf("glute kickback", "cable kickback")),   // Cable Glute Kickback
        meta("ex-cable-pull-through", 585, setOf("pull through")),   // Cable Pull-Through
        meta("ex-seated-calf-raise", 590, setOf("seated calf raise")),   // Machine Seated Calf Raise
        meta("ex-leg-press-calf-raise", 595, setOf("calf press")),   // Machine Leg Press Calf Raise
        meta("ex-single-leg-calf-raise", 600, emptySet()),   // Single-Leg Calf Raise
        meta("ex-machine-crunch", 605, setOf("ab machine")),   // Machine Crunch
        meta("ex-decline-sit-up", 610, setOf("situp")),   // Decline Sit-Up
        meta("ex-side-plank", 615, emptySet()),   // Side Plank
        meta("ex-ab-wheel-rollout", 620, setOf("ab rollout", "ab wheel")),   // Ab Wheel Rollout
        meta("ex-dead-bug", 625, setOf("deadbug")),   // Dead Bug
        meta("ex-russian-twist", 630, setOf("russian twist")),   // Dumbbell Russian Twist
        meta("ex-farmer-s-carry", 635, setOf("farmers walk", "farmer walk", "farmer's carry")),   // Dumbbell Farmer's Carry
        meta("ex-hyper-pro-45-degree-back-extension", 640, setOf("45 hyper", "hyper extension")),
        meta("ex-hyper-pro-90-degree-back-extension", 645, setOf("90 hyper")),
        meta("ex-hyper-pro-nordic-curl", 650, setOf("nordic", "ghd nordic")),
        meta("ex-hyper-pro-reverse-hyper", 655, setOf("reverse hyper", "rhyp")),
        meta("ex-hyper-pro-glute-ham-raise", 660, setOf("ghr", "glute ham")),
        meta("ex-hyper-pro-ghd-sit-up", 665, setOf("ghd", "ghd situp")),
        meta("ex-hyper-pro-reverse-nordic", 670, setOf("reverse nordic", "sissy")),
        meta("ex-hyper-pro-ql-raise", 675, setOf("ql", "quadratus")),
        meta("ex-hyper-pro-hip-thrust", 680, setOf("hp hip thrust")),
        meta("ex-hyper-pro-hamstring-curl", 685, setOf("hp leg curl")),
        meta("ex-hyper-pro-leg-extension", 690, setOf("hp leg extension")),
        meta("ex-hyper-pro-kot-squat", 695, setOf("kot", "knees over toes")),
        meta("ex-hyper-pro-bulgarian-split-squat", 700, setOf("hp bulgarian")),
        meta("ex-hyper-pro-sit-up", 705, setOf("hp situp", "decline situp")),
        meta("ex-hyper-pro-leg-raise", 710, setOf("hp leg raise")),
        meta("ex-hyper-pro-push-up", 715, setOf("hp pushup")),
        meta("ex-hyper-pro-standing-row", 720, setOf("hp row")),
        meta("ex-hyper-pro-face-pull", 725, setOf("hp face pull")),
        meta("ex-hyper-pro-pullover", 730, setOf("hp pullover")),
        meta("ex-hyper-pro-bicep-curl", 735, setOf("hp curl")),
        meta("ex-hyper-pro-trap-3-raise", 740, setOf("trap 3", "trap3")),
        meta("ex-hyper-pro-external-rotator", 745, setOf("rotator cuff")),
        meta("ex-hyper-pro-russian-twist", 750, setOf("hp twist")),
        meta("ex-hyper-pro-woodchop", 755, setOf("wood chop", "chop")),
        meta("ex-hyper-pro-calf-stretch", 760, setOf("hp calf", "hyper pro calf")),
        meta("ex-hyper-pro-couch-stretch", 765, setOf("hp couch", "hyper pro couch")),
        meta("ex-hyper-pro-elephant-walk", 770, setOf("elephant")),
        meta("ex-hyper-pro-incline-pigeon", 775, setOf("incline pigeon", "hp pigeon")),
        meta("ex-dead-hang", 780, setOf("deadhang")),
        meta("ex-scapular-hang", 785, setOf("scap hang")),
        meta("ex-wall-sit", 790, setOf("wallsit")),
        meta("ex-deep-squat-hold", 795, setOf("deep squat", "assisted squat hold")),
        meta("ex-y-hold", 800, setOf("y hold")),
        meta("ex-doorway-chest-stretch", 805, setOf("doorway stretch", "thoracic openers", "chest stretch")),
        meta("ex-floor-woodchop", 810, setOf("woodchop", "floor chop", "rotation")),
        meta("ex-couch-stretch", 815, setOf("hip flexor stretch", "couch", "couch stretch")),
        meta("ex-pigeon-stretch", 820, setOf("pigeon", "hip stretch")),
        meta("ex-calf-stretch", 825, setOf("calf mobility", "calf stretch")),
        meta("ex-90-90-hips", 830, setOf("90/90", "90/90 hips", "90 90 hips", "ninety ninety")),
        meta("ex-ankle-rocks", 835, setOf("ankle rocks", "ankle mobility")),
        meta("ex-joint-circles", 840, setOf("cars", "joint circles", "articular rotations", "controlled articular rotations")),
        meta("ex-hamstring-stretch", 845, setOf("hamstring stretch", "floor hamstring")),
        meta("ex-hyper-pro-45-degree-back-extension-hold", 850, setOf("hp back extension hold", "hyper hold")),
        meta("ex-hyper-pro-ql-side-bend", 855, setOf("ql side bend", "hp ql")),
        meta("ex-slant-board-patrick-step-up", 860, setOf("patrick step", "patrick step-up", "slant board step up")),
        meta("ex-slant-board-atg-split-squat", 865, setOf("atg split squat", "slant board split squat")),
        meta("ex-heel-elevated-atg-split-squat", 870, setOf("heel elevated atg", "wedge split squat")),
        meta("ex-slant-board-soleus-raise", 875, setOf("slant soleus", "bent knee calf")),
        meta("ex-slant-board-tibialis-raise", 880, setOf("slant tibialis", "tib raise")),
        meta("ex-heel-elevated-soleus-raise", 885, setOf("heel elevated soleus", "seated soleus")),
        meta("ex-heel-elevated-tibialis-raise", 890, setOf("heel elevated tibialis")),
        meta("ex-copenhagen-plank-short-lever", 895, setOf("copenhagen short", "short lever copenhagen")),
        meta("ex-copenhagen-plank-full-lever", 900, setOf("copenhagen full", "full lever copenhagen")),
        meta("ex-suitcase-carry", 905, setOf("suitcase walk", "single arm carry", "suitcase carry")),
        meta("ex-banded-pallof-press", 910, setOf("band pallof", "pallof")),
        meta("ex-cable-pallof-press", 915, setOf("cable pallof", "pallof press")),
        meta("ex-banded-standing-hip-flexion", 920, setOf("hip flexion", "hip flexor march", "banded march")),
    )

    /** Display order among built-ins; customs sort last. */
    fun sortRank(id: String): Int = ROWS[id]?.sortRank ?: Int.MAX_VALUE

    /** Nicknames and abbreviations the catalog name does not contain. */
    fun searchTerms(id: String): Set<String> = ROWS[id]?.searchTerms.orEmpty()

    /**
     * Whether a typed query matches one of this lift's nicknames.
     *
     * Substring rather than equality, and in this direction: the user typing `rdl` must find
     * "db rdl" and "single leg rdl" as well as the plain one, so the query is looked for
     * *inside* each term. A blank query matches nothing here — an empty needle is inside every
     * string, and search with no query is handled by the caller showing everything anyway.
     */
    fun matchesSearchTerms(query: String, id: String): Boolean {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return false
        return searchTerms(id).any { it.contains(needle) }
    }

    /** Every id this table knows about — the invariant test's other half. */
    internal fun knownIds(): Set<String> = ROWS.keys
}

package com.sinura.personaltrainer.domain

/** Setup, form cues, and tempo for the live-floor workout guide. */
data class WorkoutGuide(
    val setup: String,
    val cues: List<String>,
    val tempo: String,
)

object WorkoutGuideCatalog {
    fun guideFor(exercise: Exercise): WorkoutGuide {
        GUIDES[exercise.id]?.let { return it }
        return fallback(exercise)
    }

    fun dedicatedGuide(exerciseId: String): WorkoutGuide? = GUIDES[exerciseId]

    fun hasDedicatedGuide(exerciseId: String): Boolean = exerciseId in GUIDES

    private fun fallback(exercise: Exercise): WorkoutGuide {
        val station = STATION_SETUP[exercise.equipment]
            ?: "Set the station before the first rep."
        return WorkoutGuide(
            setup = station,
            cues = listOf(
                "Brace before the first rep.",
                "Move through a full range you can control.",
                "Stop the set if the position breaks.",
            ),
            tempo = "Lower for two counts, pause, stand or press with intent. Breathe out on the effort.",
        )
    }

    private val STATION_SETUP: Map<EquipmentType, String> = mapOf(
        EquipmentType.HYPER_PRO to "Set the Hyper Pro to the station this lift uses and lock the pads.",
        EquipmentType.BARBELL to "Set the bar at the right height and load even plates.",
        EquipmentType.DUMBBELL to "Pick a pair you can control for every planned rep.",
        EquipmentType.CABLE to "Set the pulley to the height this lift needs and clip the handle.",
        EquipmentType.MACHINE to "Adjust the seat so the working joint lines up with the machine pivot.",
        EquipmentType.SMITH to "Set the safeties and unrack only when the bar path is clear.",
        EquipmentType.BAND to "Anchor the band at the height this lift needs and stand square.",
        EquipmentType.KETTLEBELL to "Place the bell where you can pick it up without rounding.",
        EquipmentType.BODYWEIGHT to "Clear a stable patch of floor and set your stance.",
        EquipmentType.OTHER to "Set the station before the first rep.",
    )

    private val GUIDES: Map<String, WorkoutGuide> = mapOf(
        "ex-incline-bench-press" to WorkoutGuide(
            setup = "Set the bench to a low incline and plant both feet.",
            cues = listOf(
                "Squeeze the shoulder blades into the pad.",
                "Lower the bar to the upper chest.",
                "Press up and slightly back without bouncing.",
            ),
            tempo = "Two counts down, press up. Breathe in on the way down.",
        ),
        "ex-overhead-press" to WorkoutGuide(
            setup = "Stand tall with the bar at the front of the shoulders.",
            cues = listOf(
                "Brace the ribs down.",
                "Press the bar in a straight line past the face.",
                "Finish with the biceps by the ears.",
            ),
            tempo = "Press up, lower under control. Breathe out as the bar passes the forehead.",
        ),
        "ex-chin-up" to WorkoutGuide(
            setup = "Take a shoulder-width underhand grip and hang long.",
            cues = listOf(
                "Pull the elbows down to the ribs.",
                "Keep the ribs from flaring.",
                "Lower all the way to a full hang.",
            ),
            tempo = "Pull for one count, lower for two. Breathe out on the pull.",
        ),
        "ex-suitcase-carry" to WorkoutGuide(
            setup = "Pick up one dumbbell and stand tall.",
            cues = listOf(
                "Keep the free shoulder level.",
                "Walk with short, quiet steps.",
                "Do not lean toward or away from the bell.",
            ),
            tempo = "Walk at an even pace. Breathe behind the brace.",
        ),
        "ex-dead-hang" to WorkoutGuide(
            setup = "Take a firm overhand grip and step off the floor.",
            cues = listOf(
                "Hang long through the shoulders.",
                "Keep the ribs quiet.",
                "Step down before the grip fails.",
            ),
            tempo = "Hold still. Breathe slowly through the hang.",
        ),
        "ex-copenhagen-plank-short-lever" to WorkoutGuide(
            setup = "Set a bench beside you and rest the top knee on the pad.",
            cues = listOf(
                "Stack the hips.",
                "Keep the bottom leg long or lightly hovering.",
                "Do not let the hips sag.",
            ),
            tempo = "Hold still. Breathe behind the brace.",
        ),
        "ex-copenhagen-plank-full-lever" to WorkoutGuide(
            setup = "Set a bench beside you and rest the top foot on the pad.",
            cues = listOf(
                "Keep a straight line from head to heel.",
                "Press the top leg into the bench.",
                "Stop if the hips drop.",
            ),
            tempo = "Hold still. Breathe behind the brace.",
        ),
        "ex-slant-board-atg-split-squat" to WorkoutGuide(
            setup = "Place the front foot on the slant board with the heel high.",
            cues = listOf(
                "Let the front knee travel over the toes.",
                "Drop the rear knee toward the floor.",
                "Drive up through the front heel.",
            ),
            tempo = "Three counts down, stand up. Breathe in on the way down.",
        ),
        "ex-heel-elevated-atg-split-squat" to WorkoutGuide(
            setup = "Raise the front heel on a wedge or plate.",
            cues = listOf(
                "Keep the front heel down on the wedge.",
                "Let the knee travel forward.",
                "Stand without pushing off the back foot.",
            ),
            tempo = "Three counts down, stand up. Breathe in on the way down.",
        ),
        "ex-slant-board-soleus-raise" to WorkoutGuide(
            setup = "Sit or stand with the knees bent and the feet on the slant board.",
            cues = listOf(
                "Keep the knees bent.",
                "Drop the heels, then rise onto the balls of the feet.",
                "Pause at the top.",
            ),
            tempo = "Two counts up, two counts down. Breathe out as you rise.",
        ),
        "ex-heel-elevated-soleus-raise" to WorkoutGuide(
            setup = "Stand with the heels on a wedge and the knees softly bent.",
            cues = listOf(
                "Keep the knees bent.",
                "Rise onto the balls of the feet.",
                "Lower the heels under control.",
            ),
            tempo = "Two counts up, two counts down. Breathe out as you rise.",
        ),
        "ex-slant-board-tibialis-raise" to WorkoutGuide(
            setup = "Stand with your back on a wall and the heels on the slant board.",
            cues = listOf(
                "Keep the legs straight.",
                "Lift the toes toward the shins.",
                "Lower without rocking off the wall.",
            ),
            tempo = "Lift, pause, lower. Breathe evenly.",
        ),
        "ex-heel-elevated-tibialis-raise" to WorkoutGuide(
            setup = "Stand with your back on a wall and the heels on a wedge.",
            cues = listOf(
                "Keep the legs straight.",
                "Lift the toes toward the shins.",
                "Lower under control.",
            ),
            tempo = "Lift, pause, lower. Breathe evenly.",
        ),
        "ex-hyper-pro-45-degree-back-extension-hold" to WorkoutGuide(
            setup = "Set the Hyper Pro to 45 degrees and lock the ankles.",
            cues = listOf(
                "Hold a straight line from head to heel.",
                "Keep the ribs down.",
                "Stop the hold if the low back takes over.",
            ),
            tempo = "Hold still. Breathe behind the brace.",
        ),
        "ex-hyper-pro-ql-side-bend" to WorkoutGuide(
            setup = "Stand beside the Hyper Pro with a dumbbell in one hand.",
            cues = listOf(
                "Bend straight to the side.",
                "Do not twist.",
                "Return to tall without yanking.",
            ),
            tempo = "Two counts down, stand up. Breathe out as you return.",
        ),
        "ex-banded-pallof-press" to WorkoutGuide(
            setup = "Anchor the band at chest height and stand side-on.",
            cues = listOf(
                "Press the hands straight out.",
                "Do not let the band twist you.",
                "Bring the hands back to the chest.",
            ),
            tempo = "Press, pause, return. Breathe out on the press.",
        ),
        "ex-cable-pallof-press" to WorkoutGuide(
            setup = "Set the cable at chest height and stand side-on.",
            cues = listOf(
                "Press the handle straight out.",
                "Keep the hips square.",
                "Return without rotating.",
            ),
            tempo = "Press, pause, return. Breathe out on the press.",
        ),
        "ex-slant-board-patrick-step-up" to WorkoutGuide(
            setup = "Place the working foot on the slant board.",
            cues = listOf(
                "Drive through the whole front foot.",
                "Stand tall without pushing off the back foot.",
                "Lower under control.",
            ),
            tempo = "Step up, pause, lower. Breathe out as you stand.",
        ),
        "ex-dip" to WorkoutGuide(
            setup = "Set the bars or rings so you can step or jump to a locked hang.",
            cues = listOf(
                "Keep the shoulders packed down.",
                "Lower until the upper arms are about parallel.",
                "Press up without shrugging.",
            ),
            tempo = "Two counts down, press up. Breathe in on the way down.",
        ),
        "ex-machine-chest-press" to WorkoutGuide(
            setup = "Set the seat so the handles sit at mid-chest and plant both feet.",
            cues = listOf(
                "Keep the shoulder blades on the pad.",
                "Press without slamming the elbows straight.",
                "Return until the chest is loaded.",
            ),
            tempo = "Two counts in, press out. Breathe in as the handles return.",
        ),
        "ex-lateral-raise" to WorkoutGuide(
            setup = "Stand tall with a dumbbell in each hand at the sides.",
            cues = listOf(
                "Raise to shoulder height with a soft elbow.",
                "Lead with the elbows, not the hands.",
                "Lower without swinging.",
            ),
            tempo = "Lift for one count, lower for two. Breathe out as the bells rise.",
        ),
        "ex-tricep-pushdown" to WorkoutGuide(
            setup = "Set the cable high and take a shoulder-width grip.",
            cues = listOf(
                "Pin the elbows to the ribs.",
                "Extend until the arms are straight.",
                "Return without letting the elbows drift forward.",
            ),
            tempo = "Press down, pause, return for two counts. Breathe out on the press.",
        ),
        "ex-overhead-cable-triceps-extension" to WorkoutGuide(
            setup = "Face away from the cable and hold the handle behind the head.",
            cues = listOf(
                "Keep the elbows pointing forward.",
                "Stretch the triceps at the bottom.",
                "Extend without flaring the ribs.",
            ),
            tempo = "Two counts down, extend up. Breathe in as the hands go behind the head.",
        ),
        "ex-single-leg-romanian-deadlift" to WorkoutGuide(
            setup = "Stand on one leg with a dumbbell in the opposite hand.",
            cues = listOf(
                "Hinge at the hip and send the free leg back.",
                "Keep the back flat and the hips square.",
                "Stand by driving the floor away.",
            ),
            tempo = "Three counts down, stand up. Breathe in on the hinge.",
        ),
        "ex-romanian-deadlift" to WorkoutGuide(
            setup = "Stand with the bar or bells at the thighs and the feet hip-width.",
            cues = listOf(
                "Soften the knees and push the hips back.",
                "Keep the load close to the legs.",
                "Stop when the hamstrings are loaded, then stand tall.",
            ),
            tempo = "Three counts down, stand up. Breathe in on the way down.",
        ),
        "ex-seated-cable-row" to WorkoutGuide(
            setup = "Sit tall with the feet on the platform and a long spine.",
            cues = listOf(
                "Pull the handle to the lower ribs.",
                "Squeeze the shoulder blades without leaning back hard.",
                "Reach forward under control.",
            ),
            tempo = "Pull for one count, return for two. Breathe out on the pull.",
        ),
        "ex-chest-supported-dumbbell-row" to WorkoutGuide(
            setup = "Lie chest-down on an incline bench with a dumbbell in each hand.",
            cues = listOf(
                "Row the elbows toward the hips.",
                "Keep the chest on the pad.",
                "Lower until the arms are long.",
            ),
            tempo = "Pull, pause, lower for two counts. Breathe out on the pull.",
        ),
        "ex-back-extension" to WorkoutGuide(
            setup = "Set the 45-degree bench so the hips sit on the pad and the ankles lock.",
            cues = listOf(
                "Hinge until the torso is just below a straight line.",
                "Keep the neck in line with the spine.",
                "Rise to a straight line, not past it.",
            ),
            tempo = "Two counts down, stand up. Breathe in on the way down.",
        ),
        "ex-hyper-pro-45-degree-back-extension" to WorkoutGuide(
            setup = "Set the Hyper Pro to 45 degrees and lock the ankles.",
            cues = listOf(
                "Keep the ribs down.",
                "Hinge at the hips with a flat back.",
                "Stop at a straight line from head to heel.",
            ),
            tempo = "Two counts down, rise up. Breathe in on the way down.",
        ),
        "ex-seated-leg-curl" to WorkoutGuide(
            setup = "Sit with the knees lined up with the machine pivot and the pad on the lower calves.",
            cues = listOf(
                "Curl the heels toward the seat.",
                "Keep the hips down.",
                "Take three counts to straighten the knees.",
            ),
            tempo = "Curl up, then three counts down. Breathe out on the curl.",
        ),
        "ex-leg-extension" to WorkoutGuide(
            setup = "Sit with the knees at the machine pivot and the pad on the lower shins.",
            cues = listOf(
                "Extend until the legs are straight without slamming the stack.",
                "Keep the back on the pad.",
                "Take three counts to lower.",
            ),
            tempo = "Lift, then three counts down. Breathe out as the legs straighten.",
        ),
        "ex-hyper-pro-hamstring-curl" to WorkoutGuide(
            setup = "Set the Hyper Pro for the curl and lock the pad above the heels.",
            cues = listOf(
                "Curl through a full range you can control.",
                "Keep the hips quiet.",
                "Lower for three counts.",
            ),
            tempo = "Curl, then three counts down. Breathe out on the curl.",
        ),
        "ex-hyper-pro-leg-extension" to WorkoutGuide(
            setup = "Set the Hyper Pro seat so the knees match the pivot.",
            cues = listOf(
                "Extend without kicking.",
                "Keep the hips on the seat.",
                "Lower for three counts.",
            ),
            tempo = "Lift, then three counts down. Breathe out as the legs straighten.",
        ),
        "ex-incline-dumbbell-curl" to WorkoutGuide(
            setup = "Sit back on a low incline with the arms hanging long.",
            cues = listOf(
                "Curl without swinging the elbows forward.",
                "Keep the upper arms still.",
                "Lower to a full stretch.",
            ),
            tempo = "Curl for one count, lower for two. Breathe out on the curl.",
        ),
        "ex-cable-curl" to WorkoutGuide(
            setup = "Stand facing a low cable with the handle in the hands.",
            cues = listOf(
                "Keep the elbows at the sides.",
                "Curl until the forearms are vertical.",
                "Lower without leaning back.",
            ),
            tempo = "Curl, pause, lower for two counts. Breathe out on the curl.",
        ),
        "ex-joint-circles" to WorkoutGuide(
            setup = "Stand tall with space around you.",
            cues = listOf(
                "Circle the wrists, elbows, shoulders, hips, and ankles in turn.",
                "Keep the circles smooth.",
                "Stay tall through the ribs.",
            ),
            tempo = "Move slowly through each circle. Breathe evenly.",
        ),
        "ex-ankle-rocks" to WorkoutGuide(
            setup = "Take a half-kneeling stance with the front foot flat.",
            cues = listOf(
                "Drive the front knee forward over the toes.",
                "Keep the heel down.",
                "Rock back and repeat.",
            ),
            tempo = "Rock forward for two counts, return. Breathe evenly.",
        ),
        "ex-90-90-hips" to WorkoutGuide(
            setup = "Sit with both knees near 90 degrees, one shin in front and one to the side.",
            cues = listOf(
                "Sit tall.",
                "Rotate the torso over the front shin if the hips allow.",
                "Switch sides without collapsing.",
            ),
            tempo = "Hold or switch slowly. Breathe behind a tall spine.",
        ),
        "ex-couch-stretch" to WorkoutGuide(
            setup = "Kneel with the rear foot up a wall or bench and the front foot planted.",
            cues = listOf(
                "Tuck the pelvis so the stretch sits in the rear hip.",
                "Keep the ribs down.",
                "Do not arch the low back.",
            ),
            tempo = "Hold still. Breathe slowly into the stretch.",
        ),
        "ex-dead-bug" to WorkoutGuide(
            setup = "Lie on the back with the arms up and the hips and knees at 90 degrees.",
            cues = listOf(
                "Press the low back into the floor.",
                "Reach the opposite arm and leg long.",
                "Return without letting the ribs flare.",
            ),
            tempo = "Reach for two counts, return. Breathe out as the limbs reach.",
        ),
        "ex-calf-stretch" to WorkoutGuide(
            setup = "Stand facing a wall with one foot back and the heel down.",
            cues = listOf(
                "Keep the back knee straight for the upper calf.",
                "Then soften the knee for the soleus.",
                "Keep the toes pointing forward.",
            ),
            tempo = "Hold still. Breathe evenly.",
        ),
        "ex-hamstring-stretch" to WorkoutGuide(
            setup = "Hinge or sit and reach toward one long leg.",
            cues = listOf(
                "Keep the back long.",
                "Stop when the hamstring is loaded, not when the spine rounds.",
                "Flex the foot toward you.",
            ),
            tempo = "Hold still. Breathe into the back of the thigh.",
        ),
        "ex-hyper-pro-reverse-hyper" to WorkoutGuide(
            setup = "Lie face-down on the Hyper Pro with the hips on the pad and the legs hanging.",
            cues = listOf(
                "Raise the legs to a straight line with the torso.",
                "Do not swing.",
                "Lower under control.",
            ),
            tempo = "Lift for one count, lower for two. Breathe out as the legs rise.",
        ),
        "ex-side-plank" to WorkoutGuide(
            setup = "Lie on one side with the elbow under the shoulder and the feet stacked.",
            cues = listOf(
                "Lift the hips into a straight line.",
                "Keep the top hip stacked over the bottom hip.",
                "Do not let the waist drop.",
            ),
            tempo = "Hold still. Breathe evenly.",
        ),
        "ex-banded-standing-hip-flexion" to WorkoutGuide(
            setup = "Stand tall with a mini band around the feet and a wall or rack for balance.",
            cues = listOf(
                "Drive one knee up toward hip height.",
                "Keep the standing hip square.",
                "Lower slowly without leaning back.",
            ),
            tempo = "Lift for two counts, lower for two. Breathe out as the knee rises.",
        ),
    )
}

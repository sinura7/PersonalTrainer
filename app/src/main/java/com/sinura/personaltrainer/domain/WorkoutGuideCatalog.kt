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
    )
}

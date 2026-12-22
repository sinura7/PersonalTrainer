package com.sinura.personaltrainer.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.sinura.personaltrainer.data.repository.ExerciseMediaStore

/** Gym of the session currently on screen, or null when pictures are exercise-wide. */
val LocalExerciseGymId = staticCompositionLocalOf<String?> { null }

/** Local gym-tied picture files. Null keeps catalog stills only. */
val LocalExerciseMediaStore = staticCompositionLocalOf<ExerciseMediaStore?> { null }

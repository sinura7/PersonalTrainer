package com.sinura.personaltrainer.domain

/** Where a resolved exercise picture came from. */
enum class ExerciseImageSource {
    GYM,
    EXERCISE,
    CATALOG,
    FALLBACK,
}

data class ExerciseImageRef(
    val source: ExerciseImageSource,
    val filePath: String? = null,
    val catalogKey: String? = null,
)

/**
 * `(exercise_id, gym_id)` image fallback.
 *
 * Gym-specific file wins, then the exercise-wide custom file, then the
 * catalog still. Missing files fall through. Offline-safe: every step
 * is local.
 */
object ExerciseImageResolver {
    fun resolve(
        gymFileExists: Boolean,
        gymFilePath: String?,
        exerciseFileExists: Boolean,
        exerciseFilePath: String?,
        catalogKey: String?,
    ): ExerciseImageRef = when {
        gymFileExists && !gymFilePath.isNullOrBlank() ->
            ExerciseImageRef(source = ExerciseImageSource.GYM, filePath = gymFilePath)
        exerciseFileExists && !exerciseFilePath.isNullOrBlank() ->
            ExerciseImageRef(source = ExerciseImageSource.EXERCISE, filePath = exerciseFilePath)
        !catalogKey.isNullOrBlank() ->
            ExerciseImageRef(source = ExerciseImageSource.CATALOG, catalogKey = catalogKey)
        else ->
            ExerciseImageRef(source = ExerciseImageSource.FALLBACK)
    }

    fun gymFileName(exerciseId: String, gymId: String): String =
        "${sanitize(exerciseId)}__${sanitize(gymId)}.webp"

    fun exerciseFileName(exerciseId: String): String =
        "${sanitize(exerciseId)}.webp"

    private fun sanitize(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
}

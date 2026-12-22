package com.sinura.personaltrainer.data.repository

import com.sinura.personaltrainer.domain.ExerciseImageRef
import com.sinura.personaltrainer.domain.ExerciseImageResolver
import java.io.File

/**
 * Local gym-tied exercise pictures. Room v9 has no media table, so
 * files live under the app files dir and never leave the phone.
 *
 * Lookup is gym file, then exercise-wide file, then catalog still.
 */
class ExerciseMediaStore(
    private val root: File,
) {
    init {
        root.mkdirs()
    }

    fun gymFile(exerciseId: String, gymId: String): File =
        File(root, ExerciseImageResolver.gymFileName(exerciseId, gymId))

    fun exerciseFile(exerciseId: String): File =
        File(root, ExerciseImageResolver.exerciseFileName(exerciseId))

    fun resolve(exerciseId: String, gymId: String?, catalogKey: String?): ExerciseImageRef {
        val gymFile = gymId?.let { gymFile(exerciseId, it) }
        val exerciseFile = exerciseFile(exerciseId)
        return ExerciseImageResolver.resolve(
            gymFileExists = gymFile?.isFile == true,
            gymFilePath = gymFile?.absolutePath,
            exerciseFileExists = exerciseFile.isFile,
            exerciseFilePath = exerciseFile.absolutePath,
            catalogKey = catalogKey,
        )
    }

    fun writeGymImage(exerciseId: String, gymId: String, bytes: ByteArray) {
        gymFile(exerciseId, gymId).writeBytes(bytes)
    }

    fun writeExerciseImage(exerciseId: String, bytes: ByteArray) {
        exerciseFile(exerciseId).writeBytes(bytes)
    }
}

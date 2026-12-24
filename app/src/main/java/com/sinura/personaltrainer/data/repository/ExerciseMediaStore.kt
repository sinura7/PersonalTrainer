package com.sinura.personaltrainer.data.repository

import com.sinura.personaltrainer.domain.ExerciseImageRef
import com.sinura.personaltrainer.domain.ExerciseImageResolver
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local gym-tied exercise pictures. Room v9 has no media table, so
 * files live under the app files dir and never leave the phone.
 *
 * Lookup is gym file, then exercise-wide file, then catalog still.
 * [revision] bumps after every write or delete so Compose thumbs
 * re-read the same path without an app restart.
 */
class ExerciseMediaStore(
    private val root: File,
) {
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    init {
        root.mkdirs()
    }

    fun gymFile(exerciseId: String, gymId: String): File =
        File(root, ExerciseImageResolver.gymFileName(exerciseId, gymId))

    fun exerciseFile(exerciseId: String): File =
        File(root, ExerciseImageResolver.exerciseFileName(exerciseId))

    fun hasGymImage(exerciseId: String, gymId: String): Boolean =
        gymFile(exerciseId, gymId).isFile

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
        bump()
    }

    fun writeExerciseImage(exerciseId: String, bytes: ByteArray) {
        exerciseFile(exerciseId).writeBytes(bytes)
        bump()
    }

    fun deleteGymImage(exerciseId: String, gymId: String): Boolean {
        val file = gymFile(exerciseId, gymId)
        val deleted = file.isFile && file.delete()
        if (deleted) bump()
        return deleted
    }

    private fun bump() {
        _revision.value = _revision.value + 1L
    }
}

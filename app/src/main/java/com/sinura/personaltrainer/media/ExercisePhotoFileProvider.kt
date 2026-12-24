package com.sinura.personaltrainer.media

import androidx.core.content.FileProvider

/**
 * Distinct provider class so the camera-capture FileProvider does not
 * merge with Temper Debug's debug-update FileProvider.
 */
class ExercisePhotoFileProvider : FileProvider()

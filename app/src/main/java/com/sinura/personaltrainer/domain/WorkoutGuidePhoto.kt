package com.sinura.personaltrainer.domain

/** Workout Guide picture mode when a gym photo exists. */
enum class WorkoutGuidePhotoMode {
    YOUR_PHOTO,
    FORM_GUIDE,
}

object WorkoutGuidePhoto {
    const val YOUR_PHOTO = "Your photo"
    const val FORM_GUIDE = "Form guide"

    fun defaultMode(hasGymPhoto: Boolean): WorkoutGuidePhotoMode =
        if (hasGymPhoto) WorkoutGuidePhotoMode.YOUR_PHOTO else WorkoutGuidePhotoMode.FORM_GUIDE

    fun addPhotoLabel(gymShortName: String): String = "Add photo for $gymShortName"

    const val UPDATE_PHOTO = "Update photo"
}

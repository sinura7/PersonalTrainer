package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutGuidePhotoTest {
    @Test
    fun gymPhotoOpensOnYourPhotoOtherwiseFormGuide() {
        assertEquals(
            WorkoutGuidePhotoMode.YOUR_PHOTO,
            WorkoutGuidePhoto.defaultMode(hasGymPhoto = true),
        )
        assertEquals(
            WorkoutGuidePhotoMode.FORM_GUIDE,
            WorkoutGuidePhoto.defaultMode(hasGymPhoto = false),
        )
        assertEquals("Add photo for Cotrelle", WorkoutGuidePhoto.addPhotoLabel("Cotrelle"))
        assertEquals("Your photo", WorkoutGuidePhoto.YOUR_PHOTO)
        assertEquals("Form guide", WorkoutGuidePhoto.FORM_GUIDE)
    }
}

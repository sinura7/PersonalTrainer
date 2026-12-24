package com.sinura.personaltrainer.ui.settings

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GymDetailWiringTest {
    @Test
    fun gymRowsOpenDetailAndPhotoSheetStaysOnDevice() {
        val gyms = readOwned("ui/settings/GymsSection.kt")
        assertTrue(gyms.contains("onOpenGym(gym.id)"))
        assertFalse(gyms.contains("editingGymId"))
        val detail = readOwned("ui/settings/GymDetailScreen.kt")
        assertTrue(detail.contains("gym_detail_name_badge"))
        assertTrue(detail.contains("GymPhotoSheet("))
        val sheet = readOwned("ui/settings/GymPhotoSheet.kt")
        assertTrue(sheet.contains("ActivityResultContracts.TakePicture()"))
        assertTrue(sheet.contains("PickVisualMedia.ImageOnly"))
        assertTrue(sheet.contains("gym_photo_remove"))
        val manifest = readFile("app/src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("\${applicationId}.fileprovider"))
        assertTrue(manifest.contains(".media.ExercisePhotoFileProvider"))
        assertFalse(manifest.contains("android.permission.CAMERA"))
        val debug = readFile("app/src/debug/AndroidManifest.xml")
        assertTrue(debug.contains("\${applicationId}.debugupdate"))
        val preview = readOwned("ui/workout/WorkoutPreviewScreen.kt")
        assertFalse(preview.contains("Add photo"))
        assertFalse(preview.contains("GymPhotoSheet"))
    }

    private fun readOwned(relative: String): String = readFile(
        "app/src/main/java/com/sinura/personaltrainer/$relative",
    )

    private fun readFile(relative: String): String {
        val roots = listOf(File(relative), File("../$relative"))
        return roots.first { it.isFile }.readText()
    }
}

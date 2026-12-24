package com.sinura.personaltrainer.data.repository

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExercisePhotoEncoderTest {
    @Test
    fun rejectsEmptyAndGarbage() {
        assertNull(ExercisePhotoEncoder.encode(byteArrayOf()))
        assertNull(ExercisePhotoEncoder.encode(byteArrayOf(1, 2, 3, 4)))
    }

    @Test
    fun downscalesAndWritesWebp() {
        val source = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888)
        val jpeg = ByteArrayOutputStream().also {
            source.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        source.recycle()
        val encoded = ExercisePhotoEncoder.encode(jpeg)
        assertNotNull(encoded)
        val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded!!.size)
        assertNotNull(decoded)
        assertTrue(decoded!!.width <= ExercisePhotoEncoder.MAX_DIMENSION)
        assertTrue(decoded.height <= ExercisePhotoEncoder.MAX_DIMENSION)
        decoded.recycle()
    }

    @Test
    fun sampleSizeShrinksHugeFrames() {
        assertTrue(ExercisePhotoEncoder.sampleSize(4000, 3000, 1024) >= 2)
        assertTrue(ExercisePhotoEncoder.sampleSize(800, 600, 1024) == 1)
    }

    @Test
    fun jpegWithoutExifStaysUpright() {
        val source = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888)
        val jpeg = ByteArrayOutputStream().also {
            source.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        source.recycle()
        assertTrue(ExercisePhotoEncoder.jpegOrientation(jpeg) == 1)
    }
}

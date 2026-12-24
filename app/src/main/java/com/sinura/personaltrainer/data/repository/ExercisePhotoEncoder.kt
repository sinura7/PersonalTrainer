package com.sinura.personaltrainer.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Turns a camera or picker payload into a small WebP the media store
 * can keep. Decode, EXIF rotation, and downscale stay off the UI path.
 */
object ExercisePhotoEncoder {
    const val MAX_DIMENSION = 1024
    const val WEBP_QUALITY = 80

    fun encode(bytes: ByteArray): ByteArray? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION)
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val oriented = applyExif(bytes, decoded)
        val scaled = scaleToMax(oriented, MAX_DIMENSION)
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= 30) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val ok = scaled.compress(format, WEBP_QUALITY, out)
        if (scaled !== oriented) scaled.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        return if (ok && out.size() > 0) out.toByteArray() else null
    }

    internal fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        return sample
    }

    private fun scaleToMax(source: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimension) return source
        val scale = maxDimension.toFloat() / longest.toFloat()
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun applyExif(bytes: ByteArray, source: Bitmap): Bitmap {
        val degrees = when (jpegOrientation(bytes)) {
            6 -> 90f
            3 -> 180f
            8 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /** JPEG APP1 orientation; 1 when the payload is not a tagged JPEG. */
    internal fun jpegOrientation(bytes: ByteArray): Int {
        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return 1
        var offset = 2
        while (offset + 4 <= bytes.size) {
            if (bytes[offset] != 0xFF.toByte()) return 1
            val marker = bytes[offset + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) return 1
            val length = ((bytes[offset + 2].toInt() and 0xFF) shl 8) or (bytes[offset + 3].toInt() and 0xFF)
            if (length < 2 || offset + 2 + length > bytes.size) return 1
            if (marker == 0xE1) {
                val start = offset + 4
                val end = offset + 2 + length
                val orientation = exifOrientation(bytes, start, end)
                if (orientation != null) return orientation
            }
            offset += 2 + length
        }
        return 1
    }

    private fun exifOrientation(bytes: ByteArray, start: Int, end: Int): Int? {
        if (end - start < 14) return null
        val header = String(bytes, start, 4, Charsets.US_ASCII)
        if (header != "Exif") return null
        val tiff = start + 6
        if (tiff + 8 > end) return null
        val little = bytes[tiff] == 'I'.code.toByte() && bytes[tiff + 1] == 'I'.code.toByte()
        val big = bytes[tiff] == 'M'.code.toByte() && bytes[tiff + 1] == 'M'.code.toByte()
        if (!little && !big) return null
        fun u16(at: Int): Int {
            val a = bytes[at].toInt() and 0xFF
            val b = bytes[at + 1].toInt() and 0xFF
            return if (little) a or (b shl 8) else (a shl 8) or b
        }
        fun u32(at: Int): Int {
            val a = bytes[at].toInt() and 0xFF
            val b = bytes[at + 1].toInt() and 0xFF
            val c = bytes[at + 2].toInt() and 0xFF
            val d = bytes[at + 3].toInt() and 0xFF
            return if (little) {
                a or (b shl 8) or (c shl 16) or (d shl 24)
            } else {
                (a shl 24) or (b shl 16) or (c shl 8) or d
            }
        }
        val ifd = tiff + u32(tiff + 4)
        if (ifd + 2 > end) return null
        val count = u16(ifd)
        var entry = ifd + 2
        repeat(count) {
            if (entry + 12 > end) return null
            if (u16(entry) == 0x0112) {
                val value = u16(entry + 8)
                return if (value in 1..8) value else 1
            }
            entry += 12
        }
        return null
    }
}

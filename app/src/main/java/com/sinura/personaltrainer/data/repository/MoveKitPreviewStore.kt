package com.sinura.personaltrainer.data.repository

import android.content.Context
import com.sinura.personaltrainer.data.backup.NetworkChecker
import com.sinura.personaltrainer.domain.MoveKitPreview
import com.sinura.personaltrainer.logging.AppLog
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * On-device cache for MoveKit evaluation clips.
 *
 * The MP4s stay off the APK. The first successful play writes the file under
 * cacheDir; later opens read that file. A miss, a timeout, or no network
 * leaves the caller on the bundled poster.
 */
class MoveKitPreviewStore(context: Context) {
    private val app = context.applicationContext
    private val dir = File(app.cacheDir, CACHE_DIR)

    fun cachedFile(slug: String): File? {
        val file = fileFor(slug)
        return file.takeIf { it.isFile && it.length() > MIN_BYTES }
    }

    fun isOnline(): Boolean = NetworkChecker(app).isOnline()

    fun ensureCached(preview: MoveKitPreview): File? {
        cachedFile(preview.slug)?.let { return it }
        if (!isOnline()) return null
        if (!dir.exists() && !dir.mkdirs()) return null
        val target = fileFor(preview.slug)
        val tmp = File(dir, "${preview.slug}.part")
        return try {
            download(preview.previewUrl, tmp)
            if (tmp.length() <= MIN_BYTES) {
                tmp.delete()
                null
            } else {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                cachedFile(preview.slug)
            }
        } catch (error: Exception) {
            AppLog.w(TAG, "MoveKit preview ${preview.slug} did not cache", error)
            tmp.delete()
            null
        }
    }

    private fun fileFor(slug: String): File = File(dir, "$slug.mp4")

    private fun download(url: String, target: File) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            connection.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "PT/MoveKitPreview"
        const val CACHE_DIR = "movekit-previews"
        const val MIN_BYTES = 1024L
    }
}

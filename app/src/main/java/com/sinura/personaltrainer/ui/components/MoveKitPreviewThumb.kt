package com.sinura.personaltrainer.ui.components

import android.graphics.BitmapFactory
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.sinura.personaltrainer.data.repository.MoveKitPreviewStore
import com.sinura.personaltrainer.domain.MoveKitPreviewCatalog
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.LocalReducedMotion
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.Radius
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MoveKitPreviewTags {
    const val PREVIEW = "movekit-preview"
    const val FALLBACK = "movekit-preview-fallback"
}

/**
 * Test seam for JVM renders. Production leaves every field at its default.
 *
 * Robolectric cannot play the remote MP4, so a render that must show the
 * looping preview supplies [testFramePath]. [forceOffline] pins the poster
 * fallback.
 */
object MoveKitPreviewRuntime {
    @Volatile var forceOffline: Boolean = false
    @Volatile var testFramePath: String? = null
}

/**
 * Guide-slot picture: MoveKit loop when the clip is ready, otherwise the
 * bundled poster. Same square as [CatalogStillThumb].
 */
@Composable
fun MoveKitPreviewThumb(
    exerciseId: String,
    imageKey: String?,
    modifier: Modifier = Modifier,
    size: Dp = ThumbSize.guide,
    fill: Boolean = false,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val preview = MoveKitPreviewCatalog.previewFor(exerciseId)
    val context = LocalContext.current
    val store = remember(context) { MoveKitPreviewStore(context) }
    val reduced = LocalReducedMotion.current
    var clip by remember(exerciseId) { mutableStateOf(preview?.let { store.cachedFile(it.slug) }) }
    var failed by remember(exerciseId) { mutableStateOf(false) }
    var videoView by remember(exerciseId) { mutableStateOf<VideoView?>(null) }
    val testFrame = MoveKitPreviewRuntime.testFramePath
    val offline = MoveKitPreviewRuntime.forceOffline || reduced || preview == null
    val showVideo = !offline && !failed && clip != null && testFrame == null
    val showTestFrame = !offline && testFrame != null

    LaunchedEffect(exerciseId, preview?.slug, offline, testFrame) {
        if (preview == null || offline || testFrame != null) return@LaunchedEffect
        val ready = withContext(Dispatchers.IO) { store.ensureCached(preview) }
        if (ready == null) {
            failed = true
        } else {
            clip = ready
        }
    }

    val shape = RoundedCornerShape(Radius.xs)
    val tag = if (showVideo || showTestFrame) {
        MoveKitPreviewTags.PREVIEW
    } else {
        MoveKitPreviewTags.FALLBACK
    }
    val sized = if (fill) modifier.fillMaxSize() else modifier.size(size)
    Box(
        modifier = sized
            .clip(shape)
            .background(Pit)
            .then(if (fill) Modifier else Modifier.border(Metrics.hairline, Hairline, shape))
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        CatalogStillThumb(
            imageKey = imageKey,
            size = size,
            exerciseId = exerciseId,
            forceCatalog = true,
            framed = false,
            fill = fill,
            contentScale = contentScale,
        )
        if (showTestFrame) {
            val frame = remember(testFrame) { decodeFrame(testFrame) }
            frame?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (fill) Modifier else Modifier.padding(Metrics.space1)),
                    contentScale = contentScale,
                )
            }
        }
        if (showVideo) {
            val path = clip!!.absolutePath
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        videoView = this
                        setVideoPath(path)
                        setOnPreparedListener { player ->
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            failed = true
                            true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    if (!view.isPlaying) {
                        view.setVideoPath(path)
                        view.start()
                    }
                },
            )
            DisposableEffect(path) {
                onDispose {
                    videoView?.stopPlayback()
                    videoView = null
                }
            }
        }
    }
}

private fun decodeFrame(path: String?): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.isFile) return null
    return BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
}

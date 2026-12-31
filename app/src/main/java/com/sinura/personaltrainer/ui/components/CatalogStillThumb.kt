package com.sinura.personaltrainer.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.sinura.personaltrainer.domain.MoveKitPreviewCatalog
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.Radius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Catalog still keyed by drawable name, for micro-routine and walk-in strips.
 *
 * When [exerciseId] is set, gym-tied and exercise-wide files win over the
 * catalog still, matching [ExerciseThumb].
 */
@Composable
fun CatalogStillThumb(
    imageKey: String?,
    modifier: Modifier = Modifier,
    size: Dp = ThumbSize.row,
    exerciseId: String? = null,
    forceCatalog: Boolean = false,
    playPreview: Boolean = false,
    framed: Boolean = true,
    fill: Boolean = false,
    contentScale: ContentScale = ContentScale.Fit,
) {
    if (playPreview && exerciseId != null && MoveKitPreviewCatalog.hasPreview(exerciseId)) {
        MoveKitPreviewThumb(
            exerciseId = exerciseId,
            imageKey = imageKey,
            modifier = modifier,
            size = size,
            fill = fill,
            contentScale = contentScale,
        )
        return
    }
    val art = keyedArtwork(imageKey)
    val resources = LocalResources.current
    val gymId = LocalExerciseGymId.current
    val media = LocalExerciseMediaStore.current
    val revision = media?.revision?.collectAsStateWithLifecycle()?.value ?: 0L
    val filePath = if (!forceCatalog && exerciseId != null) {
        media?.resolve(exerciseId, gymId, imageKey)?.filePath
    } else {
        null
    }
    val still by produceState<ImageBitmap?>(
        initialValue = art?.let { ThumbCache.peek(it, ThumbCache.THUMB_SAMPLE) },
        key1 = art,
        key2 = filePath,
        key3 = revision,
    ) {
        val fromFile = filePath?.let { path ->
            withContext(Dispatchers.IO) {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            }
        }
        value = fromFile ?: art?.let { ThumbCache.load(resources, it, ThumbCache.THUMB_SAMPLE) }
    }
    val shape = RoundedCornerShape(Radius.xs)
    val sized = if (fill) modifier.fillMaxSize() else modifier.size(size)
    val frame = if (framed) {
        sized
            .clip(shape)
            .background(Pit)
            .border(Metrics.hairline, Hairline, shape)
            .clearAndSetSemantics { }
    } else {
        sized.clearAndSetSemantics { }
    }
    Box(
        modifier = frame,
        contentAlignment = Alignment.Center,
    ) {
        still?.let { bitmap ->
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
}

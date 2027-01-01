package com.sinura.personaltrainer.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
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
import kotlin.math.abs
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
    trimLetterbox: Boolean = false,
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
    val trimmed = remember(still, trimLetterbox) {
        val bitmap = still ?: return@remember null
        if (trimLetterbox) trimLetterboxBars(bitmap) else bitmap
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
    BoxWithConstraints(
        modifier = frame,
        contentAlignment = Alignment.Center,
    ) {
        val destWidth = constraints.maxWidth
        val destHeight = constraints.maxHeight
        val shown = remember(trimmed, trimLetterbox, destWidth, destHeight) {
            val bitmap = trimmed ?: return@remember null
            if (!trimLetterbox) return@remember bitmap
            cropToFigure(bitmap, destWidth, destHeight)
        }
        shown?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (fill) Modifier else Modifier.padding(Metrics.space1)),
                contentScale = if (trimLetterbox) ContentScale.Crop else contentScale,
            )
        }
    }
}

/**
 * MoveKit posters ship as a square with black bars above and below a
 * light studio band. Temper stills are dark edge to edge, so a light
 * midline is the signal that the bars are letterboxing rather than art.
 */
internal fun trimLetterboxBars(bitmap: ImageBitmap): ImageBitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)
    val trim = letterboxTrim(width, height, pixels) ?: return bitmap
    val cropped = Bitmap.createBitmap(
        bitmap.asAndroidBitmap(),
        0,
        trim.top,
        width,
        trim.bottom - trim.top + 1,
    )
    return cropped.asImageBitmap()
}

/**
 * Today tiles reject letterboxing. A MoveKit poster loses its black bars,
 * then crops to the figure at the tile's aspect so [ContentScale.Crop]
 * fills the tile without punching in on the torso. Dark Temper stills
 * take the same crop.
 */
internal fun prepareTileStill(
    bitmap: ImageBitmap,
    destWidth: Int = bitmap.width,
    destHeight: Int = bitmap.height,
): ImageBitmap = cropToFigure(trimLetterboxBars(bitmap), destWidth, destHeight)

internal fun cropToFigure(
    bitmap: ImageBitmap,
    destWidth: Int = bitmap.width,
    destHeight: Int = bitmap.height,
): ImageBitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)
    val crop = figureCropRect(width, height, pixels, destWidth, destHeight) ?: return bitmap
    if (crop.left == 0 && crop.top == 0 && crop.right == width - 1 && crop.bottom == height - 1) {
        return bitmap
    }
    val cropped = Bitmap.createBitmap(
        bitmap.asAndroidBitmap(),
        crop.left,
        crop.top,
        crop.right - crop.left + 1,
        crop.bottom - crop.top + 1,
    )
    return cropped.asImageBitmap()
}

internal fun figureCropRect(
    width: Int,
    height: Int,
    pixels: IntArray,
    destWidth: Int = width,
    destHeight: Int = height,
): FigureBounds? {
    val figure = figureBounds(width, height, pixels) ?: return null
    val span = maxOf(figure.right - figure.left, figure.bottom - figure.top)
    val pad = maxOf(4, (span * FIGURE_CROP_PAD).toInt())
    val figLeft = (figure.left - pad).coerceAtLeast(0)
    val figTop = (figure.top - pad).coerceAtLeast(0)
    val figRight = (figure.right + pad).coerceAtMost(width - 1)
    val figBottom = (figure.bottom + pad).coerceAtMost(height - 1)
    val figW = (figRight - figLeft + 1).toFloat()
    val figH = (figBottom - figTop + 1).toFloat()
    val aspect = if (destWidth > 0 && destHeight > 0 && destWidth != Int.MAX_VALUE && destHeight != Int.MAX_VALUE) {
        destWidth.toFloat() / destHeight.toFloat()
    } else {
        figW / figH
    }
    var cropW = figW
    var cropH = figH
    if (cropW / cropH < aspect) {
        cropW = cropH * aspect
    } else {
        cropH = cropW / aspect
    }
    if (cropW > width) {
        cropW = width.toFloat()
        cropH = (cropW / aspect).coerceAtMost(height.toFloat())
    }
    if (cropH > height) {
        cropH = height.toFloat()
        cropW = (cropH * aspect).coerceAtMost(width.toFloat())
    }
    val square = destWidth > 0 && destHeight > 0 && abs(aspect - 1f) < 0.08f
    if (square) {
        val occupyW = figW / cropW
        val occupyH = figH / cropH
        val emptier = minOf(occupyW, occupyH)
        val fuller = maxOf(occupyW, occupyH)
        if (emptier < SQUARE_FILL_FLOOR && fuller > 0.75f) {
            val zoom = (SQUARE_FILL_TARGET / emptier).coerceAtMost(SQUARE_FILL_ZOOM_CAP)
            val side = (minOf(cropW, cropH) / zoom)
                .coerceAtLeast(1f)
                .coerceAtMost(minOf(width, height).toFloat())
            cropW = side
            cropH = side
        }
    }
    val cw = cropW.toInt().coerceIn(1, width)
    val ch = cropH.toInt().coerceIn(1, height)
    val cx = (figLeft + figRight) / 2f
    val cy = (figTop + figBottom) / 2f
    val left = (cx - cw / 2f).toInt().coerceIn(0, width - cw)
    val top = (cy - ch / 2f).toInt().coerceIn(0, height - ch)
    return FigureBounds(
        left = left,
        top = top,
        right = left + cw - 1,
        bottom = top + ch - 1,
    )
}

internal data class LetterboxTrim(val top: Int, val bottom: Int)

/** MoveKit posters keep a small figure in a wide studio band after the bars come off. */
internal const val MOVEKIT_FIGURE_ZOOM = 1.2f

/** Zoom until the figure covers this much of the emptier tile axis. */
internal const val FIGURE_FILL_TARGET = 0.92f

/** Cap so a narrow standing pose still reads as the whole movement. */
internal const val FIGURE_FILL_ZOOM_CAP = 2f

/** Studio margin kept around a cropped figure so Crop does not clip the plates. */
internal const val FIGURE_CROP_PAD = 0.10f

/** Square thumbs zoom a tall narrow still until the figure fills the thumb. */
internal const val SQUARE_FILL_FLOOR = 0.55f

internal const val SQUARE_FILL_TARGET = 0.62f

internal const val SQUARE_FILL_ZOOM_CAP = 3.2f

/** Drop the MoveKit watermark and corner logo; they are far smaller than the figure. */
internal const val FIGURE_COMPONENT_SHARE = 0.08f

internal data class FigureBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

internal fun figureZoom(requested: Float, trimLetterbox: Boolean, width: Int, height: Int): Float {
    val moveKit = trimLetterbox && width > height
    return maxOf(requested, if (moveKit) MOVEKIT_FIGURE_ZOOM else 1f)
}

internal fun figureBounds(bitmap: ImageBitmap): FigureBounds? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)
    return figureBounds(width, height, pixels)
}

internal fun figureBounds(width: Int, height: Int, pixels: IntArray): FigureBounds? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null
    val lightStudio = lightFrac(width, height, pixels, height / 2) >= 0.35f
    fun isFigure(color: Int): Boolean {
        val red = channel(color, 16)
        val green = channel(color, 8)
        val blue = channel(color, 0)
        return if (lightStudio) {
            minOf(red, green, blue) < 190 || (red > green + 25 && red > blue + 15)
        } else {
            maxOf(red, green, blue) > 40
        }
    }
    val seen = BooleanArray(width * height)
    val stack = IntArray(width * height)
    val components = ArrayList<Pair<Int, FigureBounds>>()
    for (start in pixels.indices) {
        if (seen[start] || !isFigure(pixels[start])) continue
        var topIndex = 0
        stack[topIndex++] = start
        seen[start] = true
        var left = start % width
        var right = left
        var top = start / width
        var bottom = top
        var size = 0
        while (topIndex > 0) {
            val index = stack[--topIndex]
            size++
            val x = index % width
            val y = index / width
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
            val neighbors = intArrayOf(index - 1, index + 1, index - width, index + width)
            for (next in neighbors) {
                if (next !in pixels.indices || seen[next] || !isFigure(pixels[next])) continue
                val nx = next % width
                if (abs(nx - x) > 1) continue
                seen[next] = true
                stack[topIndex++] = next
            }
        }
        components.add(size to FigureBounds(left = left, top = top, right = right, bottom = bottom))
    }
    val largest = components.maxOfOrNull { it.first } ?: return null
    val floor = maxOf(4, (width * height) / 800)
    val keepMin = maxOf(floor, (largest * FIGURE_COMPONENT_SHARE).toInt())
    val kept = components.filter { it.first >= keepMin }
    if (kept.isEmpty()) return null
    return FigureBounds(
        left = kept.minOf { it.second.left },
        top = kept.minOf { it.second.top },
        right = kept.maxOf { it.second.right },
        bottom = kept.maxOf { it.second.bottom },
    )
}

internal fun fillZoom(
    requested: Float,
    trimLetterbox: Boolean,
    bitmapWidth: Int,
    bitmapHeight: Int,
    destWidth: Int,
    destHeight: Int,
    figure: FigureBounds?,
): Float {
    val base = figureZoom(requested, trimLetterbox, bitmapWidth, bitmapHeight)
    if (!trimLetterbox || figure == null) return base
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || destWidth <= 0 || destHeight <= 0) return base
    if (destWidth == Int.MAX_VALUE || destHeight == Int.MAX_VALUE) return base
    val scale = maxOf(destWidth / bitmapWidth.toFloat(), destHeight / bitmapHeight.toFloat())
    val figureWidth = (figure.right - figure.left + 1) * scale
    val figureHeight = (figure.bottom - figure.top + 1) * scale
    val occupyWidth = minOf(figureWidth, destWidth.toFloat()) / destWidth
    val occupyHeight = minOf(figureHeight, destHeight.toFloat()) / destHeight
    val emptier = minOf(occupyWidth, occupyHeight).coerceAtLeast(0.05f)
    val needed = FIGURE_FILL_TARGET / emptier
    return maxOf(base, needed).coerceAtMost(FIGURE_FILL_ZOOM_CAP)
}

private fun channel(color: Int, shift: Int): Int = (color shr shift) and 0xFF

private fun lightFrac(width: Int, height: Int, pixels: IntArray, y: Int): Float {
    if (y !in 0 until height) return 0f
    var light = 0
    val row = y * width
    for (x in 0 until width) {
        val color = pixels[row + x]
        if (channel(color, 16) > 180 && channel(color, 8) > 180 && channel(color, 0) > 180) light++
    }
    return light / width.toFloat()
}

internal fun letterboxTrim(width: Int, height: Int, pixels: IntArray): LetterboxTrim? {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return null
    fun darkFrac(y: Int): Float {
        var dark = 0
        val row = y * width
        for (x in 0 until width) {
            val color = pixels[row + x]
            if (channel(color, 16) < 18 && channel(color, 8) < 18 && channel(color, 0) < 18) dark++
        }
        return dark / width.toFloat()
    }
    if (lightFrac(width, height, pixels, height / 2) < 0.35f) return null
    var top = 0
    while (top < height && darkFrac(top) > 0.85f) top++
    var bottom = height - 1
    while (bottom >= top && darkFrac(bottom) > 0.85f) bottom--
    val kept = bottom - top + 1
    if (top == 0 && bottom == height - 1) return null
    if (kept < height / 3) return null
    return LetterboxTrim(top = top, bottom = bottom)
}

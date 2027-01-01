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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
        if (trimLetterbox) prepareTileStill(bitmap) else bitmap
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
        val shown = trimmed
        shown?.let { bitmap ->
            val figure = remember(bitmap, trimLetterbox) {
                if (trimLetterbox) figureBounds(bitmap) else null
            }
            val zoom = if (trimLetterbox) {
                tileFitZoom(
                    bitmapWidth = bitmap.width,
                    bitmapHeight = bitmap.height,
                    destWidth = destWidth,
                    destHeight = destHeight,
                    figure = figure,
                )
            } else {
                1f
            }
            val focus = tileFocus(
                bitmapWidth = bitmap.width,
                bitmapHeight = bitmap.height,
                destWidth = destWidth,
                destHeight = destHeight,
                figure = figure,
            )
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (fill) Modifier else Modifier.padding(Metrics.space1))
                    .clipToBounds()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        transformOrigin = focus
                    },
                contentScale = if (trimLetterbox) ContentScale.Fit else contentScale,
                filterQuality = FilterQuality.High,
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
 * Today tiles reject letterboxing and torso punch-in. A MoveKit poster
 * loses its black bars and sits on the studio gray. A dark Temper still
 * keeps its figure and swaps the black field for that same gray. The
 * tile then fits the whole figure, with zoom capped at [TILE_ZOOM_CAP].
 */
internal fun prepareTileStill(bitmap: ImageBitmap): ImageBitmap {
    val trimmed = trimLetterboxBars(bitmap)
    return paintStudioField(trimmed)
}

/** Largest zoom that still keeps the whole figure inside the tile. */
internal const val TILE_ZOOM_CAP = 1.15f

/** Near-black field on a Temper still. The figure itself sits above this. */
internal const val TEMPER_FIELD_MAX = 22

internal fun tileFitZoom(
    bitmapWidth: Int,
    bitmapHeight: Int,
    destWidth: Int,
    destHeight: Int,
    figure: FigureBounds?,
): Float {
    if (figure == null) return 1f
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || destWidth <= 0 || destHeight <= 0) return 1f
    if (destWidth == Int.MAX_VALUE || destHeight == Int.MAX_VALUE) return 1f
    val fit = minOf(destWidth / bitmapWidth.toFloat(), destHeight / bitmapHeight.toFloat())
    val drawnW = bitmapWidth * fit
    val drawnH = bitmapHeight * fit
    val originX = (destWidth - drawnW) / 2f
    val originY = (destHeight - drawnH) / 2f
    val left = originX + figure.left * fit
    val top = originY + figure.top * fit
    val right = originX + (figure.right + 1) * fit
    val bottom = originY + (figure.bottom + 1) * fit
    val focusX = (left + right) / 2f
    val focusY = (top + bottom) / 2f
    val pad = 2f
    fun axisCap(near: Float, far: Float, focus: Float, limit: Float): Float {
        val before = (focus - near).coerceAtLeast(0.5f)
        val after = (far - focus).coerceAtLeast(0.5f)
        val roomBefore = (focus - pad).coerceAtLeast(0.5f)
        val roomAfter = (limit - pad - focus).coerceAtLeast(0.5f)
        return minOf(roomBefore / before, roomAfter / after)
    }
    val safe = minOf(
        axisCap(left, right, focusX, destWidth.toFloat()),
        axisCap(top, bottom, focusY, destHeight.toFloat()),
    )
    if (safe < 1.01f) return 1f
    return safe.coerceAtMost(TILE_ZOOM_CAP)
}

internal fun tileFocus(
    bitmapWidth: Int,
    bitmapHeight: Int,
    destWidth: Int,
    destHeight: Int,
    figure: FigureBounds?,
): TransformOrigin {
    if (figure == null || bitmapWidth <= 0 || bitmapHeight <= 0 || destWidth <= 0 || destHeight <= 0) {
        return TransformOrigin.Center
    }
    if (destWidth == Int.MAX_VALUE || destHeight == Int.MAX_VALUE) return TransformOrigin.Center
    val fit = minOf(destWidth / bitmapWidth.toFloat(), destHeight / bitmapHeight.toFloat())
    val drawnW = bitmapWidth * fit
    val drawnH = bitmapHeight * fit
    val originX = (destWidth - drawnW) / 2f
    val originY = (destHeight - drawnH) / 2f
    val focusX = originX + ((figure.left + figure.right + 1) / 2f) * fit
    val focusY = originY + ((figure.top + figure.bottom + 1) / 2f) * fit
    return TransformOrigin(
        pivotFractionX = (focusX / destWidth).coerceIn(0f, 1f),
        pivotFractionY = (focusY / destHeight).coerceIn(0f, 1f),
    )
}

internal fun paintStudioField(bitmap: ImageBitmap): ImageBitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)
    val studio = studioFieldColor(width, height, pixels)
    val lightStudio = lightFrac(width, height, pixels, height / 2) >= 0.35f
    if (lightStudio) {
        for (i in pixels.indices) {
            if (isStudioPixel(pixels[i])) pixels[i] = studio
        }
    } else {
        floodTemperField(width, height, pixels, studio)
    }
    val painted = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    painted.setPixels(pixels, 0, width, 0, 0, width, height)
    return painted.asImageBitmap()
}

private fun studioFieldColor(width: Int, height: Int, pixels: IntArray): Int {
    var red = 0
    var green = 0
    var blue = 0
    var count = 0
    val y = height / 2
    val row = y * width
    for (x in 0 until width) {
        val color = pixels[row + x]
        if (!isStudioPixel(color)) continue
        red += channel(color, 16)
        green += channel(color, 8)
        blue += channel(color, 0)
        count++
    }
    if (count == 0) return 0xFFE6E6E6.toInt()
    return (0xFF shl 24) or ((red / count) shl 16) or ((green / count) shl 8) or (blue / count)
}

private fun isStudioPixel(color: Int): Boolean {
    val red = channel(color, 16)
    val green = channel(color, 8)
    val blue = channel(color, 0)
    return minOf(red, green, blue) > 200 && maxOf(red, green, blue) - minOf(red, green, blue) < 24
}

private fun floodTemperField(width: Int, height: Int, pixels: IntArray, studio: Int) {
    val seen = BooleanArray(pixels.size)
    val stack = IntArray(pixels.size)
    var top = 0
    fun offer(index: Int) {
        if (index !in pixels.indices || seen[index]) return
        if (maxOf(channel(pixels[index], 16), channel(pixels[index], 8), channel(pixels[index], 0)) > TEMPER_FIELD_MAX) {
            return
        }
        seen[index] = true
        stack[top++] = index
    }
    for (x in 0 until width) {
        offer(x)
        offer((height - 1) * width + x)
    }
    for (y in 0 until height) {
        offer(y * width)
        offer(y * width + width - 1)
    }
    while (top > 0) {
        val index = stack[--top]
        pixels[index] = studio
        val x = index % width
        if (x > 0) offer(index - 1)
        if (x < width - 1) offer(index + 1)
        if (index >= width) offer(index - width)
        if (index + width < pixels.size) offer(index + width)
    }
}

internal data class LetterboxTrim(val top: Int, val bottom: Int)

/** Drop the MoveKit watermark and corner logo; they are far smaller than the figure. */
internal const val FIGURE_COMPONENT_SHARE = 0.08f

internal data class FigureBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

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

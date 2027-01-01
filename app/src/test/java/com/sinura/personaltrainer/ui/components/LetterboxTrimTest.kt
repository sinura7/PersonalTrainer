package com.sinura.personaltrainer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterboxTrimTest {
    @Test
    fun moveKitLightBandDropsBlackBars() {
        val width = 8
        val height = 12
        val pixels = IntArray(width * height) { index ->
            val y = index / width
            if (y < 3 || y > 8) BLACK else LIGHT
        }
        val trim = letterboxTrim(width, height, pixels)
        assertEquals(3, trim?.top)
        assertEquals(8, trim?.bottom)
    }

    @Test
    fun temperDarkStillKeepsTheFullFrame() {
        val width = 8
        val height = 12
        val pixels = IntArray(width * height) { BLACK }
        assertNull(letterboxTrim(width, height, pixels))
    }

    @Test
    fun moveKitBandZoomsAndTemperStillKeepsTheRequestedScale() {
        assertEquals(1.2f, figureZoom(requested = 1f, trimLetterbox = true, width = 256, height = 142))
        assertEquals(1f, figureZoom(requested = 1f, trimLetterbox = true, width = 256, height = 256))
        assertEquals(1.25f, figureZoom(requested = 1.25f, trimLetterbox = true, width = 256, height = 142))
        assertEquals(1f, figureZoom(requested = 1f, trimLetterbox = false, width = 256, height = 142))
    }

    @Test
    fun lightStudioFigureBoundsIgnoreTheWhiteMargin() {
        val width = 10
        val height = 8
        val pixels = IntArray(width * height) { LIGHT }
        for (y in 2..5) {
            for (x in 4..6) {
                pixels[y * width + x] = FIGURE
            }
        }
        val bounds = figureBounds(width, height, pixels)
        assertEquals(4, bounds?.left)
        assertEquals(2, bounds?.top)
        assertEquals(6, bounds?.right)
        assertEquals(5, bounds?.bottom)
    }

    @Test
    fun narrowFigureZoomsUntilItFillsTheTile() {
        val zoom = fillZoom(
            requested = 1f,
            trimLetterbox = true,
            bitmapWidth = 256,
            bitmapHeight = 256,
            destWidth = 144,
            destHeight = 144,
            figure = FigureBounds(left = 93, top = 8, right = 161, bottom = 232),
        )
        assertEquals(2f, zoom)
    }

    @Test
    fun watermarkAndCornerLogoStayOutOfTheFigureBounds() {
        val width = 20
        val height = 12
        val pixels = IntArray(width * height) { LIGHT }
        for (y in 2..8) {
            for (x in 6..10) {
                pixels[y * width + x] = FIGURE
            }
        }
        pixels[10 * width + 17] = FIGURE
        pixels[10 * width + 18] = FIGURE
        pixels[3 * width + 16] = FIGURE
        val bounds = figureBounds(width, height, pixels)
        assertEquals(6, bounds?.left)
        assertEquals(2, bounds?.top)
        assertEquals(10, bounds?.right)
        assertEquals(8, bounds?.bottom)
    }

    @Test
    fun figureCropKeepsASmallStudioMargin() {
        val width = 20
        val height = 12
        val pixels = IntArray(width * height) { LIGHT }
        for (y in 3..8) {
            for (x in 7..11) {
                pixels[y * width + x] = FIGURE
            }
        }
        val crop = figureCropRect(width, height, pixels, destWidth = 20, destHeight = 12)
        assertEquals(0, crop?.top)
        assertEquals(11, crop?.bottom)
        assertEquals(true, crop != null && crop.left <= 7 && crop.right >= 11)
    }

    @Test
    fun figureCropMatchesTheTileAspectAndKeepsTheWholeFigure() {
        val width = 40
        val height = 24
        val pixels = IntArray(width * height) { LIGHT }
        for (y in 4..19) {
            for (x in 17..22) {
                pixels[y * width + x] = FIGURE
            }
        }
        val crop = figureCropRect(width, height, pixels, destWidth = 126, destHeight = 100)
        assertEquals(true, crop != null && crop.top <= 4 && crop.bottom >= 19)
        assertEquals(true, crop != null && crop.left <= 17 && crop.right >= 22)
        val cropW = (crop?.right ?: 0) - (crop?.left ?: 0) + 1
        val cropH = (crop?.bottom ?: 0) - (crop?.top ?: 0) + 1
        assertEquals(1.26f, cropW.toFloat() / cropH.toFloat(), 0.08f)
    }

    @Test
    fun squareThumbZoomsATallNarrowFigureUntilItFills() {
        val width = 40
        val height = 40
        val pixels = IntArray(width * height) { BLACK }
        for (y in 2..37) {
            for (x in 17..22) {
                pixels[y * width + x] = FIGURE
            }
        }
        val crop = figureCropRect(width, height, pixels, destWidth = 144, destHeight = 144)
        val cropW = (crop?.right ?: 0) - (crop?.left ?: 0) + 1
        val cropH = (crop?.bottom ?: 0) - (crop?.top ?: 0) + 1
        assertEquals(true, crop != null && cropW < width && cropH < height)
        assertEquals(cropW, cropH)
        val figureW = 6 + 2 * maxOf(4, (36 * 0.10f).toInt())
        assertEquals(true, figureW.toFloat() / cropW >= 0.55f)
        assertEquals(true, crop != null && crop.left <= 17 && crop.right >= 22)
    }

    @Test
    fun alreadyFilledFigureKeepsTheBaselineZoom() {
        val zoom = fillZoom(
            requested = 1f,
            trimLetterbox = true,
            bitmapWidth = 256,
            bitmapHeight = 142,
            destWidth = 332,
            destHeight = 264,
            figure = FigureBounds(left = 8, top = 4, right = 247, bottom = 137),
        )
        assertEquals(1.2f, zoom)
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val LIGHT = 0xFFE8E8E8.toInt()
        const val FIGURE = 0xFF505050.toInt()
    }
}

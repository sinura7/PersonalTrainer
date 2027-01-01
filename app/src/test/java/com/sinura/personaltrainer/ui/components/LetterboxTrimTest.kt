package com.sinura.personaltrainer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun tileZoomNeverPassesTheCapAndKeepsTheWholeFigure() {
        val zoom = tileFitZoom(
            bitmapWidth = 256,
            bitmapHeight = 142,
            destWidth = 332,
            destHeight = 264,
            figure = FigureBounds(left = 63, top = 13, right = 190, bottom = 137),
        )
        assertTrue(zoom in 1f..TILE_ZOOM_CAP)
        assertEquals(TILE_ZOOM_CAP, zoom, 0.001f)
    }

    @Test
    fun tallFigureStaysAtFitWhenZoomWouldClipHeadOrFeet() {
        val zoom = tileFitZoom(
            bitmapWidth = 256,
            bitmapHeight = 256,
            destWidth = 144,
            destHeight = 144,
            figure = FigureBounds(left = 92, top = 4, right = 162, bottom = 232),
        )
        assertEquals(1f, zoom, 0.001f)
    }

    @Test
    fun squareThumbKeepsAStandingFigureInsideTheThumb() {
        val zoom = tileFitZoom(
            bitmapWidth = 256,
            bitmapHeight = 142,
            destWidth = 144,
            destHeight = 144,
            figure = FigureBounds(left = 92, top = 35, right = 160, bottom = 141),
        )
        assertTrue(zoom in 1f..TILE_ZOOM_CAP)
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val LIGHT = 0xFFE8E8E8.toInt()
        const val FIGURE = 0xFF505050.toInt()
    }
}

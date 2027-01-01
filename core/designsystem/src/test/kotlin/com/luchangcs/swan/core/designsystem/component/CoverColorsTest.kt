package com.luchangcs.swan.core.designsystem.component

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CoverColorsTest {

    @Test
    fun `a blue cover with a small red title stays blue`() {
        val c = coverColorsOf(cover(0xFF1E3A78 to 0.6f, 0xFF2B55A8 to 0.3f, 0xFFF0F0F0 to 0.06f, 0xFFE8202A to 0.04f))
        assertHue(c.dominant, 200f..250f)
        assertHue(c.backdrop, 200f..250f)
        assertHue(c.vibrant, 200f..250f)
        c.swatches.forEach { assertFalse("red in the backdrop: $it", isRed(it)) }
        assertEquals(4, c.swatches.size)
    }

    @Test
    fun `a red face on black gives a dark backdrop with a red glow`() {
        val c = coverColorsOf(cover(0xFF0A0A0A to 0.72f, 0xFFB81E1E to 0.22f, 0xFF5A1010 to 0.06f))
        assertTrue("backdrop ${c.backdrop}", c.backdrop.luminance() < 0.02f)
        assertTrue("main color ${c.dominant}", isRed(c.dominant))
        assertTrue("no red blob in ${c.swatches}", c.swatches.any(::isRed))
        assertTrue(c.brightness < 0.1f)
    }

    @Test
    fun `a blue figure on a white background is blue but counts as bright`() {
        val c = coverColorsOf(cover(0xFFF8F8F8 to 0.6f, 0xFF2058B0 to 0.25f, 0xFF183088 to 0.1f, 0xFFE0A080 to 0.05f))
        assertHue(c.backdrop, 200f..250f)
        assertHue(c.vibrant, 200f..250f)
        assertTrue("brightness ${c.brightness}", c.brightness > 0.5f)
    }

    @Test
    fun `a brown photo is brown, not the colour of its sticker`() {
        // Palette's default filter drops these browns as skin tones, which left only the pink sticker.
        val c = coverColorsOf(cover(0xFF6B4A32 to 0.5f, 0xFF4A3020 to 0.3f, 0xFF8A6A50 to 0.17f, 0xFFE0207A to 0.03f))
        assertHue(c.dominant, 10f..45f)
        assertHue(c.backdrop, 10f..45f)
        c.swatches.forEach { assertHue(it, 10f..45f) }
    }

    @Test
    fun `a grey photo is black and white`() {
        val c = coverColorsOf(cover(0xFF202020 to 0.4f, 0xFF808080 to 0.35f, 0xFFD0D0D0 to 0.25f))
        assertTrue(c.monochrome)
    }

    @Test
    fun `the page under a full cover is a dark, calm version of its edge`() {
        // A vivid blue edge: the page stays blue (not purple), but dark and quiet.
        val blue = coverColorsOf(cover(0xFF1030E0 to 1f)).page(light = false)
        assertHue(blue, 218f..236f)
        assertTrue("lightness of $blue", lab(blue)[0] <= 34)
        assertTrue("chroma of $blue", chroma(blue) <= 34)
        // A white edge of a white cover gives a dark grey page.
        val white = coverColorsOf(cover(0xFFF4F4F4 to 1f)).page(light = false)
        assertTrue("lightness of $white", lab(white)[0] <= 22.5)
        assertTrue("chroma of $white", chroma(white) < 2)
    }

    @Test
    fun `a cream or gold edge gives a brown page, not an olive one`() {
        val c = coverColorsOf(cover(0xFFE0C880 to 1f))
        val page = c.page(light = false)
        assertHue(page, 20f..42f)
        assertTrue("lightness of $page", lab(page)[0] <= 32.5)
    }

    @Test
    fun `kept dark, a white edge gives a page in the cover's own color`() {
        val c = coverColorsOf(cover(0xFFF8F8F8 to 0.6f, 0xFF2058B0 to 0.4f))
        assertTrue("edge ${c.rightEdge}", c.rightEdge!!.luminance() > 0.8f)
        val page = c.page(light = false)
        assertHue(page, 200f..250f)
        assertTrue("chroma of $page", chroma(page) > 10)
    }

    @Test
    fun `a light edge can give a light page in its own color, with dark text on it`() {
        val c = coverColorsOf(cover(0xFFE0C880 to 1f))
        val page = c.page(light = true)
        assertTrue("lightness of $page", lab(page)[0] >= 68)
        assertHue(page, 38f..50f)
        val ink = page.inkOn()
        assertTrue("ink $ink", ink.luminance() < 0.05f)
        assertTrue("contrast", ColorUtils.calculateContrast(ink.toArgb(), page.toArgb()) >= 7)
        assertEquals(Color.White, c.page(light = false).inkOn())
    }

    @Test
    fun `an edge neither black nor white text reads well on gives a page either reads well on`() {
        listOf(0xFF8A8A8A, 0xFF6E6E6E, 0xFFB07050).forEach { edge ->
            val page = coverColorsOf(cover(edge to 1f)).page(light = true)
            val contrast = ColorUtils.calculateContrast(page.inkOn().toArgb(), page.toArgb())
            assertTrue("contrast $contrast on $page", contrast >= 7)
        }
    }

    @Test
    fun `a black edge gives a black page, not a dark version of the face in the middle`() {
        // A face on black: its skin tone is the cover's main color, but the page continues the black around it.
        val c = coverColorsOf(cover(0xFF050505 to 0.35f, 0xFFD8A888 to 0.3f, 0xFF050505 to 0.35f))
        listOf(c.page(light = true), c.page(light = false)).forEach { page ->
            assertTrue("lightness of $page", lab(page)[0] <= 8)
            assertTrue("chroma of $page", chroma(page) < 5)
        }
    }

    @Test
    fun `the page comes from the bottom and right edges together, the same either way up`() {
        // Blue, with a white caption at the bottom left: the bottom edge alone is mostly white, both edges mostly blue.
        val size = 160
        val pixels = IntArray(size * size) { 0xFF2050C0.toInt() }
        for (y in size - size / 8 until size) for (x in 0 until 100) pixels[y * size + x] = 0xFFF8F8F8.toInt()
        val c = coverColorsOf(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888))
        val page = c.page(light = true)
        assertHue(page, 200f..250f)
        assertTrue("lightness of $page", lab(page)[0] <= 34)
    }

    @Test
    fun `the right edge takes the color covering most of it, not their average`() {
        // Bands across the whole width: the right strip is mostly red with some white and gold.
        val edge = coverColorsOf(cover(0xFFC81E1E to 0.7f, 0xFFF0F0F0 to 0.15f, 0xFFE0B030 to 0.15f)).rightEdge!!
        assertTrue("edge $edge", isRed(edge))
    }

    private fun lab(c: Color) = DoubleArray(3).also { ColorUtils.colorToLAB(c.toArgb(), it) }

    private fun chroma(c: Color) = lab(c).let { hypot(it[1], it[2]) }

    /** A 160 px cover made of horizontal bands of [parts] (color to share of the picture). */
    private fun cover(vararg parts: Pair<Long, Float>): Bitmap {
        val size = 160
        val pixels = IntArray(size * size)
        var row = 0
        parts.forEachIndexed { i, (color, share) ->
            val rows = if (i == parts.lastIndex) size - row else (share * size).toInt()
            pixels.fill(color.toInt(), row * size, (row + rows) * size)
            row += rows
        }
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, size, 0, 0, size, size) }
    }

    private fun hue(c: Color) = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }[0]

    private fun isRed(c: Color) = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }.let { (h, s) -> (h < 10f || h > 340f) && s > 0.3f }

    private fun assertHue(c: Color, range: ClosedFloatingPointRange<Float>) = assertTrue("hue ${hue(c)} of $c not in $range", hue(c) in range)
}

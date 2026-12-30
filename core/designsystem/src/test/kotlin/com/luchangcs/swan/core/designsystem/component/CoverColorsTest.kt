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
    fun `the page beside a cover on its side is a dark, calm version of the cover's right edge`() {
        // A vivid blue edge: the page stays blue, but dark and quiet (a pure blue barely registers as "light").
        val blue = coverColorsOf(cover(0xFF1030E0 to 1f)).rightDeep
        assertHue(blue, 200f..250f)
        assertTrue("lightness of $blue", lab(blue)[0] <= 24.5)
        assertTrue("chroma of $blue", kotlin.math.hypot(lab(blue)[1], lab(blue)[2]) <= 24.5)
        // A white edge gives a near-black page, not a dull grey.
        val white = coverColorsOf(cover(0xFFF4F4F4 to 1f)).rightDeep
        assertTrue("lightness of $white", lab(white)[0] <= 14.5)
    }

    @Test
    fun `the right edge takes the color covering most of it, not their average`() {
        // Bands across the whole width: the right strip is mostly red with some white and gold.
        val edge = coverColorsOf(cover(0xFFC81E1E to 0.7f, 0xFFF0F0F0 to 0.15f, 0xFFE0B030 to 0.15f)).rightEdge!!
        assertTrue("edge $edge", isRed(edge))
    }

    private fun lab(c: Color) = DoubleArray(3).also { ColorUtils.colorToLAB(c.toArgb(), it) }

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

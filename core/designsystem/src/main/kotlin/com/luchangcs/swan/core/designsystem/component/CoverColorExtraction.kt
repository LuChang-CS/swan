package com.luchangcs.swan.core.designsystem.component

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The colors of a cover, chosen by how much of the picture each one takes up, so a blue cover gets a blue backdrop
 * even when a small red title or sticker is its most saturated color.
 *
 * Every pixel counts here, including black, white and skin tones, which Palette's default filter leaves out (a brown
 * photo used to be described by the little bit of pink in its corner). Areas of one hue are added up (Palette splits
 * a blue sky into several blues, while a small red title stays one swatch). Grey, black and white count for less than
 * colors, so a colored subject on a plain background still sets the tone, but a cover that is mostly grey no longer
 * gets a backdrop in the color of its small logo.
 */
fun coverColorsOf(bitmap: Bitmap): CoverColors {
    val bottom = bottomEdgeOf(bitmap)
    val right = rightEdgeOf(bitmap)
    val top = topLuminanceOf(bitmap)
    val pageEdge = pageEdgeOf(bitmap)
    val palette = Palette.from(bitmap).maximumColorCount(PALETTE_COLORS).generate()
    val areas = areasOf(Palette.from(bitmap).maximumColorCount(PALETTE_COLORS).clearFilters().generate().swatches)
    if (areas.isEmpty()) return CoverColors(DEFAULT, DEFAULT, Color(0xFF1B1B21), Color(0xFFF2EEFA), bottomEdge = bottom, rightEdge = right, topLuminance = top, pageEdge = pageEdge)
    val monochrome = areas.filter { it.colorful }.sumOf { it.share.toDouble() } < MONOCHROME_SHARE
    val families = familiesOf(areas, monochrome)
    // The main color is a color whenever the cover has one: a red face on black is a red cover (the black still
    // darkens the backdrop through [backdropOf]).
    val main = (families.firstOrNull { it.colorful && !monochrome } ?: families[0]).color
    val (h, s, l) = hsl(main)
    val lightMuted = (palette.lightMutedSwatch ?: palette.lightVibrantSwatch)?.rgb
        ?.takeIf { c -> families.take(4).any { it.near(c) } }
        ?: ColorUtils.HSLToColor(floatArrayOf(h, min(s, 0.35f), max(l, 0.8f)))
    return CoverColors(
        dominant = Color(main),
        vibrant = Color((if (monochrome) null else accentOf(families, palette)) ?: main),
        darkMuted = Color(ColorUtils.HSLToColor(floatArrayOf(h, min(s, 0.5f), min(l, 0.2f)))),
        lightMuted = Color(lightMuted),
        swatches = backdropOf(families),
        monochrome = monochrome,
        bottomEdge = bottom,
        luminance = areas.sumOf { it.share * ColorUtils.calculateLuminance(it.rgb) }.toFloat(),
        rightEdge = right,
        topLuminance = top,
        pageEdge = pageEdge,
    )
}

private val DEFAULT = Color(0xFF6750F5)
private const val PALETTE_COLORS = 24

/** Colors closer than this (CIE76 ΔE) are one area of the picture that Palette happened to split in two. */
private const val SAME_DELTA_E = 10.0

/** A Palette swatch this close to one of a family's colors belongs to that family. */
private const val NEAR_DELTA_E = 25.0

/** Colored areas whose hues (CIELAB) are at most this far apart count as one color: navy, blue and sky blue. */
private const val HUE_SPAN = 28.0

/** Below this chroma (CIELAB) a color reads as grey, black or white. */
private const val COLORFUL_CHROMA = 9.0

/**
 * Black, grey and white count for this much of their area when picking the colors that characterise a cover: black
 * sets the mood more than a white border does.
 */
private const val DARK_WEIGHT = 0.8f
private const val GREY_WEIGHT = 0.4f
private const val LIGHT_WEIGHT = 0.35f

/** A cover with less than this much colored area is treated as black and white. */
private const val MONOCHROME_SHARE = 0.05

/** Colors taking up less than this part of the cover (by weight) don't make it into the backdrop. */
private const val BACKDROP_MIN_SCORE = 0.06f

/** The accent comes from a colored area at least this big, never from a few pixels. */
private const val ACCENT_MIN_SHARE = 0.03f

/** CIELAB lightness below which a grey counts as black, and above which as white. */
private const val DARK_L = 30.0
private const val LIGHT_L = 70.0

/** One color of the picture and how much of it it covers. */
private class Area(rgb: Int, population: Int, private val total: Int) {
    var rgb = rgb
        private set
    var population = population
        private set
    var lab = labOf(rgb)
        private set

    val share get() = population.toFloat() / total
    val chroma get() = hypot(lab[1], lab[2])
    val hue get() = (Math.toDegrees(atan2(lab[2], lab[1])) + 360) % 360
    val colorful get() = chroma >= COLORFUL_CHROMA

    /** [share], with black, grey and white counting for less and strong colors for more. */
    val weight
        get() = share * when {
            colorful -> 1f + 0.5f * (min(chroma, 80.0) / 80.0).toFloat()
            lab[0] < DARK_L -> DARK_WEIGHT
            lab[0] < LIGHT_L -> GREY_WEIGHT
            else -> LIGHT_WEIGHT
        }

    fun absorb(other: Area) {
        rgb = ColorUtils.blendARGB(rgb, other.rgb, other.population.toFloat() / (population + other.population))
        population += other.population
        lab = labOf(rgb)
    }
}

/** Palette's swatches with near duplicates joined, so each area of the picture is counted once. */
private fun areasOf(swatches: List<Palette.Swatch>): List<Area> {
    val total = swatches.sumOf { it.population }.coerceAtLeast(1)
    val areas = mutableListOf<Area>()
    swatches.sortedByDescending { it.population }.forEach { sw ->
        val area = Area(sw.rgb, sw.population, total)
        areas.firstOrNull { deltaE(it.lab, area.lab) < SAME_DELTA_E }?.absorb(area) ?: areas.add(area)
    }
    return areas
}

/**
 * Areas of one color (a hue for colors, dark / mid / light for greys), largest first, so that a cover's main color is
 * the one covering most of it however many shades it comes in.
 */
private class Family(first: Area, private val monochrome: Boolean) {
    val members = mutableListOf(first)
    val colorful = first.colorful
    private val hue = first.hue
    private val band = bandOf(first)

    fun accepts(a: Area) = a.colorful == colorful && if (colorful) hueDistance(a.hue, hue) <= HUE_SPAN else bandOf(a) == band
    fun near(rgb: Int) = labOf(rgb).let { lab -> members.any { deltaE(it.lab, lab) < NEAR_DELTA_E } }

    val share get() = members.sumOf { it.share.toDouble() }.toFloat()

    /** How much this color characterises the cover; a black-and-white one goes by area alone. */
    val score get() = if (monochrome) share else members.sumOf { it.weight.toDouble() }.toFloat()

    /** The family's average color, by area. */
    val color: Int
        get() {
            var c = members[0].rgb
            var n = members[0].population
            members.drop(1).forEach { m -> c = ColorUtils.blendARGB(c, m.rgb, m.population.toFloat() / (n + m.population)); n += m.population }
            return c
        }

    val isSkinLike get() = hsl(color).let { (h, s) -> h in 10f..37f && s <= 0.82f }

    private fun bandOf(a: Area) = when {
        a.lab[0] < DARK_L -> 0
        a.lab[0] < LIGHT_L -> 1
        else -> 2
    }
}

private fun familiesOf(areas: List<Area>, monochrome: Boolean): List<Family> {
    val families = mutableListOf<Family>()
    areas.sortedByDescending { it.population }.forEach { a ->
        families.firstOrNull { it.accepts(a) }?.members?.add(a) ?: families.add(Family(a, monochrome))
    }
    return families.sortedByDescending { it.score }
}

/**
 * The accent: the most colorful of the cover's larger colors, as Palette's matching vibrant swatch when there is one
 * (a clean color of the picture), made bright and saturated enough to stand out on the dark pages. Skin and brown
 * tones only win when the cover has no other color of a similar size.
 */
private fun accentOf(families: List<Family>, palette: Palette): Int? {
    val family = families.filter { it.colorful && it.share >= ACCENT_MIN_SHARE }.take(4)
        .maxByOrNull { it.score * (0.5f + hsl(it.color)[1]) * if (it.isSkinLike) 0.5f else 1f } ?: return null
    val swatch = listOfNotNull(palette.vibrantSwatch, palette.lightVibrantSwatch, palette.darkVibrantSwatch)
        .map { it.rgb }.firstOrNull { family.near(it) }
    val (h, s, l) = hsl(swatch ?: family.color)
    return ColorUtils.HSLToColor(floatArrayOf(h, max(s, 0.45f), l.coerceIn(0.4f, 0.65f)))
}

/**
 * Four colors for the flowing backdrop, given out in proportion to how much of the cover each color takes up: a
 * cover that is mostly blue gets mostly blue blobs, in its own shades of blue where it has them.
 */
private fun backdropOf(families: List<Family>): List<Color> {
    val total = families.sumOf { it.score.toDouble() }.toFloat().coerceAtLeast(1e-6f)
    val picked = families.filter { it.score / total >= BACKDROP_MIN_SCORE }.take(BLOBS).ifEmpty { families.take(1) }
    val sum = picked.sumOf { it.score.toDouble() }.toFloat()
    val exact = picked.map { it.score / sum * BLOBS }
    val counts = exact.map { it.toInt() }.toMutableList()
    // Largest remainder: the blobs left over go to the colors that were closest to earning one.
    exact.indices.sortedByDescending { exact[it] - counts[it] }.take(BLOBS - counts.sum()).forEach { counts[it]++ }
    val colors = mutableListOf<Color>()
    picked.forEachIndexed { i, family ->
        repeat(counts[i]) { k ->
            // The family's own shades first (a navy and a sky blue), then lighter and darker versions of its color.
            val shade = family.members.getOrNull(k)?.takeIf { k > 0 && it.share >= family.share * 0.15f }?.rgb
            colors += Color(shade ?: SHADES[k].let { (toward, t) -> ColorUtils.blendARGB(family.color, toward, t) })
        }
    }
    return colors
}

private const val BLOBS = 4
private val SHADES = listOf(0 to 0f, 0xFFFFFFFF.toInt() to 0.12f, 0xFF000000.toInt() to 0.2f, 0xFFFFFFFF.toInt() to 0.22f)

/**
 * Average color of the bottom eighth of [bitmap], leaving out the sides that a full-screen cover (narrower than it is
 * tall) crops away.
 */
internal fun bottomEdgeOf(bitmap: Bitmap): Color {
    val w = bitmap.width
    val h = bitmap.height
    val x0 = (w * 0.07f).toInt()
    val width = (w - 2 * x0).coerceAtLeast(1)
    val rows = (h / 8).coerceAtLeast(1)
    return averageOf(bitmap, x0, h - rows, width, rows)
}

/**
 * The main color of the right eighth of [bitmap], where a cover shown full height on the left meets the page: the
 * color that takes up most of that strip rather than its average, which for a busy edge (red, white and gold) is a
 * muddy color found nowhere on the cover.
 */
internal fun rightEdgeOf(bitmap: Bitmap): Color {
    val columns = (bitmap.width / 8).coerceAtLeast(1)
    val strip = Bitmap.createBitmap(bitmap, bitmap.width - columns, 0, columns, bitmap.height)
    val main = Palette.from(strip).maximumColorCount(EDGE_COLORS).clearFilters().generate().dominantSwatch?.rgb
    return main?.let { Color(it) } ?: averageOf(bitmap, bitmap.width - columns, 0, columns, bitmap.height)
}

private const val EDGE_COLORS = 8

/**
 * The main color of the bottom eighth and the right eighth of [bitmap] together: the page of a full-screen cover, which
 * meets the cover at its bottom held upright and at its right on its side, is the same either way.
 */
internal fun pageEdgeOf(bitmap: Bitmap): Color {
    val w = bitmap.width
    val h = bitmap.height
    val rows = (h / 8).coerceAtLeast(1)
    val columns = (w / 8).coerceAtLeast(1)
    val bottom = IntArray(w * rows).also { bitmap.getPixels(it, 0, w, 0, h - rows, w, rows) }
    val right = IntArray(columns * (h - rows)).also { if (h > rows) bitmap.getPixels(it, 0, columns, w - columns, 0, columns, h - rows) }
    val pixels = bottom + right
    val width = columns.coerceAtLeast(1)
    val strip = Bitmap.createBitmap(pixels, width, pixels.size / width, Bitmap.Config.ARGB_8888)
    val main = Palette.from(strip).maximumColorCount(EDGE_COLORS).clearFilters().generate().dominantSwatch?.rgb
    return main?.let { Color(it) } ?: averageOf(bitmap, 0, h - rows, w, rows)
}

/**
 * How light the top eighth of [bitmap] is (0–1), where buttons sit over a full-screen cover held upright: the average
 * luminance of its pixels (not of their average color), leaving out the sides cut off there.
 */
internal fun topLuminanceOf(bitmap: Bitmap): Float {
    val x0 = (bitmap.width * 0.07f).toInt()
    val width = (bitmap.width - 2 * x0).coerceAtLeast(1)
    val rows = (bitmap.height / 8).coerceAtLeast(1)
    val pixels = IntArray(width * rows)
    bitmap.getPixels(pixels, 0, width, x0, 0, width, rows)
    return (pixels.sumOf { ColorUtils.calculateLuminance(it) } / pixels.size).toFloat()
}

private fun averageOf(bitmap: Bitmap, x0: Int, y0: Int, width: Int, height: Int): Color {
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, x0, y0, width, height)
    var r = 0L
    var g = 0L
    var b = 0L
    for (p in pixels) {
        r += (p shr 16) and 0xFF
        g += (p shr 8) and 0xFF
        b += p and 0xFF
    }
    val n = pixels.size
    return Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

private fun labOf(rgb: Int) = DoubleArray(3).also { ColorUtils.colorToLAB(rgb, it) }

private fun deltaE(a: DoubleArray, b: DoubleArray) = ColorUtils.distanceEuclidean(a, b)

private fun hueDistance(a: Double, b: Double) = abs(a - b).let { min(it, 360 - it) }

private fun hsl(rgb: Int) = FloatArray(3).also { ColorUtils.colorToHSL(rgb, it) }

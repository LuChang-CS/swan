package com.luchangcs.swan.core.data.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.SystemFonts
import android.os.LocaleList
import java.util.Locale

/** One of the phone's own fonts that can show Latin text, named after its files ("DancingScript" → "Dancing Script"). */
data class PhoneFont(val key: String, val name: String)

/**
 * The fonts on the phone, taken by their files from the system's font list. Names of font families can't be relied on:
 * some phones (Samsung, or any phone with a font style picked in its settings) give "serif" their regular font, so
 * asking for serif changed nothing, not even for Latin letters.
 *
 * Serif is Noto Serif for Latin, Greek and Cyrillic with the Song-style CJK serif for Chinese and Japanese where the
 * phone has one. The other fonts with Latin letters ([fonts]) are listed to pick from; the phone's regular fonts draw
 * whatever they don't have.
 */
object PhoneFonts {
    private val all: List<Font> by lazy { runCatching { SystemFonts.getAvailableFonts().toList() }.getOrDefault(emptyList()) }

    /** "NotoSerif-Regular.ttf", "NotoSerif-BoldItalic.ttf", "NotoSerif-VF.ttf"; not the other scripts' serifs. */
    private val LATIN_SERIF = Regex("""^(NotoSerif|DroidSerif)(-[A-Za-z]+)?\.(ttf|otf)$""")

    /** "NotoSerifCJK-Regular.ttc", "NotoSerifSC-Regular.otf" and the like. */
    private val CJK_SERIF = Regex("""^NotoSerif(CJK|SC|TC|HK|JP|KR)\w*(-[A-Za-z]+)?\.(ttc|otf|ttf)$""")

    private fun Font.fileName() = file?.name.orEmpty()

    /** The family a font file belongs to: its name up to the style ("DancingScript-Bold.ttf" → "DancingScript"). */
    private fun Font.stem() = fileName().substringBeforeLast('.').substringBefore('-')

    /** One font of each weight and slant. */
    private fun List<Font>.oneEachStyle() = distinctBy { it.style.weight to it.style.slant }

    private val latinSerif: List<Font> by lazy { all.filter { LATIN_SERIF.matches(it.fileName()) }.oneEachStyle() }

    /**
     * The CJK serif for [locale]'s script (Simplified Chinese by default), in each style it has: some phones have
     * more weights for one script only, and borrowing another script's would draw its forms of the characters.
     */
    private fun cjkSerif(locale: Locale): List<Font> {
        val fonts = all.filter { CJK_SERIF.matches(it.fileName()) }
        val wanted = cjkTag(locale)
        return (fonts.filter { it.localeList.has(wanted) }.ifEmpty { fonts.filter { it.localeList.has("zh-Hans") } }.ifEmpty { fonts }).oneEachStyle()
    }

    /** Whether Chinese can be shown in a serif (Song) style on this phone. */
    val hasCjkSerif: Boolean by lazy { all.any { CJK_SERIF.matches(it.fileName()) } }

    /** The serif typeface, or null if the phone has no serif font files at all. */
    fun serif(locale: Locale = Locale.getDefault()): Typeface? = build(latinSerif, cjkSerif(locale))

    /** The phone's font [key] (see [fonts]), or null if it isn't on the phone (any more). */
    fun typeface(key: String): Typeface? = families[key]?.let { build(it) }

    /**
     * The phone's other fonts with Latin letters that look different from its regular font and from serif: no fonts
     * for other scripts, emoji or symbols, and one of each look (a "static" copy of the regular font isn't listed).
     */
    val fonts: List<PhoneFont> by lazy {
        val seen = mutableListOf(glyphs(Typeface.DEFAULT))
        serif()?.let { seen += glyphs(it) }
        families.entries.sortedBy { it.key.lowercase() }.mapNotNull { (key, fonts) ->
            if (key in SERIF_STEMS || fonts.any { f -> f.localeList.nonLatin() }) return@mapNotNull null
            val look = build(fonts)?.let(::glyphs) ?: return@mapNotNull null
            if (seen.any { it.sameAs(look) }) return@mapNotNull null
            seen += look
            PhoneFont(key, displayName(key))
        }
    }

    private val families: Map<String, List<Font>> by lazy { all.groupBy { it.stem() }.filterKeys { it.isNotEmpty() }.mapValues { it.value.oneEachStyle() } }

    private val SERIF_STEMS = setOf("NotoSerif", "DroidSerif")

    private fun build(vararg groups: List<Font>): Typeface? = runCatching {
        val families = groups.filter { it.isNotEmpty() }.map { group -> FontFamily.Builder(group.first()).apply { group.drop(1).forEach(::addFont) }.build() }
        if (families.isEmpty()) return@runCatching null
        Typeface.CustomFallbackBuilder(families.first()).apply {
            families.drop(1).forEach(::addCustomFallback)
            setSystemFallback("sans-serif")
        }.build()
    }.getOrNull()

    /** A few letters drawn in [typeface], to tell fonts apart (and fonts without Latin letters, which fall back). */
    private fun glyphs(typeface: Typeface): Bitmap = Bitmap.createBitmap(160, 64, Bitmap.Config.ALPHA_8).also { b ->
        Canvas(b).drawText("Agy", 4f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = 44f })
    }

    /** "DancingScript" → "Dancing Script", "CarroisGothicSC" → "Carrois Gothic SC". */
    fun displayName(key: String) = key.replace(Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"), " ")

    private fun LocaleList.nonLatin() = (0 until size()).any { i -> get(i).let { l -> l.script.isNotEmpty() && l.script != "Latn" || l.language in CJK_LANGUAGES } }

    private val CJK_LANGUAGES = setOf("zh", "ja", "ko")

    private fun cjkTag(locale: Locale): String = when {
        locale.language == "ja" -> "ja"
        locale.language == "ko" -> "ko"
        locale.language == "zh" && (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) -> "zh-Hant"
        else -> "zh-Hans"
    }

    private fun LocaleList.has(tag: String): Boolean {
        val want = Locale.forLanguageTag(tag)
        return (0 until size()).any { i ->
            val l = get(i)
            l.language == want.language && (want.script.isEmpty() || l.script == want.script || l.script.isEmpty() && want.script == "Hans" && l.country == "CN")
        }
    }
}

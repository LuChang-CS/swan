package com.luchangcs.swan.core.data.skin

import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CornerStyle
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.LyricsSize
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.SeekBarStyle
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.TitleAlign
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * A skin bundles Swan's appearance settings so they can be switched in one tap and shared as a `.swanskin` file
 * (JSON, see docs/skins.md). Every field is optional: a skin only changes what it mentions. Unknown values are
 * ignored, so skins written for newer versions still load.
 */
@Serializable
data class Skin(
    val id: String,
    val name: String,
    /** Optional Chinese name shown when the app language is Chinese. */
    val nameZh: String? = null,
    val author: String? = null,
    val format: Int = FORMAT,
    /** EXPRESSIVE, MINIMAL or VIVID. */
    val style: String? = null,
    /** SYSTEM, LIGHT, DARK or BLACK. */
    val theme: String? = null,
    /** "#RRGGBB", "cover" (colors from the playing cover), "wallpaper" (Android 12+) or "none". */
    val accent: String? = null,
    /** The theme color's backgrounds, mini player and cards as gradients (true) or flat colors (false). */
    val gradients: Boolean? = null,
    /** SYSTEM or SERIF (custom font files aren't part of skins). */
    val font: String? = null,
    /** SMALL, MEDIUM or LARGE. */
    val corners: String? = null,
    /** CARD, VINYL, FULLBLEED, VISUALIZER or LYRICS. */
    val nowPlaying: String? = null,
    /** FLOW, BLUR or SOLID. */
    val background: String? = null,
    /** COVER, THEME or DARK: the page under the full-screen cover. */
    val fullCoverPage: String? = null,
    /** The vinyl style's record has its center hole (true) or not (false). */
    val vinylHole: Boolean? = null,
    /** WAVEFORM, CLASSIC, SQUIGGLE, PILL, DOTS or GLOW. */
    val seekBar: String? = null,
    /** RING, BARS, SCOPE, PARTICLES or NEBULA. */
    val visualizer: String? = null,
    /** SMALL, MEDIUM or LARGE. */
    val lyricsSize: String? = null,
    /** START, CENTER or END. */
    val lyricsAlign: String? = null,
    /** START, CENTER or END: the song's title on Now Playing. */
    val titleAlign: String? = null,
    /** Launcher icon: default, sunset, forest, night or sakura. */
    val icon: String? = null,
) {
    fun displayName(chinese: Boolean): String = if (chinese) nameZh?.takeIf { it.isNotBlank() } ?: name else name

    /** The accent color as ARGB when it's a fixed color. */
    val accentArgb: Long? get() = accent?.let(::parseColor)

    fun applyTo(ui: UiSettings): UiSettings {
        var out = ui
        enumOf<UiStyle>(style)?.let { out = out.copy(style = it) }
        enumOf<ThemeMode>(theme)?.let { out = out.copy(themeMode = it) }
        when (accent?.lowercase()) {
            null -> Unit
            "cover" -> out = out.copy(coverColors = true, wallpaperColors = false, customAccent = null)
            "wallpaper" -> out = out.copy(coverColors = false, wallpaperColors = true, customAccent = null)
            "none" -> out = out.copy(coverColors = false, wallpaperColors = false, customAccent = null)
            else -> accentArgb?.let { out = out.copy(coverColors = false, wallpaperColors = false, customAccent = it) }
        }
        gradients?.let { out = out.copy(gradients = it) }
        // A font file, or one of this phone's fonts, may not be on the phone the skin is shared to.
        enumOf<AppFont>(font)?.takeIf { it != AppFont.CUSTOM && it != AppFont.PHONE }?.let { out = out.copy(appFont = it) }
        (enumOf<CornerStyle>(corners)?.scale ?: corners?.toFloatOrNull())?.let { out = out.copy(cornerScale = CornerStyle.snap(it)) }
        enumOf<NowPlayingStyle>(nowPlaying)?.let { out = out.copy(nowPlayingStyle = it) }
        enumOf<NpBackground>(background)?.let { out = out.copy(npBackground = it) }
        enumOf<FullCoverPage>(fullCoverPage)?.let { out = out.copy(fullCoverPage = it) }
        vinylHole?.let { out = out.copy(vinylHole = it) }
        enumOf<SeekBarStyle>(seekBar)?.let { out = out.copy(seekBarStyle = it) }
        enumOf<VisualizerStyle>(visualizer)?.let { out = out.copy(visualizerStyle = it) }
        enumOf<LyricsSize>(lyricsSize)?.let { out = out.copy(lyricsSize = it) }
        enumOf<LyricsAlign>(lyricsAlign)?.let { out = out.copy(lyricsAlign = it) }
        enumOf<TitleAlign>(titleAlign)?.let { out = out.copy(titleAlign = it) }
        return out
    }

    /** True when applying this skin would change nothing (it's the active look). */
    fun matches(ui: UiSettings): Boolean = applyTo(ui) == ui

    companion object {
        const val FORMAT = 1
        const val EXTENSION = "swanskin"
        val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = false }

        /** Captures the current look as a skin file. */
        fun from(ui: UiSettings, id: String, name: String, icon: String?): Skin = Skin(
            id = id,
            name = name,
            style = ui.style.name,
            theme = ui.themeMode.name,
            accent = when {
                ui.customAccent != null -> "#%06X".format(ui.customAccent and 0xFFFFFF)
                ui.wallpaperColors -> "wallpaper"
                ui.coverColors -> "cover"
                else -> "none"
            },
            gradients = ui.gradients,
            font = ui.appFont.takeIf { it != AppFont.CUSTOM && it != AppFont.PHONE }?.name,
            corners = CornerStyle.entries.firstOrNull { it.scale == ui.cornerScale }?.name ?: "%.2f".format(Locale.ROOT, ui.cornerScale),
            nowPlaying = ui.nowPlayingStyle.name,
            background = ui.npBackground.name,
            fullCoverPage = ui.fullCoverPage.name,
            vinylHole = ui.vinylHole,
            seekBar = ui.seekBarStyle.name,
            visualizer = ui.visualizerStyle.name,
            lyricsSize = ui.lyricsSize.name,
            lyricsAlign = ui.lyricsAlign.name,
            titleAlign = ui.titleAlign.name,
            icon = icon,
        )

        fun parseColor(text: String): Long? {
            val hex = text.trim().removePrefix("#")
            if (hex.length != 6 || hex.any { it.lowercaseChar() !in "0123456789abcdef" }) return null
            return 0xFF000000L or hex.toLong(16)
        }

        private inline fun <reified T : Enum<T>> enumOf(value: String?): T? =
            value?.let { v -> enumValues<T>().firstOrNull { it.name.equals(v.trim(), ignoreCase = true) } }

        val BUILT_IN = listOf(
            Skin("flow", "Flow", "流光", style = "VIVID", theme = "SYSTEM", accent = "cover", font = "SYSTEM", corners = "MEDIUM",
                nowPlaying = "CARD", background = "FLOW", seekBar = "SQUIGGLE", visualizer = "RING", icon = "default"),
            Skin("minimal", "Minimal", "极简", style = "MINIMAL", theme = "SYSTEM", accent = "none", font = "SYSTEM", corners = "SMALL",
                nowPlaying = "CARD", background = "SOLID", seekBar = "CLASSIC", visualizer = "BARS", icon = "default"),
            Skin("vinyl", "Vinyl", "黑胶", style = "EXPRESSIVE", theme = "DARK", accent = "#C8893A", font = "SERIF", corners = "LARGE",
                nowPlaying = "VINYL", background = "BLUR", seekBar = "WAVEFORM", visualizer = "RING", icon = "sunset"),
            Skin("neon", "Neon", "霓虹", style = "VIVID", theme = "BLACK", accent = "#FF3DCB", font = "SYSTEM", corners = "MEDIUM",
                nowPlaying = "VISUALIZER", background = "FLOW", seekBar = "GLOW", visualizer = "NEBULA", icon = "night"),
            Skin("sakura", "Sakura", "樱花", style = "EXPRESSIVE", theme = "LIGHT", accent = "#EC5B92", font = "SYSTEM", corners = "LARGE",
                nowPlaying = "CARD", background = "FLOW", seekBar = "DOTS", visualizer = "PARTICLES", icon = "sakura"),
            Skin("forest", "Forest", "森林", style = "EXPRESSIVE", theme = "SYSTEM", accent = "#2E9D57", font = "SYSTEM", corners = "MEDIUM",
                nowPlaying = "FULLBLEED", background = "BLUR", seekBar = "PILL", visualizer = "BARS", icon = "forest"),
        )
    }
}

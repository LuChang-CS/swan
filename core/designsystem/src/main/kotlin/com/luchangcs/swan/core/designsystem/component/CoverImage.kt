package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.luchangcs.swan.core.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Artwork for a song / album; shows a deterministic gradient placeholder while loading or when missing.
 * [keepPrevious]: for a picture that changes in place (Now Playing, the mini player), the previous artwork stays
 * until the next one is decoded and then cross-fades, instead of flashing the placeholder in between.
 */
@Composable
fun CoverImage(
    artwork: ArtworkRef?,
    seed: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    sizePx: Int = 256,
    keepPrevious: Boolean = false,
) {
    var previousKey by remember { mutableStateOf<coil3.memory.MemoryCache.Key?>(null) }
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (artwork == null) {
            Placeholder(seed)
            // The next song must not fade in from the cover shown before this placeholder.
            if (keepPrevious) androidx.compose.runtime.SideEffect { previousKey = null }
        } else {
            val context = LocalContext.current
            val request = remember(artwork, sizePx) {
                ImageRequest.Builder(context).data(artwork).size(sizePx).apply {
                    if (keepPrevious && previousKey != null) {
                        placeholderMemoryCacheKey(previousKey)
                        crossfade(250)
                    }
                }.build()
            }
            // AsyncImage over a placeholder instead of SubcomposeAsyncImage: no subcomposition per row, which matters
            // in long lists. The placeholder simply stays visible until (or if) the artwork loads.
            var loaded by remember(request) { mutableStateOf(false) }
            var failed by remember(request) { mutableStateOf(false) }
            if (!loaded && (failed || !(keepPrevious && previousKey != null))) Placeholder(seed)
            // A big cover with nothing to show meanwhile (just opened, e.g. from a widget): a small copy decodes much
            // faster (and is often cached by the mini player), so it stands in until the full one is ready.
            if (!loaded && !failed && keepPrevious && previousKey == null && sizePx > PREVIEW_PX) {
                AsyncImage(
                    model = remember(artwork) { ImageRequest.Builder(context).data(artwork).size(PREVIEW_PX).build() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    loaded = true
                    if (keepPrevious) previousKey = state.result.memoryCacheKey
                },
                onError = {
                    failed = true
                    if (keepPrevious) previousKey = null
                },
            )
        }
    }
}

/** Size of the stand-in shown while a big cover decodes; the mini player loads covers at this size too. */
private const val PREVIEW_PX = 256

/**
 * Decodes [artworks] (e.g. the next and previous songs) at [sizes] ahead of time, so a [CoverImage] with the same
 * size switches to them at once instead of keeping the old picture while it decodes.
 */
@Composable
fun PrefetchCovers(artworks: List<ArtworkRef>, sizes: List<Int>) {
    val context = LocalContext.current
    LaunchedEffect(artworks, sizes) {
        val loader = coil3.SingletonImageLoader.get(context)
        artworks.forEach { art -> sizes.forEach { px -> loader.enqueue(ImageRequest.Builder(context).data(art).size(px).build()) } }
    }
}

@Composable
private fun Placeholder(seed: String) {
    val (a, b) = placeholderColors(seed)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.fillMaxWidth(0.4f))
    }
}

/** Colors extracted from artwork for cover-based theming. */
data class CoverColors(
    val dominant: Color,
    val vibrant: Color,
    val darkMuted: Color,
    val lightMuted: Color,
    /**
     * Four colors for backdrops, most of the picture first and each repeated in proportion to how much of the cover it
     * takes up (a cover that is three quarters blue gives three blues).
     */
    val swatches: List<Color> = emptyList(),
    /** Black-and-white (or nearly) artwork: themes and backdrops stay neutral instead of inventing a hue. */
    val monochrome: Boolean = false,
    /** Average color along the bottom edge of the cover, where a full-screen cover meets the page below it. */
    val bottomEdge: Color? = null,
    /** Average luminance of the whole cover, white border and all (0–1). */
    val luminance: Float? = null,
    /** Average color along the right edge of the cover, where it meets the page in the landscape full-cover layout. */
    val rightEdge: Color? = null,
) {
    /** [vibrant], darkened if needed so white text on it stays readable (light covers give pale "vibrant" colors). */
    val vibrantDeep: Color get() = vibrant.withMaxLuminance(WHITE_TEXT_MAX_LUMINANCE)
    /** [darkMuted], made sure to be dark (a cover without dark tones falls back to a mid tone). */
    val darkDeep: Color get() = darkMuted.withMaxLuminance(0.1f)
    /**
     * The color covering most of the cover, for backdrops: black for a red face on black, the blue of a blue suit on a
     * white background. [dominant] is the cover's main *color* (red for the face), for themes and accents.
     */
    val backdrop: Color get() = swatches.firstOrNull() ?: dominant
    /** How bright the cover is overall, 0–1: used to deepen scrims over the picture itself. */
    val brightness: Float get() = luminance ?: dominant.luminance()
    /**
     * The page under a full-screen cover: its bottom edge darkened until white text reads on it, so the picture runs
     * on into the page (a light cover with a small dark red figure no longer ends in a red block).
     */
    val bottomDeep: Color get() = (bottomEdge ?: darkMuted).withMaxLuminance(FULL_COVER_MAX_LUMINANCE)
    /**
     * The page right of a full-screen cover on a phone on its side: the color along the cover's right edge, made dark
     * and calm. The page is most of the screen there, so it is darker and less saturated than [bottomDeep], and a white
     * or grey edge gives a near-black page instead of a dull grey.
     */
    val rightDeep: Color get() = (rightEdge ?: bottomEdge ?: darkMuted).asWidePage()
}

/** CIELAB lightness and chroma limits for [asWidePage]; a grey or white edge goes darker still. */
private const val WIDE_PAGE_MAX_LIGHTNESS = 24.0
private const val WIDE_PAGE_NEUTRAL_MAX_LIGHTNESS = 14.0
private const val WIDE_PAGE_MAX_CHROMA = 24.0

/** Below this saturation (HSV) an edge counts as grey or white. */
private const val WIDE_PAGE_NEUTRAL_SATURATION = 0.22f

/**
 * This color as a large dark page: darkened towards black (keeping its hue), then greyed until its chroma is modest.
 * Lightness is measured in CIELAB rather than luminance, which lets a saturated blue stay bright.
 */
internal fun Color.asWidePage(): Color {
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }
    val maxLightness = if (hsv[1] < WIDE_PAGE_NEUTRAL_SATURATION) WIDE_PAGE_NEUTRAL_MAX_LIGHTNESS else WIDE_PAGE_MAX_LIGHTNESS
    val lab = DoubleArray(3)
    var c = this
    for (i in 0 until 48) {
        androidx.core.graphics.ColorUtils.colorToLAB(c.toArgb(), lab)
        if (lab[0] <= maxLightness) break
        c = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.07f)
    }
    for (i in 0 until 32) {
        androidx.core.graphics.ColorUtils.colorToLAB(c.toArgb(), lab)
        if (kotlin.math.hypot(lab[1], lab[2]) <= WIDE_PAGE_MAX_CHROMA) break
        val grey = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        c = androidx.compose.ui.graphics.lerp(c, Color(grey, grey, grey), 0.1f)
    }
    return c
}

/** Lighter than [CoverColors.darkDeep]: the page continues the cover, and white text still has a contrast of about 6:1. */
private const val FULL_COVER_MAX_LUMINANCE = 0.12f

/** White text keeps a contrast of about 4.5:1 on colors up to this luminance. */
const val WHITE_TEXT_MAX_LUMINANCE = 0.18f

/** This color, mixed towards black until its luminance is at most [max]. */
fun Color.withMaxLuminance(max: Float): Color {
    var c = this
    repeat(24) { if (c.luminance() <= max) return c; c = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.1f) }
    return c
}

/** This color, mixed towards white until its luminance is at least [min]. */
fun Color.withMinLuminance(min: Float): Color {
    var c = this
    repeat(24) { if (c.luminance() >= min) return c; c = androidx.compose.ui.graphics.lerp(c, Color.White, 0.1f) }
    return c
}

/**
 * Colors of [artwork]. Known colors apply in the same frame as the song (no default theme first, e.g. on a cold
 * start), and are checked again in the background (an edited cover gets its new colors). [persist]: also remember
 * them across restarts — for the playing song only, so a cold start finds them.
 */
@Composable
fun rememberCoverColors(artwork: ArtworkRef?, persist: Boolean = false): CoverColors? {
    val context = LocalContext.current
    val cached = remember(artwork) { artwork?.let { CoverColorsCache.get(context, it) } }
    // Not reset when the artwork changes: the old colors stay until the new ones are ready (no flash of the default
    // theme in between), and a song without artwork keeps them.
    // The playing song's colors from last time while the player is still connecting (a cold start), so the app
    // doesn't start in the default theme and then change color.
    var latest by remember { mutableStateOf(cached ?: if (persist) CoverColorsCache.lastSaved(context) else null) }
    var latestFor by remember { mutableStateOf(artwork.takeIf { cached != null }) }
    LaunchedEffect(artwork) {
        if (artwork == null) return@LaunchedEffect
        if (cached != null) {
            latest = cached
            latestFor = artwork
        }
        val request = ImageRequest.Builder(context).data(artwork).size(160).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) {
            coverColorsOf(result.image.toBitmap())
        }
        if (found != cached || persist) CoverColorsCache.put(context, artwork, found, persist)
        latest = found
        latestFor = artwork
    }
    return if (cached != null && latestFor != artwork) cached else latest
}

/**
 * Cover colors already worked out, by artwork. The playing song's are also saved, so a cold start (e.g. from the widget
 * straight into Now Playing) draws them from the first frame instead of the default theme.
 */
object CoverColorsCache {
    private const val PREFS = "cover_colors"
    private const val KEY = "last"
    private val memory = object : LinkedHashMap<ArtworkRef, CoverColors>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ArtworkRef, CoverColors>?) = size > 48
    }
    private var restored = false

    /** Starts reading the saved colors in the background (call early, e.g. as the app starts). */
    fun preload(context: android.content.Context) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }

    fun get(context: android.content.Context, art: ArtworkRef): CoverColors? = synchronized(memory) {
        if (!restored) {
            restored = true
            context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, null)?.let(::decode)?.let { (a, c) -> memory[a] = c }
        }
        memory[art]
    }

    /** The colors saved last (the playing song's when Swan was last used). */
    fun lastSaved(context: android.content.Context): CoverColors? = synchronized(memory) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, null)?.let(::decode)?.second
    }

    fun put(context: android.content.Context, art: ArtworkRef, colors: CoverColors, persist: Boolean) {
        synchronized(memory) { memory[art] = colors }
        if (persist) context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putString(KEY, encode(art, colors)).apply()
    }

    private const val SEP = "\u001F"

    private fun encode(a: ArtworkRef, c: CoverColors): String = listOf(
        a.songId.toString(), a.path, a.uri, a.isImage.toString(),
        listOf(c.dominant, c.vibrant, c.darkMuted, c.lightMuted).joinToString(",") { it.toArgb().toString() },
        c.swatches.joinToString(",") { it.toArgb().toString() }, c.monochrome.toString(),
        c.bottomEdge?.toArgb()?.toString().orEmpty(), c.luminance?.toString().orEmpty(), c.rightEdge?.toArgb()?.toString().orEmpty(),
    ).joinToString(SEP)

    private fun decode(s: String): Pair<ArtworkRef, CoverColors>? = runCatching {
        val f = s.split(SEP)
        val main = f[4].split(",").map { Color(it.toInt()) }
        ArtworkRef(f[0].toLong(), f[1], f[2], f[3].toBoolean()) to CoverColors(
            dominant = main[0], vibrant = main[1], darkMuted = main[2], lightMuted = main[3],
            swatches = f[5].split(",").filter { it.isNotEmpty() }.map { Color(it.toInt()) }, monochrome = f[6].toBoolean(),
            // Saved by an older version without it: worked out again the next time the cover is shown.
            bottomEdge = f.getOrNull(7)?.toIntOrNull()?.let { Color(it) },
            luminance = f.getOrNull(8)?.toFloatOrNull(),
            rightEdge = f.getOrNull(9)?.toIntOrNull()?.let { Color(it) },
        )
    }.getOrNull()
}

/** Colors of the currently playing song's artwork, provided at the app root for cover-based styling. */
val LocalCoverColors = androidx.compose.runtime.staticCompositionLocalOf<CoverColors?> { null }

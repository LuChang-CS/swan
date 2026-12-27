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
import androidx.palette.graphics.Palette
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
data class CoverColors(val dominant: Color, val vibrant: Color, val darkMuted: Color, val lightMuted: Color) {
    /** [vibrant], darkened if needed so white text on it stays readable (light covers give pale "vibrant" colors). */
    val vibrantDeep: Color get() = vibrant.withMaxLuminance(WHITE_TEXT_MAX_LUMINANCE)
    /** [darkMuted], made sure to be dark (a cover without dark tones falls back to a mid tone). */
    val darkDeep: Color get() = darkMuted.withMaxLuminance(0.1f)
    /** How bright the cover is overall, 0–1: used to deepen scrims over the picture itself. */
    val brightness: Float get() = dominant.luminance()
}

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

@Composable
fun rememberCoverColors(artwork: ArtworkRef?): CoverColors? {
    val context = LocalContext.current
    // Not reset when the artwork changes: the old colors stay until the new ones are ready (no flash of the default
    // theme in between), and a song without artwork keeps them.
    var colors by remember { mutableStateOf<CoverColors?>(null) }
    LaunchedEffect(artwork) {
        if (artwork == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(artwork).size(160).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@LaunchedEffect
        colors = withContext(Dispatchers.Default) {
            val p = Palette.from(result.image.toBitmap()).generate()
            val fallback = 0xFF6750F5.toInt()
            val dom = p.getDominantColor(fallback)
            CoverColors(
                dominant = Color(dom),
                vibrant = Color(p.getVibrantColor(p.getLightVibrantColor(dom))),
                darkMuted = Color(p.getDarkMutedColor(p.getDarkVibrantColor(Color(0xFF1B1B21).toArgb()))),
                lightMuted = Color(p.getLightMutedColor(p.getLightVibrantColor(Color(0xFFF2EEFA).toArgb()))),
            )
        }
    }
    return colors
}

/** Colors of the currently playing song's artwork, provided at the app root for cover-based styling. */
val LocalCoverColors = androidx.compose.runtime.staticCompositionLocalOf<CoverColors?> { null }

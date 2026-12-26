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
import coil3.toBitmap
import com.luchangcs.swan.core.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Artwork for a song / album; shows a deterministic gradient placeholder while loading or when missing. */
@Composable
fun CoverImage(
    artwork: ArtworkRef?,
    seed: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    sizePx: Int = 256,
) {
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (artwork == null) {
            Placeholder(seed)
        } else {
            val context = LocalContext.current
            val request = remember(artwork, sizePx) {
                ImageRequest.Builder(context).data(artwork).size(sizePx).build()
            }
            // AsyncImage over a placeholder instead of SubcomposeAsyncImage: no subcomposition per row, which matters
            // in long lists. The placeholder simply stays visible until (or if) the artwork loads.
            var loaded by remember(request) { mutableStateOf(false) }
            if (!loaded) Placeholder(seed)
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
            )
        }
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
    var colors by remember(artwork) { mutableStateOf<CoverColors?>(null) }
    LaunchedEffect(artwork) {
        if (artwork == null) {
            colors = null
            return@LaunchedEffect
        }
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

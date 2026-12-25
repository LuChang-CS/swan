package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs

/** Square artwork with a deterministic gradient placeholder when no image is available. */
@Composable
fun CoverArt(
    image: ImageBitmap?,
    seed: String,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val (a, b) = placeholderColors(seed)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.fillMaxWidth(0.4f))
            }
        }
    }
}

private val Palette = listOf(
    Color(0xFF6750F5), Color(0xFFE5487D), Color(0xFF00A6A6), Color(0xFFF59E0B),
    Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFEF4444), Color(0xFF8B5CF6),
)

fun placeholderColors(seed: String): Pair<Color, Color> {
    val h = abs(seed.hashCode())
    val a = Palette[h % Palette.size]
    val b = Palette[(h / Palette.size + 3) % Palette.size]
    return a to lerp(b, Color.Black, 0.15f)
}

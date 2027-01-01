package com.luchangcs.swan.core.designsystem.component

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import kotlinx.coroutines.delay

/** Which list item the locate button just scrolled to, so that item can light up briefly. */
@Stable
class LocateFlash {
    internal var key by mutableStateOf<Any?>(null)
    internal var seq by mutableIntStateOf(0)
    internal var at = 0L

    fun flash(key: Any) {
        this.key = key
        at = SystemClock.uptimeMillis()
        seq++
    }
}

val LocalLocateFlash = staticCompositionLocalOf<LocateFlash?> { null }

/**
 * Fades an accent tint in and out over this item when the locate button picks it ([key] = its id), so the eye finds
 * it after the jump. An item that only appears during the scroll still flashes; scrolling back to it later doesn't.
 */
fun Modifier.locateFlash(key: Any, start: Dp = 12.dp, end: Dp = 12.dp): Modifier = composed {
    val flash = LocalLocateFlash.current ?: return@composed this
    val alpha = remember { Animatable(0f) }
    val color = MaterialTheme.colorScheme.primary
    val radius = LocalSwanMetrics.current.cardRadius / 1.6f
    LaunchedEffect(flash.seq) {
        if (flash.seq == 0 || flash.key != key || SystemClock.uptimeMillis() - flash.at > FLASH_WINDOW_MS) return@LaunchedEffect
        alpha.snapTo(0f)
        alpha.animateTo(0.26f, tween(220))
        delay(450)
        alpha.animateTo(0f, tween(800))
    }
    drawWithContent {
        drawContent()
        val a = alpha.value
        if (a > 0f) {
            val l = start.toPx()
            drawRoundRect(color.copy(alpha = a), Offset(l, 0f), Size(size.width - l - end.toPx(), size.height), CornerRadius(radius.toPx()))
        }
    }
}

private const val FLASH_WINDOW_MS = 1_500L

package com.luchangcs.swan.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.PaletteStyle

/** Visual families offered in the UI prototype; the chosen one becomes the default look. */
enum class SwanStyle { EXPRESSIVE, MINIMAL, VIVID }

enum class DarkMode { SYSTEM, LIGHT, DARK, BLACK }

/** Style-dependent metrics that are not covered by the Material theme. */
@Immutable
data class SwanMetrics(
    val style: SwanStyle,
    val listCoverSize: Dp,
    val listCoverRadius: Dp,
    val listRowHeight: Dp,
    val cardRadius: Dp,
    val useDividers: Boolean,
    /** The user's corner multiplier, for one-off shapes that still follow the setting. */
    val cornerScale: Float = 1f,
    /** Floating mini player (Expressive / Vivid); the cover inside stays concentric with it. */
    val miniPlayerRadius: Dp = 24.dp,
    /** Big covers (Now Playing, collection headers). */
    val coverRadius: Dp = 28.dp,
    val artistShape: Shape = CircleShape,
    /** The theme color's backgrounds, mini player and cards are gradients; false: flat colors (see [flatColor]). */
    val gradients: Boolean = true,
)

/**
 * The one color shown instead of a gradient through [colors] when gradients are turned off: the gradient's middle
 * ([at] moves it towards the end).
 */
fun flatColor(colors: List<Color>, at: Float = 0.5f): Color = when (colors.size) {
    0 -> Color.Transparent
    1 -> colors[0]
    else -> {
        val x = at.coerceIn(0f, 1f) * (colors.size - 1)
        val i = x.toInt().coerceAtMost(colors.size - 2)
        lerp(colors[i], colors[i + 1], x - i)
    }
}

val LocalSwanMetrics = staticCompositionLocalOf { metricsFor(SwanStyle.EXPRESSIVE) }

fun metricsFor(style: SwanStyle, cornerScale: Float = 1f, roundArtists: Boolean = true, gradients: Boolean = true): SwanMetrics {
    val k = cornerScale
    val base = when (style) {
        SwanStyle.EXPRESSIVE -> SwanMetrics(style, 52.dp, 14.dp * k, 68.dp, 28.dp * k, useDividers = false, miniPlayerRadius = 28.dp * k)
        SwanStyle.MINIMAL -> SwanMetrics(style, 44.dp, 6.dp * k, 60.dp, 12.dp * k, useDividers = false, miniPlayerRadius = 0.dp)
        SwanStyle.VIVID -> SwanMetrics(style, 52.dp, 18.dp * k, 68.dp, 24.dp * k, useDividers = false, miniPlayerRadius = 26.dp * k)
    }
    return base.copy(
        // Small covers stay squares with round corners even at the largest setting, never circles like artists.
        listCoverRadius = base.listCoverRadius.coerceAtMost(base.listCoverSize * 0.3f),
        cornerScale = k,
        miniPlayerRadius = base.miniPlayerRadius.coerceAtMost(28.dp),
        coverRadius = (if (style == SwanStyle.MINIMAL) 12.dp else 28.dp) * k,
        artistShape = if (roundArtists) CircleShape else RoundedCornerShape(base.cardRadius),
        gradients = gradients,
    )
}

val SwanPurple = Color(0xFF6750F5)
private val SwanInk = Color(0xFF1B1B21)

private fun minimalLight() = lightColorScheme(
    primary = SwanInk,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDEDF2),
    onPrimaryContainer = SwanInk,
    secondary = Color(0xFF5C5D72),
    secondaryContainer = Color(0xFFF1F1F5),
    tertiary = Color(0xFFE5484D),
    background = Color.White,
    surface = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFF5F5F8),
    surfaceContainerHigh = Color(0xFFF0F0F4),
    surfaceContainerHighest = Color(0xFFEAEAEF),
    outlineVariant = Color(0xFFE6E6EB),
)

private fun minimalDark() = darkColorScheme(
    primary = Color(0xFFF2F2F7),
    onPrimary = SwanInk,
    primaryContainer = Color(0xFF2A2A31),
    onPrimaryContainer = Color(0xFFF2F2F7),
    tertiary = Color(0xFFFF6369),
    background = Color(0xFF0E0E11),
    surface = Color(0xFF0E0E11),
    surfaceContainer = Color(0xFF18181C),
    surfaceContainerHigh = Color(0xFF1F1F24),
    surfaceContainerHighest = Color(0xFF26262C),
    outlineVariant = Color(0xFF2A2A30),
)

private fun ColorScheme.toBlack() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF101010),
)

private fun swanTypography(family: FontFamily?): Typography {
    val t = Typography().run {
        copy(
            displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
            headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
            headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
            headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
            labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
    if (family == null) return t
    return t.run {
        copy(
            displayLarge = displayLarge.copy(fontFamily = family), displayMedium = displayMedium.copy(fontFamily = family), displaySmall = displaySmall.copy(fontFamily = family),
            headlineLarge = headlineLarge.copy(fontFamily = family), headlineMedium = headlineMedium.copy(fontFamily = family), headlineSmall = headlineSmall.copy(fontFamily = family),
            titleLarge = titleLarge.copy(fontFamily = family), titleMedium = titleMedium.copy(fontFamily = family), titleSmall = titleSmall.copy(fontFamily = family),
            bodyLarge = bodyLarge.copy(fontFamily = family), bodyMedium = bodyMedium.copy(fontFamily = family), bodySmall = bodySmall.copy(fontFamily = family),
            labelLarge = labelLarge.copy(fontFamily = family), labelMedium = labelMedium.copy(fontFamily = family), labelSmall = labelSmall.copy(fontFamily = family),
        )
    }
}

/**
 * @param seedColor color extracted from the current cover (cover-based theming) or a custom accent; null = defaults.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SwanTheme(
    style: SwanStyle = SwanStyle.EXPRESSIVE,
    darkMode: DarkMode = DarkMode.SYSTEM,
    dynamicColor: Boolean = false,
    seedColor: Color? = null,
    /** The seed comes from a black-and-white cover: a grey scheme instead of a made-up hue. */
    monochromeSeed: Boolean = false,
    cornerScale: Float = 1f,
    roundArtists: Boolean = true,
    /** The theme color's backgrounds, mini player and cards as gradients (false: flat colors). */
    gradients: Boolean = true,
    fontFamily: FontFamily? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK, DarkMode.BLACK -> true
    }
    var scheme = when {
        style == SwanStyle.MINIMAL && seedColor == null -> if (dark) minimalDark() else minimalLight()
        seedColor != null -> com.materialkolor.rememberDynamicColorScheme(
            seedColor = seedColor,
            isDark = dark,
            isAmoled = darkMode == DarkMode.BLACK,
            style = when {
                monochromeSeed -> PaletteStyle.Monochrome
                style == SwanStyle.VIVID -> PaletteStyle.Vibrant
                else -> PaletteStyle.TonalSpot
            },
        )
        style == SwanStyle.MINIMAL -> if (dark) minimalDark() else minimalLight()
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFC7BFFF), primaryContainer = Color(0xFF4A3CB8))
        else -> lightColorScheme(
            primary = SwanPurple,
            primaryContainer = Color(0xFFE6DEFF),
            onPrimaryContainer = Color(0xFF1E0E62),
            secondaryContainer = Color(0xFFE5E0F6),
            tertiary = Color(0xFFE5487D),
            surface = Color(0xFFFDFBFF),
            surfaceContainerLow = Color(0xFFF7F4FD),
            surfaceContainer = Color(0xFFF2EEFA),
            surfaceContainerHigh = Color(0xFFECE8F5),
            surfaceContainerHighest = Color(0xFFE6E2F0),
        )
    }
    if (darkMode == DarkMode.BLACK) scheme = scheme.toBlack()

    val metrics = metricsFor(style, cornerScale, roundArtists, gradients)
    val k = cornerScale
    val shapes = when (style) {
        SwanStyle.MINIMAL -> Shapes(
            extraSmall = RoundedCornerShape(4.dp * k),
            small = RoundedCornerShape(6.dp * k),
            medium = RoundedCornerShape(10.dp * k),
            large = RoundedCornerShape(14.dp * k),
            extraLarge = RoundedCornerShape(20.dp * k),
        )
        else -> Shapes(
            extraSmall = RoundedCornerShape(6.dp * k),
            small = RoundedCornerShape(12.dp * k),
            medium = RoundedCornerShape(18.dp * k),
            large = RoundedCornerShape(28.dp * k),
            extraLarge = RoundedCornerShape(36.dp * k),
        )
    }
    val typography = remember(fontFamily) { swanTypography(fontFamily) }
    CompositionLocalProvider(LocalSwanMetrics provides metrics) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = shapes,
            motionScheme = if (style == SwanStyle.MINIMAL) MotionScheme.standard() else MotionScheme.expressive(),
            content = content,
        )
    }
}

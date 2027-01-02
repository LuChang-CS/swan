package com.luchangcs.swan.core.designsystem.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * [base] in every weight, upright and italic. A family of the one typeface ([FontFamily] of a Typeface) is drawn in
 * that typeface whatever the weight asked for, so titles lost their bold; here each weight is asked of Android, which
 * takes the nearest style the font has and makes it bolder when it has none bold enough.
 */
fun weightedFontFamily(base: Typeface): FontFamily = FontFamily(
    (100..900 step 100).flatMap { w -> listOf(false, true).map { italic -> StyledTypeface(Typeface.create(base, w, italic), w, italic) } },
)

/** One weight and slant of [weightedFontFamily], already loaded. */
private class StyledTypeface(val typeface: Typeface, weight: Int, italic: Boolean) :
    AndroidFont(FontLoadingStrategy.Blocking, Loader, FontVariation.Settings(FontWeight(weight), if (italic) FontStyle.Italic else FontStyle.Normal)) {
    override val weight = FontWeight(weight)
    override val style = if (italic) FontStyle.Italic else FontStyle.Normal

    private object Loader : TypefaceLoader {
        override fun loadBlocking(context: Context, font: AndroidFont): Typeface = (font as StyledTypeface).typeface
        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface = (font as StyledTypeface).typeface
    }
}

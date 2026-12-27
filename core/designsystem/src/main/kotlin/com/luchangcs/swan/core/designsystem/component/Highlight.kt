package com.luchangcs.swan.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/** Finds the parts of a text to emphasize (what a search matched); null outside search results. */
val LocalTextHighlighter = staticCompositionLocalOf<((String) -> List<IntRange>)?> { null }

/** [text] with the parts [LocalTextHighlighter] picks in bold accent color on a light accent tint (visible on an accent-colored title too). */
@Composable
fun highlighted(text: String): AnnotatedString {
    val highlighter = LocalTextHighlighter.current ?: return AnnotatedString(text)
    val color = MaterialTheme.colorScheme.primary
    val tint = color.copy(alpha = 0.14f)
    return remember(text, highlighter, color) {
        val ranges = highlighter(text)
        if (ranges.isEmpty()) AnnotatedString(text) else buildAnnotatedString {
            append(text)
            ranges.forEach { r ->
                val end = (r.last + 1).coerceAtMost(text.length)
                if (r.first in 0 until end) addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold, background = tint), r.first, end)
            }
        }
    }
}

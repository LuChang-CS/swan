package com.luchangcs.swan.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Icons Swan draws itself, in the Material rounded style. */
object SwanIcons {
    /** Lines of text with a note: the lyrics button (Material's "Lyrics" icon is a speech bubble with a tail). */
    val Lyrics: ImageVector by lazy {
        ImageVector.Builder("SwanLyrics", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString(
                    "M4,5h11v2H4V5zM4,9h11v2H4V9zM4,13h7v2H4V13zM18,6v8.18c-0.31,-0.11 -0.65,-0.18 -1,-0.18c-1.66,0 -3,1.34 -3,3" +
                        "s1.34,3 3,3s3,-1.34 3,-3V8h2V6H18z",
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
            .build()
    }
}

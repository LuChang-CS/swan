package com.luchangcs.swan.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Icons Swan draws itself, in the Material rounded style. */
object SwanIcons {
    /**
     * A framed lyrics sheet: lines of text and a note inside a rounded frame. Distinct from the queue icon (bare
     * lines with a note) and without the speech-bubble tail of Material's "Lyrics" icon.
     */
    val Lyrics: ImageVector by lazy {
        ImageVector.Builder("SwanLyrics", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString(
                    "M20,3H4C2.9,3 2,3.9 2,5v14c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V5C22,3.9 21.1,3 20,3z" +
                        "M20,19H4V5h16V19z",
                ).toNodes(),
                fill = SolidColor(Color.Black),
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
            )
            .addPath(
                PathParser().parsePathString(
                    "M6,8h7v2H6V8zM6,12h5v2H6V12zM6,16h12v2H6V16z" +
                        "M17,7v4.27c-0.29,-0.17 -0.64,-0.27 -1,-0.27c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2V9h1.5V7H17z",
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
            .build()
    }
}

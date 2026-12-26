package com.luchangcs.swan.decoder

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.luchangcs.swan.decoder.api.DecoderContract

/** The pack has no UI of its own; this screen just confirms it's installed and lists what it adds. */
class InfoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.hide()
        val version = runCatching { NativeDecoder.ffmpegVersion() }.getOrDefault("?")
        val formats = DecoderContract.PACK_EXTENSIONS.sorted().joinToString(", ") { it.uppercase() }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(TextView(context).apply {
                textSize = 26f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                text = getString(R.string.app_name)
            })
            addView(TextView(context).apply {
                textSize = 16f
                setPadding(0, pad, 0, 0)
                text = getString(R.string.info_text, formats, version)
            })
        }
        val scroll = ScrollView(this).apply { addView(column) }
        // Edge-to-edge is enforced on recent Android: keep the text clear of the status and navigation bars.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        if (!night && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)
        }
    }
}

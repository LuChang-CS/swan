package com.luchangcs.swan.decoder

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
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
                setTypeface(typeface, Typeface.BOLD)
                text = getString(R.string.app_name)
            })
            addView(TextView(context).apply {
                textSize = 16f
                setPadding(0, pad, 0, 0)
                text = getString(R.string.info_text, formats, version)
            })
            addView(TextView(context).apply {
                val sourceLabel = SpannableString(getString(R.string.ffmpeg_source))
                sourceLabel.setSpan(
                    URLSpan(getString(R.string.ffmpeg_source_url)),
                    0,
                    sourceLabel.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                text = sourceLabel
                movementMethod = LinkMovementMethod.getInstance()
                setPadding(0, pad, 0, pad)
            })
            addView(Button(context).apply {
                setText(R.string.ffmpeg_license)
                setOnClickListener {
                    val license = resources.openRawResource(R.raw.ffmpeg_lgpl).bufferedReader().use { it.readText() }
                    AlertDialog.Builder(this@InfoActivity)
                        .setTitle(R.string.ffmpeg_license)
                        .setMessage(getString(R.string.ffmpeg_copyright) + "\n\n" + license)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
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
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (!night && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)
        }
    }
}

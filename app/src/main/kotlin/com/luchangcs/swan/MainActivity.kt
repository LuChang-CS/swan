package com.luchangcs.swan

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.prototype.NpStyle
import com.luchangcs.swan.prototype.ProtoApp
import com.luchangcs.swan.prototype.ProtoConfig
import com.luchangcs.swan.prototype.ProtoScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // UI prototype: `adb shell am start -n <pkg>/com.luchangcs.swan.MainActivity -e style vivid -e screen home`
        val config = ProtoConfig(
            style = enumExtra("style", SwanStyle.EXPRESSIVE),
            screen = enumExtra("screen", ProtoScreen.LIBRARY),
            np = enumExtra("np", NpStyle.CARD),
            dark = intent.getBooleanExtra("dark", false),
            bubble = intent.getStringExtra("bubble"),
        )
        setContent { ProtoApp(config) }
    }

    private inline fun <reified T : Enum<T>> enumExtra(name: String, default: T): T =
        intent.getStringExtra(name)?.let { v -> enumValues<T>().firstOrNull { it.name.equals(v, ignoreCase = true) } } ?: default
}

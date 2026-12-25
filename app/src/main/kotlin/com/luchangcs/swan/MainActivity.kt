package com.luchangcs.swan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.playback.PlaybackService
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.ui.SwanApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var player: PlayerController
    @Inject lateinit var library: LibraryRepository

    /** Set when the activity was opened from the playback notification. */
    private val openPlayer = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent { SwanApp(openPlayerRequests = openPlayer, onPlayerOpened = { openPlayer.value = false }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) openPlayer.value = true
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let(::openExternal)
    }

    /** "Open with Swan" from a file manager: play the library song if known, else the raw URI. */
    private fun openExternal(uri: Uri) {
        lifecycleScope.launch {
            val path = resolvePath(uri)
            val song = path?.let { library.songByPath(it) }
            if (song != null) player.play(listOf(song)) else player.playUri(uri.toString(), displayName(uri) ?: uri.lastPathSegment ?: "")
            openPlayer.value = true
        }
    }

    /** File name without extension, e.g. for content:// URIs whose last segment is just an id. */
    private fun displayName(uri: Uri): String? = when (uri.scheme) {
        "content" -> runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        else -> uri.lastPathSegment
    }?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }

    private fun resolvePath(uri: Uri): String? = when (uri.scheme) {
        "file" -> uri.path
        "content" -> runCatching {
            contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        else -> null
    }
}

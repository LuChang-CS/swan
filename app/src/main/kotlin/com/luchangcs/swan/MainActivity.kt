package com.luchangcs.swan

import android.app.ActivityManager
import android.app.SearchManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.scan.LibraryWatcher
import com.luchangcs.swan.core.playback.PlaybackService
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.ui.AppIcons
import com.luchangcs.swan.ui.AppViewModel
import com.luchangcs.swan.ui.SwanApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var player: PlayerController
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var watcher: LibraryWatcher

    /** Set when the activity was opened from the playback notification. */
    private val openPlayer = MutableStateFlow(false)
    private var waitForPlayer = false

    private val appVm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Transparent bars on both sides; SwanApp sets the icon contrast from the in-app theme.
        val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        keepSplashUntilReady()
        // Only a fresh launch: after rotation, a theme / language change, process death or a relaunch from Recents
        // the same "open file" / voice intent comes back and would restart playback.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) handleIntent(intent)
        // Opened to show Now Playing: keep the splash until the player knows the song, so the start page doesn't
        // flash first.
        waitForPlayer = openPlayer.value
        setContent { SwanApp(openPlayerRequests = openPlayer, onPlayerOpened = { openPlayer.value = false }) }
    }

    /** Holds the system launch splash until settings are loaded, so there's no flash of the default theme. */
    private fun keepSplashUntilReady() {
        val started = SystemClock.uptimeMillis()
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = (appVm.ready && (!waitForPlayer || player.state.value.current != null)) ||
                    SystemClock.uptimeMillis() - started > if (waitForPlayer) PLAYER_SPLASH_TIMEOUT_MS else SPLASH_TIMEOUT_MS
                if (ready) content.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })
    }

    override fun onStart() {
        super.onStart()
        watcher.onForeground()
    }

    override fun onStop() {
        watcher.onBackground()
        // A new launcher icon is switched only once the user has left Swan, since the switch closes Swan's task: not
        // when just the screen turned off, and not under a picker Swan opened (font, skin, backup…), which runs in
        // Swan's task and would be closed with it, losing its result.
        val interactive = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive
        val swanOnTop = runCatching {
            getSystemService(ActivityManager::class.java).appTasks
                .firstOrNull { it.taskInfo?.taskId == taskId }?.taskInfo?.topActivity?.packageName == packageName
        }.getOrDefault(false)
        if (!isChangingConfigurations && interactive && swanOnTop) AppIcons.applyPending(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) openPlayer.value = true
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let { openExternal(it, intent.type) }
        if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) playFromSearch(intent.getStringExtra(SearchManager.QUERY).orEmpty())
    }

    /** Assistant: "play <query> on Swan". */
    private fun playFromSearch(query: String) {
        lifecycleScope.launch {
            val songs = library.bestMatch(query, shuffleAll = true)
            if (songs.isNotEmpty()) player.play(songs)
        }
    }

    /** "Open with Swan" from a file manager: play the library song if known, else the raw URI. */
    private fun openExternal(uri: Uri, intentType: String?) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { resolvePath(uri) }
            val song = path?.let { library.songByPath(it) }
            if (song != null) {
                player.play(listOf(song))
            } else {
                // Not scanned yet (just downloaded, say): play the file itself. Its name and type tell whether it
                // needs the decoder pack.
                val name = withContext(Dispatchers.IO) { displayName(uri) }
                val type = runCatching { contentResolver.getType(uri) }.getOrNull() ?: intentType
                player.playUri(uri.toString(), name ?: path?.substringAfterLast('/') ?: uri.lastPathSegment.orEmpty(), type)
            }
            openPlayer.value = true
        }
    }

    /** File name with its extension, e.g. for content:// URIs whose last segment is just an id. */
    private fun displayName(uri: Uri): String? = when (uri.scheme) {
        "content" -> runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        else -> uri.lastPathSegment
    }?.takeIf { it.isNotBlank() }

    private fun resolvePath(uri: Uri): String? = when (uri.scheme) {
        "file" -> uri.path
        "content" -> {
            // The Files app hands out document URIs, which don't have a path column: ask MediaStore for its own URI.
            val media = runCatching { MediaStore.getMediaUri(this, uri) }.getOrNull() ?: uri
            runCatching {
                contentResolver.query(media, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
        }
        else -> null
    }

    private companion object {
        const val SPLASH_TIMEOUT_MS = 1_000L
        // Starting the playback service and reading back the queue takes longer on a cold start; the start page
        // flashing up before Now Playing looks worse than a longer splash.
        const val PLAYER_SPLASH_TIMEOUT_MS = 2_500L
    }
}

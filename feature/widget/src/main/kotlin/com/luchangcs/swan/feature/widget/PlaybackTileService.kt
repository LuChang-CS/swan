package com.luchangcs.swan.feature.widget

import com.luchangcs.swan.core.data.text.inAppLanguage
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.KeyEvent
import com.luchangcs.swan.core.playback.PlaybackService
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Quick settings tile: shows the current song and toggles play / pause. */
@AndroidEntryPoint
class PlaybackTileService : TileService() {
    @Inject lateinit var controller: PlayerController

    private var scope: CoroutineScope? = null
    private var job: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
        job = s.launch { controller.state.collectLatest { render() } }
        render()
    }

    override fun onStopListening() {
        job?.cancel()
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val state = controller.state.value
        if (state.connected && state.isPlaying) {
            controller.togglePlay()
        } else {
            // A media button intent lets Media3 start the service in the foreground and resume the last queue.
            val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY)
            startForegroundService(
                Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(this, PlaybackService::class.java)).putExtra(Intent.EXTRA_KEY_EVENT, key),
            )
        }
    }

    private fun render() {
        val tile = qsTile ?: return
        val state = controller.state.value
        tile.state = if (state.isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = state.current?.title ?: inAppLanguage().getString(R.string.tile_label)
        tile.subtitle = state.current?.artist?.takeIf { it.isNotBlank() } ?: inAppLanguage().getString(R.string.tile_idle)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        tile.updateTile()
    }
}

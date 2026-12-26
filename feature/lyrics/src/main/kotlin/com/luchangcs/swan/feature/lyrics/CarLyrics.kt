package com.luchangcs.swan.feature.lyrics

import android.content.Context
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.playback.PlaybackPlugin
import com.luchangcs.swan.core.playback.SessionTitleOverride
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Car lyrics" (蓝牙歌词): while enabled and playing, the media session title shows the current lyric line,
 * which Bluetooth head units and car displays pick up. Falls back to the real title between lines and when paused.
 */
@Singleton
class CarLyricsController @Inject constructor(
    private val settings: SettingsRepository,
    private val session: LyricsSession,
    private val override: SessionTitleOverride,
) : PlaybackPlugin {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onServiceStarted(context: Context) {
        if (job != null) return
        job = scope.launch {
            settings.lyricsDisplay.map { it.carLyrics }.distinctUntilChanged().collectLatest { enabled ->
                if (!enabled) {
                    override.set(null)
                    return@collectLatest
                }
                session.frames(250)
                    .map { f -> if (f.isPlaying) f.line?.text?.trim()?.takeIf { it.isNotEmpty() } else null }
                    .distinctUntilChanged()
                    .collect(override::set)
            }
        }
    }

    override fun onServiceStopped() {
        job?.cancel()
        job = null
        override.set(null)
    }
}

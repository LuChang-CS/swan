package com.luchangcs.swan.feature.widget

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.playback.PlaybackPlugin
import com.luchangcs.swan.core.playback.PlayerController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the home screen widget and the quick settings tile in sync with playback. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@Singleton
class WidgetUpdater @Inject constructor(
    private val controller: PlayerController,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) : PlaybackPlugin {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private data class Key(val songId: Long?, val playing: Boolean, val queue: Int, val favorite: Boolean, val desktopLyrics: Pair<Boolean, Boolean>)

    override fun onServiceStarted(context: Context) {
        val app = context.applicationContext
        if (job != null) return
        controller.connect()
        job = scope.launch {
            controller.state
                .map { Triple(it.current?.id, it.isPlaying, WidgetData.queueKey(it)) }
                .distinctUntilChanged()
                .flatMapLatest { (id, playing, queue) -> (id?.let(library::isFavorite) ?: flowOf(false)).map { Triple(id, playing, queue) to it } }
                .combine(settings.lyricsDisplay.map { it.desktopEnabled to it.desktopLocked }.distinctUntilChanged()) { (t, fav), desktop -> Key(t.first, t.second, t.third, fav, desktop) }
                .distinctUntilChanged()
                .debounce(150)
                .collect {
                    NowPlayingWidget.refresh(app)
                    runCatching { TileService.requestListeningState(app, ComponentName(app, PlaybackTileService::class.java)) }
                }
        }
    }

    override fun onServiceStopped() {
        job?.cancel()
        job = null
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {
    @Binds @IntoSet
    abstract fun updater(updater: WidgetUpdater): PlaybackPlugin
}

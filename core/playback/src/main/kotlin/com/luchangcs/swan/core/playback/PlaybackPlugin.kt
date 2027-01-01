package com.luchangcs.swan.core.playback

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** A notification button contributed by a plugin. */
data class PluginCommand(val action: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    companion object {
        /** The floating lyrics toggle, which the notification button settings refer to. */
        const val DESKTOP_LYRICS = "swan.DESKTOP_LYRICS"
    }
}

/**
 * Extension point for features that live next to playback (desktop lyrics, status bar lyrics, widgets…) without
 * making core:playback depend on them. Implementations are contributed with Hilt `@IntoSet`.
 */
interface PlaybackPlugin {
    /** Buttons shown in the media notification / system media controls. */
    fun commands(): List<PluginCommand> = emptyList()

    /** The same buttons as they change (e.g. an icon that shows a state); defaults to [commands] once. */
    fun commandsFlow(): Flow<List<PluginCommand>> = flowOf(commands())

    /** Called when the playback service starts. */
    fun onServiceStarted(context: Context) {}

    /** @return true if the action was handled. */
    fun onCommand(context: Context, action: String): Boolean = false

    fun onServiceStopped() {}
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackPluginModule {
    @Multibinds
    abstract fun plugins(): Set<PlaybackPlugin>
}

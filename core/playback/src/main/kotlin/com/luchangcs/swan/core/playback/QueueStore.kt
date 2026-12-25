package com.luchangcs.swan.core.playback

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.playbackStore: DataStore<Preferences> by preferencesDataStore(name = "playback")

/** Snapshot of the play queue so playback can resume after the app or device restarts. */
@Serializable
data class SavedQueue(
    val songIds: List<Long> = emptyList(),
    /** Order before shuffling, so turning shuffle off restores it. Empty when not shuffled. */
    val originalOrder: List<Long> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0,
    val repeatMode: Int = 0,
    val shuffled: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
)

@Singleton
class QueueStore @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.playbackStore
    private val key = stringPreferencesKey("queue")
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(): SavedQueue = store.data.first()[key]?.let { runCatching { json.decodeFromString<SavedQueue>(it) }.getOrNull() } ?: SavedQueue()

    suspend fun save(queue: SavedQueue) {
        store.edit { it[key] = json.encodeToString(SavedQueue.serializer(), queue) }
    }
}

package com.luchangcs.swan.core.data.scan

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the library in step with the device while Swan is in use: songs added (downloads, copies from a PC) or
 * deleted / moved in another app show up or disappear a few seconds later, without a manual rescan. While Swan is in
 * the background nothing is watched; coming back rescans once if anything changed meanwhile.
 */
@Singleton
class LibraryWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: LibraryScanner,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null
    private var registered = false
    private var backgroundedOnce = false
    private var changedWhileAway = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            schedule(DEBOUNCE_MS)
        }
    }

    // MediaStore's own generation counter tells whether anything changed while Swan wasn't watching.
    private var generationAtStop = -1L

    fun onForeground() {
        if (!registered) {
            runCatching { context.contentResolver.registerContentObserver(AUDIO, true, observer) }.onSuccess { registered = true }
        }
        // The first start is covered by the startup scan; later returns rescan only if the media store changed.
        if (backgroundedOnce) {
            val now = generation()
            if (changedWhileAway || now < 0 || now != generationAtStop) schedule(RETURN_DELAY_MS)
        }
        changedWhileAway = false
    }

    fun onBackground() {
        backgroundedOnce = true
        generationAtStop = generation()
        if (registered) {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
            registered = false
        }
        // A change seen just before leaving still deserves its scan, when we're back.
        if (pending?.isActive == true) changedWhileAway = true
        pending?.cancel()
    }

    private fun schedule(delayMs: Long) {
        pending?.cancel()
        pending = scope.launch {
            delay(delayMs)
            if (StorageAccess.hasAudioAccess(context)) scanner.scanInBackground()
        }
    }

    private fun generation(): Long =
        runCatching { MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL) }.getOrDefault(-1L)

    private companion object {
        val AUDIO: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        /** Copying an album fires many changes; wait for it to settle. */
        const val DEBOUNCE_MS = 3_000L
        const val RETURN_DELAY_MS = 800L
    }
}

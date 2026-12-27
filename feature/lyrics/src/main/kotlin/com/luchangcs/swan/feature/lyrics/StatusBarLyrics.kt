package com.luchangcs.swan.feature.lyrics

import android.Manifest
import android.app.NotificationChannel
import android.widget.Toast
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import com.luchangcs.swan.core.data.text.inAppLanguage
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.playback.PlaybackPlugin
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
 * Status bar lyrics without root where the system allows it:
 * - Android 16+: a promoted "Live Update" notification whose short critical text shows in the status bar chip.
 * - Flyme: the classic ticker flags on an ongoing notification.
 * - Rooted / LSPosed modules (Lyricon, SuperLyric, 墨·状态栏歌词): the widely supported "Lyric_Server" broadcast.
 */
@Singleton
class StatusBarLyricsController @Inject constructor(
    private val settings: SettingsRepository,
    private val session: LyricsSession,
) : PlaybackPlugin {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private data class Shown(val text: String?, val chip: String, val title: String, val playing: Boolean)
    private var lastBroadcast: String? = null
    private var appContext: Context? = null

    override fun onServiceStarted(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (job != null) return
        createChannel(app)
        job = scope.launch {
            settings.lyricsDisplay.map { it.statusBarEnabled }.distinctUntilChanged().collectLatest { enabled ->
                if (!enabled) {
                    cancel(app)
                    return@collectLatest
                }
                session.frames(200)
                    .map { f -> f.toShown() }
                    .distinctUntilChanged()
                    .collect { s -> if (s.playing && s.text != null) post(app, s.text, s.chip, s.title) else cancel(app) }
            }
        }
    }

    private fun LyricsFrame.toShown(): Shown {
        val l = line
        val text = l?.text?.takeIf { it.isNotBlank() }
        val pieces = text?.let { ChipText.chunks(it) }.orEmpty()
        val chip = pieces.getOrNull(ChipText.indexAt(pieces.size, l?.startMs ?: 0, l?.endMs ?: next?.startMs, positionMs)).orEmpty()
        return Shown(text, chip, song?.let { "${it.title} - ${it.artist}" }.orEmpty(), isPlaying)
    }

    override fun onServiceStopped() {
        job?.cancel()
        job = null
        // Otherwise an ongoing lyric notification can outlive playback.
        appContext?.let(::cancel)
    }

    private fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.inAppLanguage().getString(R.string.lyrics_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun post(context: Context, line: String, chip: String, title: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 1, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics)
            .setContentTitle(line)
            .setContentText(title)
            .setTicker(line)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .addAction(0, context.inAppLanguage().getString(R.string.lyrics_status_bar_off), turnOffIntent(context))
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
        val n = builder.build()
        // Flyme status bar lyrics: FLAG_ALWAYS_SHOW_TICKER | FLAG_ONLY_UPDATE_TICKER.
        n.flags = n.flags or 0x01000000 or 0x02000000
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
        if (line != lastBroadcast) {
            lastBroadcast = line
            broadcast(context, line)
        }
    }

    private fun turnOffIntent(context: Context): PendingIntent = PendingIntent.getService(
        context, 2,
        Intent(context, com.luchangcs.swan.core.playback.PlaybackService::class.java)
            .setAction(com.luchangcs.swan.core.playback.PlaybackService.ACTION_PLUGIN_COMMAND)
            .putExtra(com.luchangcs.swan.core.playback.PlaybackService.EXTRA_COMMAND, ACTION_OFF),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun onCommand(context: Context, action: String): Boolean {
        if (action != ACTION_OFF) return false
        scope.launch {
            settings.updateLyricsDisplay { it.copy(statusBarEnabled = false) }
            Toast.makeText(context.applicationContext, R.string.lyrics_status_bar_off_toast, Toast.LENGTH_LONG).show()
        }
        return true
    }

    private fun cancel(context: Context) {
        lastBroadcast = null
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        context.sendBroadcast(Intent("Lyric_Server").putExtra("Lyric_Type", "app_stop").putExtra("Lyric_PackName", context.packageName))
    }

    /** Protocol understood by several status bar lyrics modules. */
    private fun broadcast(context: Context, line: String) {
        context.sendBroadcast(
            Intent("Lyric_Server")
                .putExtra("Lyric_Type", "app")
                .putExtra("Lyric_Data", line)
                .putExtra("Lyric_PackName", context.packageName)
                .putExtra("Lyric_UseOwnMusicController", false),
        )
    }

    companion object {
        const val ACTION_OFF = "swan.STATUS_BAR_LYRICS_OFF"
        private const val CHANNEL = "status_bar_lyrics"
        private const val NOTIFICATION_ID = 4242
    }
}

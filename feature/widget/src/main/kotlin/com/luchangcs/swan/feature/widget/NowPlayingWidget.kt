package com.luchangcs.swan.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.SizeF
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.toBitmap
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.text.inAppLanguage
import com.luchangcs.swan.core.designsystem.component.WHITE_TEXT_MAX_LUMINANCE
import com.luchangcs.swan.core.designsystem.component.coverColorsOf
import com.luchangcs.swan.core.designsystem.component.withMaxLuminance
import com.luchangcs.swan.core.designsystem.component.withMinLuminance
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlaybackService
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.PlayerState
import com.luchangcs.swan.core.playback.QueueStore
import com.luchangcs.swan.core.playback.appLaunchIntent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun controller(): PlayerController
    fun library(): LibraryRepository
    fun queueStore(): QueueStore
    fun settings(): SettingsRepository
}

/** The next queued song shown in the large widget; [index] is its position in the play queue. */
internal data class UpNext(val index: Int, val title: String, val artist: String)

/** Snapshot rendered by the widget. */
internal data class WidgetData(
    val song: Song?,
    val playing: Boolean,
    val favorite: Boolean,
    val cover: Bitmap?,
    val background: Color,
    val accent: Color,
    val upNext: List<UpNext> = emptyList(),
    /** 1-based position of the current song in the queue (0 when unknown) and the queue length. */
    val position: Int = 0,
    val queueSize: Int = 0,
    /** Floating lyrics switched on, and whether Swan may draw them (the overlay permission). */
    val desktopLyrics: Boolean = false,
    val canOverlay: Boolean = false,
    /** Floating lyrics locked (touches pass through) rather than movable. */
    val desktopLocked: Boolean = true,
) {
    companion object {
        private const val UP_NEXT_MAX = 1
        private val DEFAULT_BG = Color(0xFF2A2320)

        /** Changes whenever the upcoming part of the queue changes. */
        fun queueKey(state: PlayerState): Int =
            (state.queue.filter { it.index > state.currentIndex }.take(UP_NEXT_MAX).map { it.songId } + state.currentIndex.toLong() + state.queue.size.toLong()).hashCode()
        private val DEFAULT_ACCENT = Color(0xFFFFC857)

        suspend fun load(context: Context): WidgetData {
            val ep = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            val state = ep.controller().state.value
            var song = state.current?.takeIf { it.path.isNotEmpty() }
            var upNext = state.queue.filter { it.index > state.currentIndex }.take(UP_NEXT_MAX)
                .mapNotNull { e -> e.song?.let { UpNext(e.index, it.title, it.artist) } }
            var position = if (song != null && state.currentIndex >= 0) state.currentIndex + 1 else 0
            var queueSize = state.queue.size
            if (song == null) {
                val saved = ep.queueStore().load()
                song = saved.songIds.getOrNull(saved.index)?.let { ep.library().songsByIds(listOf(it)).firstOrNull() }
                val nextIds = saved.songIds.drop(saved.index + 1).take(UP_NEXT_MAX)
                val byId = ep.library().songsByIds(nextIds).associateBy { it.id }
                upNext = nextIds.mapIndexedNotNull { i, id -> byId[id]?.let { UpNext(saved.index + 1 + i, it.title, it.artist) } }
                position = if (song != null) saved.index + 1 else 0
                queueSize = saved.songIds.size
            }
            val favorite = song?.let { ep.library().isFavorite(it.id).first() } ?: false
            val cover = song?.let { loadCover(context, it) }
            // The same colors as Now Playing: the color covering most of the cover behind, its accent on the play button.
            val colors = cover?.let { coverColorsOf(it) }
            // White text sits on the background and the play icon (in the background color) on the accent: keep both readable.
            val bg = (colors?.backdrop ?: DEFAULT_BG).withMaxLuminance(WHITE_TEXT_MAX_LUMINANCE)
            val accent = (colors?.vibrant ?: DEFAULT_ACCENT).withMinLuminance(0.4f)
            val lyrics = ep.settings().lyricsDisplay.first()
            val overlay = Settings.canDrawOverlays(context)
            return WidgetData(
                song, state.isPlaying && state.current?.id == song?.id, favorite, cover, darken(bg), accent, upNext, position, queueSize,
                lyrics.desktopEnabled, overlay, lyrics.desktopLocked,
            )
        }

        private suspend fun loadCover(context: Context, song: Song): Bitmap? = runCatching {
            // 560 px in RGB_565 (~610 KB) is sharp enough across a 4×4 widget and stays under the 1 MB binder limit;
            // every size of the widget shares this one bitmap.
            val request = ImageRequest.Builder(context).data(song.artwork).size(560).allowHardware(false)
                .bitmapConfig(Bitmap.Config.RGB_565).build()
            SingletonImageLoader.get(context).execute(request).image?.toBitmap()
        }.getOrNull()

        /** Keeps white text readable on any cover color. */
        private fun darken(c: Color): Color {
            val l = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
            if (l < 0.35f) return c
            val f = 0.35f / l
            return Color(c.red * f, c.green * f, c.blue * f, 1f)
        }
    }
}


/**
 * Home screen widget drawn with plain RemoteViews and pushed straight to the launcher (no rendering sessions or
 * background work that could stall): by [WidgetUpdater] while music plays, after a button press, and when the
 * launcher asks. One adaptive widget, offered at four starting sizes (bar, square, card, big cover).
 */
object NowPlayingWidget {
    private val providers = listOf(
        NowPlayingWidgetReceiver::class.java, NowPlayingWidgetSquareReceiver::class.java,
        NowPlayingWidgetCardReceiver::class.java, NowPlayingWidgetCoverReceiver::class.java,
    )
    private val lock = Mutex()

    /**
     * Redraws every Swan widget on the home screen. Off the main thread: finding the cover's colors and cutting its
     * rounded copy take long enough to drop frames in the app.
     */
    suspend fun refresh(context: Context) = lock.withLock {
        withContext(Dispatchers.Default) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = providers.flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }
            if (ids.isEmpty()) return@withContext
            val data = WidgetData.load(context)
            ids.forEach { id -> runCatching { manager.updateAppWidget(id, WidgetViews.build(context, data, manager.getAppWidgetOptions(id))) } }
        }
    }
}

internal object WidgetViews {
    private enum class Layout(val res: Int, val minWidth: Float, val minHeight: Float) {
        BAR(R.layout.widget_bar, 0f, 0f),
        SQUARE(R.layout.widget_square, 0f, 110f),
        CARD(R.layout.widget_card, 250f, 110f),
        COVER(R.layout.widget_cover, 250f, 250f),
    }

    fun build(context: Context, d: WidgetData, options: Bundle?): RemoteViews {
        val small = d.cover?.let { roundedSquare(it, 200, 28f) }
        // Android 12+: the launcher picks the layout for the widget's current size itself (also while resizing).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return RemoteViews(Layout.entries.associate { SizeF(maxOf(it.minWidth, 110f), maxOf(it.minHeight, 40f)) to views(context, d, it, small) })
        }
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        val layout = Layout.entries.last { w >= it.minWidth && h >= it.minHeight }
        return views(context, d, layout, small)
    }

    private fun views(context: Context, d: WidgetData, layout: Layout, smallCover: Bitmap?): RemoteViews = RemoteViews(context.packageName, layout.res).apply {
        // Text in the language picked in Swan, also when a widget button started the app in the background.
        val text = context.inAppLanguage()
        val white = android.graphics.Color.WHITE
        setInt(R.id.bg_color, "setColorFilter", d.background.toArgb())
        // Cover: the big widget shows it edge to edge, the others as a rounded tile.
        val cover = if (layout == Layout.COVER) d.cover else smallCover
        if (cover != null) {
            setImageViewBitmap(R.id.cover, cover)
            setViewVisibility(R.id.cover, View.VISIBLE)
            setViewVisibility(R.id.cover_placeholder, View.GONE)
        } else {
            setViewVisibility(R.id.cover, View.GONE)
            setViewVisibility(R.id.cover_placeholder, View.VISIBLE)
            setInt(R.id.cover_placeholder, "setColorFilter", d.accent.toArgb())
        }
        val open = openPlayer(context)
        setOnClickPendingIntent(if (layout == Layout.COVER) R.id.open_area else R.id.cover_box, open)
        if (layout != Layout.SQUARE) {
            setTextViewText(R.id.title, d.song?.title ?: text.getString(R.string.widget_nothing))
            val sub = listOfNotNull(d.song?.artist?.ifBlank { null }, d.song?.album?.ifBlank { null }?.takeIf { layout == Layout.COVER }).joinToString(" · ")
            setTextViewText(R.id.subtitle, sub)
            setViewVisibility(R.id.subtitle, if (sub.isEmpty()) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.text_box, open)
        }
        // Play has no backdrop: just a slightly larger icon between previous and next.
        setImageViewResource(R.id.btn_play, if (d.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        setContentDescription(R.id.btn_play, text.getString(if (d.playing) R.string.widget_pause else R.string.widget_play))
        setOnClickPendingIntent(
            R.id.btn_play,
            when {
                d.playing -> action(context, WidgetActionReceiver.PAUSE)
                // Nothing to resume: open the app instead of starting a service with nothing to play.
                d.song == null -> open
                else -> mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
            },
        )
        setOnClickPendingIntent(R.id.btn_prev, action(context, WidgetActionReceiver.PREVIOUS))
        setOnClickPendingIntent(R.id.btn_next, action(context, WidgetActionReceiver.NEXT))
        // Labels are set here rather than in the layouts: the launcher would resolve those in the system language,
        // not in the language picked for Swan.
        setContentDescription(R.id.btn_prev, text.getString(R.string.widget_previous))
        setContentDescription(R.id.btn_next, text.getString(R.string.widget_next))
        if (layout == Layout.CARD || layout == Layout.COVER) {
            setImageViewResource(R.id.btn_fav, if (d.favorite) R.drawable.ic_w_heart else R.drawable.ic_w_heart_border)
            setInt(R.id.btn_fav, "setColorFilter", if (d.favorite) d.accent.toArgb() else white)
            setViewVisibility(R.id.btn_fav, if (d.song != null) View.VISIBLE else View.INVISIBLE)
            setOnClickPendingIntent(R.id.btn_fav, action(context, WidgetActionReceiver.FAVORITE))
            setContentDescription(R.id.btn_fav, text.getString(if (d.favorite) R.string.widget_unfavorite else R.string.widget_favorite))
        }
        if (layout == Layout.COVER) {
            setTextViewText(R.id.position, if (d.position > 0 && d.queueSize > 1) "${d.position} / ${d.queueSize}" else "")
            setViewVisibility(R.id.position, if (d.position > 0 && d.queueSize > 1) View.VISIBLE else View.GONE)
            val next = d.upNext.firstOrNull()
            setTextViewText(
                R.id.next_up,
                when {
                    d.song == null -> ""
                    next != null -> text.getString(R.string.widget_next_song, next.title)
                    else -> text.getString(R.string.widget_up_next_empty)
                },
            )
            // Always (re)set: RemoteViews updates keep the last tap action otherwise, so "queue ends here" would still skip.
            setOnClickPendingIntent(R.id.next_up, if (next != null) skipTo(context, next.index) else openPlayer(context))
            // Same three states as the notification button: off → shown and locked → unlocked → off.
            val lyricsOn = d.desktopLyrics && d.canOverlay
            setImageViewResource(
                R.id.btn_lyrics,
                when {
                    !lyricsOn -> com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_off
                    d.desktopLocked -> com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_locked
                    else -> com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_unlocked
                },
            )
            setInt(R.id.btn_lyrics, "setColorFilter", if (lyricsOn) d.accent.toArgb() else white)
            // Without the "display over other apps" permission the button opens that setting instead.
            setOnClickPendingIntent(R.id.btn_lyrics, if (d.canOverlay) action(context, WidgetActionReceiver.DESKTOP_LYRICS) else overlaySettings(context))
            setContentDescription(
                R.id.btn_lyrics,
                text.getString(
                    when {
                        !lyricsOn -> R.string.widget_lyrics_show
                        d.desktopLocked -> R.string.widget_lyrics_unlock
                        else -> R.string.widget_lyrics_hide
                    },
                ),
            )
        }
    }

    private fun openPlayer(context: Context): PendingIntent {
        val intent = appLaunchIntent(context)
            .putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun overlaySettings(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 2,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Previous / next / pause / favorite / floating lyrics: handled in-process, without starting a foreground service. */
    private fun action(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, WidgetActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Play goes to the service as a media button: starting it from a widget tap is allowed in the background. */
    private fun mediaKey(context: Context, keyCode: Int): PendingIntent = PendingIntent.getForegroundService(
        context, 100 + keyCode,
        Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, PlaybackService::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Plays a queue position (the service also restores the queue if it wasn't running). */
    private fun skipTo(context: Context, index: Int): PendingIntent = PendingIntent.getForegroundService(
        context, 200,
        Intent(PlaybackService.ACTION_SKIP_TO)
            .setComponent(ComponentName(context, PlaybackService::class.java))
            .putExtra(PlaybackService.EXTRA_INDEX, index),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The cover cropped square with rounded corners, for the small tile (RemoteViews can't clip images on Android 10–11). */
    private fun roundedSquare(src: Bitmap, size: Int, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val side = minOf(src.width, src.height).toFloat()
        val scale = size / side
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(
                Matrix().apply {
                    postTranslate(-(src.width - side) / 2f, -(src.height - side) / 2f)
                    postScale(scale, scale)
                },
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        Canvas(out).drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        return out
    }
}

/** Common receiver of the four widget sizes: draws on the launcher's request (placed, resized, after an update). */
abstract class NowPlayingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) = redraw(context)

    private fun redraw(context: Context) {
        val pending = goAsync()
        WidgetScope.launch {
            try {
                NowPlayingWidget.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

/** The 4×1 widget (class name kept so widgets placed with earlier versions stay). */
class NowPlayingWidgetReceiver : NowPlayingWidgetProvider()
class NowPlayingWidgetSquareReceiver : NowPlayingWidgetProvider()
class NowPlayingWidgetCardReceiver : NowPlayingWidgetProvider()
class NowPlayingWidgetCoverReceiver : NowPlayingWidgetProvider()

internal val WidgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Widget buttons that act through the media controller (or settings) and then redraw the widgets at once. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val ep = EntryPointAccessors.fromApplication(app, WidgetEntryPoint::class.java)
        val pending = goAsync()
        WidgetScope.launch {
            try {
                val c = ep.controller()
                when (intent.action) {
                    PREVIOUS -> c.previous()
                    NEXT -> c.next()
                    PAUSE -> c.pause()
                    FAVORITE -> WidgetData.load(app).song?.id?.takeIf { it > 0 }?.let { id ->
                        ep.library().setFavorite(id, !ep.library().isFavorite(id).first())
                    }
                    // Off → shown and locked (touches pass through) → unlocked (move it, use its buttons) → off.
                    DESKTOP_LYRICS -> {
                        val s = ep.settings().lyricsDisplay.first()
                        val message = when {
                            !s.desktopEnabled -> R.string.widget_lyrics_toast_shown.also { ep.settings().updateLyricsDisplay { it.copy(desktopEnabled = true, desktopLocked = true) } }
                            s.desktopLocked -> R.string.widget_lyrics_toast_unlocked.also { ep.settings().updateLyricsDisplay { it.copy(desktopLocked = false) } }
                            else -> R.string.widget_lyrics_toast_hidden.also { ep.settings().updateLyricsDisplay { it.copy(desktopEnabled = false) } }
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(app, app.inAppLanguage().getString(message), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                // Playback changes also redraw through WidgetUpdater; this covers the rest (and a stopped service).
                delay(300)
                NowPlayingWidget.refresh(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val PREVIOUS = "com.luchangcs.swan.widget.PREVIOUS"
        const val NEXT = "com.luchangcs.swan.widget.NEXT"
        const val PAUSE = "com.luchangcs.swan.widget.PAUSE"
        const val FAVORITE = "com.luchangcs.swan.widget.FAVORITE"
        const val DESKTOP_LYRICS = "com.luchangcs.swan.widget.DESKTOP_LYRICS"
    }
}

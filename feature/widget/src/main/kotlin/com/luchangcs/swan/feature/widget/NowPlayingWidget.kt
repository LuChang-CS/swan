package com.luchangcs.swan.feature.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.palette.graphics.Palette
import com.luchangcs.swan.core.designsystem.component.withMaxLuminance
import com.luchangcs.swan.core.designsystem.component.withMinLuminance
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.toBitmap
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlaybackService
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.QueueStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun controller(): PlayerController
    fun library(): LibraryRepository
    fun queueStore(): QueueStore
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
) {
    companion object {
        private const val UP_NEXT_MAX = 1
        private val DEFAULT_BG = Color(0xFF2A2320)

        /** Changes whenever the upcoming part of the queue changes. */
        fun queueKey(state: com.luchangcs.swan.core.playback.PlayerState): Int =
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
            val palette = cover?.let { Palette.from(it).maximumColorCount(16).generate() }
            // White text sits on the background and the play icon (in the background color) on the accent: keep both readable.
            val bg = (palette?.let { p -> (p.darkMutedSwatch ?: p.darkVibrantSwatch ?: p.mutedSwatch)?.rgb?.let { Color(it) } } ?: DEFAULT_BG)
                .withMaxLuminance(com.luchangcs.swan.core.designsystem.component.WHITE_TEXT_MAX_LUMINANCE)
            val accent = (palette?.let { p -> (p.lightVibrantSwatch ?: p.vibrantSwatch ?: p.lightMutedSwatch)?.rgb?.let { Color(it) } } ?: DEFAULT_ACCENT)
                .withMinLuminance(0.4f)
            return WidgetData(song, state.isPlaying && state.current?.id == song?.id, favorite, cover, darken(bg), accent, upNext, position, queueSize)
        }

        /** Re-renders while a Glance session is open; [NowPlayingWidget.refresh] starts a new session when needed. */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        fun updates(context: Context): kotlinx.coroutines.flow.Flow<WidgetData> {
            val ep = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            return ep.controller().state
                .map { Triple(it.current?.id, it.isPlaying, queueKey(it)) }
                .distinctUntilChanged()
                .flatMapLatest { key -> (key.first?.let { ep.library().isFavorite(it) } ?: flowOf(false)).map { key to it } }
                .distinctUntilChanged()
                .mapLatest { load(context) }
        }

        private suspend fun loadCover(context: Context, song: Song): Bitmap? = runCatching {
            // 540 px in RGB_565 stays sharp across a 4×4 widget while keeping the RemoteViews bitmap well under the binder limit.
            val request = ImageRequest.Builder(context).data(song.artwork).size(540).allowHardware(false)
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

class NowPlayingWidget : GlanceAppWidget() {
    // Exact: layouts adapt to the real size (e.g. how many "up next" rows fit), not to the nearest preset.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetData.load(context)
        provideContent {
            val data by remember { WidgetData.updates(context) }.collectAsState(initial)
            WidgetContent(context, data)
        }
    }

    companion object {

        suspend fun refresh(context: Context) = NowPlayingWidget().updateAll(context)
    }
}

/** The 4×1 widget. The others are the same widget offered at other starting sizes in the launcher's picker. */
class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()
}

class NowPlayingWidgetSquareReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()
}

class NowPlayingWidgetCardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()
}

class NowPlayingWidgetCoverReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()
}

class ToggleFavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val id = WidgetData.load(context).song?.id ?: return
        ep.library().setFavorite(id, !ep.library().isFavorite(id).first())
        NowPlayingWidget.refresh(context)
    }
}

/**
 * Previous / next / pause don't start playback, so they go through the media controller (binding the service, no
 * foreground promise to keep); see [TransportAction].
 */
private fun transport(command: String): Action = actionRunCallback<TransportAction>(actionParametersOf(TransportAction.COMMAND to command))

class TransportAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val c = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java).controller()
        when (parameters[COMMAND]) {
            PREVIOUS -> c.previous()
            NEXT -> c.next()
            PAUSE -> c.pause()
        }
    }

    companion object {
        val COMMAND = ActionParameters.Key<String>("command")
        const val PREVIOUS = "previous"
        const val NEXT = "next"
        const val PAUSE = "pause"
    }
}

/** Media button intent handled by Media3's MediaSessionService; starting it from a widget tap is allowed in the background. */
private fun mediaKey(context: Context, keyCode: Int): Action = actionStartService(
    Intent(Intent.ACTION_MEDIA_BUTTON)
        .setComponent(ComponentName(context, PlaybackService::class.java))
        .setData(Uri.parse("swan-widget://key/$keyCode"))
        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode)),
    isForegroundService = true,
)

/** Jumps to a queue position (handled by PlaybackService, which also restores the queue if it wasn't running). */
private fun skipTo(context: Context, index: Int): Action = actionStartService(
    Intent(PlaybackService.ACTION_SKIP_TO)
        .setComponent(ComponentName(context, PlaybackService::class.java))
        .setData(Uri.parse("swan-widget://skip/$index"))
        .putExtra(PlaybackService.EXTRA_INDEX, index),
    isForegroundService = true,
)

private fun openPlayer(context: Context): Action {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return actionStartActivity(intent)
}

@Composable
private fun WidgetContent(context: Context, d: WidgetData) {
    val size = LocalSize.current
    val white = ColorProvider(Color.White)
    val dim = ColorProvider(Color.White.copy(alpha = 0.72f))
    val playAction = when {
        d.playing -> transport(TransportAction.PAUSE)
        // Nothing to resume: open the app instead of starting a service that would have nothing to play.
        d.song == null -> openPlayer(context)
        else -> mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
    }
    val title = d.song?.title ?: context.getString(R.string.widget_nothing)
    val artist = d.song?.artist.orEmpty()

    @Composable
    fun Cover(sizeDp: Int) {
        if (d.cover != null) {
            Image(
                ImageProvider(d.cover), d.song?.album ?: title, contentScale = ContentScale.Crop,
                modifier = GlanceModifier.size(sizeDp.dp).cornerRadius(14.dp).clickable(openPlayer(context)),
            )
        } else {
            Box(GlanceModifier.size(sizeDp.dp).cornerRadius(14.dp).background(ColorProvider(d.accent)).clickable(openPlayer(context)), contentAlignment = Alignment.Center) {
                Image(ImageProvider(R.drawable.ic_w_note), null, colorFilter = ColorFilter.tint(ColorProvider(d.background)), modifier = GlanceModifier.size((sizeDp / 2).dp))
            }
        }
    }

    @Composable
    fun Button(icon: Int, label: Int, action: Action, big: Boolean = false, tint: ColorProvider = white) {
        val box = if (big) 48 else 40
        Box(
            GlanceModifier.size(box.dp).cornerRadius((box / 2).dp)
                .background(if (big) ColorProvider(d.accent) else ColorProvider(Color.Transparent))
                .clickable(action),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                ImageProvider(icon), context.getString(label),
                colorFilter = ColorFilter.tint(if (big) ColorProvider(d.background) else tint),
                modifier = GlanceModifier.size(if (big) 28.dp else 24.dp),
            )
        }
    }

    @Composable
    fun Controls(favorite: Boolean) {
        if (favorite) {
            Button(
                if (d.favorite) R.drawable.ic_w_heart else R.drawable.ic_w_heart_border, R.string.widget_favorite,
                actionRunCallback<ToggleFavoriteAction>(), tint = if (d.favorite) ColorProvider(d.accent) else white,
            )
            Spacer(GlanceModifier.width(4.dp))
        }
        Button(R.drawable.ic_w_prev, R.string.widget_previous, transport(TransportAction.PREVIOUS))
        Spacer(GlanceModifier.width(4.dp))
        Button(if (d.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play, if (d.playing) R.string.widget_pause else R.string.widget_play, playAction, big = true)
        Spacer(GlanceModifier.width(4.dp))
        Button(R.drawable.ic_w_next, R.string.widget_next, transport(TransportAction.NEXT))
    }

    val bg = GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(ColorProvider(d.background))
    when {
        // Extra large (4×4): the cover fills the widget; title, controls, queue position and the next song sit on a scrim.
        size.width >= 220.dp && size.height >= 260.dp -> Box(bg.clickable(openPlayer(context))) {
            if (d.cover != null) {
                Image(ImageProvider(d.cover), d.song?.album ?: title, contentScale = ContentScale.Crop, modifier = GlanceModifier.fillMaxSize())
            } else {
                Box(GlanceModifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(R.drawable.ic_w_note), null, colorFilter = ColorFilter.tint(ColorProvider(d.accent)), modifier = GlanceModifier.size(72.dp))
                }
            }
            Column(GlanceModifier.fillMaxSize()) {
                if (d.position > 0 && d.queueSize > 1) {
                    Row(GlanceModifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.End) {
                        Text(
                            "${d.position} / ${d.queueSize}",
                            style = TextStyle(color = white, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.background(ColorProvider(Color.Black.copy(alpha = 0.6f))).cornerRadius(10.dp)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                Column(GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_scrim)).padding(start = 16.dp, end = 8.dp, top = 40.dp, bottom = 4.dp)) {
                    Text(title, maxLines = 1, style = TextStyle(color = white, fontSize = 20.sp, fontWeight = FontWeight.Bold))
                    val line = listOfNotNull(artist.ifBlank { null }, d.song?.album?.ifBlank { null }).joinToString(" · ")
                    if (line.isNotEmpty()) Text(line, maxLines = 1, style = TextStyle(color = dim, fontSize = 13.sp))
                    Spacer(GlanceModifier.height(8.dp))
                    // Previous / play / next stay centered; the heart sits in the bottom-right corner next to "Next: …".
                    Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                        Controls(favorite = false)
                    }
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val next = d.upNext.firstOrNull()
                        Text(
                            when {
                                d.song == null -> ""
                                next != null -> context.getString(R.string.widget_next_song, next.title)
                                else -> context.getString(R.string.widget_up_next_empty)
                            },
                            maxLines = 1,
                            style = TextStyle(color = dim, fontSize = 12.sp),
                            modifier = GlanceModifier.defaultWeight().let { m -> next?.let { m.clickable(skipTo(context, it.index)) } ?: m },
                        )
                        if (d.song != null) {
                            Button(
                                if (d.favorite) R.drawable.ic_w_heart else R.drawable.ic_w_heart_border, R.string.widget_favorite,
                                actionRunCallback<ToggleFavoriteAction>(), tint = if (d.favorite) ColorProvider(d.accent) else white,
                            )
                        }
                    }
                }
            }
        }
        // Square: big cover with a control strip.
        size.width < 220.dp && size.height >= 130.dp -> Column(bg.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(GlanceModifier.defaultWeight().fillMaxWidth(), contentAlignment = Alignment.Center) { Cover(((size.height.value - 70).toInt()).coerceAtMost(size.width.value.toInt() - 20)) }
            Spacer(GlanceModifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Controls(favorite = false) }
        }
        // Small: cover + play.
        size.width < 220.dp -> Row(bg.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(((size.height.value - 12).toInt()).coerceIn(36, 64))
            Spacer(GlanceModifier.defaultWeight())
            Button(if (d.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play, R.string.widget_play, playAction, big = true)
        }
        // Large: cover, text and all controls.
        size.height >= 130.dp -> Row(bg.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(((size.height.value - 28).toInt()).coerceAtMost(160))
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, maxLines = 2, style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                if (artist.isNotEmpty()) Text(artist, maxLines = 1, style = TextStyle(color = dim, fontSize = 14.sp))
                Spacer(GlanceModifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Controls(favorite = true) }
            }
        }
        // Medium: one row.
        else -> Row(bg.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(((size.height.value - 12).toInt()).coerceIn(40, 72))
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(title, maxLines = 1, style = TextStyle(color = white, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                if (artist.isNotEmpty()) Text(artist, maxLines = 1, style = TextStyle(color = dim, fontSize = 13.sp))
            }
            Controls(favorite = false)
        }
    }
}

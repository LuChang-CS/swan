package com.luchangcs.swan.feature.lyrics

import android.app.Activity
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MicExternalOff
import androidx.compose.material.icons.rounded.MicExternalOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.luchangcs.swan.core.data.settings.LyricsDisplaySettings
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.text.inAppLanguage
import com.luchangcs.swan.core.playback.PlaybackPlugin
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.PluginCommand
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Floating lyrics window (TYPE_APPLICATION_OVERLAY). Shown while enabled, permitted and a song is loaded, except over
 * Swan's own Now Playing (which shows the lyrics already) and, if chosen, a few seconds after playback pauses.
 * Locked = touches pass through to the app below.
 */
@Singleton
class DesktopLyricsController @Inject constructor(
    private val settings: SettingsRepository,
    private val session: LyricsSession,
    private val player: PlayerController,
) : PlaybackPlugin {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var params: WindowManager.LayoutParams? = null
    // Each window added counts up; its content reports the first time it draws a lyrics frame (see [watchFirstFrame]).
    private var generation = 0
    private var drewFrame = false
    private var watchdog: Job? = null
    private lateinit var appContext: Context
    private val appInForeground = MutableStateFlow(false)
    private val foregroundObserver = LifecycleEventObserver { source, _ ->
        appInForeground.value = source.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    private var inApp = false
    // Bumped when "display over other apps" is granted or taken away, which may happen with Swan in the background
    // (the permission page opened from the notification): nothing else would make the window show then.
    private val overlayChanges = MutableStateFlow(0)
    private val overlayWatcher = AppOpsManager.OnOpChangedListener { _, pkg ->
        if (pkg == appContext.packageName) {
            scope.launch {
                overlayChanges.value++
                // Once more a moment later, in case the permission check lags behind the change.
                delay(OVERLAY_RECHECK_MS)
                overlayChanges.value++
            }
        }
    }
    val display: StateFlow<LyricsDisplaySettings> get() = displayState
    private val displayState = MutableStateFlow(LyricsDisplaySettings())

    override fun commands() = listOf(PluginCommand(ACTION_TOGGLE, R.string.lyrics_desktop, com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics))

    /** The notification button shows the state, and is labelled with what a tap does next (off → on → unlock → off). */
    override fun commandsFlow() = settings.lyricsDisplay.map { s ->
        listOf(
            when {
                !s.desktopEnabled -> PluginCommand(ACTION_TOGGLE, R.string.lyrics_action_show, com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_off)
                s.desktopLocked -> PluginCommand(ACTION_TOGGLE, R.string.lyrics_action_unlock, com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_locked)
                else -> PluginCommand(ACTION_TOGGLE, R.string.lyrics_action_hide, com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics_unlocked)
            },
        )
    }.distinctUntilChanged()

    override fun onServiceStarted(context: Context) {
        appContext = context.applicationContext
        if (observeJob != null) return
        ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
        runCatching {
            appContext.getSystemService(AppOpsManager::class.java)
                .startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, appContext.packageName, overlayWatcher)
        }
        observeJob = scope.launch {
            // Pauses count after a few seconds, so skipping or a quick pause doesn't make the window blink.
            val playingLately = player.state.map { it.isPlaying }.distinctUntilChanged().transformLatest { playing ->
                if (!playing) delay(HIDE_AFTER_PAUSE_MS)
                emit(playing)
            }
            combine(
                combine(settings.lyricsDisplay, overlayChanges) { s, _ -> s }, appInForeground, player.playerScreenVisible,
                player.state.map { it.current != null }.distinctUntilChanged(), playingLately,
            ) { s, inApp, np, hasSong, playing -> Visibility(s, inApp, inApp && np, hasSong, playing) }
                .collect { v ->
                    val s = v.settings
                    // Drawn as locked inside Swan (no buttons that couldn't be tapped there).
                    displayState.value = if (v.inApp) s.copy(desktopLocked = true) else s
                    // Unlocked it stays while paused: its play button is right there.
                    val pausedAway = s.desktopHideWhenPaused && (s.desktopLocked || v.inApp) && !v.playing
                    val visible = s.desktopEnabled && !v.overPlayer && v.hasSong && !pausedAway && Settings.canDrawOverlays(appContext)
                    inApp = v.inApp
                    if (visible) show(s) else hide()
                    // Inside Swan it never takes taps meant for the app (e.g. the mini player under it).
                    params?.let { p -> applyLock(p, s.desktopLocked || v.inApp) }
                }
        }
    }

    override fun onCommand(context: Context, action: String): Boolean {
        if (action != ACTION_TOGGLE) return false
        appContext = context.applicationContext
        scope.launch {
            val s = settings.lyricsDisplay.first()
            val message = when {
                !Settings.canDrawOverlays(appContext) -> {
                    // Switched on now (as in the app), so they appear as soon as the permission is granted.
                    if (!s.desktopEnabled) settings.updateLyricsDisplay { it.copy(desktopEnabled = true, desktopLocked = true) }
                    requestPermission(appContext)
                    null
                }
                // Off → shown and locked (touches pass through) → unlocked (move it, use its buttons) → off.
                !s.desktopEnabled -> {
                    settings.updateLyricsDisplay { it.copy(desktopEnabled = true, desktopLocked = true) }
                    R.string.lyrics_toast_shown
                }
                s.desktopLocked -> {
                    settings.updateLyricsDisplay { it.copy(desktopLocked = false) }
                    R.string.lyrics_toast_unlocked
                }
                else -> {
                    settings.updateLyricsDisplay { it.copy(desktopEnabled = false) }
                    R.string.lyrics_toast_hidden
                }
            }
            message?.let { Toast.makeText(appContext, it, Toast.LENGTH_SHORT).show() }
        }
        return true
    }

    override fun onServiceStopped() {
        // Stop watching too: a setting or the app coming to the front would otherwise show the window again, with
        // nothing playing and no notification to close it from.
        observeJob?.cancel()
        observeJob = null
        ProcessLifecycleOwner.get().lifecycle.removeObserver(foregroundObserver)
        runCatching { appContext.getSystemService(AppOpsManager::class.java).stopWatchingMode(overlayWatcher) }
        hide()
    }

    fun requestPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (context is Activity) {
            Toast.makeText(context, R.string.lyrics_overlay_permission, Toast.LENGTH_LONG).show()
            context.startActivity(intent)
            return
        }
        // From the media notification Android doesn't allow opening a screen directly: offer a tappable notice instead.
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(HINT_CHANNEL, context.inAppLanguage().getString(R.string.lyrics_desktop), NotificationManager.IMPORTANCE_DEFAULT))
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, HINT_CHANNEL)
            .setSmallIcon(com.luchangcs.swan.core.playback.R.drawable.ic_notification_lyrics)
            .setContentTitle(context.inAppLanguage().getString(R.string.lyrics_desktop))
            .setContentText(context.inAppLanguage().getString(R.string.lyrics_overlay_permission))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(HINT_NOTIFICATION_ID, n) }
    }

    private fun show(s: LyricsDisplaySettings) {
        if (view != null) return
        addWindow(s)
        watchFirstFrame()
    }

    /**
     * Makes sure the window gets past its first drawing. Added while the "display over other apps" page is in front
     * (which hides such windows), as after granting that permission from the notification, it could draw once and
     * never again on some phones (seen on Samsung): the song's name stayed and no lyrics came. Then it's replaced by a
     * new window, a few times, further apart each time, until one updates.
     */
    private fun watchFirstFrame() {
        watchdog?.cancel()
        watchdog = scope.launch {
            var wait = FIRST_FRAME_TIMEOUT_MS
            repeat(MAX_WINDOW_RETRIES) {
                delay(wait)
                if (drewFrame || view == null) return@launch
                removeWindow()
                addWindow(displayState.value)
                wait *= 2
            }
        }
    }

    /** From the window's content: it drew a lyrics frame (for window [gen]). */
    internal fun onFrameDrawn(gen: Int) {
        if (gen == generation) drewFrame = true
    }

    private fun addWindow(s: LyricsDisplaySettings) {
        val gen = ++generation
        drewFrame = false
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = appContext.resources.displayMetrics
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (metrics.heightPixels * s.positionY).toInt().coerceIn(0, metrics.heightPixels - 200)
        }
        applyLock(p, s.desktopLocked || inApp)
        val o = OverlayOwner().also { it.start() }
        val v = ComposeView(appContext).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent {
                DesktopLyricsContent(
                    controller = this@DesktopLyricsController,
                    generation = gen,
                    onDrag = { dy -> moveBy(dy) },
                    onDragEnd = { savePosition() },
                )
            }
        }
        wm.addView(v, p)
        view = v
        owner = o
        params = p
    }

    private fun hide() {
        watchdog?.cancel()
        watchdog = null
        removeWindow()
    }

    private fun removeWindow() {
        val v = view ?: return
        runCatching { (appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
        owner?.stop()
        view = null
        owner = null
        params = null
    }

    private fun applyLock(p: WindowManager.LayoutParams, locked: Boolean) {
        val flags = if (locked) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        if (flags != p.flags) {
            p.flags = flags
            view?.let { runCatching { (appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(it, p) } }
        }
    }

    private fun moveBy(dy: Float) {
        val p = params ?: return
        val v = view ?: return
        val h = appContext.resources.displayMetrics.heightPixels
        p.y = (p.y + dy.toInt()).coerceIn(0, h - v.height.coerceAtLeast(1))
        runCatching { (appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(v, p) }
    }

    private fun savePosition() {
        val p = params ?: return
        val h = appContext.resources.displayMetrics.heightPixels.toFloat()
        scope.launch { settings.updateLyricsDisplay { it.copy(positionY = (p.y / h).coerceIn(0f, 0.95f)) } }
    }

    internal fun frames() = session.frames(80)
    internal val playerState get() = player.state
    internal fun togglePlay() = player.togglePlay()
    internal fun next() = player.next()
    internal fun previous() = player.previous()
    internal fun update(transform: (LyricsDisplaySettings) -> LyricsDisplaySettings) = scope.launch { settings.updateLyricsDisplay(transform) }

    companion object {
        const val ACTION_TOGGLE = PluginCommand.DESKTOP_LYRICS
        private const val HIDE_AFTER_PAUSE_MS = 3_000L
        private const val OVERLAY_RECHECK_MS = 500L
        private const val FIRST_FRAME_TIMEOUT_MS = 1_500L
        private const val MAX_WINDOW_RETRIES = 6
        private const val HINT_CHANNEL = "swan_hints"
        private const val HINT_NOTIFICATION_ID = 7342
    }
}

private data class Visibility(val settings: LyricsDisplaySettings, val inApp: Boolean, val overPlayer: Boolean, val hasSong: Boolean, val playing: Boolean)

/** Minimal lifecycle / saved-state owners so Compose can run inside a WindowManager view. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start() {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

@Composable
private fun DesktopLyricsContent(controller: DesktopLyricsController, generation: Int, onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
    // Followed for as long as the window exists, whatever its stand-in lifecycle says: the controller shows and
    // removes the window, so nothing here should wait for a lifecycle to be started.
    val s by controller.display.collectAsState()
    val frame by remember { controller.frames() }.collectAsState(initial = null)
    val playerState by controller.playerState.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    var colors by remember { mutableStateOf(false) }
    val f = frame
    // Runs only once the window has redrawn with a frame: it isn't stuck on its first drawing.
    LaunchedEffect(f != null) { if (f != null) controller.onFrameDrawn(generation) }
    val played = Color(s.playedColor.toInt())
    val unplayed = Color(s.unplayedColor.toInt())
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .background(Color.Black.copy(alpha = if (expanded) maxOf(0.45f, s.backgroundAlpha) else s.backgroundAlpha), RoundedCornerShape(16.dp))
            .pointerInput(s.desktopLocked) {
                if (!s.desktopLocked) detectTapGestures { expanded = !expanded; colors = false }
            }
            .pointerInput(s.desktopLocked) {
                if (!s.desktopLocked) detectDragGestures(onDragEnd = onDragEnd) { change, amount -> change.consume(); onDrag(amount.y) }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        val line = f?.line
        // Before the first lyrics frame, the song playing (the window shows only with one).
        val title = (f?.song ?: playerState.current)?.let { "${it.title} - ${it.artist}" }.orEmpty()
        val first: String
        val second: String?
        val firstIsCurrent: Boolean
        when {
            line == null -> { first = title.ifEmpty { "♪" }; second = null; firstIsCurrent = true }
            s.showTranslation && line.translation != null -> { first = line.text; second = line.translation; firstIsCurrent = true }
            s.twoLines -> {
                // Alternate: even lines on top, odd lines at the bottom (like QQ Music / NetEase desktop lyrics).
                val next = f.next?.text
                if (f.index % 2 == 0) { first = line.text; second = next; firstIsCurrent = true } else { first = next.orEmpty(); second = line.text; firstIsCurrent = false }
            }
            else -> { first = line.text; second = null; firstIsCurrent = true }
        }
        val progress = if (s.karaoke) f?.lineProgress ?: 0f else 1f
        LyricText(first, s, if (firstIsCurrent) progress else -1f, played, unplayed, TextAlign.Start)
        if (second != null) {
            LyricText(second, s, if (!firstIsCurrent) progress else -1f, played, unplayed, if (s.showTranslation && line?.translation != null) TextAlign.Start else TextAlign.End, small = s.showTranslation && line?.translation != null)
        }
        if (expanded && !s.desktopLocked) {
            // The strings follow the language picked in Swan, which this window's own context doesn't know about.
            val context = LocalContext.current
            val text = remember(context) { context.inAppLanguage() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Ctl(Icons.Rounded.Lock) { controller.update { it.copy(desktopLocked = true) }; expanded = false }
                Ctl(Icons.Rounded.Palette, text.getString(R.string.lyrics_desktop_colors), selected = colors) { colors = !colors }
                Ctl(Icons.Rounded.TextDecrease) { controller.update { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(12)) } }
                Ctl(Icons.Rounded.SkipPrevious) { controller.previous() }
                Ctl(if (f?.isPlaying == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { controller.togglePlay() }
                Ctl(Icons.Rounded.SkipNext) { controller.next() }
                Ctl(Icons.Rounded.TextIncrease) { controller.update { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(40)) } }
                Ctl(
                    if (s.karaoke) Icons.Rounded.MicExternalOn else Icons.Rounded.MicExternalOff, text.getString(R.string.lyrics_karaoke),
                    selected = s.karaoke,
                ) { controller.update { it.copy(karaoke = !it.karaoke) } }
                Ctl(Icons.Rounded.Close) { controller.update { it.copy(desktopEnabled = false) } }
            }
            if (colors) {
                Column(Modifier.padding(top = 4.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverlaySwatches(text.getString(R.string.lyrics_played_color), s.playedColor) { c -> controller.update { it.copy(playedColor = c) } }
                    OverlaySwatches(text.getString(R.string.lyrics_unplayed_color), s.unplayedColor) { c -> controller.update { it.copy(unplayedColor = c) } }
                }
            }
        }
    }
}

/** One of the buttons in a row sharing its width, narrower than usual on a narrow screen. [selected]: a switch that's on. */
@Composable
private fun RowScope.Ctl(icon: ImageVector, description: String? = null, selected: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.iconButtonColors(containerColor = if (selected) Color.White.copy(alpha = 0.2f) else Color.Transparent),
        ) { Icon(icon, description, tint = Color.White) }
    }
}

/** A row of the colours the lyrics can take, as on the settings page, with the one in use ringed. */
@Composable
private fun OverlaySwatches(label: String, selected: Long, onPick: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            label, style = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LyricsSwatches.forEach { c ->
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(Color(c.toInt()))
                        .border(if (c == selected) 2.5.dp else 1.dp, Color.White.copy(alpha = if (c == selected) 1f else 0.35f), CircleShape)
                        .clickable { onPick(c) },
                )
            }
        }
    }
}

/**
 * One lyric line with optional outline. [progress] ≥ 0 highlights the sung part left-to-right (the share of its
 * characters sung); < 0 = not current.
 */
@Composable
private fun LyricText(text: String, s: LyricsDisplaySettings, progress: Float, played: Color, unplayed: Color, align: TextAlign, small: Boolean = false) {
    val size = (if (small) s.fontSizeSp * 0.75f else s.fontSizeSp.toFloat()).sp
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val fill: Brush = when {
        progress < 0 -> SolidColor(unplayed.copy(alpha = 0.75f))
        // Across the text itself, up to the character being sung: spread over the whole width, a line lined up to the
        // start was lit before it was sung, and one lined up to the end only after.
        else -> layout?.takeIf { it.layoutInput.text.text == text }?.let { sungBrush(it, progress, played, unplayed) }
            ?: Brush.horizontalGradient(0f to played, progress to played, progress to unplayed, 1f to unplayed)
    }
    val base = TextStyle(fontSize = size, fontWeight = FontWeight.Bold, textAlign = align)
    Box(Modifier.fillMaxWidth()) {
        if (s.stroke) {
            BasicText(
                text, style = base.copy(color = Color.Black.copy(alpha = 0.8f), drawStyle = Stroke(width = 4f)),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size),
            )
        }
        BasicText(
            text, style = base.copy(brush = fill),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
            onTextLayout = { layout = it },
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size),
        )
    }
}

/** Lit from the text's start to the point [progress] (a share of its characters) through it. */
private fun sungBrush(layout: TextLayoutResult, progress: Float, played: Color, unplayed: Color): Brush {
    val length = layout.layoutInput.text.length
    val left = layout.getLineLeft(0)
    val right = layout.getLineRight(0)
    if (length == 0 || right <= left) return SolidColor(played)
    val chars = progress.coerceIn(0f, 1f) * length
    val i = chars.toInt().coerceAtMost(length)
    val from = layout.getHorizontalPosition(i, usePrimaryDirection = true)
    val to = if (i < length) layout.getHorizontalPosition(i + 1, usePrimaryDirection = true) else from
    val stop = ((from + (to - from) * (chars - i) - left) / (right - left)).coerceIn(0f, 1f)
    return Brush.horizontalGradient(0f to played, stop to played, stop to unplayed, 1f to unplayed, startX = left, endX = right)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class LyricsPluginsModule {
    @Binds
    @IntoSet
    abstract fun desktop(controller: DesktopLyricsController): PlaybackPlugin

    @Binds
    @IntoSet
    abstract fun statusBar(controller: StatusBarLyricsController): PlaybackPlugin

    @Binds @IntoSet
    abstract fun car(controller: CarLyricsController): PlaybackPlugin
}

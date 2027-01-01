package com.luchangcs.swan.core.data.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ReplayGainMode { OFF, TRACK, ALBUM, SMART }

/** Extra buttons the media notification (and the lock screen) can show next to previous / play / next. */
enum class NotificationButton { NONE, FAVORITE, DESKTOP_LYRICS, SHUFFLE, REPEAT, REWIND_10, FORWARD_10 }

/** Ten-band graphic EQ (31 Hz … 16 kHz) plus preamp. */
@Serializable
data class EqProfile(
    val enabled: Boolean = false,
    val preset: String = EqPresets.FLAT,
    val gainsDb: List<Float> = List(EqPresets.BANDS) { 0f },
    val preampDb: Float = 0f,
)

@Serializable
data class AudioSettings(
    /** EQ per output, keyed by the playback module's AudioOutput.key; [DEFAULT_PROFILE] is used for outputs without their own profile. */
    val profiles: Map<String, EqProfile> = emptyMap(),
    val perDevice: Boolean = true,
    /** The mode in use, or [ReplayGainMode.OFF]. */
    val replayGain: ReplayGainMode = ReplayGainMode.OFF,
    /** The mode ReplayGain uses when on, kept while it's off so turning it back on brings the same one. */
    val replayGainMode: ReplayGainMode = ReplayGainMode.SMART,
    val rgPreampDb: Float = 0f,
    val noRgPreampDb: Float = 0f,
    val preventClipping: Boolean = true,
    val fadeOnPause: Boolean = true,
    val fadeMs: Int = 300,
    val skipSilence: Boolean = false,
    val mono: Boolean = false,
    val balance: Float = 0f,
    val resumeLongAudio: Boolean = true,
    /** Previous, more than a few seconds into a song, first goes back to its start (the usual player behaviour). */
    val previousRestarts: Boolean = true,
    val longAudioMinutes: Int = 20,
    /** Overlap between tracks in seconds; 0 = off (gapless). */
    val crossfadeSec: Int = 0,
    val crossfadeKeepAlbums: Boolean = true,
    /** Start playing when headphones or a Bluetooth audio device connect. */
    val resumeOnConnect: Boolean = false,
    /** Carry on after a call or another app's short interruption. */
    val resumeAfterInterruption: Boolean = true,
    /** Carry on when another app that took over (a video, another player) stops within a few minutes. */
    val resumeAfterOtherApps: Boolean = true,
    /** Pause for navigation prompts and other short sounds instead of playing on more quietly. */
    val pauseForShortSounds: Boolean = false,
    /** The two extra media notification buttons, by [NotificationButton] name (names, so an older app reading them can't fail). */
    val notificationButtonNames: List<String> = listOf(NotificationButton.FAVORITE.name, NotificationButton.DESKTOP_LYRICS.name),
) {
    val notificationButtons: List<NotificationButton>
        get() = List(2) { i -> notificationButtonNames.getOrNull(i)?.let { n -> NotificationButton.entries.firstOrNull { it.name == n } } ?: NotificationButton.NONE }

    fun withNotificationButton(slot: Int, button: NotificationButton): AudioSettings =
        copy(notificationButtonNames = notificationButtons.toMutableList().also { it[slot] = button }.map { it.name })

    /** The mode shown for ReplayGain, whether it's on or off. */
    val replayGainChoice: ReplayGainMode
        get() = replayGain.takeIf { it != ReplayGainMode.OFF } ?: replayGainMode.takeIf { it != ReplayGainMode.OFF } ?: ReplayGainMode.SMART

    fun withReplayGain(on: Boolean): AudioSettings =
        copy(replayGain = if (on) replayGainChoice else ReplayGainMode.OFF, replayGainMode = replayGainChoice)

    /** Chooses the mode; ReplayGain stays on or off as it was. */
    fun withReplayGainMode(mode: ReplayGainMode): AudioSettings =
        copy(replayGain = if (replayGain != ReplayGainMode.OFF) mode else ReplayGainMode.OFF, replayGainMode = mode)

    fun profileFor(outputKey: String): EqProfile =
        (if (perDevice) profiles[outputKey] else null) ?: profiles[DEFAULT_PROFILE] ?: EqProfile()

    fun withProfile(outputKey: String, profile: EqProfile): AudioSettings =
        copy(profiles = profiles + ((if (perDevice) outputKey else DEFAULT_PROFILE) to profile))

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val DEFAULT_PROFILE = "default"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun decode(text: String?): AudioSettings = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: AudioSettings()
    }
}

object EqPresets {
    const val BANDS = 10
    const val FLAT = "flat"
    const val CUSTOM = "custom"

    val ALL: List<Pair<String, List<Float>>> = listOf(
        FLAT to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "bass" to listOf(6f, 5f, 4f, 2f, 0.5f, 0f, 0f, 0f, 0f, 0f),
        "treble" to listOf(0f, 0f, 0f, 0f, 0f, 0.5f, 2f, 3.5f, 5f, 6f),
        "vocal" to listOf(-2f, -2f, -1f, 1f, 3f, 3.5f, 3f, 1.5f, 0f, -1f),
        "pop" to listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, -1f, 1f, 2f),
        "rock" to listOf(5f, 4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f),
        "jazz" to listOf(3f, 2f, 1f, 2f, -1.5f, -1.5f, 0f, 1f, 2f, 3f),
        "classical" to listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 1f, 2.5f, 3.5f),
        "electronic" to listOf(5f, 4f, 1.5f, 0f, -2f, 1f, 0f, 1.5f, 4f, 5f),
        "acoustic" to listOf(3f, 3f, 2f, 1f, 1.5f, 1f, 2f, 2.5f, 2f, 1f),
        "night" to listOf(-3f, -2f, -1f, 0f, 1f, 2f, 1.5f, 0f, -2f, -3f),
    )

    fun gains(preset: String): List<Float>? = ALL.firstOrNull { it.first == preset }?.second
}

@Serializable
data class PrefEntry(val key: String, val type: String, val values: List<String>)

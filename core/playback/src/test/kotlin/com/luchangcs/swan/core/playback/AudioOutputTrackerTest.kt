package com.luchangcs.swan.core.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.common.collect.ImmutableList
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

/** A phone casting its sound to a TV (through remote-submix), as SmartThings does with a Samsung TV. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioOutputTrackerTest {
    private val audio = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val speaker = device(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, 3)
    private val tv = device(AudioDeviceInfo.TYPE_REMOTE_SUBMIX, 1948, "0")
    private lateinit var tracker: AudioOutputTracker

    @Before
    fun setUp() {
        shadowOf(audio).setOutputDevices(listOf(speaker, tv))
        systemSends(tv)
        tracker = AudioOutputTracker(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `the TV stays listed while the speaker is picked, though Android then answers with the speaker`() {
        tracker.select(speaker)
        // What Android does while an app's only sound plays on a device it asked for.
        systemSends(speaker)
        tracker.refresh()

        assertThat(tracker.preferred.value).isEqualTo(speaker)
        assertThat(tracker.choices.value.map { it.device }).containsExactly(speaker, tv)
        assertThat(tracker.system.value.kind).isEqualTo(OutputKind.CAST)
    }

    @Test
    fun `following the system asks for the TV by name, then lets go`() {
        tracker.select(speaker)
        systemSends(speaker)
        tracker.refresh()

        tracker.followSystem()
        assertThat(tracker.pick.value).isNull()
        assertThat(tracker.preferred.value).isEqualTo(tv)
        assertThat(tracker.choices.value.single { it.current }.device).isEqualTo(tv)

        systemSends(tv)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertThat(tracker.preferred.value).isNull()
    }

    @Test
    fun `picking the TV goes back to the system the same way`() {
        tracker.select(speaker)
        systemSends(speaker)
        tracker.refresh()

        tracker.select(tv)
        assertThat(tracker.pick.value).isNull()
        assertThat(tracker.preferred.value).isEqualTo(tv)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertThat(tracker.preferred.value).isNull()
    }

    @Test
    fun `picking the speaker again during the hand-over keeps the speaker`() {
        tracker.select(speaker)
        tracker.followSystem()
        tracker.select(speaker)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertThat(tracker.pick.value).isEqualTo(speaker)
        assertThat(tracker.preferred.value).isEqualTo(speaker)
    }

    @Test
    fun `headphones connected while the speaker is picked take over`() {
        tracker.select(speaker)
        val headphones = device(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 77, "AA:BB")
        shadowOf(audio).addOutputDevice(headphones, true)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(tracker.pick.value).isNull()
        assertThat(tracker.preferred.value).isEqualTo(headphones)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertThat(tracker.preferred.value).isNull()
    }

    @Test
    fun `picking where the system already plays asks for nothing`() {
        tracker.select(tv)
        assertThat(tracker.pick.value).isNull()
        assertThat(tracker.preferred.value).isNull()
    }

    private fun systemSends(device: AudioDeviceInfo) = shadowOf(audio).setAudioDevicesForAttributes(media, ImmutableList.of(device))

    private fun device(type: Int, id: Int, address: String = ""): AudioDeviceInfo {
        val d = AudioDeviceInfoBuilder.newBuilder().setType(type).build()
        val port = ReflectionHelpers.getField<Any>(d, "mPort")
        ReflectionHelpers.setField(ReflectionHelpers.getField<Any>(port, "mHandle"), "mId", id)
        ReflectionHelpers.setField(port, "mAddress", address)
        // An output (the builder makes inputs).
        ReflectionHelpers.setField(port, "mRole", ROLE_SINK)
        return d
    }
}

/** AudioPort.ROLE_SINK (hidden). */
private const val ROLE_SINK = 2

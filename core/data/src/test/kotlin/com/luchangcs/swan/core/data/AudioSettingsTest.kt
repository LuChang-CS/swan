package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.ReplayGainMode
import org.junit.Test

class AudioSettingsTest {
    @Test fun replayGainComesBackOnWithTheModeItHad() {
        val album = AudioSettings().withReplayGain(true).withReplayGainMode(ReplayGainMode.ALBUM)
        val off = album.withReplayGain(false)
        assertThat(off.replayGain).isEqualTo(ReplayGainMode.OFF)
        assertThat(off.replayGainChoice).isEqualTo(ReplayGainMode.ALBUM)
        assertThat(off.withReplayGain(true).replayGain).isEqualTo(ReplayGainMode.ALBUM)
    }

    @Test fun choosingAModeWhileOffKeepsItOff() {
        val s = AudioSettings().withReplayGainMode(ReplayGainMode.TRACK)
        assertThat(s.replayGain).isEqualTo(ReplayGainMode.OFF)
        assertThat(s.withReplayGain(true).replayGain).isEqualTo(ReplayGainMode.TRACK)
    }

    @Test fun settingsSavedBeforeTheRememberedModeShowTheModeInUse() {
        val saved = AudioSettings.decode("""{"replayGain":"TRACK"}""")
        assertThat(saved.replayGainChoice).isEqualTo(ReplayGainMode.TRACK)
        assertThat(saved.withReplayGain(false).withReplayGain(true).replayGain).isEqualTo(ReplayGainMode.TRACK)
        assertThat(AudioSettings.decode(null).replayGainChoice).isEqualTo(ReplayGainMode.SMART)
    }
}

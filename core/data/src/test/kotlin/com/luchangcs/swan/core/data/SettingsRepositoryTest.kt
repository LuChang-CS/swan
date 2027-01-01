package com.luchangcs.swan.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.LyricsPreference
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.PrefEntry
import com.luchangcs.swan.core.data.settings.QualityField
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.SongRowStyle
import com.luchangcs.swan.core.data.settings.StatsModule
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After fun tearDown() = scope.cancel()

    private fun repository(name: String = "settings") =
        SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "$name.preferences_pb") })

    @Test fun uiChangesMadeAtTheSameTimeAreAllKept() = runBlocking {
        val repo = repository()
        val start = repo.ui.first().npBlurDp
        val changes = (1..40).map { launch(Dispatchers.Default) { repo.updateUi { it.copy(npBlurDp = it.npBlurDp + 1) } } }
        changes.forEach { it.join() }
        assertThat(repo.ui.first().npBlurDp).isEqualTo(start + 40)
    }

    @Test fun settingsThatCantBeReadShowTheDefaults() = runBlocking {
        val unreadable = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException("storage error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = throw IOException("storage error")
        }
        val repo = SettingsRepository(unreadable)
        assertThat(repo.ui.first()).isEqualTo(repository().ui.first())
        assertThat(repo.audio.first()).isEqualTo(AudioSettings())
    }

    @Test fun settingsComeBackFromABackup() = runBlocking {
        val phone = repository("phone")
        phone.updateUi {
            it.copy(
                style = UiStyle.MINIMAL, themeMode = ThemeMode.BLACK, customAccent = 0xFF336699, gradients = false,
                nowPlayingStyle = NowPlayingStyle.VINYL, npBackground = NpBackground.SOLID, npBlurDp = 12, cornerScale = 0.4f,
                npLayout = NpLayout(title = null, left = NpButton.REPEAT, right = NpButton.SHUFFLE, bottom = listOf(NpButton.QUEUE)),
                npQualityFields = setOf(QualityField.BITRATE), npSwipeSkip = false, songRowStyle = SongRowStyle.COMPACT,
                statsOrder = listOf(StatsModule.LIBRARY, StatsModule.OVERVIEW), statsHidden = setOf(StatsModule.HOURS),
            )
        }
        phone.updateAudio { it.withReplayGain(true).copy(rgPreampDb = -2.5f, fadeMs = 800) }
        phone.updateLyricsDisplay { it.copy(desktopEnabled = true, fontSizeSp = 26) }
        phone.setLyricsPreference(LyricsPreference.EMBEDDED)
        phone.setLastScanAt(123L)

        // Through the backup file's JSON, as a restore on another phone would read it.
        val json = Json.encodeToString(ListSerializer(PrefEntry.serializer()), phone.exportPreferences())
        val restored = repository("restored")
        restored.importPreferences(Json.decodeFromString(ListSerializer(PrefEntry.serializer()), json))

        assertThat(restored.ui.first()).isEqualTo(phone.ui.first())
        assertThat(restored.audio.first()).isEqualTo(phone.audio.first())
        assertThat(restored.lyricsDisplay.first()).isEqualTo(phone.lyricsDisplay.first())
        assertThat(restored.lyricsPreference.first()).isEqualTo(LyricsPreference.EMBEDDED)
        // Bookkeeping isn't part of a backup.
        assertThat(restored.lastScanAt.first()).isNull()
    }

    @Test fun aBackupValueOfAnotherTypeIsSkipped() = runBlocking {
        val repo = repository()
        repo.updateUi { it.copy(npBlurDp = 12) }
        val before = repo.ui.first()
        // np_blur is an Int here: a Boolean under that key would break every later read.
        repo.importPreferences(listOf(PrefEntry("np_blur", "b", listOf("true")), PrefEntry("unknown_key", "i", listOf("x"))))
        assertThat(repo.ui.first()).isEqualTo(before)
    }
}

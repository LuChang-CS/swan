package com.luchangcs.swan.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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

    private fun repository() = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "settings.preferences_pb") })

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
}

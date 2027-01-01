package com.luchangcs.swan.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.feature.player.NowPlayingSettings
import com.luchangcs.swan.feature.player.NpButtonsList

/** Settings › Appearance › Now Playing: the settings Now Playing's own sheet shows, with its buttons as a list. */
@Composable
fun NowPlayingSettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    SettingsPageScaffold(stringResource(R.string.appearance_np), onBack, contentPadding) {
        NowPlayingSettings(ui, { t -> viewModel.updateUi(t) }) {
            NpButtonsList(ui.npLayout) { layout -> viewModel.updateUi { it.copy(npLayout = layout) } }
        }
    }
}

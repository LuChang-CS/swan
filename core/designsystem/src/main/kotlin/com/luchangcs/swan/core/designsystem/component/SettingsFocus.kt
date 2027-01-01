package com.luchangcs.swan.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The setting a search result or help link points at (a key, or the setting's title); cleared once it has been shown.
 * Settings rows, blocks and groups look for their title here, so any page can be pointed at without extra keys.
 */
val LocalSettingsFocus = compositionLocalOf<MutableState<String?>> { mutableStateOf(null) }

/** Makes [focus] the setting to show on this page; it flashes once, not again when coming back to the page. */
@Composable
fun ProvideSettingsFocus(focus: String?, content: @Composable () -> Unit) {
    val pending = rememberSaveable { mutableStateOf(focus) }
    CompositionLocalProvider(LocalSettingsFocus provides pending, content = content)
}

/**
 * On pages built as a lazy list, rows only look for the focus once they are composed: scrolls to the item
 * [itemOf] names for the focused setting first.
 */
@Composable
fun SettingsFocusScroll(state: LazyListState, itemOf: (String) -> Int?) {
    val focus = LocalSettingsFocus.current
    LaunchedEffect(Unit) { focus.value?.let(itemOf)?.let { state.scrollToItem(it) } }
}

/** Scrolls the setting with [key] into view and flashes it when it is the one being looked for. */
@Composable
fun Modifier.settingFocus(key: String?): Modifier {
    val focus = LocalSettingsFocus.current
    if (key == null || focus.value != key) return this
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(300)
        requester.bringIntoView()
        flash.animateTo(1f, tween(250))
        delay(1_200)
        flash.animateTo(0f, tween(700))
        focus.value = null
    }
    val color = MaterialTheme.colorScheme.primary
    // Drawn over the content: a group's card would otherwise hide a highlight drawn behind it.
    return bringIntoViewRequester(requester).drawWithContent {
        drawContent()
        drawRoundRect(color.copy(alpha = 0.16f * flash.value), cornerRadius = CornerRadius(16.dp.toPx()))
    }
}

package com.luchangcs.swan.core.designsystem.component

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Brings back the bottom bar that tucked away while a list scrolled, e.g. when a page switches to content that may be
 * too short to scroll it back.
 */
val LocalRevealBottomBar = staticCompositionLocalOf<() -> Unit> { {} }

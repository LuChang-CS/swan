package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable

/**
 * The status bar's room at the top of a page, kept while the bar is hidden (Now Playing can hide it): use it instead of
 * `statusBarsPadding()`, so that nothing moves when the bar goes or comes back, nor when a swipe shows it for a moment,
 * and the page still stays clear of the camera. The page under Now Playing doesn't shift down as Now Playing closes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun stableStatusBars(): WindowInsets = WindowInsets.statusBarsIgnoringVisibility

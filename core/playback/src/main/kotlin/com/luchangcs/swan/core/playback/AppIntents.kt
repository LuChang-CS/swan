package com.luchangcs.swan.core.playback

import android.content.Context
import android.content.Intent

/**
 * Opens Swan's main screen. Not the launcher entry (`getLaunchIntentForPackage`): that is whichever icon alias is
 * enabled, and a notification or widget made before the icon changed would point at a disabled one and open nothing.
 */
fun appLaunchIntent(context: Context): Intent = Intent(Intent.ACTION_MAIN)
    .addCategory(Intent.CATEGORY_LAUNCHER)
    .setClassName(context.packageName, "com.luchangcs.swan.MainActivity")

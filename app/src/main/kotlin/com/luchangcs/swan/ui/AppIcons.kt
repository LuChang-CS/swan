package com.luchangcs.swan.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.luchangcs.swan.R
import com.luchangcs.swan.feature.settings.AppIconOption

/** Launcher icon variants, each an activity-alias in the manifest. */
object AppIcons {
    private data class Variant(val id: String, val alias: String, val label: Int, val background: Int)

    private val variants = listOf(
        Variant("default", "IconDefault", R.string.icon_default, R.drawable.ic_launcher_background),
        Variant("sunset", "IconSunset", R.string.icon_sunset, R.drawable.ic_launcher_background_sunset),
        Variant("forest", "IconForest", R.string.icon_forest, R.drawable.ic_launcher_background_forest),
        Variant("night", "IconNight", R.string.icon_night, R.drawable.ic_launcher_background_night),
        Variant("sakura", "IconSakura", R.string.icon_sakura, R.drawable.ic_launcher_background_sakura),
    )

    fun options(context: Context): List<AppIconOption> = variants.map {
        AppIconOption(it.id, context.getString(it.label), it.background, R.drawable.ic_launcher_foreground)
    }

    private fun component(context: Context, v: Variant) = ComponentName(context.packageName, "com.luchangcs.swan.${v.alias}")

    /** The icon the user chose: a pending one if it hasn't been switched yet (see [set]). */
    fun current(context: Context): String = pending(context) ?: enabled(context)

    private fun enabled(context: Context): String {
        val pm = context.packageManager
        return variants.firstOrNull { v ->
            when (pm.getComponentEnabledSetting(component(context, v))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> v.id == "default"
                else -> false
            }
        }?.id ?: "default"
    }

    /**
     * Chooses the launcher icon. It is switched once Swan has gone to the background ([applyPending]): disabling the
     * alias Swan was opened from makes the system close its task at once, which looks like a crash.
     */
    fun set(context: Context, id: String) {
        if (variants.none { it.id == id }) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (enabled(context) == id) prefs.remove(KEY_PENDING) else prefs.putString(KEY_PENDING, id)
        prefs.apply()
    }

    /** Switches to a chosen icon, if any. Call when Swan is no longer visible. */
    fun applyPending(context: Context) {
        val id = pending(context) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PENDING).apply()
        val target = variants.firstOrNull { it.id == id } ?: return
        if (enabled(context) == id) return
        val pm = context.packageManager
        // The chosen alias first, so there's always a launcher entry.
        pm.setComponentEnabledSetting(component(context, target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        variants.filter { it != target }.forEach { v ->
            pm.setComponentEnabledSetting(component(context, v), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }

    private fun pending(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PENDING, null)

    private const val PREFS = "app_icon"
    private const val KEY_PENDING = "pending"
}

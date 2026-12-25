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

    fun current(context: Context): String {
        val pm = context.packageManager
        return variants.firstOrNull { v ->
            when (pm.getComponentEnabledSetting(component(context, v))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> v.id == "default"
                else -> false
            }
        }?.id ?: "default"
    }

    /** Enables the chosen alias before disabling the others so there's always a launcher entry. */
    fun set(context: Context, id: String) {
        val target = variants.firstOrNull { it.id == id } ?: return
        if (current(context) == id) return
        val pm = context.packageManager
        pm.setComponentEnabledSetting(component(context, target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        variants.filter { it != target }.forEach { v ->
            pm.setComponentEnabledSetting(component(context, v), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}

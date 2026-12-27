package com.luchangcs.swan.core.data.text

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.io.File

/**
 * [this] context with the language picked in Swan's settings, for text shown outside Swan's screens (widgets,
 * notifications, the quick-settings tile). Activities get that language anyway, but when the process was started in
 * the background (a widget button, the playback service) its resources are in the system language.
 */
fun Context.inAppLanguage(): Context {
    val tags = pickedLanguage(this) ?: return this
    AppLanguageCache.last?.let { (key, ctx) -> if (key == tags) return ctx }
    val config = Configuration(resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tags)) }
    return createConfigurationContext(config).also { AppLanguageCache.last = tags to it }
}

private object AppLanguageCache {
    @Volatile var last: Pair<String, Context>? = null
}

/** Language tags picked in Swan ("" / null = follow the system). */
private fun pickedLanguage(context: Context): String? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return null
        return locales.toLanguageTags().ifBlank { null }
    }
    // Before Android 13 AppCompat keeps the choice in this file (autoStoreLocales).
    val file = File(context.filesDir, "androidx.appcompat.app.AppCompatDelegate.application_locales_record_file")
    val text = runCatching { file.readText() }.getOrNull() ?: return null
    return Regex("application_locales=\"([^\"]*)\"").find(text)?.groupValues?.get(1)?.ifBlank { null }
}

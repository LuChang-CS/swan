package com.luchangcs.swan.core.data.settings

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A single user-imported font file (TTF / OTF / TTC) kept in app storage. */
object CustomFont {
    fun file(context: Context) = File(File(context.filesDir, "fonts"), "custom")
    private fun nameFile(context: Context) = File(File(context.filesDir, "fonts"), "custom.name")

    fun exists(context: Context) = file(context).length() > 0

    fun name(context: Context): String? = nameFile(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    /** Copies and validates the font; returns false (and keeps the previous font) when Android can't load it. */
    suspend fun import(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val target = file(context)
        val tmp = File(target.parentFile, "custom.tmp")
        runCatching {
            target.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return@runCatching false
            Typeface.Builder(tmp).build() ?: return@runCatching false.also { tmp.delete() }
            if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
            val display = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            nameFile(context).writeText(display?.substringBeforeLast('.') ?: "")
            true
        }.getOrDefault(false).also { if (!it) tmp.delete() }
    }
}

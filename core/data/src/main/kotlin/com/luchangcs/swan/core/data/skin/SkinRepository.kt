package com.luchangcs.swan.core.data.skin

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Built-in skins plus skins the user imported from `.swanskin` files (kept in app storage). */
@Singleton
class SkinRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val version = MutableStateFlow(0)

    val builtIn: List<Skin> = Skin.BUILT_IN

    val imported: Flow<List<Skin>> = version.map { readImported() }

    private fun dir() = File(context.filesDir, "skins").apply { mkdirs() }

    private fun readImported(): List<Skin> = dir().listFiles { f -> f.extension == Skin.EXTENSION }
        ?.sortedBy { it.lastModified() }
        ?.mapNotNull { f -> runCatching { Skin.json.decodeFromString(Skin.serializer(), f.readText()) }.getOrNull() }
        .orEmpty()

    /** Reads and stores a skin file; fails for files that aren't skins or are suspiciously large. */
    suspend fun import(uri: Uri): Result<Skin> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { readAtMost(it, MAX_BYTES + 1) } ?: error("Can't open file")
            require(bytes.size <= MAX_BYTES) { "File too large" }
            val parsed = Skin.json.decodeFromString(Skin.serializer(), bytes.decodeToString())
            require(parsed.name.isNotBlank()) { "Skin has no name" }
            // Built-in ids are reserved, and an imported id may contain anything: store under a safe one.
            var id = "user-" + parsed.id.filter { it.isLetterOrDigit() || it == '-' }.take(40).ifEmpty { System.currentTimeMillis().toString() }
            var skin = parsed.copy(id = id, name = parsed.name.take(40), nameZh = parsed.nameZh?.take(40), author = parsed.author?.take(60))
            // Another skin under the same id (older exports all used one): keep both instead of replacing it.
            val existing = File(dir(), "$id.${Skin.EXTENSION}").takeIf { it.exists() }?.let { f -> runCatching { Skin.json.decodeFromString(Skin.serializer(), f.readText()) }.getOrNull() }
            if (existing != null && existing != skin) {
                id = "$id-${System.currentTimeMillis()}"
                skin = skin.copy(id = id)
            }
            File(dir(), "$id.${Skin.EXTENSION}").writeText(Skin.json.encodeToString(Skin.serializer(), skin))
            version.value++
            skin
        }
    }

    suspend fun export(out: OutputStream, skin: Skin) = withContext(Dispatchers.IO) {
        out.write(Skin.json.encodeToString(Skin.serializer(), skin).toByteArray())
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(dir(), "$id.${Skin.EXTENSION}").delete()
        version.value++
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024
    }

    /** InputStream.readNBytes needs API 33. */
    private fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < limit) {
            val n = input.read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

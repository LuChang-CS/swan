package com.luchangcs.swan.core.playback.pack

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.LruCache
import com.luchangcs.swan.decoder.api.DecoderContract
import com.luchangcs.swan.decoder.api.IDecoderService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Thrown when a song needs the decoder pack and it isn't installed (or can't be reached). */
class PackMissingException : IOException("Swan decoder pack is not installed")

/** Output format the pack will produce for a file. */
data class PackFormat(val sampleRate: Int, val channels: Int, val durationUs: Long, val codec: String)

data class PackStatus(val installed: Boolean, val versionName: String?, val extensions: List<String>)

/**
 * Client for the optional "Swan decoder pack" app (APE, WMA, DSD, WavPack, TAK, TTA …). The pack is a separate APK
 * with FFmpeg inside; Swan binds to its service, passes read-only file descriptors and reads PCM back from a pipe.
 */
@Singleton
class DecoderPack @Inject constructor(@ApplicationContext private val context: Context) {
    private val lock = Object()
    @Volatile private var binder: IDecoderService? = null
    private var bound = false
    private val formats = LruCache<String, PackFormat>(64)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            synchronized(lock) {
                binder = IDecoderService.Stub.asInterface(service)
                lock.notifyAll()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
        }

        override fun onBindingDied(name: ComponentName?) {
            synchronized(lock) {
                binder = null
                runCatching { context.unbindService(this) }
                bound = false
            }
        }
    }

    // Only the real pack: any app could declare the action and would then be handed the user's music files.
    private fun packPackage(): String? = context.packageManager
        .queryIntentServices(Intent(DecoderContract.ACTION_BIND).setPackage(DecoderContract.PACK_PACKAGE), 0)
        .firstOrNull()?.serviceInfo?.packageName

    val isInstalled: Boolean get() = packPackage() != null

    /** False after the pack's process died (updated, uninstalled, killed) until it is bound again. */
    val isConnected: Boolean get() = binder?.asBinder()?.isBinderAlive == true

    suspend fun status(): PackStatus = withContext(Dispatchers.IO) {
        val pkg = packPackage() ?: return@withContext PackStatus(false, null, emptyList())
        val version = runCatching { context.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull()
        val exts = runCatching { service()?.extensions()?.toList() }.getOrNull() ?: DecoderContract.PACK_EXTENSIONS.toList()
        PackStatus(true, version, exts.sorted())
    }

    /** Binds if needed and waits for the connection. Blocking: call from a background thread. */
    fun service(timeoutMs: Long = 4_000): IDecoderService? {
        binder?.takeIf { it.asBinder().isBinderAlive }?.let { return it }
        val pkg = packPackage() ?: return null
        synchronized(lock) {
            if (!bound) {
                bound = context.bindService(Intent(DecoderContract.ACTION_BIND).setPackage(pkg), connection, Context.BIND_AUTO_CREATE)
            }
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            while (binder == null && bound) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) break
                lock.wait(left)
            }
            return binder
        }
    }

    fun release() {
        synchronized(lock) {
            if (bound) runCatching { context.unbindService(connection) }
            bound = false
            binder = null
        }
    }

    fun openFile(source: Uri): ParcelFileDescriptor = when (source.scheme) {
        "file", null -> ParcelFileDescriptor.open(File(source.path ?: source.toString()), ParcelFileDescriptor.MODE_READ_ONLY)
        else -> context.contentResolver.openFileDescriptor(source, "r") ?: throw IOException("Can't open $source")
    }

    /** Cached: the WAV wrapper needs the format on every open (each seek reopens the stream). */
    fun format(service: IDecoderService, source: Uri): PackFormat {
        formats.get(source.toString())?.let { return it }
        val info = openFile(source).use { service.probe(it) }
        info.getString(DecoderContract.KEY_ERROR)?.let { throw IOException("Decoder pack: $it") }
        return PackFormat(
            sampleRate = info.getInt(DecoderContract.KEY_SAMPLE_RATE),
            channels = info.getInt(DecoderContract.KEY_CHANNELS),
            durationUs = info.getLong(DecoderContract.KEY_DURATION_US),
            codec = info.getString(DecoderContract.KEY_CODEC).orEmpty(),
        ).also { formats.put(source.toString(), it) }
    }

    companion object {
        const val SCHEME = "swanpack"

        fun needsPack(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in DecoderContract.PACK_EXTENSIONS

        /** The `.wav` path lets ExoPlayer pick its WAV extractor right away for the PCM stream we synthesize. */
        fun wrap(source: String): Uri = Uri.Builder().scheme(SCHEME).authority("decode").appendPath("stream.wav")
            .appendQueryParameter("src", source).build()

        fun unwrap(uri: Uri): Uri? = uri.getQueryParameter("src")?.let(Uri::parse)
    }
}

package com.luchangcs.swan.decoder

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import com.luchangcs.swan.decoder.api.DecoderContract
import com.luchangcs.swan.decoder.api.IDecoderService
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Bound service that decodes files Swan can't play natively. Each session runs on its own thread. */
class DecoderService : Service() {
    private val nextId = AtomicInteger(1)
    private val sessions = ConcurrentHashMap<Int, NativeDecoder.Cancel>()

    private val binder = object : IDecoderService.Stub() {
        override fun apiVersion(): Int = DecoderContract.API_VERSION

        override fun extensions(): Array<String> = DecoderContract.PACK_EXTENSIONS.toTypedArray()

        override fun probe(file: ParcelFileDescriptor): Bundle = file.use { pfd ->
            runCatching {
                val (rate, channels, duration) = NativeDecoder.probe(pfd.fd)
                Bundle().apply {
                    putInt(DecoderContract.KEY_SAMPLE_RATE, rate.toInt())
                    putInt(DecoderContract.KEY_CHANNELS, channels.toInt())
                    putLong(DecoderContract.KEY_DURATION_US, duration)
                    putString(DecoderContract.KEY_CODEC, runCatching { NativeDecoder.codecName(pfd.fd) }.getOrDefault(""))
                }
            }.getOrElse { e -> Bundle().apply { putString(DecoderContract.KEY_ERROR, e.message ?: e.javaClass.simpleName) } }
        }

        override fun start(file: ParcelFileDescriptor, startUs: Long, output: ParcelFileDescriptor): Int {
            val id = nextId.getAndIncrement()
            val cancel = NativeDecoder.Cancel()
            sessions[id] = cancel
            Thread({
                try {
                    val (rate, channels, _) = NativeDecoder.probe(file.fd)
                    val result = NativeDecoder.decode(file.fd, startUs, output.fd, rate.toInt(), channels.toInt(), cancel)
                    if (result < 0) Log.w(TAG, "decode ended with $result")
                } catch (e: Throwable) {
                    Log.w(TAG, "decode failed", e)
                } finally {
                    sessions.remove(id)
                    runCatching { file.close() }
                    runCatching { output.close() }
                }
            }, "swan-decode-$id").start()
            return id
        }

        override fun stop(session: Int) {
            sessions[session]?.cancelled = true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        sessions.values.forEach { it.cancelled = true }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "SwanDecoder"
    }
}

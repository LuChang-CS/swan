package com.luchangcs.swan.core.data.backup

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last few crashes on the device only (no network); users can share them from Settings › About. */
object CrashLog {
    private const val KEEP = 5

    fun dir(context: Context) = File(context.filesDir, "crashes").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()?.sortedByDescending { it.name }.orEmpty()

    fun clear(context: Context) { dir(context).listFiles()?.forEach { it.delete() } }

    fun install(context: Context, versionName: String) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(context, versionName, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(context: Context, versionName: String, thread: Thread, error: Throwable) {
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val time = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val text = buildString {
            appendLine("Swan $versionName")
            appendLine("Time: $time")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(stack)
        }
        val d = dir(context)
        File(d, "crash-$time.txt").writeText(text)
        d.listFiles()?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
    }
}

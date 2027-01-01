package com.luchangcs.swan.core.metadata.io

import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Random access to the bytes of an audio file (a local file, a file descriptor, or memory in tests). */
interface RandomAccessSource : Closeable {
    val length: Long

    /** Reads up to [length] bytes at [position]; returns the number of bytes read (0 at EOF). */
    fun read(position: Long, buffer: ByteArray, offset: Int = 0, length: Int = buffer.size - offset): Int

    override fun close() {}
}

fun RandomAccessSource.readFully(position: Long, size: Int): ByteArray {
    require(size >= 0) { "negative size $size" }
    val out = ByteArray(size)
    var done = 0
    while (done < size) {
        val n = read(position + done, out, done, size - done)
        if (n <= 0) throw EOFException("Unexpected end of file at ${position + done} (wanted $size bytes)")
        done += n
    }
    return out
}

/** Reads at most [size] bytes (fewer at the end of the source). */
fun RandomAccessSource.readUpTo(position: Long, size: Int): ByteArray {
    val available = (length - position).coerceIn(0, size.toLong()).toInt()
    return if (available == 0) ByteArray(0) else readFully(position, available)
}

class ByteArraySource(private val bytes: ByteArray) : RandomAccessSource {
    override val length: Long get() = bytes.size.toLong()

    override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (position >= bytes.size) return 0
        val n = minOf(length.toLong(), bytes.size - position).toInt()
        System.arraycopy(bytes, position.toInt(), buffer, offset, n)
        return n
    }
}

/** Source over a [FileChannel], e.g. from a `FileInputStream` of a `ParcelFileDescriptor`. */
class FileChannelSource(private val channel: FileChannel, private val onClose: () -> Unit = { channel.close() }) :
    RandomAccessSource {
    override val length: Long = channel.size()

    override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (position >= this.length) return 0
        val n = channel.read(ByteBuffer.wrap(buffer, offset, length), position)
        return if (n < 0) 0 else n
    }

    override fun close() = onClose()

    companion object {
        fun open(file: File): FileChannelSource {
            val raf = RandomAccessFile(file, "r")
            return FileChannelSource(raf.channel) { raf.close() }
        }
    }
}

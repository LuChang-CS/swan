package com.luchangcs.swan.core.metadata.io

internal fun ByteArray.u8(i: Int): Int = this[i].toInt() and 0xFF

internal fun ByteArray.u16be(i: Int): Int = (u8(i) shl 8) or u8(i + 1)

internal fun ByteArray.u16le(i: Int): Int = u8(i) or (u8(i + 1) shl 8)

internal fun ByteArray.u24be(i: Int): Int = (u8(i) shl 16) or (u8(i + 1) shl 8) or u8(i + 2)

internal fun ByteArray.u32be(i: Int): Long =
    (u8(i).toLong() shl 24) or (u8(i + 1).toLong() shl 16) or (u8(i + 2).toLong() shl 8) or u8(i + 3).toLong()

internal fun ByteArray.u32le(i: Int): Long =
    u8(i).toLong() or (u8(i + 1).toLong() shl 8) or (u8(i + 2).toLong() shl 16) or (u8(i + 3).toLong() shl 24)

internal fun ByteArray.u64be(i: Int): Long = (u32be(i) shl 32) or u32be(i + 4)

/** 28-bit "synchsafe" integer used by ID3v2 sizes. */
internal fun ByteArray.synchsafe(i: Int): Int =
    ((u8(i) and 0x7F) shl 21) or ((u8(i + 1) and 0x7F) shl 14) or ((u8(i + 2) and 0x7F) shl 7) or (u8(i + 3) and 0x7F)

internal fun ByteArray.ascii(i: Int, n: Int): String = String(this, i, n, Charsets.ISO_8859_1)

internal fun ByteArray.startsWithAscii(prefix: String, at: Int = 0): Boolean =
    size >= at + prefix.length && prefix.indices.all { this[at + it] == prefix[it].code.toByte() }

internal fun ByteArray.indexOf(byte: Byte, from: Int = 0, step: Int = 1): Int {
    var i = from
    while (i < size) {
        if (this[i] == byte && (step == 1 || i + 1 < size && this[i + 1] == byte)) return i
        i += step
    }
    return -1
}

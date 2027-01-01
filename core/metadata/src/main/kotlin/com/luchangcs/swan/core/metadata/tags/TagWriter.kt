package com.luchangcs.swan.core.metadata.tags

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

sealed interface CoverEdit {
    data object Keep : CoverEdit
    data object Remove : CoverEdit
    class Replace(val mimeType: String, val data: ByteArray) : CoverEdit
}

/** The complete set of editable fields; empty values remove the field. Other tags in the file are preserved. */
data class TagEdit(
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val albumArtists: List<String> = emptyList(),
    val date: String? = null,
    val trackNumber: Int? = null,
    val trackTotal: Int? = null,
    val discNumber: Int? = null,
    val discTotal: Int? = null,
    val genres: List<String> = emptyList(),
    val composers: List<String> = emptyList(),
    val lyricists: List<String> = emptyList(),
    val comment: String? = null,
    val lyrics: String? = null,
    val cover: CoverEdit = CoverEdit.Keep,
) {
    companion object {
        fun from(m: AudioMetadata) = TagEdit(
            title = m.title, artists = m.artists, album = m.album, albumArtists = m.albumArtists, date = m.date,
            trackNumber = m.trackNumber, trackTotal = m.trackTotal, discNumber = m.discNumber, discTotal = m.discTotal,
            genres = m.genres, composers = m.composers, lyricists = m.lyricists, comment = m.comment, lyrics = m.lyrics,
        )
    }
}

class UnsupportedTagFormatException(message: String) : Exception(message)

/**
 * Writes tags into FLAC (Vorbis comments + PICTURE) and MP3 (ID3v2.4) files. Existing padding is reused so most
 * edits rewrite only the header; otherwise the audio data is shifted using [tempDir].
 */
object TagWriter {
    enum class Kind { FLAC, MP3 }

    /**
     * Positional access to the file being edited. Reading and writing may use different channels, which is how a
     * MediaStore file descriptor is accessed (its streams are one-directional, positional I/O works on both).
     */
    class Io(private val reader: FileChannel, private val writer: FileChannel) {
        val length: Long get() = reader.size()

        fun read(pos: Long, dst: ByteArray): Int {
            val buf = ByteBuffer.wrap(dst)
            var p = pos
            while (buf.hasRemaining()) {
                val n = reader.read(buf, p)
                if (n <= 0) break
                p += n
            }
            return buf.position()
        }

        fun readFully(pos: Long, len: Int): ByteArray {
            val b = ByteArray(len)
            check(read(pos, b) == len) { "unexpected end of file" }
            return b
        }

        fun write(pos: Long, src: ByteArray, off: Int = 0, len: Int = src.size) {
            val buf = ByteBuffer.wrap(src, off, len)
            var p = pos
            while (buf.hasRemaining()) p += writer.write(buf, p)
        }

        fun truncate(size: Long) {
            writer.truncate(size)
        }

        /** Flushes written data to the storage device. */
        fun sync() {
            runCatching { writer.force(true) }
        }
    }

    /**
     * Writing back into the file failed after it had started (storage full, card removed …). [tail] holds everything
     * from byte [offset] to the end of the edited file; writing it there and truncating completes the edit
     * (see [complete]). Until then the file may be damaged, so [tail] must be kept.
     */
    class InterruptedWriteException(val tail: File, val offset: Long, cause: Throwable) :
        IOException("Writing tags was interrupted: ${cause.message}", cause)

    /** Finishes an [InterruptedWriteException]: copies [tail] into the file at [offset] and cuts it there. */
    fun complete(io: Io, tail: File, offset: Long) {
        val buf = ByteArray(1 shl 16)
        var p = offset
        tail.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                io.write(p, buf, 0, n)
                p += n
            }
        }
        io.truncate(p)
        io.sync()
    }

    fun kindOf(file: RandomAccessFile): Kind? = kindOf(Io(file.channel, file.channel))

    fun kindOf(io: Io): Kind? {
        val head = ByteArray(10)
        if (io.read(0, head) < 4) return null
        var start = 0L
        if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) start = id3TotalSize(head)
        val magic = ByteArray(4)
        if (io.read(start, magic) < 4) return null
        val m = String(magic, Charsets.ISO_8859_1)
        // ID3v2.2 frames (3-letter ids, PIC covers) aren't converted when rewriting: editing would drop them.
        val id3v22 = start > 0 && head[3].toInt() == 2
        return when {
            m == "fLaC" -> Kind.FLAC
            id3v22 -> null
            isMpegSync(magic) -> Kind.MP3
            start > 0 && m !in setOf("MAC ", "OggS", "RIFF", "FORM", "wvpk", "DSD ") && String(magic, 0, 4, Charsets.ISO_8859_1) != "ftyp" -> Kind.MP3
            else -> null
        }
    }

    fun supports(file: File): Boolean = runCatching { RandomAccessFile(file, "r").use { kindOf(it) } != null }.getOrDefault(false)

    fun write(file: File, edit: TagEdit, tempDir: File) = RandomAccessFile(file, "rw").use { write(it, edit, tempDir) }

    fun write(raf: RandomAccessFile, edit: TagEdit, tempDir: File) = write(Io(raf.channel, raf.channel), edit, tempDir)

    /**
     * [beforeOverwrite] runs once the complete new tail is safely in [tempDir] and right before the file starts to be
     * overwritten: record it there, so a process killed mid-copy can still finish the edit with [complete].
     */
    fun write(io: Io, edit: TagEdit, tempDir: File, beforeOverwrite: (tail: File, offset: Long) -> Unit = { _, _ -> }) {
        when (kindOf(io)) {
            Kind.FLAC -> writeFlac(io, edit, tempDir, beforeOverwrite)
            Kind.MP3 -> writeMp3(io, edit, tempDir, beforeOverwrite)
            null -> throw UnsupportedTagFormatException("Only FLAC and MP3 can be edited")
        }
    }

    // ------------------------------------------------------------------ FLAC

    private const val STREAMINFO = 0
    private const val PADDING = 1
    private const val VORBIS_COMMENT = 4
    private const val PICTURE = 6
    private const val MAX_FLAC_BLOCK = 0xFFFFFF

    private val VORBIS_MANAGED = setOf(
        "TITLE", "ARTIST", "ALBUM", "ALBUMARTIST", "ALBUM ARTIST", "DATE", "YEAR", "TRACKNUMBER", "TRACKTOTAL", "TOTALTRACKS",
        "DISCNUMBER", "DISCTOTAL", "TOTALDISCS", "GENRE", "COMPOSER", "LYRICIST", "COMMENT", "DESCRIPTION", "LYRICS", "UNSYNCEDLYRICS",
    )

    private class Block(val type: Int, val body: ByteArray)

    private fun writeFlac(io: Io, edit: TagEdit, tempDir: File, beforeOverwrite: (File, Long) -> Unit) {
        val head = ByteArray(10)
        io.read(0, head)
        val start = if (String(head, 0, 3, Charsets.ISO_8859_1) == "ID3") id3TotalSize(head) else 0L
        var pos = start + 4
        val blocks = mutableListOf<Block>()
        var last = false
        while (!last) {
            val h = io.readFully(pos, 4)
            last = h[0].toInt() and 0x80 != 0
            val type = h[0].toInt() and 0x7F
            val len = ((h[1].toInt() and 0xFF) shl 16) or ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
            blocks += Block(type, io.readFully(pos + 4, len))
            pos += 4 + len
        }
        val metadataEnd = pos
        val oldComment = blocks.firstOrNull { it.type == VORBIS_COMMENT }?.body
        val (vendor, comments) = oldComment?.let(::parseVorbis) ?: ("Swan" to emptyList())
        val kept = comments.filter { it.substringBefore('=').uppercase() !in VORBIS_MANAGED }
        val newComments = kept + vorbisFields(edit)

        val out = mutableListOf<Block>()
        out += blocks.first { it.type == STREAMINFO }
        out += Block(VORBIS_COMMENT, buildVorbis(vendor, newComments))
        blocks.filter { it.type != STREAMINFO && it.type != VORBIS_COMMENT && it.type != PADDING && !(it.type == PICTURE && edit.cover != CoverEdit.Keep) }
            .forEach { out += it }
        (edit.cover as? CoverEdit.Replace)?.let { out += Block(PICTURE, flacPicture(it)) }

        // A metadata block's length field has 24 bits.
        out.forEach { if (it.body.size > MAX_FLAC_BLOCK) throw IOException("A FLAC metadata block can't exceed 16 MB") }
        val needed = out.sumOf { 4L + it.body.size }
        val available = metadataEnd - (start + 4)
        // Reuse the space when it fits; leftover space larger than one padding block can hold means rewriting instead.
        val inPlace = needed == available || needed + 4 <= available && available - needed - 4 <= MAX_FLAC_BLOCK
        val padding = when {
            needed == available -> -1L
            inPlace -> available - needed - 4
            else -> 8_192L
        }
        val bytes = ByteArrayOutputStream()
        out.forEachIndexed { i, b ->
            val isLast = padding < 0 && i == out.lastIndex
            bytes.write(blockHeader(b.type, b.body.size, isLast))
            bytes.write(b.body)
        }
        if (padding >= 0) {
            bytes.write(blockHeader(PADDING, padding.toInt(), true))
            bytes.write(ByteArray(padding.toInt()))
        }
        replaceRegion(io, start + 4, metadataEnd, bytes.toByteArray(), inPlace, tempDir, beforeOverwrite)
    }

    private fun blockHeader(type: Int, len: Int, last: Boolean) =
        byteArrayOf(((if (last) 0x80 else 0) or type).toByte(), (len shr 16).toByte(), (len shr 8).toByte(), len.toByte())

    private fun vorbisFields(e: TagEdit): List<String> = buildList {
        fun add(key: String, value: String?) { value?.trim()?.takeIf { it.isNotEmpty() }?.let { add("$key=$it") } }
        add("TITLE", e.title)
        e.artists.forEach { add("ARTIST", it) }
        add("ALBUM", e.album)
        e.albumArtists.forEach { add("ALBUMARTIST", it) }
        add("DATE", e.date)
        add("TRACKNUMBER", e.trackNumber?.toString())
        add("TRACKTOTAL", e.trackTotal?.toString())
        add("DISCNUMBER", e.discNumber?.toString())
        add("DISCTOTAL", e.discTotal?.toString())
        e.genres.forEach { add("GENRE", it) }
        e.composers.forEach { add("COMPOSER", it) }
        e.lyricists.forEach { add("LYRICIST", it) }
        add("COMMENT", e.comment)
        add("LYRICS", e.lyrics)
    }

    private fun parseVorbis(b: ByteArray): Pair<String, List<String>> {
        val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.int
        val vendor = String(b, 4, vendorLen, Charsets.UTF_8)
        buf.position(4 + vendorLen)
        val count = buf.int
        val list = ArrayList<String>(count)
        repeat(count) {
            val len = buf.int
            list += String(b, buf.position(), len, Charsets.UTF_8)
            buf.position(buf.position() + len)
        }
        return vendor to list
    }

    private fun buildVorbis(vendor: String, comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        fun le32(v: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        val v = vendor.toByteArray(Charsets.UTF_8)
        le32(v.size); out.write(v)
        le32(comments.size)
        comments.forEach { c -> val bytes = c.toByteArray(Charsets.UTF_8); le32(bytes.size); out.write(bytes) }
        return out.toByteArray()
    }

    private fun flacPicture(c: CoverEdit.Replace): ByteArray {
        val out = ByteArrayOutputStream()
        fun be32(v: Int) = out.write(ByteBuffer.allocate(4).putInt(v).array())
        val mime = c.mimeType.toByteArray(Charsets.ISO_8859_1)
        be32(3); be32(mime.size); out.write(mime)
        be32(0) // description
        be32(0); be32(0); be32(0); be32(0) // width, height, depth, colors: unknown
        be32(c.data.size); out.write(c.data)
        return out.toByteArray()
    }

    // ------------------------------------------------------------------ MP3 / ID3v2.4

    private val ID3_MANAGED = setOf("TIT2", "TPE1", "TALB", "TPE2", "TYER", "TDAT", "TIME", "TDRC", "TRCK", "TPOS", "TCON", "TCOM", "TEXT", "COMM", "USLT")
    /** v2.3 frames that do not exist in v2.4 (the date ones are rewritten from the edit's date). */
    private val V23_ONLY = setOf("TYER", "TDAT", "TIME", "TRDA", "TSIZ", "EQUA", "RVAD")
    /** v2.3 frames kept under their v2.4 name: same content, new id. */
    private val V23_RENAMED = mapOf("TORY" to "TDOR", "IPLS" to "TIPL")

    private fun writeMp3(io: Io, edit: TagEdit, tempDir: File, beforeOverwrite: (File, Long) -> Unit) {
        val head = ByteArray(10)
        val read = io.read(0, head)
        val hasTag = read == 10 && String(head, 0, 3, Charsets.ISO_8859_1) == "ID3"
        val oldSize = if (hasTag) id3TotalSize(head) else 0L
        val keptFrames = ByteArrayOutputStream()
        if (hasTag && (head[3].toInt() == 3 || head[3].toInt() == 4)) {
            val major = head[3].toInt()
            val flags = head[5].toInt() and 0xFF
            var body = io.readFully(10, synchsafe(head, 6))
            if (major == 3 && flags and 0x80 != 0) body = unsync(body)
            var p = if (flags and 0x40 != 0) (if (major == 4) synchsafe(body, 0) else (u32(body, 0) + 4)) else 0
            while (p + 10 <= body.size) {
                if (body[p] == 0.toByte()) break
                val id = String(body, p, 4, Charsets.ISO_8859_1)
                if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) break
                val size = if (major == 4) synchsafe(body, p + 4) else u32(body, p + 4)
                val frameFlags = ((body[p + 8].toInt() and 0xFF) shl 8) or (body[p + 9].toInt() and 0xFF)
                if (size <= 0 || p + 10 + size > body.size) break
                val managed = id in ID3_MANAGED || (id == "APIC" && edit.cover != CoverEdit.Keep) || (major == 3 && id in V23_ONLY)
                // Frames with compression / encryption / grouping flags are rewritten only when they are untouched v2.4 frames.
                val formatFlags = frameFlags and 0x00FF
                if (!managed && (formatFlags == 0 || major == 4)) {
                    // The new tag header drops the v2.4 tag-wide unsynchronisation flag, so each frame says it instead.
                    val keptFlags = if (major == 4) frameFlags or (if (flags and 0x80 != 0) 0x0002 else 0) else 0
                    val keptId = if (major == 3) V23_RENAMED[id] ?: id else id
                    keptFrames.write(frame(keptId, body.copyOfRange(p + 10, p + 10 + size), keptFlags))
                }
                p += 10 + size
            }
        }
        val frames = ByteArrayOutputStream()
        frames.write(keptFrames.toByteArray())
        fun text(id: String, values: List<String>) {
            val v = values.map { it.trim() }.filter { it.isNotEmpty() }
            if (v.isNotEmpty()) frames.write(frame(id, byteArrayOf(3) + v.joinToString("\u0000").toByteArray(Charsets.UTF_8)))
        }
        text("TIT2", listOfNotNull(edit.title))
        text("TPE1", edit.artists)
        text("TALB", listOfNotNull(edit.album))
        text("TPE2", edit.albumArtists)
        text("TDRC", listOfNotNull(edit.date))
        text("TRCK", listOfNotNull(edit.trackNumber?.let { n -> edit.trackTotal?.let { "$n/$it" } ?: "$n" }))
        text("TPOS", listOfNotNull(edit.discNumber?.let { n -> edit.discTotal?.let { "$n/$it" } ?: "$n" }))
        text("TCON", edit.genres)
        text("TCOM", edit.composers)
        text("TEXT", edit.lyricists)
        edit.comment?.trim()?.takeIf { it.isNotEmpty() }?.let { frames.write(frame("COMM", byteArrayOf(3) + "XXX".toByteArray() + byteArrayOf(0) + it.toByteArray(Charsets.UTF_8))) }
        edit.lyrics?.trim()?.takeIf { it.isNotEmpty() }?.let { frames.write(frame("USLT", byteArrayOf(3) + "XXX".toByteArray() + byteArrayOf(0) + it.toByteArray(Charsets.UTF_8))) }
        (edit.cover as? CoverEdit.Replace)?.let { c ->
            frames.write(frame("APIC", byteArrayOf(0) + c.mimeType.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0, 3, 0) + c.data))
        }
        val content = frames.toByteArray()
        val inPlace = oldSize >= 10 + content.size
        val total = if (inPlace) oldSize else 10L + content.size + 2_048
        val tag = ByteArrayOutputStream()
        tag.write("ID3".toByteArray())
        tag.write(byteArrayOf(4, 0, 0))
        tag.write(synchsafeBytes((total - 10).toInt()))
        tag.write(content)
        tag.write(ByteArray((total - 10 - content.size).toInt()))
        replaceRegion(io, 0, oldSize, tag.toByteArray(), inPlace, tempDir, beforeOverwrite)
    }

    private fun frame(id: String, body: ByteArray, flags: Int = 0): ByteArray =
        id.toByteArray(Charsets.ISO_8859_1) + synchsafeBytes(body.size) + byteArrayOf((flags shr 8).toByte(), flags.toByte()) + body

    // ------------------------------------------------------------------ helpers

    /**
     * Replaces bytes [from, to) of the file with [data]. When the size differs, the new tail of the file (new tags plus
     * the audio after them) is first written completely to a synced file in [tempDir] (which must not be a cache
     * directory) and only then copied over the original. If that copy fails, [InterruptedWriteException] hands over
     * the temp file so the edit can be completed later; nothing is lost.
     */
    private fun replaceRegion(
        io: Io, from: Long, to: Long, data: ByteArray, sameSize: Boolean, tempDir: File, beforeOverwrite: (File, Long) -> Unit,
    ) {
        if (sameSize) {
            check(data.size.toLong() == to - from) { "size mismatch" }
            io.write(from, data)
            io.sync()
            return
        }
        tempDir.mkdirs()
        val tailSize = data.size + (io.length - to)
        if (tempDir.usableSpace in 1 until tailSize + (1 shl 20)) throw IOException("Not enough free space")
        val tail = File.createTempFile("swan-tag", ".tmp", tempDir)
        try {
            val buf = ByteArray(1 shl 16)
            FileOutputStream(tail).use { out ->
                out.write(data)
                var p = to
                while (true) {
                    val n = io.read(p, buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    p += n
                }
                out.flush()
                out.fd.sync()
            }
            check(tail.length() == tailSize) { "temporary copy is incomplete" }
            beforeOverwrite(tail, from)
        } catch (e: Exception) {
            // The original hasn't been touched yet.
            tail.delete()
            throw e
        }
        try {
            complete(io, tail, from)
        } catch (e: Exception) {
            throw InterruptedWriteException(tail, from, e)
        }
        tail.delete()
    }

    private fun id3TotalSize(h: ByteArray): Long {
        val footer = if (h[3].toInt() == 4 && h[5].toInt() and 0x10 != 0) 10 else 0
        return 10L + synchsafe(h, 6) + footer
    }

    private fun isMpegSync(b: ByteArray) = (b[0].toInt() and 0xFF) == 0xFF && (b[1].toInt() and 0xE0) == 0xE0

    private fun synchsafe(b: ByteArray, off: Int) =
        ((b[off].toInt() and 0x7F) shl 21) or ((b[off + 1].toInt() and 0x7F) shl 14) or ((b[off + 2].toInt() and 0x7F) shl 7) or (b[off + 3].toInt() and 0x7F)

    private fun synchsafeBytes(n: Int) = byteArrayOf(((n shr 21) and 0x7F).toByte(), ((n shr 14) and 0x7F).toByte(), ((n shr 7) and 0x7F).toByte(), (n and 0x7F).toByte())

    private fun u32(b: ByteArray, off: Int) =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

    private fun unsync(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if (b[i] == 0xFF.toByte() && i + 1 < b.size && b[i + 1] == 0.toByte()) i++
            i++
        }
        return out.toByteArray()
    }
}

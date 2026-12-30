package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.readUpTo
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import java.io.File

/** Entry point: detects the container from magic bytes and reads tags + stream properties. */
object TagReader {
    /** @param strict throw on any damage instead of returning what could be read (the tag editor must not save a partial read). */
    fun read(file: File, readPictures: Boolean = false, strict: Boolean = false): AudioMetadata =
        FileChannelSource.open(file).use { read(it, readPictures, file.extension, strict) }

    /**
     * @param extensionHint lower-case file extension, used only when the content is ambiguous.
     */
    fun read(source: RandomAccessSource, readPictures: Boolean = false, extensionHint: String = "", strict: Boolean = false): AudioMetadata {
        if (source.length < 4) return MetadataBuilder().build()
        val id3 = MetadataBuilder()
        val id3Size = Id3Reader.tagSize(source, 0)
        if (id3Size > 0) Id3Reader.readV2(source, 0, id3, readPictures)
        val head = source.readUpTo(id3Size, 12)
        val own = MetadataBuilder()
        val mpeg = isMpeg(head)
        // A damaged stream (truncated download …) keeps the tags read so far for the library.
        try {
            readContainer(source, head, id3Size, own, readPictures, extensionHint)
        } catch (e: Exception) {
            if (strict) throw e
        }
        // A file tagged more than once is read the way players read its format: the format's own tags count (Vorbis
        // comments in FLAC, APE in Monkey's Audio) and an ID3v2 tag put in front only fills gaps, except in MP3,
        // whose own tag is that ID3v2 tag.
        return (if (mpeg) id3.fillFrom(own) else own.fillFrom(id3)).build()
    }

    /** No other container matched: MPEG audio (MP3), whose tags are ID3. */
    private fun isMpeg(head: ByteArray): Boolean = !(
        head.startsWithAscii("fLaC") || head.startsWithAscii("MAC ") || head.startsWithAscii("OggS") ||
            (head.startsWithAscii("RIFF") && head.startsWithAscii("WAVE", 8)) ||
            (head.startsWithAscii("FORM") && (head.startsWithAscii("AIFF", 8) || head.startsWithAscii("AIFC", 8))) ||
            (head.size >= 8 && head.startsWithAscii("ftyp", 4)) || head.startsWithAscii("wvpk") || head.startsWithAscii("DSD ")
        )

    private fun readContainer(source: RandomAccessSource, head: ByteArray, id3Size: Long, b: MetadataBuilder, readPictures: Boolean, extensionHint: String) {
        when {
            head.startsWithAscii("fLaC") -> FlacReader.read(source, id3Size, b, readPictures)
            head.startsWithAscii("MAC ") -> {
                b.audio = ApeReader.monkeysAudio(source, id3Size)
                readTrailingTags(source, b, readPictures)
            }
            head.startsWithAscii("OggS") -> OggReader.read(source, b, readPictures)
            head.startsWithAscii("RIFF") && head.startsWithAscii("WAVE", 8) -> RiffReader.readWav(source, b, readPictures)
            head.startsWithAscii("FORM") && (head.startsWithAscii("AIFF", 8) || head.startsWithAscii("AIFC", 8)) ->
                RiffReader.readAiff(source, b, readPictures)
            head.size >= 8 && head.startsWithAscii("ftyp", 4) -> Mp4Reader.read(source, b, readPictures)
            head.startsWithAscii("wvpk") -> {
                b.audio = AudioProperties(AudioFormat.WAVPACK)
                readTrailingTags(source, b, readPictures)
            }
            head.startsWithAscii("DSD ") -> {
                b.audio = AudioProperties(AudioFormat.DSF)
                dsfId3(source, b, readPictures)
            }
            else -> {
                val trailing = readTrailingTags(source, b, readPictures)
                b.audio = MpegAudio.properties(source, id3Size, source.length - trailing)
                    ?: AudioProperties(if (extensionHint == "mp3") AudioFormat.MP3 else AudioFormat.UNKNOWN)
            }
        }
    }

    /** APE tag and/or ID3v1 at the end of the file (the APE tag counts first); returns the number of trailing tag bytes. */
    private fun readTrailingTags(source: RandomAccessSource, b: MetadataBuilder, pics: Boolean): Long {
        var end = source.length
        val hasV1 = end >= 128 && source.readFully(end - 128, 3).startsWithAscii("TAG")
        if (hasV1) end -= 128
        if (ApeReader.readTag(source, end, b, pics)) {
            val footer = source.readFully(end - 32, 32)
            val size = (footer[12].toLong() and 0xFF) or ((footer[13].toLong() and 0xFF) shl 8) or
                ((footer[14].toLong() and 0xFF) shl 16) or ((footer[15].toLong() and 0xFF) shl 24)
            val hasHeader = (footer[23].toInt() and 0x80) != 0
            end -= size + if (hasHeader) 32 else 0
        }
        if (hasV1) b.fillFrom(MetadataBuilder().also { Id3Reader.readV1(source, it) })
        return source.length - end
    }

    private fun dsfId3(source: RandomAccessSource, b: MetadataBuilder, pics: Boolean) {
        val h = source.readUpTo(0, 28)
        if (h.size < 28) return
        var ptr = 0L
        for (k in 7 downTo 0) ptr = (ptr shl 8) or (h[20 + k].toLong() and 0xFF)
        if (ptr in 1 until source.length) Id3Reader.readV2(source, ptr, b, pics)
    }
}

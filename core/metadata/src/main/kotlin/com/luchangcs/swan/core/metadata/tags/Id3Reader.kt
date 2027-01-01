package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import com.luchangcs.swan.core.metadata.io.synchsafe
import com.luchangcs.swan.core.metadata.io.u24be
import com.luchangcs.swan.core.metadata.io.u32be
import com.luchangcs.swan.core.metadata.io.u8
import com.luchangcs.swan.core.metadata.text.TextDecoding
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/** ID3v2.2 / 2.3 / 2.4 and ID3v1 tags. */
internal object Id3Reader {
    /** Size in bytes of the ID3v2 tag at [pos] (header + body + footer), or 0 if there is none. */
    fun tagSize(source: RandomAccessSource, pos: Long): Long {
        if (pos + 10 > source.length) return 0
        val h = source.readFully(pos, 10)
        if (!h.startsWithAscii("ID3")) return 0
        val footer = if (h.u8(3) == 4 && h.u8(5) and 0x10 != 0) 10 else 0
        return 10L + h.synchsafe(6) + footer
    }

    fun readV2(source: RandomAccessSource, pos: Long, builder: MetadataBuilder, readPictures: Boolean) {
        val size = tagSize(source, pos)
        if (size <= 10 || pos + size > source.length) return
        val header = source.readFully(pos, 10)
        val bodyLen = header.synchsafe(6)
        val body = source.readFully(pos + 10, bodyLen)
        parseV2(header, body, builder, readPictures)
    }

    fun parseV2(header: ByteArray, rawBody: ByteArray, builder: MetadataBuilder, readPictures: Boolean) {
        val major = header.u8(3)
        val flags = header.u8(5)
        var body = rawBody
        if (major <= 3 && flags and 0x80 != 0) body = unsync(body)
        var p = 0
        if (flags and 0x40 != 0) {
            // Extended header: v2.3 size excludes itself, v2.4 is synchsafe and includes itself.
            p = if (major == 4) body.synchsafe(0) else (body.u32be(0).toInt() + 4)
        }
        val idLen = if (major == 2) 3 else 4
        val headLen = if (major == 2) 6 else 10
        while (p + headLen <= body.size) {
            if (body[p] == 0.toByte()) break // padding
            val id = String(body, p, idLen, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) break
            val size = when (major) {
                2 -> body.u24be(p + 3)
                3 -> body.u32be(p + 4).toInt()
                else -> body.synchsafe(p + 4)
            }
            val frameFlags = if (major >= 3) (body.u8(p + 8) shl 8) or body.u8(p + 9) else 0
            val start = p + headLen
            if (size <= 0 || start + size > body.size) break
            // In v2.4 the tag's unsynchronisation flag means every frame is unsynchronised, whatever its own flag says.
            val unsynced = major == 4 && flags and 0x80 != 0
            val decoded = decodeFrameFlags(major, frameFlags or (if (unsynced) 0x0002 else 0), body.copyOfRange(start, start + size))
            if (decoded != null) frame(normalizeId(id), decoded, builder, readPictures)
            p = start + size
        }
    }

    private fun decodeFrameFlags(major: Int, flags: Int, input: ByteArray): ByteArray? {
        var data = input
        if (major == 4) {
            if (flags and 0x0001 != 0 && data.size >= 4) data = data.copyOfRange(4, data.size) // data length indicator
            if (flags and 0x0002 != 0) data = unsync(data)
            if (flags and 0x0004 != 0) return null // encrypted
            if (flags and 0x0008 != 0) data = inflate(data) ?: return null
        } else if (major == 3) {
            if (flags and 0x0040 != 0) return null // encrypted
            if (flags and 0x0080 != 0) data = inflate(data.copyOfRange(4.coerceAtMost(data.size), data.size)) ?: return null
        }
        return data
    }

    private val V22 = mapOf(
        "TT2" to "TIT2", "TP1" to "TPE1", "TP2" to "TPE2", "TAL" to "TALB", "TCO" to "TCON", "TCM" to "TCOM",
        "TYE" to "TYER", "TRK" to "TRCK", "TPA" to "TPOS", "ULT" to "USLT", "SLT" to "SYLT", "PIC" to "APIC",
        "COM" to "COMM", "TXX" to "TXXX", "TT1" to "TIT1", "TXT" to "TEXT", "TCP" to "TCMP", "TBP" to "TBPM",
        "TS2" to "TSO2", "TSA" to "TSOA", "TSP" to "TSOP", "TST" to "TSOT", "TDA" to "TDAT",
    )

    private fun normalizeId(id: String) = V22[id] ?: id

    private val TEXT_KEYS = mapOf(
        "TIT2" to "TITLE", "TPE1" to "ARTIST", "TPE2" to "ALBUMARTIST", "TALB" to "ALBUM", "TCOM" to "COMPOSER",
        "TEXT" to "LYRICIST", "TRCK" to "TRACKNUMBER", "TPOS" to "DISCNUMBER", "TSOT" to "TITLESORT",
        "TSOP" to "ARTISTSORT", "TSOA" to "ALBUMSORT", "TSO2" to "ALBUMARTISTSORT", "TCMP" to "COMPILATION",
        "TBPM" to "BPM", "TDRC" to "DATE", "TDOR" to "ORIGINALDATE", "TORY" to "ORIGINALDATE", "TYER" to "YEAR",
    )

    private fun frame(id: String, data: ByteArray, b: MetadataBuilder, readPictures: Boolean) {
        if (data.isEmpty()) return
        when {
            id == "TCON" -> b.addAll("GENRE", textValues(data).flatMap(::expandGenre))
            id in TEXT_KEYS -> b.addAll(TEXT_KEYS.getValue(id), textValues(data))
            id == "TXXX" -> {
                val values = textValues(data)
                if (values.size >= 2) b.addAll(values[0], values.drop(1))
            }
            id == "COMM" -> commentLike(data)?.let { (desc, text) -> if (desc.isBlank() || desc.equals("comment", true)) b.add("COMMENT", text) }
            id == "USLT" -> commentLike(data)?.let { b.add("LYRICS", it.second) }
            id == "SYLT" -> syncedLyrics(data)?.let { b.add("LYRICS", it) }
            id == "APIC" -> {
                b.hasPicture = true
                if (readPictures) picture(data)?.let { b.pictures += it }
            }
        }
    }

    // ---------- text helpers ----------

    private fun charsetOf(enc: Int) = when (enc) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun decode(enc: Int, data: ByteArray, from: Int, to: Int): String {
        if (to <= from) return ""
        return if (enc == 0) TextDecoding.decodeLegacy(data, from, to - from) else String(data, from, to - from, charsetOf(enc))
    }

    /** Index of the string terminator at or after [from] for [enc] (1 or 2 zero bytes). */
    private fun terminator(data: ByteArray, from: Int, enc: Int): Int {
        if (enc == 1 || enc == 2) {
            var i = from
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
            return data.size
        }
        for (i in from until data.size) if (data[i] == 0.toByte()) return i
        return data.size
    }

    private fun termLen(enc: Int) = if (enc == 1 || enc == 2) 2 else 1

    /** Text frames may hold several NUL separated values (ID3v2.4 multi-value). */
    private fun textValues(data: ByteArray): List<String> {
        val enc = data.u8(0)
        val out = mutableListOf<String>()
        var p = 1
        while (p < data.size) {
            val end = terminator(data, p, enc)
            val s = decode(enc, data, p, end).removePrefix("\uFEFF").trim()
            if (s.isNotEmpty()) out += s
            p = end + termLen(enc)
        }
        return out
    }

    /** COMM / USLT: encoding, language[3], description, text. */
    private fun commentLike(data: ByteArray): Pair<String, String>? {
        if (data.size < 5) return null
        val enc = data.u8(0)
        val descEnd = terminator(data, 4, enc)
        val desc = decode(enc, data, 4, descEnd)
        val textStart = descEnd + termLen(enc)
        val text = decode(enc, data, textStart.coerceAtMost(data.size), data.size).removePrefix("\uFEFF").trimEnd('\u0000')
        return desc to text
    }

    /** SYLT with millisecond timestamps → LRC text. */
    private fun syncedLyrics(data: ByteArray): String? {
        if (data.size < 7) return null
        val enc = data.u8(0)
        val format = data.u8(4)
        if (format != 2) return null
        var p = 6
        p = terminator(data, p, enc) + termLen(enc) // content descriptor
        val lines = StringBuilder()
        while (p < data.size) {
            val end = terminator(data, p, enc)
            val text = decode(enc, data, p, end).removePrefix("\uFEFF")
            p = end + termLen(enc)
            if (p + 4 > data.size) break
            val ms = data.u32be(p); p += 4
            val m = ms / 60000
            val s = (ms % 60000) / 1000.0
            lines.append("[%02d:%05.2f]%s\n".format(m, s, text.trim()))
        }
        return lines.toString().takeIf { it.isNotBlank() }
    }

    private fun picture(data: ByteArray): EmbeddedPicture? = runCatching {
        val enc = data.u8(0)
        var p = 1
        val mime: String
        if (data.startsWithAscii("JPG", 1) || data.startsWithAscii("PNG", 1)) {
            // ID3v2.2 PIC: 3 char image format
            mime = if (data.startsWithAscii("PNG", 1)) "image/png" else "image/jpeg"
            p = 4
        } else {
            val end = data.indexOfZero(p)
            mime = String(data, p, end - p, Charsets.ISO_8859_1).ifBlank { "image/jpeg" }
            p = end + 1
        }
        val type = data.u8(p); p++
        val descEnd = terminator(data, p, enc)
        val desc = decode(enc, data, p, descEnd)
        p = descEnd + termLen(enc)
        EmbeddedPicture(if ('/' in mime) mime else "image/$mime".lowercase(), type, desc, data.copyOfRange(p, data.size))
    }.getOrNull()

    private fun ByteArray.indexOfZero(from: Int): Int {
        for (i in from until size) if (this[i] == 0.toByte()) return i
        return size
    }

    private fun unsync(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            out.write(data[i].toInt())
            if (data[i] == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0.toByte()) i++
            i++
        }
        return out.toByteArray()
    }

    private fun inflate(data: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buf, 0, n)
        }
        inflater.end()
        out.toByteArray()
    }.getOrNull()

    // ---------- genres ----------

    /** "(13)", "13", "(17)Rock" and "Rock" forms. */
    private fun expandGenre(value: String): List<String> {
        val refs = Regex("\\((\\d+)\\)").findAll(value).mapNotNull { GENRES.getOrNull(it.groupValues[1].toInt()) }.toList()
        val rest = value.replace(Regex("\\(\\d+\\)"), "").trim()
        return when {
            rest.isNotEmpty() && rest.all { it.isDigit() } -> listOfNotNull(GENRES.getOrNull(rest.toInt()))
            rest.isNotEmpty() -> refs + rest
            else -> refs
        }
    }

    // ---------- ID3v1 ----------

    fun readV1(source: RandomAccessSource, builder: MetadataBuilder) {
        if (source.length < 128) return
        val t = source.readFully(source.length - 128, 128)
        if (!t.startsWithAscii("TAG")) return
        fun field(from: Int, len: Int): String {
            var end = from + len
            while (end > from && (t[end - 1] == 0.toByte() || t[end - 1] == ' '.code.toByte())) end--
            return TextDecoding.decodeLegacy(t, from, end - from)
        }
        if (!builder.has("TITLE")) builder.add("TITLE", field(3, 30))
        if (!builder.has("ARTIST")) builder.add("ARTIST", field(33, 30))
        if (!builder.has("ALBUM")) builder.add("ALBUM", field(63, 30))
        if (!builder.has("DATE") && !builder.has("YEAR")) builder.add("YEAR", field(93, 4))
        if (t[125] == 0.toByte() && t[126] != 0.toByte() && !builder.has("TRACKNUMBER")) builder.add("TRACKNUMBER", t.u8(126).toString())
        if (!builder.has("GENRE")) GENRES.getOrNull(t.u8(127))?.let { builder.add("GENRE", it) }
    }

    val GENRES = listOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal", "New Age",
        "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska",
        "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion",
        "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock",
        "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
        "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
        "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
        "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock", "Folk", "Folk-Rock",
        "National Folk", "Swing", "Fast Fusion", "Bebop", "Latin", "Revival", "Celtic", "Bluegrass", "Avantgarde",
        "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock", "Big Band", "Chorus",
        "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera", "Chamber Music", "Sonata", "Symphony",
        "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam", "Club", "Tango", "Samba", "Folklore", "Ballad",
        "Power Ballad", "Rhythmic Soul", "Freestyle", "Duet", "Punk Rock", "Drum Solo", "A Cappella", "Euro-House",
        "Dance Hall", "Goa", "Drum & Bass", "Club-House", "Hardcore", "Terror", "Indie", "BritPop", "Afro-Punk",
        "Polsk Punk", "Beat", "Christian Gangsta Rap", "Heavy Metal", "Black Metal", "Crossover",
        "Contemporary Christian", "Christian Rock", "Merengue", "Salsa", "Thrash Metal", "Anime", "JPop", "Synthpop",
    )
}

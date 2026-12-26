package com.luchangcs.swan.core.playback

import android.net.Uri
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SniffFailure
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.metadata.flac.PictureFrame
import androidx.media3.extractor.metadata.id3.ApicFrame
import androidx.media3.extractor.text.SubtitleParser

/**
 * Extractors that drop pictures embedded in the audio file from the track metadata.
 *
 * ExoPlayer would otherwise copy those bytes into `MediaMetadata.artworkData`, from where they travel to every media
 * controller and the system with each metadata change. Scans of several MB then cost tens of MB of heap (and can exceed
 * the binder limit). Covers are loaded from the artwork URI by [ArtworkBitmapLoader] instead, downscaled and cached.
 *
 * Every interface method is overridden explicitly: Kotlin `by` delegation skips Java default methods.
 */
@UnstableApi
internal class NoPictureExtractorsFactory(
    private val inner: ExtractorsFactory = DefaultExtractorsFactory(),
) : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> = inner.createExtractors().wrap()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        inner.createExtractors(uri, responseHeaders).wrap()

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(enabled: Boolean): ExtractorsFactory =
        apply { inner.experimentalSetTextTrackTranscodingEnabled(enabled) }

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory): ExtractorsFactory =
        apply { inner.setSubtitleParserFactory(factory) }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecs: Int): ExtractorsFactory =
        apply { inner.experimentalSetCodecsToParseWithinGopSampleDependencies(codecs) }

    private fun Array<Extractor>.wrap(): Array<Extractor> = Array(size) { NoPictureExtractor(this[it]) }
}

@UnstableApi
private class NoPictureExtractor(private val inner: Extractor) : Extractor {
    override fun sniff(input: ExtractorInput): Boolean = inner.sniff(input)
    override fun getSniffFailureDetails(): List<SniffFailure> = inner.sniffFailureDetails
    override fun init(output: ExtractorOutput) = inner.init(NoPictureOutput(output))
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = inner.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = inner.seek(position, timeUs)
    override fun release() = inner.release()
    override fun getUnderlyingImplementation(): Extractor = inner.underlyingImplementation
}

@UnstableApi
private class NoPictureOutput(private val inner: ExtractorOutput) : ExtractorOutput {
    override fun track(id: Int, type: Int): TrackOutput = NoPictureTrack(inner.track(id, type))
    override fun endTracks() = inner.endTracks()
    override fun seekMap(seekMap: SeekMap) = inner.seekMap(seekMap)
}

@UnstableApi
private class NoPictureTrack(private val inner: TrackOutput) : TrackOutput {
    override fun format(format: Format) {
        val metadata = format.metadata
        val kept = metadata?.let { m -> (0 until m.length()).map(m::get).filterNot { it is PictureFrame || it is ApicFrame } }
        inner.format(
            if (metadata == null || kept!!.size == metadata.length()) format
            else format.buildUpon().setMetadata(if (kept.isEmpty()) null else Metadata(metadata.presentationTimeUs, kept)).build(),
        )
    }

    override fun durationUs(durationUs: Long) = inner.durationUs(durationUs)
    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean): Int =
        inner.sampleData(input, length, allowEndOfInput)
    override fun sampleData(data: ParsableByteArray, length: Int) = inner.sampleData(data, length)
    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int =
        inner.sampleData(input, length, allowEndOfInput, sampleDataPart)
    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) =
        inner.sampleData(data, length, sampleDataPart)
    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) =
        inner.sampleMetadata(timeUs, flags, size, offset, cryptoData)
}

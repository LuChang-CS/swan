# core:metadata

Pure Kotlin readers and writers for what is inside music files, unit tested with sample files.

- `tags/` — `TagReader` dispatches by format to `FlacReader`, `Id3Reader` + `MpegAudio` (MP3), `Mp4Reader`,
  `OggReader` (Vorbis / Opus), `RiffReader` (WAV / AIFF), `ApeReader`; `TagWriter` writes FLAC and MP3 tags safely
  (temporary file, then replace). Results are `AudioMetadata`.
- `lyrics/` — LRC (incl. word timing and translations) and TTML parsing, LRC writing.
- `cue/` — CUE sheet parsing. `playlist/` — M3U import / export. `artists/` — splitting "A feat. B / C".
- `io/` — random access over files and streams; `text/` — legacy encodings (GBK, Shift-JIS…).

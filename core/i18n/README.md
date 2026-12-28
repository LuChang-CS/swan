# core:i18n

Pure Kotlin text handling for mixed-language libraries, fully unit tested (`src/test`).

- `SortKeyGenerator` — sort keys and index letters: pinyin for Chinese (tone-aware, polyphones read from phrases and surnames), kana and
  Hangul romanisation, articles ("The") ignored if asked, natural number order.
- `PinyinDictionary`, `Transliteration` — the character data behind it.
- `SearchMatcher` — matches a query against titles in any script: the text itself, pinyin (or another romanisation)
  typed from a syllable boundary on, and initials (`zjl` → 周杰伦).
- `SearchHighlighter` — which characters of a title the query matched, for highlighting.

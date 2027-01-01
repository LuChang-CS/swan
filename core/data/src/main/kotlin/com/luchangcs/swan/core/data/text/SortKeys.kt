package com.luchangcs.swan.core.data.text

import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.i18n.PinyinDictionary
import com.luchangcs.swan.core.i18n.SearchHighlighter
import com.luchangcs.swan.core.i18n.SortKeyGenerator
import com.luchangcs.swan.core.i18n.SortOptions
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SortKeys @Inject constructor() {
    private val transliteration by lazy { AndroidTransliteration() }
    private val dictionary by lazy { PinyinDictionary.bundled() }

    /** Finds what a search query matched in a displayed text (typed text, pinyin or initials). */
    val highlighter by lazy { SearchHighlighter(transliteration::pinyinOf) }

    fun generator(settings: LibrarySettings) = SortKeyGenerator(
        transliteration,
        dictionary,
        SortOptions(ignoredArticles = if (settings.ignoreArticles) SortOptions.DEFAULT_ARTICLES else emptySet()),
    )
}

package com.luchangcs.swan.core.data.playlist

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class SmartValueKind { TEXT, NUMBER, DAYS, BOOLEAN }

enum class SmartField(val kind: SmartValueKind) {
    TITLE(SmartValueKind.TEXT),
    ARTIST(SmartValueKind.TEXT),
    ALBUM(SmartValueKind.TEXT),
    ALBUM_ARTIST(SmartValueKind.TEXT),
    GENRE(SmartValueKind.TEXT),
    FOLDER(SmartValueKind.TEXT),
    FORMAT(SmartValueKind.TEXT),
    YEAR(SmartValueKind.NUMBER),
    PLAY_COUNT(SmartValueKind.NUMBER),
    DURATION_MINUTES(SmartValueKind.NUMBER),
    ADDED(SmartValueKind.DAYS),
    LAST_PLAYED(SmartValueKind.DAYS),
    FAVORITE(SmartValueKind.BOOLEAN),
    LOSSLESS(SmartValueKind.BOOLEAN),
    HI_RES(SmartValueKind.BOOLEAN),
}

enum class SmartOp(val kind: SmartValueKind) {
    CONTAINS(SmartValueKind.TEXT),
    NOT_CONTAINS(SmartValueKind.TEXT),
    IS(SmartValueKind.TEXT),
    IS_NOT(SmartValueKind.TEXT),
    STARTS_WITH(SmartValueKind.TEXT),
    EQUALS(SmartValueKind.NUMBER),
    GREATER(SmartValueKind.NUMBER),
    LESS(SmartValueKind.NUMBER),
    IN_LAST_DAYS(SmartValueKind.DAYS),
    NOT_IN_LAST_DAYS(SmartValueKind.DAYS),
    IS_TRUE(SmartValueKind.BOOLEAN),
    IS_FALSE(SmartValueKind.BOOLEAN),
    ;

    companion object {
        fun forField(field: SmartField): List<SmartOp> = entries.filter { it.kind == field.kind }
    }
}

enum class SmartSort { TITLE, ARTIST, ALBUM, YEAR, DATE_ADDED, PLAY_COUNT, LAST_PLAYED, DURATION, RANDOM }

@Serializable
data class SmartCondition(val field: SmartField, val op: SmartOp, val value: String = "")

@Serializable
data class SmartRules(
    val matchAll: Boolean = true,
    val conditions: List<SmartCondition> = emptyList(),
    val sort: SmartSort = SmartSort.TITLE,
    val descending: Boolean = false,
    val limit: Int? = null,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        fun decode(text: String?): SmartRules? = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

package com.creuzerm.thermalbanner.icons.data

data class LibraryInfo(
    val libraryId: String,
    val displayName: String,
    val upstreamRepo: String,
    val licenseSpdx: String,
    val requiresAttribution: Boolean,
    val attributionTemplate: String,
    val baseFetchUrl: String,
    val iconCount: Int = 0
)

data class CachedIconMeta(
    val iconId: String,
    val localSvgPath: String,
    val fetchedAtMs: Long,
    val lastUsedAtMs: Long,
    val pinned: Boolean,
    val aiReviewed: Boolean,
    val aiTags: String?,
    val aiDescription: String?,
    val aiRecommendedStyle: String?,
    val aiRecommendedInvert: Boolean
)

data class IndexedIcon(
    val iconId: String,
    val libraryId: String,
    val name: String,
    val displayName: String,
    val category: String,
    val tags: String,
    val author: String?,
    val relPath: String,
    val defaultThermalHint: String,
    val baseFetchUrl: String,
    val licenseSpdx: String,
    val upstreamRepo: String,
    val cached: CachedIconMeta? = null
) {
    val fetchUrl: String
        get() = if (baseFetchUrl.isBlank()) "" else baseFetchUrl.trimEnd('/') + "/" + relPath.trimStart('/')

    val sourcePageUrl: String
        get() = upstreamRepo
}

object IconSearchQueryHelper {
    private val TOKEN_SPLIT = Regex("[^a-zA-Z0-9]+")
    private val FTS_RESERVED = setOf("and", "or", "not", "near")

    /**
     * Converts arbitrary user text into a safe FTS5 MATCH expression using prefix terms.
     * Prevents syntax errors from quotes, hyphens, colons, or boolean keywords.
     */
    fun buildSafeFtsQuery(raw: String): String {
        val tokens = raw.lowercase()
            .split(TOKEN_SPLIT)
            .map { it.trim() }
            .filter { it.length >= 2 && it !in FTS_RESERVED }
            .distinct()
            .take(8)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { "$it*" }
    }
}

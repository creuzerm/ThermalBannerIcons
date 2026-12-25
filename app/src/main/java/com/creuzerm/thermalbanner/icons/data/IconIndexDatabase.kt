package com.creuzerm.thermalbanner.icons.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.creuzerm.thermalbanner.icons.ai.IconAiReviewResult
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

class IconIndexDatabase(private val context: Context) {

    private val lock = Any()
    private val dbFile: File = context.getDatabasePath("icons_index.db")

    @Volatile
    private var dbInstance: SQLiteDatabase? = null

    private fun ensureOpen(): SQLiteDatabase {
        dbInstance?.let { if (it.isOpen) return it }
        synchronized(lock) {
            dbInstance?.let { if (it.isOpen) return it }
            dbFile.parentFile?.mkdirs()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val installedVer = prefs.getInt(KEY_ASSET_INDEX_VERSION, 0)
            if (!dbFile.exists() || installedVer < ASSET_INDEX_VERSION) {
                val preservedCache = if (dbFile.exists()) {
                    runCatching { readAllCachedRows(dbFile) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                unpackAssetDatabase()
                val opened = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                )
                ensureLocalPackLibrary(opened)
                if (preservedCache.isNotEmpty()) {
                    restoreCachedRows(opened, preservedCache)
                }
                prefs.edit().putInt(KEY_ASSET_INDEX_VERSION, ASSET_INDEX_VERSION).apply()
                dbInstance = opened
                return opened
            }
            val opened = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            ensureLocalPackLibrary(opened)
            dbInstance = opened
            return opened
        }
    }

    private fun unpackAssetDatabase() {
        val tempOut = File(dbFile.parentFile, "icons_index.db.tmp")
        context.assets.open("icons_index.db.z").use { rawIn ->
            GZIPInputStream(rawIn).use { gzIn ->
                FileOutputStream(tempOut).use { fos ->
                    gzIn.copyTo(fos, bufferSize = 32 * 1024)
                }
            }
        }
        if (dbFile.exists()) {
            dbFile.delete()
        }
        check(tempOut.renameTo(dbFile)) { "Failed to stage icons_index.db" }
    }

    private fun ensureLocalPackLibrary(db: SQLiteDatabase) {
        db.execSQL(
            """
            INSERT OR IGNORE INTO libraries(
                library_id, display_name, upstream_repo, license_spdx,
                requires_attribution, attribution_template, base_fetch_url
            ) VALUES (
                'local-pack', 'Imported Local Packs', 'local://zip-pack', 'USER-PROVIDED',
                0, 'Imported locally from device archive', ''
            )
            """.trimIndent()
        )
    }

    fun totalIconCount(): Int {
        val db = ensureOpen()
        db.rawQuery("SELECT COUNT(*) FROM icons", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun listLibraries(): List<LibraryInfo> {
        val db = ensureOpen()
        val sql = """
            SELECT l.library_id, l.display_name, l.upstream_repo, l.license_spdx,
                   l.requires_attribution, l.attribution_template, l.base_fetch_url,
                   COUNT(i.icon_id) AS cnt
            FROM libraries l
            LEFT JOIN icons i ON i.library_id = l.library_id
            GROUP BY l.library_id
            HAVING cnt > 0
            ORDER BY cnt DESC, l.display_name ASC
        """.trimIndent()
        val out = mutableListOf<LibraryInfo>()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LibraryInfo(
                        libraryId = c.getString(0),
                        displayName = c.getString(1),
                        upstreamRepo = c.getString(2),
                        licenseSpdx = c.getString(3),
                        requiresAttribution = c.getInt(4) != 0,
                        attributionTemplate = c.getString(5),
                        baseFetchUrl = c.getString(6),
                        iconCount = c.getInt(7)
                    )
                )
            }
        }
        return out
    }

    fun searchIcons(
        query: String,
        libraryId: String? = null,
        cachedOnly: Boolean = false,
        limit: Int = 80,
        offset: Int = 0
    ): List<IndexedIcon> = searchIconsDetailed(
        query = query,
        libraryId = libraryId,
        cachedOnly = cachedOnly,
        limit = limit,
        offset = offset
    ).results

    fun searchIconsDetailed(
        query: String,
        libraryId: String? = null,
        cachedOnly: Boolean = false,
        limit: Int = 80,
        offset: Int = 0
    ): IconSearchOutcome {
        val rawTokens = IconSearchQueryHelper.extractTokens(query)
        if (query.isBlank() || rawTokens.isEmpty()) {
            return IconSearchOutcome(
                results = runFtsQuery(
                    ftsExpr = null,
                    matchTokens = emptyList(),
                    requireAllTokens = false,
                    libraryId = libraryId,
                    cachedOnly = cachedOnly,
                    limit = limit,
                    offset = offset
                )
            )
        }

        val contentTokens = IconSearchQueryHelper.extractContentTokens(query, maxTokens = 12)
        val tier1Expr = IconSearchQueryHelper.buildSafeFtsQueryFromTokens(contentTokens)
        if (tier1Expr.isNotEmpty()) {
            val tier1 = runFtsQuery(
                ftsExpr = tier1Expr,
                matchTokens = contentTokens,
                requireAllTokens = true,
                libraryId = libraryId,
                cachedOnly = cachedOnly,
                limit = limit,
                offset = offset
            )
            if (tier1.isNotEmpty()) {
                return IconSearchOutcome(results = tier1)
            }
        }

        val stemmedTokens = contentTokens.map(IconSearchQueryHelper::stemToken).distinct()
        val tier2Expr = IconSearchQueryHelper.buildSafeFtsQueryFromTokens(stemmedTokens)
        if (tier2Expr.isNotEmpty() && tier2Expr != tier1Expr) {
            val tier2 = runFtsQuery(
                ftsExpr = tier2Expr,
                matchTokens = stemmedTokens,
                requireAllTokens = true,
                libraryId = libraryId,
                cachedOnly = cachedOnly,
                limit = limit,
                offset = offset
            )
            if (tier2.isNotEmpty()) {
                return IconSearchOutcome(results = tier2)
            }
        }

        val synonymsWithSources = IconSearchQueryHelper.findOfflineSynonyms(
            query,
            includeMatchedSourceTokens = true
        )
        val displaySynonyms = IconSearchQueryHelper.findOfflineSynonyms(
            query,
            includeMatchedSourceTokens = false
        )
        if (synonymsWithSources.isNotEmpty() && offset == 0) {
            val synGroups = synonymsWithSources.take(12).map { term ->
                searchSingleTokenRanked(term, libraryId, cachedOnly, limit = 12)
            }
            val tier3 = IconSearchQueryHelper.interleaveIconGroups(synGroups, limit = limit)
            if (tier3.isNotEmpty()) {
                return IconSearchOutcome(
                    results = tier3,
                    matchedRelatedTerms = displaySynonyms.ifEmpty { synonymsWithSources }
                )
            }
        }

        val broadTerms = (contentTokens + stemmedTokens + synonymsWithSources).distinct().take(12)
        if (broadTerms.isNotEmpty() && offset == 0) {
            val broadGroups = broadTerms.map { term ->
                searchSingleTokenRanked(term, libraryId, cachedOnly, limit = 12)
            }
            val tier4 = IconSearchQueryHelper.interleaveIconGroups(broadGroups, limit = limit)
            if (tier4.isNotEmpty()) {
                return IconSearchOutcome(
                    results = tier4,
                    matchedRelatedTerms = displaySynonyms,
                    usedBroadMatch = true
                )
            }
        } else if (broadTerms.size > 1) {
            val broadExpr = IconSearchQueryHelper.buildOrFtsQuery(broadTerms)
            if (broadExpr.isNotEmpty()) {
                val tier4Paged = runFtsQuery(
                    ftsExpr = broadExpr,
                    matchTokens = broadTerms,
                    requireAllTokens = false,
                    libraryId = libraryId,
                    cachedOnly = cachedOnly,
                    limit = limit,
                    offset = offset
                )
                if (tier4Paged.isNotEmpty()) {
                    return IconSearchOutcome(
                        results = tier4Paged,
                        matchedRelatedTerms = displaySynonyms,
                        usedBroadMatch = true
                    )
                }
            }
        }

        val tier5 = runLikeFallbackQuery(stemmedTokens, libraryId, cachedOnly, limit, offset)
        if (tier5.isNotEmpty()) {
            return IconSearchOutcome(
                results = tier5,
                usedBroadMatch = true
            )
        }

        return IconSearchOutcome(results = emptyList())
    }

    fun searchForKeywordWithFallback(
        keyword: String,
        libraryId: String? = null,
        limit: Int = 12
    ): List<IndexedIcon> {
        val tokens = IconSearchQueryHelper.extractContentTokens(keyword, maxTokens = 4)
        if (tokens.isEmpty()) return emptyList()

        if (tokens.size > 1) {
            val andExpr = IconSearchQueryHelper.buildSafeFtsQueryFromTokens(tokens)
            val multiHits = runFtsQuery(
                ftsExpr = andExpr,
                matchTokens = tokens,
                requireAllTokens = true,
                libraryId = libraryId,
                cachedOnly = false,
                limit = limit,
                offset = 0
            )
            if (multiHits.isNotEmpty()) return multiHits
        }

        val primary = tokens.first()
        val direct = searchSingleTokenRanked(primary, libraryId, cachedOnly = false, limit = limit)
        if (direct.isNotEmpty()) return direct

        val stemmed = IconSearchQueryHelper.stemToken(primary)
        if (stemmed != primary) {
            val stemHits = searchSingleTokenRanked(stemmed, libraryId, cachedOnly = false, limit = limit)
            if (stemHits.isNotEmpty()) return stemHits
        }

        val synTerms = IconSearchQueryHelper.findOfflineSynonyms(primary, includeMatchedSourceTokens = false)
        if (synTerms.isNotEmpty()) {
            val synGroups = synTerms.take(4).map { syn ->
                searchSingleTokenRanked(syn, libraryId, cachedOnly = false, limit = maxOf(4, limit / 2))
            }
            val merged = IconSearchQueryHelper.interleaveIconGroups(synGroups, limit = limit)
            if (merged.isNotEmpty()) return merged
        }
        return emptyList()
    }

    private fun searchSingleTokenRanked(
        token: String,
        libraryId: String?,
        cachedOnly: Boolean,
        limit: Int
    ): List<IndexedIcon> {
        val clean = IconSearchQueryHelper.extractTokens(token).firstOrNull() ?: return emptyList()
        return runFtsQuery(
            ftsExpr = "$clean*",
            matchTokens = listOf(clean),
            requireAllTokens = true,
            libraryId = libraryId,
            cachedOnly = cachedOnly,
            limit = limit,
            offset = 0
        )
    }

    private fun runFtsQuery(
        ftsExpr: String?,
        matchTokens: List<String>,
        requireAllTokens: Boolean,
        libraryId: String?,
        cachedOnly: Boolean,
        limit: Int,
        offset: Int
    ): List<IndexedIcon> {
        val db = ensureOpen()
        val args = mutableListOf<String>()
        val whereClauses = mutableListOf<String>()

        val joinSql = if (!ftsExpr.isNullOrBlank()) {
            args.add(ftsExpr)
            "JOIN icons_fts ON icons_fts.docid = i.rowid"
        } else {
            ""
        }

        if (!ftsExpr.isNullOrBlank()) {
            whereClauses.add("icons_fts MATCH ?")
        }

        val cleanMatch = matchTokens.flatMap(IconSearchQueryHelper::extractTokens).distinct().take(12)
        if (cleanMatch.isNotEmpty()) {
            val tokenGuards = cleanMatch.map { tok ->
                val pat = "%$tok%"
                args.add(pat)
                args.add(pat)
                args.add(pat)
                args.add(pat)
                "(LOWER(i.display_name) LIKE ? OR LOWER(i.name) LIKE ? OR LOWER(i.tags) LIKE ? OR LOWER(i.category) LIKE ?)"
            }
            val joinOp = if (requireAllTokens) " AND " else " OR "
            whereClauses.add("(" + tokenGuards.joinToString(joinOp) + ")")
        }

        if (!libraryId.isNullOrBlank()) {
            whereClauses.add("i.library_id = ?")
            args.add(libraryId)
        }
        if (cachedOnly) {
            whereClauses.add("c.icon_id IS NOT NULL")
        }

        val whereSql = if (whereClauses.isEmpty()) "" else "WHERE " + whereClauses.joinToString(" AND ")
        val orderSql = when {
            cachedOnly -> "ORDER BY COALESCE(c.pinned, 0) DESC, COALESCE(c.last_used_at_ms, 0) DESC"
            cleanMatch.size == 1 -> {
                val tok = cleanMatch.first()
                args.add(tok)
                args.add(tok)
                args.add("$tok%")
                args.add("$tok%")
                args.add("%$tok%")
                args.add("%$tok%")
                """
                ORDER BY
                  CASE
                    WHEN LOWER(i.display_name) = ? OR LOWER(i.name) = ? THEN 0
                    WHEN LOWER(i.display_name) LIKE ? OR LOWER(i.name) LIKE ? THEN 1
                    WHEN LOWER(i.display_name) LIKE ? OR LOWER(i.name) LIKE ? THEN 2
                    ELSE 3
                  END ASC,
                  length(i.display_name) ASC,
                  i.display_name ASC
                """.trimIndent()
            }
            !ftsExpr.isNullOrBlank() -> "ORDER BY length(i.display_name) ASC, i.display_name ASC"
            else -> "ORDER BY (c.icon_id IS NOT NULL) DESC, i.rowid ASC"
        }

        val useKotlinRanker = offset == 0 && cleanMatch.isNotEmpty() && !cachedOnly
        val queryLimit = if (useKotlinRanker) {
            maxOf(limit * 3, 200).coerceAtMost(350)
        } else {
            limit.coerceIn(1, 500)
        }

        val sql = """
            SELECT i.icon_id, i.library_id, i.name, i.display_name, i.category, i.tags,
                   i.author, i.rel_path, i.default_thermal_hint,
                   l.base_fetch_url, l.license_spdx, l.upstream_repo,
                   c.local_svg_path, c.fetched_at_ms, c.last_used_at_ms, c.pinned,
                   c.ai_reviewed, c.ai_tags, c.ai_description, c.ai_recommended_style, c.ai_recommended_invert
            FROM icons i
            JOIN libraries l ON l.library_id = i.library_id
            LEFT JOIN cached_icons c ON c.icon_id = i.icon_id
            $joinSql
            $whereSql
            $orderSql
            LIMIT ? OFFSET ?
        """.trimIndent()
        args.add(queryLimit.toString())
        args.add(offset.coerceAtLeast(0).toString())

        val out = mutableListOf<IndexedIcon>()
        db.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(readIndexedIconRow(c))
            }
        }
        return if (useKotlinRanker) {
            IconSearchQueryHelper.rankIcons(out, cleanMatch, limit.coerceIn(1, 500))
        } else {
            out
        }
    }

    private fun runLikeFallbackQuery(
        tokens: List<String>,
        libraryId: String?,
        cachedOnly: Boolean,
        limit: Int,
        offset: Int
    ): List<IndexedIcon> {
        val cleanTokens = tokens.flatMap(IconSearchQueryHelper::extractTokens).distinct().take(8)
        if (cleanTokens.isEmpty()) return emptyList()

        val db = ensureOpen()
        val args = mutableListOf<String>()
        val whereClauses = mutableListOf<String>()

        val tokenOrClauses = cleanTokens.map { token ->
            val pattern = "%$token%"
            args.add(pattern)
            args.add(pattern)
            args.add(pattern)
            "(LOWER(i.display_name) LIKE ? OR LOWER(i.name) LIKE ? OR LOWER(i.tags) LIKE ?)"
        }
        whereClauses.add("(" + tokenOrClauses.joinToString(" OR ") + ")")

        if (!libraryId.isNullOrBlank()) {
            whereClauses.add("i.library_id = ?")
            args.add(libraryId)
        }
        if (cachedOnly) {
            whereClauses.add("c.icon_id IS NOT NULL")
        }

        val whereSql = "WHERE " + whereClauses.joinToString(" AND ")
        val orderSql = if (cachedOnly) {
            "ORDER BY COALESCE(c.pinned, 0) DESC, COALESCE(c.last_used_at_ms, 0) DESC"
        } else {
            "ORDER BY length(i.display_name) ASC, i.display_name ASC"
        }

        val sql = """
            SELECT i.icon_id, i.library_id, i.name, i.display_name, i.category, i.tags,
                   i.author, i.rel_path, i.default_thermal_hint,
                   l.base_fetch_url, l.license_spdx, l.upstream_repo,
                   c.local_svg_path, c.fetched_at_ms, c.last_used_at_ms, c.pinned,
                   c.ai_reviewed, c.ai_tags, c.ai_description, c.ai_recommended_style, c.ai_recommended_invert
            FROM icons i
            JOIN libraries l ON l.library_id = i.library_id
            LEFT JOIN cached_icons c ON c.icon_id = i.icon_id
            $whereSql
            $orderSql
            LIMIT ? OFFSET ?
        """.trimIndent()
        args.add(limit.coerceIn(1, 500).toString())
        args.add(offset.coerceAtLeast(0).toString())

        val out = mutableListOf<IndexedIcon>()
        db.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.add(readIndexedIconRow(c))
            }
        }
        return if (offset == 0 && !cachedOnly) {
            IconSearchQueryHelper.rankIcons(out, cleanTokens, limit.coerceIn(1, 500))
        } else {
            out
        }
    }

    fun getIconById(iconId: String): IndexedIcon? {
        val db = ensureOpen()
        val sql = """
            SELECT i.icon_id, i.library_id, i.name, i.display_name, i.category, i.tags,
                   i.author, i.rel_path, i.default_thermal_hint,
                   l.base_fetch_url, l.license_spdx, l.upstream_repo,
                   c.local_svg_path, c.fetched_at_ms, c.last_used_at_ms, c.pinned,
                   c.ai_reviewed, c.ai_tags, c.ai_description, c.ai_recommended_style, c.ai_recommended_invert
            FROM icons i
            JOIN libraries l ON l.library_id = i.library_id
            LEFT JOIN cached_icons c ON c.icon_id = i.icon_id
            WHERE i.icon_id = ?
            LIMIT 1
        """.trimIndent()
        db.rawQuery(sql, arrayOf(iconId)).use { c ->
            return if (c.moveToFirst()) readIndexedIconRow(c) else null
        }
    }

    fun upsertCachedIcon(iconId: String, localSvgPath: String, nowMs: Long = System.currentTimeMillis()) {
        val db = ensureOpen()
        val existing = getIconById(iconId)?.cached
        val cv = ContentValues().apply {
            put("icon_id", iconId)
            put("local_svg_path", localSvgPath)
            put("fetched_at_ms", existing?.fetchedAtMs ?: nowMs)
            put("last_used_at_ms", nowMs)
            put("pinned", if (existing?.pinned == true) 1 else 0)
            put("ai_reviewed", if (existing?.aiReviewed == true) 1 else 0)
            put("ai_tags", existing?.aiTags)
            put("ai_description", existing?.aiDescription)
            put("ai_recommended_style", existing?.aiRecommendedStyle)
            put("ai_recommended_invert", if (existing?.aiRecommendedInvert == true) 1 else 0)
        }
        db.insertWithOnConflict("cached_icons", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun insertLocalPackIcon(
        iconId: String,
        name: String,
        displayName: String,
        category: String,
        tags: String,
        localSvgPath: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val db = ensureOpen()
        db.beginTransaction()
        try {
            ensureLocalPackLibrary(db)
            val cvIcon = ContentValues().apply {
                put("icon_id", iconId)
                put("library_id", "local-pack")
                put("name", name)
                put("display_name", displayName)
                put("category", category)
                put("tags", tags)
                put("author", "Local Import")
                put("rel_path", name)
                put("default_thermal_hint", "SOLID")
            }
            db.insertWithOnConflict("icons", null, cvIcon, SQLiteDatabase.CONFLICT_REPLACE)
            db.execSQL("INSERT INTO icons_fts(icons_fts) VALUES('rebuild')")
            val cvCache = ContentValues().apply {
                put("icon_id", iconId)
                put("local_svg_path", localSvgPath)
                put("fetched_at_ms", nowMs)
                put("last_used_at_ms", nowMs)
                put("pinned", 1)
                put("ai_reviewed", 0)
                put("ai_recommended_invert", 0)
            }
            db.insertWithOnConflict("cached_icons", null, cvCache, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun togglePinned(iconId: String): Boolean {
        val db = ensureOpen()
        val current = getIconById(iconId)?.cached?.pinned ?: false
        val next = !current
        db.execSQL(
            "UPDATE cached_icons SET pinned = ? WHERE icon_id = ?",
            arrayOf<Any>(if (next) 1 else 0, iconId)
        )
        return next
    }

    fun saveAiReview(iconId: String, review: IconAiReviewResult) {
        val db = ensureOpen()
        val joinedTags = review.generatedTags.joinToString(" ")
        db.execSQL(
            """
            UPDATE cached_icons
            SET ai_reviewed = 1,
                ai_tags = ?,
                ai_description = ?,
                ai_recommended_style = ?,
                ai_recommended_invert = ?
            WHERE icon_id = ?
            """.trimIndent(),
            arrayOf<Any>(
                joinedTags,
                review.summary,
                review.recommendedStyle,
                if (review.recommendedInvert) 1 else 0,
                iconId
            )
        )
        if (joinedTags.isNotBlank()) {
            db.execSQL(
                "UPDATE icons SET tags = TRIM(tags || ' ' || ?) WHERE icon_id = ?",
                arrayOf(joinedTags, iconId)
            )
            db.execSQL("INSERT INTO icons_fts(icons_fts) VALUES('rebuild')")
        }
    }

    fun listCachedIcons(limit: Int = 200): List<IndexedIcon> =
        searchIcons(query = "", cachedOnly = true, limit = limit)

    fun enforceCacheCap(maxBytes: Long) {
        val cached = listCachedIcons(limit = 2000).filter { it.cached != null }
        var total = cached.sumOf { File(it.cached!!.localSvgPath).takeIf { f -> f.exists() }?.length() ?: 0L }
        if (total <= maxBytes) return
        val evictable = cached
            .filter { it.cached?.pinned == false }
            .sortedBy { it.cached?.lastUsedAtMs ?: 0L }
        val db = ensureOpen()
        for (item in evictable) {
            if (total <= maxBytes) break
            val f = File(item.cached!!.localSvgPath)
            val sz = if (f.exists()) f.length() else 0L
            runCatching { f.delete() }
            db.delete("cached_icons", "icon_id = ?", arrayOf(item.iconId))
            total -= sz
        }
    }

    fun clearUnpinnedCache(): Int {
        val db = ensureOpen()
        val unpinned = listCachedIcons(limit = 2000).filter { it.cached?.pinned == false }
        for (item in unpinned) {
            runCatching { File(item.cached!!.localSvgPath).delete() }
        }
        return db.delete("cached_icons", "pinned = 0", null)
    }

    private fun readIndexedIconRow(c: android.database.Cursor): IndexedIcon {
        val localPath = if (c.isNull(12)) null else c.getString(12)
        val cached = if (localPath != null) {
            CachedIconMeta(
                iconId = c.getString(0),
                localSvgPath = localPath,
                fetchedAtMs = c.getLong(13),
                lastUsedAtMs = c.getLong(14),
                pinned = c.getInt(15) != 0,
                aiReviewed = c.getInt(16) != 0,
                aiTags = if (c.isNull(17)) null else c.getString(17),
                aiDescription = if (c.isNull(18)) null else c.getString(18),
                aiRecommendedStyle = if (c.isNull(19)) null else c.getString(19),
                aiRecommendedInvert = c.getInt(20) != 0
            )
        } else {
            null
        }
        return IndexedIcon(
            iconId = c.getString(0),
            libraryId = c.getString(1),
            name = c.getString(2),
            displayName = c.getString(3),
            category = c.getString(4),
            tags = c.getString(5),
            author = if (c.isNull(6)) null else c.getString(6),
            relPath = c.getString(7),
            defaultThermalHint = c.getString(8),
            baseFetchUrl = c.getString(9),
            licenseSpdx = c.getString(10),
            upstreamRepo = c.getString(11),
            cached = cached
        )
    }

    private fun readAllCachedRows(existingDb: File): List<CachedIconMeta> {
        val out = mutableListOf<CachedIconMeta>()
        val db = SQLiteDatabase.openDatabase(existingDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery(
                "SELECT icon_id, local_svg_path, fetched_at_ms, last_used_at_ms, pinned, ai_reviewed, ai_tags, ai_description, ai_recommended_style, ai_recommended_invert FROM cached_icons",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        CachedIconMeta(
                            iconId = c.getString(0),
                            localSvgPath = c.getString(1),
                            fetchedAtMs = c.getLong(2),
                            lastUsedAtMs = c.getLong(3),
                            pinned = c.getInt(4) != 0,
                            aiReviewed = c.getInt(5) != 0,
                            aiTags = if (c.isNull(6)) null else c.getString(6),
                            aiDescription = if (c.isNull(7)) null else c.getString(7),
                            aiRecommendedStyle = if (c.isNull(8)) null else c.getString(8),
                            aiRecommendedInvert = c.getInt(9) != 0
                        )
                    )
                }
            }
        } finally {
            db.close()
        }
        return out
    }

    private fun restoreCachedRows(db: SQLiteDatabase, rows: List<CachedIconMeta>) {
        for (row in rows) {
            val cv = ContentValues().apply {
                put("icon_id", row.iconId)
                put("local_svg_path", row.localSvgPath)
                put("fetched_at_ms", row.fetchedAtMs)
                put("last_used_at_ms", row.lastUsedAtMs)
                put("pinned", if (row.pinned) 1 else 0)
                put("ai_reviewed", if (row.aiReviewed) 1 else 0)
                put("ai_tags", row.aiTags)
                put("ai_description", row.aiDescription)
                put("ai_recommended_style", row.aiRecommendedStyle)
                put("ai_recommended_invert", if (row.aiRecommendedInvert) 1 else 0)
            }
            db.insertWithOnConflict("cached_icons", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    companion object {
        private const val PREFS_NAME = "icon_index_prefs"
        private const val KEY_ASSET_INDEX_VERSION = "asset_index_version"
        private const val ASSET_INDEX_VERSION = 3
    }
}

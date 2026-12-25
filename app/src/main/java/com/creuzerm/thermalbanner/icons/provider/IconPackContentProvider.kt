package com.creuzerm.thermalbanner.icons.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.creuzerm.thermalbanner.icons.BuildConfig
import com.creuzerm.thermalbanner.icons.contract.IconPluginContract
import com.creuzerm.thermalbanner.icons.data.IconIndexDatabase
import com.creuzerm.thermalbanner.icons.fetch.IconFetcherAndCache
import kotlinx.coroutines.runBlocking
import java.io.File

class IconPackContentProvider : ContentProvider() {

    private lateinit var database: IconIndexDatabase
    private lateinit var fetcher: IconFetcherAndCache

    private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(IconPluginContract.AUTHORITY, "pack", CODE_PACK)
        addURI(IconPluginContract.AUTHORITY, "icons", CODE_ICONS)
        addURI(IconPluginContract.AUTHORITY, "icon/*", CODE_ICON_ITEM)
    }

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        database = IconIndexDatabase(ctx.applicationContext)
        fetcher = IconFetcherAndCache(ctx.applicationContext, database)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        return when (matcher.match(uri)) {
            CODE_PACK -> {
                val cols = arrayOf(
                    "pack_id", "display_name", "version",
                    "supports_svg", "supports_png", "requires_internet",
                    "icon_count", "description"
                )
                val cursor = MatrixCursor(cols)
                val pkgVersion = runCatching {
                    val ctx = context ?: return@runCatching "1.0.0"
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0.0"
                }.getOrDefault("1.0.0")
                val total = runCatching { database.totalIconCount() }.getOrDefault(0)
                cursor.addRow(
                    arrayOf<Any>(
                        IconPluginContract.PACK_ID,
                        if (BuildConfig.DEBUG) "Thermal Banner Icons (Debug)" else "Thermal Banner Icons (Companion)",
                        pkgVersion,
                        1,
                        1,
                        1,
                        total,
                        "8 open-source icon libraries with offline FTS4 search, SVG sanitizer, and optional local AI printability review."
                    )
                )
                cursor
            }

            CODE_ICONS -> {
                val q = uri.getQueryParameter("q").orEmpty()
                val lib = uri.getQueryParameter("library")
                val limit = uri.getQueryParameter("limit")?.toIntOrNull() ?: 60
                val offset = uri.getQueryParameter("offset")?.toIntOrNull() ?: 0
                val rows = database.searchIcons(
                    query = q,
                    libraryId = lib,
                    limit = limit,
                    offset = offset
                )
                val cols = arrayOf(
                    "icon_id", "display_name", "source_library", "category", "tags",
                    "mime_type", "author", "license", "source_url",
                    "recommended_invert", "recommended_style", "preview_uri", "content_uri"
                )
                val cursor = MatrixCursor(cols)
                for (item in rows) {
                    val encodedId = Uri.encode(item.iconId)
                    val svgUri = "content://${IconPluginContract.AUTHORITY}/icon/$encodedId?format=svg"
                    val pngUri = "content://${IconPluginContract.AUTHORITY}/icon/$encodedId?format=png&size=128"
                    val recInvert = if (item.cached?.aiRecommendedInvert == true) 1 else 0
                    val recStyle = item.cached?.aiRecommendedStyle ?: item.defaultThermalHint
                    cursor.addRow(
                        arrayOf<Any?>(
                            item.iconId,
                            item.displayName,
                            item.libraryId,
                            item.category,
                            item.tags,
                            "image/svg+xml",
                            item.author,
                            item.licenseSpdx,
                            item.sourcePageUrl,
                            recInvert,
                            recStyle,
                            pngUri,
                            svgUri
                        )
                    )
                }
                cursor
            }

            else -> null
        }
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        CODE_ICON_ITEM -> if (uri.getQueryParameter("format").equals("png", ignoreCase = true)) {
            "image/png"
        } else {
            "image/svg+xml"
        }
        CODE_ICONS -> "vnd.android.cursor.dir/vnd.${IconPluginContract.AUTHORITY}.icons"
        CODE_PACK -> "vnd.android.cursor.item/vnd.${IconPluginContract.AUTHORITY}.pack"
        else -> null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (matcher.match(uri) != CODE_ICON_ITEM) return null
        // Read-only: refuse "rw", "w" and friends rather than quietly handing back a read-only file.
        require(mode == "r") { "Read-only provider" }
        val encodedId = uri.lastPathSegment ?: return null
        val iconId = Uri.decode(encodedId)
        val icon = database.getIconById(iconId) ?: return null

        val svgFile = runBlocking { fetcher.fetchOrGetCachedSvg(icon) }
        val format = uri.getQueryParameter("format")?.lowercase() ?: "svg"
        val targetFile = if (format == "png") {
            val size = uri.getQueryParameter("size")?.toIntOrNull()?.coerceIn(64, 2048) ?: 512
            val pngBytes = fetcher.renderSvgFileToPngBytes(svgFile, sizePx = size, whiteBackground = false)
            val tmpPng = File(context!!.cacheDir, "serve_${svgFile.nameWithoutExtension}_$size.png")
            tmpPng.writeBytes(pngBytes)
            tmpPng
        } else {
            svgFile
        }
        return ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val pfd = openFile(uri, mode) ?: return null
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        throw UnsupportedOperationException("IconPackContentProvider is read-only")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        throw UnsupportedOperationException("IconPackContentProvider is read-only")
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        throw UnsupportedOperationException("IconPackContentProvider is read-only")
    }

    companion object {
        private const val CODE_PACK = 1
        private const val CODE_ICONS = 2
        private const val CODE_ICON_ITEM = 3
    }
}

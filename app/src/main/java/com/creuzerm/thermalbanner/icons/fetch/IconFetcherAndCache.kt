package com.creuzerm.thermalbanner.icons.fetch

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import com.caverock.androidsvg.SVG
import com.creuzerm.thermalbanner.icons.data.IconIndexDatabase
import com.creuzerm.thermalbanner.icons.data.IndexedIcon
import com.creuzerm.thermalbanner.icons.svg.CompanionSvgSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.math.min

class IconFetcherAndCache(
    private val context: Context,
    private val database: IconIndexDatabase
) {

    private val svgCacheDir: File by lazy {
        File(context.filesDir, "svg_cache").apply { mkdirs() }
    }

    suspend fun fetchOrGetCachedSvg(icon: IndexedIcon): File = withContext(Dispatchers.IO) {
        val existingPath = icon.cached?.localSvgPath
        if (!existingPath.isNullOrBlank()) {
            val f = File(existingPath)
            if (f.exists() && f.length() > 0L) {
                database.upsertCachedIcon(icon.iconId, f.absolutePath)
                return@withContext f
            }
        }

        val urlStr = icon.fetchUrl
        require(urlStr.startsWith("https://", ignoreCase = true)) {
            "Refusing non-HTTPS icon fetch URL"
        }
        val rawSvg = downloadTextHttps(urlStr)
        val sanitized = CompanionSvgSanitizer.sanitize(rawSvg, normalizeDarkBackground = true)
        val key = sha256Hex(icon.iconId.toByteArray(Charsets.UTF_8)).take(20)
        val outFile = File(svgCacheDir, "$key.svg")
        outFile.writeText(sanitized.sanitizedSvg, Charsets.UTF_8)

        database.upsertCachedIcon(icon.iconId, outFile.absolutePath)
        database.enforceCacheCap(MAX_CACHE_BYTES)
        outFile
    }

    fun renderSvgFileToBitmap(
        svgFile: File,
        sizePx: Int = 512,
        whiteBackground: Boolean = false
    ): Bitmap {
        val clamped = sizePx.coerceIn(64, 2048)
        val svgText = svgFile.readText(Charsets.UTF_8)
        val svg = SVG.getFromString(svgText)
        val vb = svg.documentViewBox
        val docW = svg.documentWidth.takeIf { it > 0f } ?: vb?.width()?.takeIf { it > 0f } ?: 512f
        val docH = svg.documentHeight.takeIf { it > 0f } ?: vb?.height()?.takeIf { it > 0f } ?: 512f
        if (vb == null) svg.setDocumentViewBox(0f, 0f, docW, docH)
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")

        val bmp = Bitmap.createBitmap(clamped, clamped, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(if (whiteBackground) Color.WHITE else Color.TRANSPARENT)
        val canvas = Canvas(bmp)
        val scale = min(clamped / docW, clamped / docH)
        val drawW = docW * scale
        val drawH = docH * scale
        canvas.save()
        canvas.translate((clamped - drawW) / 2f, (clamped - drawH) / 2f)
        svg.renderToCanvas(canvas, RectF(0f, 0f, drawW, drawH))
        canvas.restore()
        return bmp
    }

    fun renderSvgFileToPngBytes(
        svgFile: File,
        sizePx: Int = 512,
        whiteBackground: Boolean = false
    ): ByteArray {
        val bmp = renderSvgFileToBitmap(svgFile, sizePx, whiteBackground)
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    suspend fun importZipPack(resolver: ContentResolver, uri: Uri): Int = withContext(Dispatchers.IO) {
        var imported = 0
        val destCanonical = svgCacheDir.canonicalPath
        resolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory || !entry.name.endsWith(".svg", ignoreCase = true)) {
                        zis.closeEntry()
                        continue
                    }
                    val baseSlug = entry.name.substringAfterLast('/').removeSuffix(".svg").removeSuffix(".SVG")
                        .replace(Regex("[^a-zA-Z0-9_-]"), "-")
                        .lowercase()
                        .ifBlank { "icon-$imported" }
                    val key = sha256Hex("local-pack:$baseSlug:${entry.name}".toByteArray(Charsets.UTF_8)).take(20)
                    val outFile = File(svgCacheDir, "pack_$key.svg")
                    if (!CompanionSvgSanitizer.validateZipEntryPath(destCanonical, outFile.canonicalPath)) {
                        zis.closeEntry()
                        continue
                    }

                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = zis.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > CompanionSvgSanitizer.MAX_SVG_BYTES) break
                        buffer.write(chunk, 0, read)
                    }
                    zis.closeEntry()
                    if (total in 1..CompanionSvgSanitizer.MAX_SVG_BYTES) {
                        runCatching {
                            val sanitized = CompanionSvgSanitizer.sanitize(buffer.toString(Charsets.UTF_8.name()))
                            outFile.writeText(sanitized.sanitizedSvg, Charsets.UTF_8)
                            val displayName = baseSlug.split('-').filter { it.isNotBlank() }
                                .joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }
                            database.insertLocalPackIcon(
                                iconId = "local-pack:$key",
                                name = baseSlug,
                                displayName = displayName.ifBlank { baseSlug },
                                category = "Local Pack",
                                tags = baseSlug.replace('-', ' '),
                                localSvgPath = outFile.absolutePath
                            )
                            imported++
                        }
                    }
                }
            }
        }
        imported
    }

    private fun downloadTextHttps(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "ThermalBannerIcons/1.0")
        }
        try {
            val code = conn.responseCode
            require(code in 200..299) { "Upstream HTTP $code fetching icon" }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            conn.inputStream.use { stream ->
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    total += n
                    require(total <= CompanionSvgSanitizer.MAX_SVG_BYTES) {
                        "Fetched SVG exceeds ${CompanionSvgSanitizer.MAX_SVG_BYTES} bytes"
                    }
                    out.write(buf, 0, n)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private const val MAX_CACHE_BYTES = 100L * 1024L * 1024L
    }
}

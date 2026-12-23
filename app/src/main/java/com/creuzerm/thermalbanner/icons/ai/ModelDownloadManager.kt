package com.creuzerm.thermalbanner.icons.ai

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class InstalledModelFile(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long
)

class ModelDownloadManager(private val context: Context) {

    fun modelsDir(): File =
        (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply { mkdirs() }

    fun listInstalledModels(): List<InstalledModelFile> =
        modelsDir().listFiles()
            ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { InstalledModelFile(it.name, it.absolutePath, it.length()) }
            ?: emptyList()

    fun resolveModelFile(fileName: String?): File? {
        if (!isSafeModelFileName(fileName)) return null
        val f = File(modelsDir(), fileName)
        return if (f.exists() && f.isFile) f else null
    }

    fun deleteModel(fileName: String): Boolean {
        if (!isSafeModelFileName(fileName)) return false
        val target = File(modelsDir(), fileName)
        return target.exists() && target.delete()
    }

    suspend fun importLocalModel(resolver: ContentResolver, uri: Uri): InstalledModelFile =
        withContext(Dispatchers.IO) {
            val rawName = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "custom_model.litertlm"
            val safeName = rawName.substringAfterLast('/')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".litertlm", ignoreCase = true)) it else "$it.litertlm" }
            val dest = File(modelsDir(), safeName)
            val tmp = File(modelsDir(), "$safeName.part")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Unable to open selected .litertlm file")
            if (dest.exists()) dest.delete()
            check(tmp.renameTo(dest)) { "Failed to save imported model" }
            InstalledModelFile(dest.name, dest.absolutePath, dest.length())
        }

    suspend fun downloadPreset(
        preset: AiModelPreset,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): InstalledModelFile = withContext(Dispatchers.IO) {
        val dest = File(modelsDir(), preset.fileName)
        val part = File(modelsDir(), "${preset.fileName}.part")
        var existing = if (part.exists()) part.length() else 0L

        var conn = openRedirectedConnection(preset.downloadUrl, existing)
        try {
            if (conn.responseCode == 416 && existing > 0L) {
                val remoteTotal = parseContentRangeTotal(conn.getHeaderField("Content-Range"))
                conn.disconnect()
                if (remoteTotal != null &&
                    existing == remoteTotal &&
                    (preset.minExpectedBytes <= 0L || existing >= preset.minExpectedBytes)
                ) {
                    onProgress(existing, existing)
                    if (dest.exists()) dest.delete()
                    check(part.renameTo(dest)) { "Failed to finalize downloaded model" }
                    return@withContext InstalledModelFile(dest.name, dest.absolutePath, dest.length())
                }
                part.delete()
                existing = 0L
                conn = openRedirectedConnection(preset.downloadUrl, 0L)
            }
            val code = conn.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL
            if (!append && code !in 200..299) {
                throw IllegalStateException("Model download HTTP $code")
            }
            if (!append) existing = 0L
            val contentLen = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val total = if (contentLen > 0L) existing + contentLen else -1L
            var downloaded = existing

            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 250L) {
                            onProgress(downloaded, total)
                            lastEmit = now
                        }
                    }
                }
            }
            onProgress(downloaded, total)
            if (total > 0L && downloaded < total) {
                throw java.io.IOException(
                    "Download interrupted at ${downloaded / (1024 * 1024)} / ${total / (1024 * 1024)} MB — tap Download again to resume."
                )
            }
            if (preset.minExpectedBytes > 0L && downloaded < preset.minExpectedBytes) {
                throw java.io.IOException(
                    "Downloaded file is incomplete (${downloaded / (1024 * 1024)} MB < ${preset.minExpectedBytes / (1024 * 1024)} MB) — tap Download again to resume."
                )
            }
            if (dest.exists()) dest.delete()
            check(part.renameTo(dest)) { "Failed to finalize downloaded model" }
            InstalledModelFile(dest.name, dest.absolutePath, dest.length())
        } finally {
            conn.disconnect()
        }
    }

    private fun openRedirectedConnection(startUrl: String, rangeOffset: Long): HttpURLConnection {
        var currentUrl = startUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "ThermalBannerIcons/1.0")
                if (rangeOffset > 0L) {
                    setRequestProperty("Range", "bytes=$rangeOffset-")
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                require(!loc.isNullOrBlank()) { "Redirect missing Location header" }
                currentUrl = resolveRedirectUrl(currentUrl, loc)
            } else {
                return conn
            }
        }
        throw java.io.IOException("Too many HTTP redirects downloading model")
    }

    companion object {
        /**
         * Follows one redirect, refusing any hop off HTTPS. The app allows cleartext traffic for
         * the optional LAN vision server, so without this check a redirect could quietly switch a
         * multi-gigabyte model download to plain HTTP, where it could be tampered with.
         */
        fun resolveRedirectUrl(currentUrl: String, location: String): String {
            val next = URL(URL(currentUrl), location)
            require(next.protocol.equals("https", ignoreCase = true)) {
                "Refusing to follow a model download redirect to a non-HTTPS address"
            }
            return next.toString()
        }

        /** A plain file name inside the models folder: no folders, no "." or "..". */
        fun isSafeModelFileName(name: String?): Boolean =
            !name.isNullOrBlank() &&
                name.matches(Regex("[A-Za-z0-9._-]+")) &&
                name.any { it != '.' }

        fun parseContentRangeTotal(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= header.lastIndex) return null
            return header.substring(slashIdx + 1).trim().toLongOrNull()
        }
    }
}

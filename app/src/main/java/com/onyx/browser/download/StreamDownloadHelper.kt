package com.onyx.browser.download

import android.content.Context
import android.os.Environment
import com.onyx.browser.data.local.AppDatabase
import com.onyx.browser.data.model.DownloadItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Downloads HLS (.m3u8) streams by fetching the playlist, resolving the best
 * variant, downloading every segment and concatenating them into a single
 * playable file (.ts for MPEG-TS streams, .mp4 for fragmented MP4 streams).
 *
 * Encrypted streams (EXT-X-KEY) and DRM-protected content are not supported.
 */
object StreamDownloadHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    class StreamDownloadException(message: String) : Exception(message)

    private data class ParsedPlaylist(
        val isMaster: Boolean,
        val variants: List<Pair<Long, String>>, // bandwidth -> url
        val segments: List<String>,
        val initMapUrl: String?,
        val encrypted: Boolean
    )

    /**
     * Downloads an HLS stream to the public Downloads directory and registers it
     * in the downloads database. Must be called from a coroutine.
     *
     * @return the final file path on success
     */
    suspend fun downloadHlsStream(
        context: Context,
        playlistUrl: String,
        referer: String = "",
        cookies: String = "",
        userAgent: String = "",
        suggestedName: String = ""
    ): String = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val headers = buildHeaders(referer, cookies, userAgent)

        val playlist = fetchPlaylist(playlistUrl, headers, depth = 0)
        if (playlist.encrypted) {
            throw StreamDownloadException("Encrypted (DRM) streams are not supported")
        }
        if (playlist.segments.isEmpty()) {
            throw StreamDownloadException("No media segments found in playlist")
        }

        val isFragmentedMp4 = playlist.initMapUrl != null
        val extension = if (isFragmentedMp4) "mp4" else "ts"
        val mimeType = if (isFragmentedMp4) "video/mp4" else "video/mp2t"
        val fileName = resolveFileName(suggestedName, playlistUrl, extension)

        val tempFile = File(app.cacheDir, "hls_${System.currentTimeMillis()}.part")
        val totalSegments = playlist.segments.size + (if (playlist.initMapUrl != null) 1 else 0)
        var completed = 0L
        var totalBytes = 0L

        try {
            tempFile.outputStream().use { out ->
                // fMP4 streams need the init segment first
                playlist.initMapUrl?.let { initUrl ->
                    appendUrl(out, resolveUrl(initUrl, playlistUrl), headers)
                    completed++
                }
                for (segment in playlist.segments) {
                    appendUrl(out, resolveUrl(segment, playlistUrl), headers)
                    completed++
                    totalBytes = tempFile.length()
                }
            }

            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadDir.mkdirs()
            val finalFile = resolveUniqueFile(File(downloadDir, fileName))
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val finalPath = finalFile.absolutePath
            val size = finalFile.length()
            val db = AppDatabase.getInstance(app)
            val id = System.currentTimeMillis()
            db.downloadDao().insertDownload(
                DownloadItem(
                    id = id,
                    downloadId = -1L,
                    url = playlistUrl,
                    fileName = finalFile.name,
                    filePath = finalPath,
                    mimeType = mimeType,
                    fileSize = size,
                    downloadedBytes = size,
                    status = DownloadItem.STATUS_COMPLETED
                )
            )
            finalPath
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private suspend fun fetchPlaylist(
        url: String,
        headers: List<Pair<String, String>>,
        depth: Int
    ): ParsedPlaylist {
        if (depth > 3) throw StreamDownloadException("Playlist nesting too deep")
        val body = fetchText(url, headers)
        return parsePlaylist(body, url).let { parsed ->
            if (parsed.isMaster) {
                val best = parsed.variants.maxByOrNull { it.first }
                    ?: throw StreamDownloadException("No playable variant found")
                fetchPlaylist(resolveUrl(best.second, url), headers, depth + 1)
            } else {
                parsed
            }
        }
    }

    private fun parsePlaylist(text: String, baseUrl: String): ParsedPlaylist {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var isMaster = false
        var bandwidth = -1L
        val variants = mutableListOf<Pair<Long, String>>()
        val segments = mutableListOf<String>()
        var initMap: String? = null
        var encrypted = false

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.startsWith("#EXT-X-STREAM-INF") -> {
                    isMaster = true
                    val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                    bandwidth = bwMatch?.groupValues?.get(1)?.toLongOrNull() ?: -1L
                    // The URI is the next non-comment line
                    var j = i + 1
                    while (j < lines.size && lines[j].startsWith("#")) j++
                    if (j < lines.size) {
                        variants.add(bandwidth to lines[j])
                    }
                    i = j
                }
                line.startsWith("#EXT-X-KEY") -> {
                    if (!line.contains("METHOD=NONE", ignoreCase = true)) encrypted = true
                }
                line.startsWith("#EXT-X-MAP") -> {
                    val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)
                    uriMatch?.let { initMap = it.groupValues[1] }
                }
                !line.startsWith("#") -> {
                    segments.add(line)
                }
            }
            i++
        }

        return ParsedPlaylist(isMaster, variants, segments, initMap, encrypted)
    }

    private fun fetchText(url: String, headers: List<Pair<String, String>>): String {
        val request = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> if (v.isNotEmpty()) header(k, v) }
        }.build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw StreamDownloadException("HTTP ${response.code} fetching playlist")
            }
            return response.body?.string()
                ?: throw StreamDownloadException("Empty playlist response")
        }
    }

    private fun appendUrl(out: java.io.OutputStream, url: String, headers: List<Pair<String, String>>) {
        val request = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> if (v.isNotEmpty()) header(k, v) }
        }.build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw StreamDownloadException("HTTP ${response.code} fetching segment")
            }
            val body = response.body ?: throw StreamDownloadException("Empty segment response")
            body.byteStream().use { input -> input.copyTo(out) }
        }
    }

    private fun buildHeaders(
        referer: String,
        cookies: String,
        userAgent: String
    ): List<Pair<String, String>> = buildList {
        if (referer.isNotEmpty()) add("Referer" to referer)
        if (cookies.isNotEmpty()) add("Cookie" to cookies)
        if (userAgent.isNotEmpty()) add("User-Agent" to userAgent)
    }

    private fun resolveUrl(uri: String, base: String): String {
        return try {
            java.net.URL(java.net.URL(base), uri).toString()
        } catch (_: Exception) {
            uri
        }
    }

    private fun resolveFileName(suggested: String, url: String, extension: String): String {
        var base = suggested.trim().ifEmpty {
            try {
                val path = java.net.URL(url).path
                path.substringAfterLast('/').ifEmpty { "video" }
            } catch (_: Exception) { "video" }
        }
        base = base.substringBeforeLast('.').ifEmpty { base }
        base = base.replace(Regex("[^\\w\\s\\-.]"), "_").take(80).ifEmpty { "video" }
        return "$base.$extension"
    }

    private fun resolveUniqueFile(file: File): File {
        if (!file.exists()) return file
        val base = file.nameWithoutExtension
        val ext = file.extension
        var i = 1
        while (true) {
            val candidate = File(file.parentFile, "$base ($i).$ext")
            if (!candidate.exists()) return candidate
            i++
        }
    }
}

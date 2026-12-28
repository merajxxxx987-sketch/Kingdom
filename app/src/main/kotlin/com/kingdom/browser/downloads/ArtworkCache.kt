package com.kingdom.browser.downloads

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Small bounded disk cache for provider artwork. Only HTTPS raster images are accepted.
 * Cache files are disposable; the canonical provider URL remains in SQLite.
 */
class ArtworkCache(
    context: Context,
    private val maxBytes: Long = 30L * 1024L * 1024L,
    private val maxImageBytes: Long = 5L * 1024L * 1024L
) {
    private val directory = File(context.applicationContext.cacheDir, "kingdom_artwork").apply { mkdirs() }

    suspend fun get(url: String?): File? = withContext(Dispatchers.IO) {
        if (maxBytes <= 0L || maxImageBytes <= 0L) return@withContext null
        val normalized = validateUrl(url) ?: return@withContext null
        val target = File(directory, sha256(normalized) + ".img")
        if (target.isFile && target.length() > 0L && isDecodable(target)) {
            target.setLastModified(System.currentTimeMillis())
            return@withContext target
        }
        target.delete()
        val downloaded = download(normalized) ?: return@withContext null
        // A single artwork file must not exceed the configured total cache budget.
        if (downloaded.length() > maxBytes) {
            downloaded.delete()
            return@withContext null
        }
        trimCache(downloaded)
        downloaded
    }

    private suspend fun download(initialUrl: String): File? {
        var current = URL(initialUrl)
        repeat(4) { attempt ->
            coroutineContext.ensureActive()
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "image/avif,image/webp,image/png,image/jpeg")
                setRequestProperty("User-Agent", "KingdomBrowser/0.1")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location") ?: return null
                    val next = URL(current, location)
                    if (next.protocol != "https" || attempt == 3) return null
                    current = next
                    return@repeat
                }
                if (code !in 200..299) return null
                val contentType = connection.contentType.orEmpty().substringBefore(';').lowercase()
                if (contentType !in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) return null
                val declared = connection.contentLengthLong
                if (declared > maxImageBytes) return null
                val temp = File.createTempFile("art-", ".part", directory)
                try {
                    var total = 0L
                    connection.inputStream.use { input ->
                        FileOutputStream(temp).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > maxImageBytes) return null
                                output.write(buffer, 0, count)
                            }
                            output.fd.sync()
                        }
                    }
                    if (total == 0L || !isDecodable(temp)) return null
                    val destination = File(directory, sha256(initialUrl) + ".img")
                    if (!temp.renameTo(destination)) {
                        temp.copyTo(destination, overwrite = true)
                        temp.delete()
                    }
                    return destination
                } finally {
                    if (temp.exists()) temp.delete()
                }
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun validateUrl(value: String?): String? {
        if (value.isNullOrBlank() || value.length > 2_048) return null
        return runCatching {
            val uri = java.net.URI(value)
            if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) null
            else uri.toASCIIString()
        }.getOrNull()
    }

    private fun isDecodable(file: File): Boolean =
        runCatching { BitmapFactory.Options().run {
            inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, this)
            outWidth > 0 && outHeight > 0
        } }.getOrDefault(false)

    private fun trimCache(keep: File) {
        val files = directory.listFiles()?.filter { it.isFile && it != keep }.orEmpty()
            .sortedBy { it.lastModified() }
        var total = directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        for (file in files) {
            if (total <= maxBytes) break
            total -= file.length()
            file.delete()
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}

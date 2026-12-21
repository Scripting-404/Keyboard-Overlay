package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object LinkvertiseLogoFetcher {
    private val SOURCES = listOf(
        "https://www.google.com/s2/favicons?domain=linkvertise.com&sz=256",
        "https://linkvertise.com/favicon.ico"
    )
    private const val CACHE_NAME = "linkvertise_logo.bin"
    private const val MAX_AGE_MS = 6L * 60 * 60 * 1000
    private const val MIN_SIDE = 32

    private fun cacheFile(context: Context) = File(context.filesDir, CACHE_NAME)

    suspend fun cached(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        val f = cacheFile(context)
        if (!f.exists()) return@withContext null
        try { BitmapFactory.decodeFile(f.absolutePath) } catch (_: Exception) { null }
    }

    suspend fun refresh(context: Context, force: Boolean = false): Bitmap? = withContext(Dispatchers.IO) {
        val f = cacheFile(context)
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS) {
            return@withContext null
        }
        var best: Bitmap? = null
        var bestBytes: ByteArray? = null
        for (src in SOURCES) {
            try {
                val conn = URL(src).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) KeyboardOverlay")
                if (conn.responseCode !in 200..299) { conn.disconnect(); continue }
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                if (minOf(bmp.width, bmp.height) < MIN_SIDE) continue
                if (best == null || bmp.width > best.width) {
                    best = bmp
                    bestBytes = bytes
                }
                if (bmp.width >= 128) break
            } catch (_: Exception) {
            }
        }
        val bytes = bestBytes
        if (best != null && bytes != null) {
            try { f.writeBytes(bytes) } catch (_: Exception) {}
        } else if (f.exists()) {
            f.setLastModified(System.currentTimeMillis() - MAX_AGE_MS + 10 * 60 * 1000)
        }
        best
    }
}

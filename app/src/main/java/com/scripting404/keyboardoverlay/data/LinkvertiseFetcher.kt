package com.scripting404.keyboardoverlay.data

import com.scripting404.keyboardoverlay.model.LinkvertiseProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object LinkvertiseFetcher {
    private const val PROFILE_URL = "https://linkvertise.com/profile/6162729"

    suspend fun fetch(): LinkvertiseProfile? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(PROFILE_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) KeyboardOverlay/1.0")
            conn.requestMethod = "GET"
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            parse(html)
        } catch (_: Exception) {
            null
        }
    }

    private fun parse(html: String): LinkvertiseProfile? {
        val name = Regex("\"username\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?: Regex("<title>([^<|]+)").find(html)?.groupValues?.get(1)?.trim()
        val followers = Regex("\"followers\"\\s*:\\s*(\\d+)").find(html)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("([0-9.,]+)\\s*Followers", RegexOption.IGNORE_CASE).find(html)
                ?.groupValues?.get(1)?.replace(Regex("[.,]"), "")?.toIntOrNull()
        val avatar = Regex("\"avatar(?:Url)?\"\\s*:\\s*\"([^\"]+)\"").find(html)
            ?.groupValues?.get(1)?.replace("\\/", "/")
        if (name == null && followers == null && avatar == null) return null
        return LinkvertiseProfile(
            name = name ?: "Scripting 404",
            followers = followers ?: 0,
            avatarUrl = avatar ?: "",
            fetchedAtEpochMs = System.currentTimeMillis(),
            isLive = true
        )
    }
}

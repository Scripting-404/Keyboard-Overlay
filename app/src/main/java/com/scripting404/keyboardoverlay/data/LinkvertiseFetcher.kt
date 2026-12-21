package com.scripting404.keyboardoverlay.data

import com.scripting404.keyboardoverlay.model.LinkvertiseProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object LinkvertiseFetcher {
    private const val ENDPOINT = "https://publisher.linkvertise.com/graphql?name=profile"
    private const val PROFILE_ID = "6162729"
    private const val QUERY = "query profile(\$id: ID!) {\n  profile(id: \$id) {\n    id\n    name\n    subscriber_count\n    is_subscriber\n    has_discoverable_links\n    avatar_color\n    register_date\n    total_impressions\n    links_count\n    rating\n    is_claimed\n    __typename\n  }\n}"

    suspend fun fetch(): LinkvertiseProfile? = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().apply {
                put("operationName", "profile")
                put("variables", JSONObject().put("id", PROFILE_ID))
                put("query", QUERY)
            }.toString()

            val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Origin", "https://linkvertise.com")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) return@withContext null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val profileObj = JSONObject(text).optJSONObject("data")?.optJSONObject("profile")
                ?: return@withContext null

            LinkvertiseProfile(
                name = profileObj.optString("name", "Scripting404"),
                followers = profileObj.optInt("subscriber_count", 0),
                avatarColorName = profileObj.optString("avatar_color", "AMBER"),
                fetchedAtEpochMs = System.currentTimeMillis(),
                isLive = true
            )
        } catch (_: Exception) {
            null
        }
    }
}

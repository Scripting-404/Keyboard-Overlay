package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class SendResult { SENT, EMPTY, TOO_LONG, COOLDOWN, DAILY_LIMIT, DUPLICATE, NETWORK_ERROR }

object DeveloperMessenger {
    private const val PREF_NAME = "dev_messenger"
    private const val MAX_LENGTH = 500
    private const val COOLDOWN_MS = 90_000L
    private const val DAILY_LIMIT = 5
    private const val WINDOW_MS = 24L * 60 * 60 * 1000

    private val seg1 = "aHR0cHM6Ly9kaXNjb3JkLmNvbS9hcGkvd2ViaG9va3Mv"
    private val seg2 = "MTU1MDgzMjU4Mjg2OTEyMzEyMw=="
    private val seg3 = "Lw=="
    private val seg4 = "a3RqRlJUemEyaWdUOEhMRVdFelhLSU16QTg3WDI1cWtmUDVYN1RCMVBtblVXNzBNTW93WlpITElDcUZRZEV3YmxNREY="

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun endpoint(): String {
        fun d(s: String) = String(Base64.decode(s, Base64.DEFAULT))
        return d(seg1) + d(seg2) + d(seg3) + d(seg4)
    }

    fun remainingCooldownMs(): Long {
        if (!::prefs.isInitialized) return 0L
        val last = prefs.getLong("last_sent_ts", 0L)
        val elapsed = System.currentTimeMillis() - last
        return (COOLDOWN_MS - elapsed).coerceAtLeast(0L)
    }

    fun remainingQuotaToday(): Int {
        if (!::prefs.isInitialized) return DAILY_LIMIT
        pruneOldTimestamps()
        val used = (prefs.getStringSet("sent_ts_set", emptySet()) ?: emptySet()).size
        return (DAILY_LIMIT - used).coerceAtLeast(0)
    }

    private fun pruneOldTimestamps() {
        val now = System.currentTimeMillis()
        val set = prefs.getStringSet("sent_ts_set", emptySet()) ?: emptySet()
        val kept = set.filter { now - (it.toLongOrNull() ?: 0L) < WINDOW_MS }.toSet()
        if (kept.size != set.size) {
            prefs.edit().putStringSet("sent_ts_set", kept).apply()
        }
    }

    suspend fun sendFeedback(rawMessage: String): SendResult = withContext(Dispatchers.IO) {
        if (!::prefs.isInitialized) return@withContext SendResult.NETWORK_ERROR
        val message = rawMessage.trim()
        if (message.isEmpty()) return@withContext SendResult.EMPTY
        if (message.length > MAX_LENGTH) return@withContext SendResult.TOO_LONG
        if (remainingCooldownMs() > 0) return@withContext SendResult.COOLDOWN
        pruneOldTimestamps()
        if (remainingQuotaToday() <= 0) return@withContext SendResult.DAILY_LIMIT

        val lastHash = prefs.getInt("last_msg_hash", 0)
        if (lastHash != 0 && lastHash == message.hashCode()) return@withContext SendResult.DUPLICATE

        return@withContext try {
            val payload = JSONObject().apply {
                put("username", "Keyboard Overlay Feedback")
                put("content", buildString {
                    append(message)
                    append("\n\n— Android ")
                    append(Build.VERSION.RELEASE)
                    append(" · ")
                    append(Build.MANUFACTURER)
                    append(" ")
                    append(Build.MODEL)
                })
            }.toString()

            val conn = URL(endpoint()).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode

            if (code in 200..299) {
                val now = System.currentTimeMillis()
                val set = (prefs.getStringSet("sent_ts_set", emptySet()) ?: emptySet()).toMutableSet()
                set.add(now.toString())
                prefs.edit()
                    .putLong("last_sent_ts", now)
                    .putInt("last_msg_hash", message.hashCode())
                    .putStringSet("sent_ts_set", set)
                    .apply()
                SendResult.SENT
            } else {
                SendResult.NETWORK_ERROR
            }
        } catch (_: Exception) {
            SendResult.NETWORK_ERROR
        }
    }
}

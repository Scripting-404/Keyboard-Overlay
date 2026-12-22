package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.scripting404.keyboardoverlay.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class SendResult { SENT, EMPTY, TOO_LONG, COOLDOWN, DAILY_LIMIT, DUPLICATE, NETWORK_ERROR }

object DeveloperMessenger {
    private const val PREF_NAME = "dev_messenger"
    private const val MAX_LENGTH = 500
    private const val COOLDOWN_MS = 90_000L
    private const val DAILY_LIMIT = 5
    private const val WINDOW_MS = 24L * 60 * 60 * 1000

    private const val ENDPOINT = "https://keyboard-overlay.get97484.workers.dev/api/send"
    private const val PACKAGE = "com.scripting404.keyboardoverlay"
    private lateinit var app: Context

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun sign(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(BuildConfig.FEEDBACK_SECRET.toByteArray(), "HmacSHA256"))
        return hex(mac.doFinal(data.toByteArray()))
    }

    /** ID acak per pemasangan; bukan ID perangkat keras. */
    private fun installId(): String = prefs.getString("install_id", null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString("install_id", it).apply() }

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

        if (BuildConfig.FEEDBACK_SECRET.isEmpty()) return@withContext SendResult.NETWORK_ERROR

        return@withContext try {
            val body = JSONObject().apply {
                put("message", message)
                put("android", Build.VERSION.RELEASE)
                put("model", "${Build.MANUFACTURER} ${Build.MODEL}")
                put("version_name", BuildConfig.VERSION_NAME)
            }.toString().toByteArray(Charsets.UTF_8)

            val ts = (System.currentTimeMillis() / 1000).toString()
            val nonce = UUID.randomUUID().toString()
            val device = installId()
            val version = BuildConfig.VERSION_CODE.toString()
            val cert = AppIntegrity.check(app).signatureSha256.uppercase()
            val bodyHash = hex(MessageDigest.getInstance("SHA-256").digest(body))
            val signature = sign(listOf(ts, nonce, device, version, cert, bodyHash).joinToString("\n"))

            val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.doOutput = true
            mapOf(
                "Content-Type" to "application/json", "X-Ts" to ts, "X-Nonce" to nonce,
                "X-Device" to device, "X-Version" to version, "X-Cert" to cert,
                "X-Package" to PACKAGE, "X-Sig" to signature
            ).forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val error = if (code in 200..299) "" else
                conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()

            when {
                code in 200..299 -> {
                    val now = System.currentTimeMillis()
                    val set = (prefs.getStringSet("sent_ts_set", emptySet()) ?: emptySet()).toMutableSet()
                    set.add(now.toString())
                    prefs.edit()
                        .putLong("last_sent_ts", now)
                        .putInt("last_msg_hash", message.hashCode())
                        .putStringSet("sent_ts_set", set)
                        .apply()
                    SendResult.SENT
                }
                "daily_limit" in error -> SendResult.DAILY_LIMIT
                "duplicate" in error -> SendResult.DUPLICATE
                code == 429 -> SendResult.COOLDOWN
                else -> SendResult.NETWORK_ERROR
            }
        } catch (_: Exception) {
            SendResult.NETWORK_ERROR
        }
    }
}

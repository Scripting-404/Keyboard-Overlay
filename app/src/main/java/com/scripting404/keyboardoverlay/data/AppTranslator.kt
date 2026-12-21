package com.scripting404.keyboardoverlay.data

import android.content.Context
import android.content.SharedPreferences
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object AppTranslator {
    private const val PREF_NAME = "translation_cache"
    private lateinit var cachePrefs: SharedPreferences
    private val clients = HashMap<String, Translator>()

    val staticSupportedTags = setOf("", "in", "en", "es", "ja", "zh-CN", "zh", "pt", "fr")

    fun init(context: Context) {
        cachePrefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun mlkitCodeFor(tag: String): String? = when (tag) {
        "de" -> TranslateLanguage.GERMAN
        "ru" -> TranslateLanguage.RUSSIAN
        "ko" -> TranslateLanguage.KOREAN
        "vi" -> TranslateLanguage.VIETNAMESE
        "hi" -> TranslateLanguage.HINDI
        "ar" -> TranslateLanguage.ARABIC
        "tr" -> TranslateLanguage.TURKISH
        "it" -> TranslateLanguage.ITALIAN
        else -> null
    }

    private fun clientFor(tag: String): Translator? {
        val code = mlkitCodeFor(tag) ?: return null
        return clients.getOrPut(tag) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(code)
                .build()
            Translation.getClient(options)
        }
    }

    private fun cacheKey(text: String, tag: String) = "tr_${tag}_${text.hashCode()}"

    suspend fun translate(text: String, targetTag: String): String {
        if (text.isBlank() || staticSupportedTags.contains(targetTag)) return text
        if (!::cachePrefs.isInitialized) return text
        val key = cacheKey(text, targetTag)
        cachePrefs.getString(key, null)?.let { return it }

        val client = clientFor(targetTag) ?: return text
        return try {
            downloadIfNeeded(client)
            val result = runTranslate(client, text)
            cachePrefs.edit().putString(key, result).apply()
            result
        } catch (_: Exception) {
            text
        }
    }

    private suspend fun downloadIfNeeded(client: Translator): Unit = suspendCancellableCoroutine { cont ->
        val conditions = DownloadConditions.Builder().build()
        client.downloadModelIfNeeded(conditions)
            .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
            .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
    }

    private suspend fun runTranslate(client: Translator, text: String): String = suspendCancellableCoroutine { cont ->
        client.translate(text)
            .addOnSuccessListener { r -> if (cont.isActive) cont.resume(r) }
            .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
    }
}

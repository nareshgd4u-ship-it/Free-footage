package com.example.data.remote

import android.util.Log
import com.example.model.extractConciseStockQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "TranslationHelper"

/**
 * Real Bengali-to-English translation fallback via MyMemory public REST API.
 * Used when Gemini (Firebase AI Logic) is unavailable (for example, offline App Check token
 * on a sideloaded APK), or when the user types Bengali directly in Search.
 */
class TranslationHelper {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun translateBengaliToKeyword(bengaliText: String): String? = withContext(Dispatchers.IO) {
        val trimmed = bengaliText.trim()
        if (trimmed.isBlank()) return@withContext null
        // Keep query concise for translation API stability
        val sample = trimmed.take(180)
        val url = "https://api.mymemory.translated.net/get".toHttpUrl().newBuilder()
            .addQueryParameter("q", sample)
            .addQueryParameter("langpair", "bn|en")
            .build()

        return@withContext try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "MyMemory returned HTTP ${response.code}")
                    return@withContext null
                }
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val status = root.optInt("responseStatus", 200)
                if (status != 200) {
                    Log.w(TAG, "MyMemory responseStatus=$status")
                    return@withContext null
                }
                val translated = root.optJSONObject("responseData")
                    ?.optString("translatedText")
                    .orEmpty()
                    .trim()
                if (translated.isBlank() || translated.contains("MYMEMORY WARNING", ignoreCase = true)) {
                    return@withContext null
                }
                extractConciseStockQuery(translated, maxWords = 3)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Translation request failed", e)
            null
        }
    }
}

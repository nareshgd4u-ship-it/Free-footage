package com.example.data.remote

import android.util.Log
import com.example.data.local.SceneEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiKeywordRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface GeminiResult<out T> {
    data class Success<T>(val data: T) : GeminiResult<T>
    data class Error(val isTimeout: Boolean, val message: String) : GeminiResult<Nothing>
}

class GeminiKeywordRepository {

    private val keywordSchema = Schema.obj(
        properties = mapOf(
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer(
                            description = "Exact 1-based scene number from input"
                        ),
                        "query" to Schema.string(
                            description = "Short 2 to 4 word English stock footage search query"
                        )
                    )
                ),
                description = "List of English stock footage queries mapped to each scene number"
            )
        )
    )

    private val systemText = """
        You are a stock footage keyword assistant.
        Given numbered Bengali video script scenes, output a short, concrete, visual English search query (2 to 4 words) suitable for Pexels or Pixabay stock search.
        Focus strictly on filmable visual subjects, actions, lighting, or setting.
        Never include quotes, punctuation, brand names, or Bengali text in the query field.
    """.trimIndent()

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = keywordSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemText) }
        )

    private val primaryModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    /**
     * Generates concise English stock-footage queries for a batch of Bengali scenes.
     * Returns a map of sceneNumber -> englishQuery.
     */
    suspend fun suggestQueries(scenes: List<SceneEntity>): GeminiResult<Map<Int, String>> {
        if (scenes.isEmpty()) return GeminiResult.Success(emptyMap())

        val prompt = buildString {
            appendLine("Convert each Bengali scene below into a short English stock footage search query (2-4 words):")
            for (scene in scenes) {
                appendLine("${scene.sceneNumber}. ${scene.bengaliText}")
            }
        }

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return GeminiResult.Error(
                    isTimeout = false,
                    message = "Empty response from Gemini"
                )
            }
            val parsed = parseSuggestions(rawJson)
            if (parsed.isEmpty()) {
                GeminiResult.Error(
                    isTimeout = false,
                    message = "No keyword suggestions returned"
                )
            } else {
                GeminiResult.Success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini keyword generation timed out", e)
            GeminiResult.Error(
                isTimeout = true,
                message = e.localizedMessage ?: "Timed out"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini keyword generation failed", e)
            GeminiResult.Error(
                isTimeout = false,
                message = e.localizedMessage ?: "Unknown AI error"
            )
        }
    }

    private fun parseSuggestions(jsonString: String): Map<Int, String> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("suggestions") ?: JSONArray()
        val map = mutableMapOf<Int, String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val sceneNumber = obj.optInt("sceneNumber", -1)
            val query = obj.optString("query", "").trim()
            if (sceneNumber > 0 && query.isNotBlank()) {
                map[sceneNumber] = query
            }
        }
        return map
    }
}

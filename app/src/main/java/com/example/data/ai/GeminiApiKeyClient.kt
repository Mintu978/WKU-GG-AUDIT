package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import com.example.ui.viewmodel.AiAttachment
import com.example.ui.viewmodel.ChatMessage
import com.example.ui.viewmodel.GroundedSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Private on-device storage for an optional user-supplied Gemini API key.
 * Never uploaded to Firestore, never written to logs, and never bundled in the APK.
 */
object AiApiKeyStore {
    private const val PREFS_NAME = "wku_ai_user_key_prefs"
    private const val KEY_API_KEY = "user_gemini_api_key"
    private const val KEY_PREFER_API_KEY = "prefer_user_api_key"

    fun getApiKey(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_API_KEY, "")
            .orEmpty()
            .trim()

    fun hasApiKey(context: Context): Boolean = getApiKey(context).isNotBlank()

    fun isPreferApiKey(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREFER_API_KEY, false)

    fun saveSettings(context: Context, apiKey: String, preferApiKey: Boolean) {
        val cleaned = apiKey.trim()
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                if (cleaned.isBlank()) {
                    remove(KEY_API_KEY)
                    putBoolean(KEY_PREFER_API_KEY, false)
                } else {
                    putString(KEY_API_KEY, cleaned)
                    putBoolean(KEY_PREFER_API_KEY, preferApiKey)
                }
            }
    }

    fun clearApiKey(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                remove(KEY_API_KEY)
                putBoolean(KEY_PREFER_API_KEY, false)
            }
    }

    fun maskApiKey(apiKey: String): String {
        val trimmed = apiKey.trim()
        if (trimmed.length <= 8) return if (trimmed.isEmpty()) "" else "••••"
        return "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
    }
}

class GeminiRestHttpException(
    val statusCode: Int,
    override val message: String
) : Exception("HTTP $statusCode: $message")

data class GeminiRestStreamResult(
    val replyText: String,
    val sources: List<GroundedSource>,
    val usedSearch: Boolean
)

/**
 * Pure Kotlin helpers for Gemini REST SSE payload construction and parsing (unit-testable).
 */
object GeminiRestProtocol {
    fun buildRequestJson(
        systemInstruction: String,
        priorMessages: List<ChatMessage>,
        prompt: String,
        attachmentParts: List<JSONObject>,
        enableWebSearch: Boolean,
        thinkingLevelName: String? = null
    ): JSONObject {
        val root = JSONObject()
        if (systemInstruction.isNotBlank()) {
            root.put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
        }

        val contents = JSONArray()
        for (msg in priorMessages) {
            if (msg.isError || msg.text.isBlank()) continue
            contents.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text.trim().take(2_500))))
            )
        }

        val userParts = JSONArray()
        attachmentParts.forEach { userParts.put(it) }
        userParts.put(JSONObject().put("text", prompt))
        contents.put(JSONObject().put("role", "user").put("parts", userParts))
        root.put("contents", contents)

        if (enableWebSearch) {
            root.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }

        if (!thinkingLevelName.isNullOrBlank()) {
            root.put(
                "generationConfig",
                JSONObject().put(
                    "thinkingConfig",
                    JSONObject().put("thinkingLevel", thinkingLevelName)
                )
            )
        }
        return root
    }

    fun extractSseChunkDelta(
        jsonPayload: String
    ): Triple<String, List<GroundedSource>, Boolean> {
        val obj = runCatching { JSONObject(jsonPayload) }.getOrNull()
            ?: return Triple("", emptyList(), false)
        val candidates = obj.optJSONArray("candidates") ?: return Triple("", emptyList(), false)
        val first = candidates.optJSONObject(0) ?: return Triple("", emptyList(), false)

        val textBuilder = StringBuilder()
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                // Skip internal thought tokens if marked as thought
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotEmpty()) textBuilder.append(t)
            }
        }

        var usedSearch = false
        val sources = mutableListOf<GroundedSource>()
        val grounding = first.optJSONObject("groundingMetadata")
        if (grounding != null) {
            val queries = grounding.optJSONArray("webSearchQueries")
            if (queries != null && queries.length() > 0) usedSearch = true
            val chunks = grounding.optJSONArray("groundingChunks")
            if (chunks != null) {
                for (i in 0 until chunks.length()) {
                    val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                    val uri = web.optString("uri", "")
                    if (uri.startsWith("http://") || uri.startsWith("https://")) {
                        usedSearch = true
                        val title = web.optString("title", "").ifBlank {
                            web.optString("domain", "").ifBlank { "የድረ-ገጽ ምንጭ" }
                        }
                        sources.add(
                            GroundedSource(
                                title = title,
                                uri = uri,
                                domain = web.optString("domain", "")
                            )
                        )
                    }
                }
            }
        }

        return Triple(textBuilder.toString(), sources, usedSearch)
    }

    fun isRetryableRestFailure(statusCode: Int): Boolean =
        statusCode == 404 || statusCode == 429 || statusCode == 500 || statusCode == 503 || statusCode == 504

    fun isBadApiKeyFailure(statusCode: Int, body: String): Boolean {
        val lower = body.lowercase(Locale.US)
        return statusCode == 401 ||
            (statusCode == 400 && ("api key" in lower || "api_key" in lower || "invalid_argument" in lower && "key" in lower)) ||
            (statusCode == 403 && ("api key" in lower || "api_key" in lower || "unregistered" in lower || "denied" in lower))
    }
}

/**
 * Zero-dependency streaming Gemini REST API client used only when the user supplies their own
 * API key on-device as a fallback when Firebase App Check rejects or throttles requests.
 */
object GeminiApiKeyClient {
    private const val TAG = "GeminiApiKeyClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 35_000

    suspend fun streamGenerateContent(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        priorMessages: List<ChatMessage>,
        prompt: String,
        attachments: List<AiAttachment>,
        enableWebSearch: Boolean,
        thinkingLevelName: String?,
        onPartialText: (String) -> Unit
    ): GeminiRestStreamResult = withContext(Dispatchers.IO) {
        val attachmentParts = buildAttachmentParts(attachments)
        try {
            executeStreamRequest(
                apiKey = apiKey,
                modelId = modelId,
                payload = GeminiRestProtocol.buildRequestJson(
                    systemInstruction = systemInstruction,
                    priorMessages = priorMessages,
                    prompt = prompt,
                    attachmentParts = attachmentParts,
                    enableWebSearch = enableWebSearch,
                    thinkingLevelName = thinkingLevelName
                ),
                onPartialText = onPartialText
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiRestHttpException) {
            // If thinkingConfig or google_search tool isn't supported by a specific key/model, retry cleanly once.
            val lower = e.message.lowercase(Locale.US)
            if (e.statusCode == 400 && !GeminiRestProtocol.isBadApiKeyFailure(e.statusCode, e.message) &&
                ("thinking" in lower || "search" in lower || "grounding" in lower || "tool" in lower)
            ) {
                Log.w(TAG, "Retrying REST request without thinkingConfig/search tool on $modelId: ${e.message}")
                executeStreamRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    payload = GeminiRestProtocol.buildRequestJson(
                        systemInstruction = systemInstruction,
                        priorMessages = priorMessages,
                        prompt = prompt,
                        attachmentParts = attachmentParts,
                        enableWebSearch = false,
                        thinkingLevelName = null
                    ),
                    onPartialText = onPartialText
                )
            } else {
                throw e
            }
        }
    }

    suspend fun verifyApiKey(apiKey: String): Result<Int> = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API ቁልፍ ባዶ ነው።"))
        }
        var conn: HttpURLConnection? = null
        try {
            val encodedKey = URLEncoder.encode(trimmed, "UTF-8")
            conn = (URL("$BASE_URL?pageSize=5&key=$encodedKey").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                val count = runCatching { JSONObject(body).optJSONArray("models")?.length() ?: 1 }.getOrDefault(1)
                Result.success(count)
            } else {
                val errMsg = extractErrorMessage(body).ifBlank { "HTTP $code" }
                Result.failure(GeminiRestHttpException(code, errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        payload: JSONObject,
        onPartialText: (String) -> Unit
    ): GeminiRestStreamResult {
        var conn: HttpURLConnection? = null
        try {
            val encodedKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val endpoint = "$BASE_URL/$modelId:streamGenerateContent?alt=sse&key=$encodedKey"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val errMsg = extractErrorMessage(errBody).ifBlank { "HTTP $code" }
                throw GeminiRestHttpException(code, errMsg)
            }

            val buffer = StringBuilder()
            val sources = LinkedHashMap<String, GroundedSource>()
            var usedSearch = false
            var lastEmitMs = 0L

            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    coroutineContext.ensureActive()
                    val current = line ?: continue
                    if (!current.startsWith("data:")) continue
                    val data = current.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val (delta, chunkSources, chunkSearched) = GeminiRestProtocol.extractSseChunkDelta(data)
                    if (chunkSearched) usedSearch = true
                    chunkSources.forEach { src -> sources.putIfAbsent(src.uri, src) }
                    if (delta.isNotEmpty()) {
                        buffer.append(delta)
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= 55L) {
                            lastEmitMs = nowMs
                            onPartialText(buffer.toString())
                        }
                    }
                }
            }

            val finalText = buffer.toString().trim()
            if (finalText.isNotEmpty()) {
                onPartialText(finalText)
            }
            return GeminiRestStreamResult(
                replyText = finalText,
                sources = sources.values.toList(),
                usedSearch = usedSearch
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildAttachmentParts(attachments: List<AiAttachment>): List<JSONObject> {
        val parts = mutableListOf<JSONObject>()
        for (attachment in attachments) {
            val bmp = attachment.bitmap
            val rawBytes = attachment.bytes
            when {
                attachment.isImage && bmp != null -> {
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    parts.add(
                        JSONObject().put(
                            "inline_data",
                            JSONObject()
                                .put("mime_type", "image/jpeg")
                                .put("data", encoded)
                        )
                    )
                }
                rawBytes != null && isPlainText(attachment.mimeType, attachment.displayName) -> {
                    val decoded = rawBytes.toString(Charsets.UTF_8).take(60_000)
                    parts.add(JSONObject().put("text", "[የተያያዘ ፋይል: ${attachment.displayName}]\n$decoded"))
                }
                rawBytes != null -> {
                    val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                    parts.add(
                        JSONObject().put(
                            "inline_data",
                            JSONObject()
                                .put("mime_type", attachment.mimeType.ifBlank { "application/octet-stream" })
                                .put("data", encoded)
                        )
                    )
                }
            }
        }
        return parts
    }

    private fun isPlainText(mimeType: String, name: String): Boolean {
        val lowerMime = mimeType.lowercase(Locale.US)
        val lowerName = name.lowercase(Locale.US)
        return lowerMime.startsWith("text/") ||
            lowerMime == "application/json" ||
            lowerMime == "application/csv" ||
            lowerName.endsWith(".txt") ||
            lowerName.endsWith(".csv") ||
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".json")
    }

    private fun extractErrorMessage(body: String): String =
        runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message", "").orEmpty()
        }.getOrDefault("")
            .ifBlank { body.take(240) }
}

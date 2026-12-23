package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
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
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Internal reader for BuildConfig.GEMINI_API_KEY injected via the AI Studio Secrets panel.
 * Never exposed to UI, never uploaded to Firestore, and never written to logs.
 */
object AiApiKeyStore {
    fun sanitizeConfiguredKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val upper = trimmed.uppercase(Locale.US)
        if (upper.contains("DEFAULT_VALUE") ||
            upper.contains("YOUR_API_KEY") ||
            upper.contains("YOUR_GEMINI") ||
            upper == "PLACEHOLDER" ||
            upper == "NULL"
        ) {
            return ""
        }
        return trimmed
    }

    fun builtInApiKey(): String = sanitizeConfiguredKey(BuildConfig.GEMINI_API_KEY)

    fun hasBuiltInApiKey(): Boolean = builtInApiKey().isNotBlank()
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
    private const val AI_STUDIO_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val VERTEX_EXPRESS_BASE_URL = "https://aiplatform.googleapis.com/v1/publishers/google/models"

    fun buildEndpointUrl(modelId: String, useVertexExpress: Boolean = false): String {
        val base = if (useVertexExpress) VERTEX_EXPRESS_BASE_URL else AI_STUDIO_BASE_URL
        return "$base/$modelId:streamGenerateContent?alt=sse"
    }

    fun isAqFormatKey(apiKey: String): Boolean = apiKey.trim().startsWith("AQ.")

    fun shouldTryVertexExpressFallback(
        apiKey: String,
        statusCode: Int
    ): Boolean = isAqFormatKey(apiKey) && (statusCode == 401 || statusCode == 403 || statusCode == 404)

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
                "systemInstruction",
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
            root.put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())))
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

    fun shouldRetryWithoutOptionalFeatures(
        statusCode: Int,
        message: String,
        enableWebSearch: Boolean,
        hasThinkingConfig: Boolean
    ): Boolean {
        if (isBadApiKeyFailure(statusCode, message)) return false
        if (statusCode == 429 && enableWebSearch) return true
        if (statusCode == 400 && (enableWebSearch || hasThinkingConfig)) {
            val lower = message.lowercase(Locale.US)
            return "thinking" in lower || "search" in lower || "grounding" in lower || "tool" in lower
        }
        return false
    }
}

/**
 * Zero-dependency streaming Gemini REST API client authenticating via the x-goog-api-key header.
 * Supports both Google AI Studio keys and AQ.-prefixed Vertex Express keys cleanly.
 */
object GeminiApiKeyClient {
    private const val TAG = "GeminiApiKeyClient"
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
        suspend fun runAttempt(
            useVertexExpress: Boolean,
            useWebSearch: Boolean,
            thinkingLevel: String?
        ): GeminiRestStreamResult = executeStreamRequest(
            apiKey = apiKey,
            modelId = modelId,
            useVertexExpress = useVertexExpress,
            payload = GeminiRestProtocol.buildRequestJson(
                systemInstruction = systemInstruction,
                priorMessages = priorMessages,
                prompt = prompt,
                attachmentParts = attachmentParts,
                enableWebSearch = useWebSearch,
                thinkingLevelName = thinkingLevel
            ),
            onPartialText = onPartialText
        )

        suspend fun runWithToolFallback(useVertexExpress: Boolean): GeminiRestStreamResult {
            return try {
                runAttempt(useVertexExpress, enableWebSearch, thinkingLevelName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiRestHttpException) {
                if (GeminiRestProtocol.shouldRetryWithoutOptionalFeatures(
                        statusCode = e.statusCode,
                        message = e.message,
                        enableWebSearch = enableWebSearch,
                        hasThinkingConfig = !thinkingLevelName.isNullOrBlank()
                    )
                ) {
                    Log.w(TAG, "Retrying REST request without search/thinkingConfig on $modelId (HTTP ${e.statusCode})")
                    runAttempt(
                        useVertexExpress = useVertexExpress,
                        useWebSearch = false,
                        thinkingLevel = if (e.statusCode == 429) thinkingLevelName else null
                    )
                } else {
                    throw e
                }
            }
        }

        try {
            runWithToolFallback(useVertexExpress = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiRestHttpException) {
            if (GeminiRestProtocol.shouldTryVertexExpressFallback(apiKey, e.statusCode)) {
                Log.w(TAG, "AI Studio endpoint returned HTTP ${e.statusCode} for AQ key on $modelId; trying Vertex Express endpoint")
                runWithToolFallback(useVertexExpress = true)
            } else {
                throw e
            }
        }
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        modelId: String,
        useVertexExpress: Boolean,
        payload: JSONObject,
        onPartialText: (String) -> Unit
    ): GeminiRestStreamResult {
        var conn: HttpURLConnection? = null
        try {
            val endpoint = GeminiRestProtocol.buildEndpointUrl(modelId, useVertexExpress)
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("x-goog-api-key", apiKey.trim())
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
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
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
                            "inlineData",
                            JSONObject()
                                .put("mimeType", attachment.mimeType.ifBlank { "application/octet-stream" })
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

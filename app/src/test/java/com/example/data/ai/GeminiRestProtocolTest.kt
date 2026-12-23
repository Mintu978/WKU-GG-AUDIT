package com.example.data.ai

import com.example.ui.viewmodel.ChatMessage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiRestProtocolTest {

    @Test
    fun buildRequestJsonIncludesSystemHistoryToolsAndThinkingConfig() {
        val history = listOf(
            ChatMessage(id = "1", text = "ሰላም", isUser = true),
            ChatMessage(id = "2", text = "ስህተት", isUser = false, isError = true),
            ChatMessage(id = "3", text = "   ", isUser = true),
            ChatMessage(id = "4", text = "እንዴት ልርዳዎ?", isUser = false)
        )
        val attachment = JSONObject().put("text", "attached note")

        val payload = GeminiRestProtocol.buildRequestJson(
            systemInstruction = "አጭር ምላሽ ስጥ",
            priorMessages = history,
            prompt = "አዲስ ጥያቄ",
            attachmentParts = listOf(attachment),
            enableWebSearch = true,
            thinkingLevelName = "MEDIUM"
        )

        val sysText = payload.getJSONObject("systemInstruction")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        assertEquals("አጭር ምላሽ ስጥ", sysText)

        val contents = payload.getJSONArray("contents")
        // 2 valid prior messages + 1 new user prompt
        assertEquals(3, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
        assertEquals("user", contents.getJSONObject(2).getString("role"))

        val finalParts = contents.getJSONObject(2).getJSONArray("parts")
        assertEquals(2, finalParts.length())
        assertEquals("attached note", finalParts.getJSONObject(0).getString("text"))
        assertEquals("አዲስ ጥያቄ", finalParts.getJSONObject(1).getString("text"))

        assertNotNull(payload.optJSONArray("tools"))
        assertEquals(
            "MEDIUM",
            payload.getJSONObject("generationConfig")
                .getJSONObject("thinkingConfig")
                .getString("thinkingLevel")
        )
    }

    @Test
    fun buildRequestJsonOmitsOptionalSectionsWhenDisabled() {
        val payload = GeminiRestProtocol.buildRequestJson(
            systemInstruction = "",
            priorMessages = emptyList(),
            prompt = "ቀላል ጥያቄ",
            attachmentParts = emptyList(),
            enableWebSearch = false,
            thinkingLevelName = null
        )

        assertNull(payload.optJSONObject("systemInstruction"))
        assertNull(payload.optJSONArray("tools"))
        assertNull(payload.optJSONObject("generationConfig"))
        assertEquals(1, payload.getJSONArray("contents").length())
    }

    @Test
    fun extractSseChunkDeltaSkipsThoughtPartsAndParsesWebSources() {
        val sseJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"text": "internal reasoning", "thought": true},
                      {"text": "ሰላም "},
                      {"text": "ወገኖቼ"}
                    ]
                  },
                  "groundingMetadata": {
                    "webSearchQueries": ["eotc feast"],
                    "groundingChunks": [
                      {"web": {"uri": "https://example.org/doc", "title": "ምንጭ 1", "domain": "example.org"}},
                      {"web": {"uri": "ftp://invalid.example/file", "title": "bad"}},
                      {"web": {"uri": "http://example.net", "domain": "example.net"}}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val (delta, sources, usedSearch) = GeminiRestProtocol.extractSseChunkDelta(sseJson)
        assertEquals("ሰላም ወገኖቼ", delta)
        assertTrue(usedSearch)
        assertEquals(2, sources.size)
        assertEquals("ምንጭ 1", sources[0].title)
        assertEquals("https://example.org/doc", sources[0].uri)
        assertEquals("example.net", sources[1].title)
    }

    @Test
    fun extractSseChunkDeltaHandlesMalformedJsonGracefully() {
        val (delta, sources, usedSearch) = GeminiRestProtocol.extractSseChunkDelta("{not-json")
        assertEquals("", delta)
        assertTrue(sources.isEmpty())
        assertFalse(usedSearch)
    }

    @Test
    fun retryableAndBadKeyClassificationsWorkAccurately() {
        assertTrue(GeminiRestProtocol.isRetryableRestFailure(404))
        assertTrue(GeminiRestProtocol.isRetryableRestFailure(429))
        assertTrue(GeminiRestProtocol.isRetryableRestFailure(500))
        assertTrue(GeminiRestProtocol.isRetryableRestFailure(503))
        assertTrue(GeminiRestProtocol.isRetryableRestFailure(504))
        assertFalse(GeminiRestProtocol.isRetryableRestFailure(400))
        assertFalse(GeminiRestProtocol.isRetryableRestFailure(401))

        assertTrue(GeminiRestProtocol.isBadApiKeyFailure(401, "Unauthorized"))
        assertTrue(GeminiRestProtocol.isBadApiKeyFailure(400, "API key not valid. Please pass a valid API key."))
        assertTrue(GeminiRestProtocol.isBadApiKeyFailure(403, "Requests from this API_KEY are blocked."))
        assertFalse(GeminiRestProtocol.isBadApiKeyFailure(400, "thinkingLevel is not supported"))
        assertFalse(GeminiRestProtocol.isBadApiKeyFailure(429, "Quota exceeded"))
    }

    @Test
    fun sanitizeConfiguredKeyRejectsPlaceholdersAndTrimsRealKeys() {
        assertEquals("", AiApiKeyStore.sanitizeConfiguredKey("  "))
        assertEquals("", AiApiKeyStore.sanitizeConfiguredKey("GEMINI_API_KEY_DEFAULT_VALUE"))
        assertEquals("", AiApiKeyStore.sanitizeConfiguredKey("YOUR_API_KEY_HERE"))
        assertEquals("", AiApiKeyStore.sanitizeConfiguredKey("YOUR_GEMINI_KEY"))
        assertEquals("", AiApiKeyStore.sanitizeConfiguredKey("placeholder"))
        assertEquals("AIzaTest123456789", AiApiKeyStore.sanitizeConfiguredKey("  AIzaTest123456789  "))
        assertEquals("AQ.Ab8RN6TestKey123", AiApiKeyStore.sanitizeConfiguredKey("  AQ.Ab8RN6TestKey123  "))
    }

    @Test
    fun endpointSelectionAndAqVertexFallbackWorkCorrectly() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse",
            GeminiRestProtocol.buildEndpointUrl("gemini-3.5-flash-lite", useVertexExpress = false)
        )
        assertEquals(
            "https://aiplatform.googleapis.com/v1/publishers/google/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse",
            GeminiRestProtocol.buildEndpointUrl("gemini-3.5-flash-lite", useVertexExpress = true)
        )
        assertTrue(GeminiRestProtocol.isAqFormatKey("AQ.Ab8RN6SampleKey"))
        assertFalse(GeminiRestProtocol.isAqFormatKey("AIzaSySampleKey"))
        assertTrue(GeminiRestProtocol.shouldTryVertexExpressFallback("AQ.Ab8RN6SampleKey", 401))
        assertTrue(GeminiRestProtocol.shouldTryVertexExpressFallback("AQ.Ab8RN6SampleKey", 403))
        assertTrue(GeminiRestProtocol.shouldTryVertexExpressFallback("AQ.Ab8RN6SampleKey", 404))
        assertFalse(GeminiRestProtocol.shouldTryVertexExpressFallback("AQ.Ab8RN6SampleKey", 429))
        assertFalse(GeminiRestProtocol.shouldTryVertexExpressFallback("AIzaSySampleKey", 401))

        assertTrue(GeminiRestProtocol.shouldRetryWithoutOptionalFeatures(429, "Quota exceeded", enableWebSearch = true, hasThinkingConfig = true))
        assertFalse(GeminiRestProtocol.shouldRetryWithoutOptionalFeatures(429, "Quota exceeded", enableWebSearch = false, hasThinkingConfig = true))
        assertTrue(GeminiRestProtocol.shouldRetryWithoutOptionalFeatures(400, "thinkingLevel not supported", enableWebSearch = false, hasThinkingConfig = true))
        assertFalse(GeminiRestProtocol.shouldRetryWithoutOptionalFeatures(400, "API key not valid", enableWebSearch = true, hasThinkingConfig = true))
    }
}

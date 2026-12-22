package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.ui.viewmodel.ChatMessage
import com.example.ui.viewmodel.GroundedSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class AiConversationRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class AiConversationSummary(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val messageCount: Int,
    val lastPreview: String,
    val usedWebSearch: Boolean
)

/**
 * Durable per-user local JSON store for AI chat conversations.
 * Uses atomic temp-file replacement so updates or interruptions never corrupt history.
 */
object AiChatHistoryStore {
    private const val TAG = "AiChatHistoryStore"
    private const val MAX_CONVERSATIONS = 30
    private const val MAX_MESSAGES_PER_CONVERSATION = 100

    private fun historyFile(context: Context, userId: String): File {
        val safeId = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return File(context.applicationContext.filesDir, "wku_ai_chat_history_$safeId.json")
    }

    @Synchronized
    fun loadConversations(context: Context, userId: String): List<AiConversationRecord> {
        val file = historyFile(context, userId)
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val title = obj.optString("title").ifBlank { "ውይይት" }
                    val updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                    val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val mo = msgsArr.optJSONObject(j) ?: continue
                            val text = mo.optString("text")
                            if (text.isBlank()) continue
                            val labelsArr = mo.optJSONArray("attachmentLabels") ?: JSONArray()
                            val labels = (0 until labelsArr.length()).mapNotNull {
                                labelsArr.optString(it).takeIf { s -> s.isNotBlank() }
                            }
                            val srcArr = mo.optJSONArray("sources") ?: JSONArray()
                            val sources = buildList {
                                for (k in 0 until srcArr.length()) {
                                    val so = srcArr.optJSONObject(k) ?: continue
                                    val uri = so.optString("uri")
                                    if (uri.isNotBlank()) {
                                        add(
                                            GroundedSource(
                                                title = so.optString("title").ifBlank { "ምንጭ" },
                                                uri = uri,
                                                domain = so.optString("domain")
                                            )
                                        )
                                    }
                                }
                            }
                            add(
                                ChatMessage(
                                    id = mo.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    isUser = mo.optBoolean("isUser", false),
                                    text = text,
                                    attachmentLabels = labels,
                                    sources = sources,
                                    usedWebSearch = mo.optBoolean("usedWebSearch", false),
                                    timestampMs = mo.optLong("timestampMs", updatedAtMs),
                                    isError = mo.optBoolean("isError", false)
                                )
                            )
                        }
                    }
                    if (messages.isNotEmpty()) {
                        add(
                            AiConversationRecord(
                                id = id,
                                title = title,
                                updatedAtMs = updatedAtMs,
                                messages = messages.takeLast(MAX_MESSAGES_PER_CONVERSATION)
                            )
                        )
                    }
                }
            }.sortedByDescending { it.updatedAtMs }
        }.onFailure {
            Log.w(TAG, "Failed to load AI chat history", it)
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveConversations(context: Context, userId: String, conversations: List<AiConversationRecord>) {
        val target = historyFile(context, userId)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            val arr = JSONArray()
            conversations
                .filter { it.messages.isNotEmpty() }
                .sortedByDescending { it.updatedAtMs }
                .take(MAX_CONVERSATIONS)
                .forEach { convo ->
                    val obj = JSONObject()
                    obj.put("id", convo.id)
                    obj.put("title", convo.title)
                    obj.put("updatedAtMs", convo.updatedAtMs)
                    val msgsArr = JSONArray()
                    convo.messages
                        .filter { !it.isError }
                        .takeLast(MAX_MESSAGES_PER_CONVERSATION)
                        .forEach { msg ->
                            val mo = JSONObject()
                            mo.put("id", msg.id)
                            mo.put("isUser", msg.isUser)
                            mo.put("text", msg.text)
                            mo.put("usedWebSearch", msg.usedWebSearch)
                            mo.put("timestampMs", msg.timestampMs)
                            mo.put("isError", false)
                            val labelsArr = JSONArray()
                            msg.attachmentLabels.forEach { labelsArr.put(it) }
                            mo.put("attachmentLabels", labelsArr)
                            val srcArr = JSONArray()
                            msg.sources.forEach { s ->
                                val so = JSONObject()
                                so.put("title", s.title)
                                so.put("uri", s.uri)
                                so.put("domain", s.domain)
                                srcArr.put(so)
                            }
                            mo.put("sources", srcArr)
                            msgsArr.put(mo)
                        }
                    obj.put("messages", msgsArr)
                    arr.put(obj)
                }
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.onFailure {
            Log.w(TAG, "Failed to save AI chat history", it)
            runCatching { if (tmp.exists()) tmp.delete() }
        }
    }

    @Synchronized
    fun clearAll(context: Context, userId: String) {
        runCatching {
            val f = historyFile(context, userId)
            if (f.exists()) f.delete()
        }
    }

    fun toSummary(record: AiConversationRecord): AiConversationSummary {
        val lastMsg = record.messages.lastOrNull()
        val preview = lastMsg?.text
            ?.replace(Regex("[#*`>]"), "")
            ?.replace("\n", " ")
            ?.trim()
            ?.take(72)
            .orEmpty()
        return AiConversationSummary(
            id = record.id,
            title = record.title,
            updatedAtMs = record.updatedAtMs,
            messageCount = record.messages.size,
            lastPreview = preview,
            usedWebSearch = record.messages.any { !it.isUser && it.usedWebSearch }
        )
    }
}

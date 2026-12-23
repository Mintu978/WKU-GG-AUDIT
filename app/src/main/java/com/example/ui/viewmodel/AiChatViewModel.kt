package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiApiKeyStore
import com.example.data.ai.AiChatHistoryStore
import com.example.data.ai.AiConversationRecord
import com.example.data.ai.AiConversationSummary
import com.example.data.ai.AppCheckDiagnostics
import com.example.data.ai.GeminiApiKeyClient
import com.example.data.ai.GeminiRestHttpException
import com.example.data.ai.GeminiRestProtocol
import com.example.data.ai.appCheckRateLimitRemainingSeconds
import com.example.data.ai.canAttemptAppCheckForceRefresh
import com.example.data.ai.clearAppCheckRateLimit
import com.example.data.ai.forceRefreshAppCheckToken
import com.example.data.ai.recordAppCheckRateLimit
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLException

private const val TAG = "AiChatViewModel"
private const val FIRST_CHUNK_FAST_TIMEOUT_MS = 26_000L
private const val FIRST_CHUNK_SMART_TIMEOUT_MS = 24_000L
private const val STREAM_IDLE_TIMEOUT_MS = 20_000L
private const val MAX_TOTAL_STREAM_MS = 60_000L
private const val APP_CHECK_REFRESH_TIMEOUT_MS = 25_000L
private const val STREAM_UI_THROTTLE_MS = 55L
private const val MAX_HISTORY_MESSAGES = 10
private const val MAX_HISTORY_CHARS = 2_500
private const val MAX_MODEL_CACHE_SIZE = 10
private const val MAX_DB_CONTEXT_CHARS = 14_000
private const val MAX_PENDING_ATTACHMENTS = 4
private const val MAX_TOTAL_ATTACHMENT_BYTES = 12L * 1024L * 1024L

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
    "rate-limit",
    "too many requests",
    "deadline exceeded",
    "temporarily"
)

private enum class AiQueryMode {
    MENFESAWI_WEB_SEARCH,
    APP_DATA_ONLY
}

private data class ModelAttemptSpec(
    val modelId: String,
    val thinkingLevel: ThinkingLevel,
    val timeoutMs: Long
)

private class AppCheckRefreshException(
    val isNetworkIssue: Boolean,
    val isRateLimited: Boolean,
    val remainingSeconds: Int = 0,
    cause: Throwable
) : Exception(cause.message, cause)

private val APP_DATA_KEYWORDS = listOf(
    // Amharic app/Gibi Gubae terms
    "ግቢ ጉባኤ", "ወልቂጤ", "ኦዲት", "ኢንስፔክሽን", "በጀት", "ፋይናንስ", "ገቢ", "ወጪ",
    "ደረሰኝ", "ባንክ", "ዳቦ", "ነጋዴ", "ዱቤ", "ተማሪ", "ነዳያን", "ክፍል", "ክፍላት",
    "ጽሕፈት ቤት", "ዕቅድ", "ሪፖርት", "ቃለ ዓዋዲ", "ደንብ", "ኮርስ", "ስልጠና", "ስብሰባ",
    "ንብረት", "ቋሚ", "ልማት", "አባላት", "ቡድን", "ማስታወቂያ", "ርእይ", "ራዕይ",
    "ተልእኮ", "ተልዕኮ", "ዓላማ", "ጠቅላላ ጉባኤ", "ማዕከል", "ስራ አስፈጻሚ", "ሥራ አስፈጻሚ",
    "ዳታቤዝ", "ቅጽ", "ድምር", "ቀሪ", "ተቀማጭ", "ተመላሽ", "ሳምንት", "ወርሃዊ", "ዕለታዊ",
    // English/transliterated terms
    "wku", "wolkite", "gibi", "gubae", "gubai", "audit", "inspection", "budget",
    "finance", "income", "expense", "receipt", "deresegn", "gebi", "wechi", "bank",
    "bread", "dabo", "merchant", "dube", "department", "dept", "plan", "report",
    "bylaw", "course", "training", "meeting", "asset", "roster", "team", "member",
    "notice", "broadcast", "vision", "mission", "objective", "database", "data",
    "app", "form", "total", "balance", "summary", "status", "score", "points", "ga"
)

private val MENFESAWI_KEYWORDS = listOf(
    // Amharic Orthodox spiritual teaching terms
    "መንፈሳዊ", "ትምህርት", "መጽሐፍ ቅዱስ", "ወንጌል", "ኦሪት", "ነቢያት", "ሐዋርያት",
    "ዶግማ", "ቀኖና", "ትውፊት", "ምሥጢር", "ምስጢር", "አዕማደ", "ሥላሴ", "ስላሴ",
    "ሥጋዌ", "ጥምቀት", "ቁርባን", "ትንሣኤ", "ትንሳኤ", "ንስሐ", "ተክሊል", "ቀንዲል",
    "ክህነት", "ጾም", "አጽዋማት", "ዓቢይ ጾም", "ፍልሰታ", "ነነዌ", "በዓል", "በዓላት",
    "ቅዳሴ", "ማኅሌት", "ሰዓታት", "ዝማሬ", "ያሬድ", "ቅዱስ", "ቅድስት", "ድንግል",
    "ማርያም", "እመቤታችን", "መልአክ", "መላእክት", "ሚካኤል", "ገብርኤል", "ጻድቅ", "ጻድቃን",
    "ሰማዕት", "ገድል", "ስንክሳር", "ሃይማኖተ አበው", "ፍትሐ ነገሥት", "ተዋሕዶ", "ኦርቶዶክስ",
    "ቤተ ክርስቲያን", "ክርስቲያን", "ክርስትና", "ጸሎት", "መዝሙር", "ዳዊት", "ስብከት",
    "ኃጢአት", "ምሕረት", "ድኅነት", "ፍቅር", "ትሕትና", "እምነት", "ተስፋ", "ንጽሕና",
    "ሰይጣን", "ገነት", "መንግሥተ ሰማያት", "ፍርድ", "ዕቅበተ እምነት", "መስቀል", "ገዳም",
    "አብነት", "ካህን", "ዲያቆን", "ሊቃውንት", "ኢየሱስ", "ክርስቶስ", "መድኃኔዓለም",
    "መንፈስ ቅዱስ", "እግዚአብሔር", "አምላክ", "ዮሐንስ", "ማቴዎስ", "ማርቆስ", "ሉቃስ",
    "ጳውሎስ", "ጴጥሮስ", "ሄኖክ", "ኩፋሌ", "ሲራክ", "መቃብያን", "ቄርሎስ", "አትናቴዎስ",
    // English/transliterated terms
    "menfesawi", "timirt", "timhirt", "bible", "scripture", "verse", "gospel",
    "eotc", "orthodox", "tewahedo", "dogma", "canon", "sacrament", "trinity",
    "fasting", "feast", "liturgy", "qidase", "prayer", "saint", "mary", "mariam",
    "christ", "jesus", "god", "holy spirit", "synaxarium", "repentance", "salvation",
    "theology", "church", "yared", "psalm", "sermon", "apostle", "prophet", "angel",
    "cross", "monastery", "spiritual", "faith", "creed", "hymn", "mezmur", "epistle"
)

private const val FORMAT_AND_INTERACTION_RULES = """
Response Formatting & Accuracy Rules (ALWAYS follow strictly):
- Start immediately with the direct answer in 1-2 concise sentences; never use filler openers ("Sure!", "Here is...", "እርግጥ ነው...").
- Match the user's language (natural, respectful Amharic when asked in Amharic; clear English when asked in English).
- Use short bold headings for multi-part answers, single-point `- ` bullets for lists, and compact 2-3 column tables (`| col | col |`) when comparing values/departments/dates; use a brief plain paragraph for simple factual questions.
- Preserve exact names, titles, task codes, Ethiopian dates, and Birr amounts from the source data without inventing, renaming, or guessing.
- Never use emojis, decorative icons, excessive bolding, or raw Markdown clutter.
- If requested information is missing from the database, state clearly: "ይህ መረጃ በዳታቤዝ ውስጥ አልተገኘም" (or in English: "This information was not found in the database.").
- End data-backed responses with a single brief source line naming the table/section used.
- Only when there is a clear actionable next step, add 1-2 short follow-up suggestions, each on its own line starting with `>> `.
"""

enum class AiAssistantRole(
    val amharicLabel: String,
    val starterPrompts: List<String>
) {
    ALL_IN_ONE(
        amharicLabel = "ወልቂጤ ግቢ ጉባኤ እና መንፈሳዊ",
        starterPrompts = listOf(
            "የግቢ ጉባኤውን በጀት፣ ገቢ፣ ወጪ እና ቀሪ ሂሳብ ጠቅለል አድርገህ አቅርብልኝ",
            "የጾም ዳቦ ሽያጭ፣ ባንክ የገባ እና ያልተከፈለ ዱቤ ስንት ነው?",
            "አምስቱ አዕማደ ምሥጢር ምንድን ናቸው? በመጽሐፍ ቅዱስ ማስረጃ አብራራልኝ",
            "የ10ሩ ክፍላት አፈጻጸምና ዋና ዋና የኢንስፔክሽን ግኝቶችን አሳየኝ"
        )
    ),
    EOTC_THEOLOGY(
        amharicLabel = "መንፈሳዊ ትምህርት (ኢንተርኔት)",
        starterPrompts = listOf(
            "አምስቱ አዕማደ ምሥጢር ምንድን ናቸው? በመጽሐፍ ቅዱስ ማስረጃ አብራራልኝ",
            "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን ፯ቱ አጽዋማት እና ትርጉማቸው ምንድን ነው?",
            "ሰባቱ ምሥጢራተ ቤተ ክርስቲያን እና በክርስቲያን ሕይወት ያላቸው ጥቅም ምንድን ነው?"
        )
    ),
    AUDIT_ADVISOR(
        amharicLabel = "ኦዲትና ኢንስፔክሽን (ዳታቤዝ)",
        starterPrompts = listOf(
            "የ10ሩ ክፍላት ወቅታዊ የኦዲትና የዕቅድ አፈጻጸም ጠቅለል አድርገህ አሳየኝ",
            "ከፍተኛ ስጋት ያላቸው እና ያልተፈቱ የኢንስፔክሽን ግኝቶች ምንድን ናቸው?",
            "የኮርስ እና የስልጠና ሪፖርቶችን ማጠቃለያ አቅርብልኝ"
        )
    ),
    FINANCE_ANALYST(
        amharicLabel = "ፋይናንስና ጾም ዳቦ (ዳታቤዝ)",
        starterPrompts = listOf(
            "የጠቅላላ ጉባኤ የጸደቀ በጀት፣ የወጣ ወጪ እና ቀሪ ሂሳብ ስንት ነው?",
            "ያልታቀዱ ወጪዎች (Unplanned) እና የቅርብ ጊዜ ደረሰኞችን አሳየኝ",
            "የጾም ዳቦ የዕለታዊ ሪፖርት እና የነጋዴ ዱቤ ዝርዝር ጠቅለል አድርግልኝ"
        )
    )
}

enum class AiModelOption(
    val modelId: String,
    val displayLabel: String
) {
    SMART("gemini-4-hydrogen", "ብልህ ሞዴል"),
    FAST("gemini-3.5-flash-lite", "ፈጣን ሞዴል")
}

enum class ChatWorkspaceMode(val label: String) {
    CHAT("ውይይት"),
    TASK("ተግባር")
}

data class AiAttachment(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val bitmap: Bitmap? = null,
    val bytes: ByteArray? = null,
    val sizeBytes: Long = 0L
) {
    val readableSize: String
        get() = when {
            sizeBytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f ሜ.ባ", sizeBytes / (1024.0 * 1024.0))
            sizeBytes >= 1024L -> "${(sizeBytes / 1024L).coerceAtLeast(1L)} ኪ.ባ"
            sizeBytes > 0L -> "$sizeBytes ባይት"
            else -> if (isImage) "ፎቶ" else "ፋይል"
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiAttachment) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class GroundedSource(
    val title: String,
    val uri: String,
    val domain: String
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val attachmentLabels: List<String> = emptyList(),
    val sources: List<GroundedSource> = emptyList(),
    val usedWebSearch: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

sealed interface ChatStreamState {
    data object Idle : ChatStreamState
    data object Loading : ChatStreamState
    data class Streaming(val partialText: String) : ChatStreamState
    data class Error(
        val message: String,
        val failedPrompt: String,
        val failedAttachments: List<AiAttachment> = emptyList(),
        val showApiKeyAction: Boolean = false
    ) : ChatStreamState
}

data class AiChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val activeConversationId: String? = null,
    val conversations: List<AiConversationSummary> = emptyList(),
    val selectedRole: AiAssistantRole = AiAssistantRole.ALL_IN_ONE,
    val selectedModel: AiModelOption = AiModelOption.FAST,
    val workspaceMode: ChatWorkspaceMode = ChatWorkspaceMode.CHAT,
    val pendingAttachments: List<AiAttachment> = emptyList(),
    val streamState: ChatStreamState = ChatStreamState.Idle,
    val hasUserApiKey: Boolean = false,
    val preferUserApiKey: Boolean = false,
    val maskedUserApiKey: String = ""
)

class AiChatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AiChatUiState())
    val uiState: StateFlow<AiChatUiState> = _uiState.asStateFlow()

    private val modelCache = LinkedHashMap<String, GenerativeModel>(MAX_MODEL_CACHE_SIZE, 0.75f, true)
    private var activeJob: Job? = null

    private var appContext: Context? = null
    private var activeUserId: String = ""
    private var allSavedConversations: List<AiConversationRecord> = emptyList()

    fun attachHistoryStore(context: Context, userId: String) {
        val ctx = context.applicationContext
        val safeUid = userId.ifBlank { "default" }
        val savedKey = AiApiKeyStore.getApiKey(ctx)
        val preferKey = AiApiKeyStore.isPreferApiKey(ctx)
        _uiState.update { state ->
            state.copy(
                hasUserApiKey = savedKey.isNotBlank(),
                preferUserApiKey = preferKey && savedKey.isNotBlank(),
                maskedUserApiKey = AiApiKeyStore.maskApiKey(savedKey)
            )
        }
        if (appContext != null && activeUserId == safeUid) return
        appContext = ctx
        activeUserId = safeUid
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                AiChatHistoryStore.loadConversations(ctx, safeUid)
            }
            allSavedConversations = loaded
            _uiState.update { state ->
                state.copy(
                    conversations = loaded.map { AiChatHistoryStore.toSummary(it) }
                )
            }
        }
    }

    fun getCurrentUserApiKey(): String {
        val ctx = appContext ?: return ""
        return AiApiKeyStore.getApiKey(ctx)
    }

    fun saveUserApiKey(context: Context, apiKey: String, preferApiKey: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        val trimmed = apiKey.trim()
        AiApiKeyStore.saveSettings(ctx, trimmed, preferApiKey)
        if (trimmed.isNotBlank()) {
            clearAppCheckRateLimit()
        }
        _uiState.update { state ->
            state.copy(
                hasUserApiKey = trimmed.isNotBlank(),
                preferUserApiKey = preferApiKey && trimmed.isNotBlank(),
                maskedUserApiKey = AiApiKeyStore.maskApiKey(trimmed)
            )
        }
    }

    fun clearUserApiKey(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        AiApiKeyStore.clearApiKey(ctx)
        _uiState.update { state ->
            state.copy(
                hasUserApiKey = false,
                preferUserApiKey = false,
                maskedUserApiKey = ""
            )
        }
    }

    fun verifyUserApiKey(apiKey: String, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            onResult(GeminiApiKeyClient.verifyApiKey(apiKey))
        }
    }

    fun selectWorkspaceMode(mode: ChatWorkspaceMode) {
        if (_uiState.value.workspaceMode == mode) return
        val nextRole = when (mode) {
            ChatWorkspaceMode.CHAT ->
                if (_uiState.value.selectedRole == AiAssistantRole.AUDIT_ADVISOR ||
                    _uiState.value.selectedRole == AiAssistantRole.FINANCE_ANALYST
                ) {
                    AiAssistantRole.ALL_IN_ONE
                } else {
                    _uiState.value.selectedRole
                }
            ChatWorkspaceMode.TASK ->
                if (_uiState.value.selectedRole == AiAssistantRole.AUDIT_ADVISOR ||
                    _uiState.value.selectedRole == AiAssistantRole.FINANCE_ANALYST
                ) {
                    _uiState.value.selectedRole
                } else {
                    AiAssistantRole.AUDIT_ADVISOR
                }
        }
        _uiState.update { it.copy(workspaceMode = mode, selectedRole = nextRole) }
    }

    private fun persistCurrentConversation() {
        val ctx = appContext ?: return
        val uid = activeUserId.ifBlank { "default" }
        val state = _uiState.value
        val validMessages = state.messages.filter { !it.isError && it.text.isNotBlank() }
        if (validMessages.isEmpty()) return

        val convoId = state.activeConversationId ?: UUID.randomUUID().toString()
        val firstUserText = validMessages.firstOrNull { it.isUser }?.text.orEmpty()
        val title = firstUserText
            .replace("\n", " ")
            .trim()
            .take(46)
            .ifBlank { "ውይይት" }

        val updatedRecord = AiConversationRecord(
            id = convoId,
            title = title,
            updatedAtMs = System.currentTimeMillis(),
            messages = validMessages
        )
        val merged = (listOf(updatedRecord) + allSavedConversations.filterNot { it.id == convoId })
            .sortedByDescending { it.updatedAtMs }
            .take(30)
        allSavedConversations = merged
        _uiState.update {
            it.copy(
                activeConversationId = convoId,
                conversations = merged.map { rec -> AiChatHistoryStore.toSummary(rec) }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            AiChatHistoryStore.saveConversations(ctx, uid, merged)
        }
    }

    fun startNewConversation() {
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                activeConversationId = null,
                messages = emptyList(),
                pendingAttachments = emptyList(),
                streamState = ChatStreamState.Idle
            )
        }
    }

    fun loadConversation(conversationId: String) {
        val target = allSavedConversations.firstOrNull { it.id == conversationId } ?: return
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                activeConversationId = target.id,
                messages = target.messages,
                pendingAttachments = emptyList(),
                streamState = ChatStreamState.Idle
            )
        }
    }

    fun deleteConversation(conversationId: String) {
        val ctx = appContext
        val uid = activeUserId.ifBlank { "default" }
        val updated = allSavedConversations.filterNot { it.id == conversationId }
        allSavedConversations = updated
        _uiState.update { state ->
            val deletingActive = state.activeConversationId == conversationId
            state.copy(
                activeConversationId = if (deletingActive) null else state.activeConversationId,
                messages = if (deletingActive) emptyList() else state.messages,
                conversations = updated.map { AiChatHistoryStore.toSummary(it) },
                streamState = if (deletingActive) ChatStreamState.Idle else state.streamState
            )
        }
        if (ctx != null) {
            viewModelScope.launch(Dispatchers.IO) {
                AiChatHistoryStore.saveConversations(ctx, uid, updated)
            }
        }
    }

    fun clearAllHistory() {
        activeJob?.cancel()
        val ctx = appContext
        val uid = activeUserId.ifBlank { "default" }
        allSavedConversations = emptyList()
        _uiState.update {
            it.copy(
                activeConversationId = null,
                messages = emptyList(),
                conversations = emptyList(),
                pendingAttachments = emptyList(),
                streamState = ChatStreamState.Idle
            )
        }
        if (ctx != null) {
            viewModelScope.launch(Dispatchers.IO) {
                AiChatHistoryStore.clearAll(ctx, uid)
            }
        }
    }

    private fun classifyQueryMode(prompt: String, role: AiAssistantRole): AiQueryMode {
        val normalized = prompt.lowercase(Locale.US)
        val appHits = APP_DATA_KEYWORDS.count { kw -> kw.lowercase(Locale.US) in normalized }
        val spiritualHits = MENFESAWI_KEYWORDS.count { kw -> kw.lowercase(Locale.US) in normalized }

        return when {
            role == AiAssistantRole.AUDIT_ADVISOR || role == AiAssistantRole.FINANCE_ANALYST ->
                if (spiritualHits >= 2 && appHits == 0) AiQueryMode.MENFESAWI_WEB_SEARCH else AiQueryMode.APP_DATA_ONLY
            role == AiAssistantRole.EOTC_THEOLOGY ->
                if (appHits >= 1 && spiritualHits == 0) AiQueryMode.APP_DATA_ONLY else AiQueryMode.MENFESAWI_WEB_SEARCH
            appHits > 0 && appHits >= spiritualHits -> AiQueryMode.APP_DATA_ONLY
            spiritualHits > 0 -> AiQueryMode.MENFESAWI_WEB_SEARCH
            else -> AiQueryMode.APP_DATA_ONLY
        }
    }

    private fun buildSystemInstruction(
        mode: AiQueryMode,
        portalContextSummary: String
    ): String = when (mode) {
        AiQueryMode.MENFESAWI_WEB_SEARCH -> """
            You are the official **Wolkite University Gibi Gubae** (የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ) AI Assistant dedicated here to **Menfesawi Timirt (መንፈሳዊ ትምህርት — Ethiopian Orthodox Tewahedo Church teachings)**.

            STRICT POLICY:
            1. Use **Google Web Search grounding** to verify and cite trustworthy Ethiopian Orthodox Tewahedo Church sources (such as EOTC Patriarchate, Mahibere Kidusan / eotcmk.org, the 81-book Bible, Haymanote Abew, Synaxarium, Fetha Negest, St. Yared, and recognized EOTC teachings).
            2. Ground answers faithfully in Dogma (ዶግማ), Canon (ቀኖና), Tradition (ትውፊት), Five Pillars of Mystery (አምስቱ አዕማደ ምሥጢር), Seven Sacraments, Fasting & Feasts, Liturgy (ቅዳሴ), and Orthodox spiritual life.
            3. If the user asks something completely unrelated to Ethiopian Orthodox spiritual teachings or Wolkite University Gibi Gubae, politely decline in Amharic:
               "ይቅርታ፤ ይህ ረዳት ለወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ጉዳዮች እና ለኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን መንፈሳዊ ትምህርቶች ብቻ የተዘጋጀ ነው።"
            4. Never invent citations; remind users seeking personal pastoral counsel to consult their father of confession (የንስሐ አባት).
            $FORMAT_AND_INTERACTION_RULES
        """.trimIndent()

        AiQueryMode.APP_DATA_ONLY -> buildString {
            appendLine(
                """
                You are the official **Wolkite University Gibi Gubae** (የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ) AI Assistant with FULL read access to the app's live database below.

                STRICT POLICY:
                1. Answer strictly using the **app database snapshot provided below** (and any user-attached photos/files). Do NOT use outside web knowledge or invent figures, names, dates, or records that are not present in the app database.
                2. If a requested record is not yet recorded in the database below, clearly state in Amharic that it is not found in the current database and show what related data IS recorded.
                3. If the user asks about a topic completely unrelated to Wolkite University Gibi Gubae (and not about Menfesawi Timirt), politely decline in Amharic:
                   "ይቅርታ፤ ይህ ረዳት ለወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ መረጃዎች እና ለመንፈሳዊ ትምህርቶች ብቻ የተዘጋጀ ነው። እባክዎ ከግቢ ጉባኤው ዳታቤዝ ወይም ከመንፈሳዊ ትምህርት ጋር የተያያዘ ጥያቄ ይጠይቁ።"
                4. When summarizing budgets, Fasting Bread (የጾም ዳቦ), departments, inspections, courses, trainings, assets, team rosters, or bylaws, cite exact numbers from the database cleanly.
                $FORMAT_AND_INTERACTION_RULES
                """.trimIndent()
            )
            appendLine("\n=== LIVE WKU GIBI GUBAE DATABASE SNAPSHOT ===")
            if (portalContextSummary.isBlank()) {
                appendLine("(Database snapshot is currently empty or still syncing.)")
            } else {
                append(portalContextSummary.take(MAX_DB_CONTEXT_CHARS))
            }
        }
    }

    private fun getOrCreateModel(
        modelId: String,
        thinkingLevel: ThinkingLevel,
        mode: AiQueryMode,
        enableWebSearch: Boolean,
        portalContextSummary: String
    ): GenerativeModel {
        val safeContext = if (mode == AiQueryMode.APP_DATA_ONLY) portalContextSummary else ""
        val cacheKey = "$modelId|$thinkingLevel|${mode.name}|web=$enableWebSearch|${safeContext.length}|${safeContext.hashCode()}"
        modelCache[cacheKey]?.let { return it }
        val instruction = buildSystemInstruction(mode, safeContext)
        val created = Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            tools = if (enableWebSearch) listOf(Tool.googleSearch()) else null,
            systemInstruction = content { text(instruction) }
        )
        if (modelCache.size >= MAX_MODEL_CACHE_SIZE) {
            val eldestKey = modelCache.entries.firstOrNull()?.key
            if (eldestKey != null) modelCache.remove(eldestKey)
        }
        modelCache[cacheKey] = created
        return created
    }

    private fun isNetworkOfflineError(e: Throwable): Boolean {
        val chain = generateSequence(e) { it.cause }.take(6).toList()
        if (chain.any {
                it is UnknownHostException ||
                    it is ConnectException ||
                    it is NoRouteToHostException
            }
        ) {
            return true
        }
        val msg = chain.joinToString(" ") { it.message.orEmpty() }.lowercase(Locale.US)
        return "unable to resolve host" in msg ||
            "no address associated" in msg ||
            "network is unreachable" in msg ||
            "failed to connect" in msg ||
            "connection refused" in msg ||
            ("internet" in msg && "no " in msg)
    }

    private fun isTransientNetworkDrop(e: Throwable): Boolean {
        val chain = generateSequence(e) { it.cause }.take(6).toList()
        if (chain.any { it is SocketTimeoutException || it is SSLException || it is IOException }) {
            return !isNetworkOfflineError(e)
        }
        val msg = chain.joinToString(" ") { it.message.orEmpty() }.lowercase(Locale.US)
        return "connection reset" in msg ||
            "broken pipe" in msg ||
            "software caused connection abort" in msg ||
            "unexpected end of stream" in msg ||
            "eof" in msg ||
            "socket timeout" in msg
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (isNetworkOfflineError(e)) return false
        val message = e.message.orEmpty().lowercase(Locale.US)
        if (isAppCheckTokenError(e) || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message } ||
            isTransientNetworkDrop(e)
    }

    private fun isLikelyGroundingToolError(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return "google_search" in msg ||
            "googlesearch" in msg ||
            "grounding" in msg ||
            "search tool" in msg ||
            "billing" in msg
    }

    private fun isAppCheckTokenError(e: Throwable): Boolean =
        AppCheckDiagnostics.isAppCheckTokenError(e)

    private fun isAppCheckRateLimited(e: Throwable): Boolean =
        AppCheckDiagnostics.isAppCheckRateLimited(e)

    private fun buildCompactAlternatingHistory(priorMessages: List<ChatMessage>): List<Content> {
        val trimmed = priorMessages
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
        if (trimmed.isEmpty()) return emptyList()
        val fromFirstUser = trimmed.dropWhile { !it.isUser }
        if (fromFirstUser.isEmpty()) return emptyList()
        val merged = mutableListOf<Pair<Boolean, String>>()
        for (msg in fromFirstUser) {
            val safeText = msg.text.trim().take(MAX_HISTORY_CHARS)
            if (merged.isNotEmpty() && merged.last().first == msg.isUser) {
                val prev = merged.removeAt(merged.lastIndex)
                merged.add(msg.isUser to (prev.second + "\n" + safeText).takeLast(MAX_HISTORY_CHARS))
            } else {
                merged.add(msg.isUser to safeText)
            }
        }
        while (merged.isNotEmpty() && merged.last().first) {
            merged.removeAt(merged.lastIndex)
        }
        return merged.map { (isUser, body) ->
            content(role = if (isUser) "user" else "model") {
                text(body)
            }
        }
    }

    fun selectRole(role: AiAssistantRole) {
        if (_uiState.value.selectedRole == role) return
        activeJob?.cancel()
        val mappedMode = when (role) {
            AiAssistantRole.AUDIT_ADVISOR, AiAssistantRole.FINANCE_ANALYST -> ChatWorkspaceMode.TASK
            AiAssistantRole.ALL_IN_ONE, AiAssistantRole.EOTC_THEOLOGY -> ChatWorkspaceMode.CHAT
        }
        _uiState.update {
            it.copy(
                selectedRole = role,
                workspaceMode = mappedMode,
                streamState = ChatStreamState.Idle
            )
        }
    }

    fun selectModel(modelOption: AiModelOption) {
        if (_uiState.value.selectedModel == modelOption) return
        _uiState.update { it.copy(selectedModel = modelOption) }
    }

    fun addAttachment(attachment: AiAttachment): String? {
        val current = _uiState.value.pendingAttachments
        if (current.size >= MAX_PENDING_ATTACHMENTS) {
            return "ከ$MAX_PENDING_ATTACHMENTS በላይ ፋይሎችን በአንድ ጊዜ ማያያዝ አይቻልም።"
        }
        val projectedBytes = current.sumOf { it.sizeBytes } + attachment.sizeBytes
        if (projectedBytes > MAX_TOTAL_ATTACHMENT_BYTES) {
            return "ጠቅላላ የፋይሎች መጠን ከ12 ሜ.ባ በላይ መሆን የለበትም።"
        }
        _uiState.update { it.copy(pendingAttachments = it.pendingAttachments + attachment) }
        return null
    }

    fun removeAttachment(id: String) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.id == id })
        }
    }

    fun clearConversation() {
        startNewConversation()
    }

    fun dismissError() {
        _uiState.update {
            if (it.streamState is ChatStreamState.Error) {
                it.copy(streamState = ChatStreamState.Idle)
            } else {
                it
            }
        }
    }

    fun sendMessage(
        rawPrompt: String,
        portalContextSummary: String,
        explicitAttachments: List<AiAttachment>? = null
    ) {
        val currentSnapshot = _uiState.value
        val attachmentsToSend = explicitAttachments ?: currentSnapshot.pendingAttachments
        val prompt = rawPrompt.trim()
        if (prompt.isBlank() && attachmentsToSend.isEmpty()) return
        if (currentSnapshot.streamState is ChatStreamState.Loading ||
            currentSnapshot.streamState is ChatStreamState.Streaming
        ) {
            return
        }

        val effectivePrompt = prompt.ifBlank {
            "እባክህ የተያያዘውን ፎቶ ወይም ፋይል በዝርዝር ተንትነህ አብራራልኝ።"
        }

        // Strict routing rule:
        // - Menfesawi Timirt ONLY -> Google Web Search enabled
        // - Wolkite University Gibi Gubae / App Data -> App database ONLY (NO web search)
        val queryMode = classifyQueryMode(effectivePrompt, currentSnapshot.selectedRole)
        val shouldUseWebSearch = queryMode == AiQueryMode.MENFESAWI_WEB_SEARCH

        val priorMessages = currentSnapshot.messages.filter { !it.isError }
        val userMessage = ChatMessage(
            isUser = true,
            text = effectivePrompt,
            attachmentLabels = attachmentsToSend.map { "${it.displayName} (${it.readableSize})" }
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                pendingAttachments = if (explicitAttachments == null) emptyList() else it.pendingAttachments,
                streamState = ChatStreamState.Loading
            )
        }
        persistCurrentConversation()

        activeJob = viewModelScope.launch {
            try {
                val history = buildCompactAlternatingHistory(priorMessages)
                val userContent = buildMultimodalUserContent(effectivePrompt, attachmentsToSend)

                data class StreamResult(
                    val replyText: String,
                    val sources: List<GroundedSource>,
                    val usedSearch: Boolean
                )

                suspend fun streamAttempt(
                    spec: ModelAttemptSpec,
                    enableWebSearch: Boolean
                ): StreamResult {
                    _uiState.update { it.copy(streamState = ChatStreamState.Loading) }
                    val model = getOrCreateModel(
                        modelId = spec.modelId,
                        thinkingLevel = spec.thinkingLevel,
                        mode = queryMode,
                        enableWebSearch = enableWebSearch,
                        portalContextSummary = if (queryMode == AiQueryMode.APP_DATA_ONLY) portalContextSummary else ""
                    )
                    val chat = model.startChat(history = history)
                    val buffer = StringBuilder()
                    val collectedSources = LinkedHashMap<String, GroundedSource>()
                    var searchTriggered = false
                    var lastChunkEpochMs = System.currentTimeMillis()
                    var lastUiEmitEpochMs = 0L
                    val startedEpochMs = lastChunkEpochMs

                    try {
                        withTimeout(MAX_TOTAL_STREAM_MS) {
                            chat.sendMessageStream(userContent).collect { chunk ->
                                val nowMs = System.currentTimeMillis()
                                val chunkText = chunk.text.orEmpty()
                                if (chunkText.isNotEmpty()) {
                                    buffer.append(chunkText)
                                    lastChunkEpochMs = nowMs
                                    if (nowMs - lastUiEmitEpochMs >= STREAM_UI_THROTTLE_MS) {
                                        lastUiEmitEpochMs = nowMs
                                        _uiState.update { state ->
                                            state.copy(
                                                streamState = ChatStreamState.Streaming(buffer.toString())
                                            )
                                        }
                                    }
                                } else if (buffer.isEmpty() && nowMs - startedEpochMs > spec.timeoutMs) {
                                    throw SocketTimeoutException("Timed out waiting for first AI response byte")
                                } else if (buffer.isNotEmpty() && nowMs - lastChunkEpochMs > STREAM_IDLE_TIMEOUT_MS) {
                                    throw SocketTimeoutException("AI stream stalled")
                                }
                                val grounding = chunk.candidates.firstOrNull()?.groundingMetadata
                                if (grounding != null) {
                                    if (grounding.webSearchQueries.isNotEmpty()) {
                                        searchTriggered = true
                                    }
                                    grounding.groundingChunks.forEach { gc ->
                                        val web = gc.web
                                        val uri = web?.uri.orEmpty()
                                        if (uri.startsWith("http://") || uri.startsWith("https://")) {
                                            searchTriggered = true
                                            collectedSources.putIfAbsent(
                                                uri,
                                                GroundedSource(
                                                    title = web?.title?.takeIf { it.isNotBlank() }
                                                        ?: web?.domain?.takeIf { it.isNotBlank() }
                                                        ?: "የድረ-ገጽ ምንጭ",
                                                    uri = uri,
                                                    domain = web?.domain.orEmpty()
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        if (buffer.length >= 40) {
                            Log.w(TAG, "Stream timed out after ${buffer.length} chars; returning partial response")
                        } else {
                            throw e
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (buffer.length >= 40 && (isTransientNetworkDrop(e) || e is RequestTimeoutException)) {
                            Log.w(TAG, "Stream interrupted after ${buffer.length} chars; returning partial response", e)
                        } else {
                            throw e
                        }
                    }

                    val finalText = buffer.toString().trim()
                    if (finalText.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(streamState = ChatStreamState.Streaming(finalText))
                        }
                    }
                    return StreamResult(
                        replyText = finalText,
                        sources = collectedSources.values.toList(),
                        usedSearch = searchTriggered
                    )
                }

                suspend fun attemptModel(spec: ModelAttemptSpec, allowWebSearch: Boolean): StreamResult {
                    return if (allowWebSearch) {
                        try {
                            streamAttempt(spec, enableWebSearch = true)
                        } catch (e: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            Log.w(TAG, "Search-grounded attempt timed out on ${spec.modelId}; retrying without search", e)
                            streamAttempt(spec, enableWebSearch = false)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (isNetworkOfflineError(e)) throw e
                            if (isLikelyGroundingToolError(e) || isTransientAiFailure(e)) {
                                Log.w(TAG, "Web search failed on ${spec.modelId}; retrying without search tool", e)
                                streamAttempt(spec, enableWebSearch = false)
                            } else {
                                throw e
                            }
                        }
                    } else {
                        streamAttempt(spec, enableWebSearch = false)
                    }
                }

                val attemptChain: List<ModelAttemptSpec> = when (currentSnapshot.selectedModel) {
                    AiModelOption.FAST -> listOf(
                        ModelAttemptSpec("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FIRST_CHUNK_FAST_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-4-hydrogen", ThinkingLevel.LOW, FIRST_CHUNK_SMART_TIMEOUT_MS)
                    )
                    AiModelOption.SMART -> listOf(
                        ModelAttemptSpec("gemini-4-hydrogen", ThinkingLevel.LOW, FIRST_CHUNK_SMART_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FIRST_CHUNK_FAST_TIMEOUT_MS)
                    )
                }

                suspend fun executeWithModelFailover(): StreamResult {
                    var lastError: Exception? = null
                    for ((index, spec) in attemptChain.withIndex()) {
                        val isLast = index == attemptChain.lastIndex
                        try {
                            return attemptModel(spec, allowWebSearch = shouldUseWebSearch && index == 0)
                        } catch (e: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            lastError = e
                            if (isLast) throw e
                            Log.w(TAG, "Model ${spec.modelId} timed out; failing over to next model", e)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastError = e
                            if (isLast || isNetworkOfflineError(e) || !isTransientAiFailure(e)) throw e
                            Log.w(TAG, "Model ${spec.modelId} hit transient/quota error; failing over to next model", e)
                        }
                    }
                    throw lastError ?: IllegalStateException("ምላሽ ማግኘት አልተቻለም።")
                }

                val userApiKey = appContext?.let { AiApiKeyStore.getApiKey(it) }.orEmpty()
                val preferUserKey = appContext?.let { AiApiKeyStore.isPreferApiKey(it) } == true && userApiKey.isNotBlank()

                suspend fun executeViaUserApiKey(): StreamResult {
                    val restModels: List<Pair<String, String>> = when (currentSnapshot.selectedModel) {
                        AiModelOption.FAST -> listOf(
                            "gemini-3.5-flash-lite" to "MINIMAL",
                            "gemini-3.8-flash" to "LOW"
                        )
                        AiModelOption.SMART -> listOf(
                            "gemini-4-hydrogen" to "LOW",
                            "gemini-3.8-flash" to "LOW",
                            "gemini-3.5-flash-lite" to "MINIMAL"
                        )
                    }
                    val systemInstruction = buildSystemInstruction(
                        mode = queryMode,
                        portalContextSummary = if (queryMode == AiQueryMode.APP_DATA_ONLY) portalContextSummary else ""
                    )
                    var lastErr: Exception? = null
                    for ((index, pair) in restModels.withIndex()) {
                        val (modelId, thinkingName) = pair
                        val isLast = index == restModels.lastIndex
                        try {
                            _uiState.update { it.copy(streamState = ChatStreamState.Loading) }
                            val restResult = GeminiApiKeyClient.streamGenerateContent(
                                apiKey = userApiKey,
                                modelId = modelId,
                                systemInstruction = systemInstruction,
                                priorMessages = priorMessages.takeLast(MAX_HISTORY_MESSAGES),
                                prompt = effectivePrompt,
                                attachments = attachmentsToSend,
                                enableWebSearch = shouldUseWebSearch && index == 0,
                                thinkingLevelName = thinkingName,
                                onPartialText = { partial ->
                                    _uiState.update { state ->
                                        state.copy(streamState = ChatStreamState.Streaming(partial))
                                    }
                                }
                            )
                            return StreamResult(
                                replyText = restResult.replyText,
                                sources = restResult.sources,
                                usedSearch = restResult.usedSearch
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: GeminiRestHttpException) {
                            lastErr = e
                            if (GeminiRestProtocol.isBadApiKeyFailure(e.statusCode, e.message) ||
                                isLast ||
                                !GeminiRestProtocol.isRetryableRestFailure(e.statusCode)
                            ) {
                                throw e
                            }
                            Log.w(TAG, "User API key call failed on $modelId (${e.statusCode}); trying next model")
                        } catch (e: Exception) {
                            lastErr = e
                            if (isLast || isNetworkOfflineError(e)) throw e
                            Log.w(TAG, "User API key call failed on $modelId; trying next model", e)
                        }
                    }
                    throw lastErr ?: IllegalStateException("ምላሽ ማግኘት አልተቻለም።")
                }

                val result = if (preferUserKey) {
                    executeViaUserApiKey()
                } else {
                    try {
                        // Respect active App Check backoff cooldown before hitting Firebase again so
                        // repeated user taps never extend Firebase's "Too many attempts." lockout.
                        val activeCooldownSec = appCheckRateLimitRemainingSeconds()
                        if (activeCooldownSec > 0) {
                            throw AppCheckRefreshException(
                                isNetworkIssue = false,
                                isRateLimited = true,
                                remainingSeconds = activeCooldownSec,
                                cause = IllegalStateException("App Check cooldown active (${activeCooldownSec}s)")
                            )
                        }

                        // Let Firebase AI Logic fetch/reuse the cached App Check token natively instead of
                        // making a duplicate manual pre-flight call that amplifies attestation throttling.
                        try {
                            executeWithModelFailover()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (!isNetworkOfflineError(e) && isAppCheckTokenError(e)) {
                                if (isAppCheckRateLimited(e)) {
                                    recordAppCheckRateLimit()
                                    val waitSec = appCheckRateLimitRemainingSeconds()
                                    Log.w(TAG, "App Check attestation is rate-limited (${waitSec}s cooldown); skipping forced refresh", e)
                                    throw AppCheckRefreshException(
                                        isNetworkIssue = false,
                                        isRateLimited = true,
                                        remainingSeconds = waitSec,
                                        cause = e
                                    )
                                }
                                if (!canAttemptAppCheckForceRefresh()) {
                                    Log.w(TAG, "App Check token rejected; skipping forced refresh due to active cooldown", e)
                                    throw e
                                }
                                Log.w(TAG, "App Check token rejected (code=${AppCheckDiagnostics.diagnosticCode(e)}); forcing single token refresh", e)
                                val refreshResult = try {
                                    withTimeout(APP_CHECK_REFRESH_TIMEOUT_MS) { forceRefreshAppCheckToken() }
                                } catch (t: TimeoutCancellationException) {
                                    currentCoroutineContext().ensureActive()
                                    Result.failure(t)
                                }
                                if (refreshResult.isSuccess) {
                                    modelCache.clear()
                                    executeWithModelFailover()
                                } else {
                                    val refreshErr = refreshResult.exceptionOrNull() ?: e
                                    when {
                                        isNetworkOfflineError(refreshErr) -> throw refreshErr
                                        isAppCheckRateLimited(refreshErr) -> {
                                            recordAppCheckRateLimit()
                                            throw AppCheckRefreshException(
                                                isNetworkIssue = false,
                                                isRateLimited = true,
                                                remainingSeconds = appCheckRateLimitRemainingSeconds(),
                                                cause = refreshErr
                                            )
                                        }
                                        refreshErr is TimeoutCancellationException || isTransientNetworkDrop(refreshErr) ->
                                            throw AppCheckRefreshException(
                                                isNetworkIssue = true,
                                                isRateLimited = false,
                                                cause = refreshErr
                                            )
                                        else -> throw e
                                    }
                                }
                            } else {
                                throw e
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val isAppCheckFailure = (e is AppCheckRefreshException && !e.isNetworkIssue) ||
                            (!isNetworkOfflineError(e) && isAppCheckTokenError(e))
                        if (isAppCheckFailure && userApiKey.isNotBlank()) {
                            Log.w(TAG, "App Check failed; automatically falling back to user-configured Gemini API key")
                            executeViaUserApiKey()
                        } else {
                            throw e
                        }
                    }
                }

                if (result.replyText.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages + ChatMessage(
                                isUser = false,
                                text = result.replyText,
                                sources = result.sources,
                                usedWebSearch = shouldUseWebSearch && result.usedSearch
                            ),
                            streamState = ChatStreamState.Idle
                        )
                    }
                    persistCurrentConversation()
                } else {
                    _uiState.update { state ->
                        state.copy(
                            streamState = ChatStreamState.Error(
                                message = "ረዳቱ ባዶ ምላሽ መልሷል። እባክዎ እንደገና ይሞክሩ።",
                                failedPrompt = effectivePrompt,
                                failedAttachments = attachmentsToSend
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini chat response timed out", e)
                _uiState.update { state ->
                    state.copy(
                        streamState = ChatStreamState.Error(
                            message = "ምላሽ ለመስጠት ጊዜው አልፏል። የኢንተርኔት ግንኙነትዎ ዝቅተኛ ስለሆነ «እንደገና ሞክር» ይጫኑ።",
                            failedPrompt = effectivePrompt,
                            failedAttachments = attachmentsToSend
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val diagnosticCode = AppCheckDiagnostics.diagnosticCode(e)
                Log.e(TAG, "AI chat request failed (code=$diagnosticCode)", e)
                val lowerMsg = AppCheckDiagnostics.causeMessagesLower(e)
                val isBadUserKey = e is GeminiRestHttpException &&
                    GeminiRestProtocol.isBadApiKeyFailure(e.statusCode, e.message)
                val offerApiKeyAction = isBadUserKey ||
                    (e is AppCheckRefreshException && e.isRateLimited) ||
                    (!isNetworkOfflineError(e) && isAppCheckTokenError(e))
                val friendlyMessage = when {
                    isBadUserKey ->
                        "ያስገቡት የ Gemini API ቁልፍ ትክክል አይደለም ወይም ፈቃድ የለውም። እባክዎ ቁልፉን ያረጋግጡ። [KEY-${(e as GeminiRestHttpException).statusCode}]"
                    e is GeminiRestHttpException && e.statusCode == 429 ->
                        "የ API ቁልፍዎ የጊዜያዊ አጠቃቀም ገደብ ተሞልቷል። እባክዎ ጥቂት ሰከንዶች ቆይተው «እንደገና ሞክር» ይጫኑ። [KEY-429]"
                    e is AppCheckRefreshException && e.isRateLimited -> {
                        val waitText = if (e.remainingSeconds > 0) "${e.remainingSeconds} ሰከንዶች" else "1 ደቂቃ"
                        "የደህንነት ማረጋገጫ ጥያቄ በብዛት ተልኳል። እባክዎ $waitText ቆይተው ይሞክሩ ወይም የራስዎን API ቁልፍ ያስገቡ። [AC-429]"
                    }
                    e is AppCheckRefreshException && e.isNetworkIssue ->
                        "የኢንተርኔት ግንኙነትዎ ዝቅተኛ ስለሆነ የደህንነት ማረጋገጫ ማደስ አልተቻለም። ግንኙነትዎ ሲሻሻል «እንደገና ሞክር» ይጫኑ። [AC-NET]"
                    isNetworkOfflineError(e) ->
                        "የኢንተርኔት ግንኙነት አልተገኘም። ዋይፋይ ወይም ሞባይል ዳታዎን ከፍተው «እንደገና ሞክር» ይጫኑ።"
                    isAppCheckTokenError(e) && isAppCheckRateLimited(e) -> {
                        val waitSec = appCheckRateLimitRemainingSeconds()
                        val waitText = if (waitSec > 0) "$waitSec ሰከንዶች" else "1 ደቂቃ"
                        "የደህንነት ማረጋገጫ ጥያቄ በብዛት ተልኳል። እባክዎ $waitText ቆይተው ይሞክሩ ወይም የራስዎን API ቁልፍ ያስገቡ። [AC-429]"
                    }
                    isAppCheckTokenError(e) && AppCheckDiagnostics.isSiteKeyProblem(e) ->
                        "የመተግበሪያው የደህንነት ማረጋገጫ ቁልፍ ትክክል አይደለም። የራስዎን API ቁልፍ በማስገባት መቀጠል ይችላሉ። [$diagnosticCode]"
                    isAppCheckTokenError(e) ->
                        "የደህንነት ማረጋገጫ ጊዜው አልፎበታል። የስልክዎን ቀንና ሰዓት አረጋግጠው ይሞክሩ ወይም የራስዎን API ቁልፍ ያስገቡ። [$diagnosticCode]"
                    "quota" in lowerMsg || "429" in lowerMsg || "rate limit" in lowerMsg || "resource_exhausted" in lowerMsg ->
                        "የአገልግሎቱ የጊዜያዊ አጠቃቀም ገደብ ተሞልቷል። እባክዎ ጥቂት ሰከንዶች ቆይተው «እንደገና ሞክር» ይጫኑ። [AI-429]"
                    "413" in lowerMsg || "too large" in lowerMsg ->
                        "የተያያዘው ፋይል መጠን በጣም ትልቅ ነው። እባክዎ አነስ ያለ ፎቶ ወይም ፋይል ይምረጡ።"
                    isTransientNetworkDrop(e) || e is RequestTimeoutException ->
                        "የኢንተርኔት ግንኙነቱ ተቋርጧል። እባክዎ ግንኙነትዎን አረጋግጠው «እንደገና ሞክር» ይጫኑ።"
                    else ->
                        "ከረዳቱ አገልግሎት ጋር መገናኘት አልተቻለም። እባክዎ ኢንተርኔትዎን አረጋግጠው እንደገና ይሞክሩ። [$diagnosticCode]"
                }
                _uiState.update { state ->
                    state.copy(
                        streamState = ChatStreamState.Error(
                            message = friendlyMessage,
                            failedPrompt = effectivePrompt,
                            failedAttachments = attachmentsToSend,
                            showApiKeyAction = offerApiKeyAction
                        )
                    )
                }
            }
        }
    }

    private fun buildMultimodalUserContent(
        prompt: String,
        attachments: List<AiAttachment>
    ): Content {
        return content(role = "user") {
            attachments.forEach { attachment ->
                val bmp = attachment.bitmap
                val rawBytes = attachment.bytes
                when {
                    attachment.isImage && bmp != null -> image(bmp)
                    rawBytes != null && isPlainTextMime(attachment.mimeType, attachment.displayName) -> {
                        val decoded = rawBytes.toString(Charsets.UTF_8).take(60_000)
                        text("[የተያያዘ ፋይል: ${attachment.displayName}]\n$decoded")
                    }
                    rawBytes != null -> inlineData(rawBytes, attachment.mimeType)
                }
            }
            text(prompt)
        }
    }

    private fun isPlainTextMime(mimeType: String, name: String): Boolean {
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

    fun retryLastFailed(portalContextSummary: String) {
        val errorState = _uiState.value.streamState as? ChatStreamState.Error ?: return
        val promptToRetry = errorState.failedPrompt
        val attachmentsToRetry = errorState.failedAttachments
        _uiState.update { state ->
            val trimmed = if (state.messages.lastOrNull()?.isUser == true &&
                state.messages.lastOrNull()?.text == promptToRetry
            ) {
                state.messages.dropLast(1)
            } else {
                state.messages
            }
            state.copy(messages = trimmed, streamState = ChatStreamState.Idle)
        }
        sendMessage(promptToRetry, portalContextSummary, explicitAttachments = attachmentsToRetry)
    }
}

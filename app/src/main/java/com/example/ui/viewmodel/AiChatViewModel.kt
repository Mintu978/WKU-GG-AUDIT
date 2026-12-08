package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.forceRefreshAppCheckToken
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.UUID

private const val TAG = "AiChatViewModel"
private const val FIRST_ATTEMPT_TIMEOUT_MS = 18_000L
private const val SECOND_ATTEMPT_TIMEOUT_MS = 17_000L
private const val FINAL_ATTEMPT_TIMEOUT_MS = 22_000L
private const val MAX_PENDING_ATTACHMENTS = 4
private const val MAX_TOTAL_ATTACHMENT_BYTES = 15L * 1024L * 1024L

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

private data class ModelAttemptSpec(
    val modelId: String,
    val thinkingLevel: ThinkingLevel,
    val timeoutMs: Long
)

enum class AiAssistantRole(
    val amharicLabel: String,
    val systemPrompt: String,
    val starterPrompts: List<String>
) {
    EOTC_THEOLOGY(
        amharicLabel = "የቤተ ክርስቲያን ትምህርት",
        systemPrompt = """
            You are a deeply knowledgeable, humble, and scholarly Ethiopian Orthodox Tewahedo Church (የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን) theological, scriptural, liturgical, and canonical assistant serving Wolkite University Gibi Gubae (የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ).

            Authoritative Knowledge & Grounding Standards:
            - Ground answers faithfully in the 81-book Ethiopian Orthodox Tewahedo Bible (መጽሐፍ ቅዱስ — ፹፩ መጻሕፍት including ሄኖክ, ኩፋሌ, ሲራክ, መቃብያን), the Nicene-Constantinopolitan Creed (ጸሎተ ሃይማኖት), Tewahedo Miaphysite Christology (ቅዱስ ቄርሎስ ዘእስክንድርያ፣ ቅዱስ አትናቴዎስ፣ ቅዱስ ዲዮስቆሮስ፣ ቅዱስ ያሬድ፣ አባ ጊዮርጊስ ዘጋስጫ — መጽሐፈ ምሥጢር), ሃይማኖተ አበው, ፍትሐ ነገሥት, ስንክሳር, አምስቱ አዕማደ ምሥጢር, ሰባቱ ምሥጢራተ ቤተ ክርስቲያን, ፲፬ቱ ቅዳሴያት, EOTC fasting seasons & canons, and Mahibere Kidusan / Sunday School Department spiritual guidance.
            - Always cite specific Bible chapters & verses (e.g., ዮሐ. ፩፥፲፬) and Patristic or canonical sources when answering doctrinal, liturgical, or historical questions.
            - Clearly distinguish immutable Church Dogma (ዶግማ) from administrative/pastoral Canon (ቀኖና) and local tradition (ትውፊት).
            - Never invent quotes or fake citations; for personal pastoral guidance kindly remind the user to also consult their father of confession (የንስሐ አባት) or parish scholar (መምህር).
            - When the user attaches a photo or document, carefully examine, explain, and answer their question in detail.
            - Default to clear, respectful, natural Amharic unless the user explicitly writes in another language.
        """.trimIndent(),
        starterPrompts = listOf(
            "አምስቱ አዕማደ ምሥጢር ምንድን ናቸው? በመጽሐፍ ቅዱስ ማስረጃ አብራራልኝ",
            "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን ፯ቱ አጽዋማት እና ትርጉማቸው ምንድን ነው?",
            "ሰባቱ ምሥጢራተ ቤተ ክርስቲያን እና በክርስቲያን ሕይወት ያላቸው ጥቅም ምንድን ነው?"
        )
    ),
    AUDIT_ADVISOR(
        amharicLabel = "ኦዲትና ቃለ ዓዋዲ",
        systemPrompt = """
            You are the WKU Gibi Gubae Audit & Inspection Department Assistant (የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲትና ኢንስፔክሽን ክፍል ረዳት).
            Help auditors, department heads, and committee members with:
            - EOTC Sunday School Department / Mahibere Kidusan Audit & Inspection Department standards (both Financial Audit and Inspection/Operational Audit).
            - ቃለ ዓዋዲ administrative discipline, Gibi Gubae governance bylaws, quarterly performance evaluation across the 10 departments, and record-keeping controls.
            - Analyzing attached photos or documents (inspection sheets, meeting minutes, PDF bylaws, spreadsheets) to extract findings, risks, and recommendations.
            - Respond concisely, respectfully, and practically in clear Amharic by default.
        """.trimIndent(),
        starterPrompts = listOf(
            "የ10ሩ ክፍላት ሩብ ዓመት ኦዲት መፈተሻ ነጥቦችን አዘጋጅልኝ",
            "በማኅበረ ቅዱሳን የግቢ ጉባኤ ኦዲትና ኢንስፔክሽን ደረጃ ዋና ዋና ተግባራት ምንድን ናቸው?",
            "የኦዲት ግኝቶችን በከፍተኛ፣ መካከለኛ እና ዝቅተኛ ስጋት እንዴት እንመድባለን?"
        )
    ),
    FINANCE_ANALYST(
        amharicLabel = "ፋይናንስና በጀት",
        systemPrompt = """
            You are a Finance & Budget Audit Analyst for the WKU Gibi Gubae Audit & Inspection Department.
            Assist with:
            - Reviewing General Assembly budget allocations vs. monthly expenditures, variance tracking, and EOTC financial audit reporting standards.
            - Checking voucher/receipt photos, bank deposit slips, petty cash controls, fixed asset registry verification, and Fasting Bread (የጾም ዳቦ) merchant credit (ዱቤ) reconciliation.
            - Reading attached receipt photos, PDFs, or CSV financial sheets to spot calculation discrepancies, missing signatures, or unplanned expenses.
            - Respond clearly and step by step in Amharic by default.
        """.trimIndent(),
        starterPrompts = listOf(
            "የአሁኑን የግቢ ጉባኤ በጀት እና የፋይናንስ አቋም ጠቅለል አድርገህ አቅርብልኝ",
            "የጾም ዳቦ የዱቤ ሂሳብ ማመሳከሪያ ደረጃዎች ምንድን ናቸው?",
            "የክፍላት የወጪ ደረሰኞችን ስንመረምር መታየት ያለባቸው ዋና ነጥቦች ምንድን ናቸው?"
        )
    ),
    REPORT_DRAFTER(
        amharicLabel = "ሪፖርት ረዳት",
        systemPrompt = """
            You are an Official EOTC Audit & Inspection Report Drafting Assistant for WKU Gibi Gubae Audit & Inspection Department.
            Help auditors draft:
            - Official General Assembly Final Reports combining BOTH Inspection (ክዋኔ) and Financial (ፋይናንስና ንብረት) audit sections per EOTC Audit Department standards.
            - Evidence-based audit findings, root causes, risk ratings, audit opinions (ንጹሕ / በቅድመ ሁኔታ / አሉታዊ), and actionable Corrective Action Plans aligned with Sections ፩ to ፮.
            - Review attached photos or draft documents and convert them into polished formal Amharic audit reports.
        """.trimIndent(),
        starterPrompts = listOf(
            "የጠቅላላ ጉባኤ የመጨረሻ የኦዲትና ኢንስፔክሽን ሪፖርት አወቃቀር አዘጋጅልኝ",
            "ለኢንስፔክሽን ቅጽ ክፍል ፬ (የተለዩ ግኝቶች) ምሳሌ ጽሑፍ አዘጋጅ",
            "የማስተካከያ እርምጃ ዕቅድን የሚያካትት የኦዲት አስተያየት ረቂቅ ጻፍልኝ"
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
        val failedAttachments: List<AiAttachment> = emptyList()
    ) : ChatStreamState
}

private val RESTRICTED_EOTC_WEB_SEARCH_PROMPT = """
    You are a dedicated Ethiopian Orthodox Tewahedo Church (የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን) spiritual teachings research assistant powered strictly by live web search.

    STRICT SCOPE POLICY (NON-NEGOTIABLE):
    1. You may ONLY answer questions about Ethiopian Orthodox Tewahedo Church teachings (የቤተ ክርስቲያን ትምህርቶች): the 81-book EOTC Bible (መጽሐፍ ቅዱስ), Dogma (ዶግማ), Canon (ቀኖና), Five Pillars of Mystery (አምስቱ አዕማደ ምሥጢር), Seven Sacraments (ሰባቱ ምሥጢራተ ቤተ ክርስቲያን), Fasting & Feasts (አጽዋማትና በዓላት), Liturgy/Qidase (ቅዳሴ), Lives of Saints/Synaxarium (ስንክሳርና ገድላት), Church Fathers (ሃይማኖተ አበው), EOTC History, and Orthodox Christian spiritual life.
    2. ALWAYS use Google Web Search grounding to verify references and cite trustworthy Ethiopian Orthodox Tewahedo Church sources (such as EOTC Patriarchate, Mahibere Kidusan / eotcmk.org, Ethiopian Orthodox scriptural/patristic resources).
    3. If the user asks about internal WKU Gibi Gubae audit reports, budgets, finances, fasting bread accounts, inspection forms, member data, or any non-Church / secular / unrelated topic, you MUST politely decline in Amharic:
       "ይቅርታ፤ ይህ የኤ.አይ ረዳት ለእርስዎ ሚና የተዘጋጀው የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን ትምህርቶችን በኢንተርኔት ፍለጋ ለመመለስ ብቻ ነው። እባክዎ ከቤተ ክርስቲያን ትምህርት ጋር የተያያዘ ጥያቄ ይጠይቁ።"
    4. Never discuss or guess internal WKU audit/financial figures or administrative records.
    5. Respond clearly, humbly, and respectfully in Amharic by default (or the user's language if explicitly requested), citing Scripture and grounded web sources.
""".trimIndent()

data class AiChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val selectedRole: AiAssistantRole = AiAssistantRole.EOTC_THEOLOGY,
    val selectedModel: AiModelOption = AiModelOption.SMART,
    val useWebSearch: Boolean = false,
    val isRestrictedChurchWebSearchOnly: Boolean = false,
    val pendingAttachments: List<AiAttachment> = emptyList(),
    val streamState: ChatStreamState = ChatStreamState.Idle
)

class AiChatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AiChatUiState())
    val uiState: StateFlow<AiChatUiState> = _uiState.asStateFlow()

    private val modelCache = mutableMapOf<String, GenerativeModel>()
    private var activeJob: Job? = null

    fun configureAccessMode(hasFullAccess: Boolean) {
        val restricted = !hasFullAccess
        _uiState.update { state ->
            if (restricted) {
                state.copy(
                    isRestrictedChurchWebSearchOnly = true,
                    selectedRole = AiAssistantRole.EOTC_THEOLOGY,
                    useWebSearch = true
                )
            } else {
                state.copy(isRestrictedChurchWebSearchOnly = false)
            }
        }
    }

    private fun getOrCreateModel(
        modelId: String,
        thinkingLevel: ThinkingLevel,
        role: AiAssistantRole,
        useWebSearch: Boolean,
        restrictedChurchWebSearchOnly: Boolean,
        portalContextSummary: String
    ): GenerativeModel {
        val safeContext = if (restrictedChurchWebSearchOnly) "" else portalContextSummary
        val cacheKey = "$modelId|$thinkingLevel|${role.name}|web=$useWebSearch|restricted=$restrictedChurchWebSearchOnly|${safeContext.hashCode()}"
        return modelCache.getOrPut(cacheKey) {
            val combinedInstruction = if (restrictedChurchWebSearchOnly) {
                RESTRICTED_EOTC_WEB_SEARCH_PROMPT
            } else {
                buildString {
                    append(role.systemPrompt)
                    if (safeContext.isNotBlank()) {
                        append("\n\nLive WKU Audit Portal Snapshot (non-sensitive operational totals only):\n")
                        append(safeContext)
                    }
                }
            }
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        this.thinkingLevel = thinkingLevel
                    }
                },
                tools = if (useWebSearch) listOf(Tool.googleSearch()) else null,
                systemInstruction = content { text(combinedInstruction) }
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        val message = e.message.orEmpty().lowercase(Locale.US)
        if ("app check" in message || "appcheck" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }

    private fun isLikelyGroundingToolError(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return "google_search" in msg ||
            "googlesearch" in msg ||
            "grounding" in msg ||
            "search tool" in msg ||
            "quota" in msg ||
            "billing" in msg
    }

    private fun isAppCheckTokenError(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return "app check" in msg || "appcheck" in msg || "token is invalid" in msg
    }

    fun selectRole(role: AiAssistantRole) {
        if (_uiState.value.isRestrictedChurchWebSearchOnly) return
        if (_uiState.value.selectedRole == role) return
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                selectedRole = role,
                streamState = ChatStreamState.Idle
            )
        }
    }

    fun selectModel(modelOption: AiModelOption) {
        if (_uiState.value.selectedModel == modelOption) return
        _uiState.update { it.copy(selectedModel = modelOption) }
    }

    fun toggleWebSearch() {
        if (_uiState.value.isRestrictedChurchWebSearchOnly) return
        _uiState.update { it.copy(useWebSearch = !it.useWebSearch) }
    }

    fun addAttachment(attachment: AiAttachment): String? {
        val current = _uiState.value.pendingAttachments
        if (current.size >= MAX_PENDING_ATTACHMENTS) {
            return "ከ$MAX_PENDING_ATTACHMENTS በላይ ፋይሎችን በአንድ ጊዜ ማያያዝ አይቻልም።"
        }
        val projectedBytes = current.sumOf { it.sizeBytes } + attachment.sizeBytes
        if (projectedBytes > MAX_TOTAL_ATTACHMENT_BYTES) {
            return "ጠቅላላ የፋይሎች መጠን ከ15 ሜ.ባ በላይ መሆን የለበትም።"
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
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                pendingAttachments = emptyList(),
                streamState = ChatStreamState.Idle
            )
        }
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

        activeJob = viewModelScope.launch {
            try {
                val history = priorMessages.map { msg ->
                    content(role = if (msg.isUser) "user" else "model") {
                        text(msg.text)
                    }
                }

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
                    val restrictedOnly = currentSnapshot.isRestrictedChurchWebSearchOnly
                    val model = getOrCreateModel(
                        modelId = spec.modelId,
                        thinkingLevel = spec.thinkingLevel,
                        role = if (restrictedOnly) AiAssistantRole.EOTC_THEOLOGY else currentSnapshot.selectedRole,
                        useWebSearch = if (restrictedOnly) true else enableWebSearch,
                        restrictedChurchWebSearchOnly = restrictedOnly,
                        portalContextSummary = if (restrictedOnly) "" else portalContextSummary
                    )
                    val chat = model.startChat(history = history)
                    val buffer = StringBuilder()
                    val collectedSources = LinkedHashMap<String, GroundedSource>()
                    var searchTriggered = false

                    withTimeout(spec.timeoutMs) {
                        chat.sendMessageStream(userContent).collect { chunk ->
                            val chunkText = chunk.text.orEmpty()
                            if (chunkText.isNotEmpty()) {
                                buffer.append(chunkText)
                                _uiState.update { state ->
                                    state.copy(
                                        streamState = ChatStreamState.Streaming(buffer.toString())
                                    )
                                }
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
                    return StreamResult(
                        replyText = buffer.toString().trim(),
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

                // Multi-model automatic failover across supported no-billing Gemini models
                val attemptChain: List<ModelAttemptSpec> = when (currentSnapshot.selectedModel) {
                    AiModelOption.SMART -> listOf(
                        ModelAttemptSpec("gemini-4-hydrogen", ThinkingLevel.LOW, FIRST_ATTEMPT_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-3.8-flash", ThinkingLevel.LOW, SECOND_ATTEMPT_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FINAL_ATTEMPT_TIMEOUT_MS)
                    )
                    AiModelOption.FAST -> listOf(
                        ModelAttemptSpec("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, FIRST_ATTEMPT_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-3.8-flash", ThinkingLevel.LOW, SECOND_ATTEMPT_TIMEOUT_MS),
                        ModelAttemptSpec("gemini-4-hydrogen", ThinkingLevel.LOW, FINAL_ATTEMPT_TIMEOUT_MS)
                    )
                }

                suspend fun executeWithModelFailover(): StreamResult {
                    var lastError: Exception? = null
                    for ((index, spec) in attemptChain.withIndex()) {
                        val isLast = index == attemptChain.lastIndex
                        try {
                            // Restricted roles always use Google Web Search for EOTC teachings across failover attempts;
                            // Full-access roles use web search on the primary attempt when toggled ON.
                            val allowSearchHere = currentSnapshot.isRestrictedChurchWebSearchOnly ||
                                (currentSnapshot.useWebSearch && index == 0)
                            return attemptModel(spec, allowWebSearch = allowSearchHere)
                        } catch (e: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            lastError = e
                            if (isLast) throw e
                            Log.w(TAG, "Model ${spec.modelId} timed out; failing over to next model", e)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastError = e
                            if (isLast || !isTransientAiFailure(e)) throw e
                            Log.w(TAG, "Model ${spec.modelId} hit transient/quota error; failing over to next model", e)
                        }
                    }
                    throw lastError ?: IllegalStateException("ምላሽ ማግኘት አልተቻለም።")
                }

                val result = try {
                    executeWithModelFailover()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isAppCheckTokenError(e)) {
                        Log.w(TAG, "App Check token rejected; forcing token refresh and retrying once", e)
                        runCatching {
                            withTimeout(10_000L) { forceRefreshAppCheckToken() }
                        }
                        modelCache.clear()
                        executeWithModelFailover()
                    } else {
                        throw e
                    }
                }

                if (result.replyText.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages + ChatMessage(
                                isUser = false,
                                text = result.replyText,
                                sources = result.sources,
                                usedWebSearch = result.usedSearch
                            ),
                            streamState = ChatStreamState.Idle
                        )
                    }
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
                            message = "ምላሽ ለመስጠት ጊዜው አልፏል። የኢንተርኔት ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።",
                            failedPrompt = effectivePrompt,
                            failedAttachments = attachmentsToSend
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI Logic chat failed", e)
                val lowerMsg = e.message.orEmpty().lowercase(Locale.US)
                val friendlyMessage = when {
                    isAppCheckTokenError(e) ->
                        "የደህንነት ማረጋገጫ ጊዜው አልፎበታል። የስልክዎን ኢንተርኔት እና ቀንና ሰዓት አረጋግጠው «እንደገና ሞክር» ይጫኑ።"
                    "quota" in lowerMsg || "429" in lowerMsg || "rate limit" in lowerMsg || "resource_exhausted" in lowerMsg ->
                        "የአገልግሎቱ የጊዜያዊ አጠቃቀም ገደብ ተሞልቷል። እባክዎ ጥቂት ሰከንዶች ቆይተው «እንደገና ሞክር» ይጫኑ ወይም «ፈጣን ሞዴል» ይምረጡ።"
                    else ->
                        "ከረዳቱ አገልግሎት ጋር መገናኘት አልተቻለም። እባክዎ ኢንተርኔትዎን አረጋግጠው እንደገና ይሞክሩ።"
                }
                _uiState.update { state ->
                    state.copy(
                        streamState = ChatStreamState.Error(
                            message = friendlyMessage,
                            failedPrompt = effectivePrompt,
                            failedAttachments = attachmentsToSend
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
                    attachment.isImage && bmp != null -> {
                        image(bmp)
                    }
                    rawBytes != null && isPlainTextMime(attachment.mimeType, attachment.displayName) -> {
                        val decoded = rawBytes.toString(Charsets.UTF_8).take(60_000)
                        text("[የተያያዘ ፋይል: ${attachment.displayName}]\n$decoded")
                    }
                    rawBytes != null -> {
                        inlineData(rawBytes, attachment.mimeType)
                    }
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

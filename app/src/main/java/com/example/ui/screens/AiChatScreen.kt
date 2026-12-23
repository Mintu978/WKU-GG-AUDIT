package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.AiApiKeyDialog
import com.example.ui.components.AiChatBubble
import com.example.ui.components.AiChatHistorySheet
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AssistantLoadingBubble
import com.example.ui.components.PendingAttachmentsStrip
import com.example.ui.theme.AiComposerSendBlue
import com.example.ui.viewmodel.AiAssistantRole
import com.example.ui.viewmodel.AiAttachment
import com.example.ui.viewmodel.AiChatViewModel
import com.example.ui.viewmodel.AiModelOption
import com.example.ui.viewmodel.ChatMessage
import com.example.ui.viewmodel.ChatStreamState
import com.example.ui.viewmodel.ChatWorkspaceMode
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AiChatScreen(
    @Suppress("UNUSED_PARAMETER") userRole: String,
    portalContextSummary: String,
    onShowSnackbar: (String) -> Unit,
    userId: String = "default",
    userDisplayName: String = "",
    chatViewModel: AiChatViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(context, userId) {
        chatViewModel.attachHistoryStore(context, userId)
    }

    var inputText by remember { mutableStateOf("") }
    var isReadingAttachment by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isGenerating = uiState.streamState is ChatStreamState.Loading ||
        uiState.streamState is ChatStreamState.Streaming
    val streamingText = (uiState.streamState as? ChatStreamState.Streaming)?.partialText
    val isEmptyConversation = uiState.messages.isEmpty() && !isGenerating && uiState.streamState !is ChatStreamState.Error

    val firstName = remember(userDisplayName) {
        userDisplayName.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    }
    val greetingTitle = remember(firstName, uiState.workspaceMode) {
        if (firstName.isNotBlank()) {
            "ሰላም፣ $firstName!"
        } else if (uiState.workspaceMode == ChatWorkspaceMode.TASK) {
            "የኦዲትና ፋይናንስ ተግባር"
        } else {
            "ዛሬ ምን ልርዳዎት?"
        }
    }
    val quickActionPrompt = remember(uiState.workspaceMode, uiState.selectedRole) {
        uiState.selectedRole.starterPrompts.firstOrNull()
            ?: "የግቢ ጉባኤውን በጀት፣ ገቢ፣ ወጪ እና ቀሪ ሂሳብ ጠቅለል አድርገህ አቅርብልኝ"
    }
    val quickActionLabel = remember(uiState.workspaceMode, uiState.selectedRole) {
        when (uiState.selectedRole) {
            AiAssistantRole.EOTC_THEOLOGY -> "መንፈሳዊ ትምህርት ጠይቅ"
            AiAssistantRole.AUDIT_ADVISOR -> "የ10ሩ ክፍላት አፈጻጸም አሳየኝ"
            AiAssistantRole.FINANCE_ANALYST -> "የበጀትና ጾም ዳቦ ማጠቃለያ"
            AiAssistantRole.ALL_IN_ONE ->
                if (uiState.workspaceMode == ChatWorkspaceMode.TASK) "የኦዲትና ፋይናንስ ትንተና"
                else "የግቢ ጉባኤውን መረጃ ጠይቅ"
        }
    }

    val copyToClipboard: (String) -> Unit = { raw ->
        val plain = raw.replace(Regex("^>>.*$", RegexOption.MULTILINE), "").trim()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("WKU AI Response", plain))
        onShowSnackbar("ምላሹ ተቀድቷል።")
    }

    val shareText: (String) -> Unit = { raw ->
        val plain = raw.replace(Regex("^>>.*$", RegexOption.MULTILINE), "").trim()
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, plain)
        }
        runCatching {
            context.startActivity(Intent.createChooser(sendIntent, "ምላሹን አጋራ"))
        }.onFailure {
            onShowSnackbar("ማጋራት አልተቻለም።")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isReadingAttachment = true
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    MediaAndExportUtils.decodeScaledBitmapForAi(context, uri)
                }
                isReadingAttachment = false
                if (bitmap != null) {
                    val approxBytes = (bitmap.allocationByteCount / 4L).coerceAtLeast(32_000L)
                    val err = chatViewModel.addAttachment(
                        AiAttachment(
                            displayName = "ፎቶ_${uiState.pendingAttachments.size + 1}.jpg",
                            mimeType = "image/jpeg",
                            isImage = true,
                            bitmap = bitmap,
                            sizeBytes = approxBytes
                        )
                    )
                    if (err != null) onShowSnackbar(err)
                } else {
                    onShowSnackbar("ፎቶውን ማንበብ አልተቻለም።")
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isReadingAttachment = true
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    if (mime.startsWith("image/")) {
                        val bmp = MediaAndExportUtils.decodeScaledBitmapForAi(context, uri)
                        val info = MediaAndExportUtils.readDocumentForAi(context, uri).getOrNull()
                        if (bmp != null) {
                            Result.success(
                                AiAttachment(
                                    displayName = info?.displayName ?: "ፎቶ.jpg",
                                    mimeType = mime,
                                    isImage = true,
                                    bitmap = bmp,
                                    sizeBytes = info?.sizeBytes ?: (bmp.allocationByteCount / 4L)
                                )
                            )
                        } else {
                            Result.failure(IllegalStateException("ፎቶውን ማንበብ አልተቻለም።"))
                        }
                    } else {
                        MediaAndExportUtils.readDocumentForAi(context, uri).map { file ->
                            AiAttachment(
                                displayName = file.displayName,
                                mimeType = file.mimeType,
                                isImage = false,
                                bytes = file.bytes,
                                sizeBytes = file.sizeBytes
                            )
                        }
                    }
                }
                isReadingAttachment = false
                readResult.onSuccess { attachment ->
                    val err = chatViewModel.addAttachment(attachment)
                    if (err != null) onShowSnackbar(err)
                }.onFailure { err ->
                    onShowSnackbar(err.localizedMessage ?: "ፋይሉን ማያያዝ አልተቻለም።")
                }
            }
        }
    }

    val voiceInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
            }
        }
    }

    val launchVoiceDictation: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "am-ET")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "ጥያቄዎን በድምጽ ይናገሩ…")
        }
        runCatching {
            voiceInputLauncher.launch(intent)
        }.onFailure {
            onShowSnackbar("በዚህ ስልክ ላይ የድምጽ መቀበያ አገልግሎት አልተገኘም።")
        }
    }

    val launchPhotoPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchFilePicker: () -> Unit = {
        filePickerLauncher.launch(
            arrayOf("application/pdf", "text/*", "image/*", "application/json", "application/csv")
        )
    }

    LaunchedEffect(uiState.messages.size, streamingText?.length, uiState.streamState) {
        val totalItems = uiState.messages.size + if (isGenerating || uiState.streamState is ChatStreamState.Error) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val canSend = (inputText.isNotBlank() || uiState.pendingAttachments.isNotEmpty()) &&
        !isGenerating && !isReadingAttachment

    val submitCurrentInput: () -> Unit = {
        if (canSend) {
            val toSend = inputText.trim()
            inputText = ""
            chatViewModel.sendMessage(toSend, portalContextSummary)
        }
    }

    val glowPrimary = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
    val glowAccent = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Soft ambient glow behind the empty state and bottom composer matching Gemini style
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glowPrimary, glowAccent, Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.88f),
                        radius = size.maxDimension * 0.68f
                    )
                )
            }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .imePadding()
        ) {
            // Minimal Gemini-style top header: Menu circle | Title + Model dropdown | New chat + Avatar
            GeminiTopHeader(
                selectedModel = uiState.selectedModel,
                selectedRole = uiState.selectedRole,
                historyCount = uiState.conversations.size,
                hasUserApiKey = uiState.hasUserApiKey,
                avatarInitial = firstName.firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                onOpenHistory = { showHistorySheet = true },
                onSelectModel = { chatViewModel.selectModel(it) },
                onSelectRole = { chatViewModel.selectRole(it) },
                onOpenApiKeyDialog = { showApiKeyDialog = true },
                onNewChat = { chatViewModel.startNewConversation() }
            )

            if (isEmptyConversation) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = greetingTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("ai_empty_headline")
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        onClick = { chatViewModel.sendMessage(quickActionPrompt, portalContextSummary) },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_starter_prompt_0")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = quickActionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("ai_chat_message_list")
                ) {
                    items(uiState.messages, key = { it.id }) { msg ->
                        AiChatBubble(
                            message = msg,
                            onCopy = { copyToClipboard(msg.text) },
                            onShare = { shareText(msg.text) },
                            onFollowUpClick = { followUp ->
                                chatViewModel.sendMessage(followUp, portalContextSummary)
                            },
                            onOpenSource = { source ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, source.uri.toUri()))
                                }.onFailure {
                                    onShowSnackbar("ሊንኩን መክፈት አልተቻለም።")
                                }
                            }
                        )
                    }

                    when (val state = uiState.streamState) {
                        ChatStreamState.Loading -> {
                            item(key = "streaming_loading") {
                                AssistantLoadingBubble()
                            }
                        }
                        is ChatStreamState.Streaming -> {
                            item(key = "streaming_active") {
                                AiChatBubble(
                                    message = ChatMessage(
                                        id = "streaming_preview",
                                        isUser = false,
                                        text = state.partialText
                                    ),
                                    isStreaming = true,
                                    onCopy = {},
                                    onShare = {},
                                    onFollowUpClick = {},
                                    onOpenSource = {}
                                )
                            }
                        }
                        is ChatStreamState.Error -> {
                            item(key = "stream_error") {
                                AiErrorBanner(
                                    message = state.message,
                                    showApiKeyAction = state.showApiKeyAction,
                                    onOpenApiKeyDialog = { showApiKeyDialog = true },
                                    onRetry = { chatViewModel.retryLastFailed(portalContextSummary) },
                                    onDismiss = { chatViewModel.dismissError() }
                                )
                            }
                        }
                        ChatStreamState.Idle -> Unit
                    }
                }
            }

            if (uiState.pendingAttachments.isNotEmpty() || isReadingAttachment) {
                PendingAttachmentsStrip(
                    attachments = uiState.pendingAttachments,
                    isReadingAttachment = isReadingAttachment,
                    onRemove = { chatViewModel.removeAttachment(it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Centered Chat / Task segmented pill matching reference screenshot
            WorkspaceModePillToggle(
                selectedMode = uiState.workspaceMode,
                onSelectMode = { chatViewModel.selectWorkspaceMode(it) },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 10.dp)
            )

            // Bottom rounded pill composer: +  |  Ask input  |  Mic / Send
            GeminiPillComposerBar(
                inputText = inputText,
                onInputChange = { inputText = it },
                selectedRole = uiState.selectedRole,
                hasUserApiKey = uiState.hasUserApiKey,
                isGenerating = isGenerating,
                isReadingAttachment = isReadingAttachment,
                canSend = canSend,
                onPickPhoto = launchPhotoPicker,
                onPickFile = launchFilePicker,
                onSelectRole = { chatViewModel.selectRole(it) },
                onOpenApiKeyDialog = { showApiKeyDialog = true },
                onVoiceClick = launchVoiceDictation,
                onSend = submitCurrentInput
            )
        }
    }

    if (showHistorySheet) {
        AiChatHistorySheet(
            conversations = uiState.conversations,
            activeConversationId = uiState.activeConversationId,
            hasUserApiKey = uiState.hasUserApiKey,
            preferUserApiKey = uiState.preferUserApiKey,
            maskedUserApiKey = uiState.maskedUserApiKey,
            onDismiss = { showHistorySheet = false },
            onNewChat = {
                chatViewModel.startNewConversation()
                showHistorySheet = false
            },
            onOpenApiKeyDialog = {
                showHistorySheet = false
                showApiKeyDialog = true
            },
            onSelectConversation = { id ->
                chatViewModel.loadConversation(id)
                showHistorySheet = false
            },
            onDeleteConversation = { id ->
                chatViewModel.deleteConversation(id)
            },
            onClearAll = {
                chatViewModel.clearAllHistory()
                showHistorySheet = false
            }
        )
    }

    if (showApiKeyDialog) {
        AiApiKeyDialog(
            initialKey = chatViewModel.getCurrentUserApiKey(),
            initialPreferApiKey = uiState.preferUserApiKey,
            hasSavedKey = uiState.hasUserApiKey,
            onDismiss = { showApiKeyDialog = false },
            onVerifyKey = { key, onResult -> chatViewModel.verifyUserApiKey(key, onResult) },
            onSave = { key, preferDirect ->
                chatViewModel.saveUserApiKey(context, key, preferDirect)
                showApiKeyDialog = false
                onShowSnackbar("የ Gemini API ቁልፍዎ ተቀምጧል።")
            },
            onClear = {
                chatViewModel.clearUserApiKey(context)
                showApiKeyDialog = false
                onShowSnackbar("የተቀመጠው API ቁልፍ ተወግዷል።")
            }
        )
    }
}

@Composable
private fun GeminiTopHeader(
    selectedModel: AiModelOption,
    selectedRole: AiAssistantRole,
    historyCount: Int,
    hasUserApiKey: Boolean,
    avatarInitial: String,
    onOpenHistory: () -> Unit,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectRole: (AiAssistantRole) -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    onNewChat: () -> Unit
) {
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val modelShortLabel = if (selectedModel == AiModelOption.FAST) "ፈጣን" else "ብልህ"

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Left circular menu/history button matching reference screenshot
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.testTag("ai_history_button")
            ) {
                BadgedBox(
                    badge = {
                        if (historyCount > 0) {
                            Badge { Text("$historyCount") }
                        }
                    }
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "የውይይት ታሪክ እና ቅንብር",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Title + model dropdown matching "Gemini Helium v"
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { modelMenuExpanded = true }
                        .padding(horizontal = 8.dp)
                        .testTag("ai_model_dropdown_button")
                ) {
                    Text(
                        text = "ረዳት",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = modelShortLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "የሞዴል እና ዘርፍ ምርጫ",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false }
                ) {
                    AiModelOption.entries.forEach { option ->
                        val isSelected = option == selectedModel
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = option.displayLabel,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = if (option == AiModelOption.FAST) "ለፈጣንና አጭር ምላሾች" else "ለጥልቅ ትንተና እና ዝርዝር መልስ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = if (isSelected) AiComposerSendBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = AiComposerSendBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                onSelectModel(option)
                                modelMenuExpanded = false
                            },
                            modifier = Modifier.testTag("ai_model_${option.name.lowercase()}")
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    AiAssistantRole.entries.forEach { role ->
                        val isSelected = role == selectedRole
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = role.amharicLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                onSelectRole(role)
                                modelMenuExpanded = false
                            },
                            modifier = Modifier.testTag("ai_role_${role.name.lowercase()}")
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (hasUserApiKey) "API ቁልፍ አስተካክል" else "የራስ API ቁልፍ አስገባ",
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            modelMenuExpanded = false
                            onOpenApiKeyDialog()
                        },
                        modifier = Modifier.testTag("ai_menu_api_key_button")
                    )
                }
            }
        }

        // Right controls: new chat button + circular initial avatar
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("ai_new_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "አዲስ ውይይት",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onOpenApiKeyDialog,
                modifier = Modifier.testTag("ai_api_key_header_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(
                        width = 1.6.dp,
                        color = if (hasUserApiKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (avatarInitial.isNotBlank()) {
                            Text(
                                text = avatarInitial,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = "የ API ቁልፍ ቅንብር",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceModePillToggle(
    selectedMode: ChatWorkspaceMode,
    onSelectMode: (ChatWorkspaceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.testTag("ai_workspace_mode_toggle")
    ) {
        ChatWorkspaceMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            Surface(
                onClick = { onSelectMode(mode) },
                shape = RoundedCornerShape(24.dp),
                color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                border = if (isSelected) {
                    BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                } else null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_mode_${mode.name.lowercase()}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GeminiPillComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    selectedRole: AiAssistantRole,
    hasUserApiKey: Boolean,
    isGenerating: Boolean,
    isReadingAttachment: Boolean,
    canSend: Boolean,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onSelectRole: (AiAssistantRole) -> Unit,
    onOpenApiKeyDialog: () -> Unit,
    onVoiceClick: () -> Unit,
    onSend: () -> Unit
) {
    var plusMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_minimal_composer_bar")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Box {
                IconButton(
                    onClick = { plusMenuExpanded = true },
                    enabled = !isGenerating && !isReadingAttachment,
                    modifier = Modifier.testTag("ai_plus_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "ፋይል ወይም አማራጭ ጨምር",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                DropdownMenu(
                    expanded = plusMenuExpanded,
                    onDismissRequest = { plusMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cd_ai_attach_photo)) },
                        leadingIcon = {
                            Icon(Icons.Filled.AddAPhoto, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            plusMenuExpanded = false
                            onPickPhoto()
                        },
                        modifier = Modifier.testTag("ai_attach_photo_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cd_ai_attach_file)) },
                        leadingIcon = {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            plusMenuExpanded = false
                            onPickFile()
                        },
                        modifier = Modifier.testTag("ai_attach_file_button")
                    )
                    DropdownMenuItem(
                        text = { Text(if (hasUserApiKey) "API ቁልፍ አስተካክል" else "የራስ API ቁልፍ አስገባ") },
                        leadingIcon = {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            plusMenuExpanded = false
                            onOpenApiKeyDialog()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    AiAssistantRole.entries.forEach { role ->
                        val isSelected = role == selectedRole
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = role.amharicLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                plusMenuExpanded = false
                                onSelectRole(role)
                            }
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 12.dp)
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ai_chat_input_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    enabled = !isGenerating,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_chat_input")
                )
            }

            if (canSend || isGenerating) {
                IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.testTag("ai_chat_send_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isGenerating) AiComposerSendBlue.copy(alpha = 0.85f) else AiComposerSendBlue,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_upward),
                                    contentDescription = stringResource(R.string.cd_ai_send),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                IconButton(
                    onClick = onVoiceClick,
                    modifier = Modifier.testTag("ai_voice_input_button")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = "በድምጽ ጠይቅ",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

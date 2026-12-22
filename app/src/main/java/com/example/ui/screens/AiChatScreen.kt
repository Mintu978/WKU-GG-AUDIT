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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.example.data.ai.AiConversationSummary
import com.example.ui.components.AiFormattedMessage
import com.example.ui.theme.AiComposerSendBlue
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.viewmodel.AiAssistantRole
import com.example.ui.viewmodel.AiAttachment
import com.example.ui.viewmodel.AiChatViewModel
import com.example.ui.viewmodel.AiModelOption
import com.example.ui.viewmodel.ChatMessage
import com.example.ui.viewmodel.ChatStreamState
import com.example.ui.viewmodel.GroundedSource
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    @Suppress("UNUSED_PARAMETER") userRole: String,
    portalContextSummary: String,
    onShowSnackbar: (String) -> Unit,
    userId: String = "default",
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
    val listState = rememberLazyListState()

    val isGenerating = uiState.streamState is ChatStreamState.Loading ||
        uiState.streamState is ChatStreamState.Streaming
    val streamingText = (uiState.streamState as? ChatStreamState.Streaming)?.partialText
    val isEmptyConversation = uiState.messages.isEmpty() && !isGenerating && uiState.streamState !is ChatStreamState.Error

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

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .imePadding()
        ) {
            // Top bar: Mode selector + History + New Chat
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                CompactRoleBadge(
                    selectedRole = uiState.selectedRole,
                    onSelectRole = { chatViewModel.selectRole(it) }
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showHistorySheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_history_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (uiState.conversations.isNotEmpty()) {
                                    Badge { Text("${uiState.conversations.size}") }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = "የውይይት ታሪክ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { chatViewModel.startNewConversation() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "አዲስ ውይይት",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isEmptyConversation) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "ዛሬ ምን ልርዳዎት?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("ai_empty_headline")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ለወልቂጤ ዩ. ግቢ ጉባኤ መረጃዎች ከመተግበሪያው ዳታቤዝ • ለመንፈሳዊ ትምህርት ብቻ ከኢንተርኔት ምንጭ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(uiState.selectedRole.starterPrompts.size) { index ->
                            val prompt = uiState.selectedRole.starterPrompts[index]
                            Surface(
                                onClick = { chatViewModel.sendMessage(prompt, portalContextSummary) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = 0.9.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .widthIn(min = 180.dp, max = 250.dp)
                                    .heightIn(min = 48.dp)
                                    .testTag("ai_starter_prompt_$index")
                            ) {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("ai_chat_message_list")
                ) {
                    items(uiState.messages, key = { it.id }) { msg ->
                        ChatBubble(
                            message = msg,
                            onCopy = { copyToClipboard(msg.text) },
                            onShare = { shareText(msg.text) },
                            onFollowUpClick = { followUp ->
                                chatViewModel.sendMessage(followUp, portalContextSummary)
                            },
                            onOpenSource = { source ->
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, source.uri.toUri())
                                    context.startActivity(intent)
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
                                ChatBubble(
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
                Spacer(modifier = Modifier.height(6.dp))
            }

            MinimalAiComposerBar(
                inputText = inputText,
                onInputChange = { inputText = it },
                selectedModel = uiState.selectedModel,
                selectedRole = uiState.selectedRole,
                isGenerating = isGenerating,
                isReadingAttachment = isReadingAttachment,
                canSend = canSend,
                onPickPhoto = launchPhotoPicker,
                onPickFile = launchFilePicker,
                onSelectModel = { chatViewModel.selectModel(it) },
                onSelectRole = { chatViewModel.selectRole(it) },
                onVoiceClick = launchVoiceDictation,
                onSend = submitCurrentInput
            )
        }
    }

    if (showHistorySheet) {
        AiChatHistorySheet(
            conversations = uiState.conversations,
            activeConversationId = uiState.activeConversationId,
            onDismiss = { showHistorySheet = false },
            onNewChat = {
                chatViewModel.startNewConversation()
                showHistorySheet = false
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiChatHistorySheet(
    conversations: List<AiConversationSummary>,
    activeConversationId: String?,
    onDismiss: () -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "የውይይት ታሪክ (${conversations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (conversations.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text("ሁሉንም አጥፋ", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    FilledTonalButton(onClick = onNewChat) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("አዲስ")
                    }
                }
            }

            if (conversations.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "እስካሁን የተቀመጠ የውይይት ታሪክ የለም። አዲስ ጥያቄ ሲጠይቁ በራስ-ሰር እዚህ ይቀመጣል።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(conversations, key = { it.id }) { item ->
                        val isActive = item.id == activeConversationId
                        Surface(
                            onClick = { onSelectConversation(item.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_history_item_${item.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.usedWebSearch) Icons.Filled.Search else Icons.Filled.Storage,
                                    contentDescription = null,
                                    tint = if (item.usedWebSearch) AuditSapphire else ComplianceEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.lastPreview.isNotBlank()) {
                                        Text(
                                            text = item.lastPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${item.messageCount} መልዕክቶች • ${dateFmt.format(Date(item.updatedAtMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteConversation(item.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "ታሪክ ሰርዝ",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactRoleBadge(
    selectedRole: AiAssistantRole,
    onSelectRole: (AiAssistantRole) -> Unit
) {
    var roleMenuExpanded by remember { mutableStateOf(false) }

    Box {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .heightIn(min = 40.dp)
                .clickable { roleMenuExpanded = true }
                .testTag("ai_role_switcher_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = selectedRole.amharicLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 200.dp)
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "የረዳት ዘርፍ ቀይር",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = roleMenuExpanded,
            onDismissRequest = { roleMenuExpanded = false }
        ) {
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
                        onSelectRole(role)
                        roleMenuExpanded = false
                    },
                    modifier = Modifier.testTag("ai_role_${role.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun MinimalAiComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    selectedModel: AiModelOption,
    selectedRole: AiAssistantRole,
    isGenerating: Boolean,
    isReadingAttachment: Boolean,
    canSend: Boolean,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onSelectModel: (AiModelOption) -> Unit,
    onSelectRole: (AiAssistantRole) -> Unit,
    onVoiceClick: () -> Unit,
    onSend: () -> Unit
) {
    var plusMenuExpanded by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val modelShortLabel = if (selectedModel == AiModelOption.FAST) "ፈጣን" else "ብልህ"

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_minimal_composer_bar")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Box {
                IconButton(
                    onClick = { plusMenuExpanded = true },
                    enabled = !isGenerating && !isReadingAttachment,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_plus_menu_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "ፋይል ወይም አማራጭ ጨምር",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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
                    .padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ai_chat_input_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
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

            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !isGenerating) { modelMenuExpanded = true }
                        .padding(horizontal = 8.dp)
                        .testTag("ai_model_dropdown_button")
                ) {
                    Text(
                        text = modelShortLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "የሞዴል ፍጥነት ምረጥ",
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
                }
            }

            IconButton(
                onClick = onVoiceClick,
                enabled = !isGenerating,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_voice_input_button")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = "በድምጽ ጠይቅ",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_chat_send_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        isGenerating -> AiComposerSendBlue.copy(alpha = 0.85f)
                        canSend -> AiComposerSendBlue
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                    },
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
                                tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentsStrip(
    attachments: List<AiAttachment>,
    isReadingAttachment: Boolean,
    onRemove: (String) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_pending_attachments_row")
    ) {
        if (isReadingAttachment) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("በመጫን ላይ…", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        items(attachments, key = { it.id }) { attachment ->
            PendingAttachmentChip(
                attachment = attachment,
                onRemove = { onRemove(attachment.id) }
            )
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: AiAttachment,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
        ) {
            val bmp = attachment.bitmap
            if (attachment.isImage && bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Icon(
                    imageVector = if (attachment.mimeType == "application/pdf") Icons.Filled.PictureAsPdf else Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.widthIn(max = 132.dp)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = attachment.readableSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "ፋይል አስወግድ",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    isStreaming: Boolean = false,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onFollowUpClick: (String) -> Unit,
    onOpenSource: (GroundedSource) -> Unit
) {
    val isUser = message.isUser
    val containerColor = if (isUser) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val contentColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val accentColor = if (message.usedWebSearch) AuditSapphire else ComplianceEmerald
    val bubbleShape = if (isUser) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    }

    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = bubbleShape,
            modifier = Modifier.widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = when {
                                isUser -> Icons.Filled.Person
                                message.usedWebSearch -> Icons.Filled.Search
                                else -> Icons.Filled.Storage
                            },
                            contentDescription = null,
                            tint = if (isUser) contentColor else accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when {
                                isUser -> "እርስዎ"
                                isStreaming -> "በመጻፍ ላይ…"
                                message.usedWebSearch -> "መንፈሳዊ ትምህርት • የኢንተርኔት ምንጭ"
                                else -> "የወልቂጤ ዩ. ግቢ ጉባኤ ዳታቤዝ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isUser) contentColor else accentColor
                        )
                    }
                    if (!isUser && !isStreaming) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onCopy,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_ai_copy),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "ምላሹን አጋራ",
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                if (message.attachmentLabels.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(message.attachmentLabels) { label ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = contentColor.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (isUser) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    AiFormattedMessage(
                        rawText = message.text,
                        textColor = contentColor,
                        accentColor = accentColor,
                        showFollowUps = !isStreaming,
                        onFollowUpClick = onFollowUpClick
                    )
                }

                if (!isUser && message.sources.isNotEmpty()) {
                    HorizontalDivider(
                        color = contentColor.copy(alpha = 0.18f),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        text = "የተረጋገጡ ምንጮች (${message.sources.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(message.sources.take(6)) { source ->
                            AssistChip(
                                onClick = { onOpenSource(source) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = source.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 180.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantLoadingBubble() {
    Row(
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "መረጃ እየፈለገና ምላሽ እያዘጋጀ ነው…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AiErrorBanner(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_error_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    text = "የረዳት ስህተት",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) {
                    Text("ዝጋ", color = MaterialTheme.colorScheme.onErrorContainer)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("ai_retry_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("እንደገና ሞክር")
                }
            }
        }
    }
}

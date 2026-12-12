package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.ChatChannels
import com.example.data.model.GroupChatMessage
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils
import com.example.utils.SpiritualTeachingNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

private const val MAX_CHAT_FILE_BYTES: Long = 50L * 1024L * 1024L
private const val INLINE_CHAT_FILE_LIMIT_BYTES: Long = 420_000L

private data class PendingChatAttachment(
    val type: String, // "photo", "audio", "file"
    val fileName: String,
    val mimeType: String,
    val base64: String,
    val localPath: String,
    val sizeBytes: Long
)

/**
 * Real-time Group Chat Section supporting Text, Photo, Audio (up to 50 MB), and File attachments.
 * Channels:
 * - ChatChannels.SIRA_ASFETSAMI: ስራ አስፈጻሚ + Owner/Admin
 * - ChatChannels.MAEKEL_GROUP: ማዕከል / ቡድን + Owner/Admin
 */
@Composable
fun GroupChatSection(
    channel: String,
    channelTitle: String,
    channelSubtitle: String,
    profile: UserProfile,
    messages: List<GroupChatMessage>,
    canPost: Boolean,
    isOwner: Boolean,
    onSendMessage: (GroupChatMessage) -> Unit,
    onDeleteMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (!canPost) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            EmptyStateCard(
                icon = Icons.Filled.Lock,
                title = "የቡድን አባላት ብቻ",
                message = "ይህ «$channelTitle» የቡድን ውይይት ለተፈቀደላቸው የቡድን አባላት ብቻ የሚታይ ነው።"
            )
        }
        return
    }

    val channelMessages = remember(messages, channel) {
        messages
            .filter { it.channel == channel }
            .sortedBy { it.createdAt?.seconds ?: 0L }
    }

    var messageText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<PendingChatAttachment?>(null) }
    var isProcessingAttachment by remember { mutableStateOf(false) }
    var deletingMsg by remember { mutableStateOf<GroupChatMessage?>(null) }

    // Audio playback state
    var playingMessageId by remember { mutableStateOf<String?>(null) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudio() {
        runCatching {
            mediaPlayerRef.value?.stop()
            mediaPlayerRef.value?.release()
        }
        mediaPlayerRef.value = null
        playingMessageId = null
    }

    DisposableEffect(channel) {
        onDispose { stopAudio() }
    }

    // Photo Picker (Zero-permission PickMultipleVisualMedia up to 5 photos)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MediaAndExportUtils.MAX_MULTI_PHOTOS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            isProcessingAttachment = true
            scope.launch {
                val combined = withContext(Dispatchers.Default) {
                    val existing = if (pendingAttachment?.type == "photo") {
                        MediaAndExportUtils.splitBase64Images(pendingAttachment?.base64.orEmpty())
                    } else emptyList()
                    val merged = MediaAndExportUtils.compressUrisToBase64ListParallel(
                        context = context,
                        uris = uris,
                        existingImages = existing,
                        maxPhotos = MediaAndExportUtils.MAX_MULTI_PHOTOS
                    )
                    MediaAndExportUtils.joinBase64Images(merged, MediaAndExportUtils.MAX_MULTI_PHOTOS)
                }
                isProcessingAttachment = false
                if (combined.isNotBlank()) {
                    val count = MediaAndExportUtils.splitBase64Images(combined).size
                    pendingAttachment = PendingChatAttachment(
                        type = "photo",
                        fileName = if (count > 1) "${count}_photos_${System.currentTimeMillis()}.jpg" else "photo_${System.currentTimeMillis()}.jpg",
                        mimeType = "image/jpeg",
                        base64 = combined,
                        localPath = "",
                        sizeBytes = combined.length.toLong()
                    )
                } else {
                    Toast.makeText(context, "ፎቶውን ማዘጋጀት አልተቻለም", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Audio Picker (SAF OpenDocument up to 50 MB)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isProcessingAttachment = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    SpiritualTeachingNotifier.readAudioUpTo50Mb(context, uri)
                }
                isProcessingAttachment = false
                res.onSuccess { audio ->
                    pendingAttachment = PendingChatAttachment(
                        type = "audio",
                        fileName = audio.fileName,
                        mimeType = context.contentResolver.getType(uri) ?: "audio/*",
                        base64 = audio.base64,
                        localPath = audio.localPath,
                        sizeBytes = audio.sizeBytes
                    )
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "ድምፅ መጫን አልተቻለም", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // File Picker (SAF OpenDocument up to 50 MB)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isProcessingAttachment = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    readChatFileUpTo50Mb(context, uri)
                }
                isProcessingAttachment = false
                res.onSuccess { fileAtt ->
                    pendingAttachment = fileAtt
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "ፋይል መጫን አልተቻለም", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("group_chat_$channel")
    ) {
        // Channel Header Banner
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (channel == ChatChannels.SIRA_ASFETSAMI) AuditSapphire.copy(alpha = 0.16f) else ComplianceEmerald.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forum,
                            contentDescription = channelTitle,
                            tint = if (channel == ChatChannels.SIRA_ASFETSAMI) AuditSapphire else ComplianceEmerald,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = channelTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = channelSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${channelMessages.size} መልዕክቶች",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Messages Feed
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (channelMessages.isEmpty()) {
                item(key = "chat_empty_$channel") {
                    EmptyStateCard(
                        icon = Icons.Filled.Forum,
                        title = "ውይይቱ ገና አልተጀመረም",
                        message = "ጽሑፍ፣ ፎቶ፣ ድምፅ ወይም ፋይል በመላክ የቡድን ውይይት ይጀምሩ።"
                    )
                }
            } else {
                items(channelMessages, key = { it.id }) { msg ->
                    val isMine = msg.senderUid == profile.uid
                    GroupChatMessageBubble(
                        message = msg,
                        isMine = isMine,
                        isOwner = isOwner,
                        isPlayingAudio = playingMessageId == msg.id,
                        onTogglePlayAudio = {
                            if (playingMessageId == msg.id) {
                                stopAudio()
                            } else {
                                stopAudio()
                                val audioFile = resolveChatAttachmentFile(context, msg, isAudio = true)
                                if (audioFile != null && audioFile.exists()) {
                                    runCatching {
                                        val mp = MediaPlayer().apply {
                                            setDataSource(audioFile.absolutePath)
                                            setOnCompletionListener { stopAudio() }
                                            prepare()
                                            start()
                                        }
                                        mediaPlayerRef.value = mp
                                        playingMessageId = msg.id
                                    }.onFailure {
                                        Toast.makeText(context, "ድምፁን ማጫወት አልተቻለም", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "የድምፅ ፋይሉ በዚህ መሣሪያ ላይ አልተገኘም", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onOpenFile = {
                            val file = resolveChatAttachmentFile(context, msg, isAudio = false)
                            if (file != null && file.exists()) {
                                openFileViaProvider(context, file, msg.attachmentMimeType.ifBlank { "*/*" })
                            } else {
                                Toast.makeText(context, "ፋይሉ በዚህ መሣሪያ ላይ አልተገኘም", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRequestDelete = { deletingMsg = msg }
                    )
                }
            }
        }

        // Composer Bar
        if (canPost) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (isProcessingAttachment) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("ፋይል እየተዘጋጀ ነው...", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    pendingAttachment?.let { att ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val icon = when (att.type) {
                                        "photo" -> Icons.Filled.AddAPhoto
                                        "audio" -> Icons.Filled.PlayArrow
                                        else -> Icons.Filled.UploadFile
                                    }
                                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    val sizeLabel = SpiritualTeachingNotifier.formatFileSize(att.sizeBytes)
                                    Text(
                                        text = if (sizeLabel.isNotBlank()) "${att.fileName} ($sizeLabel)" else att.fileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { pendingAttachment = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "አስወግድ", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_photo_$channel")
                        ) {
                            Icon(Icons.Filled.AddAPhoto, contentDescription = "ፎቶ አያይዝ", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_audio_$channel")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "ድምፅ አያይዝ", tint = HeritageGold)
                        }
                        IconButton(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_file_$channel")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = "ፋይል አያይዝ", tint = AuditSapphire)
                        }

                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { messageText = it },
                            placeholder = { Text("መልዕክት ይጻፉ...", maxLines = 1) },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input_$channel")
                        )

                        val canSend = (messageText.isNotBlank() || pendingAttachment != null) && !isProcessingAttachment
                        FilledIconButton(
                            onClick = {
                                val att = pendingAttachment
                                onSendMessage(
                                    GroupChatMessage(
                                        channel = channel,
                                        messageType = att?.type ?: "text",
                                        text = messageText.trim(),
                                        attachmentName = att?.fileName.orEmpty(),
                                        attachmentMimeType = att?.mimeType.orEmpty(),
                                        attachmentBase64 = att?.base64.orEmpty(),
                                        attachmentLocalPath = att?.localPath.orEmpty(),
                                        attachmentSizeBytes = att?.sizeBytes ?: 0L,
                                        senderUid = profile.uid,
                                        senderName = profile.displayName.ifBlank { profile.email },
                                        senderRole = profile.role
                                    )
                                )
                                messageText = ""
                                pendingAttachment = null
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_send_btn_$channel")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ላክ")
                        }
                    }
                }
            }
        }
    }

    if (isOwner) {
        deletingMsg?.let { target ->
            AlertDialog(
                onDismissRequest = { deletingMsg = null },
                title = { Text("መልዕክቱ ይሰረዝ?") },
                text = { Text("የ${target.senderName} መልዕክት ከቡድን ውይይቱ ላይ በቋሚነት ይሰረዛል።") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteMessage(target.id)
                            deletingMsg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingMsg = null }) { Text("ይቅር") }
                }
            )
        }
    }
}

@Composable
private fun GroupChatMessageBubble(
    message: GroupChatMessage,
    isMine: Boolean,
    isOwner: Boolean,
    isPlayingAudio: Boolean,
    onTogglePlayAudio: () -> Unit,
    onOpenFile: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val bubbleColor = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val dateLabel = remember(message.createdAt) {
        message.createdAt?.toDate()?.let {
            SimpleDateFormat("MMM d • HH:mm", Locale.US).format(it)
        }.orEmpty()
    }
    val hasPhotoAttachment = message.messageType == "photo" && message.attachmentBase64.isNotBlank()

    Row(
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = bubbleColor),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isMine) 14.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 14.dp
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(min = 180.dp, max = 340.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                // Sender Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.senderName.ifBlank { "ተጠቃሚ" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val roleLabel = when (message.senderRole) {
                            UserRoles.OWNER -> "ኃላፊ"
                            UserRoles.ADMIN -> "አስተዳዳሪ"
                            UserRoles.AUDITOR -> "ኦዲተር"
                            UserRoles.SIRA_ASFETSAMI -> "ስራ አስፈጻሚ"
                            UserRoles.MAEKEL -> "ማዕከል"
                            UserRoles.VISITOR -> "ጎብኚ"
                            else -> "አባል"
                        }
                        Text(
                            text = if (dateLabel.isNotBlank()) "$roleLabel • $dateLabel" else roleLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isOwner) {
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_chat_msg_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "መልዕክት ሰርዝ",
                                tint = AlertCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Photo Attachment (supports 1 to 5 photos)
                if (hasPhotoAttachment) {
                    MultiPhotoGalleryPreview(
                        base64Images = message.attachmentBase64,
                        label = message.attachmentName.ifBlank { "የቡድን ፎቶ" }
                    )
                }

                // Audio Attachment
                if (message.messageType == "audio") {
                    Surface(
                        color = HeritageGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            FilledIconButton(
                                onClick = onTogglePlayAudio,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingAudio) Icons.Filled.Close else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlayingAudio) "አቁም" else "አጫውት"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.attachmentName.ifBlank { "የድምፅ መልዕክት" },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeStr = SpiritualTeachingNotifier.formatFileSize(message.attachmentSizeBytes)
                                Text(
                                    text = if (isPlayingAudio) "እየተጫወተ ነው..." else if (sizeStr.isNotBlank()) "ድምፅ • $sizeStr" else "የድምፅ ፋይል",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // File Attachment
                if (message.messageType == "file") {
                    Surface(
                        color = AuditSapphire.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenFile)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = "ፋይል ክፈት",
                                tint = AuditSapphire,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = message.attachmentName.ifBlank { "የተያያዘ ፋይል" },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sizeStr = SpiritualTeachingNotifier.formatFileSize(message.attachmentSizeBytes)
                                Text(
                                    text = if (sizeStr.isNotBlank()) "ለመክፈት ይንኩ • $sizeStr" else "ፋይሉን ለመክፈት ይንኩ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AuditSapphire
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = AuditSapphire,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Message Text
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun readChatFileUpTo50Mb(context: Context, uri: Uri): Result<PendingChatAttachment> {
    return try {
        val resolver = context.contentResolver
        var fileName = "document_file"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) fileName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: fileName
            }
        }
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(60).ifBlank { "file.bin" }
        val mediaDir = File(context.filesDir, "wku_media").apply { mkdirs() }
        val targetFile = File(mediaDir, "file_${System.currentTimeMillis()}_$safeName")

        var totalBytes = 0L
        val inlineBaos = ByteArrayOutputStream()
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(targetFile).use { out ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    totalBytes += read
                    if (totalBytes > MAX_CHAT_FILE_BYTES) {
                        runCatching { targetFile.delete() }
                        return Result.failure(IllegalArgumentException("ፋይሉ ከ50 ሜ.ባ በላይ ነው።"))
                    }
                    out.write(buf, 0, read)
                    if (totalBytes <= INLINE_CHAT_FILE_LIMIT_BYTES) {
                        inlineBaos.write(buf, 0, read)
                    }
                }
            }
        } ?: return Result.failure(IllegalStateException("ፋይሉን መክፈት አልተቻለም።"))

        if (totalBytes == 0L) {
            runCatching { targetFile.delete() }
            return Result.failure(IllegalArgumentException("የተመረጠው ፋይል ባዶ ነው።"))
        }

        val inlineBase64 = if (totalBytes <= INLINE_CHAT_FILE_LIMIT_BYTES) {
            Base64.encodeToString(inlineBaos.toByteArray(), Base64.NO_WRAP)
        } else {
            ""
        }

        Result.success(
            PendingChatAttachment(
                type = "file",
                fileName = fileName,
                mimeType = mimeType,
                base64 = inlineBase64,
                localPath = targetFile.absolutePath,
                sizeBytes = totalBytes
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun resolveChatAttachmentFile(context: Context, msg: GroupChatMessage, isAudio: Boolean): File? {
    if (msg.attachmentLocalPath.isNotBlank()) {
        val local = File(msg.attachmentLocalPath)
        if (local.exists() && local.length() > 0L) return local
    }
    if (msg.attachmentBase64.isNotBlank()) {
        if (isAudio) {
            return SpiritualTeachingNotifier.decodeBase64AudioToCacheFile(context, "chat_${msg.id}", msg.attachmentBase64)
        }
        return runCatching {
            val dir = File(context.cacheDir, "chat_files").apply { mkdirs() }
            val safeName = msg.attachmentName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file_${msg.id}" }
            val file = File(dir, "${msg.id.take(12)}_$safeName")
            if (!file.exists() || file.length() == 0L) {
                val bytes = Base64.decode(msg.attachmentBase64, Base64.DEFAULT)
                FileOutputStream(file).use { it.write(bytes) }
            }
            file
        }.getOrNull()
    }
    return null
}

private fun openFileViaProvider(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "ፋይሉን ክፈት"))
    }.onFailure {
        Toast.makeText(context, "ፋይሉን የሚከፍት መተግበሪያ አልተገኘም", Toast.LENGTH_SHORT).show()
    }
}

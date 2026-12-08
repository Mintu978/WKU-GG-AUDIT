package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SpiritualTeaching
import com.example.data.model.SpiritualTeachingCategories
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.SpiritualTeachingNotifier
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Top-of-Dashboard "መንፈሳዊ ትምህርቶች" (Spiritual Teachings) Section.
 * - Posted & edited by Owner and Admin; deleted by Owner only.
 * - Supports Text, Photo, Audio (embedded clip or Audio URL with inline player), and External Link.
 * - Includes 1-tap notification permission activation so new teachings pop in the phone's status bar.
 */
@Composable
fun SpiritualTeachingsTopSection(
    profile: UserProfile,
    teachings: List<SpiritualTeaching>,
    onPostTeaching: (SpiritualTeaching) -> Unit,
    onUpdateTeaching: (String, SpiritualTeaching) -> Unit,
    onDeleteTeaching: (String) -> Unit
) {
    val context = LocalContext.current
    val canPostOrEdit = profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN
    val isOwner = profile.role == UserRoles.OWNER

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingTeaching by remember { mutableStateOf<SpiritualTeaching?>(null) }
    var deletingTeaching by remember { mutableStateOf<SpiritualTeaching?>(null) }
    var showAllTeachings by remember { mutableStateOf(false) }

    // Notification bar is NOT visible to any user and notifications are ON by default.
    // On Android 13+, silently request runtime notification permission once if not yet granted.
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        SpiritualTeachingNotifier.ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !SpiritualTeachingNotifier.hasNotificationPermission(context)
        ) {
            val prefs = context.getSharedPreferences("wku_notif_auto_prompt", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("prompted_once", false)) {
                prefs.edit { putBoolean("prompted_once", true) }
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Shared MediaPlayer state so only 1 teaching plays audio at a time
    var playingTeachingId by remember { mutableStateOf<String?>(null) }
    var audioPreparingId by remember { mutableStateOf<String?>(null) }
    var audioErrorMessage by remember { mutableStateOf<String?>(null) }
    val activePlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudio() {
        runCatching {
            activePlayer.value?.stop()
            activePlayer.value?.release()
        }
        activePlayer.value = null
        playingTeachingId = null
        audioPreparingId = null
    }

    DisposableEffect(Unit) {
        onDispose { stopAudio() }
    }

    val playbackScope = rememberCoroutineScope()

    fun toggleAudioPlayback(teaching: SpiritualTeaching) {
        audioErrorMessage = null
        if (playingTeachingId == teaching.id || audioPreparingId == teaching.id) {
            stopAudio()
            return
        }
        stopAudio()

        val hasLocalBase64 = teaching.audioBase64.isNotBlank()
        val localFile = teaching.audioLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        val audioUrl = teaching.audioUrl.trim()
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnCompletionListener {
                stopAudio()
            }
            setOnErrorListener { _, _, _ ->
                stopAudio()
                audioErrorMessage = "ድምፁን ማጫወት አልተቻለም።"
                true
            }
        }
        activePlayer.value = mp
        audioPreparingId = teaching.id

        try {
            if (hasLocalBase64) {
                playbackScope.launch {
                    val cachedFile = withContext(Dispatchers.IO) {
                        SpiritualTeachingNotifier.decodeBase64AudioToCacheFile(
                            context = context,
                            teachingId = teaching.id,
                            base64 = teaching.audioBase64
                        )
                    }
                    if (activePlayer.value !== mp) return@launch
                    if (cachedFile == null) {
                        stopAudio()
                        audioErrorMessage = "የድምፅ ፋይሉን መክፈት አልተቻለም።"
                        return@launch
                    }
                    try {
                        mp.setDataSource(cachedFile.absolutePath)
                        mp.setOnPreparedListener { player ->
                            if (activePlayer.value === player) {
                                audioPreparingId = null
                                playingTeachingId = teaching.id
                                player.start()
                            }
                        }
                        mp.prepareAsync()
                    } catch (_: Exception) {
                        stopAudio()
                        audioErrorMessage = "የድምፅ ፋይሉን ማጫወት አልተቻለም።"
                    }
                }
            } else if (localFile != null) {
                mp.setDataSource(localFile.absolutePath)
                mp.setOnPreparedListener { player ->
                    if (activePlayer.value === player) {
                        audioPreparingId = null
                        playingTeachingId = teaching.id
                        player.start()
                    }
                }
                mp.prepareAsync()
            } else if (audioUrl.startsWith("http://") || audioUrl.startsWith("https://")) {
                mp.setDataSource(audioUrl)
                mp.setOnPreparedListener { player ->
                    audioPreparingId = null
                    playingTeachingId = teaching.id
                    player.start()
                }
                mp.prepareAsync()
            } else {
                stopAudio()
                audioErrorMessage = "የድምፅ ፋይሉ በዚህ ስልክ ላይ የለም፤ የድምፅ ሊንክ (URL) ካለ ይክፈቱ።"
            }
        } catch (_: Exception) {
            stopAudio()
            if (audioUrl.startsWith("http://") || audioUrl.startsWith("https://")) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, audioUrl.toUri()))
                }.onFailure {
                    audioErrorMessage = "የድምፅ ሊንኩን መክፈት አልተቻለም።"
                }
            } else {
                audioErrorMessage = "ድምፁን ማጫወት አልተቻለም።"
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("spiritual_teachings_section")
    ) {
        SectionHeader(
            title = "መንፈሳዊ ትምህርቶች (${teachings.size})",
            subtitle = "ጽሑፍ፣ ድምፅ፣ ፎቶ እና ሊንክ",
            actionLabel = if (canPostOrEdit) "+ አዲስ ትምህርት" else null,
            onAction = if (canPostOrEdit) {
                {
                    editingTeaching = null
                    showEditorDialog = true
                }
            } else null
        )

        // Notification permission banner intentionally hidden for all users (notifications enabled by default)

        audioErrorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.labelSmall,
                color = AlertCrimson
            )
        }

        if (teachings.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Filled.AutoAwesome,
                title = "መንፈሳዊ ትምህርት ገና አልተለጠፈም",
                message = if (canPostOrEdit) {
                    "የኦዲት ክፍል ኃላፊና አስተዳዳሪዎች የጽሑፍ፣ ድምፅ፣ ፎቶ እና ሊንክ መንፈሳዊ ትምህርቶችን እዚህ መለጠፍ ይችላሉ።"
                } else {
                    "በኦዲት ክፍል ኃላፊና አስተዳዳሪዎች የሚለጠፉ መንፈሳዊ ትምህርቶች እዚህ ይታያሉ።"
                },
                actionLabel = if (canPostOrEdit) "+ የመጀመሪያውን ትምህርት ለጥፍ" else null,
                onAction = if (canPostOrEdit) {
                    {
                        editingTeaching = null
                        showEditorDialog = true
                    }
                } else null
            )
        } else {
            val visibleList = if (showAllTeachings) teachings else teachings.take(3)
            visibleList.forEach { teaching ->
                SpiritualTeachingCard(
                    teaching = teaching,
                    canEdit = canPostOrEdit,
                    canDelete = isOwner,
                    isPlaying = playingTeachingId == teaching.id,
                    isPreparing = audioPreparingId == teaching.id,
                    onToggleAudio = { toggleAudioPlayback(teaching) },
                    onOpenLink = { url ->
                        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, normalized.toUri()))
                        }
                    },
                    onEdit = {
                        editingTeaching = teaching
                        showEditorDialog = true
                    },
                    onDelete = { deletingTeaching = teaching }
                )
            }
            if (teachings.size > 3) {
                OutlinedButton(
                    onClick = { showAllTeachings = !showAllTeachings },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_all_teachings_btn")
                ) {
                    Icon(
                        imageVector = if (showAllTeachings) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (showAllTeachings) "ጥቂት ብቻ አሳይ" else "ሁሉንም መንፈሳዊ ትምህርቶች እይ (${teachings.size})"
                    )
                }
            }
        }
    }

    if (showEditorDialog) {
        SpiritualTeachingEditorDialog(
            initial = editingTeaching,
            authorName = profile.displayName,
            authorRole = profile.role,
            onDismiss = {
                showEditorDialog = false
                editingTeaching = null
            },
            onSave = { item ->
                val existing = editingTeaching
                if (existing != null && existing.id.isNotBlank()) {
                    onUpdateTeaching(existing.id, item)
                } else {
                    onPostTeaching(item)
                }
                showEditorDialog = false
                editingTeaching = null
            }
        )
    }

    deletingTeaching?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTeaching = null },
            title = { Text("ትምህርቱ ይሰረዝ?") },
            text = { Text("«${target.title}» ከመንፈሳዊ ትምህርቶች ዝርዝር ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        if (playingTeachingId == target.id) stopAudio()
                        onDeleteTeaching(target.id)
                        deletingTeaching = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_teaching_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingTeaching = null }) { Text("ይቅር") }
            }
        )
    }
}

@Composable
private fun SpiritualTeachingCard(
    teaching: SpiritualTeaching,
    canEdit: Boolean,
    canDelete: Boolean,
    isPlaying: Boolean,
    isPreparing: Boolean,
    onToggleAudio: () -> Unit,
    onOpenLink: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember(teaching.id) { mutableStateOf(false) }
    val decodedImage = rememberDecodedBase64Bitmap(teaching.photoBase64)
    val hasAudio = teaching.audioBase64.isNotBlank() ||
        teaching.audioLocalPath.isNotBlank() ||
        teaching.audioUrl.isNotBlank()
    val hasLink = teaching.linkUrl.isNotBlank()

    PortalCard(accentColor = HeritageGold) {
        // Header: Category + Author + Edit/Delete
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
                StatusPill(
                    text = teaching.category.ifBlank { "ትምህርተ ሃይማኖት" },
                    containerColor = HeritageGold.copy(alpha = 0.18f),
                    contentColor = HeritageGold
                )
                StatusPill(
                    text = if (teaching.authorRole == UserRoles.OWNER) "ኃላፊ" else "አስተዳዳሪ",
                    containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                    contentColor = ComplianceEmerald
                )
            }
            if (canEdit || canDelete) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canEdit) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("edit_teaching_${teaching.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "ትምህርት አስተካክል",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_teaching_${teaching.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "ትምህርት ሰርዝ",
                                tint = AlertCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = teaching.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "ያዘጋጀው፡ ${teaching.authorName.ifBlank { "የኦዲት ክፍል" }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Photo
        if (decodedImage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Image(
                bitmap = decodedImage,
                contentDescription = teaching.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 230.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }

        // Body Text
        if (teaching.bodyText.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = teaching.bodyText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis
            )
            if (teaching.bodyText.length > 180) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(if (expanded) "ቀንስ" else "ሙሉውን አንብብ")
                }
            }
        }

        // Inline Audio Player Bar
        if (hasAudio) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    FilledIconButton(
                        onClick = onToggleAudio,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("play_teaching_audio_${teaching.id}")
                    ) {
                        when {
                            isPreparing -> CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            isPlaying -> Icon(Icons.Filled.Close, contentDescription = "ድምፅ አቁም")
                            else -> Icon(Icons.Filled.PlayArrow, contentDescription = "ድምፅ አጫውት")
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = teaching.audioFileName.ifBlank { "የድምፅ መንፈሳዊ ትምህርት" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sizeTag = SpiritualTeachingNotifier.formatFileSize(teaching.audioFileSizeBytes)
                        Text(
                            text = when {
                                isPreparing -> "ድምፁን በመጫን ላይ…"
                                isPlaying -> "በመጫወት ላይ… (ለማቆም ይንኩ)"
                                sizeTag.isNotBlank() -> "ለማዳመጥ ይንኩ • $sizeTag"
                                else -> "ለማዳመጥ ይንኩ"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (teaching.audioUrl.isNotBlank()) {
                        TextButton(
                            onClick = { onOpenLink(teaching.audioUrl) },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("ክፈት", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // External Link Button
        if (hasLink) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onOpenLink(teaching.linkUrl) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_teaching_link_${teaching.id}")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = teaching.linkLabel.ifBlank { teaching.linkUrl },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = AuditSapphire
                )
            }
        }
    }
}

@Composable
private fun SpiritualTeachingEditorDialog(
    initial: SpiritualTeaching?,
    authorName: String,
    authorRole: String,
    onDismiss: () -> Unit,
    onSave: (SpiritualTeaching) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category?.ifBlank { SpiritualTeachingCategories.ALL.first() } ?: SpiritualTeachingCategories.ALL.first()) }
    var bodyText by remember(initial) { mutableStateOf(initial?.bodyText.orEmpty()) }
    var photoBase64 by remember(initial) { mutableStateOf(initial?.photoBase64.orEmpty()) }
    var audioUrl by remember(initial) { mutableStateOf(initial?.audioUrl.orEmpty()) }
    var audioBase64 by remember(initial) { mutableStateOf(initial?.audioBase64.orEmpty()) }
    var audioLocalPath by remember(initial) { mutableStateOf(initial?.audioLocalPath.orEmpty()) }
    var audioFileName by remember(initial) { mutableStateOf(initial?.audioFileName.orEmpty()) }
    var audioFileSizeBytes by remember(initial) { mutableStateOf(initial?.audioFileSizeBytes ?: 0L) }
    var linkUrl by remember(initial) { mutableStateOf(initial?.linkUrl.orEmpty()) }
    var linkLabel by remember(initial) { mutableStateOf(initial?.linkLabel.orEmpty()) }
    var audioPickError by remember { mutableStateOf<String?>(null) }
    var readingAudio by remember { mutableStateOf(false) }

    // Zero-permission SAF picker for audio files up to 50 MB
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            readingAudio = true
            audioPickError = null
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    SpiritualTeachingNotifier.readAudioUpTo50Mb(context, uri)
                }
                readingAudio = false
                res.onSuccess { read ->
                    audioBase64 = read.base64
                    audioLocalPath = read.localPath
                    audioFileName = read.fileName
                    audioFileSizeBytes = read.sizeBytes
                }.onFailure { err ->
                    audioPickError = err.localizedMessage ?: "የድምፅ ፋይሉን ማንበብ አልተቻለም።"
                }
            }
        }
    }

    val hasAudioAttached = audioBase64.isNotBlank() || audioLocalPath.isNotBlank()
    val hasAnyContent = bodyText.isNotBlank() || photoBase64.isNotBlank() ||
        hasAudioAttached || audioUrl.isNotBlank() || linkUrl.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 600.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = if (initial != null) "መንፈሳዊ ትምህርት አስተካክል" else "አዲስ መንፈሳዊ ትምህርት ለጥፍ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "ዝጋ")
                    }
                }
                HorizontalDivider()

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("የትምህርቱ ርዕስ *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teaching_title_input")
                    )

                    Text("ምድብ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SpiritualTeachingCategories.ALL) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = bodyText,
                        onValueChange = { bodyText = it },
                        label = { Text("መንፈሳዊ ትምህርት ጽሑፍ") },
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teaching_body_input")
                    )

                    // Photo Picker (Zero-permission)
                    PhotoAttachmentPicker(
                        label = "ፎቶ አያይዝ",
                        base64Image = photoBase64,
                        onImagePicked = { photoBase64 = it },
                        testTag = "teaching_photo_picker"
                    )

                    HorizontalDivider()
                    Text("ድምፅ (ፋይል ወይም ሊንክ)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            enabled = !readingAudio,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("teaching_pick_audio_btn")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    readingAudio -> "በመጫን ላይ…"
                                    audioFileName.isNotBlank() && hasAudioAttached -> {
                                        val sz = SpiritualTeachingNotifier.formatFileSize(audioFileSizeBytes)
                                        if (sz.isNotBlank()) "$audioFileName ($sz)" else audioFileName
                                    }
                                    else -> "የድምፅ ፋይል ምረጥ (እስከ 50 MB)"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hasAudioAttached) {
                            IconButton(
                                onClick = {
                                    audioBase64 = ""
                                    audioLocalPath = ""
                                    audioFileName = ""
                                    audioFileSizeBytes = 0L
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "ድምፅ አስወግድ", tint = AlertCrimson)
                            }
                        }
                    }
                    audioPickError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                    }

                    OutlinedTextField(
                        value = audioUrl,
                        onValueChange = { audioUrl = it },
                        label = { Text("የድምፅ ሊንክ (ለረዥም ትምህርት)") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider()
                    Text("ተጨማሪ ሊንክ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("የሊንክ አድራሻ") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = linkLabel,
                        onValueChange = { linkLabel = it },
                        label = { Text("የሊንኩ ስም") },
                        placeholder = { Text("ለምሳሌ፡ ሙሉ ስብከቱን ይመልከቱ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("ይቅር") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                SpiritualTeaching(
                                    id = initial?.id.orEmpty(),
                                    title = title.trim(),
                                    category = category,
                                    bodyText = bodyText.trim(),
                                    photoBase64 = photoBase64,
                                    audioUrl = audioUrl.trim(),
                                    audioBase64 = audioBase64,
                                    audioLocalPath = audioLocalPath,
                                    audioFileName = audioFileName.trim(),
                                    audioFileSizeBytes = audioFileSizeBytes,
                                    linkUrl = linkUrl.trim(),
                                    linkLabel = linkLabel.trim(),
                                    authorName = initial?.authorName?.ifBlank { authorName } ?: authorName,
                                    authorRole = initial?.authorRole?.ifBlank { authorRole } ?: authorRole
                                )
                            )
                        },
                        enabled = title.isNotBlank() && hasAnyContent && !readingAudio,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("save_spiritual_teaching_btn")
                    ) {
                        Text(if (initial != null) "አዘምን" else "ለጥፍ")
                    }
                }
            }
        }
    }
}

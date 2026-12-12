package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Memory-cached, main-thread-safe Base64 image decoder.
 * Returns immediately in 0ms on LRU cache hit; decodes misses on Dispatchers.Default.
 */
@Composable
fun rememberDecodedBase64Bitmap(base64: String): ImageBitmap? {
    if (base64.isBlank()) return null
    val fastKey = remember(base64) { MediaAndExportUtils.fastImageCacheKey(base64) }
    val cached = remember(fastKey) { MediaAndExportUtils.getCachedDecodedBitmapByKey(fastKey) }
    if (cached != null) return cached
    val decoded by produceState<ImageBitmap?>(initialValue = null, fastKey) {
        value = withContext(Dispatchers.Default) {
            MediaAndExportUtils.decodeBase64ToImageBitmap(base64)
        }
    }
    return decoded
}

@Composable
fun FellowshipLogoImage(
    customLogoBase64: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = rememberDecodedBase64Bitmap(customLogoBase64)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap,
                contentDescription = stringResource(R.string.cd_fellowship_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_fellowship_logo),
                contentDescription = stringResource(R.string.cd_fellowship_logo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
            )
        }
    }
}

/**
 * Persistent Institutional Header displaying the mandatory 3-line official Amharic header,
 * Fellowship Logo, Fiscal Year badge, Theme Toggle, and User Role badge.
 */
@Composable
fun OfficialInstitutionalHeader(
    fiscalYear: String,
    customLogoBase64: String,
    profile: UserProfile?,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onOpenAdmin: (() -> Unit)? = null,
    isAdminSelected: Boolean = false,
    unreadNotificationCount: Int = 0,
    onOpenNotifications: (() -> Unit)? = null,
    isNotificationsSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Line 1: Ceremonial Orthodox Invocation
            Text(
                text = stringResource(R.string.header_invocation),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.15.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FellowshipLogoImage(customLogoBase64 = customLogoBase64, size = 42.dp)
                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.header_institution),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.header_department),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                // Notification Center Bell with live unread badge (48dp touch target)
                if (onOpenNotifications != null) {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("header_open_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge(
                                        containerColor = AlertCrimson,
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString(),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = "ማሳወቂያዎች",
                                tint = if (isNotificationsSelected || unreadNotificationCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                // Theme Toggle Button (48dp touch target)
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                // Admin Governance Panel Button for Owner/Admin (48dp touch target)
                if (onOpenAdmin != null) {
                    IconButton(
                        onClick = onOpenAdmin,
                        modifier = Modifier.testTag("header_open_admin_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isAdminSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = stringResource(R.string.nav_admin),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // User Profile Button (48dp touch target)
                if (onOpenProfile != null) {
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier.testTag("header_open_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = stringResource(R.string.cd_open_profile),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (profile != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    onClick = { onOpenProfile?.invoke() },
                    enabled = onOpenProfile != null,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("header_user_profile_bar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (profile.role == UserRoles.AUDITOR && profile.assignedGroup.isNotBlank()) {
                                Text(
                                    text = "ቡድን፡ ${profile.assignedGroup}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ComplianceEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        RoleBadge(role = profile.role)
                    }
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
fun RoleBadge(role: String) {
    val (label, bg, fg) = when (role) {
        UserRoles.OWNER -> Triple("ኃላፊ", HeritageGold.copy(alpha = 0.16f), HeritageGold)
        UserRoles.ADMIN -> Triple("አስተዳዳሪ", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        UserRoles.AUDITOR -> Triple("ኦዲተር", ComplianceEmerald.copy(alpha = 0.16f), ComplianceEmerald)
        UserRoles.SIRA_ASFETSAMI -> Triple("ሥራ አስፈጻሚ", AuditSapphire.copy(alpha = 0.16f), AuditSapphire)
        UserRoles.MAEKEL -> Triple("ማዕከል", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        else -> Triple("ጎብኚ", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    StatusPill(text = label, containerColor = bg, contentColor = fg)
}

@Composable
fun RiskBadge(risk: String) {
    val (label, color) = when (risk) {
        "high" -> "ከፍተኛ ስጋት" to AlertCrimson
        "medium" -> "መካከለኛ" to HeritageGold
        else -> "ዝቅተኛ" to ComplianceEmerald
    }
    StatusPill(text = label, containerColor = color.copy(alpha = 0.16f), contentColor = color)
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PortalCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = accentColor?.copy(alpha = 0.28f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    PortalCard(modifier = modifier, accentColor = accentColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = accentColor.copy(alpha = 0.12f),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(7.dp)
                        .size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(if (subtitle.isNullOrBlank()) 20.dp else 30.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * Zero-permission Android Photo Picker supporting multiple photos (up to [maxPhotos])
 * with compressed thumbnail gallery, per-photo removal, and full-screen tap-to-zoom preview.
 * Stores photos backward-compatibly in a single Base64-encoded string via [MediaAndExportUtils.joinBase64Images].
 */
@Composable
fun PhotoAttachmentPicker(
    label: String,
    base64Image: String,
    onImagePicked: (String) -> Unit,
    testTag: String = "photo_picker_button",
    allowMultiple: Boolean = true,
    maxPhotos: Int = MediaAndExportUtils.MAX_MULTI_PHOTOS
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val effectiveMax = if (allowMultiple) maxPhotos.coerceIn(2, MediaAndExportUtils.MAX_MULTI_PHOTOS) else 1
    val photos = remember(base64Image) { MediaAndExportUtils.splitBase64Images(base64Image) }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var zoomedPhoto by remember { mutableStateOf<String?>(null) }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = effectiveMax.coerceAtLeast(2))
    ) { uris ->
        if (uris.isNotEmpty()) {
            isProcessing = true
            errorMessage = null
            scope.launch {
                val combined = withContext(Dispatchers.Default) {
                    MediaAndExportUtils.compressUrisToBase64ListParallel(
                        context = context,
                        uris = uris,
                        existingImages = photos,
                        maxPhotos = effectiveMax
                    )
                }
                isProcessing = false
                if (combined.size > photos.size) {
                    onImagePicked(MediaAndExportUtils.joinBase64Images(combined))
                } else {
                    errorMessage = "የተመረጡትን ፎቶዎች ማንበብ አልተቻለም። እባክዎ ሌላ ፎቶ ይሞክሩ።"
                }
            }
        }
    }

    val singleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            errorMessage = null
            scope.launch {
                val encoded = withContext(Dispatchers.Default) {
                    MediaAndExportUtils.compressUriToBase64(context, uri)
                }
                isProcessing = false
                if (!encoded.isNullOrBlank()) {
                    onImagePicked(encoded)
                } else {
                    errorMessage = "ፎቶውን ማንበብ አልተቻለም። እባክዎ ሌላ ፎቶ ይሞክሩ።"
                }
            }
        }
    }

    val canAddMore = !allowMultiple || photos.size < effectiveMax

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                errorMessage = null
                if (allowMultiple && effectiveMax > 1) {
                    multiLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else {
                    singleLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            },
            enabled = !isProcessing && canAddMore,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("ፎቶ እየተዘጋጀ ነው...")
            } else {
                Icon(
                    imageVector = Icons.Filled.AddAPhoto,
                    contentDescription = label,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val buttonText = when {
                    !allowMultiple && photos.isNotEmpty() -> "$label (ተያይዟል ✓)"
                    !allowMultiple -> label
                    photos.isEmpty() -> "$label (ብዙ ፎቶዎችን መምረጥ ይቻላል)"
                    photos.size >= effectiveMax -> "$label (${photos.size}/$effectiveMax ፎቶዎች ✓)"
                    else -> "+ ተጨማሪ ፎቶ ጨምር (${photos.size}/$effectiveMax)"
                }
                Text(buttonText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = AlertCrimson
            )
        }

        if (photos.isNotEmpty()) {
            MultiPhotoGalleryPreview(
                base64Images = base64Image,
                label = label,
                onPhotoClick = { zoomedPhoto = it },
                onRemovePhoto = { indexToRemove ->
                    val remaining = photos.filterIndexed { idx, _ -> idx != indexToRemove }
                    onImagePicked(MediaAndExportUtils.joinBase64Images(remaining))
                }
            )
        }
    }

    zoomedPhoto?.let { photo ->
        val bmp = rememberDecodedBase64Bitmap(photo)
        AlertDialog(
            onDismissRequest = { zoomedPhoto = null },
            title = { Text(label) },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 420.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { zoomedPhoto = null }) { Text("ዝጋ") }
            }
        )
    }
}

/**
 * Reusable thumbnail strip for viewing single or multiple Base64 photos stored via
 * [MediaAndExportUtils.joinBase64Images], with optional per-photo delete action.
 */
@Composable
fun MultiPhotoGalleryPreview(
    base64Images: String,
    label: String = "ፎቶ",
    onPhotoClick: (String) -> Unit = {},
    onRemovePhoto: ((Int) -> Unit)? = null
) {
    val photos = remember(base64Images) { MediaAndExportUtils.splitBase64Images(base64Images) }
    if (photos.isEmpty()) return

    if (photos.size == 1 && onRemovePhoto == null) {
        val singleBmp = rememberDecodedBase64Bitmap(photos.first())
        if (singleBmp != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable { onPhotoClick(photos.first()) }
            ) {
                Image(
                    bitmap = singleBmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsIndexed(
            items = photos,
            key = { idx, b64 -> "${idx}_${MediaAndExportUtils.fastImageCacheKey(b64)}" },
            contentType = { _, _ -> "photo_thumb" }
        ) { idx, b64 ->
            val thumbBmp = rememberDecodedBase64Bitmap(b64)
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 112.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable { onPhotoClick(b64) }
            ) {
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp,
                        contentDescription = "$label ${idx + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddAPhoto,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Photo index pill
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                ) {
                    Text(
                        text = "${idx + 1}/${photos.size}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }

                if (onRemovePhoto != null) {
                    Surface(
                        color = AlertCrimson.copy(alpha = 0.92f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(28.dp)
                            .clickable { onRemovePhoto(idx) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "ፎቶ አስወግድ",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    PortalCard {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

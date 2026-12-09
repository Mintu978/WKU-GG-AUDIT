package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppNotificationItem
import com.example.data.model.NotificationCategories
import com.example.data.model.NotificationPreferences
import com.example.notifications.NotificationPreferencesStore
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * In-App Notification Center (Telegram/Instagram-style Activity Feed):
 * - Categorized tabs (All, Messages, Notices/Activity, Security)
 * - Unread indicator dots, relative Amharic timestamps, Mark All Read
 * - Tap-to-deep-link with cross-device read synchronization
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsCenterScreen(
    notifications: List<AppNotificationItem>,
    preferences: NotificationPreferences,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onMarkRead: (AppNotificationItem) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (String) -> Unit,
    onOpenDeepLink: (route: String, channel: String, targetId: String) -> Unit
) {
    BackHandler(onBack = onBack)

    val visibleByPref = remember(notifications, preferences) {
        notifications.filter { NotificationPreferencesStore.isInAppEnabledForCategory(preferences, it.category) }
    }
    val unreadTotal = remember(visibleByPref) { visibleByPref.count { !it.read } }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "ሁሉም" to null,
        "መልዕክቶች" to NotificationCategories.DIRECT_MESSAGE,
        "ማስታወቂያዎች" to NotificationCategories.SOCIAL_INTERACTION,
        "ደህንነት" to NotificationCategories.SYSTEM_SECURITY
    )

    val filtered = remember(visibleByPref, selectedTab) {
        val cat = tabs.getOrNull(selectedTab)?.second
        if (cat == null) visibleByPref else visibleByPref.filter { it.category == cat }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ማሳወቂያዎች", fontWeight = FontWeight.Bold)
                        if (unreadTotal > 0) {
                            StatusPill(
                                text = "$unreadTotal አዲስ",
                                containerColor = AlertCrimson.copy(alpha = 0.16f),
                                contentColor = AlertCrimson
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("notifications_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                },
                actions = {
                    if (unreadTotal > 0) {
                        IconButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier.testTag("notifications_mark_all_read_btn")
                        ) {
                            Icon(
                                Icons.Filled.Done,
                                contentDescription = "ሁሉንም ተነብቧል በል",
                                tint = ComplianceEmerald
                            )
                        }
                    }
                    if (onOpenSettings != null) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("notifications_settings_btn")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "የማሳወቂያ ቅንብሮች")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { idx, (label, cat) ->
                    val count = if (cat == null) unreadTotal else visibleByPref.count { !it.read && it.category == cat }
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = if (count > 0) "$label ($count)" else label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier.testTag("notif_tab_$idx")
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    EmptyStateCard(
                        icon = Icons.Filled.Notifications,
                        title = "ምንም አዲስ ማሳወቂያ የለም",
                        message = "አዲስ መልዕክቶች፣ ማስታወቂያዎች እና የደህንነት ማንቂያዎች ሲደርሱ እዚህ በቀጥታ ይታያሉ።",
                        actionLabel = if (onOpenSettings != null) "የማሳወቂያ ቅንብሮች" else null,
                        onAction = onOpenSettings
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id.ifBlank { "${it.title}_${it.createdAt?.seconds}" } }) { item ->
                        NotificationFeedCard(
                            item = item,
                            onClick = {
                                if (!item.read) onMarkRead(item)
                                onOpenDeepLink(
                                    item.deepLinkRoute.ifBlank { "dashboard" },
                                    item.deepLinkChannel,
                                    item.deepLinkTargetId
                                )
                            },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationFeedCard(
    item: AppNotificationItem,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val (icon, accent, catLabel) = notificationCategoryVisuals(item.category)
    val bgColor = if (!item.read) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
    val borderColor = if (!item.read) accent.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notif_item_${item.id}")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = catLabel,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!item.read) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                    Text(
                        text = item.title.ifBlank { catLabel },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (!item.read) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatRelativeAmharicTime(item.createdAt?.seconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (item.body.isNotBlank()) {
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildString {
                            append(catLabel)
                            if (item.senderName.isNotBlank()) append(" • ${item.senderName}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    if (item.id.isNotBlank()) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "አስወግድ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun notificationCategoryVisuals(category: String): Triple<ImageVector, Color, String> = when (category) {
    NotificationCategories.DIRECT_MESSAGE -> Triple(Icons.Filled.Forum, ComplianceEmerald, "መልዕክት")
    NotificationCategories.SYSTEM_SECURITY -> Triple(Icons.Filled.GppMaybe, AlertCrimson, "ደህንነት")
    NotificationCategories.DIGEST_SILENT -> Triple(Icons.Filled.Description, HeritageGold, "ማጠቃለያ")
    else -> Triple(Icons.Filled.Notifications, AuditSapphire, "ማስታወቂያ")
}

private fun formatRelativeAmharicTime(epochSeconds: Long?): String {
    if (epochSeconds == null || epochSeconds <= 0L) return "አሁን"
    val diffSec = ((System.currentTimeMillis() / 1000L) - epochSeconds).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "አሁን"
        diffSec < 3600L -> "ከ${diffSec / 60L} ደቂቃ"
        diffSec < 86_400L -> "ከ${diffSec / 3600L} ሰዓት"
        else -> "ከ${diffSec / 86_400L} ቀን"
    }
}

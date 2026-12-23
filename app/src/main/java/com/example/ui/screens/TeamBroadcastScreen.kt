package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

private enum class TeamTabKey(val label: String) {
    AUDIT_GROUPS("5.1 ቡድኖች"),
    EXECUTIVE_ROSTER("ስራ አስፈጻሚ"),
    EXEC_AND_MAEKEL_ROSTER("ቡድን (ስራ አስፈጻሚ + ማዕከል)"),
    NOTICES("ማስታወቂያ"),
    EXEC_CHAT("ስራ አስፈጻሚ ቻት"),
    AI_CHAT("ብልህ ረዳት")
}

/**
 * Module 5: Role-Scoped Teams (ቡድን), Separate Announcement Terminals (ማስታወቂያ),
 * Executive Group Chat (ስራ አስፈጻሚ ቻት), and AI Assistant (ብልህ ረዳት — replacing የማዕከልና ኦዲት ውይይት).
 */
@Composable
fun TeamBroadcastScreen(
    fiscalYear: String,
    profile: UserProfile,
    teamRosters: List<TeamRosterMember>,
    allUsers: List<UserProfile>,
    broadcasts: List<BroadcastNotice>,
    groupChatMessages: List<GroupChatMessage>,
    portalContextSummary: String = "",
    openAiChatTrigger: Int = 0,
    onShowSnackbar: (String) -> Unit = {},
    onSaveTeamMember: (TeamRosterMember) -> Unit,
    onDeleteTeamMember: (String) -> Unit,
    onRenameTeamGroup: (memberIds: List<String>, newGroupTitle: String) -> Unit,
    onLoadOfficialAuditGroups: () -> Unit,
    onPublishBroadcast: (title: String, message: String, target: String, priority: String, attachment: String, author: String) -> Unit,
    onAcknowledgeBroadcast: (id: String, readBy: List<String>) -> Unit,
    onDeleteBroadcast: (id: String) -> Unit,
    onSendGroupChatMessage: (GroupChatMessage) -> Unit,
    onDeleteGroupChatMessage: (String) -> Unit
) {
    val isOwner = profile.role == UserRoles.OWNER
    val canManage = isOwner || profile.role == UserRoles.ADMIN

    val canAccessExecChat = remember(profile.role, profile.status, profile.serviceDepartment, profile.department, profile.assignedGroup) {
        UserRoles.canAccessExecutiveChat(profile)
    }

    val visibleTabs = remember(profile.role, canAccessExecChat) {
        when (profile.role) {
            UserRoles.SIRA_ASFETSAMI -> listOf(
                TeamTabKey.EXECUTIVE_ROSTER,
                TeamTabKey.NOTICES,
                TeamTabKey.EXEC_CHAT,
                TeamTabKey.AI_CHAT
            )
            UserRoles.MAEKEL -> listOfNotNull(
                TeamTabKey.EXEC_AND_MAEKEL_ROSTER,
                TeamTabKey.NOTICES,
                if (canAccessExecChat) TeamTabKey.EXEC_CHAT else null,
                TeamTabKey.AI_CHAT
            )
            UserRoles.AUDITOR -> listOfNotNull(
                TeamTabKey.AUDIT_GROUPS,
                TeamTabKey.NOTICES,
                if (canAccessExecChat) TeamTabKey.EXEC_CHAT else null,
                TeamTabKey.AI_CHAT
            )
            UserRoles.OWNER -> listOf(
                TeamTabKey.AUDIT_GROUPS,
                TeamTabKey.NOTICES,
                TeamTabKey.EXEC_CHAT,
                TeamTabKey.AI_CHAT
            )
            UserRoles.ADMIN -> listOfNotNull(
                TeamTabKey.AUDIT_GROUPS,
                TeamTabKey.NOTICES,
                if (canAccessExecChat) TeamTabKey.EXEC_CHAT else null,
                TeamTabKey.AI_CHAT
            )
            else -> listOf(
                TeamTabKey.NOTICES,
                TeamTabKey.AI_CHAT
            )
        }
    }

    var activeTabIndex by remember(profile.role) { mutableIntStateOf(0) }
    LaunchedEffect(openAiChatTrigger, visibleTabs) {
        if (openAiChatTrigger > 0) {
            val aiIdx = visibleTabs.indexOf(TeamTabKey.AI_CHAT)
            if (aiIdx >= 0) {
                activeTabIndex = aiIdx
            }
        }
    }
    val safeIndex = activeTabIndex.coerceIn(0, visibleTabs.lastIndex)

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = safeIndex,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            visibleTabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = safeIndex == idx,
                    onClick = { activeTabIndex = idx },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("team_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (visibleTabs[safeIndex]) {
            TeamTabKey.AUDIT_GROUPS -> AuditGroupRosterTab(
                fiscalYear = fiscalYear,
                canManage = canManage,
                isOwner = isOwner,
                teamRosters = teamRosters,
                onSaveTeamMember = onSaveTeamMember,
                onDeleteTeamMember = onDeleteTeamMember,
                onRenameTeamGroup = onRenameTeamGroup,
                onLoadOfficialAuditGroups = onLoadOfficialAuditGroups
            )

            TeamTabKey.EXECUTIVE_ROSTER -> {
                val execEntries = teamRosters.filter { entry ->
                    entry.section == "sira_asfetsami" ||
                        entry.batchDepartment.contains("ስራ አስፈጻሚ") ||
                        entry.batchDepartment.contains("ሥራ አስፈጻሚ") ||
                        entry.batchDepartment.contains("ጽሕፈት ቤት") ||
                        entry.roleTitle.contains("ስራ አስፈጻሚ") ||
                        entry.roleTitle.contains("ሥራ አስፈጻሚ")
                }
                val directMembers = buildList {
                    allUsers.filter { it.role == UserRoles.SIRA_ASFETSAMI && it.status == UserStatuses.APPROVED }
                        .forEach { add(it) }
                    if (profile.role == UserRoles.SIRA_ASFETSAMI && none { it.uid == profile.uid }) {
                        add(profile)
                    }
                }
                val memberKeys = directMembers.map { it.displayName.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                val dedupedEntries = execEntries.filterNot { entry ->
                    val entryName = entry.memberNamePlaceholder.trim().lowercase()
                    entryName.isNotBlank() && entryName in memberKeys
                }
                RoleScopedLeadershipRosterTab(
                    title = "የግቢ ጉባኤ ስራ አስፈጻሚ ቡድን",
                    subtitle = "የስራ አስፈጻሚ አባላት እና የአገልግሎት ኃላፊነቶች (${directMembers.size + dedupedEntries.size} አባላት)",
                    members = directMembers,
                    rosterEntries = dedupedEntries
                )
            }

            TeamTabKey.EXEC_AND_MAEKEL_ROSTER -> {
                val leadershipEntries = teamRosters.filter { entry ->
                    entry.section == "sira_asfetsami" ||
                        entry.section == "maekel" ||
                        entry.batchDepartment.contains("ስራ አስፈጻሚ") ||
                        entry.batchDepartment.contains("ሥራ አስፈጻሚ") ||
                        entry.batchDepartment.contains("ጽሕፈት ቤት") ||
                        entry.batchDepartment.contains("ማዕከል")
                }
                val directMembers = buildList {
                    allUsers.filter {
                        (it.role == UserRoles.SIRA_ASFETSAMI || it.role == UserRoles.MAEKEL) &&
                            it.status == UserStatuses.APPROVED
                    }.forEach { add(it) }
                    if ((profile.role == UserRoles.SIRA_ASFETSAMI || profile.role == UserRoles.MAEKEL) &&
                        none { it.uid == profile.uid }
                    ) {
                        add(profile)
                    }
                }
                val memberKeys = directMembers.map { it.displayName.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                val dedupedEntries = leadershipEntries.filterNot { entry ->
                    val entryName = entry.memberNamePlaceholder.trim().lowercase()
                    entryName.isNotBlank() && entryName in memberKeys
                }
                RoleScopedLeadershipRosterTab(
                    title = "ስራ አስፈጻሚ እና የማዕከል ተጠሪዎች",
                    subtitle = "የስራ አስፈጻሚ አባላት እና የወልቂጤ ማዕከል ተጠሪዎች ዝርዝር (${directMembers.size + dedupedEntries.size} አባላት)",
                    members = directMembers,
                    rosterEntries = dedupedEntries
                )
            }

            TeamTabKey.NOTICES -> NoticesSmsBroadcastTab(
                profile = profile,
                canManage = canManage,
                isOwner = isOwner,
                teamRosters = teamRosters,
                allUsers = allUsers,
                broadcasts = broadcasts,
                onPublishBroadcast = onPublishBroadcast,
                onAcknowledgeBroadcast = onAcknowledgeBroadcast,
                onDeleteBroadcast = onDeleteBroadcast
            )

            TeamTabKey.EXEC_CHAT -> GroupChatSection(
                channel = ChatChannels.SIRA_ASFETSAMI,
                channelTitle = "የሥራ አስፈጻሚ የቡድን ውይይት",
                channelSubtitle = "ባለቤት፣ የጽሕፈት ቤት እና የስራ አስፈጻሚ አባላት ብቻ • ጽሑፍ፣ ፎቶ፣ ድምፅ እና ፋይል",
                profile = profile,
                messages = groupChatMessages,
                canPost = canAccessExecChat,
                isOwner = isOwner,
                onSendMessage = onSendGroupChatMessage,
                onDeleteMessage = onDeleteGroupChatMessage
            )

            TeamTabKey.AI_CHAT -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AiChatScreen(
                    userRole = profile.role,
                    portalContextSummary = portalContextSummary,
                    onShowSnackbar = onShowSnackbar,
                    userId = profile.uid,
                    userDisplayName = profile.displayName
                )
            }
        }
    }
}

@Composable
private fun RoleScopedLeadershipRosterTab(
    title: String,
    subtitle: String,
    members: List<UserProfile>,
    rosterEntries: List<TeamRosterMember>
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "leadership_roster_header") {
            SectionHeader(title = title, subtitle = subtitle)
        }

        if (members.isEmpty() && rosterEntries.isEmpty()) {
            item(key = "leadership_roster_empty") {
                EmptyStateCard(
                    icon = Icons.Filled.Groups,
                    title = "የተመዘገቡ አባላት ገና የሉም",
                    message = "ኃላፊው አባላትን ሲመድብ ዝርዝራቸው እዚህ በራስ-ሰር ይታያል።"
                )
            }
        } else {
            items(members, key = { "u_${it.uid}" }) { user ->
                val accent = if (user.role == UserRoles.SIRA_ASFETSAMI) AuditSapphire else ComplianceEmerald
                PortalCard(accentColor = accent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = user.displayName,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = user.displayName.ifBlank { user.email },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                val detailParts = listOfNotNull(
                                    user.serviceDepartment.takeIf { it.isNotBlank() },
                                    user.responsibility.takeIf { it.isNotBlank() },
                                    user.department.takeIf { it.isNotBlank() },
                                    user.batch.takeIf { it.isNotBlank() }?.let { "ባች፡ $it" }
                                )
                                if (detailParts.isNotEmpty()) {
                                    Text(
                                        text = detailParts.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (user.phone.isNotBlank()) {
                                    Text(
                                        text = "ስልክ: ${user.phone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HeritageGold
                                    )
                                }
                            }
                        }
                        RoleBadge(role = user.role)
                    }
                }
            }

            items(rosterEntries, key = { "r_${it.id}" }) { entry ->
                val accent = if (entry.section == "maekel") ComplianceEmerald else AuditSapphire
                PortalCard(accentColor = accent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = entry.memberNamePlaceholder.ifBlank { entry.roleTitle },
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.memberNamePlaceholder.ifBlank { entry.roleTitle },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val detailParts = listOfNotNull(
                                entry.batchDepartment.takeIf { it.isNotBlank() },
                                entry.roleTitle.takeIf { it.isNotBlank() },
                                entry.assignedDuties.takeIf { it.isNotBlank() }
                            )
                            if (detailParts.isNotEmpty()) {
                                Text(
                                    text = detailParts.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.phone.isNotBlank()) {
                                Text(
                                    text = "ስልክ: ${entry.phone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeritageGold
                                )
                            }
                        }
                        RoleBadge(role = if (entry.section == "maekel") UserRoles.MAEKEL else UserRoles.SIRA_ASFETSAMI)
                    }
                }
            }
        }
    }
}

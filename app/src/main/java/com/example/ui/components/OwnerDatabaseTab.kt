package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.PasswordSecurityUtils

data class OwnerDatabaseCounts(
    val users: Int,
    val departments: Int,
    val strategicTasks: Int,
    val monthlyPlans: Int,
    val budgetRequests: Int,
    val inspectionReports: Int,
    val financeLedger: Int,
    val fixedAssets: Int,
    val breadDailyReports: Int,
    val breadMerchantLogs: Int,
    val teamRosters: Int,
    val broadcasts: Int,
    val dynamicForms: Int,
    val accessRequests: Int
)

/**
 * Owner-Only Database View:
 * - Strictly visible ONLY to accounts with role == UserRoles.OWNER
 * - Shows registered staff accounts, password status, open password-reset tickets
 * - Allows Owner to set/reset any user's staff portal password, save the salted PBKDF2 hash
 *   to Firestore, and copy/share the new password with the user.
 * - Shows live collection metrics and JSON database backup export.
 */
fun LazyListScope.ownerDatabaseItems(
    ownerProfile: UserProfile,
    allUsers: List<UserProfile>,
    accessRequests: List<AccessRequest>,
    dbCounts: OwnerDatabaseCounts,
    searchQuery: String,
    roleFilter: String,
    onSearchQueryChange: (String) -> Unit,
    onRoleFilterChange: (String) -> Unit,
    onOpenAssignRole: (UserProfile) -> Unit,
    onOpenAssignRoleFromTicket: (target: UserProfile, ticketId: String, suggestedRole: String?, suggestedGroup: String?) -> Unit = { u, _, _, _ -> onOpenAssignRole(u) },
    onOpenEditProfile: (UserProfile) -> Unit,
    onOpenResetPassword: (UserProfile) -> Unit,
    onApproveOrRejectUser: (uid: String, status: String, role: String?, assignedGroup: String?) -> Unit = { _, _, _, _ -> },
    onDeleteUserRequest: (UserProfile) -> Unit = {},
    onResolveTicket: (requestId: String, status: String) -> Unit,
    onExportUsersXlsx: () -> Unit,
    onExportUsersDocx: () -> Unit,
    onExportBackup: () -> Unit
) {
    // Hard guard: never render database contents for non-owners
    if (ownerProfile.role != UserRoles.OWNER) return

    item {
        PortalCard(accentColor = HeritageGold) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = HeritageGold,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የኃላፊ ብቻ ዳታቤዝ",
                        style = MaterialTheme.typography.titleMedium,
                        color = HeritageGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ለክፍሉ ኃላፊ ብቻ የሚታይ። የተጠቃሚዎችን የይለፍ ቃል፣ ሚና እና የዳታቤዝ መረጃዎችን እዚህ ያስተዳድሩ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 1. Staff Approval, Join Requests (Role), Visitors Awaiting Role & Access Tickets
    val pendingApprovalUsers = allUsers.filter { it.status == UserStatuses.PENDING }
    val openAccessTickets = accessRequests.filter { it.status == "open" }
    val pendingOrTicketUids = buildSet {
        pendingApprovalUsers.forEach { u ->
            add(u.uid)
            add(u.id)
            if (u.email.isNotBlank()) add(u.email.lowercase())
        }
        openAccessTickets.filter { it.requestType == "role_upgrade" }.forEach { req ->
            if (req.requesterUid.isNotBlank()) add(req.requesterUid)
            if (req.requesterEmail.isNotBlank()) add(req.requesterEmail.lowercase())
        }
    }
    val visitorJoinRoleQueue = allUsers.filter { u ->
        u.role == UserRoles.VISITOR &&
            u.status == UserStatuses.APPROVED &&
            u.uid !in pendingOrTicketUids &&
            u.id !in pendingOrTicketUids &&
            u.email.lowercase() !in pendingOrTicketUids
    }
    val totalApprovalRequests = pendingApprovalUsers.size + openAccessTickets.size + visitorJoinRoleQueue.size

    item {
        SectionHeader(
            title = "የአገልጋይ ፍቃድ እና መዳረሻ ጥያቄዎች ($totalApprovalRequests)",
            subtitle = "የመቀላቀል / የሚና ጥያቄዎች፣ በመጠባበቅ ላይ ያሉ አገልጋዮች፣ ጎብኚዎች እና የይለፍ ቃል ጥያቄዎች እዚህ ይስተናገዳሉ"
        )
    }

    if (totalApprovalRequests == 0) {
        item {
            PortalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = ComplianceEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "በመጠባበቅ ላይ ያለ የአገልጋይ ፍቃድ፣ የሚና ጥያቄ ወይም የይለፍ ቃል ጥያቄ የለም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(pendingApprovalUsers, key = { "db_pend_${it.id.ifBlank { it.uid }}" }) { pendingUser ->
            val targetId = pendingUser.uid.ifBlank { pendingUser.id }
            PortalCard(accentColor = HeritageGold) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pendingUser.displayName.ifBlank { pendingUser.email },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = pendingUser.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "ስልክ፡ ${pendingUser.phone.ifBlank { "—" }} • መታወቂያ፡ ${pendingUser.idNumber.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "በመጠባበቅ ላይ",
                        containerColor = HeritageGold.copy(alpha = 0.16f),
                        contentColor = HeritageGold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onOpenAssignRole(pendingUser) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("db_approve_assign_role_$targetId")
                    ) {
                        Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("አጽድቅ / ሚና መድብ")
                    }
                    OutlinedButton(
                        onClick = {
                            onApproveOrRejectUser(targetId, UserStatuses.REJECTED, UserRoles.VISITOR, "")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("db_reject_user_$targetId")
                    ) {
                        Text("ውድቅ")
                    }
                }
            }
        }

        items(openAccessTickets, key = { "db_req_${it.id}" }) { req ->
            val matchedUser = allUsers.firstOrNull {
                it.uid == req.requesterUid ||
                    it.id == req.requesterUid ||
                    it.email.equals(req.requesterEmail, ignoreCase = true)
            }
            val isPasswordReq = req.requestType == "password_reset" || req.requestType == "access_recovery"
            val isRoleJoinReq = req.requestType == "role_upgrade"
            val parsedRoleReq = if (isRoleJoinReq) parseJoinRoleRequest(req.details) else null
            val ticketAccent = when {
                isPasswordReq -> AlertCrimson
                isRoleJoinReq -> HeritageGold
                else -> AuditSapphire
            }
            PortalCard(accentColor = ticketAccent) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(req.requesterName.ifBlank { req.requesterEmail }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            req.requesterEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (matchedUser != null && isRoleJoinReq) {
                            Text(
                                text = "ስልክ፡ ${matchedUser.phone.ifBlank { "—" }} • መታወቂያ፡ ${matchedUser.idNumber.ifBlank { "—" }} • አሁን፡ ${joinRoleLabelAmharic(matchedUser.role)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = when (req.requestType) {
                            "password_reset" -> "የይለፍ ቃል ለውጥ"
                            "access_recovery" -> "መዳረሻ መመለስ"
                            "role_upgrade" -> "የመቀላቀል / ሚና ጥያቄ"
                            else -> "የመለያ ጥያቄ"
                        },
                        containerColor = ticketAccent.copy(alpha = 0.16f),
                        contentColor = ticketAccent
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (isRoleJoinReq && !parsedRoleReq?.roleLabel.isNullOrBlank()) {
                    Surface(
                        color = ComplianceEmerald.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "የተፈለገ ሚና፡ ${parsedRoleReq?.roleLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                            if (!parsedRoleReq?.group.isNullOrBlank()) {
                                Text(
                                    text = "የተመረጠ ቡድን፡ ${parsedRoleReq?.group}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (!parsedRoleReq?.note.isNullOrBlank()) {
                                Text(
                                    text = parsedRoleReq?.note.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(req.details, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (matchedUser != null && isPasswordReq) {
                        Button(
                            onClick = { onOpenResetPassword(matchedUser) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ticket_reset_pw_${req.id}")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("የይለፍ ቃል ቀይር")
                        }
                    } else if (matchedUser != null) {
                        Button(
                            onClick = {
                                if (isRoleJoinReq) {
                                    onOpenAssignRoleFromTicket(
                                        matchedUser,
                                        req.id,
                                        parsedRoleReq?.roleKey,
                                        parsedRoleReq?.group
                                    )
                                } else {
                                    onOpenAssignRole(matchedUser)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ticket_assign_role_${req.id}")
                        ) {
                            Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRoleJoinReq) "አጽድቅ / ሚና መድብ" else "ሚና ቀይር")
                        }
                    }
                    OutlinedButton(
                        onClick = { onResolveTicket(req.id, "resolved") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ticket_resolve_${req.id}")
                    ) {
                        Text("ተፈትቷል")
                    }
                    TextButton(
                        onClick = { onResolveTicket(req.id, "dismissed") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("ዝጋ")
                    }
                }
            }
        }

        items(visitorJoinRoleQueue, key = { "db_vis_join_${it.id.ifBlank { it.uid }}" }) { visitor ->
            val targetId = visitor.uid.ifBlank { visitor.id }
            PortalCard(accentColor = AuditSapphire) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = visitor.displayName.ifBlank { visitor.email },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = visitor.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "ስልክ፡ ${visitor.phone.ifBlank { "—" }} • ጾታ፡ ${visitor.sex.ifBlank { "—" }} • መታወቂያ፡ ${visitor.idNumber.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (visitor.serviceDepartment.isNotBlank() || visitor.responsibility.isNotBlank()) {
                            Text(
                                text = "የአገልግሎት ክፍል፡ ${visitor.serviceDepartment.ifBlank { "—" }} • ኃላፊነት፡ ${visitor.responsibility.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    StatusPill(
                        text = "ጎብኚ • ሚና ይጠብቃል",
                        containerColor = AuditSapphire.copy(alpha = 0.14f),
                        contentColor = AuditSapphire
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onOpenAssignRole(visitor) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("db_visitor_assign_role_$targetId")
                    ) {
                        Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ሚና መድብ")
                    }
                    OutlinedButton(
                        onClick = { onDeleteUserRequest(visitor) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("db_visitor_delete_$targetId")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "ተጠቃሚ አስወግድ", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    // 2. Registered Users Directory + Excel & Word Export
    item {
        SectionHeader(
            title = "የተመዘገቡ ተጠቃሚዎች ዳታቤዝ (${allUsers.size})",
            subtitle = "ኃላፊ፣ አስተዳዳሪዎች፣ ኦዲተሮች፣ ሥራ አስፈጻሚ፣ ማዕከል እና ጎብኚዎች"
        )
    }

    item {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onExportUsersXlsx,
                enabled = allUsers.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("export_users_xlsx_button")
            ) {
                Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ኤክሴል (${allUsers.size})")
            }
            OutlinedButton(
                onClick = onExportUsersDocx,
                enabled = allUsers.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("export_users_docx_button")
            ) {
                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ወርድ ሰነድ")
            }
        }
    }

    item {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text("ፈልግ (ስም፣ ስልክ፣ መታወቂያ፣ ቡድን፣ ኢሜይል)") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("owner_db_user_search")
        )
    }

    item {
        val filters = listOf(
            "all" to "ሁሉም (${allUsers.size})",
            UserRoles.VISITOR to "ጎብኚዎች (${allUsers.count { it.role == UserRoles.VISITOR }})",
            UserRoles.AUDITOR to "ኦዲተሮች (${allUsers.count { it.role == UserRoles.AUDITOR }})",
            UserRoles.SIRA_ASFETSAMI to "ሥራ አስፈጻሚ (${allUsers.count { it.role == UserRoles.SIRA_ASFETSAMI }})",
            UserRoles.MAEKEL to "ማዕከል (${allUsers.count { it.role == UserRoles.MAEKEL }})",
            UserRoles.ADMIN to "አስተዳዳሪዎች (${allUsers.count { it.role == UserRoles.ADMIN }})",
            UserRoles.OWNER to "ኃላፊ (${allUsers.count { it.role == UserRoles.OWNER }})"
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            filters.forEach { (key, label) ->
                FilterChip(
                    selected = roleFilter == key,
                    onClick = { onRoleFilterChange(key) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("owner_db_filter_$key")
                )
            }
        }
    }

    val filteredUsers = allUsers.filter { u ->
        val matchesRole = roleFilter == "all" || u.role == roleFilter
        val matchesQuery = searchQuery.isBlank() ||
            u.displayName.contains(searchQuery, ignoreCase = true) ||
            u.email.contains(searchQuery, ignoreCase = true) ||
            u.phone.contains(searchQuery, ignoreCase = true) ||
            u.idNumber.contains(searchQuery, ignoreCase = true) ||
            u.yenesehaAbat.contains(searchQuery, ignoreCase = true) ||
            u.department.contains(searchQuery, ignoreCase = true) ||
            u.batch.contains(searchQuery, ignoreCase = true) ||
            u.serviceDepartment.contains(searchQuery, ignoreCase = true) ||
            u.responsibility.contains(searchQuery, ignoreCase = true) ||
            u.sex.contains(searchQuery, ignoreCase = true) ||
            u.assignedGroup.contains(searchQuery, ignoreCase = true) ||
            u.role.contains(searchQuery, ignoreCase = true)
        matchesRole && matchesQuery
    }

    if (filteredUsers.isEmpty()) {
        item {
            EmptyStateCard(
                icon = Icons.Filled.PeopleOutline,
                title = "ተጠቃሚ አልተገኘም",
                message = "ከፍለጋዎ ጋር የሚዛመድ ተጠቃሚ በዳታቤዝ ውስጥ የለም።"
            )
        }
    } else {
        items(filteredUsers, key = { "db_user_${it.id.ifBlank { it.uid }}" }) { user ->
            val cardAccent = when (user.role) {
                UserRoles.OWNER -> HeritageGold
                UserRoles.ADMIN -> MaterialTheme.colorScheme.secondary
                UserRoles.AUDITOR -> ComplianceEmerald
                UserRoles.SIRA_ASFETSAMI -> AuditSapphire
                UserRoles.MAEKEL -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.outline
            }
            PortalCard(accentColor = cardAccent) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName.ifBlank { "ያልተሰየመ ተጠቃሚ" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RoleBadge(user.role)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ስልክ፡ ${user.phone.ifBlank { "—" }} • ጾታ፡ ${user.sex.ifBlank { "—" }} • መታወቂያ፡ ${user.idNumber.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "የንስሐ አባት፡ ${user.yenesehaAbat.ifBlank { "—" }} • ዲፓርትመንት፡ ${user.department.ifBlank { "—" }} • ባች፡ ${user.batch.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (user.serviceDepartment.isNotBlank() || user.responsibility.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "የአገልግሎት ክፍል፡ ${user.serviceDepartment.ifBlank { "—" }} • ኃላፊነት፡ ${user.responsibility.ifBlank { "—" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (user.role == UserRoles.AUDITOR) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "የተመደበበት ቡድን፡ ${user.assignedGroup.ifBlank { "ገና አልተመደበም" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ComplianceEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (user.portalPasswordHash.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "የይለፍ ቃል መቆለፊያ ተዘጋጅቷል",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuditSapphire,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (user.uid != ownerProfile.uid) {
                        Button(
                            onClick = { onOpenAssignRole(user) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("owner_assign_role_${user.uid}")
                        ) {
                            Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ሚና እና ቡድን")
                        }
                    }
                    OutlinedButton(
                        onClick = { onOpenEditProfile(user) },
                        modifier = Modifier
                            .then(if (user.uid == ownerProfile.uid) Modifier.weight(1f) else Modifier)
                            .heightIn(min = 48.dp)
                            .testTag("owner_edit_profile_${user.uid}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "መገለጫ አስተካክል", modifier = Modifier.size(18.dp))
                        if (user.uid == ownerProfile.uid) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መገለጫ አስተካክል")
                        }
                    }
                    if (user.uid != ownerProfile.uid) {
                        OutlinedButton(
                            onClick = { onOpenResetPassword(user) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("owner_change_password_${user.uid}")
                        ) {
                            Icon(Icons.Filled.LockReset, contentDescription = "የይለፍ ቃል ቀይር", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = { onDeleteUserRequest(user) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("owner_delete_user_${user.uid}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "ተጠቃሚ አስወግድ", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // 3. Live Firestore Collection Overview (Owner-Only)
    item {
        Spacer(modifier = Modifier.height(4.dp))
        SectionHeader(
            title = "የዳታቤዝ ሰንጠረዦች ማጠቃለያ",
            subtitle = "በዳታቤዝ ውስጥ የተቀመጡ መዛግብት ብዛት",
            actionLabel = "መጠባበቂያ አውጣ",
            onAction = onExportBackup
        )
    }

    item {
        val entries = listOf(
            "ተጠቃሚዎች" to dbCounts.users,
            "10ሩ ክፍላት" to dbCounts.departments,
            "ስትራቴጂክ ዕቅድ" to dbCounts.strategicTasks,
            "ወርሃዊ ዕቅዶች" to dbCounts.monthlyPlans,
            "የበጀት ጥያቄዎች" to dbCounts.budgetRequests,
            "የኢንስፔክሽን ሪፖርቶች" to dbCounts.inspectionReports,
            "የፋይናንስ መዝገብ" to dbCounts.financeLedger,
            "ቋሚ ንብረቶች" to dbCounts.fixedAssets,
            "የዕለት ዳቦ ሪፖርት" to dbCounts.breadDailyReports,
            "የነጋዴ ዱቤ መዝገብ" to dbCounts.breadMerchantLogs,
            "የቡድን ዝርዝሮች" to dbCounts.teamRosters,
            "ማስታወቂያዎች" to dbCounts.broadcasts,
            "ብጁ ቅጾች" to dbCounts.dynamicForms,
            "የመዳረሻ ጥያቄዎች" to dbCounts.accessRequests
        )
        PortalCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.chunked(2).forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        pair.forEach { (label, count) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = HeritageGold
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

/**
 * Dialog allowing the Owner to change a user's staff portal password, save the salted hash
 * to Firestore, and then copy/share the new password to tell the user.
 */
@Composable
fun OwnerResetPasswordDialog(
    targetUser: UserProfile,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSaveNewPassword: (
        targetUid: String,
        newPassword: String,
        onSaved: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onClearPassword: (
        targetUid: String,
        onCleared: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val resolvedTargetUid = remember(targetUser.uid, targetUser.id) {
        targetUser.uid.ifBlank { targetUser.id }
    }
    var newPassword by remember(resolvedTargetUid) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(true) }
    var savedPasswordToShare by remember(resolvedTargetUid) { mutableStateOf<String?>(null) }
    var passwordCleared by remember(resolvedTargetUid) { mutableStateOf(false) }
    var errorMessage by remember(resolvedTargetUid) { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

    if (passwordCleared) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = ComplianceEmerald,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("የይለፍ ቃል ተነስቷል") },
            text = {
                Text(
                    text = "ለ${targetUser.displayName} (${targetUser.email}) የነበረው የይለፍ ቃል ተጠርጓል። ተጠቃሚው ያለ የይለፍ ቃል መግባት ይችላል።",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("done_clear_password_button")
                ) {
                    Text("ተጠናቀቀ")
                }
            }
        )
        return
    }

    if (savedPasswordToShare != null) {
        val shareText = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲት ፖርታል የይለፍ ቃል ለውጥ\nኢሜይል፡ ${targetUser.email}\nአዲስ የይለፍ ቃል፡ $savedPasswordToShare"
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = ComplianceEmerald,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("የይለፍ ቃል ተቀምጧል") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ለ${targetUser.displayName} (${targetUser.email}) አዲሱ የይለፍ ቃል ተቀምጧል። አሁን ለተጠቃሚው ያጋሩ።",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, HeritageGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "ኢሜይል፡ ${targetUser.email}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = savedPasswordToShare ?: "",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = HeritageGold
                            )
                        }
                    }
                    if (copiedFeedback) {
                        Text(
                            text = "ተቀድቷል!",
                            style = MaterialTheme.typography.labelMedium,
                            color = ComplianceEmerald
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("የፖርታል የይለፍ ቃል", shareText))
                                copiedFeedback = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_reset_password_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ቅዳ")
                        }
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "የኦዲት ፖርታል የይለፍ ቃል")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "አዲሱን የይለፍ ቃል አጋራ"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_reset_password_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("አጋራ")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("done_reset_password_button")
                ) {
                    Text("ተጠናቀቀ")
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("የይለፍ ቃል ቀይር") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ተጠቃሚ፡ ${targetUser.displayName}\nኢሜይል፡ ${targetUser.email}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("አዲስ የይለፍ ቃል (ቢያንስ 6 ቁምፊ) *") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = "የይለፍ ቃል አሳይ ወይም ደብቅ"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_new_password_input")
                )
                OutlinedButton(
                    onClick = { newPassword = PasswordSecurityUtils.generateTemporaryPassword() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_temp_password_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ጠንካራ የይለፍ ቃል ፍጠር")
                }
                if (targetUser.portalPasswordHash.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            onClearPassword(
                                resolvedTargetUid,
                                { passwordCleared = true },
                                { err -> errorMessage = err }
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_clear_password_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("የይለፍ ቃል አጽዳ / አስወግድ")
                    }
                }
                if (newPassword.isNotEmpty() && !PasswordSecurityUtils.isValidNewPassword(newPassword)) {
                    Text(
                        text = "የይለፍ ቃል ቢያንስ ${PasswordSecurityUtils.MIN_PASSWORD_LENGTH} ቁምፊ መሆን አለበት።",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCrimson
                    )
                }
                errorMessage?.let { err ->
                    Surface(
                        color = AlertCrimson.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val passwordToSave = newPassword.trim()
                    errorMessage = null
                    onSaveNewPassword(
                        resolvedTargetUid,
                        passwordToSave,
                        { savedPasswordToShare = passwordToSave },
                        { err -> errorMessage = err }
                    )
                },
                enabled = !isBusy && PasswordSecurityUtils.isValidNewPassword(newPassword),
                modifier = Modifier.testTag("owner_save_password_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("አስቀምጥ")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

/**
 * Owner-only dialog for assigning a registered user's role
 * and assigning an Audit Group whenever Auditor is selected.
 */
@Composable
fun OwnerAssignRoleDialog(
    targetUser: UserProfile,
    isBusy: Boolean,
    initialSuggestedRole: String? = null,
    initialSuggestedGroup: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (uid: String, newRole: String, assignedGroup: String) -> Unit
) {
    val assignableRoles = listOf(
        UserRoles.VISITOR,
        UserRoles.AUDITOR,
        UserRoles.SIRA_ASFETSAMI,
        UserRoles.MAEKEL,
        UserRoles.ADMIN
    )
    var selectedRole by remember(targetUser.uid, initialSuggestedRole) {
        mutableStateOf(
            when {
                initialSuggestedRole != null && initialSuggestedRole in assignableRoles -> initialSuggestedRole
                targetUser.role in assignableRoles -> targetUser.role
                else -> UserRoles.VISITOR
            }
        )
    }
    var assignedGroup by remember(targetUser.uid, initialSuggestedGroup) {
        mutableStateOf(
            initialSuggestedGroup?.takeIf { it.isNotBlank() }
                ?: targetUser.assignedGroup.ifBlank { AuditorGroups.ALL.first() }
        )
    }

    val canSave = !isBusy && (selectedRole != UserRoles.AUDITOR || assignedGroup.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ሚና እና ቡድን መድብ") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = targetUser.displayName.ifBlank { targetUser.email },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "መታወቂያ፡ ${targetUser.idNumber.ifBlank { "—" }} • ${targetUser.sex.ifBlank { "—" }} • ${targetUser.phone.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("ሚና ይምረጡ", style = MaterialTheme.typography.labelLarge)
                val roleChoices = listOf(
                    Triple(UserRoles.VISITOR, "ጎብኚ", "ትምህርቶች፣ ዓላማ/ራዕይ/ተልዕኮ፣ 10 ክፍላት፣ የኦዲት ተግባራት እና የጾም ዳቦ ዓላማ"),
                    Triple(UserRoles.AUDITOR, "ኦዲተር", "የኢንስፔክሽን፣ ወርሐዊ ማጠቃለያ፣ ኮርስ እና ስልጠና ቅጾችን መሙላት (ለ5 ሰዓት ማስተካከያ)"),
                    Triple(UserRoles.SIRA_ASFETSAMI, "ሥራ አስፈጻሚ", "የክፍል መለኪያዎች፣ ወርሐዊ ዕቅድ፣ ሳምንታዊ ዳቦ ሪፖርት፣ በጀት እና ውይይት"),
                    Triple(UserRoles.MAEKEL, "ማዕከል", "የማዕከል እና ቡድን ማስታወቂያ፣ የቡድን ውይይት እና ክትትል"),
                    Triple(UserRoles.ADMIN, "አስተዳዳሪ", "ፋይሎችን ማስገባትና ማስተካከል ይችላል — መሰረዝ ለኃላፊ ብቻ")
                )
                roleChoices.forEach { (roleKey, title, subtitle) ->
                    val isSelected = selectedRole == roleKey
                    Surface(
                        onClick = { selectedRole = roleKey },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("assign_role_choice_$roleKey")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = { selectedRole = roleKey })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = selectedRole == UserRoles.AUDITOR) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider()
                        Text(
                            text = "የኦዲተር ቡድን ይመድቡ *",
                            style = MaterialTheme.typography.labelLarge,
                            color = ComplianceEmerald
                        )
                        AuditorGroups.ALL.forEach { preset ->
                            FilterChip(
                                selected = assignedGroup == preset,
                                onClick = { assignedGroup = preset },
                                label = { Text(preset) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = assignedGroup,
                            onValueChange = { assignedGroup = it },
                            label = { Text("ወይም ሌላ የቡድን ስም *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("assign_auditor_group_input")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val groupToSave = if (selectedRole == UserRoles.AUDITOR) assignedGroup.trim() else ""
                    onConfirm(targetUser.uid, selectedRole, groupToSave)
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_assign_role_button")
            ) {
                Text("አስቀምጥ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.AppUpdateManager
import com.example.utils.AppUpdateUiState
import com.example.utils.MediaAndExportUtils
import com.example.utils.OrganizedArchiveBundle
import com.example.utils.PasswordSecurityUtils
import com.example.utils.XlsxExportUtils

/**
 * Module 7: User Management, Approval Gate, Owner System Settings, Inspection Oversight & Dynamic Form Builder.
 */
@Composable
fun AdminGovernanceScreen(
    profile: UserProfile,
    settings: SystemSettings,
    isBusy: Boolean,
    allUsers: List<UserProfile>,
    adminCandidates: List<AdminCandidate>,
    teamRosters: List<TeamRosterMember>,
    accessRequests: List<AccessRequest>,
    inspectionReports: List<InspectionReport>,
    dynamicForms: List<DynamicForm>,
    dynamicSubmissions: List<DynamicFormSubmission>,
    ownerDbCounts: OwnerDatabaseCounts,
    departments: List<GibiGubaeDepartment> = emptyList(),
    strategicTasks: List<StrategicPlanTask> = emptyList(),
    financeLedger: List<FinanceLedgerEntry> = emptyList(),
    metrics: ExecutiveMetrics = ExecutiveMetrics(),
    onApproveOrRejectUser: (uid: String, status: String, role: String?, assignedGroup: String?) -> Unit,
    onOwnerUpdateUserProfile: (
        targetUid: String,
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String,
        batch: String,
        serviceDepartment: String,
        responsibility: String
    ) -> Unit,
    onOwnerResetUserPassword: (targetUid: String, newPassword: String, onSaved: () -> Unit) -> Unit,
    onSaveAdminCandidate: (AdminCandidate) -> Unit,
    onDeleteAdminCandidate: (String) -> Unit,
    onResolveAccessRequest: (id: String, status: String) -> Unit,
    onSaveGlobalSettings: (SystemSettings) -> Unit,
    onSeedOfficialTemplates: () -> Unit,
    onBuildJsonBackup: () -> String,
    onOverrideInspection: (id: String, risk: String, status: String, cap: String, overrideHistory: String) -> Unit,
    onCreateDynamicForm: (title: String, desc: String, module: String, fields: List<String>) -> Unit,
    onSubmitDynamicForm: (formId: String, formTitle: String, answers: String, submitterName: String) -> Unit,
    onTransferOwnership: (targetUid: String, targetEmail: String, onTransferred: () -> Unit) -> Unit = { _, _, _ -> },
    fiscalYearArchives: List<FiscalYearArchive> = emptyList(),
    onBuildLiveArchiveBundle: () -> OrganizedArchiveBundle,
    onSaveArchiveSnapshotOnly: (title: String, notes: String, onSaved: () -> Unit) -> Unit = { _, _, _ -> },
    onPerformFreshStart: (options: FreshStartResetOptions, onCompleted: () -> Unit) -> Unit = { _, _ -> },
    onDeleteUser: (targetUid: String) -> Unit = {}
) {
    val context = LocalContext.current
    val isOwner = profile.role == UserRoles.OWNER
    val isAdminOrOwner = isOwner || profile.role == UserRoles.ADMIN

    var activeTab by remember { mutableIntStateOf(0) }
    var overrideTarget by remember { mutableStateOf<InspectionReport?>(null) }
    var showCreateFormDialog by remember { mutableStateOf(false) }
    var fillingForm by remember { mutableStateOf<DynamicForm?>(null) }
    var dbSearchQuery by remember { mutableStateOf("") }
    var dbRoleFilter by remember { mutableStateOf("all") }
    var assignRoleTarget by remember { mutableStateOf<UserProfile?>(null) }
    var editProfileTarget by remember { mutableStateOf<UserProfile?>(null) }
    var resetPasswordTarget by remember { mutableStateOf<UserProfile?>(null) }
    var deleteUserTarget by remember { mutableStateOf<UserProfile?>(null) }

    // Owner-only Admin Candidates state
    var candidateStatusFilter by remember { mutableStateOf("all") }
    var candidateSearchQuery by remember { mutableStateOf("") }
    var showAddCandidateDialog by remember { mutableStateOf(false) }
    var editingCandidate by remember { mutableStateOf<AdminCandidate?>(null) }
    var deletingCandidate by remember { mutableStateOf<AdminCandidate?>(null) }

    val tabs = if (isOwner) {
        listOf(
            "ዳሽቦርድ",
            "ፍቃድ",
            "ዕጩዎች",
            "ዳታቤዝ",
            "ቅንብር",
            "ኢንስፔክሽን",
            "ቅጾች"
        )
    } else if (isAdminOrOwner) {
        listOf("ዳሽቦርድ", "ጥያቄዎች", "ቅጾች")
    } else {
        listOf("ብጁ ቅጾች")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = activeTab.coerceIn(0, tabs.lastIndex),
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("admin_tab_$idx")
                )
            }
        }

        // Section mapping:
        // 0 = Analytics Dashboard, 1 = Approvals/Requests, 2 = Owner Admin Candidates,
        // 3 = Owner-Only DB, 4 = Owner Settings, 5 = Owner Oversight, 6 = Forms
        val effectiveSection = when {
            isOwner -> activeTab
            isAdminOrOwner -> when (activeTab) {
                0 -> 0
                1 -> 1
                else -> 6
            }
            else -> 6
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (effectiveSection) {
                0 -> {
                    item(key = "admin_analytics_dashboard_item") {
                        AdminAnalyticsDashboardSection(
                            settings = settings,
                            metrics = metrics,
                            departments = departments,
                            strategicTasks = strategicTasks,
                            inspectionReports = inspectionReports,
                            financeLedger = financeLedger
                        )
                    }
                }
                1 -> {
                    if (isOwner) {
                        val visitorAndPendingUsers = allUsers.filter {
                            it.role == UserRoles.VISITOR || it.status == UserStatuses.PENDING
                        }
                        val staffUsers = allUsers.filter {
                            it.role in listOf(
                                UserRoles.OWNER,
                                UserRoles.ADMIN,
                                UserRoles.AUDITOR,
                                UserRoles.SIRA_ASFETSAMI,
                                UserRoles.MAEKEL
                            ) && it.status == UserStatuses.APPROVED
                        }

                        item {
                            PortalCard(accentColor = HeritageGold) {
                                Text(
                                    text = "የብቸኛ ኃላፊ መመሪያ",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = HeritageGold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "አዲስ ተመዝጋቢዎች በጎብኚነት ይጀምራሉ። ኃላፊው ኦዲተር፣ ሥራ አስፈጻሚ፣ ማዕከል ወይም አስተዳዳሪ አድርጎ መመደብ ይችላል።",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        XlsxExportUtils.exportUsersAsXlsxAndShare(context, allUsers)
                                    },
                                    enabled = allUsers.isNotEmpty(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("approvals_export_xlsx_button")
                                ) {
                                    Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("ተጠቃሚዎችን በኤክሴል አውጣ • ${allUsers.size}")
                                }
                            }
                        }

                        item {
                            SectionHeader(
                                title = "ጎብኚዎች እና በመጠባበቅ ላይ ያሉ (${visitorAndPendingUsers.size})",
                                subtitle = "የኃላፊውን የኃላፊነት ምደባ የሚጠብቁ አዲስ ተመዝጋቢዎች"
                            )
                        }
                        if (visitorAndPendingUsers.isEmpty()) {
                            item {
                                PortalCard {
                                    Text(
                                        text = "ምንም አዲስ ጎብኚ ወይም በመጠባበቅ ላይ ያለ ተጠቃሚ የለም።",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(visitorAndPendingUsers, key = { "pend_${it.id.ifBlank { it.uid }}" }) { user ->
                                PortalCard(accentColor = HeritageGold) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName.ifBlank { user.email }, style = MaterialTheme.typography.titleSmall)
                                            Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = "ስልክ፡ ${user.phone.ifBlank { "—" }} • ጾታ፡ ${user.sex.ifBlank { "—" }} • መታወቂያ፡ ${user.idNumber.ifBlank { "—" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        RoleBadge(user.role)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { assignRoleTarget = user },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("approve_assign_role_${user.uid}")
                                        ) {
                                            Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("ሚና መድብ (ኦዲተር/ስራ አስፈጻሚ/ማዕከል)")
                                        }
                                        OutlinedButton(
                                            onClick = { onApproveOrRejectUser(user.uid, UserStatuses.REJECTED, UserRoles.VISITOR, "") },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("reject_user_${user.uid}")
                                        ) { Text("ውድቅ") }
                                        OutlinedButton(
                                            onClick = { deleteUserTarget = user },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("remove_pending_user_${user.uid}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "ተጠቃሚ አስወግድ", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            SectionHeader(
                                title = "የጸደቁ አገልጋዮች (${staffUsers.size})",
                                subtitle = "ኃላፊ፣ አስተዳዳሪዎች፣ ኦዲተሮች፣ ሥራ አስፈጻሚ እና ማዕከል"
                            )
                        }
                        items(staffUsers, key = { "app_${it.id.ifBlank { it.uid }}" }) { user ->
                            PortalCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName.ifBlank { user.email }, style = MaterialTheme.typography.titleSmall)
                                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "ስልክ፡ ${user.phone.ifBlank { "—" }} • ጾታ፡ ${user.sex.ifBlank { "—" }} • መታወቂያ፡ ${user.idNumber.ifBlank { "—" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (user.serviceDepartment.isNotBlank() || user.responsibility.isNotBlank()) {
                                            Text(
                                                text = "የአገልግሎት ክፍል፡ ${user.serviceDepartment.ifBlank { "—" }} • ኃላፊነት፡ ${user.responsibility.ifBlank { "—" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (user.role == UserRoles.AUDITOR) {
                                            Text(
                                                text = "የኦዲት ቡድን፡ ${user.assignedGroup.ifBlank { "ገና አልተመደበም" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ComplianceEmerald
                                            )
                                        }
                                    }
                                    RoleBadge(user.role)
                                }
                                if (user.uid != profile.uid) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedButton(
                                            onClick = { assignRoleTarget = user },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("change_role_${user.uid}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("ሚና / ቡድን ቀይር")
                                        }
                                        OutlinedButton(
                                            onClick = { deleteUserTarget = user },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("remove_staff_user_${user.uid}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "ተጠቃሚ አስወግድ", modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("አስወግድ")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            PortalCard(accentColor = HeritageGold) {
                                Text(
                                    text = "የተጠቃሚዎች መረጃ ቋት ለክፍሉ ኃላፊ ብቻ የተገደበ ነው",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = HeritageGold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "የአገልጋዮች መለያ ዝርዝር እና የይለፍ ቃል መቆጣጠሪያዎች የሚታዩት ለክፍሉ ኃላፊ ብቻ ነው።",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Access / Recovery Tickets
                    val openTickets = accessRequests.filter { it.status == "open" }
                    item {
                        SectionHeader(title = "የመለያ እገዛ እና ፍቃድ ጥያቄዎች (${openTickets.size})")
                    }
                    items(openTickets, key = { it.id }) { req ->
                        PortalCard(accentColor = MaterialTheme.colorScheme.secondary) {
                            Text("${req.requesterName} (${req.requesterEmail})", style = MaterialTheme.typography.titleSmall)
                            Text("ዓይነት: ${req.requestType} — ${req.details}", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onResolveAccessRequest(req.id, "resolved") }) { Text("ተፈትቷል") }
                                OutlinedButton(onClick = { onResolveAccessRequest(req.id, "dismissed") }) { Text("ዝጋ") }
                            }
                        }
                    }
                }
                2 -> {
                    // Owner-Only Editable Admin Candidates
                    if (isOwner) {
                        ownerAdminCandidatesItems(
                            candidates = adminCandidates,
                            allUsers = allUsers,
                            statusFilter = candidateStatusFilter,
                            searchQuery = candidateSearchQuery,
                            onStatusFilterChange = { candidateStatusFilter = it },
                            onSearchQueryChange = { candidateSearchQuery = it },
                            onAddCandidate = { showAddCandidateDialog = true },
                            onEditCandidate = { candidate -> editingCandidate = candidate },
                            onDeleteCandidate = { candidate -> deletingCandidate = candidate },
                            onPromoteCandidate = { candidate, matchedUser ->
                                onApproveOrRejectUser(matchedUser.uid, UserStatuses.APPROVED, UserRoles.ADMIN, "")
                                onSaveAdminCandidate(candidate.copy(status = AdminCandidateStatuses.APPROVED))
                            }
                        )
                    }
                }
                3 -> {
                    // Owner-Only User Database, Role/Group Control & Excel (.xlsx) Export
                    if (isOwner) {
                        ownerDatabaseItems(
                            ownerProfile = profile,
                            allUsers = allUsers,
                            accessRequests = accessRequests,
                            dbCounts = ownerDbCounts,
                            searchQuery = dbSearchQuery,
                            roleFilter = dbRoleFilter,
                            onSearchQueryChange = { dbSearchQuery = it },
                            onRoleFilterChange = { dbRoleFilter = it },
                            onOpenAssignRole = { target -> assignRoleTarget = target },
                            onOpenEditProfile = { target -> editProfileTarget = target },
                            onOpenResetPassword = { target -> resetPasswordTarget = target },
                            onDeleteUserRequest = { target -> deleteUserTarget = target },
                            onResolveTicket = onResolveAccessRequest,
                            onExportUsersXlsx = {
                                XlsxExportUtils.exportUsersAsXlsxAndShare(context, allUsers)
                            },
                            onExportUsersDocx = {
                                MediaAndExportUtils.exportTableAsDocx(
                                    context = context,
                                    fileName = "WKU_Audit_Users",
                                    reportTitle = "የተመዘገቡ ተጠቃሚዎች ዝርዝር (${allUsers.size})",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = settings.leaderTitle,
                                    leaderName = settings.leaderNamePlaceholder,
                                    headers = listOf("ሙሉ ስም", "ስልክ", "ሚና", "ጾታ", "መታወቂያ", "የአገልግሎት ክፍል", "ኃላፊነት", "ቡድን"),
                                    rows = allUsers.map { u ->
                                        val roleLabel = when (u.role) {
                                            UserRoles.OWNER -> "ኃላፊ"
                                            UserRoles.ADMIN -> "አስተዳዳሪ"
                                            UserRoles.AUDITOR -> "ኦዲተር"
                                            UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
                                            UserRoles.MAEKEL -> "ማዕከል"
                                            else -> "ጎብኚ"
                                        }
                                        listOf(
                                            u.displayName.ifBlank { "—" },
                                            u.phone.ifBlank { "—" },
                                            roleLabel,
                                            u.sex.ifBlank { "—" },
                                            u.idNumber.ifBlank { "—" },
                                            u.serviceDepartment.ifBlank { "—" },
                                            u.responsibility.ifBlank { "—" },
                                            if (u.role == UserRoles.AUDITOR) u.assignedGroup.ifBlank { "ያልተመደበ" } else "—"
                                        )
                                    }
                                )
                            },
                            onExportBackup = {
                                MediaAndExportUtils.exportJsonBackupAndShare(
                                    context = context,
                                    fileName = "WKU_Audit_Backup.json",
                                    jsonPayload = onBuildJsonBackup()
                                )
                            }
                        )
                    }
                }
                4 -> {
                    // Owner-Only Global Settings, Placeholders & Secured Ownership Transfer
                    item {
                        OwnerSettingsPanel(
                            profile = profile,
                            settings = settings,
                            allUsers = allUsers,
                            isBusy = isBusy,
                            fiscalYearArchives = fiscalYearArchives,
                            onSave = onSaveGlobalSettings,
                            onSeedTemplates = onSeedOfficialTemplates,
                            onExportBackup = {
                                MediaAndExportUtils.exportJsonBackupAndShare(
                                    context = context,
                                    fileName = "WKU_Audit_Backup.json",
                                    jsonPayload = onBuildJsonBackup()
                                )
                            },
                            onBuildLiveArchiveBundle = onBuildLiveArchiveBundle,
                            onSaveArchiveSnapshotOnly = onSaveArchiveSnapshotOnly,
                            onPerformFreshStart = onPerformFreshStart,
                            onTransferOwnership = onTransferOwnership
                        )
                    }
                }
                5 -> {
                    // Owner-Only Master Inspection Oversight & Override
                    item {
                        SectionHeader(
                            title = "የኦዲት ክፍል ኃላፊ ኢንስፔክሽን ቁጥጥር",
                            subtitle = "ማንኛውንም የስብሰባ ኢንስፔክሽን ሪፖርት ከታሪክ ጋር ይመልከቱና ያስተካክሉ"
                        )
                    }
                    if (inspectionReports.isEmpty()) {
                        item { EmptyStateCard(Icons.Filled.Shield, "ሪፖርት የለም", "የተመዘገቡ የኢንስፔክሽን ሪፖርቶች እዚህ ይታያሉ።") }
                    } else {
                        items(inspectionReports, key = { "ov_${it.id}" }) { rep ->
                            PortalCard(accentColor = HeritageGold) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(rep.meetingTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    RiskBadge(rep.riskRating)
                                }
                                val statusAm = when (rep.status.lowercase()) {
                                    "resolved" -> "ተፈትቷል"
                                    "open" -> "ክፍት"
                                    else -> rep.status
                                }
                                Text("ቀን፡ ${rep.meetingDate} • ሁኔታ፡ $statusAm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (rep.overrideHistory.isNotBlank()) {
                                    Text("የማስተካከያ ታሪክ፡ ${rep.overrideHistory}", style = MaterialTheme.typography.labelSmall, color = HeritageGold)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { overrideTarget = rep },
                                    modifier = Modifier.testTag("owner_override_${rep.id}")
                                ) {
                                    Text("በኃላፊ አስተካክል")
                                }
                            }
                        }
                    }
                }
                6 -> {
                    // Dynamic Form Builder (Owner creates; all approved members fill & submit)
                    item {
                        SectionHeader(
                            title = "ብጁ የኦዲት ቅጾች (${dynamicForms.size})",
                            subtitle = when {
                                isOwner -> "ኃላፊ በጽሑፍ፣ ቁጥር፣ ብር፣ ምርጫ፣ ቀን እና ፎቶ መስኮች ብጁ ቅጾችን መፍጠር ይችላል"
                                isAdminOrOwner -> "ንቁ የክፍል ኦዲት ቅጾችን ይሙሉና ይላኩ (መሰረዝ ለኃላፊ ብቻ ነው)"
                                else -> "ንቁ የክፍል ኦዲት ቅጾችን ይሙሉና ይላኩ (መፍጠርና መሰረዝ ለኃላፊ ብቻ ነው)"
                            },
                            actionLabel = if (isOwner) "+ አዲስ ቅጽ ፍጠር" else null,
                            onAction = if (isOwner) { { showCreateFormDialog = true } } else null
                        )
                    }
                    if (dynamicForms.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.DynamicForm,
                                title = "ብጁ ቅጽ አልተፈጠረም",
                                message = "የኦዲት ክፍል ኃላፊ አዳዲስ የኦዲት ቅጾችን እዚህ መፍጠር ይችላል።",
                                actionLabel = if (isOwner) "ቅጽ ፍጠር" else null,
                                onAction = if (isOwner) { { showCreateFormDialog = true } } else null
                            )
                        }
                    } else {
                        items(dynamicForms, key = { it.id }) { form ->
                            val count = dynamicSubmissions.count { it.formId == form.id }
                            PortalCard(accentColor = HeritageGold) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(form.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    StatusPill("$count ምላሾች", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                if (form.description.isNotBlank()) {
                                    Text(form.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(
                                        text = eotcModuleDisplayLabel(form.targetModule),
                                        containerColor = HeritageGold.copy(alpha = 0.18f),
                                        contentColor = HeritageGold
                                    )
                                    StatusPill(
                                        text = "${form.fields.size} መስኮች",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { fillingForm = form },
                                    modifier = Modifier.testTag("fill_dynamic_form_${form.id}")
                                ) {
                                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ቅጹን ሙላ")
                                }
                            }
                        }
                    }
                    if (dynamicSubmissions.isNotEmpty()) {
                        item { SectionHeader(title = "የተላኩ የቅጽ ምላሾች (${dynamicSubmissions.size})") }
                        items(dynamicSubmissions.take(15), key = { it.id }) { sub ->
                            val formSections = listOf(
                                "የቅጽ መረጃ" to listOf(
                                    "የቅጽ ርዕስ፡ ${sub.formTitle}",
                                    "ቅጹን የሞላው ባለሙያ፡ ${sub.submitterName}"
                                ),
                                "የተሞሉ መረጃዎች" to sub.answers.lines()
                            )
                            PortalCard {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sub.formTitle, style = MaterialTheme.typography.titleSmall, color = HeritageGold, fontWeight = FontWeight.Bold)
                                        Text("ላኪ፡ ${sub.submitterName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                MediaAndExportUtils.exportTextSectionsAsPdf(
                                                    context = context,
                                                    fileName = "WKU_EOTC_Form_${sub.id.take(8)}",
                                                    reportTitle = sub.formTitle,
                                                    fiscalYear = settings.fiscalYear,
                                                    leaderTitle = settings.leaderTitle,
                                                    leaderName = settings.leaderNamePlaceholder,
                                                    sections = formSections
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ፒዲኤፍ", style = MaterialTheme.typography.labelSmall)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                MediaAndExportUtils.exportTextSectionsAsDocx(
                                                    context = context,
                                                    fileName = "WKU_EOTC_Form_${sub.id.take(8)}",
                                                    reportTitle = sub.formTitle,
                                                    fiscalYear = settings.fiscalYear,
                                                    leaderTitle = settings.leaderTitle,
                                                    leaderName = settings.leaderNamePlaceholder,
                                                    sections = formSections
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ወርድ", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(sub.answers, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (isOwner) {
        assignRoleTarget?.let { target ->
            OwnerAssignRoleDialog(
                targetUser = target,
                isBusy = isBusy,
                onDismiss = { assignRoleTarget = null },
                onConfirm = { uid, newRole, assignedGroup ->
                    onApproveOrRejectUser(uid, UserStatuses.APPROVED, newRole, assignedGroup)
                    assignRoleTarget = null
                }
            )
        }

        editProfileTarget?.let { target ->
            OwnerEditUserProfileDialog(
                targetUser = target,
                isBusy = isBusy,
                onDismiss = { editProfileTarget = null },
                onSave = { uid, name, phone, sex, idNum, abat, dept, batch, servDept, resp ->
                    onOwnerUpdateUserProfile(uid, name, phone, sex, idNum, abat, dept, batch, servDept, resp)
                    editProfileTarget = null
                }
            )
        }

        resetPasswordTarget?.let { target ->
            OwnerResetPasswordDialog(
                targetUser = target,
                isBusy = isBusy,
                onDismiss = { resetPasswordTarget = null },
                onSaveNewPassword = { uid, newPw, onSaved ->
                    onOwnerResetUserPassword(uid, newPw, onSaved)
                }
            )
        }

        if (showAddCandidateDialog || editingCandidate != null) {
            AdminCandidateEditorDialog(
                initial = editingCandidate,
                teamRosters = teamRosters,
                allUsers = allUsers,
                onDismiss = {
                    showAddCandidateDialog = false
                    editingCandidate = null
                },
                onSave = { candidate ->
                    onSaveAdminCandidate(candidate)
                    showAddCandidateDialog = false
                    editingCandidate = null
                }
            )
        }

        deletingCandidate?.let { candidate ->
            AlertDialog(
                onDismissRequest = { deletingCandidate = null },
                title = { Text("ዕጩ ይሰረዝ?") },
                text = { Text("${candidate.fullName} ከአስተዳዳሪ ዕጩዎች ዝርዝር ይሰረዛል።") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteAdminCandidate(candidate.id)
                            deletingCandidate = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_candidate_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingCandidate = null }) { Text("ይቅር") }
                }
            )
        }

        deleteUserTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteUserTarget = null },
                title = { Text("ተጠቃሚ ከስርዓቱ ይወገድ?") },
                text = {
                    Text("${target.displayName.ifBlank { target.email }} (${target.email}) ከስርዓቱ መዝገብ ላይ ይወገዳል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteUser(target.uid)
                            deleteUserTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_user_button")
                    ) { Text("አስወግድ") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteUserTarget = null }) { Text("ይቅር") }
                }
            )
        }
    }

    overrideTarget?.let { rep ->
        var risk by remember(rep) { mutableStateOf(rep.riskRating) }
        var status by remember(rep) { mutableStateOf(rep.status) }
        var cap by remember(rep) { mutableStateOf(rep.correctiveActions) }
        var reason by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { overrideTarget = null },
            title = { Text("የኃላፊ ማሻሻያ — ${rep.meetingTitle}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("low" to "ዝቅተኛ", "medium" to "መካከለኛ", "high" to "ከፍተኛ").forEach { (r, label) ->
                            FilterChip(selected = risk == r, onClick = { risk = r }, label = { Text(label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("submitted" to "የቀረበ", "reviewed" to "የታየ", "resolved" to "የተፈታ").forEach { (s, label) ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(label) })
                        }
                    }
                    OutlinedTextField(value = cap, onValueChange = { cap = it }, label = { Text("የማስተካከያ እርምጃዎች") })
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("የማሻሻያ ምክንያት *") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val combinedHistory = listOf(rep.overrideHistory, "[ኃላፊ ${profile.displayName}]፡ $reason")
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                        onOverrideInspection(rep.id, risk, status, cap, combinedHistory)
                        overrideTarget = null
                    },
                    enabled = reason.isNotBlank()
                ) { Text("አጽድቅ") }
            },
            dismissButton = { TextButton(onClick = { overrideTarget = null }) { Text("ይቅር") } }
        )
    }

    if (showCreateFormDialog) {
        EotcCreateDynamicFormDialog(
            settings = settings,
            onDismiss = { showCreateFormDialog = false },
            onPublish = { title, desc, module, fields ->
                onCreateDynamicForm(title, desc, module, fields)
                showCreateFormDialog = false
            }
        )
    }

    fillingForm?.let { form ->
        EotcFillDynamicFormDialog(
            form = form,
            settings = settings,
            auditorName = profile.displayName,
            onDismiss = { fillingForm = null },
            onSubmit = { summary ->
                onSubmitDynamicForm(form.id, form.title, summary, profile.displayName)
                fillingForm = null
            }
        )
    }
}

@Composable
private fun OwnerSettingsPanel(
    profile: UserProfile,
    settings: SystemSettings,
    allUsers: List<UserProfile>,
    isBusy: Boolean,
    fiscalYearArchives: List<FiscalYearArchive>,
    onSave: (SystemSettings) -> Unit,
    onSeedTemplates: () -> Unit,
    onExportBackup: () -> Unit,
    onBuildLiveArchiveBundle: () -> OrganizedArchiveBundle,
    onSaveArchiveSnapshotOnly: (title: String, notes: String, onSaved: () -> Unit) -> Unit,
    onPerformFreshStart: (options: FreshStartResetOptions, onCompleted: () -> Unit) -> Unit,
    onTransferOwnership: (targetUid: String, targetEmail: String, onTransferred: () -> Unit) -> Unit
) {
    var fiscalYear by remember(settings) { mutableStateOf(settings.fiscalYear) }
    var leaderTitle by remember(settings) { mutableStateOf(settings.leaderTitle) }
    var leaderName by remember(settings) { mutableStateOf(settings.leaderNamePlaceholder) }
    var gaBudget by remember(settings) { mutableStateOf(settings.gaApprovedBudget.toString()) }
    var gaMinutes by remember(settings) { mutableStateOf(settings.gaMinutesRef) }
    var pointsTarget by remember(settings) { mutableStateOf(settings.totalPlanPointsTarget.toString()) }
    var breadTiers by remember(settings) { mutableStateOf(settings.breadPriceTiers) }
    var customLogo by remember(settings) { mutableStateOf(settings.customLogoBase64) }
    var planWindowEnabled by remember(settings) { mutableStateOf(settings.monthlyPlanWindowEnabled) }
    var planOpenDayStr by remember(settings) { mutableStateOf(settings.monthlyPlanOpenDay.toString()) }
    var planDeadlineDayStr by remember(settings) { mutableStateOf(settings.monthlyPlanDeadlineDay.toString()) }
    var planForceClosed by remember(settings) { mutableStateOf(settings.monthlyPlanForceClosed) }
    var showOwnershipTransferDialog by remember { mutableStateOf(false) }

    val previewWindowStatus = remember(planWindowEnabled, planOpenDayStr, planDeadlineDayStr, planForceClosed) {
        val openD = (planOpenDayStr.toIntOrNull() ?: 1).coerceIn(1, 30)
        val closeD = (planDeadlineDayStr.toIntOrNull() ?: 10).coerceIn(openD, 30)
        com.example.utils.EthiopianCalendarUtils.monthlyPlanWindowStatus(
            settings.copy(
                monthlyPlanWindowEnabled = planWindowEnabled,
                monthlyPlanOpenDay = openD.toLong(),
                monthlyPlanDeadlineDay = closeD.toLong(),
                monthlyPlanForceClosed = planForceClosed
            )
        )
    }

    val eligibleRecipients = remember(allUsers, profile.uid) {
        allUsers.filter {
            it.uid.isNotBlank() &&
                it.uid != profile.uid &&
                it.status == UserStatuses.APPROVED
        }.sortedBy { it.displayName.lowercase() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PortalCard(accentColor = HeritageGold) {
            Text("የኦዲት ክፍል ኃላፊ ዓለም አቀፍ ቅንብሮች", style = MaterialTheme.typography.titleMedium, color = HeritageGold)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(value = fiscalYear, onValueChange = { fiscalYear = it }, label = { Text("የበጀት ዓመት") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = leaderTitle, onValueChange = { leaderTitle = it }, label = { Text("የኃላፊ ማዕረግ") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = leaderName, onValueChange = { leaderName = it }, label = { Text("የኃላፊ ስም") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = gaBudget, onValueChange = { gaBudget = it }, label = { Text("በጠቅላላ ጉባኤ የጸደቀ በጀት (ብር)") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = gaMinutes, onValueChange = { gaMinutes = it }, label = { Text("የጠቅላላ ጉባኤ ቃለ ጉባኤ ቁጥር") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = breadTiers, onValueChange = { breadTiers = it }, label = { Text("የጾም ዳቦ ዋጋ ደረጃዎች (ለምሳሌ 9,10,11,12,15)") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))

            // Executive Monthly Action Plan Submission Window (10 Depts + ጽሕፈት ቤት)
            Surface(
                color = AuditSapphire.copy(alpha = 0.07f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "የወርሐዊ ዕቅድ መሙያ ጊዜ ገደብ (ለሥራ አስፈጻሚ)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = AuditSapphire
                            )
                            Text(
                                text = "ዛሬ (ኢት.)፡ ${com.example.utils.EthiopianCalendarUtils.todayWithDayOfWeek()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (previewWindowStatus.isOpen) "ክፍት ነው" else "ተዘግቷል",
                            containerColor = if (previewWindowStatus.isOpen) ComplianceEmerald.copy(alpha = 0.16f) else AlertCrimson.copy(alpha = 0.16f),
                            contentColor = if (previewWindowStatus.isOpen) ComplianceEmerald else AlertCrimson
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "በየወሩ በተወሰነ ቀን ገደብ ብቻ ይክፈት",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = planWindowEnabled,
                            onCheckedChange = { planWindowEnabled = it }
                        )
                    }
                    if (planWindowEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = planOpenDayStr,
                                onValueChange = { raw -> planOpenDayStr = raw.filter { it.isDigit() }.take(2) },
                                label = { Text("መክፈቻ ቀን (1-30)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = planDeadlineDayStr,
                                onValueChange = { raw -> planDeadlineDayStr = raw.filter { it.isDigit() }.take(2) },
                                label = { Text("መዝጊያ ቀን (1-30)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "አሁኑኑ በባለቤት ትዕዛዝ ዝጋ (Force Close)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (planForceClosed) AlertCrimson else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = planForceClosed,
                            onCheckedChange = { planForceClosed = it }
                        )
                    }
                    Text(
                        text = previewWindowStatus.statusLabelAmharic,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (previewWindowStatus.isOpen) ComplianceEmerald else AlertCrimson
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            PhotoAttachmentPicker(
                label = "የግቢ ጉባኤ አርማ ቀይር",
                base64Image = customLogo,
                onImagePicked = { customLogo = it },
                testTag = "custom_logo_picker"
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Automatic GitHub Update Availability Status (Zero manual setup)
            Surface(
                color = ComplianceEmerald.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                val updateCtx = LocalContext.current
                val updateState by AppUpdateManager.uiState.collectAsStateWithLifecycle()
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ራስ-ሰር የመተግበሪያ ማዘመኛ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                            Text(
                                text = "አሁን ያለው ስሪት፡ v${AppUpdateManager.installedVersionName()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (updateState) {
                            is AppUpdateUiState.UpdateAvailable,
                            is AppUpdateUiState.ReadyToInstall -> StatusPill(
                                text = "አዲስ ስሪት አለ",
                                containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                contentColor = ComplianceEmerald
                            )
                            is AppUpdateUiState.Downloading -> StatusPill(
                                text = "በመውረድ ላይ",
                                containerColor = AuditSapphire.copy(alpha = 0.16f),
                                contentColor = AuditSapphire
                            )
                            else -> StatusPill(
                                text = "ወቅታዊ",
                                containerColor = ComplianceEmerald.copy(alpha = 0.12f),
                                contentColor = ComplianceEmerald
                            )
                        }
                    }
                    when (val st = updateState) {
                        is AppUpdateUiState.UpdateAvailable -> {
                            Text(
                                text = "አዲስ ማዘመኛ ዝግጁ ነው፡ v${st.info.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ComplianceEmerald,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                onClick = { AppUpdateManager.startDownloadAndInstall(updateCtx, st.info) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("v${st.info.versionName} አዘምን (ሳይሰረዝ)")
                            }
                        }
                        is AppUpdateUiState.UpToDate -> Text(
                            text = "መተግበሪያው ወቅታዊ ነው (v${st.versionName} • ${st.checkedAt})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        is AppUpdateUiState.Error -> Text(
                            text = st.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson
                        )
                        else -> Unit
                    }
                    OutlinedButton(
                        onClick = {
                            AppUpdateManager.checkForUpdates(
                                context = updateCtx,
                                settings = settings,
                                manual = true,
                                autoInstallIfPermitted = true
                            )
                        },
                        enabled = updateState !is AppUpdateUiState.Checking && updateState !is AppUpdateUiState.Downloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("owner_check_github_update_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (updateState is AppUpdateUiState.Checking) "በመፈተሽ ላይ..."
                            else "ማዘመኛ ፈትሽ"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = {
                    val safeOpenDay = (planOpenDayStr.toIntOrNull() ?: 1).coerceIn(1, 30)
                    val safeDeadlineDay = (planDeadlineDayStr.toIntOrNull() ?: 10).coerceIn(safeOpenDay, 30)
                    val updatedSettings = settings.copy(
                        fiscalYear = fiscalYear,
                        leaderTitle = leaderTitle,
                        leaderNamePlaceholder = leaderName,
                        gaApprovedBudget = gaBudget.toDoubleOrNull() ?: 0.0,
                        gaMinutesRef = gaMinutes,
                        totalPlanPointsTarget = pointsTarget.toDoubleOrNull() ?: 100.0,
                        breadPriceTiers = breadTiers,
                        customLogoBase64 = customLogo,
                        monthlyPlanWindowEnabled = planWindowEnabled,
                        monthlyPlanOpenDay = safeOpenDay.toLong(),
                        monthlyPlanDeadlineDay = safeDeadlineDay.toLong(),
                        monthlyPlanForceClosed = planForceClosed
                    )
                    onSave(updatedSettings)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_global_settings_btn")
            ) { Text("ቅንብሮችን አስቀምጥ") }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onSeedTemplates, modifier = Modifier.weight(1f)) {
                    Text("10 ክፍላት ጫን")
                }
                OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                    Text("የመረጃ ቅጂ አውጣ")
                }
            }
        }

        // Non-Destructive Fresh Default Start + Organized Record Archive Vault & File Exporter (Owner-only)
        OwnerFreshStartAndArchiveSection(
            currentOwner = profile,
            settings = settings,
            isBusy = isBusy,
            fiscalYearArchives = fiscalYearArchives,
            onBuildLiveBundle = onBuildLiveArchiveBundle,
            onSaveArchiveSnapshotOnly = onSaveArchiveSnapshotOnly,
            onPerformFreshStart = onPerformFreshStart
        )

        // Secured Ownership Transfer Card (Owner-only)
        PortalCard(accentColor = AlertCrimson) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = AlertCrimson,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የመተግበሪያ ባለቤትነት ማስተላለፊያ",
                        style = MaterialTheme.typography.titleMedium,
                        color = AlertCrimson
                    )
                    Text(
                        text = "የኃላፊነት ባለቤትነትን በ3 ደረጃ ደህንነቱ በተጠበቀ ማረጋገጫ ለሌላ የጸደቀ ተጠቃሚ ያስተላልፉ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = AlertCrimson.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.35f)),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ማሳሰቢያ፡ ባለቤትነቱ ሲተላለፍ አዲሱ ባለቤት ሙሉ የባለቤትነት ቁጥጥር ያገኛል፤ የእርስዎ ሚና ደግሞ ወዲያውኑ ወደ አስተዳዳሪነት (Admin) ይቀየራል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { showOwnershipTransferDialog = true },
                enabled = !isBusy && eligibleRecipients.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_ownership_transfer_btn")
            ) {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (eligibleRecipients.isEmpty()) {
                        "ባለቤትነት የሚቀበል የጸደቀ ተጠቃሚ የለም"
                    } else {
                        "ባለቤትነት አስተላልፍ (${eligibleRecipients.size} ብቁ ተጠቃሚዎች)"
                    }
                )
            }
        }
    }

    if (showOwnershipTransferDialog) {
        SecuredOwnershipTransferDialog(
            currentOwner = profile,
            eligibleRecipients = eligibleRecipients,
            isBusy = isBusy,
            onDismiss = { showOwnershipTransferDialog = false },
            onConfirmTransfer = { target ->
                onTransferOwnership(target.uid, target.email) {
                    showOwnershipTransferDialog = false
                }
            }
        )
    }
}

@Composable
private fun SecuredOwnershipTransferDialog(
    currentOwner: UserProfile,
    eligibleRecipients: List<UserProfile>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmTransfer: (UserProfile) -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTarget by remember { mutableStateOf<UserProfile?>(null) }
    var confirmOwnerEmail by remember { mutableStateOf("") }
    var confirmTargetEmail by remember { mutableStateOf("") }
    var ownerPasswordInput by remember { mutableStateOf("") }
    var verificationError by remember { mutableStateOf<String?>(null) }
    var acknowledgedIrreversible by remember { mutableStateOf(false) }
    var confirmationPhrase by remember { mutableStateOf("") }

    val hasPortalPassword = currentOwner.portalPasswordHash.isNotBlank()
    val filteredUsers = remember(eligibleRecipients, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) eligibleRecipients
        else eligibleRecipients.filter {
            it.displayName.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.role.lowercase().contains(q)
        }
    }

    val isPhraseValid = confirmationPhrase.trim().equals("TRANSFER", ignoreCase = true) ||
        confirmationPhrase.trim() == "ባለቤትነት አስተላልፍ"

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = AlertCrimson) },
        title = {
            Column {
                Text(
                    text = "የባለቤትነት ማስተላለፊያ (ደረጃ $step / 3)",
                    style = MaterialTheme.typography.titleMedium,
                    color = AlertCrimson
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { step / 3f },
                    color = AlertCrimson,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (step) {
                    1 -> {
                        Text(
                            text = "ደረጃ 1፡ አዲሱን የመተግበሪያው ባለቤት (Owner) ይምረጡ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("በስም ወይም ኢሜይል ይፈልጉ") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (filteredUsers.isEmpty()) {
                            Text(
                                text = "የሚዛመድ የጸደቀ ተጠቃሚ አልተገኘም።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredUsers.forEach { user ->
                                val isSelected = selectedTarget?.uid == user.uid
                                Surface(
                                    color = if (isSelected) AlertCrimson.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) AlertCrimson else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedTarget = user }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { selectedTarget = user }
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.displayName.ifBlank { user.email },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = user.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val roleDisplay = when (user.role) {
                                                UserRoles.OWNER -> "ባለቤት (Owner)"
                                                UserRoles.ADMIN -> "አስተዳዳሪ (Admin)"
                                                UserRoles.AUDITOR -> "ኦዲተር (Auditor)"
                                                UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
                                                UserRoles.MAEKEL -> "ማዕከል"
                                                UserRoles.VISITOR -> "ጎብኚ (Visitor)"
                                                else -> user.role
                                            }
                                            Text(
                                                text = "አሁን ያለው ሚና፡ $roleDisplay",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val target = selectedTarget
                        Text(
                            text = "ደረጃ 2፡ የባለቤት ማንነት እና የተቀባይ ኢሜይል ማረጋገጫ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("የተመረጠው አዲስ ባለቤት፡ ${target?.displayName.orEmpty()}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("ኢሜይል፡ ${target?.email.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        OutlinedTextField(
                            value = confirmOwnerEmail,
                            onValueChange = {
                                confirmOwnerEmail = it
                                verificationError = null
                            },
                            label = { Text("የእርስዎን (የአሁኑ ባለቤት) ኢሜይል ያስገቡ") },
                            placeholder = { Text(currentOwner.email) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmTargetEmail,
                            onValueChange = {
                                confirmTargetEmail = it
                                verificationError = null
                            },
                            label = { Text("የአዲሱን ባለቤት ኢሜይል በትክክል ይጻፉ") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (hasPortalPassword) {
                            OutlinedTextField(
                                value = ownerPasswordInput,
                                onValueChange = {
                                    ownerPasswordInput = it
                                    verificationError = null
                                },
                                label = { Text("የፖርታል ይለፍ ቃልዎን ያረጋግጡ *") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        verificationError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCrimson
                            )
                        }
                    }

                    3 -> {
                        val target = selectedTarget
                        Text(
                            text = "ደረጃ 3፡ የመጨረሻ የባለቤትነት ማስተላለፊያ ማረጋገጫ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = AlertCrimson
                        )
                        Surface(
                            color = AlertCrimson.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.4f)),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text("አስተላላፊ (አሁን ባለቤት)፡ ${currentOwner.displayName} (${currentOwner.email})", style = MaterialTheme.typography.bodySmall)
                                Text("ተቀባይ (አዲስ ባለቤት)፡ ${target?.displayName.orEmpty()} (${target?.email.orEmpty()})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("ከሽግግሩ በኋላ የእርስዎ ሚና፡ አስተዳዳሪ (Admin)", style = MaterialTheme.typography.bodySmall, color = AlertCrimson)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { acknowledgedIrreversible = !acknowledgedIrreversible }
                        ) {
                            Checkbox(
                                checked = acknowledgedIrreversible,
                                onCheckedChange = { acknowledgedIrreversible = it }
                            )
                            Text(
                                text = "ባለቤትነቱ ወዲያውኑ እንደሚተላለፍ እና የባለቤትነት ፍቃዴ ወደ አስተዳዳሪነት እንደሚቀየር ተረድቻለሁ።",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedTextField(
                            value = confirmationPhrase,
                            onValueChange = { confirmationPhrase = it },
                            label = { Text("ለማረጋገጥ TRANSFER ወይም ባለቤትነት አስተላልፍ ይጻፉ") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (step) {
                1 -> Button(
                    onClick = { step = 2 },
                    enabled = selectedTarget != null
                ) { Text("ቀጣይ") }

                2 -> Button(
                    onClick = {
                        val target = selectedTarget ?: return@Button
                        val ownerOk = confirmOwnerEmail.trim().equals(currentOwner.email.trim(), ignoreCase = true)
                        val targetOk = confirmTargetEmail.trim().equals(target.email.trim(), ignoreCase = true)
                        val pwOk = !hasPortalPassword || PasswordSecurityUtils.verifyPassword(
                            ownerPasswordInput,
                            currentOwner.portalPasswordHash
                        )
                        when {
                            !ownerOk -> verificationError = "የአሁኑ ባለቤት ኢሜይል በትክክል አልተመሳሰለም።"
                            !targetOk -> verificationError = "የአዲሱ ባለቤት ኢሜይል ከተመረጠው ተጠቃሚ ጋር አልተመሳሰለም።"
                            !pwOk -> verificationError = "የፖርታል ይለፍ ቃልዎ ትክክል አይደለም።"
                            else -> {
                                verificationError = null
                                step = 3
                            }
                        }
                    }
                ) { Text("አረጋግጥና ቀጥል") }

                else -> Button(
                    onClick = { selectedTarget?.let { onConfirmTransfer(it) } },
                    enabled = !isBusy && selectedTarget != null && acknowledgedIrreversible && isPhraseValid,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("ባለቤትነት አስተላልፍ")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (step > 1 && !isBusy) {
                    TextButton(onClick = { step -= 1 }) { Text("ተመለስ") }
                }
                TextButton(onClick = onDismiss, enabled = !isBusy) { Text("ይቅር") }
            }
        }
    )
}

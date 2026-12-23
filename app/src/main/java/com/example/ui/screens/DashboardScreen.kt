package com.example.ui.screens

import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils

/**
 * Role-Aware Executive Dashboard Screen:
 * - ALL roles see Spiritual Teachings (top) & Gibi Gubae Vision/Mission/Objectives (plan-only priority).
 * - Visitor: Teachings, Audit Service Notices, Mission/Vision, 10 Departments, Audit Duties, Fasting Bread Purpose.
 * - Auditor: Hides KPI metrics, Monthly Budget, Unpaid Dube, Finance/Budget/Bread quick actions, and Final Report.
 * - Sira Asfetsami: Teachings, Mission/Vision, KPIs, Monthly Budget (read-only), Finance/Budget/10 Depts quick actions, Executive notices.
 * - Maekel: Teachings, Mission/Vision, KPIs, Monthly Budget (read-only), Center & Group notices; hides Final Report.
 * - Owner & Admin: Full executive dashboard & controls.
 */
@Composable
fun DashboardScreen(
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    monthlyPlans: List<MonthlyActionPlan>,
    inspectionReports: List<InspectionReport>,
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    broadcasts: List<BroadcastNotice>,
    spiritualTeachings: List<SpiritualTeaching>,
    annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    myAccessRequests: List<AccessRequest> = emptyList(),
    isInitialSyncing: Boolean = false,
    isBusy: Boolean = false,
    onPostSpiritualTeaching: (SpiritualTeaching) -> Unit,
    onUpdateSpiritualTeaching: (String, SpiritualTeaching) -> Unit,
    onDeleteSpiritualTeaching: (String) -> Unit,
    onNavigateToRoute: (String) -> Unit,
    onOpenAuditTab: (Int) -> Unit,
    onAddMonthlyAllocation: (MonthlyActionPlan) -> Unit,
    onAddMonthlyExpense: (FinanceLedgerEntry) -> Unit,
    onSeedOfficialTemplates: () -> Unit,
    onSaveMissionVisionPlan: (vision: String, mission: String, objectives: String, plan: String) -> Unit = { _, _, _, _ -> },
    onUpdateScheduledPlanTasks: (docId: String, scheduledTasksJson: String) -> Unit = { _, _ -> },
    onSubmitJoinRoleRequest: ((details: String) -> Unit)? = null
) {
    val isVisitor = profile.role == UserRoles.VISITOR
    val isAuditor = profile.role == UserRoles.AUDITOR
    val isSiraAsfetsami = profile.role == UserRoles.SIRA_ASFETSAMI
    val isMaekel = profile.role == UserRoles.MAEKEL
    val isOwner = profile.role == UserRoles.OWNER
    val isOwnerOrAdmin = isOwner || profile.role == UserRoles.ADMIN

    val showKpiAndBudget = isOwnerOrAdmin || isSiraAsfetsami || isMaekel
    val showUnpaidDubeAlert = isOwnerOrAdmin
    val showFinalReportAction = isOwnerOrAdmin

    val realDepartmentsCount = remember(departments) {
        departments.count { !ExecutiveOfficeIds.isExecutiveOffice(it) }
    }

    val roleFilteredBroadcasts = remember(profile.role, broadcasts) {
        when (profile.role) {
            UserRoles.VISITOR -> broadcasts.filter { it.targetTeam == "visitor" }
            UserRoles.SIRA_ASFETSAMI -> broadcasts.filter { it.targetTeam == "sira_asfetsami" }
            UserRoles.MAEKEL -> broadcasts.filter {
                it.targetTeam in listOf("maekel", "all", "operational", "finance", "bread_shift")
            }
            UserRoles.AUDITOR -> broadcasts.filter {
                it.targetTeam in listOf("all", "operational", "finance", "bread_shift")
            }
            else -> broadcasts
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("main_dashboard_list")
    ) {
        // 0. TOP OF DASHBOARD: መንፈሳዊ ትምህርቶች (visible to ALL roles)
        item(key = "spiritual_teachings_top") {
            SpiritualTeachingsTopSection(
                profile = profile,
                teachings = spiritualTeachings,
                onPostTeaching = onPostSpiritualTeaching,
                onUpdateTeaching = onUpdateSpiritualTeaching,
                onDeleteTeaching = onDeleteSpiritualTeaching
            )
        }

        // 1. Gibi Gubae Purpose, Vision, Mission & Plan (visible to ALL roles; editable by Owner)
        item(key = "gibi_gubae_mission_vision") {
            GibiGubaeMissionVisionCard(
                annualDocuments = annualDocuments,
                settings = settings,
                isOwner = isOwner,
                onSaveMissionVisionPlan = onSaveMissionVisionPlan
            )
        }

        // VISITOR-SPECIFIC DASHBOARD VIEW
        if (isVisitor) {
            item(key = "visitor_audit_service_notices") {
                SectionHeader(
                    title = "ስለ ኦዲት አገልግሎት የሚገልፅ ማስታወቂያ",
                    subtitle = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲትና ኢንስፔክሽን ክፍል"
                )
            }
            if (roleFilteredBroadcasts.isEmpty()) {
                item(key = "visitor_audit_info_default") {
                    PortalCard(accentColor = HeritageGold) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = HeritageGold)
                            Text(
                                text = "ስለ ኦዲትና ኢንስፔክሽን አገልግሎት",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HeritageGold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "የኦዲትና ኢንስፔክሽን ክፍል የግቢ ጉባኤው 10ሩ ክፍላት አገልግሎታቸውን በኢ/ኦ/ተ/ቤ/ክ ሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን መተዳደሪያ ደንብና ቀኖና መሠረት በግልጽነትና በተጠያቂነት እንዲፈጽሙ ክዋኔ ኦዲትና የፋይናንስ ቁጥጥር የሚያከናውን አገልግሎት ክፍል ነው።",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(roleFilteredBroadcasts.take(4), key = { "vis_notice_${it.id}" }) { notice ->
                    PortalCard(accentColor = if (notice.priority == "urgent") AlertCrimson else HeritageGold) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(notice.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = "ለጎብኚዎች",
                                containerColor = HeritageGold.copy(alpha = 0.18f),
                                contentColor = HeritageGold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = notice.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (onSubmitJoinRoleRequest != null) {
                item(key = "visitor_join_role_request_card") {
                    JoinRoleRequestCard(
                        profile = profile,
                        myAccessRequests = myAccessRequests,
                        isBusy = isBusy,
                        onSubmitJoinRoleRequest = onSubmitJoinRoleRequest
                    )
                }
            }

            item(key = "visitor_quick_explore") {
                SectionHeader(
                    title = "የግቢ ጉባኤው አገልግሎቶች",
                    subtitle = "10ሩ ክፍላት፣ የኦዲት ተግባራት እና የጾም ዳቦ ዓላማ"
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QuickActionCard(
                            icon = Icons.Filled.AccountTree,
                            title = "10 ክፍላት",
                            subtitle = "መዋቅር እና ዕቅድ",
                            accentColor = AuditSapphire,
                            onClick = { onNavigateToRoute("departments") },
                            testTag = "visitor_quick_departments",
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            icon = Icons.AutoMirrored.Filled.FactCheck,
                            title = "የኦዲት ተግባራት",
                            subtitle = "ክዋኔ እና ፋይናንስ ሥራዎች",
                            accentColor = ComplianceEmerald,
                            onClick = { onOpenAuditTab(0) },
                            testTag = "visitor_quick_audit",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AlertStripCard(
                        icon = Icons.Filled.BakeryDining,
                        title = "የጾም ዳቦ • ቁርሳችን ለቤተክርስቲያናችን",
                        subtitle = "ነዳያንን ለመደገፍ፣ ለማብላት፣ ለተማሪዎች ድጋፍና ለግቢ ጉባኤ አገልግሎት",
                        accentColor = HeritageGold,
                        actionLabel = "ተመልከት",
                        onClick = { onNavigateToRoute("bread") },
                        testTag = "visitor_quick_bread"
                    )
                }
            }
            return@LazyColumn
        }

        // Annual Plan Schedule Tracker has been relocated to ክፍላት (10) (DepartmentsScreen).

        // Seed CTA if templates haven't been loaded yet (Owner & Admin only)
        if (!isInitialSyncing && departments.isEmpty() && isOwnerOrAdmin) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountTree,
                    title = "የ10ሩ ክፍላት እና የመተዳደሪያ ደንብ መነሻ ዳታ አልተጫነም",
                    message = "የግቢ ጉባኤውን 10 ክፍላት፣ 32 የኦዲት ዕቅድ ተግባራት እና የመተዳደሪያ ደንብ አንቀጾችን በአንድ ጊዜ ይጫኑ።",
                    actionLabel = "መነሻ ዳታ ጫን",
                    onAction = onSeedOfficialTemplates
                )
            }
        }

        // 3. High-Level Department Metrics (HIDDEN for Auditor & Visitor)
        if (showKpiAndBudget) {
            item(key = "kpi_metrics_section") {
                SectionHeader(
                    title = "ዋና ዋና የክፍል መለኪያዎች",
                    subtitle = "ከተመዘገቡ መረጃዎች በቀጥታ የተሰሉ አኃዞች"
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricCard(
                        title = "የጸደቀ በጀት",
                        value = MediaAndExportUtils.formatBirr(metrics.gaApprovedBudget),
                        subtitle = "ወጪ: ${MediaAndExportUtils.formatBirr(metrics.totalSpentBudget)} • ቀሪ: ${MediaAndExportUtils.formatBirr(metrics.remainingBudget)}",
                        icon = Icons.Filled.AccountBalance,
                        accentColor = HeritageGold,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "የተጣራ ሒሳብ",
                        value = MediaAndExportUtils.formatBirr(metrics.netFinanceBalance),
                        subtitle = "ገቢ: ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}",
                        icon = Icons.Filled.Payments,
                        accentColor = if (metrics.netFinanceBalance >= 0) ComplianceEmerald else AlertCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricCard(
                        title = "የጾም ዳቦ ገቢ",
                        value = MediaAndExportUtils.formatBirr(metrics.breadNetRevenue),
                        subtitle = if (isOwnerOrAdmin) {
                            "ያልተከፈለ ዱቤ: ${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)}"
                        } else {
                            "የተሸጠ ዳቦ: ${metrics.breadTotalSold}"
                        },
                        icon = Icons.Filled.BakeryDining,
                        accentColor = if (isOwnerOrAdmin && metrics.breadUnpaidCreditDube > 0) AlertCrimson else ComplianceEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isSiraAsfetsami) {
                        KpiMetricCard(
                            title = "የክፍላት ዕቅድና ንብረት",
                            value = "$realDepartmentsCount ክፍላት",
                            subtitle = "${monthlyPlans.size} ወርሃዊ ዕቅድ • ${annualDocuments.size} ሰነድ • ${fixedAssets.size} ንብረት",
                            icon = Icons.Filled.Analytics,
                            accentColor = AuditSapphire,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Monthly Department Budget Card (Owner/Admin editable; Sira Asfetsami & Maekel read-only; HIDDEN for Auditor)
            item(key = "monthly_budget_card") {
                DepartmentBudgetCard(
                    fiscalYear = settings.fiscalYear,
                    departments = departments,
                    monthlyPlans = monthlyPlans,
                    financeLedger = financeLedger,
                    canEdit = isOwnerOrAdmin,
                    onAddMonthlyAllocation = onAddMonthlyAllocation,
                    onAddMonthlyExpense = onAddMonthlyExpense,
                    onOpenFullBudget = { onNavigateToRoute("budget") }
                )
            }
        }

        // 5. Priority Alert Banners (strictly role-scoped; approval requests live inside Database)
        val showDubeBanner = showUnpaidDubeAlert && metrics.breadUnpaidCreditDube > 0.0
        val showHighRiskBanner = metrics.highRiskFindingsCount > 0 && (isOwnerOrAdmin || isAuditor)
        if (showDubeBanner || showHighRiskBanner) {
            item(key = "priority_alerts") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showDubeBanner) {
                        AlertStripCard(
                            icon = Icons.Filled.WarningAmber,
                            title = "ያልተከፈለ የነጋዴዎች ዱቤ (${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)})",
                            subtitle = "ከፈረቃ ርክክብ በፊት የነጋዴዎችን ዱቤ መከፈል ያረጋግጡ",
                            accentColor = AlertCrimson,
                            actionLabel = "ክፈት",
                            onClick = { onNavigateToRoute("bread") },
                            testTag = "dashboard_dube_action"
                        )
                    }
                    if (showHighRiskBanner) {
                        AlertStripCard(
                            icon = Icons.Filled.GppMaybe,
                            title = "${metrics.highRiskFindingsCount} ከፍተኛ ስጋት ያላቸው የኢንስፔክሽን ግኝቶች",
                            subtitle = "የማስተካከያ እርምጃ ክትትል ያስፈልጋቸዋል",
                            accentColor = AlertCrimson,
                            actionLabel = "እይ",
                            onClick = { onOpenAuditTab(0) },
                            testTag = "dashboard_high_risk_action"
                        )
                    }
                }
            }
        }

        // 6. Quick-Action Cards (Role-filtered)
        item(key = "quick_actions_section") {
            SectionHeader(
                title = "ፈጣን የኦዲትና ፋይናንስ ተግባራት",
                subtitle = "ወደ ዋና ዋና የኦዲትና የፋይናንስ ሥራዎች በቀጥታ ይግቡ"
            )
            Spacer(modifier = Modifier.height(6.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    isAuditor -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                title = "ክዋኔ ኦዲትና ስብሰባ",
                                subtitle = "${inspectionReports.size} ሪፖርቶች",
                                accentColor = AuditSapphire,
                                onClick = { onOpenAuditTab(0) },
                                testTag = "quick_action_inspection",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.AccountTree,
                                title = "10 ክፍላት",
                                subtitle = "መዋቅር እና ዕቅድ",
                                accentColor = ComplianceEmerald,
                                onClick = { onNavigateToRoute("departments") },
                                testTag = "quick_action_departments",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        QuickActionCard(
                            icon = Icons.Filled.Groups,
                            title = "ቡድንና ማስታወቂያ",
                            subtitle = "የኦዲት ቡድን • ${roleFilteredBroadcasts.size} ማስታወቂያ",
                            accentColor = HeritageGold,
                            onClick = { onNavigateToRoute("team") },
                            testTag = "quick_action_team",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    isSiraAsfetsami -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "ፋይናንስ ደረሰኝ",
                                subtitle = "ቋሚ ንብረት • ${fixedAssets.size} መዛግብት",
                                accentColor = ComplianceEmerald,
                                onClick = { onOpenAuditTab(1) },
                                testTag = "quick_action_finance",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.AccountBalanceWallet,
                                title = "በጀት እና ጥያቄዎች",
                                subtitle = "${metrics.pendingBudgetRequests} በመጠባበቅ ላይ",
                                accentColor = HeritageGold,
                                onClick = { onNavigateToRoute("budget") },
                                testTag = "quick_action_budget",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.Filled.AccountTree,
                                title = "10 ክፍላት",
                                subtitle = "መዋቅር፣ ዕቅድ እና በጀት",
                                accentColor = AuditSapphire,
                                onClick = { onNavigateToRoute("departments") },
                                testTag = "quick_action_departments",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.Groups,
                                title = "ሥራ አስፈጻሚ ውይይት",
                                subtitle = "ማስታወቂያ እና የቡድን ውይይት",
                                accentColor = ComplianceEmerald,
                                onClick = { onNavigateToRoute("team") },
                                testTag = "quick_action_team",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    isMaekel -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "ፋይናንስና ንብረት",
                                subtitle = "${financeLedger.size} መዛግብት",
                                accentColor = ComplianceEmerald,
                                onClick = { onOpenAuditTab(1) },
                                testTag = "quick_action_finance",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.AccountBalanceWallet,
                                title = "በጀት እና ጥያቄዎች",
                                subtitle = "${metrics.pendingBudgetRequests} በመጠባበቅ ላይ",
                                accentColor = HeritageGold,
                                onClick = { onNavigateToRoute("budget") },
                                testTag = "quick_action_budget",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.Filled.AccountTree,
                                title = "10 ክፍላት",
                                subtitle = "መዋቅር፣ ዕቅድ እና ትንበያ",
                                accentColor = AuditSapphire,
                                onClick = { onNavigateToRoute("departments") },
                                testTag = "quick_action_departments",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.Groups,
                                title = "ማዕከል እና ቡድን ውይይት",
                                subtitle = "ማስታወቂያ • ${roleFilteredBroadcasts.size}",
                                accentColor = ComplianceEmerald,
                                onClick = { onNavigateToRoute("team") },
                                testTag = "quick_action_team",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                title = "ክዋኔ ኦዲትና ስብሰባ",
                                subtitle = "${inspectionReports.size} ሪፖርቶች",
                                accentColor = AuditSapphire,
                                onClick = { onOpenAuditTab(0) },
                                testTag = "quick_action_inspection",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "ፋይናንስና ደረሰኝ",
                                subtitle = "${financeLedger.size} መዛግብት",
                                accentColor = ComplianceEmerald,
                                onClick = { onOpenAuditTab(1) },
                                testTag = "quick_action_finance",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.Filled.AccountBalanceWallet,
                                title = "በጀት እና ጥያቄዎች",
                                subtitle = "${metrics.pendingBudgetRequests} በመጠባበቅ ላይ",
                                accentColor = HeritageGold,
                                onClick = { onNavigateToRoute("budget") },
                                testTag = "quick_action_budget",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.BakeryDining,
                                title = "የጾም ዳቦና ዱቤ",
                                subtitle = "${metrics.breadTotalSold} ዳቦ ተሸጧል",
                                accentColor = if (metrics.breadUnpaidCreditDube > 0) AlertCrimson else HeritageGold,
                                onClick = { onNavigateToRoute("bread") },
                                testTag = "quick_action_bread",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            QuickActionCard(
                                icon = Icons.Filled.AccountTree,
                                title = "10 ክፍላት",
                                subtitle = "መዋቅር፣ ዕቅድ እና ትንበያ",
                                accentColor = AuditSapphire,
                                onClick = { onNavigateToRoute("departments") },
                                testTag = "quick_action_departments",
                                modifier = Modifier.weight(1f)
                            )
                            QuickActionCard(
                                icon = Icons.Filled.Groups,
                                title = "ቡድንና ማስታወቂያ",
                                subtitle = "${roleFilteredBroadcasts.size} ማስታወቂያዎች",
                                accentColor = ComplianceEmerald,
                                onClick = { onNavigateToRoute("team") },
                                testTag = "quick_action_team",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (showFinalReportAction) {
                            AlertStripCard(
                                icon = Icons.Filled.VerifiedUser,
                                title = "የኦዲት መደበኛ የመጨረሻ ሪፖርት (ፋይናንስ + ኢንስፔክሽን)",
                                subtitle = "ለጠቅላላ ጉባኤና ለማዕከል የሚቀርብ የተጠቃለለ ሪፖርት (ፒዲኤፍ፣ ወርድ እና ኤክሴል)",
                                accentColor = HeritageGold,
                                actionLabel = "ክፈት",
                                onClick = { onOpenAuditTab(2) },
                                testTag = "dashboard_eotc_final_report_action"
                            )
                        }
                    }
                }
            }
        }

        // 7. Role-Scoped Recent Notices
        if (roleFilteredBroadcasts.isNotEmpty()) {
            val noticesTitle = when (profile.role) {
                UserRoles.SIRA_ASFETSAMI -> "የስራ አስፈጻሚ የቅርብ ጊዜ ማስታወቂያዎች"
                UserRoles.MAEKEL -> "ከኦዲት ለማዕከል እና ለቡድን የተላኩ ማስታወቂያዎች"
                else -> "የቅርብ ጊዜ ማስታወቂያዎች"
            }
            item(key = "recent_notices_header") {
                SectionHeader(
                    title = noticesTitle,
                    actionLabel = "ሁሉንም እይ",
                    onAction = { onNavigateToRoute("team") }
                )
            }
            items(roleFilteredBroadcasts.take(3), key = { it.id }) { notice ->
                PortalCard(accentColor = if (notice.priority == "urgent") AlertCrimson else null) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(notice.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusPill(
                            text = if (notice.priority == "urgent") "አስቸኳይ" else noticeTargetBadge(notice.targetTeam),
                            containerColor = if (notice.priority == "urgent") AlertCrimson.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (notice.priority == "urgent") AlertCrimson else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = notice.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun noticeTargetBadge(targetTeam: String): String = when (targetTeam) {
    "maekel" -> "ለማዕከል"
    "sira_asfetsami" -> "ለስራ አስፈጻሚ"
    "visitor" -> "ለጎብኚዎች"
    "operational" -> "ክዋኔ ቡድን"
    "finance" -> "ፋይናንስ ቡድን"
    "bread_shift" -> "ዳቦ ፈረቃ"
    else -> "የቡድን ማስታወቂያ"
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .heightIn(min = 104.dp)
            .testTag(testTag)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AlertStripCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    PortalCard(accentColor = accentColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(icon, contentDescription = null, tint = accentColor)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = accentColor)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                onClick = onClick,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, color = accentColor)
            }
        }
    }
}

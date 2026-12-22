package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.AuditDepartmentPlanTab
import com.example.ui.components.EotcFinalAuditReportTab
import com.example.ui.components.QuarterlyAuditReportTab
import com.example.ui.viewmodel.ExecutiveMetrics

/**
 * Module 3 Container: Switches cleanly between:
 * - 3.1 Inspection (ክዋኔ ኦዲት)
 * - 3.2 Finance (ፋይናንስ ኦዲት) — hidden for Visitor
 * - 3.3 Official EOTC Final Audit Report (የመጨረሻ ሪፖርት) — visible ONLY to Owner & Admin
 * - 3.4 Quarterly Audit Report (ሩብ ዓመት Q1–Q4) — visible ONLY to Owner & Admin
 * - የኦዲት ክፍል ዕቅድ — consolidated plan points (1.1–2.11, 3.1–3.9)
 */
@Composable
fun AuditSubdivisionScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    budgetRequests: List<BudgetRequest> = emptyList(),
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    bylawArticles: List<BylawArticle>,
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    breadDailyReports: List<BreadDailyReport> = emptyList(),
    breadMerchantLogs: List<BreadMerchantLog> = emptyList(),
    teamRosters: List<TeamRosterMember> = emptyList(),
    broadcasts: List<BroadcastNotice> = emptyList(),
    spiritualTeachings: List<SpiritualTeaching> = emptyList(),
    onUpdateTaskProgress: (taskId: String, q1: Double, q2: Double, q3: Double, q4: Double, status: String, notes: String, weight: Double?) -> Unit,
    onCreateInspectionReport: (InspectionReport) -> Unit,
    onEditInspectionReport: (reportId: String, report: InspectionReport) -> Unit,
    onDeleteInspectionReport: (reportId: String) -> Unit,
    onUpdateInspectionStatus: (id: String, risk: String, status: String, cap: String, overrideNote: String?) -> Unit,
    onCreateMonthlyAuditSummary: (MonthlyAuditSummaryReport) -> Unit = {},
    onEditMonthlyAuditSummary: (reportId: String, report: MonthlyAuditSummaryReport) -> Unit = { _, _ -> },
    onDeleteMonthlyAuditSummary: (reportId: String) -> Unit = {},
    onCreateCourseInspectionReport: (CourseInspectionReport) -> Unit = {},
    onEditCourseInspectionReport: (reportId: String, report: CourseInspectionReport) -> Unit = { _, _ -> },
    onDeleteCourseInspectionReport: (reportId: String) -> Unit = {},
    onCreateTrainingReport: (TrainingReport) -> Unit = {},
    onEditTrainingReport: (reportId: String, report: TrainingReport) -> Unit = { _, _ -> },
    onDeleteTrainingReport: (reportId: String) -> Unit = {},
    onCreateMonthlyPlan: (MonthlyActionPlan) -> Unit = {},
    onEditMonthlyPlan: (planId: String, plan: MonthlyActionPlan) -> Unit = { _, _ -> },
    onDeleteMonthlyPlan: (planId: String) -> Unit = {},
    onAddLedgerEntry: (FinanceLedgerEntry) -> Unit,
    onUpdateLedgerEntry: (entryId: String, entry: FinanceLedgerEntry) -> Unit = { _, _ -> },
    onAttachLedgerPhoto: (entryId: String, photoBase64: String) -> Unit = { _, _ -> },
    onDeleteLedgerEntry: (entryId: String) -> Unit = {},
    onToggleSettled: (entryId: String, settled: Boolean) -> Unit,
    onAddFixedAsset: (FixedAsset) -> Unit,
    onUpdateAsset: (id: String, condition: String, signed: Boolean, trimesterDate: String, yearEnd: Boolean) -> Unit,
    onUpdateFixedAssetFull: (id: String, asset: FixedAsset) -> Unit = { _, _ -> },
    onDeleteFixedAsset: (id: String) -> Unit = {},
    onAddDevelopmentAsset: (DevelopmentAsset) -> Unit = {},
    onUpdateDevelopmentAsset: (String, DevelopmentAsset) -> Unit = { _, _ -> },
    onDeleteDevelopmentAsset: (String) -> Unit = {},
    openFinanceBudgetTrigger: Int = 0,
    onUpdateGaBudget: (newBudget: Double, minutesRef: String) -> Unit = { _, _ -> },
    onUpdateDepartmentBudgetFromFile: (deptId: String, allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit = { _, _, _, _, _ -> },
    onCreateBudgetRequest: (BudgetRequest) -> Unit = {},
    onReviewBudgetRequest: (id: String, status: String?, compliant: Boolean, notes: String) -> Unit = { _, _, _, _ -> },
    onAttachBudgetRequestPhoto: (id: String, photoBase64: String) -> Unit = { _, _ -> },
    onSaveGlobalSettings: (SystemSettings) -> Unit = {}
) {
    val isOwnerOrAdmin = profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN
    val isVisitor = profile.role == UserRoles.VISITOR

    val allowedTabs: List<Pair<Int, String>> = remember(profile.role) {
        when {
            isVisitor -> listOf(
                0 to "3.1 ክዋኔ ኦዲት",
                4 to "የኦዲት ክፍል ዕቅድ"
            )
            isOwnerOrAdmin -> listOf(
                0 to "3.1 ክዋኔ ኦዲት",
                1 to "3.2 ፋይናንስ",
                2 to "3.3 የመጨረሻ ሪፖርት",
                3 to "3.4 ሩብ ዓመት (Q1–Q4)",
                4 to "የኦዲት ክፍል ዕቅድ"
            )
            profile.role == UserRoles.SIRA_ASFETSAMI -> listOf(
                0 to "3.1 ክዋኔ ኦዲት",
                1 to "3.2 ፋይናንስ",
                4 to "የኦዲት ክፍል ዕቅድ"
            )
            // Auditor & Maekel: 3.3 Final Report & 3.4 Quarterly Audit Report visible only to Owner & Admin
            else -> listOf(
                0 to "3.1 ክዋኔ ኦዲት",
                1 to "3.2 ፋይናንስ",
                4 to "የኦዲት ክፍል ዕቅድ"
            )
        }
    }

    val effectiveTabId = if (allowedTabs.any { it.first == selectedTab }) selectedTab else allowedTabs.first().first
    val selectedTabIndex = allowedTabs.indexOfFirst { it.first == effectiveTabId }.coerceAtLeast(0)

    Column(modifier = Modifier.fillMaxSize()) {
        if (allowedTabs.size > 2) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 8.dp
            ) {
                allowedTabs.forEach { (tabId, title) ->
                    val tag = when (tabId) {
                        0 -> "audit_tab_inspection"
                        1 -> "audit_tab_finance"
                        2 -> "audit_tab_final_report"
                        3 -> "audit_tab_quarterly_report"
                        else -> "audit_tab_department_plan"
                    }
                    Tab(
                        selected = effectiveTabId == tabId,
                        onClick = { onSelectTab(tabId) },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag(tag)
                    )
                }
            }
        } else if (allowedTabs.size > 1) {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                allowedTabs.forEach { (tabId, title) ->
                    val tag = when (tabId) {
                        0 -> "audit_tab_inspection"
                        1 -> "audit_tab_finance"
                        2 -> "audit_tab_final_report"
                        3 -> "audit_tab_quarterly_report"
                        else -> "audit_tab_department_plan"
                    }
                    Tab(
                        selected = effectiveTabId == tabId,
                        onClick = { onSelectTab(tabId) },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag(tag)
                    )
                }
            }
        }

        when (effectiveTabId) {
            0 -> {
                InspectionSubdivisionTab(
                    profile = profile,
                    settings = settings,
                    departments = departments,
                    strategicTasks = strategicTasks,
                    monthlyPlans = monthlyPlans,
                    inspectionReports = inspectionReports,
                    monthlyAuditSummaries = monthlyAuditSummaries,
                    courseInspectionReports = courseInspectionReports,
                    trainingReports = trainingReports,
                    bylawArticles = bylawArticles,
                    onCreateInspectionReport = onCreateInspectionReport,
                    onEditInspectionReport = onEditInspectionReport,
                    onDeleteInspectionReport = onDeleteInspectionReport,
                    onUpdateInspectionStatus = onUpdateInspectionStatus,
                    onCreateMonthlyAuditSummary = onCreateMonthlyAuditSummary,
                    onEditMonthlyAuditSummary = onEditMonthlyAuditSummary,
                    onDeleteMonthlyAuditSummary = onDeleteMonthlyAuditSummary,
                    onCreateCourseInspectionReport = onCreateCourseInspectionReport,
                    onEditCourseInspectionReport = onEditCourseInspectionReport,
                    onDeleteCourseInspectionReport = onDeleteCourseInspectionReport,
                    onCreateTrainingReport = onCreateTrainingReport,
                    onEditTrainingReport = onEditTrainingReport,
                    onDeleteTrainingReport = onDeleteTrainingReport,
                    onCreateMonthlyPlan = onCreateMonthlyPlan,
                    onEditMonthlyPlan = onEditMonthlyPlan,
                    onDeleteMonthlyPlan = onDeleteMonthlyPlan,
                    onSaveGlobalSettings = onSaveGlobalSettings
                )
            }
            1 -> {
                FinanceSubdivisionTab(
                    profile = profile,
                    settings = settings,
                    metrics = metrics,
                    departments = departments,
                    budgetRequests = budgetRequests,
                    openBudgetTrigger = openFinanceBudgetTrigger,
                    ledger = financeLedger,
                    assets = fixedAssets,
                    developmentAssets = developmentAssets,
                    onUpdateGaBudget = onUpdateGaBudget,
                    onUpdateDepartmentBudgetFromFile = onUpdateDepartmentBudgetFromFile,
                    onCreateBudgetRequest = onCreateBudgetRequest,
                    onReviewBudgetRequest = onReviewBudgetRequest,
                    onAttachBudgetRequestPhoto = onAttachBudgetRequestPhoto,
                    onAddLedgerEntry = onAddLedgerEntry,
                    onUpdateLedgerEntry = onUpdateLedgerEntry,
                    onAttachLedgerPhoto = onAttachLedgerPhoto,
                    onDeleteLedgerEntry = onDeleteLedgerEntry,
                    onToggleSettled = onToggleSettled,
                    onAddFixedAsset = onAddFixedAsset,
                    onUpdateAsset = onUpdateAsset,
                    onUpdateFixedAssetFull = onUpdateFixedAssetFull,
                    onDeleteFixedAsset = onDeleteFixedAsset,
                    onAddDevelopmentAsset = onAddDevelopmentAsset,
                    onUpdateDevelopmentAsset = onUpdateDevelopmentAsset,
                    onDeleteDevelopmentAsset = onDeleteDevelopmentAsset,
                    onOpenFinalReport = { if (isOwnerOrAdmin) onSelectTab(2) }
                )
            }
            2 -> {
                EotcFinalAuditReportTab(
                    profile = profile,
                    settings = settings,
                    metrics = metrics,
                    departments = departments,
                    strategicTasks = strategicTasks,
                    monthlyPlans = monthlyPlans,
                    annualDocuments = annualDocuments,
                    budgetRequests = budgetRequests,
                    inspectionReports = inspectionReports,
                    monthlyAuditSummaries = monthlyAuditSummaries,
                    courseInspectionReports = courseInspectionReports,
                    trainingReports = trainingReports,
                    financeLedger = financeLedger,
                    fixedAssets = fixedAssets,
                    developmentAssets = developmentAssets,
                    breadDailyReports = breadDailyReports,
                    breadMerchantLogs = breadMerchantLogs
                )
            }
            3 -> {
                QuarterlyAuditReportTab(
                    settings = settings,
                    departments = departments,
                    strategicTasks = strategicTasks,
                    monthlyPlans = monthlyPlans,
                    annualDocuments = annualDocuments,
                    budgetRequests = budgetRequests,
                    inspectionReports = inspectionReports,
                    monthlyAuditSummaries = monthlyAuditSummaries,
                    courseInspectionReports = courseInspectionReports,
                    trainingReports = trainingReports,
                    financeLedger = financeLedger,
                    fixedAssets = fixedAssets,
                    developmentAssets = developmentAssets,
                    breadDailyReports = breadDailyReports,
                    breadMerchantLogs = breadMerchantLogs,
                    teamRosters = teamRosters,
                    broadcasts = broadcasts,
                    spiritualTeachings = spiritualTeachings
                )
            }
            else -> {
                AuditDepartmentPlanTab(
                    profile = profile,
                    settings = settings,
                    strategicTasks = strategicTasks,
                    onUpdateTaskProgress = onUpdateTaskProgress
                )
            }
        }
    }
}

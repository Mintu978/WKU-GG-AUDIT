package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import kotlinx.coroutines.delay

private enum class InspectionSubTab(val label: String, val tag: String) {
    MEETINGS("ስብሰባ ኢንስፔክሽን", "insp_mode_meetings"),
    MONTHLY_SUMMARY("ወርሃዊ ማጠቃለያ ሪፖርት", "insp_mode_monthly_summary"),
    COURSE_INSPECTION("የኮርስ ኢንስፔክሽን", "insp_mode_course_inspection"),
    TRAINING_REPORTS("የስልጠና ሪፖርት", "insp_mode_training_reports"),
    MONTHLY_PLANS("ወርሐዊ ዕቅድ", "insp_mode_monthly_plans"),
    BYLAW("መተዳደሪያ ደንብ", "insp_mode_bylaw"),
    VISITOR_DUTIES("የክፍሉ ተግባራት", "insp_mode_visitor_duties")
}

private const val AUDITOR_EDIT_WINDOW_MS: Long = 5L * 60L * 60L * 1000L

private fun formatRemainingEditTime(remainingMs: Long): String {
    val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceIn(1L, 300L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L && mins > 0L -> "${hours} ሰዓት ${mins} ደቂቃ"
        hours > 0L -> "${hours} ሰዓት"
        else -> "${mins} ደቂቃ"
    }
}

/**
 * Module 3.1: Inspection Sub-Division (ክዋኔ ኦዲት)
 * Role-based rules:
 * - Visitor: Shows ONLY Operational Audit duties & Finance Audit duties (read-only).
 * - Sira Asfetsami: Can read Meeting Inspection, Course Inspection & Training Reports (read-only),
 *   fill & edit Monthly Action Plans (10 departments + ጽሕፈት ቤት) within the Owner-set
 *   Ethiopian calendar day window, and export them as PDF or Word (.docx).
 * - Maekel: Views Meeting Inspection, Course Inspection, Training Reports, Monthly Action Plans, Strategic Tasks & Bylaws (read-only).
 * - Auditor: Can fill & submit Meeting Inspection, Monthly Audit Summary, Course Inspection, and Training Reports;
 *   "አስተካክል" remains open on their OWN forms for up to 5 hours after submission.
 * - Owner / Admin: Can fill & edit all inspection/audit/training forms and Monthly Action Plans at ANY time (delete is Owner-only).
 */
@Composable
fun InspectionSubdivisionTab(
    profile: UserProfile,
    settings: SystemSettings,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    bylawArticles: List<BylawArticle>,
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
    onSaveGlobalSettings: (SystemSettings) -> Unit = {}
) {
    val context = LocalContext.current
    val isOwner = profile.role == UserRoles.OWNER
    val isAdminOrOwner = isOwner || profile.role == UserRoles.ADMIN
    val isAuditor = profile.role == UserRoles.AUDITOR
    val isSiraAsfetsami = profile.role == UserRoles.SIRA_ASFETSAMI
    val isReadOnlyReportViewer = isSiraAsfetsami || profile.role == UserRoles.MAEKEL

    val monthlyPlanWindowStatus = remember(settings) {
        EthiopianCalendarUtils.monthlyPlanWindowStatus(settings)
    }
    val canEditMonthlyPlans = isAdminOrOwner || (isSiraAsfetsami && monthlyPlanWindowStatus.isOpen)

    val visibleSubTabs = remember(profile.role) {
        when (profile.role) {
            UserRoles.VISITOR -> listOf(InspectionSubTab.VISITOR_DUTIES)
            UserRoles.SIRA_ASFETSAMI, UserRoles.MAEKEL -> listOf(
                InspectionSubTab.MEETINGS,
                InspectionSubTab.COURSE_INSPECTION,
                InspectionSubTab.TRAINING_REPORTS,
                InspectionSubTab.MONTHLY_PLANS,
                InspectionSubTab.BYLAW
            )
            UserRoles.AUDITOR -> listOf(
                InspectionSubTab.MEETINGS,
                InspectionSubTab.COURSE_INSPECTION,
                InspectionSubTab.TRAINING_REPORTS,
                InspectionSubTab.BYLAW
            )
            else -> listOf(
                InspectionSubTab.MEETINGS,
                InspectionSubTab.MONTHLY_SUMMARY,
                InspectionSubTab.COURSE_INSPECTION,
                InspectionSubTab.TRAINING_REPORTS,
                InspectionSubTab.MONTHLY_PLANS,
                InspectionSubTab.BYLAW
            )
        }
    }

    var selectedTab by remember(profile.role) { mutableStateOf(visibleSubTabs.first()) }
    if (selectedTab !in visibleSubTabs) {
        selectedTab = visibleSubTabs.first()
    }

    var showOfficialForm by remember { mutableStateOf(false) }
    var editingReport by remember { mutableStateOf<InspectionReport?>(null) }
    var deletingReport by remember { mutableStateOf<InspectionReport?>(null) }
    var showMonthlySummaryForm by remember { mutableStateOf(false) }
    var editingMonthlySummary by remember { mutableStateOf<MonthlyAuditSummaryReport?>(null) }
    var deletingMonthlySummary by remember { mutableStateOf<MonthlyAuditSummaryReport?>(null) }
    var showCourseInspectionForm by remember { mutableStateOf(false) }
    var editingCourseReport by remember { mutableStateOf<CourseInspectionReport?>(null) }
    var deletingCourseReport by remember { mutableStateOf<CourseInspectionReport?>(null) }
    var showTrainingReportForm by remember { mutableStateOf(false) }
    var editingTrainingReport by remember { mutableStateOf<TrainingReport?>(null) }
    var deletingTrainingReport by remember { mutableStateOf<TrainingReport?>(null) }
    var showMonthlyPlanForm by remember { mutableStateOf(false) }
    var editingMonthlyPlan by remember { mutableStateOf<MonthlyActionPlan?>(null) }
    var deletingMonthlyPlan by remember { mutableStateOf<MonthlyActionPlan?>(null) }
    var selectedMonthlyPlanMonth by remember {
        mutableStateOf(
            EthiopianCalendarUtils.currentMonthAmharic()
                .takeIf { it in ETHIOPIAN_MONTHS_LIST }
                ?: ETHIOPIAN_MONTHS_LIST.first()
        )
    }
    var creatingMonthlyPlanDept by remember { mutableStateOf<GibiGubaeDepartment?>(null) }
    var monthlyCompletionFilter by remember { mutableStateOf("all") }
    var bylawQuery by remember { mutableStateOf("") }

    // Live clock ticker for auditor 5-hour edit window countdown
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isAuditor) {
        if (isAuditor) {
            while (true) {
                delay(15_000L)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    if ((showOfficialForm || editingReport != null) && (isAdminOrOwner || isAuditor)) {
        val currentEditing = editingReport
        OfficialInspectionFormScreen(
            profile = profile,
            settings = settings,
            departments = departments,
            existingReport = currentEditing,
            onDismiss = {
                showOfficialForm = false
                editingReport = null
            },
            onSubmit = { report ->
                if (currentEditing != null) {
                    onEditInspectionReport(currentEditing.id, report)
                } else {
                    onCreateInspectionReport(report)
                }
                showOfficialForm = false
                editingReport = null
            }
        )
        return
    }

    if ((showMonthlyPlanForm || editingMonthlyPlan != null) && canEditMonthlyPlans) {
        val currentEditingPlan = editingMonthlyPlan
        OfficialMonthlyActionPlanFormScreen(
            departments = departments,
            settings = settings,
            defaultReviewerName = profile.displayName.ifBlank { settings.leaderNamePlaceholder },
            existingPlan = currentEditingPlan,
            preselectedDepartment = if (currentEditingPlan == null) creatingMonthlyPlanDept else null,
            preselectedMonth = if (currentEditingPlan == null) selectedMonthlyPlanMonth else null,
            onDismiss = {
                showMonthlyPlanForm = false
                editingMonthlyPlan = null
                creatingMonthlyPlanDept = null
            },
            onSave = { plan ->
                if (currentEditingPlan != null) {
                    onEditMonthlyPlan(currentEditingPlan.id, plan)
                } else {
                    onCreateMonthlyPlan(plan)
                }
                if (plan.monthAmharic.isNotBlank() && plan.monthAmharic in ETHIOPIAN_MONTHS_LIST) {
                    selectedMonthlyPlanMonth = plan.monthAmharic
                }
                showMonthlyPlanForm = false
                editingMonthlyPlan = null
                creatingMonthlyPlanDept = null
            }
        )
        return
    }

    if ((showMonthlySummaryForm || editingMonthlySummary != null) && isAdminOrOwner) {
        val currentEditingSummary = editingMonthlySummary
        OfficialMonthlyAuditSummaryFormScreen(
            departments = departments,
            inspectionReports = inspectionReports,
            settings = settings,
            defaultAuditorName = profile.displayName.ifBlank { settings.leaderNamePlaceholder },
            existingReport = currentEditingSummary,
            monthlyPlans = monthlyPlans,
            courseInspectionReports = courseInspectionReports,
            trainingReports = trainingReports,
            onDismiss = {
                showMonthlySummaryForm = false
                editingMonthlySummary = null
            },
            onSave = { summary ->
                if (currentEditingSummary != null) {
                    onEditMonthlyAuditSummary(currentEditingSummary.id, summary)
                } else {
                    onCreateMonthlyAuditSummary(summary)
                }
                showMonthlySummaryForm = false
                editingMonthlySummary = null
            }
        )
        return
    }

    if ((showCourseInspectionForm || editingCourseReport != null) && (isAdminOrOwner || isAuditor)) {
        val currentEditingCourse = editingCourseReport
        OfficialCourseInspectionFormScreen(
            settings = settings,
            defaultAuditorName = profile.displayName,
            existingReport = currentEditingCourse,
            onDismiss = {
                showCourseInspectionForm = false
                editingCourseReport = null
            },
            onSave = { courseReport ->
                if (currentEditingCourse != null) {
                    onEditCourseInspectionReport(currentEditingCourse.id, courseReport)
                } else {
                    onCreateCourseInspectionReport(courseReport)
                }
                showCourseInspectionForm = false
                editingCourseReport = null
            }
        )
        return
    }

    if ((showTrainingReportForm || editingTrainingReport != null) && (isAdminOrOwner || isAuditor)) {
        val currentEditingTraining = editingTrainingReport
        OfficialTrainingReportFormScreen(
            departments = departments,
            settings = settings,
            defaultAuditorName = profile.displayName,
            existingReport = currentEditingTraining,
            onDismiss = {
                showTrainingReportForm = false
                editingTrainingReport = null
            },
            onSave = { trainingReport ->
                if (currentEditingTraining != null) {
                    onEditTrainingReport(currentEditingTraining.id, trainingReport)
                } else {
                    onCreateTrainingReport(trainingReport)
                }
                showTrainingReportForm = false
                editingTrainingReport = null
            }
        )
        return
    }

    val inspectionTasks = remember(strategicTasks) {
        strategicTasks.filter { it.divisionCode == "DIV1_MAIN" || it.divisionCode == "DIV2_OPERATIONAL" }
    }
    val financeDutyTasks = remember(strategicTasks) {
        strategicTasks.filter { it.divisionCode == "DIV3_FINANCE" }
    }

    // Enrich Firestore bylaw articles with detailed EOTC MK commentary from SeedData
    val enrichedBylaws = remember(bylawArticles) {
        val seedByNum = SeedData.officialBylawArticles().associateBy { it.articleNumber }
        if (bylawArticles.isEmpty()) {
            SeedData.officialBylawArticles()
        } else {
            val merged = bylawArticles.map { art ->
                val rich = seedByNum[art.articleNumber]
                if (rich != null && rich.summaryAmharic.length > art.summaryAmharic.length) {
                    art.copy(
                        summaryAmharic = rich.summaryAmharic,
                        keyRules = if (rich.keyRules.length > art.keyRules.length) rich.keyRules else art.keyRules
                    )
                } else {
                    art
                }
            }
            val existingNums = merged.map { it.articleNumber }.toSet()
            (merged + seedByNum.values.filter { it.articleNumber !in existingNums })
                .sortedBy { it.articleNumber }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (visibleSubTabs.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                visibleSubTabs.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag(tab.tag)
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (selectedTab) {
                InspectionSubTab.VISITOR_DUTIES -> {
                    val opsList = inspectionTasks.ifEmpty {
                        SeedData.strategicPlanTasks("").filter { it.divisionCode == "DIV1_MAIN" || it.divisionCode == "DIV2_OPERATIONAL" }
                    }
                    val finList = financeDutyTasks.ifEmpty {
                        SeedData.strategicPlanTasks("").filter { it.divisionCode == "DIV3_FINANCE" }
                    }
                    item {
                        SectionHeader(
                            title = "የክፍሉ ክዋኔ ኦዲት ተግባራት (${opsList.size})",
                            subtitle = "በኦዲትና ኢንስፔክሽን ክፍል የሚከናወኑ የክዋኔ ኦዲት ሥራዎች"
                        )
                    }
                    items(opsList, key = { "vis_op_${it.taskCode}_${it.id}" }) { task ->
                        PortalCard(accentColor = AuditSapphire) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = task.taskCode,
                                    containerColor = AuditSapphire.copy(alpha = 0.16f),
                                    contentColor = AuditSapphire
                                )
                                Text(task.titleAmharic, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        SectionHeader(
                            title = "የክፍሉ ፋይናንስ ተግባራት (${finList.size})",
                            subtitle = "በኦዲትና ኢንስፔክሽን ክፍል የሚከናወኑ የፋይናንስ ኦዲት ሥራዎች"
                        )
                    }
                    items(finList, key = { "vis_fin_${it.taskCode}_${it.id}" }) { task ->
                        PortalCard(accentColor = ComplianceEmerald) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = task.taskCode,
                                    containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                    contentColor = ComplianceEmerald
                                )
                                Text(task.titleAmharic, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                InspectionSubTab.MEETINGS -> {
                    item {
                        SectionHeader(
                            title = "የውስጥ ኦዲትና ቁጥጥር ሪፖርቶች (${inspectionReports.size})",
                            subtitle = if (isAuditor) {
                                "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ሪፖርት ቅጽ"
                            } else {
                                "የውስጥ ኦዲትና ቁጥጥር ሪፖርት ቅጽ እና ሰነድ ማውጫ"
                            },
                            actionLabel = if (isAdminOrOwner || isAuditor) "+ አዲስ የኦዲት ቅጽ" else null,
                            onAction = if (isAdminOrOwner || isAuditor) { { showOfficialForm = true } } else null
                        )
                    }
                    if (isAuditor) {
                        item {
                            PortalCard(accentColor = HeritageGold) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = HeritageGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ማሳሰቢያ (5 ሰዓት ገደብ)፡ የኢንስፔክሽን ቅጹን ካስገቡ በኋላ «አስተካክል» ለ5 ሰዓት ክፍት ይሆናል። አስተዳዳሪውና ኃላፊው በማንኛውም ጊዜ ማስተካከል ይችላሉ።",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    if (inspectionReports.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                title = "የውስጥ ኦዲትና ቁጥጥር ሪፖርት አልገባም",
                                message = "መደበኛውን የስብሰባ ኢንስፔክሽን ሪፖርት ቅጽ በመሙላት ግኝቶችን፣ የስጋት ደረጃንና የኦዲት ምዘናን ይመዝግቡ።",
                                actionLabel = if (isAdminOrOwner || isAuditor) "አዲስ የኦዲት ቅጽ ክፈት" else null,
                                onAction = if (isAdminOrOwner || isAuditor) { { showOfficialForm = true } } else null
                            )
                        }
                    } else {
                        items(inspectionReports, key = { it.id }) { rep ->
                            val isMyReport = rep.createdBy == profile.uid
                            val createdAtMs = rep.createdAt?.toDate()?.time
                            val elapsedMs = if (createdAtMs != null) (nowMillis - createdAtMs).coerceAtLeast(0L) else 0L
                            val remainingMs = (AUDITOR_EDIT_WINDOW_MS - elapsedMs).coerceAtLeast(0L)
                            val auditorWithinWindow = isAuditor && isMyReport &&
                                (createdAtMs == null || elapsedMs <= AUDITOR_EDIT_WINDOW_MS)
                            val remainingLabel = formatRemainingEditTime(remainingMs)

                            val canEditReport = isAdminOrOwner || auditorWithinWindow

                            val scopeLabel = if (rep.auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
                            val ratingLabel = when (rep.overallAuditRating) {
                                "satisfactory" -> "በጣም ጥሩ"
                                "needs_improvement" -> "ማሻሻያ የሚሻው"
                                "unsatisfactory" -> "አጥጋቢ ያልሆነ"
                                else -> ""
                            }
                            PortalCard(accentColor = if (rep.riskRating == "high") AlertCrimson else HeritageGold) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rep.auditedDepartment.ifBlank { rep.meetingTitle },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${rep.documentRefNo.ifBlank { "ወዩግጉ/ኦዲት/2019" }} • $scopeLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGold
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        RiskBadge(rep.riskRating)
                                        if (isOwner) {
                                            IconButton(
                                                onClick = { deletingReport = rep },
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .testTag("header_delete_inspection_report_${rep.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "የኢንስፔክሽን ቅጽ ሰርዝ",
                                                    tint = AlertCrimson,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                val (maleCount, femaleCount) = parseGenderAttendanceMeta(rep.venue)
                                val genderSummary = if (maleCount > 0L || femaleCount > 0L) {
                                    " (ወንድ: $maleCount • ሴት: $femaleCount)"
                                } else ""
                                val scopeAm = if (rep.auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
                                val parsedAgendas = parseInspectionAgendas(rep.approvedAgendas)

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "ቀን: ${rep.meetingDate}${if (rep.auditTime.isNotBlank()) " (${rep.auditTime})" else ""} • ዓይነት: $scopeAm • የተሳተፉ: ${rep.presentCount}$genderSummary • ምልዓተ ጉባኤ: ${if (rep.quorumMet) "ተሟልቷል" else "አልተሟላም"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rep.findingFinancial.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("የዕለቱ መርሐግብሮች፡ ${rep.findingFinancial}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (parsedAgendas.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        "፪. አጀንዳዎችና ውሳኔዎች (${parsedAgendas.size})፡",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AuditSapphire
                                    )
                                    parsedAgendas.take(4).forEachIndexed { idx, ag ->
                                        val letter = ethiopicLetterForIndex(idx)
                                        Text(
                                            text = buildString {
                                                append("$letter) ${ag.topic.ifBlank { "—" }}")
                                                if (ag.decision.isNotBlank()) append(" → ውሳኔ፡ ${ag.decision}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (rep.findingParticipation.isNotBlank()) {
                                    Text("፫/ሀ የታዩ ጥንካሬዎች፡ ${rep.findingParticipation}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (rep.findingMinutes.isNotBlank()) {
                                    Text("፫/ለ በአሠራርና በሕጋዊነት የታዩ ክፍተቶች፡ ${rep.findingMinutes}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (rep.findingExecution.isNotBlank()) {
                                    Text("፫/ሐ የታዩ ድክመቶች፡ ${rep.findingExecution}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (rep.rootCauses.isNotBlank()) {
                                    Text("፬/ሀ የመንስኤ ትንተና፡ ${rep.rootCauses}", style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "፭. ኦዲተር: ${rep.auditorNamePlaceholder.ifBlank { "—" }} | የክፍሉ ኃላፊ: ${rep.chairpersonNamePlaceholder.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rep.overrideHistory.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("የኃላፊ ማሻሻያ ታሪክ፡ ${rep.overrideHistory}", style = MaterialTheme.typography.labelSmall, color = HeritageGold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    if (isMyReport) {
                                        StatusPill(
                                            text = "የእርስዎ ቅጽ",
                                            containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                            contentColor = ComplianceEmerald
                                        )
                                    }
                                    if (isAuditor && isMyReport) {
                                        if (auditorWithinWindow) {
                                            StatusPill(
                                                text = "ማስተካከያ ክፍት: $remainingLabel ቀሪ",
                                                containerColor = HeritageGold.copy(alpha = 0.18f),
                                                contentColor = HeritageGold
                                            )
                                        } else {
                                            StatusPill(
                                                text = "የ5 ሰዓት ማስተካከያ ጊዜ አልፏል",
                                                containerColor = AlertCrimson.copy(alpha = 0.15f),
                                                contentColor = AlertCrimson
                                            )
                                        }
                                    } else if ((isAuditor && !isMyReport) || isReadOnlyReportViewer) {
                                        StatusPill(
                                            text = "ንባብ ብቻ",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (rep.status == "resolved") {
                                        StatusPill(
                                            text = "ተፈትቷል",
                                            containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                            contentColor = ComplianceEmerald
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        // Export buttons hidden for Auditors per policy
                                        if (!isAuditor) {
                                            OutlinedButton(
                                                onClick = { exportOfficialInspectionPdf(context, rep, settings) },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("export_inspection_pdf_${rep.id}")
                                            ) {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("ፒዲኤፍ", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = { exportOfficialInspectionDocx(context, rep, settings) },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("export_inspection_docx_${rep.id}")
                                            ) {
                                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("ወርድ", maxLines = 1)
                                            }
                                        }
                                        if (canEditReport) {
                                            FilledTonalButton(
                                                onClick = { editingReport = rep },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("edit_inspection_report_${rep.id}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    if (isAuditor) "አስተካክል ($remainingLabel)" else "አስተካክል",
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    if ((rep.status != "resolved" && isAdminOrOwner) || isOwner) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (rep.status != "resolved" && isAdminOrOwner) {
                                                Button(
                                                    onClick = {
                                                        onUpdateInspectionStatus(rep.id, rep.riskRating, "resolved", rep.correctiveActions, null)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("ተስተካክሏል") }
                                            }
                                            if (isOwner) {
                                                OutlinedButton(
                                                    onClick = { deletingReport = rep },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("delete_inspection_report_${rep.id}")
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "ቅጹን ሰርዝ", modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("ቅጹን ሰርዝ")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                InspectionSubTab.MONTHLY_SUMMARY -> {
                    item(key = "ms_header") {
                        SectionHeader(
                            title = "የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት (${monthlyAuditSummaries.size})",
                            subtitle = "የ10ሩ ክፍሎች ወርሃዊ ኢንስፔክሽን ቅጾችን በአንድ ላይ የሚያጠቃልል ሪፖርት — ማስተካከልና ወደ ፒዲኤፍ/ወርድ ማውጣት",
                            actionLabel = if (isAdminOrOwner || isAuditor) "+ አዲስ ማጠቃለያ" else null,
                            onAction = if (isAdminOrOwner || isAuditor) { { showMonthlySummaryForm = true } } else null
                        )
                    }
                    if (isAuditor) {
                        item(key = "ms_auditor_notice") {
                            PortalCard(accentColor = HeritageGold) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Info, contentDescription = null, tint = HeritageGold, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ማሳሰቢያ (5 ሰዓት ገደብ)፡ የወርሃዊ ማጠቃለያ ሪፖርቱን ካስገቡ በኋላ «አስተካክል» ለ5 ሰዓት ክፍት ይሆናል። አስተዳዳሪውና ኃላፊው በማንኛውም ጊዜ ማስተካከል ይችላሉ።",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    if (monthlyAuditSummaries.isEmpty()) {
                        item(key = "ms_empty") {
                            EmptyStateCard(
                                icon = Icons.Filled.Description,
                                title = "ወርሃዊ ማጠቃለያ ሪፖርት አልተዘጋጀም",
                                message = "በወሩ ከ10ሩ ክፍሎች የተሰበሰቡትን የኢንስፔክሽን ቅጾች በራስ-ሰር በማጠቃለል የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት ያዘጋጁ።",
                                actionLabel = if (isAdminOrOwner || isAuditor) "አዲስ ወርሃዊ ማጠቃለያ አዘጋጅ" else null,
                                onAction = if (isAdminOrOwner || isAuditor) { { showMonthlySummaryForm = true } } else null
                            )
                        }
                    } else {
                        items(monthlyAuditSummaries, key = { "ms_${it.id}" }) { summary ->
                            val isMySummary = summary.createdBy == profile.uid
                            val createdAtMs = summary.createdAt?.toDate()?.time
                            val elapsedMs = if (createdAtMs != null) (nowMillis - createdAtMs).coerceAtLeast(0L) else 0L
                            val remainingMs = (AUDITOR_EDIT_WINDOW_MS - elapsedMs).coerceAtLeast(0L)
                            val auditorWithinWindow = isAuditor && isMySummary &&
                                (createdAtMs == null || elapsedMs <= AUDITOR_EDIT_WINDOW_MS)
                            val remainingLabel = formatRemainingEditTime(remainingMs)
                            val canEditSummary = isAdminOrOwner || auditorWithinWindow

                            val ratingAm = when (summary.overallCenterRating) {
                                "satisfactory" -> "በጣም ጥሩ"
                                "unsatisfactory" -> "አጥጋቢ ያልሆነ"
                                else -> "ማሻሻያ የሚሻው"
                            }
                            val ratingColor = when (summary.overallCenterRating) {
                                "satisfactory" -> ComplianceEmerald
                                "unsatisfactory" -> AlertCrimson
                                else -> HeritageGold
                            }
                            PortalCard(accentColor = ratingColor) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "የ${summary.auditMonth} ወር ማጠቃለያ ሪፖርት (${summary.fiscalYear})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = summary.documentRefNo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGold
                                        )
                                    }
                                    StatusPill(
                                        text = ratingAm,
                                        containerColor = ratingColor.copy(alpha = 0.16f),
                                        contentColor = ratingColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "ኦዲት የተደረጉ ክፍሎች፡ ${summary.auditedDepartmentsCount.coerceIn(0L, 9L)} / 9 • ከፍተኛ ስጋት፡ ${summary.highRiskCount} • መካከለኛ፡ ${summary.mediumRiskCount} • ዝቅተኛ፡ ${summary.lowRiskCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (summary.executiveSummary.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = summary.executiveSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 4
                                    )
                                }
                                if (isAuditor && isMySummary) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StatusPill(
                                        text = if (auditorWithinWindow) "ማስተካከያ ክፍት: $remainingLabel ቀሪ" else "የ5 ሰዓት ማስተካከያ ጊዜ አልፏል",
                                        containerColor = if (auditorWithinWindow) HeritageGold.copy(alpha = 0.18f) else AlertCrimson.copy(alpha = 0.15f),
                                        contentColor = if (auditorWithinWindow) HeritageGold else AlertCrimson
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (!isAuditor) {
                                        OutlinedButton(
                                            onClick = { exportMonthlyAuditSummaryPdf(context, summary, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_monthly_summary_pdf_${summary.id}")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ፒዲኤፍ", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { exportMonthlyAuditSummaryDocx(context, summary, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_monthly_summary_docx_${summary.id}")
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ወርድ", maxLines = 1)
                                        }
                                    }
                                    if (canEditSummary) {
                                        FilledTonalButton(
                                            onClick = { editingMonthlySummary = summary },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("edit_monthly_summary_${summary.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                if (isAuditor) "አስተካክል ($remainingLabel)" else "አስተካክል",
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (isOwner) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = { deletingMonthlySummary = summary },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("delete_monthly_summary_${summary.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ሪፖርቱን ሰርዝ")
                                    }
                                }
                            }
                        }
                    }
                }
                InspectionSubTab.COURSE_INSPECTION -> {
                    item(key = "ci_header") {
                        SectionHeader(
                            title = "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት (${courseInspectionReports.size})",
                            subtitle = "የኮርስ መርሃግብር ክትትል፣ የዕለቱ ትምህርት ርዕስ፣ የመምህራን ዝግጅትና የስጋት ደረጃ ቅጽ",
                            actionLabel = if (isAdminOrOwner || isAuditor) "+ አዲስ የኮርስ ቅጽ" else null,
                            onAction = if (isAdminOrOwner || isAuditor) { { showCourseInspectionForm = true } } else null
                        )
                    }
                    if (isAuditor) {
                        item(key = "ci_auditor_notice") {
                            PortalCard(accentColor = HeritageGold) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Info, contentDescription = null, tint = HeritageGold, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ማሳሰቢያ (5 ሰዓት ገደብ)፡ የኮርስ ኢንስፔክሽን ቅጹን ካስገቡ በኋላ «አስተካክል» ለ5 ሰዓት ክፍት ይሆናል። አስተዳዳሪውና ኃላፊው በማንኛውም ጊዜ ማስተካከል ይችላሉ።",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    if (courseInspectionReports.isEmpty()) {
                        item(key = "ci_empty") {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                title = "የኮርስ ኢንስፔክሽን ሪፖርት አልገባም",
                                message = "የኮርስ መርሃግብሮችን ሰዓት አከባበር፣ የትምህርት ይዘት፣ የመምህራን ዝግጅትና የግብረ-መልስ ሪፖርት ይመዝግቡ።",
                                actionLabel = if (isAdminOrOwner || isAuditor) "አዲስ የኮርስ ቅጽ ሙላ" else null,
                                onAction = if (isAdminOrOwner || isAuditor) { { showCourseInspectionForm = true } } else null
                            )
                        }
                    } else {
                        items(courseInspectionReports, key = { "ci_${it.id}" }) { rep ->
                            val isMyCourse = rep.createdBy == profile.uid
                            val createdAtMs = rep.createdAt?.toDate()?.time
                            val elapsedMs = if (createdAtMs != null) (nowMillis - createdAtMs).coerceAtLeast(0L) else 0L
                            val remainingMs = (AUDITOR_EDIT_WINDOW_MS - elapsedMs).coerceAtLeast(0L)
                            val auditorWithinWindow = isAuditor && isMyCourse && (createdAtMs == null || elapsedMs <= AUDITOR_EDIT_WINDOW_MS)
                            val remainingLabel = formatRemainingEditTime(remainingMs)
                            val canEditCourse = isAdminOrOwner || auditorWithinWindow

                            PortalCard(accentColor = if (rep.riskRating == "high") AlertCrimson else AuditSapphire) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rep.courseTitle.ifBlank { "የኮርስ መርሃግብር" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${rep.documentRefNo} • ቀን፡ ${rep.reportDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGold
                                        )
                                    }
                                    RiskBadge(rep.riskRating)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "መምህር፡ ${rep.teacherName.ifBlank { "—" }} • ባች፡ ${rep.batchName.ifBlank { "—" }} • ሰዓት፡ ${rep.sessionTimeRange.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val courseLoc = rep.resolvedCourseLocation()
                                Text(
                                    text = "የኮርሱ ቦታ፡ ${courseLoc.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "ጠቅላላ ተማሪዎች፡ ${rep.maleStudentCount + rep.femaleStudentCount} (ወንድ ${rep.maleStudentCount} • ሴት ${rep.femaleStudentCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rep.findingDogmaAlignment.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "በዕለቱ የነበሩ ትምህርት ርዕስ እና ንዑስ ርዕስ፡ ${rep.findingDogmaAlignment}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2
                                    )
                                }
                                if (rep.feedbackStrengths.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("ጠንካራ ጎን፡ ${rep.feedbackStrengths}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                if (rep.feedbackGaps.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("ክፍተት፡ ${rep.feedbackGaps}", style = MaterialTheme.typography.bodySmall, color = AlertCrimson, maxLines = 2)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "ኦዲተር፡ ${rep.auditorName.ifBlank { "—" }} | ኃላፊ፡ ${rep.approverName.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isAuditor && isMyCourse) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StatusPill(
                                        text = if (auditorWithinWindow) "ማስተካከያ ክፍት: $remainingLabel ቀሪ" else "የ5 ሰዓት ማስተካከያ ጊዜ አልፏል",
                                        containerColor = if (auditorWithinWindow) HeritageGold.copy(alpha = 0.18f) else AlertCrimson.copy(alpha = 0.15f),
                                        contentColor = if (auditorWithinWindow) HeritageGold else AlertCrimson
                                    )
                                } else if (isReadOnlyReportViewer) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StatusPill(
                                        text = "ንባብ ብቻ",
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (!isAuditor) {
                                        OutlinedButton(
                                            onClick = { exportCourseInspectionPdf(context, rep, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_course_pdf_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ፒዲኤፍ", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { exportCourseInspectionDocx(context, rep, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_course_docx_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ወርድ", maxLines = 1)
                                        }
                                    }
                                    if (canEditCourse) {
                                        FilledTonalButton(
                                            onClick = { editingCourseReport = rep },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("edit_course_report_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                if (isAuditor) "አስተካክል ($remainingLabel)" else "አስተካክል",
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (isOwner) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = { deletingCourseReport = rep },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("delete_course_report_${rep.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ቅጹን ሰርዝ")
                                    }
                                }
                            }
                        }
                    }
                }
                InspectionSubTab.TRAINING_REPORTS -> {
                    item(key = "tr_header") {
                        SectionHeader(
                            title = "የስልጠና ሪፖርቶች (${trainingReports.size})",
                            subtitle = "በክዋኔ ኦዲት የሚመዘገቡ የግቢ ጉባኤ ስልጠናዎች ግምገማ፣ ተሳትፎ እና የተያያዙ ማስረጃዎች",
                            actionLabel = if (isAdminOrOwner || isAuditor) "+ አዲስ የስልጠና ሪፖርት" else null,
                            onAction = if (isAdminOrOwner || isAuditor) { { showTrainingReportForm = true } } else null
                        )
                    }
                    if (isAuditor) {
                        item(key = "tr_auditor_notice") {
                            PortalCard(accentColor = HeritageGold) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Info, contentDescription = null, tint = HeritageGold, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ማሳሰቢያ (5 ሰዓት ገደብ)፡ የስልጠና ሪፖርቱን ካስገቡ በኋላ «አስተካክል» ለ5 ሰዓት ክፍት ይሆናል። አስተዳዳሪውና ኃላፊው በማንኛውም ጊዜ ማስተካከል ይችላሉ።",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    if (trainingReports.isEmpty()) {
                        item(key = "tr_empty") {
                            EmptyStateCard(
                                icon = Icons.Filled.Description,
                                title = "የስልጠና ሪፖርት አልገባም",
                                message = "በግቢ ጉባኤው የሚሰጡ መንፈሳዊና የአመራር ስልጠናዎችን ተሳትፎ፣ የኦዲት ግምገማ እና የተያያዙ ማስረጃዎችን ይመዝግቡ።",
                                actionLabel = if (isAdminOrOwner || isAuditor) "አዲስ የስልጠና ሪፖርት ሙላ" else null,
                                onAction = if (isAdminOrOwner || isAuditor) { { showTrainingReportForm = true } } else null
                            )
                        }
                    } else {
                        items(trainingReports, key = { "tr_${it.id}" }) { rep ->
                            val isMyTraining = rep.createdBy == profile.uid
                            val createdAtMs = rep.createdAt?.toDate()?.time
                            val elapsedMs = if (createdAtMs != null) (nowMillis - createdAtMs).coerceAtLeast(0L) else 0L
                            val remainingMs = (AUDITOR_EDIT_WINDOW_MS - elapsedMs).coerceAtLeast(0L)
                            val auditorWithinWindow = isAuditor && isMyTraining && (createdAtMs == null || elapsedMs <= AUDITOR_EDIT_WINDOW_MS)
                            val remainingLabel = formatRemainingEditTime(remainingMs)
                            val canEditTraining = isAdminOrOwner || auditorWithinWindow

                            val ratingColor = when (rep.overallRating) {
                                "excellent" -> ComplianceEmerald
                                "needs_improvement" -> AlertCrimson
                                else -> AuditSapphire
                            }
                            val thumbBitmap = rememberDecodedBase64Bitmap(rep.attachmentBase64)

                            PortalCard(accentColor = ratingColor) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rep.trainingTitle.ifBlank { "የስልጠና ሪፖርት" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${rep.documentRefNo} • ቀን፡ ${rep.trainingDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGold
                                        )
                                    }
                                    StatusPill(
                                        text = trainingRatingAmharic(rep.overallRating),
                                        containerColor = ratingColor.copy(alpha = 0.16f),
                                        contentColor = ratingColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "አዘጋጅ፡ ${rep.organizerDepartment.ifBlank { "—" }} • አሰልጣኝ፡ ${rep.trainerName.ifBlank { "—" }} • ቦታ፡ ${rep.venue.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "ተሳታፊዎች፡ ወንድ ${rep.maleParticipants} • ሴት ${rep.femaleParticipants} • ድምር ${rep.maleParticipants + rep.femaleParticipants} • ጊዜ፡ ${rep.trainingDuration.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rep.auditEvaluation.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("የኦዲት ግምገማ፡ ${rep.auditEvaluation}", style = MaterialTheme.typography.bodySmall, maxLines = 3)
                                }
                                if (rep.recommendations.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("ምክረ ሐሳብ፡ ${rep.recommendations}", style = MaterialTheme.typography.bodySmall, color = ComplianceEmerald, maxLines = 2)
                                }
                                if (thumbBitmap != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Image(
                                        bitmap = thumbBitmap,
                                        contentDescription = "የስልጠና ማስረጃ ፎቶ",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "ኦዲተር፡ ${rep.auditorName.ifBlank { "—" }} | ኃላፊ፡ ${rep.approverName.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isAuditor && isMyTraining) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StatusPill(
                                        text = if (auditorWithinWindow) "ማስተካከያ ክፍት: $remainingLabel ቀሪ" else "የ5 ሰዓት ማስተካከያ ጊዜ አልፏል",
                                        containerColor = if (auditorWithinWindow) HeritageGold.copy(alpha = 0.18f) else AlertCrimson.copy(alpha = 0.15f),
                                        contentColor = if (auditorWithinWindow) HeritageGold else AlertCrimson
                                    )
                                } else if (isReadOnlyReportViewer) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    StatusPill(
                                        text = "ንባብ ብቻ",
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (!isAuditor) {
                                        OutlinedButton(
                                            onClick = { exportTrainingReportPdf(context, rep, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_training_pdf_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ፒዲኤፍ", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { exportTrainingReportDocx(context, rep, settings) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_training_docx_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ወርድ", maxLines = 1)
                                        }
                                    }
                                    if (canEditTraining) {
                                        FilledTonalButton(
                                            onClick = { editingTrainingReport = rep },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("edit_training_report_${rep.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                if (isAuditor) "አስተካክል ($remainingLabel)" else "አስተካክል",
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (isOwner) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = { deletingTrainingReport = rep },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("delete_training_report_${rep.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ሪፖርቱን ሰርዝ")
                                    }
                                }
                            }
                        }
                    }
                }
                InspectionSubTab.MONTHLY_PLANS -> {
                    val sortedDepts = run {
                        val sec = departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
                            ?: SeedData.officialSecretariatOffice()
                        listOf(sec) + departments
                            .filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
                            .sortedBy { it.sortOrder }
                    }
                    val plansInSelectedMonth = monthlyPlans.filter {
                        it.monthAmharic.trim() == selectedMonthlyPlanMonth
                    }
                    val deptPlansByDeptId = sortedDepts.associate { dept ->
                        dept.id to plansInSelectedMonth.filter { plan ->
                            plan.departmentId == dept.id ||
                                plan.departmentName.trim().equals(dept.amharicName.trim(), ignoreCase = true)
                        }
                    }
                    val matchedPlanIds = deptPlansByDeptId.values.flatten().map { it.id }.toSet()
                    val unmatchedMonthPlans = plansInSelectedMonth.filter { it.id !in matchedPlanIds }
                    val filledDeptCount = sortedDepts.count { (deptPlansByDeptId[it.id]?.isNotEmpty() == true) }
                    val coverageRatio = if (sortedDepts.isNotEmpty()) {
                        (filledDeptCount.toFloat() / sortedDepts.size.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    item(key = "mp_header") {
                        SectionHeader(
                            title = "ወርሐዊ የድርጊት ዕቅድ ቅጾች ($selectedMonthlyPlanMonth)",
                            subtitle = when {
                                isAdminOrOwner -> "የ10ሩ ክፍላት እና ጽሕፈት ቤት የየወሩ የድርጊት ዕቅድ ቅጽ — PDF / Word ማውጣት እና ማስተካከል"
                                isSiraAsfetsami -> "ሥራ አስፈጻሚ ለ10ሩ ክፍላትና ጽሕፈት ቤት በባለቤቱ በተቀመጠው የቀን ገደብ ውስጥ መሙላት፣ ማስተካከል እና ወደ PDF/Word ማውጣት ይችላል"
                                else -> "የ10ሩ ክፍላትና ጽሕፈት ቤት ወርሐዊ የድርጊት ዕቅድ ቅጾች"
                            },
                            actionLabel = if (canEditMonthlyPlans) "+ አዲስ ቅጽ" else null,
                            onAction = if (canEditMonthlyPlans) {
                                {
                                    creatingMonthlyPlanDept = null
                                    showMonthlyPlanForm = true
                                }
                            } else null
                        )
                    }

                    // Live Ethiopian Calendar & Owner Open/Close Switch Banner
                    item(key = "mp_window_banner") {
                        val bannerColor = when {
                            monthlyPlanWindowStatus.isForceClosed -> AlertCrimson
                            monthlyPlanWindowStatus.isOpen -> ComplianceEmerald
                            else -> HeritageGold
                        }
                        PortalCard(accentColor = bannerColor) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "የዛሬ ቀን (ኢት.)፡ ${EthiopianCalendarUtils.todayWithDayOfWeek()}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = bannerColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = monthlyPlanWindowStatus.statusLabelAmharic,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isSiraAsfetsami && !monthlyPlanWindowStatus.isOpen) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "ማሳሰቢያ፡ ወርሐዊ ዕቅድ መሙያ ቅጹ በባለቤቱ ስለተዘጋ አሁን ለንባብና ወደ PDF/Word ለማውጣት ብቻ ክፍት ነው።",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AlertCrimson
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    text = if (monthlyPlanWindowStatus.isOpen) "ክፍት ነው" else "ተዘግቷል",
                                    containerColor = bannerColor.copy(alpha = 0.16f),
                                    contentColor = bannerColor
                                )
                            }
                            if (isOwner) {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider()
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ወርሐዊ ዕቅድ መሙያ ቅጽ መክፈቻ / መዝጊያ",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (monthlyPlanWindowStatus.isOpen) {
                                                "አሁን ክፍት ነው — ሥራ አስፈጻሚና አስተዳዳሪዎች ወርሐዊ ዕቅድ መሙላት ይችላሉ"
                                            } else {
                                                "አሁን ተዘግቷል — ሲከፍቱት ወዲያውኑ መሙላት ይችላሉ"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = monthlyPlanWindowStatus.isOpen,
                                        onCheckedChange = { shouldOpen ->
                                            val updated = if (shouldOpen) {
                                                settings.copy(
                                                    monthlyPlanForceClosed = false,
                                                    monthlyPlanWindowEnabled = false
                                                )
                                            } else {
                                                settings.copy(
                                                    monthlyPlanForceClosed = true
                                                )
                                            }
                                            onSaveGlobalSettings(updated)
                                        },
                                        modifier = Modifier.testTag("owner_monthly_plan_open_switch")
                                    )
                                }
                            }
                        }
                    }

                    // 13-Month Selector Strip (መስከረም - ጳጉሜ)
                    item(key = "mp_month_selector") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ወር ይምረጡ (ከመስከረም እስከ ጳጉሜ)፡",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("monthly_plan_month_strip")
                            ) {
                                ETHIOPIAN_MONTHS_LIST.forEach { monthName ->
                                    val filledInMonth = sortedDepts.count { dept ->
                                        monthlyPlans.any { plan ->
                                            plan.monthAmharic.trim() == monthName &&
                                                (plan.departmentId == dept.id ||
                                                    plan.departmentName.trim().equals(dept.amharicName.trim(), ignoreCase = true))
                                        }
                                    }
                                    val chipText = if (filledInMonth > 0) {
                                        "$monthName ($filledInMonth/${sortedDepts.size})"
                                    } else {
                                        monthName
                                    }
                                    FilterChip(
                                        selected = selectedMonthlyPlanMonth == monthName,
                                        onClick = { selectedMonthlyPlanMonth = monthName },
                                        label = { Text(chipText, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("monthly_plan_month_$monthName")
                                    )
                                }
                            }
                        }
                    }

                    // Month Coverage Summary Card + Status Filter
                    item(key = "mp_coverage_card") {
                        PortalCard(accentColor = if (filledDeptCount == sortedDepts.size && sortedDepts.isNotEmpty()) ComplianceEmerald else HeritageGold) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "የ$selectedMonthlyPlanMonth ወር የ10ሩ ክፍላትና ጽሕፈት ቤት ሽፋን",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "እያንዳንዱ ክፍል እና ጽሕፈት ቤት ለ$selectedMonthlyPlanMonth ወር የራሱን የተለየ ቅጽ ይሞላል",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = "$filledDeptCount / ${sortedDepts.size}",
                                    containerColor = if (filledDeptCount > 0) {
                                        ComplianceEmerald.copy(alpha = 0.16f)
                                    } else {
                                        HeritageGold.copy(alpha = 0.16f)
                                    },
                                    contentColor = if (filledDeptCount > 0) ComplianceEmerald else HeritageGold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = monthlyCompletionFilter == "all",
                                    onClick = { monthlyCompletionFilter = "all" },
                                    label = { Text("ሁሉም (${sortedDepts.size})") }
                                )
                                FilterChip(
                                    selected = monthlyCompletionFilter == "filled",
                                    onClick = { monthlyCompletionFilter = "filled" },
                                    label = { Text("የተሞሉ ($filledDeptCount)") }
                                )
                                FilterChip(
                                    selected = monthlyCompletionFilter == "pending",
                                    onClick = { monthlyCompletionFilter = "pending" },
                                    label = { Text("ያልተሞሉ (${(sortedDepts.size - filledDeptCount).coerceAtLeast(0)})") }
                                )
                            }
                        }
                    }

                    // Separate dedicated form slot for ጽሕፈት ቤት + each of the 10 Gibi Gubae Departments
                    val visibleDepts = sortedDepts.filter { dept ->
                        val hasPlan = deptPlansByDeptId[dept.id].orEmpty().isNotEmpty()
                        when (monthlyCompletionFilter) {
                            "filled" -> hasPlan
                            "pending" -> !hasPlan
                            else -> true
                        }
                    }

                    if (visibleDepts.isEmpty() && unmatchedMonthPlans.isEmpty()) {
                        item(key = "mp_filtered_empty") {
                            EmptyStateCard(
                                icon = Icons.Filled.DateRange,
                                title = "በዚህ ማጣሪያ ውስጥ ቅጽ የለም",
                                message = "ለ$selectedMonthlyPlanMonth ወር በተመረጠው ሁኔታ የተመዘገበ ክፍል አልተገኘም።"
                            )
                        }
                    } else {
                        items(visibleDepts, key = { "mp_slot_${selectedMonthlyPlanMonth}_${it.id}" }) { dept ->
                            val deptPlans = deptPlansByDeptId[dept.id].orEmpty()
                            val isSec = ExecutiveOfficeIds.isExecutiveOffice(dept)
                            val orderLabel = if (!isSec && dept.sortOrder > 0) "${dept.sortOrder}. " else ""
                            val displayTitle = if (isSec) "${dept.amharicName} (የበላይ አስተዳዳሪ)" else "$orderLabel${dept.amharicName}"
                            if (deptPlans.isEmpty()) {
                                PortalCard(accentColor = if (isSec) HeritageGold else AuditSapphire.copy(alpha = 0.55f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "የ$selectedMonthlyPlanMonth ወር ቅጽ ገና አልተሞላም",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(
                                            text = "አልተሞላም",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (canEditMonthlyPlans) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        FilledTonalButton(
                                            onClick = {
                                                creatingMonthlyPlanDept = dept
                                                showMonthlyPlanForm = true
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("fill_monthly_plan_${dept.id}")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("የ$selectedMonthlyPlanMonth ቅጽ ሙላ")
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = ComplianceEmerald
                                            )
                                            StatusPill(
                                                text = "ተሞልቷል (${deptPlans.size})",
                                                containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                                contentColor = ComplianceEmerald
                                            )
                                        }
                                        if (canEditMonthlyPlans) {
                                            TextButton(
                                                onClick = {
                                                    creatingMonthlyPlanDept = dept
                                                    showMonthlyPlanForm = true
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.testTag("add_extra_monthly_plan_${dept.id}")
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(2.dp))
                                                Text("ተጨማሪ", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                    deptPlans.forEach { plan ->
                                        MonthlyActionPlanCard(
                                            plan = plan,
                                            canEdit = canEditMonthlyPlans,
                                            canDelete = isOwner,
                                            canExport = !isAuditor,
                                            onEdit = { editingMonthlyPlan = plan },
                                            onDelete = { deletingMonthlyPlan = plan },
                                            onExportPdf = { exportMonthlyActionPlanPdf(context, plan, settings) },
                                            onExportDocx = { exportMonthlyActionPlanDocx(context, plan, settings) }
                                        )
                                    }
                                }
                            }
                        }

                        if (unmatchedMonthPlans.isNotEmpty() && monthlyCompletionFilter != "pending") {
                            items(unmatchedMonthPlans, key = { "mp_other_${it.id}" }) { plan ->
                                MonthlyActionPlanCard(
                                    plan = plan,
                                    canEdit = canEditMonthlyPlans,
                                    canDelete = isOwner,
                                    canExport = !isAuditor,
                                    onEdit = { editingMonthlyPlan = plan },
                                    onDelete = { deletingMonthlyPlan = plan },
                                    onExportPdf = { exportMonthlyActionPlanPdf(context, plan, settings) },
                                    onExportDocx = { exportMonthlyActionPlanDocx(context, plan, settings) }
                                )
                            }
                        }
                    }
                }
                InspectionSubTab.BYLAW -> {
                    item(key = "eotc_mk_bylaw_overview") {
                        PortalCard(accentColor = AuditSapphire) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = AuditSapphire)
                                Text(
                                    text = "የኢ/ኦ/ተ/ቤ/ክ ማኅበረ ቅዱሳን የግቢ ጉባኤያት መተዳደሪያ ደንብ ማብራሪያ",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AuditSapphire
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = SeedData.EOTC_MK_BYLAW_OVERVIEW_AM,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = bylawQuery,
                            onValueChange = { bylawQuery = it },
                            label = { Text("መተዳደሪያ ደንብ ፈልግ (አንቀጽ / ርዕስ / ቃል)") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bylaw_search_input")
                        )
                    }
                    val filtered = enrichedBylaws.filter { art ->
                        bylawQuery.isBlank() ||
                            art.amharicTitle.contains(bylawQuery, ignoreCase = true) ||
                            art.englishTitle.contains(bylawQuery, ignoreCase = true) ||
                            art.summaryAmharic.contains(bylawQuery, ignoreCase = true) ||
                            art.keyRules.contains(bylawQuery, ignoreCase = true) ||
                            art.articleNumber.toString() == bylawQuery.trim()
                    }
                    items(filtered, key = { "bylaw_${it.articleNumber}_${it.id}" }) { art ->
                        var expanded by remember(art.articleNumber) { mutableStateOf(true) }
                        PortalCard(accentColor = HeritageGold.copy(alpha = 0.65f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = art.amharicTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = HeritageGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "ክልል፡ ${art.departmentScope}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { expanded = !expanded },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = "ዝርዝር ቀይር"
                                    )
                                }
                            }
                            AnimatedVisibility(visible = expanded) {
                                Column(modifier = Modifier.padding(top = 6.dp)) {
                                    Text(
                                        text = art.summaryAmharic,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "ቁልፍ ደንብና የኦዲት ማረጋገጫ፡ ${art.keyRules}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ComplianceEmerald,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingReport?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingReport = null },
            title = { Text("የኢንስፔክሽን ቅጽ ይሰረዝ?") },
            text = {
                Text(
                    "«${target.auditedDepartment.ifBlank { target.meetingTitle }}» (${target.meetingDate}) ከመረጃ ቋት በቋሚነት ይሰረዛል።"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteInspectionReport(target.id)
                        deletingReport = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_inspection_report_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingReport = null }) { Text("ይቅር") }
            }
        )
    }

    deletingMonthlyPlan?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMonthlyPlan = null },
            title = { Text("ወርሐዊ የድርጊት ዕቅድ ይሰረዝ?") },
            text = {
                Text(
                    "«${target.departmentName} — ${target.monthAmharic}» (${target.monthlyObjective.ifBlank { target.activityTitle }}) ከመረጃ ቋት በቋሚነት ይሰረዛል።"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMonthlyPlan(target.id)
                        deletingMonthlyPlan = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_monthly_plan_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingMonthlyPlan = null }) { Text("ይቅር") }
            }
        )
    }

    deletingMonthlySummary?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMonthlySummary = null },
            title = { Text("ወርሃዊ ማጠቃለያ ሪፖርት ይሰረዝ?") },
            text = { Text("የ${target.auditMonth} (${target.fiscalYear}) ወርሃዊ ማጠቃለያ ሪፖርት ከመረጃ ቋት በቋሚነት ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMonthlyAuditSummary(target.id)
                        deletingMonthlySummary = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_monthly_summary_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingMonthlySummary = null }) { Text("ይቅር") }
            }
        )
    }

    deletingCourseReport?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCourseReport = null },
            title = { Text("የኮርስ ኢንስፔክሽን ሪፖርት ይሰረዝ?") },
            text = { Text("«${target.courseTitle}» (${target.reportDate}) ከመረጃ ቋት በቋሚነት ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCourseInspectionReport(target.id)
                        deletingCourseReport = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_course_report_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingCourseReport = null }) { Text("ይቅር") }
            }
        )
    }

    deletingTrainingReport?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTrainingReport = null },
            title = { Text("የስልጠና ሪፖርት ይሰረዝ?") },
            text = { Text("«${target.trainingTitle}» (${target.trainingDate}) ከመረጃ ቋት በቋሚነት ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrainingReport(target.id)
                        deletingTrainingReport = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.testTag("confirm_delete_training_report_btn")
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingTrainingReport = null }) { Text("ይቅር") }
            }
        )
    }
}

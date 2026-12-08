package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Official MK/EOTC General Assembly Final Audit & Inspection Report (Module 3.3).
 * Follows the 5-part Mahibere Kidusan Wolkite Center General Assembly Audit Report format,
 * adapted to WKU Gibi Gubae's 10 Departments, combining Plan Execution, 10-Department Inspection
 * Observations, Financial/Fasting-Bread P&L/Balance Sheet Audit, Audit Opinion, and Sign-Off.
 */
@Composable
fun EotcFinalAuditReportTab(
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    inspectionReports: List<InspectionReport>,
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    budgetRequests: List<BudgetRequest> = emptyList(),
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    breadDailyReports: List<BreadDailyReport> = emptyList(),
    breadMerchantLogs: List<BreadMerchantLog> = emptyList()
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val hasBreadData = remember(metrics, breadDailyReports, breadMerchantLogs) {
        hasFastingBreadActivity(metrics, breadDailyReports, breadMerchantLogs)
    }
    val hasTrainingData = trainingReports.isNotEmpty()
    val sortedDepts = remember(departments) { departments.sortedBy { it.sortOrder } }
    val annualPlanBudgetAnalysis = remember(settings.fiscalYear, sortedDepts, annualDocuments) {
        analyzeTenDepartmentsAnnualPlanAndBudget(
            fiscalYear = settings.fiscalYear,
            departments = sortedDepts,
            annualDocuments = annualDocuments
        )
    }
    val fourFormsAnalysis = remember(
        inspectionReports,
        monthlyAuditSummaries,
        courseInspectionReports,
        monthlyPlans
    ) {
        analyzeFourOperationalAuditForms(
            inspectionReports = inspectionReports,
            monthlyAuditSummaries = monthlyAuditSummaries,
            courseInspectionReports = courseInspectionReports,
            monthlyPlans = monthlyPlans
        )
    }
    val allUnitRelations = remember(
        sortedDepts,
        annualDocuments,
        strategicTasks,
        monthlyPlans,
        inspectionReports,
        budgetRequests,
        financeLedger
    ) {
        buildAllUnitWorkflowRelations(
            departments = sortedDepts,
            annualDocuments = annualDocuments,
            strategicTasks = strategicTasks,
            monthlyPlans = monthlyPlans,
            inspectionReports = inspectionReports,
            budgetRequests = budgetRequests,
            financeLedger = financeLedger
        )
    }
    val realTenRelations = remember(allUnitRelations) {
        allUnitRelations.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it.department) }
    }
    val verification = remember(allUnitRelations, fourFormsAnalysis) {
        buildPlanVsInspectionVerification(allUnitRelations, fourFormsAnalysis)
    }
    val unlinkedInspections = remember(sortedDepts, inspectionReports) {
        findUnlinkedInspections(sortedDepts, inspectionReports)
    }

    // Live Inspection & Strategic Plan Metrics
    val totalInspections = fourFormsAnalysis.inspectionTotal
    val regularInspections = fourFormsAnalysis.inspectionRegular
    val emergencyInspections = fourFormsAnalysis.inspectionEmergency
    val quorumMetCount = fourFormsAnalysis.inspectionQuorumMet

    val divMainTasks = strategicTasks.filter { it.divisionCode == "DIV1_MAIN" }
    val divInspTasks = strategicTasks.filter { it.divisionCode == "DIV2_OPERATIONAL" }
    val divFinTasks = strategicTasks.filter { it.divisionCode == "DIV3_FINANCE" }
    val avgDeptExec = realTenRelations.map { it.effectiveExecutionPercent }.average().takeIf { !it.isNaN() } ?: 0.0
    val unsettledExpenses = financeLedger.count { it.entryType == "expense" && !it.settledFlag }
    val combinedHighRisks = fourFormsAnalysis.totalCombinedHighRisks

    val execVerdict = remember(
        settings,
        metrics,
        annualPlanBudgetAnalysis,
        fourFormsAnalysis,
        verification,
        realTenRelations,
        trainingReports,
        developmentAssets,
        hasBreadData,
        unsettledExpenses
    ) {
        buildFinalReportExecutiveVerdict(
            settings = settings,
            metrics = metrics,
            annualPlanBudgetAnalysis = annualPlanBudgetAnalysis,
            fourForms = fourFormsAnalysis,
            verification = verification,
            relations = realTenRelations,
            trainingReports = trainingReports,
            developmentAssets = developmentAssets,
            hasBreadData = hasBreadData,
            unsettledExpenses = unsettledExpenses
        )
    }

    val suggestedOpinion = remember(combinedHighRisks, metrics.unplannedExpenseCount, metrics.breadUnpaidCreditDube, hasBreadData) {
        when {
            combinedHighRisks >= 3 || metrics.unplannedExpenseCount >= 3 -> EotcAuditOpinion.ADVERSE
            combinedHighRisks > 0 || metrics.unplannedExpenseCount > 0 || (hasBreadData && metrics.breadUnpaidCreditDube > 0.0) -> EotcAuditOpinion.QUALIFIED
            else -> EotcAuditOpinion.UNQUALIFIED
        }
    }

    // Report Header & Narrative State
    var selectedPeriod by remember { mutableStateOf(EotcReportingPeriod.SEMI_ANNUAL) }
    var selectedOpinion by remember(suggestedOpinion) { mutableStateOf(suggestedOpinion) }
    var docRefNo by remember(settings.fiscalYear) {
        mutableStateOf("ወዩግጉ/ኦዲት-መጨረሻ/${settings.fiscalYear.filter { it.isDigit() }.ifBlank { "2019" }}")
    }
    var minutesRef by remember(settings.gaMinutesRef) {
        mutableStateOf(settings.gaMinutesRef.ifBlank { "ቃለ ጉባኤ ቁጥር _____" })
    }
    var reportDateWindow by remember { mutableStateOf(selectedPeriod.defaultDateWindowAmharic) }

    // Part 1 & Part 2 Editable Narrative
    var introductionText by remember { mutableStateOf(MkReportTextDefaults.DEFAULT_INTRODUCTION) }
    var additionalActivitiesText by remember { mutableStateOf(MkReportTextDefaults.DEFAULT_ADDITIONAL_ACTIVITIES) }
    var deptChallengesText by remember { mutableStateOf(MkReportTextDefaults.DEFAULT_DEPT_CHALLENGES) }
    var deptSolutionsText by remember { mutableStateOf(MkReportTextDefaults.DEFAULT_DEPT_SOLUTIONS) }

    // Part 3 Methodology & Per-Unit Observations (Secretariat + 10 Departments)
    var selectedMethods by remember { mutableStateOf(MkReportTextDefaults.METHODOLOGY_ITEMS.toSet()) }
    var expandedDeptId by remember { mutableStateOf<String?>(null) }
    val departmentObservations = remember { mutableStateMapOf<String, DepartmentAuditObservation>() }
    LaunchedEffect(allUnitRelations) {
        allUnitRelations.forEach { rel ->
            if (!departmentObservations.containsKey(rel.department.id)) {
                departmentObservations[rel.department.id] = buildDefaultDepartmentObservation(rel)
            }
        }
    }
    var crossCuttingGapsText by remember(hasBreadData) {
        mutableStateOf(MkReportTextDefaults.defaultCrossCuttingGaps(hasBreadData))
    }
    var nextDirectionsText by remember(hasBreadData) {
        mutableStateOf(MkReportTextDefaults.defaultNextDirections(hasBreadData))
    }

    // Part 4 Balance Sheet & Conditional Bread P&L Editable State
    var balanceSheet by remember(metrics.breadUnpaidCreditDube, metrics.netFinanceBalance, hasBreadData) {
        mutableStateOf(
            MkBalanceSheetInput(
                commercialBankBirr = if (metrics.netFinanceBalance > 0.0) String.format(Locale.US, "%.0f", metrics.netFinanceBalance) else "0",
                receivablesBirr = if (hasBreadData && metrics.breadUnpaidCreditDube > 0.0) String.format(Locale.US, "%.0f", metrics.breadUnpaidCreditDube) else "0"
            )
        )
    }

    // Part 5 Recommendations & Sign-Off
    var inspectionLeadName by remember { mutableStateOf("") }
    var financeLeadName by remember { mutableStateOf("") }
    var deptHeadName by remember(settings.leaderNamePlaceholder) { mutableStateOf(settings.leaderNamePlaceholder) }
    var recommendations by remember(fourFormsAnalysis, trainingReports, metrics.unplannedExpenseCount, metrics.breadUnpaidCreditDube, hasBreadData, unsettledExpenses) {
        mutableStateOf(
            buildList {
                var num = 1
                if (fourFormsAnalysis.totalCombinedHighRisks > 0) {
                    add("${num++}. ከኢንስፔክሽን ቅጽ (${fourFormsAnalysis.inspectionHighRisk})፣ ከወርሃዊ ማጠቃለያ ሪፖርት (${fourFormsAnalysis.monthlySummaryHighRiskTotal}) እና ከኮርስ ኢንስፔክሽን (${fourFormsAnalysis.courseHighRisk}) የተለዩ ከፍተኛ ስጋት ያላቸው ግኝቶች በተቀመጠው የጊዜ ገደብ እንዲፈቱ ክትትል ይደረግ።")
                }
                if (fourFormsAnalysis.courseRecommendations.isNotEmpty()) {
                    add("${num++}. ከኮርስ ኢንስፔክሽን የተገኘ ምክረ ሀሳብ፡ ${fourFormsAnalysis.courseRecommendations.first()}")
                }
                if (trainingReports.isNotEmpty()) {
                    val tr = analyzeTrainingReports(trainingReports)
                    val rec = tr.recommendations.firstOrNull()
                    if (rec != null) {
                        add("${num++}. ከስልጠና ሪፖርት የተገኘ ምክረ ሀሳብ፡ $rec")
                    }
                }
                if (metrics.unplannedExpenseCount > 0 || unsettledExpenses > 0) {
                    add("${num++}. ከዕቅድ ውጭ የወጡ ${metrics.unplannedExpenseCount} ወጪዎችና ያልተወራረዱ $unsettledExpenses ደረሰኞች በቃለ ጉባኤና ህጋዊ ደረሰኝ ይረጋገጡ።")
                }
                if (hasBreadData && metrics.breadUnpaidCreditDube > 0.0) {
                    add("${num++}. ያልተከፈለ የጾም ዳቦ የነጋዴ ዱቤ (${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)}) ከፈረቃ ርክክብ በፊት ተሰብስቦ ባንክ ይግባ።")
                }
                if (isEmpty()) {
                    add("1. ጽሕፈት ቤትና ሁሉም 10ሩ ክፍላት የዓመታዊና ወርሃዊ ዕቅድ፣ የኮርስ ትምህርት ቁጥጥር እና የፋይናንስ ደረሰኝ ሥርዓታቸውን አጠናክረው ይቀጥሉ።")
                }
            }.joinToString("\n")
        )
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("eotc_final_report_list")
    ) {
        // Item 0: Ceremonial MK/EOTC Cover & Table of Contents
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.5.dp, HeritageGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = MkReportTextDefaults.INVOCATION,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "በኢ/ኦ/ተ/ቤ/ክ በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል\nየወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "የ${settings.fiscalYear} ለጠቅላላ ጉባኤ የተዘጋጀ የመጨረሻ ሪፖርት",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val presetDateWindows = remember {
                        EotcReportingPeriod.entries.map { it.defaultDateWindowAmharic }.toSet()
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("final_report_period_selector")
                    ) {
                        EotcReportingPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = selectedPeriod == period,
                                onClick = {
                                    selectedPeriod = period
                                    if (reportDateWindow.isBlank() || reportDateWindow in presetDateWindows) {
                                        reportDateWindow = period.defaultDateWindowAmharic
                                    }
                                },
                                label = { Text(period.amharic, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("final_report_period_${period.name.lowercase(Locale.US)}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = docRefNo,
                            onValueChange = { docRefNo = it },
                            label = { Text("የሰነድ ቁጥር") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minutesRef,
                            onValueChange = { minutesRef = it },
                            label = { Text("ቃለ ጉባኤ ቁጥር") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = reportDateWindow,
                        onValueChange = { reportDateWindow = it },
                        label = { Text("የሪፖርቱ ጊዜ ገደብ (ለምሳሌ፡ መስከረም 1 – ሰኔ 30)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "የሪፖርቱ ይዘት (በመንካት ወደ ክፍሉ ይዝለሉ):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MkReportTextDefaults.TOC_ITEMS.indices.toList()) { idx ->
                            AssistChip(
                                onClick = { scope.launch { listState.animateScrollToItem(idx + 2) } },
                                label = { Text(MkReportTextDefaults.TOC_ITEMS[idx], style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("final_report_toc_${idx + 1}")
                            )
                        }
                    }
                }
            }
        }

        // Item 1: Export Bar (Full 5-Part MK/EOTC PDF + Word + Excel)
        item {
            val buildSections = {
                buildMkEotcFinalPdfSections(
                    profile = profile,
                    settings = settings,
                    metrics = metrics,
                    departments = sortedDepts,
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
                    selectedPeriod = selectedPeriod,
                    selectedOpinion = selectedOpinion,
                    docRefNo = docRefNo,
                    minutesRef = minutesRef,
                    reportDateWindow = reportDateWindow,
                    introductionText = introductionText,
                    additionalActivitiesText = additionalActivitiesText,
                    deptChallengesText = deptChallengesText,
                    deptSolutionsText = deptSolutionsText,
                    selectedMethods = selectedMethods,
                    departmentObservations = departmentObservations,
                    crossCuttingGapsText = crossCuttingGapsText,
                    nextDirectionsText = nextDirectionsText,
                    balanceSheet = balanceSheet,
                    recommendations = recommendations,
                    inspectionLeadName = inspectionLeadName,
                    financeLeadName = financeLeadName,
                    deptHeadName = deptHeadName
                )
            }
            val finalReportAttachments = remember(monthlyPlans, trainingReports, budgetRequests, financeLedger, breadDailyReports, annualDocuments, hasBreadData) {
                buildList {
                    annualDocuments.filter { it.fileName.isNotBlank() }.forEach { doc ->
                        add(
                            com.example.utils.ExportAttachment(
                                label = "የ${doc.departmentName} ዓመታዊ ዕቅድና በጀት ሰነድ",
                                fileName = doc.fileName,
                                mimeType = "ሰነድ ፋይል",
                                base64Image = "",
                                notes = "${doc.documentTitle.ifBlank { doc.fiscalYear }} • በጀት ${MediaAndExportUtils.formatBirr(doc.allocatedBudgetBirr)}"
                            )
                        )
                    }
                    monthlyPlans.filter { it.attachmentBase64.isNotBlank() }.forEachIndexed { idx, p ->
                        add(
                            com.example.utils.ExportAttachment(
                                label = "ወርሐዊ ዕቅድ ማስረጃ — ${p.departmentName} (${p.monthAmharic})",
                                fileName = "monthly_plan_${idx + 1}.jpg",
                                mimeType = "image/jpeg",
                                base64Image = p.attachmentBase64,
                                notes = p.activityTitle.take(50)
                            )
                        )
                    }
                    trainingReports.filter { it.attachmentBase64.isNotBlank() }.forEachIndexed { idx, tr ->
                        add(
                            com.example.utils.ExportAttachment(
                                label = "የስልጠና ሪፖርት ማስረጃ — ${tr.trainingTitle}",
                                fileName = "training_report_${idx + 1}.jpg",
                                mimeType = "image/jpeg",
                                base64Image = tr.attachmentBase64,
                                notes = "${tr.organizerDepartment} • ${tr.trainingDate}"
                            )
                        )
                    }
                    budgetRequests.filter { it.docPhotoBase64.isNotBlank() }.forEachIndexed { idx, br ->
                        add(
                            com.example.utils.ExportAttachment(
                                label = "የበጀት ጥያቄ ሰነድ — ${br.departmentName}",
                                fileName = "budget_req_${idx + 1}.jpg",
                                mimeType = "image/jpeg",
                                base64Image = br.docPhotoBase64,
                                notes = "${br.lineItem} (${MediaAndExportUtils.formatBirr(br.requestedAmount)})"
                            )
                        )
                    }
                    financeLedger.filter { it.receiptPhotoBase64.isNotBlank() }.forEachIndexed { idx, f ->
                        add(
                            com.example.utils.ExportAttachment(
                                label = "የፋይናንስ ደረሰኝ — ${f.departmentName.ifBlank { f.category }} (${f.entryDate})",
                                fileName = "receipt_${idx + 1}.jpg",
                                mimeType = "image/jpeg",
                                base64Image = f.receiptPhotoBase64,
                                notes = MediaAndExportUtils.formatBirr(f.amount)
                            )
                        )
                    }
                    if (hasBreadData) {
                        breadDailyReports.filter { it.depositSlipBase64.isNotBlank() }.forEachIndexed { idx, b ->
                            add(
                                com.example.utils.ExportAttachment(
                                    label = "የጾም ዳቦ ባንክ ገቢ ደረሰኝ (${b.reportDate})",
                                    fileName = "bread_deposit_${idx + 1}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = b.depositSlipBase64,
                                    notes = MediaAndExportUtils.formatBirr(b.bankDepositedBirr)
                                )
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        MediaAndExportUtils.exportTextSectionsAsPdf(
                            context = context,
                            fileName = "WKU_Final_Audit_Report_${selectedPeriod.name}",
                            reportTitle = "የኦዲትና ኢንስፔክሽን ክፍል ${selectedPeriod.amharic} (ለጠቅላላ ጉባኤ)",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = settings.leaderTitle,
                            leaderName = deptHeadName.ifBlank { settings.leaderNamePlaceholder },
                            sections = buildSections(),
                            attachments = finalReportAttachments
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_eotc_final_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ፒዲኤፍ", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        MediaAndExportUtils.exportTextSectionsAsDocx(
                            context = context,
                            fileName = "WKU_Final_Audit_Report_${selectedPeriod.name}",
                            reportTitle = "የኦዲትና ኢንስፔክሽን ክፍል ${selectedPeriod.amharic} (ለጠቅላላ ጉባኤ)",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = settings.leaderTitle,
                            leaderName = deptHeadName.ifBlank { settings.leaderNamePlaceholder },
                            sections = buildSections(),
                            attachments = finalReportAttachments
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_eotc_final_docx_btn")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ወርድ", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val rows = buildMkEotcFinalCsvRows(
                            settings = settings,
                            metrics = metrics,
                            departments = sortedDepts,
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
                            selectedPeriod = selectedPeriod,
                            selectedOpinion = selectedOpinion,
                            docRefNo = docRefNo,
                            minutesRef = minutesRef,
                            balanceSheet = balanceSheet
                        )
                        MediaAndExportUtils.exportCsvAndShare(
                            context = context,
                            fileName = "WKU_Final_Audit_Report",
                            headers = listOf("ክፍል", "መለኪያ / ዘርፍ", "ውጤት", "ዝርዝር መግለጫ"),
                            rows = rows,
                            shareTitle = "የጠቅላላ ጉባኤ የመጨረሻ ኦዲት ሪፖርት",
                            reportTitle = "የኦዲትና ኢንስፔክሽን ክፍል ${selectedPeriod.amharic}",
                            fiscalYear = settings.fiscalYear
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_eotc_final_csv_btn")
                ) {
                    Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ኤክሴል", maxLines = 1)
                }
            }
        }

        // Item 2: PART 1 — መግቢያ እና አጠቃላይ የግቢ ጉባኤው የሥራ ግምገማ (ምን ተሠራ፣ ምን አልተሠራም፣ ምን መሻሻል አለበት)
        item {
            PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
                ReportSectionHeader(
                    icon = Icons.Filled.Description,
                    title = "ክፍል ፩፡ መግቢያና አጠቃላይ የግቢ ጉባኤው የሥራ ግምገማ",
                    subtitle = "በ${selectedPeriod.amharic} ውስጥ ምን እንደተሠራ፣ ምን እንዳልተሠራ እና ምን መሻሻል እንዳለበት",
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = introductionText,
                    onValueChange = { introductionText = it },
                    label = { Text("የሪፖርቱ መግቢያ ጽሑፍ") },
                    minLines = 3,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("final_report_intro_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                AnalyzedFormSummaryBlock(
                    title = "1.1 ሀ) በዋናነት የተሠሩ ሥራዎች (ጠንካራ ክንውኖች)",
                    accent = ComplianceEmerald,
                    lines = execVerdict.doneHighlights.map { "✓ $it" }
                )
                Spacer(modifier = Modifier.height(8.dp))
                AnalyzedFormSummaryBlock(
                    title = "1.1 ለ) ያልተሠሩ ሥራዎች እና የታዩ ክፍተቶች",
                    accent = AlertCrimson,
                    lines = execVerdict.notDoneGaps.map { "• $it" }
                )
                Spacer(modifier = Modifier.height(8.dp))
                AnalyzedFormSummaryBlock(
                    title = "1.1 ሐ) በቀጣይ መሻሻል ያለባቸው ዋና ጉዳዮች",
                    accent = HeritageGold,
                    lines = execVerdict.improvementPriorities.mapIndexed { idx, it -> "${idx + 1}. $it" }
                )
            }
        }

        // Item 2B: Separated Annual Planned Activities/Objectives & Annual Budget (ALL detailed tasks)
        item(key = "final_report_annual_plan_budget_separation") {
            GibiGubaeAnnualPlanBudgetSeparationCard(analysis = annualPlanBudgetAnalysis)
        }

        // Item 3: PART 2 — የኦዲት አገልግሎት ክፍል ዕቅድ አፈጻጸም (7-Column Table + Extra Tasks + Challenges/Solutions)
        item {
            PortalCard(accentColor = AuditSapphire) {
                ReportSectionHeader(
                    icon = Icons.Filled.Analytics,
                    title = "ክፍል ፪፡ የኦዲት አገልግሎት ክፍል ዕቅድ አፈጻጸም ሪፖርት",
                    subtitle = "የዕቅድ አፈጻጸም ሰንጠረዥ፣ ተጨማሪ ተግባራት፣ ተግዳሮትና መፍትሔ",
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ComplianceEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "አማካይ የክፍሉ ዕቅድ አፈጻጸም",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                            Text(
                                text = "ዋና: ${divMainTasks.size} • ኢንስፔክሽን: ${divInspTasks.size} • ፋይናንስ: ${divFinTasks.size} ተግባራት",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${String.format(Locale.US, "%.1f", metrics.planExecutionPercent)}%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ComplianceEmerald
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "የዕቅድ አፈጻጸም ሰንጠረዥ (ወደ ጎን ይንሸራተቱ →)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(6.dp))

                val hScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .testTag("final_report_plan_table")
                ) {
                    Row {
                        PaperTableHeaderCell("ተ.ቁ", 42.dp)
                        PaperTableHeaderCell("ዕቅድ / ዓቢይ ተግባር", 180.dp)
                        PaperTableHeaderCell("መለኪያ", 84.dp)
                        PaperTableHeaderCell("የዓመቱ ዕቅድ", 72.dp)
                        PaperTableHeaderCell("ክንውን", 66.dp)
                        PaperTableHeaderCell("ክንውን %", 68.dp)
                        PaperTableHeaderCell("ማብራሪያ", 140.dp)
                    }
                    if (strategicTasks.isEmpty()) {
                        Row {
                            PaperTableDataCell("—", 42.dp)
                            PaperTableDataCell("በ3.1 የዕቅድ ተግባራት ሲመዘገቡ እዚህ ይታያሉ", 610.dp, textAlign = TextAlign.Start)
                        }
                    } else {
                        strategicTasks.forEachIndexed { idx, task ->
                            val pct = task.completionRatio * 100.0
                            val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                            Row {
                                PaperTableDataCell("${idx + 1}", 42.dp, backgroundColor = rowBg)
                                PaperTableDataCell(task.titleAmharic, 180.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                                PaperTableDataCell(task.kpiMetric.ifBlank { "በቁጥር" }, 84.dp, backgroundColor = rowBg)
                                PaperTableDataCell(formatPlanNum(task.targetCount), 72.dp, backgroundColor = rowBg)
                                PaperTableDataCell(formatPlanNum(task.totalDone), 66.dp, backgroundColor = rowBg)
                                PaperTableDataCell(
                                    text = "${String.format(Locale.US, "%.0f", pct)}%",
                                    width = 68.dp,
                                    bold = true,
                                    backgroundColor = rowBg,
                                    textColor = if (pct >= 75.0) ComplianceEmerald else if (pct >= 50.0) HeritageGold else AlertCrimson
                                )
                                PaperTableDataCell(task.notes.ifBlank { task.status }, 140.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = additionalActivitiesText,
                    onValueChange = { additionalActivitiesText = it },
                    label = { Text("ተጨማሪ የተሰሩ ተግባራት") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = deptChallengesText,
                    onValueChange = { deptChallengesText = it },
                    label = { Text("ተግዳሮቶች") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = deptSolutionsText,
                    onValueChange = { deptSolutionsText = it },
                    label = { Text("መፍትሔዎች") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Item 4: PART 3 — የጽ/ቤትና የ10ሩ ክፍላት አገልግሎት በኦዲት ምልከታ ሪፖርት
        item {
            PortalCard(accentColor = ComplianceEmerald) {
                ReportSectionHeader(
                    icon = Icons.AutoMirrored.Filled.FactCheck,
                    title = "ክፍል ፫፡ የጽ/ቤትና የ10ሩ ክፍላት ዕቅድ ተፈጻሚነትና ኢንስፔክሽን ሪፖርት",
                    subtitle = "የአሰራር መስፈርቶች፣ የዕቅድ ተፈጻሚነት ከኢንስፔክሽን ፎርሞች፣ የጽ/ቤትና የ10ሩ ክፍላት ጥንካሬና ክፍተት",
                    color = ComplianceEmerald
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "3.1 ሪፖርቱ የተዘጋጀበት መንገድና መስፈርቶች (MK WM Criteria)፡",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MkReportTextDefaults.METHODOLOGY_ITEMS) { method ->
                        val isSelected = selectedMethods.contains(method)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedMethods = if (isSelected) selectedMethods - method else selectedMethods + method
                            },
                            label = { Text(method, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CompactAuditStatTile("ኢንስፔክሽን", "$totalInspections", AuditSapphire, Modifier.weight(1f))
                    CompactAuditStatTile("ወርሃዊ ማጠቃለያ", "${fourFormsAnalysis.monthlySummaryTotal}", HeritageGold, Modifier.weight(1f))
                    CompactAuditStatTile("ኮርስ ኢንስፔክሽን", "${fourFormsAnalysis.courseTotal}", ComplianceEmerald, Modifier.weight(1f))
                    CompactAuditStatTile("ወርሃዊ ዕቅድ", "${fourFormsAnalysis.monthlyPlanTotal}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        FinalReportMetricRow(
                            label = "የስብሰባ ዓይነት",
                            value = "መደበኛ $regularInspections  |  አስቸኳይ $emergencyInspections"
                        )
                        FinalReportMetricRow(
                            label = "ምልዓተ ጉባኤ የተሟላ",
                            value = "$quorumMetCount / $totalInspections (${String.format(Locale.US, "%.0f", fourFormsAnalysis.inspectionQuorumRatePct)}%)"
                        )
                        FinalReportMetricRow(
                            label = "ድምር ከፍተኛ ስጋት",
                            value = "$combinedHighRisks",
                            valueColor = if (combinedHighRisks > 0) AlertCrimson else ComplianceEmerald
                        )
                        FinalReportMetricRow(
                            label = "የ10ሩ ክፍላት አማካይ አፈጻጸም",
                            value = "${String.format(Locale.US, "%.0f", avgDeptExec)}%",
                            valueColor = AuditSapphire
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                PlanVerificationSummaryCard(verification = verification)

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                FourOperationalFormsAnalysisCard(
                    analysis = fourFormsAnalysis,
                    trainingReports = trainingReports,
                    departmentsCount = sortedDepts.size.coerceAtLeast(10)
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                DepartmentAlignmentMatrixTable(relations = allUnitRelations)

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Text(
                    text = "3.4 የጽ/ቤት እና የ10ሩ ክፍላት ዕቅድ፣ ኢንስፔክሽን እና የኦዲት ምልከታ (${allUnitRelations.size} ክፍላት):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ComplianceEmerald
                )
                Text(
                    text = "ጽሕፈት ቤትንና እያንዳንዱን ክፍል በመንካት የዓመቱን ዕቅድ፣ ወርሃዊ የድርጊት ዕቅድ፣ የኢንስፔክሽን ቅጽ መረጃዎችን እና በጥንካሬ/በክፍተት/መፍትሔ ይመልከቱ።",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                allUnitRelations.forEachIndexed { idx, rel ->
                    val dept = rel.department
                    val isSec = ExecutiveOfficeIds.isExecutiveOffice(dept)
                    val unitTitle = if (isSec) "${idx + 1}. ጽሕፈት ቤት (የበላይ አስተዳዳሪ)" else "${idx + 1}. ${dept.amharicName}"
                    val isExpanded = expandedDeptId == dept.id
                    val obs = departmentObservations[dept.id] ?: buildDefaultDepartmentObservation(rel)
                    val alignmentColor = when (rel.alignmentLevel) {
                        PlanAlignmentLevel.ALIGNED -> ComplianceEmerald
                        PlanAlignmentLevel.NEEDS_FOLLOWUP -> HeritageGold
                        PlanAlignmentLevel.CRITICAL_GAP -> AlertCrimson
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            width = if (isExpanded) 1.2.dp else 0.75.dp,
                            color = if (isExpanded) ComplianceEmerald else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("final_report_dept_card_${idx + 1}")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = unitTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        StatusPill(
                                            text = rel.alignmentLevel.labelAmharic,
                                            containerColor = alignmentColor.copy(alpha = 0.16f),
                                            contentColor = alignmentColor
                                        )
                                    }
                                    Text(
                                        text = "አፈጻጸም: ${String.format(Locale.US, "%.0f", rel.effectiveExecutionPercent)}%  |  ወርሃዊ ዕቅድ: ${rel.monthlyPlans.size}  |  ኢንስፔክሽን: ${rel.inspections.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "ወጪ: ${MediaAndExportUtils.formatBirr(rel.actualBudgetUsed)} / ${MediaAndExportUtils.formatBirr(rel.annualPlanBudget)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AuditSapphire,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                IconButton(
                                    onClick = { expandedDeptId = if (isExpanded) null else dept.id },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (isExpanded) "ዝጋ" else "ክፈት"
                                    )
                                }
                            }
                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 8.dp)
                                ) {
                                    DepartmentWorkflowDetailBlock(relation = rel)
                                    OutlinedTextField(
                                        value = obs.strengths,
                                        onValueChange = { departmentObservations[dept.id] = obs.copy(strengths = it) },
                                        label = { Text("በቅኝትና በኦዲት የታዩ መልካም ጉዳዮች (ጥንካሬ)") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = obs.gaps,
                                        onValueChange = { departmentObservations[dept.id] = obs.copy(gaps = it) },
                                        label = { Text("መሻሻል ያለባቸው ክፍተቶች (በክፍተት)") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = obs.solutions,
                                        onValueChange = { departmentObservations[dept.id] = obs.copy(solutions = it) },
                                        label = { Text("መፍትሔ / የማስተካከያ አቅጣጫ") },
                                        minLines = 2,
                                        maxLines = 4,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                if (unlinkedInspections.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    UnlinkedInspectionsSection(unlinkedInspections = unlinkedInspections)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "3.5 ትኩረት የሚሹ ክፍተቶችና ቀጣይ አቅጣጫዎች",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = crossCuttingGapsText,
                    onValueChange = { crossCuttingGapsText = it },
                    label = { Text("በሁሉም ክፍላት ትኩረት የሚሹ ክፍተቶችና ተግዳሮቶች") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = nextDirectionsText,
                    onValueChange = { nextDirectionsText = it },
                    label = { Text("ቀጣይ አቅጣጫዎች") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Item 5: PART 4 — የፋይናንስ፣ በጀት፣ ንብረት እና (ካለ) የጾም ዳቦ ሪፖርት
        item {
            EotcFinalReportFinancialCard(
                settings = settings,
                metrics = metrics,
                financeLedger = financeLedger,
                fixedAssets = fixedAssets,
                balanceSheet = balanceSheet,
                onBalanceSheetChange = { balanceSheet = it },
                relations = allUnitRelations,
                budgetRequests = budgetRequests,
                developmentAssets = developmentAssets,
                showFastingBreadSection = hasBreadData
            )
        }

        // Item 6: PART 5 — የኦዲት አስተያየት፣ ምክረ ሀሳቦች፣ ማረጋገጫ ፊርማና መዝጊያ
        item {
            PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
                ReportSectionHeader(
                    icon = Icons.Filled.VerifiedUser,
                    title = "ክፍል ፭፡ የኦዲት አስተያየት፣ ምክረ ሀሳቦች፣ ማረጋገጫ ፊርማና መዝጊያ",
                    subtitle = "የኦዲት አስተያየት፣ ምክረ ሀሳቦች፣ ፊርማ እና መዝጊያ",
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EotcAuditOpinion.entries.forEach { opinion ->
                        val isSelected = selectedOpinion == opinion
                        val accent = when (opinion) {
                            EotcAuditOpinion.UNQUALIFIED -> ComplianceEmerald
                            EotcAuditOpinion.QUALIFIED -> HeritageGold
                            EotcAuditOpinion.ADVERSE -> AlertCrimson
                        }
                        Surface(
                            onClick = { selectedOpinion = opinion },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                RadioButton(selected = isSelected, onClick = { selectedOpinion = opinion })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = opinion.amharic,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = opinion.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = recommendations,
                    onValueChange = { recommendations = it },
                    label = { Text("የኦዲት ክፍሉ ምክረ ሀሳቦች") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "የማረጋገጫ ፊርማዎች",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = inspectionLeadName,
                    onValueChange = { inspectionLeadName = it },
                    label = { Text("የኢንስፔክሽን (ክዋኔ) ንዑስ ክፍል ተጠሪ ስም") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = financeLeadName,
                    onValueChange = { financeLeadName = it },
                    label = { Text("የፋይናንስ ኦዲት ንዑስ ክፍል ተጠሪ ስም") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = deptHeadName,
                    onValueChange = { deptHeadName = it },
                    label = { Text(settings.leaderTitle) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HeritageGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, HeritageGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = MkReportTextDefaults.CLOSING_BLESSING,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReportSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CompactAuditStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent)
            Text(text = label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
private fun FourOperationalFormsAnalysisCard(
    analysis: FourFormsAuditAnalysis,
    trainingReports: List<TrainingReport>,
    departmentsCount: Int
) {
    val hasTraining = trainingReports.isNotEmpty()
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("final_report_four_forms_analysis")
    ) {
        Text(
            text = if (hasTraining) {
                "3.3 የተተነተነ የኦዲትና ኢንስፔክሽን ቅጾች ማጠቃለያ ትንተና (ከስልጠና ሪፖርት ጋር)"
            } else {
                "3.3 የተተነተነ የ4ቱ የኦዲትና ኢንስፔክሽን ቅጾች ማጠቃለያ ትንተና"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AuditSapphire
        )
        Text(
            text = if (hasTraining) {
                "የስብሰባ ኢንስፔክሽን ቅጽ፣ ወርሃዊ ማጠቃለያ ሪፖርት፣ የኮርስ ኢንስፔክሽን፣ ወርሃዊ ዕቅድ እና የስልጠና ሪፖርት ትንተና ተካቷል።"
            } else {
                "የስብሰባ ኢንስፔክሽን ቅጽ፣ ወርሃዊ ማጠቃለያ ሪፖርት፣ የኮርስ ኢንስፔክሽን እና ወርሃዊ ዕቅድ ትንተና በራስ-ሰር ተካቷል።"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 1. Inspection Form Analysis
        StructuredFormSummaryCard(
            title = "1. የስብሰባ ኢንስፔክሽን ቅጽ ትንተና (${analysis.inspectionTotal})",
            accent = AuditSapphire,
            metrics = listOf(
                "ዓይነት" to "መደበኛ ${analysis.inspectionRegular}  |  አስቸኳይ ${analysis.inspectionEmergency}",
                "ምልዓተ ጉባኤ" to "${analysis.inspectionQuorumMet}/${analysis.inspectionTotal} (${String.format(Locale.US, "%.1f", analysis.inspectionQuorumRatePct)}%)",
                "አማካይ ተሳትፎ" to "${String.format(Locale.US, "%.1f", analysis.inspectionAvgAttendancePct)}%",
                "ስጋት (ከፍ / መካ / ዝቅ)" to "${analysis.inspectionHighRisk} / ${analysis.inspectionMediumRisk} / ${analysis.inspectionLowRisk}",
                "የተፈቱ ቅጾች" to "${analysis.inspectionResolved}/${analysis.inspectionTotal} (${String.format(Locale.US, "%.0f", analysis.inspectionResolutionRatePct)}%)",
                "ምዘና (ጥሩ / ማሻሻያ / አጥጋቢ ያልሆነ)" to "${analysis.inspectionSatisfactory} / ${analysis.inspectionNeedsImprovement} / ${analysis.inspectionUnsatisfactory}"
            )
        )

        // 2. Monthly Audit Summary Analysis (ወርሃዊ ማጠቃለያ ሪፖርት)
        StructuredFormSummaryCard(
            title = "2. ወርሃዊ ማጠቃለያ ሪፖርት ትንተና (${analysis.monthlySummaryTotal})",
            accent = HeritageGold,
            metrics = listOf(
                "የተሸፈኑ ወራት" to analysis.monthlySummaryMonths.joinToString("፣ ").ifBlank { "ገና አልተመዘገበም" },
                "በአማካይ የታዩ ክፍላት" to String.format(Locale.US, "%.1f", analysis.monthlySummaryAvgDeptsAudited),
                "ድምር ስጋት (ከፍ / መካ / ዝቅ)" to "${analysis.monthlySummaryHighRiskTotal} / ${analysis.monthlySummaryMediumRiskTotal} / ${analysis.monthlySummaryLowRiskTotal}",
                "የማዕከል ምዘና" to "በጣም ጥሩ ${analysis.monthlySummarySatisfactory}  |  ማሻሻያ ${analysis.monthlySummaryNeedsImprovement}  |  አጥጋቢ ያልሆነ ${analysis.monthlySummaryUnsatisfactory}"
            ),
            highlights = analysis.monthlySummaryHighlights.take(3)
        )

        // 3. Course Inspection Analysis (የኮርስ ኢንስፔክሽን)
        StructuredFormSummaryCard(
            title = "3. የኮርስ ኢንስፔክሽን ትንተና (${analysis.courseTotal})",
            accent = ComplianceEmerald,
            metrics = listOf(
                "ጠቅላላ ተማሪዎች" to "${analysis.courseTotalStudents} (ወንድ ${analysis.courseMaleStudents} / ሴት ${analysis.courseFemaleStudents})",
                "የሴቶች ድርሻ" to "${String.format(Locale.US, "%.1f", analysis.courseFemaleRatioPct)}%",
                "የተፈተሹ ኮርሶች እና ባቾች" to "${analysis.courseUniqueTitles.size} ኮርስ (${analysis.courseUniqueBatches.joinToString("፣ ").ifBlank { "—" }})",
                "ስጋት (ከፍ / መካ / ዝቅ)" to "${analysis.courseHighRisk} / ${analysis.courseMediumRisk} / ${analysis.courseLowRisk}"
            ),
            highlights = buildList {
                analysis.courseKeyFindings.take(3).forEach { add("ግኝት፡ $it") }
                analysis.courseRecommendations.take(2).forEach { add("ምክረ ሀሳብ፡ $it") }
            }
        )

        // 4. Monthly Action Plan Analysis (ወርሃዊ ዕቅድ)
        StructuredFormSummaryCard(
            title = "4. ወርሃዊ ዕቅድ ትንተና (${analysis.monthlyPlanTotal})",
            accent = MaterialTheme.colorScheme.primary,
            metrics = listOf(
                "የተሸፈኑ ክፍላት" to "${analysis.monthlyPlanDeptsCovered} / $departmentsCount",
                "ወራት" to analysis.monthlyPlanMonths.joinToString("፣ ").ifBlank { "—" },
                "አማካይ የክንውን መጠን" to "${String.format(Locale.US, "%.1f", analysis.monthlyPlanAvgProgressPct)}%",
                "ጠቅላላ የታቀደ በጀት" to MediaAndExportUtils.formatBirr(analysis.monthlyPlanTotalBudget),
                "ሁኔታ" to "ያለቀ ${analysis.monthlyPlanCompleted}  |  የተገመገመ ${analysis.monthlyPlanReviewed}  |  የቀረበ ${analysis.monthlyPlanSubmitted}  |  ረቂቅ ${analysis.monthlyPlanDraft}"
            ),
            highlights = analysis.monthlyPlanAuditDirections.take(2).map { "የኦዲት አቅጣጫ፡ $it" }
        )

        // 5. CONDITIONAL Training Reports Analysis (ONLY shown when forms exist!)
        if (hasTraining) {
            val tr = analyzeTrainingReports(trainingReports)
            StructuredFormSummaryCard(
                title = "5. የስልጠና ሪፖርት ትንተና (${tr.totalReports})",
                accent = HeritageGold,
                metrics = listOf(
                    "ጠቅላላ ተሳታፊዎች" to "${tr.totalParticipants} (ወንድ ${tr.maleParticipants} / ሴት ${tr.femaleParticipants})",
                    "አዘጋጅ ክፍላት" to tr.organizerDepartments.joinToString("፣ ").ifBlank { "—" },
                    "የኦዲት ደረጃ" to "በጣም ጥሩ ${tr.excellentCount}  |  ጥሩ ${tr.goodCount}  |  ማሻሻያ ${tr.needsImprovementCount}"
                ),
                highlights = buildList {
                    tr.strengths.take(2).forEach { add("✓ ጥንካሬ፡ $it") }
                    tr.gaps.take(2).forEach { add("ክፍተት፡ $it") }
                    tr.recommendations.take(2).forEach { add("ምክረ ሀሳብ፡ $it") }
                }
            )
        }
    }
}

@Composable
private fun FinalReportMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PlanVerificationSummaryCard(
    verification: PlanVsInspectionVerification
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AuditSapphire.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("final_report_plan_verification_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "3.2 የዕቅዶች ተፈጻሚነት ከኢንስፔክሽን ፎርሞች በመነሳት",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AuditSapphire
            )

            // Verdict callout
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, AuditSapphire.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = verification.overallVerificationVerdict,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // Coverage & Alignment mini KPI tiles
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                CompactAuditStatTile(
                    label = "ዓመታዊ ሰነድ",
                    value = "${verification.unitsWithAnnualPlan}/${verification.totalUnits}",
                    accent = AuditSapphire,
                    modifier = Modifier.weight(1f)
                )
                CompactAuditStatTile(
                    label = "ወርሃዊ ዕቅድ",
                    value = "${verification.unitsWithMonthlyPlan}/${verification.totalUnits}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                CompactAuditStatTile(
                    label = "ኢንስፔክሽን",
                    value = "${verification.unitsInspected}/${verification.totalUnits}",
                    accent = ComplianceEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                CompactAuditStatTile(
                    label = "የተጣጣሙ",
                    value = "${verification.alignedCount}",
                    accent = ComplianceEmerald,
                    modifier = Modifier.weight(1f)
                )
                CompactAuditStatTile(
                    label = "ክትትል የሚሹ",
                    value = "${verification.followupCount}",
                    accent = HeritageGold,
                    modifier = Modifier.weight(1f)
                )
                CompactAuditStatTile(
                    label = "ጉልህ ክፍተት",
                    value = "${verification.criticalGapCount}",
                    accent = AlertCrimson,
                    modifier = Modifier.weight(1f)
                )
            }

            // Course execution note
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = HeritageGold.copy(alpha = 0.08f),
                border = BorderStroke(0.75.dp, HeritageGold.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = verification.courseExecutionNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            // Clean per-unit verification cards (instead of dense bullet prose wall)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                verification.unitVerifications.forEachIndexed { idx, item ->
                    val statusColor = when (item.alignmentLevel) {
                        PlanAlignmentLevel.ALIGNED -> ComplianceEmerald
                        PlanAlignmentLevel.NEEDS_FOLLOWUP -> HeritageGold
                        PlanAlignmentLevel.CRITICAL_GAP -> AlertCrimson
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.32f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${idx + 1}. ${item.unitLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                StatusPill(
                                    text = item.alignmentLevel.labelAmharic,
                                    containerColor = statusColor.copy(alpha = 0.14f),
                                    contentColor = statusColor
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            FinalReportMetricRow(
                                label = "ዓመታዊ ሰነድ",
                                value = "${item.annualDocsCount} ሰነድ"
                            )
                            FinalReportMetricRow(
                                label = "ወርሃዊ ዕቅድ",
                                value = "${item.monthlyPlansCount} (${String.format(Locale.US, "%.0f", item.executionPercent)}%)"
                            )
                            FinalReportMetricRow(
                                label = "ኢንስፔክሽን",
                                value = item.inspectionSummary,
                                valueColor = if (item.inspectionsCount > 0) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StructuredFormSummaryCard(
    title: String,
    accent: Color,
    metrics: List<Pair<String, String>>,
    highlights: List<String> = emptyList()
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            metrics.forEachIndexed { idx, (label, value) ->
                FinalReportMetricRow(label = label, value = value)
                if (idx < metrics.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }
            }
            if (highlights.isNotEmpty()) {
                HorizontalDivider(color = accent.copy(alpha = 0.25f))
                highlights.forEach { hl ->
                    Text(
                        text = "• $hl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyzedFormSummaryBlock(
    title: String,
    accent: Color,
    lines: List<String>
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun GibiGubaeAnnualPlanBudgetSeparationCard(
    analysis: GibiGubaeAnnualPlanBudgetAnalysis
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Activities Only, 1 = Budget Only

    PortalCard(accentColor = HeritageGold) {
        ReportSectionHeader(
            icon = Icons.Filled.FolderOpen,
            title = "ክፍል ፩.፪፡ ግቢ ጉባኤው በ${analysis.fiscalYear} ሊሠራ ያቀዳቸው ተግባራት / ዓላማዎች እና በጀት",
            subtitle = "ከ10ሩ ክፍላት የተገኙ እና የተተነተኑ \"የዓመቱ ተግባርና በጀት ሰነድ\" ፋይሎች — ተግባራት እና በጀት ለየብቻ",
            color = HeritageGold
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AuditSapphire.copy(alpha = 0.1f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("ሰነድ ያስገቡ ክፍላት", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${analysis.departmentsWithDocsCount} / ${analysis.totalTenDepartmentsCount}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ComplianceEmerald.copy(alpha = 0.1f),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("የተለዩ ተግባራት", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${analysis.totalActivitiesCount}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = HeritageGold.copy(alpha = 0.14f),
                modifier = Modifier.weight(1.3f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("የ10ሩ ክፍላት በጀት", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        MediaAndExportUtils.formatBirr(analysis.totalTenDeptsBudgetBirr),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = selectedMode == 0,
                onClick = { selectedMode = 0 },
                label = { Text("ሀ) ተግባራት እና ዓላማዎች (ለብቻ)") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = selectedMode == 1,
                onClick = { selectedMode = 1 },
                label = { Text("ለ) የዓመቱ በጀት (ለብቻ)") },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedMode == 0) {
            // SEPARATED PART A: PLANNED ACTIVITIES & OBJECTIVES ONLY (ALL detailed tasks, zero truncation)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                analysis.executiveOfficeBreakdown?.let { sec ->
                    AnalyzedFormSummaryBlock(
                        title = "ጽሕፈት ቤት — የበላይ አስተዳዳሪ (${sec.plannedActivities.size} ተግባራት • ${sec.documentsCount} ሰነድ)",
                        accent = HeritageGold,
                        lines = if (sec.plannedActivities.isEmpty()) {
                            listOf("የጽሕፈት ቤት ዓመታዊ ተግባር ገና አልገባም።")
                        } else {
                            sec.plannedActivities.mapIndexed { aIdx, act -> "${aIdx + 1}. $act" }
                        }
                    )
                }
                analysis.tenDeptBreakdowns.forEachIndexed { idx, b ->
                    AnalyzedFormSummaryBlock(
                        title = "${idx + 1}. ${b.departmentName} (${b.plannedActivities.size} ተግባራት • ${b.documentsCount} ሰነድ)",
                        accent = if (b.plannedActivities.isNotEmpty()) ComplianceEmerald else MaterialTheme.colorScheme.outline,
                        lines = if (b.plannedActivities.isEmpty()) {
                            listOf("ከ\"የዓመቱ ተግባርና በጀት ሰነድ\" የተለየ ተግባር ገና አልገባም።")
                        } else {
                            b.plannedActivities.mapIndexed { aIdx, act -> "${aIdx + 1}. $act" }
                        }
                    )
                }
            }
        } else {
            // SEPARATED PART B: ANNUAL BUDGET ONLY (ALL detailed budget lines)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                analysis.executiveOfficeBreakdown?.let { sec ->
                    AnalyzedFormSummaryBlock(
                        title = "ጽሕፈት ቤት (የበላይ አስተዳዳሪ) — ${MediaAndExportUtils.formatBirr(sec.totalPlannedBudgetBirr)}",
                        accent = AuditSapphire,
                        lines = buildList {
                            add("የጽሕፈት ቤት የታቀደ በጀት፡ ${MediaAndExportUtils.formatBirr(sec.totalPlannedBudgetBirr)} • ጠቅላላ ድምር (ከ10ሩ ክፍላት ጋር)፡ ${MediaAndExportUtils.formatBirr(analysis.totalIncludingSecretariatBirr)}")
                            sec.budgetLines.forEach { add("• $it") }
                        }
                    )
                }
                analysis.tenDeptBreakdowns.forEachIndexed { idx, b ->
                    AnalyzedFormSummaryBlock(
                        title = "${idx + 1}. ${b.departmentName} — ${MediaAndExportUtils.formatBirr(b.totalPlannedBudgetBirr)}",
                        accent = if (b.totalPlannedBudgetBirr > 0.0) HeritageGold else MaterialTheme.colorScheme.outline,
                        lines = buildList {
                            add("የተተነተኑ ሰነዶች፡ ${b.documentsCount} • የታቀደ ዓመታዊ በጀት፡ ${MediaAndExportUtils.formatBirr(b.totalPlannedBudgetBirr)}")
                            if (b.budgetLines.isEmpty()) {
                                add("የበጀት ዝርዝር መስመሮች ከሰነዱ ገና አልተለዩም።")
                            } else {
                                b.budgetLines.forEach { add("• $it") }
                            }
                        }
                    )
                }
            }
        }
    }
}


package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.quarterly.QuarterlyReportFormData
import com.example.data.quarterly.buildQuarterlyFormCsvRows
import com.example.data.quarterly.buildQuarterlyFormPdfSections
import com.example.ui.theme.*
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils

@Composable
fun QuarterlyAuditReportTab(
    settings: SystemSettings,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    annualDocuments: List<DepartmentAnnualDocument>,
    budgetRequests: List<BudgetRequest>,
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport>,
    courseInspectionReports: List<CourseInspectionReport>,
    trainingReports: List<TrainingReport> = emptyList(),
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    developmentAssets: List<DevelopmentAsset>,
    breadDailyReports: List<BreadDailyReport>,
    breadMerchantLogs: List<BreadMerchantLog>,
    teamRosters: List<TeamRosterMember>,
    broadcasts: List<BroadcastNotice>,
    spiritualTeachings: List<SpiritualTeaching>
) {
    val context = LocalContext.current
    var selectedQuarter by remember {
        mutableStateOf(
            AuditQuarter.entries.firstOrNull { it.code == EthiopianCalendarUtils.currentQuarterCode() }
                ?: AuditQuarter.Q1
        )
    }
    var exportStatus by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf(0) } // 0 = Official PDF Form, 1 = Automated Analysis
    var activeOfficialForm by remember { mutableStateOf<QuarterlyReportFormData?>(null) }

    val analysis = remember(
        selectedQuarter,
        settings,
        departments,
        strategicTasks,
        monthlyPlans,
        annualDocuments,
        budgetRequests,
        inspectionReports,
        monthlyAuditSummaries,
        courseInspectionReports,
        trainingReports,
        financeLedger,
        fixedAssets,
        developmentAssets,
        breadDailyReports,
        breadMerchantLogs,
        teamRosters,
        broadcasts,
        spiritualTeachings
    ) {
        analyzeQuarterlyAudit(
            quarter = selectedQuarter,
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

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Official Header + Q1–Q4 Switcher + Unified PDF / Word / Excel Export
        item(key = "quarterly_header_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, LightPrimaryGreen.copy(alpha = 0.45f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = LightPrimaryGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.Analytics,
                                    contentDescription = "የሩብ ዓመት ሪፖርት",
                                    tint = LightPrimaryGreen,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "የኦዲት ክፍል ተደጋጋሚ የ3 ወር (Q1–Q4) ሪፖርት",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${selectedQuarter.amharicTitle} • ${selectedQuarter.monthsLabel} (${settings.fiscalYear})",
                                style = MaterialTheme.typography.bodySmall,
                                color = LightPrimaryGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = if (viewMode == 0) {
                            "በይፋዊው የ3.4 ቅጽ መሠረት የሚሞላ እና በPDF፣ Word ወይም Excel የሚወጣ የሩብ ዓመት ሪፖርት።"
                        } else {
                            "በተመረጠው 3 ወር ውስጥ የክፍሉን አጠቃላይ ተግባራት ከክዋኔ ኦዲት እስከ ፋይናንስ፣ በጀት፣ ንብረት እና ልማት የሚተነትን ሪፖርት።"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Q1 - Q4 Segmented Selector Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AuditQuarter.entries.forEach { q ->
                            val selected = q == selectedQuarter
                            Surface(
                                color = if (selected) LightPrimaryGreen else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedQuarter = q
                                        exportStatus = ""
                                    }
                                    .testTag("quarter_tab_${q.code}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = q.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = q.monthsAmharic.first(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Unified Export Row: exports the active mode (Official 3.4 Form OR Automated Analysis)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val formSnapshot = activeOfficialForm?.takeIf { it.quarterCode == selectedQuarter.code }
                                val res = if (viewMode == 0 && formSnapshot != null) {
                                    MediaAndExportUtils.exportTextSectionsAsPdf(
                                        context = context,
                                        fileName = "WKU_Audit_Official_${selectedQuarter.code}_${formSnapshot.fiscalYear}.pdf",
                                        reportTitle = "የ${formSnapshot.mainDepartment} ${selectedQuarter.amharicTitle} ሪፖርት (${formSnapshot.fiscalYear})",
                                        fiscalYear = formSnapshot.fiscalYear,
                                        leaderTitle = formSnapshot.mainDepartment,
                                        leaderName = formSnapshot.centerLabel,
                                        sections = buildQuarterlyFormPdfSections(formSnapshot)
                                    )
                                } else {
                                    val sections = buildQuarterlyAuditPdfSections(analysis)
                                    val quarterAttachments = collectQuarterlyExportAttachments(
                                        quarter = selectedQuarter,
                                        analysis = analysis,
                                        annualDocuments = annualDocuments,
                                        budgetRequests = budgetRequests,
                                        financeLedger = financeLedger,
                                        breadDailyReports = breadDailyReports
                                    )
                                    MediaAndExportUtils.exportTextSectionsAsPdf(
                                        context = context,
                                        fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.pdf",
                                        reportTitle = "የኦዲት ክፍል የ${selectedQuarter.amharicTitle} የተቀናጀ ሪፖርት",
                                        fiscalYear = settings.fiscalYear,
                                        leaderTitle = settings.leaderTitle,
                                        leaderName = settings.leaderNamePlaceholder,
                                        sections = sections,
                                        attachments = quarterAttachments
                                    )
                                }
                                exportStatus = if (res.isSuccess) {
                                    if (viewMode == 0) "የ${selectedQuarter.shortLabel} ይፋዊ ቅጽ PDF ተዘጋጅቷል።"
                                    else "የ${selectedQuarter.shortLabel} ትንተና PDF ሪፖርት ተዘጋጅቷል።"
                                } else "PDF መላክ አልተቻለም።"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quarterly_export_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val formSnapshot = activeOfficialForm?.takeIf { it.quarterCode == selectedQuarter.code }
                                val res = if (viewMode == 0 && formSnapshot != null) {
                                    MediaAndExportUtils.exportTextSectionsAsDocx(
                                        context = context,
                                        fileName = "WKU_Audit_Official_${selectedQuarter.code}_${formSnapshot.fiscalYear}.docx",
                                        reportTitle = "የ${formSnapshot.mainDepartment} ${selectedQuarter.amharicTitle} ሪፖርት (${formSnapshot.fiscalYear})",
                                        fiscalYear = formSnapshot.fiscalYear,
                                        leaderTitle = formSnapshot.mainDepartment,
                                        leaderName = formSnapshot.centerLabel,
                                        sections = buildQuarterlyFormPdfSections(formSnapshot)
                                    )
                                } else {
                                    val sections = buildQuarterlyAuditPdfSections(analysis)
                                    val quarterAttachments = collectQuarterlyExportAttachments(
                                        quarter = selectedQuarter,
                                        analysis = analysis,
                                        annualDocuments = annualDocuments,
                                        budgetRequests = budgetRequests,
                                        financeLedger = financeLedger,
                                        breadDailyReports = breadDailyReports
                                    )
                                    MediaAndExportUtils.exportTextSectionsAsDocx(
                                        context = context,
                                        fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.docx",
                                        reportTitle = "የኦዲት ክፍል የ${selectedQuarter.amharicTitle} የተቀናጀ ሪፖርት",
                                        fiscalYear = settings.fiscalYear,
                                        leaderTitle = settings.leaderTitle,
                                        leaderName = settings.leaderNamePlaceholder,
                                        sections = sections,
                                        attachments = quarterAttachments
                                    )
                                }
                                exportStatus = if (res.isSuccess) {
                                    if (viewMode == 0) "የ${selectedQuarter.shortLabel} ይፋዊ ቅጽ Word (.docx) ተዘጋጅቷል።"
                                    else "የ${selectedQuarter.shortLabel} ትንተና Word (.docx) ተዘጋጅቷል።"
                                } else "Word መላክ አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quarterly_export_word_btn")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Word", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val formSnapshot = activeOfficialForm?.takeIf { it.quarterCode == selectedQuarter.code }
                                val res = if (viewMode == 0 && formSnapshot != null) {
                                    val (headers, rows) = buildQuarterlyFormCsvRows(formSnapshot)
                                    MediaAndExportUtils.exportCsvAndShare(
                                        context = context,
                                        fileName = "WKU_Audit_Official_${selectedQuarter.code}_${formSnapshot.fiscalYear}.csv",
                                        headers = headers,
                                        rows = rows,
                                        shareTitle = "የ${formSnapshot.mainDepartment} ${selectedQuarter.shortLabel} ይፋዊ ቅጽ (Excel/CSV)",
                                        reportTitle = "የ${formSnapshot.mainDepartment} ${selectedQuarter.amharicTitle} ሪፖርት",
                                        fiscalYear = formSnapshot.fiscalYear
                                    )
                                } else {
                                    val (headers, rows) = buildAnalysisCsvPayload(selectedQuarter, analysis)
                                    MediaAndExportUtils.exportCsvAndShare(
                                        context = context,
                                        fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.csv",
                                        headers = headers,
                                        rows = rows,
                                        shareTitle = "የኦዲት ክፍል ${selectedQuarter.shortLabel} ሪፖርት (Excel/CSV)",
                                        reportTitle = "የኦዲት ክፍል ${selectedQuarter.amharicTitle} ሪፖርት",
                                        fiscalYear = settings.fiscalYear
                                    )
                                }
                                exportStatus = if (res.isSuccess) {
                                    if (viewMode == 0) "የ${selectedQuarter.shortLabel} ይፋዊ ቅጽ Excel/CSV ተዘጋጅቷል።"
                                    else "የ${selectedQuarter.shortLabel} ትንተና Excel/CSV ተዘጋጅቷል።"
                                } else "CSV መላክ አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quarterly_export_excel_btn")
                        ) {
                            Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel", maxLines = 1)
                        }
                    }

                    if (exportStatus.isNotBlank()) {
                        Text(
                            text = exportStatus,
                            style = MaterialTheme.typography.labelMedium,
                            color = LightPrimaryGreen,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Mode switcher: strict official PDF form (default) vs. live automated system analysis
        item(key = "quarterly_mode_switcher") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = viewMode == 0,
                    onClick = {
                        viewMode = 0
                        exportStatus = ""
                    },
                    label = { Text("ይፋዊ ቅጽ (PDF)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quarterly_mode_official_pdf")
                )
                FilterChip(
                    selected = viewMode == 1,
                    onClick = {
                        viewMode = 1
                        exportStatus = ""
                    },
                    label = { Text("ራስ-ሰር ትንተና", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quarterly_mode_auto_analysis")
                )
            }
        }

        if (viewMode == 0) {
            item(key = "official_quarterly_pdf_form") {
                OfficialQuarterlyReportFormPanel(
                    quarter = selectedQuarter,
                    fiscalYear = settings.fiscalYear,
                    analysis = analysis,
                    strategicTasks = strategicTasks,
                    onFormChanged = { activeOfficialForm = it }
                )
            }
        } else {
            item(key = "quarterly_trend_verdict") {
                QuarterlyTrendVerdictCard(
                    selectedQuarter = selectedQuarter,
                    analysis = analysis,
                    onSelectQuarter = { selectedQuarter = it }
                )
            }
            item(key = "quarterly_annual_plan_section") {
                QuarterlyAnnualPlanCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
            item(key = "quarterly_monthly_plans_section") {
                QuarterlyMonthlyPlansCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
            item(key = "quarterly_operational_section") {
                QuarterlyOperationalAuditCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
            item(key = "quarterly_finance_section") {
                QuarterlyFinanceAuditCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
            item(key = "quarterly_bread_and_team_section") {
                QuarterlyBreadAndTeamCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
            item(key = "quarterly_findings_section") {
                QuarterlyFindingsCard(selectedQuarter = selectedQuarter, analysis = analysis)
            }
        }
    }
}

private fun buildAnalysisCsvPayload(
    selectedQuarter: AuditQuarter,
    analysis: QuarterlyAuditAnalysis
): Pair<List<String>, List<List<String>>> {
    val headers = listOf("ዘርፍ / ክፍል", "የ${selectedQuarter.shortLabel} ሥራ / መጠን", "ሁኔታ", "ማብራሪያ")
    val qStatusLabel = when (analysis.overallVerdictLevel) {
        "good" -> "አጥጋቢ"
        "medium" -> "መካከለኛ"
        else -> "ትኩረት የሚሻ"
    }
    val rows = buildList {
        add(listOf("አጠቃላይ የሩብ ዓመት ግምገማ", selectedQuarter.shortLabel, qStatusLabel, analysis.overallVerdictAmharic))
        add(listOf("ዓመታዊ ድርጊት ዕቅድ", "${analysis.quarterTaskDetails.size} በ${selectedQuarter.shortLabel} የተሠሩ", "${analysis.divisionScores.sumOf { it.completedCount }}/${analysis.totalStrategicTasks} ተጠናቅቀዋል", "ዓመታዊ ሰነዶች ${analysis.tenDeptsAnnualPlanBudget.departmentsWithDocsCount}/10"))
        analysis.quarterTaskDetails.forEach { t ->
            add(
                listOf(
                    "[${t.taskCode}] ${t.titleAmharic}",
                    t.kpiMetric.ifBlank { "መደበኛ" },
                    planStatusLabelAmharic(t.status),
                    "${t.divisionTitle}${if (t.notes.isNotBlank()) " • ${t.notes}" else ""}"
                )
            )
        }
        add(listOf("ወርሐዊ ድርጊት ዕቅድ", "${analysis.monthlyPlansInQuarter.size} ዕቅዶች", "የተገመገሙ/ያለቁ ${analysis.monthlyCompletedOrReviewed}", "የታቀደ በጀት ${MediaAndExportUtils.formatBirr(analysis.monthlyPlannedBudgetTotal)}"))
        add(listOf("የስብሰባ ኢንስፔክሽን", "${analysis.inspectionsInQuarter.size} (${analysis.totalInspectionsYtd} ጠቅላላ)", "ከፍተኛ ስጋት ${analysis.inspectionHighRisk}", "ምልዓተ ጉባኤ ${analysis.inspectionQuorumMetCount}"))
        add(listOf("ወርሐዊ ማጠቃለያ ሪፖርት", "${analysis.summariesInQuarter.size} (${analysis.totalSummariesYtd} ጠቅላላ)", selectedQuarter.monthsLabel, "የተጠቃለለ ኦዲት"))
        add(listOf("የኮርስ ኢንስፔክሽን", "${analysis.courseReportsInQuarter.size} (${analysis.totalCourseReportsYtd} ጠቅላላ)", "${analysis.courseStudentsTotal} ተማሪዎች", "ወንድ ${analysis.courseMaleStudents} • ሴት ${analysis.courseFemaleStudents}"))
        if (analysis.trainingsInQuarter.isNotEmpty()) {
            val totalTrainees = analysis.trainingMaleTotal + analysis.trainingFemaleTotal
            add(listOf("የስልጠና ሪፖርት", "${analysis.trainingsInQuarter.size} ስልጠናዎች (YTD ${analysis.totalTrainingsYtd})", "$totalTrainees ተሳታፊዎች", "ወንድ ${analysis.trainingMaleTotal} • ሴት ${analysis.trainingFemaleTotal}"))
        }
        add(listOf("ፋይናንስ ገቢ/ወጪ (${selectedQuarter.shortLabel})", "ገቢ ${MediaAndExportUtils.formatBirr(analysis.quarterIncome)}", "ወጪ ${MediaAndExportUtils.formatBirr(analysis.quarterExpense)}", "ቀሪ ${MediaAndExportUtils.formatBirr(analysis.quarterNetBalance)} • የጸደቀ በጀት ${MediaAndExportUtils.formatBirr(analysis.gaApprovedBudget)} • ያልተወራረደ ${analysis.quarterUnsettledExpenseCount} • ከዕቅድ ውጭ ${analysis.quarterUnplannedExpenseCount}"))
        analysis.quarterIncomeByCategory.forEach { (cat, amt) ->
            add(listOf("የ${selectedQuarter.shortLabel} ገቢ ዝርዝር", cat, MediaAndExportUtils.formatBirr(amt), "የሩብ ዓመቱ ገቢ"))
        }
        analysis.quarterExpenseByCategory.forEach { (cat, amt) ->
            add(listOf("የ${selectedQuarter.shortLabel} ወጪ ዝርዝር", cat, MediaAndExportUtils.formatBirr(amt), "የሩብ ዓመቱ ወጪ"))
        }
        if (analysis.hasBreadActivityInQuarter) {
            add(listOf("የጾም ዳቦ ልማት", "${analysis.breadTotalIssued} ዳቦ", MediaAndExportUtils.formatBirr(analysis.breadRevenueBirr), "ባንክ ${MediaAndExportUtils.formatBirr(analysis.breadDepositedBirr)} • ዱቤ ${MediaAndExportUtils.formatBirr(analysis.breadUnpaidDubeBirr)}"))
        }
        analysis.departmentCoverages.forEach { d ->
            val dStatus = if (d.monthlyPlansInQuarter > 0) "ቀርቧል (${d.monthlyPlansInQuarter})" else "አልገባም"
            add(listOf(d.deptName, "${d.monthlyPlansInQuarter} ወርሐዊ ዕቅድ", dStatus, "በጀት ${MediaAndExportUtils.formatBirr(d.allocatedBudget)} • ዓመታዊ ሰነድ ${d.annualDocsCount}"))
        }
    }
    return headers to rows
}

@Composable
private fun QuarterlyTrendVerdictCard(
    selectedQuarter: AuditQuarter,
    analysis: QuarterlyAuditAnalysis,
    onSelectQuarter: (AuditQuarter) -> Unit
) {
    val verdictColor = when (analysis.overallVerdictLevel) {
        "good" -> LightPrimaryGreen
        "medium" -> HeritageGoldDark
        else -> AlertCrimson
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ተደጋጋሚ የሩብ ዓመት ንጽጽር (Q1 – Q4)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val verdictShort = when (analysis.overallVerdictLevel) {
                    "good" -> "አጥጋቢ"
                    "medium" -> "መካከለኛ"
                    else -> "ትኩረት የሚሻ"
                }
                Surface(
                    color = verdictColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${selectedQuarter.shortLabel} • $verdictShort",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = verdictColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                analysis.trendPoints.forEach { pt ->
                    val isCurrent = pt.quarter == selectedQuarter
                    val barColor = if (isCurrent) LightPrimaryGreen else HeritageGoldDark.copy(alpha = 0.7f)
                    Surface(
                        color = if (isCurrent) LightPrimaryGreen.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        border = if (isCurrent) BorderStroke(1.dp, LightPrimaryGreen) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onSelectQuarter(pt.quarter) }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Text(
                                text = pt.quarter.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) LightPrimaryGreen else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${pt.activePlanTasksCount} ሥራ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                            Text(
                                text = "ዕቅድ ${pt.monthlyPlansCount} • ኢን ${pt.inspectionsCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Surface(
                color = verdictColor.copy(alpha = 0.09f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "የ${selectedQuarter.shortLabel} ኦዲት ውሳኔ፡ ${analysis.overallVerdictAmharic}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = verdictColor,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun QuarterlyAnnualPlanCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    val totalCompletedTasks = analysis.divisionScores.sumOf { it.completedCount }
    val totalInProgressTasks = analysis.divisionScores.sumOf { it.inProgressCount }
    QuarterlySectionCard(
        title = "1. ዓመታዊ የድርጊት ዕቅድ ትንተና (Annual Action Plan)",
        subtitle = "በ${selectedQuarter.shortLabel} የተከናወኑ፡ ${analysis.quarterTaskDetails.size} • የተጠናቀቁ፡ $totalCompletedTasks / ${analysis.totalStrategicTasks} • በሂደት ላይ፡ $totalInProgressTasks",
        accentColor = LightPrimaryGreen
    ) {
        QuarterlySubPanel(title = "የ10ሩ ክፍላት ዓመታዊ ሰነድ ሽፋን", accentColor = LightPrimaryGreen) {
            QuarterlyMetricRow(
                label = "ሰነድ ያስገቡ ክፍላት",
                value = "${analysis.tenDeptsAnnualPlanBudget.departmentsWithDocsCount} / 10 ክፍላት",
                valueColor = LightPrimaryGreen
            )
            QuarterlyMetricRow(label = "ጠቅላላ የተጫኑ ሰነዶች", value = "${analysis.annualDocsCount}")
        }
        if (analysis.divisionScores.isEmpty()) {
            Text(
                text = "ዓመታዊ የድርጊት ዕቅድ ተግባራት ገና አልተመዘገቡም።",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            analysis.divisionScores.forEach { div ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(div.divisionTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${div.completedCount}/${div.taskCount} ተጠናቅቀዋል", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = LightPrimaryGreen)
                    }
                    QuarterlyMetricRow("በ${selectedQuarter.shortLabel} የተሠሩ ተግባራት", "${div.quarterActiveCount} / ${div.taskCount}")
                    QuarterlyMetricRow("በሂደት ላይ ያሉ", "${div.inProgressCount} ተግባራት")
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "በ${selectedQuarter.amharicTitle} ብቻ የተከናወኑ የዓመቱ ዕቅድ ሥራዎች",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = LightPrimaryGreen,
                modifier = Modifier.weight(1f)
            )
            Surface(color = LightPrimaryGreen.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = "${analysis.quarterTaskDetails.size} ተግባራት",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = LightPrimaryGreen,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (analysis.quarterTaskDetails.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "በ${selectedQuarter.shortLabel} (${selectedQuarter.monthsLabel}) ውስጥ ብቻ የተመዘገበ የዓመቱ ዕቅድ ክንውን ገና የለም (የሌሎች ሩብ ዓመታት ሥራዎች እዚህ አይካተቱም)።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            analysis.quarterTaskDetails.forEach { task ->
                Surface(
                    color = LightPrimaryGreen.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.8.dp, LightPrimaryGreen.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "[${task.taskCode}] ${task.titleAmharic}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = planStatusLabelAmharic(task.status),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LightPrimaryGreen
                            )
                        }
                        Text(
                            text = "${task.divisionTitle} • መለኪያ፡ ${task.kpiMetric.ifBlank { "መደበኛ" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (task.notes.isNotBlank()) {
                            Text("ማስታወሻ፡ ${task.notes}", style = MaterialTheme.typography.labelSmall, color = HeritageGoldDark)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuarterlyMonthlyPlansCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    QuarterlySectionCard(
        title = "2. ወርሐዊ የድርጊት ዕቅዶች (${selectedQuarter.monthsLabel})",
        subtitle = "በ${selectedQuarter.shortLabel} የቀረቡ፡ ${analysis.monthlyPlansInQuarter.size} • ዓመታዊ ጠቅላላ፡ ${analysis.totalMonthlyPlansYtd}",
        accentColor = HeritageGoldDark
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            QuarterlyMiniKpi("የቀረቡ ዕቅዶች", "${analysis.monthlyPlansInQuarter.size}", LightPrimaryGreen, Modifier.weight(1f))
            QuarterlyMiniKpi("የተገመገሙ/ያለቁ", "${analysis.monthlyCompletedOrReviewed}/${analysis.monthlyPlansInQuarter.size}", HeritageGoldDark, Modifier.weight(1f))
            QuarterlyMiniKpi("የታቀደ በጀት", MediaAndExportUtils.formatBirr(analysis.monthlyPlannedBudgetTotal), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text("የ10ሩ ክፍላት እና የጽሕፈት ቤት የ${selectedQuarter.shortLabel} ተሳትፎ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        analysis.departmentCoverages.forEach { dep ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (dep.isSecretariat) "${dep.deptName} (የበላይ አስተዳዳሪ)" else dep.deptName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (dep.isSecretariat) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ዓመታዊ ሰነድ፡ ${dep.annualDocsCount} • ወርሐዊ ዕቅድ (${selectedQuarter.shortLabel})፡ ${dep.monthlyPlansInQuarter}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (dep.monthlyPlansInQuarter > 0) "ቀርቧል (${dep.monthlyPlansInQuarter})" else "አልገባም",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (dep.monthlyPlansInQuarter > 0) LightPrimaryGreen else AlertCrimson
                )
            }
        }
        if (analysis.monthlyChallengesList.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text("በወርሐዊ ዕቅዶች የተመዘገቡ ዋና ተግዳሮቶች፡", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = HeritageGoldDark)
            analysis.monthlyChallengesList.forEach { c -> Text("• $c", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun QuarterlyOperationalAuditCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    QuarterlySectionCard(
        title = "3. ክዋኔ ኦዲት፡ ኢንስፔክሽን፣ ወርሐዊ ማጠቃለያ፣ ኮርስ እና ስልጠና",
        subtitle = "በ${selectedQuarter.shortLabel} (${selectedQuarter.monthsLabel}) የተከናወኑ ሁሉም የክዋኔና ቁጥጥር ሥራዎች",
        accentColor = MaterialTheme.colorScheme.primary
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            QuarterlyMiniKpi("ስብሰባ ኢንስፔክሽን", "${analysis.inspectionsInQuarter.size} (YTD ${analysis.totalInspectionsYtd})", LightPrimaryGreen, Modifier.weight(1f))
            QuarterlyMiniKpi("ወርሐዊ ማጠቃለያ", "${analysis.summariesInQuarter.size} (YTD ${analysis.totalSummariesYtd})", HeritageGoldDark, Modifier.weight(1f))
            QuarterlyMiniKpi("ኮርስ ኢንስፔክሽን", "${analysis.courseReportsInQuarter.size} (YTD ${analysis.totalCourseReportsYtd})", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
        QuarterlySubPanel("የስብሰባ ኢንስፔክሽን ስጋትና ምልዓተ ጉባኤ", LightPrimaryGreen) {
            QuarterlyMetricRow(
                "ስጋት (ከፍተኛ / መካከለኛ / ዝቅተኛ)",
                "${analysis.inspectionHighRisk} / ${analysis.inspectionMediumRisk} / ${analysis.inspectionLowRisk}",
                if (analysis.inspectionHighRisk > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
            )
            QuarterlyMetricRow("ምልዓተ ጉባኤ የተሟላ", "${analysis.inspectionQuorumMetCount}")
            QuarterlyMetricRow("የተዘጉ ቅጾች", "${analysis.inspectionResolvedCount}")
        }
        QuarterlySubPanel("የኮርስ ተሳታፊ ተማሪዎች (${selectedQuarter.shortLabel})", MaterialTheme.colorScheme.primary) {
            QuarterlyMetricRow("ጠቅላላ ተማሪዎች", "${analysis.courseStudentsTotal}")
            QuarterlyMetricRow("ወንድ / ሴት", "${analysis.courseMaleStudents} / ${analysis.courseFemaleStudents}")
        }
        if (analysis.inspectionHighlightsInQuarter.isNotEmpty()) {
            QuarterlySubPanel("በ${selectedQuarter.shortLabel} የተመዘገቡ የስብሰባ ኢንስፔክሽኖች", LightPrimaryGreen) {
                analysis.inspectionHighlightsInQuarter.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (analysis.summaryHighlightsInQuarter.isNotEmpty()) {
            QuarterlySubPanel("በ${selectedQuarter.shortLabel} የተመዘገቡ ወርሐዊ ማጠቃለያዎች", HeritageGoldDark) {
                analysis.summaryHighlightsInQuarter.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (analysis.trainingsInQuarter.isNotEmpty()) {
            val totalTrainees = analysis.trainingMaleTotal + analysis.trainingFemaleTotal
            QuarterlySubPanel("የስልጠና ሪፖርቶች (${analysis.trainingsInQuarter.size} • ተሳታፊ $totalTrainees)", MaterialTheme.colorScheme.primary) {
                QuarterlyMetricRow("ወንድ / ሴት ተሳታፊዎች", "${analysis.trainingMaleTotal} / ${analysis.trainingFemaleTotal}")
                analysis.trainingsInQuarter.forEach { tr ->
                    val ratingLabel = when (tr.overallRating) {
                        "excellent" -> "በጣም ጥሩ"
                        "needs_improvement" -> "ማሻሻያ የሚሻው"
                        else -> "ጥሩ"
                    }
                    Text(
                        text = "• ${tr.trainingTitle} (${tr.trainingDate.ifBlank { selectedQuarter.shortLabel }}) — ${tr.organizerDepartment.ifBlank { "—" }} • ${tr.maleParticipants + tr.femaleParticipants} ተሳታፊ • $ratingLabel",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun QuarterlyFinanceAuditCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    QuarterlySectionCard(
        title = "4. ፋይናንስ፣ በጀት እና ንብረት ኦዲት (${selectedQuarter.shortLabel})",
        subtitle = "የ3 ወሩ ዝርዝር ገቢ፣ ወጪ፣ የበጀት አጠቃቀም፣ የበጀት ጥያቄዎች እና ንብረት ቆጠራ",
        accentColor = LightPrimaryGreen
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            QuarterlyMiniKpi("${selectedQuarter.shortLabel} ገቢ", MediaAndExportUtils.formatBirr(analysis.quarterIncome), LightPrimaryGreen, Modifier.weight(1f))
            QuarterlyMiniKpi("${selectedQuarter.shortLabel} ወጪ", MediaAndExportUtils.formatBirr(analysis.quarterExpense), AlertCrimson, Modifier.weight(1f))
            QuarterlyMiniKpi("የ${selectedQuarter.shortLabel} ቀሪ", MediaAndExportUtils.formatBirr(analysis.quarterNetBalance), if (analysis.quarterNetBalance >= 0.0) LightPrimaryGreen else AlertCrimson, Modifier.weight(1f))
        }
        if (analysis.quarterIncomeByCategory.isNotEmpty()) {
            QuarterlySubPanel("የ${selectedQuarter.shortLabel} ገቢ በዓይነት", LightPrimaryGreen) {
                analysis.quarterIncomeByCategory.forEach { (cat, amt) ->
                    QuarterlyMetricRow(cat, MediaAndExportUtils.formatBirr(amt), LightPrimaryGreen)
                }
            }
        }
        if (analysis.quarterExpenseByCategory.isNotEmpty()) {
            QuarterlySubPanel("የ${selectedQuarter.shortLabel} ወጪ በዓይነት", AlertCrimson) {
                analysis.quarterExpenseByCategory.forEach { (cat, amt) ->
                    QuarterlyMetricRow(cat, MediaAndExportUtils.formatBirr(amt), AlertCrimson)
                }
            }
        }
        QuarterlySubPanel("ዓመታዊ ድምር (YTD)", LightPrimaryGreen) {
            QuarterlyMetricRow("ዓመታዊ ጠቅላላ ገቢ", MediaAndExportUtils.formatBirr(analysis.ytdIncome), LightPrimaryGreen)
            QuarterlyMetricRow("ዓመታዊ ጠቅላላ ወጪ", MediaAndExportUtils.formatBirr(analysis.ytdExpense))
            QuarterlyMetricRow("የጸደቀ የጠ/ጉ በጀት", MediaAndExportUtils.formatBirr(analysis.gaApprovedBudget))
        }
        val hasFinanceAlerts = analysis.quarterUnplannedExpenseCount + analysis.quarterUnsettledExpenseCount > 0
        QuarterlySubPanel("የፋይናንስ ዲሲፕሊን", if (hasFinanceAlerts) AlertCrimson else MaterialTheme.colorScheme.primary) {
            QuarterlyMetricRow(
                "በ${selectedQuarter.shortLabel} ከዕቅድ ውጭ ወጪ",
                "${analysis.quarterUnplannedExpenseCount} (YTD ${analysis.unplannedExpenseCount})",
                if (analysis.quarterUnplannedExpenseCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
            )
            QuarterlyMetricRow(
                "ያልተወራረደ ደረሰኝ",
                "${analysis.quarterUnsettledExpenseCount} (YTD ${analysis.unsettledExpenseCount})",
                if (analysis.quarterUnsettledExpenseCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
            )
            QuarterlyMetricRow("የተያያዙ ደረሰኝ ፎቶዎች", "${analysis.quarterReceiptPhotoCount}")
        }
        QuarterlySubPanel("የበጀት ጥያቄዎች (${selectedQuarter.shortLabel}፡ ${analysis.budgetRequestsInQuarterCount})", HeritageGoldDark) {
            QuarterlyMetricRow("የጸደቁ", "${analysis.budgetApprovedCount}", LightPrimaryGreen)
            QuarterlyMetricRow("በመጠባበቅ ላይ", "${analysis.budgetPendingCount}", HeritageGoldDark)
            QuarterlyMetricRow("ውድቅ የተደረጉ", "${analysis.budgetRejectedCount}", if (analysis.budgetRejectedCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface)
            QuarterlyMetricRow("ጠቅላላ የተጠየቀ መጠን", MediaAndExportUtils.formatBirr(analysis.budgetRequestedTotal))
        }
        QuarterlySubPanel("ንብረት ቆጠራ", MaterialTheme.colorScheme.primary) {
            QuarterlyMetricRow("ቋሚ ንብረት", "${analysis.fixedAssetsCount} (ርክክብ ${analysis.fixedAssetsHandoverSigned})")
            QuarterlyMetricRow("የክፍላት ንብረት", "${analysis.developmentAssetsCount} (${MediaAndExportUtils.formatBirr(analysis.developmentAssetsValueBirr)})")
            QuarterlyMetricRow("የተጎዱ / የጠፉ", "${analysis.damagedOrMissingAssetsCount}", if (analysis.damagedOrMissingAssetsCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun QuarterlyBreadAndTeamCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    QuarterlySectionCard(
        title = if (analysis.hasBreadActivityInQuarter) {
            "5. የጾም ዳቦ ልማት፣ ቡድን፣ ማስታወቂያ እና ትምህርቶች"
        } else {
            "5. የኦዲት ቡድን፣ ማስታወቂያዎች እና መንፈሳዊ ትምህርቶች"
        },
        subtitle = "በ${selectedQuarter.shortLabel} የተመዘገቡ ተቋማዊና ልዩ የአገልግሎት ሥራዎች",
        accentColor = HeritageGoldDark
    ) {
        if (analysis.hasBreadActivityInQuarter) {
            QuarterlySubPanel("የጾም ዳቦ ልማት (${analysis.breadReportsInQuarter} ሪፖርቶች)", HeritageGoldDark) {
                QuarterlyMetricRow("የወጣ ዳቦ", "${analysis.breadTotalIssued}")
                QuarterlyMetricRow("ለተቸገሩ የተሰጠ", "${analysis.breadGivenToNeedy}")
                QuarterlyMetricRow("የተሸጠ ዳቦ", "${analysis.breadSoldCount}")
                QuarterlyMetricRow("ጠቅላላ ገቢ", MediaAndExportUtils.formatBirr(analysis.breadRevenueBirr), LightPrimaryGreen)
                QuarterlyMetricRow("ባንክ የገባ", MediaAndExportUtils.formatBirr(analysis.breadDepositedBirr))
                QuarterlyMetricRow(
                    "ያልተሰበሰበ ነጋዴ ዱቤ",
                    MediaAndExportUtils.formatBirr(analysis.breadUnpaidDubeBirr),
                    if (analysis.breadUnpaidDubeBirr > 0.0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                )
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "በ${selectedQuarter.shortLabel} የተመዘገበ የጾም ዳቦ ሥራ የለም፤ የጾም ዳቦ ፎርም ሲገባ ብቻ ይካተታል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            QuarterlyMiniKpi("የኦዲት ቡድን አባላት", "${analysis.teamMembersCount}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            QuarterlyMiniKpi("ማስታወቂያዎች", "${analysis.broadcastsCount}", HeritageGoldDark, Modifier.weight(1f))
            QuarterlyMiniKpi("መንፈሳዊ ትምህርቶች", "${analysis.teachingsCount}", LightPrimaryGreen, Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuarterlyFindingsCard(selectedQuarter: AuditQuarter, analysis: QuarterlyAuditAnalysis) {
    QuarterlySectionCard(
        title = "6. የ${selectedQuarter.shortLabel} ጠንካራ ጎኖች፣ ተደጋጋሚ ክፍተቶች እና የቀጣይ 3 ወር አቅጣጫ",
        subtitle = "ለ${selectedQuarter.nextQuarterLabel()} የተቀመጡ የኦዲት ምክረ ሐሳቦች",
        accentColor = LightPrimaryGreen
    ) {
        QuarterlySubPanel("ጠንካራ ጎኖች", LightPrimaryGreen) {
            analysis.strengths.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        QuarterlySubPanel("ተደጋጋሚ ክፍተቶችና ስጋቶች", AlertCrimson) {
            analysis.recurringGaps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        QuarterlySubPanel("ለ${selectedQuarter.nextQuarterLabel()} የድርጊት አቅጣጫ", HeritageGoldDark) {
            analysis.nextQuarterActions.forEachIndexed { idx, a ->
                Text("${idx + 1}. $a", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

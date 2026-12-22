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
import com.example.ui.theme.*
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.ExportAttachment
import com.example.utils.MediaAndExportUtils
import java.util.Locale

enum class AuditQuarter(
    val code: String,
    val amharicTitle: String,
    val shortLabel: String,
    val monthsLabel: String,
    val monthsAmharic: List<String>,
    val monthNumbers: Set<Int>
) {
    Q1(
        code = "Q1",
        amharicTitle = "1ኛ ሩብ ዓመት (Q1)",
        shortLabel = "Q1",
        monthsLabel = "መስከረም – ጥቅምት – ኅዳር",
        monthsAmharic = listOf("መስከረም", "ጥቅምት", "ኅዳር", "ህዳር"),
        monthNumbers = setOf(1, 2, 3)
    ),
    Q2(
        code = "Q2",
        amharicTitle = "2ኛ ሩብ ዓመት (Q2)",
        shortLabel = "Q2",
        monthsLabel = "ታኅሣሥ – ጥር – የካቲት",
        monthsAmharic = listOf("ታኅሣሥ", "ታህሳስ", "ታኅሳስ", "ጥር", "የካቲት"),
        monthNumbers = setOf(4, 5, 6)
    ),
    Q3(
        code = "Q3",
        amharicTitle = "3ኛ ሩብ ዓመት (Q3)",
        shortLabel = "Q3",
        monthsLabel = "መጋቢት – ሚያዝያ – ግንቦት",
        monthsAmharic = listOf("መጋቢት", "ሚያዝያ", "ሚያዚያ", "ግንቦት"),
        monthNumbers = setOf(7, 8, 9)
    ),
    Q4(
        code = "Q4",
        amharicTitle = "4ኛ ሩብ ዓመት (Q4)",
        shortLabel = "Q4",
        monthsLabel = "ሰኔ – ሐምሌ – ነሐሴ – ጳጉሜ",
        monthsAmharic = listOf("ሰኔ", "ሐምሌ", "ሃምሌ", "ነሐሴ", "ነሃሴ", "ጳጉሜ", "ጳጉሜን"),
        monthNumbers = setOf(10, 11, 12, 13)
    );

    fun nextQuarterLabel(): String = when (this) {
        Q1 -> "2ኛ ሩብ ዓመት (Q2፡ ታኅሣሥ – የካቲት)"
        Q2 -> "3ኛ ሩብ ዓመት (Q3፡ መጋቢት – ግንቦት)"
        Q3 -> "4ኛ ሩብ ዓመት (Q4፡ ሰኔ – ነሐሴ)"
        Q4 -> "ቀጣይ የበጀት ዓመት 1ኛ ሩብ ዓመት (Q1)"
    }
}

data class QuarterTrendPoint(
    val quarter: AuditQuarter,
    val annualPlanQuarterPct: Double,
    val monthlyPlansCount: Int,
    val monthlyPlanAvgPct: Double,
    val inspectionsCount: Int,
    val ledgerActivityCount: Int,
    val compositeScorePct: Double,
    val activePlanTasksCount: Int = 0
)

data class DivisionQuarterScore(
    val divisionCode: String,
    val divisionTitle: String,
    val taskCount: Int,
    val quarterDoneTotal: Double,
    val quarterTargetTotal: Double,
    val ytdDoneTotal: Double,
    val annualTargetTotal: Double,
    val quarterPct: Double,
    val completedCount: Int = 0,
    val inProgressCount: Int = 0,
    val quarterActiveCount: Int = 0
)

data class DepartmentQuarterCoverage(
    val deptName: String,
    val isSecretariat: Boolean,
    val annualDocsCount: Int,
    val monthlyPlansInQuarter: Int,
    val avgMonthlyProgressPct: Double,
    val allocatedBudget: Double,
    val spentBudget: Double
)

data class QuarterAnnualTaskDetail(
    val taskCode: String,
    val titleAmharic: String,
    val divisionTitle: String,
    val kpiMetric: String,
    val quarterDone: Double,
    val quarterTarget: Double,
    val quarterPct: Double,
    val weightPoints: Double,
    val status: String,
    val notes: String
)

data class QuarterlyAuditAnalysis(
    val quarter: AuditQuarter,
    val fiscalYear: String,
    val trendPoints: List<QuarterTrendPoint>,
    val compositeScorePct: Double,
    val overallVerdictAmharic: String,
    val overallVerdictLevel: String, // "good", "medium", "risk"

    // 1. Annual Action Plan (strategicTasks + annualDocuments)
    val totalStrategicTasks: Int,
    val annualPlanQuarterPct: Double,
    val annualPlanYtdPct: Double,
    val divisionScores: List<DivisionQuarterScore>,
    val quarterTaskDetails: List<QuarterAnnualTaskDetail>,
    val annualDocsCount: Int,
    val tenDeptsAnnualPlanBudget: GibiGubaeAnnualPlanBudgetAnalysis,

    // 2. Monthly Action Plans (Q-filtered + YTD)
    val monthlyPlansInQuarter: List<MonthlyActionPlan>,
    val totalMonthlyPlansYtd: Int,
    val monthlyAvgProgressPct: Double,
    val monthlyCompletedOrReviewed: Int,
    val monthlyPlannedBudgetTotal: Double,
    val departmentCoverages: List<DepartmentQuarterCoverage>,
    val monthlyChallengesList: List<String>,
    val monthlyAuditDirectionsList: List<String>,

    // 3. Operational Audit: Inspection, Monthly Audit Summaries, Course Inspections & Training Reports
    val inspectionsInQuarter: List<InspectionReport>,
    val totalInspectionsYtd: Int,
    val inspectionQuorumMetCount: Int,
    val inspectionHighRisk: Int,
    val inspectionMediumRisk: Int,
    val inspectionLowRisk: Int,
    val inspectionResolvedCount: Int,
    val inspectionHighlightsInQuarter: List<String>,
    val summariesInQuarter: List<MonthlyAuditSummaryReport>,
    val totalSummariesYtd: Int,
    val summaryHighlightsInQuarter: List<String>,
    val courseReportsInQuarter: List<CourseInspectionReport>,
    val totalCourseReportsYtd: Int,
    val courseStudentsTotal: Long,
    val courseMaleStudents: Long,
    val courseFemaleStudents: Long,
    val trainingsInQuarter: List<TrainingReport>,
    val totalTrainingsYtd: Int,
    val trainingMaleTotal: Long,
    val trainingFemaleTotal: Long,

    // 4. Finance, Budget & Assets (Full 3-Month Financial Scope)
    val quarterIncome: Double,
    val quarterExpense: Double,
    val quarterNetBalance: Double,
    val quarterIncomeByCategory: List<Pair<String, Double>>,
    val quarterExpenseByCategory: List<Pair<String, Double>>,
    val quarterReceiptPhotoCount: Int,
    val ytdIncome: Double,
    val ytdExpense: Double,
    val gaApprovedBudget: Double,
    val gaBudgetUtilizationPct: Double,
    val quarterUnplannedExpenseCount: Int,
    val quarterUnsettledExpenseCount: Int,
    val unplannedExpenseCount: Int,
    val unsettledExpenseCount: Int,
    val budgetRequestsInQuarterCount: Int,
    val budgetApprovedCount: Int,
    val budgetPendingCount: Int,
    val budgetRejectedCount: Int,
    val budgetRequestedTotal: Double,
    val fixedAssetsCount: Int,
    val fixedAssetsHandoverSigned: Int,
    val developmentAssetsCount: Int,
    val developmentAssetsValueBirr: Double,
    val damagedOrMissingAssetsCount: Int,

    // 5. Conditional Fasting Bread (only when records exist in the quarter), Team, Notices & Spiritual Teachings
    val hasBreadActivityInQuarter: Boolean,
    val breadReportsInQuarter: Int,
    val breadTotalIssued: Long,
    val breadGivenToNeedy: Long,
    val breadSoldCount: Long,
    val breadRevenueBirr: Double,
    val breadDepositedBirr: Double,
    val breadUnpaidDubeBirr: Double,
    val teamMembersCount: Int,
    val broadcastsCount: Int,
    val teachingsCount: Int,

    // 6. Recurring Findings & Next-Quarter Action Plan
    val strengths: List<String>,
    val recurringGaps: List<String>,
    val nextQuarterActions: List<String>
)

private val numericDateMonthRegex = Regex("""(?:19|20)\d{2}[-/](\d{1,2})(?:[-/]\d{1,2})?""")
private val leadingMonthRegex = Regex("""^(\d{1,2})[-/]\d{1,2}[-/](?:19|20)\d{2}$""")

internal fun detectQuarterFromText(rawText: String): AuditQuarter? {
    val text = rawText.trim()
    if (text.isBlank()) return null

    // 1. Explicit Q1..Q4 marker
    val upper = text.uppercase(Locale.US)
    if (upper.contains("Q1") || text.contains("1ኛ ሩብ")) return AuditQuarter.Q1
    if (upper.contains("Q2") || text.contains("2ኛ ሩብ")) return AuditQuarter.Q2
    if (upper.contains("Q3") || text.contains("3ኛ ሩብ")) return AuditQuarter.Q3
    if (upper.contains("Q4") || text.contains("4ኛ ሩብ")) return AuditQuarter.Q4

    // 2. Amharic month match
    for (q in AuditQuarter.entries) {
        if (q.monthsAmharic.any { m -> text.contains(m) }) {
            return q
        }
    }

    // 3. Numeric date YYYY-MM-DD or YYYY/MM/DD
    val match = numericDateMonthRegex.find(text) ?: leadingMonthRegex.find(text)
    val monthNum = match?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (monthNum != null) {
        return AuditQuarter.entries.firstOrNull { monthNum in it.monthNumbers }
    }
    return null
}

private fun StrategicPlanTask.doneForQuarter(q: AuditQuarter): Double = when (q) {
    AuditQuarter.Q1 -> q1Done
    AuditQuarter.Q2 -> q2Done
    AuditQuarter.Q3 -> q3Done
    AuditQuarter.Q4 -> q4Done
}

private fun computeAnnualQuarterPct(tasks: List<StrategicPlanTask>, q: AuditQuarter): Double {
    val active = tasks.filter { it.divisionCode != "DEPT_GOAL" }.ifEmpty { tasks }
    if (active.isEmpty()) return 0.0
    var earnedWeighted = 0.0
    var totalWeight = 0.0
    for (t in active) {
        val w = t.weightPoints.takeIf { it > 0.0 } ?: 1.0
        totalWeight += w
        val quarterTarget = (t.targetCount / 4.0).coerceAtLeast(0.25)
        val qDone = t.doneForQuarter(q).coerceAtLeast(0.0)
        val ratio = (qDone / quarterTarget).coerceIn(0.0, 1.0)
        earnedWeighted += ratio * w
    }
    return if (totalWeight > 0.0) (earnedWeighted / totalWeight) * 100.0 else 0.0
}

fun analyzeQuarterlyAudit(
    quarter: AuditQuarter,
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
): QuarterlyAuditAnalysis {

    // Filter helpers: match items strictly belonging to a given quarter
    fun plansFor(q: AuditQuarter): List<MonthlyActionPlan> =
        monthlyPlans.filter {
            detectQuarterFromText(it.monthAmharic) == q ||
                (detectQuarterFromText(it.monthAmharic) == null && detectQuarterFromText(it.preparedDate) == q)
        }

    fun inspectionsFor(q: AuditQuarter): List<InspectionReport> =
        inspectionReports.filter { detectQuarterFromText(it.meetingDate) == q }

    fun summariesFor(q: AuditQuarter): List<MonthlyAuditSummaryReport> =
        monthlyAuditSummaries.filter {
            detectQuarterFromText(it.auditMonth) == q ||
                (detectQuarterFromText(it.auditMonth) == null && detectQuarterFromText(it.completionDate) == q)
        }

    fun coursesFor(q: AuditQuarter): List<CourseInspectionReport> =
        courseInspectionReports.filter { detectQuarterFromText(it.reportDate) == q }

    fun trainingsFor(q: AuditQuarter): List<TrainingReport> =
        trainingReports.filter { detectQuarterFromText(it.trainingDate) == q }

    fun ledgerFor(q: AuditQuarter): List<FinanceLedgerEntry> =
        financeLedger.filter { detectQuarterFromText(it.entryDate) == q }

    fun breadFor(q: AuditQuarter): List<BreadDailyReport> =
        breadDailyReports.filter {
            detectQuarterFromText(it.monthLabel) == q ||
                (detectQuarterFromText(it.monthLabel) == null && detectQuarterFromText(it.reportDate) == q)
        }

    fun breadMerchantsFor(q: AuditQuarter): List<BreadMerchantLog> =
        breadMerchantLogs.filter { detectQuarterFromText(it.reportDate) == q }

    // Build recurring Q1 -> Q4 trend strip (counts & real work execution)
    val trendPoints = AuditQuarter.entries.map { q ->
        val annualPct = computeAnnualQuarterPct(strategicTasks, q)
        val qPlans = plansFor(q)
        val monthlyAvg = if (qPlans.isNotEmpty()) qPlans.map { it.actualProgressPercent }.average() else 0.0
        val qInsp = inspectionsFor(q)
        val qLedger = ledgerFor(q)
        val activePlanTasks = strategicTasks.count { it.doneForQuarter(q) > 0.0 }
        val composite = when {
            strategicTasks.isNotEmpty() && qPlans.isNotEmpty() -> annualPct * 0.55 + monthlyAvg * 0.45
            qPlans.isNotEmpty() -> monthlyAvg
            else -> annualPct
        }.coerceIn(0.0, 100.0)
        QuarterTrendPoint(
            quarter = q,
            annualPlanQuarterPct = annualPct,
            monthlyPlansCount = qPlans.size,
            monthlyPlanAvgPct = monthlyAvg,
            inspectionsCount = qInsp.size,
            ledgerActivityCount = qLedger.size,
            compositeScorePct = composite,
            activePlanTasksCount = activePlanTasks
        )
    }

    // 1. Annual Action Plan Breakdown by Division
    val divLabels = listOf(
        "DIV1_MAIN" to "ንዑስ ክፍል 1፡ ዋና ዋና እና መሠረታዊ ተግባራት",
        "DIV2_OPERATIONAL" to "ንዑስ ክፍል 2፡ ክዋኔ ኦዲትና ኢንስፔክሽን",
        "DIV3_FINANCE" to "ንዑስ ክፍል 3፡ ፋይናንስና ንብረት ኦዲት",
        "DEPT_GOAL" to "የክፍላት ዓመታዊ ግቦች"
    )
    val divisionScores = divLabels.mapNotNull { (code, label) ->
        val items = strategicTasks.filter { it.divisionCode == code }
        if (items.isEmpty()) return@mapNotNull null
        val qDone = items.sumOf { it.doneForQuarter(quarter) }
        val annualTarget = items.sumOf { it.targetCount }
        val qTarget = annualTarget / 4.0
        val ytdDone = items.sumOf { it.totalDone }
        val qPct = computeAnnualQuarterPct(items, quarter)
        DivisionQuarterScore(
            divisionCode = code,
            divisionTitle = label,
            taskCount = items.size,
            quarterDoneTotal = qDone,
            quarterTargetTotal = qTarget,
            ytdDoneTotal = ytdDone,
            annualTargetTotal = annualTarget,
            quarterPct = qPct,
            completedCount = items.count { it.status == "completed" },
            inProgressCount = items.count { it.status == "in_progress" },
            quarterActiveCount = items.count { it.doneForQuarter(quarter) > 0.0 }
        )
    }

    val divisionTitleMap = divLabels.toMap()
    // STRICTLY works performed ONLY in the selected quarter (or completed/recorded work with quarter execution)
    val quarterTaskDetails = strategicTasks
        .filter { it.doneForQuarter(quarter) > 0.0 }
        .sortedWith(compareBy<StrategicPlanTask> { it.divisionCode }.thenBy { it.taskCode })
        .map { t ->
            val qDone = t.doneForQuarter(quarter).coerceAtLeast(0.0)
            val qTarget = (t.targetCount / 4.0).coerceAtLeast(0.25)
            val qPct = ((qDone / qTarget) * 100.0).coerceIn(0.0, 100.0)
            QuarterAnnualTaskDetail(
                taskCode = t.taskCode,
                titleAmharic = t.titleAmharic,
                divisionTitle = divisionTitleMap[t.divisionCode] ?: t.divisionCode,
                kpiMetric = t.kpiMetric,
                quarterDone = qDone,
                quarterTarget = qTarget,
                quarterPct = qPct,
                weightPoints = t.weightPoints,
                status = t.status,
                notes = t.notes.trim()
            )
        }

    val auditTasks = strategicTasks.filter { it.divisionCode != "DEPT_GOAL" }
    val annualQuarterPct = computeAnnualQuarterPct(strategicTasks, quarter)
    val totalWeight = auditTasks.sumOf { it.weightPoints }.takeIf { it > 0.0 } ?: 100.0
    val annualYtdPct = ((auditTasks.sumOf { it.earnedPoints } / totalWeight) * 100.0).coerceIn(0.0, 100.0)
    val tenDeptsAnalysis = analyzeTenDepartmentsAnnualPlanAndBudget(settings.fiscalYear, departments, annualDocuments)

    // 2. Monthly Action Plans
    val qMonthlyPlans = plansFor(quarter)
    val monthlyAvgPct = if (qMonthlyPlans.isNotEmpty()) {
        qMonthlyPlans.map { it.actualProgressPercent }.average()
    } else 0.0
    val monthlyDoneCount = qMonthlyPlans.count { it.status == "completed" || it.status == "reviewed" }
    val monthlyPlannedBudget = qMonthlyPlans.sumOf { it.plannedBudget }

    val orderedUnits = buildList {
        departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }?.let { add(it) }
        addAll(departments.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }.sortedBy { it.sortOrder })
    }
    val departmentCoverages = orderedUnits.map { dept ->
        val docsCount = annualDocuments.count {
            it.departmentId == dept.id || it.departmentName == dept.amharicName
        }
        val deptQPlans = qMonthlyPlans.filter {
            it.departmentId == dept.id || it.departmentName == dept.amharicName
        }
        DepartmentQuarterCoverage(
            deptName = dept.amharicName,
            isSecretariat = ExecutiveOfficeIds.isExecutiveOffice(dept),
            annualDocsCount = docsCount,
            monthlyPlansInQuarter = deptQPlans.size,
            avgMonthlyProgressPct = if (deptQPlans.isNotEmpty()) deptQPlans.map { it.actualProgressPercent }.average() else 0.0,
            allocatedBudget = dept.allocatedBudget,
            spentBudget = dept.spentBudget
        )
    }

    val monthlyChallenges = qMonthlyPlans
        .mapNotNull { p -> p.deptChallenges.trim().takeIf { it.isNotBlank() }?.let { "${p.departmentName} (${p.monthAmharic})፡ $it" } }
        .take(6)
    val monthlyDirections = qMonthlyPlans
        .mapNotNull { p -> p.auditNextMonthDirection.trim().takeIf { it.isNotBlank() }?.let { "${p.departmentName} (${p.monthAmharic})፡ $it" } }
        .take(6)

    // 3. Operational Audit in Quarter: Inspections, Monthly Summaries, Course Inspections & Training Reports
    val qInspections = inspectionsFor(quarter)
    val quorumMetCount = qInspections.count { it.quorumMet }
    val inspHigh = qInspections.count { it.riskRating == "high" }
    val inspMed = qInspections.count { it.riskRating == "medium" }
    val inspLow = qInspections.count { it.riskRating == "low" }
    val inspResolved = qInspections.count { it.status == "resolved" }
    val inspHighlights = qInspections.take(6).map { rep ->
        val deptLabel = rep.auditedDepartment.ifBlank { rep.meetingTitle.ifBlank { "ስብሰባ" } }
        val finding = listOf(rep.findingExecution, rep.findingFinancial, rep.findingMinutes, rep.findingParticipation)
            .firstOrNull { it.isNotBlank() }?.take(100) ?: "መደበኛ ፍተሻ ተካሂዷል"
        "$deptLabel (${rep.meetingDate}) • ${inspectionRiskLabelAmharic(rep.riskRating)} — $finding"
    }

    val qSummaries = summariesFor(quarter)
    val sumHighlights = qSummaries.take(4).map { s ->
        val summaryLine = s.executiveSummary.ifBlank { s.financeAssetSummary.ifBlank { s.legalitySummary } }
            .replace("\n", " ").take(110).ifBlank { "ወርሐዊ ማጠቃለያ ተመዝግቧል" }
        "${s.auditMonth} (ክፍላት ${s.auditedDepartmentsCount} • ከፍተኛ ስጋት ${s.highRiskCount})፡ $summaryLine"
    }

    val qCourses = coursesFor(quarter)
    val courseMale = qCourses.sumOf { it.maleStudentCount }
    val courseFemale = qCourses.sumOf { it.femaleStudentCount }
    val totalCourseStudents = courseMale + courseFemale

    val qTrainings = trainingsFor(quarter)
    val trainMale = qTrainings.sumOf { it.maleParticipants }
    val trainFemale = qTrainings.sumOf { it.femaleParticipants }

    // 4. Finance, Budget & Assets (Full 3-Month Scope)
    val qLedger = ledgerFor(quarter)
    val qIncomeEntries = qLedger.filter { it.entryType == "income" }
    val qExpenseEntries = qLedger.filter { it.entryType == "expense" }
    val qIncome = qIncomeEntries.sumOf { it.amount }
    val qExpense = qExpenseEntries.sumOf { it.amount }
    val qIncomeByCat = qIncomeEntries
        .groupBy { it.category.ifBlank { "ሌላ ገቢ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
        .map { it.key to it.value }
    val qExpenseByCat = qExpenseEntries
        .groupBy { it.category.ifBlank { "ሌላ ወጪ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
        .map { it.key to it.value }
    val qReceiptPhotoCount = qLedger.count { it.receiptPhotoBase64.isNotBlank() }

    val ytdIncome = financeLedger.filter { it.entryType == "income" }.sumOf { it.amount }
    val ytdExpense = financeLedger.filter { it.entryType == "expense" }.sumOf { it.amount }
    val qUnplannedCount = qExpenseEntries.count { it.unplannedFlag }
    val qUnsettledCount = qExpenseEntries.count { !it.settledFlag }
    val unplannedCount = financeLedger.count { it.entryType == "expense" && it.unplannedFlag }
    val unsettledCount = financeLedger.count { it.entryType == "expense" && !it.settledFlag }
    val gaUtilPct = if (settings.gaApprovedBudget > 0.0) {
        (ytdExpense / settings.gaApprovedBudget * 100.0).coerceAtLeast(0.0)
    } else 0.0

    val qBudgetRequests = budgetRequests.filter { req ->
        detectQuarterFromText(req.minutesRef) == quarter ||
            detectQuarterFromText(req.purpose) == quarter
    }
    val bApproved = budgetRequests.count { it.status == "approved" }
    val bPending = budgetRequests.count { it.status == "pending" }
    val bRejected = budgetRequests.count { it.status == "rejected" }
    val bRequestedTotal = budgetRequests.sumOf { it.requestedAmount }

    val fixedSigned = fixedAssets.count { it.handoverSigned }
    val devValue = developmentAssets.sumOf { it.totalValueBirr }
    val damagedAssets = fixedAssets.count { it.condition in listOf("damaged", "missing") } +
        developmentAssets.count { it.condition in listOf("damaged", "missing") }

    // 5. Conditional Fasting Bread (Strictly Quarter-Scoped), Team, Notices, Spiritual Teachings
    val qBread = breadFor(quarter)
    val qBreadMerchants = breadMerchantsFor(quarter)
    val hasBreadActivity = qBread.isNotEmpty() || qBreadMerchants.isNotEmpty()
    val breadIssued = qBread.sumOf { it.totalIssued }
    val breadNeedy = qBread.sumOf { it.givenToNeedy }
    val breadSold = qBread.sumOf { it.soldCount }
    val breadRev = qBread.sumOf { it.totalRevenueBirr }
    val breadDep = qBread.sumOf { it.bankDepositedBirr }
    val breadDube = qBreadMerchants.filter { !it.settled }.sumOf { it.unpaidCreditToday }

    // 6. Composite Score & Recurring Verdict
    val inspectionSafetyScore = if (qInspections.isNotEmpty()) {
        val highRatio = inspHigh.toDouble() / qInspections.size.toDouble()
        ((1.0 - highRatio) * 100.0).coerceIn(0.0, 100.0)
    } else 75.0
    val financeDisciplineScore = if (qLedger.isNotEmpty()) {
        val issueRatio = (qUnplannedCount + qUnsettledCount).toDouble() / qLedger.size.toDouble()
        ((1.0 - issueRatio * 0.6) * 100.0).coerceIn(0.0, 100.0)
    } else 80.0

    val compositeScore = (
        annualQuarterPct * 0.40 +
            monthlyAvgPct * 0.30 +
            inspectionSafetyScore * 0.15 +
            financeDisciplineScore * 0.15
        ).coerceIn(0.0, 100.0)

    val (verdictAmharic, verdictLevel) = when {
        compositeScore >= 75.0 && inspHigh == 0 ->
            "አጥጋቢ እና ጠንካራ አፈጻጸም — የሩብ ዓመቱ ዕቅድ፣ ክዋኔ ኦዲትና ፋይናንስ ቁጥጥር በጥሩ ደረጃ ላይ ይገኛል።" to "good"
        compositeScore >= 45.0 ->
            "መካከለኛ / መሻሻል የሚያስፈልገው — ተደጋጋሚ የክዋኔና የፋይናንስ ክፍተቶችን በቀጣዩ ሩብ ዓመት ማረም ያስፈልጋል።" to "medium"
        else ->
            "ዝቅተኛ አፈጻጸም / አፋጣኝ ትኩረት የሚሻ — የክፍላት ዕቅድ አፈጻጸም እና ሪፖርት አቀራረብ አስቸኳይ እርምጃ ይፈልጋል።" to "risk"
    }

    val strengths = buildList {
        if (quarterTaskDetails.isNotEmpty()) {
            val completedInQ = quarterTaskDetails.count { it.status == "completed" }
            add("የዓመቱ ድርጊት ዕቅድ በ${quarter.shortLabel} ${quarterTaskDetails.size} ተግባራት ላይ ክንውን ተመዝግቧል ($completedInQ የተጠናቀቁ)።")
        }
        if (qMonthlyPlans.isNotEmpty()) {
            add("በ${quarter.monthsLabel} ውስጥ ${qMonthlyPlans.size} ወርሐዊ የድርጊት ዕቅዶች ቀርበዋል (የተገመገሙ/ያለቁ $monthlyDoneCount)።")
        }
        if (qInspections.isNotEmpty()) {
            add("${qInspections.size} የስብሰባ ኢንስፔክሽን ቅጾች ተሞልተው ${quorumMetCount} ጊዜ ምልዓተ ጉባኤ ተረጋግጧል።")
        }
        if (qCourses.isNotEmpty()) {
            add("${qCourses.size} የኮርስ መርሃግብር ኢንስፔክሽኖች ተካሂደው $totalCourseStudents ተማሪዎች (ወ:$courseMale / ሴ:$courseFemale) ተገምግመዋል።")
        }
        if (qTrainings.isNotEmpty()) {
            add("${qTrainings.size} የስልጠና ሪፖርቶች ቀርበው ${trainMale + trainFemale} ተሳታፊዎች ስልጠና ወስደዋል።")
        }
        if (qLedger.isNotEmpty() && qUnplannedCount == 0 && qUnsettledCount == 0) {
            add("በ${quarter.shortLabel} የተመዘገቡ ${qLedger.size} የፋይናንስ መዛግብት ያለ ከዕቅድ ውጭ ወጪ እና ያለ ውዝፍ ደረሰኝ ተወራርደዋል።")
        }
        if (hasBreadActivity && breadIssued > 0L) {
            add("በጾም ዳቦ አገልግሎት ${breadIssued} ዳቦ ተሰራጭቶ ${breadNeedy} ለተቸገሩ ተማሪዎች ተሰጥቷል።")
        }
        if (tenDeptsAnalysis.departmentsWithDocsCount > 0) {
            add("${tenDeptsAnalysis.departmentsWithDocsCount}/10 ክፍላት የዓመቱን ተግባርና በጀት ሰነድ አስገብተዋል።")
        }
        if (isEmpty()) {
            add("የኦዲት መረጃ መሰብሰቢያ ቅጾችና ዲጂታል የክትትል ስርዓት ተዘጋጅቷል።")
        }
    }

    val recurringGaps = buildList {
        val deptsMissingPlans = departmentCoverages.filter { !it.isSecretariat && it.monthlyPlansInQuarter == 0 }
        if (deptsMissingPlans.isNotEmpty()) {
            add("${deptsMissingPlans.size} ክፍላት በ${quarter.shortLabel} (${quarter.monthsLabel}) ወርሐዊ የድርጊት ዕቅድ አላስገቡም፡ ${deptsMissingPlans.take(4).joinToString("፣ ") { it.deptName }}።")
        }
        if (qInspections.isEmpty()) {
            add("በ${quarter.shortLabel} (${quarter.monthsLabel}) ውስጥ የስብሰባ ኢንስፔክሽን ቅጽ አልተመዘገበም።")
        }
        if (inspHigh > 0) {
            add("በ${quarter.shortLabel} ኢንስፔክሽን ${inspHigh} ከፍተኛ ስጋት (High Risk) ግኝቶች ተመዝግበዋል (${qInspections.size - inspResolved} ገና ያልተዘጉ)።")
        }
        if (qUnplannedCount > 0 || qUnsettledCount > 0) {
            add("በ${quarter.shortLabel} ፋይናንስ ኦዲት ${qUnplannedCount} ከዕቅድ ውጭ ወጪ እና ${qUnsettledCount} ያልተወራረዱ ደረሰኞች ተለይተዋል።")
        } else if (unplannedCount > 0 || unsettledCount > 0) {
            add("በዓመቱ ፋይናንስ ኦዲት (YTD) ${unplannedCount} ከዕቅድ ውጭ ወጪ እና ${unsettledCount} ያልተወራረዱ ሰነዶች ይገኛሉ።")
        }
        if (hasBreadActivity && breadDube > 0.0) {
            add("በ${quarter.shortLabel} የጾም ዳቦ ነጋዴዎች እጅ ${MediaAndExportUtils.formatBirr(breadDube)} ያልተሰበሰበ ዱቤ ይገኛል።")
        }
        if (damagedAssets > 0) {
            add("${damagedAssets} ንብረቶች የተጎዱ ወይም የጠፉ ሆነው በቆጠራ ተለይተዋል።")
        }
        if (bPending > 0) {
            add("${bPending} የበጀት ጥያቄዎች የኦዲት/አመራር ውሳኔ በመጠባበቅ ላይ ናቸው።")
        }
        if (isEmpty()) {
            add("በዚህ ሩብ ዓመት ከፍተኛ ተደጋጋሚ ክፍተት አልተመዘገበም፤ መደበኛ የክዋኔና ፋይናንስ ክትትል ይቀጥል።")
        }
    }

    val nextActions = buildList {
        add("ለ${quarter.nextQuarterLabel()} ሁሉም 10 ክፍላትና ጽሕፈት ቤት ወርሐዊ የድርጊት ዕቅድና አፈጻጸም በወቅቱ እንዲያስገቡ ክትትል ማድረግ።")
        if (unplannedCount > 0 || unsettledCount > 0) {
            add("ያልተወራረዱ ${unsettledCount} የወጪ ደረሰኞችን በ15 ቀናት ውስጥ ማወራረድና ከዕቅድ ውጭ ወጪን በቃለ ጉባኤ ብቻ መገደብ።")
        }
        if (inspHigh > 0) {
            add("በ${quarter.shortLabel} የተለዩ ${inspHigh} ከፍተኛ ስጋት ግኝቶችን የእርምት ዕቅድ (CAP) አፈጻጸም በድጋሚ ኦዲት ማረጋገጥ።")
        }
        if (hasBreadActivity && breadDube > 0.0) {
            add("የነጋዴ ዱቤ (${MediaAndExportUtils.formatBirr(breadDube)}) ሙሉ በሙሉ ወደ ባንክ ገቢ እንዲደረግ ከልማት ክፍል ጋር ማጣራት።")
        }
        add("የስብሰባ ኢንስፔክሽን፣ የኮርስ መርሃግብር ፍተሻ፣ የስልጠና ሪፖርት እና የንብረት ርክክብ ማረጋገጫ 100% መሟላቱን በቀጣዩ ሩብ ዓመት ማረጋገጥ።")
    }

    return QuarterlyAuditAnalysis(
        quarter = quarter,
        fiscalYear = settings.fiscalYear,
        trendPoints = trendPoints,
        compositeScorePct = compositeScore,
        overallVerdictAmharic = verdictAmharic,
        overallVerdictLevel = verdictLevel,
        totalStrategicTasks = strategicTasks.size,
        annualPlanQuarterPct = annualQuarterPct,
        annualPlanYtdPct = annualYtdPct,
        divisionScores = divisionScores,
        quarterTaskDetails = quarterTaskDetails,
        annualDocsCount = annualDocuments.size,
        tenDeptsAnnualPlanBudget = tenDeptsAnalysis,
        monthlyPlansInQuarter = qMonthlyPlans,
        totalMonthlyPlansYtd = monthlyPlans.size,
        monthlyAvgProgressPct = monthlyAvgPct,
        monthlyCompletedOrReviewed = monthlyDoneCount,
        monthlyPlannedBudgetTotal = monthlyPlannedBudget,
        departmentCoverages = departmentCoverages,
        monthlyChallengesList = monthlyChallenges,
        monthlyAuditDirectionsList = monthlyDirections,
        inspectionsInQuarter = qInspections,
        totalInspectionsYtd = inspectionReports.size,
        inspectionQuorumMetCount = quorumMetCount,
        inspectionHighRisk = inspHigh,
        inspectionMediumRisk = inspMed,
        inspectionLowRisk = inspLow,
        inspectionResolvedCount = inspResolved,
        inspectionHighlightsInQuarter = inspHighlights,
        summariesInQuarter = qSummaries,
        totalSummariesYtd = monthlyAuditSummaries.size,
        summaryHighlightsInQuarter = sumHighlights,
        courseReportsInQuarter = qCourses,
        totalCourseReportsYtd = courseInspectionReports.size,
        courseStudentsTotal = totalCourseStudents,
        courseMaleStudents = courseMale,
        courseFemaleStudents = courseFemale,
        trainingsInQuarter = qTrainings,
        totalTrainingsYtd = trainingReports.size,
        trainingMaleTotal = trainMale,
        trainingFemaleTotal = trainFemale,
        quarterIncome = qIncome,
        quarterExpense = qExpense,
        quarterNetBalance = qIncome - qExpense,
        quarterIncomeByCategory = qIncomeByCat,
        quarterExpenseByCategory = qExpenseByCat,
        quarterReceiptPhotoCount = qReceiptPhotoCount,
        ytdIncome = ytdIncome,
        ytdExpense = ytdExpense,
        gaApprovedBudget = settings.gaApprovedBudget,
        gaBudgetUtilizationPct = gaUtilPct,
        quarterUnplannedExpenseCount = qUnplannedCount,
        quarterUnsettledExpenseCount = qUnsettledCount,
        unplannedExpenseCount = unplannedCount,
        unsettledExpenseCount = unsettledCount,
        budgetRequestsInQuarterCount = qBudgetRequests.size,
        budgetApprovedCount = bApproved,
        budgetPendingCount = bPending,
        budgetRejectedCount = bRejected,
        budgetRequestedTotal = bRequestedTotal,
        fixedAssetsCount = fixedAssets.size,
        fixedAssetsHandoverSigned = fixedSigned,
        developmentAssetsCount = developmentAssets.size,
        developmentAssetsValueBirr = devValue,
        damagedOrMissingAssetsCount = damagedAssets,
        hasBreadActivityInQuarter = hasBreadActivity,
        breadReportsInQuarter = qBread.size,
        breadTotalIssued = breadIssued,
        breadGivenToNeedy = breadNeedy,
        breadSoldCount = breadSold,
        breadRevenueBirr = breadRev,
        breadDepositedBirr = breadDep,
        breadUnpaidDubeBirr = breadDube,
        teamMembersCount = teamRosters.size,
        broadcastsCount = broadcasts.size,
        teachingsCount = spiritualTeachings.size,
        strengths = strengths,
        recurringGaps = recurringGaps,
        nextQuarterActions = nextActions
    )
}

fun buildQuarterlyAuditPdfSections(analysis: QuarterlyAuditAnalysis): List<Pair<String, List<String>>> {
    val q = analysis.quarter
    val verdictBadge = when (analysis.overallVerdictLevel) {
        "good" -> "አጥጋቢ አፈጻጸም"
        "medium" -> "መካከለኛ / መሻሻል የሚሻ"
        else -> "አፋጣኝ ትኩረት የሚሻ"
    }
    return listOf(
        "1. የሩብ ዓመቱ ኦዲት አጠቃላይ መግለጫ (${q.amharicTitle})" to listOf(
            "የሪፖርት ጊዜ፡ ${q.amharicTitle} (${q.monthsLabel}) • ${analysis.fiscalYear}",
            "አጠቃላይ ደረጃ፡ $verdictBadge",
            "የኦዲት ውሳኔ (Audit Opinion)፡ ${analysis.overallVerdictAmharic}",
            "Q1–Q4 የሥራ ንጽጽር፡ " + analysis.trendPoints.joinToString(" | ") {
                "${it.quarter.shortLabel}: ዕቅድ ${it.monthlyPlansCount} • ኢንስፔክሽን ${it.inspectionsCount} • የተከናወኑ ተግባራት ${it.activePlanTasksCount}"
            }
        ),
        "2. የዓመቱ የድርጊት ዕቅድ ትንተና (Annual Action Plan — ${q.shortLabel})" to buildList {
            val totalCompleted = analysis.divisionScores.sumOf { it.completedCount }
            val totalInProgress = analysis.divisionScores.sumOf { it.inProgressCount }
            add("የተከናወኑ ሥራዎች (${q.shortLabel})፡ ${analysis.quarterTaskDetails.size} ተግባራት • አጠቃላይ የተጠናቀቁ $totalCompleted / ${analysis.totalStrategicTasks} • በሂደት ላይ $totalInProgress")
            add("የተጫኑ የ10ሩ ክፍላት ዓመታዊ ተግባርና በጀት ሰነዶች፡ ${analysis.tenDeptsAnnualPlanBudget.departmentsWithDocsCount}/10 ክፍላት (ጠቅላላ ሰነዶች ${analysis.annualDocsCount})")
            add("ንዑስ ክፍል | ጠቅላላ ተግባራት | የተጠናቀቁ | በሂደት ላይ | በ${q.shortLabel} የተሠሩ")
            analysis.divisionScores.forEach { d ->
                add(
                    "${d.divisionTitle} | ${d.taskCount} | ${d.completedCount} | ${d.inProgressCount} | ${d.quarterActiveCount}"
                )
            }
            add("በ${q.shortLabel} (${q.monthsLabel}) ብቻ የተከናወኑ የዓመቱ ዕቅድ ዝርዝር ሥራዎች (${analysis.quarterTaskDetails.size} ተግባራት)፡")
            if (analysis.quarterTaskDetails.isEmpty()) {
                add("በ${q.shortLabel} ውስጥ የተመዘገበ የዓመቱ ዕቅድ ክንውን የለም።")
            } else {
                add("ኮድ | የታቀደው ሥራ | ሁኔታ | መለኪያ / የተከናወነው ሥራ")
                analysis.quarterTaskDetails.forEach { task ->
                    val noteSuffix = if (task.notes.isNotBlank()) " — ${task.notes}" else ""
                    add(
                        "${task.taskCode} | ${task.titleAmharic} | ${planStatusLabelAmharic(task.status)} | ${task.kpiMetric.ifBlank { "መደበኛ" }}$noteSuffix"
                    )
                }
            }
        },
        "3. የወርሐዊ ድርጊት ዕቅዶች ትንተና (${q.monthsLabel})" to buildList {
            add("በ${q.shortLabel} የቀረቡ ወርሐዊ ዕቅዶች፡ ${analysis.monthlyPlansInQuarter.size} (ዓመታዊ ጠቅላላ ${analysis.totalMonthlyPlansYtd})")
            add("የተጠናቀቁ/የተገመገሙ፡ ${analysis.monthlyCompletedOrReviewed}/${analysis.monthlyPlansInQuarter.size} | የታቀደ በጀት፡ ${MediaAndExportUtils.formatBirr(analysis.monthlyPlannedBudgetTotal)}")
            add("ክፍል / ጽሕፈት ቤት | ዓመታዊ ሰነድ | የ${q.shortLabel} ወርሐዊ ዕቅድ | ሁኔታ | የተመደበ በጀት")
            analysis.departmentCoverages.forEach { dep ->
                val tag = if (dep.isSecretariat) "${dep.deptName} (የበላይ አስተዳዳሪ)" else dep.deptName
                val depStatus = if (dep.monthlyPlansInQuarter > 0) "ቀርቧል (${dep.monthlyPlansInQuarter})" else "አልገባም"
                add(
                    "$tag | ${dep.annualDocsCount} | ${dep.monthlyPlansInQuarter} | $depStatus | ${MediaAndExportUtils.formatBirr(dep.allocatedBudget)}"
                )
            }
            if (analysis.monthlyChallengesList.isNotEmpty()) {
                add("በወርሐዊ ዕቅዶች የተነሱ ተግዳሮቶች፡ " + analysis.monthlyChallengesList.joinToString(" • "))
            }
        },
        "4. የክዋኔ ኦዲት ሥራዎች በ3 ወር ውስጥ (ኢንስፔክሽን፣ ማጠቃለያ፣ ኮርስ እና ስልጠና)" to buildList {
            add("የስብሰባ ኢንስፔክሽን ቅጾች፡ በ${q.shortLabel} ${analysis.inspectionsInQuarter.size} (ዓመታዊ ድምር ${analysis.totalInspectionsYtd}) | ምልዓተ ጉባኤ የተሟላ፡ ${analysis.inspectionQuorumMetCount}")
            add("የስጋት ክፍፍል፡ ከፍተኛ ${analysis.inspectionHighRisk} | መካከለኛ ${analysis.inspectionMediumRisk} | ዝቅተኛ ${analysis.inspectionLowRisk} | የተዘጉ ${analysis.inspectionResolvedCount}")
            analysis.inspectionHighlightsInQuarter.forEach { add("• $it") }
            add("የወርሐዊ ኦዲት ማጠቃለያ ሪፖርቶች፡ በ${q.shortLabel} ${analysis.summariesInQuarter.size} (ዓመታዊ ድምር ${analysis.totalSummariesYtd})")
            analysis.summaryHighlightsInQuarter.forEach { add("• $it") }
            add("የኮርስ መርሃግብር ኢንስፔክሽን፡ በ${q.shortLabel} ${analysis.courseReportsInQuarter.size} (ዓመታዊ ድምር ${analysis.totalCourseReportsYtd}) | ተማሪዎች፡ ${analysis.courseStudentsTotal} (ወንድ ${analysis.courseMaleStudents} / ሴት ${analysis.courseFemaleStudents})")
            if (analysis.trainingsInQuarter.isNotEmpty()) {
                add("የስልጠና ሪፖርቶች (${q.shortLabel})፡ ${analysis.trainingsInQuarter.size} ስልጠናዎች | ተሳታፊዎች ${analysis.trainingMaleTotal + analysis.trainingFemaleTotal} (ወንድ ${analysis.trainingMaleTotal} / ሴት ${analysis.trainingFemaleTotal})")
                analysis.trainingsInQuarter.forEachIndexed { idx, tr ->
                    add("   ${idx + 1}. ${tr.trainingTitle} (${tr.trainingDate}) • አዘጋጅ ${tr.organizerDepartment.ifBlank { "—" }} • አሰልጣኝ ${tr.trainerName.ifBlank { "—" }} • ተሳታፊ ${tr.maleParticipants + tr.femaleParticipants}")
                }
            }
        },
        "5. የፋይናንስ፣ በጀት እና ንብረት ኦዲት ሥራዎች በ3 ወር ውስጥ (${q.monthsLabel})" to buildList {
            add("የ${q.shortLabel} ገቢ፡ ${MediaAndExportUtils.formatBirr(analysis.quarterIncome)} | ወጪ፡ ${MediaAndExportUtils.formatBirr(analysis.quarterExpense)} | የተጣራ ቀሪ፡ ${MediaAndExportUtils.formatBirr(analysis.quarterNetBalance)} | የደረሰኝ ፎቶ፡ ${analysis.quarterReceiptPhotoCount}")
            if (analysis.quarterIncomeByCategory.isNotEmpty()) {
                add("የ${q.shortLabel} ገቢ ዝርዝር፡ " + analysis.quarterIncomeByCategory.joinToString(" • ") { "${it.first} (${MediaAndExportUtils.formatBirr(it.second)})" })
            }
            if (analysis.quarterExpenseByCategory.isNotEmpty()) {
                add("የ${q.shortLabel} ወጪ ዝርዝር፡ " + analysis.quarterExpenseByCategory.joinToString(" • ") { "${it.first} (${MediaAndExportUtils.formatBirr(it.second)})" })
            }
            add("ዓመታዊ ድምር (YTD) ገቢ፡ ${MediaAndExportUtils.formatBirr(analysis.ytdIncome)} | ወጪ፡ ${MediaAndExportUtils.formatBirr(analysis.ytdExpense)} | የጸደቀ የጠ/ጉ በጀት፡ ${MediaAndExportUtils.formatBirr(analysis.gaApprovedBudget)}")
            add("የፋይናንስ ዲሲፕሊን (${q.shortLabel} / YTD)፡ ከዕቅድ ውጭ ወጪዎች ${analysis.quarterUnplannedExpenseCount}/${analysis.unplannedExpenseCount} | ያልተወራረዱ ሰነዶች ${analysis.quarterUnsettledExpenseCount}/${analysis.unsettledExpenseCount}")
            add("የበጀት ጥያቄዎች፡ የጸደቁ ${analysis.budgetApprovedCount} | በመጠባበቅ ${analysis.budgetPendingCount} | ውድቅ ${analysis.budgetRejectedCount} | ጠቅላላ የተጠየቀ ${MediaAndExportUtils.formatBirr(analysis.budgetRequestedTotal)}")
            add("ቋሚ ንብረቶች፡ ${analysis.fixedAssetsCount} (ርክክብ የተፈረመ ${analysis.fixedAssetsHandoverSigned}) | የልማት/ክፍል ንብረት ቆጠራ፡ ${analysis.developmentAssetsCount} (ዋጋ ${MediaAndExportUtils.formatBirr(analysis.developmentAssetsValueBirr)}) | የተጎዱ/የጠፉ፡ ${analysis.damagedOrMissingAssetsCount}")
        },
        "6. የጾም ዳቦ (ልማት)፣ ቡድን፣ ማስታወቂያ እና መንፈሳዊ ትምህርቶች" to buildList {
            if (analysis.hasBreadActivityInQuarter) {
                add("የጾም ዳቦ (${q.shortLabel}፡ ${analysis.breadReportsInQuarter} ሪፖርቶች)፡ የወጣ ዳቦ ${analysis.breadTotalIssued} | ለተቸገሩ ${analysis.breadGivenToNeedy} | የተሸጠ ${analysis.breadSoldCount}")
                add("የዳቦ ፋይናንስ (${q.shortLabel})፡ ገቢ ${MediaAndExportUtils.formatBirr(analysis.breadRevenueBirr)} | ባንክ የገባ ${MediaAndExportUtils.formatBirr(analysis.breadDepositedBirr)} | ያልተሰበሰበ ነጋዴ ዱቤ ${MediaAndExportUtils.formatBirr(analysis.breadUnpaidDubeBirr)}")
            } else {
                add("በ${q.shortLabel} (${q.monthsLabel}) ውስጥ የተመዘገበ የጾም ዳቦ ልማት ሪፖርት የለም።")
            }
            add("የኦዲት ቡድን አባላት፡ ${analysis.teamMembersCount} | የተለጠፉ ማስታወቂያዎች፡ ${analysis.broadcastsCount} | መንፈሳዊ ትምህርቶች፡ ${analysis.teachingsCount}")
        },
        "7. ጠንካራ ጎኖች፣ ተደጋጋሚ ክፍተቶች እና የቀጣይ ሩብ ዓመት አቅጣጫ" to buildList {
            add("ጠንካራ ጎኖች፡")
            analysis.strengths.forEachIndexed { i, s -> add("${i + 1}. $s") }
            add("ተደጋጋሚ ክፍተቶችና ስጋቶች፡")
            analysis.recurringGaps.forEachIndexed { i, g -> add("${i + 1}. $g") }
            add("ለ${q.nextQuarterLabel()} የተሰጡ አቅጣጫዎች፡")
            analysis.nextQuarterActions.forEachIndexed { i, a -> add("${i + 1}. $a") }
        }
    )
}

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

    var viewMode by remember { mutableStateOf(0) } // 0 = Official PDF Form, 1 = Automated Analysis

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Official Header + Q1–Q4 Quarter Switcher
        item {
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
                                    contentDescription = null,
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
                        text = "በተመረጠው 3 ወር ውስጥ የክፍሉን አጠቃላይ ተግባራት ከክዋኔ ኦዲት (ዓመታዊና ወርሐዊ ዕቅድ፣ ስብሰባ ኢንስፔክሽን፣ ወርሐዊ ማጠቃለያ፣ ኮርስ፣ ስልጠና) እስከ ፋይናንስ፣ በጀት፣ ንብረት እና ልማት ሙሉ በሙሉ የሚተነትን ሪፖርት።",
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
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedQuarter = q }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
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

                    // Export Row: PDF, Word (DOCX), Excel (CSV)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val sections = buildQuarterlyAuditPdfSections(analysis)
                                val quarterAttachments = collectQuarterlyExportAttachments(
                                    quarter = selectedQuarter,
                                    analysis = analysis,
                                    annualDocuments = annualDocuments,
                                    budgetRequests = budgetRequests,
                                    financeLedger = financeLedger,
                                    breadDailyReports = breadDailyReports
                                )
                                val res = MediaAndExportUtils.exportTextSectionsAsPdf(
                                    context = context,
                                    fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.pdf",
                                    reportTitle = "የኦዲት ክፍል የ${selectedQuarter.amharicTitle} የተቀናጀ ሪፖርት",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = settings.leaderTitle,
                                    leaderName = settings.leaderNamePlaceholder,
                                    sections = sections,
                                    attachments = quarterAttachments
                                )
                                exportStatus = if (res.isSuccess) "የ${selectedQuarter.shortLabel} PDF ሪፖርት ተዘጋጅቷል።"
                                else "PDF መላክ አልተቻለም።"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val sections = buildQuarterlyAuditPdfSections(analysis)
                                val quarterAttachments = collectQuarterlyExportAttachments(
                                    quarter = selectedQuarter,
                                    analysis = analysis,
                                    annualDocuments = annualDocuments,
                                    budgetRequests = budgetRequests,
                                    financeLedger = financeLedger,
                                    breadDailyReports = breadDailyReports
                                )
                                val res = MediaAndExportUtils.exportTextSectionsAsDocx(
                                    context = context,
                                    fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.docx",
                                    reportTitle = "የኦዲት ክፍል የ${selectedQuarter.amharicTitle} የተቀናጀ ሪፖርት",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = settings.leaderTitle,
                                    leaderName = settings.leaderNamePlaceholder,
                                    sections = sections,
                                    attachments = quarterAttachments
                                )
                                exportStatus = if (res.isSuccess) "የ${selectedQuarter.shortLabel} Word (.docx) ሪፖርት ተዘጋጅቷል።"
                                else "Word መላክ አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Word", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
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
                                val res = MediaAndExportUtils.exportCsvAndShare(
                                    context = context,
                                    fileName = "WKU_Audit_Quarterly_${selectedQuarter.code}_${settings.fiscalYear}.csv",
                                    headers = headers,
                                    rows = rows,
                                    shareTitle = "የኦዲት ክፍል ${selectedQuarter.shortLabel} ሪፖርት (Excel/CSV)",
                                    reportTitle = "የኦዲት ክፍል ${selectedQuarter.amharicTitle} ሪፖርት",
                                    fiscalYear = settings.fiscalYear
                                )
                                exportStatus = if (res.isSuccess) "የ${selectedQuarter.shortLabel} Excel/CSV ፋይል ተዘጋጅቷል።"
                                else "CSV መላክ አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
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
                    onClick = { viewMode = 0 },
                    label = { Text("ይፋዊ ቅጽ (PDF)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quarterly_mode_official_pdf")
                )
                FilterChip(
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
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
                    fiscalYear = settings.fiscalYear
                )
            }
        } else {

        // 2. Recurring Q1 -> Q4 Comparison Strip & Verdict Card
        item {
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

                    // 4-Quarter Visual Strip (Task counts, Monthly plans & Inspections)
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
                                    .clickable { selectedQuarter = pt.quarter }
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

        // 3. Annual Action Plan (Strategic Tasks + 10 Dept Annual Docs)
        item {
            val totalCompletedTasks = analysis.divisionScores.sumOf { it.completedCount }
            val totalInProgressTasks = analysis.divisionScores.sumOf { it.inProgressCount }
            QuarterlySectionCard(
                title = "1. ዓመታዊ የድርጊት ዕቅድ ትንተና (Annual Action Plan)",
                subtitle = "በ${selectedQuarter.shortLabel} የተከናወኑ፡ ${analysis.quarterTaskDetails.size} • የተጠናቀቁ፡ $totalCompletedTasks / ${analysis.totalStrategicTasks} • በሂደት ላይ፡ $totalInProgressTasks",
                accentColor = LightPrimaryGreen
            ) {
                QuarterlySubPanel(
                    title = "የ10ሩ ክፍላት ዓመታዊ ሰነድ ሽፋን",
                    accentColor = LightPrimaryGreen
                ) {
                    QuarterlyMetricRow(
                        label = "ሰነድ ያስገቡ ክፍላት",
                        value = "${analysis.tenDeptsAnnualPlanBudget.departmentsWithDocsCount} / 10 ክፍላት",
                        valueColor = LightPrimaryGreen
                    )
                    QuarterlyMetricRow(
                        label = "ጠቅላላ የተጫኑ ሰነዶች",
                        value = "${analysis.annualDocsCount}"
                    )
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
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = div.divisionTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${div.completedCount}/${div.taskCount} ተጠናቅቀዋል",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = LightPrimaryGreen
                                )
                            }
                            QuarterlyMetricRow(
                                label = "በ${selectedQuarter.shortLabel} የተሠሩ ተግባራት",
                                value = "${div.quarterActiveCount} / ${div.taskCount}"
                            )
                            QuarterlyMetricRow(
                                label = "በሂደት ላይ ያሉ",
                                value = "${div.inProgressCount} ተግባራት"
                            )
                        }
                    }
                }

                // STRICT Quarter-Only Annual Plan Work Details (ONLY tasks executed in the selected quarter)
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
                    Surface(
                        color = LightPrimaryGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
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
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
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
                                    Text(
                                        text = "ማስታወሻ፡ ${task.notes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HeritageGoldDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Monthly Action Plans Analysis (for the Quarter's 3 Months)
        item {
            QuarterlySectionCard(
                title = "2. ወርሐዊ የድርጊት ዕቅዶች (${selectedQuarter.monthsLabel})",
                subtitle = "በ${selectedQuarter.shortLabel} የቀረቡ፡ ${analysis.monthlyPlansInQuarter.size} • ዓመታዊ ጠቅላላ፡ ${analysis.totalMonthlyPlansYtd}",
                accentColor = HeritageGoldDark
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QuarterlyMiniKpi("የቀረቡ ዕቅዶች", "${analysis.monthlyPlansInQuarter.size}", LightPrimaryGreen, Modifier.weight(1f))
                    QuarterlyMiniKpi("የተገመገሙ/ያለቁ", "${analysis.monthlyCompletedOrReviewed}/${analysis.monthlyPlansInQuarter.size}", HeritageGoldDark, Modifier.weight(1f))
                    QuarterlyMiniKpi("የታቀደ በጀት", MediaAndExportUtils.formatBirr(analysis.monthlyPlannedBudgetTotal), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = "የ10ሩ ክፍላት እና የጽሕፈት ቤት የ${selectedQuarter.shortLabel} ተሳትፎ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                analysis.departmentCoverages.forEach { dep ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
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
                    Text(
                        text = "በወርሐዊ ዕቅዶች የተመዘገቡ ዋና ተግዳሮቶች፡",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGoldDark
                    )
                    analysis.monthlyChallengesList.forEach { c ->
                        Text("• $c", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // 5. All Operational Audit Works: Inspection, Audit Summary, Course Inspection & Training Reports
        item {
            QuarterlySectionCard(
                title = "3. ክዋኔ ኦዲት፡ ኢንስፔክሽን፣ ወርሐዊ ማጠቃለያ፣ ኮርስ እና ስልጠና",
                subtitle = "በ${selectedQuarter.shortLabel} (${selectedQuarter.monthsLabel}) የተከናወኑ ሁሉም የክዋኔና ቁጥጥር ሥራዎች",
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QuarterlyMiniKpi("ስብሰባ ኢንስፔክሽን", "${analysis.inspectionsInQuarter.size} (YTD ${analysis.totalInspectionsYtd})", LightPrimaryGreen, Modifier.weight(1f))
                    QuarterlyMiniKpi("ወርሐዊ ማጠቃለያ", "${analysis.summariesInQuarter.size} (YTD ${analysis.totalSummariesYtd})", HeritageGoldDark, Modifier.weight(1f))
                    QuarterlyMiniKpi("ኮርስ ኢንስፔክሽን", "${analysis.courseReportsInQuarter.size} (YTD ${analysis.totalCourseReportsYtd})", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                QuarterlySubPanel(
                    title = "የስብሰባ ኢንስፔክሽን ስጋትና ምልዓተ ጉባኤ",
                    accentColor = LightPrimaryGreen
                ) {
                    QuarterlyMetricRow(
                        label = "ስጋት (ከፍተኛ / መካከለኛ / ዝቅተኛ)",
                        value = "${analysis.inspectionHighRisk} / ${analysis.inspectionMediumRisk} / ${analysis.inspectionLowRisk}",
                        valueColor = if (analysis.inspectionHighRisk > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    QuarterlyMetricRow(
                        label = "ምልዓተ ጉባኤ የተሟላ",
                        value = "${analysis.inspectionQuorumMetCount}"
                    )
                    QuarterlyMetricRow(
                        label = "የተዘጉ ቅጾች",
                        value = "${analysis.inspectionResolvedCount}"
                    )
                }
                QuarterlySubPanel(
                    title = "የኮርስ ተሳታፊ ተማሪዎች (${selectedQuarter.shortLabel})",
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    QuarterlyMetricRow(
                        label = "ጠቅላላ ተማሪዎች",
                        value = "${analysis.courseStudentsTotal}"
                    )
                    QuarterlyMetricRow(
                        label = "ወንድ / ሴት",
                        value = "${analysis.courseMaleStudents} / ${analysis.courseFemaleStudents}"
                    )
                }
                if (analysis.inspectionHighlightsInQuarter.isNotEmpty()) {
                    QuarterlySubPanel(
                        title = "በ${selectedQuarter.shortLabel} የተመዘገቡ የስብሰባ ኢንስፔክሽኖች",
                        accentColor = LightPrimaryGreen
                    ) {
                        analysis.inspectionHighlightsInQuarter.forEach { hl ->
                            Text("• $hl", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (analysis.summaryHighlightsInQuarter.isNotEmpty()) {
                    QuarterlySubPanel(
                        title = "በ${selectedQuarter.shortLabel} የተመዘገቡ ወርሐዊ ማጠቃለያዎች",
                        accentColor = HeritageGoldDark
                    ) {
                        analysis.summaryHighlightsInQuarter.forEach { hl ->
                            Text("• $hl", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (analysis.trainingsInQuarter.isNotEmpty()) {
                    val totalTrainees = analysis.trainingMaleTotal + analysis.trainingFemaleTotal
                    QuarterlySubPanel(
                        title = "የስልጠና ሪፖርቶች (${analysis.trainingsInQuarter.size} • ተሳታፊ $totalTrainees)",
                        accentColor = MaterialTheme.colorScheme.primary
                    ) {
                        QuarterlyMetricRow(
                            label = "ወንድ / ሴት ተሳታፊዎች",
                            value = "${analysis.trainingMaleTotal} / ${analysis.trainingFemaleTotal}"
                        )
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

        // 6. Finance, Budget & Assets Works (Full 3-Month Financial Scope)
        item {
            QuarterlySectionCard(
                title = "4. ፋይናንስ፣ በጀት እና ንብረት ኦዲት (${selectedQuarter.shortLabel})",
                subtitle = "የ3 ወሩ ዝርዝር ገቢ፣ ወጪ፣ የበጀት አጠቃቀም፣ የበጀት ጥያቄዎች እና ንብረት ቆጠራ",
                accentColor = LightPrimaryGreen
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QuarterlyMiniKpi("${selectedQuarter.shortLabel} ገቢ", MediaAndExportUtils.formatBirr(analysis.quarterIncome), LightPrimaryGreen, Modifier.weight(1f))
                    QuarterlyMiniKpi("${selectedQuarter.shortLabel} ወጪ", MediaAndExportUtils.formatBirr(analysis.quarterExpense), AlertCrimson, Modifier.weight(1f))
                    QuarterlyMiniKpi("የ${selectedQuarter.shortLabel} ቀሪ", MediaAndExportUtils.formatBirr(analysis.quarterNetBalance), if (analysis.quarterNetBalance >= 0.0) LightPrimaryGreen else AlertCrimson, Modifier.weight(1f))
                }

                if (analysis.quarterIncomeByCategory.isNotEmpty()) {
                    QuarterlySubPanel(
                        title = "የ${selectedQuarter.shortLabel} ገቢ በዓይነት",
                        accentColor = LightPrimaryGreen
                    ) {
                        analysis.quarterIncomeByCategory.forEach { (cat, amt) ->
                            QuarterlyMetricRow(
                                label = cat,
                                value = MediaAndExportUtils.formatBirr(amt),
                                valueColor = LightPrimaryGreen
                            )
                        }
                    }
                }

                if (analysis.quarterExpenseByCategory.isNotEmpty()) {
                    QuarterlySubPanel(
                        title = "የ${selectedQuarter.shortLabel} ወጪ በዓይነት",
                        accentColor = AlertCrimson
                    ) {
                        analysis.quarterExpenseByCategory.forEach { (cat, amt) ->
                            QuarterlyMetricRow(
                                label = cat,
                                value = MediaAndExportUtils.formatBirr(amt),
                                valueColor = AlertCrimson
                            )
                        }
                    }
                }

                QuarterlySubPanel(
                    title = "ዓመታዊ ድምር (YTD)",
                    accentColor = LightPrimaryGreen
                ) {
                    QuarterlyMetricRow(
                        label = "ዓመታዊ ጠቅላላ ገቢ",
                        value = MediaAndExportUtils.formatBirr(analysis.ytdIncome),
                        valueColor = LightPrimaryGreen
                    )
                    QuarterlyMetricRow(
                        label = "ዓመታዊ ጠቅላላ ወጪ",
                        value = MediaAndExportUtils.formatBirr(analysis.ytdExpense)
                    )
                    QuarterlyMetricRow(
                        label = "የጸደቀ የጠ/ጉ በጀት",
                        value = MediaAndExportUtils.formatBirr(analysis.gaApprovedBudget)
                    )
                }

                val hasFinanceAlerts = analysis.quarterUnplannedExpenseCount + analysis.quarterUnsettledExpenseCount > 0
                QuarterlySubPanel(
                    title = "የፋይናንስ ዲሲፕሊን",
                    accentColor = if (hasFinanceAlerts) AlertCrimson else MaterialTheme.colorScheme.primary
                ) {
                    QuarterlyMetricRow(
                        label = "በ${selectedQuarter.shortLabel} ከዕቅድ ውጭ ወጪ",
                        value = "${analysis.quarterUnplannedExpenseCount} (YTD ${analysis.unplannedExpenseCount})",
                        valueColor = if (analysis.quarterUnplannedExpenseCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    QuarterlyMetricRow(
                        label = "ያልተወራረደ ደረሰኝ",
                        value = "${analysis.quarterUnsettledExpenseCount} (YTD ${analysis.unsettledExpenseCount})",
                        valueColor = if (analysis.quarterUnsettledExpenseCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    QuarterlyMetricRow(
                        label = "የተያያዙ ደረሰኝ ፎቶዎች",
                        value = "${analysis.quarterReceiptPhotoCount}"
                    )
                }

                QuarterlySubPanel(
                    title = "የበጀት ጥያቄዎች (${selectedQuarter.shortLabel}፡ ${analysis.budgetRequestsInQuarterCount})",
                    accentColor = HeritageGoldDark
                ) {
                    QuarterlyMetricRow(
                        label = "የጸደቁ",
                        value = "${analysis.budgetApprovedCount}",
                        valueColor = LightPrimaryGreen
                    )
                    QuarterlyMetricRow(
                        label = "በመጠባበቅ ላይ",
                        value = "${analysis.budgetPendingCount}",
                        valueColor = HeritageGoldDark
                    )
                    QuarterlyMetricRow(
                        label = "ውድቅ የተደረጉ",
                        value = "${analysis.budgetRejectedCount}",
                        valueColor = if (analysis.budgetRejectedCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    QuarterlyMetricRow(
                        label = "ጠቅላላ የተጠየቀ መጠን",
                        value = MediaAndExportUtils.formatBirr(analysis.budgetRequestedTotal)
                    )
                }

                QuarterlySubPanel(
                    title = "ንብረት ቆጠራ",
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    QuarterlyMetricRow(
                        label = "ቋሚ ንብረት",
                        value = "${analysis.fixedAssetsCount} (ርክክብ ${analysis.fixedAssetsHandoverSigned})"
                    )
                    QuarterlyMetricRow(
                        label = "የክፍላት ንብረት",
                        value = "${analysis.developmentAssetsCount} (${MediaAndExportUtils.formatBirr(analysis.developmentAssetsValueBirr)})"
                    )
                    QuarterlyMetricRow(
                        label = "የተጎዱ / የጠፉ",
                        value = "${analysis.damagedOrMissingAssetsCount}",
                        valueColor = if (analysis.damagedOrMissingAssetsCount > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 7. Conditional Fasting Bread, Team, Broadcasts & Spiritual Teachings
        item {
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
                    QuarterlySubPanel(
                        title = "የጾም ዳቦ ልማት (${analysis.breadReportsInQuarter} ሪፖርቶች)",
                        accentColor = HeritageGoldDark
                    ) {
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

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QuarterlyMiniKpi("የኦዲት ቡድን አባላት", "${analysis.teamMembersCount}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    QuarterlyMiniKpi("ማስታወቂያዎች", "${analysis.broadcastsCount}", HeritageGoldDark, Modifier.weight(1f))
                    QuarterlyMiniKpi("መንፈሳዊ ትምህርቶች", "${analysis.teachingsCount}", LightPrimaryGreen, Modifier.weight(1f))
                }
            }
        }

        // 8. Strengths, Recurring Gaps & Next-Quarter Action Plan
        item {
            QuarterlySectionCard(
                title = "6. የ${selectedQuarter.shortLabel} ጠንካራ ጎኖች፣ ተደጋጋሚ ክፍተቶች እና የቀጣይ 3 ወር አቅጣጫ",
                subtitle = "ለ${selectedQuarter.nextQuarterLabel()} የተቀመጡ የኦዲት ምክረ ሐሳቦች",
                accentColor = LightPrimaryGreen
            ) {
                QuarterlySubPanel(
                    title = "ጠንካራ ጎኖች",
                    accentColor = LightPrimaryGreen
                ) {
                    analysis.strengths.forEach { s ->
                        Text("• $s", style = MaterialTheme.typography.bodySmall)
                    }
                }

                QuarterlySubPanel(
                    title = "ተደጋጋሚ ክፍተቶችና ስጋቶች",
                    accentColor = AlertCrimson
                ) {
                    analysis.recurringGaps.forEach { g ->
                        Text("• $g", style = MaterialTheme.typography.bodySmall)
                    }
                }

                QuarterlySubPanel(
                    title = "ለ${selectedQuarter.nextQuarterLabel()} የድርጊት አቅጣጫ",
                    accentColor = HeritageGoldDark
                ) {
                    analysis.nextQuarterActions.forEachIndexed { idx, a ->
                        Text("${idx + 1}. $a", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun QuarterlySubPanel(
    title: String,
    accentColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = accentColor.copy(alpha = 0.05f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            content()
        }
    }
}

@Composable
private fun QuarterlyMetricRow(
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
            color = valueColor
        )
    }
}

@Composable
private fun QuarterlySectionCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun QuarterlyMiniKpi(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun collectQuarterlyExportAttachments(
    quarter: AuditQuarter,
    analysis: QuarterlyAuditAnalysis,
    annualDocuments: List<DepartmentAnnualDocument>,
    budgetRequests: List<BudgetRequest>,
    financeLedger: List<FinanceLedgerEntry>,
    breadDailyReports: List<BreadDailyReport>
): List<ExportAttachment> = buildList {
    analysis.monthlyPlansInQuarter
        .filter { it.attachmentBase64.isNotBlank() }
        .forEach { p ->
            add(
                ExportAttachment(
                    label = "${p.departmentName} — ${p.monthAmharic} ወርሐዊ ዕቅድ",
                    category = "ወርሐዊ የድርጊት ዕቅድ (${quarter.shortLabel})",
                    dateLabel = p.preparedDate.ifBlank { p.monthAmharic },
                    fileName = "monthly_plan_${p.id.ifBlank { p.monthAmharic }}.jpg",
                    base64Image = p.attachmentBase64,
                    notes = p.monthlyObjective.ifBlank { p.activityTitle }
                )
            )
        }
    analysis.trainingsInQuarter
        .filter { it.attachmentBase64.isNotBlank() }
        .forEach { tr ->
            add(
                ExportAttachment(
                    label = "የስልጠና ሪፖርት — ${tr.trainingTitle}",
                    category = "የስልጠና ሪፖርት (${quarter.shortLabel})",
                    dateLabel = tr.trainingDate.ifBlank { quarter.shortLabel },
                    fileName = "training_${tr.id.ifBlank { tr.trainingDate }}.jpg",
                    base64Image = tr.attachmentBase64,
                    notes = "${tr.organizerDepartment} • ተሳታፊ ${tr.maleParticipants + tr.femaleParticipants}"
                )
            )
        }
    budgetRequests
        .filter {
            (detectQuarterFromText(it.minutesRef) == quarter || detectQuarterFromText(it.lineItem) == quarter || detectQuarterFromText(it.purpose) == quarter) &&
                it.docPhotoBase64.isNotBlank()
        }
        .forEach { br ->
            add(
                ExportAttachment(
                    label = "የበጀት ጥያቄ — ${br.departmentName} (${br.lineItem})",
                    category = "የበጀት ጥያቄ (${quarter.shortLabel})",
                    dateLabel = br.minutesRef.ifBlank { quarter.shortLabel },
                    fileName = "budget_req_${br.id.ifBlank { br.departmentId }}.jpg",
                    base64Image = br.docPhotoBase64,
                    notes = MediaAndExportUtils.formatBirr(br.requestedAmount)
                )
            )
        }
    financeLedger
        .filter { detectQuarterFromText(it.entryDate) == quarter && it.receiptPhotoBase64.isNotBlank() }
        .forEach { e ->
            add(
                ExportAttachment(
                    label = "${e.category} — ${e.departmentName}",
                    category = "የፋይናንስ ደረሰኝ (${quarter.shortLabel})",
                    dateLabel = e.entryDate,
                    fileName = "receipt_${e.id.ifBlank { e.entryDate }}.jpg",
                    base64Image = e.receiptPhotoBase64,
                    notes = MediaAndExportUtils.formatBirr(e.amount)
                )
            )
        }
    if (analysis.hasBreadActivityInQuarter) {
        breadDailyReports
            .filter {
                (detectQuarterFromText(it.monthLabel) == quarter || detectQuarterFromText(it.reportDate) == quarter) &&
                    it.depositSlipBase64.isNotBlank()
            }
            .forEach { b ->
                add(
                    ExportAttachment(
                        label = "የጾም ዳቦ ባንክ ገቢ ደረሰኝ (${b.reportDate})",
                        category = "የጾም ዳቦ (${quarter.shortLabel})",
                        dateLabel = b.reportDate,
                        fileName = "bread_slip_${b.id.ifBlank { b.reportDate }}.jpg",
                        base64Image = b.depositSlipBase64,
                        notes = MediaAndExportUtils.formatBirr(b.bankDepositedBirr)
                    )
                )
            }
    }
    annualDocuments.forEach { d ->
        add(
            ExportAttachment(
                label = "${d.departmentName} — ${d.documentTitle}",
                category = "ዓመታዊ ተግባርና በጀት ሰነድ",
                dateLabel = d.fiscalYear,
                fileName = d.fileName,
                base64Image = "",
                notes = "የተመደበ በጀት ${MediaAndExportUtils.formatBirr(d.allocatedBudgetBirr)}"
            )
        )
    }
}


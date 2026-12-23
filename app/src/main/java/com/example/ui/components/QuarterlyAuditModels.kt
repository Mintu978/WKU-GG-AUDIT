package com.example.ui.components

import com.example.data.model.CourseInspectionReport
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.MonthlyAuditSummaryReport
import com.example.data.model.TrainingReport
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

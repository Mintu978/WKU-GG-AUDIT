package com.example.ui.components

import com.example.data.model.BreadDailyReport
import com.example.data.model.BreadMerchantLog
import com.example.data.model.BudgetRequest
import com.example.data.model.CourseInspectionReport
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.DevelopmentAsset
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.FinanceLedgerEntry
import com.example.data.model.FixedAsset
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.MonthlyAuditSummaryReport
import com.example.data.model.SeedData
import com.example.data.model.StrategicPlanTask
import com.example.data.model.SystemSettings
import com.example.data.model.TrainingReport
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.MediaAndExportUtils
import java.util.Locale

enum class EotcReportingPeriod(
    val amharic: String,
    val english: String,
    val defaultDateWindowAmharic: String
) {
    Q1("1ኛ ሩብ ዓመት", "Q1 Report", "መስከረም 1 – ኅዳር 30"),
    Q2("2ኛ ሩብ ዓመት", "Q2 Report", "ታኅሣሥ 1 – የካቲት 30"),
    Q3("3ኛ ሩብ ዓመት", "Q3 Report", "መጋቢት 1 – ግንቦት 30"),
    Q4("4ኛ ሩብ ዓመት", "Q4 Report", "ሰኔ 1 – ጳጉሜ 5"),
    SEMI_ANNUAL("መንፈቅ ዓመት", "Semi-Annual", "መስከረም 1 – የካቲት 30"),
    ANNUAL_FINAL("ዓመታዊ የመጨረሻ ሪፖርት", "Annual Final Report", "መስከረም 1 – ጳጉሜ 5")
}

enum class EotcAuditOpinion(
    val amharic: String,
    val english: String,
    val description: String
) {
    UNQUALIFIED(
        amharic = "ያለ ቅድመ ሁኔታ ተቀባይነት ያለው",
        english = "Unqualified (Clean)",
        description = "የግቢ ጉባኤው የፋይናንስ፣ ንብረትና የ10ሩ ክፍላት አገልግሎት አፈጻጸም በቃለ ዓዋዲ፣ በማኅበረ ቅዱሳን ደንብና በጸደቀው በጀት መሠረት በአግባቡ ተከናውኗል።"
    ),
    QUALIFIED(
        amharic = "በቅድመ ሁኔታ ተቀባይነት ያለው",
        english = "Qualified Opinion",
        description = "አጠቃላይ አገልግሎቱና የሒሳብ አያያዙ ተቀባይነት ያለው ሆኖ ከዚህ በታች የተጠቀሱ የፋይናንስ፣ የዱቤና የኢንስፔክሽን ግኝቶች የማስተካከያ እርምጃ ያስፈልጋቸዋል።"
    ),
    ADVERSE(
        amharic = "አስቸኳይ እርምት የሚያስፈልገው",
        english = "Adverse / Action Required",
        description = "ጉልህ የሆኑ የበጀት/ደረሰኝ፣ የተሰብሳቢ ዱቤ ወይም የቃለ ዓዋዲና ዕቅድ አፈጻጸም ክፍተቶች በመታየታቸው አስቸኳይ የጠቅላላ ጉባኤ ውሳኔ ያስፈልጋል።"
    )
}

data class DepartmentAuditObservation(
    val strengths: String = "",
    val gaps: String = "",
    val solutions: String = ""
)

enum class PlanAlignmentLevel(val labelAmharic: String) {
    ALIGNED("ከዕቅዱ ጋር የተጣጣመ"),
    NEEDS_FOLLOWUP("ክትትል የሚያስፈልገው"),
    CRITICAL_GAP("ጉልህ ክፍተት ያለበት")
}

/**
 * Full end-to-end audit workflow relation for one of the 10 Gibi Gubae departments:
 * Annual Plan Docs -> Monthly Action Plans -> Official Inspection Form Findings -> Budget Requests -> Actual Budget Use.
 */
data class DepartmentWorkflowRelation(
    val department: GibiGubaeDepartment,
    val annualDocuments: List<DepartmentAnnualDocument>,
    val strategicTasks: List<StrategicPlanTask>,
    val monthlyPlans: List<MonthlyActionPlan>,
    val inspections: List<InspectionReport>,
    val budgetRequests: List<BudgetRequest>,
    val expenseEntries: List<FinanceLedgerEntry>
) {
    val annualPlanBudget: Double
        get() {
            val fromDocs = annualDocuments.sumOf { it.allocatedBudgetBirr }
            return when {
                fromDocs > 0.0 -> fromDocs
                department.allocatedBudget > 0.0 -> department.allocatedBudget
                else -> monthlyPlannedBudgetTotal
            }
        }

    val monthlyPlannedBudgetTotal: Double
        get() = monthlyPlans.sumOf { it.plannedBudget }

    val avgMonthlyProgressPercent: Double
        get() = if (monthlyPlans.isNotEmpty()) {
            monthlyPlans.map { it.actualProgressPercent }.average()
        } else {
            department.executionPercent
        }

    val effectiveExecutionPercent: Double
        get() = when {
            monthlyPlans.isNotEmpty() && department.executionPercent > 0.0 ->
                (department.executionPercent + avgMonthlyProgressPercent) / 2.0
            monthlyPlans.isNotEmpty() -> avgMonthlyProgressPercent
            else -> department.executionPercent
        }

    val requestedBudgetTotal: Double
        get() = budgetRequests.sumOf { it.requestedAmount }

    val approvedRequestTotal: Double
        get() = budgetRequests.filter { it.status == "approved" }.sumOf { it.requestedAmount }

    val pendingRequestCount: Int
        get() = budgetRequests.count { it.status == "pending" }

    val approvedRequestCount: Int
        get() = budgetRequests.count { it.status == "approved" }

    val rejectedRequestCount: Int
        get() = budgetRequests.count { it.status == "rejected" }

    val actualBudgetUsed: Double
        get() {
            val ledgerSpent = expenseEntries.sumOf { it.amount }
            return maxOf(ledgerSpent, department.spentBudget)
        }

    val remainingBudget: Double
        get() = annualPlanBudget - actualBudgetUsed

    val budgetUtilizationPercent: Double
        get() = if (annualPlanBudget > 0.0) (actualBudgetUsed / annualPlanBudget * 100.0) else 0.0

    val unplannedExpenseCount: Int
        get() = expenseEntries.count { it.unplannedFlag }

    val unsettledExpenseCount: Int
        get() = expenseEntries.count { !it.settledFlag }

    val highRiskInspectionCount: Int
        get() = inspections.count { it.riskRating == "high" }

    val unsatisfactoryInspectionCount: Int
        get() = inspections.count { it.overallAuditRating == "unsatisfactory" }

    val quorumMetCount: Int
        get() = inspections.count { it.quorumMet }

    val alignmentLevel: PlanAlignmentLevel
        get() {
            val overBudget = annualPlanBudget > 0.0 && actualBudgetUsed > annualPlanBudget
            return when {
                highRiskInspectionCount > 0 || unsatisfactoryInspectionCount > 0 || overBudget ->
                    PlanAlignmentLevel.CRITICAL_GAP
                effectiveExecutionPercent < 65.0 ||
                    inspections.any { it.overallAuditRating == "needs_improvement" || it.riskRating == "medium" } ||
                    unplannedExpenseCount > 0 ->
                    PlanAlignmentLevel.NEEDS_FOLLOWUP
                else -> PlanAlignmentLevel.ALIGNED
            }
        }
}

data class MkBalanceSheetInput(
    val commercialBankBirr: String = "0",
    val otherBankBirr: String = "0",
    val cashOnHandBirr: String = "0",
    val investmentSavingsBirr: String = "0",
    val receivablesBirr: String = "0",
    val fixedAssetBookValueBirr: String = "0",
    val payablesBirr: String = "0",
    val openingCapitalBirr: String = "0",
    val breadAdminCostBirr: String = "0"
) {
    val commercialBank: Double get() = commercialBankBirr.toDoubleOrNull() ?: 0.0
    val otherBank: Double get() = otherBankBirr.toDoubleOrNull() ?: 0.0
    val cashOnHand: Double get() = cashOnHandBirr.toDoubleOrNull() ?: 0.0
    val investmentSavings: Double get() = investmentSavingsBirr.toDoubleOrNull() ?: 0.0
    val receivables: Double get() = receivablesBirr.toDoubleOrNull() ?: 0.0
    val fixedAssetBookValue: Double get() = fixedAssetBookValueBirr.toDoubleOrNull() ?: 0.0
    val payables: Double get() = payablesBirr.toDoubleOrNull() ?: 0.0
    val openingCapital: Double get() = openingCapitalBirr.toDoubleOrNull() ?: 0.0
    val breadAdminCost: Double get() = breadAdminCostBirr.toDoubleOrNull() ?: 0.0

    val totalCurrentAssets: Double
        get() = commercialBank + otherBank + cashOnHand + investmentSavings + receivables

    val totalAssets: Double
        get() = totalCurrentAssets + fixedAssetBookValue

    val receivableToAssetsPct: Double
        get() = if (totalAssets > 0.0) (receivables / totalAssets) * 100.0 else 0.0

    val isReceivableHighRisk: Boolean
        get() = receivables > 0.0 && receivableToAssetsPct >= 20.0

    fun netCapital(netIncomeOverExpense: Double): Double = openingCapital + netIncomeOverExpense

    fun totalLiabilitiesAndCapital(netIncomeOverExpense: Double): Double =
        payables + netCapital(netIncomeOverExpense)
}

object MkReportTextDefaults {
    const val INVOCATION = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!!!"
    const val CLOSING_BLESSING = "ረድኤተ እግዚአብሔር አይለየን፡፡"

    val TOC_ITEMS = listOf(
        "1. መግቢያ",
        "2. የክፍሉ ዕቅድ አፈጻጸም",
        "3. የ10ሩ ክፍላት ዕቅድና ኢንስፔክሽን",
        "4. የፋይናንስና በጀት ሪፖርት",
        "5. አስተያየት፣ ፊርማና መዝጊያ"
    )

    val METHODOLOGY_ITEMS = listOf(
        "ቼክ ሊስት በማዘጋጀት",
        "የዓመቱ ዕቅድና ወርሃዊ የድርጊት ዕቅድ ትስስር በማየት",
        "በሥራ አስፈጻሚና በክፍላት ስብሰባ በመገኘት",
        "የኢንስፔክሽን ቅጽ፣ የወርሃዊ ማጠቃለያ ሪፖርትና የኮርስ ኢንስፔክሽን ትንተና በማድረግ",
        "የበጀት ጥያቄና ወጪ ደረሰኝ ኦዲት በማድረግ",
        "የተለያዩ ቃለ ጉባኤ በማየት"
    )

    const val DEFAULT_INTRODUCTION =
        "ማኅበረ ቅዱሳን ከተመሠረተበት ጊዜ ጀምሮ ለቅድስት ቤተ ክርስቲያን ዘርፈ ብዙ አገልግሎቶችን በመስጠት ላይ ይገኛል። የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል የግቢ ጉባኤው 10ሩ ክፍላት በዓመታዊ ዕቅዳቸውና በተከፋፈለው ወርሃዊ የድርጊት ዕቅድ፣ በቃለ ዓዋዲና በማኅበሩ ደንብ መሠረት አገልግሎታቸውን እንዲፈጽሙ ድጋፍና ኢንስፔክሽን ያደርጋል። በዚህ ሪፖርት የክፍሉ ዕቅድ አፈጻጸም፣ የ10ሩ ክፍላት ዕቅድ–ወርሃዊ ድርጊት–ኢንስፔክሽን ምዘና እንዲሁም ከዓመቱ ዕቅድ በጀት፣ ከበጀት ጥያቄዎችና ከወጪ አጠቃቀም የተዘጋጀ የፋይናንስ ሪፖርት ለጠቅላላ ጉባኤው ቀርቧል።"

    const val DEFAULT_ADDITIONAL_ACTIVITIES =
        "• ለክፍሉ አባላትና ለ10ሩ ክፍላት ተወካዮች የኦዲትና የሒሳብ አያያዝ ግንዛቤ መስጠት\n" +
            "• በሥራ አስፈጻሚና በክፍላት መደበኛ ስብሰባዎች ተገኝቶ የቃለ ጉባኤና የምልዓተ ጉባኤ ክትትል ማድረግ\n" +
            "• በግቢ ጉባኤው የመስክ ቅኝትና የፈረቃ ርክክብ ቁጥጥር ማካሄድ"

    const val DEFAULT_DEPT_CHALLENGES =
        "• የክፍላት ወርሃዊ ሪፖርቶችና ደረሰኞች በተቀመጠው ቀነ ገደብ አለመቅረብ\n" +
            "• የአገልጋዮች የፈተናና የጊዜ መጣበብ ምክንያት በአንዳንድ ቅኝቶች ላይ የተሳትፎ መቀነስ"

    const val DEFAULT_DEPT_SOLUTIONS =
        "• ወርሃዊ የኦዲት ቼክ ሊስትና የጊዜ ሠሌዳ ቀድሞ ለ10ሩ ክፍላት በማሳወቅ ክትትልን ማጠናከር\n" +
            "• ዲጂታል የመዝገብና ደረሰኝ አያያዝን በየክፍሉ ተግባራዊ ማድረግ"

    const val DEFAULT_CROSS_CUTTING_GAPS =
        "• የአባላት አገልግሎት ተሳትፎና የመረጃ ልውውጥ በሁሉም ንዑሳን ክፍላት እኩል አለመሆን\n" +
            "• ከዓመቱ ዕቅድ የተከፋፈለ ወርሃዊ የድርጊት ዕቅድ አፈጻጸምና ቃለ ጉባኤ አያያዝ ላይ የሚታዩ ክፍተቶች\n" +
            "• የቋሚ ንብረት ርክክብ ሰነዶችና የወጪ ደረሰኝ ማወራረድ በወቅቱ አለመጠናቀቅ"

    const val DEFAULT_NEXT_DIRECTIONS =
        "• በጽሕፈት ቤትና በሁሉም 10ሩ ክፍላት የዓመቱ ዕቅድ ወደ ወርሃዊ የድርጊት ዕቅድ ተከፋፍሎ በኢንስፔክሽን እንዲገመገም ማጠናከር\n" +
            "• ሁሉም ወጪዎች በጸደቀው የዓመቱ በጀት፣ የበጀት ጥያቄና ቃለ ጉባኤ ብቻ እንዲፈጸሙ የቅድመ-ኦዲት ቁጥጥር ማጠናከር\n" +
            "• የዓመት መጨረሻ ቋሚና የክፍላት ንብረት ርክክብ ከፈረቃ መጠናቀቅ በፊት እንዲዘጋ ማድረግ"

    fun defaultCrossCuttingGaps(hasBreadData: Boolean): String = if (hasBreadData) {
        DEFAULT_CROSS_CUTTING_GAPS + "\n• የተሰብሳቢ ሒሳቦች (የጾም ዳቦ ዱቤ) በወቅቱ ተሰብስቦ ባንክ አለመግባት"
    } else {
        DEFAULT_CROSS_CUTTING_GAPS
    }

    fun defaultNextDirections(hasBreadData: Boolean): String = if (hasBreadData) {
        DEFAULT_NEXT_DIRECTIONS + "\n• የተሰብሳቢ የጾም ዳቦ ዱቤ ከፈረቃ መጠናቀቅ በፊት ሙሉ በሙሉ እንዲሰበሰብ ማድረግ"
    } else {
        DEFAULT_NEXT_DIRECTIONS
    }

    const val FINANCE_ACCOUNTING_BASIS_STANDARD =
        "• መደበኛ የግቢ ጉባኤ ፋይናንስ ሒሳብ፡- በጥሬ ገንዘብ ልውውጥ ሥርዓት የተመዘገበ ሲሆን ከዓመቱ ዕቅድ በጀት፣ ከክፍላት የበጀት ጥያቄ እና ከወጪ መዝገብ ጋር ተገናዝቧል።"

    const val FINANCE_ACCOUNTING_BASIS =
        "• መደበኛ የግቢ ጉባኤ ፋይናንስ ሒሳብ፡- በጥሬ ገንዘብ ልውውጥ ሥርዓት የተመዘገበ ሲሆን ከዓመቱ ዕቅድ በጀት፣ ከክፍላት የበጀት ጥያቄ እና ከወጪ መዝገብ ጋር ተገናዝቧል።\n" +
            "• የልማት / የጾም ዳቦ ሒሳብ፡- ጥሬ ገንዘብንና የነጋዴ ዱቤ/ተሰብሳቢ ሒሳብን በማካተት ተሰልቷል።"

    fun financeAccountingBasis(hasBreadData: Boolean): String =
        if (hasBreadData) FINANCE_ACCOUNTING_BASIS else FINANCE_ACCOUNTING_BASIS_STANDARD
}

fun hasFastingBreadActivity(
    metrics: ExecutiveMetrics,
    breadDailyReports: List<BreadDailyReport> = emptyList(),
    breadMerchantLogs: List<BreadMerchantLog> = emptyList()
): Boolean {
    return breadDailyReports.isNotEmpty() ||
        breadMerchantLogs.isNotEmpty() ||
        metrics.breadTotalIssued > 0L ||
        metrics.breadTotalSold > 0L ||
        metrics.breadNetRevenue > 0.0 ||
        metrics.breadUnpaidCreditDube > 0.0
}

/**
 * Conditional analysis for Training Reports (የስልጠና ሪፖርት) — used ONLY when forms exist.
 */
data class TrainingReportsAnalysis(
    val totalReports: Int,
    val maleParticipants: Long,
    val femaleParticipants: Long,
    val totalParticipants: Long,
    val excellentCount: Int,
    val goodCount: Int,
    val needsImprovementCount: Int,
    val organizerDepartments: List<String>,
    val strengths: List<String>,
    val gaps: List<String>,
    val recommendations: List<String>
)

fun analyzeTrainingReports(trainingReports: List<TrainingReport>): TrainingReportsAnalysis {
    val male = trainingReports.sumOf { it.maleParticipants }
    val female = trainingReports.sumOf { it.femaleParticipants }
    return TrainingReportsAnalysis(
        totalReports = trainingReports.size,
        maleParticipants = male,
        femaleParticipants = female,
        totalParticipants = male + female,
        excellentCount = trainingReports.count { it.overallRating == "excellent" },
        goodCount = trainingReports.count { it.overallRating == "good" },
        needsImprovementCount = trainingReports.count { it.overallRating == "needs_improvement" },
        organizerDepartments = trainingReports.map { it.organizerDepartment.trim() }.filter { it.isNotBlank() }.distinct(),
        strengths = trainingReports.mapNotNull { t ->
            t.strengths.trim().takeIf { it.isNotBlank() }?.let { "${t.trainingTitle}: $it" }
        }.distinct(),
        gaps = trainingReports.mapNotNull { t ->
            t.gapsAndChallenges.trim().takeIf { it.isNotBlank() }?.let { "${t.trainingTitle}: $it" }
        }.distinct(),
        recommendations = trainingReports.mapNotNull { t ->
            t.recommendations.trim().takeIf { it.isNotBlank() }?.let { "${t.trainingTitle}: $it" }
        }.distinct()
    )
}

data class UnitVerificationItem(
    val departmentId: String,
    val unitLabel: String,
    val annualDocsCount: Int,
    val monthlyPlansCount: Int,
    val executionPercent: Double,
    val inspectionsCount: Int,
    val inspectionSummary: String,
    val alignmentLevel: PlanAlignmentLevel
)

/**
 * Cross-checks planned annual & monthly work against Inspection Forms, Monthly Summaries,
 * and Course Inspections ("የዕቅዶች ተፈጻሚነት ከኢንስፔክሽን ፎርሞች በመነሳት").
 */
data class PlanVsInspectionVerification(
    val totalUnits: Int,
    val unitsWithAnnualPlan: Int,
    val unitsWithMonthlyPlan: Int,
    val unitsInspected: Int,
    val alignedCount: Int,
    val followupCount: Int,
    val criticalGapCount: Int,
    val unitVerifications: List<UnitVerificationItem>,
    val unitVerificationLines: List<String>,
    val courseExecutionNote: String,
    val overallVerificationVerdict: String
)

fun buildPlanVsInspectionVerification(
    relations: List<DepartmentWorkflowRelation>,
    fourForms: FourFormsAuditAnalysis
): PlanVsInspectionVerification {
    val aligned = relations.count { it.alignmentLevel == PlanAlignmentLevel.ALIGNED }
    val followup = relations.count { it.alignmentLevel == PlanAlignmentLevel.NEEDS_FOLLOWUP }
    val critical = relations.count { it.alignmentLevel == PlanAlignmentLevel.CRITICAL_GAP }
    val withAnnual = relations.count { it.annualDocuments.isNotEmpty() }
    val withMonthly = relations.count { it.monthlyPlans.isNotEmpty() }
    val inspected = relations.count { it.inspections.isNotEmpty() }

    val items = relations.map { rel ->
        val unitLabel = if (ExecutiveOfficeIds.isExecutiveOffice(rel.department)) {
            "ጽሕፈት ቤት (የበላይ አስተዳዳሪ)"
        } else {
            rel.department.amharicName
        }
        val inspSummary = if (rel.inspections.isEmpty()) {
            "አልተመዘገበም"
        } else {
            val latest = rel.inspections.first()
            "${rel.inspections.size} ቅጽ (ምልዓተ ጉባኤ ${rel.quorumMetCount}/${rel.inspections.size}፣ ${inspectionRiskLabelAmharic(latest.riskRating)}፣ ${inspectionRatingLabelAmharic(latest.overallAuditRating)})"
        }
        UnitVerificationItem(
            departmentId = rel.department.id,
            unitLabel = unitLabel,
            annualDocsCount = rel.annualDocuments.size,
            monthlyPlansCount = rel.monthlyPlans.size,
            executionPercent = rel.effectiveExecutionPercent,
            inspectionsCount = rel.inspections.size,
            inspectionSummary = inspSummary,
            alignmentLevel = rel.alignmentLevel
        )
    }

    val lines = items.map { item ->
        val planProgress = String.format(Locale.US, "%.0f%%", item.executionPercent)
        val inspText = if (item.inspectionsCount == 0) "ኢንስፔክሽን አልተመዘገበም" else "ኢንስፔክሽን ${item.inspectionSummary}"
        "${item.unitLabel}፡ ዓመታዊ ሰነድ ${item.annualDocsCount}፣ ወርሃዊ ዕቅድ ${item.monthlyPlansCount} ($planProgress)፣ $inspText (${item.alignmentLevel.labelAmharic})"
    }

    val courseNote = if (fourForms.courseTotal > 0) {
        "የትምህርት ኮርስ ዕቅድ ተፈጻሚነት፡ ${fourForms.courseTotal} የኮርስ ኢንስፔክሽኖች ተደርገው ${fourForms.courseTotalStudents} ተማሪዎች (ወንድ ${fourForms.courseMaleStudents}፣ ሴት ${fourForms.courseFemaleStudents}) ተሳትፈዋል፤ ከፍተኛ ስጋት ${fourForms.courseHighRisk}።"
    } else {
        "የኮርስ ኢንስፔክሽን ቅጽ ገና ስላልገባ የኮርስ ዕቅድ ተፈጻሚነት በመስክ መረጋገጥ አለበት።"
    }

    val verdict = when {
        relations.isEmpty() -> "የክፍላት መረጃ ገና አልተመዘገበም።"
        critical == 0 && inspected >= (relations.size / 2).coerceAtLeast(1) && aligned >= (relations.size / 2) ->
            "የግቢ ጉባኤው ዕቅዶች በአብዛኛው ከኢንስፔክሽን ፎርሞች ጋር ተጣጥመው እየተፈጸሙ ይገኛሉ ($aligned/${relations.size} የተጣጣሙ)።"
        critical > 0 ->
            "በ$critical ክፍላት ላይ በኢንስፔክሽን ፎርሞች የተረጋገጠ ጉልህ የዕቅድ አፈጻጸም ወይም የበጀት ክፍተት በመታየቱ አስቸኳይ እርምት ያስፈልጋል።"
        else ->
            "የዕቅዶች ተፈጻሚነት በ$inspected/${relations.size} ክፍላት በኢንስፔክሽን የተረጋገጠ ሲሆን ቀሪዎቹ ክፍላት የቅርብ ክትትል ($followup) ያስፈልጋቸዋል።"
    }

    return PlanVsInspectionVerification(
        totalUnits = relations.size,
        unitsWithAnnualPlan = withAnnual,
        unitsWithMonthlyPlan = withMonthly,
        unitsInspected = inspected,
        alignedCount = aligned,
        followupCount = followup,
        criticalGapCount = critical,
        unitVerifications = items,
        unitVerificationLines = lines,
        courseExecutionNote = courseNote,
        overallVerificationVerdict = verdict
    )
}

/**
 * MK WM Half-Year / General Assembly Executive Summary:
 * What the Gibi Gubae DID, what it DID NOT do, and what MUST IMPROVE (100% live data).
 */
data class FinalReportExecutiveVerdict(
    val doneHighlights: List<String>,
    val notDoneGaps: List<String>,
    val improvementPriorities: List<String>
)

fun buildFinalReportExecutiveVerdict(
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    annualPlanBudgetAnalysis: GibiGubaeAnnualPlanBudgetAnalysis,
    fourForms: FourFormsAuditAnalysis,
    verification: PlanVsInspectionVerification,
    relations: List<DepartmentWorkflowRelation>,
    trainingReports: List<TrainingReport>,
    developmentAssets: List<DevelopmentAsset>,
    hasBreadData: Boolean,
    unsettledExpenses: Int
): FinalReportExecutiveVerdict {
    val done = mutableListOf<String>()
    val notDone = mutableListOf<String>()
    val improve = mutableListOf<String>()

    // 1. Audit Dept own plan
    if (metrics.planExecutionPercent > 0.0) {
        done.add("የኦዲትና ኢንስፔክሽን ክፍል የራሱን ዓመታዊ ዕቅድ ${String.format(Locale.US, "%.1f", metrics.planExecutionPercent)}% አከናውኗል።")
    } else {
        notDone.add("የኦዲትና ኢንስፔክሽን ክፍል የዓመቱ ዕቅድ ክንውን ገና አልተመዘገበም።")
    }

    // 2. Annual Plan Documents
    if (annualPlanBudgetAnalysis.departmentsWithDocsCount > 0) {
        done.add(
            "ከ10ሩ ክፍላት ${annualPlanBudgetAnalysis.departmentsWithDocsCount}/${annualPlanBudgetAnalysis.totalTenDepartmentsCount} ክፍላት ዓመታዊ ተግባርና በጀት ሰነድ አስገብተው ${annualPlanBudgetAnalysis.totalActivitiesCount} ዓመታዊ ተግባራት ተለይተዋል።"
        )
    }
    val missingAnnual = annualPlanBudgetAnalysis.totalTenDepartmentsCount - annualPlanBudgetAnalysis.departmentsWithDocsCount
    if (missingAnnual > 0) {
        notDone.add("$missingAnnual ክፍላት የዓመቱን ተግባርና በጀት ሰነድ ገና አላስገቡም።")
        improve.add("ዓመታዊ ተግባርና በጀት ሰነድ ያላስገቡ $missingAnnual ክፍላት በአስቸኳይ እንዲያቀርቡ ይደረግ።")
    }

    // 3. Monthly Action Plans
    if (fourForms.monthlyPlanTotal > 0) {
        done.add(
            "${fourForms.monthlyPlanDeptsCovered} ክፍላት ${fourForms.monthlyPlanTotal} ወርሐዊ የድርጊት ዕቅዶችን በአማካይ ${String.format(Locale.US, "%.1f", fourForms.monthlyPlanAvgProgressPct)}% ክንውን አቅርበዋል።"
        )
    } else {
        notDone.add("በሪፖርቱ ወቅት የተመዘገበ ወርሐዊ የድርጊት ዕቅድ የለም።")
        improve.add("ሁሉም 10ሩ ክፍላትና ጽሕፈት ቤት በተቀመጠው የጊዜ ገደብ ወርሐዊ የድርጊት ዕቅድ ማስገባት አለባቸው።")
    }

    // 4. Meeting Inspections & Monthly Summaries
    if (fourForms.inspectionTotal > 0) {
        done.add(
            "${fourForms.inspectionTotal} የስብሰባ ኢንስፔክሽኖች (ምልዓተ ጉባኤ ${fourForms.inspectionQuorumMet}/${fourForms.inspectionTotal}) እና ${fourForms.monthlySummaryTotal} ወርሐዊ ማጠቃለያ ሪፖርቶች ተከናውነዋል።"
        )
        val openInsp = fourForms.inspectionTotal - fourForms.inspectionResolved
        if (fourForms.inspectionHighRisk > 0 || openInsp > 0) {
            notDone.add("በኢንስፔክሽን የተለዩ ${fourForms.inspectionHighRisk} ከፍተኛ ስጋት ግኝቶች እና ያልተዘጉ $openInsp ቅጾች ገና ሙሉ እርምት አልተወሰደባቸውም።")
            improve.add("በኢንስፔክሽን ቅጾች የተሰጡ የማስተካከያ እርምጃዎች (CAP) በኃላፊነትና በቀነ ገደብ ተፈጽመው ይዘጉ።")
        }
    } else {
        notDone.add("የስብሰባ ኢንስፔክሽን ቅጽ ገና አልተመዘገበም።")
        improve.add("በጽሕፈት ቤትና በክፍላት ስብሰባዎች ላይ መደበኛ የኢንስፔክሽን ቅጽ መሙላት ይጠናከር።")
    }

    // 5. Course Inspection
    if (fourForms.courseTotal > 0) {
        done.add(
            "${fourForms.courseTotal} የኮርስ ኢንስፔክሽኖች ተካሂደው ${fourForms.courseTotalStudents} ተማሪዎች (ወንድ ${fourForms.courseMaleStudents} • ሴት ${fourForms.courseFemaleStudents}) ተከታትለዋል።"
        )
        if (fourForms.courseHighRisk > 0 || fourForms.courseKeyFindings.isNotEmpty()) {
            notDone.add("በኮርስ ኢንስፔክሽን ${fourForms.courseHighRisk} ከፍተኛ ስጋት እና ${fourForms.courseKeyFindings.size} የትምህርት/መርሃግብር ክፍተቶች ተመዝግበዋል።")
            improve.add("የትምህርት ኮርስ ሰዓት አጠባበቅ፣ የመምህራን ዝግጅትና የዶግማ/ቀኖና ቁጥጥር ይጠናከር።")
        }
    } else {
        notDone.add("የኮርስ ኢንስፔክሽን ሪፖርት ገና አልተመዘገበም።")
    }

    // 6. Conditional Training Reports
    if (trainingReports.isNotEmpty()) {
        val tr = analyzeTrainingReports(trainingReports)
        done.add("${tr.totalReports} ስልጠናዎች በኦዲት ተገምግመው ${tr.totalParticipants} ተሳታፊዎች (ወ:${tr.maleParticipants}/ሴ:${tr.femaleParticipants}) ተሳትፈዋል።")
        if (tr.needsImprovementCount > 0 || tr.gaps.isNotEmpty()) {
            notDone.add("በስልጠና ሪፖርቶች ውስጥ ${tr.needsImprovementCount} ማሻሻያ የሚሹ ግምገማዎች ተለይተዋል።")
            improve.add("በስልጠና ሪፖርት የተለዩ ክፍተቶች በቀጣይ ስልጠናዎች እንዲታረሙ ይደረግ።")
        }
    }

    // 7. Finance & Assets
    if (metrics.totalIncome > 0.0 || metrics.totalExpense > 0.0) {
        done.add(
            "ፋይናንስ፡ ጠቅላላ ገቢ ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}፣ ጠቅላላ ወጪ ${MediaAndExportUtils.formatBirr(metrics.totalExpense)} እና የተጣራ ቀሪ ${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)} ተመዝግቧል።"
        )
    }
    if (metrics.unplannedExpenseCount > 0 || unsettledExpenses > 0) {
        notDone.add("ከዕቅድ ውጭ ${metrics.unplannedExpenseCount} ወጪዎች እና ያልተወራረዱ $unsettledExpenses የወጪ ደረሰኞች አሉ።")
        improve.add("ሁሉም ወጪዎች በጸደቀ በጀትና ቃለ ጉባኤ ብቻ እንዲወጡና ያልተወራረዱ ደረሰኞች በአስቸኳይ እንዲወራረዱ ይደረግ።")
    }
    val damagedDevAssets = developmentAssets.count { it.condition == "damaged" || it.condition == "missing" }
    if (damagedDevAssets > 0) {
        notDone.add("በንብረት ቆጠራ $damagedDevAssets የተጎዱ ወይም የጠፉ የክፍላት ንብረቶች ተገኝተዋል።")
        improve.add("የተጎዱና የጠፉ ንብረቶች በኃላፊነት ተጣርተው የርክክብ መዝገብ ይስተካከል።")
    }

    // 8. Conditional Fasting Bread
    if (hasBreadData) {
        done.add("የጾም ዳቦ ልማት፡ ${metrics.breadTotalSold} ዳቦ ተሸጦ ${MediaAndExportUtils.formatBirr(metrics.breadNetRevenue)} ገቢ ተመዝግቧል።")
        if (metrics.breadUnpaidCreditDube > 0.0) {
            notDone.add("ያልተሰበሰበ የጾም ዳቦ የነጋዴ ዱቤ ${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)} ገና ወደ ባንክ አልገባም።")
            improve.add("ያልተከፈለ የጾም ዳቦ ዱቤ ከፈረቃ ርክክብ በፊት ሙሉ በሙሉ እንዲሰበሰብ ክትትል ይደረግ።")
        }
    }

    // 9. Low execution departments
    val lowExecUnits = relations.filter { it.effectiveExecutionPercent < 60.0 }
    if (lowExecUnits.isNotEmpty()) {
        notDone.add(
            "${lowExecUnits.size} ክፍላት (${lowExecUnits.take(3).joinToString("፣ ") { it.department.amharicName }}) ከ60% በታች የዕቅድ አፈጻጸም አሳይተዋል።"
        )
        improve.add("ዝቅተኛ አፈጻጸም ላሳዩ ክፍላት የሥራ አስፈጻሚና የኦዲት የቅርብ ድጋፍና የወርሃዊ ዕቅድ ክትትል ይደረግ።")
    }

    if (done.isEmpty()) {
        done.add("የግቢ ጉባኤው የኦዲት መዝገቦች በመሰባሰብ ላይ ሲሆኑ መረጃዎች ሲገቡ በራስ-ሰር እዚህ ይጠቃለላሉ።")
    }
    if (notDone.isEmpty()) {
        notDone.add("በተመዘገቡት የኦዲት ሰነዶች መሠረት ጉልህ ያልተሠራ ተግባር አልተለየም።")
    }
    if (improve.isEmpty()) {
        improve.add("የተጀመረውን የዕቅድ፣ የኢንስፔክሽንና የፋይናንስ ዲሲፕሊን በሁሉም 10ሩ ክፍላትና ጽሕፈት ቤት አጠናክሮ ማስቀጠል።")
    }

    return FinalReportExecutiveVerdict(
        doneHighlights = done,
        notDoneGaps = notDone,
        improvementPriorities = improve
    )
}

/**
 * Builds workflow relations for Secretariat (ጽ/ቤት) FIRST + the 10 Official Departments,
 * matching the MK WM official report order (1. ጽ/ቤት, then all departments).
 */
fun buildAllUnitWorkflowRelations(
    departments: List<GibiGubaeDepartment>,
    annualDocuments: List<DepartmentAnnualDocument>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    inspectionReports: List<InspectionReport>,
    budgetRequests: List<BudgetRequest>,
    financeLedger: List<FinanceLedgerEntry>
): List<DepartmentWorkflowRelation> {
    val secretariat = departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
        ?: SeedData.officialSecretariatOffice()
    val tenDepts = departments
        .filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
        .sortedBy { it.sortOrder }
    return buildDepartmentWorkflowRelations(
        departments = listOf(secretariat) + tenDepts,
        annualDocuments = annualDocuments,
        strategicTasks = strategicTasks,
        monthlyPlans = monthlyPlans,
        inspectionReports = inspectionReports,
        budgetRequests = budgetRequests,
        financeLedger = financeLedger
    )
}

internal fun departmentMatches(
    dept: GibiGubaeDepartment,
    targetId: String = "",
    targetName: String = ""
): Boolean {
    if (targetId.isNotBlank() && targetId == dept.id) return true
    val cleanTarget = targetName.trim()
    if (cleanTarget.isBlank()) return false
    val am = dept.amharicName.trim()
    val en = dept.englishName.trim()
    return cleanTarget.equals(am, ignoreCase = true) ||
        (am.isNotBlank() && (cleanTarget.contains(am, ignoreCase = true) || am.contains(cleanTarget, ignoreCase = true))) ||
        (en.isNotBlank() && cleanTarget.contains(en, ignoreCase = true))
}

fun buildDepartmentWorkflowRelations(
    departments: List<GibiGubaeDepartment>,
    annualDocuments: List<DepartmentAnnualDocument>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    inspectionReports: List<InspectionReport>,
    budgetRequests: List<BudgetRequest>,
    financeLedger: List<FinanceLedgerEntry>
): List<DepartmentWorkflowRelation> {
    val expenseEntries = financeLedger.filter { it.entryType == "expense" }
    return departments.sortedBy { it.sortOrder }.map { dept ->
        DepartmentWorkflowRelation(
            department = dept,
            annualDocuments = annualDocuments.filter {
                departmentMatches(dept, it.departmentId, it.departmentName)
            },
            strategicTasks = strategicTasks.filter { it.departmentId == dept.id },
            monthlyPlans = monthlyPlans.filter {
                departmentMatches(dept, it.departmentId, it.departmentName)
            },
            inspections = inspectionReports.filter { rep ->
                departmentMatches(dept, "", rep.auditedDepartment.ifBlank { rep.meetingTitle })
            },
            budgetRequests = budgetRequests.filter {
                departmentMatches(dept, it.departmentId, it.departmentName)
            },
            expenseEntries = expenseEntries.filter {
                departmentMatches(dept, it.departmentId, it.departmentName)
            }
        )
    }
}

fun findUnlinkedInspections(
    departments: List<GibiGubaeDepartment>,
    inspectionReports: List<InspectionReport>
): List<InspectionReport> {
    return inspectionReports.filter { rep ->
        val label = rep.auditedDepartment.ifBlank { rep.meetingTitle }
        departments.none { dept -> departmentMatches(dept, "", label) }
    }
}

/**
 * Separated breakdown of one department's (or Secretariat's) analyzed
 * "የዓመቱ ተግባርና በጀት ሰነድ" file into:
 * 1. Planned Activities / Objectives ONLY (ተግባራት እና ዓላማዎች)
 * 2. Annual Budget lines & Birr total ONLY (የዓመቱ በጀት)
 */
data class DepartmentAnnualPlanBudgetBreakdown(
    val departmentId: String,
    val departmentName: String,
    val isExecutiveOffice: Boolean,
    val documentsCount: Int,
    val documentNames: List<String>,
    val plannedActivities: List<String>,
    val budgetLines: List<String>,
    val totalPlannedBudgetBirr: Double
)

data class GibiGubaeAnnualPlanBudgetAnalysis(
    val fiscalYear: String,
    val departmentsWithDocsCount: Int,
    val totalTenDepartmentsCount: Int,
    val totalDocumentsAnalyzed: Int,
    val totalActivitiesCount: Int,
    val totalTenDeptsBudgetBirr: Double,
    val totalIncludingSecretariatBirr: Double,
    val tenDeptBreakdowns: List<DepartmentAnnualPlanBudgetBreakdown>,
    val executiveOfficeBreakdown: DepartmentAnnualPlanBudgetBreakdown?
)

private val trailingCurrencyRegex = Regex("""\s*[:\-–—]?\s*\d{1,3}(?:,\d{3})*(?:\.\d+)?\s*(?:ብር|ETB|Birr)\s*$""", RegexOption.IGNORE_CASE)

private fun cleanActivityLine(raw: String): String {
    val trimmed = raw.trim()
        .removePrefix("•")
        .removePrefix("-")
        .removePrefix("*")
        .trim()
    val stripped = trailingCurrencyRegex.replace(trimmed, "").trim()
    return stripped.ifBlank { trimmed }
}

private fun buildAnnualBreakdownForUnit(
    dept: GibiGubaeDepartment,
    annualDocuments: List<DepartmentAnnualDocument>,
    isExecutiveOffice: Boolean
): DepartmentAnnualPlanBudgetBreakdown {
    val matchingDocs = annualDocuments.filter {
        departmentMatches(dept, it.departmentId, it.departmentName)
    }
    val activities = mutableListOf<String>()
    val budgetLines = mutableListOf<String>()
    var budgetTotal = 0.0

    matchingDocs.forEach { doc ->
        doc.extractedPlan.lines()
            .map { cleanActivityLine(it) }
            .filter { it.isNotBlank() && it.length >= 2 }
            .forEach { activities.add(it) }

        doc.extractedBudget.lines()
            .map { it.trim().removePrefix("•").removePrefix("-").trim() }
            .filter { it.isNotBlank() }
            .forEach { budgetLines.add(it) }

        if (doc.allocatedBudgetBirr > 0.0) {
            budgetTotal += doc.allocatedBudgetBirr
        }
    }

    if (activities.isEmpty() && dept.budgetIntendedAim.isNotBlank()) {
        dept.budgetIntendedAim.split("፣", ",", "\n")
            .map { cleanActivityLine(it) }
            .filter { it.isNotBlank() }
            .forEach { activities.add(it) }
    }
    if (budgetLines.isEmpty() && dept.budgetFileSummary.isNotBlank()) {
        dept.budgetFileSummary.lines()
            .map { it.trim().removePrefix("•").removePrefix("-").trim() }
            .filter { it.isNotBlank() }
            .forEach { budgetLines.add(it) }
    }
    if (budgetTotal <= 0.0 && dept.allocatedBudget > 0.0) {
        budgetTotal = dept.allocatedBudget
    }

    return DepartmentAnnualPlanBudgetBreakdown(
        departmentId = dept.id,
        departmentName = dept.amharicName,
        isExecutiveOffice = isExecutiveOffice,
        documentsCount = matchingDocs.size,
        documentNames = matchingDocs.map { it.documentTitle.ifBlank { it.fileName } }.filter { it.isNotBlank() },
        plannedActivities = activities.distinct(),
        budgetLines = budgetLines.distinct(),
        totalPlannedBudgetBirr = budgetTotal
    )
}

/**
 * Analyzes all 10 official departments' "የዓመቱ ተግባርና በጀት ሰነድ" files (plus ጽሕፈት ቤት separately)
 * and extracts Planned Activities/Objectives and Annual Budget completely separately for the Final Report.
 */
fun analyzeTenDepartmentsAnnualPlanAndBudget(
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    annualDocuments: List<DepartmentAnnualDocument>
): GibiGubaeAnnualPlanBudgetAnalysis {
    val realTenDepts = departments
        .filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
        .sortedBy { it.sortOrder }
    val secretariatDept = departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
        ?: SeedData.officialSecretariatOffice()

    val tenBreakdowns = realTenDepts.map { dept ->
        buildAnnualBreakdownForUnit(dept, annualDocuments, isExecutiveOffice = false)
    }
    val secBreakdown = buildAnnualBreakdownForUnit(secretariatDept, annualDocuments, isExecutiveOffice = true)
    val includeSec = secBreakdown.documentsCount > 0 ||
        secBreakdown.plannedActivities.isNotEmpty() ||
        secBreakdown.totalPlannedBudgetBirr > 0.0

    val tenBudgetSum = tenBreakdowns.sumOf { it.totalPlannedBudgetBirr }
    return GibiGubaeAnnualPlanBudgetAnalysis(
        fiscalYear = fiscalYear,
        departmentsWithDocsCount = tenBreakdowns.count { it.documentsCount > 0 },
        totalTenDepartmentsCount = realTenDepts.size.coerceAtLeast(10),
        totalDocumentsAnalyzed = tenBreakdowns.sumOf { it.documentsCount } + if (includeSec) secBreakdown.documentsCount else 0,
        totalActivitiesCount = tenBreakdowns.sumOf { it.plannedActivities.size } + if (includeSec) secBreakdown.plannedActivities.size else 0,
        totalTenDeptsBudgetBirr = tenBudgetSum,
        totalIncludingSecretariatBirr = tenBudgetSum + secBreakdown.totalPlannedBudgetBirr,
        tenDeptBreakdowns = tenBreakdowns,
        executiveOfficeBreakdown = if (includeSec) secBreakdown else null
    )
}

/**
 * Analyzed summary of ALL 4 operational audit & inspection forms included in the Final Report:
 * 1. Inspection Form (የስብሰባ ኢንስፔክሽን ቅጽ)
 * 2. Monthly Audit Summary (ወርሃዊ ማጠቃለያ ሪፖርት)
 * 3. Course Inspection (የኮርስ ኢንስፔክሽን)
 * 4. Monthly Action Plan (ወርሃዊ ዕቅድ)
 */
data class FourFormsAuditAnalysis(
    // 1. Inspection Form (የስብሰባ ኢንስፔክሽን ቅጽ)
    val inspectionTotal: Int,
    val inspectionRegular: Int,
    val inspectionEmergency: Int,
    val inspectionQuorumMet: Int,
    val inspectionQuorumRatePct: Double,
    val inspectionAvgAttendancePct: Double,
    val inspectionHighRisk: Int,
    val inspectionMediumRisk: Int,
    val inspectionLowRisk: Int,
    val inspectionSatisfactory: Int,
    val inspectionNeedsImprovement: Int,
    val inspectionUnsatisfactory: Int,
    val inspectionResolved: Int,
    val inspectionResolutionRatePct: Double,
    // 2. Monthly Audit Summary (ወርሃዊ ማጠቃለያ ሪፖርት)
    val monthlySummaryTotal: Int,
    val monthlySummaryMonths: List<String>,
    val monthlySummaryAvgDeptsAudited: Double,
    val monthlySummaryHighRiskTotal: Long,
    val monthlySummaryMediumRiskTotal: Long,
    val monthlySummaryLowRiskTotal: Long,
    val monthlySummarySatisfactory: Int,
    val monthlySummaryNeedsImprovement: Int,
    val monthlySummaryUnsatisfactory: Int,
    val monthlySummaryHighlights: List<String>,
    // 3. Course Inspection (የኮርስ ኢንስፔክሽን)
    val courseTotal: Int,
    val courseMaleStudents: Long,
    val courseFemaleStudents: Long,
    val courseTotalStudents: Long,
    val courseFemaleRatioPct: Double,
    val courseUniqueTitles: List<String>,
    val courseUniqueBatches: List<String>,
    val courseHighRisk: Int,
    val courseMediumRisk: Int,
    val courseLowRisk: Int,
    val courseKeyFindings: List<String>,
    val courseStrengths: List<String>,
    val courseRecommendations: List<String>,
    // 4. Monthly Action Plan (ወርሃዊ ዕቅድ)
    val monthlyPlanTotal: Int,
    val monthlyPlanDeptsCovered: Int,
    val monthlyPlanMonths: List<String>,
    val monthlyPlanTotalBudget: Double,
    val monthlyPlanAvgProgressPct: Double,
    val monthlyPlanCompleted: Int,
    val monthlyPlanReviewed: Int,
    val monthlyPlanSubmitted: Int,
    val monthlyPlanDraft: Int,
    val monthlyPlanKeyChallenges: List<String>,
    val monthlyPlanAuditDirections: List<String>
) {
    val totalCombinedHighRisks: Int
        get() = inspectionHighRisk + monthlySummaryHighRiskTotal.toInt() + courseHighRisk
}

fun analyzeFourOperationalAuditForms(
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport>,
    courseInspectionReports: List<CourseInspectionReport>,
    monthlyPlans: List<MonthlyActionPlan>
): FourFormsAuditAnalysis {
    // 1. Inspection Forms
    val inspTotal = inspectionReports.size
    val inspRegular = inspectionReports.count { it.auditScopeType != "emergency" }
    val inspEmergency = inspectionReports.count { it.auditScopeType == "emergency" }
    val inspQuorum = inspectionReports.count { it.quorumMet }
    val inspQuorumPct = if (inspTotal > 0) (inspQuorum * 100.0 / inspTotal) else 0.0
    val attendanceRates = inspectionReports.mapNotNull { rep ->
        if (rep.invitedCount > 0L) (rep.presentCount.toDouble() / rep.invitedCount.toDouble() * 100.0).coerceAtMost(100.0)
        else null
    }
    val inspAvgAttendance = attendanceRates.average().takeIf { !it.isNaN() } ?: 0.0
    val inspHigh = inspectionReports.count { it.riskRating == "high" }
    val inspMed = inspectionReports.count { it.riskRating == "medium" }
    val inspLow = inspectionReports.count { it.riskRating == "low" }
    val inspSat = inspectionReports.count { it.overallAuditRating == "satisfactory" }
    val inspNeedsImp = inspectionReports.count { it.overallAuditRating == "needs_improvement" }
    val inspUnsat = inspectionReports.count { it.overallAuditRating == "unsatisfactory" }
    val inspResolved = inspectionReports.count { it.status == "resolved" }
    val inspResRate = if (inspTotal > 0) (inspResolved * 100.0 / inspTotal) else 0.0

    // 2. Monthly Audit Summaries (ወርሃዊ ማጠቃለያ ሪፖርት)
    val sumTotal = monthlyAuditSummaries.size
    val sumMonths = monthlyAuditSummaries.map { it.auditMonth.trim() }.filter { it.isNotBlank() }.distinct()
    val sumAvgDepts = monthlyAuditSummaries.map { it.auditedDepartmentsCount.toDouble() }.average().takeIf { !it.isNaN() } ?: 0.0
    val sumHigh = monthlyAuditSummaries.sumOf { it.highRiskCount }
    val sumMed = monthlyAuditSummaries.sumOf { it.mediumRiskCount }
    val sumLow = monthlyAuditSummaries.sumOf { it.lowRiskCount }
    val sumSat = monthlyAuditSummaries.count { it.overallCenterRating == "satisfactory" }
    val sumNeedsImp = monthlyAuditSummaries.count { it.overallCenterRating == "needs_improvement" }
    val sumUnsat = monthlyAuditSummaries.count { it.overallCenterRating == "unsatisfactory" }
    val sumHighlights = monthlyAuditSummaries.mapNotNull { s ->
        val snippet = listOf(s.executiveSummary, s.legalitySummary, s.financeAssetSummary, s.rootCauseSummary)
            .firstOrNull { it.isNotBlank() }?.replace("\n", " ")?.take(160)
        if (snippet != null) "${s.auditMonth} (${inspectionRatingLabelAmharic(s.overallCenterRating)}): $snippet" else null
    }.take(5)

    // 3. Course Inspections (የኮርስ ኢንስፔክሽን)
    val courseTotal = courseInspectionReports.size
    val courseMale = courseInspectionReports.sumOf { it.maleStudentCount }
    val courseFemale = courseInspectionReports.sumOf { it.femaleStudentCount }
    val courseTotalStudents = courseMale + courseFemale
    val courseFemalePct = if (courseTotalStudents > 0L) (courseFemale * 100.0 / courseTotalStudents) else 0.0
    val courseTitles = courseInspectionReports.map { it.courseTitle.trim() }.filter { it.isNotBlank() }.distinct()
    val courseBatches = courseInspectionReports.map { it.batchName.trim() }.filter { it.isNotBlank() }.distinct()
    val courseHigh = courseInspectionReports.count { it.riskRating == "high" }
    val courseMed = courseInspectionReports.count { it.riskRating == "medium" }
    val courseLow = courseInspectionReports.count { it.riskRating == "low" }
    val courseFindings = courseInspectionReports.flatMap { c ->
        listOf(
            c.findingDogmaAlignment.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (ዶግማ/ቀኖና): $it" },
            c.findingScheduleCompliance.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (ሰዓት/መርሃግብር): $it" },
            c.findingTeacherPreparedness.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (የመምህር ዝግጅት): $it" },
            c.findingMaterialsQuality.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (መሳሪያዎች): $it" },
            c.findingBylawCompliance.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (ደንብ): $it" },
            c.feedbackGaps.takeIf { it.isNotBlank() }?.let { "${c.courseTitle} (ክፍተት): $it" }
        ).filterNotNull()
    }.distinct().take(6)
    val courseStrengths = courseInspectionReports.mapNotNull { c ->
        c.feedbackStrengths.trim().takeIf { it.isNotBlank() }?.let { "${c.courseTitle}: $it" }
    }.distinct().take(4)
    val courseRecs = courseInspectionReports.mapNotNull { c ->
        c.feedbackRecommendations.trim().takeIf { it.isNotBlank() }?.let { "${c.courseTitle}: $it" }
    }.distinct().take(4)

    // 4. Monthly Action Plans (ወርሃዊ ዕቅድ)
    val planTotal = monthlyPlans.size
    val planDeptsCovered = monthlyPlans.map { it.departmentId.ifBlank { it.departmentName } }.filter { it.isNotBlank() }.distinct().size
    val planMonths = monthlyPlans.map { it.monthAmharic.trim() }.filter { it.isNotBlank() }.distinct()
    val planTotalBudget = monthlyPlans.sumOf { it.plannedBudget }
    val planAvgProgress = monthlyPlans.map { it.actualProgressPercent }.average().takeIf { !it.isNaN() } ?: 0.0
    val planCompleted = monthlyPlans.count { it.status == "completed" }
    val planReviewed = monthlyPlans.count { it.status == "reviewed" }
    val planSubmitted = monthlyPlans.count { it.status == "submitted" }
    val planDraft = monthlyPlans.count { it.status == "draft" }
    val planChallenges = monthlyPlans.mapNotNull { p ->
        p.deptChallenges.trim().takeIf { it.isNotBlank() }?.let { "${p.departmentName} (${p.monthAmharic}): $it" }
    }.distinct().take(4)
    val planDirections = monthlyPlans.mapNotNull { p ->
        val txt = p.auditNextMonthDirection.ifBlank { p.auditFindingsComments }.trim()
        txt.takeIf { it.isNotBlank() }?.let { "${p.departmentName} (${p.monthAmharic}): $it" }
    }.distinct().take(4)

    return FourFormsAuditAnalysis(
        inspectionTotal = inspTotal,
        inspectionRegular = inspRegular,
        inspectionEmergency = inspEmergency,
        inspectionQuorumMet = inspQuorum,
        inspectionQuorumRatePct = inspQuorumPct,
        inspectionAvgAttendancePct = inspAvgAttendance,
        inspectionHighRisk = inspHigh,
        inspectionMediumRisk = inspMed,
        inspectionLowRisk = inspLow,
        inspectionSatisfactory = inspSat,
        inspectionNeedsImprovement = inspNeedsImp,
        inspectionUnsatisfactory = inspUnsat,
        inspectionResolved = inspResolved,
        inspectionResolutionRatePct = inspResRate,
        monthlySummaryTotal = sumTotal,
        monthlySummaryMonths = sumMonths,
        monthlySummaryAvgDeptsAudited = sumAvgDepts,
        monthlySummaryHighRiskTotal = sumHigh,
        monthlySummaryMediumRiskTotal = sumMed,
        monthlySummaryLowRiskTotal = sumLow,
        monthlySummarySatisfactory = sumSat,
        monthlySummaryNeedsImprovement = sumNeedsImp,
        monthlySummaryUnsatisfactory = sumUnsat,
        monthlySummaryHighlights = sumHighlights,
        courseTotal = courseTotal,
        courseMaleStudents = courseMale,
        courseFemaleStudents = courseFemale,
        courseTotalStudents = courseTotalStudents,
        courseFemaleRatioPct = courseFemalePct,
        courseUniqueTitles = courseTitles,
        courseUniqueBatches = courseBatches,
        courseHighRisk = courseHigh,
        courseMediumRisk = courseMed,
        courseLowRisk = courseLow,
        courseKeyFindings = courseFindings,
        courseStrengths = courseStrengths,
        courseRecommendations = courseRecs,
        monthlyPlanTotal = planTotal,
        monthlyPlanDeptsCovered = planDeptsCovered,
        monthlyPlanMonths = planMonths,
        monthlyPlanTotalBudget = planTotalBudget,
        monthlyPlanAvgProgressPct = planAvgProgress,
        monthlyPlanCompleted = planCompleted,
        monthlyPlanReviewed = planReviewed,
        monthlyPlanSubmitted = planSubmitted,
        monthlyPlanDraft = planDraft,
        monthlyPlanKeyChallenges = planChallenges,
        monthlyPlanAuditDirections = planDirections
    )
}

fun inspectionScopeLabelAmharic(scope: String): String =
    if (scope == "emergency") "አስቸኳይ / ልዩ" else "መደበኛ"

fun inspectionRiskLabelAmharic(risk: String): String = when (risk) {
    "high" -> "ከፍተኛ ስጋት"
    "medium" -> "መካከለኛ ስጋት"
    else -> "ዝቅተኛ ስጋት"
}

fun inspectionRatingLabelAmharic(rating: String): String = when (rating) {
    "unsatisfactory" -> "አጥጋቢ ያልሆነ"
    "needs_improvement" -> "ማሻሻያ የሚሻው"
    else -> "በጣም ጥሩ"
}

fun budgetRequestStatusLabelAmharic(status: String): String = when (status) {
    "approved" -> "ጸድቋል"
    "rejected" -> "አልጸደቀም"
    else -> "በመጠባበቅ ላይ"
}

fun parseCorrectiveActionRows(raw: String): List<CorrectiveActionRow> {
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split("|").map { it.trim() }
            if (parts.size >= 4) {
                CorrectiveActionRow(
                    identifiedGap = parts.getOrElse(1) { "" },
                    correctiveAction = parts.getOrElse(2) { "" },
                    responsibleParty = parts.getOrElse(3) { "" },
                    targetDate = parts.getOrElse(4) { "" }
                )
            } else {
                CorrectiveActionRow(correctiveAction = line)
            }
        }
}

fun buildDefaultDepartmentObservation(
    relation: DepartmentWorkflowRelation
): DepartmentAuditObservation {
    val dept = relation.department
    val deptInspections = relation.inspections
    val strengthParts = mutableListOf<String>()

    if (relation.annualDocuments.isNotEmpty()) {
        strengthParts.add("የዓመቱ ተግባርና በጀት ሰነድ (${relation.annualDocuments.size}) ቀርቦ ወደ ወርሃዊ የድርጊት ዕቅድ ተዘርዝሯል።")
    }
    if (relation.monthlyPlans.isNotEmpty()) {
        strengthParts.add(
            "በ${relation.monthlyPlans.size} ወርሃዊ የድርጊት ዕቅዶች አማካይ ${String.format(Locale.US, "%.0f", relation.avgMonthlyProgressPercent)}% ክንውን ተመዝግቧል።"
        )
    } else if (dept.executionPercent >= 75.0) {
        strengthParts.add("የክፍሉ ዕቅድ አፈጻጸም (${String.format(Locale.US, "%.0f", dept.executionPercent)}%) አበረታች ደረጃ ላይ ይገኛል።")
    } else if (dept.executionPercent > 0.0) {
        strengthParts.add("ዕቅዱን ለመተግበር የተጀመሩ እንቅስቃሴዎች (${String.format(Locale.US, "%.0f", dept.executionPercent)}%) አሉ።")
    }
    if (relation.annualPlanBudget > 0.0 && relation.actualBudgetUsed <= relation.annualPlanBudget) {
        strengthParts.add("የበጀት አጠቃቀሙ ከዓመቱ ዕቅድ በጀት (${MediaAndExportUtils.formatBirr(relation.annualPlanBudget)}) ሳያልፍ ተመርቷል።")
    }
    if (deptInspections.any { it.quorumMet }) {
        strengthParts.add("በተደረገው ኢንስፔክሽን ምልዓተ ጉባኤ የተሟላባቸው ስብሰባዎች (${relation.quorumMetCount}/${deptInspections.size}) ታይተዋል።")
    }
    if (deptInspections.any { it.overallAuditRating == "satisfactory" }) {
        strengthParts.add("በውስጥ ኦዲት ምዘና «በጣም ጥሩ» ውጤት የተመዘገበባቸው ፍተሻዎች አሉ።")
    }
    if (strengthParts.isEmpty()) {
        strengthParts.add("የክፍሉን አገልግሎት ለማስቀጠል የሚደረገው ጥረትና የአገልጋዮች መነሳሳት በጥንካሬ ታይቷል።")
    }

    val gapParts = mutableListOf<String>()
    deptInspections.forEach { rep ->
        listOf(
            rep.findingExecution,
            rep.findingParticipation,
            rep.findingMinutes,
            rep.findingFinancial,
            rep.rootCauses
        ).filter { it.isNotBlank() }
            .forEach { gapParts.add(it.trim()) }
    }
    if (relation.monthlyPlans.isEmpty()) {
        gapParts.add("የዓመቱ ዕቅድ ወደ ወርሃዊ የድርጊት ዕቅድ ተከፋፍሎ አለመመዝገቡ ክትትልን አስቸጋሪ አድርጓል።")
    }
    if (relation.annualPlanBudget > 0.0 && relation.actualBudgetUsed > relation.annualPlanBudget) {
        gapParts.add("የወጣው ወጪ (${MediaAndExportUtils.formatBirr(relation.actualBudgetUsed)}) ከዓመቱ ዕቅድ በጀት (${MediaAndExportUtils.formatBirr(relation.annualPlanBudget)}) አልፏል።")
    }
    if (relation.unplannedExpenseCount > 0) {
        gapParts.add("ከዕቅድ ውጭ የተመዘገቡ ${relation.unplannedExpenseCount} ወጪዎች ታይተዋል።")
    }
    if (relation.effectiveExecutionPercent < 60.0) {
        gapParts.add("የዕቅድ አፈጻጸም (${String.format(Locale.US, "%.0f", relation.effectiveExecutionPercent)}%) ከሚጠበቀው ግብ በታች በመሆኑ ክትትል ያስፈልገዋል።")
    }
    if (gapParts.isEmpty()) {
        gapParts.add("ወርሃዊ ሪፖርት፣ ቃለ ጉባኤና የንዑስ ክፍላት መረጃ አያያዝ የበለጠ መጠናከር አለበት።")
    }

    val solutionParts = deptInspections
        .flatMap { parseCorrectiveActionRows(it.correctiveActions) }
        .mapNotNull { row ->
            val action = row.correctiveAction.trim()
            if (action.isBlank()) null
            else buildString {
                append(action)
                if (row.responsibleParty.isNotBlank()) append(" (${row.responsibleParty})")
                if (row.targetDate.isNotBlank()) append(" — ቀነ ገደብ፡ ${row.targetDate}")
            }
        }
        .distinct()
        .ifEmpty {
            listOf("የክፍሉን የዓመቱን ዕቅድ በወርሃዊ የድርጊት ዕቅድና በኢንስፔክሽን ቅጽ በመከታተል ክፍተቶቹን ማረም።")
        }

    return DepartmentAuditObservation(
        strengths = strengthParts.distinct().take(5).joinToString("\n• ", prefix = "• "),
        gaps = gapParts.distinct().take(5).joinToString("\n• ", prefix = "• "),
        solutions = solutionParts.take(4).joinToString("\n• ", prefix = "• ")
    )
}

fun buildMkEotcFinalPdfSections(
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    annualDocuments: List<DepartmentAnnualDocument>,
    budgetRequests: List<BudgetRequest>,
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    breadDailyReports: List<BreadDailyReport> = emptyList(),
    breadMerchantLogs: List<BreadMerchantLog> = emptyList(),
    selectedPeriod: EotcReportingPeriod,
    selectedOpinion: EotcAuditOpinion,
    docRefNo: String,
    minutesRef: String,
    reportDateWindow: String,
    introductionText: String,
    additionalActivitiesText: String,
    deptChallengesText: String,
    deptSolutionsText: String,
    selectedMethods: Set<String>,
    departmentObservations: Map<String, DepartmentAuditObservation>,
    crossCuttingGapsText: String,
    nextDirectionsText: String,
    balanceSheet: MkBalanceSheetInput,
    recommendations: String,
    inspectionLeadName: String,
    financeLeadName: String,
    deptHeadName: String
): List<Pair<String, List<String>>> {
    val hasBreadData = hasFastingBreadActivity(metrics, breadDailyReports, breadMerchantLogs)
    val hasTrainingData = trainingReports.isNotEmpty()
    val fourForms = analyzeFourOperationalAuditForms(
        inspectionReports = inspectionReports,
        monthlyAuditSummaries = monthlyAuditSummaries,
        courseInspectionReports = courseInspectionReports,
        monthlyPlans = monthlyPlans
    )
    val annualPlanBudgetAnalysis = analyzeTenDepartmentsAnnualPlanAndBudget(
        fiscalYear = settings.fiscalYear,
        departments = departments,
        annualDocuments = annualDocuments
    )
    val allUnitRelations = buildAllUnitWorkflowRelations(
        departments = departments,
        annualDocuments = annualDocuments,
        strategicTasks = strategicTasks,
        monthlyPlans = monthlyPlans,
        inspectionReports = inspectionReports,
        budgetRequests = budgetRequests,
        financeLedger = financeLedger
    )
    val realTenRelations = allUnitRelations.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it.department) }
    val verification = buildPlanVsInspectionVerification(allUnitRelations, fourForms)
    val unlinkedInspections = findUnlinkedInspections(departments, inspectionReports)
    val divMainTasks = strategicTasks.filter { it.divisionCode == "DIV1_MAIN" }
    val divInspTasks = strategicTasks.filter { it.divisionCode == "DIV2_OPERATIONAL" }
    val divFinTasks = strategicTasks.filter { it.divisionCode == "DIV3_FINANCE" }
    val mainPct = divMainTasks.map { it.completionRatio * 100.0 }.average().takeIf { !it.isNaN() } ?: 0.0
    val inspPct = divInspTasks.map { it.completionRatio * 100.0 }.average().takeIf { !it.isNaN() } ?: 0.0
    val finPct = divFinTasks.map { it.completionRatio * 100.0 }.average().takeIf { !it.isNaN() } ?: 0.0
    val avgDeptExec = realTenRelations.map { it.effectiveExecutionPercent }.average().takeIf { !it.isNaN() } ?: 0.0

    val incomeEntries = financeLedger.filter { it.entryType == "income" }
    val expenseEntries = financeLedger.filter { it.entryType == "expense" }
    val incomeByCat = incomeEntries.groupBy { it.category.ifBlank { "ሌላ ገቢ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
    val expenseByCat = expenseEntries.groupBy { it.category.ifBlank { "ሌላ ወጪ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
    val settledExpenses = expenseEntries.count { it.settledFlag }
    val unsettledExpenses = expenseEntries.size - settledExpenses
    val receiptPhotoCount = financeLedger.count { it.receiptPhotoBase64.isNotBlank() }
    val totalAnnualPlanBudget = realTenRelations.sumOf { it.annualPlanBudget }
    val totalRequestedBudget = budgetRequests.sumOf { it.requestedAmount }
    val totalApprovedRequests = budgetRequests.filter { it.status == "approved" }.sumOf { it.requestedAmount }
    val effectiveBaseBudget = when {
        settings.gaApprovedBudget > 0.0 -> settings.gaApprovedBudget
        totalAnnualPlanBudget > 0.0 -> totalAnnualPlanBudget
        else -> metrics.totalAllocatedBudget
    }
    val budgetUtilPct = if (effectiveBaseBudget > 0.0) {
        (metrics.totalSpentBudget / effectiveBaseBudget * 100.0).coerceAtLeast(0.0)
    } else 0.0
    val totalAssetUnits = fixedAssets.sumOf { it.quantity }
    val handoverSignedAssets = fixedAssets.count { it.handoverSigned }
    val yearEndHandoverAssets = fixedAssets.count { it.yearEndCenterHandover }
    val devAssetsValue = developmentAssets.sumOf { if (it.totalValueBirr > 0.0) it.totalValueBirr else it.unitValueBirr * it.currentBalanceQty }
    val damagedOrMissingDevAssets = developmentAssets.count { it.condition == "damaged" || it.condition == "missing" }
    val breadNetSurplus = metrics.breadNetRevenue - balanceSheet.breadAdminCost

    val execVerdict = buildFinalReportExecutiveVerdict(
        settings = settings,
        metrics = metrics,
        annualPlanBudgetAnalysis = annualPlanBudgetAnalysis,
        fourForms = fourForms,
        verification = verification,
        relations = realTenRelations,
        trainingReports = trainingReports,
        developmentAssets = developmentAssets,
        hasBreadData = hasBreadData,
        unsettledExpenses = unsettledExpenses
    )

    val roleAmharic = when (profile.role) {
        UserRoles.OWNER -> "ኃላፊ"
        UserRoles.ADMIN -> "አስተዳዳሪ"
        UserRoles.AUDITOR -> "ኦዲተር"
        UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
        UserRoles.MAEKEL -> "ማዕከል"
        else -> "ጎብኚ"
    }

    val coverAndToc = listOf(
        MkReportTextDefaults.INVOCATION,
        "በኢ/ኦ/ተ/ቤ/ክ በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል",
        "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል",
        "ለጠቅላላ ጉባኤ የተዘጋጀ ${selectedPeriod.amharic}",
        "የበጀት ዓመት፡ ${settings.fiscalYear} • የሪፖርት ጊዜ፡ $reportDateWindow",
        "የሰነድ ቁጥር፡ $docRefNo • ቃለ ጉባኤ ቁጥር፡ $minutesRef",
        "ያዘጋጀው፡ ${profile.displayName} ($roleAmharic)",
        "የሪፖርቱ ይዘት፡ 1. መግቢያና አጠቃላይ የግቢ ጉባኤው የሥራ ግምገማ • 1.2 የክፍላት ዓመታዊ ዕቅድና በጀት ዝርዝር • 2. የኦዲት ክፍል ዕቅድ አፈጻጸም • 3. የጽ/ቤትና የ10ሩ ክፍላት ዕቅድ ተፈጻሚነት ከኢንስፔክሽን ፎርሞች፣ ኮርስ፣ ወርሃዊ ዕቅድ${if (hasTrainingData) "ና ስልጠና" else ""} ትንተና • 4. የፋይናንስ፣ በጀት፣ ንብረት${if (hasBreadData) "ና የጾም ዳቦ" else ""} ሪፖርት • 5. አስተያየት፣ ፊርማና መዝጊያ"
    )

    val part1Intro = mutableListOf<String>()
    part1Intro.addAll(introductionText.lines().filter { it.isNotBlank() })
    part1Intro.add("")
    part1Intro.add("1.1 የግቢ ጉባኤው አጠቃላይ የሥራ ግምገማ (${selectedPeriod.amharic} — ምን ተሠራ፣ ምን አልተሠራም፣ ምን መሻሻል አለበት)፡")
    part1Intro.add("   ሀ) በዋናነት የተሠሩ ሥራዎች (ጠንካራ ክንውኖች)፡")
    execVerdict.doneHighlights.forEach { part1Intro.add("      ✓ $it") }
    part1Intro.add("   ለ) ያልተሠሩ ሥራዎች እና የታዩ ክፍተቶች፡")
    execVerdict.notDoneGaps.forEach { part1Intro.add("      • $it") }
    part1Intro.add("   ሐ) በቀጣይ መሻሻል ያለባቸው ዋና ጉዳዮች፡")
    execVerdict.improvementPriorities.forEachIndexed { i, item -> part1Intro.add("      ${i + 1}. $item") }

    val part1BAnnualPlanAndBudget = mutableListOf(
        "ምንጭ፡ የ10ሩ ክፍላትና የጽሕፈት ቤት የተተነተኑ \"የዓመቱ ተግባርና በጀት ሰነድ\" ፋይሎች (ሁሉም ተግባራት እና በጀት በዝርዝር ተካተዋል)",
        "• ሰነድ ያስገቡ ክፍላት፡ ${annualPlanBudgetAnalysis.departmentsWithDocsCount} / ${annualPlanBudgetAnalysis.totalTenDepartmentsCount} • የተተነተኑ ሰነዶች፡ ${annualPlanBudgetAnalysis.totalDocumentsAnalyzed} • የተለዩ ዓመታዊ ተግባራት፡ ${annualPlanBudgetAnalysis.totalActivitiesCount}",
        "• የ10ሩ ክፍላት ጠቅላላ የታቀደ በጀት፡ ${MediaAndExportUtils.formatBirr(annualPlanBudgetAnalysis.totalTenDeptsBudgetBirr)} • ከጽሕፈት ቤት ጋር ድምር፡ ${MediaAndExportUtils.formatBirr(annualPlanBudgetAnalysis.totalIncludingSecretariatBirr)}",
        "",
        "ሀ) በ${settings.fiscalYear} ሊሠሩ የታቀዱ ዓመታዊ ተግባራት እና ዓላማዎች (ሁሉም ዝርዝር ተግባራት — ሳይቆረጡ)፡"
    )
    annualPlanBudgetAnalysis.executiveOfficeBreakdown?.let { sec ->
        part1BAnnualPlanAndBudget.add("   [ጽሕፈት ቤት — የበላይ አስተዳደር] (${sec.documentsCount} ሰነድ • ${sec.plannedActivities.size} ተግባራት)፡")
        if (sec.plannedActivities.isEmpty()) {
            part1BAnnualPlanAndBudget.add("      - የጽሕፈት ቤት ዓመታዊ ተግባር አልተመዘገበም።")
        } else {
            sec.plannedActivities.forEachIndexed { aIdx, act ->
                part1BAnnualPlanAndBudget.add("      ${aIdx + 1}. $act")
            }
        }
    }
    annualPlanBudgetAnalysis.tenDeptBreakdowns.forEachIndexed { idx, b ->
        val docTag = if (b.documentsCount > 0) " (${b.documentsCount} ሰነድ • ${b.plannedActivities.size} ተግባራት)" else " (ሰነድ አልተጫነም)"
        part1BAnnualPlanAndBudget.add("   ${idx + 1}. ${b.departmentName}$docTag፡")
        if (b.plannedActivities.isEmpty()) {
            part1BAnnualPlanAndBudget.add("      - ከ\"የዓመቱ ተግባርና በጀት ሰነድ\" የተለየ ተግባር አልተመዘገበም።")
        } else {
            b.plannedActivities.forEachIndexed { aIdx, act ->
                part1BAnnualPlanAndBudget.add("      ${aIdx + 1}. $act")
            }
        }
    }

    part1BAnnualPlanAndBudget.add("")
    part1BAnnualPlanAndBudget.add("ለ) በ${settings.fiscalYear} የታቀደ ዓመታዊ በጀት (በጀት ለብቻ — ሙሉ ዝርዝር)፡")
    part1BAnnualPlanAndBudget.add("ተ.ቁ | ክፍል | ሰነድ | የታቀደ ዓመታዊ በጀት (ብር) | የበጀት ዝርዝር")
    annualPlanBudgetAnalysis.executiveOfficeBreakdown?.let { sec ->
        val detail = sec.budgetLines.joinToString(" • ").ifBlank { "—" }
        part1BAnnualPlanAndBudget.add(
            "ጽ/ቤት | ጽሕፈት ቤት (የበላይ አስተዳዳሪ) | ${sec.documentsCount} | ${MediaAndExportUtils.formatBirr(sec.totalPlannedBudgetBirr)} | $detail"
        )
    }
    annualPlanBudgetAnalysis.tenDeptBreakdowns.forEachIndexed { idx, b ->
        val detail = b.budgetLines.joinToString(" • ").ifBlank { "—" }
        part1BAnnualPlanAndBudget.add(
            "${idx + 1} | ${b.departmentName} | ${b.documentsCount} | ${MediaAndExportUtils.formatBirr(b.totalPlannedBudgetBirr)} | $detail"
        )
    }

    val part2Plan = mutableListOf(
        "በኦዲትና ኢንስፔክሽን ክፍል የተሠሩ ሥራዎች ከራሱ ዓመታዊ ዕቅድ አንጻር (MK WM የዕቅድ አፈጻጸም መስፈርት)፡",
        "አማካይ የክፍሉ ዕቅድ አፈጻጸም፡ ${String.format(Locale.US, "%.1f", metrics.planExecutionPercent)}% (${String.format(Locale.US, "%.1f", metrics.totalPlanPointsEarned)} / ${String.format(Locale.US, "%.1f", metrics.totalPlanPointsTarget)} ነጥብ)",
        "• ዋና ክፍል፡ ${divMainTasks.size} ተግባራት — ${String.format(Locale.US, "%.1f", mainPct)}%",
        "• ኢንስፔክሽን (ክዋኔ ኦዲት) ንዑስ ክፍል፡ ${divInspTasks.size} ተግባራት — ${String.format(Locale.US, "%.1f", inspPct)}%",
        "• ፋይናንስ ኦዲት ንዑስ ክፍል፡ ${divFinTasks.size} ተግባራት — ${String.format(Locale.US, "%.1f", finPct)}%",
        "ተ.ቁ | ዓቢይ ተግባር | መለኪያ | የዓመቱ ዕቅድ | ክንውን | አፈጻጸም % | ማብራሪያ"
    )
    if (strategicTasks.isEmpty()) {
        part2Plan.add("• የተመዘገበ የዕቅድ ተግባር የለም።")
    } else {
        strategicTasks.forEachIndexed { idx, t ->
            val pct = String.format(Locale.US, "%.0f%%", t.completionRatio * 100.0)
            part2Plan.add(
                "${idx + 1} | ${t.titleAmharic} | ${t.kpiMetric.ifBlank { "በቁጥር" }} | ${formatPlanNum(t.targetCount)} | ${formatPlanNum(t.totalDone)} | $pct | ${t.notes.ifBlank { t.status }}"
            )
        }
    }
    part2Plan.add("ተጨማሪ የተሰሩ ተግባራት፡")
    part2Plan.addAll(additionalActivitiesText.lines().filter { it.isNotBlank() })
    part2Plan.add("ተግዳሮት፡")
    part2Plan.addAll(deptChallengesText.lines().filter { it.isNotBlank() })
    part2Plan.add("መፍትሔ፡")
    part2Plan.addAll(deptSolutionsText.lines().filter { it.isNotBlank() })

    val totalInspections = inspectionReports.size
    val regularInspections = inspectionReports.count { it.auditScopeType != "emergency" }
    val emergencyInspections = inspectionReports.count { it.auditScopeType == "emergency" }
    val highRiskCount = inspectionReports.count { it.riskRating == "high" }
    val medRiskCount = inspectionReports.count { it.riskRating == "medium" }
    val lowRiskCount = inspectionReports.count { it.riskRating == "low" }
    val resolvedInspections = inspectionReports.count { it.status == "resolved" }
    val quorumMetCount = inspectionReports.count { it.quorumMet }

    val part3Depts = mutableListOf(
        "3.1 ሪፖርቱ የተዘጋጀበት መንገድና የኦዲት መስፈርቶች (MK WM Criteria)፡ ${selectedMethods.joinToString(" • ").ifBlank { "አልተመረጠም" }}",
        "የኢንስፔክሽን ማጠቃለያ፡ ጠቅላላ $totalInspections ቅጾች (መደበኛ $regularInspections • አስቸኳይ $emergencyInspections) • ምልዓተ ጉባኤ $quorumMetCount/$totalInspections • ከፍተኛ ስጋት $highRiskCount • መካከለኛ $medRiskCount • ዝቅተኛ $lowRiskCount • የተፈቱ $resolvedInspections",
        "የ10ሩ ክፍላት አማካይ አፈጻጸም፡ ${String.format(Locale.US, "%.1f", avgDeptExec)}% • ጠቅላላ ወርሃዊ የድርጊት ዕቅዶች፡ ${monthlyPlans.size} • የዓመቱ ዕቅድ ሰነዶች፡ ${annualDocuments.size}",
        "",
        "3.2 የዕቅዶች ተፈጻሚነት ከኢንስፔክሽን ፎርሞች በመነሳት (Plan Execution Verified Against Inspection Forms)፡",
        "   • ማጠቃለያ ውሳኔ፡ ${verification.overallVerificationVerdict}",
        "   • ሽፋን፡ ዓመታዊ ሰነድ ${verification.unitsWithAnnualPlan}/${verification.totalUnits} • ወርሃዊ ዕቅድ ${verification.unitsWithMonthlyPlan}/${verification.totalUnits} • ኢንስፔክሽን የተደረገባቸው ${verification.unitsInspected}/${verification.totalUnits} • ከዕቅድ ጋር የተጣጣሙ ${verification.alignedCount} • ክትትል የሚሹ ${verification.followupCount} • ጉልህ ክፍተት ${verification.criticalGapCount}",
        "   • ${verification.courseExecutionNote}"
    )
    verification.unitVerificationLines.forEach { part3Depts.add("      - $it") }

    part3Depts.add("")
    part3Depts.add("3.3 የጽሕፈት ቤት እና የ10ሩ ክፍላት የዕቅድ፣ ወርሃዊ ድርጊት እና ኢንስፔክሽን ትስስር ሰንጠረዥ፡")
    part3Depts.add("ተ.ቁ | ክፍል | የዓመቱ ዕቅድ ሰነድ | ወርሃዊ ድርጊት (ብዛት/አማካይ %) | ኢንስፔክሽን (ብዛት/ከፍተኛ ስጋት) | ከዕቅድ ጋር መጣጣም")
    allUnitRelations.forEachIndexed { idx, rel ->
        val unitLabel = if (ExecutiveOfficeIds.isExecutiveOffice(rel.department)) "ጽ/ቤት — ${rel.department.amharicName}" else rel.department.amharicName
        val monthlySummary = if (rel.monthlyPlans.isNotEmpty()) {
            "${rel.monthlyPlans.size} (${String.format(Locale.US, "%.0f", rel.avgMonthlyProgressPercent)}%)"
        } else {
            "0 (${String.format(Locale.US, "%.0f", rel.department.executionPercent)}%)"
        }
        part3Depts.add(
            "${idx + 1} | $unitLabel | ${rel.annualDocuments.size} ሰነድ | $monthlySummary | ${rel.inspections.size} (ስጋት ${rel.highRiskInspectionCount}) | ${rel.alignmentLevel.labelAmharic}"
        )
    }

    part3Depts.add("")
    part3Depts.add("3.4 የጽሕፈት ቤት እና የእያንዳንዱ ክፍል አገልግሎት በኦዲት ምልከታ (በጥንካሬ / በክፍተት / መፍትሔ)፡")
    allUnitRelations.forEachIndexed { idx, rel ->
        val dept = rel.department
        val isSec = ExecutiveOfficeIds.isExecutiveOffice(dept)
        val unitHeader = if (isSec) "${idx + 1}. ጽሕፈት ቤት (የበላይ አስተዳዳሪ)" else "${idx + 1}. ${dept.amharicName}"
        val obs = departmentObservations[dept.id] ?: buildDefaultDepartmentObservation(rel)
        part3Depts.add(
            "$unitHeader — መጣጣም፡ ${rel.alignmentLevel.labelAmharic} • አፈጻጸም፡ ${String.format(Locale.US, "%.0f", rel.effectiveExecutionPercent)}% • ወርሃዊ ዕቅድ፡ ${rel.monthlyPlans.size} • ኢንስፔክሽን፡ ${rel.inspections.size}"
        )
        if (rel.annualDocuments.isNotEmpty()) {
            rel.annualDocuments.forEach { doc ->
                val planSnippet = doc.extractedPlan.replace("\n", " ").take(240)
                part3Depts.add("   • የዓመቱ ዕቅድ ሰነድ (${doc.documentTitle.ifBlank { doc.fileName }})፡ ${planSnippet.ifBlank { "ተጭኗል" }}")
            }
        }
        if (rel.monthlyPlans.isNotEmpty()) {
            part3Depts.add("   • ወርሃዊ የድርጊት ዕቅዶች (${rel.monthlyPlans.size})፡")
            rel.monthlyPlans.forEach { mp ->
                val itemCount = parseMonthlyActionRows(mp.actionItemsTable).size
                val itemSuffix = if (itemCount > 0) " • $itemCount ተግባራት" else ""
                val scoreSuffix = if (mp.auditAlignmentScore.isNotBlank()) " • የኦዲት ውጤት፡ ${mp.auditAlignmentScore}" else ""
                part3Depts.add(
                    "      - ${mp.monthAmharic}፡ ${mp.monthlyObjective.ifBlank { mp.activityTitle }}$itemSuffix • ክንውን ${String.format(Locale.US, "%.0f", mp.actualProgressPercent)}% • የታቀደ በጀት ${MediaAndExportUtils.formatBirr(mp.plannedBudget)}$scoreSuffix"
                )
                if (mp.auditFindingsComments.isNotBlank()) {
                    part3Depts.add("        የወሩ ኦዲት አስተያየት፡ ${mp.auditFindingsComments.replace("\n", " ")}")
                }
            }
        }
        if (rel.inspections.isNotEmpty()) {
            part3Depts.add("   • የኢንስፔክሽን ቅጽ መረጃዎች (${rel.inspections.size})፡")
            rel.inspections.forEachIndexed { rIdx, rep ->
                appendInspectionReportLines(part3Depts, rIdx + 1, rep)
            }
        }
        part3Depts.add("   • በጥንካሬ፡ ${obs.strengths.replace("\n", " ")}")
        part3Depts.add("   • በክፍተት፡ ${obs.gaps.replace("\n", " ")}")
        part3Depts.add("   • መፍትሔ፡ ${obs.solutions.replace("\n", " ")}")
    }

    if (unlinkedInspections.isNotEmpty()) {
        part3Depts.add("3.5 አጠቃላይ / ያልተመደቡ የኢንስፔክሽን ቅጾች (${unlinkedInspections.size})፡")
        unlinkedInspections.forEachIndexed { rIdx, rep ->
            appendInspectionReportLines(part3Depts, rIdx + 1, rep)
        }
    }

    val allCapEntries = inspectionReports.flatMap { rep ->
        val deptLabel = rep.auditedDepartment.ifBlank { rep.meetingTitle.ifBlank { "አጠቃላይ" } }
        parseCorrectiveActionRows(rep.correctiveActions)
            .filter { it.identifiedGap.isNotBlank() || it.correctiveAction.isNotBlank() }
            .map { deptLabel to it }
    }
    if (allCapEntries.isNotEmpty()) {
        part3Depts.add("3.6 የኢንስፔክሽን የማሻሻያ ዕቅድ መዝገብ (${allCapEntries.size})፡")
        part3Depts.add("ተ.ቁ | ክፍል | የታየ ክፍተት | የማሻሻያ እርምጃ | ኃላፊነት | የጊዜ ገደብ")
        allCapEntries.forEachIndexed { i, (deptLabel, row) ->
            part3Depts.add(
                "${i + 1} | $deptLabel | ${row.identifiedGap.ifBlank { "—" }} | ${row.correctiveAction.ifBlank { "—" }} | ${row.responsibleParty.ifBlank { "—" }} | ${row.targetDate.ifBlank { "—" }}"
            )
        }
    }

    val formsHeaderLabel = if (hasTrainingData) {
        "3.7 የተተነተነ የኦዲትና ኢንስፔክሽን ቅጾች ማጠቃለያ ትንተና (ስብሰባ ኢንስፔክሽን • ወርሃዊ ማጠቃለያ • ኮርስ ኢንስፔክሽን • ወርሃዊ ዕቅድ • የስልጠና ሪፖርት)፡"
    } else {
        "3.7 የተተነተነ የኦዲትና ኢንስፔክሽን ቅጾች ማጠቃለያ ትንተና (ስብሰባ ኢንስፔክሽን • ወርሃዊ ማጠቃለያ • ኮርስ ኢንስፔክሽን • ወርሃዊ ዕቅድ)፡"
    }
    part3Depts.add(formsHeaderLabel)
    // (ሀ) Inspection Form Analysis
    part3Depts.add(
        "   ሀ) የስብሰባ ኢንስፔክሽን ቅጽ ትንተና (${fourForms.inspectionTotal} ቅጾች)፡ መደበኛ ${fourForms.inspectionRegular} • አስቸኳይ ${fourForms.inspectionEmergency} • ምልዓተ ጉባኤ መሟላት ${fourForms.inspectionQuorumMet}/${fourForms.inspectionTotal} (${String.format(Locale.US, "%.1f", fourForms.inspectionQuorumRatePct)}%) • አማካይ የአባላት መገኘት ${String.format(Locale.US, "%.1f", fourForms.inspectionAvgAttendancePct)}%"
    )
    part3Depts.add(
        "      • ስጋት (ከፍ/መካ/ዝቅ)፡ ${fourForms.inspectionHighRisk}/${fourForms.inspectionMediumRisk}/${fourForms.inspectionLowRisk} • ምዘና (በጣም ጥሩ/ማሻሻያ የሚሻ/አጥጋቢ ያልሆነ)፡ ${fourForms.inspectionSatisfactory}/${fourForms.inspectionNeedsImprovement}/${fourForms.inspectionUnsatisfactory} • የመፍትሔ መጠን፡ ${fourForms.inspectionResolved}/${fourForms.inspectionTotal} (${String.format(Locale.US, "%.1f", fourForms.inspectionResolutionRatePct)}%)"
    )

    // (ለ) Monthly Audit Summary Report Analysis
    part3Depts.add(
        "   ለ) የወርሃዊ ማጠቃለያ ሪፖርት ትንተና (${fourForms.monthlySummaryTotal} ሪፖርቶች)፡ የተሸፈኑ ወራት [${fourForms.monthlySummaryMonths.joinToString("፣ ").ifBlank { "አልተመዘገበም" }}] • በአማካይ የታዩ ክፍላት ${String.format(Locale.US, "%.1f", fourForms.monthlySummaryAvgDeptsAudited)} • ድምር ስጋት (ከፍ/መካ/ዝቅ) ${fourForms.monthlySummaryHighRiskTotal}/${fourForms.monthlySummaryMediumRiskTotal}/${fourForms.monthlySummaryLowRiskTotal} • የማዕከል ምዘና (በጣም ጥሩ ${fourForms.monthlySummarySatisfactory} • ማሻሻያ ${fourForms.monthlySummaryNeedsImprovement} • አጥጋቢ ያልሆነ ${fourForms.monthlySummaryUnsatisfactory})"
    )
    if (monthlyAuditSummaries.isEmpty()) {
        part3Depts.add("      • እስካሁን የተመዘገበ ወርሃዊ ማጠቃለያ ሪፖርት የለም።")
    } else {
        monthlyAuditSummaries.forEachIndexed { idx, s ->
            part3Depts.add(
                "      [${idx + 1}] ${s.auditMonth} (${s.fiscalYear}) • ሰነድ ${s.documentRefNo} • የታዩ ክፍላት ${s.auditedDepartmentsCount} • ስጋት (ከፍ/መካ/ዝቅ) ${s.highRiskCount}/${s.mediumRiskCount}/${s.lowRiskCount} • ምዘና፡ ${inspectionRatingLabelAmharic(s.overallCenterRating)}"
            )
            if (s.executiveSummary.isNotBlank()) part3Depts.add("          - ዋና ማጠቃለያ፡ ${s.executiveSummary.replace("\n", " ")}")
            if (s.legalitySummary.isNotBlank()) part3Depts.add("          - ሕጋዊነትና ቃለ ዓዋዲ፡ ${s.legalitySummary.replace("\n", " ")}")
            if (s.financeAssetSummary.isNotBlank()) part3Depts.add("          - ፋይናንስና ንብረት፡ ${s.financeAssetSummary.replace("\n", " ")}")
            if (s.rootCauseSummary.isNotBlank()) part3Depts.add("          - የመንስኤ ትንተና፡ ${s.rootCauseSummary.replace("\n", " ")}")
            if (s.correctiveActionsTable.isNotBlank()) part3Depts.add("          - የማስተካከያ እርምጃዎች፡ ${s.correctiveActionsTable.replace("\n", " | ").take(260)}")
        }
    }

    // (ሐ) Course Inspection Analysis
    part3Depts.add(
        "   ሐ) የኮርስ ኢንስፔክሽን ትንተና (${fourForms.courseTotal} ፍተሻዎች)፡ ጠቅላላ ተማሪዎች ${fourForms.courseTotalStudents} (ወንድ ${fourForms.courseMaleStudents} • ሴት ${fourForms.courseFemaleStudents} — ${String.format(Locale.US, "%.1f", fourForms.courseFemaleRatioPct)}%) • የተፈተሹ ኮርሶች ${fourForms.courseUniqueTitles.size} • ባቾች [${fourForms.courseUniqueBatches.joinToString("፣ ").ifBlank { "—" }}] • ስጋት (ከፍ/መካ/ዝቅ) ${fourForms.courseHighRisk}/${fourForms.courseMediumRisk}/${fourForms.courseLowRisk}"
    )
    if (courseInspectionReports.isEmpty()) {
        part3Depts.add("      • እስካሁን የተመዘገበ የኮርስ ኢንስፔክሽን ሪፖርት የለም።")
    } else {
        courseInspectionReports.forEachIndexed { idx, c ->
            val totalStu = c.maleStudentCount + c.femaleStudentCount
            part3Depts.add(
                "      [${idx + 1}] ${c.courseTitle} • ቀን ${c.reportDate.ifBlank { "—" }} • መምህር ${c.teacherName.ifBlank { "—" }} • ባች ${c.batchName.ifBlank { "—" }} • ተማሪዎች $totalStu (ወ:${c.maleStudentCount}/ሴ:${c.femaleStudentCount}) • ስጋት፡ ${inspectionRiskLabelAmharic(c.riskRating)}"
            )
            if (c.findingDogmaAlignment.isNotBlank()) part3Depts.add("          - የዶግማና ቀኖና ተገዢነት፡ ${c.findingDogmaAlignment.replace("\n", " ")}")
            if (c.findingScheduleCompliance.isNotBlank() || c.findingTeacherPreparedness.isNotBlank()) {
                part3Depts.add(
                    "          - መርሃግብርና የመምህር ዝግጅት፡ ${listOf(c.findingScheduleCompliance, c.findingTeacherPreparedness).filter { it.isNotBlank() }.joinToString(" | ").replace("\n", " ")}"
                )
            }
            if (c.findingMaterialsQuality.isNotBlank() || c.findingBylawCompliance.isNotBlank()) {
                part3Depts.add(
                    "          - የትምህርት መሳሪያዎችና ደንብ፡ ${listOf(c.findingMaterialsQuality, c.findingBylawCompliance).filter { it.isNotBlank() }.joinToString(" | ").replace("\n", " ")}"
                )
            }
            if (c.feedbackStrengths.isNotBlank()) part3Depts.add("          - ጥንካሬ፡ ${c.feedbackStrengths.replace("\n", " ")}")
            if (c.feedbackGaps.isNotBlank()) part3Depts.add("          - ክፍተት፡ ${c.feedbackGaps.replace("\n", " ")}")
            if (c.feedbackRecommendations.isNotBlank()) part3Depts.add("          - ምክረ ሀሳብ፡ ${c.feedbackRecommendations.replace("\n", " ")}")
        }
    }

    // (መ) Monthly Action Plan Analysis
    part3Depts.add(
        "   መ) የወርሃዊ ዕቅድ ትንተና (${fourForms.monthlyPlanTotal} ዕቅዶች)፡ የተሸፈኑ ክፍላት ${fourForms.monthlyPlanDeptsCovered}/${departments.size.coerceAtLeast(10)} • ወራት [${fourForms.monthlyPlanMonths.joinToString("፣ ").ifBlank { "—" }}] • አማካይ ክንውን ${String.format(Locale.US, "%.1f", fourForms.monthlyPlanAvgProgressPct)}% • ጠቅላላ የታቀደ በጀት ${MediaAndExportUtils.formatBirr(fourForms.monthlyPlanTotalBudget)} • ሁኔታ (የተጠናቀቀ ${fourForms.monthlyPlanCompleted} • የተገመገመ ${fourForms.monthlyPlanReviewed} • የቀረበ ${fourForms.monthlyPlanSubmitted} • ረቂቅ ${fourForms.monthlyPlanDraft})"
    )
    if (fourForms.monthlyPlanKeyChallenges.isNotEmpty()) {
        part3Depts.add("      • ከወርሃዊ ዕቅዶች የተለዩ ዋና ተግዳሮቶች፡ ${fourForms.monthlyPlanKeyChallenges.joinToString(" • ")}")
    }
    if (fourForms.monthlyPlanAuditDirections.isNotEmpty()) {
        part3Depts.add("      • የኦዲት ግምገማና የቀጣይ ወር አቅጣጫዎች፡ ${fourForms.monthlyPlanAuditDirections.joinToString(" • ")}")
    }

    // (ሠ) CONDITIONAL Training Report Analysis (ONLY when trainingReports is non-empty!)
    if (hasTrainingData) {
        val tr = analyzeTrainingReports(trainingReports)
        part3Depts.add(
            "   ሠ) የስልጠና ሪፖርት ትንተና (${tr.totalReports} ስልጠናዎች)፡ ጠቅላላ ተሳታፊዎች ${tr.totalParticipants} (ወንድ ${tr.maleParticipants} • ሴት ${tr.femaleParticipants}) • አዘጋጅ ክፍላት [${tr.organizerDepartments.joinToString("፣ ").ifBlank { "—" }}] • ግምገማ (በጣም ጥሩ ${tr.excellentCount} • ጥሩ ${tr.goodCount} • ማሻሻያ የሚሻው ${tr.needsImprovementCount})"
        )
        trainingReports.forEachIndexed { idx, t ->
            val ratingLabel = when (t.overallRating) {
                "excellent" -> "በጣም ጥሩ"
                "needs_improvement" -> "ማሻሻያ የሚሻው"
                else -> "ጥሩ"
            }
            part3Depts.add(
                "      [${idx + 1}] ${t.trainingTitle} • ቀን ${t.trainingDate.ifBlank { "—" }} • አዘጋጅ ${t.organizerDepartment.ifBlank { "—" }} • አሰልጣኝ ${t.trainerName.ifBlank { "—" }} • ተሳታፊ ${t.maleParticipants + t.femaleParticipants} (ወ:${t.maleParticipants}/ሴ:${t.femaleParticipants}) • ደረጃ፡ $ratingLabel"
            )
            if (t.auditEvaluation.isNotBlank()) part3Depts.add("          - የኦዲት ግምገማ፡ ${t.auditEvaluation.replace("\n", " ")}")
            if (t.strengths.isNotBlank()) part3Depts.add("          - ጥንካሬ፡ ${t.strengths.replace("\n", " ")}")
            if (t.gapsAndChallenges.isNotBlank()) part3Depts.add("          - ክፍተትና ተግዳሮት፡ ${t.gapsAndChallenges.replace("\n", " ")}")
            if (t.recommendations.isNotBlank()) part3Depts.add("          - ምክረ ሀሳብ፡ ${t.recommendations.replace("\n", " ")}")
        }
    }

    part3Depts.add("3.8 ትኩረት የሚሹ ክፍተቶች፡")
    part3Depts.addAll(crossCuttingGapsText.lines().filter { it.isNotBlank() })
    part3Depts.add("ቀጣይ አቅጣጫዎች፡")
    part3Depts.addAll(nextDirectionsText.lines().filter { it.isNotBlank() })

    val part4Finance = mutableListOf(
        "4.1 የሒሳብ መዝገብ አመሠራረት፡",
        MkReportTextDefaults.financeAccountingBasis(hasBreadData).replace("\n", "  "),
        "4.2 የዓመቱ ዕቅድ በጀት፣ የበጀት ጥያቄዎች እና የበጀት አጠቃቀም ንጽጽር፡",
        "   • የጠቅላላ ጉባኤ የጸደቀ በጀት፡ ${MediaAndExportUtils.formatBirr(settings.gaApprovedBudget)} • የ10ሩ ክፍላት ዓመታዊ ዕቅድ በጀት ድምር፡ ${MediaAndExportUtils.formatBirr(totalAnnualPlanBudget)}",
        "   • የበጀት ጥያቄዎች (${budgetRequests.size})፡ ጠቅላላ የተጠየቀ ${MediaAndExportUtils.formatBirr(totalRequestedBudget)} • የጸደቀ ${MediaAndExportUtils.formatBirr(totalApprovedRequests)} • ጠቅላላ የወጣ ወጪ ${MediaAndExportUtils.formatBirr(metrics.totalSpentBudget)} (${String.format(Locale.US, "%.1f", budgetUtilPct)}%) • ቀሪ ${MediaAndExportUtils.formatBirr(metrics.remainingBudget)}",
        "ተ.ቁ | ክፍል | የዓመቱ ዕቅድ በጀት | የተጠየቀ በጀት (ብዛት) | የጸደቀ ጥያቄ | የወጣ ወጪ | ቀሪ በጀት | አጠቃቀም %"
    )
    allUnitRelations.forEachIndexed { idx, rel ->
        val label = if (ExecutiveOfficeIds.isExecutiveOffice(rel.department)) "ጽሕፈት ቤት" else rel.department.amharicName
        part4Finance.add(
            "${idx + 1} | $label | ${MediaAndExportUtils.formatBirr(rel.annualPlanBudget)} | ${MediaAndExportUtils.formatBirr(rel.requestedBudgetTotal)} (${rel.budgetRequests.size}) | ${MediaAndExportUtils.formatBirr(rel.approvedRequestTotal)} | ${MediaAndExportUtils.formatBirr(rel.actualBudgetUsed)} | ${MediaAndExportUtils.formatBirr(rel.remainingBudget)} | ${String.format(Locale.US, "%.0f%%", rel.budgetUtilizationPercent)}"
        )
    }

    if (budgetRequests.isNotEmpty()) {
        part4Finance.add("4.2.1 የክፍላት የፋይናንስ በጀት ጥያቄዎች ዝርዝር (${budgetRequests.size})፡")
        part4Finance.add("ተ.ቁ | ክፍል | የበጀት ርዕስ | የተጠየቀ ብር | ቃለ ጉባኤ | ሁኔታ | የኦዲት ተገዢነት")
        budgetRequests.forEachIndexed { idx, req ->
            val compliance = if (req.auditorCompliant) "ተገዢ ✓" else "በክትትል"
            part4Finance.add(
                "${idx + 1} | ${req.departmentName.ifBlank { "—" }} | ${req.lineItem.ifBlank { req.purpose }} | ${MediaAndExportUtils.formatBirr(req.requestedAmount)} | ${req.minutesRef.ifBlank { "—" }} | ${budgetRequestStatusLabelAmharic(req.status)} | $compliance"
            )
        }
    }

    part4Finance.add("4.2.2 የገቢና ወጪ ዝርዝር፡")
    part4Finance.add("   • ጠቅላላ ገቢ (${incomeEntries.size})፡ ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}")
    incomeByCat.forEach { (cat, amt) ->
        part4Finance.add("      - $cat፡ ${MediaAndExportUtils.formatBirr(amt)}")
    }
    part4Finance.add("   • ጠቅላላ ወጪ (${expenseEntries.size})፡ ${MediaAndExportUtils.formatBirr(metrics.totalExpense)}")
    expenseByCat.forEach { (cat, amt) ->
        part4Finance.add("      - $cat፡ ${MediaAndExportUtils.formatBirr(amt)}")
    }
    part4Finance.add("   • ገቢ ከወጪ በላይ / ቀሪ ሒሳብ፡ ${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)}")
    part4Finance.add("   • ከዕቅድ ውጭ፡ ${metrics.unplannedExpenseCount} • የተወራረዱ፡ $settledExpenses • ያልተወራረዱ፡ $unsettledExpenses • ደረሰኝ ፎቶ፡ $receiptPhotoCount")

    // CONDITIONAL 4.3 Fasting Bread section — ONLY included when Fasting Bread forms exist!
    if (hasBreadData) {
        part4Finance.add("4.3 የልማት / የጾም ዳቦ የትርፍና ኪሳራ መግለጫ፡")
        part4Finance.add("   • የወጣ ዳቦ፡ ${metrics.breadTotalIssued} • የተሸጠ ዳቦ፡ ${metrics.breadTotalSold} • ጠቅላላ ገቢ፡ ${MediaAndExportUtils.formatBirr(metrics.breadNetRevenue)}")
        part4Finance.add("   • ያልተከፈለ የነጋዴ ዱቤ፡ ${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)} • አስተዳደራዊ ወጪ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.breadAdminCost)} • የተጣራ ትርፍ፡ ${MediaAndExportUtils.formatBirr(breadNetSurplus)}")
    }

    val balanceSheetNum = if (hasBreadData) "4.4" else "4.3"
    val findingsNum = if (hasBreadData) "4.5" else "4.4"
    part4Finance.add("$balanceSheetNum የንብረት ሚዛን መግለጫ (ሀብት፣ ዕዳና ካፒታል) እና የንብረት ቆጠራ፡")
    part4Finance.add("   • ንግድ ባንክ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.commercialBank)} • ሌላ ባንክ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.otherBank)} • በእጅ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.cashOnHand)}")
    part4Finance.add("   • ኢንቨስትመንት/ቁጠባ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.investmentSavings)} • ተሰብሳቢ ሒሳብ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.receivables)} • ቋሚ ንብረት ዋጋ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.fixedAssetBookValue)}")
    part4Finance.add("   • ጠቅላላ ሀብት፡ ${MediaAndExportUtils.formatBirr(balanceSheet.totalAssets)}")
    part4Finance.add("   • ተከፋይ ዕዳ፡ ${MediaAndExportUtils.formatBirr(balanceSheet.payables)} • የዞረ ካፒታል፡ ${MediaAndExportUtils.formatBirr(balanceSheet.openingCapital)} • የተጣራ ካፒታል፡ ${MediaAndExportUtils.formatBirr(balanceSheet.netCapital(metrics.netFinanceBalance))} • አጠቃላይ ዕዳና ካፒታል፡ ${MediaAndExportUtils.formatBirr(balanceSheet.totalLiabilitiesAndCapital(metrics.netFinanceBalance))}")
    part4Finance.add("   • ቋሚ ንብረት ቆጠራ፡ ${fixedAssets.size} መዛግብት ($totalAssetUnits ብዛት) • ርክክብ ፊርማ፡ $handoverSignedAssets • የዓመት መጨረሻ ርክክብ፡ $yearEndHandoverAssets")
    part4Finance.add("   • የክፍላት ንብረት ቆጠራ፡ ${developmentAssets.size} መዛግብት • ግምታዊ ዋጋ ${MediaAndExportUtils.formatBirr(devAssetsValue)} • የተጎዱ/የጠፉ $damagedOrMissingDevAssets")
    part4Finance.add("$findingsNum መስተካከል ያለባቸው የፋይናንስ ጉዳዮች፡")
    part4Finance.add(
        "   • የተሰብሳቢ ሒሳብ ድርሻ ከጠቅላላ ሀብት፡ ${String.format(Locale.US, "%.1f", balanceSheet.receivableToAssetsPct)}% " +
            if (balanceSheet.isReceivableHighRisk) "(ማስጠንቀቂያ፡ ≥ 20% ደርሷል — አስቸኳይ ስብሰባ ያስፈልጋል!)" else "(በቁጥጥር ሥር)"
    )

    val part5SignOff = mutableListOf(
        "የኦዲት አስተያየት፡ ${selectedOpinion.amharic}",
        selectedOpinion.description,
        "ዋና ዋና ምክረ ሀሳቦች፡"
    )
    part5SignOff.addAll(recommendations.lines().filter { it.isNotBlank() })
    part5SignOff.add("")
    part5SignOff.add("የማረጋገጫ ፊርማዎች፡")
    part5SignOff.add("• የኢንስፔክሽን ንዑስ ክፍል ተጠሪ፡ ${inspectionLeadName.ifBlank { "_______________________" }}   ፊርማ፡ ____________")
    part5SignOff.add("• የፋይናንስ ኦዲት ንዑስ ክፍል ተጠሪ፡ ${financeLeadName.ifBlank { "_______________________" }}   ፊርማ፡ ____________")
    part5SignOff.add("• ${settings.leaderTitle}፡ ${deptHeadName.ifBlank { settings.leaderNamePlaceholder }}   ፊርማ፡ ____________   ማኅተም፡ [    ]")
    part5SignOff.add("")
    part5SignOff.add(MkReportTextDefaults.CLOSING_BLESSING)

    val part4Title = if (hasBreadData) {
        "ክፍል ፬፡ የግቢ ጉባኤው ፋይናንስ፣ በጀት፣ ንብረትና የጾም ዳቦ ሪፖርት"
    } else {
        "ክፍል ፬፡ የግቢ ጉባኤው ፋይናንስ፣ በጀትና ንብረት ሪፖርት"
    }

    return listOf(
        "ሽፋንና የሪፖርቱ ይዘት" to coverAndToc,
        "ክፍል ፩፡ መግቢያና አጠቃላይ የግቢ ጉባኤው የሥራ ግምገማ" to part1Intro,
        "ክፍል ፩.፪፡ የክፍላትና የጽ/ቤት ${settings.fiscalYear} ዓመታዊ ተግባራት እና በጀት (ሙሉ ዝርዝር)" to part1BAnnualPlanAndBudget,
        "ክፍል ፪፡ የኦዲት አገልግሎት ክፍል ዕቅድ አፈጻጸም ሪፖርት" to part2Plan,
        "ክፍል ፫፡ የጽ/ቤትና የ10ሩ ክፍላት ዕቅድ ተፈጻሚነት፣ ወርሃዊ ድርጊት እና ኢንስፔክሽን ሪፖርት" to part3Depts,
        part4Title to part4Finance,
        "ክፍል ፭፡ የኦዲት አስተያየት፣ ምክረ ሀሳቦች፣ ማረጋገጫ ፊርማና መዝጊያ" to part5SignOff
    )
}

private fun appendInspectionReportLines(
    target: MutableList<String>,
    index: Int,
    rep: InspectionReport
) {
    val quorumTxt = if (rep.quorumMet) "ተሟልቷል" else "አልተሟላም"
    val attendees = if (rep.invitedCount > 0L) "${rep.presentCount}/${rep.invitedCount}" else "${rep.presentCount}"
    target.add(
        "      [$index] ሰነድ፡ ${rep.documentRefNo.ifBlank { "—" }} • ቀን፡ ${rep.meetingDate.ifBlank { "—" }} ${rep.auditTime} • ቦታ፡ ${rep.venue.ifBlank { "—" }} • ዓይነት፡ ${inspectionScopeLabelAmharic(rep.auditScopeType)} • ምልዓተ ጉባኤ፡ $quorumTxt ($attendees) • ስጋት፡ ${inspectionRiskLabelAmharic(rep.riskRating)} • ምዘና፡ ${inspectionRatingLabelAmharic(rep.overallAuditRating)}"
    )
    if (rep.approvedAgendas.isNotBlank()) {
        target.add("          ፪. አጀንዳዎችና የዕቅድ ትስስር፡ ${rep.approvedAgendas.replace("\n", " | ")}")
    }
    if (rep.findingParticipation.isNotBlank()) {
        target.add("          ፫/ሀ ምልዓተ ጉባኤና ተሳትፎ፡ ${rep.findingParticipation.replace("\n", " ")}")
    }
    if (rep.findingMinutes.isNotBlank()) {
        target.add("          ፫/ለ ሕጋዊነትና ቃለ ዓዋዲ፡ ${rep.findingMinutes.replace("\n", " ")}")
    }
    if (rep.findingFinancial.isNotBlank()) {
        target.add("          ፫/ሐ ፋይናንስ፣ ንብረትና በጀት፡ ${rep.findingFinancial.replace("\n", " ")}")
    }
    if (rep.findingExecution.isNotBlank()) {
        target.add("          ፫/መ የቀደሙ ውሳኔዎችና ዕቅድ አፈጻጸም፡ ${rep.findingExecution.replace("\n", " ")}")
    }
    if (rep.rootCauses.isNotBlank()) {
        target.add("          ፬. የመንስኤ ትንተና፡ ${rep.rootCauses.replace("\n", " ")}")
    }
    target.add(
        "          ፮. ኦዲተር፡ ${rep.auditorNamePlaceholder.ifBlank { "—" }} (${rep.auditorSignDate.ifBlank { "—" }}) • ያረጋገጠው ኃላፊ፡ ${rep.chairpersonNamePlaceholder.ifBlank { "—" }} (${rep.approverSignDate.ifBlank { "—" }})"
    )
}

fun buildMkEotcFinalCsvRows(
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    annualDocuments: List<DepartmentAnnualDocument>,
    budgetRequests: List<BudgetRequest>,
    inspectionReports: List<InspectionReport>,
    monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    breadDailyReports: List<BreadDailyReport> = emptyList(),
    breadMerchantLogs: List<BreadMerchantLog> = emptyList(),
    selectedPeriod: EotcReportingPeriod,
    selectedOpinion: EotcAuditOpinion,
    docRefNo: String,
    minutesRef: String,
    balanceSheet: MkBalanceSheetInput
): List<List<String>> {
    val hasBreadData = hasFastingBreadActivity(metrics, breadDailyReports, breadMerchantLogs)
    val fourForms = analyzeFourOperationalAuditForms(
        inspectionReports = inspectionReports,
        monthlyAuditSummaries = monthlyAuditSummaries,
        courseInspectionReports = courseInspectionReports,
        monthlyPlans = monthlyPlans
    )
    val annualPlanBudgetAnalysis = analyzeTenDepartmentsAnnualPlanAndBudget(
        fiscalYear = settings.fiscalYear,
        departments = departments,
        annualDocuments = annualDocuments
    )
    val allUnitRelations = buildAllUnitWorkflowRelations(
        departments = departments,
        annualDocuments = annualDocuments,
        strategicTasks = strategicTasks,
        monthlyPlans = monthlyPlans,
        inspectionReports = inspectionReports,
        budgetRequests = budgetRequests,
        financeLedger = financeLedger
    )
    val verification = buildPlanVsInspectionVerification(allUnitRelations, fourForms)
    val rows = mutableListOf(
        listOf("ሽፋን", "የሪፖርት ወቅት", selectedPeriod.amharic, "ቁጥር=$docRefNo • ቃለ ጉባኤ=$minutesRef"),
        listOf("ክፍል ፩.፪ — የ${settings.fiscalYear} ተግባራትና በጀት", "ከ10ሩ ክፍላት ሰነድ የተተነተኑ", "${annualPlanBudgetAnalysis.departmentsWithDocsCount}/${annualPlanBudgetAnalysis.totalTenDepartmentsCount} ክፍላት", "ተግባራት=${annualPlanBudgetAnalysis.totalActivitiesCount} • የ10ሩ ክፍላት በጀት=${MediaAndExportUtils.formatBirr(annualPlanBudgetAnalysis.totalTenDeptsBudgetBirr)}"),
        listOf("ክፍል ፪ — ዕቅድ", "የኦዲት ክፍል ዕቅድ አፈጻጸም", String.format(Locale.US, "%.1f%%", metrics.planExecutionPercent), "${strategicTasks.size} ተግባራት"),
        listOf("ክፍል ፫ — የዕቅድ ተፈጻሚነት ከኢንስፔክሽን", "የተጣጣሙ ክፍላት", "${verification.alignedCount}/${verification.totalUnits}", verification.overallVerificationVerdict),
        listOf("ክፍል ፫ — 1. የኢንስፔክሽን ቅጽ ትንተና", "ጠቅላላ ኢንስፔክሽኖች", "${fourForms.inspectionTotal}", "መደበኛ=${fourForms.inspectionRegular}፣ አስቸኳይ=${fourForms.inspectionEmergency}፣ ምልዓተ ጉባኤ=${String.format(Locale.US, "%.1f%%", fourForms.inspectionQuorumRatePct)}፣ አማካይ ተሳትፎ=${String.format(Locale.US, "%.1f%%", fourForms.inspectionAvgAttendancePct)}፣ ስጋት(ከፍ/መካ/ዝቅ)=${fourForms.inspectionHighRisk}/${fourForms.inspectionMediumRisk}/${fourForms.inspectionLowRisk}፣ የመፍትሔ መጠን=${String.format(Locale.US, "%.1f%%", fourForms.inspectionResolutionRatePct)}"),
        listOf("ክፍል ፫ — 2. ወርሃዊ ማጠቃለያ ሪፖርት ትንተና", "ጠቅላላ ወርሃዊ ማጠቃለያዎች", "${fourForms.monthlySummaryTotal}", "ወራት=${fourForms.monthlySummaryMonths.joinToString("፣ ").ifBlank { "—" }}፣ አማካይ የታዩ ክፍላት=${String.format(Locale.US, "%.1f", fourForms.monthlySummaryAvgDeptsAudited)}፣ ድምር ስጋት=${fourForms.monthlySummaryHighRiskTotal}/${fourForms.monthlySummaryMediumRiskTotal}/${fourForms.monthlySummaryLowRiskTotal}"),
        listOf("ክፍል ፫ — 3. የኮርስ ኢንስፔክሽን ትንተና", "ጠቅላላ የኮርስ ፍተሻዎች", "${fourForms.courseTotal}", "ተማሪዎች=${fourForms.courseTotalStudents} (ወ=${fourForms.courseMaleStudents}፣ ሴ=${fourForms.courseFemaleStudents})፣ ኮርሶች=${fourForms.courseUniqueTitles.size}፣ ስጋት=${fourForms.courseHighRisk}/${fourForms.courseMediumRisk}/${fourForms.courseLowRisk}"),
        listOf("ክፍል ፫ — 4. ወርሃዊ ዕቅድ ትንተና", "ጠቅላላ ወርሃዊ ዕቅዶች", "${fourForms.monthlyPlanTotal}", "የተሸፈኑ ክፍላት=${fourForms.monthlyPlanDeptsCovered}፣ አማካይ ክንውን=${String.format(Locale.US, "%.1f%%", fourForms.monthlyPlanAvgProgressPct)}፣ የታቀደ በጀት=${MediaAndExportUtils.formatBirr(fourForms.monthlyPlanTotalBudget)}፣ የተጠናቀቀ=${fourForms.monthlyPlanCompleted}")
    )
    if (trainingReports.isNotEmpty()) {
        val tr = analyzeTrainingReports(trainingReports)
        rows.add(
            listOf("ክፍል ፫ — 5. የስልጠና ሪፖርት ትንተና", "ጠቅላላ ስልጠናዎች", "${tr.totalReports}", "ተሳታፊዎች=${tr.totalParticipants} (ወ=${tr.maleParticipants}፣ ሴ=${tr.femaleParticipants})፣ በጣም ጥሩ=${tr.excellentCount}፣ ጥሩ=${tr.goodCount}፣ ማሻሻያ=${tr.needsImprovementCount}")
        )
    }
    annualPlanBudgetAnalysis.tenDeptBreakdowns.forEach { b ->
        rows.add(
            listOf(
                "ክፍል ፩.፪ — ዓመታዊ ተግባራት (ለብቻ)",
                b.departmentName,
                "${b.plannedActivities.size} ተግባራት",
                b.plannedActivities.joinToString(" | ").ifBlank { "ሰነድ አልተጫነም" }
            )
        )
        rows.add(
            listOf(
                "ክፍል ፩.፪ — ዓመታዊ በጀት (ለብቻ)",
                b.departmentName,
                MediaAndExportUtils.formatBirr(b.totalPlannedBudgetBirr),
                b.budgetLines.joinToString(" | ").ifBlank { "—" }
            )
        )
    }
    annualPlanBudgetAnalysis.executiveOfficeBreakdown?.let { sec ->
        rows.add(
            listOf(
                "ክፍል ፩.፪ — ጽሕፈት ቤት (ለብቻ)",
                "ጽሕፈት ቤት (የበላይ አስተዳዳሪ)",
                "${sec.plannedActivities.size} ተግባራት • ${MediaAndExportUtils.formatBirr(sec.totalPlannedBudgetBirr)}",
                "ተግባራት: ${sec.plannedActivities.joinToString(" | ").ifBlank { "—" }} || በጀት: ${sec.budgetLines.joinToString(" | ").ifBlank { "—" }}"
            )
        )
    }
    allUnitRelations.forEach { rel ->
        val label = if (ExecutiveOfficeIds.isExecutiveOffice(rel.department)) "ጽሕፈት ቤት (የበላይ አስተዳዳሪ)" else rel.department.amharicName
        rows.add(
            listOf(
                "ክፍል ፫ — ጽ/ቤት እና 10ሩ ክፍላት",
                label,
                "${String.format(Locale.US, "%.0f%%", rel.effectiveExecutionPercent)} (${rel.alignmentLevel.labelAmharic})",
                "የዓመቱ ሰነድ=${rel.annualDocuments.size}፣ ወርሃዊ ዕቅድ=${rel.monthlyPlans.size}፣ ኢንስፔክሽን=${rel.inspections.size}፣ የዓመቱ በጀት=${MediaAndExportUtils.formatBirr(rel.annualPlanBudget)}፣ የተጠየቀ=${MediaAndExportUtils.formatBirr(rel.requestedBudgetTotal)}፣ የወጣ=${MediaAndExportUtils.formatBirr(rel.actualBudgetUsed)}"
            )
        )
    }
    inspectionReports.forEach { rep ->
        rows.add(
            listOf(
                "ክፍል ፫ — የኢንስፔክሽን ቅጽ",
                "${rep.auditedDepartment.ifBlank { rep.meetingTitle }} (${rep.meetingDate})",
                "${inspectionRatingLabelAmharic(rep.overallAuditRating)} / ${inspectionRiskLabelAmharic(rep.riskRating)}",
                "ሰነድ=${rep.documentRefNo} • ምልዓተ ጉባኤ=${if (rep.quorumMet) "ተሟልቷል" else "አልተሟላም"} • አጀንዳ=${rep.approvedAgendas.replace("\n", "; ")} • ግኝት=${listOf(rep.findingParticipation, rep.findingMinutes, rep.findingFinancial, rep.findingExecution).filter { it.isNotBlank() }.joinToString(" | ")}"
            )
        )
    }
    monthlyAuditSummaries.forEach { s ->
        rows.add(
            listOf(
                "ክፍል ፫ — ወርሃዊ ማጠቃለያ ሪፖርት",
                "${s.auditMonth} (${s.fiscalYear})",
                inspectionRatingLabelAmharic(s.overallCenterRating),
                "ሰነድ=${s.documentRefNo} • የታዩ ክፍላት=${s.auditedDepartmentsCount} • ስጋት(ከፍ/መካ/ዝቅ)=${s.highRiskCount}/${s.mediumRiskCount}/${s.lowRiskCount} • ማጠቃለያ=${s.executiveSummary.replace("\n", " ").take(200)}"
            )
        )
    }
    courseInspectionReports.forEach { c ->
        rows.add(
            listOf(
                "ክፍል ፫ — የኮርስ ኢንስፔክሽን",
                "${c.courseTitle} (${c.reportDate})",
                inspectionRiskLabelAmharic(c.riskRating),
                "መምህር=${c.teacherName} • ባች=${c.batchName} • ተማሪዎች=${c.maleStudentCount + c.femaleStudentCount} (ወ:${c.maleStudentCount}/ሴ:${c.femaleStudentCount}) • ዶግማ=${c.findingDogmaAlignment.take(100)} • ክፍተት=${c.feedbackGaps.take(100)} • ምክረ ሀሳብ=${c.feedbackRecommendations.take(100)}"
            )
        )
    }
    trainingReports.forEach { t ->
        rows.add(
            listOf(
                "ክፍል ፫ — የስልጠና ሪፖርት",
                "${t.trainingTitle} (${t.trainingDate})",
                t.overallRating,
                "አዘጋጅ=${t.organizerDepartment} • አሰልጣኝ=${t.trainerName} • ተሳታፊ=${t.maleParticipants + t.femaleParticipants} (ወ:${t.maleParticipants}/ሴ:${t.femaleParticipants}) • ክፍተት=${t.gapsAndChallenges.take(120)}"
            )
        )
    }
    monthlyPlans.forEach { mp ->
        rows.add(
            listOf(
                "ክፍል ፫ — ወርሃዊ ዕቅድ",
                "${mp.departmentName} — ${mp.monthAmharic}",
                "${String.format(Locale.US, "%.0f%%", mp.actualProgressPercent)} (${mp.status})",
                "ዓላማ=${mp.monthlyObjective.ifBlank { mp.activityTitle }} • የታቀደ በጀት=${MediaAndExportUtils.formatBirr(mp.plannedBudget)} • የኦዲት ውጤት=${mp.auditAlignmentScore.ifBlank { "—" }} • አስተያየት=${mp.auditFindingsComments.replace("\n", " ").take(120)}"
            )
        )
    }
    budgetRequests.forEach { req ->
        rows.add(
            listOf(
                "ክፍል ፬ — የበጀት ጥያቄ",
                "${req.departmentName} — ${req.lineItem}",
                MediaAndExportUtils.formatBirr(req.requestedAmount),
                "ሁኔታ=${budgetRequestStatusLabelAmharic(req.status)} • ቃለ ጉባኤ=${req.minutesRef} • ኦዲት=${if (req.auditorCompliant) "ተገዢ" else "በክትትል"}"
            )
        )
    }
    val devAssetsValue = developmentAssets.sumOf { if (it.totalValueBirr > 0.0) it.totalValueBirr else it.unitValueBirr * it.currentBalanceQty }
    rows.add(
        listOf("ክፍል ፬ — ፋይናንስ", "የጸደቀ ዓመታዊ በጀት", MediaAndExportUtils.formatBirr(settings.gaApprovedBudget), "የክፍላት ዕቅድ በጀት=${MediaAndExportUtils.formatBirr(allUnitRelations.sumOf { it.annualPlanBudget })} • ወጪ=${MediaAndExportUtils.formatBirr(metrics.totalSpentBudget)}")
    )
    rows.add(
        listOf("ክፍል ፬ — ፋይናንስ", "ጠቅላላ ገቢ እና ወጪ", MediaAndExportUtils.formatBirr(metrics.totalIncome), "ወጪ=${MediaAndExportUtils.formatBirr(metrics.totalExpense)}፣ ቀሪ=${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)}")
    )
    if (hasBreadData) {
        rows.add(
            listOf("ክፍል ፬ — የጾም ዳቦ", "የተጣራ ትርፍ", MediaAndExportUtils.formatBirr(metrics.breadNetRevenue - balanceSheet.breadAdminCost), "የተሸጠ=${metrics.breadTotalSold}፣ ያልተከፈለ ዱቤ=${MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube)}")
        )
    }
    rows.addAll(
        listOf(
            listOf("ክፍል ፬ — ንብረት ሚዛን", "ጠቅላላ ሀብት", MediaAndExportUtils.formatBirr(balanceSheet.totalAssets), "ተሰብሳቢ=${MediaAndExportUtils.formatBirr(balanceSheet.receivables)} (${String.format(Locale.US, "%.1f%%", balanceSheet.receivableToAssetsPct)})"),
            listOf("ክፍል ፬ — ንብረት ሚዛን", "ጠቅላላ ዕዳና ካፒታል", MediaAndExportUtils.formatBirr(balanceSheet.totalLiabilitiesAndCapital(metrics.netFinanceBalance)), "ተከፋይ=${MediaAndExportUtils.formatBirr(balanceSheet.payables)}፣ ቋሚ ንብረት=${fixedAssets.size}፣ የክፍላት ንብረት=${developmentAssets.size} (${MediaAndExportUtils.formatBirr(devAssetsValue)})"),
            listOf("ክፍል ፭ — አስተያየት", "የኦዲት አስተያየት", selectedOpinion.amharic, selectedOpinion.description)
        )
    )
    return rows
}

fun formatPlanNum(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.US, "%.1f", value)
}

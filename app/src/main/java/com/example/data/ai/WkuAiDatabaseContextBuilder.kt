package com.example.data.ai

import com.example.data.model.*
import com.example.ui.components.OfficialGibiGubaeCharter
import com.example.ui.viewmodel.ExecutiveMetrics
import java.util.Locale

/**
 * Snapshot of all non-secret WKU Gibi Gubae database collections granted to the AI Assistant.
 * Never includes password hashes, API keys, or auth tokens.
 */
data class WkuAiDatabaseSnapshot(
    val settings: SystemSettings = SystemSettings(),
    val metrics: ExecutiveMetrics = ExecutiveMetrics(),
    val departments: List<GibiGubaeDepartment> = emptyList(),
    val strategicTasks: List<StrategicPlanTask> = emptyList(),
    val monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    val annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    val budgetRequests: List<BudgetRequest> = emptyList(),
    val inspectionReports: List<InspectionReport> = emptyList(),
    val monthlyAuditSummaries: List<MonthlyAuditSummaryReport> = emptyList(),
    val courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    val trainingReports: List<TrainingReport> = emptyList(),
    val bylawArticles: List<BylawArticle> = emptyList(),
    val financeLedger: List<FinanceLedgerEntry> = emptyList(),
    val fixedAssets: List<FixedAsset> = emptyList(),
    val developmentAssets: List<DevelopmentAsset> = emptyList(),
    val breadDailyReports: List<BreadDailyReport> = emptyList(),
    val breadMerchantLogs: List<BreadMerchantLog> = emptyList(),
    val breadMerchantSheets: List<BreadMerchantSheet> = emptyList(),
    val teamRosters: List<TeamRosterMember> = emptyList(),
    val allUsers: List<UserProfile> = emptyList(),
    val broadcasts: List<BroadcastNotice> = emptyList(),
    val spiritualTeachings: List<SpiritualTeaching> = emptyList(),
    val dynamicForms: List<DynamicForm> = emptyList(),
    val dynamicFormSubmissions: List<DynamicFormSubmission> = emptyList(),
    val accessRequests: List<AccessRequest> = emptyList()
)

object WkuAiDatabaseContextBuilder {
    private const val MAX_CONTEXT_CHARS = 14_000

    private fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)

    private fun clip(text: String, max: Int = 90): String {
        val cleaned = text.replace("\n", " ").replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= max) cleaned else cleaned.take(max - 1) + "…"
    }

    fun build(snapshot: WkuAiDatabaseSnapshot): String = buildString {
        val s = snapshot.settings
        val m = snapshot.metrics

        appendLine("=== WOLKITE UNIVERSITY GIBI GUBAE OFFICIAL CHARTER ===")
        appendLine("Vision (ርእይ): ${OfficialGibiGubaeCharter.VISION}")
        appendLine("Mission (ተልእኮ): ${OfficialGibiGubaeCharter.MISSION}")
        appendLine("Objectives (ዓላማዎች): ${OfficialGibiGubaeCharter.OBJECTIVES.size} official objectives")
        OfficialGibiGubaeCharter.OBJECTIVES.forEachIndexed { i, obj ->
            appendLine("  ${i + 1}. ${clip(obj, 220)}")
        }

        appendLine("\n=== SETTINGS & EXECUTIVE METRICS ===")
        appendLine("Fiscal Year: ${s.fiscalYear} | Leader Title: ${s.leaderTitle} | Leader: ${s.leaderNamePlaceholder}")
        appendLine("GA Approved Budget: ${money(s.gaApprovedBudget)} ETB (Minutes Ref: ${s.gaMinutesRef.ifBlank { "N/A" }})")
        appendLine("Total Allocated: ${money(m.totalAllocatedBudget)} ETB | Spent: ${money(m.totalSpentBudget)} ETB | Remaining: ${money(m.remainingBudget)} ETB")
        appendLine("Plan Score: ${money(m.totalPlanPointsEarned)} / ${money(m.totalPlanPointsTarget)} (${String.format(Locale.US, "%.1f", m.planExecutionPercent)}%)")
        appendLine("Finance Ledger Totals -> Income: ${money(m.totalIncome)} ETB | Expense: ${money(m.totalExpense)} ETB | Net: ${money(m.netFinanceBalance)} ETB | Unplanned Expenses: ${m.unplannedExpenseCount}")
        appendLine("Fasting Bread Totals -> Issued: ${m.breadTotalIssued} | Sold: ${m.breadTotalSold} | Revenue: ${money(m.breadNetRevenue)} ETB | Bank Deposited: ${money(m.breadBankDeposited)} ETB | Unpaid Merchant Dube: ${money(m.breadUnpaidCreditDube)} ETB")
        appendLine("Bread Price Tiers: ${s.breadPriceTiers} | Pending User Approvals: ${m.pendingUserApprovals} | Pending Budget Requests: ${m.pendingBudgetRequests} | High-Risk Unresolved Findings: ${m.highRiskFindingsCount} | Open Access Requests: ${m.openAccessRequestsCount}")

        // 1. Departments
        appendLine("\n=== DEPARTMENTS (${snapshot.departments.size}) ===")
        snapshot.departments.sortedBy { it.sortOrder }.take(20).forEach { d ->
            val rem = (d.allocatedBudget - d.spentBudget).coerceAtLeast(0.0)
            appendLine("- ${d.amharicName} (${d.code}): head=${d.leaderNamePlaceholder.ifBlank { "N/A" }}, alloc=${money(d.allocatedBudget)}, spent=${money(d.spentBudget)}, rem=${money(rem)}, score=${String.format(Locale.US, "%.1f", d.executionPercent)}%")
        }

        // 2. Strategic Tasks
        if (snapshot.strategicTasks.isNotEmpty()) {
            val doneCount = snapshot.strategicTasks.count { it.status == "completed" || it.status == "done" }
            val inProgCount = snapshot.strategicTasks.count { it.status == "in_progress" }
            appendLine("\n=== STRATEGIC TASKS (${snapshot.strategicTasks.size}; done=$doneCount, in_progress=$inProgCount) ===")
            snapshot.strategicTasks.take(20).forEach { t ->
                appendLine("- [${t.divisionCode}/${t.status}] ${clip(t.titleAmharic, 75)} (pts ${String.format(Locale.US, "%.1f", t.earnedPoints)}/${String.format(Locale.US, "%.1f", t.weightPoints)})")
            }
        }

        // 3. Monthly Action Plans
        if (snapshot.monthlyPlans.isNotEmpty()) {
            appendLine("\n=== MONTHLY ACTION PLANS (${snapshot.monthlyPlans.size}) ===")
            snapshot.monthlyPlans.take(15).forEach { p ->
                appendLine("- [${p.monthAmharic.ifBlank { "Month" }}/${p.status}] ${clip(p.departmentName.ifBlank { p.departmentId }, 35)}: ${clip(p.activityTitle, 65)} | budget=${money(p.plannedBudget)}")
            }
        }

        // 4. Department Annual Documents
        if (snapshot.annualDocuments.isNotEmpty()) {
            appendLine("\n=== DEPARTMENT ANNUAL DOCUMENTS (${snapshot.annualDocuments.size}) ===")
            snapshot.annualDocuments.take(12).forEach { doc ->
                appendLine("- ${clip(doc.departmentName, 35)} (${doc.fiscalYear}): ${clip(doc.fileName.ifBlank { doc.documentTitle }, 55)} | budget=${money(doc.allocatedBudgetBirr)}")
            }
        }

        // 5. Budget Requests
        if (snapshot.budgetRequests.isNotEmpty()) {
            val pending = snapshot.budgetRequests.count { it.status == "pending" }
            val approved = snapshot.budgetRequests.count { it.status == "approved" }
            appendLine("\n=== BUDGET REQUESTS (${snapshot.budgetRequests.size}; pending=$pending, approved=$approved) ===")
            snapshot.budgetRequests.take(15).forEach { r ->
                appendLine("- [${r.status}] ${clip(r.departmentName, 30)}: ${money(r.requestedAmount)} ETB — ${clip(r.purpose, 65)}")
            }
        }

        // 6. Finance Ledger Entries
        if (snapshot.financeLedger.isNotEmpty()) {
            val recent = snapshot.financeLedger.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(25)
            appendLine("\n=== FINANCE LEDGER (${snapshot.financeLedger.size} entries, latest ${recent.size}) ===")
            recent.forEach { e ->
                val catInfo = if (e.category.isNotBlank()) " | cat=${clip(e.category, 20)}" else ""
                val refInfo = if (e.minutesRef.isNotBlank()) " | ref=${clip(e.minutesRef, 20)}" else ""
                val unplanned = if (e.unplannedFlag) " | UNPLANNED" else ""
                val settled = if (e.settledFlag) " | SETTLED" else ""
                val dept = e.departmentName.ifBlank { e.departmentId }
                appendLine("- [${e.entryType}] ${e.entryDate} | ${money(e.amount)} ETB | dept=${clip(dept, 20)} | ${clip(e.description, 60)}$catInfo$refInfo$unplanned$settled")
            }
        }

        // 7. Fasting Bread Daily Reports
        if (snapshot.breadDailyReports.isNotEmpty()) {
            val recentBread = snapshot.breadDailyReports.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(20)
            appendLine("\n=== FASTING BREAD DAILY REPORTS (${snapshot.breadDailyReports.size}, latest ${recentBread.size}) ===")
            recentBread.forEach { b ->
                appendLine("- W${b.weekNumber} ${b.reportDate} (${b.monthLabel}): issued=${b.totalIssued}, needy=${b.givenToNeedy}, sold=${b.soldCount}, rev=${money(b.totalRevenueBirr)} ETB, bank=${money(b.bankDepositedBirr)} ETB")
            }
        }

        // 8. Bread Merchant Logs & Sheets
        if (snapshot.breadMerchantLogs.isNotEmpty() || snapshot.breadMerchantSheets.isNotEmpty()) {
            val unpaidCount = snapshot.breadMerchantLogs.count { !it.settled && it.unpaidCreditToday > 0.0 }
            appendLine("\n=== BREAD MERCHANTS (logs=${snapshot.breadMerchantLogs.size}, unpaidLogs=$unpaidCount, sheets=${snapshot.breadMerchantSheets.size}) ===")
            snapshot.breadMerchantLogs.sortedByDescending { it.unpaidCreditToday }.take(15).forEach { ml ->
                val st = if (ml.settled) "settled" else "UNPAID=${money(ml.unpaidCreditToday)}"
                appendLine("- ${ml.reportDate} ${clip(ml.merchantName, 25)}: qty=${ml.breadCount}, birr=${money(ml.breadBirr)}, $st")
            }
            snapshot.breadMerchantSheets.take(8).forEach { sh ->
                val dates = listOf(sh.dateOne, sh.dateTwo).filter { it.isNotBlank() }.joinToString("/")
                val sold = listOf(sh.d1SoldBread, sh.d2SoldBread).filter { it.isNotBlank() }.joinToString("/")
                val net = listOf(sh.d1NetIncomeBirr, sh.d2NetIncomeBirr).filter { it.isNotBlank() }.joinToString("/")
                appendLine("- Sheet: ${clip(sh.sheetTitle.ifBlank { "Untitled" }, 35)} | dates=${dates.ifBlank { "N/A" }} | sold=${sold.ifBlank { "0" }} | net=${net.ifBlank { "0" }}")
            }
        }

        // 9. Inspection Reports
        if (snapshot.inspectionReports.isNotEmpty()) {
            val highRisk = snapshot.inspectionReports.count { it.riskRating == "high" }
            appendLine("\n=== INSPECTION REPORTS (${snapshot.inspectionReports.size}; highRisk=$highRisk) ===")
            snapshot.inspectionReports.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(15).forEach { ir ->
                val summary = ir.meetingTitle.ifBlank { ir.findingExecution.ifBlank { ir.findingFinancial } }
                appendLine("- [${ir.riskRating}/${ir.overallAuditRating}/${ir.status}] ${ir.meetingDate} | ${clip(ir.auditedDepartment, 28)}: ${clip(summary, 70)}")
            }
        }

        // 10. Monthly Audit Summaries
        if (snapshot.monthlyAuditSummaries.isNotEmpty()) {
            appendLine("\n=== MONTHLY AUDIT SUMMARIES (${snapshot.monthlyAuditSummaries.size}) ===")
            snapshot.monthlyAuditSummaries.take(10).forEach { ms ->
                appendLine("- ${ms.auditMonth} (${ms.fiscalYear}) [rating=${ms.overallCenterRating}, H=${ms.highRiskCount}/M=${ms.mediumRiskCount}/L=${ms.lowRiskCount}]: ${clip(ms.executiveSummary, 80)}")
            }
        }

        // 11. Course Inspection Reports
        if (snapshot.courseInspectionReports.isNotEmpty()) {
            appendLine("\n=== COURSE INSPECTION REPORTS (${snapshot.courseInspectionReports.size}) ===")
            snapshot.courseInspectionReports.take(12).forEach { c ->
                val totalStudents = c.maleStudentCount + c.femaleStudentCount
                val loc = c.resolvedCourseLocation().ifBlank { "N/A" }
                appendLine("- ${c.reportDate} | topic=${clip(c.courseTitle, 40)} | teacher=${clip(c.teacherName, 25)} | batch=${clip(c.batchName, 18)} | location=${clip(loc, 25)} | students=$totalStudents")
            }
        }

        // 12. Training Reports
        if (snapshot.trainingReports.isNotEmpty()) {
            appendLine("\n=== TRAINING REPORTS (${snapshot.trainingReports.size}) ===")
            snapshot.trainingReports.take(12).forEach { tr ->
                val participants = tr.maleParticipants + tr.femaleParticipants
                appendLine("- ${tr.trainingDate} | ${clip(tr.trainingTitle, 45)} | participants=$participants")
            }
        }

        // 13. Fixed & Development Assets
        if (snapshot.fixedAssets.isNotEmpty() || snapshot.developmentAssets.isNotEmpty()) {
            val devVal = snapshot.developmentAssets.sumOf { it.totalValueBirr }
            appendLine("\n=== ASSETS (Fixed=${snapshot.fixedAssets.size} items | Dev=${snapshot.developmentAssets.size} items, value=${money(devVal)} ETB) ===")
            snapshot.fixedAssets.take(10).forEach { a ->
                appendLine("- Fixed [${a.assetCode}]: ${clip(a.assetName, 35)} qty=${a.quantity} cond=${a.condition} dept=${clip(a.assignedDepartment, 20)}")
            }
            snapshot.developmentAssets.take(10).forEach { a ->
                appendLine("- Dev: ${clip(a.itemName, 35)} qty=${a.currentBalanceQty} val=${money(a.totalValueBirr)}")
            }
        }

        // 14. Bylaw Articles
        if (snapshot.bylawArticles.isNotEmpty()) {
            appendLine("\n=== BYLAW ARTICLES / ቃለ ዓዋዲ (${snapshot.bylawArticles.size}) ===")
            snapshot.bylawArticles.take(15).forEach { b ->
                appendLine("- ቁጥር ${b.articleNumber} ${clip(b.amharicTitle, 45)}: ${clip(b.summaryAmharic, 65)}")
            }
        }

        // 15. Team Rosters & Users (no sensitive hashes/tokens)
        if (snapshot.teamRosters.isNotEmpty() || snapshot.allUsers.isNotEmpty()) {
            val approvedUsers = snapshot.allUsers.count { it.status == UserStatuses.APPROVED }
            val pendingUsers = snapshot.allUsers.count { it.status == UserStatuses.PENDING }
            appendLine("\n=== TEAM & MEMBERS (rosters=${snapshot.teamRosters.size}, users=${snapshot.allUsers.size}, approved=$approvedUsers, pending=$pendingUsers) ===")
            snapshot.teamRosters.groupBy { it.section.ifBlank { "other" } }.forEach { (sec, members) ->
                appendLine("- Section '$sec': ${members.size} members (e.g. ${members.take(5).joinToString(", ") { it.memberNamePlaceholder }})")
            }
        }

        // 16. Broadcasts, Teachings, Dynamic Forms & Access Requests
        if (snapshot.broadcasts.isNotEmpty()) {
            appendLine("\n=== BROADCASTS/NOTICES (${snapshot.broadcasts.size}) ===")
            snapshot.broadcasts.take(10).forEach { n ->
                appendLine("- [${n.targetTeam}/${n.priority}] ${clip(n.title, 50)}: ${clip(n.message, 60)}")
            }
        }
        if (snapshot.spiritualTeachings.isNotEmpty()) {
            appendLine("\n=== PUBLISHED SPIRITUAL TEACHINGS IN APP (${snapshot.spiritualTeachings.size}) ===")
            snapshot.spiritualTeachings.take(10).forEach { st ->
                appendLine("- ${clip(st.title, 55)} by ${clip(st.authorName, 25)}")
            }
        }
        if (snapshot.dynamicForms.isNotEmpty() || snapshot.dynamicFormSubmissions.isNotEmpty()) {
            appendLine("\n=== DYNAMIC FORMS (${snapshot.dynamicForms.size} forms, ${snapshot.dynamicFormSubmissions.size} submissions) ===")
            snapshot.dynamicForms.take(10).forEach { f ->
                appendLine("- Form: ${clip(f.title, 50)}")
            }
        }
        if (snapshot.accessRequests.isNotEmpty()) {
            appendLine("\n=== ACCESS REQUESTS (${snapshot.accessRequests.size}; open=${snapshot.accessRequests.count { it.status == "open" }}) ===")
        }
    }.take(MAX_CONTEXT_CHARS)
}

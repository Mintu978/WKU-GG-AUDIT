package com.example.ui.components

import com.example.data.model.*
import com.example.utils.ExportAttachment
import com.example.utils.MediaAndExportUtils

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

internal fun collectQuarterlyExportAttachments(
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

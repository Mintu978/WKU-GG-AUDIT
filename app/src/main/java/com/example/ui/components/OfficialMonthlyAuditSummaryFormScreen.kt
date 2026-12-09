package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CourseInspectionReport
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.MonthlyAuditSummaryReport
import com.example.data.model.SystemSettings
import com.example.data.model.TrainingReport
import com.example.data.model.resolveOwnerHeadName
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils
import java.util.Locale

private val SUMMARY_MONTHS = listOf(
    "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
    "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
)

private data class SimpleDeptAuditRow(
    val departmentName: String,
    val meetingType: String = "መደበኛ",
    val statusNote: String = "ሪፖርት አልቀረበም",
    val auditRating: String = "ማሻሻያ የሚሻው",
    val riskLevel: String = "መካከለኛ"
)

private data class SimpleCorrectiveActionRow(
    val departmentName: String = "",
    val gap: String = "",
    val action: String = "",
    val responsible: String = "",
    val deadline: String = "ቀጣይ ወር"
)

/**
 * Excludes BOTH ጽሕፈት ቤት (Secretariat/Executive Office) AND ኦዲትና ኢንስፔክሽን ክፍል
 * from the Monthly Audit Summary and Meeting Inspections so strictly the 9 audited departments are evaluated.
 */
fun isExcludedFromMonthlyAuditSummary(dept: GibiGubaeDepartment): Boolean {
    if (ExecutiveOfficeIds.isExecutiveOffice(dept)) return true
    val idLower = dept.id.trim().lowercase(Locale.ROOT)
    val am = dept.amharicName.trim()
    val en = dept.englishName.trim().lowercase(Locale.ROOT)
    return idLower == "dept_10" ||
        am.contains("ኦዲት") ||
        am.contains("ኢንስፔክሽን") ||
        am.contains("ጽሕፈት") ||
        am.contains("ጽህፈት") ||
        en.contains("audit") ||
        en.contains("inspection") ||
        en.contains("secretariat")
}

private fun isExcludedDepartmentLabel(label: String): Boolean {
    val clean = label.trim()
    if (clean.isBlank()) return false
    val lower = clean.lowercase(Locale.ROOT)
    return clean.contains("ጽሕፈት ቤት") ||
        clean.contains("ጽህፈት ቤት") ||
        clean.contains("ኦዲትና ኢንስፔክሽን") ||
        clean.contains("ኦዲት ክፍል") ||
        clean.contains("የኦዲት") ||
        lower.contains("secretariat") ||
        lower.contains("audit & inspection") ||
        lower.contains("audit department")
}

private fun sanitizeAndRenumberTableRows(rawTable: String): List<String> {
    val filtered = rawTable.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .filterNot { line ->
            val parts = line.split("|").map { it.trim() }
            val deptCol = parts.getOrElse(1) { line }
            isExcludedDepartmentLabel(deptCol)
        }
    return filtered.mapIndexed { idx, line ->
        val parts = line.split("|").map { it.trim() }
        if (parts.size >= 2 && parts[0].all { it.isDigit() }) {
            (listOf("${idx + 1}") + parts.drop(1)).joinToString(" | ")
        } else {
            line
        }
    }
}

private fun parseDeptAuditRows(rawTable: String, fallbackDepts: List<GibiGubaeDepartment>): List<SimpleDeptAuditRow> {
    val parsed = sanitizeAndRenumberTableRows(rawTable).mapNotNull { line ->
        val parts = line.split("|").map { it.trim() }
        if (parts.size < 2) null
        else SimpleDeptAuditRow(
            departmentName = parts.getOrElse(1) { "" }.ifBlank { "ክፍል" },
            meetingType = parts.getOrElse(2) { "መደበኛ" }.ifBlank { "መደበኛ" },
            statusNote = parts.getOrElse(3) { "" },
            auditRating = parts.getOrElse(4) { "ማሻሻያ የሚሻው" }.ifBlank { "ማሻሻያ የሚሻው" },
            riskLevel = parts.getOrElse(5) { "መካከለኛ" }.ifBlank { "መካከለኛ" }
        )
    }
    if (parsed.isNotEmpty()) return parsed
    return fallbackDepts
        .filterNot { isExcludedFromMonthlyAuditSummary(it) }
        .sortedBy { it.sortOrder }
        .map { SimpleDeptAuditRow(departmentName = it.amharicName) }
}

private fun serializeDeptAuditRows(rows: List<SimpleDeptAuditRow>): String =
    rows.mapIndexed { idx, row ->
        val num = idx + 1
        val dept = row.departmentName.replace("|", "/").trim()
        val type = row.meetingType.replace("|", "/").trim().ifBlank { "መደበኛ" }
        val note = row.statusNote.replace("|", "/").trim().ifBlank { "በክትትል ላይ" }
        val rating = row.auditRating.replace("|", "/").trim().ifBlank { "ማሻሻያ የሚሻው" }
        val risk = row.riskLevel.replace("|", "/").trim().ifBlank { "መካከለኛ" }
        "$num | $dept | $type | $note | $rating | $risk"
    }.joinToString("\n")

private fun parseSimpleCorrectiveActionRows(rawTable: String): List<SimpleCorrectiveActionRow> {
    return sanitizeAndRenumberTableRows(rawTable).mapNotNull { line ->
        val parts = line.split("|").map { it.trim() }
        if (parts.size < 3) null
        else SimpleCorrectiveActionRow(
            departmentName = parts.getOrElse(1) { "" },
            gap = parts.getOrElse(2) { "" },
            action = parts.getOrElse(3) { "" },
            responsible = parts.getOrElse(4) { "" },
            deadline = parts.getOrElse(5) { "ቀጣይ ወር" }
        )
    }
}

private fun serializeCorrectiveActionRows(rows: List<SimpleCorrectiveActionRow>): String =
    rows.filter { it.gap.isNotBlank() || it.action.isNotBlank() || it.departmentName.isNotBlank() }
        .mapIndexed { idx, r ->
            val num = idx + 1
            val dept = r.departmentName.replace("|", "/").trim().ifBlank { "9ኙ ክፍሎች" }
            val gap = r.gap.replace("|", "/").trim().ifBlank { "—" }
            val act = r.action.replace("|", "/").trim().ifBlank { "—" }
            val resp = r.responsible.replace("|", "/").trim().ifBlank { "የክፍሉ ተጠሪ" }
            val due = r.deadline.replace("|", "/").trim().ifBlank { "ቀጣይ ወር" }
            "$num | $dept | $gap | $act | $resp | $due"
        }.joinToString("\n")

private fun departmentMatchesText(dept: GibiGubaeDepartment, rawTarget: String): Boolean {
    val target = rawTarget.trim()
    if (target.isBlank()) return false
    val deptAm = dept.amharicName.trim()
    val prefix = deptAm.take(8)
    return target.equals(deptAm, ignoreCase = true) ||
        (prefix.length >= 4 && target.contains(prefix, ignoreCase = true)) ||
        (dept.englishName.isNotBlank() && target.contains(dept.englishName.trim(), ignoreCase = true))
}

/**
 * Auto-aggregates strictly the 9 audited departments' meeting inspections and activities
 * into a clean, ready-to-export MonthlyAuditSummaryReport (zero percentage/progress numbers).
 */
fun buildAutoAggregatedMonthlySummary(
    monthName: String,
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    inspectionReports: List<InspectionReport>,
    defaultAuditorName: String,
    defaultLeaderName: String,
    monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList()
): MonthlyAuditSummaryReport {
    val today = EthiopianCalendarUtils.todayFormatted()
    val auditedNineDepts = departments
        .filterNot { isExcludedFromMonthlyAuditSummary(it) }
        .sortedBy { it.sortOrder }
        .ifEmpty {
            (1..9).map { idx -> GibiGubaeDepartment(id = "dept_$idx", sortOrder = idx.toLong(), amharicName = "ክፍል $idx") }
        }
    val totalDepts = auditedNineDepts.size

    val eligibleMeetingReports = inspectionReports.filterNot { rep ->
        isExcludedDepartmentLabel(rep.auditedDepartment.ifBlank { rep.meetingTitle })
    }
    val monthMeetingMatches = eligibleMeetingReports.filter { rep ->
        rep.meetingDate.contains(monthName, ignoreCase = true) ||
            rep.meetingTitle.contains(monthName, ignoreCase = true) ||
            rep.documentRefNo.contains(monthName, ignoreCase = true)
    }
    val sourceReports = monthMeetingMatches.ifEmpty { eligibleMeetingReports }

    val monthPlans = monthlyPlans.filter { it.monthAmharic.equals(monthName, ignoreCase = true) }
        .ifEmpty { monthlyPlans }
    val monthCourses = courseInspectionReports.filter {
        it.reportDate.contains(monthName, ignoreCase = true) || it.auditorDate.contains(monthName, ignoreCase = true)
    }.ifEmpty { courseInspectionReports }
    val monthTrainings = trainingReports.filter {
        it.trainingDate.contains(monthName, ignoreCase = true)
    }.ifEmpty { trainingReports }

    val latestMeetingByDept = auditedNineDepts.associateWith { dept ->
        sourceReports.firstOrNull { rep ->
            departmentMatchesText(dept, rep.auditedDepartment.ifBlank { rep.meetingTitle })
        }
    }

    val auditedMeetingCount = latestMeetingByDept.values.count { it != null }.toLong()
    var highCount = 0L
    var medCount = 0L
    var lowCount = 0L
    var quorumMetCount = 0
    var totalPresent = 0L
    var plansSubmittedCount = 0

    val statusRows = mutableListOf<String>()
    val questionsRows = mutableListOf<String>()
    val agendaRows = mutableListOf<String>()
    val capRows = mutableListOf<String>()

    val participationNotes = mutableListOf<String>()
    val legalityNotes = mutableListOf<String>()
    val financeNotes = mutableListOf<String>()
    val followUpNotes = mutableListOf<String>()
    val rootCauseNotes = mutableListOf<String>()

    var capIndex = 1
    auditedNineDepts.forEachIndexed { idx, dept ->
        val num = idx + 1
        val rep = latestMeetingByDept[dept]
        val deptPlans = monthPlans.filter {
            it.departmentId == dept.id || departmentMatchesText(dept, it.departmentName)
        }
        val deptCourses = monthCourses.filter {
            dept.id == "dept_1" ||
                dept.amharicName.contains("ትምህርት") ||
                departmentMatchesText(dept, it.courseTitle) ||
                departmentMatchesText(dept, it.batchName)
        }
        val deptTrainings = monthTrainings.filter {
            departmentMatchesText(dept, it.organizerDepartment)
        }
        if (deptPlans.isNotEmpty()) plansSubmittedCount += 1

        val otherActivitySummary = buildList {
            if (deptPlans.isNotEmpty()) {
                val totalBud = deptPlans.sumOf { it.plannedBudget }
                add("ወርሐዊ ዕቅድ (${deptPlans.size}) • በጀት ${MediaAndExportUtils.formatBirr(totalBud)}")
            }
            if (deptCourses.isNotEmpty()) add("ኮርስ ኢንስፔክሽን (${deptCourses.size})")
            if (deptTrainings.isNotEmpty()) add("ስልጠና (${deptTrainings.size})")
        }.joinToString(" • ")

        if (rep != null) {
            if (rep.quorumMet) quorumMetCount += 1
            totalPresent += rep.presentCount
            val (maleCount, femaleCount) = parseGenderAttendanceMeta(rep.venue)
            val genderInfo = if (maleCount > 0L || femaleCount > 0L) " (ወ:$maleCount/ሴ:$femaleCount)" else ""
            val scopeAm = if (rep.auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
            val quorumAm = if (rep.quorumMet) {
                "ምልዓተ ጉባኤ ተሟልቷል (ተሳታፊ ${rep.presentCount}$genderInfo)"
            } else {
                "ምልዓተ ጉባኤ አልተሟላም (ተሳታፊ ${rep.presentCount}$genderInfo)"
            }
            val ratingAm = when (rep.overallAuditRating) {
                "satisfactory" -> "በጣም ጥሩ"
                "unsatisfactory" -> "አጥጋቢ ያልሆነ"
                else -> "ማሻሻያ የሚሻው"
            }
            val riskAm = when (rep.riskRating.lowercase(Locale.ROOT)) {
                "high" -> { highCount += 1; "ከፍተኛ" }
                "medium" -> { medCount += 1; "መካከለኛ" }
                else -> { lowCount += 1; "ዝቅተኛ" }
            }
            statusRows.add("$num | ${dept.amharicName} | $scopeAm | $quorumAm | $ratingAm | $riskAm")

            val qSummary = rep.findingParticipation.ifBlank { "የስብሰባ ሂደትና ጥንካሬዎች ተመዝግበዋል" }.replace("|", "/")
            val respSummary = if (rep.status == "resolved") "ምላሽ ተሰጥቷል" else "በክትትል ላይ"
            questionsRows.add("$num | ${dept.amharicName} | ${qSummary.take(120)} | $respSummary")

            val parsedAgendas = parseInspectionAgendas(rep.approvedAgendas)
            if (parsedAgendas.isEmpty()) {
                agendaRows.add("$num | ${dept.amharicName} | ሀ | ${rep.meetingTitle.ifBlank { "መደበኛ የክፍል ውይይት" }} | ውሳኔ ተሰጥቷል")
            } else {
                parsedAgendas.take(4).forEachIndexed { aIdx, ag ->
                    val topicTxt = ag.topic.replace("|", "/").ifBlank { "አጀንዳ ${aIdx + 1}" }
                    val decTxt = ag.decision.replace("|", "/").ifBlank { "ውሳኔ ተሰጥቷል" }
                    agendaRows.add("$num | ${dept.amharicName} | ${ethiopicLetterForIndex(aIdx)} | ${topicTxt.take(100)} | ${decTxt.take(80)}")
                }
            }

            if (rep.findingParticipation.isNotBlank()) {
                participationNotes.add("• ${dept.amharicName}፡ ${rep.findingParticipation}")
            }
            if (rep.findingMinutes.isNotBlank()) legalityNotes.add("• ${dept.amharicName}፡ ${rep.findingMinutes}")
            if (rep.findingFinancial.isNotBlank()) {
                financeNotes.add("• ${dept.amharicName}፡ ${rep.findingFinancial}")
            } else if (deptPlans.isNotEmpty() && deptPlans.sumOf { it.plannedBudget } > 0.0) {
                financeNotes.add("• ${dept.amharicName}፡ በወርሐዊ ዕቅድ የታቀደ በጀት ${MediaAndExportUtils.formatBirr(deptPlans.sumOf { it.plannedBudget })}")
            }

            val combinedFollowUp = listOfNotNull(
                rep.findingExecution.takeIf { it.isNotBlank() },
                otherActivitySummary.takeIf { it.isNotBlank() }
            ).joinToString(" — ")
            if (combinedFollowUp.isNotBlank()) followUpNotes.add("• ${dept.amharicName}፡ $combinedFollowUp")
            if (rep.rootCauses.isNotBlank()) rootCauseNotes.add("• ${dept.amharicName}፡ ${rep.rootCauses}")

            val parsedCaps = parseInspectionCorrectiveRows(rep.correctiveActions)
            parsedCaps.take(3).forEach { row ->
                val gap = row.identifiedGap.ifBlank { "የታየ ክፍተት" }.replace("|", "/")
                val action = row.correctiveAction.ifBlank { "የማሻሻያ እርምጃ" }.replace("|", "/")
                val owner = row.responsibleParty.ifBlank { dept.leaderNamePlaceholder.ifBlank { "የክፍሉ ተጠሪ" } }
                val due = row.targetDate.ifBlank { "ቀጣይ ወር" }
                capRows.add("$capIndex | ${dept.amharicName} | $gap | $action | $owner | $due")
                capIndex += 1
            }
        } else {
            val activityBadge = if (otherActivitySummary.isNotBlank()) {
                "የስብሰባ ኢንስፔክሽን አልቀረበም ($otherActivitySummary)"
            } else {
                "የወሩ ኢንስፔክሽን አልቀረበም"
            }
            statusRows.add("$num | ${dept.amharicName} | መደበኛ | $activityBadge | ማሻሻያ የሚሻው | መካከለኛ")
            if (otherActivitySummary.isNotBlank()) {
                followUpNotes.add("• ${dept.amharicName}፡ $otherActivitySummary")
            }
            medCount += 1
        }
    }

    val overallRating = when {
        highCount >= 3L -> "unsatisfactory"
        highCount >= 1L || medCount >= 3L || auditedMeetingCount < totalDepts.toLong() -> "needs_improvement"
        else -> "satisfactory"
    }

    val totalTrainingAttendees = monthTrainings.sumOf { it.maleParticipants + it.femaleParticipants }
    val execSummary = buildString {
        append("በ$monthName ወር ($fiscalYear) ከ$totalDepts የግቢ ጉባኤ ክፍሎች ውስጥ የ$auditedMeetingCount ክፍሎች የስብሰባ ኢንስፔክሽን ተተንትኗል። ")
        if (auditedMeetingCount > 0L) {
            append("ምልዓተ ጉባኤ ያሟሉ $quorumMetCount ክፍሎች (ጠቅላላ ተሳታፊ $totalPresent)። ")
        }
        append("ወርሐዊ ዕቅድ ያቀረቡ $plansSubmittedCount ክፍሎች፣ ${monthCourses.size} የኮርስ ኢንስፔክሽን እና ${monthTrainings.size} ስልጠናዎች ($totalTrainingAttendees ተሳታፊ) ተገምግመዋል።")
    }

    val resolvedOwnerHead = resolveOwnerHeadName(null, defaultLeaderName)

    return MonthlyAuditSummaryReport(
        documentRefNo = "ኢ/ኦ/ተ/ቤ/ክ/ውስጥ-ኦዲት/ወርሃዊ/$fiscalYear",
        auditMonth = monthName,
        fiscalYear = fiscalYear,
        completionDate = today,
        auditedDepartmentsCount = auditedMeetingCount.coerceIn(0L, totalDepts.toLong()),
        executiveSummary = execSummary,
        coverageNotes = "$auditedMeetingCount / $totalDepts ክፍሎች ኢንስፔክሽን ተደርጓል • $plansSubmittedCount ወርሐዊ ዕቅድ • ${monthCourses.size} ኮርስ • ${monthTrainings.size} ስልጠና",
        deptStatusTable = statusRows.joinToString("\n"),
        quorumParticipationSummary = participationNotes.joinToString("\n").ifBlank {
            "በ$monthName ወር የ9ኙ ክፍሎች የምልዓተ ጉባኤና የአባላት ተሳትፎ ሁኔታ በሰንጠረዡ ተጠቃሏል።"
        },
        memberQuestionsTable = questionsRows.joinToString("\n"),
        legalitySummary = legalityNotes.joinToString("\n").ifBlank {
            "የተላለፉ ውሳኔዎች ከቃለ ዓዋዲና ከማኅበረ ቅዱሳን መተዳደሪያ ደንብ ጋር መጣጣማቸው ተፈትሿል።"
        },
        financeAssetSummary = financeNotes.joinToString("\n").ifBlank {
            "የ9ኙ ክፍሎች የበጀት አጠቃቀምና የንብረት ቁጥጥር ሁኔታ ተገምግሟል።"
        },
        followUpPlanSummary = followUpNotes.joinToString("\n").ifBlank {
            "የወርሐዊ ዕቅድ አፈጻጸምና የክትትል ሥራዎች ተጠቃለዋል።"
        },
        agendasTable = agendaRows.joinToString("\n"),
        rootCauseSummary = rootCauseNotes.joinToString("\n").ifBlank {
            "ለታዩ የአሠራር ክፍተቶች ዋና መንስኤዎች ተለይተዋል።"
        },
        highRiskCount = highCount,
        mediumRiskCount = medCount,
        lowRiskCount = lowCount,
        overallCenterRating = overallRating,
        correctiveActionsTable = capRows.joinToString("\n").ifBlank {
            "1 | 9ኙ ክፍሎች | ወቅታዊ የስብሰባ ኢንስፔክሽንና ዕቅድ አቀራረብ | በወሩ መጨረሻ ቅጾችን በወቅቱ ማቅረብ | የክፍላት ተጠሪዎች | ቀጣይ ወር"
        },
        leadAuditorName = defaultAuditorName,
        leadAuditorTitle = "ዋና ኦዲተር / ተቆጣጣሪ",
        leadAuditorDate = today,
        auditHeadName = resolvedOwnerHead,
        auditHeadTitle = "የኦዲት አገልግሎት ኃላፊ",
        auditHeadDate = today,
        centerDirectorName = "",
        centerDirectorTitle = "የማዕከሉ ዋና አመራር",
        centerDirectorDate = today
    )
}

/**
 * Redesigned, easy, and clean Monthly Audit Summary Form with structured department cards,
 * structured corrective-action cards, and one-tap PDF / Word export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialMonthlyAuditSummaryFormScreen(
    departments: List<GibiGubaeDepartment>,
    inspectionReports: List<InspectionReport>,
    settings: SystemSettings,
    defaultAuditorName: String,
    existingReport: MonthlyAuditSummaryReport? = null,
    monthlyPlans: List<MonthlyActionPlan> = emptyList(),
    courseInspectionReports: List<CourseInspectionReport> = emptyList(),
    trainingReports: List<TrainingReport> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (MonthlyAuditSummaryReport) -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current

    val resolvedOwnerHead = remember(settings.leaderNamePlaceholder, existingReport) {
        resolveOwnerHeadName(existingReport?.auditHeadName, settings.leaderNamePlaceholder)
    }

    val initialReport = remember(existingReport, resolvedOwnerHead) {
        existingReport?.copy(
            deptStatusTable = sanitizeAndRenumberTableRows(existingReport.deptStatusTable).joinToString("\n"),
            memberQuestionsTable = sanitizeAndRenumberTableRows(existingReport.memberQuestionsTable).joinToString("\n"),
            agendasTable = sanitizeAndRenumberTableRows(existingReport.agendasTable).joinToString("\n"),
            correctiveActionsTable = sanitizeAndRenumberTableRows(existingReport.correctiveActionsTable).joinToString("\n"),
            auditHeadName = resolvedOwnerHead
        ) ?: buildAutoAggregatedMonthlySummary(
            monthName = EthiopianCalendarUtils.currentMonthAmharic(),
            fiscalYear = settings.fiscalYear,
            departments = departments,
            inspectionReports = inspectionReports,
            defaultAuditorName = defaultAuditorName,
            defaultLeaderName = resolvedOwnerHead,
            monthlyPlans = monthlyPlans,
            courseInspectionReports = courseInspectionReports,
            trainingReports = trainingReports
        )
    }

    var documentRefNo by remember(existingReport) { mutableStateOf(initialReport.documentRefNo) }
    var auditMonth by remember(existingReport) { mutableStateOf(initialReport.auditMonth) }
    var fiscalYear by remember(existingReport) { mutableStateOf(initialReport.fiscalYear) }
    var completionDate by remember(existingReport) { mutableStateOf(initialReport.completionDate) }
    var executiveSummary by remember(existingReport) { mutableStateOf(initialReport.executiveSummary) }
    var coverageNotes by remember(existingReport) { mutableStateOf(initialReport.coverageNotes) }

    var deptRows by remember(existingReport) {
        mutableStateOf(parseDeptAuditRows(initialReport.deptStatusTable, departments))
    }
    var correctiveRows by remember(existingReport) {
        mutableStateOf(
            parseSimpleCorrectiveActionRows(initialReport.correctiveActionsTable).ifEmpty {
                listOf(SimpleCorrectiveActionRow())
            }
        )
    }

    var quorumSummary by remember(existingReport) { mutableStateOf(initialReport.quorumParticipationSummary) }
    var legalitySummary by remember(existingReport) { mutableStateOf(initialReport.legalitySummary) }
    var financeAssetSummary by remember(existingReport) { mutableStateOf(initialReport.financeAssetSummary) }
    var followUpSummary by remember(existingReport) { mutableStateOf(initialReport.followUpPlanSummary) }
    var rootCauseSummary by remember(existingReport) { mutableStateOf(initialReport.rootCauseSummary) }
    var memberQuestionsTable by remember(existingReport) { mutableStateOf(initialReport.memberQuestionsTable) }
    var agendasTable by remember(existingReport) { mutableStateOf(initialReport.agendasTable) }
    var overallRating by remember(existingReport) { mutableStateOf(initialReport.overallCenterRating) }

    var leadAuditorName by remember(existingReport) { mutableStateOf(initialReport.leadAuditorName) }
    var auditHeadName by remember(existingReport, resolvedOwnerHead) { mutableStateOf(resolvedOwnerHead) }
    var centerDirectorName by remember(existingReport) { mutableStateOf(initialReport.centerDirectorName) }

    var showDetailedSections by remember { mutableStateOf(false) }

    fun buildCurrentReport(): MonthlyAuditSummaryReport {
        val highCount = deptRows.count { it.riskLevel.contains("ከፍተኛ") }.toLong()
        val medCount = deptRows.count { it.riskLevel.contains("መካከለኛ") }.toLong()
        val lowCount = deptRows.count { it.riskLevel.contains("ዝቅተኛ") }.toLong()
        val auditedCount = deptRows.count { !it.statusNote.contains("አልቀረበም") }.toLong().coerceIn(0L, 9L)

        return MonthlyAuditSummaryReport(
            id = existingReport?.id ?: "",
            documentRefNo = documentRefNo.trim(),
            auditMonth = auditMonth,
            fiscalYear = fiscalYear.trim(),
            completionDate = completionDate.trim(),
            auditedDepartmentsCount = auditedCount,
            executiveSummary = executiveSummary.trim(),
            coverageNotes = coverageNotes.trim(),
            deptStatusTable = serializeDeptAuditRows(deptRows),
            quorumParticipationSummary = quorumSummary.trim(),
            memberQuestionsTable = sanitizeAndRenumberTableRows(memberQuestionsTable).joinToString("\n"),
            legalitySummary = legalitySummary.trim(),
            financeAssetSummary = financeAssetSummary.trim(),
            followUpPlanSummary = followUpSummary.trim(),
            agendasTable = sanitizeAndRenumberTableRows(agendasTable).joinToString("\n"),
            rootCauseSummary = rootCauseSummary.trim(),
            highRiskCount = highCount,
            mediumRiskCount = medCount,
            lowRiskCount = lowCount,
            overallCenterRating = overallRating,
            correctiveActionsTable = serializeCorrectiveActionRows(correctiveRows),
            leadAuditorName = leadAuditorName.trim(),
            leadAuditorTitle = "ዋና ኦዲተር / ተቆጣጣሪ",
            leadAuditorDate = completionDate.trim(),
            auditHeadName = resolveOwnerHeadName(auditHeadName, settings.leaderNamePlaceholder),
            auditHeadTitle = "የኦዲት አገልግሎት ኃላፊ",
            auditHeadDate = completionDate.trim(),
            centerDirectorName = centerDirectorName.trim(),
            centerDirectorTitle = "የማዕከሉ ዋና አመራር",
            centerDirectorDate = completionDate.trim()
        )
    }

    fun applyAutoFill(selectedMonth: String) {
        val auto = buildAutoAggregatedMonthlySummary(
            monthName = selectedMonth,
            fiscalYear = fiscalYear.ifBlank { settings.fiscalYear },
            departments = departments,
            inspectionReports = inspectionReports,
            defaultAuditorName = leadAuditorName.ifBlank { defaultAuditorName },
            defaultLeaderName = resolveOwnerHeadName(auditHeadName, settings.leaderNamePlaceholder),
            monthlyPlans = monthlyPlans,
            courseInspectionReports = courseInspectionReports,
            trainingReports = trainingReports
        )
        executiveSummary = auto.executiveSummary
        coverageNotes = auto.coverageNotes
        deptRows = parseDeptAuditRows(auto.deptStatusTable, departments)
        correctiveRows = parseSimpleCorrectiveActionRows(auto.correctiveActionsTable).ifEmpty {
            listOf(SimpleCorrectiveActionRow())
        }
        quorumSummary = auto.quorumParticipationSummary
        memberQuestionsTable = auto.memberQuestionsTable
        legalitySummary = auto.legalitySummary
        financeAssetSummary = auto.financeAssetSummary
        followUpSummary = auto.followUpPlanSummary
        agendasTable = auto.agendasTable
        rootCauseSummary = auto.rootCauseSummary
        overallRating = auto.overallCenterRating
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "ወርሃዊ ማጠቃለያ ሪፖርት",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$auditMonth • $fiscalYear",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("monthly_summary_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val current = buildCurrentReport()
                            exportMonthlyAuditSummaryPdf(context, current, settings)
                            Toast.makeText(context, "የወርሃዊ ሪፖርት PDF ተዘጋጅቷል", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("monthly_summary_quick_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF አውጣ", tint = AlertCrimson)
                    }
                    IconButton(
                        onClick = {
                            val current = buildCurrentReport()
                            exportMonthlyAuditSummaryDocx(context, current, settings)
                            Toast.makeText(context, "የወርሃዊ ሪፖርት Word ተዘጋጅቷል", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("monthly_summary_quick_docx_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = "Word አውጣ", tint = AuditSapphire)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // 1. Simple Month & Auto-Fill Card
            PortalCard(accentColor = AuditSapphire) {
                Text(
                    text = "፩. የሪፖርት ወር እና ራስ-ሰር ማጠናቀሪያ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    SUMMARY_MONTHS.forEach { month ->
                        FilterChip(
                            selected = auditMonth == month,
                            onClick = { auditMonth = month },
                            label = { Text(month, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("summary_month_$month")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = { applyAutoFill(auditMonth) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("auto_aggregate_monthly_summary_btn")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ከ9ኙ ክፍላት በራስ-ሰር ሙላ ($auditMonth)")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fiscalYear,
                        onValueChange = { fiscalYear = it },
                        label = { Text("ዓ.ም") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = completionDate,
                        onValueChange = { completionDate = it },
                        label = { Text("ቀን") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Concise Executive Summary & Overall Rating
            PortalCard(accentColor = HeritageGold) {
                Text(
                    text = "፪. አጠቃላይ ማጠቃለያ እና የማዕከሉ ምዘና",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HeritageGold
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = executiveSummary,
                    onValueChange = { executiveSummary = it },
                    label = { Text("የወሩ ዋና ዋና ማጠቃለያ ነጥቦች") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "አጠቃላይ የማዕከሉ ምዘና",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(
                        Triple("satisfactory", "በጣም ጥሩ", ComplianceEmerald),
                        Triple("needs_improvement", "ማሻሻያ የሚሻው", HeritageGold),
                        Triple("unsatisfactory", "አጥጋቢ ያልሆነ", AlertCrimson)
                    ).forEach { (key, label, accent) ->
                        val selected = overallRating == key
                        Surface(
                            onClick = { overallRating = key },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // 3. Structured 9-Department Visual Cards (No pipe-separated textareas!)
            PortalCard {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "፫. የ9ኙ ክፍላት ወርሃዊ ሁኔታ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    StatusPill(
                        text = "${deptRows.size} ክፍላት",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    deptRows.forEachIndexed { idx, row ->
                        val riskColor = when {
                            row.riskLevel.contains("ከፍተኛ") -> AlertCrimson
                            row.riskLevel.contains("ዝቅተኛ") -> ComplianceEmerald
                            else -> HeritageGold
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, riskColor.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}. ${row.departmentName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    listOf("በጣም ጥሩ", "ማሻሻያ የሚሻው", "አጥጋቢ ያልሆነ").forEach { ratingOpt ->
                                        FilterChip(
                                            selected = row.auditRating == ratingOpt,
                                            onClick = {
                                                deptRows = deptRows.toMutableList().also {
                                                    it[idx] = row.copy(auditRating = ratingOpt)
                                                }
                                            },
                                            label = { Text(ratingOpt, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("ስጋት:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    listOf("ዝቅተኛ", "መካከለኛ", "ከፍተኛ").forEach { riskOpt ->
                                        FilterChip(
                                            selected = row.riskLevel == riskOpt,
                                            onClick = {
                                                deptRows = deptRows.toMutableList().also {
                                                    it[idx] = row.copy(riskLevel = riskOpt)
                                                }
                                            },
                                            label = { Text(riskOpt, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = row.statusNote,
                                    onValueChange = { updated ->
                                        deptRows = deptRows.toMutableList().also {
                                            it[idx] = row.copy(statusNote = updated)
                                        }
                                    },
                                    label = { Text("የክፍሉ አጭር ሁኔታ / ግኝት") },
                                    singleLine = false,
                                    maxLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // 4. Structured Corrective Actions (+ Add / Remove)
            PortalCard {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "፬. የማሻሻያ እርምጃዎች (${correctiveRows.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    TextButton(
                        onClick = { correctiveRows = correctiveRows + SimpleCorrectiveActionRow() },
                        modifier = Modifier.testTag("add_monthly_summary_cap_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("እርምጃ ጨምር")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    correctiveRows.forEachIndexed { idx, cap ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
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
                                    Text("እርምጃ #${idx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    if (correctiveRows.size > 1) {
                                        IconButton(
                                            onClick = {
                                                correctiveRows = correctiveRows.toMutableList().also { it.removeAt(idx) }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "አስወግድ", tint = AlertCrimson, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = cap.departmentName,
                                    onValueChange = { v -> correctiveRows = correctiveRows.toMutableList().also { it[idx] = cap.copy(departmentName = v) } },
                                    label = { Text("የሚመለከተው ክፍል") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = cap.gap,
                                    onValueChange = { v -> correctiveRows = correctiveRows.toMutableList().also { it[idx] = cap.copy(gap = v) } },
                                    label = { Text("የታየ ክፍተት") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = cap.action,
                                    onValueChange = { v -> correctiveRows = correctiveRows.toMutableList().also { it[idx] = cap.copy(action = v) } },
                                    label = { Text("የማሻሻያ እርምጃ") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = cap.responsible,
                                        onValueChange = { v -> correctiveRows = correctiveRows.toMutableList().also { it[idx] = cap.copy(responsible = v) } },
                                        label = { Text("ኃላፊ") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = cap.deadline,
                                        onValueChange = { v -> correctiveRows = correctiveRows.toMutableList().also { it[idx] = cap.copy(deadline = v) } },
                                        label = { Text("ጊዜ ገደብ") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional Detailed Findings (Expandable so main form stays clean & fast)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDetailedSections = !showDetailedSections }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ተጨማሪ ዝርዝር ግኝቶች (አማራጭ)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "ተሳትፎ፣ ሕጋዊነት፣ ፋይናንስ፣ የመንስኤ ትንተና እና የሰነድ መለያ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (showDetailedSections) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (showDetailedSections) "ደብቅ" else "ክፈት"
                    )
                }
            }

            AnimatedVisibility(visible = showDetailedSections) {
                PortalCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = documentRefNo,
                            onValueChange = { documentRefNo = it },
                            label = { Text("የሰነድ መለያ ቁጥር") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = quorumSummary,
                            onValueChange = { quorumSummary = it },
                            label = { Text("የምልዓተ ጉባኤና የአባላት ተሳትፎ") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = legalitySummary,
                            onValueChange = { legalitySummary = it },
                            label = { Text("የውሳኔዎች ሕጋዊነትና ከቃለ ዓዋዲ ጋር መጣጣም") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = financeAssetSummary,
                            onValueChange = { financeAssetSummary = it },
                            label = { Text("የፋይናንስ፣ ንብረትና በጀት ማጠቃለያ") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = followUpSummary,
                            onValueChange = { followUpSummary = it },
                            label = { Text("የዕቅድ አፈጻጸም እና ክትትል") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = rootCauseSummary,
                            onValueChange = { rootCauseSummary = it },
                            label = { Text("የመንስኤ ትንተና") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 5. Simple Confirmation Names
            PortalCard {
                Text(
                    text = "፭. ማረጋገጫ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HeritageGold
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = leadAuditorName,
                    onValueChange = { leadAuditorName = it },
                    label = { Text("ሪፖርቱን ያጠናቀረው ዋና ኦዲተር ስም") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = auditHeadName,
                    onValueChange = { auditHeadName = it },
                    label = { Text("ሪፖርቱን ያረጋገጠው የኦዲት ክፍል ኃላፊ ስም") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = centerDirectorName,
                    onValueChange = { centerDirectorName = it },
                    label = { Text("የማዕከሉ ዋና አመራር ስም (አማራጭ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Direct Save + Easy Export Buttons
            Button(
                onClick = { onSave(buildCurrentReport()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_monthly_audit_summary_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (existingReport == null) "ወርሃዊ ሪፖርት አስቀምጥ" else "ማስተካከያውን አስቀምጥ")
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        exportMonthlyAuditSummaryPdf(context, buildCurrentReport(), settings)
                        Toast.makeText(context, "የወርሃዊ ሪፖርት PDF ተዘጋጅቷል", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_monthly_summary_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PDF አውጣ")
                }
                OutlinedButton(
                    onClick = {
                        exportMonthlyAuditSummaryDocx(context, buildCurrentReport(), settings)
                        Toast.makeText(context, "የወርሃዊ ሪፖርት Word ተዘጋጅቷል", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_monthly_summary_docx_btn")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = AuditSapphire, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Word አውጣ")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

internal fun buildMonthlyAuditSummarySections(
    rep: MonthlyAuditSummaryReport,
    ownerHeadName: String = ""
): List<Pair<String, List<String>>> {
    val overallAm = when (rep.overallCenterRating) {
        "satisfactory" -> "በጣም ጥሩ — በሁሉም ክፍሎች ጠንካራ የውስጥ ቁጥጥርና ሙሉ ተገዢነት ያለው"
        "unsatisfactory" -> "አጥጋቢ ያልሆነ — በበርካታ ክፍሎች ከፍተኛ ክፍተቶች ያሉበትና አስቸኳይ ማስተካከያ የሚፈልግ"
        else -> "ማሻሻያ የሚሻው — በጥቂት ክፍሎች አነስተኛ እና መካከለኛ ክፍተቶች የታዩበት"
    }

    val statusLines = buildList {
        add("ተ.ቁ | የክፍሉ ስም | የስብሰባ ዓይነት | የክፍሉ ሁኔታ | የኦዲት ምዘና | የስጋት ደረጃ")
        addAll(sanitizeAndRenumberTableRows(rep.deptStatusTable))
    }
    val capLines = buildList {
        add("ተ.ቁ | የሚመለከተው ክፍል | የታየ ክፍተት | የማሻሻያ እርምጃ | ኃላፊ | የጊዜ ገደብ")
        addAll(sanitizeAndRenumberTableRows(rep.correctiveActionsTable))
    }

    val effectiveAuditHead = resolveOwnerHeadName(rep.auditHeadName, ownerHeadName).ifBlank { "—" }

    val sections = mutableListOf(
        "የሰነድ መለያ" to listOf(
            "የሰነድ መለያ ቁጥር፡ ${rep.documentRefNo.ifBlank { "ኢ/ኦ/ተ/ቤ/ክ/ውስጥ-ኦዲት/ወርሃዊ" }}",
            "የኦዲት ወርና ዓ.ም፡ ${rep.auditMonth} ${rep.fiscalYear}",
            "የሪፖርት ቀን፡ ${rep.completionDate.ifBlank { "—" }}",
            "ኦዲት የተደረጉ ክፍሎች፡ ${rep.auditedDepartmentsCount.coerceIn(0L, 9L)} / 9",
            "አጠቃላይ የማዕከሉ ምዘና፡ $overallAm"
        ),
        "፩. አጠቃላይ ማጠቃለያ" to listOf(
            rep.executiveSummary.ifBlank { "—" },
            "የሽፋን መጠን፡ ${rep.coverageNotes.ifBlank { "9ኙ ክፍሎች ታይተዋል" }}"
        ),
        "፪. የ9ኙ ክፍላት የኦዲትና ቁጥጥር ሁኔታ ሰንጠረዥ" to statusLines,
        "፫. ዋና ዋና ግኝቶች" to listOf(
            "ሀ) ተሳትፎና ምልዓተ ጉባኤ፡ ${rep.quorumParticipationSummary.ifBlank { "—" }}",
            "ለ) ሕጋዊነትና የቃለ ዓዋዲ ተገዢነት፡ ${rep.legalitySummary.ifBlank { "—" }}",
            "ሐ) ፋይናንስ፣ ንብረትና በጀት፡ ${rep.financeAssetSummary.ifBlank { "—" }}",
            "መ) የዕቅድ አፈጻጸም ክትትል፡ ${rep.followUpPlanSummary.ifBlank { "—" }}",
            "ሠ) የመንስኤ ትንተና፡ ${rep.rootCauseSummary.ifBlank { "—" }}"
        ),
        "፬. የማሻሻያ እርምጃዎች ሰንጠረዥ" to capLines,
        "፭. ማረጋገጫ" to listOf(
            "ሪፖርቱን ያጠናቀረው ዋና ኦዲተር፡ ${rep.leadAuditorName.ifBlank { "—" }} • ቀን፡ ${rep.leadAuditorDate.ifBlank { "—" }}",
            "ሪፖርቱን ያረጋገጠው የኦዲት ክፍል ኃላፊ፡ $effectiveAuditHead • ቀን፡ ${rep.auditHeadDate.ifBlank { "—" }}",
            "የማዕከሉ ዋና አመራር፡ ${rep.centerDirectorName.ifBlank { "—" }} • ቀን፡ ${rep.centerDirectorDate.ifBlank { "—" }}"
        )
    )
    return sections
}

fun exportMonthlyAuditSummaryPdf(
    context: Context,
    report: MonthlyAuditSummaryReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = "Monthly_Audit_Summary_${report.auditMonth}_${report.id.take(5)}",
        reportTitle = "የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት — ${report.auditMonth}",
        fiscalYear = report.fiscalYear.ifBlank { settings.fiscalYear },
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildMonthlyAuditSummarySections(report, settings.leaderNamePlaceholder)
    )
}

fun exportMonthlyAuditSummaryDocx(
    context: Context,
    report: MonthlyAuditSummaryReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = "Monthly_Audit_Summary_${report.auditMonth}_${report.id.take(5)}",
        reportTitle = "የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት — ${report.auditMonth}",
        fiscalYear = report.fiscalYear.ifBlank { settings.fiscalYear },
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildMonthlyAuditSummarySections(report, settings.leaderNamePlaceholder)
    )
}

package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

/**
 * Excludes BOTH ጽሕፈት ቤት (Secretariat/Executive Office) AND ኦዲትና ኢንስፔክሽን ክፍል
 * from the Monthly Audit Summary so strictly the 9 audited departments (የ9ኙ ክፍላት) are evaluated.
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
 * Auto-aggregates strictly the 9 departments' (excluding ጽሕፈት ቤት and ኦዲትና ኢንስፔክሽን ክፍል)
 * "የስብሰባ ኢንስፔክሽን" reports AND their other monthly activities (monthly action plans,
 * course inspections, and training reports) into a deeply analyzed MonthlyAuditSummaryReport.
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

    // Exclude any meeting inspection belonging to Secretariat or Audit Department
    val eligibleMeetingReports = inspectionReports.filterNot { rep ->
        isExcludedDepartmentLabel(rep.auditedDepartment.ifBlank { rep.meetingTitle })
    }
    val monthMeetingMatches = eligibleMeetingReports.filter { rep ->
        rep.meetingDate.contains(monthName, ignoreCase = true) ||
            rep.meetingTitle.contains(monthName, ignoreCase = true) ||
            rep.documentRefNo.contains(monthName, ignoreCase = true)
    }
    val sourceReports = monthMeetingMatches.ifEmpty { eligibleMeetingReports }

    // Filter other activities for this month (fallback to all collected if month string not matched)
    val monthPlans = monthlyPlans.filter { it.monthAmharic.equals(monthName, ignoreCase = true) }
        .ifEmpty { monthlyPlans }
    val monthCourses = courseInspectionReports.filter {
        it.reportDate.contains(monthName, ignoreCase = true) || it.auditorDate.contains(monthName, ignoreCase = true)
    }.ifEmpty { courseInspectionReports }
    val monthTrainings = trainingReports.filter {
        it.trainingDate.contains(monthName, ignoreCase = true)
    }.ifEmpty { trainingReports }

    // Latest meeting inspection report per department (for the 9 departments)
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
    var totalInvited = 0L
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
                val avgProg = deptPlans.map { it.actualProgressPercent }.average()
                val totalBud = deptPlans.sumOf { it.plannedBudget }
                add("ወርሐዊ ዕቅድ፡ ${deptPlans.size} (አፈጻጸም ${String.format(Locale.US, "%.0f", avgProg)}%, በጀት ${MediaAndExportUtils.formatBirr(totalBud)})")
            }
            if (deptCourses.isNotEmpty()) {
                val highCourseRisks = deptCourses.count { it.riskRating.equals("high", ignoreCase = true) }
                add("ኮርስ ኢንስፔክሽን፡ ${deptCourses.size}" + if (highCourseRisks > 0) " (ከፍተኛ ስጋት $highCourseRisks)" else "")
            }
            if (deptTrainings.isNotEmpty()) {
                val attendees = deptTrainings.sumOf { it.maleParticipants + it.femaleParticipants }
                add("ስልጠና፡ ${deptTrainings.size} ($attendees ተሳታፊዎች)")
            }
        }.joinToString(" | ")

        if (rep != null) {
            if (rep.quorumMet) quorumMetCount += 1
            totalInvited += rep.invitedCount
            totalPresent += rep.presentCount

            val scopeAm = if (rep.auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
            val quorumAm = if (rep.quorumMet) {
                "ተሟልቷል (${rep.presentCount}/${rep.invitedCount})"
            } else {
                "አልተሟላም (${rep.presentCount}/${rep.invitedCount})"
            }
            val ratingAm = when (rep.overallAuditRating) {
                "satisfactory" -> "በጣም ጥሩ"
                "unsatisfactory" -> "አጥጋቢ ያልሆነ"
                else -> "ማሻሻያ የሚሻው"
            }
            val riskAm = when (rep.riskRating.lowercase(Locale.ROOT)) {
                "high" -> {
                    highCount += 1
                    "ከፍተኛ"
                }
                "medium" -> {
                    medCount += 1
                    "መካከለኛ"
                }
                else -> {
                    lowCount += 1
                    "ዝቅተኛ"
                }
            }
            statusRows.add("$num | ${dept.amharicName} | $scopeAm | $quorumAm | $ratingAm | $riskAm")

            val qSummary = rep.findingParticipation.ifBlank { "የአባላት ተሳትፎና አስተያየት ተመዝግቧል" }.replace("|", "/")
            val respSummary = if (rep.status == "resolved") "ተገቢ ምላሽና ማስተካከያ ተሰጥቷል" else "በክትትል ላይ ይገኛል"
            questionsRows.add("$num | ${dept.amharicName} | ${qSummary.take(120)} | $respSummary")

            val agendas = rep.approvedAgendas
                .lines()
                .map { it.trim().replace(Regex("^\\d+\\.\\s*"), "").replace("|", "/") }
                .filter { it.isNotBlank() }
            if (agendas.isEmpty()) {
                agendaRows.add("$num | ${dept.amharicName} | 1 | ${rep.meetingTitle.ifBlank { "መደበኛ የክፍል ውይይት" }} | ውሳኔ ተሰጥቷል")
            } else {
                agendas.take(5).forEachIndexed { aIdx, ag ->
                    agendaRows.add("$num | ${dept.amharicName} | ${aIdx + 1} | ${ag.take(110)} | ውሳኔ ተሰጥቷል")
                }
            }

            if (rep.findingParticipation.isNotBlank()) {
                val pct = if (rep.invitedCount > 0L) " (${(rep.presentCount * 100 / rep.invitedCount)}%)" else ""
                participationNotes.add("• ${dept.amharicName}$pct፡ ${rep.findingParticipation}")
            }
            if (rep.findingMinutes.isNotBlank()) legalityNotes.add("• ${dept.amharicName}፡ ${rep.findingMinutes}")
            if (rep.findingFinancial.isNotBlank()) {
                val planBudNote = if (deptPlans.isNotEmpty()) {
                    " [የወሩ ዕቅድ በጀት፡ ${MediaAndExportUtils.formatBirr(deptPlans.sumOf { it.plannedBudget })}]"
                } else ""
                financeNotes.add("• ${dept.amharicName}፡ ${rep.findingFinancial}$planBudNote")
            } else if (deptPlans.isNotEmpty() && deptPlans.sumOf { it.plannedBudget } > 0.0) {
                financeNotes.add("• ${dept.amharicName}፡ በወርሐዊ ዕቅድ የታቀደ በጀት ${MediaAndExportUtils.formatBirr(deptPlans.sumOf { it.plannedBudget })}")
            }

            val combinedFollowUp = listOfNotNull(
                rep.findingExecution.takeIf { it.isNotBlank() },
                otherActivitySummary.takeIf { it.isNotBlank() }
            ).joinToString(" — ")
            if (combinedFollowUp.isNotBlank()) {
                followUpNotes.add("• ${dept.amharicName}፡ $combinedFollowUp")
            }
            if (rep.rootCauses.isNotBlank()) rootCauseNotes.add("• ${dept.amharicName}፡ ${rep.rootCauses}")

            val rawCaps = rep.correctiveActions.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (rawCaps.isNotEmpty()) {
                rawCaps.take(2).forEach { line ->
                    val parts = line.split("|").map { it.trim() }
                    if (parts.size >= 4) {
                        val gap = parts.getOrElse(1) { line }.ifBlank { "የታየ ክፍተት" }
                        val action = parts.getOrElse(2) { "የማሻሻያ እርምጃ" }
                        val owner = parts.getOrElse(3) { dept.leaderNamePlaceholder.ifBlank { "የክፍሉ ተጠሪ" } }
                        val due = parts.getOrElse(4) { "ቀጣይ ወር" }
                        capRows.add("$capIndex | ${dept.amharicName} | $gap | $action | $owner | $due")
                    } else {
                        capRows.add("$capIndex | ${dept.amharicName} | የኢንስፔክሽን ግኝት | ${line.replace("|", "/")} | ${dept.leaderNamePlaceholder.ifBlank { "የክፍሉ ተጠሪ" }} | ቀጣይ ወር")
                    }
                    capIndex += 1
                }
            }
        } else {
            val activityBadge = if (otherActivitySummary.isNotBlank()) {
                "የስብሰባ ኢንስፔክሽን አልቀረበም ($otherActivitySummary)"
            } else {
                "ሪፖርት አልቀረበም"
            }
            statusRows.add("$num | ${dept.amharicName} | መደበኛ | $activityBadge | ማሻሻያ የሚሻው | መካከለኛ")
            questionsRows.add("$num | ${dept.amharicName} | የወሩ የስብሰባ ኢንስፔክሽን ቅጽ አልገባም | ክትትል ይደረግ")
            agendaRows.add("$num | ${dept.amharicName} | 1 | የወሩ የስብሰባ ኢንስፔክሽን አልተመዘገበም | በክትትል ላይ")
            if (otherActivitySummary.isNotBlank()) {
                followUpNotes.add("• ${dept.amharicName}፡ $otherActivitySummary (የስብሰባ ኢንስፔክሽን ይቀራል)")
            }
            medCount += 1
        }

        // Include course inspection & training gaps in root cause / legality analysis when present
        deptCourses.forEach { c ->
            if (c.findingDogmaAlignment.isNotBlank() || c.findingBylawCompliance.isNotBlank()) {
                val note = listOf(c.findingDogmaAlignment, c.findingBylawCompliance).filter { it.isNotBlank() }.joinToString("፤ ")
                legalityNotes.add("• ${dept.amharicName} (ኮርስ - ${c.courseTitle})፡ $note")
            }
            if (c.feedbackGaps.isNotBlank()) {
                rootCauseNotes.add("• ${dept.amharicName} (ኮርስ - ${c.courseTitle})፡ ${c.feedbackGaps}")
            }
        }
        deptTrainings.forEach { t ->
            if (t.gapsAndChallenges.isNotBlank()) {
                rootCauseNotes.add("• ${dept.amharicName} (ስልጠና - ${t.trainingTitle})፡ ${t.gapsAndChallenges}")
            }
        }
    }

    val overallRating = when {
        highCount >= 3L -> "unsatisfactory"
        highCount >= 1L || medCount >= 3L || auditedMeetingCount < totalDepts.toLong() -> "needs_improvement"
        else -> "satisfactory"
    }

    val attendancePct = if (totalInvited > 0L) (totalPresent * 100L) / totalInvited else 0L
    val totalTrainingAttendees = monthTrainings.sumOf { it.maleParticipants + it.femaleParticipants }
    val execSummary = buildString {
        append("በ$monthName ወር ($fiscalYear) ከ$totalDepts የግቢ ጉባኤ ክፍሎች (ጽሕፈት ቤትና የኦዲት ክፍል ሳይጨምር) ውስጥ የ$auditedMeetingCount ክፍሎች \"የስብሰባ ኢንስፔክሽን\" ቅጾች ተተንትነዋል። ")
        if (auditedMeetingCount > 0L) {
            append("ምልዓተ ጉባኤ ያሟሉ፡ $quorumMetCount/$auditedMeetingCount ክፍሎች (አማካይ ተሳትፎ $attendancePct%)። ")
        }
        append("በተጨማሪም $plansSubmittedCount/$totalDepts ክፍሎች ወርሐዊ ዕቅድ አቅርበዋል፤ ${monthCourses.size} የኮርስ ኢንስፔክሽን እና ${monthTrainings.size} የስልጠና ሪፖርቶች ($totalTrainingAttendees ተሳታፊዎች) ተገምግመዋል። ")
        append("የስጋት ትንተና፡ ከፍተኛ $highCount፣ መካከለኛ $medCount፣ ዝቅተኛ $lowCount ክፍሎች ተለይተዋል።")
    }

    val resolvedOwnerHead = resolveOwnerHeadName(null, defaultLeaderName)

    return MonthlyAuditSummaryReport(
        documentRefNo = "ኢ/ኦ/ተ/ቤ/ክ/ውስጥ-ኦዲት/ወርሃዊ/$fiscalYear",
        auditMonth = monthName,
        fiscalYear = fiscalYear,
        completionDate = today,
        auditedDepartmentsCount = auditedMeetingCount.coerceIn(0L, totalDepts.toLong()),
        executiveSummary = execSummary,
        coverageNotes = "$auditedMeetingCount / $totalDepts ክፍሎች የስብሰባ ኢንስፔክሽን ተደርጎባቸዋል፤ $plansSubmittedCount / $totalDepts ወርሐዊ ዕቅድ፣ ${monthCourses.size} የኮርስ ኢንስፔክሽንና ${monthTrainings.size} የስልጠና ሪፖርቶች ተተንትነዋል።",
        deptStatusTable = statusRows.joinToString("\n"),
        quorumParticipationSummary = participationNotes.joinToString("\n").ifBlank {
            "በ$monthName ወር የ9ኙ ክፍሎች የምልዓተ ጉባኤና የአባላት ተሳትፎ ሁኔታ በሰንጠረዡ ተጠቃሏል።"
        },
        memberQuestionsTable = questionsRows.joinToString("\n"),
        legalitySummary = legalityNotes.joinToString("\n").ifBlank {
            "በ9ኙ ክፍሎች የተላለፉ ውሳኔዎችና የትምህርት ኮርሶች ከቃለ ዓዋዲና ከማኅበረ ቅዱሳን መተዳደሪያ ደንብ ጋር መጣጣማቸው ተፈትሿል።"
        },
        financeAssetSummary = financeNotes.joinToString("\n").ifBlank {
            "የ9ኙ ክፍሎች የበጀት አጠቃቀም፣ የገቢ/ወጪ ሰነዶች እና የንብረት ምዝገባ ሁኔታ ተገምግሟል።"
        },
        followUpPlanSummary = followUpNotes.joinToString("\n").ifBlank {
            "የ9ኙ ክፍሎች የወርሐዊ ዕቅድ አፈጻጸም፣ የስልጠናና የኮርስ ክትትል ደረጃ ተጠቃሏል።"
        },
        agendasTable = agendaRows.joinToString("\n"),
        rootCauseSummary = rootCauseNotes.joinToString("\n").ifBlank {
            "በ9ኙ ክፍሎች ለታዩ የአሠራር ክፍተቶች ዋና ዋና መንስኤዎች ተለይተዋል።"
        },
        highRiskCount = highCount,
        mediumRiskCount = medCount,
        lowRiskCount = lowCount,
        overallCenterRating = overallRating,
        correctiveActionsTable = capRows.joinToString("\n").ifBlank {
            "1 | 9ኙ ክፍሎች | የተሟላ ወርሃዊ የስብሰባ ኢንስፔክሽንና ዕቅድ አቀራረብ | በወሩ መጨረሻ ቅጾችን በወቅቱ ማቅረብ | የክፍላት ተጠሪዎች | ቀጣይ ወር"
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
 * Full-screen editable form for "የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት" (Sections ፩–፯)
 * covering strictly the 9 departments (excluding ጽሕፈት ቤት & ኦዲትና ኢንስፔክሽን ክፍል).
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
    var auditedCountStr by remember(existingReport) { mutableStateOf(initialReport.auditedDepartmentsCount.coerceIn(0L, 9L).toString()) }

    var executiveSummary by remember(existingReport) { mutableStateOf(initialReport.executiveSummary) }
    var coverageNotes by remember(existingReport) { mutableStateOf(initialReport.coverageNotes) }
    var deptStatusTable by remember(existingReport) { mutableStateOf(initialReport.deptStatusTable) }

    var quorumSummary by remember(existingReport) { mutableStateOf(initialReport.quorumParticipationSummary) }
    var memberQuestionsTable by remember(existingReport) { mutableStateOf(initialReport.memberQuestionsTable) }
    var legalitySummary by remember(existingReport) { mutableStateOf(initialReport.legalitySummary) }
    var financeAssetSummary by remember(existingReport) { mutableStateOf(initialReport.financeAssetSummary) }
    var followUpSummary by remember(existingReport) { mutableStateOf(initialReport.followUpPlanSummary) }

    var agendasTable by remember(existingReport) { mutableStateOf(initialReport.agendasTable) }

    var rootCauseSummary by remember(existingReport) { mutableStateOf(initialReport.rootCauseSummary) }
    var highRiskStr by remember(existingReport) { mutableStateOf(initialReport.highRiskCount.coerceIn(0L, 9L).toString()) }
    var mediumRiskStr by remember(existingReport) { mutableStateOf(initialReport.mediumRiskCount.coerceIn(0L, 9L).toString()) }
    var lowRiskStr by remember(existingReport) { mutableStateOf(initialReport.lowRiskCount.coerceIn(0L, 9L).toString()) }
    var overallRating by remember(existingReport) { mutableStateOf(initialReport.overallCenterRating) }

    var correctiveActionsTable by remember(existingReport) { mutableStateOf(initialReport.correctiveActionsTable) }

    var leadAuditorName by remember(existingReport) { mutableStateOf(initialReport.leadAuditorName) }
    var leadAuditorTitle by remember(existingReport) { mutableStateOf(initialReport.leadAuditorTitle) }
    var leadAuditorDate by remember(existingReport) { mutableStateOf(initialReport.leadAuditorDate) }
    var auditHeadName by remember(existingReport, resolvedOwnerHead) { mutableStateOf(resolvedOwnerHead) }
    var auditHeadTitle by remember(existingReport) { mutableStateOf(initialReport.auditHeadTitle) }
    var auditHeadDate by remember(existingReport) { mutableStateOf(initialReport.auditHeadDate) }
    var centerDirectorName by remember(existingReport) { mutableStateOf(initialReport.centerDirectorName) }
    var centerDirectorTitle by remember(existingReport) { mutableStateOf(initialReport.centerDirectorTitle) }
    var centerDirectorDate by remember(existingReport) { mutableStateOf(initialReport.centerDirectorDate) }

    fun applyAutoAggregation(selectedMonth: String) {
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
        auditedCountStr = auto.auditedDepartmentsCount.toString()
        executiveSummary = auto.executiveSummary
        coverageNotes = auto.coverageNotes
        deptStatusTable = auto.deptStatusTable
        quorumSummary = auto.quorumParticipationSummary
        memberQuestionsTable = auto.memberQuestionsTable
        legalitySummary = auto.legalitySummary
        financeAssetSummary = auto.financeAssetSummary
        followUpSummary = auto.followUpPlanSummary
        agendasTable = auto.agendasTable
        rootCauseSummary = auto.rootCauseSummary
        highRiskStr = auto.highRiskCount.toString()
        mediumRiskStr = auto.mediumRiskCount.toString()
        lowRiskStr = auto.lowRiskCount.toString()
        overallRating = auto.overallCenterRating
        correctiveActionsTable = auto.correctiveActionsTable
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingReport == null) {
                            "አዲስ ወርሃዊ ኦዲት ማጠቃለያ ሪፖርት"
                        } else {
                            "ወርሃዊ ማጠቃለያ ሪፖርት አስተካክል"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("monthly_summary_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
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
            // Institutional Header Banner
            PortalCard(accentColor = HeritageGold) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!",
                        style = MaterialTheme.typography.labelLarge,
                        color = HeritageGold,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን\nበሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል\nየውስጥ ኦዲትና ቁጥጥር አገልግሎት ክፍል",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "የወርሃዊ 9ኙ ክፍሎች የተጠናቀረ የውስጥ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Month selector + One-Tap Auto-Aggregate from 9 Departments' Meeting Inspections & Activities
            PortalCard(accentColor = AuditSapphire) {
                Text(
                    text = "የኦዲት ወር ይምረጡ እና ከ9ኙ ክፍላት ኢንስፔክሽንና ተግባራት በራስ-ሰር ይተንትኑ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(8.dp))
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
                    onClick = { applyAutoAggregation(auditMonth) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("auto_aggregate_monthly_summary_btn")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ከ9ኙ ክፍላት የስብሰባ ኢንስፔክሽንና ተግባራት ($auditMonth) አጠናቅር")
                }
            }

            // Legal Document Control Metadata
            PortalCard {
                Text("የሕጋዊ ሰነድ መለያ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = documentRefNo,
                    onValueChange = { documentRefNo = it },
                    label = { Text("የሰነድ መለያ ቁጥር") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                        label = { Text("የሪፖርት ማጠናቀቂያ ቀን") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditedCountStr,
                    onValueChange = { auditedCountStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("ኦዲት የተደረጉ ክፍሎች ብዛት (ከ 9)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፩
            PortalCard {
                Text("፩. አጠቃላይ ማጠቃለያ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = executiveSummary,
                    onValueChange = { executiveSummary = it },
                    label = { Text("የ9ኙ ክፍሎች ወርሃዊ ኦዲትና ቁጥጥር ዋና ዋና ነጥቦች") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = coverageNotes,
                    onValueChange = { coverageNotes = it },
                    label = { Text("የምርመራ አካሄድና የሽፋን መጠን") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፪
            PortalCard {
                Text("፪. የ9ኙ ክፍሎች የኦዲትና ቁጥጥር ሁኔታ ማጠቃለያ ሰንጠረዥ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Text(
                    text = "ቅርጸት፡ ተ.ቁ | የክፍሉ ስም | የስብሰባ ዓይነት | የምልዓተ ጉባኤ ሁኔታ | የኦዲት ምዘና | የስጋት ደረጃ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = deptStatusTable,
                    onValueChange = { deptStatusTable = it },
                    label = { Text("የ9ኙ ክፍሎች ሁኔታ ሰንጠረዥ") },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፫
            PortalCard {
                Text("፫. የተጠናቀሩ የቁጥጥርና የፍተሻ ግኝቶች", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = quorumSummary,
                    onValueChange = { quorumSummary = it },
                    label = { Text("ሀ) የምልዓተ ጉባኤና የአባላት ተሳትፎ ማጠቃለያ") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = memberQuestionsTable,
                    onValueChange = { memberQuestionsTable = it },
                    label = { Text("ለ) የአባላት ጥያቄዎችና አስተያየቶች (ተ.ቁ | ክፍል | ጥያቄ | ምላሽ)") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = legalitySummary,
                    onValueChange = { legalitySummary = it },
                    label = { Text("ሐ) የውሳኔዎች ሕጋዊነትና ከቃለ ዓዋዲ ጋር ያለው መጣጣም") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = financeAssetSummary,
                    onValueChange = { financeAssetSummary = it },
                    label = { Text("መ) የፋይናንስ፣ የንብረትና የበጀት ነክ ውሳኔዎች ማጠቃለያ") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = followUpSummary,
                    onValueChange = { followUpSummary = it },
                    label = { Text("ሰ) የቀደሙ ውሳኔዎችና የዕቅድ አፈጻጸም ክትትል") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፬
            PortalCard {
                Text("፬. የተጠናቀሩ የአጀንዳዎችና የውይይት ነጥቦች ማጠቃለያ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Text(
                    text = "ቅርጸት፡ ተ.ቁ | የክፍሉ ስም | አጀንዳ ቁጥር | የተወያዩባቸው ዋና ዋና አጀንዳዎች | የውሳኔ ሁኔታ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = agendasTable,
                    onValueChange = { agendasTable = it },
                    label = { Text("የ9ኙ ክፍሎች አጀንዳዎች ሰንጠረዥ") },
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፭
            PortalCard {
                Text("፭. የተጠናቀረ የመንስኤ ትንተና፣ የስጋት ደረጃ እና አጠቃላይ ምዘና", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = rootCauseSummary,
                    onValueChange = { rootCauseSummary = it },
                    label = { Text("ሀ) የተጠናቀረ የመንስኤ ትንተና") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("ለ) በ9ኙ ክፍሎች የታዩ የስጋት ደረጃዎች ስርጭት (ከ 9)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = highRiskStr,
                        onValueChange = { highRiskStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("ከፍተኛ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mediumRiskStr,
                        onValueChange = { mediumRiskStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("መካከለኛ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lowRiskStr,
                        onValueChange = { lowRiskStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("ዝቅተኛ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("ሐ) የማዕከሉ አጠቃላይ ወርሃዊ የኦዲት ምዘና", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                val ratings = listOf(
                    Triple("satisfactory", "በጣም ጥሩ", "በሁሉም ክፍሎች ጠንካራ የውስጥ ቁጥጥርና ሙሉ ተገዢነት ያለው።"),
                    Triple("needs_improvement", "ማሻሻያ የሚሻው", "በጥቂት ክፍሎች አነስተኛ እና መካከለኛ ክፍተቶች የታዩበት።"),
                    Triple("unsatisfactory", "አጥጋቢ ያልሆነ", "በበርካታ ክፍሎች ከፍተኛ ክፍተቶች ያሉበትና የከፍተኛ አመራር ጣልቃ ገብነት የሚፈልግ።")
                )
                ratings.forEach { (key, label, desc) ->
                    val accent = when (key) {
                        "satisfactory" -> ComplianceEmerald
                        "unsatisfactory" -> AlertCrimson
                        else -> HeritageGold
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (overallRating == key) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            width = if (overallRating == key) 1.5.dp else 1.dp,
                            color = if (overallRating == key) accent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { overallRating = key }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                            RadioButton(selected = overallRating == key, onClick = { overallRating = key })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (overallRating == key) accent else MaterialTheme.colorScheme.onSurface)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Section ፮
            PortalCard {
                Text("፮. የተጠናቀሩ የማሻሻያ እርምጃዎችና ማስተካከያ ውሳኔዎች ሰንጠረዥ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Text(
                    text = "ቅርጸት፡ ተ.ቁ | የሚመለከተው ክፍል | የታየ ክፍተት | የማሻሻያ እርምጃ | ኃላፊነቱ የተጣለበት | የጊዜ ገደብ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = correctiveActionsTable,
                    onValueChange = { correctiveActionsTable = it },
                    label = { Text("የማሻሻያ እርምጃዎች ሰንጠረዥ") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፯
            PortalCard {
                Text("፯. ማረጋገጫና ፊርማ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("1. ሪፖርቱን ያጠናቀረው ዋና ኦዲተር / ተቆጣጣሪ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = leadAuditorName, onValueChange = { leadAuditorName = it }, label = { Text("ስም") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = leadAuditorDate, onValueChange = { leadAuditorDate = it }, label = { Text("ቀን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = leadAuditorTitle, onValueChange = { leadAuditorTitle = it }, label = { Text("ኃላፊነት") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))

                Spacer(modifier = Modifier.height(10.dp))
                Text("2. ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = auditHeadName, onValueChange = { auditHeadName = it }, label = { Text("ስም") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = auditHeadDate, onValueChange = { auditHeadDate = it }, label = { Text("ቀን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = auditHeadTitle, onValueChange = { auditHeadTitle = it }, label = { Text("ኃላፊነት") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))

                Spacer(modifier = Modifier.height(10.dp))
                Text("3. ሪፖርቱን ያፀደቀው የማዕከሉ ዋና አመራር", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = centerDirectorName, onValueChange = { centerDirectorName = it }, label = { Text("ስም") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = centerDirectorDate, onValueChange = { centerDirectorDate = it }, label = { Text("ቀን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = centerDirectorTitle, onValueChange = { centerDirectorTitle = it }, label = { Text("ኃላፊነት") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }

            Button(
                onClick = {
                    onSave(
                        MonthlyAuditSummaryReport(
                            id = existingReport?.id ?: "",
                            documentRefNo = documentRefNo.trim(),
                            auditMonth = auditMonth,
                            fiscalYear = fiscalYear.trim(),
                            completionDate = completionDate.trim(),
                            auditedDepartmentsCount = (auditedCountStr.toLongOrNull() ?: 9L).coerceIn(0L, 9L),
                            executiveSummary = executiveSummary.trim(),
                            coverageNotes = coverageNotes.trim(),
                            deptStatusTable = sanitizeAndRenumberTableRows(deptStatusTable).joinToString("\n"),
                            quorumParticipationSummary = quorumSummary.trim(),
                            memberQuestionsTable = sanitizeAndRenumberTableRows(memberQuestionsTable).joinToString("\n"),
                            legalitySummary = legalitySummary.trim(),
                            financeAssetSummary = financeAssetSummary.trim(),
                            followUpPlanSummary = followUpSummary.trim(),
                            agendasTable = sanitizeAndRenumberTableRows(agendasTable).joinToString("\n"),
                            rootCauseSummary = rootCauseSummary.trim(),
                            highRiskCount = (highRiskStr.toLongOrNull() ?: 0L).coerceIn(0L, 9L),
                            mediumRiskCount = (mediumRiskStr.toLongOrNull() ?: 0L).coerceIn(0L, 9L),
                            lowRiskCount = (lowRiskStr.toLongOrNull() ?: 0L).coerceIn(0L, 9L),
                            overallCenterRating = overallRating,
                            correctiveActionsTable = sanitizeAndRenumberTableRows(correctiveActionsTable).joinToString("\n"),
                            leadAuditorName = leadAuditorName.trim(),
                            leadAuditorTitle = leadAuditorTitle.trim(),
                            leadAuditorDate = leadAuditorDate.trim(),
                            auditHeadName = resolveOwnerHeadName(auditHeadName, settings.leaderNamePlaceholder),
                            auditHeadTitle = auditHeadTitle.trim(),
                            auditHeadDate = auditHeadDate.trim(),
                            centerDirectorName = centerDirectorName.trim(),
                            centerDirectorTitle = centerDirectorTitle.trim(),
                            centerDirectorDate = centerDirectorDate.trim()
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_monthly_audit_summary_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (existingReport == null) "ወርሃዊ ማጠቃለያ ሪፖርት አስቀምጥ" else "ማስተካከያውን አስቀምጥ")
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
        "unsatisfactory" -> "አጥጋቢ ያልሆነ — በበርካታ ክፍሎች ከፍተኛ ክፍተቶች ያሉበትና የከፍተኛ አመራር ጣልቃ ገብነት የሚፈልግ"
        else -> "ማሻሻያ የሚሻው — በጥቂት ክፍሎች አነስተኛ እና መካከለኛ ክፍተቶች የታዩበት"
    }

    val statusLines = buildList {
        add("ተ.ቁ | የክፍሉ ስም | የስብሰባ ዓይነት | የምልዓተ ጉባኤ ሁኔታ | የኦዲት ምዘና | የስጋት ደረጃ")
        addAll(sanitizeAndRenumberTableRows(rep.deptStatusTable))
    }
    val questionLines = buildList {
        add("ተ.ቁ | የክፍሉ ስም | የቀረቡ ዋና ዋና ጥያቄዎችና አስተያየቶች | የተሰጠ ምላሽ / የተወሰደ እርምጃ")
        addAll(sanitizeAndRenumberTableRows(rep.memberQuestionsTable))
    }
    val agendaLines = buildList {
        add("ተ.ቁ | የክፍሉ ስም | አጀንዳ | የተወያዩባቸው ዋና ዋና አጀንዳዎች | የውሳኔ ሁኔታ")
        addAll(sanitizeAndRenumberTableRows(rep.agendasTable))
    }
    val capLines = buildList {
        add("ተ.ቁ | የሚመለከተው ክፍል | የታየ ክፍተት/ችግር | የማሻሻያ እርምጃ | ኃላፊነቱ የተጣለበት አካል | የጊዜ ገደብ")
        addAll(sanitizeAndRenumberTableRows(rep.correctiveActionsTable))
    }

    val effectiveAuditHead = resolveOwnerHeadName(rep.auditHeadName, ownerHeadName).ifBlank { "—" }

    return listOf(
        "የሕጋዊ ሰነድ መለያ" to listOf(
            "የሰነድ መለያ ቁጥር፡ ${rep.documentRefNo.ifBlank { "ኢ/ኦ/ተ/ቤ/ክ/ውስጥ-ኦዲት/ወርሃዊ" }}",
            "የኦዲት ወርና ዓ.ም፡ ${rep.auditMonth} ${rep.fiscalYear}",
            "የሪፖርት ማጠናቀቂያ ቀን፡ ${rep.completionDate.ifBlank { "—" }}",
            "ኦዲት የተደረጉ ክፍሎች ብዛት፡ ${rep.auditedDepartmentsCount.coerceIn(0L, 9L)} / 9",
            "የሪፖርቱ ዓይነት፡ የወርሃዊ 9ኙ ክፍሎች የተጠናቀረ የኦዲትና ቁጥጥር ሪፖርት"
        ),
        "፩. አጠቃላይ ማጠቃለያ" to listOf(
            rep.executiveSummary.ifBlank { "—" },
            "የምርመራ አካሄድና የሽፋን መጠን፡ ${rep.coverageNotes.ifBlank { "9ኙ ክፍሎች ሙሉ በሙሉ ታይተዋል" }}"
        ),
        "፪. የ9ኙ ክፍሎች የኦዲትና ቁጥጥር ሁኔታ ማጠቃለያ ሰንጠረዥ" to statusLines,
        "፫. የተጠናቀሩ የቁጥጥርና የፍተሻ ግኝቶች (ሀ፣ ሐ፣ መ፣ ሰ)" to listOf(
            "ሀ) የምልዓተ ጉባኤና የአባላት ተሳትፎ ማጠቃለያ፡ ${rep.quorumParticipationSummary.ifBlank { "—" }}",
            "ሐ) የውሳኔዎች ሕጋዊነትና ከቃለ ዓዋዲ ጋር ያለው መጣጣም፡ ${rep.legalitySummary.ifBlank { "—" }}",
            "መ) የፋይናንስ፣ የንብረትና የበጀት ነክ ውሳኔዎች ማጠቃለያ፡ ${rep.financeAssetSummary.ifBlank { "—" }}",
            "ሰ) የቀደሙ ውሳኔዎችና የዕቅድ አፈጻጸም ክትትል፡ ${rep.followUpPlanSummary.ifBlank { "—" }}"
        ),
        "፫ (ለ). የአባላት ጥያቄዎችና አስተያየቶች ሰንጠረዥ" to questionLines,
        "፬. የተጠናቀሩ የአጀንዳዎችና የውይይት ነጥቦች ማጠቃለያ" to agendaLines,
        "፭. የመንስኤ ትንተና፣ የስጋት ደረጃ እና አጠቃላይ የኦዲት ምዘና" to listOf(
            "ሀ) የተጠናቀረ የመንስኤ ትንተና፡ ${rep.rootCauseSummary.ifBlank { "—" }}",
            "ለ) ከፍተኛ ስጋት ያለባቸው ክፍሎች ብዛት፡ ${rep.highRiskCount.coerceIn(0L, 9L)} / 9",
            "ለ) መካከለኛ ስጋት ያለባቸው ክፍሎች ብዛት፡ ${rep.mediumRiskCount.coerceIn(0L, 9L)} / 9",
            "ለ) ዝቅተኛ ስጋት ያለባቸው ክፍሎች ብዛት፡ ${rep.lowRiskCount.coerceIn(0L, 9L)} / 9",
            "ሐ) የማዕከሉ አጠቃላይ ወርሃዊ የኦዲት ምዘና፡ $overallAm"
        ),
        "፮. የተጠናቀሩ የማሻሻያ እርምጃዎችና ማስተካከያ ውሳኔዎች ሰንጠረዥ" to capLines,
        "፯. ማረጋገጫና ፊርማ" to listOf(
            "ሪፖርቱን ያጠናቀረው ዋና ኦዲተር / ተቆጣጣሪ፡ ${rep.leadAuditorName.ifBlank { "—" }} (${rep.leadAuditorTitle}) • ቀን፡ ${rep.leadAuditorDate.ifBlank { "—" }}",
            "ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ፡ $effectiveAuditHead (${rep.auditHeadTitle}) • ቀን፡ ${rep.auditHeadDate.ifBlank { "—" }}",
            "ሪፖርቱን ያፀደቀው የማዕከሉ ዋና አመራር፡ ${rep.centerDirectorName.ifBlank { "—" }} (${rep.centerDirectorTitle}) • ቀን፡ ${rep.centerDirectorDate.ifBlank { "—" }}"
        )
    )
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

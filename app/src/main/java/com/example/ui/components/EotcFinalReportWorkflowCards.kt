package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetRequest
import com.example.data.model.InspectionReport
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils
import java.util.Locale

/**
 * 10-Department Annual Plan <-> Monthly Action Plan <-> Inspection Alignment Overview Table
 * displayed inside Part 3 of the Final Audit Report.
 */
@Composable
fun DepartmentAlignmentMatrixTable(
    relations: List<DepartmentWorkflowRelation>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "3.3.1 የ10ሩ ክፍላት ዓመታዊ ዕቅድ፣ ወርሃዊ ድርጊት እና ኢንስፔክሽን ትስስር (ወደ ጎን ይንሸራተቱ →)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = ComplianceEmerald
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("final_report_alignment_matrix")
        ) {
            Row {
                PaperTableHeaderCell("ተ.ቁ", 38.dp)
                PaperTableHeaderCell("ክፍል", 145.dp)
                PaperTableHeaderCell("የዓመቱ ሰነድ", 72.dp)
                PaperTableHeaderCell("ወርሃዊ ዕቅድ", 88.dp)
                PaperTableHeaderCell("ኢንስፔክሽን", 84.dp)
                PaperTableHeaderCell("ከዕቅድ ጋር መጣጣም", 122.dp)
            }
            relations.forEachIndexed { idx, rel ->
                val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                val alignmentColor = when (rel.alignmentLevel) {
                    PlanAlignmentLevel.ALIGNED -> ComplianceEmerald
                    PlanAlignmentLevel.NEEDS_FOLLOWUP -> HeritageGold
                    PlanAlignmentLevel.CRITICAL_GAP -> AlertCrimson
                }
                val monthlyText = if (rel.monthlyPlans.isNotEmpty()) {
                    "${rel.monthlyPlans.size} (${String.format(Locale.US, "%.0f", rel.avgMonthlyProgressPercent)}%)"
                } else {
                    "0 (${String.format(Locale.US, "%.0f", rel.department.executionPercent)}%)"
                }
                val inspText = if (rel.inspections.isNotEmpty()) {
                    "${rel.inspections.size} (ስጋት ${rel.highRiskInspectionCount})"
                } else {
                    "0"
                }
                Row {
                    PaperTableDataCell("${idx + 1}", 38.dp, backgroundColor = rowBg)
                    PaperTableDataCell(rel.department.amharicName, 145.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                    PaperTableDataCell("${rel.annualDocuments.size}", 72.dp, backgroundColor = rowBg)
                    PaperTableDataCell(monthlyText, 88.dp, backgroundColor = rowBg)
                    PaperTableDataCell(inspText, 84.dp, backgroundColor = rowBg)
                    PaperTableDataCell(
                        text = rel.alignmentLevel.labelAmharic,
                        width = 122.dp,
                        bold = true,
                        backgroundColor = rowBg,
                        textColor = alignmentColor
                    )
                }
            }
        }
    }
}

/**
 * Inside each expanded Department card in Part 3:
 * Shows Annual Plan Documents, Monthly Action Plans breakdown, and FULL Official Inspection Form data (Sections ፩–፮).
 */
@Composable
fun DepartmentWorkflowDetailBlock(
    relation: DepartmentWorkflowRelation
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // A. Annual Plan & Monthly Action Plan Relation
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = AuditSapphire.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = AuditSapphire,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "የዓመቱ ዕቅድና ወርሃዊ የድርጊት ዕቅድ ትስስር",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire
                    )
                }

                if (relation.annualDocuments.isNotEmpty()) {
                    relation.annualDocuments.forEach { doc ->
                        Text(
                            text = "• የዓመቱ ሰነድ (${doc.documentTitle.ifBlank { doc.fileName }})፡ ${doc.extractedPlan.ifBlank { "ሰነዱ ተጭኗል" }.take(200)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else if (relation.department.budgetIntendedAim.isNotBlank()) {
                    Text(
                        text = "• የዓመቱ ዓላማ፡ ${relation.department.budgetIntendedAim}",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        text = "• የዓመቱ ዕቅድ ሰነድ ገና አልተጫነም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (relation.monthlyPlans.isNotEmpty()) {
                    HorizontalDivider(color = AuditSapphire.copy(alpha = 0.2f))
                    Text(
                        text = "ወርሃዊ የድርጊት ዕቅዶች (${relation.monthlyPlans.size} • አማካይ ክንውን ${String.format(Locale.US, "%.0f", relation.avgMonthlyProgressPercent)}%)፡",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AuditSapphire
                    )
                    relation.monthlyPlans.forEach { mp ->
                        val progColor = when {
                            mp.actualProgressPercent >= 75.0 -> ComplianceEmerald
                            mp.actualProgressPercent >= 50.0 -> HeritageGold
                            else -> AlertCrimson
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val rowCount = parseMonthlyActionRows(mp.actionItemsTable).size
                                Text(
                                    text = "${mp.monthAmharic} • ${mp.monthlyObjective.ifBlank { mp.activityTitle }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                val detailText = buildString {
                                    if (rowCount > 0) append("$rowCount ተግባራት")
                                    if (mp.plannedBudget > 0.0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("በጀት፡ ${MediaAndExportUtils.formatBirr(mp.plannedBudget)}")
                                    }
                                    if (mp.auditAlignmentScore.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("ውጤት፡ ${mp.auditAlignmentScore}")
                                    }
                                    if (mp.auditFindingsComments.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(mp.auditFindingsComments.take(80))
                                    } else if (mp.expectedOutcome.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(mp.expectedOutcome.take(80))
                                    }
                                }
                                if (detailText.isNotBlank()) {
                                    Text(
                                        text = detailText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusPill(
                                text = "${String.format(Locale.US, "%.0f", mp.actualProgressPercent)}%",
                                containerColor = progColor.copy(alpha = 0.16f),
                                contentColor = progColor
                            )
                        }
                    }
                } else {
                    Text(
                        text = "• ወርሃዊ የድርጊት ዕቅድ ገና አልተመዘገበም።",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // B. Full Linked Inspection Form Data (Sections ፩–፮)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ComplianceEmerald.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FactCheck,
                        contentDescription = null,
                        tint = ComplianceEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "የኢንስፔክሽን ቅጽ መረጃዎች (${relation.inspections.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                }
                if (relation.inspections.isEmpty()) {
                    Text(
                        text = "• ለዚህ ክፍል የተመዘገበ የኢንስፔክሽን ቅጽ የለም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    relation.inspections.forEachIndexed { idx, rep ->
                        InspectionFormSummaryCard(index = idx + 1, report = rep)
                    }
                }
            }
        }
    }
}

@Composable
fun InspectionFormSummaryCard(
    index: Int,
    report: InspectionReport
) {
    val riskColor = when (report.riskRating) {
        "high" -> AlertCrimson
        "medium" -> HeritageGold
        else -> ComplianceEmerald
    }
    val ratingColor = when (report.overallAuditRating) {
        "unsatisfactory" -> AlertCrimson
        "needs_improvement" -> HeritageGold
        else -> ComplianceEmerald
    }
    val capRows = remember(report.correctiveActions) { parseCorrectiveActionRows(report.correctiveActions) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    text = "ቅጽ #$index • ${report.documentRefNo.ifBlank { "የኢንስፔክሽን ቅጽ" }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = inspectionRatingLabelAmharic(report.overallAuditRating),
                    containerColor = ratingColor.copy(alpha = 0.16f),
                    contentColor = ratingColor
                )
            }
            Text(
                text = "ቀን፡ ${report.meetingDate.ifBlank { "—" }} ${report.auditTime} • ቦታ፡ ${report.venue.ifBlank { "—" }} • ዓይነት፡ ${inspectionScopeLabelAmharic(report.auditScopeType)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val attendees = if (report.invitedCount > 0L) "${report.presentCount}/${report.invitedCount}" else "${report.presentCount}"
                StatusPill(
                    text = "ምልዓተ ጉባኤ፡ ${if (report.quorumMet) "ተሟልቷል" else "አልተሟላም"} ($attendees)",
                    containerColor = (if (report.quorumMet) ComplianceEmerald else AlertCrimson).copy(alpha = 0.14f),
                    contentColor = if (report.quorumMet) ComplianceEmerald else AlertCrimson
                )
                StatusPill(
                    text = inspectionRiskLabelAmharic(report.riskRating),
                    containerColor = riskColor.copy(alpha = 0.14f),
                    contentColor = riskColor
                )
            }

            if (report.approvedAgendas.isNotBlank()) {
                Text(
                    text = "፪. አጀንዳዎችና ከዓመቱ ዕቅድ ትስስር፡ ${report.approvedAgendas.replace("\n", " • ")}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.findingParticipation.isNotBlank()) {
                Text(
                    text = "፫/ሀ ምልዓተ ጉባኤና ተሳትፎ፡ ${report.findingParticipation}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.findingMinutes.isNotBlank()) {
                Text(
                    text = "፫/ለ ሕጋዊነትና ቃለ ዓዋዲ፡ ${report.findingMinutes}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.findingFinancial.isNotBlank()) {
                Text(
                    text = "፫/ሐ ፋይናንስ፣ ንብረትና በጀት፡ ${report.findingFinancial}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.findingExecution.isNotBlank()) {
                Text(
                    text = "፫/መ የዕቅድ አፈጻጸም ክትትል፡ ${report.findingExecution}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.rootCauses.isNotBlank()) {
                Text(
                    text = "፬. የመንስኤ ትንተና፡ ${report.rootCauses}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (capRows.isNotEmpty()) {
                Text(
                    text = "፭. የማሻሻያ ዕቅድ (${capRows.size})፡",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AuditSapphire
                )
                capRows.forEachIndexed { cIdx, row ->
                    val summary = listOf(
                        row.identifiedGap.takeIf { it.isNotBlank() }?.let { "ክፍተት፡ $it" },
                        row.correctiveAction.takeIf { it.isNotBlank() }?.let { "እርምጃ፡ $it" },
                        row.responsibleParty.takeIf { it.isNotBlank() }?.let { "ኃላፊ፡ $it" },
                        row.targetDate.takeIf { it.isNotBlank() }?.let { "ቀነ ገደብ፡ $it" }
                    ).filterNotNull().joinToString(" • ")
                    if (summary.isNotBlank()) {
                        Text(
                            text = "  ${cIdx + 1}. $summary",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            Text(
                text = "፮. ኦዲተር፡ ${report.auditorNamePlaceholder.ifBlank { "—" }} • ያረጋገጠው ኃላፊ፡ ${report.chairpersonNamePlaceholder.ifBlank { "—" }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun UnlinkedInspectionsSection(
    unlinkedInspections: List<InspectionReport>
) {
    if (unlinkedInspections.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = HeritageGold.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, HeritageGold.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("final_report_unlinked_inspections")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "አጠቃላይ / ሌሎች የኢንስፔክሽን ቅጾች (${unlinkedInspections.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    Text(
                        text = "ከ10ሩ ክፍላት ውጭ ወይም የጋራ ስብሰባዎች ኢንስፔክሽን መረጃዎች",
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
                        contentDescription = if (expanded) "ዝጋ" else "ክፈት"
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    unlinkedInspections.forEachIndexed { idx, rep ->
                        InspectionFormSummaryCard(index = idx + 1, report = rep)
                    }
                }
            }
        }
    }
}

/**
 * Part 4.2A Financial Workflow Section:
 * Links Annual Plan Budget -> Financial Budget Requests -> Actual Budget Use across all 10 departments.
 */
@Composable
fun DepartmentBudgetFlowSection(
    relations: List<DepartmentWorkflowRelation>,
    budgetRequests: List<BudgetRequest>
) {
    var showRequestsList by remember { mutableStateOf(false) }
    val totalAnnualBudget = relations.sumOf { it.annualPlanBudget }
    val totalMonthlyPlanned = relations.sumOf { it.monthlyPlannedBudgetTotal }
    val totalRequested = budgetRequests.sumOf { it.requestedAmount }
    val totalApproved = budgetRequests.filter { it.status == "approved" }.sumOf { it.requestedAmount }
    val pendingReqs = budgetRequests.count { it.status == "pending" }
    val approvedReqs = budgetRequests.count { it.status == "approved" }
    val rejectedReqs = budgetRequests.count { it.status == "rejected" }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AccountBalanceWallet,
                contentDescription = null,
                tint = AuditSapphire,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "4.2.1 የዓመቱ ዕቅድ በጀት፣ የበጀት ጥያቄዎች እና አጠቃቀም ትስስር",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = AuditSapphire
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = AuditSapphire.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(10.dp)
            ) {
                BudgetFlowStatLine("የ10ሩ ክፍላት ዓመታዊ ዕቅድ በጀት ድምር", MediaAndExportUtils.formatBirr(totalAnnualBudget), AuditSapphire)
                BudgetFlowStatLine("በወርሃዊ የድርጊት ዕቅድ የተመደበ በጀት", MediaAndExportUtils.formatBirr(totalMonthlyPlanned))
                BudgetFlowStatLine(
                    "የቀረቡ የበጀት ጥያቄዎች (${budgetRequests.size})",
                    "${MediaAndExportUtils.formatBirr(totalRequested)} (ጸድቋል፡ $approvedReqs • በመጠባበቅ፡ $pendingReqs • አልጸደቀም፡ $rejectedReqs)",
                    HeritageGold
                )
                BudgetFlowStatLine("የጸደቁ የበጀት ጥያቄዎች ድምር", MediaAndExportUtils.formatBirr(totalApproved), ComplianceEmerald)
            }
        }

        // Scrollable 10-Department Annual Plan Budget <-> Budget Requests <-> Actual Use Table
        Text(
            text = "የ10ሩ ክፍላት የበጀት ዕቅድ፣ ጥያቄ እና ወጪ ንጽጽር (ወደ ጎን ይንሸራተቱ →)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("final_report_budget_flow_table")
        ) {
            Row {
                PaperTableHeaderCell("ተ.ቁ", 36.dp)
                PaperTableHeaderCell("ክፍል", 140.dp)
                PaperTableHeaderCell("የዓመቱ ዕቅድ በጀት", 96.dp)
                PaperTableHeaderCell("የተጠየቀ በጀት", 96.dp)
                PaperTableHeaderCell("የጸደቀ ጥያቄ", 92.dp)
                PaperTableHeaderCell("የወጣ ወጪ", 92.dp)
                PaperTableHeaderCell("ቀሪ / ልዩነት", 92.dp)
                PaperTableHeaderCell("አጠቃቀም %", 68.dp)
            }
            relations.forEachIndexed { idx, rel ->
                val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                val over = rel.annualPlanBudget > 0.0 && rel.actualBudgetUsed > rel.annualPlanBudget
                Row {
                    PaperTableDataCell("${idx + 1}", 36.dp, backgroundColor = rowBg)
                    PaperTableDataCell(rel.department.amharicName, 140.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                    PaperTableDataCell(MediaAndExportUtils.formatBirr(rel.annualPlanBudget), 96.dp, backgroundColor = rowBg)
                    PaperTableDataCell("${MediaAndExportUtils.formatBirr(rel.requestedBudgetTotal)} (${rel.budgetRequests.size})", 96.dp, backgroundColor = rowBg)
                    PaperTableDataCell(MediaAndExportUtils.formatBirr(rel.approvedRequestTotal), 92.dp, backgroundColor = rowBg)
                    PaperTableDataCell(
                        MediaAndExportUtils.formatBirr(rel.actualBudgetUsed),
                        92.dp,
                        backgroundColor = rowBg,
                        textColor = if (over) AlertCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    PaperTableDataCell(
                        MediaAndExportUtils.formatBirr(rel.remainingBudget),
                        92.dp,
                        backgroundColor = rowBg,
                        textColor = if (rel.remainingBudget < 0.0) AlertCrimson else ComplianceEmerald
                    )
                    PaperTableDataCell(
                        "${String.format(Locale.US, "%.0f", rel.budgetUtilizationPercent)}%",
                        68.dp,
                        bold = true,
                        backgroundColor = rowBg,
                        textColor = if (over) AlertCrimson else ComplianceEmerald
                    )
                }
            }
        }

        // Expandable Budget Requests Register
        if (budgetRequests.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "የቀረቡ የፋይናንስ በጀት ጥያቄዎች ዝርዝር (${budgetRequests.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showRequestsList = !showRequestsList },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (showRequestsList) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showRequestsList) "ዝጋ" else "ክፈት"
                            )
                        }
                    }
                    AnimatedVisibility(visible = showRequestsList) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            budgetRequests.forEach { req ->
                                val statusColor = when (req.status) {
                                    "approved" -> ComplianceEmerald
                                    "rejected" -> AlertCrimson
                                    else -> HeritageGold
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "${req.departmentName.ifBlank { "ክፍል" }} • ${req.lineItem.ifBlank { req.purpose }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StatusPill(
                                                text = budgetRequestStatusLabelAmharic(req.status),
                                                containerColor = statusColor.copy(alpha = 0.16f),
                                                contentColor = statusColor
                                            )
                                        }
                                        Text(
                                            text = "የተጠየቀ፡ ${MediaAndExportUtils.formatBirr(req.requestedAmount)} • ቃለ ጉባኤ፡ ${req.minutesRef.ifBlank { "—" }} • ኦዲት፡ ${if (req.auditorCompliant) "ተገዢ ✓" else "በክትትል"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (req.auditorNotes.isNotBlank()) {
                                            Text(
                                                text = "የኦዲተር ማስታወሻ፡ ${req.auditorNotes}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AuditSapphire
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetFlowStatLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}

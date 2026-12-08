package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.MonthlyActionPlan
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils
import java.util.Locale

/**
 * Expandable summary & full 4-section template card for a saved MonthlyActionPlan
 * shown inside Module 3.1 (ክዋኔ ኦዲት -> ወርሐዊ ዕቅድ).
 * - Admin & Owner can edit via onEdit.
 * - Owner only can delete via onDelete.
 */
@Composable
fun MonthlyActionPlanCard(
    plan: MonthlyActionPlan,
    canEdit: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onExportPdf: () -> Unit,
    onExportDocx: () -> Unit
) {
    var expanded by remember(plan.id) { mutableStateOf(false) }
    val actionRows = remember(plan.actionItemsTable) { parseMonthlyActionRows(plan.actionItemsTable) }
    val resourceRows = remember(plan.requiredResourcesTable) { parseMonthlyResourceRows(plan.requiredResourcesTable) }

    val progressColor = when {
        plan.actualProgressPercent >= 75.0 -> ComplianceEmerald
        plan.actualProgressPercent >= 50.0 -> HeritageGold
        else -> AlertCrimson
    }

    PortalCard(accentColor = AuditSapphire) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plan.departmentName.ifBlank { "የአገልግሎት ክፍል" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${plan.monthAmharic} • ${plan.fiscalYear}" +
                        if (plan.preparedDate.isNotBlank()) " • ቀን፡ ${plan.preparedDate}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuditSapphire
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    text = "${String.format(Locale.US, "%.0f", plan.actualProgressPercent)}%",
                    containerColor = progressColor.copy(alpha = 0.16f),
                    contentColor = progressColor
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("toggle_monthly_plan_${plan.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "ዝጋ" else "ዝርዝር ክፈት"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = plan.monthlyObjective.ifBlank { plan.activityTitle },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            StatusPill(
                text = monthlyPlanStatusAmharic(plan.status),
                containerColor = ComplianceEmerald.copy(alpha = 0.14f),
                contentColor = ComplianceEmerald
            )
            StatusPill(
                text = "በጀት፡ ${MediaAndExportUtils.formatBirr(plan.plannedBudget)}",
                containerColor = HeritageGold.copy(alpha = 0.14f),
                contentColor = HeritageGold
            )
            if (actionRows.isNotEmpty()) {
                StatusPill(
                    text = "${actionRows.size} ተግባራት",
                    containerColor = AuditSapphire.copy(alpha = 0.14f),
                    contentColor = AuditSapphire
                )
            }
            if (plan.auditAlignmentScore.isNotBlank()) {
                StatusPill(
                    text = "የኦዲት ውጤት፡ ${plan.auditAlignmentScore}",
                    containerColor = ComplianceEmerald.copy(alpha = 0.14f),
                    contentColor = ComplianceEmerald
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Section ፩ Summary
                if (plan.departmentHeadName.isNotBlank() || plan.expectedOutcome.isNotBlank()) {
                    Text(
                        text = "፩. ተጠሪ፡ ${plan.departmentHeadName.ifBlank { "—" }} • የሚጠበቅ ውጤት፡ ${plan.expectedOutcome.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Section ፪ 7-Column Action Plan Table
                if (actionRows.isNotEmpty()) {
                    Text(
                        text = "፪. ወርሐዊ የድርጊት ዕቅድ ሰንጠረዥ (ወደ ጎን ይንሸራተቱ →)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Row {
                            PaperTableHeaderCell("ተ.ቁ", 36.dp)
                            PaperTableHeaderCell("ዋና ተግባር", 145.dp)
                            PaperTableHeaderCell("መለኪያ/ዒላማ", 92.dp)
                            PaperTableHeaderCell("ጊዜ", 78.dp)
                            PaperTableHeaderCell("በጀት (ብር)", 76.dp)
                            PaperTableHeaderCell("ፈጻሚ", 90.dp)
                            PaperTableHeaderCell("ሁኔታ/ምርመራ", 96.dp)
                        }
                        actionRows.forEachIndexed { idx, r ->
                            val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                            Row {
                                PaperTableDataCell("${idx + 1}", 36.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.activity.ifBlank { "—" }, 145.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                                PaperTableDataCell(r.kpiTarget.ifBlank { "—" }, 92.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.timeframe.ifBlank { "—" }, 78.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.budgetBirr.ifBlank { "0" }, 76.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.responsible.ifBlank { "—" }, 90.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.statusRemarks.ifBlank { "—" }, 96.dp, backgroundColor = rowBg)
                            }
                        }
                    }
                }

                // Section ፫ 4-Column Required Resources Table
                if (resourceRows.isNotEmpty()) {
                    Text(
                        text = "፫. የሚያስፈልጉ ግብዓቶች",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Row {
                            PaperTableHeaderCell("ተ.ቁ", 36.dp)
                            PaperTableHeaderCell("የግብዓት ዓይነት / ዝርዝር", 150.dp)
                            PaperTableHeaderCell("የሚገኝበት ምንጭ", 110.dp)
                            PaperTableHeaderCell("ግምታዊ ወጪ / ማብራሪያ", 115.dp)
                        }
                        resourceRows.forEachIndexed { idx, r ->
                            val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                            Row {
                                PaperTableDataCell("${idx + 1}", 36.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.resourceType.ifBlank { "—" }, 150.dp, textAlign = TextAlign.Start, backgroundColor = rowBg)
                                PaperTableDataCell(r.source.ifBlank { "—" }, 110.dp, backgroundColor = rowBg)
                                PaperTableDataCell(r.estimatedCostNotes.ifBlank { "—" }, 115.dp, backgroundColor = rowBg)
                            }
                        }
                    }
                }

                // Section ፬ Evaluation & Verification Summary
                if (plan.deptChallenges.isNotBlank() || plan.deptSolutionsNextSteps.isNotBlank() ||
                    plan.auditFindingsComments.isNotBlank() || plan.auditNextMonthDirection.isNotBlank()
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Text(
                                text = "፬. ግምገማና የኦዲት ማረጋገጫ",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = AuditSapphire
                            )
                            if (plan.deptChallenges.isNotBlank()) {
                                Text("• የክፍሉ ተግዳሮቶች፡ ${plan.deptChallenges}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (plan.deptSolutionsNextSteps.isNotBlank()) {
                                Text("• የተወሰዱ መፍትሔዎች፡ ${plan.deptSolutionsNextSteps}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (plan.auditFindingsComments.isNotBlank()) {
                                Text("• የኦዲት ግኝቶችና አስተያየት፡ ${plan.auditFindingsComments}", style = MaterialTheme.typography.bodySmall, color = ComplianceEmerald)
                            }
                            if (plan.auditNextMonthDirection.isNotBlank()) {
                                Text("• የቀጣይ ወር አቅጣጫ፡ ${plan.auditNextMonthDirection}", style = MaterialTheme.typography.bodySmall, color = AuditSapphire)
                            }
                            if (plan.reviewedByNameDate.isNotBlank()) {
                                Text(
                                    "• የገመገመው፡ ${plan.reviewedByNameDate}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Action Buttons Row (Edit for Admin/Owner, Delete for Owner, Export for non-Auditors)
        if (canExport || canEdit || canDelete) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (canExport) {
                    OutlinedButton(
                        onClick = onExportPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_monthly_plan_pdf_${plan.id}")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ፒዲኤፍ", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportDocx,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_monthly_plan_docx_${plan.id}")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ወርድ", maxLines = 1)
                    }
                }
                if (canEdit) {
                    FilledTonalButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_monthly_plan_${plan.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("አስተካክል", maxLines = 1)
                    }
                }
            }
            if (canDelete) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_monthly_plan_${plan.id}")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "ሰርዝ", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ቅጹን ሰርዝ")
                }
            }
        }
    }
}

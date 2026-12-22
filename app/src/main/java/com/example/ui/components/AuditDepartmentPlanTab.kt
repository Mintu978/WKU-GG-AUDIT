package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.OfficialAuditAnnualPlan2019
import com.example.data.model.OfficialAuditPlanRow
import com.example.data.model.OfficialAuditPlanSection
import com.example.data.model.StrategicPlanTask
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

private enum class PlanDivisionFilter(val label: String, val code: String?) {
    ALL("ሁሉም (32)", null),
    MAIN("ክፍል ፩፡ ዋና ክፍል (13)", "DIV1_MAIN"),
    OPERATIONAL("ክፍል ፪፡ ክዋኔ ኦዲት (10)", "DIV2_OPERATIONAL"),
    FINANCE("ክፍል ፫፡ ፋይናንስ ኦዲት (9)", "DIV3_FINANCE")
}

private enum class PlanViewMode(val label: String) {
    CARDS("ዝርዝር ካርድ"),
    TABLE("ሙሉ ሰንጠረዥ")
}

fun planStatusLabelAmharic(status: String): String = when (status) {
    "completed" -> "ተጠናቋል"
    "in_progress" -> "በሂደት ላይ"
    "delayed" -> "ዘግይቷል"
    else -> "አልተጀመረም"
}

/**
 * Displays the official 2019 ዓ.ም Audit & Inspection Department Annual Plan
 * verbatim from the uploaded source PDF. Readable by ALL users (no edits to plan text).
 * Owner can optionally log execution progress notes tied to each task code.
 */
@Composable
fun AuditDepartmentPlanTab(
    profile: UserProfile,
    settings: SystemSettings,
    strategicTasks: List<StrategicPlanTask>,
    onUpdateTaskProgress: (taskId: String, q1: Double, q2: Double, q3: Double, q4: Double, status: String, notes: String, weight: Double?) -> Unit
) {
    val canUpdateProgress = profile.role == UserRoles.OWNER
    var selectedDivision by remember { mutableStateOf(PlanDivisionFilter.ALL) }
    var viewMode by remember { mutableStateOf(PlanViewMode.CARDS) }
    var editingPair by remember { mutableStateOf<Pair<OfficialAuditPlanRow, StrategicPlanTask?>?>(null) }

    val progressByCode = remember(strategicTasks) {
        strategicTasks.associateBy { it.taskCode.trim() }
    }

    val visibleSections = remember(selectedDivision) {
        if (selectedDivision.code == null) {
            OfficialAuditAnnualPlan2019.sections
        } else {
            OfficialAuditAnnualPlan2019.sections.filter { it.divisionCode == selectedDivision.code }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("audit_department_plan_list")
    ) {
        // Official PDF Title Header
        item(key = "official_plan_header") {
            PortalCard(accentColor = ComplianceEmerald) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = OfficialAuditAnnualPlan2019.FISCAL_YEAR,
                            containerColor = ComplianceEmerald.copy(alpha = 0.14f),
                            contentColor = ComplianceEmerald
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "ለሁሉም ተጠቃሚዎች ተነባቢ ቋሚ ዕቅድ",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "ቋሚ ይፋዊ ዕቅድ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        text = OfficialAuditAnnualPlan2019.INVOCATION,
                        style = MaterialTheme.typography.labelMedium,
                        color = ComplianceEmerald,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = OfficialAuditAnnualPlan2019.ORG_LINE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = OfficialAuditAnnualPlan2019.TITLE,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PlanSummaryStat("ጠቅላላ ተግባራት", "32")
                        PlanSummaryStat("ጠቅላላ ነጥብ", "${OfficialAuditAnnualPlan2019.GRAND_TOTAL_POINTS}")
                        PlanSummaryStat("የሰው ኃይል", "${OfficialAuditAnnualPlan2019.GRAND_TOTAL_MANPOWER}")
                        PlanSummaryStat("በጀት (ብር)", "0.00")
                    }
                }
            }
        }

        // Division Filters & View Mode Switch
        item(key = "official_plan_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    PlanDivisionFilter.entries.forEach { div ->
                        FilterChip(
                            selected = selectedDivision == div,
                            onClick = { selectedDivision = div },
                            label = { Text(div.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("plan_div_${div.name.lowercase()}")
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlanViewMode.entries.forEach { mode ->
                        FilterChip(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("plan_view_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (viewMode == PlanViewMode.TABLE) {
            item(key = "official_plan_full_table") {
                OfficialPlanScrollableTable(sections = visibleSections)
            }
        } else {
            visibleSections.forEach { section ->
                item(key = "sec_header_${section.divisionCode}") {
                    OfficialSectionBanner(section = section)
                }
                items(
                    items = section.rows,
                    key = { "official_row_${it.code}" }
                ) { row ->
                    OfficialPlanRowCard(
                        row = row,
                        progressTask = progressByCode[row.code],
                        canUpdateProgress = canUpdateProgress,
                        onEditProgress = { editingPair = row to progressByCode[row.code] }
                    )
                }
                item(key = "sec_subtotal_${section.divisionCode}") {
                    OfficialSectionSubtotalRow(section = section)
                }
            }
        }

        // Grand Total & Responsible Officer Footer (Exact PDF Footer)
        item(key = "official_plan_footer") {
            PortalCard(accentColor = AuditSapphire) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "አጠቃላይ የዕቅዱ ጠቅላላ ድምር",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("ተግባራት፡ ${OfficialAuditAnnualPlan2019.GRAND_TOTAL_TASKS_LABEL}", style = MaterialTheme.typography.bodySmall)
                        Text("ፈፃሚ፡ ${OfficialAuditAnnualPlan2019.GRAND_TOTAL_UNITS_LABEL}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("ነጥብ ድምር፡ ${OfficialAuditAnnualPlan2019.GRAND_TOTAL_POINTS}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("የሰው ኃይል፡ ${OfficialAuditAnnualPlan2019.GRAND_TOTAL_MANPOWER}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "በጀት፡ 0.00 ብር",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text(
                        text = OfficialAuditAnnualPlan2019.RESPONSIBLE_OFFICER_FOOTER,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "ምንጭ፡ የ2019 ዓ.ም ይፋዊ የኦዲትና ኢንስፔክሽን ክፍል ዕቅድ ሰነድ (በሁሉም ተጠቃሚዎች ተነባቢ)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    editingPair?.let { (row, existingTask) ->
        OfficialPlanProgressDialog(
            row = row,
            initialStatus = existingTask?.status ?: "not_started",
            initialNotes = existingTask?.notes.orEmpty(),
            onDismiss = { editingPair = null },
            onSave = { newStatus, newNotes ->
                val targetId = existingTask?.id?.takeIf { it.isNotBlank() }
                    ?: "plan_${row.code.replace('.', '_')}"
                val target = row.annualTargetNumeric.coerceAtLeast(1.0)
                val q1 = if (newStatus == "completed") target else if (newStatus == "in_progress") target * 0.5 else 0.0
                onUpdateTaskProgress(
                    targetId,
                    q1,
                    0.0,
                    0.0,
                    0.0,
                    newStatus,
                    newNotes.trim(),
                    row.activityPoint.toDouble()
                )
                editingPair = null
            }
        )
    }
}

@Composable
private fun PlanSummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ComplianceEmerald
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OfficialSectionBanner(section: OfficialAuditPlanSection) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AuditSapphire.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = section.titleAmharic,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AuditSapphire
            )
            Text(
                text = "${section.subtotalTaskLabel} • ነጥብ ${section.subtotalPoints} • የሰው ኃይል ${section.subtotalManpower}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OfficialSectionSubtotalRow(section: OfficialAuditPlanSection) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when (section.divisionCode) {
                    "DIV1_MAIN" -> "የክፍል ፩ ንዑስ ድምር"
                    "DIV2_OPERATIONAL" -> "የክፍል ፪ ንዑስ ድምር"
                    else -> "የክፍል ፫ ንዑስ ድምር"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${section.subtotalTaskLabel} • ነጥብ ${section.subtotalPoints} • ሰው ${section.subtotalManpower}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OfficialPlanRowCard(
    row: OfficialAuditPlanRow,
    progressTask: StrategicPlanTask?,
    canUpdateProgress: Boolean,
    onEditProgress: () -> Unit
) {
    var expanded by remember(row.code) { mutableStateOf(false) }
    val statusCode = progressTask?.status ?: "not_started"
    val statusColor = when (statusCode) {
        "completed" -> ComplianceEmerald
        "in_progress" -> AuditSapphire
        "delayed" -> AlertCrimson
        else -> MaterialTheme.colorScheme.outline
    }

    PortalCard(accentColor = statusColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = row.code,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    StatusPill(
                        text = row.executingUnit,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = "ነጥብ ${row.activityPoint} • ${row.weightPercentLabel}",
                        containerColor = ComplianceEmerald.copy(alpha = 0.14f),
                        contentColor = ComplianceEmerald
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "ዝርዝር ደብቅ" else "ዝርዝር ክፈት",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = row.majorActivity,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = row.detailedActivity,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "መለኪያ፡ ${row.unit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "የዓመቱ ዕቅድ፡ ${row.annualTargetLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AuditSapphire
                )
                Text(
                    text = "ሰው፡ ${row.manpowerCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    HorizontalDivider()
                    DetailLine("የሚጠበቅ ውጤት", row.expectedOutcome)
                    DetailLine("ግብዓት / መንገድ", row.inputsOrResource)
                    DetailLine("የገንዘብ በጀት", "0.00 ብር")
                    DetailLine("ምርመራ / ማብራሪያ", row.remarks)
                    DetailLine("የሩብ ዓመት ስርጭት",
                        "1ኛ፡ ${row.schedule.q1Total} | 2ኛ፡ ${row.schedule.q2Total} | 3ኛ፡ ${row.schedule.q3Total} | 4ኛ፡ ${row.schedule.q4Total}"
                    )
                    Text(
                        text = "ወርሐዊ ሰንጠረዥ (መስ–ነሐ)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        row.schedule.asList().forEach { (month, qty) ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (qty > 0) ComplianceEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text(month, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (qty > 0) "$qty" else "—",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (qty > 0) FontWeight.Bold else FontWeight.Normal,
                                        color = if (qty > 0) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (!progressTask?.notes.isNullOrBlank()) {
                        DetailLine("የተመዘገበ ክንውን", "${planStatusLabelAmharic(statusCode)} — ${progressTask?.notes}")
                    }
                    if (canUpdateProgress) {
                        FilledTonalButton(
                            onClick = onEditProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("edit_plan_task_${row.code.replace('.', '_')}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("የክንውን ማስታወሻ አዘምን (ዕቅዱ አይቀየርም)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OfficialPlanScrollableTable(sections: List<OfficialAuditPlanSection>) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            // Table Header
            Row(
                modifier = Modifier
                    .background(AuditSapphire.copy(alpha = 0.14f))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("ተ.ቁ", 48, bold = true)
                TableCell("ዐቢይ ተግባር", 140, bold = true)
                TableCell("ዝርዝር ተግባራት", 240, bold = true)
                TableCell("የሚጠበቅ ውጤት", 150, bold = true)
                TableCell("መለኪያ", 68, bold = true)
                TableCell("ነጥብ", 48, bold = true)
                TableCell("ዕቅድ", 56, bold = true)
                TableCell("ክብደት", 56, bold = true)
                listOf("መስ","ጥቅ","ኅዳ","ታኅ","ጥር","የካ","መጋ","ሚያ","ግን","ሰኔ","ሐም","ነሐ").forEach { m ->
                    TableCell(m, 36, bold = true, center = true)
                }
                TableCell("ፈፃሚ", 84, bold = true)
                TableCell("በጀት", 56, bold = true)
                TableCell("ሰው", 40, bold = true, center = true)
                TableCell("ግብዓት", 140, bold = true)
                TableCell("ምርመራ", 110, bold = true)
            }
            HorizontalDivider()
            sections.forEach { sec ->
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(vertical = 6.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = "${sec.titleAmharic} (${sec.subtotalTaskLabel} | ነጥብ ${sec.subtotalPoints} | ሰው ${sec.subtotalManpower})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire
                    )
                }
                HorizontalDivider()
                sec.rows.forEach { row ->
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        TableCell(row.code, 48, bold = true)
                        TableCell(row.majorActivity, 140)
                        TableCell(row.detailedActivity, 240)
                        TableCell(row.expectedOutcome, 150)
                        TableCell(row.unit, 68)
                        TableCell("${row.activityPoint}", 48, center = true)
                        TableCell(row.annualTargetLabel, 56, center = true)
                        TableCell(row.weightPercentLabel, 56, center = true)
                        row.schedule.asList().forEach { (_, qty) ->
                            TableCell(if (qty > 0) "$qty" else "—", 36, center = true)
                        }
                        TableCell(row.executingUnit, 84)
                        TableCell("0.00", 56, center = true)
                        TableCell("${row.manpowerCount}", 40, center = true)
                        TableCell(row.inputsOrResource, 140)
                        TableCell(row.remarks, 110)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            // Grand total row
            Row(
                modifier = Modifier
                    .background(ComplianceEmerald.copy(alpha = 0.12f))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableCell("ድምር", 48, bold = true)
                TableCell("አጠቃላይ የዕቅዱ ጠቅላላ ድምር", 140, bold = true)
                TableCell(OfficialAuditAnnualPlan2019.GRAND_TOTAL_TASKS_LABEL, 240, bold = true)
                TableCell("—", 150, center = true)
                TableCell("—", 68, center = true)
                TableCell("${OfficialAuditAnnualPlan2019.GRAND_TOTAL_POINTS}", 48, bold = true, center = true)
                TableCell("—", 56, center = true)
                TableCell("100%", 56, bold = true, center = true)
                OfficialAuditAnnualPlan2019.monthlyColumnTotals.asList().forEach { (_, tot) ->
                    TableCell("$tot", 36, bold = true, center = true)
                }
                TableCell(OfficialAuditAnnualPlan2019.GRAND_TOTAL_UNITS_LABEL, 84, bold = true)
                TableCell("0.00", 56, bold = true, center = true)
                TableCell("${OfficialAuditAnnualPlan2019.GRAND_TOTAL_MANPOWER}", 40, bold = true, center = true)
                TableCell("—", 140, center = true)
                TableCell(OfficialAuditAnnualPlan2019.GRAND_TOTAL_TASKS_LABEL, 110, bold = true)
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    widthDp: Int,
    bold: Boolean = false,
    center: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun OfficialPlanProgressDialog(
    row: OfficialAuditPlanRow,
    initialStatus: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onSave: (status: String, notes: String) -> Unit
) {
    var status by remember { mutableStateOf(initialStatus.ifBlank { "not_started" }) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "የተግባር ${row.code} ክንውን ማስታወሻ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = row.majorActivity,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                listOf(
                    Triple("completed", "ተጠናቋል", ComplianceEmerald),
                    Triple("in_progress", "በሂደት ላይ", AuditSapphire),
                    Triple("delayed", "ዘግይቷል", AlertCrimson),
                    Triple("not_started", "አልተጀመረም", HeritageGold)
                ).forEach { (code, label, tint) ->
                    val selected = status == code
                    Surface(
                        onClick = { status = code },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("የተከናወነው ሥራ ዝርዝር") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_execution_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(status, notes) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_plan_execution_btn")
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("ይቅር") }
        }
    )
}

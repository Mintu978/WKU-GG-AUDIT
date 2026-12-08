package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Row model for Section ፪ (የወርሃዊ የድርጊት መርሃ ግብር ዝርዝር) strictly matching the 7 columns
 * of the official WKU Gibi Gubae Monthly Action Plan form:
 * ተ.ቁ | ዋና ዋና ተግባራት / ዝርዝር ስራ | የስኬት መለኪያ | ኃላፊነት የወሰደው ሰው |
 * የመጀመሪያና ማጠናቀቂያ ቀን | የሚያስፈልግ በጀት / ግብአት | ጥገኝነት / ተባባሪ አካል
 */
data class MonthlyActionItemRow(
    val activity: String = "",
    val kpiTarget: String = "",
    val responsible: String = "",
    val timeframe: String = "",
    val budgetBirr: String = "",
    val statusRemarks: String = ""
)

/**
 * Row model for Section ፫ (ስጋቶች፣ ማነቆዎች እና የመፍትሔ እርምጃዎች) strictly matching the 4 columns
 * of the official WKU Gibi Gubae Monthly Action Plan form:
 * ተ.ቁ | ሊያጋጥም የሚችል ስጋት / ማነቆ | የመከላከያ / የመፍትሔ እርምጃ | ተጠያቂ አካል
 */
data class MonthlyResourceRow(
    val resourceType: String = "",
    val source: String = "",
    val estimatedCostNotes: String = ""
)

val ETHIOPIAN_MONTHS_LIST = listOf(
    "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
    "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
)

fun monthlyPlanStatusAmharic(status: String): String = when (status) {
    "draft" -> "ረቂቅ"
    "reviewed" -> "ተገምግሟል"
    "completed" -> "ተጠናቋል"
    else -> "ቀርቧል"
}

private val NUMERIC_BUDGET_REGEX = Regex("""\d+(?:,\d{3})*(?:\.\d+)?""")

internal fun extractBudgetNumber(raw: String): Double {
    val match = NUMERIC_BUDGET_REGEX.find(raw.trim()) ?: return 0.0
    return match.value.replace(",", "").toDoubleOrNull() ?: 0.0
}

fun parseMonthlyActionRows(raw: String): List<MonthlyActionItemRow> {
    if (raw.isBlank()) return emptyList()
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split("|").map { it.trim() }
            if (parts.size >= 6) {
                MonthlyActionItemRow(
                    activity = parts.getOrElse(1) { "" },
                    kpiTarget = parts.getOrElse(2) { "" },
                    responsible = parts.getOrElse(3) { "" },
                    timeframe = parts.getOrElse(4) { "" },
                    budgetBirr = parts.getOrElse(5) { "" },
                    statusRemarks = parts.getOrElse(6) { "" }
                )
            } else {
                MonthlyActionItemRow(activity = line)
            }
        }
}

fun serializeMonthlyActionRows(rows: List<MonthlyActionItemRow>): String {
    return rows.mapIndexedNotNull { idx, r ->
        val hasContent = listOf(r.activity, r.kpiTarget, r.responsible, r.timeframe, r.budgetBirr, r.statusRemarks)
            .any { it.isNotBlank() }
        if (!hasContent) null
        else listOf(
            "${idx + 1}",
            r.activity.replace("|", "/").trim(),
            r.kpiTarget.replace("|", "/").trim(),
            r.responsible.replace("|", "/").trim(),
            r.timeframe.replace("|", "/").trim(),
            r.budgetBirr.replace("|", "/").trim(),
            r.statusRemarks.replace("|", "/").trim()
        ).joinToString(" | ")
    }.joinToString("\n")
}

fun parseMonthlyResourceRows(raw: String): List<MonthlyResourceRow> {
    if (raw.isBlank()) return emptyList()
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split("|").map { it.trim() }
            if (parts.size >= 3) {
                MonthlyResourceRow(
                    resourceType = parts.getOrElse(1) { "" },
                    source = parts.getOrElse(2) { "" },
                    estimatedCostNotes = parts.getOrElse(3) { "" }
                )
            } else {
                MonthlyResourceRow(resourceType = line)
            }
        }
}

fun serializeMonthlyResourceRows(rows: List<MonthlyResourceRow>): String {
    return rows.mapIndexedNotNull { idx, r ->
        val hasContent = listOf(r.resourceType, r.source, r.estimatedCostNotes).any { it.isNotBlank() }
        if (!hasContent) null
        else listOf(
            "${idx + 1}",
            r.resourceType.replace("|", "/").trim(),
            r.source.replace("|", "/").trim(),
            r.estimatedCostNotes.replace("|", "/").trim()
        ).joinToString(" | ")
    }.joinToString("\n")
}

/**
 * Full-screen Official WKU Gibi Gubae Monthly Action Plan Form ("የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ")
 * strictly matching the uploaded official PDF template (Sections ፩–፫).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialMonthlyActionPlanFormScreen(
    departments: List<GibiGubaeDepartment>,
    settings: SystemSettings,
    defaultReviewerName: String,
    existingPlan: MonthlyActionPlan? = null,
    preselectedDepartment: GibiGubaeDepartment? = null,
    preselectedMonth: String? = null,
    onDismiss: () -> Unit,
    onSave: (MonthlyActionPlan) -> Unit
) {
    BackHandler(onBack = onDismiss)

    val isEditing = existingPlan != null
    val sortedDepts = remember(departments) {
        val sec = departments.firstOrNull { com.example.data.model.ExecutiveOfficeIds.isExecutiveOffice(it) }
            ?: com.example.data.model.SeedData.officialSecretariatOffice()
        listOf(sec) + departments
            .filterNot { com.example.data.model.ExecutiveOfficeIds.isExecutiveOffice(it) }
            .sortedBy { it.sortOrder }
    }
    val todayFormatted = remember { com.example.utils.EthiopianCalendarUtils.todayFormatted() }
    val defaultEthMonth = remember { com.example.utils.EthiopianCalendarUtils.currentMonthAmharic() }
    val defaultDept = preselectedDepartment ?: sortedDepts.firstOrNull()

    // Section ፩: አጠቃላይ መረጃ (Strictly matching the 5 fields in the official PDF)
    var selectedDeptId by remember(existingPlan, preselectedDepartment, sortedDepts) {
        mutableStateOf(
            existingPlan?.departmentId?.ifBlank { defaultDept?.id.orEmpty() }
                ?: defaultDept?.id.orEmpty()
        )
    }
    var selectedDeptName by remember(existingPlan, preselectedDepartment, sortedDepts) {
        mutableStateOf(
            existingPlan?.departmentName?.ifBlank { defaultDept?.amharicName.orEmpty() }
                ?: defaultDept?.amharicName.orEmpty()
        )
    }
    var deptMenuExpanded by remember { mutableStateOf(false) }

    var monthAmharic by remember(existingPlan, preselectedMonth) {
        mutableStateOf(
            existingPlan?.monthAmharic?.ifBlank { preselectedMonth?.ifBlank { defaultEthMonth } ?: defaultEthMonth }
                ?: preselectedMonth?.ifBlank { defaultEthMonth }
                ?: defaultEthMonth
        )
    }
    var fiscalYear by remember(existingPlan, settings.fiscalYear) {
        mutableStateOf(existingPlan?.fiscalYear?.ifBlank { settings.fiscalYear } ?: settings.fiscalYear)
    }
    var departmentHeadName by remember(existingPlan, preselectedDepartment) {
        val cleanSeed = preselectedDepartment?.leaderNamePlaceholder
            ?.takeUnless { it.contains("[") || it.contains("Editable", ignoreCase = true) }
            .orEmpty()
        mutableStateOf(
            existingPlan?.departmentHeadName?.ifBlank { cleanSeed } ?: cleanSeed
        )
    }
    var preparedByExpert by remember(existingPlan, defaultReviewerName) {
        mutableStateOf(
            existingPlan?.preparedBySignature?.ifBlank { defaultReviewerName } ?: defaultReviewerName
        )
    }
    var monthlyObjective by remember(existingPlan) {
        mutableStateOf(
            existingPlan?.monthlyObjective?.ifBlank { existingPlan.activityTitle } ?: ""
        )
    }

    // Section ፪: 7-Column Monthly Action Plan Table (Default 5 rows matching the PDF template)
    val actionRows = remember(existingPlan) {
        val parsed = parseMonthlyActionRows(existingPlan?.actionItemsTable.orEmpty())
        val initial = when {
            parsed.size >= 5 -> parsed
            parsed.isNotEmpty() -> parsed + List(5 - parsed.size) { MonthlyActionItemRow() }
            existingPlan != null && existingPlan.activityTitle.isNotBlank() -> listOf(
                MonthlyActionItemRow(
                    activity = existingPlan.activityTitle,
                    kpiTarget = existingPlan.expectedOutcome,
                    budgetBirr = if (existingPlan.plannedBudget > 0.0) {
                        existingPlan.plannedBudget.toLong().toString()
                    } else ""
                ),
                MonthlyActionItemRow(),
                MonthlyActionItemRow(),
                MonthlyActionItemRow(),
                MonthlyActionItemRow()
            )
            else -> List(5) { MonthlyActionItemRow() }
        }
        mutableStateListOf<MonthlyActionItemRow>().apply { addAll(initial) }
    }

    // Section ፫: 4-Column Risks, Bottlenecks & Mitigations Table (Default 2 rows matching the PDF template)
    val riskRows = remember(existingPlan) {
        val parsed = parseMonthlyResourceRows(existingPlan?.requiredResourcesTable.orEmpty())
        val initial = when {
            parsed.size >= 2 -> parsed
            parsed.isNotEmpty() -> parsed + List(2 - parsed.size) { MonthlyResourceRow() }
            else -> List(2) { MonthlyResourceRow() }
        }
        mutableStateListOf<MonthlyResourceRow>().apply { addAll(initial) }
    }

    var attachmentBase64 by remember(existingPlan) {
        mutableStateOf(existingPlan?.attachmentBase64 ?: "")
    }

    val effectivePlannedBudget = actionRows.sumOf { extractBudgetNumber(it.budgetBirr) }
        .takeIf { it > 0.0 } ?: (existingPlan?.plannedBudget ?: 0.0)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) "የወርሃዊ ድርጊት መምሪያ ቅጽ ማስተካከያ" else "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("monthly_plan_form_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("official_monthly_action_plan_form")
        ) {
            // Official Header Banner strictly matching PDF Page 1
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.2.dp, HeritageGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን\nበሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ዩኒቨርሲቲ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ስትራቴጂያዊ ግቦችን ወደ ወርሃዊ የስራ አፈጻጸም መቀየሪያ ሰነድ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (selectedDeptName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        StatusPill(
                            text = "$selectedDeptName • $monthAmharic $fiscalYear",
                            containerColor = AuditSapphire.copy(alpha = 0.16f),
                            contentColor = AuditSapphire
                        )
                    }
                }
            }

            // SECTION ፩. አጠቃላይ መረጃ (Exact 5 fields from PDF Page 1)
            PortalCard(accentColor = AuditSapphire) {
                Text(
                    text = "፩. አጠቃላይ መረጃ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(8.dp))

                // 1. የስራ ክፍሉ ስም
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedDeptName,
                        onValueChange = { selectedDeptName = it },
                        readOnly = sortedDepts.isNotEmpty(),
                        label = { Text("የስራ ክፍሉ ስም *") },
                        trailingIcon = {
                            IconButton(onClick = { deptMenuExpanded = true }) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "የስራ ክፍል ምረጥ")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("monthly_plan_dept_field")
                    )
                    DropdownMenu(
                        expanded = deptMenuExpanded,
                        onDismissRequest = { deptMenuExpanded = false }
                    ) {
                        sortedDepts.forEach { dept ->
                            DropdownMenuItem(
                                text = { Text(dept.amharicName) },
                                onClick = {
                                    selectedDeptId = dept.id
                                    selectedDeptName = dept.amharicName
                                    val cleanLeader = dept.leaderNamePlaceholder
                                        .takeUnless { it.contains("[") || it.contains("Editable", ignoreCase = true) }
                                        .orEmpty()
                                    if (departmentHeadName.isBlank() && cleanLeader.isNotBlank()) {
                                        departmentHeadName = cleanLeader
                                    }
                                    deptMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                // 2. ወር እና ዓመተ ምህረት
                Text(
                    text = "ወር እና ዓመተ ምህረት፡",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ETHIOPIAN_MONTHS_LIST.forEach { m ->
                        FilterChip(
                            selected = monthAmharic == m,
                            onClick = { monthAmharic = m },
                            label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = fiscalYear,
                    onValueChange = { fiscalYear = it },
                    label = { Text("ዓመተ ምህረት") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                // 3. የስራ ክፍሉ ኃላፊ & 4. እቅዱን ያዘጋጀው ባለሙያ
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = departmentHeadName,
                        onValueChange = { departmentHeadName = it },
                        label = { Text("የስራ ክፍሉ ኃላፊ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = preparedByExpert,
                        onValueChange = { preparedByExpert = it },
                        label = { Text("እቅዱን ያዘጋጀው ባለሙያ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                // 5. የወሩ ዋና ትኩረት / ግብ
                OutlinedTextField(
                    value = monthlyObjective,
                    onValueChange = { monthlyObjective = it },
                    label = { Text("የወሩ ዋና ትኩረት / ግብ *") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("monthly_plan_objective_input")
                )
            }

            // SECTION ፪. የወርሃዊ የድርጊት መርሃ ግብር ዝርዝር (Exact 7 columns, default 5 rows 1..5)
            PortalCard(accentColor = ComplianceEmerald) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "፪. የወርሃዊ የድርጊት መርሃ ግብር ዝርዝር",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ComplianceEmerald
                        )
                        Text(
                            text = "የተግባራት ሰንጠረዥ (${actionRows.size} ረድፎች)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { actionRows.add(MonthlyActionItemRow()) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.testTag("add_monthly_action_row_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ተግባር ጨምር", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                actionRows.forEachIndexed { idx, row ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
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
                                StatusPill(
                                    text = "ተ.ቁ ${idx + 1}",
                                    containerColor = AuditSapphire.copy(alpha = 0.16f),
                                    contentColor = AuditSapphire
                                )
                                if (actionRows.size > 1) {
                                    IconButton(
                                        onClick = { actionRows.removeAt(idx) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "ረድፍ ሰርዝ",
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            // Col 2: ዋና ዋና ተግባራት / ዝርዝር ስራ
                            OutlinedTextField(
                                value = row.activity,
                                onValueChange = { actionRows[idx] = row.copy(activity = it) },
                                label = { Text("ዋና ዋና ተግባራት / ዝርዝር ስራ") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            // Col 3: የስኬት መለኪያ & Col 4: ኃላፊነት የወሰደው ሰው
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = row.kpiTarget,
                                    onValueChange = { actionRows[idx] = row.copy(kpiTarget = it) },
                                    label = { Text("የስኬት መለኪያ") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = row.responsible,
                                    onValueChange = { actionRows[idx] = row.copy(responsible = it) },
                                    label = { Text("ኃላፊነት የወሰደው ሰው") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            // Col 5: የመጀመሪያና ማጠናቀቂያ ቀን & Col 6: የሚያስፈልግ በጀት / ግብአት
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = row.timeframe,
                                    onValueChange = { actionRows[idx] = row.copy(timeframe = it) },
                                    label = { Text("የመጀመሪያና ማጠናቀቂያ ቀን") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = row.budgetBirr,
                                    onValueChange = { actionRows[idx] = row.copy(budgetBirr = it) },
                                    label = { Text("የሚያስፈልግ በጀት / ግብአት") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            // Col 7: ጥገኝነት / ተባባሪ አካል
                            OutlinedTextField(
                                value = row.statusRemarks,
                                onValueChange = { actionRows[idx] = row.copy(statusRemarks = it) },
                                label = { Text("ጥገኝነት / ተባባሪ አካል") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // SECTION ፫. ስጋቶች፣ ማነቆዎች እና የመፍትሔ እርምጃዎች (Exact 4 columns, default 2 rows 1..2)
            PortalCard(accentColor = HeritageGold) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "፫. ስጋቶች፣ ማነቆዎች እና የመፍትሔ እርምጃዎች",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HeritageGold
                        )
                        Text(
                            text = "ሊያጋጥሙ የሚችሉ ስጋቶችና የመከላከያ እርምጃዎች (${riskRows.size} ረድፎች)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { riskRows.add(MonthlyResourceRow()) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.testTag("add_monthly_resource_row_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ስጋት ጨምር", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                riskRows.forEachIndexed { idx, rRow ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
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
                                StatusPill(
                                    text = "ተ.ቁ ${idx + 1}",
                                    containerColor = HeritageGold.copy(alpha = 0.16f),
                                    contentColor = HeritageGold
                                )
                                if (riskRows.size > 1) {
                                    IconButton(
                                        onClick = { riskRows.removeAt(idx) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "ረድፍ ሰርዝ",
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            // Col 2: ሊያጋጥም የሚችል ስጋት / ማነቆ
                            OutlinedTextField(
                                value = rRow.resourceType,
                                onValueChange = { riskRows[idx] = rRow.copy(resourceType = it) },
                                label = { Text("ሊያጋጥም የሚችል ስጋት / ማነቆ") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            // Col 3: የመከላከያ / የመፍትሔ እርምጃ & Col 4: ተጠያቂ አካል
                            OutlinedTextField(
                                value = rRow.source,
                                onValueChange = { riskRows[idx] = rRow.copy(source = it) },
                                label = { Text("የመከላከያ / የመፍትሔ እርምጃ") },
                                minLines = 1,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = rRow.estimatedCostNotes,
                                onValueChange = { riskRows[idx] = rRow.copy(estimatedCostNotes = it) },
                                label = { Text("ተጠያቂ አካል") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Optional Signed Document Photo Attachment (printed in PDF/DOCX exports if attached)
            PortalCard {
                PhotoAttachmentPicker(
                    label = "የተፈረመ የወርሃዊ ድርጊት መምሪያ ቅጽ ሰነድ / ፎቶ አያይዝ (አማራጭ)",
                    base64Image = attachmentBase64,
                    onImagePicked = { attachmentBase64 = it },
                    testTag = "monthly_plan_photo_picker"
                )
            }

            // Save Action Button
            val firstRowTitle = actionRows.firstOrNull { it.activity.isNotBlank() }?.activity.orEmpty()
            val canSave = selectedDeptName.isNotBlank() && (monthlyObjective.isNotBlank() || firstRowTitle.isNotBlank())

            Button(
                onClick = {
                    val primaryTitle = monthlyObjective.trim().ifBlank { firstRowTitle.ifBlank { "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ" } }
                    val built = MonthlyActionPlan(
                        id = existingPlan?.id.orEmpty(),
                        departmentId = selectedDeptId.ifBlank {
                            sortedDepts.firstOrNull { it.amharicName == selectedDeptName }?.id ?: "general"
                        },
                        departmentName = selectedDeptName.trim(),
                        monthAmharic = monthAmharic.trim(),
                        fiscalYear = fiscalYear.trim().ifBlank { settings.fiscalYear },
                        activityTitle = primaryTitle,
                        expectedOutcome = existingPlan?.expectedOutcome.orEmpty(),
                        plannedBudget = effectivePlannedBudget,
                        actualProgressPercent = existingPlan?.actualProgressPercent ?: 0.0,
                        status = existingPlan?.status?.ifBlank { "submitted" } ?: "submitted",
                        attachmentBase64 = attachmentBase64,
                        departmentHeadName = departmentHeadName.trim(),
                        preparedDate = existingPlan?.preparedDate?.ifBlank { todayFormatted } ?: todayFormatted,
                        monthlyObjective = monthlyObjective.trim(),
                        actionItemsTable = serializeMonthlyActionRows(actionRows),
                        requiredResourcesTable = serializeMonthlyResourceRows(riskRows),
                        deptChallenges = existingPlan?.deptChallenges.orEmpty(),
                        deptSolutionsNextSteps = existingPlan?.deptSolutionsNextSteps.orEmpty(),
                        preparedBySignature = preparedByExpert.trim(),
                        auditAlignmentScore = existingPlan?.auditAlignmentScore.orEmpty(),
                        auditFindingsComments = existingPlan?.auditFindingsComments.orEmpty(),
                        auditNextMonthDirection = existingPlan?.auditNextMonthDirection.orEmpty(),
                        reviewedByNameDate = existingPlan?.reviewedByNameDate.orEmpty(),
                        createdBy = existingPlan?.createdBy.orEmpty()
                    )
                    onSave(built)
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_monthly_action_plan_btn")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isEditing) "ማሻሻያውን አስቀምጥ" else "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ አስቀምጥ")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

internal fun buildMonthlyPlanExportSections(plan: MonthlyActionPlan): List<Pair<String, List<String>>> {
    val actionRows = parseMonthlyActionRows(plan.actionItemsTable)
    val riskRows = parseMonthlyResourceRows(plan.requiredResourcesTable)

    val introBanner = listOf(
        "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን",
        "በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ዩኒቨርሲቲ",
        "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ስትራቴጂያዊ ግቦችን ወደ ወርሃዊ የስራ አፈጻጸም መቀየሪያ ሰነድ"
    )

    val sec1 = listOf(
        "የስራ ክፍሉ ስም | ${plan.departmentName.ifBlank { "________________________" }} | ወር እና ዓመተ ምህረት | ${plan.monthAmharic} ${plan.fiscalYear}".trim(),
        "የስራ ክፍሉ ኃላፊ | ${plan.departmentHeadName.ifBlank { "________________________" }} | እቅዱን ያዘጋጀው ባለሙያ | ${plan.preparedBySignature.ifBlank { "________________" }}",
        "የወሩ ዋና ትኩረት / ግብ | ${plan.monthlyObjective.ifBlank { plan.activityTitle.ifBlank { "—" } }} |  | "
    )

    val sec2 = mutableListOf(
        "ተ.ቁ | ዋና ዋና ተግባራት / ዝርዝር ስራ | የስኬት መለኪያ | ኃላፊነት የወሰደው ሰው | የመጀመሪያና ማጠናቀቂያ ቀን | የሚያስፈልግ በጀት / ግብአት | ጥገኝነት / ተባባሪ አካል"
    )
    val paddedActions = if (actionRows.size >= 5) actionRows else actionRows + List(5 - actionRows.size) { MonthlyActionItemRow() }
    paddedActions.forEachIndexed { i, r ->
        sec2.add(
            "${i + 1} | ${r.activity.ifBlank { " " }} | ${r.kpiTarget.ifBlank { " " }} | ${r.responsible.ifBlank { " " }} | ${r.timeframe.ifBlank { " " }} | ${r.budgetBirr.ifBlank { " " }} | ${r.statusRemarks.ifBlank { " " }}"
        )
    }

    val sec3 = mutableListOf(
        "ተ.ቁ | ሊያጋጥም የሚችል ስጋት / ማነቆ | የመከላከያ / የመፍትሔ እርምጃ | ተጠያቂ አካል"
    )
    val paddedRisks = if (riskRows.size >= 2) riskRows else riskRows + List(2 - riskRows.size) { MonthlyResourceRow() }
    paddedRisks.forEachIndexed { i, r ->
        sec3.add(
            "${i + 1} | ${r.resourceType.ifBlank { " " }} | ${r.source.ifBlank { " " }} | ${r.estimatedCostNotes.ifBlank { " " }}"
        )
    }

    return listOf(
        "የሰነድ መግለጫ" to introBanner,
        "፩. አጠቃላይ መረጃ" to sec1,
        "፪. የወርሃዊ የድርጊት መርሃ ግብር ዝርዝር" to sec2,
        "፫. ስጋቶች፣ ማነቆዎች እና የመፍትሔ እርምጃዎች" to sec3
    )
}

private fun buildMonthlyPlanAttachments(plan: MonthlyActionPlan): List<com.example.utils.ExportAttachment> {
    if (plan.attachmentBase64.isBlank()) return emptyList()
    return listOf(
        com.example.utils.ExportAttachment(
            label = "የ${plan.departmentName} — ${plan.monthAmharic} የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ ማስረጃ ፎቶ",
            fileName = "monthly_plan_${plan.monthAmharic}.jpg",
            mimeType = "image/jpeg",
            base64Image = plan.attachmentBase64,
            notes = plan.activityTitle.take(60)
        )
    )
}

fun exportMonthlyActionPlanPdf(
    context: Context,
    plan: MonthlyActionPlan,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = "WKU_Monthly_Action_Plan_${plan.monthAmharic}",
        reportTitle = "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ — ${plan.departmentName} (${plan.monthAmharic})",
        fiscalYear = plan.fiscalYear.ifBlank { settings.fiscalYear },
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildMonthlyPlanExportSections(plan),
        attachments = buildMonthlyPlanAttachments(plan)
    )
}

fun exportMonthlyActionPlanDocx(
    context: Context,
    plan: MonthlyActionPlan,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = "WKU_Monthly_Action_Plan_${plan.monthAmharic}",
        reportTitle = "የወርሃዊ መርሃ ግብር ድርጊት መምሪያ ቅጽ — ${plan.departmentName} (${plan.monthAmharic})",
        fiscalYear = plan.fiscalYear.ifBlank { settings.fiscalYear },
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildMonthlyPlanExportSections(plan),
        attachments = buildMonthlyPlanAttachments(plan)
    )
}

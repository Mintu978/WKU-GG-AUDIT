package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.GibiGubaeDepartment
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.AnnualPlanAnalyzer
import com.example.utils.MediaAndExportUtils
import com.example.utils.ScheduledPlanWorkItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ParsedBudgetFile(
    val fileName: String,
    val totalAmount: Double,
    val intendedAim: String,
    val summaryLines: String,
    val parsedAutomatically: Boolean,
    val extractedPlan: String = "",
    val extractedBudget: String = "",
    val workDescription: String = "",
    val scheduledItems: List<ScheduledPlanWorkItem> = emptyList(),
    val scheduledTasksJson: String = "[]"
)

/**
 * Multi-format file analyzer for department annual Plan & Budget files (CSV, TXT, TSV, JSON, DOCX, or PDF).
 * Separately extracts:
 * 1. Department Work Description (የክፍሉ የሥራ መግለጫ)
 * 2. Annual Plan / Scheduled Activities with Ethiopian calendar months/times (የዓመቱ ተግባርና መርሃግብር)
 * 3. Annual Budget lines & total Birr (የዓመቱ በጀት)
 */
fun parseDepartmentBudgetDocument(context: Context, uri: Uri): ParsedBudgetFile {
    val analyzed = AnnualPlanAnalyzer.analyzeDocumentUri(context, uri)
    return ParsedBudgetFile(
        fileName = analyzed.fileName,
        totalAmount = analyzed.totalBudgetBirr,
        intendedAim = analyzed.workDescription,
        summaryLines = analyzed.extractedBudget.ifBlank { "የተያያዘ ሰነድ: ${analyzed.fileName}" },
        parsedAutomatically = analyzed.parsedAutomatically,
        extractedPlan = analyzed.extractedPlan,
        extractedBudget = analyzed.extractedBudget,
        workDescription = analyzed.workDescription,
        scheduledItems = analyzed.scheduledItems,
        scheduledTasksJson = analyzed.scheduledTasksJson
    )
}

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "department_plan_budget_file"
}

/**
 * Append-Only "የዓመቱ ተግባርና በጀት ሰነድ ማስገቢያ" Card.
 * - Extracts Plan (የዓመቱ ተግባር/ዕቅድ) and Budget (የዓመቱ በጀት) separately.
 * - NEVER overwrites previous documents; every uploaded document is preserved and displayed separately.
 * - Plan is visible to ALL users (and prioritized on the Dashboard Mission/Vision card).
 * - Budget section is hidden from Visitor and Auditor roles.
 * - Uploading is allowed ONLY for Owner and Admin; deleting is Owner-only.
 */
@Composable
fun DepartmentAnnualPlanBudgetDocumentsCard(
    dept: GibiGubaeDepartment,
    fiscalYear: String,
    documents: List<DepartmentAnnualDocument>,
    canManage: Boolean,
    isOwner: Boolean,
    showBudgetSection: Boolean,
    onAddDocument: (DepartmentAnnualDocument) -> Unit,
    onDeleteDocument: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFile by remember { mutableStateOf<ParsedBudgetFile?>(null) }
    var isParsingDocument by remember { mutableStateOf(false) }
    var deletingDoc by remember { mutableStateOf<DepartmentAnnualDocument?>(null) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isParsingDocument = true
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching { parseDepartmentBudgetDocument(context, uri) }
                        .getOrElse {
                            ParsedBudgetFile(
                                fileName = resolveDocumentDisplayName(context, uri),
                                totalAmount = 0.0,
                                intendedAim = "",
                                summaryLines = "",
                                parsedAutomatically = false
                            )
                        }
                }
                isParsingDocument = false
                pendingFile = parsed
            }
        }
    }

    PortalCard(accentColor = AuditSapphire) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = "የዓመቱ ተግባርና በጀት ሰነድ ማስገቢያ",
                    tint = AuditSapphire,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "የዓመቱ ተግባርና በጀት ሰነድ ማስገቢያ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire
                    )
                    Text(
                        text = "ዕቅድ እና በጀት ተለይተው ይወጣሉ • የቀድሞ ሰነዶች ሳይጠፉ በተናጠል ይቀመጣሉ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(
                text = "${documents.size} ሰነድ",
                containerColor = AuditSapphire.copy(alpha = 0.16f),
                contentColor = AuditSapphire
            )
        }

        if (canManage) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { documentLauncher.launch(arrayOf("*/*")) },
                    enabled = !isParsingDocument,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("upload_annual_plan_budget_doc_${dept.id}")
                ) {
                    if (isParsingDocument) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ሰነድ እየተነበበ ነው...")
                    } else {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("አዲስ ሰነድ ጫን (ዕቅድና በጀት)")
                    }
                }
                OutlinedButton(
                    onClick = {
                        pendingFile = ParsedBudgetFile(
                            fileName = "${dept.code}_${fiscalYear}_ሰነድ",
                            totalAmount = 0.0,
                            intendedAim = "",
                            summaryLines = "",
                            parsedAutomatically = false
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("manual_annual_plan_budget_doc_${dept.id}")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "በእጅ መዝግብ", modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (documents.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "ለ${dept.amharicName} የዓመቱ ተግባርና በጀት ሰነድ ገና አልገባም። ሰነድ ሲጫን ዕቅዱና በጀቱ ተለይተው በተናጠል ይታያሉ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                documents.forEachIndexed { idx, doc ->
                    var docSubTab by remember(doc.id) { mutableIntStateOf(0) }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "#${idx + 1} • ${doc.documentTitle.ifBlank { doc.fileName }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${doc.fiscalYear} • ፋይል: ${doc.fileName.ifBlank { "—" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canManage || isOwner) {
                                    IconButton(
                                        onClick = { deletingDoc = doc },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_annual_doc_${doc.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "ሰነድ ሰርዝ",
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            if (showBudgetSection) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = docSubTab == 0,
                                        onClick = { docSubTab = 0 },
                                        label = { Text("የዓመቱ ዕቅድ / ተግባር") }
                                    )
                                    FilterChip(
                                        selected = docSubTab == 1,
                                        onClick = { docSubTab = 1 },
                                        label = {
                                            Text(
                                                "በጀት (${MediaAndExportUtils.formatBirr(doc.allocatedBudgetBirr)})"
                                            )
                                        }
                                    )
                                }
                            }

                            if (docSubTab == 0 || !showBudgetSection) {
                                Surface(
                                    color = ComplianceEmerald.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "የተለየ የዓመቱ ተግባር / ዕቅድ",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ComplianceEmerald
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val cleanWorkDesc = remember(doc.workDescription) {
                                            AnnualPlanAnalyzer.sanitizeDisplayText(doc.workDescription)
                                        }
                                        val cleanPlanText = remember(doc.extractedPlan) {
                                            AnnualPlanAnalyzer.sanitizeDisplayText(doc.extractedPlan)
                                        }
                                        if (cleanWorkDesc.isNotBlank()) {
                                            Text(
                                                text = "የክፍሉ የሥራ መግለጫ፡ $cleanWorkDesc",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                        Text(
                                            text = cleanPlanText.ifBlank {
                                                if (doc.extractedPlan.isNotBlank()) {
                                                    "የዚህ PDF ሰነድ ጽሑፍ በራስ-ሰር ሊነበብ አልቻለም፤ እባክዎ ሰርዘው እንደገና ይጫኑ ወይም የዕቅዱን ዝርዝር በእጅ ያስገቡ።"
                                                } else {
                                                    "የዕቅድ ዝርዝር አልተጻፈም።"
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        val scheduled = remember(doc.scheduledTasksJson, doc.extractedPlan) {
                                            AnnualPlanAnalyzer.resolveDocumentScheduledItems(doc)
                                        }
                                        if (scheduled.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "የተለዩ የሥራ መርሃግብሮች (${scheduled.size}):",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = AuditSapphire
                                            )
                                            scheduled.take(4).forEach { sItem ->
                                                Text(
                                                    text = "• [${sItem.scheduledTimeLabel}] ${sItem.taskTitle}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    color = HeritageGold.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "የተለየ የዓመቱ በጀት",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = HeritageGold
                                            )
                                            Text(
                                                text = MediaAndExportUtils.formatBirr(doc.allocatedBudgetBirr),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = HeritageGold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = doc.extractedBudget.ifBlank { "የበጀት ዝርዝር አልተጻፈም።" },
                                            style = MaterialTheme.typography.bodySmall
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

    pendingFile?.let { parsed ->
        var docTitle by remember(parsed) {
            mutableStateOf("${dept.amharicName} — $fiscalYear የዓመቱ ተግባርና በጀት")
        }
        var workDescText by remember(parsed) {
            mutableStateOf(parsed.workDescription.ifBlank { parsed.intendedAim })
        }
        var planText by remember(parsed) {
            mutableStateOf(parsed.extractedPlan.ifBlank { parsed.intendedAim })
        }
        var budgetBreakdownText by remember(parsed) {
            mutableStateOf(parsed.extractedBudget.ifBlank { parsed.summaryLines })
        }
        var budgetAmountText by remember(parsed) {
            mutableStateOf(if (parsed.totalAmount > 0.0) parsed.totalAmount.toString() else "0")
        }

        var liveScheduledItems by remember(parsed) { mutableStateOf(parsed.scheduledItems) }
        var liveWorkDescription by remember(parsed) { mutableStateOf(parsed.workDescription) }
        var liveScheduleJson by remember(parsed) { mutableStateOf(parsed.scheduledTasksJson) }

        LaunchedEffect(parsed.fileName, planText) {
            delay(250L)
            val analyzed = withContext(Dispatchers.Default) {
                runCatching { AnnualPlanAnalyzer.analyzeRawText(parsed.fileName, planText) }.getOrNull()
            }
            if (analyzed != null) {
                liveScheduledItems = analyzed.scheduledItems.ifEmpty { parsed.scheduledItems }
                liveWorkDescription = analyzed.workDescription.ifBlank { parsed.workDescription }
                liveScheduleJson = analyzed.scheduledTasksJson.takeIf { it != "[]" } ?: parsed.scheduledTasksJson
            }
        }
        val detectedScheduleCount = liveScheduledItems.size

        AlertDialog(
            onDismissRequest = { pendingFile = null },
            title = { Text("የዓመቱ ተግባርና በጀት ሰነድ አስገባ") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = if (parsed.parsedAutomatically) {
                            "ፋይል: ${parsed.fileName}\nሰነዱ በራስ-ሰር ተተንትኗል (${detectedScheduleCount} የጊዜ ሰሌዳ ያላቸው ተግባራት ተገኝተዋል)። የክፍሉ የሥራ መግለጫና የዳሽቦርድ መርሃግብር ወዲያውኑ ይዘምናል።"
                        } else {
                            "ፋይል: ${parsed.fileName}\nከፋይሉ ውስጥ ጽሑፍ ማውጣት ካልተቻለ ከታች ያለውን የዕቅድ/መግለጫ ሳጥን በመሙላት ወይም ጽሑፍ በመገልበጥ ያስቀምጡ።"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (parsed.parsedAutomatically) ComplianceEmerald else HeritageGold
                    )
                    OutlinedTextField(
                        value = docTitle,
                        onValueChange = { docTitle = it },
                        label = { Text("የሰነዱ ርዕስ *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = workDescText,
                        onValueChange = { workDescText = it },
                        label = { Text("የክፍሉ የሥራ መግለጫ (በክፍላት ገጽ ይዘምናል)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("annual_doc_work_description_input")
                    )
                    OutlinedTextField(
                        value = planText,
                        onValueChange = { planText = it },
                        label = { Text("የተለየ የዓመቱ ዕቅድ / ተግባር (ለምሳሌ፡ መስከረም - ...) *") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("annual_doc_plan_input")
                    )
                    if (detectedScheduleCount > 0) {
                        Surface(
                            color = AuditSapphire.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = "በዕቅዱ ውስጥ የተገኙ የጊዜ ሰሌዳዎች ($detectedScheduleCount):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AuditSapphire
                                )
                                liveScheduledItems.take(4).forEach { item ->
                                    Text(
                                        text = "• [${item.scheduledTimeLabel}] ${item.taskTitle}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = budgetAmountText,
                        onValueChange = { budgetAmountText = it },
                        label = { Text("የተመደበ ጠቅላላ በጀት (ብር)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = budgetBreakdownText,
                        onValueChange = { budgetBreakdownText = it },
                        label = { Text("የተለየ የበጀት ዝርዝር") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalPlan = planText.trim()
                        val finalWorkDesc = workDescText.trim()
                            .ifBlank { liveWorkDescription }
                            .ifBlank { parsed.workDescription }
                        val finalScheduleJson = liveScheduleJson
                            .takeIf { it.isNotBlank() && it != "[]" }
                            ?: parsed.scheduledTasksJson
                        onAddDocument(
                            DepartmentAnnualDocument(
                                departmentId = dept.id,
                                departmentName = dept.amharicName,
                                fiscalYear = fiscalYear,
                                documentTitle = docTitle.trim(),
                                fileName = parsed.fileName,
                                extractedPlan = finalPlan,
                                extractedBudget = budgetBreakdownText.trim(),
                                workDescription = finalWorkDesc,
                                scheduledTasksJson = finalScheduleJson,
                                allocatedBudgetBirr = budgetAmountText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                            )
                        )
                        pendingFile = null
                    },
                    enabled = docTitle.isNotBlank() && (planText.isNotBlank() || workDescText.isNotBlank() || budgetBreakdownText.isNotBlank()),
                    modifier = Modifier.testTag("confirm_save_annual_plan_budget_doc_btn")
                ) { Text("ተንትን እና አስቀምጥ") }
            },
            dismissButton = {
                TextButton(onClick = { pendingFile = null }) { Text("ይቅር") }
            }
        )
    }

    deletingDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDoc = null },
            title = { Text("ሰነዱ ይሰረዝ?") },
            text = { Text("«${target.documentTitle.ifBlank { target.fileName }}» በቋሚነት ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDocument(target.id)
                        deletingDoc = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingDoc = null }) { Text("ይቅር") }
            }
        )
    }
}

/**
 * Legacy single-slot Department Budget Summary Card (kept for budget baseline seating).
 */
@Composable
fun DepartmentBudgetFilePlaceholderCard(
    dept: GibiGubaeDepartment,
    canManage: Boolean,
    onSaveBudgetFromFile: (allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFile by remember { mutableStateOf<ParsedBudgetFile?>(null) }
    var isParsingBudgetFile by remember { mutableStateOf(false) }
    var showDeleteBudgetFileConfirm by remember { mutableStateOf(false) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isParsingBudgetFile = true
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching { parseDepartmentBudgetDocument(context, uri) }
                        .getOrElse {
                            ParsedBudgetFile(
                                fileName = resolveDocumentDisplayName(context, uri),
                                totalAmount = 0.0,
                                intendedAim = "",
                                summaryLines = "",
                                parsedAutomatically = false
                            )
                        }
                }
                isParsingBudgetFile = false
                pendingFile = parsed
            }
        }
    }

    val hasFile = dept.budgetFileName.isNotBlank()

    PortalCard(accentColor = if (hasFile) ComplianceEmerald else HeritageGold) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (hasFile) Icons.Filled.Description else Icons.Filled.UploadFile,
                    contentDescription = "የበጀት ሰነድ",
                    tint = if (hasFile) ComplianceEmerald else HeritageGold,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "የክፍሉ የጸደቀ በጀት መደብ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasFile) ComplianceEmerald else HeritageGold
                    )
                    Text(
                        text = if (hasFile) "ሰነድ: ${dept.budgetFileName}" else "የክፍሉን ዓመታዊ በጀት መጠን መድብ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = MediaAndExportUtils.formatBirr(dept.allocatedBudget),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ComplianceEmerald
            )
        }

        if (hasFile && (dept.budgetIntendedAim.isNotBlank() || dept.budgetFileSummary.isNotBlank())) {
            Spacer(modifier = Modifier.height(8.dp))
            if (dept.budgetIntendedAim.isNotBlank()) {
                Text(
                    text = "የታለመለት ዓላማ: ${dept.budgetIntendedAim}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (dept.budgetFileSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dept.budgetFileSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (canManage) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { documentLauncher.launch(arrayOf("*/*")) },
                    enabled = !isParsingBudgetFile,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("upload_dept_budget_file_${dept.id}")
                ) {
                    if (isParsingBudgetFile) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ሰነድ እየተነበበ ነው...")
                    } else {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("የበጀት መደብ ከፋይል አዘምን")
                    }
                }
                if (hasFile) {
                    OutlinedButton(
                        onClick = {
                            pendingFile = ParsedBudgetFile(
                                fileName = dept.budgetFileName,
                                totalAmount = dept.allocatedBudget,
                                intendedAim = dept.budgetIntendedAim,
                                summaryLines = dept.budgetFileSummary,
                                parsedAutomatically = true
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("edit_dept_budget_file_${dept.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "አስተካክል", modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { showDeleteBudgetFileConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("delete_dept_budget_file_${dept.id}")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "የተጫነውን ፋይል ሰርዝ", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showDeleteBudgetFileConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteBudgetFileConfirm = false },
            title = { Text("የተጫነው ፋይል ይሰረዝ?") },
            text = { Text("«${dept.budgetFileName}» የተሰኘው የተጫነ የበጀት ሰነድ ከክፍሉ ይወገዳል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBudgetFromFile(dept.allocatedBudget, "", "", "")
                        showDeleteBudgetFileConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("ፋይሉን ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteBudgetFileConfirm = false }) { Text("ይቅር") }
            }
        )
    }

    pendingFile?.let { parsed ->
        var budgetText by remember(parsed) {
            mutableStateOf(
                if (parsed.totalAmount > 0.0) parsed.totalAmount.toString()
                else if (dept.allocatedBudget > 0.0) dept.allocatedBudget.toString()
                else ""
            )
        }
        var aimText by remember(parsed) {
            mutableStateOf(parsed.intendedAim.ifBlank { dept.budgetIntendedAim })
        }
        var summaryText by remember(parsed) {
            mutableStateOf(parsed.summaryLines)
        }

        AlertDialog(
            onDismissRequest = { pendingFile = null },
            title = { Text("የበጀት ሰነድ ማረጋገጫ") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = it },
                        label = { Text("የዚህ ዓመት የሚመደብ በጀት (ብር) *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_file_budget_amount_input")
                    )
                    OutlinedTextField(
                        value = aimText,
                        onValueChange = { aimText = it },
                        label = { Text("የታለመለት ዓላማ *") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_file_budget_aim_input")
                    )
                    OutlinedTextField(
                        value = summaryText,
                        onValueChange = { summaryText = it },
                        label = { Text("ከሰነዱ የተገኘ ዝርዝር") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalAmount = budgetText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                        onSaveBudgetFromFile(
                            finalAmount,
                            parsed.fileName,
                            aimText.trim(),
                            summaryText.trim()
                        )
                        pendingFile = null
                    },
                    enabled = (budgetText.replace(",", "").trim().toDoubleOrNull() ?: -1.0) >= 0.0 && aimText.isNotBlank(),
                    modifier = Modifier.testTag("confirm_seat_budget_from_file_btn")
                ) { Text("በጀቱን መድብ") }
            },
            dismissButton = {
                TextButton(onClick = { pendingFile = null }) { Text("ይቅር") }
            }
        )
    }
}

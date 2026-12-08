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
import com.example.utils.MediaAndExportUtils
import org.json.JSONArray
import org.json.JSONObject

data class ParsedBudgetFile(
    val fileName: String,
    val totalAmount: Double,
    val intendedAim: String,
    val summaryLines: String,
    val parsedAutomatically: Boolean,
    val extractedPlan: String = "",
    val extractedBudget: String = ""
)

/**
 * Zero-permission file parser for department annual Plan & Budget files (CSV, TXT, TSV, JSON, or binary PDF/Office).
 * Separately extracts:
 * 1. Annual Plan / Activities (የዓመቱ ተግባርና ዕቅድ)
 * 2. Annual Budget lines & total Birr (የዓመቱ በጀት)
 */
fun parseDepartmentBudgetDocument(context: Context, uri: Uri): ParsedBudgetFile {
    val fileName = resolveDocumentDisplayName(context, uri)
    val lowerName = fileName.lowercase()
    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
    val isTextLike = mime.startsWith("text/") ||
        mime.contains("csv") ||
        mime.contains("json") ||
        lowerName.endsWith(".csv") ||
        lowerName.endsWith(".txt") ||
        lowerName.endsWith(".tsv") ||
        lowerName.endsWith(".json")

    if (!isTextLike) {
        return ParsedBudgetFile(
            fileName = fileName,
            totalAmount = 0.0,
            intendedAim = "",
            summaryLines = "የተያያዘ ሰነድ: $fileName",
            parsedAutomatically = false,
            extractedPlan = "",
            extractedBudget = ""
        )
    }

    val rawText = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    }.getOrDefault("")

    if (rawText.isBlank()) {
        return ParsedBudgetFile(
            fileName = fileName,
            totalAmount = 0.0,
            intendedAim = "",
            summaryLines = "የተያያዘ ሰነድ: $fileName",
            parsedAutomatically = false,
            extractedPlan = "",
            extractedBudget = ""
        )
    }

    // Try JSON format first
    if (lowerName.endsWith(".json") || rawText.trimStart().startsWith("{") || rawText.trimStart().startsWith("[")) {
        val jsonParsed = parseBudgetJson(fileName, rawText)
        if (jsonParsed != null) return jsonParsed
    }

    // Parse CSV / TSV / TXT lines: separate Plan/Activity lines from Budget lines
    val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
    val planLines = mutableListOf<String>()
    val budgetLines = mutableListOf<String>()
    val aims = mutableListOf<String>()
    var runningTotal = 0.0
    val numberRegex = Regex("""(?<!\d)(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)(?!\d)""")

    lines.forEach { line ->
        val cols = when {
            ',' in line -> line.split(',').map { it.trim().trim('"') }
            '\t' in line -> line.split('\t').map { it.trim().trim('"') }
            ':' in line -> line.split(':').map { it.trim() }
            else -> listOf(line)
        }
        val amountsOnLine = cols.mapNotNull { col ->
            val cleaned = col.replace(",", "").replace("ETB", "", ignoreCase = true)
                .replace("ብር", "").trim()
            cleaned.toDoubleOrNull()?.takeIf { it > 0.0 }
        }.ifEmpty {
            numberRegex.findAll(line)
                .mapNotNull { it.value.replace(",", "").toDoubleOrNull() }
                .filter { it >= 10.0 }
                .toList()
        }

        val amount = amountsOnLine.lastOrNull()
        val label = cols.firstOrNull { col ->
            val cleaned = col.replace(",", "").trim()
            cleaned.isNotBlank() && cleaned.toDoubleOrNull() == null
        }.orEmpty()

        val isHeader = label.equals("item", ignoreCase = true) ||
            label.equals("amount", ignoreCase = true) ||
            label.equals("budget", ignoreCase = true)

        if (amount != null && amount > 0.0) {
            runningTotal += amount
            if (label.isNotBlank() && !isHeader) {
                aims.add(label)
                planLines.add("• $label")
                budgetLines.add("• $label: ${MediaAndExportUtils.formatBirr(amount)}")
            } else {
                budgetLines.add("• ${MediaAndExportUtils.formatBirr(amount)}")
            }
        } else if (label.isNotBlank() && !isHeader) {
            planLines.add("• $line")
            if (aims.size < 5) aims.add(label)
        }
    }

    val extractedPlanText = planLines.distinct().take(30).joinToString("\n").ifBlank { rawText.take(600) }
    val extractedBudgetText = budgetLines.take(30).joinToString("\n")

    return ParsedBudgetFile(
        fileName = fileName,
        totalAmount = runningTotal,
        intendedAim = aims.distinct().take(6).joinToString("፣ "),
        summaryLines = extractedBudgetText.ifBlank { rawText.take(600) },
        parsedAutomatically = runningTotal > 0.0 || planLines.isNotEmpty(),
        extractedPlan = extractedPlanText,
        extractedBudget = extractedBudgetText
    )
}

private fun parseBudgetJson(fileName: String, rawText: String): ParsedBudgetFile? {
    return runCatching {
        val trimmed = rawText.trim()
        val aims = mutableListOf<String>()
        val planLines = mutableListOf<String>()
        val budgetLines = mutableListOf<String>()
        var total = 0.0

        fun extractArray(arr: JSONArray) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val aim = obj.optString("aim")
                    .ifBlank { obj.optString("purpose") }
                    .ifBlank { obj.optString("plan") }
                    .ifBlank { obj.optString("activity") }
                    .ifBlank { obj.optString("title") }
                    .ifBlank { obj.optString("item") }
                    .ifBlank { obj.optString("name") }
                val amt = listOf("amount", "budget", "allocatedBudget", "cost", "total")
                    .firstNotNullOfOrNull { key ->
                        if (obj.has(key)) obj.optDouble(key, -1.0).takeIf { it > 0.0 } else null
                    } ?: 0.0
                if (aim.isNotBlank()) {
                    aims.add(aim)
                    planLines.add("• $aim")
                }
                if (amt > 0.0) {
                    total += amt
                    if (aim.isNotBlank()) {
                        budgetLines.add("• $aim: ${MediaAndExportUtils.formatBirr(amt)}")
                    } else {
                        budgetLines.add("• ${MediaAndExportUtils.formatBirr(amt)}")
                    }
                }
            }
        }

        if (trimmed.startsWith("[")) {
            extractArray(JSONArray(trimmed))
        } else {
            val root = JSONObject(trimmed)
            val directPlan = root.optString("plan").ifBlank { root.optString("activities") }
            if (directPlan.isNotBlank()) planLines.add(directPlan)
            val directAim = root.optString("intendedAim")
                .ifBlank { root.optString("aim") }
                .ifBlank { root.optString("purpose") }
            if (directAim.isNotBlank()) {
                aims.add(directAim)
                if (directPlan.isBlank()) planLines.add("• $directAim")
            }
            val arr = root.optJSONArray("items") ?: root.optJSONArray("lines") ?: root.optJSONArray("budgetItems")
            if (arr != null) extractArray(arr)
            if (total <= 0.0) {
                total = listOf("allocatedBudget", "totalBudget", "budget", "amount", "total")
                    .firstNotNullOfOrNull { k ->
                        if (root.has(k)) root.optDouble(k, -1.0).takeIf { it > 0.0 } else null
                    } ?: 0.0
            }
        }

        ParsedBudgetFile(
            fileName = fileName,
            totalAmount = total,
            intendedAim = aims.distinct().joinToString("፣ "),
            summaryLines = budgetLines.joinToString("\n").ifBlank { "የተያያዘ ሰነድ: $fileName" },
            parsedAutomatically = total > 0.0 || planLines.isNotEmpty(),
            extractedPlan = planLines.distinct().joinToString("\n"),
            extractedBudget = budgetLines.joinToString("\n")
        )
    }.getOrNull()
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
    var pendingFile by remember { mutableStateOf<ParsedBudgetFile?>(null) }
    var deletingDoc by remember { mutableStateOf<DepartmentAnnualDocument?>(null) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingFile = parseDepartmentBudgetDocument(context, uri)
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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("upload_annual_plan_budget_doc_${dept.id}")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("አዲስ ሰነድ ጫን (ዕቅድና በጀት)")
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
                                if (isOwner) {
                                    IconButton(
                                        onClick = { deletingDoc = doc },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("delete_annual_doc_${doc.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "ሰነድ ሰርዝ",
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(18.dp)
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
                                        Text(
                                            text = doc.extractedPlan.ifBlank { "የዕቅድ ዝርዝር አልተጻፈም።" },
                                            style = MaterialTheme.typography.bodySmall
                                        )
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
        var planText by remember(parsed) {
            mutableStateOf(parsed.extractedPlan.ifBlank { parsed.intendedAim })
        }
        var budgetBreakdownText by remember(parsed) {
            mutableStateOf(parsed.extractedBudget.ifBlank { parsed.summaryLines })
        }
        var budgetAmountText by remember(parsed) {
            mutableStateOf(if (parsed.totalAmount > 0.0) parsed.totalAmount.toString() else "0")
        }

        AlertDialog(
            onDismissRequest = { pendingFile = null },
            title = { Text("የዓመቱ ተግባርና በጀት ሰነድ አስገባ") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "ፋይል: ${parsed.fileName}\nይህ ሰነድ የቀድሞውን ሰነድ ሳይቀይር በተናጠል ይቀመጣል። ዕቅዱ በዳሽቦርድ ለሁሉም ይታያል።",
                        style = MaterialTheme.typography.labelSmall,
                        color = ComplianceEmerald
                    )
                    OutlinedTextField(
                        value = docTitle,
                        onValueChange = { docTitle = it },
                        label = { Text("የሰነዱ ርዕስ *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = planText,
                        onValueChange = { planText = it },
                        label = { Text("የተለየ የዓመቱ ዕቅድ / ተግባር *") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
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
                        onAddDocument(
                            DepartmentAnnualDocument(
                                departmentId = dept.id,
                                departmentName = dept.amharicName,
                                fiscalYear = fiscalYear,
                                documentTitle = docTitle.trim(),
                                fileName = parsed.fileName,
                                extractedPlan = planText.trim(),
                                extractedBudget = budgetBreakdownText.trim(),
                                allocatedBudgetBirr = budgetAmountText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                            )
                        )
                        pendingFile = null
                    },
                    enabled = docTitle.isNotBlank() && (planText.isNotBlank() || budgetBreakdownText.isNotBlank()),
                    modifier = Modifier.testTag("confirm_save_annual_plan_budget_doc_btn")
                ) { Text("በተናጠል አስቀምጥ") }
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
    var pendingFile by remember { mutableStateOf<ParsedBudgetFile?>(null) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingFile = parseDepartmentBudgetDocument(context, uri)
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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("upload_dept_budget_file_${dept.id}")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("የበጀት መደብ ከፋይል አዘምን")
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
                }
            }
        }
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

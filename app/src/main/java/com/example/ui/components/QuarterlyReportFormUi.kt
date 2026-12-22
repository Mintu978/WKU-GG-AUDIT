package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.OfficialAuditAnnualPlan2019
import com.example.data.quarterly.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.AnnualPlanAnalyzer
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PendingPlanImportPreview(
    val sourceLabel: String,
    val fileName: String,
    val rows: List<QuarterlyFormActivityRow>,
    val warnings: List<String>
)

/**
 * Exact EOTC MK Quarterly Report Form matching the user's 8-page PDF template strictly.
 * Includes the Audit Dept Annual Plan file upload placeholder, confirmation preview
 * before applying extracted data, full ሀ (80%) & ለ (20%) tables, 4 narrative tables,
 * and zero #DIV/0! errors.
 */
@Composable
fun OfficialQuarterlyReportFormPanel(
    quarter: AuditQuarter,
    fiscalYear: String,
    onFormChanged: (QuarterlyReportFormData) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var form by remember(quarter.code) {
        mutableStateOf(
            QuarterlyReportFormData(
                quarterCode = quarter.code,
                fiscalYear = fiscalYear.ifBlank { OfficialAuditAnnualPlan2019.FISCAL_YEAR }
            )
        )
    }
    var statusMessage by remember { mutableStateOf("") }
    var isParsingFile by remember { mutableStateOf(false) }
    var parseErrorMessage by remember { mutableStateOf("") }
    var pendingPreview by remember { mutableStateOf<PendingPlanImportPreview?>(null) }
    var editingRowState by remember { mutableStateOf<Pair<Boolean, QuarterlyFormActivityRow>?>(null) } // isMain to row

    // Load persisted quarter report off the main thread
    LaunchedEffect(quarter.code) {
        val loaded = withContext(Dispatchers.IO) {
            QuarterlyReportFormStore.loadAll(context)[quarter.code]
        }
        if (loaded != null) {
            form = loaded
            onFormChanged(loaded)
        } else {
            val fresh = QuarterlyReportFormData(
                quarterCode = quarter.code,
                fiscalYear = fiscalYear.ifBlank { OfficialAuditAnnualPlan2019.FISCAL_YEAR }
            )
            form = fresh
            onFormChanged(fresh)
        }
    }

    fun persist(updated: QuarterlyReportFormData, msg: String = "") {
        form = updated
        onFormChanged(updated)
        if (msg.isNotBlank()) statusMessage = msg
        scope.launch(Dispatchers.IO) {
            QuarterlyReportFormStore.save(context, updated)
        }
    }

    val planFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        parseErrorMessage = ""
        statusMessage = ""
        isParsingFile = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val analyzed = AnnualPlanAnalyzer.analyzeDocumentUri(context, uri)
                    if (analyzed.rawText.isBlank()) {
                        Triple(
                            analyzed.fileName,
                            emptyList<QuarterlyFormActivityRow>(),
                            listOf("ከተመረጠው ፋይል (${analyzed.fileName}) ጽሑፍ ማንበብ አልተቻለም። እባክዎ የጽሑፍ PDF፣ DOCX ወይም CSV ይምረጡ።")
                        )
                    } else {
                        val (rows, warns, _) = buildRowsFromUploadedPlanText(
                            fileName = analyzed.fileName,
                            rawText = analyzed.rawText,
                            quarterCode = quarter.code
                        )
                        Triple(analyzed.fileName, rows, warns)
                    }
                }
            }
            isParsingFile = false
            result.onSuccess { (fileName, rows, warns) ->
                if (rows.isEmpty()) {
                    parseErrorMessage = warns.firstOrNull()
                        ?: "በፋይሉ ውስጥ ለ${quarter.amharicTitle} የሚመጥኑ ተግባራት አልተገኙም።"
                } else {
                    pendingPreview = PendingPlanImportPreview(
                        sourceLabel = "የተጫነ ፋይል ($fileName)",
                        fileName = fileName,
                        rows = rows,
                        warnings = warns
                    )
                }
            }.onFailure {
                parseErrorMessage = "የፋይሉን መረጃ በማንበብ ላይ ስህተት ተፈጥሯል። እባክዎ ሌላ የጽሑፍ PDF፣ DOCX ወይም CSV ይሞክሩ።"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Official PDF Header Card
        PortalCard(accentColor = ComplianceEmerald) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = QuarterlyReportFormData.INVOCATION,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ComplianceEmerald,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = QuarterlyReportFormData.ORG_LINE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "የ${form.centerLabel} የ${form.mainDepartment} ዋና ክፍል የ${form.fiscalYear} ${quarter.amharicTitle} ሪፖርት",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedTextField(
                    value = form.centerLabel,
                    onValueChange = { persist(form.copy(centerLabel = it)) },
                    label = { Text("ማእከል / ወረዳ ማእከል / ግቢ ጉባኤ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.mainDepartment,
                    onValueChange = { persist(form.copy(mainDepartment = it)) },
                    label = { Text("ዋና ክፍል") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.alama,
                    onValueChange = { persist(form.copy(alama = it)) },
                    label = { Text("ዓላማ፡") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("q_report_alama_input")
                )
                OutlinedTextField(
                    value = form.gib,
                    onValueChange = { persist(form.copy(gib = it)) },
                    label = { Text("ግብ፡") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("q_report_gib_input")
                )
            }
        }

        // 2. Audit Department Annual Plan Upload Placeholder (strictly inside 3.4)
        PortalCard(accentColor = AuditSapphire) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "የኦዲት ክፍል ዓመታዊ ዕቅድ ፋይል ማስገቢያ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "የኦዲት ክፍሉን ዓመታዊ ዕቅድ (PDF/DOCX/CSV) እዚህ ያስገቡ ወይም ከይፋዊው የ2019 ዓ.ም ዕቅድ የ${quarter.amharicTitle} ተግባራትን በቀጥታ ያምጡ። ከመሞላቱ በፊት የማረጋገጫ ቅድመ እይታ ይታያል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (form.attachedPlanSourceLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ComplianceEmerald.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = ComplianceEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = "ምንጭ፡ ${form.attachedPlanSourceLabel} (${form.mainRows.size} ተግባራት)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ComplianceEmerald
                            )
                        }
                    }
                }

                form.attachedPlanWarnings.forEach { warn ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HeritageGold.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            planFileLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/csv",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        enabled = !isParsingFile,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("upload_audit_annual_plan_btn")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isParsingFile) "በማንበብ ላይ…" else "ፋይል ምረጥ")
                    }
                    Button(
                        onClick = {
                            val officialRows = buildRowsFromOfficial2019Plan(quarter.code)
                            pendingPreview = PendingPlanImportPreview(
                                sourceLabel = "ይፋዊ የ2019 ዓ.ም የኦዲት ክፍል ዕቅድ",
                                fileName = OfficialAuditAnnualPlan2019.TITLE,
                                rows = officialRows,
                                warnings = emptyList()
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fetch_official_2019_plan_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከ2019 ዕቅድ አምጣ")
                    }
                }

                if (parseErrorMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AlertCrimson.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = parseErrorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // 3. Section ሀ) ዋና ተግባራት - 80% ክብደት
        QuarterlyActivityTableCard(
            title = "ሀ) ዋና ተግባራት - 80% ክብደት",
            quarterCode = quarter.code,
            rows = form.mainRows,
            onEditRow = { row -> editingRowState = true to row },
            onAddRow = {
                val nextIndex = form.mainRows.size + 1
                editingRowState = true to QuarterlyFormActivityRow(
                    id = "main_manual_${System.currentTimeMillis()}",
                    code = "$nextIndex"
                )
            }
        )

        // 4. Section ለ) ሌሎች ተግባራት - 20% ክብደት
        QuarterlyActivityTableCard(
            title = "ለ) ሌሎች ተግባራት - 20% ክብደት",
            quarterCode = quarter.code,
            rows = form.otherRows,
            onEditRow = { row -> editingRowState = false to row },
            onAddRow = {
                val nextIndex = form.otherRows.size + 1
                editingRowState = false to QuarterlyFormActivityRow(
                    id = "other_manual_${System.currentTimeMillis()}",
                    code = "$nextIndex"
                )
            }
        )

        // 5. Four Exact Narrative Sections (Page 2 / Page 5–6 of PDF)
        QuarterlyNarrativeListCard(
            title = "ሀ) ዕቅድ ውጭ የተሠሩ ሥራዎች",
            values = form.unplannedWorks,
            onChange = { idx, text ->
                val updated = form.unplannedWorks.toMutableList().apply { this[idx] = text }
                persist(form.copy(unplannedWorks = updated))
            }
        )
        QuarterlyNarrativeListCard(
            title = "ለ) ያጋጠሙ ችግሮች",
            values = form.challenges,
            onChange = { idx, text ->
                val updated = form.challenges.toMutableList().apply { this[idx] = text }
                persist(form.copy(challenges = updated))
            }
        )
        QuarterlyNarrativeListCard(
            title = "ሐ) የተወሰዱ መፍትሔዎች",
            values = form.solutionsTaken,
            onChange = { idx, text ->
                val updated = form.solutionsTaken.toMutableList().apply { this[idx] = text }
                persist(form.copy(solutionsTaken = updated))
            }
        )
        QuarterlyNarrativeListCard(
            title = "መ) ትኩረት የሚሹ ጉዳዮች",
            values = form.attentionIssues,
            onChange = { idx, text ->
                val updated = form.attentionIssues.toMutableList().apply { this[idx] = text }
                persist(form.copy(attentionIssues = updated))
            }
        )

        // 6. Export Strict PDF Form
        PortalCard(accentColor = ComplianceEmerald) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = ComplianceEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = {
                        val res = MediaAndExportUtils.exportTextSectionsAsPdf(
                            context = context,
                            fileName = "WKU_Audit_Official_${quarter.code}_${form.fiscalYear}.pdf",
                            reportTitle = "የ${form.mainDepartment} ${quarter.amharicTitle} ሪፖርት (${form.fiscalYear})",
                            fiscalYear = form.fiscalYear,
                            leaderTitle = form.mainDepartment,
                            leaderName = form.centerLabel,
                            sections = buildQuarterlyFormPdfSections(form)
                        )
                        statusMessage = if (res.isSuccess) {
                            "የሩብ ዓመት ሪፖርት PDF በተሳካ ሁኔታ ተዘጋጅቷል።"
                        } else {
                            "PDF በማዘጋጀት ላይ ስህተት ተፈጥሯል።"
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_quarterly_form_pdf_btn")
                ) {
                    Text("የሩብ ዓመት ሪፖርት ቅጽ በPDF አውጣ")
                }
            }
        }
    }

    // Verification Preview Dialog BEFORE applying extracted/fetched rows
    pendingPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { pendingPreview = null },
            title = {
                Text(
                    text = "የማረጋገጫ ቅድመ እይታ (${preview.rows.size} ተግባራት)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    Text(
                        text = "ምንጭ፡ ${preview.sourceLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    preview.warnings.forEach { w ->
                        Text(
                            text = w,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson
                        )
                    }
                    HorizontalDivider()
                    val scrollState = rememberScrollState()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScrollIfNeeded(scrollState)
                    ) {
                        preview.rows.take(15).forEach { r ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (r.hasMissingCoreFields()) HeritageGold.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${r.code.ifBlank { "—" }} • ${r.majorActivity.ifBlank { "—" }} | መለኪያ፡ ${r.unit.ifBlank { "—" }} | የሩብ ዕቅድ፡ ${r.thisQuarterPlan.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                        if (preview.rows.size > 15) {
                            Text(
                                text = "እና ሌሎች ${preview.rows.size - 15} ተግባራት...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        persist(
                            form.copy(
                                attachedPlanFileName = preview.fileName,
                                attachedPlanSourceLabel = preview.sourceLabel,
                                attachedPlanWarnings = preview.warnings,
                                mainRows = preview.rows
                            ),
                            msg = "${preview.rows.size} ተግባራት ወደ ሀ) ዋና ተግባራት ሰንጠረዥ ተሞልተዋል።"
                        )
                        pendingPreview = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_plan_import_btn")
                ) { Text("አረጋግጥና ሙላ") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingPreview = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ይቅር") }
            }
        )
    }

    // Row Editor Dialog
    editingRowState?.let { (isMain, row) ->
        QuarterlyRowEditorDialog(
            row = row,
            onDismiss = { editingRowState = null },
            onSave = { updatedRow ->
                val list = if (isMain) form.mainRows.toMutableList() else form.otherRows.toMutableList()
                val idx = list.indexOfFirst { it.id == updatedRow.id }
                if (idx >= 0) list[idx] = updatedRow else list.add(updatedRow)
                persist(
                    if (isMain) form.copy(mainRows = list) else form.copy(otherRows = list),
                    msg = "የተግባር መረጃ ተቀምጧል።"
                )
                editingRowState = null
            }
        )
    }
}

@Composable
private fun Modifier.verticalScrollIfNeeded(state: androidx.compose.foundation.ScrollState): Modifier =
    this.verticalScroll(state)

@Composable
private fun QuarterlyActivityTableCard(
    title: String,
    quarterCode: String,
    rows: List<QuarterlyFormActivityRow>,
    onEditRow: (QuarterlyFormActivityRow) -> Unit,
    onAddRow: () -> Unit
) {
    PortalCard(accentColor = AuditSapphire) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onAddRow,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ረድፍ ጨምር", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (rows.isEmpty()) {
                Text(
                    text = "ተግባራት ገና አልተሞሉም። ከላይ የኦዲት ክፍል ዓመታዊ ዕቅድ ፋይል ያስገቡ ወይም \"ከ2019 ዕቅድ አምጣ\" የሚለውን ይጫኑ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        // Two-tier PDF Header Row
                        Row(
                            modifier = Modifier
                                .background(AuditSapphire.copy(alpha = 0.12f))
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QCell("ተ.ቁ", 44, bold = true)
                            QCell("ዋና ዋና ተግባራት", 130, bold = true)
                            QCell("ዝርዝር ተግባራት", 170, bold = true)
                            QCell("የሚጠበቅ ውጤት", 130, bold = true)
                            QCell("መለኪያ", 64, bold = true)
                            QCell("መጠን", 52, bold = true, center = true)
                            QCell("ክብደት", 70, bold = true, center = true)
                            QCell("በዚህ ሩብ ዕቅድ", 68, bold = true, center = true)
                            QCell("ክንውን", 60, bold = true, center = true)
                            QCell("ክንውን በ%", 64, bold = true, center = true)
                            if (quarterCode != "Q1") {
                                QCell("እስከዚህ ዕቅድ", 68, bold = true, center = true)
                                QCell("እስከዚህ ክንውን", 68, bold = true, center = true)
                                QCell("በ%", 60, bold = true, center = true)
                            }
                            QCell("ለሥራ የዋለ በጀት", 76, bold = true, center = true)
                            QCell("ምርመራ", 100, bold = true)
                            QCell("አርም", 44, bold = true, center = true)
                        }
                        HorizontalDivider()
                        rows.forEach { r ->
                            Row(
                                modifier = Modifier
                                    .clickable { onEditRow(r) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                QCell(r.code.ifBlank { "—" }, 44, bold = true)
                                QCell(r.majorActivity.ifBlank { "—" }, 130)
                                QCell(r.detailedActivity.ifBlank { "—" }, 170)
                                QCell(r.expectedOutcome.ifBlank { "—" }, 130)
                                QCell(r.unit.ifBlank { "—" }, 64)
                                QCell(r.quantityLabel.ifBlank { "—" }, 52, center = true)
                                QCell(r.weightLabel.ifBlank { "—" }, 70, center = true)
                                QCell(r.thisQuarterPlan.ifBlank { "—" }, 68, center = true)
                                QCell(r.thisQuarterActual.ifBlank { "—" }, 60, center = true, highlight = r.thisQuarterActual.isNotBlank())
                                QCell(r.thisQuarterPercentDisplay, 64, bold = true, center = true)
                                if (quarterCode != "Q1") {
                                    QCell(r.ytdPlan.ifBlank { "—" }, 68, center = true)
                                    QCell(r.ytdActual.ifBlank { "—" }, 68, center = true)
                                    QCell(r.ytdPercentDisplay, 60, bold = true, center = true)
                                }
                                QCell(r.budgetUsed.ifBlank { "—" }, 76, center = true)
                                QCell(r.remarks.ifBlank { "—" }, 100)
                                Box(
                                    modifier = Modifier.width(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "ረድፍ አርም",
                                        modifier = Modifier.size(16.dp),
                                        tint = AuditSapphire
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QCell(
    text: String,
    widthDp: Int,
    bold: Boolean = false,
    center: Boolean = false,
    highlight: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (bold || highlight) FontWeight.Bold else FontWeight.Normal,
        color = if (highlight) ComplianceEmerald else MaterialTheme.colorScheme.onSurface,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun QuarterlyNarrativeListCard(
    title: String,
    values: List<String>,
    onChange: (Int, String) -> Unit
) {
    PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            values.forEachIndexed { idx, value ->
                OutlinedTextField(
                    value = value,
                    onValueChange = { onChange(idx, it) },
                    label = { Text("${idx + 1}.") },
                    minLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun QuarterlyRowEditorDialog(
    row: QuarterlyFormActivityRow,
    onDismiss: () -> Unit,
    onSave: (QuarterlyFormActivityRow) -> Unit
) {
    var code by remember { mutableStateOf(row.code) }
    var major by remember { mutableStateOf(row.majorActivity) }
    var detail by remember { mutableStateOf(row.detailedActivity) }
    var outcome by remember { mutableStateOf(row.expectedOutcome) }
    var unit by remember { mutableStateOf(row.unit) }
    var qty by remember { mutableStateOf(row.quantityLabel) }
    var weight by remember { mutableStateOf(row.weightLabel) }
    var qPlan by remember { mutableStateOf(row.thisQuarterPlan) }
    var qActual by remember { mutableStateOf(row.thisQuarterActual) }
    var yPlan by remember { mutableStateOf(row.ytdPlan) }
    var yActual by remember { mutableStateOf(row.ytdActual) }
    var budget by remember { mutableStateOf(row.budgetUsed) }
    var remarks by remember { mutableStateOf(row.remarks) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("የተግባር ${code.ifBlank { "" }} መሙያ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            val scroll = rememberScrollState()
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScrollIfNeeded(scroll)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(code, { code = it }, label = { Text("ተ.ቁ") }, singleLine = true, modifier = Modifier.weight(0.35f))
                    OutlinedTextField(unit, { unit = it }, label = { Text("መለኪያ") }, singleLine = true, modifier = Modifier.weight(0.65f))
                }
                OutlinedTextField(major, { major = it }, label = { Text("ዋና ተግባር") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(detail, { detail = it }, label = { Text("ዝርዝር ተግባር") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(outcome, { outcome = it }, label = { Text("የሚጠበቅ ውጤት") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(qty, { qty = it }, label = { Text("መጠን") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(weight, { weight = it }, label = { Text("ክብደት") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(qPlan, { qPlan = it }, label = { Text("የሩብ ዕቅድ") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(qActual, { qActual = it }, label = { Text("የሩብ ክንውን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text(
                    text = "የሩብ ዓመት ክንውን በ%፡ ${formatSafePercent(qActual, qPlan)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ComplianceEmerald,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(yPlan, { yPlan = it }, label = { Text("እስከዚህ ዕቅድ") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(yActual, { yActual = it }, label = { Text("እስከዚህ ክንውን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text(
                    text = "እስከዚህ ሩብ ዓመት ክንውን በ%፡ ${formatSafePercent(yActual, yPlan)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuditSapphire,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(budget, { budget = it }, label = { Text("ለሥራ የዋለ በጀት (ብር)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(remarks, { remarks = it }, label = { Text("ምርመራ") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        row.copy(
                            code = code.trim(),
                            majorActivity = major.trim(),
                            detailedActivity = detail.trim(),
                            expectedOutcome = outcome.trim(),
                            unit = unit.trim(),
                            quantityLabel = qty.trim(),
                            weightLabel = weight.trim(),
                            thisQuarterPlan = qPlan.trim(),
                            thisQuarterActual = qActual.trim(),
                            ytdPlan = yPlan.trim(),
                            ytdActual = yActual.trim(),
                            budgetUsed = budget.trim(),
                            remarks = remarks.trim()
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("ይቅር") }
        }
    )
}

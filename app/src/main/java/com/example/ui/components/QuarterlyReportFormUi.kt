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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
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
import com.example.data.model.OfficialGibiGubaePlan80Percent2019
import com.example.data.model.StrategicPlanTask
import com.example.data.quarterly.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.AnnualPlanAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PendingPlanImportPreview(
    val sourceLabel: String,
    val fileName: String,
    val mainRows80: List<QuarterlyFormActivityRow>? = null,
    val otherRows20: List<QuarterlyFormActivityRow>? = null,
    val isManualUpload: Boolean = false,
    val warnings: List<String>
)

/**
 * Exact EOTC MK Quarterly Report Form matching the user's 8-page PDF template strictly.
 * Features:
 * - Instant local JSON cache + automatic Firestore cloud sync
 * - Audit Dept Annual Plan file upload placeholder & official 2019 plan fetch with preview
 * - One-tap live actuals auto-fill from unambiguous app records with confirmation preview
 * - Live Amharic header & numeric row validation (zero #DIV/0! errors)
 * - Clean Amharic empty states for main/other activity tables
 */
@Composable
fun OfficialQuarterlyReportFormPanel(
    quarter: AuditQuarter,
    fiscalYear: String,
    analysis: QuarterlyAuditAnalysis? = null,
    strategicTasks: List<StrategicPlanTask> = emptyList(),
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
    var isCloudSynced by remember(quarter.code) { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isParsingFile by remember { mutableStateOf(false) }
    var parseErrorMessage by remember { mutableStateOf("") }
    var pendingPreview by remember { mutableStateOf<PendingPlanImportPreview?>(null) }
    var pendingLiveChanges by remember { mutableStateOf<List<LiveActualsChange>?>(null) }
    var liveFillMessage by remember { mutableStateOf("") }
    var editingRowState by remember { mutableStateOf<Pair<Boolean, QuarterlyFormActivityRow>?>(null) } // isMain to row

    // Load newest version between local cache and Firestore cloud, auto-populating/migrating to v2 (80% + 20%)
    LaunchedEffect(quarter.code, fiscalYear) {
        val safeFy = fiscalYear.ifBlank { OfficialAuditAnnualPlan2019.FISCAL_YEAR }
        val (loaded, synced) = withContext(Dispatchers.IO) {
            QuarterlyReportFormStore.loadWithCloudSync(
                context = context,
                quarterCode = quarter.code,
                fiscalYear = safeFy
            )
        }
        isCloudSynced = synced
        if (loaded != null) {
            val migrated = migrateLegacyFormIfNeeded(loaded)
            if (migrated != null) {
                val stamped = migrated.copy(updatedAtMs = System.currentTimeMillis())
                form = stamped
                onFormChanged(stamped)
                withContext(Dispatchers.IO) {
                    QuarterlyReportFormStore.save(context, stamped)
                }
            } else {
                form = loaded
                onFormChanged(loaded)
            }
        } else {
            val freshOfficial = buildOfficialCombinedFormForQuarter(
                quarterCode = quarter.code,
                fiscalYear = safeFy
            )
            form = freshOfficial
            onFormChanged(freshOfficial)
            withContext(Dispatchers.IO) {
                QuarterlyReportFormStore.save(context, freshOfficial)
            }
        }
    }

    fun persist(updated: QuarterlyReportFormData, msg: String = "") {
        val stamped = updated.copy(updatedAtMs = System.currentTimeMillis())
        form = stamped
        onFormChanged(stamped)
        if (msg.isNotBlank()) statusMessage = msg
        scope.launch(Dispatchers.IO) {
            val synced = QuarterlyReportFormStore.saveWithCloudSync(context, stamped)
            withContext(Dispatchers.Main) {
                isCloudSynced = synced
            }
        }
    }

    val planFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        parseErrorMessage = ""
        statusMessage = ""
        liveFillMessage = ""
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
                        mainRows80 = rows,
                        isManualUpload = true,
                        warnings = warns
                    )
                }
            }.onFailure {
                parseErrorMessage = "የፋይሉን መረጃ በማንበብ ላይ ስህተት ተፈጥሯል። እባክዎ ሌላ የጽሑፍ PDF፣ DOCX ወይም CSV ይሞክሩ።"
            }
        }
    }

    val launchPlanFilePicker = {
        planFileLauncher.launch(
            arrayOf(
                "application/pdf",
                "text/plain",
                "text/csv",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
        )
    }

    val launchOfficial2019Import = {
        val rows80 = buildMainRows80FromOfficial2019Plan(quarter.code)
        val rows20 = buildOtherRows20FromOfficial2019Plan(quarter.code)
        pendingPreview = PendingPlanImportPreview(
            sourceLabel = QuarterlyReportFormData.COMBINED_OFFICIAL_SOURCE_LABEL,
            fileName = "${OfficialGibiGubaePlan80Percent2019.SOURCE_FILE_TITLE} + ${OfficialAuditAnnualPlan2019.TITLE}",
            mainRows80 = rows80,
            otherRows20 = rows20,
            isManualUpload = false,
            warnings = emptyList()
        )
    }

    // Live Amharic header validation
    val missingCenter = form.centerLabel.isBlank()
    val missingDept = form.mainDepartment.isBlank()
    val missingAlama = form.alama.isBlank()
    val missingGib = form.gib.isBlank()
    val missingHeaderCount = listOf(missingCenter, missingDept, missingAlama, missingGib).count { it }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Official PDF Header Card with live Amharic validation & cloud sync pill
        PortalCard(accentColor = ComplianceEmerald) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCloudSynced) ComplianceEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.testTag("quarterly_sync_status_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isCloudSynced) Icons.Filled.CheckCircle else Icons.Filled.Info,
                                contentDescription = null,
                                tint = if (isCloudSynced) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isCloudSynced) "ደመና ተመሳስሏል" else "በመሣሪያ ላይ ተቀምጧል",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCloudSynced) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (missingHeaderCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = HeritageGold.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("quarterly_missing_header_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = HeritageGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "$missingHeaderCount ራስጌ መረጃ ይጎድላል",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HeritageGold
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ComplianceEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "ራስጌ ተሟልቷል",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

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
                    text = "የ${form.centerLabel.ifBlank { "—" }} የ${form.mainDepartment.ifBlank { "—" }} ዋና ክፍል የ${form.fiscalYear} ${quarter.amharicTitle} ሪፖርት",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                OutlinedTextField(
                    value = form.centerLabel,
                    onValueChange = { persist(form.copy(centerLabel = it)) },
                    label = { Text("ማእከል / ወረዳ ማእከል / ግቢ ጉባኤ") },
                    isError = missingCenter,
                    supportingText = if (missingCenter) {
                        { Text("እባክዎ የማእከል ወይም ግቢ ጉባኤ ስም ያስገቡ።", color = AlertCrimson) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.mainDepartment,
                    onValueChange = { persist(form.copy(mainDepartment = it)) },
                    label = { Text("ዋና ክፍል") },
                    isError = missingDept,
                    supportingText = if (missingDept) {
                        { Text("እባክዎ የዋና ክፍል ስም ያስገቡ።", color = AlertCrimson) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.alama,
                    onValueChange = { persist(form.copy(alama = it)) },
                    label = { Text("ዓላማ፡") },
                    isError = missingAlama,
                    supportingText = if (missingAlama) {
                        { Text("የሩብ ዓመቱ ዓላማ ገና አልተሞላም።", color = HeritageGold) }
                    } else null,
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("q_report_alama_input")
                )
                OutlinedTextField(
                    value = form.gib,
                    onValueChange = { persist(form.copy(gib = it)) },
                    label = { Text("ግብ፡") },
                    isError = missingGib,
                    supportingText = if (missingGib) {
                        { Text("የሩብ ዓመቱ ግብ ገና አልተሞላም።", color = HeritageGold) }
                    } else null,
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("q_report_gib_input")
                )
            }
        }

        // 2. Audit Department Annual Plan Upload Placeholder + Live Actuals Auto-Fill
        PortalCard(accentColor = AuditSapphire) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "የእቅድ ምንጮች እና የፋይል ማስገቢያ (80% እና 20%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ለ${quarter.amharicTitle}፡ 80% ዋና ተግባራት ከ«ዋና ግቢ ጉባኤ ስልታዊ እቅድ (ክፍል 10)» እና 20% ሌሎች ተግባራት ከ«የኦዲትና ኢንስፔክሽን ክፍል ስልታዊ እቅድ» በየታቀዱበት ሩብ ዓመት ተቀምጠዋል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ComplianceEmerald.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = ComplianceEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = "ሀ) 80% (${form.mainRows.size} ተግባራት) • ${QuarterlyReportFormData.SOURCE_80_LABEL}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ComplianceEmerald
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = AuditSapphire, modifier = Modifier.size(16.dp))
                            Text(
                                text = "ለ) 20% (${form.otherRows.size} ተግባራት) • ${QuarterlyReportFormData.SOURCE_20_LABEL}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = AuditSapphire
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
                        onClick = launchPlanFilePicker,
                        enabled = !isParsingFile,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("upload_audit_annual_plan_btn")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isParsingFile) "በማንበብ ላይ…" else "ፋይል ምረጥ", maxLines = 1)
                    }
                    Button(
                        onClick = launchOfficial2019Import,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fetch_official_2019_plan_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከ2019 ዕቅድ አምጣ", maxLines = 1)
                    }
                }

                if (analysis != null) {
                    FilledTonalButton(
                        onClick = {
                            liveFillMessage = ""
                            if (form.mainRows.isEmpty() && form.otherRows.isEmpty()) {
                                liveFillMessage = "መጀመሪያ \"ከ2019 ዕቅድ አምጣ\" የሚለውን ይጫኑ።"
                            } else {
                                val changes = buildLiveActualsChanges(
                                    quarter = quarter,
                                    form = form,
                                    analysis = analysis,
                                    strategicTasks = strategicTasks
                                )
                                if (changes.isEmpty()) {
                                    liveFillMessage = "በ${quarter.amharicTitle} ውስጥ ከ20% ረድፎች ጋር በትክክል የሚመሳሰል አዲስ ክንውን መረጃ አልተገኘም።"
                                } else {
                                    pendingLiveChanges = changes
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("autofill_live_actuals_btn")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከመተግበሪያው መረጃ ክንውን ሙላ", maxLines = 1)
                    }
                }

                if (liveFillMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = HeritageGold.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = liveFillMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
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

        // 3. Section ሀ) ዋና ተግባራት - 80% ክብደት (ዋና ግቢ ጉባኤ ስልታዊ እቅድ — ክፍል 10)
        QuarterlyActivityTableCard(
            title = "ሀ) ዋና ተግባራት - 80% ክብደት (${form.mainRows.size})",
            quarterCode = quarter.code,
            rows = form.mainRows,
            emptyTitle = "የ80% ዋና ተግባራት ሰንጠረዥ ባዶ ነው",
            emptyMessage = "ከ${QuarterlyReportFormData.SOURCE_80_LABEL} የ${quarter.amharicTitle} ተግባራትን ያምጡ።",
            primaryEmptyActionLabel = "ከ2019 ዕቅድ አምጣ",
            onPrimaryEmptyAction = launchOfficial2019Import,
            helperBannerText = "ምንጭ፡ ${QuarterlyReportFormData.SOURCE_80_LABEL} (ለ${quarter.amharicTitle} የታቀዱ ብቻ)",
            onEditRow = { row -> editingRowState = true to row },
            onAddRow = {
                val nextIndex = form.mainRows.size + 1
                editingRowState = true to QuarterlyFormActivityRow(
                    id = "main_manual_${System.currentTimeMillis()}",
                    code = "$nextIndex"
                )
            }
        )

        // 4. Section ለ) ሌሎች ተግባራት - 20% ክብደት (የኦዲትና ኢንስፔክሽን ክፍል ስልታዊ እቅድ)
        val activeOtherCount = form.otherRows.count {
            it.majorActivity.isNotBlank() || it.detailedActivity.isNotBlank() || it.thisQuarterActual.isNotBlank()
        }
        QuarterlyActivityTableCard(
            title = "ለ) ሌሎች ተግባራት - 20% ክብደት (${form.otherRows.size})",
            quarterCode = quarter.code,
            rows = form.otherRows,
            emptyTitle = "የ20% ተግባራት ሰንጠረዥ ባዶ ነው",
            emptyMessage = "ከ${QuarterlyReportFormData.SOURCE_20_LABEL} የ${quarter.amharicTitle} ተግባራትን ያምጡ።",
            primaryEmptyActionLabel = "ከ2019 ዕቅድ አምጣ",
            onPrimaryEmptyAction = launchOfficial2019Import,
            helperBannerText = "ምንጭ፡ ${QuarterlyReportFormData.SOURCE_20_LABEL} (ለ${quarter.amharicTitle} የታቀዱ ብቻ)",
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

        // 6. Compact Form Summary & Unified Export Guidance
        PortalCard(accentColor = ComplianceEmerald) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val filledMain = form.mainRows.count { it.thisQuarterActual.isNotBlank() }
                Text(
                    text = "የቅጽ ሁኔታ፡ ዋና ተግባራት ${form.mainRows.size} (ክንውን የተሞላ $filledMain) • ሌሎች ተግባራት $activeOtherCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ComplianceEmerald
                )
                Text(
                    text = "ይህን ቅጽ በPDF፣ Word ወይም Excel ለማውጣት ከላይ ያሉትን የማውጫ ቁልፎች ይጠቀሙ።",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = ComplianceEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // Verification Preview Dialog BEFORE applying extracted/fetched rows
    pendingPreview?.let { preview ->
        var manualTargetIsMain by remember(preview) { mutableStateOf(true) }
        val totalPreviewCount = (preview.mainRows80?.size ?: 0) + (preview.otherRows20?.size ?: 0)
        AlertDialog(
            onDismissRequest = { pendingPreview = null },
            title = {
                Text(
                    text = if (preview.isManualUpload) {
                        "የማረጋገጫ ቅድመ እይታ (${totalPreviewCount} ተግባራት)"
                    } else {
                        "የ2019 ዕቅድ ቅድመ እይታ (${quarter.amharicTitle})"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    Text(
                        text = "ምንጭ፡ ${preview.sourceLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (preview.isManualUpload) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = manualTargetIsMain,
                                onClick = { manualTargetIsMain = true },
                                label = { Text("80% ዋና") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = !manualTargetIsMain,
                                onClick = { manualTargetIsMain = false },
                                label = { Text("20% ሌሎች") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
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
                            .verticalScroll(scrollState)
                    ) {
                        preview.mainRows80?.let { list80 ->
                            Text(
                                text = "ሀ) 80% ዋና ተግባራት (${list80.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                            list80.take(8).forEach { r ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (r.hasMissingCoreFields()) HeritageGold.copy(alpha = 0.14f)
                                    else ComplianceEmerald.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "${r.code.ifBlank { "—" }} • ${r.detailedActivity.ifBlank { r.majorActivity.ifBlank { "—" } }} | መለኪያ፡ ${r.unit.ifBlank { "—" }} | የሩብ ዕቅድ፡ ${r.thisQuarterPlan.ifBlank { "—" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                            if (list80.size > 8) {
                                Text(
                                    text = "እና ሌሎች ${list80.size - 8} የ80% ተግባራት...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        preview.otherRows20?.let { list20 ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "ለ) 20% ሌሎች ተግባራት (${list20.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = AuditSapphire
                            )
                            list20.take(8).forEach { r ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AuditSapphire.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "${r.code.ifBlank { "—" }} • ${r.majorActivity.ifBlank { "—" }} | መለኪያ፡ ${r.unit.ifBlank { "—" }} | የሩብ ዕቅድ፡ ${r.thisQuarterPlan.ifBlank { "—" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                            if (list20.size > 8) {
                                Text(
                                    text = "እና ሌሎች ${list20.size - 8} የ20% ተግባራት...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (preview.isManualUpload) {
                            val uploaded = preview.mainRows80.orEmpty()
                            persist(
                                if (manualTargetIsMain) {
                                    form.copy(
                                        attachedPlanFileName = preview.fileName,
                                        attachedPlanSourceLabel = preview.sourceLabel,
                                        attachedPlanWarnings = preview.warnings,
                                        mainRows = uploaded
                                    )
                                } else {
                                    form.copy(
                                        attachedPlanFileName = preview.fileName,
                                        attachedPlanSourceLabel = preview.sourceLabel,
                                        attachedPlanWarnings = preview.warnings,
                                        otherRows = uploaded
                                    )
                                },
                                msg = if (manualTargetIsMain) {
                                    "${uploaded.size} ተግባራት ወደ ሀ) 80% ተሞልተዋል።"
                                } else {
                                    "${uploaded.size} ተግባራት ወደ ለ) 20% ተሞልተዋል።"
                                }
                            )
                        } else {
                            val refreshed = buildOfficialCombinedFormForQuarter(
                                quarterCode = quarter.code,
                                fiscalYear = form.fiscalYear,
                                baseForm = form
                            )
                            persist(
                                refreshed,
                                msg = "80% (${refreshed.mainRows.size}) እና 20% (${refreshed.otherRows.size}) ለ${quarter.amharicTitle} በትክክል ተሞልተዋል።"
                            )
                        }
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

    // Confirmation Preview Dialog BEFORE applying live app actuals
    pendingLiveChanges?.let { changes ->
        AlertDialog(
            onDismissRequest = { pendingLiveChanges = null },
            title = {
                Text(
                    text = "ከመተግበሪያው መረጃ ማረጋገጫ (${changes.size} ረድፎች)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val scrollState = rememberScrollState()
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(scrollState)
                ) {
                    Text(
                        text = "በ${quarter.amharicTitle} ውስጥ ግልጽና ተመሳሳይ መለኪያ ያላቸው መረጃዎች ብቻ ይሞላሉ፤ ያልተዛመዱ ረድፎች አይቀየሩም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    changes.forEach { ch ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ComplianceEmerald.copy(alpha = 0.08f),
                            border = BorderStroke(0.8.dp, ComplianceEmerald.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Text(
                                    text = "${ch.code} • ${ch.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ክንውን፡ ${ch.oldActual.ifBlank { "—" }} → ${ch.newActual}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ComplianceEmerald,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (ch.newYtd != ch.oldYtd) {
                                    Text(
                                        text = "እስከዚህ ክንውን፡ ${ch.oldYtd.ifBlank { "—" }} → ${ch.newYtd}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AuditSapphire
                                    )
                                }
                                Text(
                                    text = "ምንጭ፡ ${ch.sourceNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mainChangeMap = changes.filter { it.isMainSection }.associateBy { it.rowId }
                        val otherChangeMap = changes.filterNot { it.isMainSection }.associateBy { it.rowId }
                        val updatedMain = form.mainRows.map { row ->
                            val ch = mainChangeMap[row.id]
                            if (ch != null) row.copy(thisQuarterActual = ch.newActual, ytdActual = ch.newYtd) else row
                        }
                        val updatedOther = form.otherRows.map { row ->
                            val ch = otherChangeMap[row.id]
                            if (ch != null) row.copy(thisQuarterActual = ch.newActual, ytdActual = ch.newYtd) else row
                        }
                        persist(
                            form.copy(mainRows = updatedMain, otherRows = updatedOther),
                            msg = "${changes.size} ረድፎች ከመተግበሪያው መረጃ በትክክል ተሞልተዋል።"
                        )
                        pendingLiveChanges = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_live_actuals_btn")
                ) { Text("አረጋግጥና ሙላ") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingLiveChanges = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ይቅር") }
            }
        )
    }

    // Row Editor Dialog with numeric Amharic validation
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
private fun QuarterlyActivityTableCard(
    title: String,
    quarterCode: String,
    rows: List<QuarterlyFormActivityRow>,
    emptyTitle: String,
    emptyMessage: String,
    primaryEmptyActionLabel: String?,
    onPrimaryEmptyAction: (() -> Unit)?,
    helperBannerText: String? = null,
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = AuditSapphire,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (primaryEmptyActionLabel != null && onPrimaryEmptyAction != null) {
                            Button(
                                onClick = onPrimaryEmptyAction,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(primaryEmptyActionLabel)
                            }
                        }
                    }
                }
            } else {
                if (!helperBannerText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AuditSapphire.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = helperBannerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = AuditSapphire,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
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
                                    .heightIn(min = 48.dp)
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
    val filledCount = values.count { it.isNotBlank() }
    PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$filledCount / ${values.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (filledCount > 0) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
            if (filledCount == 0) {
                Text(
                    text = "እስካሁን አልተሞላም — እስከ 5 ነጥቦችን መመዝገብ ይችላሉ።",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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

    val qPlanInvalid = !isValidOptionalNumericField(qPlan)
    val qActualInvalid = !isValidOptionalNumericField(qActual)
    val yPlanInvalid = !isValidOptionalNumericField(yPlan)
    val yActualInvalid = !isValidOptionalNumericField(yActual)
    val budgetInvalid = !isValidOptionalNumericField(budget)
    val hasValidationError = qPlanInvalid || qActualInvalid || yPlanInvalid || yActualInvalid || budgetInvalid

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
                    .verticalScroll(scroll)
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
                    OutlinedTextField(
                        value = qPlan,
                        onValueChange = { qPlan = it },
                        label = { Text("የሩብ ዕቅድ") },
                        isError = qPlanInvalid,
                        supportingText = if (qPlanInvalid) {
                            { Text("አሉታዊ ያልሆነ ቁጥር ያስገቡ።", color = AlertCrimson) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qActual,
                        onValueChange = { qActual = it },
                        label = { Text("የሩብ ክንውን") },
                        isError = qActualInvalid,
                        supportingText = if (qActualInvalid) {
                            { Text("አሉታዊ ያልሆነ ቁጥር ያስገቡ።", color = AlertCrimson) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "የሩብ ዓመት ክንውን በ%፡ ${formatSafePercent(qActual, qPlan)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ComplianceEmerald,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = yPlan,
                        onValueChange = { yPlan = it },
                        label = { Text("እስከዚህ ዕቅድ") },
                        isError = yPlanInvalid,
                        supportingText = if (yPlanInvalid) {
                            { Text("ትክክለኛ ቁጥር ያስገቡ።", color = AlertCrimson) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = yActual,
                        onValueChange = { yActual = it },
                        label = { Text("እስከዚህ ክንውን") },
                        isError = yActualInvalid,
                        supportingText = if (yActualInvalid) {
                            { Text("ትክክለኛ ቁጥር ያስገቡ።", color = AlertCrimson) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "እስከዚህ ሩብ ዓመት ክንውን በ%፡ ${formatSafePercent(yActual, yPlan)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuditSapphire,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = budget,
                    onValueChange = { budget = it },
                    label = { Text("ለሥራ የዋለ በጀት (ብር)") },
                    isError = budgetInvalid,
                    supportingText = if (budgetInvalid) {
                        { Text("እባክዎ ትክክለኛ የገንዘብ መጠን ያስገቡ (0 ወይም በላይ)።", color = AlertCrimson) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(remarks, { remarks = it }, label = { Text("ምርመራ") }, modifier = Modifier.fillMaxWidth())
                if (hasValidationError) {
                    Text(
                        text = "እባክዎ ከላይ የተመለከቱትን የተሳሳቱ የቁጥር እሴቶች ያስተካክሉ።",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCrimson,
                        fontWeight = FontWeight.SemiBold
                    )
                }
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
                enabled = !hasValidationError,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_quarterly_row_btn")
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("ይቅር") }
        }
    )
}

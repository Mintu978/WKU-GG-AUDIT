package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.DeepNavyCanvas
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils

/**
 * Row model for Section ፭ (የማሻሻያ እርምጃዎች).
 * Inspection FF uses 3 columns: ተ.ቁ | የታየ ክፍተት | የማሻሻያ እርምጃ.
 * Optional [responsibleParty] and [targetDate] remain for backwards compatibility with older saved reports.
 */
data class CorrectiveActionRow(
    val identifiedGap: String = "",
    val correctiveAction: String = "",
    val responsibleParty: String = "",
    val targetDate: String = ""
)

/**
 * Structured agenda block for Section ፪ (የስብሰባው አጀንዳዎችና ውይይቶች: ሀ, ለ, ሐ, መ...).
 */
data class InspectionAgendaEntry(
    val topic: String = "",
    val discussion: String = "",
    val decision: String = ""
)

private val ethiopicItemLetters = listOf("ሀ", "ለ", "ሐ", "መ", "ሠ", "ረ", "ሰ", "ሸ", "ቀ", "በ")

fun ethiopicLetterForIndex(index: Int): String =
    ethiopicItemLetters.getOrElse(index) { "${index + 1}" }

fun formatGenderAttendanceMeta(male: Long, female: Long): String {
    if (male <= 0L && female <= 0L) return ""
    return "ወንድ: $male | ሴት: $female"
}

fun parseGenderAttendanceMeta(venue: String): Pair<Long, Long> {
    if (venue.isBlank()) return 0L to 0L
    val maleMatch = Regex("""ወንድ\s*[:፡]\s*(\d+)""").find(venue)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
    val femaleMatch = Regex("""ሴት\s*[:፡]\s*(\d+)""").find(venue)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
    return maleMatch to femaleMatch
}

fun serializeInspectionAgendas(entries: List<InspectionAgendaEntry>): String {
    return entries.mapIndexedNotNull { idx, entry ->
        val t = entry.topic.trim()
        val d = entry.discussion.trim()
        val dec = entry.decision.trim()
        if (t.isBlank() && d.isBlank() && dec.isBlank()) null
        else {
            val letter = ethiopicLetterForIndex(idx)
            buildString {
                append("$letter) የአጀንዳው ርዕስ፡ $t")
                if (d.isNotBlank()) append("\n   የተደረገ ውይይት፡ $d")
                if (dec.isNotBlank()) append("\n   የተላለፈ ውሳኔ፡ $dec")
            }
        }
    }.joinToString("\n\n")
}

fun parseInspectionAgendas(raw: String): List<InspectionAgendaEntry> {
    if (raw.isBlank()) return emptyList()
    val blocks = raw.split(Regex("""\n\s*\n""")).map { it.trim() }.filter { it.isNotBlank() }
    val structured = mutableListOf<InspectionAgendaEntry>()
    val structuredMarkerRegex = Regex("""^[ሀ-በ0-9]+[)./]\s*የአጀንዳው\s*ርዕስ\s*[:፡]\s*(.*)$""")
    var matchedStructured = false

    blocks.forEach { block ->
        val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
        val firstMatch = lines.firstOrNull()?.let { structuredMarkerRegex.find(it) }
        if (firstMatch != null) {
            matchedStructured = true
            val topic = firstMatch.groupValues.getOrNull(1)?.trim().orEmpty()
            var discussion = ""
            var decision = ""
            lines.drop(1).forEach { line ->
                when {
                    line.startsWith("የተደረገ ውይይት") -> {
                        discussion = line.substringAfter("፡", line.substringAfter(":", "")).trim()
                    }
                    line.startsWith("የተላለፈ ውሳኔ") -> {
                        decision = line.substringAfter("፡", line.substringAfter(":", "")).trim()
                    }
                    decision.isNotBlank() -> decision = "$decision\n$line"
                    discussion.isNotBlank() -> discussion = "$discussion\n$line"
                }
            }
            structured.add(InspectionAgendaEntry(topic = topic, discussion = discussion, decision = decision))
        }
    }
    if (matchedStructured) return structured

    // Backwards-compatible fallback for legacy plain-text agenda lines
    return raw.lines()
        .map { it.trim().removePrefix("•").removePrefix("-").trim() }
        .filter { it.isNotBlank() }
        .map { InspectionAgendaEntry(topic = it) }
}

fun parseInspectionCorrectiveRows(raw: String): List<CorrectiveActionRow> {
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split("|").map { it.trim() }
            when {
                parts.size >= 5 -> CorrectiveActionRow(
                    identifiedGap = parts[1],
                    correctiveAction = parts[2],
                    responsibleParty = parts[3],
                    targetDate = parts[4]
                )
                parts.size == 4 -> CorrectiveActionRow(
                    identifiedGap = parts[1],
                    correctiveAction = parts[2],
                    responsibleParty = parts[3]
                )
                parts.size == 3 -> CorrectiveActionRow(
                    identifiedGap = parts[1],
                    correctiveAction = parts[2]
                )
                parts.size == 2 -> CorrectiveActionRow(
                    identifiedGap = parts[0],
                    correctiveAction = parts[1]
                )
                else -> CorrectiveActionRow(correctiveAction = line)
            }
        }
}

/**
 * Official Meeting Inspection Form matching "Inspection FF" (የስብሰባ ኢንስፔክሽን አጠቃላይ ሪፖርት ቅጽ):
 * ፩. አጠቃላይ መረጃ (ክፍል፣ የስብሰባ ዓይነት፣ ምልዓተ ጉባኤ፣ ጠቅላላ / ወንድ / ሴት)
 * ፪. የስብሰባው አጀንዳዎችና ውይይቶች (ሀ, ለ, ሐ, መ — ርዕስ፣ ውይይት፣ ውሳኔ)
 * ፫. የስብሰባው ሂደት ግምገማ (ሀ, ለ, ሐ)
 * ፬. የመንስኤ ትንተናና የስጋት ደረጃ ምዘና (ሀ/ መንስኤ፣ ለ/ ዝቅተኛ/መካከለኛ/ከፍተኛ ስጋት)
 * ፭. የማሻሻያ እርምጃዎች (3-column table: ተ.ቁ | የታየ ክፍተት | የማሻሻያ እርምጃ)
 * ፮. ማረጋገጫና ፊርማ (ኦዲተር እና የክፍሉ ኃላፊ)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfficialInspectionFormScreen(
    profile: UserProfile,
    settings: SystemSettings,
    departments: List<GibiGubaeDepartment>,
    existingReport: InspectionReport? = null,
    onDismiss: () -> Unit,
    onSubmit: (InspectionReport) -> Unit
) {
    val context = LocalContext.current
    val isEditing = existingReport != null
    val todayDate = remember { EthiopianCalendarUtils.todayFormatted() }
    val existingGender = remember(existingReport?.venue) {
        parseGenderAttendanceMeta(existingReport?.venue.orEmpty())
    }

    // Header metadata
    var documentRefNo by remember {
        mutableStateOf(
            existingReport?.documentRefNo?.ifBlank { "MK/WKU/INT-AUDIT/INSP" }
                ?: "MK/WKU/INT-AUDIT/INSP"
        )
    }
    var meetingDate by remember { mutableStateOf(existingReport?.meetingDate?.ifBlank { todayDate } ?: todayDate) }
    var auditTime by remember { mutableStateOf(existingReport?.auditTime ?: "") }

    // Section ፩: አጠቃላይ መረጃ
    var auditedDepartment by remember {
        mutableStateOf(
            existingReport?.auditedDepartment?.ifBlank { existingReport.meetingTitle }
                ?: ""
        )
    }
    var auditScopeType by remember { mutableStateOf(existingReport?.auditScopeType ?: "regular") }
    var quorumMet by remember { mutableStateOf(existingReport?.quorumMet ?: true) }
    var maleCountText by remember {
        mutableStateOf(existingGender.first.takeIf { it > 0L }?.toString().orEmpty())
    }
    var femaleCountText by remember {
        mutableStateOf(existingGender.second.takeIf { it > 0L }?.toString().orEmpty())
    }
    var totalPresentText by remember {
        mutableStateOf(existingReport?.presentCount?.takeIf { it > 0L }?.toString().orEmpty())
    }

    // Section ፪: አጀንዳዎችና ውይይቶች (default 4 structured blocks: ሀ, ለ, ሐ, መ)
    val initialAgendas = remember(existingReport?.approvedAgendas) {
        val parsed = parseInspectionAgendas(existingReport?.approvedAgendas.orEmpty())
        when {
            parsed.size >= 4 -> parsed
            parsed.isNotEmpty() -> parsed + List(4 - parsed.size) { InspectionAgendaEntry() }
            else -> List(4) { InspectionAgendaEntry() }
        }
    }
    val agendaEntries = remember { mutableStateListOf<InspectionAgendaEntry>().apply { addAll(initialAgendas) } }

    // Section ፫: የስብሰባው ሂደት ግምገማ (ሀ, ለ, ሐ)
    var findingStrengths by remember { mutableStateOf(existingReport?.findingParticipation ?: "") }
    var findingLegalityGaps by remember { mutableStateOf(existingReport?.findingMinutes ?: "") }
    var findingExecution by remember { mutableStateOf(existingReport?.findingExecution ?: "") }

    // Section ፬: የመንስኤ ትንተናና የስጋት ደረጃ ምዘና
    var rootCauses by remember { mutableStateOf(existingReport?.rootCauses ?: "") }
    var riskRating by remember { mutableStateOf(existingReport?.riskRating?.ifBlank { "low" } ?: "low") }

    // Section ፭: የማሻሻያ እርምጃዎች (3-column table, 3 default rows)
    val initialRows = remember(existingReport?.correctiveActions) {
        val parsed = parseInspectionCorrectiveRows(existingReport?.correctiveActions.orEmpty())
        when {
            parsed.size >= 3 -> parsed
            parsed.isNotEmpty() -> parsed + List(3 - parsed.size) { CorrectiveActionRow() }
            else -> List(3) { CorrectiveActionRow() }
        }
    }
    val actionRows = remember { mutableStateListOf<CorrectiveActionRow>().apply { addAll(initialRows) } }

    // Section ፮: ማረጋገጫና ፊርማ
    var auditorName by remember {
        mutableStateOf(existingReport?.auditorNamePlaceholder?.ifBlank { profile.displayName } ?: profile.displayName)
    }
    var deptHeadName by remember { mutableStateOf(existingReport?.chairpersonNamePlaceholder ?: "") }
    var deptHeadSignatureNote by remember { mutableStateOf(existingReport?.approverTitle ?: "") }

    var validationError by remember { mutableStateOf<String?>(null) }
    var exportBanner by remember { mutableStateOf<String?>(null) }

    // Keep total automatically synced when male/female counts are updated
    fun updateGenderCounts(newMale: String, newFemale: String) {
        maleCountText = newMale.filter { it.isDigit() }
        femaleCountText = newFemale.filter { it.isDigit() }
        val m = maleCountText.toLongOrNull() ?: 0L
        val f = femaleCountText.toLongOrNull() ?: 0L
        if (m > 0L || f > 0L) {
            totalPresentText = (m + f).toString()
        }
    }

    fun buildReportObject(): InspectionReport {
        val maleCount = maleCountText.toLongOrNull() ?: 0L
        val femaleCount = femaleCountText.toLongOrNull() ?: 0L
        val presentTotal = totalPresentText.toLongOrNull() ?: (maleCount + femaleCount)
        val serializedAgendas = serializeInspectionAgendas(agendaEntries)
        val serializedCap = actionRows
            .filter { it.identifiedGap.isNotBlank() || it.correctiveAction.isNotBlank() }
            .mapIndexed { idx, row ->
                "${idx + 1} | ${row.identifiedGap.trim()} | ${row.correctiveAction.trim()}"
            }
            .joinToString("\n")
        val derivedRating = when (riskRating) {
            "high" -> "unsatisfactory"
            "medium" -> "needs_improvement"
            else -> "satisfactory"
        }
        val cleanDept = auditedDepartment.trim().ifBlank { "የግቢ ጉባኤ ስብሰባ" }
        return InspectionReport(
            id = existingReport?.id ?: "",
            documentRefNo = documentRefNo.trim().ifBlank { "MK/WKU/INT-AUDIT/INSP" },
            meetingTitle = cleanDept,
            meetingDate = meetingDate.trim(),
            auditTime = auditTime.trim(),
            venue = formatGenderAttendanceMeta(maleCount, femaleCount),
            auditedDepartment = cleanDept,
            auditScopeType = auditScopeType,
            invitedCount = presentTotal,
            presentCount = presentTotal,
            quorumMet = quorumMet,
            approvedAgendas = serializedAgendas,
            findingParticipation = findingStrengths.trim(),
            findingMinutes = findingLegalityGaps.trim(),
            findingFinancial = "",
            findingExecution = findingExecution.trim(),
            rootCauses = rootCauses.trim(),
            riskRating = riskRating,
            overallAuditRating = derivedRating,
            correctiveActions = serializedCap,
            auditorNamePlaceholder = auditorName.trim(),
            auditorTitle = "ኦዲት ያደረገው/የታዘበው ኦዲተር",
            auditorSignDate = meetingDate.trim(),
            chairpersonNamePlaceholder = deptHeadName.trim(),
            approverTitle = deptHeadSignatureNote.trim(),
            approverSignDate = meetingDate.trim(),
            status = existingReport?.status ?: "submitted",
            createdBy = existingReport?.createdBy ?: ""
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (isEditing) "የስብሰባ ኢንስፔክሽን ቅጽ ማስተካከያ" else "የስብሰባ ኢንስፔክሽን ቅጽ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "የውስጥ ኦዲትና ቁጥጥር አገልግሎት ክፍል",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("inspection_form_back_btn")
                    ) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val rep = buildReportObject()
                            val res = exportOfficialInspectionPdf(context, rep, settings)
                            exportBanner = res.fold(
                                onSuccess = { "PDF ተዘጋጅቷል" },
                                onFailure = { "PDF መፍጠር አልተቻለም፦ ${it.message}" }
                            )
                        },
                        modifier = Modifier.testTag("inspection_form_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF አውርድ", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = {
                            val rep = buildReportObject()
                            val res = exportOfficialInspectionDocx(context, rep, settings)
                            exportBanner = res.fold(
                                onSuccess = { "Word (.docx) ተዘጋጅቷል" },
                                onFailure = { "Word መፍጠር አልተቻለም፦ ${it.message}" }
                            )
                        },
                        modifier = Modifier.testTag("inspection_form_docx_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = "Word አውርድ", tint = AuditSapphire)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Official 4-Line EOTC Header matching Inspection FF
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DeepNavyCanvas,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD54F),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "የውስጥ ኦዲትና ቁጥጥር አገልግሎት ክፍል",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFFE082),
                        textAlign = TextAlign.Center
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = Color.White.copy(alpha = 0.25f)
                    )
                    Text(
                        "የስብሰባ ኢንስፔክሽን አጠቃላይ ሪፖርት ቅጽ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }

            exportBanner?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        msg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            validationError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AlertCrimson.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertCrimson,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Document metadata block (የሰነድ መለያ ቁጥር • ቀን • የኦዲት መጀመሪያ ሰዓት)
            InspectionSectionCard(title = "የሰነድ መለያ መረጃ") {
                OutlinedTextField(
                    value = documentRefNo,
                    onValueChange = { documentRefNo = it },
                    label = { Text("የሰነድ መለያ ቁጥር") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_doc_ref_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = meetingDate,
                        onValueChange = { meetingDate = it },
                        label = { Text("ቀን") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_date_input")
                    )
                    OutlinedTextField(
                        value = auditTime,
                        onValueChange = { auditTime = it },
                        label = { Text("የኦዲት መጀመሪያ ሰዓት") },
                        placeholder = { Text("ምሳሌ፡ 10:30") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_time_input")
                    )
                }
            }

            // ፩. አጠቃላይ መረጃ
            InspectionSectionCard(title = "፩. አጠቃላይ መረጃ") {
                Text(
                    "• ኦዲት የተደረገበት ክፍል ስም *",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (departments.isNotEmpty()) {
                    val quickUnits = remember(departments) {
                        val ordered = departments.sortedBy { it.sortOrder }
                        ordered.map { dept ->
                            if (ExecutiveOfficeIds.isExecutiveOffice(dept)) "ጽሕፈት ቤት (ሥራ አስፈጻሚ)"
                            else dept.amharicName
                        }.distinct()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickUnits.forEach { unitName ->
                            FilterChip(
                                selected = auditedDepartment == unitName,
                                onClick = { auditedDepartment = unitName },
                                label = { Text(unitName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = auditedDepartment,
                    onValueChange = {
                        auditedDepartment = it
                        validationError = null
                    },
                    label = { Text("ኦዲት የተደረገበት ክፍል ስም") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_dept_input")
                )

                // Meeting type: [ ] መደበኛ   [ ] አስቸኳይ
                Text(
                    "• የስብሰባው ዓይነት፡",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = auditScopeType == "regular",
                        onClick = { auditScopeType = "regular" },
                        label = { Text("መደበኛ") },
                        leadingIcon = if (auditScopeType == "regular") {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_scope_regular")
                    )
                    FilterChip(
                        selected = auditScopeType == "emergency",
                        onClick = { auditScopeType = "emergency" },
                        label = { Text("አስቸኳይ") },
                        leadingIcon = if (auditScopeType == "emergency") {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_scope_emergency")
                    )
                }

                // Quorum: [ ] ተሟልቷል   [ ] አልተሟላም
                Text(
                    "• ምልዓተ ጉባኤው፡",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = quorumMet,
                        onClick = { quorumMet = true },
                        label = { Text("ተሟልቷል") },
                        leadingIcon = if (quorumMet) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_quorum_yes")
                    )
                    FilterChip(
                        selected = !quorumMet,
                        onClick = { quorumMet = false },
                        label = { Text("አልተሟላም") },
                        leadingIcon = if (!quorumMet) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_quorum_no")
                    )
                }

                // Attendance: የተሳተፉ አባላት ጠቅላላ ብዛት ____   ወንድ ____   ሴት ____
                Text(
                    "• የተሳተፉ አባላት ብዛት፡",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = totalPresentText,
                        onValueChange = { totalPresentText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("ጠቅላላ ብዛት") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_total_present_input")
                    )
                    OutlinedTextField(
                        value = maleCountText,
                        onValueChange = { updateGenderCounts(it, femaleCountText) },
                        label = { Text("ወንድ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_male_count_input")
                    )
                    OutlinedTextField(
                        value = femaleCountText,
                        onValueChange = { updateGenderCounts(maleCountText, it) },
                        label = { Text("ሴት") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_female_count_input")
                    )
                }
            }

            // ፪. የስብሰባው አጀንዳዎችና ውይይቶች (ሀ, ለ, ሐ, መ)
            InspectionSectionCard(title = "፪. የስብሰባው አጀንዳዎችና ውይይቶች") {
                Text(
                    "[የተወያዩባቸውን ዋና ዋና አጀንዳዎችና ውሳኔዎችን በቅደም ተከተል ይመዝግቡ]",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                agendaEntries.forEachIndexed { idx, entry ->
                    val letter = ethiopicLetterForIndex(idx)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "$letter) የአጀንዳው ርዕስ",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (agendaEntries.size > 1) {
                                    IconButton(
                                        onClick = { agendaEntries.removeAt(idx) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "አጀንዳ አስወግድ",
                                            tint = AlertCrimson
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = entry.topic,
                                onValueChange = { agendaEntries[idx] = entry.copy(topic = it) },
                                label = { Text("$letter) የአጀንዳው ርዕስ") },
                                minLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_agenda_topic_$idx")
                            )
                            OutlinedTextField(
                                value = entry.discussion,
                                onValueChange = { agendaEntries[idx] = entry.copy(discussion = it) },
                                label = { Text("የተደረገ ውይይት") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_agenda_discussion_$idx")
                            )
                            OutlinedTextField(
                                value = entry.decision,
                                onValueChange = { agendaEntries[idx] = entry.copy(decision = it) },
                                label = { Text("የተላለፈ ውሳኔ") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_agenda_decision_$idx")
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { agendaEntries.add(InspectionAgendaEntry()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_add_agenda_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("ተጨማሪ አጀንዳ ጨምር")
                }
            }

            // ፫. የስብሰባው ሂደት ግምገማ (ሀ, ለ, ሐ)
            InspectionSectionCard(title = "፫. የስብሰባው ሂደት ግምገማ") {
                OutlinedTextField(
                    value = findingStrengths,
                    onValueChange = { findingStrengths = it },
                    label = { Text("ሀ) የታዩ ጥንካሬዎች") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_strengths_input")
                )
                OutlinedTextField(
                    value = findingLegalityGaps,
                    onValueChange = { findingLegalityGaps = it },
                    label = { Text("ለ) በአሠራርና በሕጋዊነት ላይ የታዩ ክፍተቶች") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_legality_gaps_input")
                )
                OutlinedTextField(
                    value = findingExecution,
                    onValueChange = { findingExecution = it },
                    label = { Text("ሐ) የቀደሙ ውሳኔዎችና የዕቅድ አፈጻጸም ሁኔታ") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_execution_eval_input")
                )
            }

            // ፬. የመንስኤ ትንተናና የስጋት ደረጃ ምዘና
            InspectionSectionCard(title = "፬. የመንስኤ ትንተናና የስጋት ደረጃ ምዘና") {
                Text(
                    "ሀ) የመንስኤ ትንተና",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "[ለተስተዋሉ ክፍተቶች ዋና ዋና መንስኤዎች (ለምሳሌ፡ የዝግጅት ማነስ፣ የሰዓት አለመከበር፣ የመረጃ እጥረት ወዘተ)]",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rootCauses,
                    onValueChange = { rootCauses = it },
                    label = { Text("ሀ) የመንስኤ ትንተና") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_root_cause_input")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "ለ/ የስጋት ደረጃ ምዘና",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple("low", "ዝቅተኛ ስጋት", ComplianceEmerald),
                        Triple("medium", "መካከለኛ ስጋት", HeritageGold),
                        Triple("high", "ከፍተኛ ስጋት", AlertCrimson)
                    ).forEach { (code, label, tint) ->
                        val selected = riskRating == code
                        Surface(
                            onClick = { riskRating = code },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insp_risk_$code")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { riskRating = code }
                                )
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // ፭. የማሻሻያ እርምጃዎች (3-column table: ተ.ቁ | የታየ ክፍተት | የማሻሻያ እርምጃ)
            InspectionSectionCard(title = "፭. የማሻሻያ እርምጃዎች") {
                Text(
                    "[የታዩ ክፍተቶችን ለማስተካከል የሚወሰዱ የማሻሻያ እርምጃዎችን በሰንጠረዥ ይመዝግቡ]፡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                actionRows.forEachIndexed { idx, row ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "ተ.ቁ ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (actionRows.size > 1) {
                                    IconButton(
                                        onClick = { actionRows.removeAt(idx) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "ረድፍ አስወግድ",
                                            tint = AlertCrimson
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = row.identifiedGap,
                                onValueChange = { actionRows[idx] = row.copy(identifiedGap = it) },
                                label = { Text("የታየ ክፍተት") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_cap_gap_$idx")
                            )
                            OutlinedTextField(
                                value = row.correctiveAction,
                                onValueChange = { actionRows[idx] = row.copy(correctiveAction = it) },
                                label = { Text("የማሻሻያ እርምጃ") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_cap_action_$idx")
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { actionRows.add(CorrectiveActionRow()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_add_cap_row_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("ረድፍ ጨምር")
                }
            }

            // ፮. ማረጋገጫና ፊርማ
            InspectionSectionCard(title = "፮. ማረጋገጫና ፊርማ") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "ኦዲት ያደረገው/የታዘበው ኦዲተር",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = auditorName,
                            onValueChange = { auditorName = it },
                            label = { Text("ስም") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insp_auditor_name_input")
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = deptHeadName,
                            onValueChange = { deptHeadName = it },
                            label = { Text("ስም") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insp_dept_head_name_input")
                        )
                        OutlinedTextField(
                            value = deptHeadSignatureNote,
                            onValueChange = { deptHeadSignatureNote = it },
                            label = { Text("ፊርማ / ማረጋገጫ") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insp_dept_head_sig_input")
                        )
                    }
                }
            }

            // Submit Button
            Button(
                onClick = {
                    if (auditedDepartment.isBlank()) {
                        validationError = "እባክዎ ኦዲት የተደረገበትን ክፍል ስም ያስገቡ።"
                        return@Button
                    }
                    onSubmit(buildReportObject())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("inspection_form_submit_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    if (isEditing) "የተስተካከለውን ኢንስፔክሽን አስቀምጥ" else "የስብሰባ ኢንስፔክሽን ሪፖርት አስቀምጥ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InspectionSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

fun buildOfficialInspectionSections(
    rep: InspectionReport
): List<Pair<String, List<String>>> {
    val (male, female) = parseGenderAttendanceMeta(rep.venue)
    val scopeLabel = if (rep.auditScopeType == "emergency") "[✓] አስቸኳይ   [ ] መደበኛ" else "[✓] መደበኛ   [ ] አስቸኳይ"
    val quorumLabel = if (rep.quorumMet) "[✓] ተሟልቷል   [ ] አልተሟላም" else "[ ] ተሟልቷል   [✓] አልተሟላም"
    val riskLines = listOf(
        "${if (rep.riskRating == "low") "[✓]" else "[ ]"} ዝቅተኛ ስጋት",
        "${if (rep.riskRating == "medium") "[✓]" else "[ ]"} መካከለኛ ስጋት",
        "${if (rep.riskRating == "high") "[✓]" else "[ ]"} ከፍተኛ ስጋት"
    )
    val agendas = parseInspectionAgendas(rep.approvedAgendas)
    val agendaLines = if (agendas.isEmpty()) {
        listOf("• አጀንዳ አልተመዘገበም።")
    } else {
        agendas.flatMapIndexed { idx, a ->
            val letter = ethiopicLetterForIndex(idx)
            listOf(
                "$letter) የአጀንዳው ርዕስ፡ ${a.topic.ifBlank { "—" }}",
                "   የተደረገ ውይይት፡ ${a.discussion.ifBlank { "—" }}",
                "   የተላለፈ ውሳኔ፡ ${a.decision.ifBlank { "—" }}"
            )
        }
    }
    val capRows = parseInspectionCorrectiveRows(rep.correctiveActions)
    val capLines = mutableListOf("ተ.ቁ | የታየ ክፍተት | የማሻሻያ እርምጃ")
    if (capRows.isEmpty()) {
        capLines.add("1 | — | —")
    } else {
        capRows.forEachIndexed { idx, r ->
            capLines.add("${idx + 1} | ${r.identifiedGap.ifBlank { "—" }} | ${r.correctiveAction.ifBlank { "—" }}")
        }
    }
    return listOf(
        "የሰነድ መግለጫ" to listOf(
            "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!",
            "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን",
            "በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል",
            "የውስጥ ኦዲትና ቁጥጥር አገልግሎት ክፍል",
            "የሰነድ መለያ ቁጥር፡ ${rep.documentRefNo.ifBlank { "—" }} • ቀን፡ ${rep.meetingDate.ifBlank { "—" }} • የኦዲት መጀመሪያ ሰዓት፡ ${rep.auditTime.ifBlank { "—" }}"
        ),
        "፩. አጠቃላይ መረጃ" to listOf(
            "• ኦዲት የተደረገበት ክፍል ስም፡ ${rep.auditedDepartment.ifBlank { rep.meetingTitle }}",
            "• የስብሰባው ዓይነት፡ $scopeLabel",
            "• ምልዓተ ጉባኤው፡ $quorumLabel",
            "• የተሳተፉ አባላት ጠቅላላ ብዛት፡ ${rep.presentCount}    ወንድ፡ $male    ሴት፡ $female"
        ),
        "፪. የስብሰባው አጀንዳዎችና ውይይቶች" to agendaLines,
        "፫. የስብሰባው ሂደት ግምገማ" to listOf(
            "ሀ) የታዩ ጥንካሬዎች፡ ${rep.findingParticipation.ifBlank { "—" }}",
            "ለ) በአሠራርና በሕጋዊነት ላይ የታዩ ክፍተቶች፡ ${rep.findingMinutes.ifBlank { "—" }}",
            "ሐ) የቀደሙ ውሳኔዎችና የዕቅድ አፈጻጸም ሁኔታ፡ ${rep.findingExecution.ifBlank { "—" }}"
        ),
        "፬. የመንስኤ ትንተናና የስጋት ደረጃ ምዘና" to listOf(
            "ሀ) የመንስኤ ትንተና፡ ${rep.rootCauses.ifBlank { "—" }}",
            "ለ/ የስጋት ደረጃ ምዘና፡ ${riskLines.joinToString("   ")}"
        ),
        "፭. የማሻሻያ እርምጃዎች" to capLines,
        "፮. ማረጋገጫና ፊርማ" to listOf(
            "ኦዲት ያደረገው/የታዘበው ኦዲተር — ስም፡ ${rep.auditorNamePlaceholder.ifBlank { "_______________________" }}",
            "ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ — ስም፡ ${rep.chairpersonNamePlaceholder.ifBlank { "_______________________" }}   ፊርማ፡ ${rep.approverTitle.ifBlank { "_______________" }}"
        )
    )
}

fun exportOfficialInspectionPdf(
    context: Context,
    rep: InspectionReport,
    settings: SystemSettings
): Result<android.net.Uri> {
    val safeName = "Meeting_Inspection_FF_${rep.meetingDate.replace(Regex("[^A-Za-z0-9]"), "_").ifBlank { "Report" }}.pdf"
    return MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = safeName,
        reportTitle = "የስብሰባ ኢንስፔክሽን አጠቃላይ ሪፖርት ቅጽ",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = rep.auditorNamePlaceholder.ifBlank { settings.leaderNamePlaceholder },
        sections = buildOfficialInspectionSections(rep)
    )
}

fun exportOfficialInspectionDocx(
    context: Context,
    rep: InspectionReport,
    settings: SystemSettings
): Result<android.net.Uri> {
    val safeName = "Meeting_Inspection_FF_${rep.meetingDate.replace(Regex("[^A-Za-z0-9]"), "_").ifBlank { "Report" }}.docx"
    return MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = safeName,
        reportTitle = "የስብሰባ ኢንስፔክሽን አጠቃላይ ሪፖርት ቅጽ",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = rep.auditorNamePlaceholder.ifBlank { settings.leaderNamePlaceholder },
        sections = buildOfficialInspectionSections(rep)
    )
}

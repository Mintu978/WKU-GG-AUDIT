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
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CorrectiveActionRow(
    val identifiedGap: String = "",
    val correctiveAction: String = "",
    val responsibleParty: String = "",
    val targetDate: String = ""
)

/**
 * Full-screen Official Internal Audit & Inspection Form replicating the exact institutional document:
 * "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ሪፖርት / Comprehensive Internal Audit & Inspection Form"
 * (EOTC Header, Document Control Table, Sections ፩–፮, 5-column CAP Table, and dual Sign-off).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialInspectionFormScreen(
    departments: List<GibiGubaeDepartment>,
    defaultAuditorName: String,
    defaultLeaderName: String,
    existingReport: InspectionReport? = null,
    onDismiss: () -> Unit,
    onSave: (InspectionReport) -> Unit
) {
    BackHandler(onBack = onDismiss)

    val isEditing = existingReport != null

    val todayFormatted = remember {
        EthiopianCalendarUtils.todayFormatted()
    }
    val nowTimeFormatted = remember {
        SimpleDateFormat("hh:mm a", Locale.US).format(Date())
    }

    // Document Control (የሕጋዊ ሰነድ መለያ)
    var documentRefNo by remember(existingReport) {
        mutableStateOf(existingReport?.documentRefNo?.ifBlank { "EOTC/INT-AUDIT/File/2018" } ?: "EOTC/INT-AUDIT/File/2018")
    }
    var auditDate by remember(existingReport) {
        mutableStateOf(existingReport?.meetingDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var auditTime by remember(existingReport) {
        mutableStateOf(existingReport?.auditTime?.ifBlank { nowTimeFormatted } ?: nowTimeFormatted)
    }
    var auditLocation by remember(existingReport) { mutableStateOf(existingReport?.venue ?: "") }

    // Section ፩: General Information
    var auditedDepartment by remember(existingReport) {
        mutableStateOf(
            existingReport?.auditedDepartment?.ifBlank { existingReport.meetingTitle }
                ?: departments.firstOrNull()?.amharicName
                ?: ""
        )
    }
    var auditScopeType by remember(existingReport) {
        mutableStateOf(existingReport?.auditScopeType?.ifBlank { "regular" } ?: "regular")
    }
    var quorumMet by remember(existingReport) { mutableStateOf(existingReport?.quorumMet ?: true) }
    var presentCount by remember(existingReport) {
        mutableStateOf(existingReport?.presentCount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var invitedCount by remember(existingReport) {
        mutableStateOf(existingReport?.invitedCount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var auditorName by remember(existingReport) {
        mutableStateOf(existingReport?.auditorNamePlaceholder?.ifBlank { defaultAuditorName } ?: defaultAuditorName)
    }

    // Section ፪: Audit Objectives & Approved Agendas (1, 2, 3...)
    val agendaItems = remember(existingReport) {
        val parsed = existingReport?.approvedAgendas
            ?.lines()
            ?.map { it.trim().replace(Regex("^\\d+\\.\\s*"), "") }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        mutableStateListOf<String>().apply {
            if (parsed.isNotEmpty()) addAll(parsed) else addAll(listOf("", "", ""))
        }
    }

    // Section ፫: Audit & Inspection Findings (ሀ / ለ / ሐ / መ)
    var findingGovernance by remember(existingReport) { mutableStateOf(existingReport?.findingParticipation ?: "") } // ሀ/
    var findingCompliance by remember(existingReport) { mutableStateOf(existingReport?.findingMinutes ?: "") } // ለ/
    var findingFinancial by remember(existingReport) { mutableStateOf(existingReport?.findingFinancial ?: "") }  // ሐ/
    var findingFollowUp by remember(existingReport) { mutableStateOf(existingReport?.findingExecution ?: "") }   // መ/

    // Section ፬: Root Cause Analysis, Risk Severity & Overall Audit Rating
    var rootCauses by remember(existingReport) { mutableStateOf(existingReport?.rootCauses ?: "") }
    var riskRating by remember(existingReport) { mutableStateOf(existingReport?.riskRating?.ifBlank { "medium" } ?: "medium") }
    var overallAuditRating by remember(existingReport) {
        mutableStateOf(existingReport?.overallAuditRating?.ifBlank { "satisfactory" } ?: "satisfactory")
    }

    // Section ፭: Recommendations & Corrective Actions (5-column Action Plan Table, 3 default rows)
    val actionRows = remember(existingReport) {
        val parsed = existingReport?.correctiveActions
            ?.lines()
            ?.mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isBlank()) return@mapNotNull null
                val parts = trimmed.split("|").map { it.trim() }
                if (parts.size >= 4) {
                    CorrectiveActionRow(
                        identifiedGap = parts.getOrElse(1) { "" },
                        correctiveAction = parts.getOrElse(2) { "" },
                        responsibleParty = parts.getOrElse(3) { "" },
                        targetDate = parts.getOrElse(4) { "" }
                    )
                } else {
                    CorrectiveActionRow(correctiveAction = trimmed)
                }
            }
            .orEmpty()
        mutableStateListOf<CorrectiveActionRow>().apply {
            if (parsed.isNotEmpty()) addAll(parsed)
            else addAll(listOf(CorrectiveActionRow(), CorrectiveActionRow(), CorrectiveActionRow()))
        }
    }

    // Section ፮: Sign-off & Signatures
    var inspectorSignName by remember(existingReport) {
        mutableStateOf(existingReport?.auditorNamePlaceholder?.ifBlank { defaultAuditorName } ?: defaultAuditorName)
    }
    var inspectorTitle by remember(existingReport) {
        mutableStateOf(existingReport?.auditorTitle?.ifBlank { "የውስጥ ኦዲተር" } ?: "የውስጥ ኦዲተር")
    }
    var inspectorSignDate by remember(existingReport) {
        mutableStateOf(existingReport?.auditorSignDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var approverSignName by remember(existingReport, defaultLeaderName) {
        mutableStateOf(
            com.example.data.model.resolveOwnerHeadName(
                existingReport?.chairpersonNamePlaceholder,
                defaultLeaderName
            )
        )
    }
    var approverTitle by remember(existingReport) {
        mutableStateOf(existingReport?.approverTitle?.ifBlank { "የክፍሉ ኃላፊ" } ?: "የክፍሉ ኃላፊ")
    }
    var approverSignDate by remember(existingReport) {
        mutableStateOf(existingReport?.approverSignDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }

    val canSubmit = auditedDepartment.isNotBlank() && auditDate.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (isEditing) "የኢንስፔክሽን ቅጽ ማስተካከያ" else "የውስጥ ኦዲትና ቁጥጥር ሪፖርት",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            if (isEditing) "የተመዘገበ የኢንስፔክሽን ቅጽ ያስተካክሉ" else "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ቅጽ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_inspection_form_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            val agendasSerialized = agendaItems
                                .mapIndexedNotNull { idx, txt -> txt.trim().takeIf { it.isNotEmpty() }?.let { "${idx + 1}. $it" } }
                                .joinToString("\n")
                            val actionsSerialized = actionRows
                                .mapIndexedNotNull { idx, row ->
                                    if (row.identifiedGap.isBlank() && row.correctiveAction.isBlank() && row.responsibleParty.isBlank()) {
                                        null
                                    } else {
                                        "${idx + 1} | ${row.identifiedGap.trim()} | ${row.correctiveAction.trim()} | ${row.responsibleParty.trim()} | ${row.targetDate.trim()}"
                                    }
                                }
                                .joinToString("\n")
                            val scopeLabel = if (auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
                            val pres = presentCount.toLongOrNull() ?: 0L
                            val inv = invitedCount.toLongOrNull() ?: pres
                            onSave(
                                InspectionReport(
                                    documentRefNo = documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/File/2018" },
                                    meetingTitle = "${auditedDepartment.trim()} — $scopeLabel",
                                    meetingDate = auditDate.trim(),
                                    auditTime = auditTime.trim(),
                                    venue = auditLocation.trim(),
                                    auditedDepartment = auditedDepartment.trim(),
                                    auditScopeType = auditScopeType,
                                    invitedCount = inv,
                                    presentCount = pres,
                                    quorumMet = quorumMet,
                                    approvedAgendas = agendasSerialized,
                                    findingParticipation = findingGovernance.trim(),
                                    findingMinutes = findingCompliance.trim(),
                                    findingFinancial = findingFinancial.trim(),
                                    findingExecution = findingFollowUp.trim(),
                                    rootCauses = rootCauses.trim(),
                                    riskRating = riskRating,
                                    overallAuditRating = overallAuditRating,
                                    correctiveActions = actionsSerialized,
                                    auditorNamePlaceholder = inspectorSignName.trim().ifBlank { auditorName.trim() },
                                    auditorTitle = inspectorTitle.trim(),
                                    auditorSignDate = inspectorSignDate.trim(),
                                    chairpersonNamePlaceholder = approverSignName.trim(),
                                    approverTitle = approverTitle.trim(),
                                    approverSignDate = approverSignDate.trim(),
                                    status = existingReport?.status?.ifBlank { "submitted" } ?: "submitted"
                                )
                            )
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("save_official_inspection_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isEditing) "አዘምን" else "መዝግብ")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // --- OFFICIAL 5-LINE INSTITUTIONAL HEADER ---
            PortalCard(accentColor = HeritageGold) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "በሰ/ት/ቤቶች ማ/መምሪያ ማኅበረ ቅዱሳን ወልቂጤ ማዕከል",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የውስጥ ኦዲትና ቁጥጥር አገልግሎት ክፍል",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // --- DOCUMENT CONTROL TABLE ---
            PortalCard {
                Text(
                    text = "የሕጋዊ ሰነድ መለያ እና ዝርዝር መረጃ",
                    style = MaterialTheme.typography.titleSmall,
                    color = HeritageGold,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = documentRefNo,
                    onValueChange = { documentRefNo = it },
                    label = { Text("የሰነድ መለያ ቁጥር") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_doc_ref_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = auditDate,
                        onValueChange = { auditDate = it },
                        label = { Text("የኦዲት/ቁጥጥር ቀን *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_audit_date_input")
                    )
                    OutlinedTextField(
                        value = auditTime,
                        onValueChange = { auditTime = it },
                        label = { Text("የምርመራ ሰዓት") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_audit_time_input")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditLocation,
                    onValueChange = { auditLocation = it },
                    label = { Text("የኦዲት ቦታ") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_audit_location_input")
                )
            }

            // --- FORM TITLE BANNER ---
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ሪፖርት",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // --- SECTION ፩: GENERAL INFORMATION ---
            PortalCard {
                FormSectionHeading("፩. አጠቃላይ መረጃ")
                Spacer(modifier = Modifier.height(8.dp))
                if (departments.isNotEmpty()) {
                    Text(
                        text = "ፈጣን የክፍል ምርጫ:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        departments.forEach { dept ->
                            FilterChip(
                                selected = auditedDepartment == dept.amharicName,
                                onClick = { auditedDepartment = dept.amharicName },
                                label = { Text(dept.amharicName, maxLines = 1) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = auditedDepartment,
                    onValueChange = { auditedDepartment = it },
                    label = { Text("ኦዲት/ቁጥጥር የተደረገበት ክፍል *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_department_input")
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "የስብሰባው/የክዋኔው ዓይነት:",
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = auditScopeType == "regular",
                        onClick = { auditScopeType = "regular" },
                        label = { Text("መደበኛ") },
                        modifier = Modifier.testTag("insp_scope_regular")
                    )
                    FilterChip(
                        selected = auditScopeType == "emergency",
                        onClick = { auditScopeType = "emergency" },
                        label = { Text("አስቸኳይ") },
                        modifier = Modifier.testTag("insp_scope_emergency")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "የምልዓተ ጉባኤ/የአመራር ሁኔታ:",
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = quorumMet,
                        onClick = { quorumMet = true },
                        label = { Text("ተሟልቷል") },
                        modifier = Modifier.testTag("insp_quorum_met")
                    )
                    FilterChip(
                        selected = !quorumMet,
                        onClick = { quorumMet = false },
                        label = { Text("አልተሟላም") },
                        modifier = Modifier.testTag("insp_quorum_not_met")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = presentCount,
                        onValueChange = { presentCount = it.filter(Char::isDigit) },
                        label = { Text("የተገኙ አባላት") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_present_count_input")
                    )
                    OutlinedTextField(
                        value = invitedCount,
                        onValueChange = { invitedCount = it.filter(Char::isDigit) },
                        label = { Text("ጠቅላላ ተጠሪ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insp_invited_count_input")
                    )
                }
                Text(
                    text = "(የተሳታፊዎች ዝርዝር በቃለ ጉባኤው መሠረት)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditorName,
                    onValueChange = {
                        auditorName = it
                        if (inspectorSignName.isBlank()) inspectorSignName = it
                    },
                    label = { Text("ኦዲት ያደረገው/የታዘበው ባለሙያ ስም") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insp_auditor_name_input")
                )
            }

            // --- SECTION ፪: AUDIT OBJECTIVES & APPROVED AGENDAS ---
            PortalCard {
                FormSectionHeading("፪. የስብሰባው/የኦዲቱ ዓላማና የተቃኙ አጀንዳዎች")
                Text(
                    text = "በስብሰባው ወይም በኦዲቱ ወቅት የቀረቡትን ዋና ዋና አጀንዳዎችና ከክፍሉ የዓመት ዕቅድ ጋር ያላቸውን ትስስር ያብራሩ፡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                agendaItems.forEachIndexed { index, value ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { agendaItems[index] = it },
                            label = { Text("${index + 1}. አጀንዳ") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("insp_agenda_$index")
                        )
                        if (agendaItems.size > 1) {
                            IconButton(onClick = { agendaItems.removeAt(index) }) {
                                Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "አጀንዳ አስወግድ", tint = AlertCrimson)
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { agendaItems.add("") },
                    modifier = Modifier.testTag("insp_add_agenda_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ አጀንዳ ጨምር")
                }
            }

            // --- SECTION ፫: AUDIT & INSPECTION FINDINGS (ሀ / ለ / ሐ / መ) ---
            PortalCard {
                FormSectionHeading("፫. የቁጥጥርና የፍተሻ ግኝቶች")
                Text(
                    text = "በቃለ ዓዋዲ ደንብ፣ በቤተ ክርስቲያኗ የበጀት አጠቃቀም መመሪያና መዋቅር መሠረት የታዩ ክፍተቶችና ጥንካሬዎች፡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                FindingFieldBlock(
                    title = "ሀ/ የምልዓተ ጉባኤና የአባላት ተሳትፎ",
                    hint = "የአመራር ተሳትፎ፣ የምልዓተ ጉባኤ ስብሰባዎች አደረጃጀትና የአባላት ተሳትፎ ደረጃ ግምገማ።",
                    value = findingGovernance,
                    onValueChange = { findingGovernance = it },
                    tag = "insp_finding_ha"
                )
                Spacer(modifier = Modifier.height(10.dp))

                FindingFieldBlock(
                    title = "ለ/ የውሳኔዎች ሕጋዊነትና ከቃለ ዓዋዲ ጋር ያለው መጣጣም",
                    hint = "የተላለፉ ውሳኔዎች ከቃለ ዓዋዲና ከቤተ ክርስቲያኗ መመሪያዎች ጋር ያላቸው መጣጣም።",
                    value = findingCompliance,
                    onValueChange = { findingCompliance = it },
                    tag = "insp_finding_le"
                )
                Spacer(modifier = Modifier.height(10.dp))

                FindingFieldBlock(
                    title = "ሐ/ የፋይናንስ፣ የንብረትና የበጀት ነክ ውሳኔዎች",
                    hint = "የሒሳብ መዛግብት ማረጋገጫ፣ የበጀት አጠቃቀም፣ የገቢና ወጪ ሰነዶች እና የንብረት ምዝገባ ሁኔታ።",
                    value = findingFinancial,
                    onValueChange = { findingFinancial = it },
                    tag = "insp_finding_ha2"
                )
                Spacer(modifier = Modifier.height(10.dp))

                FindingFieldBlock(
                    title = "መ/ የቀደሙ ውሳኔዎችና የዕቅድ አፈጻጸም ክትትል",
                    hint = "በቀደሙ የኦዲት ሪፖርቶች የተሰጡ የማሻሻያ ሐሳቦች አፈጻጸም እና የዓመት ዕቅድ ስኬት ደረጃ።",
                    value = findingFollowUp,
                    onValueChange = { findingFollowUp = it },
                    tag = "insp_finding_me"
                )
            }

            // --- SECTION ፬: ROOT CAUSE ANALYSIS, RISK SEVERITY & OVERALL AUDIT RATING ---
            PortalCard {
                FormSectionHeading("፬. የመንስኤ ትንተና፣ የስጋት ደረጃ እና የኦዲት ምዘና")
                Spacer(modifier = Modifier.height(8.dp))

                FindingFieldBlock(
                    title = "ሀ/ የመንስኤ ትንተና",
                    hint = "ለታዩት ድክመቶች ወይም የሥርዓት ግድፈቶች መነሻ የሆኑ ዋና ዋና ምክንያቶች (ለምሳሌ፡ የሰው ኃይል እጥረት፣ የሥልጠና ማነስ፣ የግንዛቤ እጥረት፣ የቁጥጥር ክፍተት)።",
                    value = rootCauses,
                    onValueChange = { rootCauses = it },
                    tag = "insp_root_cause"
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "ለ/ የስጋት ደረጃ ግምገማ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                val riskOptions = listOf(
                    Triple(
                        "high",
                        "ከፍተኛ ስጋት",
                        "በቤተ ክርስቲያኗ መዋቅር፣ ፋይናንስ ወይም ስም ላይ ከፍተኛ ጉዳት የሚያደርስ።"
                    ),
                    Triple(
                        "medium",
                        "መካከለኛ ስጋት",
                        "በአሠራርና ቁጥጥር ላይ ክፍተት የሚፈጥር ነገር ግን በፍጥነት ሊታረም የሚችል።"
                    ),
                    Triple(
                        "low",
                        "ዝቅተኛ ስጋት",
                        "አነስተኛ አስተዳደራዊ ማሻሻያ የሚሻ።"
                    )
                )
                riskOptions.forEach { (key, title, desc) ->
                    val accent = when (key) {
                        "high" -> AlertCrimson
                        "medium" -> HeritageGold
                        else -> ComplianceEmerald
                    }
                    SelectableRatingOptionCard(
                        selected = riskRating == key,
                        title = title,
                        description = desc,
                        accentColor = accent,
                        onClick = { riskRating = key },
                        testTag = "insp_risk_$key"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "ሐ/ አጠቃላይ የኦዲት ምዘና",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                val ratingOptions = listOf(
                    Triple(
                        "satisfactory",
                        "በጣም ጥሩ",
                        "ጠንካራ የውስጥ ቁጥጥርና ሙሉ ተገዢነት ያለው።"
                    ),
                    Triple(
                        "needs_improvement",
                        "ማሻሻያ የሚሻው",
                        "አነስተኛ እና መካከለኛ ክፍተቶች ያሉበት።"
                    ),
                    Triple(
                        "unsatisfactory",
                        "አጥጋቢ ያልሆነ",
                        "አስቸኳይ እርምጃና የከፍተኛ አመራር ጣልቃ ገብነት የሚፈልግ።"
                    )
                )
                ratingOptions.forEach { (key, title, desc) ->
                    val accent = when (key) {
                        "satisfactory" -> ComplianceEmerald
                        "needs_improvement" -> HeritageGold
                        else -> AlertCrimson
                    }
                    SelectableRatingOptionCard(
                        selected = overallAuditRating == key,
                        title = title,
                        description = desc,
                        accentColor = accent,
                        onClick = { overallAuditRating = key },
                        testTag = "insp_rating_$key"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            // --- SECTION ፭: RECOMMENDATIONS & CORRECTIVE ACTIONS (5-COLUMN TABLE) ---
            PortalCard {
                FormSectionHeading("፭. የተሰጡ ድምዳሜዎችና የማሻሻያ ሐሳቦች")
                Text(
                    text = "ለታዩት ክፍተቶች መፍትሔ ይሆኑ ዘንድ በኦዲት ክፍሉ የተሰጡ አስተዳደራዊና መንፈሳዊ መመሪያዎች፡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                actionRows.forEachIndexed { idx, row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ተ.ቁ ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = HeritageGold
                                )
                                if (actionRows.size > 1) {
                                    IconButton(
                                        onClick = { actionRows.removeAt(idx) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "ረድፍ አስወግድ", tint = AlertCrimson, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = row.identifiedGap,
                                onValueChange = { actionRows[idx] = row.copy(identifiedGap = it) },
                                label = { Text("የታየ ክፍተት") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_cap_gap_$idx")
                            )
                            OutlinedTextField(
                                value = row.correctiveAction,
                                onValueChange = { actionRows[idx] = row.copy(correctiveAction = it) },
                                label = { Text("የማሻሻያ እርምጃ") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("insp_cap_action_$idx")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = row.responsibleParty,
                                    onValueChange = { actionRows[idx] = row.copy(responsibleParty = it) },
                                    label = { Text("ኃላፊነቱ የተጣለበት አካል") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("insp_cap_resp_$idx")
                                )
                                OutlinedTextField(
                                    value = row.targetDate,
                                    onValueChange = { actionRows[idx] = row.copy(targetDate = it) },
                                    label = { Text("የጊዜ ገደብ") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("insp_cap_date_$idx")
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { actionRows.add(CorrectiveActionRow()) },
                    modifier = Modifier.testTag("insp_add_cap_row_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ የማሻሻያ ረድፍ ጨምር")
                }
            }

            // --- SECTION ፮: SIGN-OFF & SIGNATURES ---
            PortalCard(accentColor = HeritageGold) {
                FormSectionHeading("፮. ማረጋገጫና ፊርማ")
                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "ሪፖርቱን ያዘጋጀው ኦዲተር/ተቆጣጣሪ",
                            style = MaterialTheme.typography.titleSmall,
                            color = HeritageGold,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = inspectorSignName,
                            onValueChange = { inspectorSignName = it },
                            label = { Text("ስም") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = inspectorTitle,
                            onValueChange = { inspectorTitle = it },
                            label = { Text("ማዕረግ/ኃላፊነት") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "ፊርማ: ________________________",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = inspectorSignDate,
                            onValueChange = { inspectorSignDate = it },
                            label = { Text("ቀን") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ",
                            style = MaterialTheme.typography.titleSmall,
                            color = HeritageGold,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = approverSignName,
                            onValueChange = { approverSignName = it },
                            label = { Text("ስም") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = approverTitle,
                            onValueChange = { approverTitle = it },
                            label = { Text("ማዕረግ/ኃላፊነት") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "ፊርማ: ________________________",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = approverSignDate,
                            onValueChange = { approverSignDate = it },
                            label = { Text("ቀን") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Bottom submit CTA
            Button(
                onClick = {
                    val agendasSerialized = agendaItems
                        .mapIndexedNotNull { idx, txt -> txt.trim().takeIf { it.isNotEmpty() }?.let { "${idx + 1}. $it" } }
                        .joinToString("\n")
                    val actionsSerialized = actionRows
                        .mapIndexedNotNull { idx, row ->
                            if (row.identifiedGap.isBlank() && row.correctiveAction.isBlank() && row.responsibleParty.isBlank()) {
                                null
                            } else {
                                "${idx + 1} | ${row.identifiedGap.trim()} | ${row.correctiveAction.trim()} | ${row.responsibleParty.trim()} | ${row.targetDate.trim()}"
                            }
                        }
                        .joinToString("\n")
                    val scopeLabel = if (auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
                    val pres = presentCount.toLongOrNull() ?: 0L
                    val inv = invitedCount.toLongOrNull() ?: pres
                    onSave(
                        InspectionReport(
                            documentRefNo = documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/File/2018" },
                            meetingTitle = "${auditedDepartment.trim()} — $scopeLabel",
                            meetingDate = auditDate.trim(),
                            auditTime = auditTime.trim(),
                            venue = auditLocation.trim(),
                            auditedDepartment = auditedDepartment.trim(),
                            auditScopeType = auditScopeType,
                            invitedCount = inv,
                            presentCount = pres,
                            quorumMet = quorumMet,
                            approvedAgendas = agendasSerialized,
                            findingParticipation = findingGovernance.trim(),
                            findingMinutes = findingCompliance.trim(),
                            findingFinancial = findingFinancial.trim(),
                            findingExecution = findingFollowUp.trim(),
                            rootCauses = rootCauses.trim(),
                            riskRating = riskRating,
                            overallAuditRating = overallAuditRating,
                            correctiveActions = actionsSerialized,
                            auditorNamePlaceholder = inspectorSignName.trim().ifBlank { auditorName.trim() },
                            auditorTitle = inspectorTitle.trim(),
                            auditorSignDate = inspectorSignDate.trim(),
                            chairpersonNamePlaceholder = approverSignName.trim(),
                            approverTitle = approverTitle.trim(),
                            approverSignDate = approverSignDate.trim(),
                            status = existingReport?.status?.ifBlank { "submitted" } ?: "submitted"
                        )
                    )
                },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_official_inspection_bottom_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isEditing) "ለውጡን አስቀምጥ" else "የኦዲት ሪፖርቱን መዝግብ")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FormSectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = HeritageGold
    )
}

@Composable
private fun FindingFieldBlock(
    title: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(text = hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            minLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
        )
    }
}

@Composable
private fun SelectableRatingOptionCard(
    selected: Boolean,
    title: String,
    description: String,
    accentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Builds structured pure-Amharic sections for both PDF and Word (.docx) export of an InspectionReport.
 */
private fun buildOfficialInspectionSections(
    rep: InspectionReport,
    ownerHeadName: String = ""
): List<Pair<String, List<String>>> {
    val scopeLabel = if (rep.auditScopeType == "emergency") "አስቸኳይ" else "መደበኛ"
    val overallLabel = when (rep.overallAuditRating) {
        "satisfactory" -> "በጣም ጥሩ"
        "needs_improvement" -> "ማሻሻያ የሚሻው"
        "unsatisfactory" -> "አጥጋቢ ያልሆነ"
        else -> rep.overallAuditRating
    }
    val riskLabel = when (rep.riskRating.lowercase()) {
        "high" -> "ከፍተኛ"
        "medium" -> "መካከለኛ"
        "low" -> "ዝቅተኛ"
        else -> rep.riskRating
    }
    return listOf(
        "የሕጋዊ ሰነድ መለያ" to listOf(
            "የሰነድ መለያ ቁጥር፡ ${rep.documentRefNo.ifBlank { "ኢ/ኦ/ተ/ቤ/ክ/ኦዲት/2018" }}",
            "የኦዲት/ቁጥጥር ቀን፡ ${rep.meetingDate} • የምርመራ ሰዓት፡ ${rep.auditTime}",
            "የኦዲት ቦታ፡ ${rep.venue}"
        ),
        "፩. አጠቃላይ መረጃ" to listOf(
            "ኦዲት የተደረገበት ክፍል፡ ${rep.auditedDepartment.ifBlank { rep.meetingTitle }}",
            "የስብሰባው/የክዋኔው ዓይነት፡ $scopeLabel",
            "ምልዓተ ጉባኤ፡ ${if (rep.quorumMet) "ተሟልቷል" else "አልተሟላም"}",
            "የተገኙ አባላት ብዛት፡ ${rep.presentCount} / ${rep.invitedCount}",
            "ኦዲት ያደረገው ባለሙያ፡ ${rep.auditorNamePlaceholder}"
        ),
        "፪. የስብሰባው/የኦዲቱ ዓላማና የተቃኙ አጀንዳዎች" to listOf(
            rep.approvedAgendas.ifBlank { "—" }
        ),
        "፫. የቁጥጥርና የፍተሻ ግኝቶች" to listOf(
            "ሀ/ የምልዓተ ጉባኤና የአባላት ተሳትፎ፡ ${rep.findingParticipation.ifBlank { "—" }}",
            "ለ/ የውሳኔዎች ሕጋዊነትና ቃለ ዓዋዲ፡ ${rep.findingMinutes.ifBlank { "—" }}",
            "ሐ/ የፋይናንስ፣ ንብረትና በጀት፡ ${rep.findingFinancial.ifBlank { "—" }}",
            "መ/ የቀደሙ ውሳኔዎችና ዕቅድ አፈጻጸም፡ ${rep.findingExecution.ifBlank { "—" }}"
        ),
        "፬. የመንስኤ ትንተና፣ የስጋት ደረጃ እና የኦዲት ምዘና" to listOf(
            "ሀ/ የመንስኤ ትንተና፡ ${rep.rootCauses.ifBlank { "—" }}",
            "ለ/ የስጋት ደረጃ፡ $riskLabel",
            "ሐ/ አጠቃላይ የኦዲት ምዘና፡ $overallLabel"
        ),
        "፭. የተሰጡ ድምዳሜዎችና የማሻሻያ ሐሳቦች" to listOf(
            "ተ.ቁ | የተለየ ክፍተት | የማስተካከያ እርምጃ | ኃላፊነት ያለበት አካል | የጊዜ ገደብ",
            rep.correctiveActions.ifBlank { "—" }
        ),
        "፮. ማረጋገጫና ፊርማ" to listOf(
            "ያዘጋጀው ኦዲተር፡ ${rep.auditorNamePlaceholder} (${rep.auditorTitle}) • ቀን፡ ${rep.auditorSignDate}",
            "ያረጋገጠው የክፍሉ ኃላፊ፡ ${com.example.data.model.resolveOwnerHeadName(rep.chairpersonNamePlaceholder, ownerHeadName)} (${rep.approverTitle}) • ቀን፡ ${rep.approverSignDate}"
        )
    )
}

/**
 * Exports an InspectionReport to a structured PDF matching all 6 sections of the official document.
 */
fun exportOfficialInspectionPdf(
    context: Context,
    rep: InspectionReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = "Official_Inspection_${rep.meetingDate}_${rep.id.take(5)}",
        reportTitle = "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ሪፖርት — ${rep.auditedDepartment.ifBlank { rep.meetingTitle }}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildOfficialInspectionSections(rep, settings.leaderNamePlaceholder)
    )
}

/**
 * Exports an InspectionReport to a formatted Word (.docx) document matching all 6 official sections.
 */
fun exportOfficialInspectionDocx(
    context: Context,
    rep: InspectionReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = "Official_Inspection_${rep.meetingDate}_${rep.id.take(5)}",
        reportTitle = "የውስጥ ኦዲትና ቁጥጥር አጠቃላይ ሪፖርት — ${rep.auditedDepartment.ifBlank { rep.meetingTitle }}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildOfficialInspectionSections(rep, settings.leaderNamePlaceholder)
    )
}

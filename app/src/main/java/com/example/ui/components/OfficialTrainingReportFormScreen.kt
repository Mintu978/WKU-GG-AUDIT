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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.SystemSettings
import com.example.data.model.TrainingReport
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.ExportAttachment
import com.example.utils.MediaAndExportUtils

/**
 * Full-screen editable form for "የስልጠና ሪፖርት" inside Operations Audit (ክዋኔ ኦዲት).
 * Supports automatic Ethiopian Calendar dating, 10 departments + ጽሕፈት ቤት organizer selection,
 * attendance tracking, audit evaluation, scanned photo attachment, and PDF/Word export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialTrainingReportFormScreen(
    departments: List<GibiGubaeDepartment>,
    settings: SystemSettings,
    defaultAuditorName: String,
    existingReport: TrainingReport? = null,
    onDismiss: () -> Unit,
    onSave: (TrainingReport) -> Unit
) {
    BackHandler(onBack = onDismiss)

    val todayFormatted = remember { EthiopianCalendarUtils.todayFormatted() }
    val ethYear = remember { EthiopianCalendarUtils.today().year }

    // 10 Official Departments + ጽሕፈት ቤት
    val organizerOptions = remember(departments) {
        buildList {
            departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
                ?.let { add(it.amharicName) }
                ?: add("ጽሕፈት ቤት")
            addAll(
                departments
                    .filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
                    .sortedBy { it.sortOrder }
                    .map { it.amharicName }
            )
            add("የግቢ ጉባኤው ጠቅላላ አገልግሎት")
        }.distinct()
    }

    var documentRefNo by remember(existingReport) {
        mutableStateOf(
            existingReport?.documentRefNo?.ifBlank { "ወዩግጉ/ኦዲት/ስልጠና/0001/$ethYear" }
                ?: "ወዩግጉ/ኦዲት/ስልጠና/0001/$ethYear"
        )
    }
    var trainingTitle by remember(existingReport) { mutableStateOf(existingReport?.trainingTitle ?: "") }
    var trainingDate by remember(existingReport) {
        mutableStateOf(existingReport?.trainingDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var trainingDuration by remember(existingReport) { mutableStateOf(existingReport?.trainingDuration ?: "") }
    var venue by remember(existingReport) { mutableStateOf(existingReport?.venue ?: "") }
    var organizerDepartment by remember(existingReport, organizerOptions) {
        mutableStateOf(
            existingReport?.organizerDepartment?.ifBlank { organizerOptions.firstOrNull().orEmpty() }
                ?: organizerOptions.firstOrNull().orEmpty()
        )
    }
    var deptDropdownExpanded by remember { mutableStateOf(false) }
    var trainerName by remember(existingReport) { mutableStateOf(existingReport?.trainerName ?: "") }
    var targetAudience by remember(existingReport) { mutableStateOf(existingReport?.targetAudience ?: "") }
    var maleCountStr by remember(existingReport) {
        mutableStateOf(existingReport?.maleParticipants?.takeIf { it > 0L }?.toString() ?: "")
    }
    var femaleCountStr by remember(existingReport) {
        mutableStateOf(existingReport?.femaleParticipants?.takeIf { it > 0L }?.toString() ?: "")
    }
    var trainingObjectives by remember(existingReport) { mutableStateOf(existingReport?.trainingObjectives ?: "") }
    var topicsCovered by remember(existingReport) { mutableStateOf(existingReport?.topicsCovered ?: "") }
    var auditEvaluation by remember(existingReport) { mutableStateOf(existingReport?.auditEvaluation ?: "") }
    var strengths by remember(existingReport) { mutableStateOf(existingReport?.strengths ?: "") }
    var gapsAndChallenges by remember(existingReport) { mutableStateOf(existingReport?.gapsAndChallenges ?: "") }
    var recommendations by remember(existingReport) { mutableStateOf(existingReport?.recommendations ?: "") }
    var overallRating by remember(existingReport) {
        mutableStateOf(existingReport?.overallRating?.ifBlank { "good" } ?: "good")
    }
    var attachmentBase64 by remember(existingReport) { mutableStateOf(existingReport?.attachmentBase64 ?: "") }
    var auditorName by remember(existingReport) {
        mutableStateOf(existingReport?.auditorName?.ifBlank { defaultAuditorName } ?: defaultAuditorName)
    }
    var approverName by remember(existingReport, settings.leaderNamePlaceholder) {
        mutableStateOf(
            com.example.data.model.resolveOwnerHeadName(
                existingReport?.approverName,
                settings.leaderNamePlaceholder
            )
        )
    }

    val maleCount = maleCountStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val femaleCount = femaleCountStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val totalParticipants = maleCount + femaleCount

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingReport == null) "አዲስ የስልጠና ሪፖርት" else "የስልጠና ሪፖርት ማስተካከያ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (trainingTitle.isNotBlank()) {
                                onSave(
                                    TrainingReport(
                                        id = existingReport?.id.orEmpty(),
                                        documentRefNo = documentRefNo.trim().ifBlank { "ወዩግጉ/ኦዲት/ስልጠና/0001/$ethYear" },
                                        trainingTitle = trainingTitle.trim(),
                                        trainingDate = trainingDate.trim().ifBlank { todayFormatted },
                                        trainingDuration = trainingDuration.trim(),
                                        venue = venue.trim(),
                                        organizerDepartment = organizerDepartment.trim(),
                                        trainerName = trainerName.trim(),
                                        targetAudience = targetAudience.trim(),
                                        maleParticipants = maleCount,
                                        femaleParticipants = femaleCount,
                                        trainingObjectives = trainingObjectives.trim(),
                                        topicsCovered = topicsCovered.trim(),
                                        auditEvaluation = auditEvaluation.trim(),
                                        strengths = strengths.trim(),
                                        gapsAndChallenges = gapsAndChallenges.trim(),
                                        recommendations = recommendations.trim(),
                                        overallRating = overallRating,
                                        attachmentBase64 = attachmentBase64,
                                        auditorName = auditorName.trim(),
                                        approverName = approverName.trim(),
                                        createdBy = existingReport?.createdBy.orEmpty(),
                                        createdAt = existingReport?.createdAt
                                    )
                                )
                            }
                        },
                        enabled = trainingTitle.isNotBlank(),
                        modifier = Modifier.testTag("save_training_report_action")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("አስቀምጥ")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Official Header Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AuditSapphire.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = "በኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተ ክርስቲያን በሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ — የኦዲትና ኢንስፔክሽን ክፍል",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የስልጠና ሪፖርት ቅጽ (ክዋኔ ኦዲት)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የዕለቱ ቀን (ኢት.)፡ ${EthiopianCalendarUtils.todayWithDayOfWeek()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeritageGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Section ፩: General Training Information
            PortalCard(accentColor = AuditSapphire) {
                Text(
                    text = "፩. የስልጠናው አጠቃላይ መረጃ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = trainingTitle,
                    onValueChange = { trainingTitle = it },
                    label = { Text("የስልጠናው ርዕስ *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("training_report_title_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = documentRefNo,
                        onValueChange = { documentRefNo = it },
                        label = { Text("የሰነድ ቁጥር") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = trainingDate,
                        onValueChange = { trainingDate = it },
                        label = { Text("የስልጠና ቀን (ኢት.)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = organizerDepartment,
                        onValueChange = { organizerDepartment = it },
                        label = { Text("አዘጋጅ ክፍል / ጽሕፈት ቤት") },
                        trailingIcon = {
                            IconButton(onClick = { deptDropdownExpanded = !deptDropdownExpanded }) {
                                Icon(
                                    imageVector = if (deptDropdownExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "ክፍል ምረጥ"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = deptDropdownExpanded,
                        onDismissRequest = { deptDropdownExpanded = false }
                    ) {
                        organizerOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    organizerDepartment = option
                                    deptDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = trainingDuration,
                        onValueChange = { trainingDuration = it },
                        label = { Text("የፈጀው ጊዜ / ሰዓት") },
                        placeholder = { Text("ለምሳሌ፡ 3 ሰዓት / 2 ቀን") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = venue,
                        onValueChange = { venue = it },
                        label = { Text("የስልጠና ቦታ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = trainerName,
                        onValueChange = { trainerName = it },
                        label = { Text("የአሰልጣኙ ስም") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetAudience,
                        onValueChange = { targetAudience = it },
                        label = { Text("ተሳታፊዎች / ባች") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = maleCountStr,
                        onValueChange = { raw -> maleCountStr = raw.filter { it.isDigit() } },
                        label = { Text("ወንድ ተሳታፊ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = femaleCountStr,
                        onValueChange = { raw -> femaleCountStr = raw.filter { it.isDigit() } },
                        label = { Text("ሴት ተሳታፊ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = ComplianceEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("ድምር", style = MaterialTheme.typography.labelSmall, color = ComplianceEmerald)
                            Text(
                                text = "$totalParticipants",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                        }
                    }
                }
            }

            // Section ፪: Training Content & Objectives
            PortalCard(accentColor = HeritageGold) {
                Text(
                    text = "፪. የስልጠናው ዓላማ እና የተዳሰሱ ርዕሰ ጉዳዮች",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HeritageGold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = trainingObjectives,
                    onValueChange = { trainingObjectives = it },
                    label = { Text("የስልጠናው ዋና ዓላማ") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = topicsCovered,
                    onValueChange = { topicsCovered = it },
                    label = { Text("በስልጠናው የተሰጡ ዋና ዋና ርዕሰ ጉዳዮች") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፫: Audit & Inspection Evaluation
            PortalCard(accentColor = ComplianceEmerald) {
                Text(
                    text = "፫. የኦዲትና ኢንስፔክሽን ግምገማ እና ግብረ-መልስ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ComplianceEmerald
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditEvaluation,
                    onValueChange = { auditEvaluation = it },
                    label = { Text("የኦዲት ክፍል አጠቃላይ ግምገማ (ሰዓት፣ ሥርዓት፣ ውጤታማነት)") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = strengths,
                    onValueChange = { strengths = it },
                    label = { Text("የታዩ ጠንካራ ጎኖች") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = gapsAndChallenges,
                    onValueChange = { gapsAndChallenges = it },
                    label = { Text("የታዩ ክፍተቶችና ተግዳሮቶች") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = recommendations,
                    onValueChange = { recommendations = it },
                    label = { Text("ለቀጣይ ስልጠናዎች የተሰጡ የማሻሻያ ምክረ ሐሳቦች") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "አጠቃላይ የስልጠናው ምዘና ደረጃ፡",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        Triple("excellent", "እጅግ በጣም ጥሩ", ComplianceEmerald),
                        Triple("good", "ጥሩ / አጥጋቢ", AuditSapphire),
                        Triple("needs_improvement", "ማሻሻያ የሚሻው", AlertCrimson)
                    ).forEach { (code, label, accent) ->
                        val selected = overallRating == code
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable { overallRating = code }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Section ፬: Scanned Attendance / Evidence Photo & Signatures
            PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
                Text(
                    text = "፬. የተያያዘ የስልጠና ማስረጃ (ፎቶ/አቴንዳንስ) እና ማረጋገጫ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                PhotoAttachmentPicker(
                    label = "የስልጠና ፎቶ / የአቴንዳንስ ሰነድ አያይዝ",
                    base64Image = attachmentBase64,
                    onImagePicked = { attachmentBase64 = it },
                    testTag = "training_report_photo_picker"
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = auditorName,
                        onValueChange = { auditorName = it },
                        label = { Text("ሪፖርቱን ያዘጋጀው ኦዲተር") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = approverName,
                        onValueChange = { approverName = it },
                        label = { Text("ያረጋገጠው ኃላፊ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    if (trainingTitle.isNotBlank()) {
                        onSave(
                            TrainingReport(
                                id = existingReport?.id.orEmpty(),
                                documentRefNo = documentRefNo.trim().ifBlank { "ወዩግጉ/ኦዲት/ስልጠና/0001/$ethYear" },
                                trainingTitle = trainingTitle.trim(),
                                trainingDate = trainingDate.trim().ifBlank { todayFormatted },
                                trainingDuration = trainingDuration.trim(),
                                venue = venue.trim(),
                                organizerDepartment = organizerDepartment.trim(),
                                trainerName = trainerName.trim(),
                                targetAudience = targetAudience.trim(),
                                maleParticipants = maleCount,
                                femaleParticipants = femaleCount,
                                trainingObjectives = trainingObjectives.trim(),
                                topicsCovered = topicsCovered.trim(),
                                auditEvaluation = auditEvaluation.trim(),
                                strengths = strengths.trim(),
                                gapsAndChallenges = gapsAndChallenges.trim(),
                                recommendations = recommendations.trim(),
                                overallRating = overallRating,
                                attachmentBase64 = attachmentBase64,
                                auditorName = auditorName.trim(),
                                approverName = approverName.trim(),
                                createdBy = existingReport?.createdBy.orEmpty(),
                                createdAt = existingReport?.createdAt
                            )
                        )
                    }
                },
                enabled = trainingTitle.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_training_report_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (existingReport == null) "የስልጠና ሪፖርት አስቀምጥ" else "ማሻሻያውን አስቀምጥ")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

fun trainingRatingAmharic(rating: String): String = when (rating) {
    "excellent" -> "እጅግ በጣም ጥሩ"
    "needs_improvement" -> "ማሻሻያ የሚሻው"
    else -> "ጥሩ / አጥጋቢ"
}

private fun buildTrainingReportExportSections(
    report: TrainingReport,
    ownerHeadName: String = ""
): List<Pair<String, List<String>>> {
    val total = report.maleParticipants + report.femaleParticipants
    return listOf(
        "፩. የስልጠናው አጠቃላይ መረጃ" to listOf(
            "የሰነድ ቁጥር፡ ${report.documentRefNo.ifBlank { "—" }} • ቀን (ኢት.)፡ ${report.trainingDate.ifBlank { EthiopianCalendarUtils.todayFormatted() }}",
            "የስልጠናው ርዕስ፡ ${report.trainingTitle}",
            "አዘጋጅ ክፍል / ጽሕፈት ቤት፡ ${report.organizerDepartment.ifBlank { "—" }} • የስልጠና ቦታ፡ ${report.venue.ifBlank { "—" }}",
            "የአሰልጣኙ ስም፡ ${report.trainerName.ifBlank { "—" }} • የፈጀው ጊዜ፡ ${report.trainingDuration.ifBlank { "—" }}",
            "ተሳታፊዎች / ባች፡ ${report.targetAudience.ifBlank { "—" }} • ወንድ፡ ${report.maleParticipants} | ሴት፡ ${report.femaleParticipants} | ጠቅላላ ድምር፡ $total"
        ),
        "፪. የስልጠናው ዓላማ እና የተዳሰሱ ርዕሰ ጉዳዮች" to listOf(
            "ዋና ዓላማ፡ ${report.trainingObjectives.ifBlank { "—" }}",
            "የተዳሰሱ ርዕሰ ጉዳዮች፡ ${report.topicsCovered.ifBlank { "—" }}"
        ),
        "፫. የኦዲትና ኢንስፔክሽን ግምገማ እና ግብረ-መልስ" to listOf(
            "አጠቃላይ ምዘና ደረጃ፡ ${trainingRatingAmharic(report.overallRating)}",
            "የኦዲት ክፍል ግምገማ፡ ${report.auditEvaluation.ifBlank { "—" }}",
            "ጠንካራ ጎኖች፡ ${report.strengths.ifBlank { "—" }}",
            "ክፍተቶችና ተግዳሮቶች፡ ${report.gapsAndChallenges.ifBlank { "—" }}",
            "የማሻሻያ ምክረ ሐሳቦች፡ ${report.recommendations.ifBlank { "—" }}"
        ),
        "፬. ማረጋገጫ እና ፊርማ" to listOf(
            "ሪፖርቱን ያዘጋጀው ኦዲተር፡ ${report.auditorName.ifBlank { "—" }} • ፊርማ፡ ____________",
            "ያረጋገጠው የክፍሉ ኃላፊ፡ ${com.example.data.model.resolveOwnerHeadName(report.approverName, ownerHeadName).ifBlank { "—" }} • ፊርማ፡ ____________"
        )
    )
}

private fun buildTrainingReportAttachments(report: TrainingReport): List<ExportAttachment> =
    if (report.attachmentBase64.isNotBlank()) {
        listOf(
            ExportAttachment(
                label = "የስልጠና ሪፖርት ማስረጃ — ${report.trainingTitle}",
                category = "የስልጠና ሪፖርት (ክዋኔ ኦዲት)",
                dateLabel = report.trainingDate.ifBlank { EthiopianCalendarUtils.todayFormatted() },
                fileName = "training_evidence_${report.id.ifBlank { "new" }}.jpg",
                base64Image = report.attachmentBase64,
                notes = "${report.organizerDepartment} • ድምር ተሳታፊዎች ${report.maleParticipants + report.femaleParticipants}"
            )
        )
    } else emptyList()

fun exportTrainingReportPdf(context: Context, report: TrainingReport, settings: SystemSettings) {
    val ownerHead = com.example.data.model.resolveOwnerHeadName(report.approverName, settings.leaderNamePlaceholder)
    MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = "WKU_Training_Report_${report.documentRefNo.replace("/", "_")}.pdf",
        reportTitle = "የስልጠና ሪፖርት — ${report.trainingTitle}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = ownerHead,
        sections = buildTrainingReportExportSections(report, ownerHead),
        attachments = buildTrainingReportAttachments(report)
    )
}

fun exportTrainingReportDocx(context: Context, report: TrainingReport, settings: SystemSettings) {
    val ownerHead = com.example.data.model.resolveOwnerHeadName(report.approverName, settings.leaderNamePlaceholder)
    MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = "WKU_Training_Report_${report.documentRefNo.replace("/", "_")}.docx",
        reportTitle = "የስልጠና ሪፖርት — ${report.trainingTitle}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = ownerHead,
        sections = buildTrainingReportExportSections(report, ownerHead),
        attachments = buildTrainingReportAttachments(report)
    )
}

package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.data.model.CourseInspectionReport
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils

/**
 * Full-screen editable form for "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት"
 * matching the official WKU Gibi Gubae Course Inspection Report template.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialCourseInspectionFormScreen(
    settings: SystemSettings,
    defaultAuditorName: String,
    existingReport: CourseInspectionReport? = null,
    onDismiss: () -> Unit,
    onSave: (CourseInspectionReport) -> Unit
) {
    BackHandler(onBack = onDismiss)

    val todayFormatted = remember {
        EthiopianCalendarUtils.todayFormatted()
    }

    var documentRefNo by remember(existingReport) {
        mutableStateOf(existingReport?.documentRefNo?.ifBlank { "ወዩግጉ/ኦዲት/ኮርስ/0001/2019" } ?: "ወዩግጉ/ኦዲት/ኮርስ/0001/2019")
    }
    var reportDate by remember(existingReport) {
        mutableStateOf(existingReport?.reportDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var sessionTimeRange by remember(existingReport) {
        mutableStateOf(existingReport?.sessionTimeRange ?: "")
    }
    var maleCountStr by remember(existingReport) {
        mutableStateOf(existingReport?.maleStudentCount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var femaleCountStr by remember(existingReport) {
        mutableStateOf(existingReport?.femaleStudentCount?.takeIf { it > 0L }?.toString() ?: "")
    }
    var courseTitle by remember(existingReport) { mutableStateOf(existingReport?.courseTitle ?: "") }
    var teacherName by remember(existingReport) { mutableStateOf(existingReport?.teacherName ?: "") }
    var batchName by remember(existingReport) { mutableStateOf(existingReport?.batchName ?: "") }

    // Section ፩
    var auditObjective by remember(existingReport) {
        mutableStateOf(
            existingReport?.auditObjective?.ifBlank {
                "የትምህርት መርሃግብሩ በቤተ ክርስቲያን ሥርዓት፣ ሕግጋትና አጽደቀችው ሥርዓተ ትምህርት መሠረት መመራቱን ማረጋገጥ።"
            } ?: "የትምህርት መርሃግብሩ በቤተ ክርስቲያን ሥርዓት፣ ሕግጋትና አጽደቀችው ሥርዓተ ትምህርት መሠረት መመራቱን ማረጋገጥ።"
        )
    }
    var auditScope by remember(existingReport) {
        mutableStateOf(
            existingReport?.auditScope?.ifBlank {
                "የትምህርት ክፍለ ጊዜያት፣ የመምህራን ዝግጅት፣ የተማሪዎች መገኘትና የትምህርት መሳሪያዎች አቅርቦት።"
            } ?: "የትምህርት ክፍለ ጊዜያት፣ የመምህራን ዝግጅት፣ የተማሪዎች መገኘትና የትምህርት መሳሪያዎች አቅርቦት።"
        )
    }

    // Section ፪
    var findingSchedule by remember(existingReport) { mutableStateOf(existingReport?.findingScheduleCompliance ?: "") }
    var findingDogma by remember(existingReport) { mutableStateOf(existingReport?.findingDogmaAlignment ?: "") }
    var findingTeacher by remember(existingReport) { mutableStateOf(existingReport?.findingTeacherPreparedness ?: "") }
    var findingMaterials by remember(existingReport) { mutableStateOf(existingReport?.findingMaterialsQuality ?: "") }
    var findingBylaws by remember(existingReport) { mutableStateOf(existingReport?.findingBylawCompliance ?: "") }

    // Section ፫
    var rootCauseOne by remember(existingReport) { mutableStateOf(existingReport?.rootCauseOne ?: "") }
    var rootCauseTwo by remember(existingReport) { mutableStateOf(existingReport?.rootCauseTwo ?: "") }
    var riskRating by remember(existingReport) { mutableStateOf(existingReport?.riskRating?.ifBlank { "low" } ?: "low") }

    // Section ፬
    var feedbackStrengths by remember(existingReport) { mutableStateOf(existingReport?.feedbackStrengths ?: "") }
    var feedbackGaps by remember(existingReport) { mutableStateOf(existingReport?.feedbackGaps ?: "") }
    var feedbackRecommendations by remember(existingReport) { mutableStateOf(existingReport?.feedbackRecommendations ?: "") }

    // Section ፭
    var auditorName by remember(existingReport) {
        mutableStateOf(existingReport?.auditorName?.ifBlank { defaultAuditorName } ?: defaultAuditorName)
    }
    var auditorDate by remember(existingReport) {
        mutableStateOf(existingReport?.auditorDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var approverName by remember(existingReport, settings.leaderNamePlaceholder) {
        mutableStateOf(
            com.example.data.model.resolveOwnerHeadName(
                existingReport?.approverName,
                settings.leaderNamePlaceholder
            )
        )
    }
    var approverDate by remember(existingReport) {
        mutableStateOf(existingReport?.approverDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingReport == null) {
                            "አዲስ የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት"
                        } else {
                            "የኮርስ ኢንስፔክሽን ሪፖርት አስተካክል"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("course_inspection_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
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
            PortalCard(accentColor = HeritageGold) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "በስመ አብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን።",
                        style = MaterialTheme.typography.labelLarge,
                        color = HeritageGold,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ የኦዲትና ኢንስፔክሽን አገልግሎት ክፍል",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Metadata
            PortalCard {
                Text("የኢንስፔክሽን እና የኦዲት መረጃ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = documentRefNo,
                        onValueChange = { documentRefNo = it },
                        label = { Text("የማጣቀሻ ቁጥር") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = reportDate,
                        onValueChange = { reportDate = it },
                        label = { Text("ቀን") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = courseTitle,
                    onValueChange = { courseTitle = it },
                    label = { Text("የኮርሱ ርዕስ *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("course_inspection_title_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = teacherName,
                        onValueChange = { teacherName = it },
                        label = { Text("የመምህሩ ስም") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = batchName,
                        onValueChange = { batchName = it },
                        label = { Text("ባች") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = sessionTimeRange,
                    onValueChange = { sessionTimeRange = it },
                    label = { Text("ተጀምሮ ያለቀበት ሰዓት") },
                    placeholder = { Text("ለምሳሌ፡ 11:30 - 01:00") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maleCountStr,
                        onValueChange = { maleCountStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("የተማሪ ብዛት (ወንድ)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = femaleCountStr,
                        onValueChange = { femaleCountStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("የተማሪ ብዛት (ሴት)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Section ፩
            PortalCard {
                Text("፩. መግቢያ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditObjective,
                    onValueChange = { auditObjective = it },
                    label = { Text("የቁጥጥር ዓላማ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = auditScope,
                    onValueChange = { auditScope = it },
                    label = { Text("የኦዲት ወሰን") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፪
            PortalCard {
                Text("፪. ዋና ዋና ግኝቶች", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("ሀ) የትምህርትና ኮርስ መርሃግብር አከባበር ግምገማ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = findingSchedule,
                    onValueChange = { findingSchedule = it },
                    label = { Text("1. የኮርስ መርሃግብሩ በታቀደው የጊዜ ሰሌዳ መከናወኑና የክፍለ ጊዜያት አከባበር") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = findingDogma,
                    onValueChange = { findingDogma = it },
                    label = { Text("2. የትምህርቱ ይዘት ከቤተ ክርስቲያኗ ዶግማ፣ ቀኖና እና ሥርዓት ጋር ያለው ስምምነት") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("ለ) የትምህርት መሣሪያዎችና የመምህራን ምዝገባ ማረጋገጫ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = findingTeacher,
                    onValueChange = { findingTeacher = it },
                    label = { Text("1. የመምህራን ብቃት፣ የትምህርት ዝግጅትና የሰዓት አክብሮት ሁኔታ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = findingMaterials,
                    onValueChange = { findingMaterials = it },
                    label = { Text("2. የመጻሕፍት፣ የመማሪያ ክፍሎችና የትምህርት መሳሪያዎች ማሟላትና ጥራት") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("ሐ) የሕግጋትና መመሪያዎች አከባበር ሁኔታ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = findingBylaws,
                    onValueChange = { findingBylaws = it },
                    label = { Text("1. የቤተ ክርስቲያን ሕግጋት፣ የመምሪያው መመሪያዎች እና የመተዳደሪያ ደንብ አከባበር") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፫
            PortalCard {
                Text("፫. የመንስኤ ትንተና እና የስጋት ደረጃ ግምገማ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("ሀ) የመንስኤ ትንተና (ለታዩ ድክመቶች ወይም የሥርዓት ግድፈቶች ዋና ዋና ምክንያቶች)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = rootCauseOne,
                    onValueChange = { rootCauseOne = it },
                    label = { Text("1. ዋና መንስኤ ፩") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = rootCauseTwo,
                    onValueChange = { rootCauseTwo = it },
                    label = { Text("2. ዋና መንስኤ ፪") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("ለ) የስጋት ደረጃ ግምገማ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                val riskChoices = listOf(
                    Triple("high", "ከፍተኛ ስጋት", AlertCrimson),
                    Triple("medium", "መካከለኛ ስጋት", HeritageGold),
                    Triple("low", "ዝቅተኛ ስጋት", ComplianceEmerald)
                )
                riskChoices.forEach { (key, label, accent) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (riskRating == key) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            width = if (riskRating == key) 1.5.dp else 1.dp,
                            color = if (riskRating == key) accent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { riskRating = key }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                            RadioButton(selected = riskRating == key, onClick = { riskRating = key })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (riskRating == key) accent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Section ፬
            PortalCard {
                Text("፬. የኦዲተሩ ግብረ-መልስ እና አስተያየት", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackStrengths,
                    onValueChange = { feedbackStrengths = it },
                    label = { Text("1. በኢንስፔክሽን ሂደቱ ወቅት የታዩ ዋና ዋና ጠንካራ ጎኖች") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackGaps,
                    onValueChange = { feedbackGaps = it },
                    label = { Text("2. ያጋጠሙ ተደራራቢ ወይም ዋና ዋና ችግሮች/ክፍተቶች") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = feedbackRecommendations,
                    onValueChange = { feedbackRecommendations = it },
                    label = { Text("3. ለቀጣይ ማሻሻያ የሚሰጡ ተጨማሪ የሙያ አስተያየቶችና ምክረ-ሐሳቦች") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section ፭
            PortalCard {
                Text("፭. ማረጋገጫና ፊርማ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeritageGold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("ኦዲት ያደረገው/የታዘበው ባለሙያ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = auditorName, onValueChange = { auditorName = it }, label = { Text("ስም") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = auditorDate, onValueChange = { auditorDate = it }, label = { Text("ቀን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = approverName, onValueChange = { approverName = it }, label = { Text("ስም") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = approverDate, onValueChange = { approverDate = it }, label = { Text("ቀን") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }

            Button(
                onClick = {
                    onSave(
                        CourseInspectionReport(
                            id = existingReport?.id ?: "",
                            documentRefNo = documentRefNo.trim(),
                            reportDate = reportDate.trim(),
                            sessionTimeRange = sessionTimeRange.trim(),
                            maleStudentCount = (maleCountStr.toLongOrNull() ?: 0L).coerceIn(0L, 10000L),
                            femaleStudentCount = (femaleCountStr.toLongOrNull() ?: 0L).coerceIn(0L, 10000L),
                            courseTitle = courseTitle.trim().ifBlank { "የኮርስ መርሃግብር" },
                            teacherName = teacherName.trim(),
                            batchName = batchName.trim(),
                            auditObjective = auditObjective.trim(),
                            auditScope = auditScope.trim(),
                            findingScheduleCompliance = findingSchedule.trim(),
                            findingDogmaAlignment = findingDogma.trim(),
                            findingTeacherPreparedness = findingTeacher.trim(),
                            findingMaterialsQuality = findingMaterials.trim(),
                            findingBylawCompliance = findingBylaws.trim(),
                            rootCauseOne = rootCauseOne.trim(),
                            rootCauseTwo = rootCauseTwo.trim(),
                            riskRating = riskRating,
                            feedbackStrengths = feedbackStrengths.trim(),
                            feedbackGaps = feedbackGaps.trim(),
                            feedbackRecommendations = feedbackRecommendations.trim(),
                            auditorName = auditorName.trim(),
                            auditorDate = auditorDate.trim(),
                            approverName = approverName.trim(),
                            approverDate = approverDate.trim()
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_course_inspection_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (existingReport == null) "የኮርስ ኢንስፔክሽን ሪፖርት አስቀምጥ" else "ማስተካከያውን አስቀምጥ")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun buildCourseInspectionSections(
    rep: CourseInspectionReport,
    ownerHeadName: String = ""
): List<Pair<String, List<String>>> {
    val riskAm = when (rep.riskRating.lowercase()) {
        "high" -> "ከፍተኛ ስጋት"
        "medium" -> "መካከለኛ ስጋት"
        else -> "ዝቅተኛ ስጋት"
    }
    val totalStudents = rep.maleStudentCount + rep.femaleStudentCount
    return listOf(
        "የኢንስፔክሽን እና የኦዲት መረጃ" to listOf(
            "የማጣቀሻ ቁጥር፡ ${rep.documentRefNo.ifBlank { "—" }}",
            "ቀን፡ ${rep.reportDate.ifBlank { "—" }} • ተጀምሮ ያለቀበት ሰዓት፡ ${rep.sessionTimeRange.ifBlank { "—" }}",
            "አርዕስት፡ የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት",
            "የኮርሱ ርዕስ፡ ${rep.courseTitle.ifBlank { "—" }}",
            "የመምህሩ ስም፡ ${rep.teacherName.ifBlank { "—" }} • ባች፡ ${rep.batchName.ifBlank { "—" }}",
            "የተማሪ ብዛት፡ ወንድ ${rep.maleStudentCount} • ሴት ${rep.femaleStudentCount} • ድምር $totalStudents"
        ),
        "፩. መግቢያ" to listOf(
            "የቁጥጥር ዓላማ፡ ${rep.auditObjective.ifBlank { "—" }}",
            "የኦዲት ወሰን፡ ${rep.auditScope.ifBlank { "—" }}"
        ),
        "፪. ዋና ዋና ግኝቶች" to listOf(
            "ሀ/1. የኮርስ መርሃግብሩ በታቀደው የጊዜ ሰሌዳ መከናወኑና የክፍለ ጊዜያት አከባበር፡ ${rep.findingScheduleCompliance.ifBlank { "—" }}",
            "ሀ/2. የትምህርቱ ይዘት ከቤተ ክርስቲያኗ ዶግማ፣ ቀኖና እና ሥርዓት ጋር ያለው ስምምነት፡ ${rep.findingDogmaAlignment.ifBlank { "—" }}",
            "ለ/1. የመምህራን ብቃት፣ የትምህርት ዝግጅትና የሰዓት አክብሮት ሁኔታ፡ ${rep.findingTeacherPreparedness.ifBlank { "—" }}",
            "ለ/2. የመጻሕፍት፣ የመማሪያ ክፍሎችና የትምህርት መሳሪያዎች ማሟላትና ጥራት፡ ${rep.findingMaterialsQuality.ifBlank { "—" }}",
            "ሐ/1. የቤተ ክርስቲያን ሕግጋት፣ የመምሪያው መመሪያዎች እና የመተዳደሪያ ደንብ አከባበር፡ ${rep.findingBylawCompliance.ifBlank { "—" }}"
        ),
        "፫. የመንስኤ ትንተና እና የስጋት ደረጃ ግምገማ" to listOf(
            "ሀ/1. ዋና መንስኤ ፩፡ ${rep.rootCauseOne.ifBlank { "—" }}",
            "ሀ/2. ዋና መንስኤ ፪፡ ${rep.rootCauseTwo.ifBlank { "—" }}",
            "ለ. የስጋት ደረጃ ግምገማ፡ $riskAm"
        ),
        "፬. የኦዲተሩ ግብረ-መልስ እና አስተያየት" to listOf(
            "1. በኢንስፔክሽን ሂደቱ ወቅት የታዩ ዋና ዋና ጠንካራ ጎኖች፡ ${rep.feedbackStrengths.ifBlank { "—" }}",
            "2. ያጋጠሙ ተደራራቢ ወይም ዋና ዋና ችግሮች/ክፍተቶች፡ ${rep.feedbackGaps.ifBlank { "—" }}",
            "3. ለቀጣይ ማሻሻያ የሚሰጡ ተጨማሪ የሙያ አስተያየቶችና ምክረ-ሐሳቦች፡ ${rep.feedbackRecommendations.ifBlank { "—" }}"
        ),
        "፭. ማረጋገጫና ፊርማ" to listOf(
            "ኦዲት ያደረገው/የታዘበው ባለሙያ፡ ${rep.auditorName.ifBlank { "—" }} • ቀን፡ ${rep.auditorDate.ifBlank { "—" }}",
            "ሪፖርቱን ያረጋገጠው የክፍሉ ኃላፊ፡ ${com.example.data.model.resolveOwnerHeadName(rep.approverName, ownerHeadName).ifBlank { "—" }} • ቀን፡ ${rep.approverDate.ifBlank { "—" }}"
        )
    )
}

fun exportCourseInspectionPdf(
    context: Context,
    report: CourseInspectionReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsPdf(
        context = context,
        fileName = "Course_Inspection_${report.reportDate}_${report.id.take(5)}",
        reportTitle = "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት — ${report.courseTitle}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildCourseInspectionSections(report, settings.leaderNamePlaceholder)
    )
}

fun exportCourseInspectionDocx(
    context: Context,
    report: CourseInspectionReport,
    settings: SystemSettings
) {
    MediaAndExportUtils.exportTextSectionsAsDocx(
        context = context,
        fileName = "Course_Inspection_${report.reportDate}_${report.id.take(5)}",
        reportTitle = "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት — ${report.courseTitle}",
        fiscalYear = settings.fiscalYear,
        leaderTitle = settings.leaderTitle,
        leaderName = settings.leaderNamePlaceholder,
        sections = buildCourseInspectionSections(report, settings.leaderNamePlaceholder)
    )
}

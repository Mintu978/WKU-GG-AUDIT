package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DynamicForm
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

private data class EotcFormModuleOption(
    val code: String,
    val amharicLabel: String
)

private data class EotcFieldTypeOption(
    val code: String,
    val amharicLabel: String
)

private data class EotcPresetTemplate(
    val label: String,
    val title: String,
    val description: String,
    val moduleCode: String,
    val fields: List<String>
)

private val EOTC_MODULE_OPTIONS = listOf(
    EotcFormModuleOption("inspection", "ኢንስፔክሽን (ክዋኔ)"),
    EotcFormModuleOption("finance", "ፋይናንስ ኦዲት"),
    EotcFormModuleOption("assets", "ንብረት ኦዲት"),
    EotcFormModuleOption("bread", "የጾም ዳቦ"),
    EotcFormModuleOption("general", "ጠቅላላ ኦዲት")
)

private val EOTC_FIELD_TYPES = listOf(
    EotcFieldTypeOption("text", "ጽሑፍ"),
    EotcFieldTypeOption("multiline", "ዝርዝር ጽሑፍ"),
    EotcFieldTypeOption("number", "ቁጥር"),
    EotcFieldTypeOption("currency", "ገንዘብ (ብር)"),
    EotcFieldTypeOption("date", "ቀን"),
    EotcFieldTypeOption("checkbox", "አዎ/አይ"),
    EotcFieldTypeOption("photo", "ፎቶ ማስረጃ"),
    EotcFieldTypeOption("signature", "ማረጋገጫ")
)

private val EOTC_QUICK_FIELDS = listOf(
    "ቀን (ዓ.ም)" to "date",
    "የተፈተሸው ክፍል" to "text",
    "የኦዲተር ስም" to "text",
    "ዋና ግኝት" to "multiline",
    "የቃለ ዓዋዲ ተገዢነት" to "checkbox",
    "የማስተካከያ ሀሳብ" to "multiline",
    "የማስረጃ ፎቶ" to "photo",
    "የኦዲተር ማረጋገጫ" to "signature"
)

private val EOTC_PRESETS = listOf(
    EotcPresetTemplate(
        label = "የክፍል ኢንስፔክሽን",
        title = "የክፍል የሥራ አፈጻጸም ኢንስፔክሽን ቅጽ",
        description = "በኢ/ኦ/ተ/ቤ/ክ የግቢ ጉባኤ ኦዲትና ኢንስፔክሽን መመሪያ መሠረት የክፍላትን ሥራና ቃለ ዓዋዲ ተገዢነት መመርመሪያ ቅጽ።",
        moduleCode = "inspection",
        fields = listOf(
            "የምርመራ ቀን (ዓ.ም)|date|req",
            "የተፈተሸው ክፍል ስም|text|req",
            "የስብሰባ/ፕሮግራም ርዕስ|text|req",
            "በዕቅድና ቃለ ዓዋዲ መሠረት ተከናውኗል?|checkbox|opt",
            "ዋና ዋና ግኝቶችና ጥንካሬዎች|multiline|req",
            "የማስተካከያ ሀሳብ (CAP)|multiline|opt",
            "የማስረጃ ፎቶ|photo|opt",
            "የኦዲተር ስምና ማረጋገጫ|signature|req"
        )
    ),
    EotcPresetTemplate(
        label = "የፋይናንስ ደረሰኝ ኦዲት",
        title = "የፋይናንስ ደረሰኝና ወጪ ማረጋገጫ ቅጽ",
        description = "የግቢ ጉባኤው ገቢና ወጪ ደረሰኞች፣ የባንክ ገቢና የበጀት ቁጥጥር ማረጋገጫ ቅጽ።",
        moduleCode = "finance",
        fields = listOf(
            "የደረሰኝ ቀን|date|req",
            "ክፍል / ፕሮግራም|text|req",
            "የደረሰኝ ቁጥር|text|req",
            "የገንዘብ መጠን (ብር)|currency|req",
            "ህጋዊ ደረሰኝና ማረጋገጫ አለው?|checkbox|opt",
            "የደረሰኝ ፎቶ|photo|opt",
            "የፋይናንስ ኦዲተር ማረጋገጫ|signature|req"
        )
    ),
    EotcPresetTemplate(
        label = "የንብረት ቆጠራና ርክክብ",
        title = "የቋሚና አላቂ ንብረት ቆጠራ ቅጽ",
        description = "የግቢ ጉባኤ ንብረቶችን በ3 ወርና በዓመት መጨረሻ ቆጥሮ ለማረጋገጥና ለማስረከብ የሚያገለግል ቅጽ።",
        moduleCode = "assets",
        fields = listOf(
            "የቆጠራ ቀን|date|req",
            "የንብረቱ ስምና ኮድ|text|req",
            "የተቆጠረ ብዛት|number|req",
            "የንብረቱ ሁኔታ (ጥሩ/ጉዳት)|text|req",
            "የርክክብ ማረጋገጫ ተሟልቷል?|checkbox|opt",
            "የንብረት ፎቶ|photo|opt",
            "የተረካቢና ኦዲተር ማረጋገጫ|signature|req"
        )
    )
)

fun eotcModuleDisplayLabel(code: String): String {
    return EOTC_MODULE_OPTIONS.firstOrNull { it.code.equals(code, ignoreCase = true) }?.amharicLabel
        ?: code
}

fun eotcFieldTypeDisplayLabel(code: String): String {
    return EOTC_FIELD_TYPES.firstOrNull { it.code.equals(code, ignoreCase = true) }?.amharicLabel
        ?: code
}

@Composable
private fun EotcFormInstitutionalHeader(
    fiscalYear: String,
    formSubtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, HeritageGold.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = "በስመአብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "በኢ/ኦ/ተ/ቤ/ክ በሰ/ት/ቤቶች ማ/መምሪያ ወልቂጤ ማዕከል\nየወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ — ኦዲትና ኢንስፔክሽን ክፍል",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$formSubtitle  •  $fiscalYear",
                style = MaterialTheme.typography.labelSmall,
                color = HeritageGold,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * EOTC-Standard Custom Dynamic Form Builder Dialog (Owner-only).
 * Replaces the bare-bones dialog with institutional header, subdivision chips,
 * unclipped scrollable field-type chips, EOTC presets, and field management.
 */
@Composable
fun EotcCreateDynamicFormDialog(
    settings: SystemSettings,
    onDismiss: () -> Unit,
    onPublish: (title: String, description: String, targetModule: String, fields: List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedModule by remember { mutableStateOf("inspection") }
    var fieldLabel by remember { mutableStateOf("") }
    var fieldType by remember { mutableStateOf("text") }
    var fieldRequired by remember { mutableStateOf(true) }
    val fields = remember { mutableStateListOf<String>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 600.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dialog Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DynamicForm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "አዲስ የኢ/ኦ/ተ/ቤ/ክ ብጁ ኦዲት ቅጽ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "ዝጋ")
                    }
                }

                HorizontalDivider()

                // Scrollable Body
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    EotcFormInstitutionalHeader(
                        fiscalYear = settings.fiscalYear,
                        formSubtitle = "መደበኛ የብጁ ኦዲት ቅጽ ማዘጋጃ"
                    )

                    // 1-Tap EOTC Standard Form Presets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ፈጣን መደበኛ የቅጽ ናሙናዎች (አማራጭ)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(EOTC_PRESETS) { preset ->
                                AssistChip(
                                    onClick = {
                                        title = preset.title
                                        description = preset.description
                                        selectedModule = preset.moduleCode
                                        fields.clear()
                                        fields.addAll(preset.fields)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    // Form Title & Description
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("የቅጽ ርዕስ *") },
                        placeholder = { Text("ለምሳሌ፡ የክፍል ሩብ ዓመት ኢንስፔክሽን ቅጽ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_form_title_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("የቅጽ ዓላማና መግለጫ") },
                        placeholder = { Text("ይህ ቅጽ የሚሞላበት ዓላማና የቃለ ዓዋዲ መመሪያ…") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Subdivision Selector Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "የኦዲት ንዑስ ክፍል *",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(EOTC_MODULE_OPTIONS) { opt ->
                                FilterChip(
                                    selected = selectedModule == opt.code,
                                    onClick = { selectedModule = opt.code },
                                    label = { Text(opt.amharicLabel, style = MaterialTheme.typography.labelMedium) },
                                    leadingIcon = if (selectedModule == opt.code) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("custom_form_module_${opt.code}")
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    // Field Builder Section
                    Text(
                        text = "የቅጽ መስኮች ጨምር (${fields.size}/50)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = fieldLabel,
                        onValueChange = { fieldLabel = it },
                        label = { Text("የመስክ ስም") },
                        placeholder = { Text("ለምሳሌ፡ የተፈተሸው ክፍል ስም") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_form_field_label_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "የመስክ ዓይነት — ወደ ጎን ይሸብልሉ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(EOTC_FIELD_TYPES) { ft ->
                                FilterChip(
                                    selected = fieldType == ft.code,
                                    onClick = { fieldType = ft.code },
                                    label = { Text(ft.amharicLabel, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("custom_form_type_${ft.code}")
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = fieldRequired,
                                onCheckedChange = { fieldRequired = it }
                            )
                            Text("ግዴታ መስክ *", style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalButton(
                            onClick = {
                                val cleaned = fieldLabel.trim().replace("|", "-")
                                if (cleaned.isNotBlank() && fields.size < 50) {
                                    val reqFlag = if (fieldRequired) "req" else "opt"
                                    fields.add("$cleaned|$fieldType|$reqFlag")
                                    fieldLabel = ""
                                }
                            },
                            enabled = fieldLabel.isNotBlank() && fields.size < 50,
                            modifier = Modifier.testTag("custom_form_add_field_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("መስክ ጨምር")
                        }
                    }

                    // Quick-Insert Standard EOTC Audit Fields
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "ፈጣን መደበኛ መስኮች (+ በአንድ ንክኪ ጨምር)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(EOTC_QUICK_FIELDS) { (lbl, tp) ->
                                SuggestionChip(
                                    onClick = {
                                        if (fields.size < 50) {
                                            fields.add("$lbl|$tp|req")
                                        }
                                    },
                                    label = { Text("+ $lbl", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    // Added Fields List with Delete Button
                    if (fields.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text(
                                    text = "የተካተቱ መስኮች (${fields.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ComplianceEmerald
                                )
                                fields.forEachIndexed { index, encoded ->
                                    val parts = encoded.split("|")
                                    val lbl = parts.getOrElse(0) { encoded }
                                    val tp = parts.getOrElse(1) { "text" }
                                    val isReq = parts.getOrElse(2) { "opt" } == "req"
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${index + 1}. $lbl${if (isReq) " *" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = eotcFieldTypeDisplayLabel(tp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { fields.removeAt(index) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "መስክ አስወግድ",
                                                tint = AlertCrimson,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Action Footer
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("ይቅር")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onPublish(title.trim(), description.trim(), selectedModule, fields.toList())
                        },
                        enabled = title.isNotBlank() && fields.isNotEmpty(),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("custom_form_publish_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ቅጽ አትም")
                    }
                }
            }
        }
    }
}

/**
 * EOTC-Standard Custom Form Filler Dialog matching Official Inspection & Bread forms.
 */
@Composable
fun EotcFillDynamicFormDialog(
    form: DynamicForm,
    settings: SystemSettings,
    auditorName: String,
    onDismiss: () -> Unit,
    onSubmit: (summaryAnswers: String) -> Unit
) {
    val values = remember(form.id) { mutableStateMapOf<String, String>() }
    val photos = remember(form.id) { mutableStateMapOf<String, String>() }

    // Pre-fill signature fields with current auditor name
    LaunchedEffect(form.id) {
        form.fields.forEach { encoded ->
            val parts = encoded.split("|")
            val lbl = parts.getOrElse(0) { encoded }
            val tp = parts.getOrElse(1) { "text" }
            if (tp == "signature" && values[lbl].isNullOrBlank()) {
                values[lbl] = auditorName
            }
        }
    }

    val missingRequired = form.fields.any { encoded ->
        val parts = encoded.split("|")
        val lbl = parts.getOrElse(0) { encoded }
        val tp = parts.getOrElse(1) { "text" }
        val isReq = parts.getOrElse(2) { "opt" } == "req"
        if (!isReq) return@any false
        when (tp) {
            "checkbox" -> false
            "photo" -> photos[lbl].isNullOrBlank()
            else -> values[lbl].isNullOrBlank()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 600.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = form.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = eotcModuleDisplayLabel(form.targetModule),
                            style = MaterialTheme.typography.labelSmall,
                            color = HeritageGold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "ዝጋ")
                    }
                }

                HorizontalDivider()

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    EotcFormInstitutionalHeader(
                        fiscalYear = settings.fiscalYear,
                        formSubtitle = eotcModuleDisplayLabel(form.targetModule)
                    )

                    if (form.description.isNotBlank()) {
                        Text(
                            text = form.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    form.fields.forEachIndexed { idx, encoded ->
                        val parts = encoded.split("|")
                        val label = parts.getOrElse(0) { encoded }
                        val type = parts.getOrElse(1) { "text" }
                        val isReq = parts.getOrElse(2) { "opt" } == "req"
                        val displayLabel = "${idx + 1}. $label${if (isReq) " *" else ""}"

                        when (type) {
                            "checkbox" -> {
                                val checked = values[label] == "አዎ"
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                values[label] = if (it) "አዎ" else "አይ"
                                            }
                                        )
                                        Text(displayLabel, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            "photo" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    PhotoAttachmentPicker(
                                        label = "ፎቶ ማስረጃ አያይዝ",
                                        base64Image = photos[label].orEmpty(),
                                        onImagePicked = { b64 ->
                                            photos[label] = b64
                                            values[label] = if (b64.isNotBlank()) "ፎቶ ማስረጃ ተያይዟል ✓" else ""
                                        }
                                    )
                                }
                            }
                            "multiline" -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    minLines = 3,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            "number" -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            "currency" -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    suffix = { Text("ብር") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            "date" -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    placeholder = { Text("ለምሳሌ፡ 2019-01-20 ዓ.ም") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            "signature" -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    supportingText = { Text("ስምና ዲጂታል ማረጋገጫ") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            else -> {
                                OutlinedTextField(
                                    value = values[label].orEmpty(),
                                    onValueChange = { values[label] = it },
                                    label = { Text(displayLabel) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Official EOTC Sign-Off Footer Note
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ያዘጋጀው / ላኪ፡ $auditorName  •  የኦዲት ክፍል ኃላፊ፡ ${settings.leaderNamePlaceholder}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("ይቅር") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val summary = form.fields.joinToString("\n") { encoded ->
                                val parts = encoded.split("|")
                                val lbl = parts.getOrElse(0) { encoded }
                                val tp = parts.getOrElse(1) { "text" }
                                val rawVal = values[lbl].orEmpty().ifBlank {
                                    if (tp == "checkbox") "አይ" else "—"
                                }
                                val formattedVal = if (tp == "currency" && rawVal != "—") "$rawVal ብር" else rawVal
                                "$lbl: $formattedVal"
                            }.take(4900)
                            onSubmit(summary)
                        },
                        enabled = !missingRequired,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("custom_form_submit_btn")
                    ) {
                        Text("ቅጹን ላክ")
                    }
                }
            }
        }
    }
}

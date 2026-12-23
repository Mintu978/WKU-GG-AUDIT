package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccessRequest
import com.example.data.model.AuditorGroups
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

data class ParsedJoinRoleRequest(
    val roleKey: String?,
    val roleLabel: String?,
    val group: String?,
    val note: String
)

private val REQUESTABLE_ROLE_CHOICES = listOf(
    Triple(UserRoles.AUDITOR, "ኦዲተር", "የኢንስፔክሽን፣ ወርሐዊ ማጠቃለያ፣ ኮርስ እና ስልጠና ቅጾችን መሙላት"),
    Triple(UserRoles.SIRA_ASFETSAMI, "ሥራ አስፈጻሚ", "የክፍል መለኪያዎች፣ ወርሐዊ ዕቅድ፣ ዳቦ ሪፖርት እና በጀት"),
    Triple(UserRoles.MAEKEL, "ማዕከል", "የማዕከል እና ቡድን ማስታወቂያ፣ የቡድን ውይይት እና ክትትል"),
    Triple(UserRoles.ADMIN, "አስተዳዳሪ", "ፋይሎችን ማስገባትና ማስተካከል (መሰረዝ ለኃላፊ ብቻ)")
)

fun formatJoinRoleRequestDetails(
    roleKey: String,
    preferredGroup: String,
    note: String
): String {
    val label = joinRoleLabelAmharic(roleKey)
    val sb = StringBuilder()
    sb.append("የተፈለገ ሚና፡ ").append(label)
    if (roleKey == UserRoles.AUDITOR && preferredGroup.isNotBlank()) {
        sb.append("\nየተመረጠ ቡድን፡ ").append(preferredGroup.trim())
    }
    if (note.isNotBlank()) {
        sb.append("\nማብራሪያ፡ ").append(note.trim())
    }
    return sb.toString().take(980)
}

fun joinRoleLabelAmharic(roleKey: String): String = when (roleKey) {
    UserRoles.AUDITOR -> "ኦዲተር"
    UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
    UserRoles.MAEKEL -> "ማዕከል"
    UserRoles.ADMIN -> "አስተዳዳሪ"
    UserRoles.OWNER -> "ኃላፊ"
    else -> "ጎብኚ"
}

fun parseJoinRoleRequest(details: String): ParsedJoinRoleRequest {
    var roleKey: String? = null
    var roleLabel: String? = null
    var group: String? = null
    val noteLines = mutableListOf<String>()

    details.lines().forEach { rawLine ->
        val line = rawLine.trim()
        when {
            line.startsWith("የተፈለገ ሚና፡") || line.startsWith("የተፈለገ ሚና:") -> {
                val raw = (if (line.startsWith("የተፈለገ ሚና፡")) line.substringAfter('፡') else line.substringAfter(':')).trim()
                roleLabel = raw.ifBlank { null }
                roleKey = when {
                    raw.contains("ኦዲተር") -> UserRoles.AUDITOR
                    raw.contains("ሥራ አስፈጻሚ") || raw.contains("ስራ አስፈጻሚ") -> UserRoles.SIRA_ASFETSAMI
                    raw.contains("ማዕከል") || raw.contains("ማእከል") -> UserRoles.MAEKEL
                    raw.contains("አስተዳዳሪ") -> UserRoles.ADMIN
                    else -> null
                }
            }
            line.startsWith("የተመረጠ ቡድን፡") || line.startsWith("የተመረጠ ቡድን:") -> {
                val raw = (if (line.startsWith("የተመረጠ ቡድን፡")) line.substringAfter('፡') else line.substringAfter(':')).trim()
                if (raw.isNotBlank()) group = raw
            }
            line.startsWith("ማብራሪያ፡") || line.startsWith("ማብራሪያ:") -> {
                val raw = (if (line.startsWith("ማብራሪያ፡")) line.substringAfter('፡') else line.substringAfter(':')).trim()
                if (raw.isNotBlank()) noteLines.add(raw)
            }
            line.isNotBlank() -> noteLines.add(line)
        }
    }

    if (roleKey == null) {
        val lower = details.lowercase()
        roleKey = when {
            details.contains("ኦዲተር") || lower.contains("auditor") -> UserRoles.AUDITOR
            details.contains("ሥራ አስፈጻሚ") || details.contains("ስራ አስፈጻሚ") || lower.contains("sira") -> UserRoles.SIRA_ASFETSAMI
            details.contains("ማዕከል") || details.contains("ማእከል") || lower.contains("maekel") -> UserRoles.MAEKEL
            details.contains("አስተዳዳሪ") || lower.contains("admin") -> UserRoles.ADMIN
            else -> null
        }
        if (roleKey != null) roleLabel = joinRoleLabelAmharic(roleKey)
    }

    return ParsedJoinRoleRequest(
        roleKey = roleKey,
        roleLabel = roleLabel,
        group = group,
        note = noteLines.joinToString("\n")
    )
}

@Composable
fun JoinRoleRequestCard(
    profile: UserProfile,
    myAccessRequests: List<AccessRequest>,
    isBusy: Boolean,
    onSubmitJoinRoleRequest: (details: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (profile.role == UserRoles.OWNER) return

    var showDialog by remember { mutableStateOf(false) }
    val myUid = profile.uid.ifBlank { profile.id }
    val openRoleReq = remember(myAccessRequests, myUid, profile.email) {
        myAccessRequests.firstOrNull { req ->
            req.status == "open" &&
                req.requestType == "role_upgrade" &&
                (req.requesterUid == myUid || req.requesterEmail.equals(profile.email, ignoreCase = true))
        }
    }
    val parsedOpen = remember(openRoleReq?.details) {
        openRoleReq?.let { parseJoinRoleRequest(it.details) }
    }

    PortalCard(
        accentColor = if (openRoleReq != null) AuditSapphire else HeritageGold,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (openRoleReq != null) Icons.Filled.HourglassTop else Icons.Filled.Badge,
                        contentDescription = null,
                        tint = if (openRoleReq != null) AuditSapphire else HeritageGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (profile.role == UserRoles.VISITOR) {
                                "የአገልግሎት መቀላቀል / የሚና ጥያቄ"
                            } else {
                                "የሚና ለውጥ / ማሻሻያ ጥያቄ"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (openRoleReq != null) AuditSapphire else HeritageGold
                        )
                        Text(
                            text = "አሁን ያለዎት ሚና፡ ${joinRoleLabelAmharic(profile.role)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (openRoleReq != null) {
                    StatusPill(
                        text = "በመጠባበቅ ላይ",
                        containerColor = AuditSapphire.copy(alpha = 0.16f),
                        contentColor = AuditSapphire
                    )
                }
            }

            if (openRoleReq != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = ComplianceEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ጥያቄዎ በኃላፊው የፍቃድ እና መዳረሻ ጥያቄዎች ዝርዝር ቀርቧል",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ComplianceEmerald
                            )
                        }
                        if (!parsedOpen?.roleLabel.isNullOrBlank()) {
                            Text(
                                text = "የተፈለገ ሚና፡ ${parsedOpen?.roleLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!parsedOpen?.group.isNullOrBlank()) {
                            Text(
                                text = "ቡድን፡ ${parsedOpen?.group}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!parsedOpen?.note.isNullOrBlank()) {
                            Text(
                                text = parsedOpen?.note.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = if (profile.role == UserRoles.VISITOR) {
                        "እንደ ኦዲተር፣ ሥራ አስፈጻሚ፣ ማዕከል ወይም አስተዳዳሪ ለማገልገል የመቀላቀል ጥያቄዎን ለክፍሉ ኃላፊ ይላኩ።"
                    } else {
                        "ሌላ የሚና ኃላፊነት ለመጠየቅ ጥያቄዎን ለክፍሉ ኃላፊ መላክ ይችላሉ።"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = { showDialog = true },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_join_role_request_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (openRoleReq != null) "አዲስ የሚና ጥያቄ ላክ" else "የሚና / መቀላቀል ጥያቄ ላክ")
            }
        }
    }

    if (showDialog) {
        JoinRoleRequestDialog(
            currentRole = profile.role,
            defaultDepartmentHint = profile.serviceDepartment,
            onDismiss = { showDialog = false },
            onSubmit = { details ->
                onSubmitJoinRoleRequest(details)
                showDialog = false
            }
        )
    }
}

@Composable
fun JoinRoleRequestDialog(
    currentRole: String,
    defaultDepartmentHint: String = "",
    onDismiss: () -> Unit,
    onSubmit: (details: String) -> Unit
) {
    val choices = remember(currentRole) {
        REQUESTABLE_ROLE_CHOICES.filter { it.first != currentRole }
    }
    var selectedRole by remember(choices) {
        mutableStateOf(choices.firstOrNull()?.first ?: UserRoles.AUDITOR)
    }
    var preferredGroup by remember { mutableStateOf(AuditorGroups.ALL.first()) }
    var note by remember(defaultDepartmentHint) {
        mutableStateOf(
            if (defaultDepartmentHint.isNotBlank()) "የአገልግሎት ክፍል፡ $defaultDepartmentHint" else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("የመቀላቀል እና የሚና ጥያቄ") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "የሚፈልጉትን ሚና ይምረጡ። ጥያቄዎ በቀጥታ ለኃላፊው የአገልጋይ ፍቃድ እና መዳረሻ ጥያቄዎች ዝርዝር ይደርሳል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                choices.forEach { (roleKey, title, subtitle) ->
                    val isSelected = selectedRole == roleKey
                    Surface(
                        onClick = { selectedRole = roleKey },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_role_choice_$roleKey")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = { selectedRole = roleKey })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = selectedRole == UserRoles.AUDITOR) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider()
                        Text(
                            text = "የሚመርጡት የኦዲት ቡድን (አማራጭ)",
                            style = MaterialTheme.typography.labelLarge,
                            color = ComplianceEmerald
                        )
                        AuditorGroups.ALL.forEach { preset ->
                            FilterChip(
                                selected = preferredGroup == preset,
                                onClick = { preferredGroup = preset },
                                label = { Text(preset) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ማብራሪያ / ምክንያት (አማራጭ)") },
                    placeholder = { Text("ለምሳሌ፡ በኦዲት ክፍል ለማገልገል እፈልጋለሁ") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_role_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val details = formatJoinRoleRequestDetails(
                        roleKey = selectedRole,
                        preferredGroup = preferredGroup,
                        note = note
                    )
                    onSubmit(details)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_join_role_request_button")
            ) {
                Text("ጥያቄ ላክ")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ይቅር")
            }
        }
    )
}

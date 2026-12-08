package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

private data class PhoneRecipient(
    val name: String,
    val phone: String,
    val groupLabel: String,
    val isLeader: Boolean,
    val isSiraAsfetsami: Boolean = false
)

/**
 * Play-Policy compliant zero-permission SMS launcher using Intent.ACTION_SENDTO ("smsto:").
 * Falls back to ACTION_SEND (plain text share sheet) if no SMS app is installed on the device.
 */
internal fun launchBulkSmsComposer(
    context: Context,
    phoneNumbers: List<String>,
    messageBody: String
) {
    val cleanedPhones = phoneNumbers
        .map { normalizePhone(it) }
        .filter { it.length >= 7 }
        .distinct()

    if (cleanedPhones.isEmpty()) {
        Toast.makeText(
            context,
            "የተመዘገበ ስልክ ቁጥር አልተገኘም",
            Toast.LENGTH_SHORT
        ).show()
        return
    }

    val smsUri = "smsto:${cleanedPhones.joinToString(";")}".toUri()
    val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
        putExtra("sms_body", messageBody)
    }

    val openedSms = runCatching {
        context.startActivity(smsIntent)
        true
    }.getOrDefault(false)

    if (!openedSms) {
        // Graceful fallback for tablets/emulators without a default SMS handler
        val sharePayload = buildString {
            appendLine("ተቀባዮች (${cleanedPhones.size})፡ ${cleanedPhones.joinToString(", ")}")
            appendLine()
            append(messageBody)
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sharePayload)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "መልዕክት ላክ"))
        }.onFailure {
            copyTextToClipboard(context, "ስልክ ቁጥሮች", cleanedPhones.joinToString(", "))
            Toast.makeText(
                context,
                "የጽሑፍ መልዕክት መተግበሪያ አልተገኘም — ስልክ ቁጥሮች ተቀድተዋል",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

internal fun normalizePhone(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val sb = StringBuilder()
    trimmed.forEachIndexed { index, ch ->
        if (ch.isDigit() || (ch == '+' && index == 0)) {
            sb.append(ch)
        }
    }
    return sb.toString()
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Module 5.2: Notices Board + Play-Policy Compliant SMS Broadcast to All Users by Phone Number
 * for Owner & Admin.
 */
@Composable
fun NoticesSmsBroadcastTab(
    profile: UserProfile,
    canManage: Boolean,
    isOwner: Boolean,
    teamRosters: List<TeamRosterMember>,
    allUsers: List<UserProfile>,
    broadcasts: List<BroadcastNotice>,
    onPublishBroadcast: (title: String, message: String, target: String, priority: String, attachment: String, author: String) -> Unit,
    onAcknowledgeBroadcast: (id: String, readBy: List<String>) -> Unit,
    onDeleteBroadcast: (id: String) -> Unit
) {
    val context = LocalContext.current
    var showNewBroadcastDialog by remember { mutableStateOf(false) }
    var deletingNotice by remember { mutableStateOf<BroadcastNotice?>(null) }

    // 4 Separate Announcement Terminals scoped by role
    val allowedTerminals = remember(profile.role) {
        when (profile.role) {
            UserRoles.OWNER, UserRoles.ADMIN -> listOf(
                "all_terminals" to "ሁሉም",
                "maekel" to "ለማዕከል",
                "sira_asfetsami" to "ለስራ አስፈጻሚ",
                "group" to "የቡድን ማስታወቂያ",
                "visitor" to "ለጎብኚዎች"
            )
            UserRoles.MAEKEL -> listOf(
                "maekel" to "ከኦዲት ለማዕከል",
                "group" to "የቡድን ማስታወቂያ"
            )
            UserRoles.SIRA_ASFETSAMI -> listOf(
                "sira_asfetsami" to "ለስራ አስፈጻሚ"
            )
            UserRoles.AUDITOR -> listOf(
                "group" to "የቡድን ማስታወቂያ"
            )
            else -> listOf(
                "visitor" to "ለጎብኚዎች"
            )
        }
    }
    var selectedTerminal by remember(profile.role) {
        mutableStateOf(allowedTerminals.first().first)
    }

    // SMS & Post Composer state (for Owner & Admin)
    var selectedAudience by remember { mutableStateOf("ALL") }
    var composeTargetTerminal by remember { mutableStateOf("all") }
    var smsTitle by remember { mutableStateOf("") }
    var smsMessage by remember { mutableStateOf("") }
    var smsPriority by remember { mutableStateOf("normal") }
    var extraPhonesInput by remember { mutableStateOf("") }
    var showRecipientsPreview by remember { mutableStateOf(false) }

    // Build unified deduplicated directory from Team Rosters (Owner & Admin) + Registered Users (Owner)
    val allRecipients = remember(teamRosters, allUsers) {
        val byPhone = linkedMapOf<String, PhoneRecipient>()
        teamRosters.forEach { member ->
            val norm = normalizePhone(member.phone)
            if (norm.length >= 7) {
                val isLeader = member.roleTitle.contains("መሪ") ||
                    member.roleTitle.contains("leader", ignoreCase = true)
                val isExec = member.section == "sira_asfetsami" ||
                    member.roleTitle.contains("ስራ አስፈጻሚ")
                byPhone.putIfAbsent(
                    norm,
                    PhoneRecipient(
                        name = member.memberNamePlaceholder.ifBlank { member.roleTitle },
                        phone = norm,
                        groupLabel = member.batchDepartment.ifBlank { member.section },
                        isLeader = isLeader,
                        isSiraAsfetsami = isExec
                    )
                )
            }
        }
        allUsers.forEach { u ->
            val norm = normalizePhone(u.phone)
            if (norm.length >= 7) {
                val isLeader = u.role == UserRoles.OWNER || u.role == UserRoles.ADMIN
                val isExec = u.role == UserRoles.SIRA_ASFETSAMI
                val existing = byPhone[norm]
                if (existing != null) {
                    if (isExec && !existing.isSiraAsfetsami) {
                        byPhone[norm] = existing.copy(isSiraAsfetsami = true)
                    }
                } else {
                    byPhone[norm] = PhoneRecipient(
                        name = u.displayName.ifBlank { u.email },
                        phone = norm,
                        groupLabel = u.serviceDepartment.ifBlank { u.department.ifBlank { "የተመዘገበ ተጠቃሚ" } },
                        isLeader = isLeader,
                        isSiraAsfetsami = isExec
                    )
                }
            }
        }
        byPhone.values.toList()
    }

    val availableGroups = remember(teamRosters) {
        teamRosters
            .map { it.batchDepartment.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    val filteredRecipients = remember(allRecipients, selectedAudience) {
        when (selectedAudience) {
            "ALL" -> allRecipients
            "LEADERS" -> allRecipients.filter { it.isLeader }
            "SIRA_ASFETSAMI" -> allRecipients.filter { it.isSiraAsfetsami }
            else -> allRecipients.filter { it.groupLabel == selectedAudience }
        }
    }

    val extraParsedPhones = remember(extraPhonesInput) {
        extraPhonesInput
            .split(",", ";", "\n", " ")
            .map { normalizePhone(it) }
            .filter { it.length >= 7 }
            .distinct()
    }

    val finalPhoneList = remember(filteredRecipients, extraParsedPhones) {
        (filteredRecipients.map { it.phone } + extraParsedPhones).distinct()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (canManage) {
            item(key = "sms_broadcast_composer") {
                PortalCard(accentColor = HeritageGold) {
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
                                imageVector = Icons.Filled.Sms,
                                contentDescription = "የጽሑፍ መልዕክት ስርጭት",
                                tint = HeritageGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "ማስታወቂያ ለጥፍ ወይም በአጭር መልዕክት ላክ",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HeritageGold
                                )
                                Text(
                                    text = "በመተግበሪያው ውስጥ ለጥፍ፣ በአጭር መልዕክት ላክ ወይም ሁለቱንም",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            text = "${finalPhoneList.size} ስልኮች",
                            containerColor = ComplianceEmerald.copy(alpha = 0.2f),
                            contentColor = ComplianceEmerald
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "የማስታወቂያ መድረሻ ይምረጡ፡",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val targetOptions = listOf(
                            "maekel" to "ለማዕከል",
                            "sira_asfetsami" to "ለስራ አስፈጻሚ",
                            "all" to "የቡድን ማስታወቂያ",
                            "visitor" to "ለጎብኚዎች",
                            "operational" to "ክዋኔ ቡድን",
                            "finance" to "ፋይናንስ ቡድን",
                            "bread_shift" to "ዳቦ ፈረቃ"
                        )
                        items(targetOptions) { (key, label) ->
                            FilterChip(
                                selected = composeTargetTerminal == key,
                                onClick = { composeTargetTerminal = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("compose_terminal_$key")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "የአጭር መልዕክት ተቀባይ ስልኮች፡",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedAudience == "ALL",
                                onClick = { selectedAudience = "ALL" },
                                label = { Text("ሁሉም ስልኮች (${allRecipients.size})") },
                                modifier = Modifier.testTag("sms_audience_all")
                            )
                        }
                        item {
                            val execCount = allRecipients.count { it.isSiraAsfetsami }
                            FilterChip(
                                selected = selectedAudience == "SIRA_ASFETSAMI",
                                onClick = { selectedAudience = "SIRA_ASFETSAMI" },
                                label = { Text("ስራ አስፈጻሚ ($execCount)") },
                                modifier = Modifier.testTag("sms_audience_sira_asfetsami")
                            )
                        }
                        item {
                            val leaderCount = allRecipients.count { it.isLeader }
                            FilterChip(
                                selected = selectedAudience == "LEADERS",
                                onClick = { selectedAudience = "LEADERS" },
                                label = { Text("የቡድን መሪዎች ($leaderCount)") },
                                modifier = Modifier.testTag("sms_audience_leaders")
                            )
                        }
                        items(availableGroups) { groupName ->
                            val shortLabel = groupName.substringBefore("የሚቆጣጠር").trim().ifBlank { groupName }
                            FilterChip(
                                selected = selectedAudience == groupName,
                                onClick = { selectedAudience = groupName },
                                label = { Text(shortLabel, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Expandable recipients preview & copy phones bar
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = { showRecipientsPreview = !showRecipientsPreview },
                            modifier = Modifier.testTag("toggle_sms_recipients_preview")
                        ) {
                            Icon(
                                imageVector = if (showRecipientsPreview) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (showRecipientsPreview) "ዝርዝር ደብቅ"
                                else "ስልክ ቁጥሮችን እይ (${finalPhoneList.size})"
                            )
                        }
                        TextButton(
                            onClick = {
                                if (finalPhoneList.isNotEmpty()) {
                                    copyTextToClipboard(context, "የኦዲት ክፍል ስልኮች", finalPhoneList.joinToString(", "))
                                    Toast.makeText(
                                        context,
                                        "${finalPhoneList.size} ስልክ ቁጥሮች ተቀድተዋል",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = finalPhoneList.isNotEmpty(),
                            modifier = Modifier.testTag("copy_sms_phones_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "ቁጥሮችን ቅዳ", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ቁጥሮችን ቅዳ")
                        }
                    }

                    if (showRecipientsPreview) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                if (filteredRecipients.isEmpty() && extraParsedPhones.isEmpty()) {
                                    Text(
                                        text = "ምንም ስልክ ቁጥር አልተመዘገበም። በ'5.1 ቡድኖች' ወይም ከታች ተጨማሪ ቁጥር ያስገቡ።",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    filteredRecipients.take(12).forEach { r ->
                                        Text(
                                            text = "• ${r.name} — ${r.phone}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (filteredRecipients.size > 12) {
                                        Text(
                                            text = "+ ${filteredRecipients.size - 12} ተጨማሪ ተቀባዮች...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGold
                                        )
                                    }
                                    if (extraParsedPhones.isNotEmpty()) {
                                        Text(
                                            text = "ተጨማሪ: ${extraParsedPhones.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ComplianceEmerald
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    OutlinedTextField(
                        value = extraPhonesInput,
                        onValueChange = { extraPhonesInput = it },
                        label = { Text("ተጨማሪ ስልክ ቁጥር (አማራጭ)") },
                        placeholder = { Text("0911223344, 0922334455") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_extra_phones_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = smsTitle,
                        onValueChange = { smsTitle = it },
                        label = { Text("የማስታወቂያ ርዕስ") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_title_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = smsMessage,
                        onValueChange = { smsMessage = it },
                        label = { Text("የማስታወቂያ መልዕክት *") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_message_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = smsPriority == "normal",
                            onClick = { smsPriority = "normal" },
                            label = { Text("መደበኛ") }
                        )
                        FilterChip(
                            selected = smsPriority == "urgent",
                            onClick = { smsPriority = "urgent" },
                            label = { Text("አስቸኳይ") }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3 clear delivery options: Post Only, SMS Only, and Post & SMS
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val effectiveTitle = smsTitle.trim().ifBlank { "የኦዲት ክፍል ማስታወቂያ" }
                                val bodyText = smsMessage.trim()
                                onPublishBroadcast(
                                    effectiveTitle,
                                    bodyText,
                                    composeTargetTerminal,
                                    smsPriority,
                                    "",
                                    profile.displayName
                                )
                                smsTitle = ""
                                smsMessage = ""
                            },
                            enabled = smsMessage.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("post_only_broadcast_btn")
                        ) {
                            Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ለጥፍ ብቻ")
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val composedText = formatSmsNoticeBody(
                                        title = smsTitle,
                                        message = smsMessage,
                                        urgent = smsPriority == "urgent",
                                        author = profile.displayName
                                    )
                                    launchBulkSmsComposer(context, finalPhoneList, composedText)
                                },
                                enabled = smsMessage.isNotBlank() && finalPhoneList.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("send_bulk_sms_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("በመልዕክት ላክ (${finalPhoneList.size})")
                            }

                            FilledTonalButton(
                                onClick = {
                                    val effectiveTitle = smsTitle.trim().ifBlank { "የኦዲት ክፍል ማስታወቂያ" }
                                    val bodyText = smsMessage.trim()
                                    onPublishBroadcast(
                                        effectiveTitle,
                                        bodyText,
                                        composeTargetTerminal,
                                        smsPriority,
                                        "አጭር መልዕክት (${finalPhoneList.size})",
                                        profile.displayName
                                    )
                                    val composedText = formatSmsNoticeBody(
                                        title = effectiveTitle,
                                        message = bodyText,
                                        urgent = smsPriority == "urgent",
                                        author = profile.displayName
                                    )
                                    launchBulkSmsComposer(context, finalPhoneList, composedText)
                                    smsTitle = ""
                                    smsMessage = ""
                                },
                                enabled = smsMessage.isNotBlank() && finalPhoneList.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("post_and_send_sms_btn")
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ለጥፍ እና ላክ")
                            }
                        }
                    }
                }
            }
        }

        val groupTargets = setOf("all", "group", "operational", "finance", "bread_shift")
        val roleScopedBroadcasts = broadcasts.filter { notice ->
            when (profile.role) {
                UserRoles.OWNER, UserRoles.ADMIN -> true
                UserRoles.MAEKEL -> notice.targetTeam == "maekel" || notice.targetTeam in groupTargets
                UserRoles.SIRA_ASFETSAMI -> notice.targetTeam == "sira_asfetsami"
                UserRoles.AUDITOR -> notice.targetTeam in groupTargets
                else -> notice.targetTeam == "visitor"
            }
        }

        val filtered = roleScopedBroadcasts.filter { notice ->
            when (selectedTerminal) {
                "all_terminals" -> true
                "maekel" -> notice.targetTeam == "maekel"
                "sira_asfetsami" -> notice.targetTeam == "sira_asfetsami"
                "visitor" -> notice.targetTeam == "visitor"
                "group" -> notice.targetTeam in groupTargets
                else -> true
            }
        }

        // Notice Board Header & Separate Terminal Selector
        item(key = "notices_header") {
            val boardTitle = when (selectedTerminal) {
                "maekel" -> "ከኦዲት ለማዕከል የተላኩ ማስታወቂያዎች (${filtered.size})"
                "sira_asfetsami" -> "የስራ አስፈጻሚ ማስታወቂያዎች (${filtered.size})"
                "visitor" -> "ስለ ኦዲት አገልግሎት የሚገልጹ ማስታወቂያዎች (${filtered.size})"
                "group" -> "የቡድን ማስታወቂያ ሰሌዳ (${filtered.size})"
                else -> "የማስታወቂያ ሰሌዳ (${filtered.size})"
            }
            SectionHeader(
                title = boardTitle,
                actionLabel = if (canManage) "+ ማስታወቂያ ለጥፍ" else null,
                onAction = if (canManage) { { showNewBroadcastDialog = true } } else null
            )
            if (allowedTerminals.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allowedTerminals) { (k, l) ->
                        FilterChip(
                            selected = selectedTerminal == k,
                            onClick = { selectedTerminal = k },
                            label = { Text(l) },
                            modifier = Modifier.testTag("terminal_filter_$k")
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "notices_empty") {
                EmptyStateCard(
                    icon = Icons.Filled.Campaign,
                    title = "ምንም ማስታወቂያ የለም",
                    message = "በዚህ መድረክ የተለጠፉ ማስታወቂያዎች እዚህ ይታያሉ።"
                )
            }
        } else {
            items(filtered, key = { it.id }) { notice ->
                val hasRead = profile.uid in notice.readByUids
                val targetPillLabel = when (notice.targetTeam) {
                    "maekel" -> "ለማዕከል"
                    "sira_asfetsami" -> "ለስራ አስፈጻሚ"
                    "visitor" -> "ለጎብኚዎች"
                    "operational" -> "ክዋኔ"
                    "finance" -> "ፋይናንስ"
                    "bread_shift" -> "ዳቦ ፈረቃ"
                    else -> "የቡድን ማስታወቂያ"
                }
                PortalCard(accentColor = if (notice.priority == "urgent") AlertCrimson else null) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = notice.title,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = if (notice.priority == "urgent") "አስቸኳይ • $targetPillLabel" else targetPillLabel,
                            containerColor = if (notice.priority == "urgent") AlertCrimson.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (notice.priority == "urgent") AlertCrimson else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(notice.message, style = MaterialTheme.typography.bodyMedium)
                    if (notice.attachmentLabel.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = notice.attachmentLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HeritageGold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ላኪ: ${notice.authorName} • ያነበቡ: ${notice.readByUids.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canManage && allRecipients.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        val smsBody = formatSmsNoticeBody(
                                            title = notice.title,
                                            message = notice.message,
                                            urgent = notice.priority == "urgent",
                                            author = notice.authorName
                                        )
                                        launchBulkSmsComposer(
                                            context = context,
                                            phoneNumbers = allRecipients.map { it.phone },
                                            messageBody = smsBody
                                        )
                                    },
                                    modifier = Modifier.testTag("notice_send_sms_${notice.id}")
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = "በአጭር መልዕክት ላክ", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("መልዕክት")
                                }
                            }
                            if (hasRead) {
                                StatusPill("ተነቧል ✓", ComplianceEmerald.copy(alpha = 0.2f), ComplianceEmerald)
                            } else {
                                FilledTonalButton(
                                    onClick = { onAcknowledgeBroadcast(notice.id, notice.readByUids) },
                                    modifier = Modifier.testTag("ack_broadcast_${notice.id}")
                                ) { Text("አረጋግጥ") }
                            }
                            if (isOwner) {
                                IconButton(
                                    onClick = { deletingNotice = notice },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_broadcast_${notice.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "ማስታወቂያ ሰርዝ",
                                        tint = AlertCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewBroadcastDialog) {
        var title by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("all") }
        var priority by remember { mutableStateOf("normal") }
        var alsoSendSms by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showNewBroadcastDialog = false },
            title = { Text("አዲስ የቡድን ማስታወቂያ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("ርዕስ *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("መልዕክት *") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val targets = listOf(
                            "maekel" to "ለማዕከል",
                            "sira_asfetsami" to "ለስራ አስፈጻሚ",
                            "all" to "የቡድን ማስታወቂያ",
                            "visitor" to "ለጎብኚዎች",
                            "operational" to "ክዋኔ",
                            "finance" to "ፋይናንስ",
                            "bread_shift" to "ዳቦ"
                        )
                        items(targets) { (k, l) ->
                            FilterChip(selected = target == k, onClick = { target = k }, label = { Text(l) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = priority == "normal", onClick = { priority = "normal" }, label = { Text("መደበኛ") })
                        FilterChip(selected = priority == "urgent", onClick = { priority = "urgent" }, label = { Text("አስቸኳይ") })
                    }
                    if (allRecipients.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = alsoSendSms,
                                onCheckedChange = { alsoSendSms = it }
                            )
                            Text(
                                text = "በአጭር መልዕክት ለሁሉም (${allRecipients.size} ስልኮች) ላክ",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPublishBroadcast(
                            title,
                            message,
                            target,
                            priority,
                            if (alsoSendSms && allRecipients.isNotEmpty()) "አጭር መልዕክት (${allRecipients.size})" else "",
                            profile.displayName
                        )
                        if (alsoSendSms && allRecipients.isNotEmpty()) {
                            val smsBody = formatSmsNoticeBody(
                                title = title,
                                message = message,
                                urgent = priority == "urgent",
                                author = profile.displayName
                            )
                            launchBulkSmsComposer(context, allRecipients.map { it.phone }, smsBody)
                        }
                        showNewBroadcastDialog = false
                    },
                    enabled = title.isNotBlank() && message.isNotBlank(),
                    modifier = Modifier.testTag("confirm_post_notice_btn")
                ) { Text(if (alsoSendSms && allRecipients.isNotEmpty()) "ለጥፍ እና ላክ" else "ለጥፍ") }
            },
            dismissButton = {
                TextButton(onClick = { showNewBroadcastDialog = false }) { Text("ይቅር") }
            }
        )
    }

    if (isOwner) {
        deletingNotice?.let { target ->
            AlertDialog(
                onDismissRequest = { deletingNotice = null },
                title = { Text("ማስታወቂያ ይሰረዝ?") },
                text = {
                    Text("«${target.title}» ከማስታወቂያ ሰሌዳ ላይ በቋሚነት ይሰረዛል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteBroadcast(target.id)
                            deletingNotice = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_broadcast_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingNotice = null }) { Text("ይቅር") }
                }
            )
        }
    }
}

private fun formatSmsNoticeBody(
    title: String,
    message: String,
    urgent: Boolean,
    author: String
): String = buildString {
    append("[ወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲትና ኢንስፔክሽን")
    if (urgent) append(" - አስቸኳይ")
    appendLine("]")
    if (title.isNotBlank()) {
        appendLine(title.trim())
    }
    appendLine(message.trim())
    if (author.isNotBlank()) {
        append("— ${author.trim()}")
    }
}

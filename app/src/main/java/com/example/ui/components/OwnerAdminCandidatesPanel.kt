package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Owner-only LazyColumn items for managing Editable Admin Candidates (/admin_candidates).
 */
fun LazyListScope.ownerAdminCandidatesItems(
    candidates: List<AdminCandidate>,
    allUsers: List<UserProfile>,
    statusFilter: String,
    searchQuery: String,
    onStatusFilterChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAddCandidate: () -> Unit,
    onEditCandidate: (AdminCandidate) -> Unit,
    onDeleteCandidate: (AdminCandidate) -> Unit,
    onPromoteCandidate: (candidate: AdminCandidate, matchedUser: UserProfile) -> Unit
) {
    item(key = "candidates_header") {
        PortalCard(accentColor = HeritageGold) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የአስተዳዳሪ ዕጩዎች መዝገብ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    Text(
                        text = "ለአስተዳዳሪነት የሚታጩ አባላት (በኃላፊ ብቻ የሚስተካከል)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Filled.HowToReg,
                    contentDescription = "የአስተዳዳሪ ዕጩዎች",
                    tint = HeritageGold,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val shortlistedCount = candidates.count {
                    it.status == AdminCandidateStatuses.SHORTLISTED || it.status == AdminCandidateStatuses.NOMINATED
                }
                val approvedCount = candidates.count { it.status == AdminCandidateStatuses.APPROVED }
                CandidateMiniStat("ጠቅላላ", candidates.size.toString(), Modifier.weight(1f))
                CandidateMiniStat("በዕጩነት", shortlistedCount.toString(), Modifier.weight(1f))
                CandidateMiniStat("የጸደቁ", approvedCount.toString(), Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onAddCandidate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("add_admin_candidate_btn")
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("+ አዲስ የአስተዳዳሪ ዕጩ ጨምር")
            }
        }
    }

    item(key = "candidates_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "ፈልግ") },
                label = { Text("ዕጩ ፈልግ (በስም፣ ስልክ፣ ኢሜይል ወይም ክፍል)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_candidate_search_input")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val filters = listOf(
                    "all" to "ሁሉም (${candidates.size})",
                    AdminCandidateStatuses.SHORTLISTED to "የተመረጡ",
                    AdminCandidateStatuses.NOMINATED to "የታጩ",
                    AdminCandidateStatuses.APPROVED to "የጸደቁ",
                    AdminCandidateStatuses.DECLINED to "ውድቅ የተደረጉ"
                )
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { onStatusFilterChange(key) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("candidate_filter_$key")
                    )
                }
            }
        }
    }

    val query = searchQuery.trim().lowercase()
    val filtered = candidates.filter { c ->
        val statusMatch = statusFilter == "all" || c.status == statusFilter
        val textMatch = query.isBlank() ||
            c.fullName.lowercase().contains(query) ||
            c.email.lowercase().contains(query) ||
            c.phone.lowercase().contains(query) ||
            c.department.lowercase().contains(query) ||
            c.notes.lowercase().contains(query)
        statusMatch && textMatch
    }

    if (filtered.isEmpty()) {
        item(key = "candidates_empty") {
            EmptyStateCard(
                icon = Icons.Filled.PersonSearch,
                title = "ምንም የአስተዳዳሪ ዕጩ አልተመዘገበም",
                message = "የኦዲት ክፍል ኃላፊ ለአስተዳዳሪነት የሚታጩ አባላትን እዚህ መመዝገብ፣ ማስተካከልና ወደ አስተዳዳሪ ማሳደግ ይችላል።",
                actionLabel = "+ ዕጩ ጨምር",
                onAction = onAddCandidate
            )
        }
    } else {
        items(filtered, key = { it.id }) { candidate ->
            val matchedUser = remember(candidate.email, allUsers) {
                if (candidate.email.isBlank()) null
                else allUsers.firstOrNull { it.email.equals(candidate.email.trim(), ignoreCase = true) }
            }
            AdminCandidateCard(
                candidate = candidate,
                matchedUser = matchedUser,
                onEdit = { onEditCandidate(candidate) },
                onDelete = { onDeleteCandidate(candidate) },
                onPromote = { user -> onPromoteCandidate(candidate, user) }
            )
        }
    }
}

@Composable
private fun CandidateMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminCandidateCard(
    candidate: AdminCandidate,
    matchedUser: UserProfile?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPromote: (UserProfile) -> Unit
) {
    val context = LocalContext.current
    val (statusLabel, statusBg, statusFg) = when (candidate.status) {
        AdminCandidateStatuses.APPROVED -> Triple("የጸደቀ", ComplianceEmerald.copy(alpha = 0.2f), ComplianceEmerald)
        AdminCandidateStatuses.NOMINATED -> Triple("የታጨ", HeritageGold.copy(alpha = 0.22f), HeritageGold)
        AdminCandidateStatuses.DECLINED -> Triple("ውድቅ", AlertCrimson.copy(alpha = 0.2f), AlertCrimson)
        else -> Triple("የተመረጠ", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    }
    val roleLabel = when (candidate.proposedRole) {
        AdminCandidateRoles.OWNER -> "ኃላፊ"
        AdminCandidateRoles.DEPUTY_ADMIN -> "ምክትል አስተዳዳሪ"
        else -> "አስተዳዳሪ"
    }

    PortalCard(accentColor = if (candidate.status == AdminCandidateStatuses.APPROVED) ComplianceEmerald else HeritageGold) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "የታጨው ሚና: $roleLabel" + if (candidate.department.isNotBlank()) " • ${candidate.department}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = HeritageGold
                )
            }
            StatusPill(statusLabel, statusBg, statusFg)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (candidate.phone.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Phone, contentDescription = "ስልክ", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(6.dp))
                Text(candidate.phone, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (candidate.email.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Email, contentDescription = "ኢሜይል", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(6.dp))
                Text(candidate.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (candidate.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = candidate.notes,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action row: Edit, SMS (if phone), Delete
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledTonalButton(
                onClick = onEdit,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("edit_candidate_${candidate.id}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("አስተካክል")
            }

            if (normalizePhone(candidate.phone).length >= 7) {
                OutlinedButton(
                    onClick = {
                        launchBulkSmsComposer(
                            context = context,
                            phoneNumbers = listOf(candidate.phone),
                            messageBody = "ሰላም ${candidate.fullName}፣ በወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲትና ኢንስፔክሽን ክፍል ለ${roleLabel}ነት ታጭተዋል።"
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sms_candidate_${candidate.id}")
                ) {
                    Icon(Icons.Filled.Sms, contentDescription = "ለዕጩ መልዕክት ላክ", modifier = Modifier.size(16.dp))
                }
            }

            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("delete_candidate_${candidate.id}")
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "ዕጩ ሰርዝ", modifier = Modifier.size(16.dp))
            }
        }

        // 1-Tap Promote button when candidate's email matches a registered account
        if (matchedUser != null && matchedUser.role != UserRoles.OWNER) {
            val targetRole = UserRoles.ADMIN
            val alreadyGranted = matchedUser.status == UserStatuses.APPROVED && matchedUser.role == targetRole
            Spacer(modifier = Modifier.height(8.dp))
            if (alreadyGranted) {
                Text(
                    text = "✓ በፖርታሉ የአስተዳዳሪ ሚና አግኝቷል (${matchedUser.email})",
                    style = MaterialTheme.typography.labelSmall,
                    color = ComplianceEmerald
                )
            } else {
                Button(
                    onClick = { onPromote(matchedUser) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("promote_candidate_${candidate.id}")
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ወደ አስተዳዳሪ አሳድግ")
                }
            }
        }
    }
}

/**
 * Full editable dialog for adding or editing an Admin Candidate.
 * Supports manual entry OR 1-tap autofill from existing audit roster members or registered users.
 */
@Composable
fun AdminCandidateEditorDialog(
    initial: AdminCandidate?,
    teamRosters: List<TeamRosterMember>,
    allUsers: List<UserProfile>,
    onDismiss: () -> Unit,
    onSave: (AdminCandidate) -> Unit
) {
    var fullName by remember(initial) { mutableStateOf(initial?.fullName ?: "") }
    var phone by remember(initial) { mutableStateOf(initial?.phone ?: "") }
    var email by remember(initial) { mutableStateOf(initial?.email ?: "") }
    var department by remember(initial) { mutableStateOf(initial?.department ?: "") }
    var proposedRole by remember(initial) { mutableStateOf(initial?.proposedRole ?: AdminCandidateRoles.ADMIN) }
    var status by remember(initial) { mutableStateOf(initial?.status ?: AdminCandidateStatuses.SHORTLISTED) }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var showQuickPicker by remember { mutableStateOf(false) }

    val quickPickEntries = remember(allUsers, teamRosters) {
        buildList {
            allUsers.forEach { u ->
                val amRole = when (u.role) {
                    UserRoles.OWNER -> "ኃላፊ"
                    UserRoles.ADMIN -> "አስተዳዳሪ"
                    UserRoles.AUDITOR -> "ኦዲተር"
                    UserRoles.SIRA_ASFETSAMI -> "ሥራ አስፈጻሚ"
                    UserRoles.MAEKEL -> "ማዕከል"
                    else -> "ጎብኚ"
                }
                add(
                    QuadPick(
                        label = "${u.displayName} ($amRole)",
                        name = u.displayName,
                        phone = u.phone,
                        email = u.email,
                        dept = u.department
                    )
                )
            }
            teamRosters.forEach { m ->
                add(
                    QuadPick(
                        label = "${m.memberNamePlaceholder} — ${m.phone}",
                        name = m.memberNamePlaceholder,
                        phone = m.phone,
                        email = "",
                        dept = m.batchDepartment.ifBlank { m.section }
                    )
                )
            }
        }.distinctBy { it.name.trim().lowercase() + "|" + normalizePhone(it.phone) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) "አዲስ የአስተዳዳሪ ዕጩ ጨምር" else "የአስተዳዳሪ ዕጩ አስተካክል"
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (quickPickEntries.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showQuickPicker = !showQuickPicker },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("candidate_quick_pick_toggle")
                    ) {
                        Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (showQuickPicker) "ዝርዝር ደብቅ"
                            else "ከቡድን / ከተጠቃሚዎች ምረጥ"
                        )
                    }
                    if (showQuickPicker) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(6.dp)) {
                                quickPickEntries.take(15).forEach { pick ->
                                    TextButton(
                                        onClick = {
                                            fullName = pick.name
                                            if (pick.phone.isNotBlank()) phone = pick.phone
                                            if (pick.email.isNotBlank()) email = pick.email
                                            if (pick.dept.isNotBlank()) department = pick.dept
                                            showQuickPicker = false
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = pick.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("ሙሉ ስም *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candidate_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("ስልክ ቁጥር") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candidate_phone_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("ኢሜይል") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candidate_email_input")
                )
                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("ክፍል / ቡድን") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candidate_dept_input")
                )

                Text("የታጨው ሚና፡", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val roles = listOf(
                        AdminCandidateRoles.ADMIN to "አስተዳዳሪ",
                        AdminCandidateRoles.DEPUTY_ADMIN to "ምክትል አስተዳዳሪ"
                    )
                    items(roles) { (key, label) ->
                        FilterChip(
                            selected = proposedRole == key,
                            onClick = { proposedRole = key },
                            label = { Text(label) }
                        )
                    }
                }

                Text("ሁኔታ፡", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val statuses = listOf(
                        AdminCandidateStatuses.SHORTLISTED to "የተመረጠ",
                        AdminCandidateStatuses.NOMINATED to "የታጨ",
                        AdminCandidateStatuses.APPROVED to "የጸደቀ",
                        AdminCandidateStatuses.DECLINED to "ውድቅ"
                    )
                    items(statuses) { (key, label) ->
                        FilterChip(
                            selected = status == key,
                            onClick = { status = key },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ማስታወሻ / ግምገማ") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candidate_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AdminCandidate(
                            id = initial?.id ?: "",
                            fullName = fullName.trim(),
                            email = email.trim(),
                            phone = phone.trim(),
                            department = department.trim(),
                            proposedRole = proposedRole,
                            status = status,
                            notes = notes.trim()
                        )
                    )
                },
                enabled = fullName.isNotBlank(),
                modifier = Modifier.testTag("save_admin_candidate_btn")
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

private data class QuadPick(
    val label: String,
    val name: String,
    val phone: String,
    val email: String,
    val dept: String
)

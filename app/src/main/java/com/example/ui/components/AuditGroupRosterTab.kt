package com.example.ui.components

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SeedData
import com.example.data.model.TeamRosterMember
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Editable Audit Supervision Groups Sheet (ቡድን / Audit Oversight Roster)
 * Single-column (ነጠላ ዝርዝር) sheet format:
 * - Underlined header with arrow: `↳ <Department> ክፍልን የሚቆጣጠር ቡድን`
 * - Numbered rows: `1. Name - Phone (የቡድን መሪ)`
 * - Every member, phone, leader role, and group title is fully editable in Firestore.
 */
@Composable
fun AuditGroupRosterTab(
    fiscalYear: String,
    canManage: Boolean,
    isOwner: Boolean,
    teamRosters: List<TeamRosterMember>,
    onSaveTeamMember: (TeamRosterMember) -> Unit,
    onDeleteTeamMember: (String) -> Unit,
    onRenameTeamGroup: (memberIds: List<String>, newGroupTitle: String) -> Unit,
    onLoadOfficialAuditGroups: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }

    var editingMember by remember { mutableStateOf<TeamRosterMember?>(null) }
    var addDialogTargetGroup by remember { mutableStateOf<String?>(null) }
    var showAddNewGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<Pair<String, List<TeamRosterMember>>?>(null) }

    // Group members by `batchDepartment` (fallback to legacy section label if empty)
    val groupedRosters = remember(teamRosters, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isBlank()) {
            teamRosters
        } else {
            teamRosters.filter {
                it.memberNamePlaceholder.lowercase().contains(q) ||
                    it.phone.lowercase().contains(q) ||
                    it.batchDepartment.lowercase().contains(q) ||
                    it.roleTitle.lowercase().contains(q)
            }
        }

        val rawMap = filtered.groupBy { member ->
            member.batchDepartment.ifBlank {
                when (member.section) {
                    "leadership" -> "አመራር"
                    "finance" -> "ሒሳብና ንብረት ቁጥጥር ክፍልን የሚቆጣጠር ቡድን"
                    "bread_shift" -> "የጾም ዳቦ ዕለታዊ ፈረቃ ቡድን"
                    else -> "የኦዲት ክፍል ቡድን"
                }
            }
        }

        // Preserve exact 8-group sheet order first, then any custom groups alphabetically
        val orderedKeys = buildList {
            SeedData.DEFAULT_AUDIT_GROUP_ORDER.forEach { key ->
                if (rawMap.containsKey(key)) add(key)
            }
            rawMap.keys.filter { it !in this }.sorted().forEach { add(it) }
        }

        orderedKeys.map { title ->
            title to rawMap[title].orEmpty().sortedWith(
                compareBy<TeamRosterMember> {
                    when {
                        it.roleTitle.contains("የቡድን መሪ") && !it.roleTitle.contains("2") -> 0
                        it.roleTitle.contains("የቡድን መሪ 2") -> 1
                        else -> 2
                    }
                }.thenBy { it.sortOrder }.thenBy { it.memberNamePlaceholder }
            )
        }
    }

    val allGroupTitles = remember(teamRosters) {
        (SeedData.DEFAULT_AUDIT_GROUP_ORDER + teamRosters.map { it.batchDepartment }.filter { it.isNotBlank() }).distinct()
    }

    val hasOfficialSheetLoaded = remember(teamRosters) {
        teamRosters.any { it.batchDepartment in SeedData.DEFAULT_AUDIT_GROUP_ORDER }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Controls & Toolbar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("በስም፣ ስልክ ወይም ቡድን ይፈልጉ…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "ፍለጋውን አጽዳ")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("team_search_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    if (canManage) {
                        Button(
                            onClick = {
                                addDialogTargetGroup = groupedRosters.firstOrNull()?.first
                                    ?: SeedData.DEFAULT_AUDIT_GROUP_ORDER.first()
                            },
                            modifier = Modifier.testTag("add_group_member_btn")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("+ አባል")
                        }

                        FilledTonalButton(
                            onClick = { showAddNewGroupDialog = true },
                            modifier = Modifier.testTag("add_new_group_btn")
                        ) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("+ አዲስ ቡድን")
                        }

                        if (!hasOfficialSheetLoaded) {
                            OutlinedButton(
                                onClick = onLoadOfficialAuditGroups,
                                modifier = Modifier.testTag("load_official_8_groups_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("8 ቡድኖችን ጫን")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            MediaAndExportUtils.exportTextSectionsAsPdf(
                                context = context,
                                fileName = "WKU_Audit_Control_Groups_Roster",
                                reportTitle = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲት ክፍል — የክፍላት መቆጣጠሪያ ቡድኖች ዝርዝር",
                                fiscalYear = fiscalYear,
                                leaderTitle = "ኦዲትና ኢንስፔክሽን ክፍል",
                                leaderName = "${groupedRosters.size} ቡድኖች (${teamRosters.size} አባላት)",
                                sections = groupedRosters.map { (groupTitle, members) ->
                                    groupTitle to members.mapIndexed { idx, m ->
                                        val badge = formatLeaderBadge(m.roleTitle)
                                        "${idx + 1} | ${m.memberNamePlaceholder}$badge | ${m.phone}"
                                    }
                                }
                            )
                        },
                        modifier = Modifier.testTag("export_roster_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ፒዲኤፍ")
                    }

                    OutlinedButton(
                        onClick = {
                            MediaAndExportUtils.exportTextSectionsAsDocx(
                                context = context,
                                fileName = "WKU_Audit_Control_Groups_Roster",
                                reportTitle = "የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ ኦዲት ክፍል — የክፍላት መቆጣጠሪያ ቡድኖች ዝርዝር",
                                fiscalYear = fiscalYear,
                                leaderTitle = "ኦዲትና ኢንስፔክሽን ክፍል",
                                leaderName = "${groupedRosters.size} ቡድኖች (${teamRosters.size} አባላት)",
                                sections = groupedRosters.map { (groupTitle, members) ->
                                    groupTitle to (
                                        listOf("ተ.ቁ | ሙሉ ስም | ኃላፊነት | ስልክ ቁጥር") +
                                            members.mapIndexed { idx, m ->
                                                "${idx + 1} | ${m.memberNamePlaceholder} | ${m.roleTitle.ifBlank { "አባል" }} | ${m.phone.ifBlank { "—" }}"
                                            }
                                        )
                                }
                            )
                        },
                        modifier = Modifier.testTag("export_roster_docx_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ወርድ")
                    }
                }
            }
        }

        // Empty state or Official 2-Column / Single-Column Paper Sheet
        if (groupedRosters.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Groups,
                    title = "የቡድን ዝርዝር አልተገኘም",
                    message = if (canManage) {
                        "የ8ቱን የክፍላት መቆጣጠሪያ ቡድኖች ዝርዝር (62 አባላት) ለመጫን ከታች ያለውን ቁልፍ ይጫኑ ወይም አዲስ አባል ይጨምሩ።"
                    } else {
                        "የቡድን ዝርዝር ገና አልተጫነም።"
                    },
                    actionLabel = if (canManage) "8ቱን ቡድኖች ጫን" else null,
                    onAction = if (canManage) onLoadOfficialAuditGroups else null
                )
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("roster_single_column_sheet")
                ) {
                    // Single-column (ነጠላ ዝርዝር) mobile-optimized view with underlined arrow headers & numbered rows
                    Column(
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        groupedRosters.forEachIndexed { idx, (title, members) ->
                            AuditGroupPaperBlock(
                                groupTitle = title,
                                members = members,
                                canManage = canManage,
                                onAddMemberToGroup = { addDialogTargetGroup = title },
                                onRenameGroup = { renamingGroup = title to members },
                                onEditMember = { editingMember = it },
                                onCallPhone = { phone -> dialPhone(context, phone) }
                            )
                            if (idx < groupedRosters.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            if (canManage) {
                item {
                    Text(
                        text = "ማስታወሻ፡ ማንኛውንም አባል ለማስተካከል ወይም ለመሰረዝ ስሙን ይንኩ፤ የቡድን ርዕስ ለመቀየር አርትዕ ወይም አዲስ አባል ለመጨመር + ይጫኑ።",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Dialog 1: Edit Existing Member OR Add Member to a Specific Group
    val activeMemberToEdit = editingMember
    val targetGroupForAdd = addDialogTargetGroup
    if (activeMemberToEdit != null || targetGroupForAdd != null) {
        val isNew = activeMemberToEdit == null
        val initialGroup = activeMemberToEdit?.batchDepartment?.ifBlank { SeedData.DEFAULT_AUDIT_GROUP_ORDER.first() }
            ?: targetGroupForAdd.orEmpty()
        var selectedGroup by remember(activeMemberToEdit, targetGroupForAdd) { mutableStateOf(initialGroup) }
        var memberName by remember(activeMemberToEdit, targetGroupForAdd) { mutableStateOf(activeMemberToEdit?.memberNamePlaceholder.orEmpty()) }
        var phone by remember(activeMemberToEdit, targetGroupForAdd) { mutableStateOf(activeMemberToEdit?.phone.orEmpty()) }
        var roleTitle by remember(activeMemberToEdit, targetGroupForAdd) { mutableStateOf(activeMemberToEdit?.roleTitle?.ifBlank { "አባል" } ?: "አባል") }
        var groupMenuExpanded by remember { mutableStateOf(false) }

        val rolePresets = listOf("አባል", "የቡድን መሪ", "የቡድን መሪ 2")

        AlertDialog(
            onDismissRequest = { editingMember = null; addDialogTargetGroup = null },
            title = { Text(if (isNew) "አዲስ የቡድን አባል ጨምር" else "የቡድን አባል አስተካክል") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    // Group Selector Dropdown
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedGroup,
                            onValueChange = { selectedGroup = it },
                            label = { Text("የሚመደብበት ቡድን *") },
                            trailingIcon = {
                                IconButton(onClick = { groupMenuExpanded = true }) {
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "ቡድን ይምረጡ")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = groupMenuExpanded,
                            onDismissRequest = { groupMenuExpanded = false }
                        ) {
                            allGroupTitles.forEach { grpTitle ->
                                DropdownMenuItem(
                                    text = { Text(grpTitle, fontSize = 13.sp) },
                                    onClick = {
                                        selectedGroup = grpTitle
                                        groupMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = it },
                        label = { Text("የአባል ሙሉ ስም *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("ስልክ ቁጥር (ለምሳሌ 09...)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("የቡድን ኃላፊነት:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        rolePresets.forEach { preset ->
                            FilterChip(
                                selected = roleTitle == preset,
                                onClick = { roleTitle = preset },
                                label = { Text(preset, fontSize = 12.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = roleTitle,
                        onValueChange = { roleTitle = it },
                        label = { Text("የሥራ ድርሻ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (activeMemberToEdit != null && isOwner) {
                        OutlinedButton(
                            onClick = {
                                onDeleteTeamMember(activeMemberToEdit.id)
                                editingMember = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ከቡድኑ ሰርዝ")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val base = activeMemberToEdit ?: TeamRosterMember(
                            sortOrder = (teamRosters.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
                        )
                        val inferredSection = when {
                            selectedGroup.contains("ስራ አስፈጻሚ") || selectedGroup.contains("ሥራ አስፈጻሚ") || selectedGroup.contains("ጽሕፈት ቤት") -> "sira_asfetsami"
                            selectedGroup.contains("ማዕከል") -> "maekel"
                            selectedGroup.contains("ሒሳብ") || selectedGroup.contains("ንብረት") -> "finance"
                            else -> "operational"
                        }
                        onSaveTeamMember(
                            base.copy(
                                section = inferredSection,
                                batchDepartment = selectedGroup.trim(),
                                memberNamePlaceholder = memberName.trim(),
                                phone = phone.trim(),
                                roleTitle = roleTitle.trim().ifBlank { "አባል" }
                            )
                        )
                        editingMember = null
                        addDialogTargetGroup = null
                    },
                    enabled = memberName.isNotBlank() && selectedGroup.isNotBlank()
                ) { Text("አስቀምጥ") }
            },
            dismissButton = {
                TextButton(onClick = { editingMember = null; addDialogTargetGroup = null }) {
                    Text("ይቅር")
                }
            }
        )
    }

    // Dialog 2: Create Brand-New Audit Group with its First Member
    if (showAddNewGroupDialog) {
        var newGroupTitle by remember { mutableStateOf("") }
        var leaderName by remember { mutableStateOf("") }
        var leaderPhone by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddNewGroupDialog = false },
            title = { Text("አዲስ የቁጥጥር ቡድን ፍጠር") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newGroupTitle,
                        onValueChange = { newGroupTitle = it },
                        label = { Text("የቡድን ርዕስ (ለምሳሌ ... ክፍልን የሚቆጣጠር ቡድን) *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = leaderName,
                        onValueChange = { leaderName = it },
                        label = { Text("የመጀመሪያ አባል / የቡድን መሪ ስም *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = leaderPhone,
                        onValueChange = { leaderPhone = it },
                        label = { Text("ስልክ ቁጥር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nextOrder = ((teamRosters.maxOfOrNull { it.sortOrder } ?: 0L) + 1L).coerceAtMost(500L)
                        val inferredSection = when {
                            newGroupTitle.contains("ስራ አስፈጻሚ") || newGroupTitle.contains("ሥራ አስፈጻሚ") || newGroupTitle.contains("ጽሕፈት ቤት") -> "sira_asfetsami"
                            newGroupTitle.contains("ማዕከል") -> "maekel"
                            newGroupTitle.contains("ሒሳብ") || newGroupTitle.contains("ንብረት") -> "finance"
                            else -> "operational"
                        }
                        onSaveTeamMember(
                            TeamRosterMember(
                                section = inferredSection,
                                batchDepartment = newGroupTitle.trim(),
                                memberNamePlaceholder = leaderName.trim(),
                                phone = leaderPhone.trim(),
                                roleTitle = "የቡድን መሪ",
                                sortOrder = nextOrder
                            )
                        )
                        showAddNewGroupDialog = false
                    },
                    enabled = newGroupTitle.isNotBlank() && leaderName.isNotBlank()
                ) { Text("ቡድን ፍጠር") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNewGroupDialog = false }) { Text("ይቅር") }
            }
        )
    }

    // Dialog 3: Rename Existing Group Header
    renamingGroup?.let { (oldTitle, members) ->
        var updatedTitle by remember(oldTitle) { mutableStateOf(oldTitle) }
        AlertDialog(
            onDismissRequest = { renamingGroup = null },
            title = { Text("የቡድን ርዕስ አስተካክል") },
            text = {
                OutlinedTextField(
                    value = updatedTitle,
                    onValueChange = { updatedTitle = it },
                    label = { Text("አዲስ የቡድን ርዕስ *") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameTeamGroup(members.map { it.id }, updatedTitle.trim())
                        renamingGroup = null
                    },
                    enabled = updatedTitle.isNotBlank() && updatedTitle.trim() != oldTitle
                ) { Text("ቀይር") }
            },
            dismissButton = {
                TextButton(onClick = { renamingGroup = null }) { Text("ይቅር") }
            }
        )
    }
}

@Composable
private fun AuditGroupPaperBlock(
    groupTitle: String,
    members: List<TeamRosterMember>,
    canManage: Boolean,
    onAddMemberToGroup: () -> Unit,
    onRenameGroup: () -> Unit,
    onEditMember: (TeamRosterMember) -> Unit,
    onCallPhone: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Underlined Group Header matching `↳ <Department> ክፍልን የሚቆጣጠር ቡድን`
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "↳ ",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = groupTitle,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (canManage) {
                IconButton(
                    onClick = onRenameGroup,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "የቡድን ርዕስ ቀይር",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onAddMemberToGroup,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddCircleOutline,
                        contentDescription = "ወደ ቡድኑ አባል ጨምር",
                        tint = ComplianceEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Exact numbered list: `1. ዳንኤል ደረጄ - 0956951254 (የቡድን መሪ)`
        members.forEachIndexed { idx, member ->
            val leaderBadge = formatLeaderBadge(member.roleTitle)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canManage) { onEditMember(member) }
                    .padding(vertical = 3.dp, horizontal = 2.dp)
                    .testTag("roster_member_${member.id}")
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)) {
                            append("${idx + 1}. ")
                        }
                        withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)) {
                            append(member.memberNamePlaceholder.ifBlank { "[ስም]" })
                        }
                        if (member.phone.isNotBlank()) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                append(" - ${member.phone}")
                            }
                        }
                        if (leaderBadge.isNotBlank()) {
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    color = HeritageGold,
                                    textDecoration = TextDecoration.Underline
                                )
                            ) {
                                append(leaderBadge)
                            }
                        }
                    },
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f)
                )

                if (member.phone.isNotBlank()) {
                    IconButton(
                        onClick = { onCallPhone(member.phone) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Phone,
                            contentDescription = "ደውል",
                            tint = ComplianceEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatLeaderBadge(roleTitle: String): String {
    val clean = roleTitle.trim()
    return when {
        clean.isBlank() || clean == "አባል" -> ""
        clean.startsWith("(") && clean.endsWith(")") -> " $clean"
        else -> " ($clean)"
    }
}

private fun dialPhone(context: android.content.Context, phone: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_DIAL, "tel:${phone.trim()}".toUri())
        context.startActivity(intent)
    }
}

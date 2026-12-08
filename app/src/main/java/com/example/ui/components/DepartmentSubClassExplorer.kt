package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Interactive state holder for the Department Sub-Class Explorer inside a single LazyColumn.
 */
@Stable
class DepartmentExplorerState(initialSubClassCode: String?) {
    var searchQuery by mutableStateOf("")
    var showDeptGeneralDuties by mutableStateOf(false)
    var showDeptOfficeRoles by mutableStateOf(false)
    var expandedSubClassCodes by mutableStateOf(
        if (initialSubClassCode != null) setOf(initialSubClassCode) else emptySet()
    )
    var expandedBranchCodes by mutableStateOf<Set<String>>(emptySet())
    var expandedSpecialKeys by mutableStateOf<Set<String>>(emptySet())
    var expandedSubOfficeCodes by mutableStateOf<Set<String>>(emptySet())

    fun toggleSubClass(code: String) {
        expandedSubClassCodes = if (code in expandedSubClassCodes) {
            expandedSubClassCodes - code
        } else {
            expandedSubClassCodes + code
        }
    }

    fun toggleBranch(code: String) {
        expandedBranchCodes = if (code in expandedBranchCodes) {
            expandedBranchCodes - code
        } else {
            expandedBranchCodes + code
        }
    }

    fun toggleSpecialRole(key: String) {
        expandedSpecialKeys = if (key in expandedSpecialKeys) {
            expandedSpecialKeys - key
        } else {
            expandedSpecialKeys + key
        }
    }

    fun toggleSubOffice(code: String) {
        expandedSubOfficeCodes = if (code in expandedSubOfficeCodes) {
            expandedSubOfficeCodes - code
        } else {
            expandedSubOfficeCodes + code
        }
    }

    fun expandAll(charter: DepartmentCharterDetail) {
        expandedSubClassCodes = charter.subClasses.map { it.code }.toSet()
        expandedBranchCodes = charter.subClasses.flatMap { sub -> sub.branches.map { it.code } }.toSet()
        expandedSpecialKeys = charter.subClasses.flatMap { sub ->
            sub.specialHierarchy?.roles?.map { "${sub.code}_${it.code}" }.orEmpty()
        }.toSet()
    }

    fun collapseAll() {
        expandedSubClassCodes = emptySet()
        expandedBranchCodes = emptySet()
        expandedSpecialKeys = emptySet()
        expandedSubOfficeCodes = emptySet()
    }
}

@Composable
fun rememberDepartmentExplorerState(charter: DepartmentCharterDetail?): DepartmentExplorerState {
    return remember(charter?.departmentId) {
        DepartmentExplorerState(charter?.subClasses?.firstOrNull()?.code)
    }
}

/**
 * Emits all official PDF sub-class, branch, office role, and special hierarchy items
 * directly into the parent LazyColumn so scrolling stays unified and smooth.
 */
fun LazyListScope.departmentCharterExplorerItems(
    charter: DepartmentCharterDetail,
    state: DepartmentExplorerState
) {
    val query = state.searchQuery.trim()
    val filteredSubClasses = if (query.isBlank()) {
        charter.subClasses
    } else {
        charter.subClasses.filter { it.matchesQuery(query) }
    }

    // 1. Official Charter Summary Card (PDF Reference + Counts)
    item(key = "charter_summary_${charter.departmentId}") {
        CharterOverviewCard(charter = charter)
    }

    // 2. Department General Duties Accordion
    item(key = "dept_general_duties_${charter.departmentId}") {
        CollapsibleSectionCard(
            title = "የክፍሉ አጠቃላይ ተግባርና ኃላፊነት",
            subtitle = "አጠቃላይ የክፍል ተግባራት (${charter.generalDuties.size})",
            badgeText = "${charter.generalDuties.size}",
            accentColor = MaterialTheme.colorScheme.primary,
            expanded = state.showDeptGeneralDuties,
            onToggle = { state.showDeptGeneralDuties = !state.showDeptGeneralDuties },
            testTag = "toggle_dept_general_duties"
        ) {
            NumberedDutyList(duties = charter.generalDuties)
        }
    }

    // 3. Department Office Leadership Accordion (ሰብሳቢ / ምክትል ሰብሳቢ / ፀሐፊ)
    item(key = "dept_office_roles_${charter.departmentId}") {
        CollapsibleSectionCard(
            title = "የክፍል ጽ/ቤት አመራር ኃላፊነቶች",
            subtitle = "የክፍል ጽ/ቤት፡ ሰብሳቢ (9) • ም/ሰብሳቢ (4) • ፀሐፊ (8)",
            badgeText = "3 ሚናዎች",
            accentColor = HeritageGold,
            expanded = state.showDeptOfficeRoles,
            onToggle = { state.showDeptOfficeRoles = !state.showDeptOfficeRoles },
            testTag = "toggle_dept_office_roles"
        ) {
            OfficeRolesTabBlock(roles = charter.officeRoles)
        }
    }

    // 4. Sub-Classes Search & Expand/Collapse Header
    item(key = "subclasses_controls_${charter.departmentId}") {
        val allExpanded = charter.subClasses.isNotEmpty() &&
            charter.subClasses.all { it.code in state.expandedSubClassCodes }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ንዑሳን ክፍላት እና ዘርፎች (${charter.subClasses.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "እያንዳንዱን ንዑስ ክፍል በመንካት ዝርዝር ተግባራትንና ዘርፎችን ይመልከቱ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        if (allExpanded) state.collapseAll() else state.expandAll(charter)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_expand_all_subclasses")
                ) {
                    Text(if (allExpanded) "ሁሉንም ዝጋ" else "ሁሉንም ክፈት")
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { state.searchQuery = it },
                placeholder = { Text("ንዑስ ክፍል፣ ዘርፍ ወይም ተግባር ፈልግ...") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "ፈልግ")
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { state.searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "አጽዳ")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subclass_search_input")
            )
        }
    }

    if (filteredSubClasses.isEmpty()) {
        item(key = "subclass_no_match") {
            EmptyStateCard(
                icon = Icons.Filled.SearchOff,
                title = "ምንም ተዛማጅ ንዑስ ክፍል አልተገኘም",
                message = "ለ \"${state.searchQuery}\" ተዛማጅ ንዑስ ክፍል ወይም ዘርፍ የለም።",
                actionLabel = "ፍለጋውን አጽዳ",
                onAction = { state.searchQuery = "" }
            )
        }
    } else {
        items(filteredSubClasses, key = { "subclass_${charter.departmentId}_${it.code}" }) { subClass ->
            val isExpanded = query.isNotBlank() || subClass.code in state.expandedSubClassCodes
            SubClassAccordionCard(
                subClass = subClass,
                expanded = isExpanded,
                forceExpandChildren = query.isNotBlank(),
                expandedBranchCodes = state.expandedBranchCodes,
                expandedSpecialKeys = state.expandedSpecialKeys,
                subOfficeExpanded = subClass.code in state.expandedSubOfficeCodes,
                onToggleSubClass = { state.toggleSubClass(subClass.code) },
                onToggleBranch = { state.toggleBranch(it) },
                onToggleSpecialRole = { state.toggleSpecialRole(it) },
                onToggleSubOffice = { state.toggleSubOffice(subClass.code) }
            )
        }
    }
}

@Composable
private fun CharterOverviewCard(charter: DepartmentCharterDetail) {
    PortalCard(accentColor = MaterialTheme.colorScheme.primary) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            StatusPill(
                text = "መዋቅር ፩ • ${charter.pdfSectionNumber} (${charter.pdfPageRange})",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = charter.accountabilityAmharic,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = HeritageGold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricMiniTile(
                value = "${charter.subClasses.size}",
                label = "ንዑሳን ክፍላት",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                value = "${charter.totalBranchesCount}",
                label = "ዘርፎች",
                accent = AuditSapphire,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                value = "${charter.generalDuties.size}",
                label = "ዋና ተግባራት",
                accent = ComplianceEmerald,
                modifier = Modifier.weight(1f)
            )
            if (charter.totalSpecialRolesCount > 0) {
                MetricMiniTile(
                    value = "${charter.totalSpecialRolesCount}",
                    label = "ልዩ መዋቅር",
                    accent = HeritageGold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricMiniTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CollapsibleSectionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    accentColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag(testTag)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    text = badgeText,
                    containerColor = accentColor.copy(alpha = 0.16f),
                    contentColor = accentColor
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "ዝጋ" else "ክፈት",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(10.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun SubClassAccordionCard(
    subClass: SubClassDetail,
    expanded: Boolean,
    forceExpandChildren: Boolean,
    expandedBranchCodes: Set<String>,
    expandedSpecialKeys: Set<String>,
    subOfficeExpanded: Boolean,
    onToggleSubClass: () -> Unit,
    onToggleBranch: (String) -> Unit,
    onToggleSpecialRole: (String) -> Unit,
    onToggleSubOffice: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Sub-Class Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleSubClass)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("subclass_card_${subClass.code}")
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = subClass.code,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (subClass.branches.isNotEmpty()) {
                            StatusPill(
                                text = "${subClass.branches.size} ዘርፎች",
                                containerColor = AuditSapphire.copy(alpha = 0.16f),
                                contentColor = AuditSapphire
                            )
                        }
                        if (subClass.specialHierarchy != null) {
                            StatusPill(
                                text = "${subClass.specialHierarchy.roles.size} ልዩ ሚናዎች",
                                containerColor = HeritageGold.copy(alpha = 0.18f),
                                contentColor = HeritageGold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subClass.amharicName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${subClass.generalDuties.size} ተግባራት",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "ንዑስ ክፍል ዝጋ" else "ንዑስ ክፍል ክፈት",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                    // A. General Duties of Sub-Class
                    Text(
                        text = "የንዑስ ክፍሉ ተግባርና ኃላፊነት (${subClass.generalDuties.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    NumberedDutyList(duties = subClass.generalDuties)

                    // B. Branches (ዘርፎች)
                    if (subClass.branches.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        Text(
                            text = "በንዑስ ክፍሉ ሥር የሚገኙ ዘርፎች (${subClass.branches.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AuditSapphire
                        )
                        subClass.branches.forEach { branch ->
                            val branchOpen = forceExpandChildren || branch.code in expandedBranchCodes
                            BranchCard(
                                branch = branch,
                                expanded = branchOpen,
                                onToggle = { onToggleBranch(branch.code) }
                            )
                        }
                    }

                    // C. Special Sub-Structure (Family Hierarchy / Batch Committee)
                    if (subClass.specialHierarchy != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        SpecialHierarchySection(
                            subClassCode = subClass.code,
                            group = subClass.specialHierarchy,
                            forceExpandRoles = forceExpandChildren,
                            expandedSpecialKeys = expandedSpecialKeys,
                            onToggleRole = onToggleSpecialRole
                        )
                    }

                    // D. Sub-Class Office Roles (ሰብሳቢ / ምክትል ሰብሳቢ / ፀሐፊ)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onToggleSubOffice)
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("sub_office_toggle_${subClass.code}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Badge,
                                    contentDescription = "የንዑስ ክፍል ጽ/ቤት",
                                    tint = HeritageGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "የንዑስ ክፍል ጽ/ቤት፡ ሰብሳቢ (6) • ም/ሰብሳቢ (4) • ፀሐፊ (5)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (subOfficeExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (subOfficeExpanded) "ዝጋ" else "ክፈት"
                                )
                            }
                            AnimatedVisibility(visible = subOfficeExpanded) {
                                Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                                    OfficeRolesTabBlock(roles = subClass.officeRoles)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BranchCard(
    branch: SectorBranchDetail,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AuditSapphire.copy(alpha = if (expanded) 0.6f else 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("branch_card_${branch.code}")
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = branch.code,
                            containerColor = AuditSapphire.copy(alpha = 0.18f),
                            contentColor = AuditSapphire
                        )
                        Text(
                            text = "${branch.duties.size} ተግባራት",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = branch.amharicName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "ዘርፍ ዝጋ" else "ዘርፍ ክፈት",
                    tint = AuditSapphire
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(8.dp))
                    NumberedDutyList(duties = branch.duties, accentColor = AuditSapphire)
                }
            }
        }
    }
}

@Composable
private fun SpecialHierarchySection(
    subClassCode: String,
    group: SpecialHierarchyGroup,
    forceExpandRoles: Boolean,
    expandedSpecialKeys: Set<String>,
    onToggleRole: (String) -> Unit
) {
    Surface(
        color = HeritageGold.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HeritageGold.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AccountTree,
                    contentDescription = group.amharicTitle,
                    tint = HeritageGold,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = group.amharicTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                }
            }

            if (group.overviewRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "አጠቃላይ የአደረጃጀት መመሪያዎች",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    group.overviewRules.forEach { rule ->
                        Text(
                            text = "• $rule",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            group.roles.forEach { role ->
                val key = "${subClassCode}_${role.code}"
                val isOpen = forceExpandRoles || key in expandedSpecialKeys
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleRole(key) }
                                .heightIn(min = 50.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("special_role_$key")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(HeritageGold.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = role.code,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = HeritageGold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = role.amharicTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                imageVector = if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isOpen) "ዝጋ" else "ክፈት",
                                tint = HeritageGold
                            )
                        }
                        AnimatedVisibility(visible = isOpen) {
                            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                Spacer(modifier = Modifier.height(8.dp))
                                NumberedDutyList(duties = role.duties, accentColor = HeritageGold)
                            }
                        }
                    }
                }
            }

            if (!group.ethicalStandardsOrNotesTitle.isNullOrBlank() && group.ethicalStandardsOrNotes.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            text = group.ethicalStandardsOrNotesTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ComplianceEmerald
                        )
                        group.ethicalStandardsOrNotes.forEach { itemText ->
                            Text(
                                text = itemText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficeRolesTabBlock(roles: List<OfficeRoleDuties>) {
    var selectedRoleIdx by remember { mutableIntStateOf(0) }
    val activeRole = roles.getOrNull(selectedRoleIdx) ?: return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            roles.forEachIndexed { idx, role ->
                FilterChip(
                    selected = selectedRoleIdx == idx,
                    onClick = { selectedRoleIdx = idx },
                    label = {
                        Text(
                            text = "${role.amharicRole.removePrefix("የክፍሉ ").removePrefix("የንዑስ ክፍሉ ")} (${role.duties.size})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            text = activeRole.amharicRole,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = HeritageGold
        )
        NumberedDutyList(duties = activeRole.duties, accentColor = HeritageGold)
    }
}

@Composable
private fun NumberedDutyList(
    duties: List<String>,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        duties.forEachIndexed { index, duty ->
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = duty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun SubClassDetail.matchesQuery(query: String): Boolean {
    val q = query.lowercase()
    if (code.lowercase().contains(q) || amharicName.lowercase().contains(q) || englishName.lowercase().contains(q)) {
        return true
    }
    if (generalDuties.any { it.lowercase().contains(q) }) return true
    if (branches.any { b ->
            b.code.lowercase().contains(q) ||
                b.amharicName.lowercase().contains(q) ||
                b.englishName.lowercase().contains(q) ||
                b.duties.any { it.lowercase().contains(q) }
        }
    ) return true
    val sh = specialHierarchy
    if (sh != null) {
        if (sh.amharicTitle.lowercase().contains(q) || sh.englishTitle.lowercase().contains(q)) return true
        if (sh.overviewRules.any { it.lowercase().contains(q) }) return true
        if (sh.ethicalStandardsOrNotes.any { it.lowercase().contains(q) }) return true
        if (sh.roles.any { r ->
                r.amharicTitle.lowercase().contains(q) ||
                    r.englishTitle.lowercase().contains(q) ||
                    r.duties.any { it.lowercase().contains(q) }
            }
        ) return true
    }
    return false
}

package com.example.ui.screens

import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Module 1: 10 Official Gibi Gubae Departments Directory & 5-Tab Detail Workspace.
 */
@Composable
fun DepartmentsScreen(
    profile: UserProfile,
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    monthlyPlans: List<MonthlyActionPlan>,
    financeLedger: List<FinanceLedgerEntry>,
    annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    onUpdateDepartment: (deptId: String, leader: String, secretary: String, alloc: Double, spent: Double, execPct: Double) -> Unit,
    onUpdateDepartmentBudgetFromFile: (deptId: String, allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit,
    onAddAnnualDocument: (DepartmentAnnualDocument) -> Unit = {},
    onDeleteAnnualDocument: (String) -> Unit = {},
    onCreateDeptGoal: (StrategicPlanTask) -> Unit,
    onCreateMonthlyPlan: (MonthlyActionPlan) -> Unit,
    onSeedOfficialTemplates: () -> Unit
) {
    val canManage = profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN
    val showBudgetInfo = profile.role != UserRoles.VISITOR && profile.role != UserRoles.AUDITOR
    val secretariatOffice = remember(departments) {
        departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
            ?: SeedData.officialSecretariatOffice()
    }
    val realTenDepartments = remember(departments) {
        departments
            .filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
            .sortedBy { it.sortOrder }
    }
    var selectedDeptId by remember { mutableStateOf<String?>(null) }
    val selectedDept = remember(selectedDeptId, secretariatOffice, realTenDepartments) {
        when (selectedDeptId) {
            null -> null
            ExecutiveOfficeIds.SECRETARIAT_ID -> secretariatOffice
            else -> realTenDepartments.firstOrNull { it.id == selectedDeptId }
        }
    }

    if (selectedDept != null) {
        BackHandler { selectedDeptId = null }
        DepartmentDetailWorkspace(
            dept = selectedDept,
            profile = profile,
            fiscalYear = fiscalYear,
            deptTasks = strategicTasks.filter { it.departmentId == selectedDept.id },
            deptMonthlyPlans = monthlyPlans.filter { it.departmentId == selectedDept.id },
            deptLedger = financeLedger.filter { it.departmentId == selectedDept.id },
            deptAnnualDocs = annualDocuments.filter { it.departmentId == selectedDept.id },
            onBack = { selectedDeptId = null },
            onUpdateDepartment = onUpdateDepartment,
            onUpdateDepartmentBudgetFromFile = onUpdateDepartmentBudgetFromFile,
            onAddAnnualDocument = onAddAnnualDocument,
            onDeleteAnnualDocument = onDeleteAnnualDocument,
            onCreateDeptGoal = onCreateDeptGoal,
            onCreateMonthlyPlan = onCreateMonthlyPlan
        )
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Superior Administrative Office: ጽሕፈት ቤት (NOT counted among the 10 departments)
            item(key = "secretariat_office_header") {
                SectionHeader(
                    title = "ጽሕፈት ቤት — የክፍላት የበላይ አስተዳዳሪ",
                    subtitle = "እራሱን የቻለ ክፍል ሳይሆን የ10ሩ ክፍላት የበላይ አስተዳዳሪ (3 አባላት፡ ሰብሳቢ፣ ምክትል ሰብሳቢ እና ጸሐፊ)"
                )
            }
            item(key = "secretariat_office_card") {
                val secDocCount = annualDocuments.count { it.departmentId == secretariatOffice.id }
                val secMonthlyCount = monthlyPlans.count { it.departmentId == secretariatOffice.id }
                Surface(
                    onClick = { selectedDeptId = ExecutiveOfficeIds.SECRETARIAT_ID },
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("secretariat_office_card")
                ) {
                    PortalCard(accentColor = HeritageGold) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    text = "ጽሕፈት ቤት • የበላይ አስተዳዳሪ",
                                    containerColor = HeritageGold.copy(alpha = 0.2f),
                                    contentColor = HeritageGold
                                )
                                StatusPill(
                                    text = "3 አባላት (ክፍል ያልሆነ)",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            StatusPill(
                                text = "${secretariatOffice.executionPercent.toInt()}%",
                                containerColor = if (secretariatOffice.executionPercent >= 70) ComplianceEmerald.copy(alpha = 0.2f) else HeritageGold.copy(alpha = 0.2f),
                                contentColor = if (secretariatOffice.executionPercent >= 70) ComplianceEmerald else HeritageGold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "የግቢ ጉባኤው ጽሕፈት ቤት",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Gibi Gubae Secretariat — Superior Administrative Office (Not a Department)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "• ፩. ሰብሳቢ (Chairperson)  •  ፪. ምክትል ሰብሳቢ (Vice Chairperson)  •  ፫. ጸሐፊ (Secretary)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "አመራር፡ ${secretariatOffice.leaderNamePlaceholder} • ${secretariatOffice.secretaryNamePlaceholder}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "ዓመታዊ ሰነድ: $secDocCount • ወርሐዊ ዕቅድ: $secMonthlyCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = ComplianceEmerald
                            )
                            if (showBudgetInfo) {
                                Text(
                                    text = "በጀት: ${MediaAndExportUtils.formatBirr(secretariatOffice.allocatedBudget)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HeritageGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ዓመታዊ ዕቅድ፣ ወርሐዊ የድርጊት መርሐ ግብር እና በጀት ለማስገባት/ለመመልከት ይንኩ →",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(
                    title = "የግቢ ጉባኤ 10 ዋና ዋና ክፍላት (${realTenDepartments.size.coerceAtLeast(10)} ክፍላት)",
                    subtitle = "እያንዳንዱን ክፍል በመንካት መዋቅር፣ ዓመታዊ ዕቅድ፣ ወርሐዊ አክሽን ፕላን እና ትንበያ ይመልከቱ"
                )
            }
            if (realTenDepartments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.AccountTree,
                        title = "ምንም ክፍል አልተመዘገበም",
                        message = "የመተዳደሪያ ደንቡን 10 ክፍላት ለመጫን ከታች ያለውን ቁልፍ ይጫኑ።",
                        actionLabel = if (canManage) "10 ክፍላትን ጫን" else null,
                        onAction = if (canManage) onSeedOfficialTemplates else null
                    )
                }
            } else {
                items(realTenDepartments, key = { it.id }) { dept ->
                    val charter = remember(dept.id, dept.code, dept.sortOrder) {
                        DepartmentSubClassCatalog.findCharterForDepartment(dept)
                    }
                    val displayAmharic = charter?.officialAmharicName?.ifBlank { dept.amharicName } ?: dept.amharicName
                    val displayEnglish = charter?.officialEnglishName?.ifBlank { dept.englishName } ?: dept.englishName
                    val subClassSummary = remember(charter) {
                        if (charter == null) {
                            "${dept.subDivisions.size} ንዑሳን ክፍላት"
                        } else {
                            buildString {
                                append("${charter.subClasses.size} ንዑሳን ክፍላት")
                                if (charter.totalBranchesCount > 0) {
                                    append(" • ${charter.totalBranchesCount} ዘርፎች")
                                }
                                if (charter.totalSpecialRolesCount > 0) {
                                    append(" • ${charter.totalSpecialRolesCount} ልዩ ሚናዎች")
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = { selectedDeptId = dept.id },
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dept_card_${dept.id}")
                    ) {
                        PortalCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(
                                        text = charter?.pdfSectionNumber ?: dept.code,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    StatusPill(
                                        text = subClassSummary,
                                        containerColor = AuditSapphire.copy(alpha = 0.14f),
                                        contentColor = AuditSapphire
                                    )
                                }
                                StatusPill(
                                    text = "${dept.executionPercent.toInt()}%",
                                    containerColor = if (dept.executionPercent >= 70) ComplianceEmerald.copy(alpha = 0.2f) else HeritageGold.copy(alpha = 0.2f),
                                    contentColor = if (dept.executionPercent >= 70) ComplianceEmerald else HeritageGold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(displayAmharic, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                displayEnglish,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (charter != null && charter.subClasses.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    charter.subClasses.forEach { sub ->
                                        val branchHint = when {
                                            sub.branches.isNotEmpty() -> " (${sub.branches.size} ዘርፎች)"
                                            sub.specialHierarchy != null -> " (${sub.specialHierarchy.roles.size} ሚናዎች)"
                                            else -> ""
                                        }
                                        Text(
                                            text = "• ${sub.code} ${sub.amharicName}$branchHint",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "ኃላፊ: ${dept.leaderNamePlaceholder}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (showBudgetInfo) {
                                    Text(
                                        "በጀት: ${MediaAndExportUtils.formatBirr(dept.allocatedBudget)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val docCount = annualDocuments.count { it.departmentId == dept.id }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (docCount > 0 || dept.budgetFileName.isNotBlank()) Icons.Filled.Description else Icons.Filled.UploadFile,
                                    contentDescription = null,
                                    tint = if (docCount > 0 || dept.budgetFileName.isNotBlank()) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = when {
                                        docCount > 0 -> "የዓመቱ ተግባርና በጀት ሰነዶች ($docCount) • ለመመልከት ይክፈቱ"
                                        dept.budgetFileName.isNotBlank() && showBudgetInfo -> "የበጀት ሰነድ: ${dept.budgetFileName}"
                                        else -> "የዓመቱ ተግባርና በጀት ሰነድ ማስገቢያ (ለመክፈት ይንኩ)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (docCount > 0 || dept.budgetFileName.isNotBlank()) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DepartmentDetailWorkspace(
    dept: GibiGubaeDepartment,
    profile: UserProfile,
    fiscalYear: String,
    deptTasks: List<StrategicPlanTask>,
    deptMonthlyPlans: List<MonthlyActionPlan>,
    deptLedger: List<FinanceLedgerEntry>,
    deptAnnualDocs: List<DepartmentAnnualDocument>,
    onBack: () -> Unit,
    onUpdateDepartment: (deptId: String, leader: String, secretary: String, alloc: Double, spent: Double, execPct: Double) -> Unit,
    onUpdateDepartmentBudgetFromFile: (deptId: String, allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit,
    onAddAnnualDocument: (DepartmentAnnualDocument) -> Unit,
    onDeleteAnnualDocument: (String) -> Unit,
    onCreateDeptGoal: (StrategicPlanTask) -> Unit,
    onCreateMonthlyPlan: (MonthlyActionPlan) -> Unit
) {
    val isOwner = profile.role == UserRoles.OWNER
    val canManage = isOwner || profile.role == UserRoles.ADMIN
    val isVisitor = profile.role == UserRoles.VISITOR
    val showBudgetInfo = !isVisitor && profile.role != UserRoles.AUDITOR

    var activeTab by remember { mutableIntStateOf(0) }
    var showEditDeptDialog by remember { mutableStateOf(false) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var showAddMonthlyDialog by remember { mutableStateOf(false) }

    val charter = remember(dept.id, dept.code, dept.sortOrder) {
        DepartmentSubClassCatalog.findCharterForDepartment(dept)
    }
    val explorerState = rememberDepartmentExplorerState(charter)
    val displayAmharic = charter?.officialAmharicName?.ifBlank { dept.amharicName } ?: dept.amharicName
    val displayEnglish = charter?.officialEnglishName?.ifBlank { dept.englishName } ?: dept.englishName

    val tabs = if (isVisitor) {
        listOf("መዋቅር", "የዓመቱ ዕቅድ")
    } else {
        listOf("መዋቅር", "ዓመታዊ ዕቅድና በጀት", "ወርሐዊ ፕላን", "ትንተና", "ትንበያ")
    }
    val safeActiveTab = activeTab.coerceIn(0, tabs.lastIndex)

    Column(modifier = Modifier.fillMaxSize()) {
        // Department Top Bar
        Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("dept_detail_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayAmharic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(displayEnglish, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN) {
                    IconButton(onClick = { showEditDeptDialog = true }, modifier = Modifier.testTag("edit_dept_button")) {
                        Icon(Icons.Filled.Edit, contentDescription = "አስተካክል", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = safeActiveTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = safeActiveTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("dept_tab_$idx")
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (safeActiveTab) {
                0 -> {
                    // Tab 1: Complete Official PDF Structure, Sub-Classes, Branches & Office Roles (መዋቅርና ተግባራት)
                    item(key = "dept_leadership_placeholder") {
                        val isSecretariat = ExecutiveOfficeIds.isExecutiveOffice(dept)
                        PortalCard(accentColor = HeritageGold) {
                            Text(
                                text = if (isSecretariat) "የጽሕፈት ቤት 3 አባላት (የክፍላት የበላይ አስተዳዳሪ)" else "የክፍል አመራር",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (isSecretariat) {
                                val parts = dept.leaderNamePlaceholder.split("|").map { it.trim() }
                                val chairText = parts.getOrElse(0) { dept.leaderNamePlaceholder }.removePrefix("ሰብሳቢ:").trim()
                                val viceText = parts.getOrElse(1) { "[ስም ያስገቡ]" }.removePrefix("ምክትል:").removePrefix("ምክትል ሰብሳቢ:").trim()
                                val secText = dept.secretaryNamePlaceholder.removePrefix("ጸሐፊ:").trim()
                                Text("፩. ሰብሳቢ (Chairperson): $chairText", style = MaterialTheme.typography.bodyMedium)
                                Text("፪. ምክትል ሰብሳቢ (Vice Chairperson): $viceText", style = MaterialTheme.typography.bodyMedium)
                                Text("፫. ጸሐፊ (Secretary): $secText", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text("የክፍል ኃላፊ: ${dept.leaderNamePlaceholder}", style = MaterialTheme.typography.bodyMedium)
                                Text("ጸሐፊ / ምክትል: ${dept.secretaryNamePlaceholder}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item(key = "dept_annual_plan_budget_docs_overview") {
                        DepartmentAnnualPlanBudgetDocumentsCard(
                            dept = dept,
                            fiscalYear = fiscalYear,
                            documents = deptAnnualDocs,
                            canManage = canManage,
                            isOwner = isOwner,
                            showBudgetSection = showBudgetInfo,
                            onAddDocument = onAddAnnualDocument,
                            onDeleteDocument = onDeleteAnnualDocument
                        )
                    }
                    if (charter != null) {
                        departmentCharterExplorerItems(
                            charter = charter,
                            state = explorerState
                        )
                    } else {
                        item {
                            PortalCard {
                                Text("ንዑሳን ክፍላት", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(6.dp))
                                dept.subDivisions.forEach { sub ->
                                    Text("• $sub", style = MaterialTheme.typography.bodyMedium)
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("ዘርፎች", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(dept.sectors.joinToString("  •  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        item {
                            PortalCard {
                                Text("በመተዳደሪያ ደንብ የተሰጡ ተግባራት", style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(6.dp))
                                dept.bylawMandates.forEachIndexed { i, mandate ->
                                    Text("${i + 1}. $mandate", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Tab 2: Annual Plan & Budget Documents (append-only, never overwrites previous)
                    item(key = "dept_annual_plan_budget_docs_tab") {
                        DepartmentAnnualPlanBudgetDocumentsCard(
                            dept = dept,
                            fiscalYear = fiscalYear,
                            documents = deptAnnualDocs,
                            canManage = canManage,
                            isOwner = isOwner,
                            showBudgetSection = showBudgetInfo,
                            onAddDocument = onAddAnnualDocument,
                            onDeleteDocument = onDeleteAnnualDocument
                        )
                    }
                    if (showBudgetInfo) {
                        item(key = "dept_annual_budget_file_card") {
                            DepartmentBudgetFilePlaceholderCard(
                                dept = dept,
                                canManage = canManage,
                                onSaveBudgetFromFile = { alloc, fileName, aim, summary ->
                                    onUpdateDepartmentBudgetFromFile(dept.id, alloc, fileName, aim, summary)
                                }
                            )
                        }
                    }
                    item {
                        SectionHeader(
                            title = "የክፍሉ ዓመታዊ ዕቅዶች (${deptTasks.size})",
                            actionLabel = if (canManage) "+ አዲስ ዕቅድ" else null,
                            onAction = if (canManage) { { showAddGoalDialog = true } } else null
                        )
                    }
                    if (deptTasks.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Checklist,
                                title = "ዓመታዊ ዕቅድ አልገባም",
                                message = "የዚህን ክፍል ዓመታዊ ግቦችና ዒላማዎች ይመዝግቡ።",
                                actionLabel = if (canManage) "ዕቅድ ጨምር" else null,
                                onAction = if (canManage) { { showAddGoalDialog = true } } else null
                            )
                        }
                    } else {
                        items(deptTasks, key = { it.id }) { task ->
                            PortalCard {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("[${task.taskCode}] ${task.titleAmharic}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        text = "${(task.completionRatio * 100).toInt()}%",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("መለኪያ: ${task.kpiMetric} • ዒላማ: ${task.targetCount} • የተከናወነ: ${task.totalDone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                2 -> {
                    // Tab 3: Monthly Action Plan (ወርሐዊ አክሽን ፕላን)
                    item {
                        SectionHeader(
                            title = "ወርሐዊ የድርጊት ዕቅድ ቅጽ",
                            subtitle = "መደበኛ ወርሐዊ የድርጊት ዕቅድ ማቅረቢያ",
                            actionLabel = if (canManage) "+ አዲስ ወርሐዊ ዕቅድ" else null,
                            onAction = if (canManage) { { showAddMonthlyDialog = true } } else null
                        )
                    }
                    if (deptMonthlyPlans.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.CalendarMonth,
                                title = "ወርሐዊ ዕቅድ አልተላከም",
                                message = "የወሩን ዋና ተግባራት፣ የሚጠበቅ ውጤትና በጀት በመደበኛው ቅጽ ያስገቡ።",
                                actionLabel = if (canManage) "ወርሐዊ ዕቅድ መዝግብ" else null,
                                onAction = if (canManage) { { showAddMonthlyDialog = true } } else null
                            )
                        }
                    } else {
                        items(deptMonthlyPlans, key = { it.id }) { mp ->
                            val statusLabel = when (mp.status.lowercase(Locale.US)) {
                                "approved" -> "የጸደቀ"
                                "reviewed" -> "የታየ"
                                "completed" -> "የተጠናቀቀ"
                                else -> "የቀረበ"
                            }
                            PortalCard {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("${mp.monthAmharic} (${mp.fiscalYear})", style = MaterialTheme.typography.labelLarge, color = HeritageGold)
                                    StatusPill(statusLabel, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(mp.activityTitle, style = MaterialTheme.typography.titleSmall)
                                Text("ውጤት: ${mp.expectedOutcome}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("በጀት: ${MediaAndExportUtils.formatBirr(mp.plannedBudget)} • አፈጻጸም: ${mp.actualProgressPercent.toInt()}%", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                3 -> {
                    // Tab 4: Performance Variance Analysis (የአፈጻጸም ትንተና)
                    val avgMonthlyExec = deptMonthlyPlans.map { it.actualProgressPercent }.average().takeIf { !it.isNaN() } ?: dept.executionPercent
                    val recordedSpend = deptLedger.filter { it.entryType == "expense" }.sumOf { it.amount }.takeIf { it > 0.0 } ?: dept.spentBudget
                    val budgetUtilization = if (dept.allocatedBudget > 0.0) (recordedSpend / dept.allocatedBudget * 100.0) else 0.0
                    item {
                        PortalCard(accentColor = MaterialTheme.colorScheme.secondary) {
                            Text("የዕቅድ እና አፈጻጸም ንጽጽር", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("አማካይ የዕቅድ አፈጻጸም: ${String.format(Locale.US, "%.1f", avgMonthlyExec)}%", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(
                                progress = { (avgMonthlyExec / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp),
                                color = ComplianceEmerald
                            )
                            Text("የበጀት አጠቃቀም: ${String.format(Locale.US, "%.1f", budgetUtilization)}% (${MediaAndExportUtils.formatBirr(recordedSpend)} / ${MediaAndExportUtils.formatBirr(dept.allocatedBudget)})", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(
                                progress = { (budgetUtilization / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp),
                                color = if (budgetUtilization > 100.0) AlertCrimson else HeritageGold
                            )
                            val unplanned = deptLedger.count { it.unplannedFlag }
                            Text(
                                text = "ከዕቅድ ውጭ የተመዘገቡ ወጪዎች: $unplanned",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unplanned > 0) AlertCrimson else ComplianceEmerald
                            )
                        }
                    }
                }
                4 -> {
                    // Tab 5: Predictive Audit Analytics (የወደፊት ትንበያ)
                    val avgExec = deptMonthlyPlans.map { it.actualProgressPercent }.average().takeIf { !it.isNaN() } ?: dept.executionPercent
                    val spendRate = if (dept.allocatedBudget > 0.0) (dept.spentBudget / dept.allocatedBudget) * 100.0 else 0.0
                    val riskLevel = when {
                        spendRate > 90.0 && avgExec < 60.0 -> "high"
                        deptMonthlyPlans.isEmpty() || avgExec < 50.0 -> "medium"
                        else -> "low"
                    }
                    val recommendation = when (riskLevel) {
                        "high" -> "ማስጠንቀቂያ፡ የበጀት ወጪ ከፍተኛ ሆኖ አፈጻጸም ዝቅተኛ ነው። አስቸኳይ የክዋኔና ፋይናንስ ኦዲት ያስፈልጋል።"
                        "medium" -> "ትኩረት፡ ወርሐዊ ሪፖርቶችን በወቅቱ ማስገባትና የዘገዩ ተግባራትን ማፋጠን ያስፈልጋል።"
                        else -> "ጥሩ አካሄድ፡ ክፍሉ በዕቅዱና በበጀቱ መሠረት በተረጋጋ ሁኔታ እየተጓዘ ነው።"
                    }
                    item {
                        PortalCard(accentColor = if (riskLevel == "high") AlertCrimson else HeritageGold) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("የወደፊት የኦዲት ትንበያ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                RiskBadge(riskLevel)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("የዓመቱ መጨረሻ የሚጠበቅ አፈጻጸም: ${String.format(Locale.US, "%.1f", avgExec.coerceIn(0.0, 100.0))}%", style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(recommendation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showEditDeptDialog) {
        val isSecretariat = ExecutiveOfficeIds.isExecutiveOffice(dept)
        val initialParts = dept.leaderNamePlaceholder.split("|").map { it.trim() }
        var leader by remember {
            mutableStateOf(
                if (isSecretariat) initialParts.getOrElse(0) { "" }.removePrefix("ሰብሳቢ:").trim()
                else dept.leaderNamePlaceholder
            )
        }
        var viceChair by remember {
            mutableStateOf(
                if (isSecretariat) initialParts.getOrElse(1) { "" }.removePrefix("ምክትል:").removePrefix("ምክትል ሰብሳቢ:").trim()
                else ""
            )
        }
        var secretary by remember {
            mutableStateOf(
                if (isSecretariat) dept.secretaryNamePlaceholder.removePrefix("ጸሐፊ:").trim()
                else dept.secretaryNamePlaceholder
            )
        }
        var alloc by remember { mutableStateOf(dept.allocatedBudget.toString()) }
        var spent by remember { mutableStateOf(dept.spentBudget.toString()) }
        var exec by remember { mutableStateOf(dept.executionPercent.toString()) }

        AlertDialog(
            onDismissRequest = { showEditDeptDialog = false },
            title = { Text(if (isSecretariat) "የጽሕፈት ቤት አባላትና በጀት አስተካክል" else "የክፍል መረጃ አስተካክል") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = leader,
                        onValueChange = { leader = it },
                        label = { Text(if (isSecretariat) "፩. ሰብሳቢ ስም" else "የክፍል ኃላፊ ስም") }
                    )
                    if (isSecretariat) {
                        OutlinedTextField(
                            value = viceChair,
                            onValueChange = { viceChair = it },
                            label = { Text("፪. ምክትል ሰብሳቢ ስም") }
                        )
                    }
                    OutlinedTextField(
                        value = secretary,
                        onValueChange = { secretary = it },
                        label = { Text(if (isSecretariat) "፫. ጸሐፊ ስም" else "ጸሐፊ ስም") }
                    )
                    OutlinedTextField(value = alloc, onValueChange = { alloc = it }, label = { Text("የተመደበ በጀት (ብር)") })
                    OutlinedTextField(value = spent, onValueChange = { spent = it }, label = { Text("ወጪ የተደረገ (ብር)") })
                    OutlinedTextField(value = exec, onValueChange = { exec = it }, label = { Text("አፈጻጸም (%)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val finalLeader = if (isSecretariat) {
                        "ሰብሳቢ: ${leader.trim().ifBlank { "[ስም ያስገቡ]" }} | ምክትል: ${viceChair.trim().ifBlank { "[ስም ያስገቡ]" }}"
                    } else leader
                    val finalSecretary = if (isSecretariat) {
                        "ጸሐፊ: ${secretary.trim().ifBlank { "[ስም ያስገቡ]" }}"
                    } else secretary
                    onUpdateDepartment(
                        dept.id,
                        finalLeader,
                        finalSecretary,
                        alloc.toDoubleOrNull() ?: 0.0,
                        spent.toDoubleOrNull() ?: 0.0,
                        exec.toDoubleOrNull() ?: 0.0
                    )
                    showEditDeptDialog = false
                }) { Text("አስቀምጥ") }
            },
            dismissButton = { TextButton(onClick = { showEditDeptDialog = false }) { Text("ይቅር") } }
        )
    }

    if (showAddGoalDialog) {
        var code by remember { mutableStateOf("${dept.code}-G1") }
        var title by remember { mutableStateOf("") }
        var kpi by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("4") }

        AlertDialog(
            onDismissRequest = { showAddGoalDialog = false },
            title = { Text("አዲስ ዓመታዊ ዕቅድ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("የተግባር ኮድ") })
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("የዕቅድ ርዕስ") })
                    OutlinedTextField(value = kpi, onValueChange = { kpi = it }, label = { Text("መለኪያ") })
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("ዒላማ ብዛት") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onCreateDeptGoal(
                                StrategicPlanTask(
                                    divisionCode = "DEPT_GOAL",
                                    taskCode = code,
                                    departmentId = dept.id,
                                    titleAmharic = title,
                                    kpiMetric = kpi,
                                    weightPoints = 5.0,
                                    targetCount = target.toDoubleOrNull() ?: 1.0,
                                    status = "in_progress"
                                )
                            )
                            showAddGoalDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("መዝግብ") }
            },
            dismissButton = { TextButton(onClick = { showAddGoalDialog = false }) { Text("ይቅር") } }
        )
    }

    if (showAddMonthlyDialog) {
        var month by remember { mutableStateOf(SeedData.ethiopianMonths.first()) }
        var activity by remember { mutableStateOf("") }
        var outcome by remember { mutableStateOf("") }
        var budget by remember { mutableStateOf("0") }
        var progressPercent by remember { mutableFloatStateOf(0f) }
        var attachment by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddMonthlyDialog = false },
            title = { Text("ወርሐዊ አክሽን ፕላን ቅጽ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = month, onValueChange = { month = it }, label = { Text("ወር (ለምሳሌ መስከረም)") })
                    OutlinedTextField(value = activity, onValueChange = { activity = it }, label = { Text("የወሩ ዋና ተግባር") })
                    OutlinedTextField(value = outcome, onValueChange = { outcome = it }, label = { Text("የሚጠበቅ ውጤት") })
                    OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("የታቀደ በጀት (ብር)") })
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("አፈጻጸም", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${progressPercent.toInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (progressPercent >= 100f) ComplianceEmerald else AuditSapphire
                        )
                    }
                    Slider(
                        value = progressPercent,
                        onValueChange = { progressPercent = it.toInt().toFloat() },
                        valueRange = 0f..100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 50, 100).forEach { preset ->
                            FilterChip(
                                selected = progressPercent.toInt() == preset,
                                onClick = { progressPercent = preset.toFloat() },
                                label = { Text(if (preset == 100) "ተጠናቋል (100%)" else "$preset%") }
                            )
                        }
                    }
                    PhotoAttachmentPicker(
                        label = "የተፈረመ ቅጽ ፎቶ አያይዝ",
                        base64Image = attachment,
                        onImagePicked = { attachment = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activity.isNotBlank()) {
                            val pct = progressPercent.toDouble().coerceIn(0.0, 100.0)
                            onCreateMonthlyPlan(
                                MonthlyActionPlan(
                                    departmentId = dept.id,
                                    departmentName = dept.amharicName,
                                    monthAmharic = month,
                                    fiscalYear = fiscalYear,
                                    activityTitle = activity,
                                    expectedOutcome = outcome,
                                    plannedBudget = budget.toDoubleOrNull() ?: 0.0,
                                    actualProgressPercent = pct,
                                    status = if (pct >= 100.0) "completed" else "submitted",
                                    attachmentBase64 = attachment
                                )
                            )
                            showAddMonthlyDialog = false
                        }
                    },
                    enabled = activity.isNotBlank()
                ) { Text("ላክ") }
            },
            dismissButton = { TextButton(onClick = { showAddMonthlyDialog = false }) { Text("ይቅር") } }
        )
    }
}

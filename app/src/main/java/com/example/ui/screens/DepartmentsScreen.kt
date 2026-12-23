package com.example.ui.screens

import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils

/**
 * Module 1: 10 Official Gibi Gubae Departments Directory & 5-Tab Detail Workspace.
 */
@Composable
fun DepartmentsScreen(
    profile: UserProfile,
    fiscalYear: String,
    settings: SystemSettings = SystemSettings(fiscalYear = fiscalYear),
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
    onEditMonthlyPlan: (planId: String, plan: MonthlyActionPlan) -> Unit = { _, _ -> },
    onDeleteMonthlyPlan: (planId: String) -> Unit = {},
    onSaveGlobalSettings: (SystemSettings) -> Unit = {},
    onUpdateScheduledPlanTasks: (docId: String, scheduledTasksJson: String) -> Unit = { _, _ -> },
    onCleanCorruptedAnnualDocuments: () -> Unit = {},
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
        val deptTasks = remember(selectedDept.id, strategicTasks) {
            strategicTasks.filter { it.departmentId == selectedDept.id }
        }
        val deptMonthlyPlans = remember(selectedDept.id, monthlyPlans) {
            monthlyPlans.filter { it.departmentId == selectedDept.id }
        }
        val deptLedger = remember(selectedDept.id, financeLedger) {
            financeLedger.filter { it.departmentId == selectedDept.id }
        }
        val deptAnnualDocs = remember(selectedDept.id, annualDocuments) {
            annualDocuments.filter { it.departmentId == selectedDept.id }
        }
        DepartmentDetailWorkspace(
            dept = selectedDept,
            allDepartments = departments,
            profile = profile,
            fiscalYear = fiscalYear,
            settings = settings,
            deptTasks = deptTasks,
            deptMonthlyPlans = deptMonthlyPlans,
            deptLedger = deptLedger,
            deptAnnualDocs = deptAnnualDocs,
            onBack = { selectedDeptId = null },
            onUpdateDepartment = onUpdateDepartment,
            onUpdateDepartmentBudgetFromFile = onUpdateDepartmentBudgetFromFile,
            onAddAnnualDocument = onAddAnnualDocument,
            onDeleteAnnualDocument = onDeleteAnnualDocument,
            onCreateDeptGoal = onCreateDeptGoal,
            onCreateMonthlyPlan = onCreateMonthlyPlan,
            onEditMonthlyPlan = onEditMonthlyPlan,
            onDeleteMonthlyPlan = onDeleteMonthlyPlan,
            onSaveGlobalSettings = onSaveGlobalSettings
        )
    } else {
        var searchQuery by remember { mutableStateOf("") }
        val monthlyCountByDept = remember(monthlyPlans) {
            monthlyPlans.groupingBy { it.departmentId }.eachCount()
        }
        val docCountByDept = remember(annualDocuments) {
            annualDocuments.groupingBy { it.departmentId }.eachCount()
        }
        val filteredDepartments = remember(realTenDepartments, searchQuery) {
            val q = searchQuery.trim()
            if (q.isBlank()) realTenDepartments
            else realTenDepartments.filter { dept ->
                val charter = DepartmentSubClassCatalog.findCharterForDepartment(dept)
                dept.amharicName.contains(q, ignoreCase = true) ||
                    dept.englishName.contains(q, ignoreCase = true) ||
                    dept.leaderNamePlaceholder.contains(q, ignoreCase = true) ||
                    (charter?.subClasses?.any { it.amharicName.contains(q, ignoreCase = true) } == true)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Clean Header & Quick Search Bar
            item(key = "departments_hero_search") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "የግቢ ጉባኤው መዋቅርና ክፍላት",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ጽሕፈት ቤት እና ${realTenDepartments.size.coerceAtLeast(10)} ዋና ዋና የአገልግሎት ክፍላት",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${realTenDepartments.size.coerceAtLeast(10)} ክፍላት",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ክፍል፣ ንዑስ ክፍል ወይም ኃላፊ ፈልግ...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "ፈልግ") },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "አጽዳ")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("departments_search_input")
                    )
                }
            }

            if (canManage) {
                val corruptedCount = annualDocuments.count { doc ->
                    com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.workDescription) ||
                        com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedPlan) ||
                        com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedBudget) ||
                        com.example.utils.AnnualPlanAnalyzer.cleanScheduledTasksJson(doc.scheduledTasksJson).second > 0
                } + departments.count { dept ->
                    com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.workDescription) ||
                        com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetFileSummary) ||
                        com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetIntendedAim)
                }
                if (corruptedCount > 0) {
                    item(key = "corrupted_docs_cleanup_banner") {
                        PortalCard(accentColor = HeritageGold) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Build,
                                        contentDescription = "የተበላሹ ጽሑፎች ማጽጃ",
                                        tint = HeritageGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "በተቀመጡ ሰነዶች ውስጥ የተበላሹ ጽሑፎች ተገኝተዋል ($corruptedCount)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "የቆዩ የPDF ኮዶችና የማይነበቡ ምልክቶችን በአንድ ጊዜ አጽድተው በንጹሕ ሁኔታ ያስቀምጡ።",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = onCleanCorruptedAnnualDocuments,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("clean_corrupted_docs_btn")
                                ) {
                                    Text("የተበላሹ ጽሑፎችን አጽዳ ($corruptedCount)")
                                }
                            }
                        }
                    }
                }
            }

            // Superior Administrative Office: ጽሕፈት ቤት (Compact Executive Banner)
            if (searchQuery.isBlank() ||
                secretariatOffice.amharicName.contains(searchQuery, ignoreCase = true) ||
                "ጽሕፈት ቤት".contains(searchQuery, ignoreCase = true)
            ) {
                item(key = "secretariat_office_card") {
                    val secDocCount = annualDocuments.count { it.departmentId == secretariatOffice.id }
                    val secMonthlyCount = monthlyPlans.count {
                        it.departmentId == secretariatOffice.id || it.departmentName == secretariatOffice.amharicName
                    }
                    Surface(
                        onClick = { selectedDeptId = ExecutiveOfficeIds.SECRETARIAT_ID },
                        shape = RoundedCornerShape(18.dp),
                        color = HeritageGold.copy(alpha = 0.08f),
                        border = BorderStroke(1.2.dp, HeritageGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("secretariat_office_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(HeritageGold.copy(alpha = 0.18f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountBalance,
                                        contentDescription = "ጽሕፈት ቤት",
                                        tint = HeritageGold,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "የግቢ ጉባኤው ጽሕፈት ቤት",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "የ10ሩ ክፍላት የበላይ አስተዳዳሪ (ክፍል ያልሆነ)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "ክፈት",
                                    tint = HeritageGold
                                )
                            }

                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("ሰብሳቢ", "ምክትል ሰብሳቢ", "ጸሐፊ").forEach { roleChip ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = roleChip,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = HeritageGold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ComplianceEmerald.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "ሰነድ: $secDocCount • ወርሐዊ ዕቅድ: $secMonthlyCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ComplianceEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (showBudgetInfo && secretariatOffice.allocatedBudget > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    ) {
                                        Text(
                                            text = "በጀት: ${MediaAndExportUtils.formatBirr(secretariatOffice.allocatedBudget)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
            } else if (filteredDepartments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.SearchOff,
                        title = "የሚመሳሰል ክፍል አልተገኘም",
                        message = "ለ\"$searchQuery\" የሚመሳሰል ክፍል ወይም ንዑስ ክፍል የለም።"
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredDepartments,
                    key = { _, it -> it.id },
                    contentType = { _, _ -> "department_card" }
                ) { index, dept ->
                    val charter = remember(dept.id, dept.code, dept.sortOrder) {
                        DepartmentSubClassCatalog.findCharterForDepartment(dept)
                    }
                    val displayAmharic = charter?.officialAmharicName?.ifBlank { dept.amharicName } ?: dept.amharicName
                    val displayEnglish = charter?.officialEnglishName?.ifBlank { dept.englishName } ?: dept.englishName
                    val deptPlanCount = monthlyCountByDept[dept.id] ?: 0
                    val deptDocCount = docCountByDept[dept.id] ?: 0
                    val (deptIcon, deptAccent) = remember(dept.sortOrder, index) {
                        departmentVisualBadge(dept.sortOrder.toInt().takeIf { it > 0 } ?: (index + 1))
                    }
                    val subClassNames = remember(charter, dept.subDivisions) {
                        charter?.subClasses?.map { it.amharicName } ?: dept.subDivisions
                    }
                    val orderLabel = dept.sortOrder.toInt().takeIf { it > 0 }?.toString() ?: "${index + 1}"

                    Surface(
                        onClick = { selectedDeptId = dept.id },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dept_card_${dept.id}")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            // Top Row: Semantic Icon + Title + Arrow
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(deptAccent.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = deptIcon,
                                        contentDescription = displayAmharic,
                                        tint = deptAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(deptAccent)
                                        ) {
                                            Text(
                                                text = orderLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Text(
                                            text = displayAmharic,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = displayEnglish,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "ክፈት",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Clean Sub-Class Pills (up to 3 + overflow badge)
                            if (subClassNames.isNotEmpty()) {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    subClassNames.take(3).forEach { subName ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        ) {
                                            Text(
                                                text = subName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (subClassNames.size > 3) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = deptAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "+${subClassNames.size - 3} ንዑሳን ክፍላት",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = deptAccent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            // Clean Footer: Leader, Status & Optional Budget
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = dept.leaderNamePlaceholder.ifBlank { "ኃላፊ አልተገለጸም" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val statusText = when {
                                        deptPlanCount > 0 -> "ዕቅድ ($deptPlanCount)"
                                        deptDocCount > 0 -> "ሰነድ ($deptDocCount)"
                                        else -> "በዝግጅት ላይ"
                                    }
                                    StatusPill(
                                        text = statusText,
                                        containerColor = if (deptPlanCount > 0 || deptDocCount > 0) ComplianceEmerald.copy(alpha = 0.16f) else HeritageGold.copy(alpha = 0.16f),
                                        contentColor = if (deptPlanCount > 0 || deptDocCount > 0) ComplianceEmerald else HeritageGold
                                    )
                                    if (showBudgetInfo && dept.allocatedBudget > 0.0) {
                                        StatusPill(
                                            text = MediaAndExportUtils.formatBirr(dept.allocatedBudget),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun departmentVisualBadge(order: Int): Pair<ImageVector, Color> = when (order) {
    1 -> Icons.Filled.Description to Color(0xFF1B6B4A)
    2 -> Icons.Filled.AutoAwesome to Color(0xFF7B3FE4)
    3 -> Icons.Filled.Groups to Color(0xFF0E7490)
    4 -> Icons.Filled.AccountBalanceWallet to Color(0xFFB45309)
    5 -> Icons.Filled.Analytics to Color(0xFF047857)
    6 -> Icons.Filled.Checklist to Color(0xFF1D4ED8)
    7 -> Icons.Filled.PeopleOutline to Color(0xFFBE185D)
    8 -> Icons.Filled.VolunteerActivism to Color(0xFFD97706)
    9 -> Icons.Filled.Campaign to Color(0xFF0F766E)
    else -> Icons.Filled.VerifiedUser to Color(0xFF334155)
}

@Composable
private fun DepartmentDetailWorkspace(
    dept: GibiGubaeDepartment,
    allDepartments: List<GibiGubaeDepartment>,
    profile: UserProfile,
    fiscalYear: String,
    settings: SystemSettings,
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
    onCreateMonthlyPlan: (MonthlyActionPlan) -> Unit,
    onEditMonthlyPlan: (planId: String, plan: MonthlyActionPlan) -> Unit,
    onDeleteMonthlyPlan: (planId: String) -> Unit,
    onSaveGlobalSettings: (SystemSettings) -> Unit
) {
    val isOwner = profile.role == UserRoles.OWNER
    val canManage = isOwner || profile.role == UserRoles.ADMIN
    val isSiraAsfetsami = profile.role == UserRoles.SIRA_ASFETSAMI
    val isVisitor = profile.role == UserRoles.VISITOR
    val showBudgetInfo = !isVisitor && profile.role != UserRoles.AUDITOR

    val windowStatus = remember(settings) {
        EthiopianCalendarUtils.monthlyPlanWindowStatus(settings)
    }
    val canFillMonthlyPlan = canManage || (isSiraAsfetsami && windowStatus.isOpen)

    var activeTab by remember { mutableIntStateOf(0) }
    var showEditDeptDialog by remember { mutableStateOf(false) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var showMonthlyPlanForm by remember { mutableStateOf(false) }
    var editingMonthlyPlan by remember { mutableStateOf<MonthlyActionPlan?>(null) }

    val charter = remember(dept.id, dept.code, dept.sortOrder) {
        DepartmentSubClassCatalog.findCharterForDepartment(dept)
    }
    val explorerState = rememberDepartmentExplorerState(charter)
    val displayAmharic = charter?.officialAmharicName?.ifBlank { dept.amharicName } ?: dept.amharicName
    val displayEnglish = charter?.officialEnglishName?.ifBlank { dept.englishName } ?: dept.englishName

    if (showMonthlyPlanForm || editingMonthlyPlan != null) {
        val currentEdit = editingMonthlyPlan
        OfficialMonthlyActionPlanFormScreen(
            departments = allDepartments.ifEmpty { listOf(dept) },
            settings = settings,
            defaultReviewerName = profile.displayName.ifBlank { settings.leaderNamePlaceholder },
            existingPlan = currentEdit,
            preselectedDepartment = dept,
            preselectedMonth = currentEdit?.monthAmharic?.ifBlank { EthiopianCalendarUtils.currentMonthAmharic() }
                ?: EthiopianCalendarUtils.currentMonthAmharic(),
            onDismiss = {
                showMonthlyPlanForm = false
                editingMonthlyPlan = null
            },
            onSave = { savedPlan ->
                if (currentEdit != null) {
                    onEditMonthlyPlan(currentEdit.id, savedPlan)
                } else {
                    onCreateMonthlyPlan(savedPlan)
                }
                showMonthlyPlanForm = false
                editingMonthlyPlan = null
            }
        )
        return
    }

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
                    val resolvedWorkDescription = (
                        listOf(dept.workDescription) +
                            deptAnnualDocs.map { it.workDescription } +
                            listOf(dept.budgetIntendedAim)
                        )
                        .map { com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(it).trim() }
                        .firstOrNull { it.isNotBlank() }
                        .orEmpty()
                    val resolvedScheduled = deptAnnualDocs.flatMap { doc ->
                        com.example.utils.AnnualPlanAnalyzer.resolveDocumentScheduledItems(doc)
                    }
                    if (resolvedWorkDescription.isNotBlank() || resolvedScheduled.isNotEmpty()) {
                        item(key = "dept_analyzed_work_description") {
                            PortalCard(accentColor = ComplianceEmerald) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = ComplianceEmerald
                                    )
                                    Text(
                                        text = "የክፍሉ የሥራ መግለጫ እና ዓመታዊ ተግባር",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ComplianceEmerald
                                    )
                                }
                                if (resolvedWorkDescription.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = resolvedWorkDescription,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (resolvedScheduled.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "የተቀመጡ የጊዜ ሰሌዳ ተግባራት (${resolvedScheduled.size}):",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    resolvedScheduled.take(6).forEach { sched ->
                                        val done = sched.status.equals("completed", ignoreCase = true)
                                        Text(
                                            text = "${if (done) "[X]" else "[ ]"} [${sched.scheduledTimeLabel}] ${sched.taskTitle}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (done) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }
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
                            val statusText = planStatusLabelAmharic(task.status)
                            PortalCard {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("[${task.taskCode}] ${task.titleAmharic}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        text = statusText,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                val detailLine = buildString {
                                    if (task.kpiMetric.isNotBlank()) append("መለኪያ፡ ${task.kpiMetric}")
                                    if (task.notes.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(task.notes)
                                    }
                                    if (isEmpty()) append("ሁኔታ፡ $statusText")
                                }
                                Text(detailLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            actionLabel = if (canFillMonthlyPlan) "+ አዲስ ወርሐዊ ዕቅድ" else null,
                            onAction = if (canFillMonthlyPlan) { { showMonthlyPlanForm = true } } else null
                        )
                    }
                    if (isOwner || !windowStatus.isOpen) {
                        item(key = "dept_mp_window_card") {
                            val bannerColor = if (windowStatus.isOpen) ComplianceEmerald else AlertCrimson
                            PortalCard(accentColor = bannerColor) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ወርሐዊ ዕቅድ መሙያ ሁኔታ፡ ${if (windowStatus.isOpen) "ክፍት ነው" else "ተዘግቷል"}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = bannerColor
                                        )
                                        Text(
                                            text = windowStatus.statusLabelAmharic,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isOwner) {
                                        Switch(
                                            checked = windowStatus.isOpen,
                                            onCheckedChange = { shouldOpen ->
                                                val updated = if (shouldOpen) {
                                                    settings.copy(monthlyPlanForceClosed = false, monthlyPlanWindowEnabled = false)
                                                } else {
                                                    settings.copy(monthlyPlanForceClosed = true)
                                                }
                                                onSaveGlobalSettings(updated)
                                            },
                                            modifier = Modifier.testTag("dept_owner_monthly_plan_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (deptMonthlyPlans.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.CalendarMonth,
                                title = "ወርሐዊ ዕቅድ አልተላከም",
                                message = "የወሩን ዋና ተግባራት፣ የሚጠበቅ ውጤትና በጀት በመደበኛው ወርሐዊ ዕቅድ ቅጽ ያስገቡ።",
                                actionLabel = if (canFillMonthlyPlan) "ወርሐዊ ዕቅድ መዝግብ" else null,
                                onAction = if (canFillMonthlyPlan) { { showMonthlyPlanForm = true } } else null
                            )
                        }
                    } else {
                        items(deptMonthlyPlans, key = { it.id }) { mp ->
                            val statusLabel = when (mp.status.lowercase(Locale.US)) {
                                "approved" -> "የጸደቀ"
                                "reviewed" -> "የተገመገመ"
                                "completed" -> "ተጠናቋል"
                                else -> "የቀረበ"
                            }
                            val parsedRows = remember(mp.actionItemsTable) { parseMonthlyActionRows(mp.actionItemsTable) }
                            PortalCard {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("${mp.monthAmharic} (${mp.fiscalYear})", style = MaterialTheme.typography.labelLarge, color = HeritageGold)
                                    StatusPill(statusLabel, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(mp.monthlyObjective.ifBlank { mp.activityTitle }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (parsedRows.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    parsedRows.take(3).forEachIndexed { idx, row ->
                                        Text(
                                            text = "${idx + 1}. ${row.activity} — ${row.statusRemarks.ifBlank { row.timeframe.ifBlank { "በሂደት ላይ" } }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else if (mp.expectedOutcome.isNotBlank()) {
                                    Text("የሚጠበቅ ውጤት፡ ${mp.expectedOutcome}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (showBudgetInfo && mp.plannedBudget > 0.0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("የታቀደ በጀት፡ ${MediaAndExportUtils.formatBirr(mp.plannedBudget)}", style = MaterialTheme.typography.labelMedium)
                                }
                                if (canFillMonthlyPlan) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { editingMonthlyPlan = mp },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("አስተካክል")
                                        }
                                        if (isOwner) {
                                            OutlinedButton(
                                                onClick = { onDeleteMonthlyPlan(mp.id) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson)
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "ሰርዝ", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    // Tab 4: Real Work Plan & Execution Analysis (የዕቅድ እና ክንውን ትንተና — ያለ ቁጥራዊ መቶኛ)
                    val recordedSpend = deptLedger.filter { it.entryType == "expense" }.sumOf { it.amount }.takeIf { it > 0.0 } ?: dept.spentBudget
                    val completedPlans = deptMonthlyPlans.filter { it.status == "completed" || it.status == "reviewed" }
                    val unplanned = deptLedger.count { it.unplannedFlag }
                    item {
                        PortalCard(accentColor = MaterialTheme.colorScheme.secondary) {
                            Text("የዕቅድ እና የተጨባጭ ሥራ ክንውን ትንተና", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "• የዓመቱ የዕቅድ ሰነድ ሁኔታ፡ ${if (deptAnnualDocs.isNotEmpty()) "ቀርቧል (${deptAnnualDocs.joinToString("፣ ") { it.documentTitle.ifBlank { it.fileName } }})" else "ገና አልተጫነም"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "• የወርሐዊ ዕቅዶች ክንውን፡ ${if (deptMonthlyPlans.isEmpty()) "ወርሐዊ ዕቅድ ገና አልቀረበም" else "${deptMonthlyPlans.joinToString("፣ ") { "${it.monthAmharic} (${if (it.status == "completed") "ተጠናቋል" else if (it.status == "reviewed") "ተገምግሟል" else "በሂደት ላይ"})" }}"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (completedPlans.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "• የተከናወኑ ዋና ተግባራት፡ ${completedPlans.joinToString(" • ") { it.monthlyObjective.ifBlank { it.activityTitle } }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ComplianceEmerald
                                )
                            }
                            if (showBudgetInfo) {
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider()
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "• የበጀት ሁኔታ፡ ወጪ ${MediaAndExportUtils.formatBirr(recordedSpend)} ከተመደበው ${MediaAndExportUtils.formatBirr(dept.allocatedBudget)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (unplanned > 0) "• ከዕቅድ ውጭ የተመዘገበ ወጪ ታይቷል — ክትትል ያስፈልጋል" else "• ሁሉም ወጪዎች በዕቅድ መሠረት ተመዝግበዋል",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (unplanned > 0) AlertCrimson else ComplianceEmerald
                                )
                            }
                        }
                    }
                }
                4 -> {
                    // Tab 5: Audit Outlook & Next Actions (የወደፊት አቅጣጫ — በተጨባጭ ሥራ ላይ የተመሠረተ)
                    val isOverBudget = dept.allocatedBudget > 0.0 && dept.spentBudget > dept.allocatedBudget
                    val hasMonthlyPlans = deptMonthlyPlans.isNotEmpty()
                    val riskLevel = when {
                        isOverBudget -> "high"
                        !hasMonthlyPlans || deptAnnualDocs.isEmpty() -> "medium"
                        else -> "low"
                    }
                    val recommendation = when (riskLevel) {
                        "high" -> "ማስጠንቀቂያ፡ የክፍሉ ወጪ ከተመደበው በጀት አልፏል። አስቸኳይ የፋይናንስና የክዋኔ ኦዲት ክትትል ያስፈልጋል።"
                        "medium" -> "ትኩረት፡ የዓመቱን ዕቅድ ሰነድ እና ወርሐዊ የድርጊት ዕቅዶችን በወቅቱ በማቅረብ ተግባራትን መከታተል ያስፈልጋል።"
                        else -> "ጥሩ አካሄድ፡ ክፍሉ ዓመታዊና ወርሐዊ ዕቅዶቹን በሥርዓት እየፈጸመ ይገኛል።"
                    }
                    item {
                        PortalCard(accentColor = if (riskLevel == "high") AlertCrimson else HeritageGold) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("የኦዲት ምልከታና የቀጣይ አቅጣጫ", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                RiskBadge(riskLevel)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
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
                        dept.executionPercent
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

        AlertDialog(
            onDismissRequest = { showAddGoalDialog = false },
            title = { Text("አዲስ ዓመታዊ ዕቅድ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("የተግባር ኮድ") })
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("የዕቅድ ርዕስ") })
                    OutlinedTextField(value = kpi, onValueChange = { kpi = it }, label = { Text("የክንውን መግለጫ") })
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
                                    weightPoints = 1.0,
                                    targetCount = 1.0,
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
}

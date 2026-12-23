package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.AnnualPlanAnalyzer
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.ScheduledPlanWorkItem
import com.example.utils.ScheduledWorkDueState

private data class DepartmentWorkflowEntry(
    val docId: String,
    val docFileName: String,
    val item: ScheduledPlanWorkItem,
    val allDocItems: List<ScheduledPlanWorkItem>,
    val dueState: ScheduledWorkDueState
)

private data class DepartmentWorkflowBundle(
    val deptId: String,
    val deptName: String,
    val workDescription: String,
    val entries: List<DepartmentWorkflowEntry>
)

/**
 * Main Dashboard Annual Plan Workflow Tracker:
 * - Sira Asfetsami: strictly displays ONLY their matched department's work description & scheduled plan tasks.
 * - Owner, Admin, and Maekel: displays workflow tracking across ALL 10 departments + Secretariat with filter chips.
 */
@Composable
fun AnnualPlanScheduleDashboardSection(
    profile: UserProfile,
    departments: List<GibiGubaeDepartment>,
    annualDocuments: List<DepartmentAnnualDocument>,
    onUpdateScheduledPlanTasks: (docId: String, scheduledTasksJson: String) -> Unit,
    onOpenDepartments: () -> Unit = {},
    showOpenDepartmentsAction: Boolean = true,
    onCleanCorruptedAnnualDocuments: () -> Unit = {}
) {
    val isSiraAsfetsami = profile.role == UserRoles.SIRA_ASFETSAMI
    val isFullOrgViewer = profile.role == UserRoles.OWNER ||
        profile.role == UserRoles.ADMIN ||
        profile.role == UserRoles.MAEKEL
    if (!isSiraAsfetsami && !isFullOrgViewer) return

    val canToggleStatus = profile.role in setOf(
        UserRoles.OWNER,
        UserRoles.ADMIN,
        UserRoles.SIRA_ASFETSAMI
    )

    val today = remember { EthiopianCalendarUtils.today() }

    val bundles = remember(departments, annualDocuments, profile.role, profile.serviceDepartment, profile.department, today) {
        val visibleDepts = if (isSiraAsfetsami) {
            departments.filter { AnnualPlanAnalyzer.matchesUserDepartment(profile, it) }
        } else {
            departments
        }

        val bundleMap = linkedMapOf<String, DepartmentWorkflowBundle>()

        visibleDepts.forEach { dept ->
            val docsForDept = annualDocuments.filter { doc ->
                doc.departmentId == dept.id ||
                    (dept.amharicName.isNotBlank() && doc.departmentName.equals(dept.amharicName, ignoreCase = true))
            }
            val workDesc = (
                listOf(dept.workDescription) +
                    docsForDept.map { it.workDescription } +
                    listOf(dept.budgetIntendedAim)
                )
                .map { AnnualPlanAnalyzer.sanitizeDisplayText(it).trim() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            val entries = docsForDept.flatMap { doc ->
                val items = AnnualPlanAnalyzer.resolveDocumentScheduledItems(doc)
                items.map { item ->
                    DepartmentWorkflowEntry(
                        docId = doc.id,
                        docFileName = doc.fileName,
                        item = item,
                        allDocItems = items,
                        dueState = AnnualPlanAnalyzer.evaluateScheduledItemDueState(item, today)
                    )
                }
            }
            if (isSiraAsfetsami || workDesc.isNotBlank() || entries.isNotEmpty()) {
                bundleMap[dept.id] = DepartmentWorkflowBundle(
                    deptId = dept.id,
                    deptName = dept.amharicName.ifBlank { dept.englishName.ifBlank { dept.id } },
                    workDescription = workDesc,
                    entries = entries
                )
            }
        }

        // Also catch annual documents whose department wasn't yet seeded into `departments`
        val orphanDocs = annualDocuments.filter { doc ->
            val alreadyIncluded = bundleMap.containsKey(doc.departmentId)
            val matchesRole = if (isSiraAsfetsami) {
                AnnualPlanAnalyzer.matchesDepartmentFields(
                    userServiceDept = profile.serviceDepartment,
                    userAcademicOrDept = profile.department,
                    deptId = doc.departmentId,
                    deptAmharicName = doc.departmentName
                )
            } else {
                true
            }
            !alreadyIncluded && matchesRole
        }
        orphanDocs.groupBy { it.departmentId.ifBlank { it.departmentName } }.forEach { (key, docs) ->
            val first = docs.first()
            val workDesc = docs
                .map { AnnualPlanAnalyzer.sanitizeDisplayText(it.workDescription).trim() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            val entries = docs.flatMap { doc ->
                val items = AnnualPlanAnalyzer.resolveDocumentScheduledItems(doc)
                items.map { item ->
                    DepartmentWorkflowEntry(
                        docId = doc.id,
                        docFileName = doc.fileName,
                        item = item,
                        allDocItems = items,
                        dueState = AnnualPlanAnalyzer.evaluateScheduledItemDueState(item, today)
                    )
                }
            }
            if (isSiraAsfetsami || workDesc.isNotBlank() || entries.isNotEmpty()) {
                bundleMap[key] = DepartmentWorkflowBundle(
                    deptId = first.departmentId.ifBlank { key },
                    deptName = first.departmentName.ifBlank { "የአገልግሎት ክፍል" },
                    workDescription = workDesc,
                    entries = entries
                )
            }
        }

        bundleMap.values.sortedWith(
            compareByDescending<DepartmentWorkflowBundle> { b ->
                b.entries.count { it.dueState == ScheduledWorkDueState.OVERDUE }
            }.thenByDescending { b ->
                b.entries.count { it.dueState == ScheduledWorkDueState.DUE_NOW }
            }.thenBy { b ->
                if (b.deptId == ExecutiveOfficeIds.SECRETARIAT_ID) "zzz" else b.deptName
            }
        )
    }

    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "DUE_ONLY", or deptId
    val dueNowTotal = bundles.sumOf { b -> b.entries.count { it.dueState == ScheduledWorkDueState.DUE_NOW } }
    val overdueTotal = bundles.sumOf { b -> b.entries.count { it.dueState == ScheduledWorkDueState.OVERDUE } }
    val completedTotal = bundles.sumOf { b -> b.entries.count { it.dueState == ScheduledWorkDueState.COMPLETED } }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("annual_plan_workflow_section")
    ) {
        SectionHeader(
            title = if (isSiraAsfetsami) {
                "የክፍልዎ የዓመቱ የሥራ ዕቅድና መርሃግብር"
            } else {
                "የ10ሩ ክፍላት ዓመታዊ ዕቅድ ክትትል እና የሥራ መርሃግብር"
            },
            subtitle = "ዛሬ፡ ${today.formatted()} • $dueNowTotal በዚህ ወር የሚሰሩ • $overdueTotal ያለፈባቸው • $completedTotal የተጠናቀቁ"
        )

        val isOwnerOrAdmin = profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN
        val corruptedCount = remember(annualDocuments, departments, isOwnerOrAdmin) {
            if (!isOwnerOrAdmin) 0 else {
                annualDocuments.count { doc ->
                    AnnualPlanAnalyzer.hasCorruptedPdfText(doc.workDescription) ||
                        AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedPlan) ||
                        AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedBudget) ||
                        AnnualPlanAnalyzer.cleanScheduledTasksJson(doc.scheduledTasksJson).second > 0
                } + departments.count { dept ->
                    AnnualPlanAnalyzer.hasCorruptedPdfText(dept.workDescription) ||
                        AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetFileSummary) ||
                        AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetIntendedAim)
                }
            }
        }
        if (isOwnerOrAdmin && corruptedCount > 0) {
            PortalCard(accentColor = HeritageGold) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "የቆዩ የተበላሹ የPDF ጽሑፎች ተገኝተዋል ($corruptedCount)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = onCleanCorruptedAnnualDocuments,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("workflow_clean_corrupted_docs_btn")
                    ) {
                        Text("የተበላሹ ጽሑፎችን አጽዳ ($corruptedCount)")
                    }
                }
            }
        }

        if (isSiraAsfetsami && bundles.isEmpty()) {
            PortalCard(accentColor = HeritageGold) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = HeritageGold)
                    Column(modifier = Modifier.weight(1f)) {
                        val hasAssignedDept = profile.serviceDepartment.isNotBlank() || profile.department.isNotBlank()
                        Text(
                            text = if (hasAssignedDept) {
                                "ለክፍልዎ (${profile.serviceDepartment.ifBlank { profile.department }}) የዓመቱ ተግባርና በጀት ሰነድ ገና አልተመዘገበም"
                            } else {
                                "የአገልግሎት ክፍልዎ በመገለጫ (Profile) ላይ ገና አልተመረጠም"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (hasAssignedDept) {
                                "ኃላፊው ወይም አስተዳዳሪው «የዓመቱ ተግባርና በጀት ሰነድ» ሲያስገቡ የክፍልዎ ሥራና የጊዜ ሰሌዳ እዚህ ይታያል።"
                            } else {
                                "የክፍልዎን ብቻ የሥራ መርሃግብር ለማየትና ማሳወቂያ ለመቀበል የአገልግሎት ክፍልዎን በመገለጫ ውስጥ ያስተካክሉ።"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@Column
        }

        if (bundles.isEmpty()) {
            PortalCard(accentColor = AuditSapphire) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "የተተነተነ ዓመታዊ ዕቅድ ገና አልተገኘም",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (showOpenDepartmentsAction) {
                                "በ«10 ክፍላት» ውስጥ «የዓመቱ ተግባርና በጀት ሰነድ» ሲያስገቡ የክፍላት ሥራ መግለጫ እና የጊዜ ሰሌዳ እዚህ ይታያል።"
                            } else {
                                "ከታች ካሉት ክፍላት ውስጥ «የዓመቱ ተግባርና በጀት ሰነድ» ሲያስገቡ የክፍላት ሥራ መግለጫ እና የጊዜ ሰሌዳ እዚህ ይታያል።"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showOpenDepartmentsAction) {
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = onOpenDepartments) {
                            Text("ክፍላት")
                        }
                    }
                }
            }
            return@Column
        }

        if (isFullOrgViewer && bundles.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("ሁሉም (${bundles.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "DUE_ONLY",
                        onClick = { selectedFilter = "DUE_ONLY" },
                        label = { Text("የሚሰሩና ያለፉ (${dueNowTotal + overdueTotal})") }
                    )
                }
                items(bundles, key = { "chip_${it.deptId}" }) { b ->
                    FilterChip(
                        selected = selectedFilter == b.deptId,
                        onClick = { selectedFilter = b.deptId },
                        label = {
                            Text(
                                text = b.deptName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }

        val visibleBundles = when (selectedFilter) {
            "ALL" -> bundles
            "DUE_ONLY" -> bundles.filter { b ->
                b.entries.any {
                    it.dueState == ScheduledWorkDueState.DUE_NOW || it.dueState == ScheduledWorkDueState.OVERDUE
                }
            }
            else -> bundles.filter { it.deptId == selectedFilter }
        }

        visibleBundles.forEach { bundle ->
            val deptDueCount = bundle.entries.count { it.dueState == ScheduledWorkDueState.DUE_NOW }
            val deptOverdueCount = bundle.entries.count { it.dueState == ScheduledWorkDueState.OVERDUE }
            val accent = when {
                deptOverdueCount > 0 -> AlertCrimson
                deptDueCount > 0 -> HeritageGold
                else -> ComplianceEmerald
            }

            PortalCard(
                accentColor = accent,
                modifier = Modifier.testTag("workflow_dept_card_${bundle.deptId}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bundle.deptName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    when {
                        deptOverdueCount > 0 -> StatusPill(
                            text = "$deptOverdueCount ያለፈበት",
                            containerColor = AlertCrimson.copy(alpha = 0.16f),
                            contentColor = AlertCrimson
                        )
                        deptDueCount > 0 -> StatusPill(
                            text = "$deptDueCount በዚህ ወር",
                            containerColor = HeritageGold.copy(alpha = 0.18f),
                            contentColor = HeritageGold
                        )
                        bundle.entries.isNotEmpty() -> StatusPill(
                            text = "${bundle.entries.size} መርሃግብር",
                            containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                            contentColor = ComplianceEmerald
                        )
                    }
                }

                if (bundle.workDescription.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "የሥራ መግለጫ፡ ${bundle.workDescription}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (bundle.entries.isEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ቀን የተወሰነለት ተግባር በሰነዱ ውስጥ አልተገኘም።",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    val displayEntries = bundle.entries.sortedBy {
                        when (it.dueState) {
                            ScheduledWorkDueState.OVERDUE -> 0
                            ScheduledWorkDueState.DUE_NOW -> 1
                            ScheduledWorkDueState.UPCOMING -> 2
                            ScheduledWorkDueState.UNSCHEDULED -> 3
                            ScheduledWorkDueState.COMPLETED -> 4
                        }
                    }.take(if (isSiraAsfetsami || selectedFilter == bundle.deptId) 20 else 5)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        displayEntries.forEach { entry ->
                            val isDone = entry.dueState == ScheduledWorkDueState.COMPLETED
                            val (pillLabel, pillColor) = when (entry.dueState) {
                                ScheduledWorkDueState.OVERDUE -> "ያለፈበት" to AlertCrimson
                                ScheduledWorkDueState.DUE_NOW -> "በዚህ ወር/ዛሬ" to HeritageGold
                                ScheduledWorkDueState.UPCOMING -> "መጪ" to AuditSapphire
                                ScheduledWorkDueState.COMPLETED -> "ተጠናቋል" to ComplianceEmerald
                                ScheduledWorkDueState.UNSCHEDULED -> "ዓመታዊ" to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    if (canToggleStatus) {
                                        Checkbox(
                                            checked = isDone,
                                            onCheckedChange = { checked ->
                                                val newStatus = if (checked) "completed" else "pending"
                                                val updatedList = entry.allDocItems.map { candidate ->
                                                    if (candidate.id == entry.item.id ||
                                                        (candidate.taskTitle == entry.item.taskTitle &&
                                                            candidate.scheduledTimeLabel == entry.item.scheduledTimeLabel)
                                                    ) {
                                                        candidate.copy(status = newStatus)
                                                    } else {
                                                        candidate
                                                    }
                                                }
                                                onUpdateScheduledPlanTasks(
                                                    entry.docId,
                                                    AnnualPlanAnalyzer.serializeScheduledItems(updatedList)
                                                )
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("workflow_task_check_${entry.item.id}")
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else {
                                        Icon(
                                            imageVector = if (isDone) Icons.Filled.CheckCircle else Icons.Filled.DateRange,
                                            contentDescription = null,
                                            tint = pillColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.item.taskTitle,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = if (isDone) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Text(
                                            text = "መርሃግብር፡ ${entry.item.scheduledTimeLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    StatusPill(
                                        text = pillLabel,
                                        containerColor = pillColor.copy(alpha = 0.16f),
                                        contentColor = pillColor
                                    )
                                }
                            }
                        }
                        if (!isSiraAsfetsami && selectedFilter != bundle.deptId && bundle.entries.size > 5) {
                            TextButton(
                                onClick = { selectedFilter = bundle.deptId },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text("ሁሉንም ${bundle.entries.size} ተግባራት እይ")
                            }
                        }
                    }
                }
            }
        }
    }
}

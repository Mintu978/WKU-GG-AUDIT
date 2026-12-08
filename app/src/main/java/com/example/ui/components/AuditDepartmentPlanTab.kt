package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.StrategicPlanTask
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.EthiopianCalendarUtils

private enum class PlanDivisionFilter(val label: String, val code: String?) {
    ALL("ሁሉም ዕቅዶች", null),
    MAIN("ዋና ክፍል", "DIV1_MAIN"),
    OPERATIONAL("ክዋኔ ኦዲት", "DIV2_OPERATIONAL"),
    FINANCE("ፋይናንስ ኦዲት", "DIV3_FINANCE")
}

private enum class PlanStatusFilter(val label: String, val code: String?) {
    ALL("ሁሉም ሁኔታ", null),
    COMPLETED("ተጠናቋል", "completed"),
    IN_PROGRESS("በሂደት ላይ", "in_progress"),
    DELAYED("ዘግይቷል", "delayed"),
    NOT_STARTED("አልተጀመረም", "not_started")
}

fun planStatusLabelAmharic(status: String): String = when (status) {
    "completed" -> "ተጠናቋል"
    "in_progress" -> "በሂደት ላይ"
    "delayed" -> "ዘግይቷል"
    else -> "አልተጀመረም"
}

/**
 * Audit Department Annual Work Plan & Real Execution Tracker.
 * Displays each planned activity's real title, division, execution status, and concrete execution report
 * without numeric weight points or percentage scores.
 */
@Composable
fun AuditDepartmentPlanTab(
    profile: UserProfile,
    settings: SystemSettings,
    strategicTasks: List<StrategicPlanTask>,
    onUpdateTaskProgress: (taskId: String, q1: Double, q2: Double, q3: Double, q4: Double, status: String, notes: String, weight: Double?) -> Unit
) {
    val canEdit = profile.role == UserRoles.OWNER ||
        profile.role == UserRoles.ADMIN ||
        profile.role == UserRoles.AUDITOR

    var selectedDivision by remember { mutableStateOf(PlanDivisionFilter.ALL) }
    var selectedStatus by remember { mutableStateOf(PlanStatusFilter.ALL) }
    var editingTask by remember { mutableStateOf<StrategicPlanTask?>(null) }

    val planTasks = remember(strategicTasks) {
        strategicTasks
            .filter { it.divisionCode != "DEPT_GOAL" }
            .sortedWith(compareBy<StrategicPlanTask> { it.divisionCode }.thenBy { it.taskCode })
    }

    val filteredTasks = remember(planTasks, selectedDivision, selectedStatus) {
        planTasks.filter { task ->
            val matchDiv = selectedDivision.code == null || task.divisionCode == selectedDivision.code
            val matchStatus = selectedStatus.code == null || task.status == selectedStatus.code
            matchDiv && matchStatus
        }
    }

    val completedTasks = remember(planTasks) { planTasks.filter { it.status == "completed" } }
    val inProgressTasks = remember(planTasks) { planTasks.filter { it.status == "in_progress" } }
    val delayedTasks = remember(planTasks) { planTasks.filter { it.status == "delayed" } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("audit_department_plan_list")
    ) {
        // Real Work Plan & Execution Overview Card (No weight points / percentages)
        item(key = "plan_overview_card") {
            PortalCard(accentColor = ComplianceEmerald) {
                Text(
                    text = "የኦዲትና ኢንስፔክሽን ክፍል ዓመታዊ የሥራ ዕቅድና ክንውን",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "የበጀት ዓመት፡ ${settings.fiscalYear} • ዛሬ፡ ${EthiopianCalendarUtils.todayFormatted()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    StatusPill(
                        text = if (completedTasks.isNotEmpty()) "የተጠናቀቁ ሥራዎች አሉ" else "የተጠናቀቀ ሥራ ገና አልተመዘገበም",
                        containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                        contentColor = ComplianceEmerald
                    )
                    if (inProgressTasks.isNotEmpty()) {
                        StatusPill(
                            text = "በሂደት ላይ ያሉ ተግባራት አሉ",
                            containerColor = AuditSapphire.copy(alpha = 0.16f),
                            contentColor = AuditSapphire
                        )
                    }
                    if (delayedTasks.isNotEmpty()) {
                        StatusPill(
                            text = "ትኩረት የሚሹ የዘገዩ ሥራዎች አሉ",
                            containerColor = AlertCrimson.copy(alpha = 0.16f),
                            contentColor = AlertCrimson
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "እያንዳንዱ የታቀደ ተግባር በተጨባጭ የተሠራውን ሥራና የክንውን ሁኔታ በዝርዝር ይይዛል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Division Filter Chips
        item(key = "plan_division_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    PlanDivisionFilter.entries.forEach { div ->
                        FilterChip(
                            selected = selectedDivision == div,
                            onClick = { selectedDivision = div },
                            label = { Text(div.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("plan_div_${div.name.lowercase()}")
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    PlanStatusFilter.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("plan_status_${st.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item(key = "plan_empty") {
                EmptyStateCard(
                    icon = Icons.Filled.CheckCircle,
                    title = "በተመረጠው ማጣሪያ የተገኘ የዕቅድ ተግባር የለም",
                    message = "ሌላ ንዑስ ክፍል ወይም የክንውን ሁኔታ ይምረጡ።"
                )
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                WorkPlanExecutionCard(
                    task = task,
                    canEdit = canEdit,
                    onEditClick = { editingTask = task }
                )
            }
        }
    }

    editingTask?.let { task ->
        WorkPlanExecutionEditDialog(
            task = task,
            onDismiss = { editingTask = null },
            onSave = { newStatus, newNotes ->
                val target = task.targetCount.coerceAtLeast(1.0)
                val (q1, q2, q3, q4) = when (newStatus) {
                    "completed" -> listOf(target, 0.0, 0.0, 0.0)
                    "in_progress" -> listOf(target * 0.5, 0.0, 0.0, 0.0)
                    "delayed" -> listOf(target * 0.25, 0.0, 0.0, 0.0)
                    else -> listOf(0.0, 0.0, 0.0, 0.0)
                }
                onUpdateTaskProgress(
                    task.id,
                    q1,
                    q2,
                    q3,
                    q4,
                    newStatus,
                    newNotes.trim(),
                    null
                )
                editingTask = null
            }
        )
    }
}

@Composable
private fun WorkPlanExecutionCard(
    task: StrategicPlanTask,
    canEdit: Boolean,
    onEditClick: () -> Unit
) {
    var expanded by remember(task.id) { mutableStateOf(false) }

    val statusColor = when (task.status) {
        "completed" -> ComplianceEmerald
        "in_progress" -> AuditSapphire
        "delayed" -> AlertCrimson
        else -> HeritageGold
    }
    val divisionLabel = when (task.divisionCode) {
        "DIV1_MAIN" -> "ዋና ክፍል"
        "DIV2_OPERATIONAL" -> "ክዋኔ ኦዲት"
        "DIV3_FINANCE" -> "ፋይናንስ ኦዲት"
        else -> "የክፍል ዕቅድ"
    }

    PortalCard(accentColor = statusColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusPill(
                    text = divisionLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = planStatusLabelAmharic(task.status),
                        containerColor = statusColor.copy(alpha = 0.16f),
                        contentColor = statusColor
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "ዝርዝር ደብቅ" else "ዝርዝር ክፈት",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = task.titleAmharic,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (task.notes.isNotBlank()) {
                    "የተከናወነው ሥራ፡ ${task.notes}"
                } else {
                    "የተከናወነው ሥራ፡ ገና ዝርዝር ማብራሪያ አልተመዘገበም"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (task.notes.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider()
                    if (task.kpiMetric.isNotBlank()) {
                        Text(
                            text = "የተግባሩ ዓይነት / ማረጋገጫ፡ ${task.kpiMetric}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canEdit) {
                        FilledTonalButton(
                            onClick = onEditClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_plan_task_${task.id}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("የክንውን ሁኔታና የተሠራ ሥራ አዘምን")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkPlanExecutionEditDialog(
    task: StrategicPlanTask,
    onDismiss: () -> Unit,
    onSave: (status: String, notes: String) -> Unit
) {
    var status by remember { mutableStateOf(task.status.ifBlank { "not_started" }) }
    var notes by remember { mutableStateOf(task.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "የሥራ ዕቅድ ክንውን ማዘመኛ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = task.titleAmharic,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "የክንውን ሁኔታ ይምረጡ፡",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                listOf(
                    Triple("completed", "ተጠናቋል", ComplianceEmerald),
                    Triple("in_progress", "በሂደት ላይ", AuditSapphire),
                    Triple("delayed", "ዘግይቷል", AlertCrimson),
                    Triple("not_started", "አልተጀመረም", HeritageGold)
                ).forEach { (code, label, tint) ->
                    val selected = status == code
                    Surface(
                        onClick = { status = code },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) tint else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("በተጨባጭ የተከናወነው ሥራ ዝርዝር") },
                    placeholder = { Text("ምን ተሠራ፣ መቼ ተሠራ፣ የታየው ውጤት...") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_execution_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(status, notes) },
                modifier = Modifier.testTag("save_plan_execution_btn")
            ) {
                Text("አስቀምጥ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ይቅር")
            }
        }
    )
}

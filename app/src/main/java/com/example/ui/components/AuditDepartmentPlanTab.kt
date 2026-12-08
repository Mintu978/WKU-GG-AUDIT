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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.util.Locale
import kotlin.math.roundToInt

data class AuditPlanDivisionSummary(
    val totalTasks: Int,
    val completedTasks: Int,
    val totalWeightPoints: Double,
    val totalEarnedPoints: Double,
    val overallPercent: Double,
    val mainCount: Int,
    val operationalCount: Int,
    val financeCount: Int
)

fun computeAuditPlanSummary(
    tasks: List<StrategicPlanTask>,
    targetPoints: Double
): AuditPlanDivisionSummary {
    val planTasks = tasks.filter { it.divisionCode != "DEPT_GOAL" }
    val earned = planTasks.sumOf { it.earnedPoints }
    val weightSum = planTasks.sumOf { it.weightPoints }
    val effectiveTarget = when {
        weightSum > 0.0 -> weightSum
        targetPoints > 0.0 -> targetPoints
        else -> 100.0
    }
    val pct = ((earned / effectiveTarget) * 100.0).coerceIn(0.0, 100.0)
    return AuditPlanDivisionSummary(
        totalTasks = planTasks.size,
        completedTasks = planTasks.count { it.status == "completed" || it.completionRatio >= 1.0 },
        totalWeightPoints = weightSum,
        totalEarnedPoints = earned,
        overallPercent = pct,
        mainCount = planTasks.count { it.divisionCode == "DIV1_MAIN" },
        operationalCount = planTasks.count { it.divisionCode == "DIV2_OPERATIONAL" },
        financeCount = planTasks.count { it.divisionCode == "DIV3_FINANCE" }
    )
}

fun filterAuditPlanTasks(
    tasks: List<StrategicPlanTask>,
    divisionFilter: String
): List<StrategicPlanTask> {
    val base = tasks.filter { it.divisionCode != "DEPT_GOAL" }
    return if (divisionFilter == "ALL") {
        base
    } else {
        base.filter { it.divisionCode == divisionFilter }
    }
}

/**
 * Maps an intuitive 0..100% completion choice into Q1..Q4 execution counts
 * without making the user manually calculate decimals across 4 text boxes.
 */
fun distributeProgressToQuarters(
    percent: Int,
    targetCount: Double,
    existingQuarters: List<Double> = listOf(0.0, 0.0, 0.0, 0.0),
    activeQuarterIndex: Int = currentEthiopianQuarterIndex()
): List<Double> {
    val clampedPct = percent.coerceIn(0, 100)
    val effectiveTarget = if (targetCount > 0.0) targetCount else 1.0
    if (clampedPct == 0) return listOf(0.0, 0.0, 0.0, 0.0)

    val desiredTotal = ((effectiveTarget * clampedPct) / 100.0 * 100.0).roundToInt() / 100.0
    val safeExisting = List(4) { idx -> existingQuarters.getOrElse(idx) { 0.0 }.coerceAtLeast(0.0) }
    val existingTotal = safeExisting.sum()

    if (existingTotal > 0.0 && desiredTotal >= existingTotal) {
        val delta = ((desiredTotal - existingTotal) * 100.0).roundToInt() / 100.0
        val qIdx = activeQuarterIndex.coerceIn(0, 3)
        return safeExisting.mapIndexed { idx, value ->
            if (idx == qIdx) ((value + delta) * 100.0).roundToInt() / 100.0 else value
        }
    }

    val qIdx = activeQuarterIndex.coerceIn(0, 3)
    return List(4) { idx -> if (idx == qIdx) desiredTotal else 0.0 }
}

private fun currentEthiopianQuarterIndex(): Int {
    val month = EthiopianCalendarUtils.today().month
    return when (month) {
        in 1..3 -> 0
        in 4..6 -> 1
        in 7..9 -> 2
        else -> 3
    }
}

private fun formatCleanCount(value: Double): String {
    val roundedInt = value.roundToInt()
    return if (kotlin.math.abs(value - roundedInt) < 0.01) {
        roundedInt.toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

/**
 * Consolidated Audit Department Plan Tab ("የኦዲት ክፍል ዕቅድ")
 * Houses ALL audit strategic plan points (DIV1_MAIN, 1.1–2.11 Operational, 3.1–3.9 Finance)
 * alongside 3.4 Quarterly Audit Reports.
 */
@Composable
fun AuditDepartmentPlanTab(
    profile: UserProfile,
    settings: SystemSettings,
    strategicTasks: List<StrategicPlanTask>,
    onUpdateTaskProgress: (taskId: String, q1: Double, q2: Double, q3: Double, q4: Double, status: String, notes: String, weight: Double?) -> Unit
) {
    val isOwner = profile.role == UserRoles.OWNER
    val isAdminOrOwner = isOwner || profile.role == UserRoles.ADMIN
    var divisionFilter by remember { mutableStateOf("ALL") }
    var editingTask by remember { mutableStateOf<StrategicPlanTask?>(null) }

    val summary = remember(strategicTasks, settings.totalPlanPointsTarget) {
        computeAuditPlanSummary(strategicTasks, settings.totalPlanPointsTarget)
    }
    val filteredTasks = remember(strategicTasks, divisionFilter) {
        filterAuditPlanTasks(strategicTasks, divisionFilter)
    }

    val divisionFilters = remember(summary) {
        listOf(
            "ALL" to "ሁሉም (${summary.totalTasks})",
            "DIV1_MAIN" to "ዋና ዕቅድ (${summary.mainCount})",
            "DIV2_OPERATIONAL" to "1.1–2.11 ክዋኔ (${summary.operationalCount})",
            "DIV3_FINANCE" to "3.1–3.9 ፋይናንስ (${summary.financeCount})"
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("audit_department_plan_list")
    ) {
        item(key = "audit_plan_summary_card") {
            PortalCard(accentColor = HeritageGold) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill(
                            text = "የበጀት ዓመት • ${settings.fiscalYear}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "የኦዲት ክፍል ስልታዊ ዕቅድ ነጥቦች",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ዋና ዕቅድ፣ የክዋኔ ኦዲት (1.1–2.11) እና የፋይናንስ ኦዲት (3.1–3.9)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${String.format(Locale.US, "%.0f", summary.overallPercent)}%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.overallPercent >= 75.0) ComplianceEmerald else HeritageGold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (summary.overallPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = if (summary.overallPercent >= 75.0) ComplianceEmerald else HeritageGold,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "የተገኘ ነጥብ፡ ${String.format(Locale.US, "%.1f", summary.totalEarnedPoints)} / ${String.format(Locale.US, "%.1f", summary.totalWeightPoints)} • የተጠናቀቁ፡ ${summary.completedTasks}/${summary.totalTasks}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item(key = "audit_plan_filter_row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                divisionFilters.forEach { (code, label) ->
                    FilterChip(
                        selected = divisionFilter == code,
                        onClick = { divisionFilter = code },
                        label = { Text(label) },
                        modifier = Modifier.testTag("audit_plan_filter_${code.lowercase()}")
                    )
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item(key = "audit_plan_empty") {
                EmptyStateCard(
                    icon = Icons.Filled.Edit,
                    title = "የዕቅድ ተግባራት አልተገኙም",
                    message = "በዚህ ምድብ ውስጥ የተመዘገበ የኦዲት ክፍል ዕቅድ ነጥብ የለም።"
                )
            }
        } else {
            items(filteredTasks, key = { it.id.ifBlank { it.taskCode } }) { task ->
                val divisionBadge = when (task.divisionCode) {
                    "DIV1_MAIN" -> "ዋና ዕቅድ" to HeritageGold
                    "DIV2_OPERATIONAL" -> "ክዋኔ ኦዲት" to AuditSapphire
                    else -> "ፋይናንስ ኦዲት" to ComplianceEmerald
                }
                val pct = (task.completionRatio * 100.0).coerceIn(0.0, 100.0)
                val isCompleted = task.status == "completed" || pct >= 100.0
                val statusLabel = when {
                    isCompleted -> "ተጠናቋል" to ComplianceEmerald
                    task.status == "delayed" -> "ዘግይቷል" to AlertCrimson
                    else -> "በሂደት ላይ" to AuditSapphire
                }
                PortalCard(accentColor = if (isCompleted) ComplianceEmerald else divisionBadge.second.copy(alpha = 0.7f)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            StatusPill(
                                text = "${task.taskCode} • ${String.format(Locale.US, "%.1f", task.weightPoints)} ነጥብ",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            StatusPill(
                                text = divisionBadge.first,
                                containerColor = divisionBadge.second.copy(alpha = 0.14f),
                                contentColor = divisionBadge.second
                            )
                        }
                        Text(
                            text = "${pct.roundToInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusLabel.second
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = task.titleAmharic,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (task.kpiMetric.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "መለኪያ (KPI)፡ ${task.kpiMetric}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (pct / 100.0).toFloat() },
                        color = statusLabel.second,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ዒላማ፡ ${formatCleanCount(task.targetCount)} | ክንውን፡ ${formatCleanCount(task.totalDone)} (Q1:${formatCleanCount(task.q1Done)} • Q2:${formatCleanCount(task.q2Done)} • Q3:${formatCleanCount(task.q3Done)} • Q4:${formatCleanCount(task.q4Done)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (task.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ማስታወሻ፡ ${task.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        StatusPill(
                            text = statusLabel.first,
                            containerColor = statusLabel.second.copy(alpha = 0.12f),
                            contentColor = statusLabel.second
                        )
                        if (isAdminOrOwner) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isCompleted) {
                                    FilledTonalButton(
                                        onClick = {
                                            val completedQs = distributeProgressToQuarters(
                                                percent = 100,
                                                targetCount = task.targetCount,
                                                existingQuarters = listOf(task.q1Done, task.q2Done, task.q3Done, task.q4Done)
                                            )
                                            onUpdateTaskProgress(
                                                task.id,
                                                completedQs[0],
                                                completedQs[1],
                                                completedQs[2],
                                                completedQs[3],
                                                "completed",
                                                task.notes,
                                                null
                                            )
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                            contentColor = ComplianceEmerald
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("quick_complete_plan_task_${task.taskCode}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ተጠናቋል")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { editingTask = task },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("edit_plan_task_${task.taskCode}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isCompleted) "አስተካክል" else "አዘምን")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingTask?.let { task ->
        UpdateTaskProgressDialog(
            task = task,
            isOwner = isOwner,
            onDismiss = { editingTask = null },
            onSave = { q1, q2, q3, q4, status, notes, weight ->
                onUpdateTaskProgress(task.id, q1, q2, q3, q4, status, notes, weight)
                editingTask = null
            }
        )
    }
}

@Composable
fun UpdateTaskProgressDialog(
    task: StrategicPlanTask,
    isOwner: Boolean,
    onDismiss: () -> Unit,
    onSave: (q1: Double, q2: Double, q3: Double, q4: Double, status: String, notes: String, weight: Double?) -> Unit
) {
    val effectiveTarget = if (task.targetCount > 0.0) task.targetCount else 1.0
    var qValues by remember(task) {
        mutableStateOf(listOf(task.q1Done, task.q2Done, task.q3Done, task.q4Done))
    }
    var progressPercent by remember(task) {
        mutableFloatStateOf(((task.completionRatio * 100.0).coerceIn(0.0, 100.0)).roundToInt().toFloat())
    }
    var status by remember(task) {
        mutableStateOf(
            when {
                task.status == "completed" || task.completionRatio >= 1.0 -> "completed"
                task.status == "delayed" -> "delayed"
                else -> "in_progress"
            }
        )
    }
    var notes by remember(task) { mutableStateOf(task.notes) }
    var weight by remember(task) { mutableStateOf(task.weightPoints.toString()) }
    var showQuarterDetails by remember(task) { mutableStateOf(false) }

    fun applyPercentChoice(newPct: Int) {
        val clamped = newPct.coerceIn(0, 100)
        progressPercent = clamped.toFloat()
        qValues = distributeProgressToQuarters(
            percent = clamped,
            targetCount = effectiveTarget,
            existingQuarters = qValues
        )
        status = when {
            clamped >= 100 -> "completed"
            status == "delayed" -> "delayed"
            else -> "in_progress"
        }
    }

    fun updateQuarterValue(index: Int, delta: Double) {
        val updated = qValues.mapIndexed { idx, value ->
            if (idx == index) (value + delta).coerceAtLeast(0.0) else value
        }
        qValues = updated
        val pct = ((updated.sum() / effectiveTarget) * 100.0).coerceIn(0.0, 100.0).roundToInt()
        progressPercent = pct.toFloat()
        if (pct >= 100) {
            status = "completed"
        } else if (status == "completed") {
            status = "in_progress"
        }
    }

    val activeAccent = when (status) {
        "completed" -> ComplianceEmerald
        "delayed" -> AlertCrimson
        else -> AuditSapphire
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "ይህ ዕቅድ ምን ያህል ተከናውኗል?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "[${task.taskCode}] ${task.titleAmharic}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Step 1: Visual 3-Option Completion Choice Cards
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PlanStatusOptionCard(
                        label = "ተጠናቋል",
                        icon = Icons.Filled.CheckCircle,
                        accentColor = ComplianceEmerald,
                        selected = status == "completed",
                        onClick = {
                            status = "completed"
                            applyPercentChoice(100)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_status_completed_card")
                    )
                    PlanStatusOptionCard(
                        label = "በሂደት ላይ",
                        icon = Icons.Filled.Refresh,
                        accentColor = AuditSapphire,
                        selected = status == "in_progress",
                        onClick = {
                            status = "in_progress"
                            if (progressPercent >= 100f) {
                                applyPercentChoice(50)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_status_in_progress_card")
                    )
                    PlanStatusOptionCard(
                        label = "ዘግይቷል",
                        icon = Icons.Filled.Warning,
                        accentColor = AlertCrimson,
                        selected = status == "delayed",
                        onClick = {
                            status = "delayed"
                            if (progressPercent >= 100f) {
                                applyPercentChoice(50)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_status_delayed_card")
                    )
                }

                // Step 2: Interactive Progress Slider + Quick Percentage Presets
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = activeAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "የአፈጻጸም መጠን",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${progressPercent.roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeAccent
                            )
                        }
                        Slider(
                            value = progressPercent,
                            onValueChange = { applyPercentChoice(it.roundToInt()) },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = activeAccent,
                                activeTrackColor = activeAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("plan_progress_slider")
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            listOf(0, 25, 50, 75, 100).forEach { preset ->
                                val selected = progressPercent.roundToInt() == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { applyPercentChoice(preset) },
                                    label = { Text("$preset%") },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.testTag("plan_preset_${preset}")
                                )
                            }
                        }
                    }
                }

                // Step 3: Optional Collapsible Quarterly Stepper Controls (No raw decimal text boxes)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable { showQuarterDetails = !showQuarterDetails }
                                .testTag("toggle_quarter_details")
                        ) {
                            Text(
                                text = "የሩብ ዓመት ዝርዝር (ዒላማ፡ ${formatCleanCount(effectiveTarget)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showQuarterDetails) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = "የሩብ ዓመት ዝርዝር",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = showQuarterDetails) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                            ) {
                                val step = if (effectiveTarget <= 2.0) 0.5 else 1.0
                                listOf("1ኛ ሩብ (Q1)", "2ኛ ሩብ (Q2)", "3ኛ ሩብ (Q3)", "4ኛ ሩብ (Q4)").forEachIndexed { idx, label ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilledTonalIconButton(
                                                onClick = { updateQuarterValue(idx, -step) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Text("−", fontWeight = FontWeight.Bold)
                                            }
                                            Text(
                                                text = formatCleanCount(qValues[idx]),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.widthIn(min = 34.dp)
                                            )
                                            FilledTonalIconButton(
                                                onClick = { updateQuarterValue(idx, step) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Text("+", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("አጭር ማስታወሻ (አማራጭ)") },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isOwner) {
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { raw -> weight = raw.filter { it.isDigit() || it == '.' } },
                        label = { Text("የተግባር ክብደት ነጥብ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        qValues[0],
                        qValues[1],
                        qValues[2],
                        qValues[3],
                        status,
                        notes.trim(),
                        if (isOwner) weight.toDoubleOrNull() else null
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_plan_progress_btn")
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("ይቅር") }
        }
    )
}

@Composable
private fun PlanStatusOptionCard(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = 68.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.MediaAndExportUtils
import java.util.Locale

data class DivisionProgressChartItem(
    val code: String,
    val label: String,
    val taskCount: Int,
    val completedCount: Int,
    val earnedPoints: Double,
    val totalWeightPoints: Double,
    val percent: Double
)

data class QuarterChartPoint(
    val quarterLabel: String,
    val percent: Double,
    val activeTasksCount: Int = 0
)

data class DepartmentBudgetChartRow(
    val id: String,
    val name: String,
    val allocated: Double,
    val spent: Double,
    val remaining: Double,
    val utilizationPercent: Double,
    val receiptCount: Int
)

data class AdminAnalyticsSummary(
    val overallAuditPercent: Double,
    val earnedPoints: Double,
    val targetPoints: Double,
    val totalPlanTasks: Int,
    val completedPlanTasks: Int,
    val divisions: List<DivisionProgressChartItem>,
    val quarterlyExecution: List<QuarterChartPoint>,
    val totalInspections: Int,
    val resolvedInspections: Int,
    val highRiskInspections: Int,
    val mediumRiskInspections: Int,
    val lowRiskInspections: Int,
    val departmentBudgets: List<DepartmentBudgetChartRow>,
    val totalAllocated: Double,
    val totalSpent: Double,
    val overallBudgetPercent: Double
)

fun computeAdminAnalyticsSummary(
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    inspectionReports: List<InspectionReport>,
    financeLedger: List<FinanceLedgerEntry>
): AdminAnalyticsSummary {
    val planTasks = strategicTasks.filter { it.divisionCode != "DEPT_GOAL" }
    val earned = planTasks.sumOf { it.earnedPoints }
    val weightSum = planTasks.sumOf { it.weightPoints }
    val targetPts = when {
        weightSum > 0.0 -> weightSum
        settings.totalPlanPointsTarget > 0.0 -> settings.totalPlanPointsTarget
        else -> 100.0
    }
    val overallAuditPct = if (metrics.planExecutionPercent > 0.0) {
        metrics.planExecutionPercent.coerceIn(0.0, 100.0)
    } else {
        ((earned / targetPts) * 100.0).coerceIn(0.0, 100.0)
    }

    val divisionSpecs = listOf(
        "DIV1_MAIN" to "1. ዋና ዕቅድ",
        "DIV2_OPERATIONAL" to "2. ክዋኔ (1.1–2.11)",
        "DIV3_FINANCE" to "3. ፋይናንስ (3.1–3.9)"
    )
    val divisions = divisionSpecs.map { (code, label) ->
        val subset = planTasks.filter { it.divisionCode == code }
        val w = subset.sumOf { it.weightPoints }
        val e = subset.sumOf { it.earnedPoints }
        val pct = if (w > 0.0) ((e / w) * 100.0).coerceIn(0.0, 100.0) else 0.0
        DivisionProgressChartItem(
            code = code,
            label = label,
            taskCount = subset.size,
            completedCount = subset.count { it.status == "completed" || it.completionRatio >= 1.0 },
            earnedPoints = e,
            totalWeightPoints = w,
            percent = pct
        )
    }

    fun quarterActiveTasks(selector: (StrategicPlanTask) -> Double): Int =
        planTasks.count { selector(it) > 0.0 }

    fun quarterRatioPct(selector: (StrategicPlanTask) -> Double): Double {
        if (planTasks.isEmpty()) return 0.0
        return ((quarterActiveTasks(selector).toDouble() / planTasks.size.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    val quarterly = listOf(
        QuarterChartPoint("1ኛ ሩብ", quarterRatioPct { it.q1Done }, quarterActiveTasks { it.q1Done }),
        QuarterChartPoint("2ኛ ሩብ", quarterRatioPct { it.q2Done }, quarterActiveTasks { it.q2Done }),
        QuarterChartPoint("3ኛ ሩብ", quarterRatioPct { it.q3Done }, quarterActiveTasks { it.q3Done }),
        QuarterChartPoint("4ኛ ሩብ", quarterRatioPct { it.q4Done }, quarterActiveTasks { it.q4Done })
    )

    val sortedDepts = departments.sortedBy { it.sortOrder }
    val expensesByDeptId = financeLedger
        .filter { it.entryType == "expense" }
        .groupBy { it.departmentId }

    val deptRows = sortedDepts.map { dept ->
        val matchingEntries = expensesByDeptId[dept.id].orEmpty()
        val ledgerSpent = matchingEntries.sumOf { it.amount }
        val spent = if (dept.spentBudget > 0.0) dept.spentBudget else ledgerSpent
        val alloc = dept.allocatedBudget.coerceAtLeast(0.0)
        val util = if (alloc > 0.0) ((spent / alloc) * 100.0).coerceAtLeast(0.0) else if (spent > 0.0) 100.0 else 0.0
        DepartmentBudgetChartRow(
            id = dept.id,
            name = dept.amharicName,
            allocated = alloc,
            spent = spent,
            remaining = alloc - spent,
            utilizationPercent = util,
            receiptCount = matchingEntries.size
        )
    }

    val totalAlloc = if (metrics.totalAllocatedBudget > 0.0) metrics.totalAllocatedBudget else deptRows.sumOf { it.allocated }
    val totalSpent = if (metrics.totalSpentBudget > 0.0) metrics.totalSpentBudget else deptRows.sumOf { it.spent }
    val baseBudget = if (settings.gaApprovedBudget > 0.0) settings.gaApprovedBudget else totalAlloc
    val overallBudgetPct = if (baseBudget > 0.0) ((totalSpent / baseBudget) * 100.0).coerceAtLeast(0.0) else 0.0

    return AdminAnalyticsSummary(
        overallAuditPercent = overallAuditPct,
        earnedPoints = earned,
        targetPoints = targetPts,
        totalPlanTasks = planTasks.size,
        completedPlanTasks = planTasks.count { it.status == "completed" || it.completionRatio >= 1.0 },
        divisions = divisions,
        quarterlyExecution = quarterly,
        totalInspections = inspectionReports.size,
        resolvedInspections = inspectionReports.count { it.status.equals("resolved", ignoreCase = true) },
        highRiskInspections = inspectionReports.count { it.riskRating.equals("high", ignoreCase = true) },
        mediumRiskInspections = inspectionReports.count { it.riskRating.equals("medium", ignoreCase = true) },
        lowRiskInspections = inspectionReports.count { it.riskRating.equals("low", ignoreCase = true) },
        departmentBudgets = deptRows,
        totalAllocated = totalAlloc,
        totalSpent = totalSpent,
        overallBudgetPercent = overallBudgetPct
    )
}

/**
 * Native Jetpack Compose Canvas analytics dashboard for Owner & Admin:
 * 1. Audit plan progress, quarterly execution bar chart & inspection risk distribution.
 * 2. Department budget utilization grouped bar chart (Allocated vs Spent) across Secretariat + 10 Depts.
 */
@Composable
fun AdminAnalyticsDashboardSection(
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    strategicTasks: List<StrategicPlanTask>,
    inspectionReports: List<InspectionReport>,
    financeLedger: List<FinanceLedgerEntry>
) {
    val summary = remember(settings, metrics, departments, strategicTasks, inspectionReports, financeLedger) {
        computeAdminAnalyticsSummary(
            settings = settings,
            metrics = metrics,
            departments = departments,
            strategicTasks = strategicTasks,
            inspectionReports = inspectionReports,
            financeLedger = financeLedger
        )
    }
    var selectedQuarterIndex by remember { mutableIntStateOf(-1) }
    var selectedDeptId by remember(summary.departmentBudgets) {
        mutableStateOf(summary.departmentBudgets.firstOrNull()?.id.orEmpty())
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_analytics_dashboard")
    ) {
        // 1. Audit Progress Analytics Card (Donut + Division Breakdown + Quarterly Bar Chart)
        PortalCard(accentColor = AuditSapphire) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Analytics, contentDescription = null, tint = AuditSapphire)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የኦዲት ክፍል የሥራ እና የዕቅድ አፈጻጸም ትንተና",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "የበጀት ዓመት ${settings.fiscalYear} • ዋና ዕቅድ፣ 1.1–2.11፣ 3.1–3.9 እና ኢንስፔክሽን",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AuditProgressDonutCanvas(
                    completedTasks = summary.completedPlanTasks,
                    totalTasks = summary.totalPlanTasks,
                    modifier = Modifier.size(104.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    summary.divisions.forEach { div ->
                        val barColor = when (div.code) {
                            "DIV1_MAIN" -> HeritageGold
                            "DIV2_OPERATIONAL" -> AuditSapphire
                            else -> ComplianceEmerald
                        }
                        val progressFraction = (div.completedCount.toFloat() / div.taskCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = div.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${div.completedCount}/${div.taskCount} ተጠናቋል",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = barColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().height(7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "የሩብ ዓመት የተከናወኑ ተግባራት ቻርት (Q1–Q4)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (selectedQuarterIndex in summary.quarterlyExecution.indices) {
                    val q = summary.quarterlyExecution[selectedQuarterIndex]
                    StatusPill(
                        text = "${q.quarterLabel}: ${q.activeTasksCount} ሥራ",
                        containerColor = AuditSapphire.copy(alpha = 0.14f),
                        contentColor = AuditSapphire
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            QuarterlyExecutionBarCanvas(
                quarters = summary.quarterlyExecution,
                selectedIndex = selectedQuarterIndex,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            )
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                summary.quarterlyExecution.forEachIndexed { idx, q ->
                    FilterChip(
                        selected = selectedQuarterIndex == idx,
                        onClick = { selectedQuarterIndex = if (selectedQuarterIndex == idx) -1 else idx },
                        label = { Text("${q.quarterLabel} (${q.activeTasksCount})", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("admin_chart_quarter_$idx")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "የኢንስፔክሽን ሪፖርቶች እና የስጋት ደረጃ (${summary.totalInspections})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnalyticsMiniPill("የተፈቱ", "${summary.resolvedInspections}/${summary.totalInspections}", ComplianceEmerald, Modifier.weight(1f))
                AnalyticsMiniPill("ከፍተኛ ስጋት", "${summary.highRiskInspections}", AlertCrimson, Modifier.weight(1f))
                AnalyticsMiniPill("መካከለኛ", "${summary.mediumRiskInspections}", HeritageGold, Modifier.weight(1f))
                AnalyticsMiniPill("ዝቅተኛ", "${summary.lowRiskInspections}", AuditSapphire, Modifier.weight(1f))
            }
        }

        // 2. Department Budget Utilization Grouped Bar Chart Card
        PortalCard(accentColor = ComplianceEmerald) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = ComplianceEmerald)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የክፍላት በጀት ድልድልና አጠቃቀም ቻርት",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ጽሕፈት ቤት እና 10ሩ ክፍላት • የተደለደለ ከወጪ ጋር",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val budgetBase = settings.gaApprovedBudget.takeIf { it > 0.0 } ?: summary.totalAllocated
                val budgetRemaining = budgetBase - summary.totalSpent
                StatusPill(
                    text = if (budgetRemaining >= 0.0) "በበጀት ውስጥ" else "ከበጀት አልፏል",
                    containerColor = (if (budgetRemaining >= 0.0) ComplianceEmerald else AlertCrimson).copy(alpha = 0.14f),
                    contentColor = if (budgetRemaining >= 0.0) ComplianceEmerald else AlertCrimson
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnalyticsMiniPill("የጸደቀ በጀት", MediaAndExportUtils.formatBirr(settings.gaApprovedBudget), HeritageGold, Modifier.weight(1f))
                AnalyticsMiniPill("የተደለደለ", MediaAndExportUtils.formatBirr(summary.totalAllocated), AuditSapphire, Modifier.weight(1f))
                AnalyticsMiniPill("ወጪ", MediaAndExportUtils.formatBirr(summary.totalSpent), AlertCrimson, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendDot(AuditSapphire.copy(alpha = 0.35f), "የተደለደለ በጀት")
                ChartLegendDot(ComplianceEmerald, "በበጀት ውስጥ")
                ChartLegendDot(HeritageGold, "ወጪ ከፍተኛ")
                ChartLegendDot(AlertCrimson, "ከበጀት አልፏል")
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (summary.departmentBudgets.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Filled.Analytics,
                    title = "የክፍላት የበጀት መረጃ የለም",
                    message = "ክፍላት ሲጫኑ እና በጀት ሲመደብ የአጠቃቀም ቻርት እዚህ ይታያል።"
                )
            } else {
                val maxScale = remember(summary.departmentBudgets) {
                    summary.departmentBudgets.maxOfOrNull { maxOf(it.allocated, it.spent) }
                        ?.coerceAtLeast(1.0)
                        ?: 1.0
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    summary.departmentBudgets.forEach { row ->
                        val isSelected = selectedDeptId == row.id
                        val spentColor = when {
                            row.utilizationPercent > 100.0 -> AlertCrimson
                            row.utilizationPercent >= 80.0 -> HeritageGold
                            else -> ComplianceEmerald
                        }
                        val budgetHealthText = when {
                            row.utilizationPercent > 100.0 -> "ከበጀት አልፏል"
                            row.utilizationPercent >= 80.0 -> "ወጪ ከፍተኛ"
                            row.spent > 0.0 -> "በበጀት ውስጥ"
                            else -> "ወጪ የለም"
                        }
                        Surface(
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(10.dp),
                            border = if (isSelected) BorderStroke(1.dp, AuditSapphire) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedDeptId = row.id }
                                .testTag("admin_budget_chart_row_${row.id}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = row.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = budgetHealthText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = spentColor
                                    )
                                }
                                HorizontalGroupedBudgetBarCanvas(
                                    allocated = row.allocated,
                                    spent = row.spent,
                                    maxScale = maxScale,
                                    allocColor = AuditSapphire.copy(alpha = 0.35f),
                                    spentColor = spentColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "ድልድል፡ ${MediaAndExportUtils.formatBirr(row.allocated)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "ወጪ፡ ${MediaAndExportUtils.formatBirr(row.spent)} • ቀሪ፡ ${MediaAndExportUtils.formatBirr(row.remaining)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = spentColor
                                    )
                                }
                            }
                        }
                    }
                }

                summary.departmentBudgets.firstOrNull { it.id == selectedDeptId }?.let { activeDept ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = ComplianceEmerald.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ComplianceEmerald)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "የተመረጠ ክፍል፡ ${activeDept.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ድልድል ${MediaAndExportUtils.formatBirr(activeDept.allocated)} • ወጪ ${MediaAndExportUtils.formatBirr(activeDept.spent)} • ${activeDept.receiptCount} የወጪ ደረሰኝ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun AuditProgressDonutCanvas(
    completedTasks: Int,
    totalTasks: Int,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val ratio = if (totalTasks > 0) (completedTasks.toDouble() / totalTasks.toDouble()).coerceIn(0.0, 1.0) else 0.0
    val activeColor = when {
        ratio >= 0.75 -> ComplianceEmerald
        ratio >= 0.40 -> HeritageGold
        else -> AuditSapphire
    }
    val sweep = (ratio * 360.0).toFloat()

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val stroke = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$completedTasks/$totalTasks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = activeColor
            )
            Text(
                text = "የተጠናቀቁ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuarterlyExecutionBarCanvas(
    quarters: List<QuarterChartPoint>,
    selectedIndex: Int,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val highlightColor = HeritageGold
    val defaultColors = listOf(AuditSapphire, HeritageGold, ComplianceEmerald, AuditSapphire)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topPad = 12.dp.toPx()
        val bottomPad = 8.dp.toPx()
        val usableHeight = (h - topPad - bottomPad).coerceAtLeast(1f)

        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
            val y = topPad + usableHeight * (1f - fraction)
            drawLine(
                color = gridColor.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val count = quarters.size.coerceAtLeast(1)
        val slotWidth = w / count
        val barWidth = (slotWidth * 0.42f).coerceAtMost(46.dp.toPx())

        quarters.forEachIndexed { idx, q ->
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            drawRoundRect(
                color = trackColor.copy(alpha = 0.55f),
                topLeft = Offset(left, topPad),
                size = Size(barWidth, usableHeight),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            val ratio = (q.percent / 100.0).toFloat().coerceIn(0f, 1f)
            val barH = (usableHeight * ratio).coerceAtLeast(if (ratio > 0f) 4.dp.toPx() else 0f)
            val barTop = topPad + (usableHeight - barH)
            val barColor = if (selectedIndex == idx) highlightColor else defaultColors[idx % defaultColors.size]
            if (barH > 0f) {
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, barTop),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun HorizontalGroupedBudgetBarCanvas(
    allocated: Double,
    spent: Double,
    maxScale: Double,
    allocColor: Color,
    spentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barH = ((h - 4.dp.toPx()) / 2f).coerceAtLeast(4f)
        val radius = CornerRadius(barH / 2f, barH / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, 0f),
            size = Size(w, barH),
            cornerRadius = radius
        )
        val allocW = ((allocated / maxScale).toFloat().coerceIn(0f, 1f)) * w
        if (allocW > 0f) {
            drawRoundRect(
                color = allocColor,
                topLeft = Offset(0f, 0f),
                size = Size(allocW, barH),
                cornerRadius = radius
            )
        }

        val secondY = barH + 4.dp.toPx()
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, secondY),
            size = Size(w, barH),
            cornerRadius = radius
        )
        val spentW = ((spent / maxScale).toFloat().coerceIn(0f, 1f)) * w
        if (spentW > 0f) {
            drawRoundRect(
                color = spentColor,
                topLeft = Offset(0f, secondY),
                size = Size(spentW, barH),
                cornerRadius = radius
            )
        }
    }
}

@Composable
private fun AnalyticsMiniPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(9.dp).background(color, CircleShape))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

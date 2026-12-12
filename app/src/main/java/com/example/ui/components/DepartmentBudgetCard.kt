package com.example.ui.components

import java.util.Locale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

private const val ALL_MONTHS_KEY = "ሁሉም"

/**
 * Interactive Dashboard Card allowing department staff to input and visualize
 * current monthly budget allocations versus actual expenses in real time.
 */
@Composable
fun DepartmentBudgetCard(
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    monthlyPlans: List<MonthlyActionPlan>,
    financeLedger: List<FinanceLedgerEntry>,
    onAddMonthlyAllocation: (MonthlyActionPlan) -> Unit,
    onAddMonthlyExpense: (FinanceLedgerEntry) -> Unit,
    onOpenFullBudget: () -> Unit,
    modifier: Modifier = Modifier,
    canEdit: Boolean = true
) {
    var selectedMonth by remember { mutableStateOf(SeedData.ethiopianMonths.first()) }
    var showAllocationDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }

    val monthOptions = remember { listOf(ALL_MONTHS_KEY) + SeedData.ethiopianMonths }

    val filteredAllocations = remember(monthlyPlans, selectedMonth) {
        if (selectedMonth == ALL_MONTHS_KEY) monthlyPlans
        else monthlyPlans.filter { it.monthAmharic == selectedMonth }
    }
    val filteredExpenses = remember(financeLedger, selectedMonth) {
        val expenses = financeLedger.filter { it.entryType == "expense" }
        if (selectedMonth == ALL_MONTHS_KEY) expenses
        else expenses.filter { it.entryDate.contains(selectedMonth) }
    }

    val totalAllocated = remember(filteredAllocations, departments, selectedMonth) {
        val monthlySum = filteredAllocations.sumOf { it.plannedBudget }
        if (selectedMonth == ALL_MONTHS_KEY && monthlySum <= 0.0) {
            departments.sumOf { it.allocatedBudget }
        } else {
            monthlySum
        }
    }
    val totalSpent = remember(filteredExpenses, departments, selectedMonth) {
        val ledgerSum = filteredExpenses.sumOf { it.amount }
        if (selectedMonth == ALL_MONTHS_KEY && ledgerSum <= 0.0) {
            departments.sumOf { it.spentBudget }
        } else {
            ledgerSum
        }
    }

    val variance = totalAllocated - totalSpent
    val overBudget = totalSpent > totalAllocated && totalAllocated > 0.0
    val utilPct = when {
        totalAllocated > 0.0 -> (totalSpent / totalAllocated * 100.0)
        totalSpent > 0.0 -> 100.0
        else -> 0.0
    }

    // Per-department breakdown for active period
    val deptBreakdown = remember(departments, filteredAllocations, filteredExpenses, selectedMonth) {
        departments.map { dept ->
            val alloc = filteredAllocations
                .filter { it.departmentId == dept.id }
                .sumOf { it.plannedBudget }
                .let { if (selectedMonth == ALL_MONTHS_KEY && it <= 0.0) dept.allocatedBudget else it }
            val spent = filteredExpenses
                .filter { it.departmentId == dept.id }
                .sumOf { it.amount }
                .let { if (selectedMonth == ALL_MONTHS_KEY && it <= 0.0) dept.spentBudget else it }
            Triple(dept.amharicName, alloc, spent)
        }.filter { it.second > 0.0 || it.third > 0.0 }
            .sortedByDescending { maxOf(it.second, it.third) }
            .take(4)
    }

    PortalCard(
        accentColor = if (overBudget) AlertCrimson else HeritageGold,
        modifier = modifier.testTag("department_budget_card")
    ) {
        // Header Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "የክፍላት ወርሐዊ በጀት",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ወርሐዊ ድልድል እና ወጪ ንጽጽር • $fiscalYear",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onOpenFullBudget,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.testTag("dept_budget_view_all")
            ) {
                Text("ዝርዝር", color = MaterialTheme.colorScheme.primary)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scrollable Month Selector Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            monthOptions.forEach { month ->
                FilterChip(
                    selected = selectedMonth == month,
                    onClick = { selectedMonth = month },
                    label = {
                        Text(
                            text = if (month == ALL_MONTHS_KEY) "ሁሉም" else month,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    modifier = Modifier.testTag("budget_month_chip_$month")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Summary Numbers + Utilization Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = "የተመደበ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = MediaAndExportUtils.formatBirr(totalAllocated),
                    style = MaterialTheme.typography.titleMedium,
                    color = HeritageGold,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "ወጪ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = MediaAndExportUtils.formatBirr(totalSpent),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (overBudget) AlertCrimson else ComplianceEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Dual-Bar Comparison Chart (Canvas)
        AllocationVsExpenseChart(
            allocated = totalAllocated,
            spent = totalSpent,
            overBudget = overBudget,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (overBudget) {
                    "ከበጀት በላይ: ${MediaAndExportUtils.formatBirr(-variance)}"
                } else {
                    "ቀሪ በጀት: ${MediaAndExportUtils.formatBirr(variance.coerceAtLeast(0.0))}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (overBudget) AlertCrimson else ComplianceEmerald
            )
            StatusPill(
                text = if (overBudget) "ከበጀት በላይ" else "በበጀት ውስጥ",
                containerColor = (if (overBudget) AlertCrimson else ComplianceEmerald).copy(alpha = 0.18f),
                contentColor = if (overBudget) AlertCrimson else ComplianceEmerald
            )
        }

        // Per-department mini comparison breakdown if any data exists for this month
        if (deptBreakdown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "የክፍላት ንጽጽር (${if (selectedMonth == ALL_MONTHS_KEY) "ጠቅላላ" else selectedMonth})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            deptBreakdown.forEach { (deptName, alloc, spent) ->
                val ratio = if (alloc > 0.0) (spent / alloc).toFloat().coerceIn(0f, 1f) else if (spent > 0.0) 1f else 0f
                val isOver = spent > alloc && alloc > 0.0
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = deptName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${MediaAndExportUtils.formatBirr(spent)} / ${MediaAndExportUtils.formatBirr(alloc)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOver) AlertCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (canEdit) {
            Spacer(modifier = Modifier.height(14.dp))

            // Direct Input Actions for Monthly Allocation & Expense
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = { showAllocationDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_monthly_allocation_btn")
                ) {
                    Icon(Icons.Filled.AddChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("በጀት መድብ")
                }
                Button(
                    onClick = { showExpenseDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_monthly_expense_btn")
                ) {
                    Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ወጪ መዝግብ")
                }
            }
        }
    }

    val activeMonthForDialog = if (selectedMonth == ALL_MONTHS_KEY) SeedData.ethiopianMonths.first() else selectedMonth

    if (showAllocationDialog) {
        AddMonthlyAllocationDialog(
            defaultMonth = activeMonthForDialog,
            fiscalYear = fiscalYear,
            departments = departments,
            onDismiss = { showAllocationDialog = false },
            onSave = { plan ->
                onAddMonthlyAllocation(plan)
                selectedMonth = plan.monthAmharic
                showAllocationDialog = false
            }
        )
    }

    if (showExpenseDialog) {
        AddMonthlyExpenseDialog(
            defaultMonth = activeMonthForDialog,
            fiscalYear = fiscalYear,
            departments = departments,
            onDismiss = { showExpenseDialog = false },
            onSave = { entry, monthUsed ->
                onAddMonthlyExpense(entry)
                selectedMonth = monthUsed
                showExpenseDialog = false
            }
        )
    }
}

@Composable
private fun AllocationVsExpenseChart(
    allocated: Double,
    spent: Double,
    overBudget: Boolean,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val allocColor = HeritageGold
    val spentColor = if (overBudget) AlertCrimson else ComplianceEmerald
    val maxVal = maxOf(allocated, spent, 1.0)
    val allocFraction = (allocated / maxVal).toFloat().coerceIn(0f, 1f)
    val spentFraction = (spent / maxVal).toFloat().coerceIn(0f, 1f)

    Canvas(modifier = modifier) {
        val barHeight = size.height * 0.36f
        val gap = size.height * 0.20f
        val radius = CornerRadius(8.dp.toPx(), 8.dp.toPx())

        // Bar 1: Allocated Budget
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, 0f),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )
        if (allocated > 0.0) {
            drawRoundRect(
                color = allocColor,
                topLeft = Offset(0f, 0f),
                size = Size((size.width * allocFraction).coerceAtLeast(10.dp.toPx()), barHeight),
                cornerRadius = radius
            )
        }

        // Bar 2: Actual Expenses
        val y2 = barHeight + gap
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, y2),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )
        if (spent > 0.0) {
            drawRoundRect(
                color = spentColor,
                topLeft = Offset(0f, y2),
                size = Size((size.width * spentFraction).coerceAtLeast(10.dp.toPx()), barHeight),
                cornerRadius = radius
            )
        }
    }
}

@Composable
private fun AddMonthlyAllocationDialog(
    defaultMonth: String,
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    onDismiss: () -> Unit,
    onSave: (MonthlyActionPlan) -> Unit
) {
    var selectedDeptIdx by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(defaultMonth) }
    var activityTitle by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf("") }

    val selectedDept = departments.getOrNull(selectedDeptIdx)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ወርሐዊ በጀት ድልድል") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (departments.isNotEmpty()) {
                    Text("ክፍል ይምረጡ:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        departments.forEachIndexed { idx, dept ->
                            FilterChip(
                                selected = selectedDeptIdx == idx,
                                onClick = { selectedDeptIdx = idx },
                                label = { Text(dept.code) }
                            )
                        }
                    }
                    Text(
                        text = selectedDept?.amharicName ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeritageGold
                    )
                }

                Text("ወር:", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    SeedData.ethiopianMonths.forEach { m ->
                        FilterChip(
                            selected = month == m,
                            onClick = { month = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = activityTitle,
                    onValueChange = { activityTitle = it },
                    label = { Text("የበጀት ርዕስ *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("alloc_title_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("የተመደበ በጀት (ብር) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("alloc_amount_input")
                )
                OutlinedTextField(
                    value = outcome,
                    onValueChange = { outcome = it },
                    label = { Text("የሚጠበቅ ውጤት") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedAllocAmt = amountText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    onSave(
                        MonthlyActionPlan(
                            departmentId = selectedDept?.id ?: "dept_audit",
                            departmentName = selectedDept?.amharicName ?: "ኦዲትና ኢንስፔክሽን ክፍል",
                            monthAmharic = month,
                            fiscalYear = fiscalYear,
                            activityTitle = activityTitle,
                            expectedOutcome = outcome.ifBlank { "ወርሐዊ የበጀት ድልድል" },
                            plannedBudget = parsedAllocAmt,
                            actualProgressPercent = 0.0,
                            status = "submitted"
                        )
                    )
                },
                enabled = activityTitle.isNotBlank() && parsedAllocAmt > 0.0,
                modifier = Modifier.testTag("save_monthly_allocation_btn")
            ) { Text("መዝግብ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

@Composable
private fun AddMonthlyExpenseDialog(
    defaultMonth: String,
    fiscalYear: String,
    departments: List<GibiGubaeDepartment>,
    onDismiss: () -> Unit,
    onSave: (FinanceLedgerEntry, String) -> Unit
) {
    var selectedDeptIdx by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(defaultMonth) }
    var category by remember { mutableStateOf(SeedData.financeExpenseCategories.first()) }
    var description by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var minutesRef by remember { mutableStateOf("") }
    var unplanned by remember { mutableStateOf(false) }
    var receiptPhotoBase64 by remember { mutableStateOf("") }

    val selectedDept = departments.getOrNull(selectedDeptIdx)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ወርሐዊ ወጪ መዝግብ") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (departments.isNotEmpty()) {
                    Text("ክፍል ይምረጡ:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        departments.forEachIndexed { idx, dept ->
                            FilterChip(
                                selected = selectedDeptIdx == idx,
                                onClick = { selectedDeptIdx = idx },
                                label = { Text(dept.code) }
                            )
                        }
                    }
                    Text(
                        text = selectedDept?.amharicName ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeritageGold
                    )
                }

                Text("ወር:", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    SeedData.ethiopianMonths.forEach { m ->
                        FilterChip(
                            selected = month == m,
                            onClick = { month = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("የወጪ ምድብ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("የወጪ መጠን (ብር) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("ዝርዝር መግለጫ *") },
                    modifier = Modifier.fillMaxWidth().testTag("expense_desc_input")
                )
                OutlinedTextField(
                    value = minutesRef,
                    onValueChange = { minutesRef = it },
                    label = { Text("ቃለ ጉባኤ / ደረሰኝ ቁጥር") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = unplanned, onCheckedChange = { unplanned = it })
                    Text("ከዕቅድ ውጭ ወጪ", style = MaterialTheme.typography.bodySmall)
                }
                PhotoAttachmentPicker(
                    label = "የወጪ ደረሰኝ ፎቶ አያይዝ",
                    base64Image = receiptPhotoBase64,
                    onImagePicked = { receiptPhotoBase64 = it },
                    testTag = "dashboard_expense_receipt_picker"
                )
            }
        },
        confirmButton = {
            val parsedExpenseAmt = amountText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    onSave(
                        FinanceLedgerEntry(
                            entryType = "expense",
                            category = category.trim().ifBlank { "ሌላ ወጪ" },
                            departmentId = selectedDept?.id?.ifBlank { "dept_finance_prop" } ?: "dept_finance_prop",
                            departmentName = selectedDept?.amharicName?.ifBlank { "ሒሳብና ንብረት ክፍል" } ?: "ሒሳብና ንብረት ክፍል",
                            description = description.trim(),
                            amount = parsedExpenseAmt,
                            entryDate = "$month $fiscalYear".trim(),
                            minutesRef = minutesRef.trim(),
                            unplannedFlag = unplanned,
                            settledFlag = false,
                            receiptPhotoBase64 = receiptPhotoBase64
                        ),
                        month
                    )
                },
                enabled = description.isNotBlank() && parsedExpenseAmt > 0.0,
                modifier = Modifier.testTag("save_monthly_expense_btn")
            ) { Text("መዝግብ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

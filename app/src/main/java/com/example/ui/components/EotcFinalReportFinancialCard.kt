package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetRequest
import com.example.data.model.DevelopmentAsset
import com.example.data.model.FinanceLedgerEntry
import com.example.data.model.FixedAsset
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.MediaAndExportUtils
import java.util.Locale

/**
 * Part 4 of the MK/EOTC General Assembly Audit Report:
 * Accounting Basis, Detailed Income & Expense by Category, Budget Control,
 * Fasting Bread (Development) Profit & Loss, Full Balance Sheet (Assets, Liabilities, Capital),
 * and Financial Audit Findings (including the MK Page 53 >=20% Receivable Risk Flag).
 */
@Composable
fun EotcFinalReportFinancialCard(
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    financeLedger: List<FinanceLedgerEntry>,
    fixedAssets: List<FixedAsset>,
    balanceSheet: MkBalanceSheetInput,
    onBalanceSheetChange: (MkBalanceSheetInput) -> Unit,
    relations: List<DepartmentWorkflowRelation> = emptyList(),
    budgetRequests: List<BudgetRequest> = emptyList(),
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    showFastingBreadSection: Boolean = false
) {
    val incomeEntries = financeLedger.filter { it.entryType == "income" }
    val expenseEntries = financeLedger.filter { it.entryType == "expense" }
    val incomeByCat = incomeEntries
        .groupBy { it.category.ifBlank { "ሌላ ገቢ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }
    val expenseByCat = expenseEntries
        .groupBy { it.category.ifBlank { "ሌላ ወጪ" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries.sortedByDescending { it.value }

    val settledExpenses = expenseEntries.count { it.settledFlag }
    val unsettledExpenses = expenseEntries.size - settledExpenses
    val receiptPhotoCount = financeLedger.count { it.receiptPhotoBase64.isNotBlank() }
    val budgetUtilPct = if (settings.gaApprovedBudget > 0.0) {
        (metrics.totalSpentBudget / settings.gaApprovedBudget * 100.0).coerceAtLeast(0.0)
    } else 0.0
    val totalAssetUnits = fixedAssets.sumOf { it.quantity }
    val handoverSignedAssets = fixedAssets.count { it.handoverSigned }
    val yearEndHandoverAssets = fixedAssets.count { it.yearEndCenterHandover }
    val devAssetsValue = developmentAssets.sumOf { if (it.totalValueBirr > 0.0) it.totalValueBirr else it.unitValueBirr * it.currentBalanceQty }
    val damagedOrMissingDevAssets = developmentAssets.count { it.condition == "damaged" || it.condition == "missing" }
    val breadNetSurplus = metrics.breadNetRevenue - balanceSheet.breadAdminCost
    val balanceSheetNumber = if (showFastingBreadSection) "4.4" else "4.3"
    val findingsNumber = if (showFastingBreadSection) "4.5" else "4.4"

    PortalCard(accentColor = HeritageGold) {
        ReportSectionHeader(
            icon = Icons.Filled.AccountBalance,
            title = if (showFastingBreadSection) {
                "ክፍል ፬፡ የግቢ ጉባኤው ፋይናንስ፣ ንብረትና ልማት (የጾም ዳቦ) ሪፖርት"
            } else {
                "ክፍል ፬፡ የግቢ ጉባኤው ፋይናንስ፣ በጀትና ንብረት ሪፖርት"
            },
            subtitle = if (showFastingBreadSection) {
                "የሒሳብ መዝገብ፣ ገቢና ወጪ፣ የጾም ዳቦ ትርፍና ኪሳራ እና የንብረት ሚዛን"
            } else {
                "የሒሳብ መዝገብ፣ ገቢና ወጪ፣ የበጀት ቁጥጥር እና የንብረት ሚዛን"
            },
            color = HeritageGold
        )
        Spacer(modifier = Modifier.height(10.dp))

        // 4.1 Accounting Basis
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "4.1 የሒሳብ መዝገብ አመሠራረት",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Text(
                    text = MkReportTextDefaults.financeAccountingBasis(showFastingBreadSection),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 4.2 Income & Expense Statement + Budget Control
        Text(
            text = "4.2 የበጀት ቁጥጥር እና የገቢና ወጪ ዝርዝር",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = HeritageGold
        )
        Spacer(modifier = Modifier.height(4.dp))
        FinMetricLine("በጠቅላላ ጉባኤ የጸደቀ በጀት", MediaAndExportUtils.formatBirr(settings.gaApprovedBudget), HeritageGold)
        FinMetricLine(
            "ድልድል / የወጣ ወጪ",
            "${MediaAndExportUtils.formatBirr(metrics.totalAllocatedBudget)} / ${MediaAndExportUtils.formatBirr(metrics.totalSpentBudget)} (${String.format(Locale.US, "%.1f", budgetUtilPct)}%)"
        )
        FinMetricLine("ቀሪ በጀት", MediaAndExportUtils.formatBirr(metrics.remainingBudget))

        if (relations.isNotEmpty() || budgetRequests.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DepartmentBudgetFlowSection(
                relations = relations,
                budgetRequests = budgetRequests
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        FinMetricLine("ጠቅላላ ገቢ (${incomeEntries.size} መዛግብት)", MediaAndExportUtils.formatBirr(metrics.totalIncome), ComplianceEmerald)
        incomeByCat.take(5).forEach { (cat, amt) ->
            FinMetricLine("   • $cat", MediaAndExportUtils.formatBirr(amt))
        }
        Spacer(modifier = Modifier.height(4.dp))
        FinMetricLine("ጠቅላላ ወጪ (${expenseEntries.size} መዛግብት)", MediaAndExportUtils.formatBirr(metrics.totalExpense), AlertCrimson)
        expenseByCat.take(5).forEach { (cat, amt) ->
            FinMetricLine("   • $cat", MediaAndExportUtils.formatBirr(amt))
        }
        Spacer(modifier = Modifier.height(4.dp))
        FinMetricLine(
            "ገቢ ከወጪ በላይ / የተጣራ ቀሪ ሒሳብ",
            MediaAndExportUtils.formatBirr(metrics.netFinanceBalance),
            if (metrics.netFinanceBalance >= 0.0) ComplianceEmerald else AlertCrimson
        )
        FinMetricLine(
            "ከዕቅድ ውጭ / ያልተወራረደ / ደረሰኝ ፎቶ",
            "ከዕቅድ ውጭ: ${metrics.unplannedExpenseCount} • ያልተወራረደ: $unsettledExpenses • ፎቶ: $receiptPhotoCount",
            if (metrics.unplannedExpenseCount > 0 || unsettledExpenses > 0) AlertCrimson else ComplianceEmerald
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        // 4.3 Conditional Development / Fasting Bread Profit & Loss Statement (ONLY when forms exist)
        if (showFastingBreadSection) {
            Text(
                text = "4.3 የልማት / የጾም ዳቦ ትርፍና ኪሳራ መግለጫ",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = ComplianceEmerald
            )
            Spacer(modifier = Modifier.height(4.dp))
            FinMetricLine("የተሸጠ ዳቦ ብዛትና ጠቅላላ ገቢ", "${metrics.breadTotalSold} ዳቦ • ${MediaAndExportUtils.formatBirr(metrics.breadNetRevenue)}", ComplianceEmerald)
            FinMetricLine(
                "ያልተከፈለ የነጋዴ ዱቤ (ተሰብሳቢ)",
                MediaAndExportUtils.formatBirr(metrics.breadUnpaidCreditDube),
                if (metrics.breadUnpaidCreditDube > 0.0) AlertCrimson else ComplianceEmerald
            )
            Spacer(modifier = Modifier.height(4.dp))
            BalanceNumericField(
                label = "የልማት/ዳቦ ቀጥታና አስተዳደራዊ ወጪ (ብር)",
                value = balanceSheet.breadAdminCostBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(breadAdminCostBirr = it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("final_report_bread_admin_cost")
            )
            Spacer(modifier = Modifier.height(4.dp))
            FinMetricLine(
                "የተጣራ የልማት/ዳቦ ትርፍ",
                MediaAndExportUtils.formatBirr(breadNetSurplus),
                if (breadNetSurplus >= 0.0) ComplianceEmerald else AlertCrimson
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        }

        // Balance Sheet (ሀብት፣ ዕዳና ካፒታል)
        Text(
            text = "$balanceSheetNumber የንብረት ሚዛን መግለጫ (ሀብት፣ ዕዳና ካፒታል)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AuditSapphire
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text("ሀ. ሀብት", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceNumericField(
                label = "በንግድ ባንክ ያለ",
                value = balanceSheet.commercialBankBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(commercialBankBirr = it)) },
                modifier = Modifier.weight(1f)
            )
            BalanceNumericField(
                label = "በሌላ ባንክ ያለ",
                value = balanceSheet.otherBankBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(otherBankBirr = it)) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceNumericField(
                label = "በእጅ ያለ ገንዘብ",
                value = balanceSheet.cashOnHandBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(cashOnHandBirr = it)) },
                modifier = Modifier.weight(1f)
            )
            BalanceNumericField(
                label = "ኢንቨስትመንት/ቁጠባ",
                value = balanceSheet.investmentSavingsBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(investmentSavingsBirr = it)) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceNumericField(
                label = "ተሰብሳቢ ሒሳብ (ዱቤ)",
                value = balanceSheet.receivablesBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(receivablesBirr = it)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("final_report_receivables_input")
            )
            BalanceNumericField(
                label = "የቋሚ ንብረት ዋጋ",
                value = balanceSheet.fixedAssetBookValueBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(fixedAssetBookValueBirr = it)) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        FinMetricLine(
            "ጠቅላላ ሀብት",
            MediaAndExportUtils.formatBirr(balanceSheet.totalAssets),
            AuditSapphire
        )
        FinMetricLine(
            "ቋሚ ንብረት ቆጠራ (${fixedAssets.size} መዛግብት)",
            "ብዛት: $totalAssetUnits • ርክክብ ፊርማ: $handoverSignedAssets • የማዕከል ርክክብ: $yearEndHandoverAssets"
        )
        FinMetricLine(
            "የክፍላት ንብረት ቆጠራ (${developmentAssets.size} መዛግብት)",
            "ዋጋ: ${MediaAndExportUtils.formatBirr(devAssetsValue)} • የተጎዱ/የጠፉ: $damagedOrMissingDevAssets",
            if (damagedOrMissingDevAssets > 0) AlertCrimson else MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text("ለ. ዕዳና ካፒታል", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BalanceNumericField(
                label = "ተከፋይ ዕዳዎች",
                value = balanceSheet.payablesBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(payablesBirr = it)) },
                modifier = Modifier.weight(1f)
            )
            BalanceNumericField(
                label = "ካለፈው ዓመት የዞረ ካፒታል",
                value = balanceSheet.openingCapitalBirr,
                onValueChange = { onBalanceSheetChange(balanceSheet.copy(openingCapitalBirr = it)) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        FinMetricLine(
            "የተጣራ ካፒታል (የዞረ + የተጣራ ገቢ)",
            MediaAndExportUtils.formatBirr(balanceSheet.netCapital(metrics.netFinanceBalance))
        )
        FinMetricLine(
            "አጠቃላይ ዕዳና ካፒታል",
            MediaAndExportUtils.formatBirr(balanceSheet.totalLiabilitiesAndCapital(metrics.netFinanceBalance)),
            HeritageGold
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        // Financial Findings (including MK Page 53 >=20% Receivable Risk Flag)
        Text(
            text = "$findingsNumber መስተካከል ያለባቸው የፋይናንስ ጉዳዮች",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        val recRiskColor = if (balanceSheet.isReceivableHighRisk) AlertCrimson else ComplianceEmerald
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = recRiskColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, recRiskColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("final_report_receivable_risk_banner")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = recRiskColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ተሰብሳቢ ሒሳብ ከጠቅላላ ሀብት: ${String.format(Locale.US, "%.1f", balanceSheet.receivableToAssetsPct)}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = recRiskColor
                    )
                    Text(
                        text = if (balanceSheet.isReceivableHighRisk) {
                            "ማስጠንቀቂያ (የማኅበረ ቅዱሳን መስፈርት)፡ ተሰብሳቢ ሒሳብ ከጠቅላላ ሀብት 20% እና በላይ በመድረሱ አስቸኳይ የመሰብሰብ እርምጃ ያስፈልጋል።"
                        } else {
                            "ተሰብሳቢ ሒሳብ ከጠቅላላ ሀብት ከ20% በታች በመሆኑ በጤናማ ክትትል ሥር ይገኛል።"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceNumericField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val cleaned = raw.filter { it.isDigit() || it == '.' }
            onValueChange(cleaned)
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
private fun FinMetricLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}

package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BreadDailyReport
import com.example.data.model.BreadMerchantLog
import com.example.data.model.BreadMerchantSheet
import com.example.data.model.SystemSettings
import com.example.data.model.UserRoles
import com.example.ui.components.BreadDailyPriceSheetTab
import com.example.ui.components.BreadSavedDailyReportsTab
import com.example.ui.components.BreadWeeklySummaryFormTab
import com.example.ui.components.VisitorBreadPurposeTab

private enum class BreadSubTab(val label: String) {
    DAILY("ዕለታዊ የዳቦ ሪፖርት"),
    SAVED_DAILY("የተመዘገቡ ዕለታዊ ቅጾች"),
    WEEKLY("ወርሃዊ / ሳምንታዊ ሪፖርት"),
    PURPOSE("የጾም ዳቦ ዓላማዎች")
}

/**
 * Module 4: Official WKU Fasting Bread Forms (የጾም ዳቦ ይፋዊ ቅጾች)
 * Role-scoped views:
 * - Visitor: Purpose showcase & slogan ("ቁርሳችን ለቤተክርስቲያናችን") ONLY.
 * - ስራ አስፈጻሚ: Monthly/Weekly Report (ወርሃዊ / ሳምንታዊ ሪፖርት) ONLY (read-only).
 * - ማዕከል: All 4 tabs (read-only) + Purposes view.
 * - Owner / Admin: All 4 tabs (editable; price tiers & deletes Owner-only) + Purposes (Owner uploads photos).
 */
@Composable
fun FastingBreadScreen(
    settings: SystemSettings,
    userRole: String,
    currentUserName: String,
    canFillAndEdit: Boolean,
    canConfirmHandover: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet>,
    onAddDailyReport: (BreadDailyReport) -> Unit,
    onUpdateDailyReport: (reportId: String, report: BreadDailyReport) -> Unit,
    onDeleteDailyReport: (reportId: String) -> Unit,
    onConfirmHandover: (reportId: String, receiver: String) -> Unit,
    onAddMerchantLog: (BreadMerchantLog) -> Unit,
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit,
    onDeleteMerchantLog: (logId: String) -> Unit,
    onSettleMerchantDube: (logId: String, collected: Double) -> Unit,
    onSaveMerchantSheet: (BreadMerchantSheet, (String) -> Unit) -> Unit,
    onDeleteMerchantSheet: (sheetId: String) -> Unit,
    onUpdateBreadPurposePhoto: (slot: String, base64: String) -> Unit
) {
    // Visitor: Purpose showcase ONLY
    if (userRole == UserRoles.VISITOR) {
        VisitorBreadPurposeTab(
            settings = settings,
            isOwner = false,
            onUpdateBreadPurposePhoto = onUpdateBreadPurposePhoto
        )
        return
    }

    // ስራ አስፈጻሚ: Monthly/Weekly Summary Report ONLY (strictly read-only)
    if (userRole == UserRoles.SIRA_ASFETSAMI) {
        BreadWeeklySummaryFormTab(
            settings = settings,
            canFillAndEdit = false,
            isOwner = false,
            dailyReports = dailyReports,
            merchantLogs = merchantLogs,
            merchantSheets = merchantSheets,
            onAddDailyReport = onAddDailyReport,
            onUpdateDailyReport = onUpdateDailyReport,
            onDeleteDailyReport = onDeleteDailyReport
        )
        return
    }

    // Owner/Admin can edit; Maekel is strictly read-only
    val effectiveCanEdit = canFillAndEdit && (userRole == UserRoles.OWNER || userRole == UserRoles.ADMIN)
    val effectiveCanHandover = canConfirmHandover && (userRole == UserRoles.OWNER || userRole == UserRoles.ADMIN)

    val visibleTabs = remember(userRole) {
        listOf(BreadSubTab.DAILY, BreadSubTab.SAVED_DAILY, BreadSubTab.WEEKLY, BreadSubTab.PURPOSE)
    }
    var activeFormTab by remember(userRole) { mutableIntStateOf(0) }
    var reportToEdit by remember { mutableStateOf<BreadDailyReport?>(null) }
    val safeIndex = activeFormTab.coerceIn(0, visibleTabs.lastIndex)

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = safeIndex,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            visibleTabs.forEachIndexed { idx, tab ->
                val tabLabel = if (tab == BreadSubTab.SAVED_DAILY) {
                    "${tab.label} (${dailyReports.size})"
                } else {
                    tab.label
                }
                Tab(
                    selected = safeIndex == idx,
                    onClick = { activeFormTab = idx },
                    text = { Text(tabLabel, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("bread_level_$idx")
                )
            }
        }

        when (visibleTabs[safeIndex]) {
            BreadSubTab.DAILY -> BreadDailyPriceSheetTab(
                settings = settings,
                currentUserName = currentUserName,
                canFillAndEdit = effectiveCanEdit,
                canConfirmHandover = effectiveCanHandover,
                isOwner = isOwner,
                dailyReports = dailyReports,
                merchantLogs = merchantLogs,
                merchantSheets = merchantSheets,
                onAddDailyReport = onAddDailyReport,
                onUpdateDailyReport = onUpdateDailyReport,
                reportToEdit = reportToEdit,
                onConsumeReportToEdit = { reportToEdit = null },
                onAddMerchantLog = onAddMerchantLog,
                onUpdateMerchantLog = onUpdateMerchantLog,
                onDeleteMerchantLog = onDeleteMerchantLog,
                onSettleMerchantDube = onSettleMerchantDube,
                onSaveMerchantSheet = onSaveMerchantSheet,
                onDeleteMerchantSheet = onDeleteMerchantSheet
            )
            BreadSubTab.SAVED_DAILY -> BreadSavedDailyReportsTab(
                settings = settings,
                canFillAndEdit = effectiveCanEdit,
                canConfirmHandover = effectiveCanHandover,
                isOwner = isOwner,
                dailyReports = dailyReports,
                onEditDailyReport = { report ->
                    reportToEdit = report
                    activeFormTab = visibleTabs.indexOf(BreadSubTab.DAILY)
                },
                onDeleteDailyReport = { id ->
                    if (reportToEdit?.id == id) reportToEdit = null
                    onDeleteDailyReport(id)
                },
                onConfirmHandover = onConfirmHandover
            )
            BreadSubTab.WEEKLY -> BreadWeeklySummaryFormTab(
                settings = settings,
                currentUserName = currentUserName,
                canFillAndEdit = effectiveCanEdit,
                isOwner = isOwner,
                dailyReports = dailyReports,
                merchantLogs = merchantLogs,
                merchantSheets = merchantSheets,
                onAddDailyReport = onAddDailyReport,
                onUpdateDailyReport = onUpdateDailyReport,
                onDeleteDailyReport = onDeleteDailyReport,
                onAddMerchantLog = onAddMerchantLog,
                onUpdateMerchantLog = onUpdateMerchantLog,
                onSaveMerchantSheet = onSaveMerchantSheet
            )
            BreadSubTab.PURPOSE -> VisitorBreadPurposeTab(
                settings = settings,
                isOwner = isOwner,
                onUpdateBreadPurposePhoto = onUpdateBreadPurposePhoto
            )
        }
    }
}

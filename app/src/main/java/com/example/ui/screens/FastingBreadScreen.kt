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
import com.example.ui.components.BreadMerchantDubeSheetTab
import com.example.ui.components.BreadWeeklySummaryFormTab
import com.example.ui.components.VisitorBreadPurposeTab

private enum class BreadSubTab(val label: String) {
    DAILY("ዕለታዊ ቅጽ (ባለ 9–15 ብር)"),
    MERCHANT("የነጋዴ ዱቤ ቅጽ (2 ቀን)"),
    WEEKLY("ሳምንታዊ ሪፖርት ቅጽ"),
    PURPOSE("የጾም ዳቦ ዓላማዎች")
}

/**
 * Module 4: Official WKU Fasting Bread Forms (የጾም ዳቦ ይፋዊ ቅጾች)
 * Role-scoped views:
 * - Visitor: Purpose showcase & slogan ("ቁርሳችን ለቤተክርስቲያናችን") ONLY.
 * - ስራ አስፈጻሚ: Weekly Report (ሳምንታዊ ሪፖርት) ONLY (read-only).
 * - ማዕከል: All 3 forms (read-only) + Purposes view.
 * - Owner / Admin: All 3 forms (editable; price tiers & deletes Owner-only) + Purposes (Owner uploads photos).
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

    // ስራ አስፈጻሚ: Weekly Summary Report ONLY (strictly read-only)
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
        listOf(BreadSubTab.DAILY, BreadSubTab.MERCHANT, BreadSubTab.WEEKLY, BreadSubTab.PURPOSE)
    }
    var activeFormTab by remember(userRole) { mutableIntStateOf(0) }
    val safeIndex = activeFormTab.coerceIn(0, visibleTabs.lastIndex)

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = safeIndex,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            visibleTabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = safeIndex == idx,
                    onClick = { activeFormTab = idx },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("bread_level_$idx")
                )
            }
        }

        when (visibleTabs[safeIndex]) {
            BreadSubTab.DAILY -> BreadDailyPriceSheetTab(
                settings = settings,
                canFillAndEdit = effectiveCanEdit,
                canConfirmHandover = effectiveCanHandover,
                isOwner = isOwner,
                dailyReports = dailyReports,
                onAddDailyReport = onAddDailyReport,
                onUpdateDailyReport = onUpdateDailyReport,
                onDeleteDailyReport = onDeleteDailyReport,
                onConfirmHandover = onConfirmHandover
            )
            BreadSubTab.MERCHANT -> BreadMerchantDubeSheetTab(
                settings = settings,
                currentUserName = currentUserName,
                canFillAndEdit = effectiveCanEdit,
                isOwner = isOwner,
                dailyReports = dailyReports,
                merchantLogs = merchantLogs,
                merchantSheets = merchantSheets,
                onAddMerchantLog = onAddMerchantLog,
                onUpdateMerchantLog = onUpdateMerchantLog,
                onDeleteMerchantLog = onDeleteMerchantLog,
                onSettleMerchantDube = onSettleMerchantDube,
                onSaveMerchantSheet = onSaveMerchantSheet,
                onDeleteMerchantSheet = onDeleteMerchantSheet
            )
            BreadSubTab.WEEKLY -> BreadWeeklySummaryFormTab(
                settings = settings,
                canFillAndEdit = effectiveCanEdit,
                isOwner = isOwner,
                dailyReports = dailyReports,
                merchantLogs = merchantLogs,
                merchantSheets = merchantSheets,
                onAddDailyReport = onAddDailyReport,
                onUpdateDailyReport = onUpdateDailyReport,
                onDeleteDailyReport = onDeleteDailyReport,
                onAddMerchantLog = onAddMerchantLog,
                onUpdateMerchantLog = onUpdateMerchantLog
            )
            BreadSubTab.PURPOSE -> VisitorBreadPurposeTab(
                settings = settings,
                isOwner = isOwner,
                onUpdateBreadPurposePhoto = onUpdateBreadPurposePhoto
            )
        }
    }
}

package com.example.ui.components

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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.FiscalYearArchive
import com.example.data.model.FreshStartResetOptions
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.HeritageGold
import com.example.ui.theme.HeritageGoldDark
import com.example.ui.theme.LightPrimaryGreen
import com.example.utils.MediaAndExportUtils
import com.example.utils.OrganizedArchiveBundle
import com.example.utils.OrganizedArchiveCategory
import com.example.utils.OrganizedArchiveUtils
import com.example.utils.PasswordSecurityUtils

/**
 * Owner-Only Fresh Default Start (Non-Destructive) + Organized Record Archive Vault & File Exporter.
 * Rendered inside ቅንብር (OwnerSettingsPanel).
 */
@Composable
fun OwnerFreshStartAndArchiveSection(
    currentOwner: UserProfile,
    settings: SystemSettings,
    isBusy: Boolean,
    fiscalYearArchives: List<FiscalYearArchive>,
    onBuildLiveBundle: () -> OrganizedArchiveBundle,
    onSaveArchiveSnapshotOnly: (title: String, notes: String, onSaved: () -> Unit) -> Unit,
    onPerformFreshStart: (options: FreshStartResetOptions, onCompleted: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    var showFreshStartDialog by remember { mutableStateOf(false) }
    var showSnapshotDialog by remember { mutableStateOf(false) }
    var inspectingBundle by remember { mutableStateOf<OrganizedArchiveBundle?>(null) }
    var exportFeedback by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Non-Destructive Fresh Default Start Card
        PortalCard(accentColor = LightPrimaryGreen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = LightPrimaryGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = LightPrimaryGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "አዲስ ጅማሬ ከመነሻው (መረጃ ሳይጠፋ)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LightPrimaryGreen
                    )
                    Text(
                        text = "ሁሉም መዛግብት በተደራጀ ማኅደር ተቀምጠው መተግበሪያው ለአዲስ ዓመት ከመነሻው ይጀምራል።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = LightPrimaryGreen.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, LightPrimaryGreen.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Text(
                        text = "✓ ምንም መረጃ አይጠፋም — ሁሉም 16+ ምድቦች በቋሚነት በማኅደር ይቀመጣሉ።",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LightPrimaryGreen
                    )
                    Text(
                        text = "• ተጠቃሚዎች፣ ሚናዎች፣ ደንቦች (1-29)፣ አርማ እና ራዕይ/ተልዕኮ ሳይነኩ ይቀጥላሉ።",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• 10ሩ ክፍላትና ጽሕፈት ቤት፣ 31 ስትራቴጂክ ዕቅድ እና የሥራ ቅጾች ለአዲስ ዓመት ንጹሕ ሆነው ይጀምራሉ።",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• በ3 ደረጃ ደህንነቱ በተጠበቀ የባለቤት ማረጋገጫ (ኢሜይል፣ ይለፍ ቃል እና የመጨረሻ ቃል) ይፈጸማል።",
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCrimson
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { showFreshStartDialog = true },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_fresh_default_start_btn")
            ) {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("ከመነሻው አዲስ ጅማሬ ጀምር (${settings.fiscalYear} → አዲስ)")
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showSnapshotDialog = true },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("save_archive_snapshot_btn")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ዳግም ሳያስጀምሩ የአሁኑን መረጃ በማኅደር አስቀምጥ")
            }
        }

        // 2. Organized Record Data Vault & Multi-Format Export Card
        PortalCard(accentColor = HeritageGold) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Storage,
                    contentDescription = null,
                    tint = HeritageGold,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የተደራጀ የመረጃ ማኅደር እና ፋይል ማውጫ (${fiscalYearArchives.size + 1})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    Text(
                        text = "ሁሉም ንቁ እና የተቀመጡ መዛግብት በምድብ ተደራጅተው ይታያሉ፤ በExcel፣ PDF፣ Word እና JSON ይወጣሉ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (exportFeedback.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = exportFeedback,
                    style = MaterialTheme.typography.labelMedium,
                    color = LightPrimaryGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // A. Current Live Active Workspace Entry
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, LightPrimaryGreen.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "አሁን ያለው ንቁ ዳታ — ${settings.fiscalYear}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ሁሉም 16+ ክፍሎችና ቅጾች በተደራጀ መልኩ ዝግጁ ናቸው",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = LightPrimaryGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ንቁ (Live)",
                                style = MaterialTheme.typography.labelSmall,
                                color = LightPrimaryGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { inspectingBundle = onBuildLiveBundle() },
                            colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.25f)
                        ) {
                            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("በተደራጀ ክፈት", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                val bundle = onBuildLiveBundle()
                                val res = OrganizedArchiveUtils.exportBundleAsMultiSheetExcel(context, bundle)
                                exportFeedback = if (res.isSuccess) "የ${bundle.fiscalYear} የተደራጀ Excel ፋይል ተዘጋጅቷል።"
                                else "Excel ማውጣት አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Excel", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                val bundle = onBuildLiveBundle()
                                val res = OrganizedArchiveUtils.exportBundleAsPdf(context, bundle, settings)
                                exportFeedback = if (res.isSuccess) "የ${bundle.fiscalYear} የተደራጀ PDF ፋይል ተዘጋጅቷል።"
                                else "PDF ማውጣት አልተቻለም።"
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("PDF", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // B. Saved Immutable Fiscal Year Archives
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "የተቀመጡ የቀድሞ ዓመታት / የማኅደር ቅጂዎች (${fiscalYearArchives.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (fiscalYearArchives.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "ገና የተቀመጠ የቀድሞ ዓመት ማኅደር የለም። 'ከመነሻው አዲስ ጅማሬ' ወይም 'በማኅደር አስቀምጥ' ሲጫኑ እዚህ በተደራጀ ሁኔታ ይቀመጣሉ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fiscalYearArchives.forEach { arch ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = arch.archiveTitle.ifBlank { "${arch.fiscalYear} መዝገብ ማኅደር" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${arch.fiscalYear} • ቀን፡ ${arch.archivedDateLabel} • ${arch.totalRecordsCount} መዛግብት",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = HeritageGold.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = arch.fiscalYear,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HeritageGoldDark,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "ገቢ፡ ${MediaAndExportUtils.formatBirr(arch.totalIncomeBirr)} • ወጪ፡ ${MediaAndExportUtils.formatBirr(arch.totalExpenseBirr)} • ዳቦ ገቢ፡ ${MediaAndExportUtils.formatBirr(arch.breadRevenueBirr)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (arch.notes.isNotBlank()) {
                                    Text(
                                        text = "ማስታወሻ፡ ${arch.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = { inspectingBundle = OrganizedArchiveUtils.parseStoredArchive(arch) },
                                        colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1.25f)
                                    ) {
                                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ክፈት", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val parsed = OrganizedArchiveUtils.parseStoredArchive(arch)
                                            val res = OrganizedArchiveUtils.exportBundleAsMultiSheetExcel(context, parsed)
                                            exportFeedback = if (res.isSuccess) "የ${parsed.fiscalYear} Excel ማኅደር ተዘጋጅቷል።"
                                            else "Excel ማውጣት አልተቻለም።"
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Excel", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val parsed = OrganizedArchiveUtils.parseStoredArchive(arch)
                                            val res = OrganizedArchiveUtils.exportBundleAsPdf(context, parsed, settings)
                                            exportFeedback = if (res.isSuccess) "የ${parsed.fiscalYear} PDF ማኅደር ተዘጋጅቷል።"
                                            else "PDF ማውጣት አልተቻለም።"
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(0.9f)
                                    ) {
                                        Text("PDF", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val parsed = OrganizedArchiveUtils.parseStoredArchive(arch)
                                            val res = OrganizedArchiveUtils.exportBundleAsDocx(context, parsed, settings)
                                            exportFeedback = if (res.isSuccess) "የ${parsed.fiscalYear} Word ማኅደር ተዘጋጅቷል።"
                                            else "Word ማውጣት አልተቻለም።"
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(0.95f)
                                    ) {
                                        Text("Word", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog 1: Non-Destructive Fresh Default Start (3-step Owner-secured confirmation matching Ownership Transfer)
    if (showFreshStartDialog) {
        OwnerFreshStartDialog(
            currentOwner = currentOwner,
            currentFiscalYear = settings.fiscalYear,
            liveBundlePreview = remember(showFreshStartDialog) { onBuildLiveBundle() },
            isBusy = isBusy,
            onDismiss = { if (!isBusy) showFreshStartDialog = false },
            onConfirmFreshStart = { options ->
                onPerformFreshStart(options) {
                    showFreshStartDialog = false
                }
            }
        )
    }

    // Dialog 2: Save Archive Snapshot Only (without resetting workspace)
    if (showSnapshotDialog) {
        var snapTitle by remember { mutableStateOf("${settings.fiscalYear} — የመረጃ ማኅደር (${OrganizedArchiveUtils.currentDateTimeLabel().take(10)})") }
        var snapNotes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) showSnapshotDialog = false },
            icon = { Icon(Icons.Filled.Save, contentDescription = null, tint = LightPrimaryGreen) },
            title = { Text("የአሁኑን መረጃ በማኅደር አስቀምጥ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "አሁን ያሉት ሁሉም መዛግብት ሳይነኩ የተደራጀ ቅጂ በማኅደር ውስጥ ይቀመጣል።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = snapTitle,
                        onValueChange = { snapTitle = it },
                        label = { Text("የማኅደር ስም *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = snapNotes,
                        onValueChange = { snapNotes = it },
                        label = { Text("ማስታወሻ (አማራጭ)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveArchiveSnapshotOnly(snapTitle.trim(), snapNotes.trim()) {
                            showSnapshotDialog = false
                        }
                    },
                    enabled = !isBusy && snapTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("በማኅደር አስቀምጥ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSnapshotDialog = false }, enabled = !isBusy) { Text("ይቅር") }
            }
        )
    }

    // Dialog 3: Full-Screen Organized Record Data Explorer & Multi-Format Exporter
    inspectingBundle?.let { bundle ->
        OrganizedArchiveExplorerDialog(
            bundle = bundle,
            settings = settings,
            onDismiss = { inspectingBundle = null }
        )
    }
}

@Composable
private fun OwnerFreshStartDialog(
    currentOwner: UserProfile,
    currentFiscalYear: String,
    liveBundlePreview: OrganizedArchiveBundle,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmFreshStart: (FreshStartResetOptions) -> Unit
) {
    var step by remember { mutableIntStateOf(1) }
    var archiveTitle by remember { mutableStateOf("$currentFiscalYear — ሙሉ መዝገብ ማኅደር") }
    var nextFiscalYear by remember { mutableStateOf(OrganizedArchiveUtils.suggestNextFiscalYear(currentFiscalYear)) }
    var notes by remember { mutableStateOf("") }
    var resetAssets by remember { mutableStateOf(false) }
    var resetTeamRoster by remember { mutableStateOf(false) }
    var resetBroadcastsAndTeachings by remember { mutableStateOf(false) }
    var resetCustomForms by remember { mutableStateOf(false) }

    // Step 2 Owner security verification state (mirrors SecuredOwnershipTransferDialog)
    var confirmOwnerEmail by remember { mutableStateOf("") }
    var confirmNextYearInput by remember { mutableStateOf("") }
    var ownerPasswordInput by remember { mutableStateOf("") }
    var verificationError by remember { mutableStateOf<String?>(null) }

    // Step 3 Final confirmation state
    var acknowledged by remember { mutableStateOf(false) }
    var phrase by remember { mutableStateOf("") }

    val hasPortalPassword = currentOwner.portalPasswordHash.isNotBlank()
    val isPhraseValid = phrase.trim().equals("NEW START", ignoreCase = true) ||
        phrase.trim() == "አዲስ ጅማሬ"
    val accentColor = if (step >= 2) AlertCrimson else LightPrimaryGreen

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = accentColor) },
        title = {
            Column {
                Text(
                    text = "ከመነሻው አዲስ ጅማሬ (ደረጃ $step / 3)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { step / 3f },
                    color = accentColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (step) {
                    1 -> {
                        Text(
                            text = "ደረጃ 1፡ የቀድሞ መረጃ ማኅደር ስም እና አዲሱን የበጀት ዓመት ይወስኑ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = archiveTitle,
                            onValueChange = { archiveTitle = it },
                            label = { Text("የሚቀመጠው ማኅደር ስም *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = nextFiscalYear,
                            onValueChange = { nextFiscalYear = it },
                            label = { Text("አዲሱ የበጀት ዓመት (ለምሳሌ 2020 ዓ.ም) *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("የዓመቱ መዝጊያ ማስታወሻ (አማራጭ)") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider()
                        Text(
                            text = "ተጨማሪ የዳግም ማስጀመሪያ ምርጫዎች (ሁሉም በማኅደር ከተቀመጡ በኋላ)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FreshStartOptionCheckbox(
                            checked = resetAssets,
                            onCheckedChange = { resetAssets = it },
                            title = "ቋሚ እና የክፍላት ንብረቶችን ከአዲሱ ገጽ አጽዳ",
                            subtitle = "ካልተመረጠ የቀድሞ ንብረቶች ባሉበት ይቀጥላሉ (ሁልጊዜ በማኅደር ይቀመጣሉ)"
                        )
                        FreshStartOptionCheckbox(
                            checked = resetTeamRoster,
                            onCheckedChange = { resetTeamRoster = it },
                            title = "የኦዲት ቡድን ዝርዝርን ወደ መነሻው መልስ",
                            subtitle = "ካልተመረጠ የቡድን ዝርዝር እንዳለ ይቀጥላል"
                        )
                        FreshStartOptionCheckbox(
                            checked = resetBroadcastsAndTeachings,
                            onCheckedChange = { resetBroadcastsAndTeachings = it },
                            title = "ማስታወቂያዎችን እና መንፈሳዊ ትምህርቶችን ከአዲሱ ገጽ አጽዳ",
                            subtitle = "ካልተመረጠ ለጎብኚዎችና አባላት እንደታዩ ይቀጥላሉ"
                        )
                        FreshStartOptionCheckbox(
                            checked = resetCustomForms,
                            onCheckedChange = { resetCustomForms = it },
                            title = "ብጁ ቅጾችን እና ምላሾቻቸውን አጽዳ",
                            subtitle = "ካልተመረጠ የተፈጠሩ ቅጾች እንደነበሩ ይቀጥላሉ"
                        )
                    }

                    2 -> {
                        Text(
                            text = "ደረጃ 2፡ የባለቤት ማንነት እና የደህንነት ማረጋገጫ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = AlertCrimson
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "ባለቤት፡ ${currentOwner.displayName.ifBlank { currentOwner.email }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "የሚቀመጥ ማኅደር፡ $archiveTitle ($currentFiscalYear → $nextFiscalYear)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        OutlinedTextField(
                            value = confirmOwnerEmail,
                            onValueChange = {
                                confirmOwnerEmail = it
                                verificationError = null
                            },
                            label = { Text("የእርስዎን (የአሁኑ ባለቤት) ኢሜይል ያስገቡ *") },
                            placeholder = { Text(currentOwner.email) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmNextYearInput,
                            onValueChange = {
                                confirmNextYearInput = it
                                verificationError = null
                            },
                            label = { Text("አዲሱን የበጀት ዓመት በትክክል ይጻፉ ($nextFiscalYear) *") },
                            placeholder = { Text(nextFiscalYear) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (hasPortalPassword) {
                            OutlinedTextField(
                                value = ownerPasswordInput,
                                onValueChange = {
                                    ownerPasswordInput = it
                                    verificationError = null
                                },
                                label = { Text("የፖርታል ይለፍ ቃልዎን ያረጋግጡ *") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        verificationError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCrimson
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = "ደረጃ 3፡ የመጨረሻ የአዲስ ጅማሬ ማረጋገጫ (መረጃ ሳይጠፋ)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AlertCrimson
                        )
                        Surface(
                            color = AlertCrimson.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Text("ባለቤት፡ ${currentOwner.displayName} (${currentOwner.email})", style = MaterialTheme.typography.bodySmall)
                                Text("የሚቀመጥ ማኅደር፡ $archiveTitle", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                Text("የሚቀመጡ መዛግብት ብዛት፡ ${liveBundlePreview.totalRecordsCount} መዛግብት (${liveBundlePreview.categories.size} የተደራጁ ምድቦች)", style = MaterialTheme.typography.bodySmall)
                                Text("አዲስ የበጀት ዓመት፡ $currentFiscalYear → $nextFiscalYear", style = MaterialTheme.typography.bodySmall, color = AlertCrimson, fontWeight = FontWeight.SemiBold)
                                Text("ተጠቃሚዎች፣ ሚናዎች፣ ደንቦች (1-29) እና የቀድሞ ማኅደሮች ፈጽሞ አይነኩም።", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { acknowledged = !acknowledged }
                        ) {
                            Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                            Text(
                                text = "ሁሉም የአሁኑ መዛግብት በቋሚ ማኅደር ውስጥ እንደሚቀመጡ እና ንቁው የሥራ ገጽ ለ$nextFiscalYear ከመነሻው እንደሚጀምር ተረድቻለሁ።",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        OutlinedTextField(
                            value = phrase,
                            onValueChange = { phrase = it },
                            label = { Text("ለማረጋገጥ NEW START ወይም አዲስ ጅማሬ ይጻፉ") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (step) {
                1 -> Button(
                    onClick = { step = 2 },
                    enabled = archiveTitle.isNotBlank() && nextFiscalYear.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen)
                ) { Text("ቀጣይ") }

                2 -> Button(
                    onClick = {
                        val ownerOk = confirmOwnerEmail.trim().equals(currentOwner.email.trim(), ignoreCase = true)
                        val yearOk = confirmNextYearInput.trim().equals(nextFiscalYear.trim(), ignoreCase = true)
                        val pwOk = !hasPortalPassword || PasswordSecurityUtils.verifyPassword(
                            ownerPasswordInput,
                            currentOwner.portalPasswordHash
                        )
                        when {
                            !ownerOk -> verificationError = "የአሁኑ ባለቤት ኢሜይል በትክክል አልተመሳሰለም።"
                            !yearOk -> verificationError = "አዲሱ የበጀት ዓመት በትክክል አልተመሳሰለም ($nextFiscalYear)።"
                            !pwOk -> verificationError = "የፖርታል ይለፍ ቃልዎ ትክክል አይደለም።"
                            else -> {
                                verificationError = null
                                step = 3
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("አረጋግጥና ቀጥል") }

                else -> Button(
                    onClick = {
                        onConfirmFreshStart(
                            FreshStartResetOptions(
                                archiveTitle = archiveTitle.trim(),
                                nextFiscalYear = nextFiscalYear.trim(),
                                notes = notes.trim(),
                                resetAssets = resetAssets,
                                resetTeamRoster = resetTeamRoster,
                                resetBroadcastsAndTeachings = resetBroadcastsAndTeachings,
                                resetCustomForms = resetCustomForms
                            )
                        )
                    },
                    enabled = !isBusy && acknowledged && isPhraseValid,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("ማኅደር አስቀምጥና ጀምር")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (step > 1 && !isBusy) {
                    TextButton(onClick = { step -= 1 }) { Text("ተመለስ") }
                }
                TextButton(onClick = onDismiss, enabled = !isBusy) { Text("ይቅር") }
            }
        }
    )
}

@Composable
private fun FreshStartOptionCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(modifier = Modifier.padding(top = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Full-Screen Organized Data Browser & Multi-Format File Exporter for any saved archive or live data.
 */
@Composable
fun OrganizedArchiveExplorerDialog(
    bundle: OrganizedArchiveBundle,
    settings: SystemSettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryKey by remember { mutableStateOf("all") }
    var expandedCategories by remember { mutableStateOf(setOf<String>()) }
    var statusMsg by remember { mutableStateOf("") }

    val filteredCategories = remember(bundle, searchQuery, selectedCategoryKey) {
        val q = searchQuery.trim().lowercase()
        bundle.categories
            .filter { selectedCategoryKey == "all" || it.key == selectedCategoryKey }
            .map { cat ->
                if (q.isBlank()) {
                    cat
                } else {
                    cat.copy(
                        rows = cat.rows.filter { row ->
                            row.title.lowercase().contains(q) ||
                                row.subtitle.lowercase().contains(q) ||
                                row.columns.any { it.lowercase().contains(q) }
                        }
                    )
                }
            }
            .filter { q.isBlank() || it.rows.isNotEmpty() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Surface(
                    color = LightPrimaryGreen,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bundle.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${bundle.fiscalYear} • ${bundle.totalRecordsCount} መዛግብት • ${bundle.archivedDateLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "ዝጋ", tint = Color.White)
                        }
                    }
                }

                // Multi-Format Full Archive Export Strip
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "ሙሉውን የተደራጀ ማኅደር በፋይል አውጣ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val res = OrganizedArchiveUtils.exportBundleAsMultiSheetExcel(context, bundle)
                                    statusMsg = if (res.isSuccess) "ባለብዙ-ገጽ Excel (.xlsx) ፋይል ተዘጋጅቷል።"
                                    else "Excel ማውጣት አልተቻለም።"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Excel", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = OrganizedArchiveUtils.exportBundleAsPdf(context, bundle, settings)
                                    statusMsg = if (res.isSuccess) "የተደራጀ PDF ፋይል ተዘጋጅቷል።"
                                    else "PDF ማውጣት አልተቻለም።"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("PDF", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = OrganizedArchiveUtils.exportBundleAsDocx(context, bundle, settings)
                                    statusMsg = if (res.isSuccess) "የተደራጀ Word (.docx) ፋይል ተዘጋጅቷል።"
                                    else "Word ማውጣት አልተቻለም።"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Word", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = OrganizedArchiveUtils.exportBundleAsJson(context, bundle)
                                    statusMsg = if (res.isSuccess) "ሙሉ JSON መጠባበቂያ ፋይል ተዘጋጅቷል።"
                                    else "JSON ማውጣት አልተቻለም።"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("JSON", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (statusMsg.isNotBlank()) {
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = LightPrimaryGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Search Bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("በሁሉም ምድቦች ውስጥ ይፈልጉ...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Category Filter Chips
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = selectedCategoryKey == "all",
                                onClick = { selectedCategoryKey = "all" },
                                label = { Text("ሁሉም (${bundle.totalRecordsCount})") }
                            )
                            bundle.categories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategoryKey == cat.key,
                                    onClick = {
                                        selectedCategoryKey = cat.key
                                        expandedCategories = expandedCategories + cat.key
                                    },
                                    label = { Text("${cat.titleAmharic} (${cat.count})") }
                                )
                            }
                        }
                    }
                }

                // Organized Category Accordion List
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (filteredCategories.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Search,
                                title = "የሚዛመድ መረጃ አልተገኘም",
                                message = "ከፍለጋዎ ጋር የሚዛመድ መረጃ በዚህ ማኅደር ውስጥ የለም።"
                            )
                        }
                    } else {
                        items(filteredCategories, key = { it.key }) { cat ->
                            val isExpanded = selectedCategoryKey != "all" ||
                                searchQuery.isNotBlank() ||
                                cat.key in expandedCategories
                            OrganizedCategoryCard(
                                category = cat,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedCategories = if (cat.key in expandedCategories) {
                                        expandedCategories - cat.key
                                    } else {
                                        expandedCategories + cat.key
                                    }
                                },
                                onExportExcel = {
                                    val res = OrganizedArchiveUtils.exportSingleCategoryAsExcel(context, bundle, cat)
                                    statusMsg = if (res.isSuccess) "${cat.titleAmharic} በExcel ወጥቷል።" else "Excel ማውጣት አልተቻለም።"
                                },
                                onExportPdf = {
                                    val res = OrganizedArchiveUtils.exportBundleAsPdf(context, bundle, settings, cat)
                                    statusMsg = if (res.isSuccess) "${cat.titleAmharic} በPDF ወጥቷል።" else "PDF ማውጣት አልተቻለም።"
                                },
                                onExportWord = {
                                    val res = OrganizedArchiveUtils.exportBundleAsDocx(context, bundle, settings, cat)
                                    statusMsg = if (res.isSuccess) "${cat.titleAmharic} በWord ወጥቷል።" else "Word ማውጣት አልተቻለም።"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizedCategoryCard(
    category: OrganizedArchiveCategory,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onExportExcel: () -> Unit,
    onExportPdf: () -> Unit,
    onExportWord: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() }
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.titleAmharic,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${category.count} መዛግብት",
                        style = MaterialTheme.typography.labelSmall,
                        color = LightPrimaryGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }

            if (isExpanded) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onExportExcel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Excel", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = onExportPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("PDF", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = onExportWord,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Word", style = MaterialTheme.typography.labelSmall) }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(6.dp))

                if (category.rows.isEmpty()) {
                    Text(
                        text = "በዚህ ምድብ ውስጥ የተመዘገበ መረጃ የለም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        category.rows.forEachIndexed { idx, row ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${row.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (row.subtitle.isNotBlank()) {
                                        Text(
                                            text = row.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val detailPairs = category.headers.zip(row.columns)
                                        .filter { (_, v) -> v.isNotBlank() && v != "—" }
                                        .take(8)
                                    if (detailPairs.isNotEmpty()) {
                                        Text(
                                            text = detailPairs.joinToString(" • ") { (k, v) -> "$k: $v" },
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
    }
}

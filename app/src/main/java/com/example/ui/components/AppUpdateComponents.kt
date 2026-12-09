package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.AppUpdateManager
import com.example.utils.AppUpdateUiState
import java.io.File
import java.util.Locale

/**
 * Lightweight post-startup & foreground update coordinator:
 * - Waits briefly after initial screen render so Frame 1 SurfaceSyncGroup stays smooth.
 * - Automatically checks GitHub Releases on launch and whenever the app returns to the foreground.
 * - Prompts the user with a clean Material 3 dialog offering 1-tap download & in-place install
 *   when a newer versionCode is published.
 */
@Composable
fun AutoAppUpdatePromptHost(settings: SystemSettings = SystemSettings()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by AppUpdateManager.uiState.collectAsStateWithLifecycle()
    val dismissedDialogCode by AppUpdateManager.dialogDismissedForCode.collectAsStateWithLifecycle()

    LaunchedEffect(
        settings.githubUpdateRepo,
        settings.latestApkDownloadUrl,
        settings.latestAppVersionCode
    ) {
        kotlinx.coroutines.delay(1_600L)
        AppUpdateManager.checkForUpdatesIfDue(context, settings)
    }

    DisposableEffect(
        lifecycleOwner,
        context,
        settings.githubUpdateRepo,
        settings.latestApkDownloadUrl,
        settings.latestAppVersionCode
    ) {
        var skippedInitialAttach = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (!skippedInitialAttach) {
                    skippedInitialAttach = true
                    return@LifecycleEventObserver
                }
                AppUpdateManager.resumeIfPermissionGranted(context)
                AppUpdateManager.checkForUpdatesIfDue(context, settings)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val state = uiState) {
        is AppUpdateUiState.UpdateAvailable -> {
            if (dismissedDialogCode != state.info.versionCode) {
                AlertDialog(
                    onDismissRequest = { AppUpdateManager.dismissDialogFor(state.info.versionCode) },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = AuditSapphire
                        )
                    },
                    title = {
                        Text(
                            text = "አዲስ ማዘመኛ ዝግጁ ነው (v${state.info.versionName})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "አሁን ያለው ስሪት፡ v${AppUpdateManager.installedVersionName()} (build ${AppUpdateManager.installedVersionCode()}) → አዲስ ስሪት፡ v${state.info.versionName} (build ${state.info.versionCode})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val sizeLabel = formatBytesLabel(state.info.apkSizeBytes)
                            if (sizeLabel.isNotBlank()) {
                                Text(
                                    text = "የፋይል መጠን፡ $sizeLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuditSapphire
                                )
                            }
                            if (state.info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = state.info.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { AppUpdateManager.startDownloadAndInstall(context, state.info) },
                            modifier = Modifier.testTag("auto_update_dialog_install_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("አዘምን / Update")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { AppUpdateManager.dismissDialogFor(state.info.versionCode) },
                            modifier = Modifier.testTag("auto_update_dialog_later_button")
                        ) {
                            Text("በኋላ / Later")
                        }
                    }
                )
            }
        }

        is AppUpdateUiState.PermissionRequired -> {
            AlertDialog(
                onDismissRequest = { AppUpdateManager.resetState() },
                icon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = HeritageGold) },
                title = { Text("ማዘመኛ ለመጫን ፍቃድ ያስፈልጋል") },
                text = {
                    Text(
                        text = "\"Allow from this source\" ፍቃድ አንድ ጊዜ ከከፈቱ በኋላ ሲመለሱ ማዘመኛው በራስ-ሰር ይወርዳል እና ይጫናል።",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    Button(onClick = { AppUpdateManager.openUnknownSourcesSettings(context) }) {
                        Text("ፍቃድ ክፈት")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { AppUpdateManager.resetState() }) {
                        Text("ዝጋ")
                    }
                }
            )
        }

        is AppUpdateUiState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = { AppUpdateManager.resetState() },
                icon = { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ComplianceEmerald) },
                title = { Text("v${state.info.versionName} ለመጫን ዝግጁ ነው") },
                text = {
                    Text(
                        text = "አዲሱን የመተግበሪያ ስሪት ሳይሰረዝ ለማዘመን ከታች \"ጫን / Install\" የሚለውን ይጫኑ።",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { AppUpdateManager.launchApkInstaller(context, File(state.apkPath)) },
                        colors = ButtonDefaults.buttonColors(containerColor = ComplianceEmerald)
                    ) {
                        Text("ጫን / Install")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { AppUpdateManager.resetState() }) {
                        Text("ዝጋ")
                    }
                }
            )
        }

        else -> Unit
    }
}

@Composable
fun AppUpdateStatusBanner(settings: SystemSettings) {
    val context = LocalContext.current
    val uiState by AppUpdateManager.uiState.collectAsStateWithLifecycle()
    val dismissedCode by AppUpdateManager.bannerDismissedForCode.collectAsStateWithLifecycle()

    when (val state = uiState) {
        is AppUpdateUiState.UpdateAvailable -> {
            if (dismissedCode == state.info.versionCode) return
            Surface(
                color = AuditSapphire.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("app_update_banner")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = AuditSapphire
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "አዲስ የመተግበሪያ ማዘመኛ ዝግጁ ነው (v${state.info.versionName})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = AuditSapphire
                            )
                            val sizeLabel = formatBytesLabel(state.info.apkSizeBytes)
                            val subtitle = listOfNotNull(
                                state.info.releaseNotes.takeIf { it.isNotBlank() },
                                sizeLabel.takeIf { it.isNotBlank() }?.let { "መጠን፡ $it" }
                            ).joinToString(" • ")
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { AppUpdateManager.startDownloadAndInstall(context, state.info) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("app_update_now_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("አዘምን (ሳይሰረዝ)")
                        }
                        OutlinedButton(
                            onClick = { AppUpdateManager.dismissBannerFor(state.info.versionCode) },
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text("በኋላ")
                        }
                    }
                }
            }
        }

        is AppUpdateUiState.PermissionRequired -> {
            Surface(
                color = HeritageGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, HeritageGold.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "ማዘመኛ ለመጫን ፍቃድ ያስፈልጋል",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HeritageGold
                    )
                    Text(
                        text = "\"Allow from this source\" ፍቃድ አንድ ጊዜ ከከፈቱ መተግበሪያው በቀጥታ ይዘምናል።",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { AppUpdateManager.openUnknownSourcesSettings(context) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ፍቃድ ክፈት")
                        }
                        OutlinedButton(onClick = { AppUpdateManager.resetState() }) {
                            Text("ዝጋ")
                        }
                    }
                }
            }
        }

        is AppUpdateUiState.Downloading -> {
            Surface(
                color = AuditSapphire.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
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
                        Text(
                            text = "WKU Audit v${state.info.versionName} በመውረድ ላይ...",
                            style = MaterialTheme.typography.labelLarge,
                            color = AuditSapphire
                        )
                        Text(
                            text = if (state.totalBytes > 0L) "${state.progressPercent}%" else formatBytesLabel(state.downloadedBytes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (state.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        is AppUpdateUiState.ReadyToInstall -> {
            Surface(
                color = ComplianceEmerald.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ComplianceEmerald)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "v${state.info.versionName} ወርዷል — ለማዘመን ዝግጁ ነው",
                            style = MaterialTheme.typography.labelLarge,
                            color = ComplianceEmerald
                        )
                    }
                    Button(
                        onClick = { AppUpdateManager.launchApkInstaller(context, File(state.apkPath)) }
                    ) {
                        Text("ጫን")
                    }
                }
            }
        }

        is AppUpdateUiState.SignatureMismatchWarning -> {
            Surface(
                color = AlertCrimson.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "የመተግበሪያው የደህንነት ቁልፍ ልዩነት ተገኝቷል",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AlertCrimson
                    )
                    Text(
                        text = "የተጫነው መተግበሪያ በሌላ ቁልፍ ስለተፈረመ (${state.installedSha1.take(11)} ≠ ${state.downloadedSha1.take(11)}) አዲሱን ቁልፍ ለመቀበል አሁን ያለውን አንድ ጊዜ ማጥፋት ሊያስፈልግ ይችላል። ከዚያ በኋላ ሁሉም ማዘመኛ በቀጥታ ይጫናል።",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { AppUpdateManager.launchApkInstaller(context, File(state.apkPath)) },
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ጫን / ሞክር")
                        }
                        OutlinedButton(onClick = { AppUpdateManager.resetState() }) {
                            Text("ዝጋ")
                        }
                    }
                }
            }
        }

        AppUpdateUiState.Idle,
        AppUpdateUiState.Checking,
        is AppUpdateUiState.UpToDate,
        is AppUpdateUiState.Error -> Unit
    }
}

@Composable
fun AppVersionAndUpdateCard(settings: SystemSettings) {
    val context = LocalContext.current
    val uiState by AppUpdateManager.uiState.collectAsStateWithLifecycle()
    val installedVersionName = remember { AppUpdateManager.installedVersionName() }

    PortalCard(accentColor = AuditSapphire) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = "የመተግበሪያ ማዘመኛ",
                tint = AuditSapphire,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "የመተግበሪያ ማዘመኛ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Text(
                    text = "አሁን ያለው ስሪት፡ v$installedVersionName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (uiState) {
                is AppUpdateUiState.UpdateAvailable,
                is AppUpdateUiState.ReadyToInstall -> StatusPill(
                    text = "አዲስ ስሪት አለ",
                    containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                    contentColor = ComplianceEmerald
                )
                is AppUpdateUiState.Downloading -> StatusPill(
                    text = "በመውረድ ላይ",
                    containerColor = AuditSapphire.copy(alpha = 0.16f),
                    contentColor = AuditSapphire
                )
                is AppUpdateUiState.Checking -> StatusPill(
                    text = "በመፈተሽ ላይ",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> StatusPill(
                    text = "ወቅታዊ",
                    containerColor = ComplianceEmerald.copy(alpha = 0.12f),
                    contentColor = ComplianceEmerald
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (val state = uiState) {
            is AppUpdateUiState.UpToDate -> {
                Text(
                    text = "መተግበሪያው ወቅታዊ ነው (v${state.versionName} • ${state.checkedAt})",
                    style = MaterialTheme.typography.bodySmall,
                    color = ComplianceEmerald,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            is AppUpdateUiState.UpdateAvailable -> {
                Text(
                    text = "አዲስ ማዘመኛ ዝግጁ ነው፡ v${state.info.versionName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuditSapphire,
                    fontWeight = FontWeight.SemiBold
                )
                if (state.info.releaseNotes.isNotBlank()) {
                    Text(
                        text = state.info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { AppUpdateManager.startDownloadAndInstall(context, state.info) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_install_update_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("v${state.info.versionName} አዘምን (ሳይሰረዝ)")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            is AppUpdateUiState.Downloading -> {
                LinearProgressIndicator(
                    progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "በመውረድ ላይ... ${state.progressPercent}% (${formatBytesLabel(state.downloadedBytes)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = AuditSapphire
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            is AppUpdateUiState.PermissionRequired -> {
                Button(
                    onClick = { AppUpdateManager.openUnknownSourcesSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("ማዘመኛ መጫኛ ፍቃድ ክፈት")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            is AppUpdateUiState.ReadyToInstall -> {
                Button(
                    onClick = { AppUpdateManager.launchApkInstaller(context, File(state.apkPath)) },
                    colors = ButtonDefaults.buttonColors(containerColor = ComplianceEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("አዲሱን ስሪት ጫን (ሳይሰረዝ)")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            is AppUpdateUiState.Error -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertCrimson
                )
                if (state.fallbackDownloadUrl.isNotBlank()) {
                    TextButton(
                        onClick = { AppUpdateManager.openDownloadUrlInBrowser(context, state.fallbackDownloadUrl) }
                    ) {
                        Text("በብራውዘር አውርድ")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            else -> Unit
        }

        OutlinedButton(
            onClick = {
                AppUpdateManager.checkForUpdates(
                    context = context,
                    settings = settings,
                    manual = true,
                    autoInstallIfPermitted = true
                )
            },
            enabled = uiState !is AppUpdateUiState.Checking && uiState !is AppUpdateUiState.Downloading,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("profile_check_updates_button")
        ) {
            if (uiState is AppUpdateUiState.Checking) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("በመፈተሽ ላይ...")
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("ማዘመኛ ፈትሽ")
            }
        }
    }
}

private fun formatBytesLabel(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${bytes / 1024L} KB"
    }
}

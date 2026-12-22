package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import kotlinx.coroutines.launch

/**
 * Mandatory post-startup & foreground update gate:
 * - Automatically checks GitHub Releases on launch and foreground resume.
 * - Whenever a newer version exists (or is persisted as pending), blocks app usage with a clean,
 *   non-dismissible full-screen update gate until the user downloads and installs the update.
 * - Supports true resumable downloads (continues from exact byte after internet interruptions).
 */
@Composable
fun AutoAppUpdatePromptHost(settings: SystemSettings = SystemSettings()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by AppUpdateManager.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    var windowSettled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Ensure MainActivity finishes its initial SurfaceSyncGroup before any Dialog window attaches.
        withFrameNanos { }
        withFrameNanos { }
        kotlinx.coroutines.delay(1_500L)
        windowSettled = true
    }

    LaunchedEffect(
        settings.githubUpdateRepo,
        settings.latestApkDownloadUrl,
        settings.latestAppVersionCode
    ) {
        withFrameNanos { }
        kotlinx.coroutines.delay(1_800L)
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
                coroutineScope.launch {
                    kotlinx.coroutines.delay(350L)
                    AppUpdateManager.resumeIfPermissionGranted(context)
                    AppUpdateManager.checkForUpdatesIfDue(context, settings)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (windowSettled && AppUpdateManager.isMandatoryState(uiState)) {
        MandatoryUpdateGate(
            state = uiState,
            onStartOrResume = { info -> AppUpdateManager.startDownloadAndInstall(context, info) },
            onOpenPermission = { AppUpdateManager.openUnknownSourcesSettings(context) },
            onInstallApk = { apkPath -> AppUpdateManager.launchApkInstaller(context, File(apkPath)) },
            onOpenBrowser = { url -> AppUpdateManager.openDownloadUrlInBrowser(context, url) }
        )
    }
}

@Composable
private fun MandatoryUpdateGate(
    state: AppUpdateUiState,
    onStartOrResume: (com.example.utils.AppUpdateInfo) -> Unit,
    onOpenPermission: () -> Unit,
    onInstallApk: (String) -> Unit,
    onOpenBrowser: (String) -> Unit
) {
    // Block back-button dismissal so mandatory updates cannot be skipped
    BackHandler(enabled = true) {}

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("mandatory_update_gate")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        val accentColor = when (state) {
                            is AppUpdateUiState.ReadyToInstall -> ComplianceEmerald
                            is AppUpdateUiState.PermissionRequired -> HeritageGold
                            is AppUpdateUiState.SignatureMismatchWarning,
                            is AppUpdateUiState.Error -> AlertCrimson
                            else -> AuditSapphire
                        }
                        val icon = when (state) {
                            is AppUpdateUiState.ReadyToInstall -> Icons.Filled.CheckCircle
                            is AppUpdateUiState.PermissionRequired -> Icons.Filled.Shield
                            is AppUpdateUiState.SignatureMismatchWarning,
                            is AppUpdateUiState.Error -> Icons.Filled.Warning
                            else -> Icons.Filled.Download
                        }

                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.14f),
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = "አስገዳጅ የመተግበሪያ ማዘመኛ",
                                    tint = accentColor,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        StatusPill(
                            text = "አስገዳጅ ማዘመኛ",
                            containerColor = accentColor.copy(alpha = 0.14f),
                            contentColor = accentColor
                        )

                        when (state) {
                            is AppUpdateUiState.UpdateAvailable -> {
                                val hasResume = state.resumeBytes > 0L
                                val resumePct = if (state.info.apkSizeBytes > 0L) {
                                    ((state.resumeBytes * 100L) / state.info.apkSizeBytes).toInt().coerceIn(0, 99)
                                } else 0
                                Text(
                                    text = "አዲስ ስሪት v${state.info.versionName} ዝግጁ ነው",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "መተግበሪያውን ለመጠቀም ይህንን ማዘመኛ መጫን ግዴታ ነው። የቀደሙ መረጃዎችዎ፣ በጀትዎ እና ቅጾችዎ ሳይጠፉ በቦታው ይዘምናል።",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                UpdateMetaSummary(
                                    currentVersion = "v${AppUpdateManager.installedVersionName()}",
                                    newVersion = "v${state.info.versionName}",
                                    sizeBytes = state.info.apkSizeBytes,
                                    releaseNotes = state.info.releaseNotes
                                )
                                if (hasResume) {
                                    Text(
                                        text = "ቀድሞ የወረደው (${formatBytesLabel(state.resumeBytes)} • $resumePct%) ተቀምጧል — ከቆመበት ይቀጥላል።",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ComplianceEmerald,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Button(
                                    onClick = { onStartOrResume(state.info) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("auto_update_dialog_install_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (hasResume) "ቀጥል / Resume ($resumePct%)" else "አዘምን / Update")
                                }
                            }

                            is AppUpdateUiState.Downloading -> {
                                Text(
                                    text = if (state.isResuming) {
                                        "ከቆመበት በመቀጠል ላይ... (v${state.info.versionName})"
                                    } else {
                                        "v${state.info.versionName} በመውረድ ላይ..."
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                if (state.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${formatBytesLabel(state.downloadedBytes)} / ${formatBytesLabel(state.totalBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${state.progressPercent}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = AuditSapphire
                                        )
                                    }
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                    )
                                    Text(
                                        text = formatBytesLabel(state.downloadedBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AuditSapphire
                                    )
                                }
                                val speedLabel = formatSpeedLabel(state.speedBytesPerSec)
                                Text(
                                    text = if (speedLabel.isNotBlank()) {
                                        "ፍጥነት፡ $speedLabel • ኢንተርኔት ቢቋረጥ ከቆመበት ይቀጥላል"
                                    } else {
                                        "ኢንተርኔት ቢቋረጥ የወረደው ሳይጠፋ ከቆመበት ይቀጥላል"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            is AppUpdateUiState.PermissionRequired -> {
                                Text(
                                    text = "ማዘመኛ ለመጫን ፍቃድ ያስፈልጋል",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "\"Allow from this source\" ፍቃድ አንድ ጊዜ ከከፈቱ በኋላ ሲመለሱ ማዘመኛው በራስ-ሰር ይወርዳል እና ይጫናል።",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onOpenPermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("ፍቃድ ክፈት / Allow Install")
                                }
                            }

                            is AppUpdateUiState.ReadyToInstall -> {
                                Text(
                                    text = "v${state.info.versionName} ለመጫን ዝግጁ ነው",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ComplianceEmerald,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "መተግበሪያው እና መረጃዎችዎ ሳይሰረዙ አዲሱን ስሪት ለመጫን ከታች «ጫን / Install» የሚለውን ይጫኑ።",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { onInstallApk(state.apkPath) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ComplianceEmerald),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("mandatory_update_install_apk_button")
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("ጫን / Install")
                                }
                            }

                            is AppUpdateUiState.SignatureMismatchWarning -> {
                                Text(
                                    text = "የደህንነት ቁልፍ ልዩነት ተገኝቷል",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AlertCrimson,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "የተጫነው መተግበሪያ በሌላ ቁልፍ ስለተፈረመ (${state.installedSha1.take(11)} ≠ ${state.downloadedSha1.take(11)}) አዲሱን ለመጫን አሁን ያለውን አንድ ጊዜ ማጥፋት ሊያስፈልግ ይችላል።",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { onInstallApk(state.apkPath) },
                                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                ) {
                                    Text("ጫን / ሞክር")
                                }
                            }

                            is AppUpdateUiState.Error -> {
                                val pending = state.pendingInfo
                                Text(
                                    text = if (state.downloadedBytes > 0L) {
                                        "ማውረድ ተቋርጧል (${state.progressPercent}%)"
                                    } else {
                                        "ማውረድ አልተሳካም"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = AlertCrimson,
                                    textAlign = TextAlign.Center
                                )
                                if (state.totalBytes > 0L && state.downloadedBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                        color = HeritageGold,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                    )
                                    Text(
                                        text = "${formatBytesLabel(state.downloadedBytes)} / ${formatBytesLabel(state.totalBytes)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (pending != null) {
                                    Button(
                                        onClick = { onStartOrResume(pending) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("mandatory_update_resume_button")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            if (state.downloadedBytes > 0L) {
                                                "ቀጥል / Resume (${state.progressPercent}%)"
                                            } else {
                                                "እንደገና ሞክር / Retry"
                                            }
                                        )
                                    }
                                }
                                if (state.fallbackDownloadUrl.isNotBlank()) {
                                    TextButton(
                                        onClick = { onOpenBrowser(state.fallbackDownloadUrl) }
                                    ) {
                                        Text("በብራውዘር አውርድ")
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMetaSummary(
    currentVersion: String,
    newVersion: String,
    sizeBytes: Long,
    releaseNotes: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("ስሪት", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$currentVersion → $newVersion", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            val sizeLabel = formatBytesLabel(sizeBytes)
            if (sizeLabel.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("የፋይል መጠን", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(sizeLabel, style = MaterialTheme.typography.labelLarge, color = AuditSapphire, fontWeight = FontWeight.SemiBold)
                }
            }
            if (releaseNotes.isNotBlank()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AppUpdateStatusBanner(settings: SystemSettings) {
    val context = LocalContext.current
    val uiState by AppUpdateManager.uiState.collectAsStateWithLifecycle()

    when (val state = uiState) {
        is AppUpdateUiState.UpdateAvailable -> {
            Surface(
                color = AuditSapphire.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("app_update_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = AuditSapphire)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "አስገዳጅ ማዘመኛ (v${state.info.versionName})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AuditSapphire
                        )
                        val sizeLabel = formatBytesLabel(state.info.apkSizeBytes)
                        if (sizeLabel.isNotBlank()) {
                            Text("መጠን፡ $sizeLabel", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(
                        onClick = { AppUpdateManager.startDownloadAndInstall(context, state.info) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("app_update_now_button")
                    ) {
                        Text(if (state.resumeBytes > 0L) "ቀጥል" else "አዘምን")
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
                            text = if (state.isResuming) "ከቆመበት በመቀጠል ላይ..." else "WKU Audit v${state.info.versionName} በመውረድ ላይ...",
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
                    Text(
                        text = "v${state.info.versionName} ወርዷል — ለማዘመን ዝግጁ ነው",
                        style = MaterialTheme.typography.labelLarge,
                        color = ComplianceEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { AppUpdateManager.launchApkInstaller(context, File(state.apkPath)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("ጫን")
                    }
                }
            }
        }

        else -> Unit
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
                    Text(if (state.resumeBytes > 0L) "v${state.info.versionName} ቀጥል / Resume" else "v${state.info.versionName} አዘምን (ሳይሰረዝ)")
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
                state.pendingInfo?.let { pending ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { AppUpdateManager.startDownloadAndInstall(context, pending) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (state.downloadedBytes > 0L) "ቀጥል / Resume (${state.progressPercent}%)" else "እንደገና ሞክር")
                    }
                }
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

private fun formatSpeedLabel(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB/s", mb)
    } else {
        "${(bytesPerSec / 1024L).coerceAtLeast(1L)} KB/s"
    }
}

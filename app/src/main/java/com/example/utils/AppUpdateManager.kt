package com.example.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.example.BuildConfig
import com.example.data.model.SystemSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha1: String = "",
    val apkSizeBytes: Long = 0L,
    val releaseNotes: String = "",
    val publishedAt: String = "",
    val sourceLabel: String = "",
    val commitSha: String = ""
) {
    fun releaseKey(): String {
        val safeSha = commitSha.trim().take(12).replace(Regex("[^a-zA-Z0-9_-]"), "")
        return if (safeSha.isNotEmpty()) "${versionCode}_$safeSha" else "$versionCode"
    }

    fun toJson(): String = JSONObject().apply {
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("apkUrl", apkUrl)
        put("sha1", sha1)
        put("apkSizeBytes", apkSizeBytes)
        put("releaseNotes", releaseNotes)
        put("publishedAt", publishedAt)
        put("sourceLabel", sourceLabel)
        put("commitSha", commitSha)
    }.toString()

    companion object {
        fun fromJson(raw: String): AppUpdateInfo? = runCatching {
            val obj = JSONObject(raw)
            val versionCode = obj.optInt("versionCode", 0)
            val apkUrl = obj.optString("apkUrl", "").trim()
            if (versionCode <= 0 || !apkUrl.startsWith("https://", ignoreCase = true)) return null
            AppUpdateInfo(
                versionCode = versionCode,
                versionName = obj.optString("versionName", "1.0.$versionCode"),
                apkUrl = apkUrl,
                sha1 = obj.optString("sha1", ""),
                apkSizeBytes = obj.optLong("apkSizeBytes", 0L).coerceAtLeast(0L),
                releaseNotes = obj.optString("releaseNotes", ""),
                publishedAt = obj.optString("publishedAt", ""),
                sourceLabel = obj.optString("sourceLabel", ""),
                commitSha = obj.optString("commitSha", "")
            )
        }.getOrNull()
    }
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val versionName: String,
        val versionCode: Int,
        val checkedAt: String
    ) : AppUpdateUiState

    data class UpdateAvailable(
        val info: AppUpdateInfo,
        val resumeBytes: Long = 0L
    ) : AppUpdateUiState

    data class PermissionRequired(val info: AppUpdateInfo) : AppUpdateUiState

    data class Downloading(
        val info: AppUpdateInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long = 0L,
        val isResuming: Boolean = false
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkPath: String
    ) : AppUpdateUiState

    data class SignatureMismatchWarning(
        val info: AppUpdateInfo,
        val apkPath: String,
        val installedSha1: String,
        val downloadedSha1: String
    ) : AppUpdateUiState

    data class Error(
        val message: String,
        val fallbackDownloadUrl: String = "",
        val pendingInfo: AppUpdateInfo? = null,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val progressPercent: Int = 0
    ) : AppUpdateUiState
}

/**
 * Handles fast, clean, resumable, and mandatory in-place Android APK updates from GitHub Releases:
 * - Checks version.json manifests in parallel for fast startup detection.
 * - Downloads with a 64KB buffer using HTTP Range requests so internet interruptions resume from
 *   the exact byte already downloaded instead of restarting from zero.
 * - Automatically retries transient drops in place with short backoff.
 * - Cleans up stale APKs and partial files from older versions automatically.
 * - Persists discovered mandatory updates so users cannot bypass an available update offline.
 */
object AppUpdateManager {
    private const val PREFS_NAME = "wku_audit_app_update_prefs"
    private const val KEY_SAVED_REPO = "saved_github_repo"
    private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
    private const val KEY_PENDING_UPDATE_JSON = "pending_mandatory_update_json"
    private const val KEY_PART_RELEASE_KEY = "part_release_key"
    private const val KEY_PART_ETAG = "part_etag"
    private const val KEY_PART_TOTAL_BYTES = "part_total_bytes"

    private const val AUTO_CHECK_INTERVAL_MS = 30_000L
    private const val MANIFEST_CONNECT_TIMEOUT_MS = 6_000
    private const val MANIFEST_READ_TIMEOUT_MS = 8_000
    private const val DOWNLOAD_CONNECT_TIMEOUT_MS = 10_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 20_000
    private const val DOWNLOAD_BUFFER_SIZE = 128 * 1024
    private const val OUTPUT_BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_EMIT_BYTES = 128 * 1024L
    private const val PROGRESS_EMIT_INTERVAL_MS = 120L
    private val RETRY_BACKOFFS_MS = longArrayOf(1_200L, 2_500L, 4_500L, 7_000L)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hasCheckedThisProcess = AtomicBoolean(false)
    private var activeJob: Job? = null
    @Volatile
    private var autoTriggeredKey: String = ""

    private val _uiState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val _bannerDismissedForCode = MutableStateFlow(0)
    val bannerDismissedForCode: StateFlow<Int> = _bannerDismissedForCode.asStateFlow()

    private val _dialogDismissedForCode = MutableStateFlow(0)
    val dialogDismissedForCode: StateFlow<Int> = _dialogDismissedForCode.asStateFlow()

    fun installedVersionCode(): Int = BuildConfig.VERSION_CODE

    fun installedVersionName(): String = BuildConfig.VERSION_NAME

    fun installedCommitSha(): String = BuildConfig.BUILD_COMMIT_SHA

    fun isMandatoryState(state: AppUpdateUiState): Boolean = when (state) {
        is AppUpdateUiState.UpdateAvailable,
        is AppUpdateUiState.PermissionRequired,
        is AppUpdateUiState.Downloading,
        is AppUpdateUiState.ReadyToInstall,
        is AppUpdateUiState.SignatureMismatchWarning -> true
        is AppUpdateUiState.Error -> state.pendingInfo != null
        AppUpdateUiState.Idle,
        AppUpdateUiState.Checking,
        is AppUpdateUiState.UpToDate -> false
    }

    fun normalizeGitHubRepo(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.isBlank()) return ""
        cleaned = cleaned
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
        val parts = cleaned.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    fun getSavedLocalRepo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_SAVED_REPO, "").orEmpty()
    }

    fun saveLocalRepo(context: Context, rawRepo: String) {
        val normalized = normalizeGitHubRepo(rawRepo)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_SAVED_REPO, normalized)
            putLong(KEY_LAST_AUTO_CHECK_MS, 0L)
        }
    }

    fun resolveEffectiveRepo(context: Context, settings: SystemSettings): String {
        return normalizeGitHubRepo(BuildConfig.DEFAULT_UPDATE_REPO)
            .ifBlank { normalizeGitHubRepo(settings.githubUpdateRepo) }
            .ifBlank { normalizeGitHubRepo(getSavedLocalRepo(context)) }
    }

    fun isUpdateNewer(
        latest: AppUpdateInfo,
        currentCode: Int = installedVersionCode(),
        currentCommitSha: String = installedCommitSha()
    ): Boolean {
        if (latest.versionCode > currentCode) return true
        if (latest.versionCode == currentCode &&
            latest.commitSha.isNotBlank() &&
            currentCommitSha.isNotBlank() &&
            !latest.commitSha.equals(currentCommitSha, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun updatesDirectory(context: Context): File =
        File(context.cacheDir, "apk_updates").apply { mkdirs() }

    private fun partFileFor(context: Context, info: AppUpdateInfo): File =
        File(updatesDirectory(context), "WKU-Audit-${info.releaseKey()}.apk.part")

    private fun finalFileFor(context: Context, info: AppUpdateInfo): File =
        File(updatesDirectory(context), "WKU-Audit-${info.releaseKey()}.apk")

    private fun cleanStaleUpdateFiles(context: Context, keepPrefix: String?) {
        runCatching {
            val dir = File(context.cacheDir, "apk_updates")
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                val matchesKeep = keepPrefix != null && file.name.startsWith("WKU-Audit-$keepPrefix")
                if (!matchesKeep) {
                    file.delete()
                }
            }
        }
    }

    private fun persistPendingUpdate(context: Context, info: AppUpdateInfo) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_PENDING_UPDATE_JSON, info.toJson())
        }
    }

    private fun clearPendingUpdate(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_PENDING_UPDATE_JSON)
            remove(KEY_PART_RELEASE_KEY)
            remove(KEY_PART_ETAG)
            remove(KEY_PART_TOTAL_BYTES)
        }
    }

    private fun loadPendingUpdate(context: Context): AppUpdateInfo? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_UPDATE_JSON, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return AppUpdateInfo.fromJson(raw)
    }

    private fun getResumeBytesFor(context: Context, info: AppUpdateInfo): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedKey = prefs.getString(KEY_PART_RELEASE_KEY, "").orEmpty()
        if (savedKey != info.releaseKey()) return 0L
        val partFile = partFileFor(context, info)
        if (!partFile.exists()) return 0L
        return partFile.length().coerceAtLeast(0L)
    }

    private fun savePartMeta(context: Context, info: AppUpdateInfo, etag: String, totalBytes: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_PART_RELEASE_KEY, info.releaseKey())
            if (etag.isNotBlank()) putString(KEY_PART_ETAG, etag)
            if (totalBytes > 0L) putLong(KEY_PART_TOTAL_BYTES, totalBytes)
        }
    }

    @Suppress("DEPRECATION")
    fun installedSigningSha1(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            extractFirstSha1(info)
        }.getOrDefault("")
    }

    @Suppress("DEPRECATION")
    private fun archiveSigningInfo(context: Context, apkFile: File): Pair<String, String> {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return "" to ""
        return info.packageName.orEmpty() to extractFirstSha1(info)
    }

    @Suppress("DEPRECATION")
    private fun extractFirstSha1(info: PackageInfo): String {
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo == null) {
                null
            } else if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        }
        val first = sigs?.firstOrNull() ?: return ""
        val digest = MessageDigest.getInstance("SHA-1").digest(first.toByteArray())
        return digest.joinToString(":") { b -> "%02X".format(b) }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun dismissBannerFor(versionCode: Int) {
        if (isMandatoryState(_uiState.value)) return
        _bannerDismissedForCode.value = versionCode
        _dialogDismissedForCode.value = versionCode
    }

    fun dismissDialogFor(versionCode: Int) {
        if (isMandatoryState(_uiState.value)) return
        _dialogDismissedForCode.value = versionCode
    }

    fun resetState() {
        if (isMandatoryState(_uiState.value)) return
        activeJob?.cancel()
        _uiState.value = AppUpdateUiState.Idle
    }

    /**
     * Restores any previously discovered mandatory update immediately (so going offline cannot bypass it)
     * and cleans up leftover APK files once the app has updated.
     */
    private fun reconcilePersistedUpdateState(appContext: Context) {
        val pending = loadPendingUpdate(appContext) ?: run {
            cleanStaleUpdateFiles(appContext, keepPrefix = null)
            return
        }
        if (!isUpdateNewer(pending, installedVersionCode(), installedCommitSha())) {
            clearPendingUpdate(appContext)
            cleanStaleUpdateFiles(appContext, keepPrefix = null)
            if (isMandatoryState(_uiState.value)) {
                _uiState.value = AppUpdateUiState.Idle
            }
            return
        }

        // Keep mandatory update gate active across launches until installed
        if (_uiState.value is AppUpdateUiState.Idle) {
            val existingFinal = finalFileFor(appContext, pending)
            if (isValidCompleteApk(appContext, existingFinal, pending)) {
                _uiState.value = AppUpdateUiState.ReadyToInstall(pending, existingFinal.absolutePath)
            } else {
                _uiState.value = AppUpdateUiState.UpdateAvailable(
                    info = pending,
                    resumeBytes = getResumeBytesFor(appContext, pending)
                )
            }
        }
    }

    private fun isValidCompleteApk(context: Context, file: File, info: AppUpdateInfo): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (info.apkSizeBytes > 0L && file.length() != info.apkSizeBytes) return false
        val (pkg, _) = archiveSigningInfo(context, file)
        return pkg == context.packageName
    }

    fun checkForUpdatesIfDue(context: Context, settings: SystemSettings) {
        val appContext = context.applicationContext
        val currentState = _uiState.value
        if (currentState is AppUpdateUiState.Downloading ||
            currentState is AppUpdateUiState.ReadyToInstall ||
            currentState is AppUpdateUiState.PermissionRequired ||
            currentState is AppUpdateUiState.SignatureMismatchWarning
        ) {
            return
        }
        scope.launch {
            reconcilePersistedUpdateState(appContext)
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val isFirstCheckThisLaunch = hasCheckedThisProcess.compareAndSet(false, true)
            if (!isFirstCheckThisLaunch) {
                val lastCheck = prefs.getLong(KEY_LAST_AUTO_CHECK_MS, 0L)
                if (now - lastCheck < AUTO_CHECK_INTERVAL_MS) return@launch
            }
            if (settings.latestApkDownloadUrl.isBlank() && resolveEffectiveRepo(appContext, settings).isBlank()) {
                return@launch
            }
            prefs.edit { putLong(KEY_LAST_AUTO_CHECK_MS, now) }
            checkForUpdates(appContext, settings, manual = false, autoInstallIfPermitted = false)
        }
    }

    fun checkForUpdates(
        context: Context,
        settings: SystemSettings,
        manual: Boolean,
        autoInstallIfPermitted: Boolean = false
    ) {
        val appContext = context.applicationContext
        if (_uiState.value is AppUpdateUiState.Downloading) return
        activeJob?.cancel()
        activeJob = scope.launch {
            reconcilePersistedUpdateState(appContext)
            if (manual && !isMandatoryState(_uiState.value)) {
                _uiState.value = AppUpdateUiState.Checking
            }
            try {
                val repo = resolveEffectiveRepo(appContext, settings)
                val candidates = mutableListOf<AppUpdateInfo>()

                // 1. Optional direct release URL override if present in Firestore
                val overrideUrl = settings.latestApkDownloadUrl.trim()
                if (overrideUrl.startsWith("http://") || overrideUrl.startsWith("https://")) {
                    val overrideCode = settings.latestAppVersionCode.toInt()
                    if (overrideCode > 0) {
                        candidates += AppUpdateInfo(
                            versionCode = overrideCode,
                            versionName = settings.latestAppVersionName.ifBlank { "1.0.$overrideCode" },
                            apkUrl = overrideUrl,
                            releaseNotes = settings.appUpdateReleaseNotes,
                            sourceLabel = "Release"
                        )
                    }
                }

                // 2. Fast parallel GitHub Releases check
                if (repo.isNotBlank()) {
                    fetchGitHubUpdate(repo)?.let { candidates += it }
                }

                if (candidates.isEmpty()) {
                    if (!isMandatoryState(_uiState.value)) {
                        _uiState.value = if (manual) {
                            AppUpdateUiState.UpToDate(
                                versionName = installedVersionName(),
                                versionCode = installedVersionCode(),
                                checkedAt = currentTimeLabel()
                            )
                        } else {
                            AppUpdateUiState.Idle
                        }
                    }
                    return@launch
                }

                val latest = candidates.maxByOrNull { it.versionCode }!!
                val currentCode = installedVersionCode()
                if (isUpdateNewer(latest, currentCode, installedCommitSha())) {
                    persistPendingUpdate(appContext, latest)
                    cleanStaleUpdateFiles(appContext, keepPrefix = latest.releaseKey())

                    val existingFinal = finalFileFor(appContext, latest)
                    if (isValidCompleteApk(appContext, existingFinal, latest)) {
                        finalizeVerifiedApk(appContext, latest, existingFinal, launchInstaller = autoInstallIfPermitted)
                        return@launch
                    }

                    val resumeBytes = getResumeBytesFor(appContext, latest)
                    val triggerKey = latest.releaseKey()
                    if (autoInstallIfPermitted &&
                        canRequestPackageInstalls(appContext) &&
                        autoTriggeredKey != triggerKey
                    ) {
                        autoTriggeredKey = triggerKey
                        startDownloadAndInstall(appContext, latest)
                    } else {
                        _uiState.value = AppUpdateUiState.UpdateAvailable(latest, resumeBytes = resumeBytes)
                    }
                } else {
                    clearPendingUpdate(appContext)
                    cleanStaleUpdateFiles(appContext, keepPrefix = null)
                    _uiState.value = if (manual) {
                        AppUpdateUiState.UpToDate(
                            versionName = installedVersionName(),
                            versionCode = currentCode,
                            checkedAt = currentTimeLabel()
                        )
                    } else {
                        AppUpdateUiState.Idle
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (!isMandatoryState(_uiState.value)) {
                    _uiState.value = if (manual) {
                        AppUpdateUiState.Error(
                            message = "ማዘመኛ መፈተሽ አልተቻለም፡ የኢንተርኔት ግንኙነት ያረጋግጡ"
                        )
                    } else {
                        AppUpdateUiState.Idle
                    }
                }
            }
        }
    }

    fun startDownloadAndInstall(context: Context, info: AppUpdateInfo) {
        val appContext = context.applicationContext
        persistPendingUpdate(appContext, info)
        if (!canRequestPackageInstalls(appContext)) {
            _uiState.value = AppUpdateUiState.PermissionRequired(info)
            return
        }
        if (_uiState.value is AppUpdateUiState.Downloading) return

        activeJob?.cancel()
        activeJob = scope.launch {
            cleanStaleUpdateFiles(appContext, keepPrefix = info.releaseKey())
            val finalFile = finalFileFor(appContext, info)
            if (isValidCompleteApk(appContext, finalFile, info)) {
                finalizeVerifiedApk(appContext, info, finalFile, launchInstaller = true)
                return@launch
            }

            val partFile = partFileFor(appContext, info)
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedPartKey = prefs.getString(KEY_PART_RELEASE_KEY, "").orEmpty()
            if (savedPartKey != info.releaseKey() && partFile.exists()) {
                partFile.delete()
            }
            val savedTotal = prefs.getLong(KEY_PART_TOTAL_BYTES, 0L)
            val expectedTotalInitial = if (info.apkSizeBytes > 0L) info.apkSizeBytes else savedTotal
            val initialBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
            val initialPercent = if (expectedTotalInitial > 0L) {
                ((initialBytes * 100L) / expectedTotalInitial).toInt().coerceIn(0, 100)
            } else 0

            _uiState.value = AppUpdateUiState.Downloading(
                info = info,
                progressPercent = initialPercent,
                downloadedBytes = initialBytes,
                totalBytes = expectedTotalInitial,
                isResuming = initialBytes > 0L
            )

            var lastError: Exception? = null
            var completed = false

            for (attempt in 0..RETRY_BACKOFFS_MS.size) {
                try {
                    val savedEtag = if (prefs.getString(KEY_PART_RELEASE_KEY, "") == info.releaseKey()) {
                        prefs.getString(KEY_PART_ETAG, "").orEmpty()
                    } else ""
                    downloadFileResumable(
                        urlString = info.apkUrl,
                        target = partFile,
                        expectedSizeHint = expectedTotalInitial,
                        expectedEtag = savedEtag,
                        onResponseMeta = { etag, totalBytes ->
                            savePartMeta(appContext, info, etag, totalBytes)
                        },
                        onProgress = { downloaded, total, speedBytesPerSec, resuming ->
                            val effectiveTotal = when {
                                total > 0L -> total
                                expectedTotalInitial > 0L -> expectedTotalInitial
                                else -> info.apkSizeBytes
                            }
                            val percent = if (effectiveTotal > 0L) {
                                ((downloaded * 100L) / effectiveTotal).toInt().coerceIn(0, 100)
                            } else 0
                            _uiState.value = AppUpdateUiState.Downloading(
                                info = info,
                                progressPercent = percent,
                                downloadedBytes = downloaded,
                                totalBytes = effectiveTotal,
                                speedBytesPerSec = speedBytesPerSec,
                                isResuming = resuming
                            )
                        }
                    )
                    completed = true
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastError = e
                    val isRetryable = e is IOException || e is SocketTimeoutException
                    if (!isRetryable || attempt >= RETRY_BACKOFFS_MS.size) {
                        break
                    }
                    // Keep partFile intact and transparently resume after a short backoff
                    val savedBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
                    val effectiveTotal = if (expectedTotalInitial > 0L) expectedTotalInitial else info.apkSizeBytes
                    val pct = if (effectiveTotal > 0L) {
                        ((savedBytes * 100L) / effectiveTotal).toInt().coerceIn(0, 100)
                    } else 0
                    _uiState.value = AppUpdateUiState.Downloading(
                        info = info,
                        progressPercent = pct,
                        downloadedBytes = savedBytes,
                        totalBytes = effectiveTotal,
                        speedBytesPerSec = 0L,
                        isResuming = savedBytes > 0L
                    )
                    delay(RETRY_BACKOFFS_MS[attempt])
                }
            }

            if (!completed) {
                // CRITICAL: Preserve partFile so pressing Resume continues from the exact byte!
                val savedBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L
                val totalKnown = maxOf(
                    info.apkSizeBytes,
                    prefs.getLong(KEY_PART_TOTAL_BYTES, 0L)
                )
                val pct = if (totalKnown > 0L) {
                    ((savedBytes * 100L) / totalKnown).toInt().coerceIn(0, 100)
                } else 0
                val friendlyMsg = if (savedBytes > 0L) {
                    "የኢንተርኔት ግንኙነቱ ተቋርጧል። የወረደው ($pct%) ተቀምጧል — «ቀጥል / Resume» ሲጫኑ ከቆመበት ይቀጥላል።"
                } else {
                    "ማዘመኛውን ማውረድ አልተቻለም። የኢንተርኔት ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።"
                }
                _uiState.value = AppUpdateUiState.Error(
                    message = friendlyMsg,
                    fallbackDownloadUrl = info.apkUrl,
                    pendingInfo = info,
                    downloadedBytes = savedBytes,
                    totalBytes = totalKnown,
                    progressPercent = pct
                )
                return@launch
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val downloadedSize = finalFile.length()
            if (downloadedSize <= 0L || (info.apkSizeBytes > 0L && downloadedSize != info.apkSizeBytes)) {
                finalFile.delete()
                partFile.delete()
                _uiState.value = AppUpdateUiState.Error(
                    message = "የወረደው ፋይል የተሟላ አይደለም። እባክዎ እንደገና ይሞክሩ።",
                    fallbackDownloadUrl = info.apkUrl,
                    pendingInfo = info
                )
                return@launch
            }

            finalizeVerifiedApk(appContext, info, finalFile, launchInstaller = true)
        }
    }

    private fun finalizeVerifiedApk(
        appContext: Context,
        info: AppUpdateInfo,
        finalFile: File,
        launchInstaller: Boolean
    ) {
        val (archivePkg, archiveSha1) = archiveSigningInfo(appContext, finalFile)
        if (archivePkg.isBlank() || archivePkg != appContext.packageName) {
            finalFile.delete()
            _uiState.value = AppUpdateUiState.Error(
                message = "የወረደው ፋይል ትክክለኛ የWKU Audit APK አይደለም።",
                fallbackDownloadUrl = info.apkUrl,
                pendingInfo = info
            )
            return
        }

        val currentSha1 = installedSigningSha1(appContext)
        if (currentSha1.isNotBlank() &&
            archiveSha1.isNotBlank() &&
            !currentSha1.equals(archiveSha1, ignoreCase = true)
        ) {
            _uiState.value = AppUpdateUiState.SignatureMismatchWarning(
                info = info,
                apkPath = finalFile.absolutePath,
                installedSha1 = currentSha1,
                downloadedSha1 = archiveSha1
            )
            return
        }

        _uiState.value = AppUpdateUiState.ReadyToInstall(info, finalFile.absolutePath)
        if (launchInstaller) {
            launchApkInstaller(appContext, finalFile)
        }
    }

    fun resumeIfPermissionGranted(context: Context) {
        val state = _uiState.value
        if (state is AppUpdateUiState.PermissionRequired && canRequestPackageInstalls(context)) {
            startDownloadAndInstall(context, state.info)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openDownloadUrlInBrowser(context: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    internal fun parseVersionManifestJson(manifestJson: String, repo: String): AppUpdateInfo? {
        val obj = runCatching { JSONObject(manifestJson) }.getOrNull() ?: return null
        val versionCode = obj.optInt("versionCode", 0)
        val tagName = obj.optString("tagName", "")
        val fallbackApkUrl = if (tagName.isNotBlank()) {
            "https://github.com/$repo/releases/download/$tagName/WKU-Audit-$tagName.apk"
        } else {
            "https://github.com/$repo/releases/download/latest-apk/WKU-Audit.apk"
        }
        val apkUrl = obj.optString("apkUrl", "").trim().ifBlank { fallbackApkUrl }
        val apkSizeBytes = obj.optLong("apkSizeBytes", 0L)
        if (versionCode <= 0 ||
            !apkUrl.startsWith("https://", ignoreCase = true) ||
            !apkUrl.substringBefore('?').endsWith(".apk", ignoreCase = true) ||
            apkSizeBytes < 0L
        ) {
            return null
        }
        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = obj.optString("versionName", "1.0.$versionCode"),
            apkUrl = apkUrl,
            sha1 = obj.optString("sha1", ""),
            apkSizeBytes = apkSizeBytes,
            releaseNotes = obj.optString("releaseNotes", ""),
            publishedAt = obj.optString("publishedAt", ""),
            sourceLabel = "GitHub Releases ($repo)",
            commitSha = obj.optString("commitSha", "")
        )
    }

    internal fun parseGitHubReleaseJson(releaseJson: String, repo: String): AppUpdateInfo? {
        val release = runCatching { JSONObject(releaseJson) }.getOrNull() ?: return null
        if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) {
            return null
        }
        val assets = release.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var apkSize = 0L
        var updatedAt = release.optString("published_at", "")
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val assetState = asset.optString("state", "uploaded")
            val candidateSize = asset.optLong("size", 0L)
            if (name.endsWith(".apk", ignoreCase = true) &&
                assetState.equals("uploaded", ignoreCase = true) &&
                candidateSize > 0L
            ) {
                apkUrl = asset.optString("browser_download_url", "").trim()
                apkSize = candidateSize
                updatedAt = asset.optString("updated_at", updatedAt)
                break
            }
        }
        if (apkUrl.isBlank() || !apkUrl.startsWith("https://", ignoreCase = true)) return null

        val tagName = release.optString("tag_name", "")
        val body = release.optString("body", "")
        val title = release.optString("name", "")
        val buildCodeMatch = Regex("""build\s*`?(\d+)`?""", RegexOption.IGNORE_CASE).find("$title $body")
        val tagVersionMatch = Regex("""v?(\d+\.\d+\.(\d+))""").find(tagName)
        val parsedCode = buildCodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: tagVersionMatch?.groupValues?.getOrNull(2)?.toIntOrNull()?.let { 100_000 + it }
            ?: parseIsoTimestampToVersionCode(updatedAt)
        val versionMatch = tagVersionMatch ?: Regex("""v(\d+\.\d+\.\d+)""").find("$title $body")
        val parsedName = versionMatch?.groupValues?.getOrNull(1) ?: "1.0.$parsedCode"

        return AppUpdateInfo(
            versionCode = parsedCode,
            versionName = parsedName,
            apkUrl = apkUrl,
            apkSizeBytes = apkSize,
            releaseNotes = body.take(240),
            publishedAt = updatedAt,
            sourceLabel = "GitHub Releases ($repo)",
            commitSha = release.optString("target_commitish", "")
        )
    }

    private suspend fun fetchFirstValidUpdate(
        urls: List<String>,
        acceptJson: Boolean,
        parser: (String) -> AppUpdateInfo?
    ): AppUpdateInfo? = coroutineScope {
        val channel = Channel<AppUpdateInfo?>(capacity = urls.size)
        val jobs = urls.map { url ->
            async(Dispatchers.IO) {
                val parsed = runCatching {
                    fetchTextWithRedirects(
                        urlString = url,
                        acceptJson = acceptJson,
                        connectTimeoutMs = MANIFEST_CONNECT_TIMEOUT_MS,
                        readTimeoutMs = MANIFEST_READ_TIMEOUT_MS
                    )
                }.getOrNull()?.let(parser)
                channel.trySend(parsed)
            }
        }
        var winner: AppUpdateInfo? = null
        repeat(urls.size) {
            val result = channel.receive()
            if (result != null) {
                winner = result
                jobs.forEach { it.cancel() }
                channel.close()
                return@coroutineScope winner
            }
        }
        channel.close()
        null
    }

    private suspend fun fetchGitHubUpdate(repo: String): AppUpdateInfo? {
        val cacheBuster = System.currentTimeMillis()
        // 1. Race direct zero-rate-limit manifests; return the first valid response immediately
        val manifestUrls = listOf(
            "https://github.com/$repo/releases/latest/download/version.json?t=$cacheBuster",
            "https://github.com/$repo/releases/download/latest-apk/version.json?t=$cacheBuster"
        )
        fetchFirstValidUpdate(manifestUrls, acceptJson = false) {
            parseVersionManifestJson(it, repo)
        }?.let { return it }

        // 2. Race GitHub Releases API mirrors as fallback
        val apiUrls = listOf(
            "https://api.github.com/repos/$repo/releases/latest",
            "https://api.github.com/repos/$repo/releases/tags/latest-apk"
        )
        return fetchFirstValidUpdate(apiUrls, acceptJson = true) {
            parseGitHubReleaseJson(it, repo)
        }
    }

    private fun parseIsoTimestampToVersionCode(iso: String): Int {
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = fmt.parse(iso) ?: return 0
            ((date.time / 60_000L) - 29_900_000L).toInt().coerceAtLeast(100)
        }.getOrDefault(0)
    }

    private fun fetchTextWithRedirects(
        urlString: String,
        acceptJson: Boolean = false,
        connectTimeoutMs: Int = MANIFEST_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = MANIFEST_READ_TIMEOUT_MS
    ): String {
        val conn = openRedirectedConnection(
            initialUrl = urlString,
            acceptJson = acceptJson,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs
        )
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseTotalFromContentRange(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val totalPart = contentRange.substringAfter('/', "").trim()
        return totalPart.toLongOrNull()?.takeIf { it > 0L } ?: -1L
    }

    private fun downloadFileResumable(
        urlString: String,
        target: File,
        expectedSizeHint: Long,
        expectedEtag: String,
        onResponseMeta: (etag: String, totalBytes: Long) -> Unit,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long, isResuming: Boolean) -> Unit
    ) {
        val existingBytes = if (target.exists()) target.length().coerceAtLeast(0L) else 0L
        if (expectedSizeHint > 0L && existingBytes == expectedSizeHint) {
            onProgress(existingBytes, expectedSizeHint, 0L, false)
            return
        }

        val requestRangeStart = if (existingBytes > 0L && (expectedSizeHint <= 0L || existingBytes < expectedSizeHint)) {
            existingBytes
        } else {
            0L
        }

        val conn = openRedirectedConnection(
            initialUrl = urlString,
            acceptJson = false,
            connectTimeoutMs = DOWNLOAD_CONNECT_TIMEOUT_MS,
            readTimeoutMs = DOWNLOAD_READ_TIMEOUT_MS,
            rangeStartBytes = requestRangeStart,
            ifRangeEtag = if (requestRangeStart > 0L) expectedEtag else ""
        )

        try {
            val code = conn.responseCode
            if (code == 416) {
                val totalFrom416 = parseTotalFromContentRange(conn.getHeaderField("Content-Range"))
                if (totalFrom416 > 0L && existingBytes == totalFrom416) {
                    onProgress(existingBytes, totalFrom416, 0L, false)
                    return
                }
                // Stored partial file is invalid/oversized; reset so the retry loop fetches cleanly from 0
                target.delete()
                throw IOException("Range not satisfiable; restarting download")
            }
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }

            val responseEtag = conn.getHeaderField("ETag").orEmpty().trim()
            val contentRange = conn.getHeaderField("Content-Range")
            val isPartial = code == HttpURLConnection.HTTP_PARTIAL &&
                requestRangeStart > 0L &&
                (contentRange.isNullOrBlank() || contentRange.trim().startsWith("bytes $requestRangeStart-"))

            val totalBytes: Long = if (isPartial) {
                val fromRange = parseTotalFromContentRange(contentRange)
                when {
                    fromRange > 0L -> fromRange
                    conn.contentLengthLong > 0L -> requestRangeStart + conn.contentLengthLong
                    else -> expectedSizeHint
                }
            } else {
                when {
                    conn.contentLengthLong > 0L -> conn.contentLengthLong
                    else -> expectedSizeHint
                }
            }

            onResponseMeta(responseEtag, totalBytes)

            var downloaded = if (isPartial) requestRangeStart else 0L
            val sessionStartBytes = downloaded
            val sessionStartMs = System.currentTimeMillis()
            var lastEmitBytes = downloaded
            var lastEmitMs = sessionStartMs

            onProgress(downloaded, totalBytes, 0L, isPartial)

            val buf = ByteArray(DOWNLOAD_BUFFER_SIZE)
            BufferedInputStream(conn.inputStream, DOWNLOAD_BUFFER_SIZE).use { input ->
                BufferedOutputStream(FileOutputStream(target, /* append = */ isPartial), OUTPUT_BUFFER_SIZE).use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read

                        val nowMs = System.currentTimeMillis()
                        val bytesDelta = downloaded - lastEmitBytes
                        val timeDelta = nowMs - lastEmitMs
                        if (bytesDelta >= PROGRESS_EMIT_BYTES || timeDelta >= PROGRESS_EMIT_INTERVAL_MS || (totalBytes > 0L && downloaded >= totalBytes)) {
                            val elapsedSec = ((nowMs - sessionStartMs).coerceAtLeast(1L)) / 1000.0
                            val speed = ((downloaded - sessionStartBytes) / elapsedSec).toLong().coerceAtLeast(0L)
                            lastEmitBytes = downloaded
                            lastEmitMs = nowMs
                            onProgress(downloaded, totalBytes, speed, isPartial)
                        }
                    }
                    output.flush()
                }
            }

            if (totalBytes > 0L && downloaded < totalBytes) {
                throw IOException("Incomplete download ($downloaded / $totalBytes)")
            }
            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded, 0L, isPartial)
        } finally {
            conn.disconnect()
        }
    }

    private fun openRedirectedConnection(
        initialUrl: String,
        acceptJson: Boolean,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        rangeStartBytes: Long = 0L,
        ifRangeEtag: String = ""
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", "WKU-Audit-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Connection", "keep-alive")
                if (rangeStartBytes > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartBytes-")
                    if (ifRangeEtag.isNotBlank()) {
                        setRequestProperty("If-Range", ifRangeEtag)
                    }
                }
                if (acceptJson) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Empty redirect location")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects")
    }

    private fun currentTimeLabel(): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date())
    }
}

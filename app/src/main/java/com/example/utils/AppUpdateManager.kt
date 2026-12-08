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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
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
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val versionName: String,
        val versionCode: Int,
        val checkedAt: String
    ) : AppUpdateUiState

    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateUiState
    data class PermissionRequired(val info: AppUpdateInfo) : AppUpdateUiState
    data class Downloading(
        val info: AppUpdateInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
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
        val fallbackDownloadUrl: String = ""
    ) : AppUpdateUiState
}

/**
 * Handles automatic in-place Android APK updates directly from GitHub Releases:
 * - Resolves the GitHub repository automatically from BuildConfig.DEFAULT_UPDATE_REPO (with Firestore/local fallback).
 * - Checks versioned GitHub Releases (`/releases/latest/download/version.json`, `/releases/download/latest-apk/version.json`,
 *   and GitHub Releases API) in the background on every app launch and foreground resume.
 * - Compares installed versionCode & commit SHA against the published release and displays an automatic update prompt
 *   that downloads and launches Android PackageInstaller seamlessly without uninstalling.
 */
object AppUpdateManager {
    private const val PREFS_NAME = "wku_audit_app_update_prefs"
    private const val KEY_SAVED_REPO = "saved_github_repo"
    private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 30_000L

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
        _bannerDismissedForCode.value = versionCode
        _dialogDismissedForCode.value = versionCode
    }

    fun dismissDialogFor(versionCode: Int) {
        _dialogDismissedForCode.value = versionCode
    }

    fun resetState() {
        activeJob?.cancel()
        _uiState.value = AppUpdateUiState.Idle
    }

    /**
     * Runs an automatic background check when the app launches or returns to the foreground.
     * Always checks once per app process launch (even if reopened immediately after a release publishes),
     * then gently throttles repeated foreground checks within the same session.
     */
    fun checkForUpdatesIfDue(context: Context, settings: SystemSettings) {
        val appContext = context.applicationContext
        val currentState = _uiState.value
        if (currentState is AppUpdateUiState.Downloading ||
            currentState is AppUpdateUiState.ReadyToInstall ||
            currentState is AppUpdateUiState.PermissionRequired
        ) {
            return
        }
        scope.launch {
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
            if (manual) {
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

                // 2. Automatic GitHub Releases check (latest release version.json -> latest-apk version.json -> GitHub API)
                if (repo.isNotBlank()) {
                    fetchGitHubUpdate(repo)?.let { candidates += it }
                }

                if (candidates.isEmpty()) {
                    _uiState.value = if (manual) {
                        AppUpdateUiState.UpToDate(
                            versionName = installedVersionName(),
                            versionCode = installedVersionCode(),
                            checkedAt = currentTimeLabel()
                        )
                    } else {
                        AppUpdateUiState.Idle
                    }
                    return@launch
                }

                val latest = candidates.maxByOrNull { it.versionCode }!!
                val currentCode = installedVersionCode()
                if (isUpdateNewer(latest, currentCode, installedCommitSha())) {
                    if (_bannerDismissedForCode.value != latest.versionCode) {
                        _bannerDismissedForCode.value = 0
                    }
                    if (_dialogDismissedForCode.value != latest.versionCode) {
                        _dialogDismissedForCode.value = 0
                    }
                    val triggerKey = "${latest.versionCode}:${latest.commitSha}"
                    if (autoInstallIfPermitted &&
                        canRequestPackageInstalls(appContext) &&
                        autoTriggeredKey != triggerKey
                    ) {
                        autoTriggeredKey = triggerKey
                        _uiState.value = AppUpdateUiState.UpdateAvailable(latest)
                        startDownloadAndInstall(appContext, latest)
                    } else {
                        _uiState.value = AppUpdateUiState.UpdateAvailable(latest)
                    }
                } else if (manual) {
                    _uiState.value = AppUpdateUiState.UpToDate(
                        versionName = installedVersionName(),
                        versionCode = currentCode,
                        checkedAt = currentTimeLabel()
                    )
                } else {
                    _uiState.value = AppUpdateUiState.Idle
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (manual) {
                    _uiState.value = AppUpdateUiState.Error(
                        message = "ማዘመኛ መፈተሽ አልተቻለም፡ የኢንተርኔት ግንኙነት ያረጋግጡ"
                    )
                } else {
                    _uiState.value = AppUpdateUiState.Idle
                }
            }
        }
    }

    fun startDownloadAndInstall(context: Context, info: AppUpdateInfo) {
        val appContext = context.applicationContext
        if (!canRequestPackageInstalls(appContext)) {
            _uiState.value = AppUpdateUiState.PermissionRequired(info)
            return
        }
        activeJob?.cancel()
        activeJob = scope.launch {
            _uiState.value = AppUpdateUiState.Downloading(info, 0, 0L, info.apkSizeBytes)
            try {
                val updatesDir = File(appContext.cacheDir, "apk_updates").apply { mkdirs() }
                val partFile = File(updatesDir, "WKU-Audit-update.apk.part")
                val finalFile = File(updatesDir, "WKU-Audit-update.apk")
                partFile.delete()

                downloadFileWithRedirects(info.apkUrl, partFile) { downloaded, total ->
                    val effectiveTotal = if (total > 0L) total else info.apkSizeBytes
                    val percent = if (effectiveTotal > 0L) {
                        ((downloaded * 100L) / effectiveTotal).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    _uiState.value = AppUpdateUiState.Downloading(
                        info = info,
                        progressPercent = percent,
                        downloadedBytes = downloaded,
                        totalBytes = effectiveTotal
                    )
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                val downloadedSize = finalFile.length()
                if (downloadedSize <= 0L || (info.apkSizeBytes > 0L && downloadedSize != info.apkSizeBytes)) {
                    finalFile.delete()
                    _uiState.value = AppUpdateUiState.Error(
                        message = "የወረደው ፋይል የተሟላ አይደለም። እባክዎ እንደገና ይሞክሩ።",
                        fallbackDownloadUrl = info.apkUrl
                    )
                    return@launch
                }

                val (archivePkg, archiveSha1) = archiveSigningInfo(appContext, finalFile)
                if (archivePkg.isBlank() || archivePkg != appContext.packageName) {
                    finalFile.delete()
                    _uiState.value = AppUpdateUiState.Error(
                        message = "የወረደው ፋይል ትክክለኛ የWKU Audit APK አይደለም።",
                        fallbackDownloadUrl = info.apkUrl
                    )
                    return@launch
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
                    return@launch
                }

                _uiState.value = AppUpdateUiState.ReadyToInstall(info, finalFile.absolutePath)
                launchApkInstaller(appContext, finalFile)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.value = AppUpdateUiState.Error(
                    message = "APK ማውረድ አልተቻለም፡ ${e.localizedMessage ?: "እንደገና ይሞክሩ"}",
                    fallbackDownloadUrl = info.apkUrl
                )
            }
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
        // Ignore unpublished drafts and prereleases so partial/failed pushes are never offered to users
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

    private fun fetchGitHubUpdate(repo: String): AppUpdateInfo? {
        val cacheBuster = System.currentTimeMillis()
        // 1. Direct zero-rate-limit manifest downloads (official Latest Release first, then rolling latest-apk)
        val manifestUrls = listOf(
            "https://github.com/$repo/releases/latest/download/version.json?t=$cacheBuster",
            "https://github.com/$repo/releases/download/latest-apk/version.json?t=$cacheBuster"
        )
        for (manifestUrl in manifestUrls) {
            val manifestJson = runCatching { fetchTextWithRedirects(manifestUrl) }.getOrNull()
            if (!manifestJson.isNullOrBlank()) {
                parseVersionManifestJson(manifestJson, repo)?.let { return it }
            }
        }

        // 2. Fallback to GitHub Releases API (latest versioned release first, then latest-apk tag)
        val apiUrls = listOf(
            "https://api.github.com/repos/$repo/releases/latest",
            "https://api.github.com/repos/$repo/releases/tags/latest-apk"
        )
        for (apiUrl in apiUrls) {
            val apiJson = runCatching { fetchTextWithRedirects(apiUrl, acceptJson = true) }.getOrNull() ?: continue
            parseGitHubReleaseJson(apiJson, repo)?.let { return it }
        }
        return null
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

    private fun fetchTextWithRedirects(urlString: String, acceptJson: Boolean = false): String {
        val conn = openRedirectedConnection(urlString, acceptJson)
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

    private fun downloadFileWithRedirects(
        urlString: String,
        target: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) {
        val conn = openRedirectedConnection(urlString, acceptJson = false)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            var lastEmitBytes = 0L
            val buf = ByteArray(16 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitBytes >= 64 * 1024 || (total > 0 && downloaded == total)) {
                            lastEmitBytes = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            onProgress(downloaded, if (total > 0) total else downloaded)
        } finally {
            conn.disconnect()
        }
    }

    private fun openRedirectedConnection(initialUrl: String, acceptJson: Boolean): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 10_000
                readTimeout = 18_000
                setRequestProperty("User-Agent", "WKU-Audit-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
                setRequestProperty("Pragma", "no-cache")
                if (acceptJson) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Empty redirect location")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun currentTimeLabel(): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date())
    }
}

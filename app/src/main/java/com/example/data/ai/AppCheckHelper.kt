package com.example.data.ai

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"

// App Check contract keys. These strings are defined by the Firebase SDK and
// the runtime harness, so do not rename them.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val HARNESS_DEBUG_FLAG_PREFS = "wku_appcheck_harness_flags"
private const val HARNESS_DEBUG_TOKEN_SET_KEY = "harness_debug_token_configured"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

internal const val APP_CHECK_RATE_LIMIT_COOLDOWN_MS = 65_000L
internal const val APP_CHECK_FORCE_REFRESH_MIN_INTERVAL_MS = 60_000L

private val appCheckInstalled = AtomicBoolean(false)
private val tokenMutex = Mutex()
@Volatile
private var cachedSiteKeyStatus: String = "OK"

internal fun isValidRecaptchaSiteKey(siteKey: String): Boolean {
    val trimmed = siteKey.trim()
    if (trimmed.isBlank()) return false
    val lower = trimmed.lowercase(Locale.US)
    return "pending-publish" !in lower && "placeholder" !in lower && "your_" !in lower
}

/**
 * Pure Kotlin helper for classifying Firebase App Check errors vs Gemini API quota errors
 * and computing safe diagnostic codes without leaking secrets.
 */
object AppCheckDiagnostics {
    private val APP_CHECK_CLASS_HINT = "appcheck"
    private val APP_CHECK_PHRASES = listOf(
        "app check",
        "appcheck",
        "attestation",
        "recaptcha",
        "token is invalid",
        "app attestation failed",
        "missing app check",
        "firebaseappcheck",
        "exchangeRecaptchaEnterpriseToken".lowercase(Locale.US)
    )
    private val RATE_LIMIT_PHRASES = listOf(
        "too many attempts",
        "throttl",
        "too many requests"
    )
    private val QUOTA_429_PHRASES = listOf(
        "429",
        "resource_exhausted",
        "resource exhausted",
        "rate limit",
        "rate-limit",
        "quota"
    )
    private val UNVERIFIED_403_PHRASES = listOf(
        "403",
        "permission_denied",
        "permission denied",
        "unauthenticated",
        "401"
    )

    fun causeMessagesLower(e: Throwable): String =
        generateSequence(e) { it.cause }
            .take(6)
            .joinToString(" ") { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
            .lowercase(Locale.US)

    fun isAppCheckTokenError(e: Throwable): Boolean {
        val chain = generateSequence(e) { it.cause }.take(6).toList()
        if (chain.any { it.javaClass.name.contains(APP_CHECK_CLASS_HINT, ignoreCase = true) }) {
            return true
        }
        val msg = causeMessagesLower(e)
        if (APP_CHECK_PHRASES.any { it in msg }) {
            return true
        }
        // Firebase App Check SDK throws generic FirebaseException("Too many attempts.")
        // Only treat "too many attempts" as App Check when not clearly a Gemini model quota error.
        if ("too many attempts" in msg && QUOTA_429_PHRASES.none { it in msg }) {
            return true
        }
        return false
    }

    fun isAppCheckRateLimited(e: Throwable): Boolean {
        if (!isAppCheckTokenError(e)) return false
        val msg = causeMessagesLower(e)
        return RATE_LIMIT_PHRASES.any { it in msg } ||
            (QUOTA_429_PHRASES.any { it in msg } && APP_CHECK_PHRASES.any { it in msg })
    }

    fun isSiteKeyProblem(e: Throwable): Boolean {
        val msg = causeMessagesLower(e)
        return "site key" in msg ||
            "sitekey" in msg ||
            "invalid key" in msg ||
            "pending-publish" in msg ||
            "placeholder" in msg
    }

    fun diagnosticCode(e: Throwable): String {
        val msg = causeMessagesLower(e)
        return when {
            isAppCheckRateLimited(e) -> "AC-429"
            isAppCheckTokenError(e) && isSiteKeyProblem(e) -> "RC-KEY"
            isAppCheckTokenError(e) && "recaptcha" in msg -> "RC-ERR"
            isAppCheckTokenError(e) && UNVERIFIED_403_PHRASES.any { it in msg } -> "AC-403"
            isAppCheckTokenError(e) -> "AC-ERR"
            QUOTA_429_PHRASES.any { it in msg } -> "AI-429"
            UNVERIFIED_403_PHRASES.any { it in msg } -> "AI-403"
            else -> "AI-ERR"
        }
    }
}

internal class AppCheckCooldownTracker(
    private val rateLimitCooldownMs: Long = APP_CHECK_RATE_LIMIT_COOLDOWN_MS,
    private val forceRefreshMinIntervalMs: Long = APP_CHECK_FORCE_REFRESH_MIN_INTERVAL_MS
) {
    private val blockedUntilMs = AtomicLong(0L)
    private val lastRefreshMs = AtomicLong(0L)

    fun remainingRateLimitSeconds(nowMs: Long): Int {
        val remainingMs = blockedUntilMs.get() - nowMs
        if (remainingMs <= 0L) return 0
        return ((remainingMs + 999L) / 1000L).toInt()
    }

    fun recordRateLimit(nowMs: Long) {
        val target = nowMs + rateLimitCooldownMs
        blockedUntilMs.updateAndGet { current -> maxOf(current, target) }
    }

    fun clearRateLimit() {
        blockedUntilMs.set(0L)
    }

    fun canForceRefresh(nowMs: Long): Boolean {
        if (remainingRateLimitSeconds(nowMs) > 0) return false
        val prev = lastRefreshMs.get()
        return prev == 0L || (nowMs - prev) >= forceRefreshMinIntervalMs
    }

    fun recordForceRefreshAttempt(nowMs: Long) {
        lastRefreshMs.set(nowMs)
    }
}

private val cooldownTracker = AppCheckCooldownTracker()

fun appCheckRateLimitRemainingSeconds(): Int =
    cooldownTracker.remainingRateLimitSeconds(System.currentTimeMillis())

fun recordAppCheckRateLimit() {
    cooldownTracker.recordRateLimit(System.currentTimeMillis())
}

fun clearAppCheckRateLimit() {
    cooldownTracker.clearRateLimit()
}

fun canAttemptAppCheckForceRefresh(): Boolean =
    cooldownTracker.canForceRefresh(System.currentTimeMillis())

fun appCheckConfigurationStatus(): String = cachedSiteKeyStatus

@SuppressLint("ApplySharedPref", "DiscouragedApi")
private fun resolveRecaptchaSiteKey(appContext: Context): String {
    val resId = appContext.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appContext.packageName)
    val dynamicValue = if (resId != 0) runCatching { appContext.getString(resId) }.getOrNull().orEmpty() else ""
    if (dynamicValue.isNotBlank()) return dynamicValue.trim()
    return runCatching { appContext.getString(R.string.recaptcha_site_key) }.getOrNull().orEmpty().trim()
}

@SuppressLint("ApplySharedPref", "DiscouragedApi")
private fun installRecaptchaProvider(appContext: Context): Boolean {
    val siteKey = resolveRecaptchaSiteKey(appContext)
    if (!isValidRecaptchaSiteKey(siteKey)) {
        cachedSiteKeyStatus = if (siteKey.isBlank()) "MISSING_KEY" else "PLACEHOLDER_KEY"
        Log.e(TAG, "recaptcha_site_key is missing or placeholder (status=$cachedSiteKeyStatus).")
        return false
    }
    return try {
        val appCheck = FirebaseAppCheck.getInstance()
        // Rely on auto-refresh for valid tokens only — do NOT call getAppCheckToken(false) eagerly
        // during MainActivity.onCreate(), which wastes attestation quota on launches that never open
        // AI Chat and amplifies Firebase's "Too many attempts." backoff on slow networks.
        appCheck.installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey),
            true
        )
        cachedSiteKeyStatus = "OK"
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed (lazy token fetch).")
        }
        true
    } catch (e: Exception) {
        cachedSiteKeyStatus = "INSTALL_FAILED"
        Log.e(TAG, "Failed to install RecaptchaAppCheckProviderFactory", e)
        false
    }
}

private suspend fun fetchAppCheckToken(forceRefresh: Boolean): Result<String> {
    val nowMs = System.currentTimeMillis()
    val remainingSec = cooldownTracker.remainingRateLimitSeconds(nowMs)
    if (remainingSec > 0) {
        return Result.failure(
            IllegalStateException("App Check rate-limit cooldown active (${remainingSec}s remaining).")
        )
    }
    if (forceRefresh && !cooldownTracker.canForceRefresh(nowMs)) {
        return Result.failure(
            IllegalStateException("App Check forced refresh skipped due to cooldown.")
        )
    }
    return tokenMutex.withLock {
        val lockedNowMs = System.currentTimeMillis()
        val lockedRemainingSec = cooldownTracker.remainingRateLimitSeconds(lockedNowMs)
        if (lockedRemainingSec > 0) {
            return@withLock Result.failure(
                IllegalStateException("App Check rate-limit cooldown active (${lockedRemainingSec}s remaining).")
            )
        }
        if (forceRefresh) {
            if (!cooldownTracker.canForceRefresh(lockedNowMs)) {
                return@withLock Result.failure(
                    IllegalStateException("App Check forced refresh skipped due to cooldown.")
                )
            }
            cooldownTracker.recordForceRefreshAttempt(lockedNowMs)
        }
        try {
            suspendCancellableCoroutine<Result<String>> { cont ->
                val appCheck = FirebaseAppCheck.getInstance()
                appCheck.getAppCheckToken(forceRefresh)
                    .addOnSuccessListener { result ->
                        cooldownTracker.clearRateLimit()
                        if (cont.isActive) {
                            cont.resume(Result.success(result.token))
                        }
                    }
                    .addOnFailureListener { err ->
                        if (AppCheckDiagnostics.isAppCheckRateLimited(err)) {
                            cooldownTracker.recordRateLimit(System.currentTimeMillis())
                        }
                        Log.w(
                            TAG,
                            "App Check token fetch failed (force=$forceRefresh, code=${AppCheckDiagnostics.diagnosticCode(err)}): ${err.message}",
                            err
                        )
                        if (cont.isActive) {
                            cont.resume(Result.failure(err))
                        }
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (AppCheckDiagnostics.isAppCheckRateLimited(e)) {
                cooldownTracker.recordRateLimit(System.currentTimeMillis())
            }
            Log.e(TAG, "Exception while fetching App Check token (force=$forceRefresh)", e)
            Result.failure(e)
        }
    }
}

/**
 * Returns a cached valid App Check token or fetches one once (single-flight, cooldown-protected).
 */
suspend fun ensureAppCheckTokenReady(): Result<String> = fetchAppCheckToken(forceRefresh = false)

/**
 * Forces a single fresh App Check token fetch guarded by single-flight deduplication and cooldown
 * so recovery attempts never spam Firebase App Check into a "Too many attempts." lockout.
 */
suspend fun forceRefreshAppCheckToken(): Result<String> = fetchAppCheckToken(forceRefresh = true)

@SuppressLint("ApplySharedPref", "DiscouragedApi")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext
        val debugToken = if (BuildConfig.DEBUG) intent?.getStringExtra(DEBUG_TOKEN_EXTRA) else null
        if (appCheckInstalled.get() && debugToken.isNullOrEmpty()) {
            return
        }

        // 1. Ensure FirebaseApp is initialized
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            Log.w(TAG, "FirebaseApp not initialized (missing google-services.json). Skipping App Check setup.")
            return
        }

        val appCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugStorePrefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // 2. Debug: Check for harness-injected debug token from Intent extra
            if (!debugToken.isNullOrEmpty()) {
                // CRITICAL: MUST use commit = true instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                if (debugStorePrefs.getString(DEBUG_SECRET_KEY, null) != debugToken) {
                    debugStorePrefs.edit(commit = true) {
                        putString(DEBUG_SECRET_KEY, debugToken)
                    }
                }
                Log.d(TAG, "App Check debug secret configured successfully.")
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheckInstalled.set(true)
                cachedSiteKeyStatus = "OK"
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
                val flagPrefs = appContext.getSharedPreferences(HARNESS_DEBUG_FLAG_PREFS, Context.MODE_PRIVATE)
                if (!flagPrefs.getBoolean(HARNESS_DEBUG_TOKEN_SET_KEY, false)) {
                    flagPrefs.edit {
                        putBoolean(HARNESS_DEBUG_TOKEN_SET_KEY, true)
                    }
                }
            } else {
                val flagPrefs = appContext.getSharedPreferences(HARNESS_DEBUG_FLAG_PREFS, Context.MODE_PRIVATE)
                if (
                    flagPrefs.getBoolean(HARNESS_DEBUG_TOKEN_SET_KEY, false) &&
                    !debugStorePrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
                ) {
                    // Warm relaunch inside emulator/harness where a registered debug token was previously saved
                    if (!appCheckInstalled.get()) {
                        appCheck.installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance()
                        )
                        appCheckInstalled.set(true)
                        cachedSiteKeyStatus = "OK"
                        Log.d(TAG, "DebugAppCheckProviderFactory installed from persisted harness token.")
                    }
                } else {
                    // Standalone debug APK on a real phone (no harness debug token):
                    // Use provisioned reCAPTCHA Enterprise attestation so Firebase AI Logic accepts the token
                    // instead of DebugAppCheckProviderFactory generating an unregistered random UUID.
                    if (!appCheckInstalled.get()) {
                        if (installRecaptchaProvider(appContext)) {
                            appCheckInstalled.set(true)
                        } else if (!isValidRecaptchaSiteKey(resolveRecaptchaSiteKey(appContext))) {
                            appCheck.installAppCheckProviderFactory(
                                DebugAppCheckProviderFactory.getInstance(),
                                true
                            )
                            appCheckInstalled.set(true)
                            Log.w(TAG, "Fell back to DebugAppCheckProviderFactory (missing/placeholder recaptcha_site_key).")
                        }
                    }
                }
            }
        } else {
            // 3. Release: Look up recaptcha_site_key safely without throwing Resources.NotFoundException
            if (!appCheckInstalled.get() && installRecaptchaProvider(appContext)) {
                appCheckInstalled.set(true)
            }
        }
    } catch (e: Exception) {
        // Log explicitly to keep App Check attestation failures visible
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

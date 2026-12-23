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
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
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

private val appCheckInstalled = AtomicBoolean(false)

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
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key string resource is missing or blank.")
        return false
    }
    return try {
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey),
            true
        )
        appCheck.setTokenAutoRefreshEnabled(true)
        // Pre-warm reCAPTCHA Enterprise attestation in the background so first AI call has a ready token
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { token ->
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Recaptcha App Check token pre-warmed (exp=${token.expireTimeMillis}).")
                }
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "Recaptcha App Check pre-warm deferred: ${err.message}")
            }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        }
        true
    } catch (e: Exception) {
        Log.e(TAG, "Failed to install RecaptchaAppCheckProviderFactory", e)
        false
    }
}

/**
 * Ensures an App Check token is available (returning cached token immediately if valid,
 * or fetching one asynchronously on cold start) before calling Firebase AI Logic.
 */
suspend fun ensureAppCheckTokenReady(): Result<String> = suspendCancellableCoroutine { cont ->
    try {
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { result ->
                if (cont.isActive) {
                    cont.resume(Result.success(result.token))
                }
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "App Check token readiness fetch failed: ${err.message}", err)
                if (cont.isActive) {
                    cont.resume(Result.failure(err))
                }
            }
    } catch (e: Exception) {
        Log.e(TAG, "Exception while checking App Check token readiness", e)
        if (cont.isActive) {
            cont.resume(Result.failure(e))
        }
    }
}

/**
 * Forces a fresh App Check token fetch (used to recover from transient cold-start
 * or expired attestation tokens before retrying a Firebase AI Logic call).
 */
suspend fun forceRefreshAppCheckToken(): Result<String> = suspendCancellableCoroutine { cont ->
    try {
        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)
        appCheck.getAppCheckToken(true)
            .addOnSuccessListener { result ->
                if (cont.isActive) {
                    cont.resume(Result.success(result.token))
                }
            }
            .addOnFailureListener { err ->
                Log.w(TAG, "Forced App Check token refresh failed: ${err.message}", err)
                if (cont.isActive) {
                    cont.resume(Result.failure(err))
                }
            }
    } catch (e: Exception) {
        Log.e(TAG, "Exception while refreshing App Check token", e)
        if (cont.isActive) {
            cont.resume(Result.failure(e))
        }
    }
}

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
                        Log.d(TAG, "DebugAppCheckProviderFactory installed from persisted harness token.")
                    }
                } else {
                    // Standalone debug APK on a real phone (no harness debug token):
                    // Use provisioned reCAPTCHA Enterprise attestation so Firebase AI Logic accepts the token
                    // instead of DebugAppCheckProviderFactory generating an unregistered random UUID.
                    if (!appCheckInstalled.get()) {
                        if (installRecaptchaProvider(appContext)) {
                            appCheckInstalled.set(true)
                        } else if (resolveRecaptchaSiteKey(appContext).isBlank()) {
                            appCheck.installAppCheckProviderFactory(
                                DebugAppCheckProviderFactory.getInstance(),
                                true
                            )
                            appCheckInstalled.set(true)
                            Log.w(TAG, "Fell back to DebugAppCheckProviderFactory (missing recaptcha_site_key).")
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

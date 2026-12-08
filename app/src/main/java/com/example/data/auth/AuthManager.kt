package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.security.MessageDigest
import java.util.Locale

private const val TAG = "Auth"

data class PendingSignUpProfile(
    val email: String,
    val fullName: String,
    val phone: String,
    val sex: String,
    val idNumber: String
)

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    trySend(currentUser)
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Native Google Sign-In authentication manager backed exclusively by Firebase Auth
 * and Jetpack Credential Manager (`GetSignInWithGoogleOption` / `GetGoogleIdOption`).
 */
object AuthManager {

    private const val AUTO_SIGN_IN_TIMEOUT_MS = 2_200L
    private const val INTERACTIVE_PICKER_TIMEOUT_MS = 90_000L
    private const val FALLBACK_PICKER_TIMEOUT_MS = 20_000L

    @Volatile
    var pendingSignUpProfile: PendingSignUpProfile? = null

    @Volatile
    var skipNextAutoSignIn: Boolean = false

    @Volatile
    private var cachedWebClientId: String? = null

    // Matches the active repository signing key (debug.keystore)
    const val EXPECTED_FIREBASE_SHA1 = "73:11:2B:D5:D5:86:43:A1:9C:C2:E2:A8:51:B9:7E:A6:68:71:EA:13"
    private val KNOWN_FIREBASE_SHA1S = setOf(
        EXPECTED_FIREBASE_SHA1,
        "B4:F5:64:B3:BE:FA:5D:AE:4C:FF:21:3F:08:CD:2E:F2:42:09:FE:FA",
        "95:9F:B5:BB:99:E0:CC:27:D7:00:C6:64:29:EC:8A:E7:4A:80:23:19"
    )

    fun getCredentialManagerOrNull(context: Context): CredentialManager? {
        return try {
            val host = context.findActivity() ?: context.applicationContext
            CredentialManager.create(host)
        } catch (e: Exception) {
            Log.w(TAG, "CredentialManager unavailable on this device: ${e.message}")
            null
        } catch (e: LinkageError) {
            Log.w(TAG, "CredentialManager linkage unavailable on this device: ${e.message}")
            null
        }
    }

    internal fun getFirebaseAuthOrNull(context: Context? = null): FirebaseAuth? {
        return runCatching {
            if (context != null) {
                val appContext = context.applicationContext
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                }
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    return null
                }
            }
            Firebase.auth
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getInstalledApkDigest(context: Context, algorithm: String): String? = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            } else {
                null
            }
        } else {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance(algorithm).digest(certBytes)
        digest.joinToString(":") { String.format(Locale.US, "%02X", it) }
    }.getOrNull()

    fun getInstalledApkSha1(context: Context): String? = getInstalledApkDigest(context, "SHA-1")

    fun isApkSha1MatchingFirebase(context: Context): Pair<Boolean, String?> {
        val actual = getInstalledApkSha1(context) ?: return true to null
        val matches = KNOWN_FIREBASE_SHA1S.any { it.equals(actual, ignoreCase = true) }
        return matches to actual
    }

    private fun resolveDefaultWebClientId(context: Context): String? {
        cachedWebClientId?.let { return it }
        return runCatching { context.getString(R.string.default_web_client_id) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.also { cachedWebClientId = it }
    }

    internal fun classifyAuthErrorAmharic(error: Throwable?): String {
        if (error == null) {
            return "በጎግል መግባት አልተሳካም። እባክዎ እንደገና ይሞክሩ።"
        }
        if (error is TimeoutCancellationException) {
            return "የመግቢያው ምላሽ ዘግይቷል። እባክዎ የኢንተርኔት ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።"
        }
        if (error is FirebaseAuthException) {
            return when (error.errorCode) {
                "ERROR_NETWORK_REQUEST_FAILED" ->
                    "የኢንተርኔት ግንኙነት ችግር አጋጥሟል። ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።"
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "በFirebase ውስጥ የጎግል መግቢያ አገልግሎት ገና አልበራም።"
                "ERROR_USER_DISABLED" ->
                    "ይህ የጎግል መለያ በአስተዳዳሪው ታግዷል።"
                "ERROR_MISSING_ACTIVITY" ->
                    "የመግቢያ መስኮቱን መክፈት አልተቻለም። እባክዎ እንደገና ይሞክሩ።"
                else -> {
                    val detail = error.localizedMessage.orEmpty()
                    if (detail.contains("network", ignoreCase = true)) {
                        "የኢንተርኔት ግንኙነት ችግር አጋጥሟል። ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።"
                    } else {
                        "በጎግል መግባት አልተሳካም (${error.errorCode})። እባክዎ እንደገና ይሞክሩ።"
                    }
                }
            }
        }
        val msg = error.localizedMessage.orEmpty()
        return when {
            msg.contains("network", ignoreCase = true) ||
                msg.contains("unable to resolve host", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ->
                "የኢንተርኔት ግንኙነት ችግር አጋጥሟል። ግንኙነትዎን አረጋግጠው እንደገና ይሞክሩ።"
            error is NoCredentialException || msg.contains("no credentials", ignoreCase = true) ->
                "በስልኩ ላይ የጎግል መለያ አልተገኘም። እባክዎ በስልክዎ ቅንብሮች ውስጥ የጎግል መለያ አክለው እንደገና ይሞክሩ።"
            error is GetCredentialProviderConfigurationException ||
                error is GetCredentialUnsupportedException ||
                msg.contains("provider", ignoreCase = true) ->
                "የGoogle Play አገልግሎት የጎግል መግቢያ መምረጫ አልተከፈተም። እባክዎ Google Play Services ማዘመኑን አረጋግጠው እንደገና ይሞክሩ።"
            else ->
                "በጎግል መግባት አልተሳካም (${error.javaClass.simpleName})። እባክዎ እንደገና ይሞክሩ።"
        }
    }

    /**
     * Silent auto sign-in using GetGoogleIdOption (1 option per GetCredentialRequest).
     */
    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager?,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ): Job? {
        val auth = getFirebaseAuthOrNull(context) ?: run {
            onUnauthenticated()
            return null
        }
        if (runCatching { auth.currentUser }.getOrNull() != null) {
            onAuthSuccess()
            return null
        }
        if (skipNextAutoSignIn || credentialManager == null) {
            onUnauthenticated()
            return null
        }
        val clientId = resolveDefaultWebClientId(context) ?: run {
            onUnauthenticated()
            return null
        }
        val activity = context.findActivity()
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
            onUnauthenticated()
            return null
        }
        val credentialContext = activity ?: context
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return scope.launch {
            try {
                val cred = withTimeout(AUTO_SIGN_IN_TIMEOUT_MS) {
                    credentialManager.getCredential(credentialContext, request).credential
                }
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    if (token.isBlank()) {
                        onUnauthenticated()
                        return@launch
                    }
                    withContext(Dispatchers.IO) {
                        auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(token, null)
                        ).await()
                    }
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    onUnauthenticated()
                } else {
                    throw e
                }
            } catch (_: Exception) {
                onUnauthenticated()
            } catch (_: LinkageError) {
                onUnauthenticated()
            }
        }
    }

    /**
     * Interactive native Google Sign-In using Jetpack Credential Manager (`GetSignInWithGoogleOption`).
     * Uses one credential option per GetCredentialRequest for Android API 36 safety.
     */
    fun signInInteractive(
        context: Context,
        credentialManager: CredentialManager?,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: (reason: String?, mismatchedApkSha1: String?) -> Unit
    ): Job? {
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onAuthError("የመግቢያ መስኮቱን መክፈት አልተቻለም። እባክዎ መተግበሪያውን እንደገና ከፍተው ይሞክሩ።")
            return null
        }
        val auth = getFirebaseAuthOrNull(context) ?: run {
            onAuthError("የFirebase ማዋቀሪያ በዚህ ግንባታ ውስጥ አልተገኘም።")
            return null
        }

        val clientId = resolveDefaultWebClientId(context)
        if (credentialManager == null || clientId.isNullOrBlank()) {
            onAuthError("የGoogle Play የመግቢያ አገልግሎት በዚህ መሣሪያ ላይ አልተገኘም። እባክዎ Google Play Services ማዘመኑን ያረጋግጡ።")
            return null
        }

        skipNextAutoSignIn = false
        return scope.launch {
            try {
                if (runCatching { auth.currentUser }.getOrNull() != null) {
                    runCatching { auth.signOut() }
                }

                val cred = try {
                    val primaryOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                    val primaryRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(primaryOption)
                        .build()
                    withTimeout(INTERACTIVE_PICKER_TIMEOUT_MS) {
                        credentialManager.getCredential(activity, primaryRequest).credential
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GetCredentialCancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    Log.w(
                        TAG,
                        "Primary GetSignInWithGoogleOption failed (${primaryErr.javaClass.simpleName}: ${primaryErr.message})"
                    )
                    if (primaryErr is NoCredentialException ||
                        primaryErr is GetCredentialProviderConfigurationException ||
                        primaryErr is GetCredentialUnsupportedException ||
                        primaryErr is SecurityException
                    ) {
                        throw primaryErr
                    }
                    val fallbackOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(clientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(fallbackOption)
                        .build()
                    withTimeout(FALLBACK_PICKER_TIMEOUT_MS) {
                        credentialManager.getCredential(activity, fallbackRequest).credential
                    }
                }

                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    if (token.isBlank()) {
                        onAuthError("ከጎግል የተገኘው መለያ ትክክለኛ አይደለም። እባክዎ እንደገና ይሞክሩ።")
                        return@launch
                    }
                    withContext(Dispatchers.IO) {
                        auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(token, null)
                        ).await()
                    }
                    onAuthSuccess()
                } else {
                    onAuthError("ያልተጠበቀ የጎግል መለያ መረጃ ተገኝቷል። እባክዎ እንደገና ይሞክሩ።")
                }
            } catch (e: GetCredentialCancellationException) {
                val (matches, actualSha1) = withContext(Dispatchers.IO) {
                    isApkSha1MatchingFirebase(context)
                }
                Log.w(TAG, "Google Sign-In cancelled by user (sha1Matches=$matches, apkSha1=$actualSha1): ${e.message}")
                onAuthCancelled(e.localizedMessage, if (matches) null else actualSha1)
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    Log.w(TAG, "CredentialManager timed out", e)
                    onAuthError(classifyAuthErrorAmharic(e))
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(classifyAuthErrorAmharic(e))
            } catch (e: LinkageError) {
                Log.e(TAG, "CredentialManager linkage error", e)
                onAuthError(classifyAuthErrorAmharic(e))
            }
        }
    }

    /**
     * Instant sign-out: clears Firebase session immediately and clears Credential Manager state
     * asynchronously off the main thread so switching accounts feels instantaneous.
     */
    fun signOut(
        credentialManager: CredentialManager?,
        scope: CoroutineScope,
        context: Context? = null,
        onComplete: () -> Unit = {}
    ) {
        pendingSignUpProfile = null
        skipNextAutoSignIn = true
        runCatching { getFirebaseAuthOrNull(context)?.signOut() }
        onComplete()
        if (credentialManager != null) {
            scope.launch(Dispatchers.IO + NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                }
            }
        }
    }
}

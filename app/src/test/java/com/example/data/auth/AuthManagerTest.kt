package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthManagerTest {

    @Test
    fun classifyAuthErrorAmharic_mapsCredentialAndNetworkFailuresCleanlyWithoutBrowserHints() {
        val networkMsg = AuthManager.classifyAuthErrorAmharic(IllegalStateException("Network error: Unable to resolve host"))
        assertTrue(networkMsg.contains("ኢንተርኔት"))

        val noCredMsg = AuthManager.classifyAuthErrorAmharic(NoCredentialException())
        assertTrue(noCredMsg.contains("የጎግል መለያ"))
        assertFalse(noCredMsg.contains("በአሳሽ"))

        val providerMsg = AuthManager.classifyAuthErrorAmharic(GetCredentialProviderConfigurationException())
        assertTrue(providerMsg.contains("Google Play"))
        assertFalse(providerMsg.contains("በአሳሽ"))

        val unsupportedMsg = AuthManager.classifyAuthErrorAmharic(GetCredentialUnsupportedException())
        assertTrue(unsupportedMsg.contains("Google Play"))
    }

    @Test
    fun findActivity_unwrapsNestedContextWrappersSafely() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrapped = ContextWrapper(ContextWrapper(activity))
        assertSame(activity, wrapped.findActivity())

        val appCtx = ApplicationProvider.getApplicationContext<Context>()
        assertNull(appCtx.findActivity())
    }

    @Test
    fun signInInteractive_outsideActivityReportsFriendlyErrorWithoutCrashing() = runTest {
        val appCtx = ApplicationProvider.getApplicationContext<Context>()
        var capturedError: String? = null
        val job = AuthManager.signInInteractive(
            context = appCtx,
            credentialManager = null,
            scope = this,
            onAuthSuccess = {},
            onAuthError = { capturedError = it },
            onAuthCancelled = { _, _ -> }
        )
        assertNull(job)
        assertNotNull(capturedError)
    }

    @Test
    fun expectedFirebaseSha1_matchesRepoDebugKeystore() {
        assertEquals(
            "73:11:2B:D5:D5:86:43:A1:9C:C2:E2:A8:51:B9:7E:A6:68:71:EA:13",
            AuthManager.EXPECTED_FIREBASE_SHA1
        )
    }
}

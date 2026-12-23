package com.example.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckDiagnosticsTest {

    @Test
    fun geminiQuotaErrorIsNotMisclassifiedAsAppCheck() {
        val quotaError = RuntimeException("HTTP 429 RESOURCE_EXHAUSTED: Quota exceeded for model")
        assertFalse(AppCheckDiagnostics.isAppCheckTokenError(quotaError))
        assertFalse(AppCheckDiagnostics.isAppCheckRateLimited(quotaError))
        assertEquals("AI-429", AppCheckDiagnostics.diagnosticCode(quotaError))
    }

    @Test
    fun geminiQuotaWithTooManyAttemptsIsNotAppCheck() {
        val quotaError = RuntimeException("429 Too many attempts - quota rate limit reached")
        assertFalse(AppCheckDiagnostics.isAppCheckTokenError(quotaError))
        assertFalse(AppCheckDiagnostics.isAppCheckRateLimited(quotaError))
        assertEquals("AI-429", AppCheckDiagnostics.diagnosticCode(quotaError))
    }

    @Test
    fun appCheckTooManyAttemptsIsClassifiedAsRateLimited() {
        val appCheckThrottle = RuntimeException("Too many attempts.")
        assertTrue(AppCheckDiagnostics.isAppCheckTokenError(appCheckThrottle))
        assertTrue(AppCheckDiagnostics.isAppCheckRateLimited(appCheckThrottle))
        assertEquals("AC-429", AppCheckDiagnostics.diagnosticCode(appCheckThrottle))
    }

    @Test
    fun appCheck403AndRecaptchaErrorsProduceDistinctDiagnosticCodes() {
        val rejected = RuntimeException("403 App attestation failed: App Check token is invalid")
        assertTrue(AppCheckDiagnostics.isAppCheckTokenError(rejected))
        assertFalse(AppCheckDiagnostics.isAppCheckRateLimited(rejected))
        assertEquals("AC-403", AppCheckDiagnostics.diagnosticCode(rejected))

        val badKey = RuntimeException("reCAPTCHA invalid site key configured")
        assertTrue(AppCheckDiagnostics.isAppCheckTokenError(badKey))
        assertTrue(AppCheckDiagnostics.isSiteKeyProblem(badKey))
        assertEquals("RC-KEY", AppCheckDiagnostics.diagnosticCode(badKey))

        val recaptchaOther = RuntimeException("reCAPTCHA initialization failed")
        assertTrue(AppCheckDiagnostics.isAppCheckTokenError(recaptchaOther))
        assertEquals("RC-ERR", AppCheckDiagnostics.diagnosticCode(recaptchaOther))
    }

    @Test
    fun cooldownTrackerEnforcesRateLimitAndForceRefreshSpacing() {
        val tracker = AppCheckCooldownTracker(
            rateLimitCooldownMs = 65_000L,
            forceRefreshMinIntervalMs = 60_000L
        )
        assertEquals(0, tracker.remainingRateLimitSeconds(1_000L))
        assertTrue(tracker.canForceRefresh(1_000L))

        tracker.recordForceRefreshAttempt(1_000L)
        assertFalse(tracker.canForceRefresh(30_000L))
        assertTrue(tracker.canForceRefresh(61_000L))

        tracker.recordRateLimit(61_000L)
        assertEquals(65, tracker.remainingRateLimitSeconds(61_000L))
        assertEquals(1, tracker.remainingRateLimitSeconds(125_500L))
        assertFalse(tracker.canForceRefresh(90_000L))

        tracker.clearRateLimit()
        assertEquals(0, tracker.remainingRateLimitSeconds(90_000L))
        assertTrue(tracker.canForceRefresh(90_000L))
    }

    @Test
    fun siteKeyValidatorRejectsPlaceholdersAndAcceptsRealKeys() {
        assertFalse(isValidRecaptchaSiteKey(""))
        assertFalse(isValidRecaptchaSiteKey("   "))
        assertFalse(isValidRecaptchaSiteKey("recaptcha-site-key-pending-publish"))
        assertFalse(isValidRecaptchaSiteKey("YOUR_RECAPTCHA_ENTERPRISE_SITE_KEY"))
        assertTrue(isValidRecaptchaSiteKey("6LcYK0IuAAAAAORy2Q5MgnVKFwAzQlrxzuqDHdWq"))
    }
}

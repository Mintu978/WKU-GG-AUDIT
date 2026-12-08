package com.example.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {
    @Test
    fun normalizeGitHubRepo_handlesSlugAndUrls() {
        assertEquals("myorg/wku-audit", AppUpdateManager.normalizeGitHubRepo("myorg/wku-audit"))
        assertEquals("myorg/wku-audit", AppUpdateManager.normalizeGitHubRepo("https://github.com/myorg/wku-audit"))
        assertEquals("myorg/wku-audit", AppUpdateManager.normalizeGitHubRepo("https://github.com/myorg/wku-audit.git"))
        assertEquals("myorg/wku-audit", AppUpdateManager.normalizeGitHubRepo("https://github.com/myorg/wku-audit/releases"))
        assertEquals("", AppUpdateManager.normalizeGitHubRepo("invalid"))
        assertEquals("", AppUpdateManager.normalizeGitHubRepo("   "))
    }

    @Test
    fun installedVersionCode_isMonotonicAndBelowCiRange() {
        assertTrue(AppUpdateManager.installedVersionCode() >= 50_000)
        assertTrue(AppUpdateManager.installedVersionCode() < 100_000)
        assertTrue(AppUpdateManager.installedVersionName().isNotBlank())
    }

    @Test
    fun isUpdateNewer_detectsHigherVersionCodeAndNewCommitSha() {
        val ciUpdate = AppUpdateInfo(
            versionCode = 100_001,
            versionName = "1.0.1",
            apkUrl = "https://github.com/myorg/wku-audit/releases/download/latest-apk/WKU-Audit.apk",
            commitSha = "abc1234"
        )
        assertTrue(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 50_001, currentCommitSha = ""))
        assertFalse(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_001, currentCommitSha = "abc1234"))
        assertTrue(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_001, currentCommitSha = "def5678"))
        assertFalse(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_002, currentCommitSha = "def5678"))
    }
}

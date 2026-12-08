package com.example.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
            apkUrl = "https://github.com/myorg/wku-audit/releases/download/v1.0.1/WKU-Audit-v1.0.1.apk",
            commitSha = "abc1234"
        )
        assertTrue(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 50_001, currentCommitSha = ""))
        assertFalse(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_001, currentCommitSha = "abc1234"))
        assertTrue(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_001, currentCommitSha = "def5678"))
        assertFalse(AppUpdateManager.isUpdateNewer(ciUpdate, currentCode = 100_002, currentCommitSha = "def5678"))
    }

    @Test
    fun parseVersionManifestJson_parsesVersionedReleaseAsset() {
        val json = """
            {
              "versionCode": 100042,
              "versionName": "1.0.42",
              "tagName": "v1.0.42",
              "commitSha": "9f8e7d6c5b4a",
              "apkUrl": "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.42/WKU-Audit-v1.0.42.apk",
              "sha1": "73:11:2B:D5:D5:86:43:A1:9C:C2:E2:A8:51:B9:7E:A6:68:71:EA:13",
              "apkSizeBytes": 24500000,
              "releaseNotes": "Fix login and auto updates",
              "publishedAt": "2026-12-08T18:00:00Z"
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseVersionManifestJson(json, "Mintu978/WKU-GG-AUDIT")
        assertNotNull(parsed)
        assertEquals(100_042, parsed!!.versionCode)
        assertEquals("1.0.42", parsed.versionName)
        assertEquals("9f8e7d6c5b4a", parsed.commitSha)
        assertEquals(
            "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.42/WKU-Audit-v1.0.42.apk",
            parsed.apkUrl
        )
        assertEquals(24_500_000L, parsed.apkSizeBytes)
        assertTrue(AppUpdateManager.isUpdateNewer(parsed, currentCode = 100_041, currentCommitSha = "oldsha"))
    }

    @Test
    fun parseGitHubReleaseJson_parsesVersionedTagAndApkAssetWithoutManifest() {
        val json = """
            {
              "tag_name": "v1.0.43",
              "name": "WKU Audit v1.0.43 (Build 100043)",
              "body": "## WKU Audit v1.0.43 (build `100043`)\n- Automated release",
              "target_commitish": "a1b2c3d4",
              "published_at": "2026-12-08T19:00:00Z",
              "assets": [
                {
                  "name": "WKU-Audit-v1.0.43.apk",
                  "size": 25123456,
                  "browser_download_url": "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.43/WKU-Audit-v1.0.43.apk",
                  "updated_at": "2026-12-08T19:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseGitHubReleaseJson(json, "Mintu978/WKU-GG-AUDIT")
        assertNotNull(parsed)
        assertEquals(100_043, parsed!!.versionCode)
        assertEquals("1.0.43", parsed.versionName)
        assertEquals(
            "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.43/WKU-Audit-v1.0.43.apk",
            parsed.apkUrl
        )
        assertEquals(25_123_456L, parsed.apkSizeBytes)
    }

    @Test
    fun parseGitHubReleaseJson_ignoresDraftPrereleaseAndIncompleteReleases() {
        val draftRelease = """
            {
              "tag_name": "v1.0.44",
              "draft": true,
              "prerelease": false,
              "assets": [
                {
                  "name": "WKU-Audit-v1.0.44.apk",
                  "state": "uploaded",
                  "size": 25000000,
                  "browser_download_url": "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.44/WKU-Audit-v1.0.44.apk"
                }
              ]
            }
        """.trimIndent()
        org.junit.Assert.assertNull(AppUpdateManager.parseGitHubReleaseJson(draftRelease, "Mintu978/WKU-GG-AUDIT"))

        val incompleteAssetRelease = """
            {
              "tag_name": "v1.0.45",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "WKU-Audit-v1.0.45.apk",
                  "state": "starter",
                  "size": 0,
                  "browser_download_url": "https://github.com/Mintu978/WKU-GG-AUDIT/releases/download/v1.0.45/WKU-Audit-v1.0.45.apk"
                }
              ]
            }
        """.trimIndent()
        org.junit.Assert.assertNull(AppUpdateManager.parseGitHubReleaseJson(incompleteAssetRelease, "Mintu978/WKU-GG-AUDIT"))

        val invalidManifest = """{"versionCode": 0, "apkUrl": "not-a-url"}"""
        org.junit.Assert.assertNull(AppUpdateManager.parseVersionManifestJson(invalidManifest, "Mintu978/WKU-GG-AUDIT"))
    }
}

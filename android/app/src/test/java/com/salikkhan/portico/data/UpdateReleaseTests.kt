package com.salikkhan.portico.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateReleaseTests {
    private val json = """
        {
          "tag_name": "v1.2.3",
          "name": "Portico 1.2.3",
          "body": "# Highlights\n\n- Faster startup\n\nSee [the guide](https://example.com/guide).",
          "published_at": "2026-12-01T10:00:00Z",
          "html_url": "https://github.com/0xSalik/portico/releases/tag/v1.2.3",
          "assets": [
            {
              "name": "Portico-1.2.3.ipa",
              "browser_download_url": "https://example.com/Portico-1.2.3.ipa",
              "size": 123
            },
            {
              "name": "Portico-1.2.3-android.apk",
              "browser_download_url": "https://example.com/Portico-1.2.3-android.apk",
              "size": 456
            },
            {
              "name": "Portico-1.2.3-android.apk.sha256",
              "browser_download_url": "https://example.com/Portico-1.2.3-android.apk.sha256",
              "size": 92
            }
          ]
        }
    """.trimIndent()

    @Test
    fun releaseParsingPicksTheAndroidApkAndChecksum() {
        val release = GitHubUpdateClient.parseRelease(json)
        assertEquals("v1.2.3", release.tagName)
        assertEquals("1.2.3", release.versionName)
        assertEquals("Portico-1.2.3-android.apk", release.apkAsset.name)
        assertEquals(456L, release.apkAsset.sizeBytes)
        assertNotNull(release.sha256Asset)
        assertEquals("Portico-1.2.3-android.apk.sha256", release.sha256Asset!!.name)
    }

    @Test
    fun versionComparisonUsesNumericSegments() {
        assertTrue(GitHubUpdateClient.isNewer("v1.1.0", "1.0.9"))
        assertTrue(GitHubUpdateClient.isNewer("v1.1.0", "1.0.0"))
        assertTrue(GitHubUpdateClient.isNewer("v2.0.0", "1.9.9"))
        assertFalse(GitHubUpdateClient.isNewer("v1.1.0", "1.1.0"))
        assertFalse(GitHubUpdateClient.isNewer("v1.0.0", "1.1.0"))
        assertFalse(GitHubUpdateClient.isNewer("v1.1", "1.1.0"))
        assertEquals(0, GitHubUpdateClient.compareVersions("v1.1.0", "1.1"))
    }

    @Test
    fun checksumParsingTakesTheFirstHash() {
        val hash = "a".repeat(64)
        assertEquals(hash, GitHubUpdateClient.parseSha256("$hash  file.apk"))
        assertEquals(null, GitHubUpdateClient.parseSha256("no hash here"))
    }

    @Test
    fun changelogKeepsHeadingsBulletsAndCode() {
        val blocks = GitHubUpdateClient.parseChangelog(
            """
            # Highlights

            Intro **bold** text.

            - First change
            * Second change
            1. Third change

            [Read the guide](https://example.com)

            ```
            adb install app.apk
            ```
            """.trimIndent(),
        )
        assertEquals(ChangelogBlock.Heading("Highlights", 1), blocks[0])
        assertEquals(ChangelogBlock.Paragraph("Intro bold text."), blocks[1])
        assertEquals(ChangelogBlock.Bullet("First change"), blocks[2])
        assertEquals(ChangelogBlock.Bullet("Second change"), blocks[3])
        assertEquals(ChangelogBlock.Bullet("Third change"), blocks[4])
        assertEquals(ChangelogBlock.Paragraph("Read the guide"), blocks[5])
        assertEquals(ChangelogBlock.Code("adb install app.apk"), blocks[6])
    }

    @Test
    fun promptSuppressionHonoursVersionAndForeverChoices() {
        assertTrue(UpdatePreferences.shouldPrompt("v1.2.0", null, false, false))
        assertFalse(UpdatePreferences.shouldPrompt("v1.2.0", "v1.2.0", false, false))
        assertTrue(UpdatePreferences.shouldPrompt("v1.2.1", "v1.2.0", false, false))
        assertFalse(UpdatePreferences.shouldPrompt("v1.2.0", null, true, false))
        assertFalse(UpdatePreferences.shouldPrompt("v1.2.0", null, false, true))
    }
}

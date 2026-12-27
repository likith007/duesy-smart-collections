package com.example.duewhatsapp

import com.example.duewhatsapp.util.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun canonicalReleaseDownloadUrlsAreAllowed() {
        assertTrue(
            UpdateChecker.isAllowedDownloadUrl(
                "https://github.com/likith007/duesy-smart-collections/releases/download/v2.8.0/Duesy-v2.8.0.apk",
            ),
        )
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/123/456"))
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://github-releases.githubusercontent.com/123/456"))
    }

    @Test
    fun untrustedSchemesHostsAndPathsAreRejected() {
        assertFalse(
            UpdateChecker.isAllowedDownloadUrl("http://github.com/likith007/duesy-smart-collections/releases/download/v2.8.0/a.apk"),
        )
        assertFalse(
            UpdateChecker.isAllowedDownloadUrl("https://evil.example.com/likith007/duesy-smart-collections/releases/download/v2.8.0/a.apk"),
        )
        assertFalse(
            UpdateChecker.isAllowedDownloadUrl(
                "https://github.com.evil.example/likith007/duesy-smart-collections/releases/download/v2.8.0/a.apk",
            ),
        )
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://github.com/other/repo/releases/download/v2/a.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://github.com/likith007/duesy-smart-collections/releases/tag/v2.8.0"))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://github.com/likith007/duesy-smart-collections/releases/download-evil/a.apk"))
        assertFalse(
            UpdateChecker.isAllowedDownloadUrl("https://user@github.com/likith007/duesy-smart-collections/releases/download/v2/a.apk"),
        )
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://objects.githubusercontent.com.evil.example/a.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("file:///tmp/a.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("not a url"))
    }

    @Test
    fun versionNormalizationAndComparison() {
        assertEquals("2.8.0", UpdateChecker.normalizeVersion("v2.8.0"))
        assertEquals("2.8.0", UpdateChecker.normalizeVersion("  V2.8.0 "))
        assertTrue(UpdateChecker.isValidVersion("2.8.0"))
        assertTrue(UpdateChecker.isValidVersion("2.8.0-rc.1"))
        assertFalse(UpdateChecker.isValidVersion(""))
        assertFalse(UpdateChecker.isValidVersion("latest"))
        assertFalse(UpdateChecker.isValidVersion("2.8.0; rm -rf"))

        assertTrue(UpdateChecker.isNewerVersion("2.8.0", "2.7.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.10.0", "2.9.9"))
        assertTrue(UpdateChecker.isNewerVersion("3.0", "2.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("2.7.0", "2.7.0"))
        assertFalse(UpdateChecker.isNewerVersion("2.6.9", "2.7.0"))
        assertFalse(UpdateChecker.isNewerVersion("2.8.0", "2.8.0-beta"))
    }

    @Test
    fun sha256ValidationRequires64HexCharacters() {
        val valid = "a".repeat(64)
        assertTrue(UpdateChecker.isValidSha256Hex(valid))
        assertTrue(UpdateChecker.isValidSha256Hex("ABCDEF0123456789".repeat(4)))
        assertFalse(UpdateChecker.isValidSha256Hex(null))
        assertFalse(UpdateChecker.isValidSha256Hex("abc"))
        assertFalse(UpdateChecker.isValidSha256Hex("g".repeat(64)))
        assertFalse(UpdateChecker.isValidSha256Hex(valid + "0"))
    }

    @Test
    fun hexDigestOfBytesAndFileIsStable() {
        val tmp =
            kotlin.io.path
                .createTempFile("duesy_sha_")
                .toFile()
        try {
            tmp.writeText("duesy")
            val actual = UpdateChecker.sha256Hex(tmp)
            assertEquals(64, actual.length)
            assertEquals(actual.lowercase(), actual)
            assertEquals(actual, UpdateChecker.sha256Hex(tmp))
            assertEquals(UpdateChecker.sha256Hex("duesy".toByteArray()), actual)
        } finally {
            tmp.delete()
        }
    }
}

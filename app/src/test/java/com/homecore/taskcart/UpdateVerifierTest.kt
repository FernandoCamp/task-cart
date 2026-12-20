package com.homecore.taskcart

import com.homecore.taskcart.update.SessionIgnoreTracker
import com.homecore.taskcart.update.UpdateInstallFailureClassifier
import com.homecore.taskcart.update.UpdateInstallFailureReason
import com.homecore.taskcart.update.UpdateVerifier
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVerifierTest {

    private val sampleSha256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824" // "hello"

    @Test
    fun parseVersionJson_validPayload_returnsNormalizedInfo() {
        val raw = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "apkUrl": "https://github.com/FernandoCamp/task-cart/releases/latest/download/app-release.apk",
              "sha256": "${sampleSha256.uppercase()}"
            }
        """.trimIndent()

        val parsed = UpdateVerifier.parseVersionJson(raw)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.versionCode)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals(sampleSha256, parsed.sha256)
    }

    @Test
    fun parseVersionJson_rejectsHttpUrlOrInvalidHash() {
        val httpUrlJson = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "apkUrl": "http://example.com/app-release.apk",
              "sha256": "$sampleSha256"
            }
        """.trimIndent()
        assertNull(UpdateVerifier.parseVersionJson(httpUrlJson))

        val badHashJson = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "apkUrl": "https://github.com/FernandoCamp/task-cart/releases/latest/download/app-release.apk",
              "sha256": "not-a-valid-sha256"
            }
        """.trimIndent()
        assertNull(UpdateVerifier.parseVersionJson(badHashJson))
    }

    @Test
    fun isNewerVersion_comparesVersionCodesStrictly() {
        assertTrue(UpdateVerifier.isNewerVersion(remoteVersionCode = 2, currentVersionCode = 1))
        assertFalse(UpdateVerifier.isNewerVersion(remoteVersionCode = 1, currentVersionCode = 1))
        assertFalse(UpdateVerifier.isNewerVersion(remoteVersionCode = 1, currentVersionCode = 2))
    }

    @Test
    fun verifySha256_validatesMatchingAndMismatchingFiles() {
        val tempFile = File.createTempFile("taskcart_update_test_", ".apk")
        try {
            tempFile.writeText("hello")
            assertEquals(sampleSha256, UpdateVerifier.computeSha256(tempFile))
            assertTrue(UpdateVerifier.verifySha256(tempFile, sampleSha256))
            assertTrue(UpdateVerifier.verifySha256(tempFile, sampleSha256.uppercase()))
            assertFalse(
                UpdateVerifier.verifySha256(
                    tempFile,
                    "0000000000000000000000000000000000000000000000000000000000000000"
                )
            )
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun sessionIgnoreTracker_blocksSameOrOlderVersionUntilHigherReleased() {
        val tracker = SessionIgnoreTracker()
        assertFalse(tracker.isIgnored(2))

        tracker.markIgnored(2)
        assertTrue(tracker.isIgnored(2))
        assertTrue(tracker.isIgnored(1))
        assertFalse(tracker.isIgnored(3))

        tracker.markIgnored(3)
        assertTrue(tracker.isIgnored(3))
        assertFalse(tracker.isIgnored(4))

        tracker.reset()
        assertFalse(tracker.isIgnored(2))
    }

    @Test
    fun cleanOldUpdates_deletesOtherFilesAndKeepsSpecifiedOne() {
        val dir = createTempDir("taskcart_updates_dir_")
        try {
            val oldApk = File(dir, "app-release-v1.apk").apply { writeText("old") }
            val currentApk = File(dir, "app-release-v2.apk").apply { writeText("new") }
            val partFile = File(dir, "app-release-v3.apk.part").apply { writeText("part") }

            UpdateVerifier.cleanOldUpdates(dir, keepFileName = currentApk.name)

            assertFalse(oldApk.exists())
            assertFalse(partFile.exists())
            assertTrue(currentApk.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun installFailureClassifier_distinguishesSignatureMismatchFromAutoBlocker() {
        assertNull(
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_SUCCESS
            )
        )
        assertNull(
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_PENDING_USER_ACTION
            )
        )

        assertEquals(
            UpdateInstallFailureReason.SIGNATURE_MISMATCH,
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_FAILURE_CONFLICT,
                legacyStatus = UpdateInstallFailureClassifier.LEGACY_STATUS_UPDATE_INCOMPATIBLE,
                statusMessage = "INSTALL_FAILED_UPDATE_INCOMPATIBLE"
            )
        )
        assertEquals(
            UpdateInstallFailureReason.SIGNATURE_MISMATCH,
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_FAILURE,
                statusMessage = "Existing package signatures do not match: INSTALL_FAILED_UPDATE_INCOMPATIBLE"
            )
        )

        assertEquals(
            UpdateInstallFailureReason.AUTO_BLOCKER_OR_SYSTEM,
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_FAILURE_BLOCKED,
                statusMessage = "Blocked by Auto Blocker"
            )
        )
        assertEquals(
            UpdateInstallFailureReason.AUTO_BLOCKER_OR_SYSTEM,
            UpdateInstallFailureClassifier.classify(
                status = UpdateInstallFailureClassifier.STATUS_FAILURE_ABORTED
            )
        )
    }
}

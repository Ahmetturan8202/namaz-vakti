package com.example

import com.example.data.update.UpdateInstaller
import com.example.data.update.UpdateManifestInfo
import com.example.data.update.UpdateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class UpdateRepositoryTest {

    @Test
    fun versionCodeComparisonDetectsOnlyNewerVersions() {
        val manifest = UpdateManifestInfo(
            versionCode = 12,
            versionName = "1.0.12",
            apkUrl = "https://github.com/example/app/releases/download/v1.0.12/namaz-vakti.apk",
            sha256 = "a".repeat(64),
            notes = "Yeni sürüm"
        )

        assertTrue(UpdateRepository.isUpdateAvailable(manifest, currentVersionCode = 11))
        assertFalse(UpdateRepository.isUpdateAvailable(manifest, currentVersionCode = 12))
        assertFalse(UpdateRepository.isUpdateAvailable(manifest, currentVersionCode = 13))
    }

    @Test
    fun parseManifestHandlesValidAndInvalidPayloads() {
        val validJson = """
            {
              "versionCode": 105,
              "versionName": "1.0.5",
              "apkUrl": "https://github.com/test/repo/releases/download/v1.0.5/namaz-vakti.apk",
              "sha256": "0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF",
              "notes": "Hata düzeltmeleri"
            }
        """.trimIndent()

        val parsed = UpdateRepository.parseManifest(validJson)
        assertNotNull(parsed)
        assertEquals(105, parsed?.versionCode)
        assertEquals("1.0.5", parsed?.versionName)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", parsed?.sha256)
        assertEquals("Hata düzeltmeleri", parsed?.notes)

        assertNull(UpdateRepository.parseManifest(""))
        assertNull(UpdateRepository.parseManifest("not-json"))
        assertNull(UpdateRepository.parseManifest("""{"versionCode":0,"versionName":"1.0","apkUrl":"https://a.com/a.apk"}"""))
        assertNull(UpdateRepository.parseManifest("""{"versionCode":2,"versionName":"1.0.2","apkUrl":"ftp://invalid.com/a.apk"}"""))
    }

    @Test
    fun sha256VerificationRejectsMismatchedOrEmptyDigestAndDeletesBadApk() {
        val payload = "namaz-vakti-release-apk-bytes".toByteArray(Charsets.UTF_8)
        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }

        assertTrue(UpdateRepository.verifySha256(payload, expectedHash))
        assertTrue(UpdateRepository.verifySha256(payload, expectedHash.uppercase()))

        val tampered = "tampered-apk-bytes".toByteArray(Charsets.UTF_8)
        assertFalse(UpdateRepository.verifySha256(tampered, expectedHash))
        assertFalse(UpdateRepository.verifySha256(payload, ""))
        assertFalse(UpdateRepository.verifySha256(payload, "deadbeef"))

        val tempDir = createTempDir(prefix = "update_sha_test")
        try {
            val validApk = File(tempDir, "valid.apk").apply { writeBytes(payload) }
            assertTrue(UpdateInstaller.verifyDownloadedApkOrDelete(validApk, expectedHash))
            assertTrue(validApk.exists())

            val corruptedApk = File(tempDir, "corrupted.apk").apply { writeBytes(tampered) }
            assertFalse(UpdateInstaller.verifyDownloadedApkOrDelete(corruptedApk, expectedHash))
            assertFalse(corruptedApk.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

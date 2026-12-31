package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.crypto.Argon2idKeyDerivation
import com.noctuasilens.core.crypto.PassphraseKeyDerivation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class OtpAuthUriCodecTest {

    @Test
    fun totpUri_roundTrip() {
        val original = OtpEntry(
            id = "test-1",
            issuer = "GitHub",
            accountName = "alice@example.com",
            secretBase32 = "JBSWY3DPEHPK3PXP",
            type = OtpType.TOTP,
            algorithm = OtpAlgorithm.SHA256,
            digits = 8,
            periodSeconds = 60,
        )
        val uri = OtpAuthUriCodec.toUri(original)
        val parsed = OtpAuthUriCodec.parseUri(uri, nowMs = 123L)

        assertEquals(original.issuer, parsed.issuer)
        assertEquals(original.accountName, parsed.accountName)
        assertEquals(original.secretBase32, parsed.secretBase32)
        assertEquals(original.type, parsed.type)
        assertEquals(original.algorithm, parsed.algorithm)
        assertEquals(original.digits, parsed.digits)
        assertEquals(original.periodSeconds, parsed.periodSeconds)
        assertEquals(123L, parsed.createdAtMs)
    }

    @Test
    fun hotpUri_roundTrip() {
        val original = OtpEntry(
            id = "test-2",
            issuer = "Proton",
            accountName = "bob@proton.me",
            secretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",
            type = OtpType.HOTP,
            algorithm = OtpAlgorithm.SHA1,
            digits = 6,
            counter = 7L,
        )
        val uri = OtpAuthUriCodec.toUri(original)
        val parsed = OtpAuthUriCodec.parseUri(uri)

        assertEquals(OtpType.HOTP, parsed.type)
        assertEquals(7L, parsed.counter)
        assertEquals("Proton", parsed.issuer)
        assertEquals("bob@proton.me", parsed.accountName)
    }

    @Test
    fun importAegisPlainJson_parsesTotpAndHotp() {
        val aegisJson = """
            {
              "version": 1,
              "header": { "slots": null, "params": null },
              "db": {
                "version": 2,
                "entries": [
                  {
                    "type": "totp",
                    "uuid": "u-1",
                    "name": "rene@noctua.org",
                    "issuer": "GitHub",
                    "favorite": true,
                    "info": {
                      "secret": "JBSWY3DPEHPK3PXP",
                      "algo": "SHA1",
                      "digits": 6,
                      "period": 30
                    }
                  },
                  {
                    "type": "hotp",
                    "uuid": "u-2",
                    "name": "backup-key",
                    "issuer": "Hardware",
                    "info": {
                      "secret": "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",
                      "algo": "SHA256",
                      "digits": 8,
                      "counter": 4
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val imported = OtpAuthUriCodec.importAegisPlainJson(aegisJson, nowMs = 999L)
        assertEquals(2, imported.size)
        assertEquals("GitHub", imported[0].issuer)
        assertEquals(OtpType.TOTP, imported[0].type)
        assertTrue(imported[0].isFavorite)
        assertEquals("Hardware", imported[1].issuer)
        assertEquals(OtpType.HOTP, imported[1].type)
        assertEquals(OtpAlgorithm.SHA256, imported[1].algorithm)
        assertEquals(8, imported[1].digits)
        assertEquals(4L, imported[1].counter)
    }

    @Test
    fun encryptedBackup_roundTripAndWrongPassphraseRejected() {
        val snapshot = PulsoVaultSnapshot(
            version = 1,
            entries = listOf(
                OtpEntry(
                    id = "b-1",
                    issuer = "Noctua",
                    accountName = "admin@noctuasecurity.org",
                    secretBase32 = "JBSWY3DPEHPK3PXP",
                    type = OtpType.TOTP,
                    algorithm = OtpAlgorithm.SHA1,
                    digits = 6,
                    periodSeconds = 30,
                )
            ),
        )
        val encrypted = OtpAuthUriCodec.encryptBackup(
            snapshot = snapshot,
            passphrase = "strong-test-passphrase".toCharArray(),
            memoryKiB = Argon2idKeyDerivation.MIN_MEMORY_KIB,
            iterations = Argon2idKeyDerivation.MIN_ITERATIONS,
        )
        assertEquals(Argon2idKeyDerivation.BACKUP_VERSION_2, encrypted[0])
        val decrypted = OtpAuthUriCodec.decryptBackup(
            backupBytes = encrypted,
            passphrase = "strong-test-passphrase".toCharArray(),
        )
        assertEquals(snapshot, decrypted)

        var threw = false
        try {
            OtpAuthUriCodec.decryptBackup(
                backupBytes = encrypted,
                passphrase = "wrong-passphrase-123".toCharArray(),
            )
        } catch (_: AEADBadTagException) {
            threw = true
        }
        assertTrue("Expected AEADBadTagException on wrong passphrase", threw)
    }

    @Test
    fun decryptBackup_supportsLegacyV1Pbkdf2Envelope() {
        val snapshot = PulsoVaultSnapshot(
            version = 1,
            entries = listOf(
                OtpEntry(
                    id = "legacy-1",
                    issuer = "Legacy",
                    accountName = "user@noctuasecurity.org",
                    secretBase32 = "JBSWY3DPEHPK3PXP",
                    type = OtpType.TOTP,
                    algorithm = OtpAlgorithm.SHA1,
                    digits = 6,
                    periodSeconds = 30,
                )
            ),
        )
        val json = Json { encodeDefaults = true }
        val plaintext = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val legacyV1 = PassphraseKeyDerivation.encryptWithPassphrase(
            plaintext = plaintext,
            passphrase = "legacy-passphrase-ok".toCharArray(),
            aad = OtpAuthUriCodec.BACKUP_AAD,
            iterations = PassphraseKeyDerivation.DEFAULT_ITERATIONS,
        )
        assertEquals(0x01.toByte(), legacyV1[0])

        val decrypted = OtpAuthUriCodec.decryptBackup(
            backupBytes = legacyV1,
            passphrase = "legacy-passphrase-ok".toCharArray(),
        )
        assertEquals(snapshot, decrypted)
    }

    @Test
    fun parseUri_clampsPeriodToSafeBounds() {
        val low = OtpAuthUriCodec.parseUri("otpauth://totp/Test:a?secret=JBSWY3DPEHPK3PXP&period=1")
        assertEquals(10, low.periodSeconds)
        val high = OtpAuthUriCodec.parseUri("otpauth://totp/Test:b?secret=JBSWY3DPEHPK3PXP&period=9999")
        assertEquals(300, high.periodSeconds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseUri_rejectsOversizedSecret() {
        val oversizedSecret = "A".repeat(OtpAuthUriCodec.MAX_SECRET_LENGTH + 8)
        OtpAuthUriCodec.parseUri("otpauth://totp/Test:c?secret=$oversizedSecret")
    }

    @Test(expected = IllegalArgumentException::class)
    fun importAegisPlainJson_rejectsOversizedJson() {
        val oversized = " ".repeat(OtpAuthUriCodec.MAX_IMPORT_CHARS + 1)
        OtpAuthUriCodec.importAegisPlainJson(oversized)
    }

    @Test(expected = IllegalArgumentException::class)
    fun importAegisPlainJson_rejectsTooManyEntries() {
        val entryJson = """{"type":"totp","uuid":"u","name":"a","issuer":"i","info":{"secret":"JBSWY3DPEHPK3PXP","algo":"SHA1","digits":6,"period":30}}"""
        val entries = List(OtpAuthUriCodec.MAX_ENTRIES + 1) { entryJson }.joinToString(",")
        val payload = """{"version":1,"header":{"slots":null},"db":{"version":2,"entries":[$entries]}}"""
        OtpAuthUriCodec.importAegisPlainJson(payload)
    }

    @Test
    fun importAegisPlainJson_clampsPeriodAndSkipsOversizedSecret() {
        val hugeSecret = "A".repeat(OtpAuthUriCodec.MAX_SECRET_LENGTH + 8)
        val aegisJson = """
            {
              "version": 1,
              "header": { "slots": null, "params": null },
              "db": {
                "version": 2,
                "entries": [
                  {
                    "type": "totp",
                    "uuid": "ok-low",
                    "name": "low",
                    "issuer": "Svc",
                    "info": { "secret": "JBSWY3DPEHPK3PXP", "algo": "SHA1", "digits": 6, "period": 3 }
                  },
                  {
                    "type": "totp",
                    "uuid": "ok-high",
                    "name": "high",
                    "issuer": "Svc",
                    "info": { "secret": "JBSWY3DPEHPK3PXP", "algo": "SHA1", "digits": 6, "period": 900 }
                  },
                  {
                    "type": "totp",
                    "uuid": "skip-huge",
                    "name": "huge",
                    "issuer": "Svc",
                    "info": { "secret": "$hugeSecret", "algo": "SHA1", "digits": 6, "period": 30 }
                  }
                ]
              }
            }
        """.trimIndent()
        val imported = OtpAuthUriCodec.importAegisPlainJson(aegisJson)
        assertEquals(2, imported.size)
        assertEquals(10, imported[0].periodSeconds)
        assertEquals(300, imported[1].periodSeconds)
    }
}

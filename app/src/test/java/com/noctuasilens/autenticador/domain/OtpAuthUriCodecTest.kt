package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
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
            iterations = 100_000,
        )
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
}

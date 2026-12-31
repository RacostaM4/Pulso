package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpType
import org.junit.Assert.assertEquals
import org.junit.Test

class Universal2faImporterTest {

    @Test
    fun importsTwoFasJsonWithGroups() {
        val raw = """
            {
              "appVersionCode": 500,
              "groups": [
                { "id": "grp-1", "name": "Work" }
              ],
              "services": [
                {
                  "name": "GitHub",
                  "secret": "JBSWY3DPEHPK3PXP",
                  "groupId": "grp-1",
                  "otp": {
                    "issuer": "GitHub",
                    "account": "dev@noctua.sec",
                    "algorithm": "SHA256",
                    "digits": 8,
                    "period": 30,
                    "tokenType": "TOTP"
                  }
                },
                {
                  "name": "Hardware Key",
                  "secret": "GEZDGNBVGY3TQOJQ",
                  "otp": {
                    "tokenType": "HOTP",
                    "counter": 7,
                    "digits": 6
                  }
                }
              ]
            }
        """.trimIndent()

        val result = Universal2faImporter.import(raw, nowMs = 500L)
        assertEquals(TwoFaImportFormat.TWO_FAS_JSON, result.format)
        assertEquals(2, result.entries.size)

        val gh = result.entries[0]
        assertEquals("GitHub", gh.issuer)
        assertEquals("dev@noctua.sec", gh.accountName)
        assertEquals(OtpAlgorithm.SHA256, gh.algorithm)
        assertEquals(8, gh.digits)
        assertEquals("Work", gh.tag)
        assertEquals(OtpType.TOTP, gh.type)

        val hotp = result.entries[1]
        assertEquals("Hardware Key", hotp.issuer)
        assertEquals(OtpType.HOTP, hotp.type)
        assertEquals(7L, hotp.counter)
    }

    @Test
    fun importsAndOtpPlainJsonArray() {
        val raw = """
            [
              {
                "secret": "JBSWY3DPEHPK3PXP",
                "issuer": "Proton",
                "label": "Proton:alice@proton.me",
                "digits": 6,
                "type": "TOTP",
                "algorithm": "SHA1",
                "period": 30,
                "tags": ["Privacy"]
              },
              {
                "secret": "GEZDGNBVGY3TQOJQ",
                "label": "Cloudflare:admin@site.mx",
                "digits": 6,
                "type": "TOTP",
                "algorithm": "SHA512",
                "period": 60
              }
            ]
        """.trimIndent()

        val result = Universal2faImporter.import(raw, nowMs = 500L)
        assertEquals(TwoFaImportFormat.AND_OTP_JSON, result.format)
        assertEquals(2, result.entries.size)

        assertEquals("Proton", result.entries[0].issuer)
        assertEquals("alice@proton.me", result.entries[0].accountName)
        assertEquals("Privacy", result.entries[0].tag)

        assertEquals("Cloudflare", result.entries[1].issuer)
        assertEquals("admin@site.mx", result.entries[1].accountName)
        assertEquals(OtpAlgorithm.SHA512, result.entries[1].algorithm)
        assertEquals(60, result.entries[1].periodSeconds)
    }

    @Test
    fun importsAegisPlainJson() {
        val raw = """
            {
              "version": 1,
              "header": { "slots": null, "params": null },
              "db": {
                "version": 2,
                "entries": [
                  {
                    "type": "totp",
                    "uuid": "u-1",
                    "name": "user@google.com",
                    "issuer": "Google",
                    "groups": ["Personal"],
                    "info": {
                      "secret": "JBSWY3DPEHPK3PXP",
                      "algo": "SHA1",
                      "digits": 6,
                      "period": 30
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val result = Universal2faImporter.import(raw, nowMs = 500L)
        assertEquals(TwoFaImportFormat.AEGIS_JSON, result.format)
        assertEquals(1, result.entries.size)
        assertEquals("Google", result.entries[0].issuer)
        assertEquals("user@google.com", result.entries[0].accountName)
        assertEquals("Personal", result.entries[0].tag)
    }

    @Test
    fun importsPlainOtpAuthUri() {
        val uri = "otpauth://totp/GitHub:rene?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&algorithm=SHA1&digits=6&period=30"
        val result = Universal2faImporter.import(uri)
        assertEquals(TwoFaImportFormat.OTPAUTH_URI, result.format)
        assertEquals(1, result.entries.size)
        assertEquals("GitHub", result.entries[0].issuer)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyPayload() {
        Universal2faImporter.import("   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedPayload() {
        Universal2faImporter.import("not a valid 2fa export {{{")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownJsonShape() {
        Universal2faImporter.import("""{"hello": "world"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedPayload() {
        val oversized = "a".repeat(Universal2faImporter.MAX_IMPORT_CHARS + 1)
        Universal2faImporter.import(oversized)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTwoFasWithTooManyEntries() {
        val svc = """{"name":"S","secret":"JBSWY3DPEHPK3PXP","otp":{"tokenType":"TOTP","period":30}}"""
        val services = List(Universal2faImporter.MAX_ENTRIES + 1) { svc }.joinToString(",")
        Universal2faImporter.importTwoFasJson("""{"services":[$services]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAndOtpWithTooManyEntries() {
        val item = """{"secret":"JBSWY3DPEHPK3PXP","label":"S","type":"TOTP","period":30}"""
        val items = List(Universal2faImporter.MAX_ENTRIES + 1) { item }.joinToString(",")
        Universal2faImporter.importAndOtpJson("""[$items]""")
    }

    @Test
    fun clampsPeriodAndSkipsOversizedSecretsInTwoFasAndAndOtp() {
        val hugeSecret = "A".repeat(Universal2faImporter.MAX_SECRET_LENGTH + 8)
        val twoFas = """
            {
              "services": [
                { "name": "Low", "secret": "JBSWY3DPEHPK3PXP", "otp": { "tokenType": "TOTP", "period": 2 } },
                { "name": "High", "secret": "JBSWY3DPEHPK3PXP", "otp": { "tokenType": "TOTP", "period": 999 } },
                { "name": "Huge", "secret": "$hugeSecret", "otp": { "tokenType": "TOTP", "period": 30 } }
              ]
            }
        """.trimIndent()
        val twoFasEntries = Universal2faImporter.importTwoFasJson(twoFas)
        assertEquals(2, twoFasEntries.size)
        assertEquals(10, twoFasEntries[0].periodSeconds)
        assertEquals(300, twoFasEntries[1].periodSeconds)

        val andOtp = """
            [
              { "secret": "JBSWY3DPEHPK3PXP", "label": "Low", "type": "TOTP", "period": 0 },
              { "secret": "JBSWY3DPEHPK3PXP", "label": "High", "type": "TOTP", "period": 600 },
              { "secret": "$hugeSecret", "label": "Huge", "type": "TOTP", "period": 30 }
            ]
        """.trimIndent()
        val andOtpEntries = Universal2faImporter.importAndOtpJson(andOtp)
        assertEquals(2, andOtpEntries.size)
        assertEquals(10, andOtpEntries[0].periodSeconds)
        assertEquals(300, andOtpEntries[1].periodSeconds)
    }
}

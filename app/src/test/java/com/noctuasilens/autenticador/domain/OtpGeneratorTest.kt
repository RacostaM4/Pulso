package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpGeneratorTest {

    private val rfcSecretSha1 = "12345678901234567890".toByteArray(Charsets.US_ASCII)
    private val rfcSecretSha256 =
        "12345678901234567890123456789012".toByteArray(Charsets.US_ASCII)
    private val rfcSecretSha512 =
        "1234567890123456789012345678901234567890123456789012345678901234"
            .toByteArray(Charsets.US_ASCII)

    @Test
    fun rfc4226_hotp_officialVectors() {
        val expected = listOf(
            "755224",
            "287082",
            "359152",
            "969429",
            "338314",
            "254676",
            "287922",
            "162583",
            "399871",
            "520489",
        )
        expected.forEachIndexed { counter, expectedOtp ->
            val actual = OtpGenerator.generateHotp(
                secretBytes = rfcSecretSha1,
                counter = counter.toLong(),
                digits = 6,
                algorithm = OtpAlgorithm.SHA1,
            )
            assertEquals("HOTP mismatch at counter=$counter", expectedOtp, actual)
        }
    }

    @Test
    fun rfc6238_totp_sha1_sha256_sha512_officialVectors() {
        val vectors = listOf(
            Triple(59L, OtpAlgorithm.SHA1, "94287082"),
            Triple(59L, OtpAlgorithm.SHA256, "46119246"),
            Triple(59L, OtpAlgorithm.SHA512, "90693936"),
            Triple(1111111109L, OtpAlgorithm.SHA1, "07081804"),
            Triple(1111111109L, OtpAlgorithm.SHA256, "68084774"),
            Triple(1111111109L, OtpAlgorithm.SHA512, "25091201"),
            Triple(1111111111L, OtpAlgorithm.SHA1, "14050471"),
            Triple(1111111111L, OtpAlgorithm.SHA256, "67062674"),
            Triple(1111111111L, OtpAlgorithm.SHA512, "99943326"),
            Triple(1234567890L, OtpAlgorithm.SHA1, "89005924"),
            Triple(1234567890L, OtpAlgorithm.SHA256, "91819424"),
            Triple(1234567890L, OtpAlgorithm.SHA512, "93441116"),
            Triple(2000000000L, OtpAlgorithm.SHA1, "69279037"),
            Triple(2000000000L, OtpAlgorithm.SHA256, "90698825"),
            Triple(2000000000L, OtpAlgorithm.SHA512, "38618901"),
            Triple(20000000000L, OtpAlgorithm.SHA1, "65353130"),
            Triple(20000000000L, OtpAlgorithm.SHA256, "77737706"),
            Triple(20000000000L, OtpAlgorithm.SHA512, "47863826"),
        )

        for ((timestamp, algo, expected) in vectors) {
            val secret = when (algo) {
                OtpAlgorithm.SHA1 -> rfcSecretSha1
                OtpAlgorithm.SHA256 -> rfcSecretSha256
                OtpAlgorithm.SHA512 -> rfcSecretSha512
            }
            val actual = OtpGenerator.generateTotp(
                secretBytes = secret,
                epochSeconds = timestamp,
                periodSeconds = 30,
                digits = 8,
                algorithm = algo,
            )
            assertEquals("TOTP mismatch for ts=$timestamp algo=$algo", expected, actual)
        }
    }

    @Test
    fun base32_handlesWhitespaceHyphensPaddingAndCase() {
        val raw = "gezd-gnbv gy3t qojq gezd gnbv gy3t qojq===="
        val decoded = OtpGenerator.decodeBase32(raw)
        assertArrayEquals(rfcSecretSha1, decoded)
        assertTrue(OtpGenerator.isValidBase32(raw))
    }

    @Test
    fun base32_rejectsInvalidCharactersAndEmpty() {
        assertFalse(OtpGenerator.isValidBase32(""))
        assertFalse(OtpGenerator.isValidBase32("   ===   "))
        assertFalse(OtpGenerator.isValidBase32("INVALID0189!"))
    }

    @Test
    fun formatAndMaskHelpers() {
        assertEquals("123 456", OtpGenerator.formatCode("123456"))
        assertEquals("1234 5678", OtpGenerator.formatCode("12345678"))
        assertEquals("••• •••", OtpGenerator.maskedCode(6))
        assertEquals("•••• ••••", OtpGenerator.maskedCode(8))
    }

    @Test
    fun remainingSecondsAndProgressFraction() {
        assertEquals(30, OtpGenerator.remainingSeconds(30, 0L))
        assertEquals(1, OtpGenerator.remainingSeconds(30, 29_000L))
        assertEquals(0.5f, OtpGenerator.progressFraction(30, 15_000L), 0.001f)
    }
}

package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64

class GoogleAuthMigrationParserTest {

    private val secretBytes1 = "12345678901234567890".toByteArray(Charsets.US_ASCII)
    private val secretBytes2 = "ABCDEF1234567890".toByteArray(Charsets.US_ASCII)

    @Test
    fun parsesMultiEntryTotpAndHotpWithSha256And8Digits() {
        val totpMsg = encodeOtpParameters(
            secret = secretBytes1,
            name = "alice@github.com",
            issuer = "GitHub",
            algorithm = 2, // SHA256
            digits = 2, // 8 digits
            type = 2, // TOTP
            counter = 0L,
        )
        val hotpMsg = encodeOtpParameters(
            secret = secretBytes2,
            name = "AcmeCorp:ops@acme.io",
            issuer = "",
            algorithm = 1, // SHA1
            digits = 1, // 6 digits
            type = 1, // HOTP
            counter = 42L,
        )

        val payload = ByteArrayOutputStream().apply {
            writeBytesField(1, totpMsg)
            writeBytesField(1, hotpMsg)
            writeVarintField(2, 1) // version
            writeVarintField(3, 1) // batch_size
        }.toByteArray()

        val encodedUrlSafe = Base64.getUrlEncoder().withoutPadding().encodeToString(payload)
        val uri = "otpauth-migration://offline?data=$encodedUrlSafe"

        assertTrue(GoogleAuthMigrationParser.isMigrationUri(uri))
        val entries = GoogleAuthMigrationParser.parseUri(uri, nowMs = 1000L)
        assertEquals(2, entries.size)

        val first = entries[0]
        assertEquals("GitHub", first.issuer)
        assertEquals("alice@github.com", first.accountName)
        assertEquals(OtpGenerator.encodeBase32(secretBytes1), first.secretBase32)
        assertEquals(OtpAlgorithm.SHA256, first.algorithm)
        assertEquals(8, first.digits)
        assertEquals(OtpType.TOTP, first.type)
        assertEquals(0L, first.counter)

        val second = entries[1]
        assertEquals("AcmeCorp", second.issuer)
        assertEquals("ops@acme.io", second.accountName)
        assertEquals(OtpGenerator.encodeBase32(secretBytes2), second.secretBase32)
        assertEquals(OtpAlgorithm.SHA1, second.algorithm)
        assertEquals(6, second.digits)
        assertEquals(OtpType.HOTP, second.type)
        assertEquals(42L, second.counter)
    }

    @Test
    fun supportsStandardBase64WithPadding() {
        val msg = encodeOtpParameters(
            secret = secretBytes1,
            name = "bob@proton.me",
            issuer = "Proton",
            algorithm = 3, // SHA512
            digits = 3, // 7 digits
            type = 2, // TOTP
            counter = 0L,
        )
        val payload = ByteArrayOutputStream().apply {
            writeBytesField(1, msg)
        }.toByteArray()

        val standardB64 = Base64.getEncoder().encodeToString(payload)
        val uri = "otpauth-migration://offline?data=$standardB64"
        val entries = GoogleAuthMigrationParser.parseUri(uri)
        assertEquals(1, entries.size)
        assertEquals("Proton", entries[0].issuer)
        assertEquals(OtpAlgorithm.SHA512, entries[0].algorithm)
        assertEquals(7, entries[0].digits)
    }

    @Test
    fun rejectsNonMigrationUri() {
        assertFalse(GoogleAuthMigrationParser.isMigrationUri("otpauth://totp/Test?secret=JBSWY3DPEHPK3PXP"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsWhenDataParamMissing() {
        GoogleAuthMigrationParser.parseUri("otpauth-migration://offline?batch=1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsOnTruncatedProtobufPayload() {
        GoogleAuthMigrationParser.parsePayloadBytes(byteArrayOf(0x0A, 0x10, 0x01, 0x02))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedBase64BeforeDecode() {
        val oversized = "A".repeat(GoogleAuthMigrationParser.MAX_BASE64_LENGTH + 1)
        GoogleAuthMigrationParser.decodeBase64Flexible(oversized)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedBase64WithWhitespaceBeforeDecode() {
        val chunk = "A".repeat(76) + "\r\n"
        val repeats = (GoogleAuthMigrationParser.MAX_BASE64_LENGTH / 76) + 2
        GoogleAuthMigrationParser.decodeBase64Flexible(chunk.repeat(repeats))
    }

    @Test
    fun handlesRepeatedSecretFieldUsingLatestValue() {
        val msg = ByteArrayOutputStream().apply {
            writeBytesField(1, secretBytes1)
            writeBytesField(1, secretBytes2)
            writeBytesField(2, "alice@example.com".toByteArray(Charsets.UTF_8))
            writeBytesField(3, "TestSvc".toByteArray(Charsets.UTF_8))
            writeVarintField(4, 1L)
            writeVarintField(5, 1L)
            writeVarintField(6, 2L)
        }.toByteArray()
        val payload = ByteArrayOutputStream().apply {
            writeBytesField(1, msg)
        }.toByteArray()

        val entries = GoogleAuthMigrationParser.parsePayloadBytes(payload, nowMs = 100L)
        assertEquals(1, entries.size)
        assertEquals(OtpGenerator.encodeBase32(secretBytes2), entries[0].secretBase32)
    }

    private fun encodeOtpParameters(
        secret: ByteArray,
        name: String,
        issuer: String,
        algorithm: Int,
        digits: Int,
        type: Int,
        counter: Long,
    ): ByteArray = ByteArrayOutputStream().apply {
        writeBytesField(1, secret)
        writeBytesField(2, name.toByteArray(Charsets.UTF_8))
        if (issuer.isNotEmpty()) {
            writeBytesField(3, issuer.toByteArray(Charsets.UTF_8))
        }
        writeVarintField(4, algorithm.toLong())
        writeVarintField(5, digits.toLong())
        writeVarintField(6, type.toLong())
        if (counter != 0L) {
            writeVarintField(7, counter)
        }
    }.toByteArray()

    private fun ByteArrayOutputStream.writeVarint(value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            write(((v.toInt() and 0x7F) or 0x80))
            v = v ushr 7
        }
        write(v.toInt() and 0x7F)
    }

    private fun ByteArrayOutputStream.writeVarintField(fieldNumber: Int, value: Long) {
        writeVarint(((fieldNumber shl 3) or 0).toLong())
        writeVarint(value)
    }

    private fun ByteArrayOutputStream.writeBytesField(fieldNumber: Int, bytes: ByteArray) {
        writeVarint(((fieldNumber shl 3) or 2).toLong())
        writeVarint(bytes.size.toLong())
        write(bytes)
    }
}

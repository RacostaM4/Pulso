package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin RFC 4648 Base32 decoder, RFC 4226 HOTP, and RFC 6238 TOTP generator.
 * Zero external dependencies, zero network, 100% JVM unit-testable.
 */
object OtpGenerator {

    private val POW10 = intArrayOf(
        1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000
    )

    /**
     * Normalizes a user-supplied Base32 string by removing whitespace, hyphens, and trailing `=`
     * padding and uppercasing ASCII letters.
     */
    fun normalizeBase32(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch.isWhitespace() || ch == '-' || ch == '=' -> continue
                else -> sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * Returns `true` if [input] is a non-empty valid RFC 4648 Base32 secret.
     */
    fun isValidBase32(input: String): Boolean {
        return runCatching { decodeBase32(input) }.getOrNull()?.isNotEmpty() == true
    }

    /**
     * Decodes an RFC 4648 Base32 string into raw secret bytes.
     * Ignores whitespace, hyphens, padding `=`, and character case.
     *
     * @throws IllegalArgumentException if input is empty or contains non-Base32 characters.
     */
    fun decodeBase32(input: String): ByteArray {
        val clean = normalizeBase32(input)
        require(clean.isNotEmpty()) { "Base32 secret must not be empty" }

        val output = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0

        for (ch in clean) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> (ch - '2') + 26
                else -> throw IllegalArgumentException("Invalid Base32 character: '$ch'")
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                output[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
            }
        }
        require(outIndex > 0) { "Base32 secret is too short" }
        return if (outIndex == output.size) output else output.copyOf(outIndex)
    }

    /**
     * Encodes raw secret bytes into an unpadded uppercase RFC 4648 Base32 string.
     */
    fun encodeBase32(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val sb = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                sb.append(alphabet[(buffer shr bitsLeft) and 0x1F])
            }
        }
        if (bitsLeft > 0) {
            sb.append(alphabet[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return sb.toString()
    }

    /**
     * Generates an RFC 4226 HOTP code for [secretBytes] and [counter].
     */
    fun generateHotp(
        secretBytes: ByteArray,
        counter: Long,
        digits: Int = 6,
        algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    ): String {
        require(secretBytes.isNotEmpty()) { "Secret must not be empty" }
        require(digits in 6..8) { "Digits must be between 6 and 8, got $digits" }

        val counterBytes = ByteBuffer.allocate(8)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(counter)
            .array()

        val mac = Mac.getInstance(algorithm.jcaName)
        mac.init(SecretKeySpec(secretBytes, algorithm.jcaName))
        val hmac = mac.doFinal(counterBytes)

        val offset = hmac[hmac.lastIndex].toInt() and 0x0F
        val binary =
            ((hmac[offset].toInt() and 0x7F) shl 24) or
                ((hmac[offset + 1].toInt() and 0xFF) shl 16) or
                ((hmac[offset + 2].toInt() and 0xFF) shl 8) or
                (hmac[offset + 3].toInt() and 0xFF)

        val otp = binary % POW10[digits]
        return otp.toString().padStart(digits, '0')
    }

    /**
     * Generates an RFC 6238 TOTP code for [secretBytes] at [epochSeconds].
     */
    fun generateTotp(
        secretBytes: ByteArray,
        epochSeconds: Long,
        periodSeconds: Int = 30,
        digits: Int = 6,
        algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    ): String {
        require(periodSeconds > 0) { "Period must be positive, got $periodSeconds" }
        val timeStep = Math.floorDiv(epochSeconds, periodSeconds.toLong())
        return generateHotp(
            secretBytes = secretBytes,
            counter = timeStep,
            digits = digits,
            algorithm = algorithm,
        )
    }

    /**
     * Generates the current OTP code for an [OtpEntry].
     */
    fun generateCode(entry: OtpEntry, epochMillis: Long = System.currentTimeMillis()): String {
        val secretBytes = decodeBase32(entry.secretBase32)
        return try {
            when (entry.type) {
                OtpType.TOTP -> generateTotp(
                    secretBytes = secretBytes,
                    epochSeconds = Math.floorDiv(epochMillis, 1000L),
                    periodSeconds = entry.periodSeconds,
                    digits = entry.digits,
                    algorithm = entry.algorithm,
                )
                OtpType.HOTP -> generateHotp(
                    secretBytes = secretBytes,
                    counter = entry.counter,
                    digits = entry.digits,
                    algorithm = entry.algorithm,
                )
            }
        } finally {
            secretBytes.fill(0)
        }
    }

    /**
     * Seconds remaining in the current TOTP window (1..[periodSeconds]).
     */
    fun remainingSeconds(periodSeconds: Int, epochMillis: Long = System.currentTimeMillis()): Int {
        if (periodSeconds <= 0) return 0
        val epochSeconds = Math.floorDiv(epochMillis, 1000L)
        val elapsed = Math.floorMod(epochSeconds, periodSeconds.toLong()).toInt()
        return periodSeconds - elapsed
    }

    /**
     * Smooth remaining fraction in `0f..1f` for countdown rings and progress bars.
     */
    fun progressFraction(periodSeconds: Int, epochMillis: Long = System.currentTimeMillis()): Float {
        if (periodSeconds <= 0) return 0f
        val periodMs = periodSeconds * 1000L
        val elapsedMs = Math.floorMod(epochMillis, periodMs)
        return (1f - elapsedMs.toFloat() / periodMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Formats `"123456"` as `"123 456"` and `"12345678"` as `"1234 5678"`.
     */
    fun formatCode(code: String): String {
        return when (code.length) {
            6 -> "${code.substring(0, 3)} ${code.substring(3, 6)}"
            8 -> "${code.substring(0, 4)} ${code.substring(4, 8)}"
            7 -> "${code.substring(0, 3)} ${code.substring(3, 7)}"
            else -> code
        }
    }

    /**
     * Returns a masked placeholder string matching the entry's digit count.
     */
    fun maskedCode(digits: Int): String {
        return when (digits) {
            8 -> "•••• ••••"
            7 -> "••• ••••"
            else -> "••• •••"
        }
    }
}

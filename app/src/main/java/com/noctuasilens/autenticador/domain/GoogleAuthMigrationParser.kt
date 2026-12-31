package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

/**
 * Pure-Kotlin Protobuf wire decoder for Google Authenticator export URIs:
 * `otpauth-migration://offline?data=<base64url>`
 *
 * Schema (`MigrationPayload`):
 * - field 1 (repeated, length-delimited): `OtpParameters`
 *   - field 1 (length-delimited): secret bytes
 *   - field 2 (length-delimited): name (UTF-8 string, may contain `"Issuer:account"`)
 *   - field 3 (length-delimited): issuer (UTF-8 string)
 *   - field 4 (varint): algorithm (0=UNSPECIFIED, 1=SHA1, 2=SHA256, 3=SHA512, 4=MD5)
 *   - field 5 (varint): digits (0=UNSPECIFIED, 1=SIX, 2=EIGHT, 3=SEVEN)
 *   - field 6 (varint): type (0=UNSPECIFIED, 1=HOTP, 2=TOTP)
 *   - field 7 (varint): counter (int64)
 *
 * Zero external dependencies, 100% JVM unit-testable.
 */
object GoogleAuthMigrationParser {

    /**
     * Returns `true` if [raw] looks like an `otpauth-migration://` URI.
     */
    fun isMigrationUri(raw: String): Boolean =
        raw.trim().startsWith("otpauth-migration://", ignoreCase = true)

    /**
     * Parses a Google Authenticator `otpauth-migration://offline?data=...` URI
     * into normalized [OtpEntry] records.
     */
    fun parseUri(rawUri: String, nowMs: Long = System.currentTimeMillis()): List<OtpEntry> {
        val trimmed = rawUri.trim()
        require(isMigrationUri(trimmed)) {
            "Expected otpauth-migration:// URI"
        }

        val uri = URI(trimmed)
        val rawQuery = uri.rawQuery.orEmpty()
        val dataParam = extractQueryParam(rawQuery, "data")
            ?: throw IllegalArgumentException("Missing 'data' parameter in otpauth-migration URI")

        val payloadBytes = decodeBase64Flexible(dataParam)
        require(payloadBytes.size <= MAX_PAYLOAD_BYTES) {
            "Migration payload exceeds maximum allowed size ($MAX_PAYLOAD_BYTES bytes)"
        }
        return try {
            parsePayloadBytes(payloadBytes, nowMs)
        } finally {
            payloadBytes.fill(0)
        }
    }

    /**
     * Decodes raw Protobuf bytes of a `MigrationPayload` message.
     */
    fun parsePayloadBytes(
        bytes: ByteArray,
        nowMs: Long = System.currentTimeMillis(),
    ): List<OtpEntry> {
        require(bytes.size <= MAX_PAYLOAD_BYTES) {
            "Migration payload exceeds maximum allowed size ($MAX_PAYLOAD_BYTES bytes)"
        }
        val reader = ProtoReader(bytes)
        val entries = mutableListOf<OtpEntry>()

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            when {
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> {
                    require(entries.size < MAX_ENTRIES) {
                        "Migration payload exceeds maximum allowed entries ($MAX_ENTRIES)"
                    }
                    val subBytes = reader.readBytes()
                    try {
                        parseOtpParameters(subBytes, nowMs)?.let { entries += it }
                    } finally {
                        subBytes.fill(0)
                    }
                }
                else -> reader.skipField(wireType)
            }
        }
        return entries
    }

    private fun parseOtpParameters(bytes: ByteArray, nowMs: Long): OtpEntry? {
        val reader = ProtoReader(bytes)
        var secretBytes: ByteArray = ByteArray(0)
        var name = ""
        var issuer = ""
        var algorithmCode = 0
        var digitsCode = 0
        var typeCode = 0
        var counter = 0L

        try {
            while (!reader.isAtEnd()) {
                val tag = reader.readVarint()
                val fieldNumber = (tag ushr 3).toInt()
                val wireType = (tag and 0x07L).toInt()

                when (fieldNumber) {
                    1 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                        secretBytes.fill(0)
                        secretBytes = reader.readBytes()
                    } else {
                        reader.skipField(wireType)
                    }
                    2 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                        name = reader.readString()
                    } else {
                        reader.skipField(wireType)
                    }
                    3 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                        issuer = reader.readString()
                    } else {
                        reader.skipField(wireType)
                    }
                    4 -> if (wireType == WIRE_VARINT) {
                        algorithmCode = reader.readVarint().toInt()
                    } else {
                        reader.skipField(wireType)
                    }
                    5 -> if (wireType == WIRE_VARINT) {
                        digitsCode = reader.readVarint().toInt()
                    } else {
                        reader.skipField(wireType)
                    }
                    6 -> if (wireType == WIRE_VARINT) {
                        typeCode = reader.readVarint().toInt()
                    } else {
                        reader.skipField(wireType)
                    }
                    7 -> if (wireType == WIRE_VARINT) {
                        counter = reader.readVarint().coerceAtLeast(0L)
                    } else {
                        reader.skipField(wireType)
                    }
                    else -> reader.skipField(wireType)
                }
            }

            if (secretBytes.isEmpty()) return null

            val algorithm = when (algorithmCode) {
                0, 1 -> OtpAlgorithm.SHA1 // 0=UNSPECIFIED, 1=SHA1
                2 -> OtpAlgorithm.SHA256
                3 -> OtpAlgorithm.SHA512
                else -> return null // Reject unsupported/weak algorithms such as MD5 (4)
            }
            val digits = when (digitsCode) {
                2 -> 8
                3 -> 7
                else -> 6 // 0=UNSPECIFIED, 1=SIX
            }
            val type = when (typeCode) {
                1 -> OtpType.HOTP
                else -> OtpType.TOTP // 0=UNSPECIFIED, 2=TOTP
            }

            // If issuer is missing, split "Issuer:account" from name
            var finalIssuer = issuer.trim()
            var finalAccount = name.trim()
            if (finalIssuer.isEmpty() && finalAccount.contains(':')) {
                val parts = finalAccount.split(':', limit = 2)
                finalIssuer = parts[0].trim()
                finalAccount = parts[1].trim()
            }

            val secretBase32 = OtpGenerator.encodeBase32(secretBytes)
            if (secretBase32.length > OtpAuthUriCodec.MAX_SECRET_LENGTH) return null
            return OtpEntry(
                id = UUID.randomUUID().toString(),
                issuer = finalIssuer,
                accountName = finalAccount,
                secretBase32 = secretBase32,
                type = type,
                algorithm = algorithm,
                digits = digits,
                periodSeconds = 30,
                counter = if (type == OtpType.HOTP) counter else 0L,
                createdAtMs = nowMs,
            )
        } finally {
            secretBytes.fill(0)
        }
    }

    private fun extractQueryParam(rawQuery: String, key: String): String? {
        if (rawQuery.isBlank()) return null
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            if (k.equals(key, ignoreCase = true)) {
                val rawValue = if (idx >= 0) pair.substring(idx + 1) else ""
                // Preserve literal '+' signs in base64 payloads before URL decoding
                return URLDecoder.decode(rawValue.replace("+", "%2B"), StandardCharsets.UTF_8.name())
            }
        }
        return null
    }

    /**
     * Decodes either URL-safe (`-`, `_`) or standard (`+`, `/`) Base64 with or without padding.
     */
    internal fun decodeBase64Flexible(input: String): ByteArray {
        val sb = StringBuilder(minOf(input.length, MAX_BASE64_LENGTH))
        for (ch in input) {
            if (ch == '\r' || ch == '\n' || ch == ' ' || ch == '\t') continue
            if (sb.length >= MAX_BASE64_LENGTH) {
                throw IllegalArgumentException(
                    "Base64 payload exceeds maximum allowed length ($MAX_BASE64_LENGTH chars)"
                )
            }
            sb.append(
                when (ch) {
                    '-' -> '+'
                    '_' -> '/'
                    else -> ch
                }
            )
        }
        val compact = sb.toString()
        require(compact.isNotEmpty()) { "Base64 payload is empty" }
        require(compact.length <= MAX_BASE64_LENGTH) {
            "Base64 payload exceeds maximum allowed length ($MAX_BASE64_LENGTH chars)"
        }

        val padRemainder = compact.length % 4
        val padded = if (padRemainder == 0) compact else compact + "=".repeat(4 - padRemainder)
        return Base64.getDecoder().decode(padded)
    }

    private const val MAX_PAYLOAD_BYTES = 64 * 1024
    internal const val MAX_BASE64_LENGTH = ((MAX_PAYLOAD_BYTES + 2) / 3) * 4 + 4
    private const val MAX_ENTRIES = 250
    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5

    private class ProtoReader(private val data: ByteArray) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= data.size

        fun readVarint(): Long {
            var shift = 0
            var result = 0L
            while (shift < 64) {
                if (pos >= data.size) {
                    throw IllegalArgumentException("Truncated Protobuf varint")
                }
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) {
                    return result
                }
                shift += 7
            }
            throw IllegalArgumentException("Malformed Protobuf varint (too long)")
        }

        fun readBytes(): ByteArray {
            val lenLong = readVarint()
            val remaining = (data.size - pos).toLong()
            require(lenLong in 0L..remaining) {
                "Invalid Protobuf length-delimited field length: $lenLong"
            }
            val length = lenLong.toInt()
            val slice = data.copyOfRange(pos, pos + length)
            pos += length
            return slice
        }

        fun readString(): String {
            val bytes = readBytes()
            return String(bytes, StandardCharsets.UTF_8)
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint()
                WIRE_64BIT -> {
                    require(data.size - pos >= 8) { "Truncated 64-bit Protobuf field" }
                    pos += 8
                }
                WIRE_LENGTH_DELIMITED -> {
                    val lenLong = readVarint()
                    val remaining = (data.size - pos).toLong()
                    require(lenLong in 0L..remaining) {
                        "Invalid skip length: $lenLong"
                    }
                    pos += lenLong.toInt()
                }
                WIRE_32BIT -> {
                    require(data.size - pos >= 4) { "Truncated 32-bit Protobuf field" }
                    pos += 4
                }
                else -> throw IllegalArgumentException("Unsupported Protobuf wire type: $wireType")
            }
        }
    }
}

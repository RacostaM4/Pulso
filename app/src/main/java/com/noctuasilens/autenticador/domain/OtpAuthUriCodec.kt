package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.crypto.Argon2idKeyDerivation
import com.noctuasilens.core.crypto.PassphraseKeyDerivation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Pure JVM codec for:
 * - `otpauth://totp/...` and `otpauth://hotp/...` URIs (RFC/Key Uri Format)
 * - Aegis plain JSON export (`db.entries`)
 * - Encrypted `.noctua2fa` backup envelopes via [Argon2idKeyDerivation] (v2 Argon2id + AES-256-GCM)
 *   with legacy v1 PBKDF2-HMAC-SHA256 read compatibility via [PassphraseKeyDerivation]
 */
object OtpAuthUriCodec {

    const val MAX_IMPORT_CHARS = BoundedStreamReader.MAX_IMPORT_BYTES
    const val MAX_ENTRIES = 2_000
    const val MAX_SECRET_LENGTH = 512
    const val MIN_PERIOD_SECONDS = 10
    const val MAX_PERIOD_SECONDS = 300

    val BACKUP_AAD: ByteArray =
        "com.noctuasilens.autenticador:backup:v1".toByteArray(Charsets.UTF_8)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Parses an `otpauth://totp/...` or `otpauth://hotp/...` URI into an [OtpEntry].
     *
     * @throws IllegalArgumentException if the URI is malformed or missing required fields.
     */
    fun parseUri(rawUri: String, nowMs: Long = System.currentTimeMillis()): OtpEntry {
        val trimmed = rawUri.trim()
        val uri = URI(trimmed)
        require(uri.scheme.equals("otpauth", ignoreCase = true)) {
            "Expected otpauth:// scheme, got '${uri.scheme}'"
        }

        val type = when (uri.authority?.lowercase()) {
            "totp" -> OtpType.TOTP
            "hotp" -> OtpType.HOTP
            else -> throw IllegalArgumentException("Unsupported OTP type: '${uri.authority}'")
        }

        val rawPath = uri.rawPath.orEmpty().removePrefix("/")
        val decodedLabel = decodeComponent(rawPath)
        val labelParts = decodedLabel.split(":", limit = 2)
        val labelIssuer = if (labelParts.size == 2) labelParts[0].trim() else ""
        val accountName = if (labelParts.size == 2) labelParts[1].trim() else labelParts[0].trim()

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val rawSecret = params["secret"]?.trim().orEmpty()
        require(rawSecret.isNotEmpty()) { "Missing 'secret' parameter in otpauth URI" }
        require(rawSecret.length <= MAX_SECRET_LENGTH * 2) {
            "Secret exceeds maximum allowed length ($MAX_SECRET_LENGTH chars)"
        }
        val normalizedSecret = OtpGenerator.normalizeBase32(rawSecret)
        require(normalizedSecret.length <= MAX_SECRET_LENGTH) {
            "Secret exceeds maximum allowed length ($MAX_SECRET_LENGTH chars)"
        }
        require(OtpGenerator.isValidBase32(normalizedSecret)) {
            "Invalid Base32 'secret' parameter in otpauth URI"
        }

        val paramIssuer = params["issuer"]?.trim().orEmpty()
        val issuer = paramIssuer.ifEmpty { labelIssuer }

        val algorithm = when (params["algorithm"]?.trim()?.uppercase()) {
            null, "", "SHA1", "HMACSHA1" -> OtpAlgorithm.SHA1
            "SHA256", "HMACSHA256" -> OtpAlgorithm.SHA256
            "SHA512", "HMACSHA512" -> OtpAlgorithm.SHA512
            else -> throw IllegalArgumentException("Unsupported algorithm: '${params["algorithm"]}'")
        }

        val digits = params["digits"]?.toIntOrNull() ?: 6
        require(digits in 6..8) { "Digits must be between 6 and 8, got $digits" }

        val period = if (type == OtpType.TOTP) {
            val rawPeriod = params["period"]?.toIntOrNull() ?: 30
            require(rawPeriod > 0) { "Period must be positive, got $rawPeriod" }
            rawPeriod.coerceIn(MIN_PERIOD_SECONDS, MAX_PERIOD_SECONDS)
        } else {
            30
        }

        val counter = if (type == OtpType.HOTP) {
            (params["counter"]?.toLongOrNull() ?: 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        return OtpEntry(
            id = UUID.randomUUID().toString(),
            issuer = issuer,
            accountName = accountName,
            secretBase32 = normalizedSecret,
            type = type,
            algorithm = algorithm,
            digits = digits,
            periodSeconds = period,
            counter = counter,
            createdAtMs = nowMs,
        )
    }

    /**
     * Serializes an [OtpEntry] back into a standards-compliant `otpauth://` URI.
     */
    fun toUri(entry: OtpEntry): String {
        val typeSegment = when (entry.type) {
            OtpType.TOTP -> "totp"
            OtpType.HOTP -> "hotp"
        }
        val label = if (entry.issuer.isNotBlank() && entry.accountName.isNotBlank()) {
            "${encodePathComponent(entry.issuer)}:${encodePathComponent(entry.accountName)}"
        } else if (entry.issuer.isNotBlank()) {
            encodePathComponent(entry.issuer)
        } else {
            encodePathComponent(entry.accountName)
        }

        val query = mutableListOf<String>()
        query += "secret=${OtpGenerator.normalizeBase32(entry.secretBase32)}"
        if (entry.issuer.isNotBlank()) {
            query += "issuer=${encodeQueryComponent(entry.issuer)}"
        }
        query += "algorithm=${entry.algorithm.uriLabel}"
        query += "digits=${entry.digits}"
        when (entry.type) {
            OtpType.TOTP -> query += "period=${entry.periodSeconds}"
            OtpType.HOTP -> query += "counter=${entry.counter}"
        }

        return "otpauth://$typeSegment/$label?${query.joinToString("&")}"
    }

    /**
     * Imports entries from an unencrypted Aegis Authenticator JSON export (`db.entries`).
     */
    fun importAegisPlainJson(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<OtpEntry> {
        require(rawJson.length <= MAX_IMPORT_CHARS) {
            "Aegis JSON exceeds maximum allowed size ($MAX_IMPORT_CHARS chars)"
        }
        val root = json.parseToJsonElement(rawJson).jsonObject
        val db = root["db"]?.jsonObject
            ?: throw IllegalArgumentException("Missing 'db' object in Aegis JSON export")
        val header = root["header"]?.jsonObject
        val isEncrypted = header?.get("slots")?.let { it !is kotlinx.serialization.json.JsonNull } == true
        require(!isEncrypted || db.containsKey("entries")) {
            "Encrypted Aegis vaults are not supported directly. Export as plain JSON in Aegis first."
        }

        val entriesArray: JsonArray = db["entries"]?.jsonArray
            ?: throw IllegalArgumentException("Missing 'db.entries' array in Aegis JSON export")
        require(entriesArray.size <= MAX_ENTRIES) {
            "Aegis JSON exceeds maximum allowed entries ($MAX_ENTRIES)"
        }

        val result = mutableListOf<OtpEntry>()
        for (element in entriesArray) {
            val obj: JsonObject = element.jsonObject
            val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: continue
            val type = when (typeStr) {
                "totp" -> OtpType.TOTP
                "hotp" -> OtpType.HOTP
                else -> continue // Skip unsupported schemes like steam/yandex/motp
            }

            val info = obj["info"]?.jsonObject ?: continue
            val rawSecret = info["secret"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (rawSecret.isEmpty() || rawSecret.length > MAX_SECRET_LENGTH * 2) continue
            val normalizedSecret = OtpGenerator.normalizeBase32(rawSecret)
            if (normalizedSecret.isEmpty() ||
                normalizedSecret.length > MAX_SECRET_LENGTH ||
                !OtpGenerator.isValidBase32(normalizedSecret)
            ) {
                continue
            }

            val algoStr = info["algo"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "SHA1"
            val algorithm = when (algoStr) {
                "SHA256" -> OtpAlgorithm.SHA256
                "SHA512" -> OtpAlgorithm.SHA512
                else -> OtpAlgorithm.SHA1
            }

            val digits = (info["digits"]?.jsonPrimitive?.intOrNull ?: 6).coerceIn(6, 8)
            val period = (info["period"]?.jsonPrimitive?.intOrNull ?: 30)
                .coerceIn(MIN_PERIOD_SECONDS, MAX_PERIOD_SECONDS)
            val counter = (info["counter"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)

            val issuer = obj["issuer"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val tag = obj["groups"]?.let { groupsEl ->
                runCatching {
                    groupsEl.jsonArray.firstOrNull()?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                }.getOrDefault("")
            }.orEmpty()
            val id = obj["uuid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: UUID.randomUUID().toString()

            result += OtpEntry(
                id = id,
                issuer = issuer,
                accountName = name,
                secretBase32 = normalizedSecret,
                type = type,
                algorithm = algorithm,
                digits = digits,
                periodSeconds = period,
                counter = counter,
                tag = tag,
                isFavorite = obj["favorite"]?.jsonPrimitive?.contentOrNull == "true",
                createdAtMs = nowMs,
            )
        }
        return result
    }

    /**
     * Encrypts a [PulsoVaultSnapshot] into a portable v2 `.noctua2fa` envelope using
     * Argon2id (RFC 9106) + AES-256-GCM.
     */
    fun encryptBackup(
        snapshot: PulsoVaultSnapshot,
        passphrase: CharArray,
        memoryKiB: Int = Argon2idKeyDerivation.DEFAULT_MEMORY_KIB,
        iterations: Int = Argon2idKeyDerivation.DEFAULT_ITERATIONS,
        parallelism: Int = Argon2idKeyDerivation.DEFAULT_PARALLELISM,
    ): ByteArray {
        val plaintext = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        return try {
            Argon2idKeyDerivation.encryptWithArgon2id(
                plaintext = plaintext,
                passphrase = passphrase,
                aad = BACKUP_AAD,
                memoryKiB = memoryKiB,
                iterations = iterations,
                parallelism = parallelism,
            )
        } finally {
            plaintext.fill(0)
        }
    }

    /**
     * Decrypts a `.noctua2fa` backup envelope created by [encryptBackup].
     */
    fun decryptBackup(
        backupBytes: ByteArray,
        passphrase: CharArray,
    ): PulsoVaultSnapshot {
        val plaintext = PassphraseKeyDerivation.decryptWithPassphrase(
            backup = backupBytes,
            passphrase = passphrase,
            aad = BACKUP_AAD,
        )
        return try {
            val payload = String(plaintext, Charsets.UTF_8)
            json.decodeFromString<PulsoVaultSnapshot>(payload)
        } finally {
            plaintext.fill(0)
        }
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split("&")) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) decodeComponent(pair.substring(0, idx)) else decodeComponent(pair)
            val value = if (idx >= 0) decodeComponent(pair.substring(idx + 1)) else ""
            map[key.lowercase()] = value
        }
        return map
    }

    private fun decodeComponent(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun encodeQueryComponent(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun encodePathComponent(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

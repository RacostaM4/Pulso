package com.noctuasilens.autenticador.domain

import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

enum class TwoFaImportFormat {
    GOOGLE_MIGRATION,
    OTPAUTH_URI,
    AEGIS_JSON,
    TWO_FAS_JSON,
    AND_OTP_JSON,
}

data class TwoFaImportResult(
    val format: TwoFaImportFormat,
    val entries: List<OtpEntry>,
)

/**
 * Auto-detecting, pure-Kotlin 2FA importer supporting:
 * - Google Authenticator `otpauth-migration://` URIs
 * - Standard `otpauth://` URIs (single or newline-separated)
 * - Aegis Authenticator plain JSON exports (`db.entries`)
 * - 2FAS Authenticator `.2fas` JSON exports (`services`)
 * - andOTP plain JSON exports (top-level array)
 */
object Universal2faImporter {

    const val MAX_IMPORT_CHARS = OtpAuthUriCodec.MAX_IMPORT_CHARS
    const val MAX_ENTRIES = OtpAuthUriCodec.MAX_ENTRIES
    const val MAX_SECRET_LENGTH = OtpAuthUriCodec.MAX_SECRET_LENGTH

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Auto-detects the format of [raw] and imports normalized [OtpEntry] records.
     *
     * @throws IllegalArgumentException if the format is unrecognized or malformed.
     */
    fun import(
        raw: String,
        nowMs: Long = System.currentTimeMillis(),
    ): TwoFaImportResult {
        require(raw.length <= MAX_IMPORT_CHARS) {
            "Import payload exceeds maximum allowed size ($MAX_IMPORT_CHARS chars)"
        }
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Import payload is empty" }

        // 1. Google Authenticator migration URI(s)
        if (trimmed.startsWith("otpauth-migration://", ignoreCase = true)) {
            val entries = mutableListOf<OtpEntry>()
            for (line in trimmed.lineSequence()) {
                val clean = line.trim()
                if (!GoogleAuthMigrationParser.isMigrationUri(clean)) continue
                val batch = GoogleAuthMigrationParser.parseUri(clean, nowMs)
                require(entries.size + batch.size <= MAX_ENTRIES) {
                    "Import payload exceeds maximum allowed entries ($MAX_ENTRIES)"
                }
                entries.addAll(batch)
            }
            require(entries.isNotEmpty()) { "No valid entries found in otpauth-migration URI" }
            return TwoFaImportResult(TwoFaImportFormat.GOOGLE_MIGRATION, entries)
        }

        // 2. Standard otpauth:// URI(s)
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val entries = mutableListOf<OtpEntry>()
            for (line in trimmed.lineSequence()) {
                val clean = line.trim()
                if (!clean.startsWith("otpauth://", ignoreCase = true)) continue
                val parsed = runCatching { OtpAuthUriCodec.parseUri(clean, nowMs) }.getOrNull() ?: continue
                require(entries.size < MAX_ENTRIES) {
                    "Import payload exceeds maximum allowed entries ($MAX_ENTRIES)"
                }
                entries.add(parsed)
            }
            require(entries.isNotEmpty()) { "No valid otpauth:// entries found" }
            return TwoFaImportResult(TwoFaImportFormat.OTPAUTH_URI, entries)
        }

        // 3. JSON formats: andOTP (array), Aegis (`db.entries`), 2FAS (`services`)
        val element = runCatching { json.parseToJsonElement(trimmed) }.getOrElse {
            throw IllegalArgumentException("Unrecognized 2FA import format", it)
        }

        return when (element) {
            is JsonArray -> {
                val entries = importAndOtpArray(element, nowMs)
                TwoFaImportResult(TwoFaImportFormat.AND_OTP_JSON, entries)
            }
            is JsonObject -> {
                when {
                    element.containsKey("db") -> {
                        val entries = OtpAuthUriCodec.importAegisPlainJson(trimmed, nowMs)
                        TwoFaImportResult(TwoFaImportFormat.AEGIS_JSON, entries)
                    }
                    element.containsKey("services") -> {
                        val entries = importTwoFasObject(element, nowMs)
                        TwoFaImportResult(TwoFaImportFormat.TWO_FAS_JSON, entries)
                    }
                    else -> throw IllegalArgumentException("Unsupported JSON 2FA export format")
                }
            }
            else -> throw IllegalArgumentException("Unsupported JSON 2FA export format")
        }
    }

    /**
     * Imports a 2FAS (`.2fas`) JSON export containing a `services` array.
     */
    fun importTwoFasJson(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<OtpEntry> {
        require(rawJson.length <= MAX_IMPORT_CHARS) {
            "2FAS JSON exceeds maximum allowed size ($MAX_IMPORT_CHARS chars)"
        }
        val root = json.parseToJsonElement(rawJson).jsonObject
        return importTwoFasObject(root, nowMs)
    }

    private fun importTwoFasObject(root: JsonObject, nowMs: Long): List<OtpEntry> {
        val groupNames = mutableMapOf<String, String>()
        root["groups"]?.let { el ->
            if (el is JsonArray) {
                for (groupEl in el) {
                    val gObj = groupEl as? JsonObject ?: continue
                    val id = gObj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val name = gObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (name.isNotEmpty()) groupNames[id] = name
                }
            }
        }

        val services = root["services"]?.jsonArray
            ?: throw IllegalArgumentException("Missing 'services' array in 2FAS JSON export")
        require(services.size <= MAX_ENTRIES) {
            "2FAS JSON exceeds maximum allowed entries ($MAX_ENTRIES)"
        }

        val result = mutableListOf<OtpEntry>()
        for (el in services) {
            val svc = el as? JsonObject ?: continue
            val rawSecret = svc["secret"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (rawSecret.isEmpty() || rawSecret.length > MAX_SECRET_LENGTH * 2) continue
            val normalizedSecret = OtpGenerator.normalizeBase32(rawSecret)
            if (normalizedSecret.isEmpty() ||
                normalizedSecret.length > MAX_SECRET_LENGTH ||
                !OtpGenerator.isValidBase32(normalizedSecret)
            ) {
                continue
            }

            val otp = svc["otp"] as? JsonObject
            val tokenTypeStr = otp?.get("tokenType")?.jsonPrimitive?.contentOrNull?.uppercase() ?: "TOTP"
            val type = when (tokenTypeStr) {
                "TOTP" -> OtpType.TOTP
                "HOTP" -> OtpType.HOTP
                else -> continue
            }

            val algoStr = otp?.get("algorithm")?.jsonPrimitive?.contentOrNull?.uppercase() ?: "SHA1"
            val algorithm = when (algoStr) {
                "SHA256", "HMACSHA256" -> OtpAlgorithm.SHA256
                "SHA512", "HMACSHA512" -> OtpAlgorithm.SHA512
                else -> OtpAlgorithm.SHA1
            }

            val digits = (otp?.get("digits")?.jsonPrimitive?.intOrNull ?: 6).coerceIn(6, 8)
            val period = (otp?.get("period")?.jsonPrimitive?.intOrNull ?: 30)
                .coerceIn(OtpAuthUriCodec.MIN_PERIOD_SECONDS, OtpAuthUriCodec.MAX_PERIOD_SECONDS)
            val counter = (otp?.get("counter")?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)

            val serviceName = svc["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val otpIssuer = otp?.get("issuer")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val account = otp?.get("account")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val groupId = svc["groupId"]?.jsonPrimitive?.contentOrNull
            val tag = groupId?.let { groupNames[it] }.orEmpty()

            result += OtpEntry(
                id = UUID.randomUUID().toString(),
                issuer = otpIssuer.ifEmpty { serviceName },
                accountName = account.ifEmpty {
                    if (otpIssuer.isNotEmpty() && serviceName != otpIssuer) serviceName else ""
                },
                secretBase32 = normalizedSecret,
                type = type,
                algorithm = algorithm,
                digits = digits,
                periodSeconds = period,
                counter = counter,
                tag = tag,
                createdAtMs = nowMs,
            )
        }
        return result
    }

    /**
     * Imports an andOTP plain JSON export (top-level JSON array of entry objects).
     */
    fun importAndOtpJson(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<OtpEntry> {
        require(rawJson.length <= MAX_IMPORT_CHARS) {
            "andOTP JSON exceeds maximum allowed size ($MAX_IMPORT_CHARS chars)"
        }
        val array = json.parseToJsonElement(rawJson).jsonArray
        return importAndOtpArray(array, nowMs)
    }

    private fun importAndOtpArray(array: JsonArray, nowMs: Long): List<OtpEntry> {
        require(array.size <= MAX_ENTRIES) {
            "andOTP JSON exceeds maximum allowed entries ($MAX_ENTRIES)"
        }
        val result = mutableListOf<OtpEntry>()
        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val rawSecret = obj["secret"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (rawSecret.isEmpty() || rawSecret.length > MAX_SECRET_LENGTH * 2) continue
            val normalizedSecret = OtpGenerator.normalizeBase32(rawSecret)
            if (normalizedSecret.isEmpty() ||
                normalizedSecret.length > MAX_SECRET_LENGTH ||
                !OtpGenerator.isValidBase32(normalizedSecret)
            ) {
                continue
            }

            val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "TOTP"
            val type = when (typeStr) {
                "TOTP" -> OtpType.TOTP
                "HOTP" -> OtpType.HOTP
                else -> continue
            }

            val algoStr = obj["algorithm"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "SHA1"
            val algorithm = when (algoStr) {
                "SHA256" -> OtpAlgorithm.SHA256
                "SHA512" -> OtpAlgorithm.SHA512
                else -> OtpAlgorithm.SHA1
            }

            val digits = (obj["digits"]?.jsonPrimitive?.intOrNull ?: 6).coerceIn(6, 8)
            val period = (obj["period"]?.jsonPrimitive?.intOrNull ?: 30)
                .coerceIn(OtpAuthUriCodec.MIN_PERIOD_SECONDS, OtpAuthUriCodec.MAX_PERIOD_SECONDS)
            val counter = (obj["counter"]?.jsonPrimitive?.longOrNull ?: 0L).coerceAtLeast(0L)

            var issuer = obj["issuer"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            var label = obj["label"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (issuer.isEmpty() && label.contains(':')) {
                val parts = label.split(':', limit = 2)
                issuer = parts[0].trim()
                label = parts[1].trim()
            } else if (issuer.isNotEmpty() && label.startsWith("$issuer:", ignoreCase = true)) {
                label = label.substring(issuer.length + 1).trim()
            }

            val tag = obj["tags"]?.let { tagsEl ->
                if (tagsEl is JsonArray) {
                    tagsEl.firstOrNull()?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                } else {
                    ""
                }
            }.orEmpty()

            result += OtpEntry(
                id = UUID.randomUUID().toString(),
                issuer = issuer,
                accountName = label,
                secretBase32 = normalizedSecret,
                type = type,
                algorithm = algorithm,
                digits = digits,
                periodSeconds = period,
                counter = counter,
                tag = tag,
                createdAtMs = nowMs,
            )
        }
        return result
    }
}

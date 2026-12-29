package com.noctuasilens.autenticador.domain.model

import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import kotlinx.serialization.Serializable

@Serializable
enum class OtpType {
    TOTP,
    HOTP,
}

@Serializable
enum class OtpAlgorithm(val jcaName: String, val uriLabel: String) {
    SHA1("HmacSHA1", "SHA1"),
    SHA256("HmacSHA256", "SHA256"),
    SHA512("HmacSHA512", "SHA512"),
}

@Serializable
data class OtpEntry(
    val id: String,
    val issuer: String,
    val accountName: String,
    val secretBase32: String,
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Int = 30,
    val counter: Long = 0L,
    val tag: String = "",
    val isFavorite: Boolean = false,
    val createdAtMs: Long = 0L,
)

@Serializable
data class PulsoVaultSnapshot(
    val version: Int = 1,
    val entries: List<OtpEntry> = emptyList(),
)

enum class PulsoLanguage {
    ES,
    EN,
}

data class PulsoSettings(
    val language: PulsoLanguage = PulsoLanguage.ES,
    val themeMode: NoctuaThemeMode = NoctuaThemeMode.DARK,
    val personality: NoctuaPersonality = NoctuaPersonality.CLASSIC,
    val biometricLockEnabled: Boolean = false,
    val autoLockTimeoutMs: Long = 60_000L,
    val clipboardAutoClearSeconds: Int = 30,
    val hideCodesByDefault: Boolean = true,
    val flagSecureEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val spotlightTourCompleted: Boolean = false,
    val timeOffsetSeconds: Int = 0,
    val hasPinConfigured: Boolean = false,
)

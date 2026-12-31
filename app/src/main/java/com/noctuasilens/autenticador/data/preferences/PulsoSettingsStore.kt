package com.noctuasilens.autenticador.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.noctuasilens.autenticador.domain.PinBackoffState
import com.noctuasilens.autenticador.domain.model.PulsoLanguage
import com.noctuasilens.autenticador.domain.model.PulsoSettings
import com.noctuasilens.core.crypto.DuressPinManager
import com.noctuasilens.core.crypto.DuressPinRecord
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import java.util.Locale

class PulsoSettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PulsoSettings {
        val defaultLang = if (Locale.getDefault().language.startsWith("en", ignoreCase = true)) {
            PulsoLanguage.EN
        } else {
            PulsoLanguage.ES
        }
        val language = prefs.getString(KEY_LANGUAGE, null)
            ?.let { raw -> runCatching { PulsoLanguage.valueOf(raw) }.getOrNull() }
            ?: defaultLang

        val themeMode = prefs.getString(KEY_THEME_MODE, null)
            ?.let { raw -> runCatching { NoctuaThemeMode.valueOf(raw) }.getOrNull() }
            ?: NoctuaThemeMode.DARK

        val personality = prefs.getString(KEY_PERSONALITY, null)
            ?.let { raw -> runCatching { NoctuaPersonality.valueOf(raw) }.getOrNull() }
            ?: NoctuaPersonality.CLASSIC

        val pinRecord = loadPinRecord()
        return PulsoSettings(
            language = language,
            themeMode = themeMode,
            personality = personality,
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
            autoLockTimeoutMs = prefs.getLong(KEY_AUTO_LOCK_MS, 60_000L),
            clipboardAutoClearSeconds = prefs.getInt(KEY_CLIPBOARD_CLEAR_S, 30),
            hideCodesByDefault = prefs.getBoolean(KEY_HIDE_CODES, true),
            flagSecureEnabled = prefs.getBoolean(KEY_FLAG_SECURE, true),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            spotlightTourCompleted = prefs.getBoolean(KEY_SPOTLIGHT_DONE, false),
            timeOffsetSeconds = prefs.getInt(KEY_TIME_OFFSET_S, 0).coerceIn(-120, 120),
            hasPinConfigured = pinRecord != null,
        )
    }

    fun save(settings: PulsoSettings) {
        prefs.edit()
            .putString(KEY_LANGUAGE, settings.language.name)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_PERSONALITY, settings.personality.name)
            .putBoolean(KEY_BIOMETRIC_LOCK, settings.biometricLockEnabled)
            .putLong(KEY_AUTO_LOCK_MS, settings.autoLockTimeoutMs)
            .putInt(KEY_CLIPBOARD_CLEAR_S, settings.clipboardAutoClearSeconds)
            .putBoolean(KEY_HIDE_CODES, settings.hideCodesByDefault)
            .putBoolean(KEY_FLAG_SECURE, settings.flagSecureEnabled)
            .putBoolean(KEY_ONBOARDING_DONE, settings.onboardingCompleted)
            .putBoolean(KEY_SPOTLIGHT_DONE, settings.spotlightTourCompleted)
            .putInt(KEY_TIME_OFFSET_S, settings.timeOffsetSeconds.coerceIn(-120, 120))
            .apply()
    }

    fun loadPinRecord(): DuressPinRecord? =
        DuressPinManager.decode(prefs.getString(KEY_PIN_RECORD, null))

    fun savePinRecord(record: DuressPinRecord) {
        prefs.edit()
            .putString(KEY_PIN_RECORD, DuressPinManager.encode(record))
            .apply()
    }

    fun clearPinRecord() {
        prefs.edit()
            .remove(KEY_PIN_RECORD)
            .apply()
    }

    fun loadPinBackoff(): PinBackoffState = PinBackoffState(
        failedAttempts = prefs.getInt(KEY_PIN_FAILED_ATTEMPTS, 0).coerceAtLeast(0),
        lockoutUntilMs = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL_MS, 0L).coerceAtLeast(0L),
    )

    fun savePinBackoff(state: PinBackoffState) {
        prefs.edit()
            .putInt(KEY_PIN_FAILED_ATTEMPTS, state.failedAttempts.coerceAtLeast(0))
            .putLong(KEY_PIN_LOCKOUT_UNTIL_MS, state.lockoutUntilMs.coerceAtLeast(0L))
            .apply()
    }

    fun clearPinBackoff() {
        prefs.edit()
            .remove(KEY_PIN_FAILED_ATTEMPTS)
            .remove(KEY_PIN_LOCKOUT_UNTIL_MS)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "pulso_settings_prefs"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PERSONALITY = "personality"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_AUTO_LOCK_MS = "auto_lock_ms"
        private const val KEY_CLIPBOARD_CLEAR_S = "clipboard_clear_s"
        private const val KEY_HIDE_CODES = "hide_codes"
        private const val KEY_FLAG_SECURE = "flag_secure"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SPOTLIGHT_DONE = "spotlight_done"
        private const val KEY_TIME_OFFSET_S = "time_offset_s"
        private const val KEY_PIN_RECORD = "duress_pin_record_v1"
        private const val KEY_PIN_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_PIN_LOCKOUT_UNTIL_MS = "pin_lockout_until_ms"
    }
}

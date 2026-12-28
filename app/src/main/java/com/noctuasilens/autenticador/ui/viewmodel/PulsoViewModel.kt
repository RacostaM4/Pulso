package com.noctuasilens.autenticador.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.noctuasilens.autenticador.data.preferences.PulsoSettingsStore
import com.noctuasilens.autenticador.data.storage.EncryptedOtpVaultRepository
import com.noctuasilens.autenticador.domain.OtpAuthUriCodec
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.domain.model.PulsoLanguage
import com.noctuasilens.autenticador.domain.model.PulsoSettings
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import com.noctuasilens.core.security.InactivityLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class PulsoScreen {
    HOME,
    SETTINGS,
    ABOUT,
}

data class PulsoUiState(
    val entries: List<OtpEntry> = emptyList(),
    val settings: PulsoSettings = PulsoSettings(),
    val activeScreen: PulsoScreen = PulsoScreen.HOME,
    val isLocked: Boolean = false,
    val isReplayingOnboarding: Boolean = false,
    val searchQuery: String = "",
    val selectedTag: String? = null,
    val favoritesOnly: Boolean = false,
    val revealedEntryIds: Set<String> = emptySet(),
    val storageError: String? = null,
)

class PulsoViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = PulsoSettingsStore(application)
    private val vaultRepository = EncryptedOtpVaultRepository(application)

    private var lockManager: InactivityLockManager

    private val _uiState = MutableStateFlow(PulsoUiState())
    val uiState: StateFlow<PulsoUiState> = _uiState.asStateFlow()

    init {
        val loadedSettings = settingsStore.load()
        lockManager = InactivityLockManager(
            timeoutMs = loadedSettings.autoLockTimeoutMs,
            startLocked = loadedSettings.biometricLockEnabled,
        )
        val loadedEntries = runCatching { vaultRepository.loadEntries() }.getOrElse { emptyList() }
        _uiState.value = PulsoUiState(
            entries = loadedEntries,
            settings = loadedSettings,
            isLocked = loadedSettings.biometricLockEnabled,
        )
    }

    fun navigateTo(screen: PulsoScreen) {
        _uiState.update { it.copy(activeScreen = screen) }
    }

    fun onUserInteraction() {
        if (_uiState.value.settings.biometricLockEnabled) {
            lockManager.onUserInteraction()
        }
    }

    fun onBackground() {
        if (_uiState.value.settings.biometricLockEnabled) {
            lockManager.onBackground()
        }
    }

    fun onForeground() {
        if (_uiState.value.settings.biometricLockEnabled) {
            val locked = lockManager.onForeground()
            _uiState.update { it.copy(isLocked = locked, revealedEntryIds = if (locked) emptySet() else it.revealedEntryIds) }
        }
    }

    fun unlock() {
        lockManager.unlock()
        _uiState.update { it.copy(isLocked = false) }
    }

    fun lockNow() {
        if (_uiState.value.settings.biometricLockEnabled) {
            lockManager.lockNow()
            _uiState.update { it.copy(isLocked = true, revealedEntryIds = emptySet()) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectTag(tag: String?) {
        _uiState.update { it.copy(selectedTag = tag, favoritesOnly = false) }
    }

    fun selectFavoritesOnly() {
        _uiState.update { it.copy(favoritesOnly = true, selectedTag = null) }
    }

    fun clearFilters() {
        _uiState.update { it.copy(searchQuery = "", selectedTag = null, favoritesOnly = false) }
    }

    fun toggleReveal(entryId: String) {
        _uiState.update { state ->
            val next = if (entryId in state.revealedEntryIds) {
                state.revealedEntryIds - entryId
            } else {
                state.revealedEntryIds + entryId
            }
            state.copy(revealedEntryIds = next)
        }
    }

    fun upsertEntry(entry: OtpEntry) {
        val current = _uiState.value.entries.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == entry.id }
        val normalized = if (entry.id.isBlank()) entry.copy(id = UUID.randomUUID().toString()) else entry
        if (existingIdx >= 0) {
            current[existingIdx] = normalized
        } else {
            current.add(0, normalized)
        }
        persistEntries(current)
    }

    fun deleteEntry(entryId: String) {
        val next = _uiState.value.entries.filterNot { it.id == entryId }
        persistEntries(next)
        _uiState.update { it.copy(revealedEntryIds = it.revealedEntryIds - entryId) }
    }

    fun toggleFavorite(entryId: String) {
        val next = _uiState.value.entries.map {
            if (it.id == entryId) it.copy(isFavorite = !it.isFavorite) else it
        }
        persistEntries(next)
    }

    fun incrementHotpCounter(entryId: String) {
        val next = _uiState.value.entries.map {
            if (it.id == entryId && it.type == OtpType.HOTP) it.copy(counter = it.counter + 1L) else it
        }
        persistEntries(next)
    }

    fun importEntries(incoming: List<OtpEntry>): Int {
        if (incoming.isEmpty()) return 0
        val current = _uiState.value.entries.toMutableList()
        val existingKeys = current.map { "${it.issuer}|${it.accountName}|${it.secretBase32}" }.toMutableSet()
        var added = 0
        for (entry in incoming) {
            val key = "${entry.issuer}|${entry.accountName}|${entry.secretBase32}"
            if (existingKeys.add(key)) {
                current.add(entry.copy(id = entry.id.ifBlank { UUID.randomUUID().toString() }))
                added += 1
            }
        }
        if (added > 0) {
            persistEntries(current)
        }
        return added
    }

    fun exportEncryptedBackup(passphrase: CharArray): ByteArray {
        val snapshot = PulsoVaultSnapshot(version = 1, entries = _uiState.value.entries)
        return OtpAuthUriCodec.encryptBackup(snapshot, passphrase)
    }

    fun importEncryptedBackup(backupBytes: ByteArray, passphrase: CharArray): Int {
        val snapshot = OtpAuthUriCodec.decryptBackup(backupBytes, passphrase)
        return importEntries(snapshot.entries)
    }

    fun importAegisJson(rawJson: String): Int {
        val parsed = OtpAuthUriCodec.importAegisPlainJson(rawJson)
        return importEntries(parsed)
    }

    fun setLanguage(language: PulsoLanguage) {
        updateSettings { it.copy(language = language) }
    }

    fun setThemeMode(themeMode: NoctuaThemeMode) {
        updateSettings { it.copy(themeMode = themeMode) }
    }

    fun setPersonality(personality: NoctuaPersonality) {
        updateSettings { it.copy(personality = personality) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        updateSettings { it.copy(biometricLockEnabled = enabled) }
        if (enabled) {
            lockManager = InactivityLockManager(
                timeoutMs = _uiState.value.settings.autoLockTimeoutMs,
                startLocked = false,
            )
            lockManager.unlock()
        } else {
            _uiState.update { it.copy(isLocked = false) }
        }
    }

    fun setAutoLockTimeoutMs(timeoutMs: Long) {
        updateSettings { it.copy(autoLockTimeoutMs = timeoutMs) }
        lockManager = InactivityLockManager(
            timeoutMs = timeoutMs,
            startLocked = _uiState.value.isLocked,
        )
    }

    fun setClipboardAutoClearSeconds(seconds: Int) {
        updateSettings { it.copy(clipboardAutoClearSeconds = seconds) }
    }

    fun setHideCodesByDefault(hide: Boolean) {
        updateSettings { it.copy(hideCodesByDefault = hide) }
        if (hide) {
            _uiState.update { it.copy(revealedEntryIds = emptySet()) }
        }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        updateSettings { it.copy(flagSecureEnabled = enabled) }
    }

    fun completeOnboarding() {
        updateSettings { it.copy(onboardingCompleted = true) }
        _uiState.update { it.copy(isReplayingOnboarding = false, activeScreen = PulsoScreen.HOME) }
    }

    fun completeSpotlightTour() {
        updateSettings { it.copy(spotlightTourCompleted = true) }
    }

    fun replayGuideAndTour() {
        updateSettings { it.copy(spotlightTourCompleted = false) }
        _uiState.update {
            it.copy(
                isReplayingOnboarding = true,
                activeScreen = PulsoScreen.HOME,
            )
        }
    }

    private fun updateSettings(transform: (PulsoSettings) -> PulsoSettings) {
        val next = transform(_uiState.value.settings)
        settingsStore.save(next)
        _uiState.update { it.copy(settings = next) }
    }

    private fun persistEntries(entries: List<OtpEntry>) {
        runCatching { vaultRepository.saveEntries(entries) }
            .onSuccess {
                _uiState.update { it.copy(entries = entries, storageError = null) }
            }
            .onFailure { err ->
                _uiState.update { it.copy(storageError = err.message) }
            }
    }
}

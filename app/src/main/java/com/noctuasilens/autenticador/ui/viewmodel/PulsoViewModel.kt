package com.noctuasilens.autenticador.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.noctuasilens.autenticador.data.preferences.PulsoSettingsStore
import com.noctuasilens.autenticador.data.storage.EncryptedOtpVaultRepository
import com.noctuasilens.autenticador.domain.OtpAuthUriCodec
import com.noctuasilens.autenticador.domain.PinBackoffPolicy
import com.noctuasilens.autenticador.domain.TwoFaImportResult
import com.noctuasilens.autenticador.domain.Universal2faImporter
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.domain.model.PulsoLanguage
import com.noctuasilens.autenticador.domain.model.PulsoSettings
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.crypto.DuressPinManager
import com.noctuasilens.core.crypto.DuressPinOutcome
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
    val isDecoyMode: Boolean = false,
    val isReplayingOnboarding: Boolean = false,
    val searchQuery: String = "",
    val selectedTag: String? = null,
    val favoritesOnly: Boolean = false,
    val revealedEntryIds: Set<String> = emptySet(),
    val pendingShortcutAction: String? = null,
    val storageError: String? = null,
    val vaultLoadFailed: Boolean = false,
    val pinLockoutUntilMs: Long = 0L,
)

class PulsoViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = PulsoSettingsStore(application)
    private val vaultRepository = EncryptedOtpVaultRepository(application)

    internal var clockMs: () -> Long = System::currentTimeMillis

    private var lockManager: InactivityLockManager
    private var realEntriesCache: List<OtpEntry> = emptyList()

    private val _uiState = MutableStateFlow(PulsoUiState())
    val uiState: StateFlow<PulsoUiState> = _uiState.asStateFlow()

    init {
        val loadedSettings = settingsStore.load()
        val backoff = settingsStore.loadPinBackoff()
        val lockRequired = loadedSettings.biometricLockEnabled || loadedSettings.hasPinConfigured
        lockManager = InactivityLockManager(
            timeoutMs = loadedSettings.autoLockTimeoutMs,
            startLocked = lockRequired,
        )
        var loadFailed = false
        var loadError: String? = null
        val loadedEntries = try {
            vaultRepository.loadEntries()
        } catch (err: Exception) {
            loadFailed = true
            loadError = err.message ?: "Failed to load encrypted vault"
            emptyList()
        }
        realEntriesCache = loadedEntries
        _uiState.value = PulsoUiState(
            entries = if (lockRequired) emptyList() else loadedEntries,
            settings = loadedSettings,
            isLocked = lockRequired,
            isDecoyMode = false,
            storageError = loadError,
            vaultLoadFailed = loadFailed,
            pinLockoutUntilMs = backoff.lockoutUntilMs,
        )
    }

    private fun isLockEnabled(settings: PulsoSettings = _uiState.value.settings): Boolean =
        settings.biometricLockEnabled || settings.hasPinConfigured

    fun navigateTo(screen: PulsoScreen) {
        _uiState.update { it.copy(activeScreen = screen) }
    }

    fun setPendingShortcutAction(action: String?) {
        _uiState.update { it.copy(pendingShortcutAction = action) }
    }

    fun consumePendingShortcutAction(): String? {
        val action = _uiState.value.pendingShortcutAction
        if (action != null) {
            _uiState.update { it.copy(pendingShortcutAction = null) }
        }
        return action
    }

    fun onUserInteraction() {
        if (isLockEnabled()) {
            lockManager.onUserInteraction()
        }
    }

    fun onBackground() {
        if (isLockEnabled()) {
            lockManager.onBackground()
        }
    }

    fun onForeground() {
        if (isLockEnabled()) {
            val locked = lockManager.onForeground()
            _uiState.update {
                it.copy(
                    isLocked = locked,
                    isDecoyMode = if (locked) false else it.isDecoyMode,
                    entries = if (locked) emptyList() else it.entries,
                    revealedEntryIds = if (locked) emptySet() else it.revealedEntryIds,
                )
            }
        }
    }

    fun unlock() {
        settingsStore.clearPinBackoff()
        lockManager.unlock()
        _uiState.update {
            it.copy(
                isLocked = false,
                isDecoyMode = false,
                entries = realEntriesCache,
                pinLockoutUntilMs = 0L,
            )
        }
    }

    fun unlockWithPin(pin: CharArray): DuressPinOutcome {
        val nowMs = clockMs()
        val backoff = settingsStore.loadPinBackoff()
        if (PinBackoffPolicy.isLockedOut(backoff, nowMs)) {
            _uiState.update { it.copy(pinLockoutUntilMs = backoff.lockoutUntilMs) }
            return DuressPinOutcome.INVALID
        }
        val record = settingsStore.loadPinRecord() ?: return DuressPinOutcome.INVALID
        val outcome = DuressPinManager.verify(record, pin)
        when (outcome) {
            DuressPinOutcome.PRIMARY_UNLOCK -> {
                settingsStore.clearPinBackoff()
                lockManager.unlock()
                _uiState.update {
                    it.copy(
                        isLocked = false,
                        isDecoyMode = false,
                        entries = realEntriesCache,
                        pinLockoutUntilMs = 0L,
                    )
                }
            }
            DuressPinOutcome.DURESS_UNLOCK -> {
                settingsStore.clearPinBackoff()
                lockManager.unlock()
                // Decoy mode: show an empty vault without mutating or erasing real encrypted data.
                _uiState.update {
                    it.copy(
                        isLocked = false,
                        isDecoyMode = true,
                        entries = emptyList(),
                        revealedEntryIds = emptySet(),
                        searchQuery = "",
                        selectedTag = null,
                        favoritesOnly = false,
                        activeScreen = PulsoScreen.HOME,
                        pinLockoutUntilMs = 0L,
                    )
                }
            }
            DuressPinOutcome.INVALID -> {
                val nextBackoff = PinBackoffPolicy.recordFailure(backoff, nowMs)
                settingsStore.savePinBackoff(nextBackoff)
                _uiState.update { it.copy(pinLockoutUntilMs = nextBackoff.lockoutUntilMs) }
            }
        }
        return outcome
    }

    fun configurePins(primaryPin: CharArray, duressPin: CharArray?): Boolean {
        if (_uiState.value.isDecoyMode) return false
        return runCatching {
            val record = DuressPinManager.createRecord(
                primaryPin = primaryPin,
                duressPin = duressPin?.takeIf { it.isNotEmpty() },
            )
            settingsStore.savePinRecord(record)
            settingsStore.clearPinBackoff()
            updateSettings { it.copy(hasPinConfigured = true) }
            _uiState.update { it.copy(pinLockoutUntilMs = 0L) }
            lockManager = InactivityLockManager(
                timeoutMs = _uiState.value.settings.autoLockTimeoutMs,
                startLocked = false,
            )
            lockManager.unlock()
        }.isSuccess
    }

    fun clearPins() {
        if (_uiState.value.isDecoyMode) return
        settingsStore.clearPinRecord()
        settingsStore.clearPinBackoff()
        updateSettings { it.copy(hasPinConfigured = false) }
        _uiState.update { it.copy(pinLockoutUntilMs = 0L) }
        if (!_uiState.value.settings.biometricLockEnabled) {
            _uiState.update { it.copy(isLocked = false, isDecoyMode = false, entries = realEntriesCache) }
        }
    }

    fun lockNow() {
        if (isLockEnabled()) {
            lockManager.lockNow()
            _uiState.update {
                it.copy(
                    isLocked = true,
                    isDecoyMode = false,
                    entries = emptyList(),
                    revealedEntryIds = emptySet(),
                )
            }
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

    private fun addNewEntries(incoming: List<OtpEntry>): List<OtpEntry> {
        if (incoming.isEmpty() || _uiState.value.vaultLoadFailed) return emptyList()
        val current = _uiState.value.entries.toMutableList()
        val existingKeys = current.map { "${it.issuer}|${it.accountName}|${it.secretBase32}" }.toMutableSet()
        val addedEntries = mutableListOf<OtpEntry>()
        for (entry in incoming) {
            val key = "${entry.issuer}|${entry.accountName}|${entry.secretBase32}"
            if (existingKeys.add(key)) {
                val normalized = entry.copy(id = entry.id.ifBlank { UUID.randomUUID().toString() })
                current.add(normalized)
                addedEntries.add(normalized)
            }
        }
        if (addedEntries.isNotEmpty()) {
            persistEntries(current)
        }
        return addedEntries
    }

    fun importEntries(incoming: List<OtpEntry>): Int = addNewEntries(incoming).size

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

    fun importUniversal(raw: String): TwoFaImportResult {
        val result = Universal2faImporter.import(raw)
        val addedEntries = addNewEntries(result.entries)
        return result.copy(entries = addedEntries)
    }

    fun setTimeOffsetSeconds(seconds: Int) {
        updateSettings { it.copy(timeOffsetSeconds = seconds.coerceIn(-120, 120)) }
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
        if (_uiState.value.isDecoyMode) return
        updateSettings { it.copy(biometricLockEnabled = enabled) }
        if (enabled) {
            lockManager = InactivityLockManager(
                timeoutMs = _uiState.value.settings.autoLockTimeoutMs,
                startLocked = false,
            )
            lockManager.unlock()
        } else if (!_uiState.value.settings.hasPinConfigured) {
            _uiState.update {
                it.copy(
                    isLocked = false,
                    entries = realEntriesCache,
                )
            }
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
        val state = _uiState.value
        // Fail closed: never overwrite an unreadable vault or mutate disk in decoy mode.
        if (state.vaultLoadFailed) {
            return
        }
        if (state.isDecoyMode) {
            _uiState.update { it.copy(entries = entries) }
            return
        }
        runCatching { vaultRepository.saveEntries(entries) }
            .onSuccess {
                realEntriesCache = entries
                _uiState.update { it.copy(entries = entries, storageError = null) }
            }
            .onFailure { err ->
                _uiState.update { it.copy(storageError = err.message) }
            }
    }
}

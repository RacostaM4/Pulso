package com.noctuasilens.autenticador

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.noctuasilens.autenticador.domain.model.PulsoLanguage
import com.noctuasilens.autenticador.ui.home.PulsoHomeScreen
import com.noctuasilens.autenticador.ui.lock.VaultLockScreen
import com.noctuasilens.autenticador.ui.onboarding.PulsoOnboardingScreen
import com.noctuasilens.autenticador.ui.pulsoStrings
import com.noctuasilens.autenticador.ui.settings.PulsoSettingsScreen
import com.noctuasilens.autenticador.ui.viewmodel.PulsoScreen
import com.noctuasilens.autenticador.ui.viewmodel.PulsoViewModel
import com.noctuasilens.core.design.NoctuaTheme
import com.noctuasilens.core.design.branding.NoctuaAppBrand
import com.noctuasilens.core.design.branding.NoctuaBrandSplash
import com.noctuasilens.core.design.designsystem.LocalNoctuaSpotlightController
import com.noctuasilens.core.design.designsystem.NoctuaAboutConfig
import com.noctuasilens.core.design.designsystem.NoctuaAboutScreen
import com.noctuasilens.core.design.designsystem.NoctuaFaqItem
import com.noctuasilens.core.design.designsystem.NoctuaSpotlightOverlay
import com.noctuasilens.core.design.designsystem.NoctuaSpotlightStep
import com.noctuasilens.core.design.designsystem.rememberNoctuaSpotlightController
import com.noctuasilens.core.security.AuthResult
import com.noctuasilens.core.security.BiometricLockHelper
import com.noctuasilens.core.security.NoctuaShortcutHelper
import com.noctuasilens.core.security.NoctuaShortcutSpec
import com.noctuasilens.core.security.SecureScreenEffect

class MainActivity : FragmentActivity() {

    private val viewModel: PulsoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShortcutIntent(intent)
        publishDynamicShortcuts(viewModel.uiState.value.settings.language)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            var showSplash by rememberSaveable { mutableStateOf(true) }
            val strings = remember(uiState.settings.language) {
                pulsoStrings(uiState.settings.language)
            }
            val isEnglish = uiState.settings.language == PulsoLanguage.EN
            val spotlightController = rememberNoctuaSpotlightController()

            SecureScreenEffect(enabled = uiState.settings.flagSecureEnabled)

            val spotlightSteps = remember(strings) {
                listOf(
                    NoctuaSpotlightStep(
                        targetId = "pulso_search",
                        title = strings.spotlightSearchTitle,
                        description = strings.spotlightSearchBody,
                    ),
                    NoctuaSpotlightStep(
                        targetId = "pulso_vault",
                        title = strings.spotlightVaultTitle,
                        description = strings.spotlightVaultBody,
                    ),
                    NoctuaSpotlightStep(
                        targetId = "pulso_timer",
                        title = strings.spotlightTimerTitle,
                        description = strings.spotlightTimerBody,
                    ),
                    NoctuaSpotlightStep(
                        targetId = "pulso_add",
                        title = strings.spotlightAddTitle,
                        description = strings.spotlightAddBody,
                    ),
                    NoctuaSpotlightStep(
                        targetId = "pulso_settings",
                        title = strings.spotlightSettingsTitle,
                        description = strings.spotlightSettingsBody,
                    ),
                )
            }

            val shouldStartSpotlight = !showSplash &&
                !uiState.isLocked &&
                uiState.settings.onboardingCompleted &&
                !uiState.isReplayingOnboarding &&
                !uiState.settings.spotlightTourCompleted &&
                uiState.activeScreen == PulsoScreen.HOME

            LaunchedEffect(shouldStartSpotlight) {
                if (shouldStartSpotlight && !spotlightController.isActive) {
                    spotlightController.start()
                }
            }

            NoctuaTheme(
                mode = uiState.settings.themeMode,
                personality = uiState.settings.personality,
            ) {
                when {
                    showSplash -> {
                        NoctuaBrandSplash(
                            brand = NoctuaAppBrand.PULSO,
                            onFinished = { showSplash = false },
                        )
                    }

                    !uiState.settings.onboardingCompleted || uiState.isReplayingOnboarding -> {
                        PulsoOnboardingScreen(
                            strings = strings,
                            onFinish = { viewModel.completeOnboarding() },
                        )
                    }

                    uiState.isLocked -> {
                        VaultLockScreen(
                            strings = strings,
                            hasPinConfigured = uiState.settings.hasPinConfigured,
                            biometricEnabled = uiState.settings.biometricLockEnabled,
                            onUnlockClick = {
                                BiometricLockHelper.authenticate(
                                    activity = this@MainActivity,
                                    title = strings.biometricPromptTitle,
                                    subtitle = strings.biometricPromptSubtitle,
                                ) { result ->
                                    if (result is AuthResult.Success) {
                                        viewModel.unlock()
                                    }
                                }
                            },
                            onPinSubmit = viewModel::unlockWithPin,
                        )
                    }

                    else -> {
                        BackHandler(enabled = uiState.activeScreen != PulsoScreen.HOME) {
                            when (uiState.activeScreen) {
                                PulsoScreen.ABOUT -> viewModel.navigateTo(PulsoScreen.SETTINGS)
                                PulsoScreen.SETTINGS -> viewModel.navigateTo(PulsoScreen.HOME)
                                PulsoScreen.HOME -> Unit
                            }
                        }

                        CompositionLocalProvider(
                            LocalNoctuaSpotlightController provides spotlightController
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (uiState.activeScreen) {
                                    PulsoScreen.HOME -> {
                                        PulsoHomeScreen(
                                            uiState = uiState,
                                            strings = strings,
                                            onSearchChange = viewModel::updateSearchQuery,
                                            onSelectTag = viewModel::selectTag,
                                            onSelectFavorites = viewModel::selectFavoritesOnly,
                                            onClearFilters = viewModel::clearFilters,
                                            onToggleReveal = viewModel::toggleReveal,
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onIncrementHotp = viewModel::incrementHotpCounter,
                                            onSaveEntry = viewModel::upsertEntry,
                                            onImportEntries = viewModel::importEntries,
                                            onDeleteEntry = viewModel::deleteEntry,
                                            onConsumeShortcutAction = viewModel::consumePendingShortcutAction,
                                            onOpenSettings = { viewModel.navigateTo(PulsoScreen.SETTINGS) },
                                            onLockNow = viewModel::lockNow,
                                        )
                                    }

                                    PulsoScreen.SETTINGS -> {
                                        PulsoSettingsScreen(
                                            settings = uiState.settings,
                                            entries = uiState.entries,
                                            entryCount = uiState.entries.size,
                                            strings = strings,
                                            onBack = { viewModel.navigateTo(PulsoScreen.HOME) },
                                            onLanguageChange = { lang ->
                                                viewModel.setLanguage(lang)
                                                publishDynamicShortcuts(lang)
                                            },
                                            onThemeModeChange = viewModel::setThemeMode,
                                            onPersonalityChange = viewModel::setPersonality,
                                            onBiometricToggle = viewModel::setBiometricLockEnabled,
                                            onAutoLockChange = viewModel::setAutoLockTimeoutMs,
                                            onClipboardClearChange = viewModel::setClipboardAutoClearSeconds,
                                            onHideCodesToggle = viewModel::setHideCodesByDefault,
                                            onFlagSecureToggle = viewModel::setFlagSecureEnabled,
                                            onTimeOffsetChange = viewModel::setTimeOffsetSeconds,
                                            onConfigurePins = viewModel::configurePins,
                                            onClearPins = viewModel::clearPins,
                                            onExportBackup = viewModel::exportEncryptedBackup,
                                            onImportBackup = viewModel::importEncryptedBackup,
                                            onImportAegisJson = viewModel::importAegisJson,
                                            onImportUniversal = viewModel::importUniversal,
                                            onReplayGuide = viewModel::replayGuideAndTour,
                                            onOpenAbout = { viewModel.navigateTo(PulsoScreen.ABOUT) },
                                        )
                                    }

                                    PulsoScreen.ABOUT -> {
                                        val aboutConfig = remember { buildPulsoAboutConfig() }
                                        NoctuaAboutScreen(
                                            config = aboutConfig,
                                            onBack = { viewModel.navigateTo(PulsoScreen.SETTINGS) },
                                            isEnglish = isEnglish,
                                            onReplayGuide = viewModel::replayGuideAndTour,
                                        )
                                    }
                                }

                                if (uiState.activeScreen == PulsoScreen.HOME) {
                                    NoctuaSpotlightOverlay(
                                        controller = spotlightController,
                                        steps = spotlightSteps,
                                        skipLabel = strings.spotlightSkip,
                                        backLabel = strings.spotlightBack,
                                        nextLabel = strings.spotlightNext,
                                        finishLabel = strings.spotlightFinish,
                                        onSkip = { viewModel.completeSpotlightTour() },
                                        onFinish = { viewModel.completeSpotlightTour() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        viewModel.onBackground()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel.onUserInteraction()
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val action = intent?.getStringExtra(EXTRA_SHORTCUT_ACTION) ?: return
        viewModel.setPendingShortcutAction(action)
        intent.removeExtra(EXTRA_SHORTCUT_ACTION)
    }

    private fun publishDynamicShortcuts(language: PulsoLanguage) {
        val strings = pulsoStrings(language)
        val scanIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_SHORTCUT_ACTION, SHORTCUT_SCAN_QR)
        }
        val manualIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_SHORTCUT_ACTION, SHORTCUT_ADD_MANUAL)
        }
        NoctuaShortcutHelper.publishDynamicShortcuts(
            context = this,
            shortcuts = listOf(
                NoctuaShortcutSpec(
                    id = SHORTCUT_SCAN_QR,
                    shortLabel = strings.shortcutScanQrShort,
                    longLabel = strings.scanQr,
                    iconRes = R.mipmap.ic_launcher,
                    intent = scanIntent,
                ),
                NoctuaShortcutSpec(
                    id = SHORTCUT_ADD_MANUAL,
                    shortLabel = strings.shortcutAddManualShort,
                    longLabel = strings.manualEntry,
                    iconRes = R.mipmap.ic_launcher,
                    intent = manualIntent,
                ),
            ),
        )
    }

    private fun buildPulsoAboutConfig(): NoctuaAboutConfig = NoctuaAboutConfig(
        brand = NoctuaAppBrand.PULSO,
        appName = "Pulso",
        versionName = "0.2.1-alpha",
        versionCode = 3,
        securityBadgeEs = "Nivel 1 · 100% Offline · AES-256-GCM · 0 red",
        securityBadgeEn = "Level 1 · 100% Offline · AES-256-GCM · 0 network",
        privacyPolicyUrl = "https://racostam4.github.io/Pulso/privacy.html",
        repositoryUrl = "https://github.com/RacostaM4/Pulso",
        internetPermissionDeclared = false,
        faqsEs = listOf(
            NoctuaFaqItem(
                question = "¿Pulso sincroniza mis códigos con la nube?",
                answer = "No. Pulso ni siquiera declara el permiso INTERNET en su manifiesto Android. Todas tus semillas 2FA viven cifradas localmente con AES-256-GCM y AndroidKeyStore.",
            ),
            NoctuaFaqItem(
                question = "¿Puedo migrar desde Aegis Authenticator?",
                answer = "Sí. En Ajustes → Importar Aegis (JSON plano) puedes cargar directamente un archivo exportado en JSON plano desde Aegis.",
            ),
            NoctuaFaqItem(
                question = "¿Qué pasa si cambio de teléfono?",
                answer = "Exporta un respaldo cifrado .noctua2fa desde Ajustes usando una frase de paso fuerte (mínimo 8 caracteres). Se cifra con Argon2id v2 (RFC 9106) + AES-256-GCM y mantiene compatibilidad de lectura con respaldos legacy v1 (PBKDF2-HMAC-SHA256, 310,000 iteraciones).",
            ),
            NoctuaFaqItem(
                question = "¿Para qué pide Pulso permiso de cámara?",
                answer = "Únicamente para escanear códigos QR otpauth:// de forma local mediante CameraX y ZXing. No se guardan imágenes ni se transmiten datos.",
            ),
        ),
        faqsEn = listOf(
            NoctuaFaqItem(
                question = "Does Pulso sync my codes to the cloud?",
                answer = "No. Pulso does not even declare the INTERNET permission in its AndroidManifest. Every 2FA seed stays encrypted locally using AES-256-GCM and AndroidKeyStore.",
            ),
            NoctuaFaqItem(
                question = "Can I migrate from Aegis Authenticator?",
                answer = "Yes. Go to Settings → Import Aegis (plain JSON) to load a plain JSON export directly from Aegis.",
            ),
            NoctuaFaqItem(
                question = "What happens if I switch phones?",
                answer = "Export an encrypted .noctua2fa backup from Settings with a strong passphrase (8+ characters). It is protected with Argon2id v2 (RFC 9106) + AES-256-GCM, with read compatibility for legacy v1 backups (PBKDF2-HMAC-SHA256, 310,000 iterations).",
            ),
            NoctuaFaqItem(
                question = "Why does Pulso request camera permission?",
                answer = "Strictly to scan otpauth:// QR codes offline using CameraX and ZXing. No images are saved or transmitted.",
            ),
        ),
    )

    companion object {
        const val EXTRA_SHORTCUT_ACTION = "com.noctuasilens.autenticador.SHORTCUT_ACTION"
        const val SHORTCUT_SCAN_QR = "scan_qr"
        const val SHORTCUT_ADD_MANUAL = "add_manual"
    }
}

package com.noctuasilens.autenticador.ui.settings

import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.noctuasilens.autenticador.data.export.RecoverySheetPdfGenerator
import com.noctuasilens.autenticador.domain.BoundedStreamReader
import com.noctuasilens.autenticador.domain.TwoFaImportResult
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.PulsoLanguage
import com.noctuasilens.autenticador.domain.model.PulsoSettings
import com.noctuasilens.autenticador.ui.PulsoStrings
import com.noctuasilens.core.crypto.AndroidKeyStoreProvider
import com.noctuasilens.core.crypto.HardwareSecurityTier
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaGroupedSurface
import com.noctuasilens.core.design.designsystem.NoctuaHalftoneBackground
import com.noctuasilens.core.design.designsystem.NoctuaHardwareSecurityBadge
import com.noctuasilens.core.design.designsystem.NoctuaListRow
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import com.noctuasilens.core.design.designsystem.NoctuaPersonalitySelector
import com.noctuasilens.core.design.designsystem.NoctuaSectionHeader
import com.noctuasilens.core.design.designsystem.NoctuaSecurityBadgeLevel
import com.noctuasilens.core.design.designsystem.NoctuaSegmentedFilter
import com.noctuasilens.core.design.designsystem.NoctuaSurfaceDivider
import com.noctuasilens.core.security.BiometricCapability
import com.noctuasilens.core.security.BiometricLockHelper
import kotlin.math.roundToInt

private enum class BackupDialogMode {
    EXPORT,
    IMPORT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulsoSettingsScreen(
    settings: PulsoSettings,
    entries: List<OtpEntry> = emptyList(),
    entryCount: Int,
    strings: PulsoStrings,
    onBack: () -> Unit,
    onLanguageChange: (PulsoLanguage) -> Unit,
    onThemeModeChange: (NoctuaThemeMode) -> Unit,
    onPersonalityChange: (NoctuaPersonality) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onAutoLockChange: (Long) -> Unit,
    onClipboardClearChange: (Int) -> Unit,
    onHideCodesToggle: (Boolean) -> Unit,
    onFlagSecureToggle: (Boolean) -> Unit,
    onTimeOffsetChange: (Int) -> Unit = {},
    onConfigurePins: (CharArray, CharArray?) -> Boolean = { _, _ -> false },
    onClearPins: () -> Unit = {},
    onExportBackup: (CharArray) -> ByteArray,
    onImportBackup: (ByteArray, CharArray) -> Int,
    onImportAegisJson: (String) -> Int,
    onImportUniversal: (String) -> TwoFaImportResult = { error("Not wired") },
    onReplayGuide: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = NoctuaThemeTokens.colors
    val biometricReady = remember {
        BiometricLockHelper.checkCapability(context) == BiometricCapability.AVAILABLE
    }
    val hardwareBadgeLevel = remember {
        when (AndroidKeyStoreProvider.detectDeviceHardwareTier(context)) {
            HardwareSecurityTier.STRONGBOX -> NoctuaSecurityBadgeLevel.STRONGBOX
            HardwareSecurityTier.TEE_HARDWARE -> NoctuaSecurityBadgeLevel.TEE_HARDWARE
            HardwareSecurityTier.SOFTWARE -> NoctuaSecurityBadgeLevel.SOFTWARE
            HardwareSecurityTier.UNKNOWN -> NoctuaSecurityBadgeLevel.UNKNOWN
        }
    }

    var pendingBackupMode by remember { mutableStateOf<BackupDialogMode?>(null) }
    var pendingExportPassphrase by remember { mutableStateOf<CharArray?>(null) }
    var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showPinDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val passphrase = pendingExportPassphrase
        pendingExportPassphrase = null
        if (uri == null || passphrase == null) {
            passphrase?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        runCatching {
            val bytes = onExportBackup(passphrase)
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Cannot open output stream")
        }.onSuccess {
            Toast.makeText(context, strings.backupExportSuccess(entryCount), Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, strings.backupError, Toast.LENGTH_LONG).show()
        }.also {
            passphrase.fill('\u0000')
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BoundedStreamReader.readBytesWithLimit(it, BoundedStreamReader.MAX_IMPORT_BYTES)
            }
        }.getOrNull()
        if (bytes != null && bytes.isNotEmpty()) {
            pendingImportBytes = bytes
            pendingBackupMode = BackupDialogMode.IMPORT
        } else {
            Toast.makeText(context, strings.backupError, Toast.LENGTH_LONG).show()
        }
    }

    val importAegisLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                BoundedStreamReader.readBytesWithLimit(it, BoundedStreamReader.MAX_IMPORT_BYTES)
            } ?: error("Cannot read file")
            val raw = try {
                String(bytes, Charsets.UTF_8)
            } finally {
                bytes.fill(0)
            }
            onImportAegisJson(raw)
        }.onSuccess { count ->
            Toast.makeText(context, strings.aegisImportSuccess(count), Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, strings.aegisImportError, Toast.LENGTH_LONG).show()
        }
    }

    val importUniversalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                BoundedStreamReader.readBytesWithLimit(it, BoundedStreamReader.MAX_IMPORT_BYTES)
            } ?: error("Cannot read file")
            val raw = try {
                String(bytes, Charsets.UTF_8)
            } finally {
                bytes.fill(0)
            }
            onImportUniversal(raw)
        }.onSuccess { result ->
            Toast.makeText(
                context,
                strings.importUniversalSuccess(result.entries.size, result.format.name),
                Toast.LENGTH_SHORT,
            ).show()
        }.onFailure {
            Toast.makeText(context, strings.importUniversalError, Toast.LENGTH_LONG).show()
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val isEnglish = settings.language == PulsoLanguage.EN
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                RecoverySheetPdfGenerator.writeRecoveryPdf(
                    entries = entries,
                    outputStream = out,
                    isEnglish = isEnglish,
                )
            } ?: error("Cannot open output stream")
        }.onSuccess {
            Toast.makeText(context, strings.exportPdfSuccess(entries.size), Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, strings.exportPdfError, Toast.LENGTH_LONG).show()
        }
    }

    val lockTimeoutOptions = listOf(0L, 60_000L, 300_000L)
    val lockTimeoutLabels = listOf(
        strings.lockTimeoutImmediate,
        strings.minutesSuffix(1),
        strings.minutesSuffix(5),
    )
    val lockTimeoutIdx = lockTimeoutOptions.indexOf(settings.autoLockTimeoutMs).takeIf { it >= 0 } ?: 1

    val clipboardOptions = listOf(30, 45, 60)
    val clipboardLabels = clipboardOptions.map { strings.secondsSuffix(it) }
    val clipboardIdx = clipboardOptions.indexOf(settings.clipboardAutoClearSeconds).takeIf { it >= 0 } ?: 0

    val themeModes = listOf(
        NoctuaThemeMode.DARK,
        NoctuaThemeMode.LIGHT,
        NoctuaThemeMode.AMOLED,
        NoctuaThemeMode.EMERALD,
    )
    val isEnglish = settings.language == PulsoLanguage.EN
    val themeLabels = listOf(
        if (isEnglish) "Dark" else "Oscuro",
        if (isEnglish) "Light" else "Claro",
        "AMOLED",
        if (isEnglish) "Emerald" else "Esmeralda",
    )
    val themeIdx = themeModes.indexOf(settings.themeMode).takeIf { it >= 0 } ?: 0

    NoctuaHalftoneBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.close,
                                    tint = colors.textPrimary,
                                )
                            }
                        },
                        title = {
                            Text(
                                text = strings.settingsTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        ),
                    )
                    HorizontalDivider(
                        color = colors.subtleDivider,
                        thickness = NoctuaThemeTokens.surfaceStyle.dividerThickness,
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Appearance & Language
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoctuaSectionHeader(title = strings.settingsSectionAppearance)
                    NoctuaGroupedSurface {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.languageLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                            }
                            NoctuaSegmentedFilter(
                                options = listOf("Español", "English"),
                                selectedIndex = if (settings.language == PulsoLanguage.EN) 1 else 0,
                                onOptionSelected = { idx ->
                                    onLanguageChange(if (idx == 1) PulsoLanguage.EN else PulsoLanguage.ES)
                                },
                            )
                        }
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = strings.themeLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            NoctuaSegmentedFilter(
                                options = themeLabels,
                                selectedIndex = themeIdx,
                                onOptionSelected = { idx -> onThemeModeChange(themeModes[idx]) },
                            )
                        }
                    }

                    NoctuaPersonalitySelector(
                        selectedPersonality = settings.personality,
                        onSelectPersonality = onPersonalityChange,
                        classicTitle = strings.personalityClassicTitle,
                        classicSubtitle = strings.personalityClassicSubtitle,
                        mangaTitle = strings.personalityMangaTitle,
                        mangaSubtitle = strings.personalityMangaSubtitle,
                        tacticalTitle = strings.personalityTacticalTitle,
                        tacticalSubtitle = strings.personalityTacticalSubtitle,
                    )
                }

                // Security
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoctuaSectionHeader(title = strings.settingsSectionSecurity)
                    NoctuaGroupedSurface {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = strings.hardwareSecurityLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                            }
                            NoctuaHardwareSecurityBadge(
                                level = hardwareBadgeLevel,
                                isEnglish = isEnglish,
                            )
                        }
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        NoctuaListRow(
                            title = strings.biometricLockLabel,
                            subtitle = if (biometricReady) strings.biometricLockSubtitle else strings.biometricUnavailable,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            showChevron = false,
                            trailingControl = {
                                Switch(
                                    checked = settings.biometricLockEnabled,
                                    enabled = biometricReady || settings.biometricLockEnabled,
                                    onCheckedChange = onBiometricToggle,
                                )
                            },
                        )
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        NoctuaListRow(
                            title = strings.pinLockLabel,
                            subtitle = if (settings.hasPinConfigured) {
                                strings.pinLockSubtitleConfigured
                            } else {
                                strings.pinLockSubtitleNotConfigured
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Pin,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { showPinDialog = true },
                        )
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = strings.autoLockLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            NoctuaSegmentedFilter(
                                options = lockTimeoutLabels,
                                selectedIndex = lockTimeoutIdx,
                                onOptionSelected = { idx -> onAutoLockChange(lockTimeoutOptions[idx]) },
                            )
                        }
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.clipboardClearLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                            }
                            NoctuaSegmentedFilter(
                                options = clipboardLabels,
                                selectedIndex = clipboardIdx,
                                onOptionSelected = { idx -> onClipboardClearChange(clipboardOptions[idx]) },
                            )
                        }
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        NoctuaListRow(
                            title = strings.hideCodesLabel,
                            subtitle = strings.hideCodesSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            showChevron = false,
                            trailingControl = {
                                Switch(
                                    checked = settings.hideCodesByDefault,
                                    onCheckedChange = onHideCodesToggle,
                                )
                            },
                        )
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        NoctuaListRow(
                            title = strings.flagSecureLabel,
                            subtitle = strings.flagSecureSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.ScreenshotMonitor,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            showChevron = false,
                            trailingControl = {
                                Switch(
                                    checked = settings.flagSecureEnabled,
                                    onCheckedChange = onFlagSecureToggle,
                                )
                            },
                        )
                        NoctuaSurfaceDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = strings.clockOffsetLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                    )
                                }
                                if (settings.timeOffsetSeconds != 0) {
                                    TextButton(onClick = { onTimeOffsetChange(0) }) {
                                        Text(strings.clockOffsetReset, color = colors.primary)
                                    }
                                }
                            }
                            Text(
                                text = strings.clockOffsetSubtitle(settings.timeOffsetSeconds),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onTimeOffsetChange((settings.timeOffsetSeconds - 1).coerceIn(-120, 120)) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "-1s", tint = colors.textSecondary)
                                }
                                Slider(
                                    value = settings.timeOffsetSeconds.toFloat(),
                                    onValueChange = { onTimeOffsetChange(it.roundToInt().coerceIn(-120, 120)) },
                                    valueRange = -120f..120f,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onTimeOffsetChange((settings.timeOffsetSeconds + 1).coerceIn(-120, 120)) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "+1s", tint = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // Backups & Import
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoctuaSectionHeader(title = strings.settingsSectionVault)
                    NoctuaGroupedSurface {
                        NoctuaListRow(
                            title = strings.exportBackupLabel,
                            subtitle = strings.exportBackupSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Backup,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { pendingBackupMode = BackupDialogMode.EXPORT },
                        )
                        NoctuaSurfaceDivider(startIndent = 50.dp)
                        NoctuaListRow(
                            title = strings.exportPdfLabel,
                            subtitle = strings.exportPdfSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { exportPdfLauncher.launch("pulso-recovery-sheet.pdf") },
                        )
                        NoctuaSurfaceDivider(startIndent = 50.dp)
                        NoctuaListRow(
                            title = strings.importBackupLabel,
                            subtitle = strings.importBackupSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { importBackupLauncher.launch(arrayOf("*/*")) },
                        )
                        NoctuaSurfaceDivider(startIndent = 50.dp)
                        NoctuaListRow(
                            title = strings.importUniversalLabel,
                            subtitle = strings.importUniversalSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { importUniversalLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        )
                        NoctuaSurfaceDivider(startIndent = 50.dp)
                        NoctuaListRow(
                            title = strings.importAegisLabel,
                            subtitle = strings.importAegisSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = { importAegisLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        )
                    }
                }

                // Info
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoctuaSectionHeader(title = strings.settingsSectionInfo)
                    NoctuaGroupedSurface {
                        NoctuaListRow(
                            title = strings.replayGuideLabel,
                            subtitle = strings.replayGuideSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircleOutline,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = onReplayGuide,
                        )
                        NoctuaSurfaceDivider(startIndent = 50.dp)
                        NoctuaListRow(
                            title = strings.aboutLabel,
                            subtitle = strings.aboutSubtitle,
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            hapticOnClick = true,
                            onClick = onOpenAbout,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    pendingBackupMode?.let { mode ->
        BackupPassphraseDialog(
            mode = mode,
            strings = strings,
            flagSecureEnabled = settings.flagSecureEnabled,
            onDismiss = {
                pendingBackupMode = null
                pendingImportBytes = null
            },
            onConfirm = { passphrase ->
                pendingBackupMode = null
                if (mode == BackupDialogMode.EXPORT) {
                    pendingExportPassphrase = passphrase
                    exportBackupLauncher.launch("pulso-backup.noctua2fa")
                } else {
                    val bytes = pendingImportBytes
                    pendingImportBytes = null
                    if (bytes != null) {
                        runCatching {
                            onImportBackup(bytes, passphrase)
                        }.onSuccess { count ->
                            Toast.makeText(context, strings.backupImportSuccess(count), Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, strings.backupError, Toast.LENGTH_LONG).show()
                        }.also {
                            passphrase.fill('\u0000')
                        }
                    } else {
                        passphrase.fill('\u0000')
                    }
                }
            },
        )
    }

    if (showPinDialog) {
        PinConfigDialog(
            hasPinConfigured = settings.hasPinConfigured,
            strings = strings,
            flagSecureEnabled = settings.flagSecureEnabled,
            onDismiss = { showPinDialog = false },
            onSave = { primary, duress ->
                val ok = onConfigurePins(primary, duress)
                primary.fill('\u0000')
                duress?.fill('\u0000')
                showPinDialog = false
                if (ok) {
                    Toast.makeText(context, strings.pinSavedToast, Toast.LENGTH_SHORT).show()
                }
            },
            onRemove = {
                onClearPins()
                showPinDialog = false
                Toast.makeText(context, strings.pinRemovedToast, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun PinConfigDialog(
    hasPinConfigured: Boolean,
    strings: PulsoStrings,
    flagSecureEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (CharArray, CharArray?) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes

    var primaryPin by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }

    val primaryDigits = primaryPin.filter { it.isDigit() }
    val duressDigits = duressPin.filter { it.isDigit() }

    val primaryTooShort = primaryDigits.isNotEmpty() && primaryDigits.length < 4
    val duressTooShort = duressDigits.isNotEmpty() && duressDigits.length < 4
    val samePin = duressDigits.isNotEmpty() && primaryDigits == duressDigits
    val canSave = primaryDigits.length >= 4 && !duressTooShort && !samePin

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                if (flagSecureEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        NoctuaPanel(
            elevated = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.pinDialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = strings.pinDialogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                OutlinedTextField(
                    value = primaryDigits,
                    onValueChange = { if (it.length <= 8) primaryPin = it.filter(Char::isDigit) },
                    label = { Text(strings.pinPrimaryLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = primaryTooShort,
                    supportingText = if (primaryTooShort) {
                        { Text(strings.pinMinLengthError, color = colors.danger) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = duressDigits,
                    onValueChange = { if (it.length <= 8) duressPin = it.filter(Char::isDigit) },
                    label = { Text(strings.pinDuressLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = duressTooShort || samePin,
                    supportingText = when {
                        samePin -> ({ Text(strings.pinSameError, color = colors.danger) })
                        duressTooShort -> ({ Text(strings.pinMinLengthError, color = colors.danger) })
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasPinConfigured) {
                        TextButton(onClick = onRemove) {
                            Text(strings.pinRemoveButton, color = colors.danger)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(strings.cancel, color = colors.textMuted)
                        }
                        Button(
                            enabled = canSave,
                            onClick = {
                                val dChars = if (duressDigits.isNotEmpty()) duressDigits.toCharArray() else null
                                onSave(primaryDigits.toCharArray(), dChars)
                            },
                            shape = shapes.control,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                        ) {
                            Text(strings.save, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupPassphraseDialog(
    mode: BackupDialogMode,
    strings: PulsoStrings,
    flagSecureEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes

    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    val isExport = mode == BackupDialogMode.EXPORT
    val tooShort = passphrase.length < 8
    val mismatch = isExport && passphrase != confirm
    val canProceed = !tooShort && !mismatch

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                if (flagSecureEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        NoctuaPanel(
            elevated = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isExport) strings.backupPassphraseTitleExport else strings.backupPassphraseTitleImport,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = strings.backupPassphraseHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(strings.backupPassphrasePlaceholder) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = passphrase.isNotEmpty() && tooShort,
                    supportingText = if (passphrase.isNotEmpty() && tooShort) {
                        { Text(strings.backupPassphraseTooShort, color = colors.danger) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isExport) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = { Text(strings.backupPassphraseConfirmPlaceholder) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = confirm.isNotEmpty() && mismatch,
                        supportingText = if (confirm.isNotEmpty() && mismatch) {
                            { Text(strings.backupPassphraseMismatch, color = colors.danger) }
                        } else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.cancel, color = colors.textMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = canProceed,
                        onClick = { onConfirm(passphrase.toCharArray()) },
                        shape = shapes.control,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                    ) {
                        Text(strings.save, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

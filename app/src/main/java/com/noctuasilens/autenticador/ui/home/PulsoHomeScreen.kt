package com.noctuasilens.autenticador.ui.home

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noctuasilens.autenticador.domain.IssuerBrandCatalog
import com.noctuasilens.autenticador.domain.OtpGenerator
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.ui.PulsoStrings
import com.noctuasilens.autenticador.ui.editor.AddOtpEntryDialog
import com.noctuasilens.autenticador.ui.scanner.QrScannerDialog
import com.noctuasilens.autenticador.ui.viewmodel.PulsoUiState
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.branding.NoctuaAppBrand
import com.noctuasilens.core.design.branding.NoctuaBrandIconAnimation
import com.noctuasilens.core.design.designsystem.NoctuaEmptyState
import com.noctuasilens.core.design.designsystem.NoctuaHalftoneBackground
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.noctuaPressScale
import com.noctuasilens.core.design.designsystem.noctuaSpotlightTarget
import com.noctuasilens.core.design.designsystem.rememberNoctuaHaptics
import com.noctuasilens.core.security.SensitiveClipboardHelper
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulsoHomeScreen(
    uiState: PulsoUiState,
    strings: PulsoStrings,
    onSearchChange: (String) -> Unit,
    onSelectTag: (String?) -> Unit,
    onSelectFavorites: () -> Unit,
    onClearFilters: () -> Unit,
    onToggleReveal: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onIncrementHotp: (String) -> Unit,
    onSaveEntry: (OtpEntry) -> Unit,
    onImportEntries: (List<OtpEntry>) -> Int = { list -> list.forEach(onSaveEntry); list.size },
    onDeleteEntry: (String) -> Unit,
    onConsumeShortcutAction: () -> String? = { null },
    onOpenSettings: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = NoctuaThemeTokens.colors
    val typography = NoctuaThemeTokens.typography
    val haptics = rememberNoctuaHaptics()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(250L)
        }
    }

    var showAddMenu by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<OtpEntry?>(null) }
    var showAddManualDialog by remember { mutableStateOf(false) }
    var entryPendingDelete by remember { mutableStateOf<OtpEntry?>(null) }

    LaunchedEffect(uiState.pendingShortcutAction) {
        when (onConsumeShortcutAction()) {
            "scan_qr" -> showScannerDialog = true
            "add_manual" -> {
                editingEntry = null
                showAddManualDialog = true
            }
            else -> Unit
        }
    }

    val effectiveNowMs = nowMs + uiState.settings.timeOffsetSeconds * 1000L

    val availableTags = remember(uiState.entries) {
        uiState.entries
            .map { it.tag.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    val filteredEntries = remember(
        uiState.entries,
        uiState.searchQuery,
        uiState.selectedTag,
        uiState.favoritesOnly,
    ) {
        val query = uiState.searchQuery.trim().lowercase()
        uiState.entries.filter { entry ->
            val matchesQuery = query.isEmpty() ||
                entry.issuer.lowercase().contains(query) ||
                entry.accountName.lowercase().contains(query) ||
                entry.tag.lowercase().contains(query)
            val matchesTag = uiState.selectedTag == null ||
                entry.tag.equals(uiState.selectedTag, ignoreCase = true)
            val matchesFav = !uiState.favoritesOnly || entry.isFavorite
            matchesQuery && matchesTag && matchesFav
        }.sortedWith(
            compareByDescending<OtpEntry> { it.isFavorite }
                .thenBy { it.issuer.ifBlank { it.accountName }.lowercase() }
        )
    }

    val autoClearMs = uiState.settings.clipboardAutoClearSeconds * 1000L

    NoctuaHalftoneBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                NoctuaBrandIconAnimation(
                                    brand = NoctuaAppBrand.PULSO,
                                    progress = 1f,
                                    modifier = Modifier.size(30.dp),
                                )
                                Column {
                                    Text(
                                        text = strings.appName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = strings.offlineSubtitle,
                                        style = typography.tabularMeta,
                                        color = colors.textMuted,
                                    )
                                }
                            }
                        },
                        actions = {
                            if (uiState.settings.biometricLockEnabled || uiState.settings.hasPinConfigured) {
                                IconButton(onClick = {
                                    haptics.subtlePress()
                                    onLockNow()
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = strings.lockTitle,
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptics.subtlePress()
                                    onOpenSettings()
                                },
                                modifier = Modifier.noctuaSpotlightTarget("pulso_settings"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = strings.settingsTitle,
                                    tint = colors.textPrimary,
                                )
                            }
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
            floatingActionButton = {
                Box(modifier = Modifier.noctuaSpotlightTarget("pulso_add")) {
                    FloatingActionButton(
                        onClick = {
                            haptics.subtlePress()
                            showAddMenu = true
                        },
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        modifier = Modifier.noctuaPressScale(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = strings.addEntry,
                        )
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.scanQr) },
                            leadingIcon = {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                            },
                            onClick = {
                                showAddMenu = false
                                showScannerDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(strings.manualEntry) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Key, contentDescription = null)
                            },
                            onClick = {
                                showAddMenu = false
                                editingEntry = null
                                showAddManualDialog = true
                            },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Search bar
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = strings.searchPlaceholder,
                            color = colors.textMuted,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textMuted,
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.clearFilters,
                                    tint = colors.textMuted,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = NoctuaThemeTokens.shapes.control,
                    modifier = Modifier
                        .fillMaxWidth()
                        .noctuaSpotlightTarget("pulso_search"),
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Tag filter strip + global 30s pulse timer chip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = !uiState.favoritesOnly && uiState.selectedTag == null,
                        onClick = { onSelectTag(null) },
                        label = { Text(strings.allTags) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primarySubtle,
                            selectedLabelColor = colors.primary,
                        ),
                    )
                    FilterChip(
                        selected = uiState.favoritesOnly,
                        onClick = onSelectFavorites,
                        label = { Text(strings.favoritesTag) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primarySubtle,
                            selectedLabelColor = colors.primary,
                        ),
                    )
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = uiState.selectedTag.equals(tag, ignoreCase = true),
                            onClick = {
                                onSelectTag(if (uiState.selectedTag.equals(tag, ignoreCase = true)) null else tag)
                            },
                            label = { Text(tag) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primarySubtle,
                                selectedLabelColor = colors.primary,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    // Global 30s TOTP ring spotlight anchor
                    Box(modifier = Modifier.noctuaSpotlightTarget("pulso_timer")) {
                        TotpCountdownRing(
                            progress = OtpGenerator.progressFraction(30, effectiveNowMs),
                            remainingSeconds = OtpGenerator.remainingSeconds(30, effectiveNowMs),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Vault content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .noctuaSpotlightTarget("pulso_vault"),
                ) {
                    when {
                        uiState.entries.isEmpty() -> {
                            NoctuaEmptyState(
                                title = strings.emptyTitle,
                                subtitle = strings.emptySubtitle,
                                icon = Icons.Rounded.Shield,
                                actionLabel = strings.emptyAction,
                                onActionClick = {
                                    editingEntry = null
                                    showAddManualDialog = true
                                },
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        filteredEntries.isEmpty() -> {
                            NoctuaEmptyState(
                                title = strings.noResultsTitle,
                                subtitle = strings.noResultsSubtitle,
                                icon = Icons.Rounded.Search,
                                actionLabel = strings.clearFilters,
                                onActionClick = onClearFilters,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 88.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(
                                    items = filteredEntries,
                                    key = { _, entry -> entry.id },
                                ) { _, entry ->
                                    val isRevealed = !uiState.settings.hideCodesByDefault ||
                                        entry.id in uiState.revealedEntryIds
                                    val rawCode = remember(entry.secretBase32, entry.type, entry.counter, entry.digits, entry.algorithm, entry.periodSeconds, Math.floorDiv(effectiveNowMs, 1000L) / entry.periodSeconds.coerceAtLeast(1)) {
                                        runCatching { OtpGenerator.generateCode(entry, effectiveNowMs) }
                                            .getOrDefault("------")
                                    }
                                    OtpEntryCard(
                                        entry = entry,
                                        rawCode = rawCode,
                                        isRevealed = isRevealed,
                                        nowMs = effectiveNowMs,
                                        strings = strings,
                                        onToggleReveal = {
                                            haptics.subtlePress()
                                            onToggleReveal(entry.id)
                                        },
                                        onCopy = {
                                            SensitiveClipboardHelper.copySensitive(
                                                context = context,
                                                label = entry.issuer.ifBlank { "Pulso 2FA" },
                                                secret = rawCode,
                                                autoClearMs = autoClearMs,
                                            )
                                            haptics.securityConfirm()
                                            Toast.makeText(
                                                context,
                                                strings.copiedAutoClearHint(uiState.settings.clipboardAutoClearSeconds),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                        onToggleFavorite = {
                                            haptics.subtlePress()
                                            onToggleFavorite(entry.id)
                                        },
                                        onIncrementHotp = {
                                            haptics.subtlePress()
                                            onIncrementHotp(entry.id)
                                        },
                                        onEdit = {
                                            editingEntry = entry
                                            showAddManualDialog = true
                                        },
                                        onDelete = {
                                            entryPendingDelete = entry
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScannerDialog) {
        QrScannerDialog(
            strings = strings,
            flagSecureEnabled = uiState.settings.flagSecureEnabled,
            onDismiss = { showScannerDialog = false },
            onEntryScanned = { scanned ->
                showScannerDialog = false
                onSaveEntry(scanned)
            },
            onEntriesMigrated = { migrated ->
                showScannerDialog = false
                val added = onImportEntries(migrated)
                Toast.makeText(
                    context,
                    strings.migrationImportSuccess(added),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }

    if (showAddManualDialog) {
        AddOtpEntryDialog(
            strings = strings,
            flagSecureEnabled = uiState.settings.flagSecureEnabled,
            initialEntry = editingEntry,
            onDismiss = {
                showAddManualDialog = false
                editingEntry = null
            },
            onSave = { entry ->
                showAddManualDialog = false
                editingEntry = null
                onSaveEntry(entry)
            },
        )
    }

    entryPendingDelete?.let { target ->
        val display = target.issuer.ifBlank { target.accountName }
        AlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            title = { Text(strings.deleteTitle) },
            text = { Text(strings.deleteConfirmMessage(display)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.securityConfirm()
                        onDeleteEntry(target.id)
                        entryPendingDelete = null
                    }
                ) {
                    Text(strings.delete, color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingDelete = null }) {
                    Text(strings.cancel, color = colors.textMuted)
                }
            },
        )
    }
}

@Composable
private fun OtpEntryCard(
    entry: OtpEntry,
    rawCode: String,
    isRevealed: Boolean,
    nowMs: Long,
    strings: PulsoStrings,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onToggleFavorite: () -> Unit,
    onIncrementHotp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = NoctuaThemeTokens.colors
    val typography = NoctuaThemeTokens.typography
    val displayCode = if (isRevealed) {
        OtpGenerator.formatCode(rawCode)
    } else {
        OtpGenerator.maskedCode(entry.digits)
    }

    val remaining = if (entry.type == OtpType.TOTP) {
        OtpGenerator.remainingSeconds(entry.periodSeconds, nowMs)
    } else {
        0
    }
    val progress = if (entry.type == OtpType.TOTP) {
        OtpGenerator.progressFraction(entry.periodSeconds, nowMs)
    } else {
        1f
    }

    NoctuaPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleReveal() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val brand = remember(entry.issuer, entry.accountName) {
                    IssuerBrandCatalog.resolve(entry.issuer, entry.accountName)
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(brand.backgroundColorArgb)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = brand.monogram,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(brand.foregroundColorArgb),
                            maxLines = 1,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = entry.issuer.ifBlank { entry.accountName },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.tag.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(NoctuaThemeTokens.shapes.micro)
                                        .background(colors.primarySubtle)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = entry.tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (entry.issuer.isNotBlank() && entry.accountName.isNotBlank()) {
                            Text(
                                text = entry.accountName,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (entry.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = strings.favorite,
                            tint = if (entry.isFavorite) colors.warning else colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = strings.edit,
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = strings.delete,
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayCode,
                    style = typography.metricValue.copy(fontWeight = FontWeight.Bold),
                    color = if (isRevealed) {
                        if (entry.type == OtpType.TOTP && remaining <= 5) colors.danger else colors.primary
                    } else {
                        colors.textSecondary
                    },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (entry.type == OtpType.TOTP) {
                        TotpCountdownRing(progress = progress, remainingSeconds = remaining)
                    } else {
                        Text(
                            text = strings.counterLabel(entry.counter),
                            style = typography.tabularMeta,
                            color = colors.textMuted,
                        )
                        IconButton(onClick = onIncrementHotp, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = strings.incrementCounter,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    IconButton(onClick = onToggleReveal, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isRevealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = strings.tapToReveal,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = strings.tapToCopy,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotpCountdownRing(
    progress: Float,
    remainingSeconds: Int,
    modifier: Modifier = Modifier,
) {
    val colors = NoctuaThemeTokens.colors
    val ringColor = if (remainingSeconds <= 5) colors.danger else colors.primary
    Box(
        modifier = modifier.size(30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = colors.border.copy(alpha = 0.45f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            text = remainingSeconds.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = ringColor,
        )
    }
}

package com.noctuasilens.autenticador.ui.editor

import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.noctuasilens.autenticador.domain.OtpGenerator
import com.noctuasilens.autenticador.domain.model.OtpAlgorithm
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import com.noctuasilens.autenticador.ui.PulsoStrings
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.NoctuaSegmentedFilter
import com.noctuasilens.core.design.designsystem.rememberNoctuaHaptics
import java.util.UUID

@Composable
fun AddOtpEntryDialog(
    strings: PulsoStrings,
    flagSecureEnabled: Boolean,
    initialEntry: OtpEntry? = null,
    onDismiss: () -> Unit,
    onSave: (OtpEntry) -> Unit,
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes
    val haptics = rememberNoctuaHaptics()

    var issuer by remember(initialEntry) { mutableStateOf(initialEntry?.issuer.orEmpty()) }
    var accountName by remember(initialEntry) { mutableStateOf(initialEntry?.accountName.orEmpty()) }
    var secret by remember(initialEntry) { mutableStateOf(initialEntry?.secretBase32.orEmpty()) }
    var tag by remember(initialEntry) { mutableStateOf(initialEntry?.tag.orEmpty()) }
    var typeIndex by remember(initialEntry) {
        mutableIntStateOf(if (initialEntry?.type == OtpType.HOTP) 1 else 0)
    }
    var algoIndex by remember(initialEntry) {
        mutableIntStateOf(
            when (initialEntry?.algorithm) {
                OtpAlgorithm.SHA256 -> 1
                OtpAlgorithm.SHA512 -> 2
                else -> 0
            }
        )
    }
    var digitsIndex by remember(initialEntry) {
        mutableIntStateOf(if (initialEntry?.digits == 8) 1 else 0)
    }
    var periodIndex by remember(initialEntry) {
        mutableIntStateOf(
            when (initialEntry?.periodSeconds) {
                60 -> 1
                else -> 0
            }
        )
    }

    val isSecretValid = remember(secret) {
        secret.isNotBlank() && OtpGenerator.isValidBase32(secret)
    }
    val canSave = isSecretValid && (issuer.isNotBlank() || accountName.isNotBlank())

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
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (initialEntry == null) strings.addDialogTitle else strings.editDialogTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )

                OutlinedTextField(
                    value = issuer,
                    onValueChange = { issuer = it },
                    label = { Text(strings.issuerLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text(strings.accountLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text(strings.secretLabel) },
                    singleLine = true,
                    isError = secret.isNotBlank() && !isSecretValid,
                    supportingText = {
                        if (secret.isNotBlank()) {
                            Text(
                                text = if (isSecretValid) strings.secretValid else strings.secretInvalid,
                                color = if (isSecretValid) colors.success else colors.danger,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text(strings.tagLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = strings.typeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
                NoctuaSegmentedFilter(
                    options = listOf("TOTP", "HOTP"),
                    selectedIndex = typeIndex,
                    onOptionSelected = { typeIndex = it },
                )

                Text(
                    text = strings.algorithmLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
                NoctuaSegmentedFilter(
                    options = listOf("SHA-1", "SHA-256", "SHA-512"),
                    selectedIndex = algoIndex,
                    onOptionSelected = { algoIndex = it },
                )

                Text(
                    text = strings.digitsLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
                NoctuaSegmentedFilter(
                    options = listOf("6", "8"),
                    selectedIndex = digitsIndex,
                    onOptionSelected = { digitsIndex = it },
                )

                if (typeIndex == 0) {
                    Text(
                        text = strings.periodLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    NoctuaSegmentedFilter(
                        options = listOf("30s", "60s"),
                        selectedIndex = periodIndex,
                        onOptionSelected = { periodIndex = it },
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.cancel, color = colors.textMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = canSave,
                        onClick = {
                            haptics.securityConfirm()
                            val entry = OtpEntry(
                                id = initialEntry?.id ?: UUID.randomUUID().toString(),
                                issuer = issuer.trim(),
                                accountName = accountName.trim(),
                                secretBase32 = OtpGenerator.normalizeBase32(secret),
                                type = if (typeIndex == 1) OtpType.HOTP else OtpType.TOTP,
                                algorithm = when (algoIndex) {
                                    1 -> OtpAlgorithm.SHA256
                                    2 -> OtpAlgorithm.SHA512
                                    else -> OtpAlgorithm.SHA1
                                },
                                digits = if (digitsIndex == 1) 8 else 6,
                                periodSeconds = if (periodIndex == 1) 60 else 30,
                                counter = initialEntry?.counter ?: 0L,
                                tag = tag.trim(),
                                isFavorite = initialEntry?.isFavorite ?: false,
                                createdAtMs = initialEntry?.createdAtMs ?: System.currentTimeMillis(),
                            )
                            onSave(entry)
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

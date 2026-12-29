package com.noctuasilens.autenticador.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noctuasilens.autenticador.ui.PulsoStrings
import com.noctuasilens.core.crypto.DuressPinOutcome
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.branding.NoctuaAppBrand
import com.noctuasilens.core.design.branding.NoctuaBrandIconAnimation
import com.noctuasilens.core.design.designsystem.NoctuaHalftoneBackground
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.noctuaPressScale
import com.noctuasilens.core.design.designsystem.rememberNoctuaHaptics

@Composable
fun VaultLockScreen(
    strings: PulsoStrings,
    hasPinConfigured: Boolean = false,
    biometricEnabled: Boolean = true,
    onUnlockClick: () -> Unit,
    onPinSubmit: (CharArray) -> DuressPinOutcome = { DuressPinOutcome.INVALID },
    modifier: Modifier = Modifier,
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes
    val haptics = rememberNoctuaHaptics()

    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    val submitPin = {
        val chars = pinInput.toCharArray()
        val outcome = onPinSubmit(chars)
        chars.fill('\u0000')
        if (outcome == DuressPinOutcome.INVALID) {
            pinError = true
            pinInput = ""
        } else {
            haptics.securityConfirm()
            pinError = false
            pinInput = ""
        }
    }

    NoctuaHalftoneBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NoctuaPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NoctuaBrandIconAnimation(
                        brand = NoctuaAppBrand.PULSO,
                        progress = 1f,
                        modifier = Modifier.size(60.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = strings.lockTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (hasPinConfigured) strings.pinEnterHint else strings.lockSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )

                    if (hasPinConfigured) {
                        Spacer(modifier = Modifier.height(4.dp))
                        // PIN dot indicators
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val dotCount = maxOf(4, pinInput.length).coerceAtMost(8)
                            repeat(dotCount) { idx ->
                                val filled = idx < pinInput.length
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                pinError -> colors.danger
                                                filled -> colors.primary
                                                else -> colors.surface
                                            }
                                        )
                                        .border(
                                            width = 1.5.dp,
                                            color = if (pinError) colors.danger else colors.primary,
                                            shape = CircleShape,
                                        )
                                )
                            }
                        }

                        if (pinError) {
                            Text(
                                text = strings.pinInvalidError,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.danger,
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Compact numeric keypad
                        val rows = listOf(
                            listOf("1", "2", "3"),
                            listOf("4", "5", "6"),
                            listOf("7", "8", "9"),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    row.forEach { digit ->
                                        OutlinedButton(
                                            onClick = {
                                                haptics.subtlePress()
                                                pinError = false
                                                if (pinInput.length < 8) {
                                                    pinInput += digit
                                                }
                                            },
                                            shape = shapes.control,
                                            contentPadding = PaddingValues(vertical = 12.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = digit,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.subtlePress()
                                        if (pinInput.isNotEmpty()) {
                                            pinInput = pinInput.dropLast(1)
                                            pinError = false
                                        }
                                    },
                                    shape = shapes.control,
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.subtlePress()
                                        pinError = false
                                        if (pinInput.length < 8) {
                                            pinInput += "0"
                                        }
                                    },
                                    shape = shapes.control,
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "0",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                    )
                                }
                                Button(
                                    enabled = pinInput.length >= 4,
                                    onClick = submitPin,
                                    shape = shapes.control,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = strings.unlockButton,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        if (biometricEnabled) {
                            TextButton(onClick = {
                                haptics.subtlePress()
                                onUnlockClick()
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.pinUseBiometric)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                haptics.subtlePress()
                                onUnlockClick()
                            },
                            shape = shapes.control,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .noctuaPressScale(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.unlockButton,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

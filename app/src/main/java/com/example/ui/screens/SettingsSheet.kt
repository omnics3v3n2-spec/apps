package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ThemeMode
import com.example.data.prefs.ConsolePreferences
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.LocalTrustColors

@Composable
fun SettingsDialog(
    preferences: ConsolePreferences,
    signedInEmail: String?,
    onToggleOfflineMockMode: (Boolean) -> Unit,
    onResetMockData: (() -> Unit)?,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleStrictAiInit: (Boolean) -> Unit,
    onToggleBiometricGate: (Boolean) -> Unit,
    onToggleGeofenceAdminRestriction: (Boolean) -> Unit,
    onSignOut: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val trustColors = LocalTrustColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.action_settings),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Data Engine, Theme & Governance Guardrails",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Offline Mock Mode toggle card (Primary Zero-API control)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (preferences.offlineMockMode) {
                        trustColors.verified.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (preferences.offlineMockMode) trustColors.verified else trustColors.hairline
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (preferences.offlineMockMode) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                    contentDescription = "Data mode icon",
                                    tint = if (preferences.offlineMockMode) trustColors.verified else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.settings_offline_mock_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Switch(
                                checked = preferences.offlineMockMode,
                                onCheckedChange = onToggleOfflineMockMode,
                                modifier = Modifier.testTag("settings_offline_mock_switch")
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_offline_mock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TelemetryPill(
                            text = if (preferences.offlineMockMode) "ACTIVE: LOCAL JSON • 0 API CALLS" else "ACTIVE: LIVE FIRESTORE + GEMINI",
                            color = if (preferences.offlineMockMode) trustColors.verified else MaterialTheme.colorScheme.primary
                        )
                        if (preferences.offlineMockMode && onResetMockData != null) {
                            OutlinedButton(
                                onClick = onResetMockData,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_reset_mock_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.settings_reset_mock))
                            }
                        }
                    }
                }

                HorizontalDivider(color = trustColors.hairline)

                // Theme Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = {
                                    Text(
                                        text = when (mode) {
                                            ThemeMode.OBSIDIAN_GOLD -> "Obsidian"
                                            ThemeMode.PORCELAIN_LAB -> "Porcelain"
                                            ThemeMode.SYSTEM -> "System"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = trustColors.hairline)

                // Strict Moderated AI Init Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_strict_ai_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_strict_ai_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.strictModeratedAiInit,
                        onCheckedChange = onToggleStrictAiInit,
                        modifier = Modifier.testTag("settings_strict_ai_switch")
                    )
                }

                HorizontalDivider(color = trustColors.hairline)

                // Biometric Gate for Critical Actions Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = trustColors.verified,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Biometric Gate for Critical Actions",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Require fingerprint, face, or device PIN verification before unlocking TrustGates, engaging kill-switches, or exporting signed C2 JSON.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.biometricGateEnabled,
                        onCheckedChange = onToggleBiometricGate,
                        modifier = Modifier.testTag("settings_biometric_gate_switch")
                    )
                }

                HorizontalDivider(color = trustColors.hairline)

                // Geofence Polygon Admin Action Restriction Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOff,
                                contentDescription = null,
                                tint = trustColors.tamper,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Geofence Polygon Admin Lock",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Restrict TrustGate mutations, feature flag promotions, kill-switches, manifest imports, and signed exports whenever outside an approved polygon zone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.geofenceAdminRestrictionEnabled,
                        onCheckedChange = onToggleGeofenceAdminRestriction,
                        modifier = Modifier.testTag("settings_geofence_admin_lock_switch")
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, trustColors.hairline)
                ) {
                    Text(
                        text = "Caveat: Live GPS location, Biometric hardware, Google Sign-In, Firestore sync, and Firebase AI Logic are optional. Devices without Play Services, GPS, or biometrics can use simulated polygons, operator confirmation, and Offline Mock Mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (signedInEmail != null && onSignOut != null) {
                    HorizontalDivider(color = trustColors.hairline)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Signed-in Operator",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = signedInEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = {
                                onSignOut()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button"),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = trustColors.tamper
                            ),
                            border = BorderStroke(1.dp, trustColors.tamper.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_sign_out))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_close_button")
            ) {
                Text("Done")
            }
        }
    )
}

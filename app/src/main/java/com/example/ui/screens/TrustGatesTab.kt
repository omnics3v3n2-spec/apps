package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConcernStatus
import com.example.data.model.FeatureFlagGate
import com.example.data.model.FlagStage
import com.example.data.model.GateStatus
import com.example.data.model.PlatformTrack
import com.example.data.model.TrustGate
import com.example.data.security.BiometricGateManager
import com.example.data.services.GeofenceBreachState
import com.example.data.services.GeofenceSentinelBus
import com.example.ui.components.OptimalityMeter
import com.example.ui.components.PlatformTrackBadge
import com.example.ui.components.SealStatusDot
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.TrustAgentUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrustGatesTab(
    uiState: TrustAgentUiState,
    isWideScreen: Boolean,
    biometricGateEnabled: Boolean,
    onSelectTrackFilter: (PlatformTrack?) -> Unit,
    onSelectGate: (String) -> Unit,
    onToggleGateSeal: (TrustGate, String) -> Unit,
    onMoveGateTrack: (TrustGate, Boolean) -> Unit,
    onRunGateAiTriage: (TrustGate) -> Unit,
    onCreateGate: (String, String, PlatformTrack, Long, Long) -> Unit,
    onToggleFlag: (FeatureFlagGate) -> Unit,
    onPromoteFlag: (FeatureFlagGate) -> Unit,
    onRestoreKilledFlag: (FeatureFlagGate) -> Unit,
    onTripKillSwitch: (FeatureFlagGate, String, Boolean) -> Unit,
    onCreateFlag: (String, String, PlatformTrack, FlagStage, String) -> Unit,
    onExecuteGeofenceLockdown: (String, Double?) -> Unit,
    onOpenGeofenceZone: () -> Unit,
    onQuickAuditTriage: () -> Unit,
    onNotifyBiometricResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val geofenceSnapshot by GeofenceSentinelBus.snapshot.collectAsStateWithLifecycle()
    val adminRestricted = geofenceSnapshot.isAdminActionRestricted
    val filter = uiState.selectedTrackFilter
    val filteredGates = remember(uiState.trustGates, filter) {
        if (filter == null) uiState.trustGates else uiState.trustGates.filter { it.trackEnum() == filter }
    }
    val filteredFlags = remember(uiState.featureFlags, filter) {
        if (filter == null) uiState.featureFlags else uiState.featureFlags.filter { it.trackEnum() == filter }
    }

    var activeGateDialog by remember { mutableStateOf<TrustGate?>(null) }
    var killSwitchTarget by remember { mutableStateOf<FeatureFlagGate?>(null) }
    var showCreateGateDialog by remember { mutableStateOf(false) }
    var showCreateFlagDialog by remember { mutableStateOf(false) }

    val selectedGateForPane = filteredGates.firstOrNull { it.id == uiState.selectedGateId }
        ?: filteredGates.firstOrNull()

    val sealedCount = uiState.trustGates.count { it.tamperSealed }
    val openConcernsCount = uiState.concerns.count { it.statusEnum() != ConcernStatus.CLOSED }
    val chainValid = uiState.chainReport?.valid ?: true

    val mainList: @Composable (Modifier) -> Unit = { listMod ->
        LazyColumn(
            modifier = listMod,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Geofence-Linked TrustGate Lockdown Banner when Perimeter Warning or Breach is active
            if (geofenceSnapshot.requiresLockdownAttention) {
                item {
                    val isBreach = geofenceSnapshot.state == GeofenceBreachState.OUTSIDE_BREACH
                    val accent = if (isBreach) trustColors.tamper else trustColors.drift
                    SovereignCard(
                        highlighted = true,
                        accentBorder = accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("geofence_lockdown_alert_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Radar, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isBreach) "GEOFENCE BREACH LOCKDOWN ARMED" else "PERIMETER BUFFER WARNING",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = accent
                                    )
                                }
                                TelemetryPill(text = geofenceSnapshot.state.label, color = accent)
                            }
                            val edgeDist = (geofenceSnapshot.distanceToBoundaryMeters ?: geofenceSnapshot.distanceMeters)?.toInt() ?: 0
                            Text(
                                text = if (isBreach) {
                                    "${geofenceSnapshot.zoneName}: positioned ${edgeDist}m outside approved ${geofenceSnapshot.activePolygon.vertices.size}-vertex polygon. " +
                                        (if (adminRestricted) "Administrative actions are locked. " else "") +
                                        "Defensive perimeter lockdown remains armed."
                                } else {
                                    "${geofenceSnapshot.zoneName}: ${edgeDist}m from polygon boundary edge. Execute perimeter lockdown to seal eligible TrustGates and halt active non-locked flags."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onExecuteGeofenceLockdown(
                                            geofenceSnapshot.zoneName,
                                            geofenceSnapshot.distanceToBoundaryMeters ?: geofenceSnapshot.distanceMeters
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("execute_geofence_lockdown_button")
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lockdown", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = onOpenGeofenceZone,
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gates_open_geofence_button")
                                ) {
                                    Icon(Icons.Rounded.Radar, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Polygon Map", style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                            }
                        }
                    }
                }
            }

            // Executive Integrity Posture Header
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = "Integrity posture",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "INTEGRITY POSTURE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TelemetryPill(
                                text = if (chainValid) "CHAIN VERIFIED" else "DRIFT DETECTED",
                                color = if (chainValid) trustColors.verified else trustColors.tamper
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PostureStat("SEALED GATES", "$sealedCount/${uiState.trustGates.size}", trustColors.verified)
                            PostureStat("OPEN CONCERNS", "$openConcernsCount", if (openConcernsCount > 0) trustColors.drift else trustColors.verified)
                            PostureStat("ACTIVE FLAGS", "${uiState.featureFlags.count { it.enabled }}", MaterialTheme.colorScheme.primary)
                            PostureStat("WAL LSN", "#${uiState.walMirrorState.latestLsn}", trustColors.verified)
                        }
                        val latestReceipt = uiState.walMirrorState.receipts.firstOrNull()
                        if (latestReceipt != null) {
                            Text(
                                text = "LATEST C2 RECEIPT: ${latestReceipt.receiptId} • ${latestReceipt.decision.label} • ${uiState.walMirrorState.totalPreservedCount} lineage records mirrored (fsync)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("gates_latest_c2_receipt")
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filter == null,
                                onClick = { onSelectTrackFilter(null) },
                                label = { Text("All Tracks", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("filter_track_all")
                            )
                            PlatformTrack.entries.forEach { track ->
                                FilterChip(
                                    selected = filter == track,
                                    onClick = { onSelectTrackFilter(track) },
                                    label = { Text(track.displayName, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("filter_track_${track.name.lowercase()}")
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onQuickAuditTriage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gates_quick_audit_triage_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isOfflineMock) {
                                    "Quick Audit AI Triage & Install Mitigations"
                                } else {
                                    "Firebase AI Quick Audit Triage & Install"
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Trustgate Policy Locks",
                    subtitle = "Android -> ChromeOS -> EdgeOS // Servo patch pipeline",
                    trailing = {
                        OutlinedButton(
                            onClick = { showCreateGateDialog = true },
                            modifier = Modifier.testTag("add_gate_button"),
                            border = BorderStroke(
                                1.dp,
                                if (adminRestricted) trustColors.tamper.copy(alpha = 0.65f) else trustColors.hairline
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (adminRestricted) Icons.Rounded.LocationOff else Icons.Rounded.Add,
                                contentDescription = null,
                                tint = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (adminRestricted) "Zone Locked" else "Gate",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            }

            items(filteredGates, key = { it.id }) { gate ->
                val isSelected = isWideScreen && selectedGateForPane?.id == gate.id
                TrustGateCard(
                    gate = gate,
                    highlighted = isSelected,
                    onClick = {
                        onSelectGate(gate.id)
                        if (!isWideScreen) activeGateDialog = gate
                    }
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    title = "Feature Flags & Kill-Switches",
                    subtitle = "Stage promotions with instant emergency kill-switch isolation",
                    trailing = {
                        OutlinedButton(
                            onClick = { showCreateFlagDialog = true },
                            modifier = Modifier.testTag("add_flag_button"),
                            border = BorderStroke(
                                1.dp,
                                if (adminRestricted) trustColors.tamper.copy(alpha = 0.65f) else trustColors.hairline
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (adminRestricted) Icons.Rounded.LocationOff else Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (adminRestricted) "Zone Locked" else "Flag",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            }

            items(filteredFlags, key = { it.id }) { flag ->
                FeatureFlagCard(
                    flag = flag,
                    adminRestricted = adminRestricted,
                    onToggle = { onToggleFlag(flag) },
                    onPromote = { onPromoteFlag(flag) },
                    onRestore = { onRestoreKilledFlag(flag) },
                    onKillSwitch = {
                        if (adminRestricted) {
                            onTripKillSwitch(flag, "Blocked outside approved polygon", false)
                        } else {
                            killSwitchTarget = flag
                        }
                    }
                )
            }

            item { SovereignBrailleFooter() }
        }
    }

    if (isWideScreen) {
        Row(modifier = modifier.fillMaxSize()) {
            mainList(Modifier.weight(1.15f))
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .padding(top = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                if (selectedGateForPane != null) {
                    GateDetailPanel(
                        gate = selectedGateForPane,
                        biometricGateEnabled = biometricGateEnabled,
                        adminRestricted = adminRestricted,
                        restrictedZoneName = geofenceSnapshot.zoneName,
                        onToggleSeal = { reason ->
                            if (adminRestricted) {
                                onToggleGateSeal(selectedGateForPane, reason)
                            } else if (selectedGateForPane.tamperSealed) {
                                BiometricGateManager.authenticateCriticalAction(
                                    context = context,
                                    biometricGateEnabled = biometricGateEnabled,
                                    title = "Authorize TrustGate Unlock",
                                    subtitle = "Verify identity to unlock '${selectedGateForPane.title}'"
                                ) { outcome ->
                                    if (outcome.verified) {
                                        val stamped = listOf(reason.trim(), outcome.attestationTag).filter { it.isNotBlank() }.joinToString(" ")
                                        onToggleGateSeal(selectedGateForPane, stamped)
                                    } else {
                                        onNotifyBiometricResult(outcome.errorMessage ?: "Biometric unlock cancelled.")
                                    }
                                }
                            } else {
                                onToggleGateSeal(selectedGateForPane, reason)
                            }
                        },
                        onMoveTrack = { forward -> onMoveGateTrack(selectedGateForPane, forward) },
                        onRunAiTriage = { onRunGateAiTriage(selectedGateForPane) }
                    )
                }
            }
        }
    } else {
        mainList(modifier.fillMaxSize())
    }

    // Compact detail modal
    activeGateDialog?.let { currentDialogGate ->
        val freshGate = uiState.trustGates.firstOrNull { it.id == currentDialogGate.id } ?: currentDialogGate
        AlertDialog(
            onDismissRequest = { activeGateDialog = null },
            title = { Text(freshGate.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                GateDetailPanel(
                    gate = freshGate,
                    biometricGateEnabled = biometricGateEnabled,
                    adminRestricted = adminRestricted,
                    restrictedZoneName = geofenceSnapshot.zoneName,
                    onToggleSeal = { reason ->
                        if (adminRestricted) {
                            onToggleGateSeal(freshGate, reason)
                        } else if (freshGate.tamperSealed) {
                            BiometricGateManager.authenticateCriticalAction(
                                context = context,
                                biometricGateEnabled = biometricGateEnabled,
                                title = "Authorize TrustGate Unlock",
                                subtitle = "Verify identity to unlock '${freshGate.title}'"
                            ) { outcome ->
                                if (outcome.verified) {
                                    val stamped = listOf(reason.trim(), outcome.attestationTag).filter { it.isNotBlank() }.joinToString(" ")
                                    onToggleGateSeal(freshGate, stamped)
                                } else {
                                    onNotifyBiometricResult(outcome.errorMessage ?: "Biometric unlock cancelled.")
                                }
                            }
                        } else {
                            onToggleGateSeal(freshGate, reason)
                        }
                    },
                    onMoveTrack = { forward -> onMoveGateTrack(freshGate, forward) },
                    onRunAiTriage = {
                        onRunGateAiTriage(freshGate)
                        activeGateDialog = null
                    },
                    embeddedInDialog = true
                )
            },
            confirmButton = {
                TextButton(onClick = { activeGateDialog = null }) { Text("Close") }
            }
        )
    }

    killSwitchTarget?.let { targetFlag ->
        KillSwitchConfirmationDialog(
            flag = targetFlag,
            biometricGateEnabled = biometricGateEnabled,
            onConfirm = { reason, fileConcern ->
                BiometricGateManager.authenticateCriticalAction(
                    context = context,
                    biometricGateEnabled = biometricGateEnabled,
                    title = "Authorize Emergency Kill-Switch",
                    subtitle = "Verify identity to halt '${targetFlag.label}'"
                ) { outcome ->
                    if (outcome.verified) {
                        val stamped = listOf(reason.trim(), outcome.attestationTag).filter { it.isNotBlank() }.joinToString(" ")
                        onTripKillSwitch(targetFlag, stamped, fileConcern)
                        killSwitchTarget = null
                    } else {
                        onNotifyBiometricResult(outcome.errorMessage ?: "Kill-switch biometric check cancelled.")
                    }
                }
            },
            onDismiss = { killSwitchTarget = null }
        )
    }

    if (showCreateGateDialog) {
        CreateGateDialog(
            onCreate = { title, desc, track, score, threshold ->
                onCreateGate(title, desc, track, score, threshold)
                showCreateGateDialog = false
            },
            onDismiss = { showCreateGateDialog = false }
        )
    }

    if (showCreateFlagDialog) {
        CreateFlagDialog(
            onCreate = { key, label, track, stage, notes ->
                onCreateFlag(key, label, track, stage, notes)
                showCreateFlagDialog = false
            },
            onDismiss = { showCreateFlagDialog = false }
        )
    }
}

@Composable
private fun PostureStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TrustGateCard(
    gate: TrustGate,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val statusEnum = gate.statusEnum()
    val statusColor = when (statusEnum) {
        GateStatus.OPTIMAL_LOCKED, GateStatus.REMEDIATED -> trustColors.verified
        GateStatus.UNLOCKED_REVIEW -> trustColors.drift
        GateStatus.NONOPTIMAL_BLOCKED -> trustColors.tamper
    }

    SovereignCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trustgate_card_${gate.id}"),
        highlighted = highlighted,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    PlatformTrackBadge(gate.trackEnum())
                    TelemetryPill(text = statusEnum.label, color = statusColor)
                }
                SealStatusDot(sealed = gate.tamperSealed)
            }
            Text(
                text = gate.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = gate.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            OptimalityMeter(score = gate.optimalityScore, threshold = gate.policyThreshold)
        }
    }
}

@Composable
private fun GateDetailPanel(
    gate: TrustGate,
    biometricGateEnabled: Boolean,
    adminRestricted: Boolean,
    restrictedZoneName: String,
    onToggleSeal: (String) -> Unit,
    onMoveTrack: (Boolean) -> Unit,
    onRunAiTriage: () -> Unit,
    embeddedInDialog: Boolean = false
) {
    val trustColors = LocalTrustColors.current
    var auditReason by remember(gate.id) { mutableStateOf("") }

    val inner: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (adminRestricted) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = trustColors.tamperContainer,
                    border = BorderStroke(1.dp, trustColors.tamper),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_detail_geofence_lock_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOff,
                            contentDescription = "Geofence restricted",
                            tint = trustColors.tamper,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Outside approved polygon ($restrictedZoneName). Seal, unlock, and track mutations are restricted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            if (!embeddedInDialog) {
                Text(
                    text = "GATE POLICY INSPECTOR",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = gate.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlatformTrackBadge(gate.trackEnum())
                TelemetryPill(
                    text = if (gate.tamperSealed) "TAMPER SEALED" else "UNLOCKED",
                    color = if (gate.tamperSealed) trustColors.verified else trustColors.drift
                )
            }
            Text(
                text = gate.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OptimalityMeter(score = gate.optimalityScore, threshold = gate.policyThreshold)

            OutlinedTextField(
                value = auditReason,
                onValueChange = { auditReason = it },
                label = { Text("Audited Reason (recorded in SHA-256 ledger)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onToggleSeal(auditReason)
                    auditReason = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gate_toggle_seal_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        adminRestricted -> trustColors.tamper
                        gate.tamperSealed -> trustColors.drift
                        else -> trustColors.verified
                    }
                )
            ) {
                Icon(
                    imageVector = when {
                        adminRestricted -> Icons.Rounded.LocationOff
                        gate.tamperSealed && biometricGateEnabled -> Icons.Rounded.Fingerprint
                        gate.tamperSealed -> Icons.Rounded.LockOpen
                        else -> Icons.Rounded.Lock
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        adminRestricted -> "Restricted Outside Approved Zone"
                        gate.tamperSealed && biometricGateEnabled -> "Biometric Audited Unlock"
                        gate.tamperSealed -> "Request Audited Unlock"
                        else -> "Seal & Tamper-Lock Gate"
                    }
                )
            }

            OutlinedButton(
                onClick = onRunAiTriage,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gate_ai_triage_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run Moderated AI Risk Triage")
            }

            HorizontalDivider(color = trustColors.hairline)

            Text(
                text = "PATCH PIPELINE TRANSITION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onMoveTrack(false) },
                    enabled = gate.trackEnum().previousTrack() != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rollback", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = { onMoveTrack(true) },
                    enabled = gate.trackEnum().nextTrack() != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Promote", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    if (embeddedInDialog) {
        inner()
    } else {
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) { inner() }
        }
    }
}

@Composable
private fun FeatureFlagCard(
    flag: FeatureFlagGate,
    adminRestricted: Boolean,
    onToggle: () -> Unit,
    onPromote: () -> Unit,
    onRestore: () -> Unit,
    onKillSwitch: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val stage = flag.stageEnum()
    val stageColor = when (stage) {
        FlagStage.LOCKED -> trustColors.verified
        FlagStage.STAGED -> MaterialTheme.colorScheme.primary
        FlagStage.CANARY -> trustColors.drift
        FlagStage.DRAFT -> MaterialTheme.colorScheme.secondary
        FlagStage.KILLED -> trustColors.tamper
    }

    SovereignCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("flag_card_${flag.id}"),
        accentBorder = if (flag.killSwitchActive) trustColors.tamper else null
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlatformTrackBadge(flag.trackEnum())
                        TelemetryPill(text = stage.label, color = stageColor)
                        if (adminRestricted) {
                            TelemetryPill(text = "ZONE LOCKED", color = trustColors.tamper)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = flag.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = flag.key,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = flag.enabled,
                    onCheckedChange = { onToggle() },
                    enabled = !flag.killSwitchActive,
                    modifier = Modifier.testTag("flag_switch_${flag.id}")
                )
            }

            if (flag.notes.isNotBlank()) {
                Text(
                    text = flag.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (flag.killSwitchActive) {
                    OutlinedButton(
                        onClick = onRestore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("flag_restore_${flag.id}")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore to Draft (Disabled)")
                    }
                } else {
                    OutlinedButton(
                        onClick = onPromote,
                        enabled = stage.nextStage() != null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("flag_promote_${flag.id}")
                    ) {
                        Text(
                            text = stage.nextStage()?.let { "Promote -> ${it.label}" } ?: "Stage Locked",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Button(
                        onClick = onKillSwitch,
                        modifier = Modifier.testTag("flag_kill_switch_${flag.id}"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = trustColors.tamper,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Kill-Switch", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun KillSwitchConfirmationDialog(
    flag: FeatureFlagGate,
    biometricGateEnabled: Boolean,
    onConfirm: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    var reason by remember { mutableStateOf("") }
    var fileConcern by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = trustColors.tamper)
        },
        title = { Text("Engage Emergency Kill-Switch?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "This immediately disables '${flag.label}' (${flag.key}), moves its stage to KILLED, and seals an immutable KILL_SWITCH audit block.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Incident reason") },
                    placeholder = { Text("e.g., Nonoptimal tail latency spike on EdgeOS") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = fileConcern, onCheckedChange = { fileConcern = it })
                    Text("Also file High-severity Remediation Concern", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason, fileConcern) },
                colors = ButtonDefaults.buttonColors(containerColor = trustColors.tamper),
                modifier = Modifier.testTag("confirm_kill_switch_button")
            ) {
                if (biometricGateEnabled) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(if (biometricGateEnabled) "Verify & Kill" else "Engage Kill-Switch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateGateDialog(
    onCreate: (String, String, PlatformTrack, Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var track by remember { mutableStateOf(PlatformTrack.ANDROID) }
    var scoreText by remember { mutableStateOf("88") }
    var thresholdText by remember { mutableStateOf("85") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Trustgate Policy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Policy Description") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformTrack.entries.forEach { t ->
                        FilterChip(selected = track == t, onClick = { track = t }, label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = scoreText, onValueChange = { scoreText = it.filter(Char::isDigit).take(3) }, label = { Text("Optimality") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = thresholdText, onValueChange = { thresholdText = it.filter(Char::isDigit).take(3) }, label = { Text("Threshold") }, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        title,
                        desc,
                        track,
                        scoreText.toLongOrNull() ?: 80L,
                        thresholdText.toLongOrNull() ?: 85L
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("Create Gate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateFlagDialog(
    onCreate: (String, String, PlatformTrack, FlagStage, String) -> Unit,
    onDismiss: () -> Unit
) {
    var key by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var track by remember { mutableStateOf(PlatformTrack.ANDROID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Feature Flag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Flag Key (e.g. fairchild.servo.guard)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Staging Notes") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformTrack.entries.forEach { t ->
                        FilterChip(selected = track == t, onClick = { track = t }, label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(key, label, track, FlagStage.DRAFT, notes) }, enabled = key.isNotBlank()) {
                Text("Register")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

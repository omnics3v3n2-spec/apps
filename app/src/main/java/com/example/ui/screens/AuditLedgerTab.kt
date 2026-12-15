package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AuditActionType
import com.example.data.model.AuditLedgerEntry
import com.example.data.model.FlaggedEventRecommendation
import com.example.data.security.BiometricGateManager
import com.example.data.services.GeofenceSentinelBus
import com.example.data.wal.C2ReceiptDecision
import com.example.data.wal.C2WalReceipt
import com.example.data.wal.WalLineageMirrorState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.AuditTriageScope
import com.example.viewmodel.TrustAgentUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LedgerSubView(val label: String, val testTag: String) {
    C2_RECEIPTS("C2 Receipts", "ledger_tab_c2_receipts"),
    WAL_JOURNAL("WAL & Mirror", "ledger_tab_wal_journal"),
    SHA256_LEDGER("SHA-256 Ledger", "ledger_tab_sha256")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditLedgerTab(
    uiState: TrustAgentUiState,
    biometricGateEnabled: Boolean,
    onVerifyChain: () -> Unit,
    onFlushWalCheckpoint: () -> Unit,
    onRequestSignedExport: () -> Unit,
    onVerifySignedExport: () -> Unit,
    onSealVerificationResult: (String) -> Unit,
    onNotifySignedExportAction: (String) -> Unit,
    onDismissSignedExport: () -> Unit,
    onAnalyzeAuditLogs: (AuditTriageScope) -> Unit,
    onTriageFlaggedReceipt: (C2WalReceipt) -> Unit,
    onTriageFlaggedLedgerEntry: (AuditLedgerEntry) -> Unit,
    onQuickInstallRecommendation: (FlaggedEventRecommendation) -> Unit,
    onQuickInstallAllRecommendations: () -> Unit,
    onQuickInstallSelectedRecommendations: (Set<Int>) -> Unit = {},
    onCreateConcernFromRecommendation: (FlaggedEventRecommendation) -> Unit,
    onFileConcernsSelectedRecommendations: (Set<Int>) -> Unit = {},
    onSealAuditAiReport: () -> Unit,
    onClearAuditAiError: () -> Unit,
    onDismissAuditAiReport: () -> Unit,
    onExportGovernanceReport: () -> Unit,
    onDismissGovernanceExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val clipboard = LocalClipboardManager.current
    val geofenceSnapshot by GeofenceSentinelBus.snapshot.collectAsStateWithLifecycle()
    val adminRestricted = geofenceSnapshot.isAdminActionRestricted
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val report = uiState.chainReport
    val wal = uiState.walMirrorState
    val chainOk = report?.valid ?: true
    val walOk = wal.walChainValid && wal.mirrorFileValid
    val dateFormat = remember { SimpleDateFormat("MMM dd • HH:mm:ss", Locale.US) }

    var activeView by rememberSaveable { mutableStateOf(LedgerSubView.C2_RECEIPTS) }
    var copiedReceiptId by remember { mutableStateOf<String?>(null) }
    var showVerifierDialog by remember { mutableStateOf(false) }

    val liveEntityCount = uiState.trustGates.size +
        uiState.featureFlags.size +
        uiState.endpoints.size +
        uiState.concerns.size +
        uiState.auditLedger.size +
        wal.preservedStarlightCount
    val mirrorParityOk = wal.totalPreservedCount >= liveEntityCount && walOk

    val flaggedEventsCount = remember(uiState.auditLedger, wal, report) {
        val flaggedLedger = uiState.auditLedger.count { e ->
            val act = e.actionEnum()
            report?.brokenSequenceIndex == e.sequenceIndex ||
                act == AuditActionType.KILL_SWITCH ||
                act == AuditActionType.DRIFT_ALERT ||
                act == AuditActionType.GATE_UNLOCKED
        }
        val flaggedWal = wal.receipts.count { r ->
            r.decision == C2ReceiptDecision.KILL_SWITCH ||
                r.decision == C2ReceiptDecision.DRIFT_QUARANTINED ||
                r.decision == C2ReceiptDecision.GATE_UNLOCKED ||
                r.decision == C2ReceiptDecision.TRACK_ROLLBACK
        }
        flaggedLedger + flaggedWal + (if (!chainOk) 1 else 0) + (if (!walOk) 1 else 0)
    }

    val activeExport = uiState.signedWalExport
    if (activeExport != null) {
        SignedWalExportDialog(
            export = activeExport,
            verification = uiState.signedWalVerification,
            onVerifySignature = onVerifySignedExport,
            onNotifyAction = onNotifySignedExportAction,
            onDismiss = onDismissSignedExport
        )
    }

    val govReport = uiState.governanceReport
    if (govReport != null) {
        SecurityGovernanceExportDialog(
            report = govReport,
            onNotifyAction = onNotifySignedExportAction,
            onDismiss = onDismissGovernanceExport
        )
    }

    if (showVerifierDialog) {
        SignedWalVerifierDialog(
            liveLineageRootSha256 = wal.lineageRootSha256,
            latestExportedJson = activeExport?.signedJsonPretty,
            onSealVerificationToLedger = onSealVerificationResult,
            onDismiss = { showVerifierDialog = false }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "C2 Gate Receipts & WAL",
                subtitle = "Zero-loss fsync Write-Ahead Log, lineage mirror & SHA-256 ledger",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportGovernanceReport,
                            modifier = Modifier.testTag("export_gov_report_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gov JSON", style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = onVerifyChain,
                            modifier = Modifier.testTag("verify_chain_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Verify All", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            )
        }

        // Persistent Lineage Mirror & WAL Durability Posture Card
        item {
            WalLineagePostureCard(
                wal = wal,
                chainOk = chainOk,
                mirrorParityOk = mirrorParityOk,
                liveEntityCount = liveEntityCount,
                exportInProgress = uiState.signedExportInProgress,
                adminRestricted = adminRestricted,
                dateFormat = dateFormat,
                onFlushCheckpoint = onFlushWalCheckpoint,
                onExportSignedJson = {
                    if (adminRestricted) {
                        onRequestSignedExport()
                    } else {
                        BiometricGateManager.authenticateCriticalAction(
                            context = context,
                            biometricGateEnabled = biometricGateEnabled,
                            title = "Authorize Signed C2 WAL Export",
                            subtitle = "Verify identity to sign ECDSA P-256 receipt envelope"
                        ) { outcome ->
                            if (outcome.verified) {
                                onRequestSignedExport()
                            } else {
                                onNotifySignedExportAction(outcome.errorMessage ?: "Signed export biometric check cancelled.")
                            }
                        }
                    }
                },
                onOpenVerifier = { showVerifierDialog = true }
            )
        }

        // Firebase AI Moderated Audit Log Analysis & Flagged Security Event Triage Card
        item {
            AuditAiTriageCard(
                report = uiState.auditAiReport,
                running = uiState.auditAiRunning,
                error = uiState.auditAiError,
                flaggedEventsCount = flaggedEventsCount,
                isOfflineMock = uiState.isOfflineMock,
                adminRestricted = adminRestricted,
                onAnalyzeAll = onAnalyzeAuditLogs,
                onQuickInstall = onQuickInstallRecommendation,
                onQuickInstallAll = onQuickInstallAllRecommendations,
                onQuickInstallSelected = onQuickInstallSelectedRecommendations,
                onCreateConcern = onCreateConcernFromRecommendation,
                onFileConcernsSelected = onFileConcernsSelectedRecommendations,
                onSealReport = onSealAuditAiReport,
                onClearError = onClearAuditAiError,
                onDismissReport = onDismissAuditAiReport
            )
        }

        // 3-Mode Sub-View Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerSubView.entries.forEach { tab ->
                    val icon = when (tab) {
                        LedgerSubView.C2_RECEIPTS -> Icons.AutoMirrored.Rounded.ReceiptLong
                        LedgerSubView.WAL_JOURNAL -> Icons.Rounded.Terminal
                        LedgerSubView.SHA256_LEDGER -> Icons.Rounded.HistoryEdu
                    }
                    FilterChip(
                        selected = activeView == tab,
                        onClick = { activeView = tab },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag(tab.testTag)
                    )
                }
            }
        }

        when (activeView) {
            LedgerSubView.C2_RECEIPTS -> {
                if (wal.receipts.isEmpty()) {
                    item {
                        SovereignCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Awaiting First C2 Gate Receipt",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap Checkpoint Now or seal/unlock any TrustGate to commit an fsync-durable C2 receipt and lineage mirror.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(wal.receipts, key = { _, r -> "rcpt_${r.lsn}_${r.receiptId}" }) { _, receipt ->
                        C2ReceiptCard(
                            receipt = receipt,
                            dateFormat = dateFormat,
                            isCopied = copiedReceiptId == receipt.receiptId,
                            aiRunning = uiState.auditAiRunning,
                            onCopyReceipt = {
                                clipboard.setText(AnnotatedString(receipt.toCanonicalJson().toString(2)))
                                copiedReceiptId = receipt.receiptId
                            },
                            onTriageReceipt = {
                                onTriageFlaggedReceipt(receipt)
                                coroutineScope.launch { listState.animateScrollToItem(2) }
                            }
                        )
                    }
                }
            }

            LedgerSubView.WAL_JOURNAL -> {
                item {
                    WalMirrorDetailCard(wal = wal, dateFormat = dateFormat)
                }
                if (wal.starlightWitnesses.isNotEmpty()) {
                    item {
                        SovereignCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "PRESERVED Zz[persist] STARLIGHT LINEAGE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TelemetryPill(text = "NO_CULL ${wal.starlightWitnesses.size}", color = trustColors.verified)
                                }
                                wal.starlightWitnesses.take(8).forEachIndexed { i, witness ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = "#${i + 1} $witness",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(wal.receipts, key = { _, r -> "wal_${r.lsn}" }) { _, r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, trustColors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wal_journal_lsn_${r.lsn}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "LSN %05d | %s | %s | %s".format(
                                    r.lsn,
                                    r.decision.name,
                                    r.platformTrack,
                                    dateFormat.format(Date(r.epochMillis))
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${r.receiptId} -> ${r.targetLabel} (${r.preservedRecordCount} recs) [fsync=${r.fsyncDurable}]",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "PREV ${IntegrityEngine.shortHash(r.lineageParentHash)} => SHA ${IntegrityEngine.shortHash(r.entrySha256)} | ROOT ${IntegrityEngine.shortHash(r.lineageStateHash)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            LedgerSubView.SHA256_LEDGER -> {
                if (report != null) {
                    item {
                        SovereignCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = if (chainOk) trustColors.verified else trustColors.tamper
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (chainOk) Icons.Rounded.VerifiedUser else Icons.Rounded.GppBad,
                                    contentDescription = "Chain verification status",
                                    tint = if (chainOk) trustColors.verified else trustColors.tamper,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (chainOk) "SHA-256 CHAIN INTEGRITY VERIFIED" else "CHAIN TAMPER ANOMALY DETECTED",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (chainOk) trustColors.verified else trustColors.tamper
                                    )
                                    Text(
                                        text = report.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                itemsIndexed(uiState.auditLedger, key = { _, item -> "${item.id}_${item.sequenceIndex}" }) { index, entry ->
                    val action = entry.actionEnum()
                    val badgeColor = when (action) {
                        AuditActionType.KILL_SWITCH, AuditActionType.DRIFT_ALERT -> trustColors.tamper
                        AuditActionType.GATE_LOCKED, AuditActionType.CONCERN_REMEDIATED, AuditActionType.GENESIS -> trustColors.verified
                        AuditActionType.AI_TRIAGE -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    val isBroken = report?.brokenSequenceIndex == entry.sequenceIndex
                    val hasNext = index < uiState.auditLedger.lastIndex
                    val nodeColor = if (isBroken) trustColors.tamper else badgeColor

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .testTag("ledger_block_${entry.sequenceIndex}")
                    ) {
                        Canvas(
                            modifier = Modifier
                                .width(24.dp)
                                .fillMaxHeight()
                        ) {
                            val cx = size.width / 2f
                            val dotY = 22.dp.toPx()
                            if (index > 0) {
                                drawLine(
                                    color = trustColors.hairline,
                                    start = Offset(cx, 0f),
                                    end = Offset(cx, dotY),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                            if (hasNext) {
                                drawLine(
                                    color = trustColors.hairline,
                                    start = Offset(cx, dotY),
                                    end = Offset(cx, size.height),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                            drawCircle(
                                color = nodeColor,
                                radius = 5.dp.toPx(),
                                center = Offset(cx, dotY)
                            )
                        }

                        SovereignCard(
                            modifier = Modifier.weight(1f),
                            accentBorder = if (isBroken) trustColors.tamper else null
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TelemetryPill(text = "#${entry.sequenceIndex}", color = MaterialTheme.colorScheme.primary)
                                        TelemetryPill(text = action.label, color = badgeColor)
                                    }
                                    Text(
                                        text = entry.platformTrack,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = entry.targetLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = entry.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "HASH: ${IntegrityEngine.shortHash(entry.entryHash)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "PREV: ${IntegrityEngine.shortHash(entry.previousHash)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                val ts = entry.createdAt?.toDate() ?: Date()
                                val isFlaggedEntry = isBroken ||
                                    action == AuditActionType.KILL_SWITCH ||
                                    action == AuditActionType.DRIFT_ALERT ||
                                    action == AuditActionType.GATE_UNLOCKED
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = dateFormat.format(ts),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                    if (isFlaggedEntry) {
                                        OutlinedButton(
                                            onClick = {
                                                onTriageFlaggedLedgerEntry(entry)
                                                coroutineScope.launch { listState.animateScrollToItem(2) }
                                            },
                                            enabled = !uiState.auditAiRunning,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                            modifier = Modifier.testTag("triage_ledger_block_${entry.sequenceIndex}")
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("AI Triage", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { SovereignBrailleFooter() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalLineagePostureCard(
    wal: WalLineageMirrorState,
    chainOk: Boolean,
    mirrorParityOk: Boolean,
    liveEntityCount: Int,
    exportInProgress: Boolean,
    adminRestricted: Boolean,
    dateFormat: SimpleDateFormat,
    onFlushCheckpoint: () -> Unit,
    onExportSignedJson: () -> Unit,
    onOpenVerifier: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val allHealthy = chainOk && wal.walChainValid && wal.mirrorFileValid
    val accent = if (allHealthy) trustColors.verified else trustColors.tamper

    SovereignCard(
        highlighted = true,
        accentBorder = accent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        imageVector = if (allHealthy) Icons.Rounded.VerifiedUser else Icons.Rounded.GppBad,
                        contentDescription = "WAL durability status",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (allHealthy) "ZERO-LOSS FSYNC MIRROR ACTIVE" else "WAL INTEGRITY ATTENTION",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
                TelemetryPill(
                    text = if (mirrorParityOk) "100% MIRRORED" else "SYNCING",
                    color = if (mirrorParityOk) trustColors.verified else trustColors.drift
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WalStatColumn("WAL LSN", "#${wal.latestLsn}", MaterialTheme.colorScheme.primary)
                WalStatColumn("RECEIPTS", "${wal.receipts.size}", trustColors.verified)
                WalStatColumn("PRESERVED", "${wal.totalPreservedCount}/$liveEntityCount", MaterialTheme.colorScheme.primary)
                WalStatColumn(
                    "DISK",
                    "${((wal.walFileBytes + wal.mirrorFileBytes) / 1024.0).let { "%.1fKB".format(it) }}",
                    MaterialTheme.colorScheme.secondary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TelemetryPill(text = "${wal.preservedGates} GATES", color = trustColors.trackAndroid)
                TelemetryPill(text = "${wal.preservedFlags} FLAGS", color = trustColors.trackChromeOs)
                TelemetryPill(text = "${wal.preservedEndpoints} ENDPOINTS", color = trustColors.trackEdgeOs)
                TelemetryPill(text = "${wal.preservedConcerns} CONCERNS", color = trustColors.drift)
                TelemetryPill(text = "${wal.preservedAuditBlocks} LEDGER", color = trustColors.verified)
                TelemetryPill(text = "${wal.preservedStarlightCount} Zz[persist]", color = MaterialTheme.colorScheme.primary)
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, trustColors.hairline)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "LINEAGE ROOT: ${if (wal.lineageRootSha256.isBlank()) "PENDING" else IntegrityEngine.shortHash(wal.lineageRootSha256)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val syncStamp = if (wal.lastFsyncEpochMs > 0L) dateFormat.format(Date(wal.lastFsyncEpochMs)) else "Awaiting fsync"
                    Text(
                        text = "LAST FSYNC: $syncStamp • ${wal.verificationMessage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onFlushCheckpoint,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wal_checkpoint_now_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Checkpoint Now", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = onExportSignedJson,
                    enabled = !exportInProgress,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wal_export_signed_json_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (adminRestricted) trustColors.tamper.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    )
                ) {
                    if (exportInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (adminRestricted) {
                        Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = trustColors.tamper, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            exportInProgress -> "Signing…"
                            adminRestricted -> "Export Zone Locked"
                            else -> "Export Signed JSON"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenVerifier,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wal_open_verifier_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                border = BorderStroke(1.dp, trustColors.verified.copy(alpha = 0.55f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, tint = trustColors.verified, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import & Verify Signed C2 Receipt JSON", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun WalStatColumn(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}

@Composable
private fun C2ReceiptCard(
    receipt: C2WalReceipt,
    dateFormat: SimpleDateFormat,
    isCopied: Boolean,
    aiRunning: Boolean,
    onCopyReceipt: () -> Unit,
    onTriageReceipt: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val badgeColor = when (receipt.decision) {
        C2ReceiptDecision.KILL_SWITCH, C2ReceiptDecision.DRIFT_QUARANTINED -> trustColors.tamper
        C2ReceiptDecision.GATE_SEALED, C2ReceiptDecision.ENDPOINT_VERIFIED, C2ReceiptDecision.LINEAGE_CHECKPOINT, C2ReceiptDecision.MIRROR_SYNC -> trustColors.verified
        C2ReceiptDecision.ISMP_ZZ_PERSIST, C2ReceiptDecision.AI_VERDICT, C2ReceiptDecision.TRACK_PROMOTED -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }

    SovereignCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("c2_receipt_lsn_${receipt.lsn}"),
        accentBorder = if (receipt.decision == C2ReceiptDecision.KILL_SWITCH || receipt.decision == C2ReceiptDecision.DRIFT_QUARANTINED) {
            trustColors.tamper
        } else null
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryPill(text = "LSN #${receipt.lsn}", color = MaterialTheme.colorScheme.primary)
                    TelemetryPill(text = receipt.decision.label, color = badgeColor)
                    if (receipt.fsyncDurable) {
                        TelemetryPill(text = "FSYNC", color = trustColors.verified)
                    }
                }
                IconButton(
                    onClick = onCopyReceipt,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("copy_c2_receipt_${receipt.lsn}")
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Rounded.BookmarkAdd else Icons.Rounded.ContentCopy,
                        contentDescription = "Copy C2 Receipt JSON",
                        tint = if (isCopied) trustColors.verified else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = receipt.receiptId,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${receipt.platformTrack} • ${receipt.preservedRecordCount} mirrored",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = receipt.targetLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = receipt.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "RECEIPT SHA : ${IntegrityEngine.shortHash(receipt.entrySha256)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "PARENT LINK : ${IntegrityEngine.shortHash(receipt.lineageParentHash)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "LINEAGE ROOT: ${IntegrityEngine.shortHash(receipt.lineageStateHash)} • ${dateFormat.format(Date(receipt.epochMillis))}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val isFlaggedReceipt = receipt.decision == C2ReceiptDecision.KILL_SWITCH ||
                receipt.decision == C2ReceiptDecision.DRIFT_QUARANTINED ||
                receipt.decision == C2ReceiptDecision.GATE_UNLOCKED ||
                receipt.decision == C2ReceiptDecision.TRACK_ROLLBACK
            if (isFlaggedReceipt) {
                OutlinedButton(
                    onClick = onTriageReceipt,
                    enabled = !aiRunning,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("triage_c2_receipt_${receipt.lsn}")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run Moderated AI Triage on Flagged Receipt", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun WalMirrorDetailCard(
    wal: WalLineageMirrorState,
    dateFormat: SimpleDateFormat
) {
    val trustColors = LocalTrustColors.current
    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "CRASH-SAFE WRITE-AHEAD LOG ARCHITECTURE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Append-only c2_wal.jsonl (${wal.walFileBytes} B) + atomic tmp->fsync->rename lineage_mirror.json (${wal.mirrorFileBytes} B). Torn tail lines recovered: ${wal.recoveredTornLines}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TelemetryPill(
                    text = if (wal.walChainValid) "WAL CHAIN OK" else "WAL BROKEN",
                    color = if (wal.walChainValid) trustColors.verified else trustColors.tamper
                )
                TelemetryPill(
                    text = if (wal.mirrorFileValid) "MIRROR SHA OK" else "MIRROR DRIFT",
                    color = if (wal.mirrorFileValid) trustColors.verified else trustColors.tamper
                )
                if (wal.lastFsyncEpochMs > 0L) {
                    TelemetryPill(
                        text = dateFormat.format(Date(wal.lastFsyncEpochMs)),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

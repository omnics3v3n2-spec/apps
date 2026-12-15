package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AiInitVerdict
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.PlatformTrack
import com.example.data.model.ProbeStatus
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.TrustAgentUiState

private enum class DbCollectionTab(val path: String, val label: String) {
    TRUSTGATES("trustgates", "TrustGates"),
    FEATURE_FLAGS("feature_flags", "Flags"),
    ENDPOINTS("endpoints", "Endpoints"),
    CONCERNS("concerns", "Concerns"),
    AUDIT_LEDGER("audit_ledger", "Audit Ledger")
}

private data class DbIntegrityCheck(
    val id: String,
    val title: String,
    val detail: String,
    val severity: ConcernSeverity,
    val track: PlatformTrack,
    val passed: Boolean
)

private data class DbDocPreview(
    val id: String,
    val title: String,
    val badge: String,
    val jsonBody: String
)

private fun evaluateDatabaseHealth(uiState: TrustAgentUiState): Pair<Int, List<DbIntegrityCheck>> {
    val checks = mutableListOf<DbIntegrityCheck>()

    // 1. Audit Ledger SHA-256 chain continuity
    val chainReport = uiState.chainReport
    val chainValid = chainReport?.valid ?: true
    checks += DbIntegrityCheck(
        id = "chain_continuity",
        title = "SHA-256 Audit Ledger Chain",
        detail = if (chainValid) {
            "All ${uiState.auditLedger.size} append-only blocks verify cleanly from Genesis."
        } else {
            chainReport.message.ifBlank { "Broken SHA-256 linkage detected in audit_ledger." }
        },
        severity = ConcernSeverity.CRITICAL,
        track = PlatformTrack.ANDROID,
        passed = chainValid
    )

    // 2. TrustGate optimality threshold compliance for sealed gates
    val badSealedGates = uiState.trustGates.filter { it.tamperSealed && !it.meetsThreshold() }
    checks += DbIntegrityCheck(
        id = "sealed_gate_threshold",
        title = "Sealed TrustGate Optimality Invariant",
        detail = if (badSealedGates.isEmpty()) {
            "Every sealed gate meets or exceeds its configured policy threshold."
        } else {
            "${badSealedGates.size} sealed gate(s) sit below threshold: ${badSealedGates.joinToString { it.title }}."
        },
        severity = ConcernSeverity.HIGH,
        track = badSealedGates.firstOrNull()?.trackEnum() ?: PlatformTrack.ANDROID,
        passed = badSealedGates.isEmpty()
    )

    // 3. Referential integrity for linked entities
    val gateIds = uiState.trustGates.map { it.id }.toSet()
    val endpointIds = uiState.endpoints.map { it.id }.toSet()
    val orphanFlags = uiState.featureFlags.filter { it.linkedGateId.isNotBlank() && it.linkedGateId !in gateIds }
    val orphanGates = uiState.trustGates.filter { it.linkedEndpointId.isNotBlank() && it.linkedEndpointId !in endpointIds }
    val refPassed = orphanFlags.isEmpty() && orphanGates.isEmpty()
    checks += DbIntegrityCheck(
        id = "referential_integrity",
        title = "Cross-Collection Reference Integrity",
        detail = if (refPassed) {
            "All feature_flags -> trustgates and trustgates -> endpoints foreign IDs resolve cleanly."
        } else {
            "${orphanFlags.size} flag(s) and ${orphanGates.size} gate(s) reference missing parent documents."
        },
        severity = ConcernSeverity.MEDIUM,
        track = PlatformTrack.CHROMEOS,
        passed = refPassed
    )

    // 4. Endpoint SHA-256 drift & baseline sealing
    val drifted = uiState.endpoints.filter { it.probeStatusEnum() == ProbeStatus.DRIFT_DETECTED }
    val unsealed = uiState.endpoints.filter { it.baselineSha256.isBlank() }
    checks += DbIntegrityCheck(
        id = "endpoint_fingerprints",
        title = "Endpoint SHA-256 Baseline Coverage",
        detail = when {
            drifted.isNotEmpty() -> "${drifted.size} endpoint(s) report TAMPER DRIFT: ${drifted.joinToString { it.name }}."
            unsealed.isNotEmpty() -> "${unsealed.size} endpoint(s) lack a sealed SHA-256 baseline hash."
            else -> "All ${uiState.endpoints.size} registered endpoints match sealed SHA-256 fingerprints."
        },
        severity = if (drifted.isNotEmpty()) ConcernSeverity.CRITICAL else ConcernSeverity.MEDIUM,
        track = drifted.firstOrNull()?.trackEnum() ?: PlatformTrack.EDGEOS,
        passed = drifted.isEmpty() && unsealed.isEmpty()
    )

    // 5. Critical/High open concerns without playbook steps
    val unguidedCritical = uiState.concerns.filter {
        it.statusEnum() != ConcernStatus.CLOSED &&
            (it.severityEnum() == ConcernSeverity.CRITICAL || it.severityEnum() == ConcernSeverity.HIGH) &&
            it.playbookSteps.isEmpty()
    }
    checks += DbIntegrityCheck(
        id = "concern_playbooks",
        title = "High-Severity Playbook Coverage",
        detail = if (unguidedCritical.isEmpty()) {
            "All active Critical/High concerns have actionable remediation playbooks."
        } else {
            "${unguidedCritical.size} high-severity concern(s) have empty playbooks."
        },
        severity = ConcernSeverity.HIGH,
        track = unguidedCritical.firstOrNull()?.trackEnum() ?: PlatformTrack.SERVO,
        passed = unguidedCritical.isEmpty()
    )

    // Compute health score (100 - weighted deductions)
    var score = 100
    checks.filter { !it.passed }.forEach { check ->
        score -= when (check.severity) {
            ConcernSeverity.CRITICAL -> 30
            ConcernSeverity.HIGH -> 18
            ConcernSeverity.MEDIUM -> 10
            ConcernSeverity.LOW -> 5
        }
    }
    return score.coerceIn(0, 100) to checks
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DbAgentScreen(
    uiState: TrustAgentUiState,
    onBack: () -> Unit,
    onRunDbAgentQuery: (String) -> Unit,
    onClearDbAgentError: () -> Unit,
    onVerifyChain: () -> Unit,
    onSealAuditReport: (String) -> Unit,
    onFileConcern: (String, String, ConcernSeverity, PlatformTrack, String) -> Unit,
    onBuildSnapshotJson: () -> Pair<String, String>,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val namedDbId = stringResource(R.string.firestore_database_id)

    var queryInput by remember { mutableStateOf("") }
    var selectedCollection by remember { mutableStateOf(DbCollectionTab.TRUSTGATES) }
    var searchFilter by remember { mutableStateOf("") }
    var expandedDocId by remember { mutableStateOf<String?>(null) }
    var copiedDigestNotice by remember { mutableStateOf<String?>(null) }

    val (healthScore, integrityChecks) = remember(
        uiState.trustGates,
        uiState.featureFlags,
        uiState.endpoints,
        uiState.concerns,
        uiState.auditLedger,
        uiState.chainReport
    ) {
        evaluateDatabaseHealth(uiState)
    }

    val totalDocs = uiState.trustGates.size +
        uiState.featureFlags.size +
        uiState.endpoints.size +
        uiState.concerns.size +
        uiState.auditLedger.size

    val docsInCollection = remember(selectedCollection, searchFilter, uiState) {
        val rawDocs: List<DbDocPreview> = when (selectedCollection) {
            DbCollectionTab.TRUSTGATES -> uiState.trustGates.map { g ->
                DbDocPreview(
                    id = g.id,
                    title = g.title,
                    badge = "${g.platformTrack} • ${g.optimalityScore}/${g.policyThreshold}",
                    jsonBody = """
                        {
                          "id": "${g.id}",
                          "platformTrack": "${g.platformTrack}",
                          "status": "${g.status}",
                          "optimalityScore": ${g.optimalityScore},
                          "policyThreshold": ${g.policyThreshold},
                          "tamperSealed": ${g.tamperSealed},
                          "linkedEndpointId": "${g.linkedEndpointId}"
                        }
                    """.trimIndent()
                )
            }
            DbCollectionTab.FEATURE_FLAGS -> uiState.featureFlags.map { f ->
                DbDocPreview(
                    id = f.id,
                    title = "${f.label} (${f.key})",
                    badge = "${f.platformTrack} • ${f.stage}",
                    jsonBody = """
                        {
                          "id": "${f.id}",
                          "key": "${f.key}",
                          "platformTrack": "${f.platformTrack}",
                          "stage": "${f.stage}",
                          "enabled": ${f.enabled},
                          "killSwitchActive": ${f.killSwitchActive},
                          "linkedGateId": "${f.linkedGateId}"
                        }
                    """.trimIndent()
                )
            }
            DbCollectionTab.ENDPOINTS -> uiState.endpoints.map { e ->
                DbDocPreview(
                    id = e.id,
                    title = e.name,
                    badge = "${e.probeStatus} • ${e.aiInitVerdict}",
                    jsonBody = """
                        {
                          "id": "${e.id}",
                          "url": "${e.url}",
                          "platformTrack": "${e.platformTrack}",
                          "probeStatus": "${e.probeStatus}",
                          "httpStatus": ${e.lastHttpStatus},
                          "latencyMs": ${e.lastLatencyMs},
                          "baselineSha256": "${IntegrityEngine.shortHash(e.baselineSha256)}",
                          "aiInitVerdict": "${e.aiInitVerdict}"
                        }
                    """.trimIndent()
                )
            }
            DbCollectionTab.CONCERNS -> uiState.concerns.map { c ->
                DbDocPreview(
                    id = c.id,
                    title = c.title,
                    badge = "${c.severity} • ${c.status}",
                    jsonBody = """
                        {
                          "id": "${c.id}",
                          "severity": "${c.severity}",
                          "status": "${c.status}",
                          "platformTrack": "${c.platformTrack}",
                          "playbookSteps": ${c.playbookSteps.size},
                          "completedSteps": ${c.completedStepIndices.size},
                          "aiGenerated": ${c.aiGenerated}
                        }
                    """.trimIndent()
                )
            }
            DbCollectionTab.AUDIT_LEDGER -> uiState.auditLedger.map { a ->
                DbDocPreview(
                    id = a.id,
                    title = "#${a.sequenceIndex} • ${a.actionType} (${a.targetLabel})",
                    badge = IntegrityEngine.shortHash(a.entryHash),
                    jsonBody = """
                        {
                          "id": "${a.id}",
                          "sequenceIndex": ${a.sequenceIndex},
                          "actionType": "${a.actionType}",
                          "platformTrack": "${a.platformTrack}",
                          "previousHash": "${IntegrityEngine.shortHash(a.previousHash)}",
                          "entryHash": "${IntegrityEngine.shortHash(a.entryHash)}",
                          "summary": "${a.summary.replace("\"", "'")}"
                        }
                    """.trimIndent()
                )
            }
        }
        val needle = searchFilter.trim()
        if (needle.isBlank()) rawDocs
        else rawDocs.filter {
            it.title.contains(needle, ignoreCase = true) ||
                it.badge.contains(needle, ignoreCase = true) ||
                it.jsonBody.contains(needle, ignoreCase = true)
        }
    }

    val healthColor = when {
        healthScore >= 85 -> trustColors.verified
        healthScore >= 60 -> trustColors.drift
        else -> trustColors.tamper
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Sub-screen navigation header
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, trustColors.hairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("dbagent_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Return to console"
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = "DB Agent",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DB AGENT // DATA GOVERNANCE",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.isOfflineMock) {
                            "Offline Local JSON Engine • Zero API Usage"
                        } else {
                            "Cloud Firestore Named DB • Persistent Disk Cache"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TelemetryPill(
                    text = "HEALTH $healthScore%",
                    color = healthColor
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Database Telemetry Overview Card
            item {
                SovereignCard(highlighted = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GOVERNED DATASTORE TELEMETRY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$totalDocs Live Documents • 5 Collections",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            TelemetryPill(
                                text = if (uiState.isOfflineMock) "LOCAL JSON" else "FIRESTORE",
                                color = if (uiState.isOfflineMock) trustColors.verified else MaterialTheme.colorScheme.primary
                            )
                        }

                        LinearProgressIndicator(
                            progress = { healthScore / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = healthColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "DB ID: ${if (uiState.isOfflineMock) "assets/offline_mock_workspace.json" else namedDbId}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "SCOPE: /users/${uiState.activeUserId.ifBlank { "active" }}/{collection}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "RULES: Zero-trust owner isolation • audit_ledger append-only immutable",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val failedCount = integrityChecks.count { !it.passed }
                                    onSealAuditReport(
                                        "DB Agent schema audit: health=$healthScore%, docs=$totalDocs, failedInvariants=$failedCount."
                                    )
                                },
                                modifier = Modifier.testTag("dbagent_seal_audit_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Seal Audit Block")
                            }

                            OutlinedButton(
                                onClick = onVerifyChain,
                                modifier = Modifier.testTag("dbagent_verify_chain_button")
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verify SHA-256 Chain")
                            }

                            OutlinedButton(
                                onClick = {
                                    val (json, sha) = onBuildSnapshotJson()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Fairchild DB Snapshot", json))
                                    copiedDigestNotice = "Copied JSON snapshot • SHA-256 ${IntegrityEngine.shortHash(sha)}"
                                },
                                modifier = Modifier.testTag("dbagent_copy_snapshot_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy JSON Snapshot")
                            }
                        }

                        if (copiedDigestNotice != null) {
                            Text(
                                text = copiedDigestNotice!!,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = trustColors.verified
                            )
                        }
                    }
                }
            }

            // 2. Moderated AI DB Agent Console
            item {
                SovereignCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "DB Agent Query Advisor",
                            subtitle = if (uiState.isOfflineMock) {
                                "Deterministic local JSON analysis (0 external API calls)"
                            } else {
                                "Structured Gemini governance analysis over live Firestore state"
                            }
                        )

                        OutlinedTextField(
                            value = queryInput,
                            onValueChange = { queryInput = it },
                            label = { Text("Ask DB Agent about schema, drift, or risks") },
                            placeholder = { Text("e.g., Find highest-risk unsealed gates and anomalies") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dbagent_query_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Audit schema & referential risks",
                                "Rank unsealed gates by risk",
                                "Review drift & kill-switch posture",
                                "Plan next patch promotion"
                            ).forEach { preset ->
                                FilterChip(
                                    selected = queryInput == preset,
                                    onClick = {
                                        queryInput = preset
                                        onRunDbAgentQuery(preset)
                                    },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Button(
                            onClick = { onRunDbAgentQuery(queryInput) },
                            enabled = !uiState.dbAgentRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dbagent_run_query_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (uiState.dbAgentRunning) "Analyzing Live Collections..." else "Run DB Agent Analysis")
                        }

                        if (uiState.dbAgentRunning) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                            )
                        }

                        if (uiState.dbAgentError != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = trustColors.tamperContainer,
                                border = BorderStroke(1.dp, trustColors.tamper)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = trustColors.tamper)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = uiState.dbAgentError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = onClearDbAgentError) { Text("Dismiss") }
                                }
                            }
                        }

                        uiState.dbAgentReport?.let { report ->
                            val verdictColor = when (report.verdict) {
                                AiInitVerdict.APPROVED -> trustColors.verified
                                AiInitVerdict.FLAGGED -> trustColors.drift
                                AiInitVerdict.BLOCKED -> trustColors.tamper
                                AiInitVerdict.PENDING -> MaterialTheme.colorScheme.secondary
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.55f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TelemetryPill(text = report.verdict.label, color = verdictColor)
                                        TelemetryPill(text = "RISK ${report.riskScore}/100", color = MaterialTheme.colorScheme.secondary)
                                        TelemetryPill(text = "DB HEALTH ${report.recommendedOptimalityScore}%", color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(
                                        text = "Engine: ${report.sourceLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = report.summary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (report.findings.isNotEmpty()) {
                                        Text(
                                            text = "FINDINGS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        report.findings.forEach { f ->
                                            Text("• $f", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    if (report.remediationSteps.isNotEmpty()) {
                                        Text(
                                            text = "RECOMMENDED ACTIONS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        report.remediationSteps.forEachIndexed { i, step ->
                                            Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Automated Schema & Referential Integrity Checks
            item {
                SectionHeader(
                    title = "Schema & Integrity Invariants",
                    subtitle = "${integrityChecks.count { it.passed }}/${integrityChecks.size} checks passing across active workspace"
                )
            }

            items(integrityChecks, key = { it.id }) { check ->
                val checkColor = if (check.passed) trustColors.verified else when (check.severity) {
                    ConcernSeverity.CRITICAL -> trustColors.tamper
                    else -> trustColors.drift
                }
                SovereignCard(accentBorder = if (check.passed) null else checkColor.copy(alpha = 0.65f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = if (check.passed) "Passed" else "Attention required",
                                tint = checkColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = check.title,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryPill(
                                text = if (check.passed) "PASS" else check.severity.label,
                                color = checkColor
                            )
                        }
                        Text(
                            text = check.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!check.passed) {
                            OutlinedButton(
                                onClick = {
                                    onFileConcern(
                                        "DB Agent: ${check.title}",
                                        check.detail,
                                        check.severity,
                                        check.track,
                                        "Inspect ${check.title} in DB Agent and seal verified state to ledger."
                                    )
                                },
                                modifier = Modifier.testTag("dbagent_remediate_${check.id}")
                            ) {
                                Text("File Remediation Concern")
                            }
                        }
                    }
                }
            }

            // 4. Live Collection Document Inspector
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    title = "Live Collection Inspector",
                    subtitle = "Read-only structured view of /users/{uid}/${selectedCollection.path}"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DbCollectionTab.entries.forEach { tab ->
                            val count = when (tab) {
                                DbCollectionTab.TRUSTGATES -> uiState.trustGates.size
                                DbCollectionTab.FEATURE_FLAGS -> uiState.featureFlags.size
                                DbCollectionTab.ENDPOINTS -> uiState.endpoints.size
                                DbCollectionTab.CONCERNS -> uiState.concerns.size
                                DbCollectionTab.AUDIT_LEDGER -> uiState.auditLedger.size
                            }
                            FilterChip(
                                selected = selectedCollection == tab,
                                onClick = {
                                    selectedCollection = tab
                                    expandedDocId = null
                                },
                                label = { Text("${tab.label} ($count)") },
                                modifier = Modifier.testTag("dbagent_col_${tab.path}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchFilter,
                        onValueChange = { searchFilter = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = { Text("Filter documents by field, track, or ID...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dbagent_doc_search")
                    )
                }
            }

            if (docsInCollection.isEmpty()) {
                item {
                    SovereignCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No matching documents in /${selectedCollection.path}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(docsInCollection, key = { "${selectedCollection.path}_${it.id}" }) { doc ->
                    val expanded = expandedDocId == doc.id
                    SovereignCard(
                        highlighted = expanded,
                        onClick = { expandedDocId = if (expanded) null else doc.id }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "docId: ${doc.id}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TelemetryPill(
                                    text = doc.badge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            AnimatedVisibility(visible = expanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider(color = trustColors.hairline)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = doc.jsonBody,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Normal
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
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
}

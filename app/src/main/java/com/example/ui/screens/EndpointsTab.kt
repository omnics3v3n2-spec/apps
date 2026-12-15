package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AiInitVerdict
import com.example.data.model.PlatformTrack
import com.example.data.model.ProbeStatus
import com.example.data.model.ResearchEndpoint
import com.example.data.services.GeofenceSentinelBus
import com.example.ui.components.PlatformTrackBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.TrustAgentUiState

@Composable
fun EndpointsTab(
    uiState: TrustAgentUiState,
    strictModeratedAiInit: Boolean,
    onProbeEndpoint: (ResearchEndpoint, Boolean) -> Unit,
    onSweepAllEndpoints: () -> Unit,
    onRollbackBaseline: (ResearchEndpoint) -> Unit,
    onRunModeratedAiInit: (ResearchEndpoint) -> Unit,
    onAddEndpoint: (String, String, PlatformTrack) -> Unit,
    onImportManifest: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val geofenceSnapshot by GeofenceSentinelBus.snapshot.collectAsStateWithLifecycle()
    val adminRestricted = geofenceSnapshot.isAdminActionRestricted

    var sandboxTarget by remember { mutableStateOf<ResearchEndpoint?>(null) }
    var overridePromptTarget by remember { mutableStateOf<ResearchEndpoint?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showManifestDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Research Endpoints & Sandbox",
                subtitle = if (uiState.isOfflineMock) {
                    "Offline Mock Mode: probes & AI pre-flight read local JSON (0 network calls)"
                } else {
                    "Live HTTPS SHA-256 drift probes & policy-gated WebView sandbox"
                },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showManifestDialog = true },
                            modifier = Modifier.testTag("import_manifest_button"),
                            border = BorderStroke(
                                1.dp,
                                if (adminRestricted) trustColors.tamper.copy(alpha = 0.65f) else trustColors.hairline
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (adminRestricted) Icons.Rounded.LocationOff else Icons.Rounded.DataObject,
                                contentDescription = null,
                                tint = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (adminRestricted) "Zone Locked" else "JSON",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (adminRestricted) trustColors.tamper else MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("add_endpoint_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            )
        }

        // Interactive Endpoint Drift Telemetry Monitor (Recharts-style native Compose chart)
        item {
            EndpointDriftTelemetryMonitor(
                endpoints = uiState.endpoints,
                samples = uiState.endpointDriftHistory,
                isSweepRunning = uiState.isEndpointSweepRunning,
                onSweepAllEndpoints = onSweepAllEndpoints,
                onRollbackBaseline = onRollbackBaseline
            )
        }

        items(uiState.endpoints, key = { it.id }) { ep ->
            val isProbing = uiState.activeProbeEndpointId == ep.id
            val probeStatus = ep.probeStatusEnum()
            val probeColor = when (probeStatus) {
                ProbeStatus.VERIFIED -> trustColors.verified
                ProbeStatus.DRIFT_DETECTED, ProbeStatus.ERROR -> trustColors.tamper
                ProbeStatus.UNPROBED -> MaterialTheme.colorScheme.secondary
            }
            val aiVerdict = ep.aiVerdictEnum()
            val verdictColor = when (aiVerdict) {
                AiInitVerdict.APPROVED -> trustColors.verified
                AiInitVerdict.FLAGGED -> trustColors.drift
                AiInitVerdict.BLOCKED -> trustColors.tamper
                AiInitVerdict.PENDING -> MaterialTheme.colorScheme.secondary
            }

            SovereignCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("endpoint_card_${ep.id}"),
                accentBorder = if (probeStatus == ProbeStatus.DRIFT_DETECTED) trustColors.tamper else null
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PlatformTrackBadge(ep.trackEnum())
                            TelemetryPill(text = probeStatus.label, color = probeColor)
                        }
                        TelemetryPill(text = "AI: ${aiVerdict.label}", color = verdictColor)
                    }

                    Column {
                        Text(
                            text = ep.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = ep.url,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Telemetry Box
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, trustColors.hairline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "HTTP ${if (ep.lastHttpStatus > 0) ep.lastHttpStatus else "--"} • ${ep.lastLatencyMs} ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (ep.baselineSha256.isNotBlank() && ep.lastObservedSha256.isNotBlank()) {
                                    Text(
                                        text = if (ep.baselineSha256 == ep.lastObservedSha256) "HASH MATCH" else "HASH DIVERGED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ep.baselineSha256 == ep.lastObservedSha256) trustColors.verified else trustColors.tamper
                                    )
                                }
                            }
                            Text(
                                text = "BASE: ${ep.baselineSha256.ifBlank { "UNSEALED" }.let(IntegrityEngine::shortHash)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "OBSV: ${ep.lastObservedSha256.ifBlank { "UNPROBED" }.let(IntegrityEngine::shortHash)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (probeStatus == ProbeStatus.DRIFT_DETECTED) trustColors.tamper else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (ep.aiInitSummary.isNotBlank()) {
                        Text(
                            text = ep.aiInitSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Primary Actions Row 1: Probe & AI Init
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onProbeEndpoint(ep, false) },
                            enabled = !isProbing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("probe_endpoint_${ep.id}")
                        ) {
                            if (isProbing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (uiState.isOfflineMock) "Mock Probe" else "Probe SHA-256", style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = { onRunModeratedAiInit(ep) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_init_endpoint_${ep.id}"),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI Init", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    // Secondary Actions Row 2: Re-Seal Baseline, Gated Sandbox, External Browser
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (probeStatus == ProbeStatus.DRIFT_DETECTED) {
                            OutlinedButton(
                                onClick = { onProbeEndpoint(ep, true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Re-Seal", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (strictModeratedAiInit && aiVerdict != AiInitVerdict.APPROVED) {
                                    overridePromptTarget = ep
                                } else {
                                    sandboxTarget = ep
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_sandbox_${ep.id}")
                        ) {
                            Icon(Icons.Rounded.Web, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sandbox", style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ep.url))
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.testTag("open_external_${ep.id}")
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open in external browser", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        item { SovereignBrailleFooter() }
    }

    // Strict Moderated AI Init Policy Gate Dialog
    overridePromptTarget?.let { ep ->
        AlertDialog(
            onDismissRequest = { overridePromptTarget = null },
            icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = trustColors.drift) },
            title = { Text("Moderated AI Pre-Flight Required") },
            text = {
                Text(
                    text = "'${ep.name}' has verdict '${ep.aiVerdictEnum().label}'. Strict Moderated AI Init recommends running AI Init first, or you can proceed with an explicit audited override.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRunModeratedAiInit(ep)
                    overridePromptTarget = null
                }) { Text("Run AI Init") }
            },
            dismissButton = {
                TextButton(onClick = {
                    sandboxTarget = ep
                    overridePromptTarget = null
                }) { Text("Audited Override") }
            }
        )
    }

    // Policy-Gated WebView Sandbox (or Offline Mock Sandbox Preview)
    sandboxTarget?.let { ep ->
        PolicyGatedSandboxDialog(
            endpoint = ep,
            isOfflineMock = uiState.isOfflineMock,
            onDismiss = { sandboxTarget = null }
        )
    }

    if (showAddDialog) {
        AddEndpointDialog(
            onAdd = { name, url, track ->
                onAddEndpoint(name, url, track)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showManifestDialog) {
        ManifestImportDialog(
            onImport = { raw ->
                onImportManifest(raw)
                showManifestDialog = false
            },
            onDismiss = { showManifestDialog = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PolicyGatedSandboxDialog(
    endpoint: ResearchEndpoint,
    isOfflineMock: Boolean,
    onDismiss: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val allowedHost = remember(endpoint.url) { Uri.parse(endpoint.url).host.orEmpty() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "POLICY-GATED SANDBOX // $allowedHost",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "HTTPS Host-Allowlisted • Verdict: ${endpoint.aiVerdictEnum().label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close sandbox")
                    }
                }
                HorizontalDivider(color = trustColors.hairline)

                if (isOfflineMock) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        SovereignCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TelemetryPill(text = "OFFLINE MOCK SANDBOX • 0 NETWORK REQUESTS", color = trustColors.verified)
                                Text(
                                    text = endpoint.name,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Target Origin: ${endpoint.url}\n" +
                                        "Sealed Baseline: ${IntegrityEngine.shortHash(endpoint.baselineSha256)}\n" +
                                        "Observed Digest: ${IntegrityEngine.shortHash(endpoint.lastObservedSha256)}\n" +
                                        "AI Pre-Flight: ${endpoint.aiInitSummary}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Live WebView network loading is suppressed while Offline Mock Mode is enabled in Settings so zero external API or HTTP requests occur.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val uri = request?.url ?: return true
                                        val isHttps = uri.scheme.equals("https", ignoreCase = true)
                                        val sameHost = uri.host.equals(allowedHost, ignoreCase = true)
                                        return !(isHttps && sameHost)
                                    }
                                }
                                loadUrl(endpoint.url)
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEndpointDialog(
    onAdd: (String, String, PlatformTrack) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var track by remember { mutableStateOf(PlatformTrack.ANDROID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Research Endpoint") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Endpoint Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformTrack.entries.forEach { t ->
                        FilterChip(selected = track == t, onClick = { track = t }, label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, track) },
                enabled = name.isNotBlank() && url.startsWith("https://") && url.length > 10
            ) { Text("Register") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ManifestImportDialog(
    onImport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sampleJson = remember {
        """
        {
          "trustgates": [
            {
              "title": "Servo Isolated IPC Gate",
              "description": "Blocks cross-origin memory leaks in Servo frames.",
              "platformTrack": "SERVO",
              "optimalityScore": 92,
              "policyThreshold": 85
            }
          ],
          "feature_flags": [
            {
              "key": "fairchild.servo.ipc_strict",
              "label": "Servo Strict IPC",
              "platformTrack": "SERVO",
              "stage": "CANARY",
              "enabled": true
            }
          ]
        }
        """.trimIndent()
    }
    var rawJson by remember { mutableStateOf(sampleJson) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import JSON Governance Manifest") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste JSON defining 'trustgates', 'feature_flags', or 'concerns' to materialize them with a SHA-256 audit entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    textStyle = MaterialTheme.typography.labelSmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawJson) },
                enabled = rawJson.isNotBlank(),
                modifier = Modifier.testTag("confirm_manifest_import_button")
            ) { Text("Import Manifest") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

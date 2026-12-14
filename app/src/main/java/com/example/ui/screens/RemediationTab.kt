package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.PlatformTrack
import com.example.data.model.RemediationConcern
import com.example.ui.components.PlatformTrackBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.TrustAgentUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemediationTab(
    uiState: TrustAgentUiState,
    onToggleStep: (RemediationConcern, Int) -> Unit,
    onGenerateAiPlaybook: (RemediationConcern) -> Unit,
    onTransitionStatus: (RemediationConcern, ConcernStatus) -> Unit,
    onCreateConcern: (String, String, ConcernSeverity, PlatformTrack, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    var severityFilter by remember { mutableStateOf<ConcernSeverity?>(null) }
    var expandedId by remember { mutableStateOf<String?>(uiState.concerns.firstOrNull()?.id) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = remember(uiState.concerns, severityFilter) {
        if (severityFilter == null) uiState.concerns
        else uiState.concerns.filter { it.severityEnum() == severityFilter }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Remediation & AI Playbooks",
                subtitle = "Track nonoptimal concerns and execute interactive remediation checklists",
                trailing = {
                    OutlinedButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("add_concern_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Concern", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = severityFilter == null,
                    onClick = { severityFilter = null },
                    label = { Text("All", style = MaterialTheme.typography.labelSmall) }
                )
                ConcernSeverity.entries.forEach { sev ->
                    FilterChip(
                        selected = severityFilter == sev,
                        onClick = { severityFilter = sev },
                        label = { Text(sev.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { concern ->
            val isExpanded = expandedId == concern.id
            val severity = concern.severityEnum()
            val status = concern.statusEnum()
            val isClosed = status == ConcernStatus.CLOSED
            val sevColor = when (severity) {
                ConcernSeverity.CRITICAL -> trustColors.tamper
                ConcernSeverity.HIGH -> trustColors.drift
                ConcernSeverity.MEDIUM -> MaterialTheme.colorScheme.primary
                ConcernSeverity.LOW -> trustColors.verified
            }

            SovereignCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("concern_card_${concern.id}"),
                accentBorder = if (severity == ConcernSeverity.CRITICAL && !isClosed) trustColors.tamper else null,
                onClick = { expandedId = if (isExpanded) null else concern.id }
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
                            TelemetryPill(text = severity.label, color = sevColor)
                            PlatformTrackBadge(concern.trackEnum())
                            TelemetryPill(
                                text = status.label,
                                color = if (isClosed || status == ConcernStatus.VERIFIED) trustColors.verified else MaterialTheme.colorScheme.secondary
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle concern details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = concern.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = concern.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "PLAYBOOK PROGRESS: ${concern.completedStepIndices.size} / ${concern.playbookSteps.size} STEPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    AnimatedVisibility(visible = isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = trustColors.hairline)

                            if (concern.playbookSteps.isEmpty()) {
                                Text(
                                    text = "No playbook steps yet. Generate structured steps below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                concern.playbookSteps.forEachIndexed { idx, stepText ->
                                    val checked = concern.completedStepIndices.contains(idx.toLong())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isClosed) { onToggleStep(concern, idx) }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = if (isClosed) null else { _ -> onToggleStep(concern, idx) },
                                            modifier = Modifier.testTag("concern_step_${concern.id}_$idx")
                                        )
                                        Text(
                                            text = stepText,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            if (isClosed) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = trustColors.verified, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "CLOSED (TERMINAL SEALED IN AUDIT LEDGER)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = trustColors.verified
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onGenerateAiPlaybook(concern) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("generate_playbook_${concern.id}"),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (uiState.isOfflineMock) "Mock Playbook" else "AI Playbook",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }

                                    Button(
                                        onClick = { onTransitionStatus(concern, ConcernStatus.CLOSED) },
                                        modifier = Modifier.testTag("close_concern_${concern.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Close & Seal", style = MaterialTheme.typography.labelSmall)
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

    if (showCreateDialog) {
        CreateConcernDialog(
            onCreate = { title, summary, sev, track, step ->
                onCreateConcern(title, summary, sev, track, step)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateConcernDialog(
    onCreate: (String, String, ConcernSeverity, PlatformTrack, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var initialStep by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(ConcernSeverity.HIGH) }
    var track by remember { mutableStateOf(PlatformTrack.ANDROID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Track Remediation Concern") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Concern Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Risk Summary") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = initialStep, onValueChange = { initialStep = it }, label = { Text("First Playbook Step (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConcernSeverity.entries.forEach { s ->
                        FilterChip(selected = severity == s, onClick = { severity = s }, label = { Text(s.label, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformTrack.entries.forEach { t ->
                        FilterChip(selected = track == t, onClick = { track = t }, label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title, summary, severity, track, initialStep) }, enabled = title.isNotBlank()) {
                Text("File Concern")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

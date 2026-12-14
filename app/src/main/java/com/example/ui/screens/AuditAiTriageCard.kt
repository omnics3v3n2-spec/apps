package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AiInitVerdict
import com.example.data.model.AuditLogTriageReport
import com.example.data.model.FlaggedEventRecommendation
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.AuditTriageScope

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AuditAiTriageCard(
    report: AuditLogTriageReport?,
    running: Boolean,
    error: String?,
    flaggedEventsCount: Int,
    isOfflineMock: Boolean,
    onAnalyzeAll: (AuditTriageScope) -> Unit,
    onCreateConcern: (FlaggedEventRecommendation) -> Unit,
    onSealReport: () -> Unit,
    onClearError: () -> Unit,
    onDismissReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    var selectedScope by rememberSaveable { mutableStateOf(AuditTriageScope.ALL_EVENTS) }
    var filedRefs by remember(report) { mutableStateOf<Set<String>>(emptySet()) }

    val headerAccent = when {
        report?.overallVerdict == AiInitVerdict.BLOCKED -> trustColors.tamper
        report?.overallVerdict == AiInitVerdict.FLAGGED -> trustColors.drift
        report?.overallVerdict == AiInitVerdict.APPROVED -> trustColors.verified
        flaggedEventsCount > 0 -> trustColors.drift
        else -> MaterialTheme.colorScheme.primary
    }

    SovereignCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("audit_ai_triage_card"),
        accentBorder = if (report != null || error != null) headerAccent else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Firebase AI Audit Triage",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = if (isOfflineMock) {
                                "OFFLINE AUDIT AI // MODERATED TRIAGE"
                            } else {
                                "FIREBASE AI // AUDIT LOG TRIAGE"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Analyze SHA-256 ledger & C2 WAL receipts for flagged security events",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                TelemetryPill(
                    text = if (flaggedEventsCount > 0) "$flaggedEventsCount FLAGGED" else "CLEAN",
                    color = if (flaggedEventsCount > 0) trustColors.drift else trustColors.verified
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AuditTriageScope.entries.forEach { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = { selectedScope = scope },
                        enabled = !running,
                        label = {
                            Text(
                                text = scope.chipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("audit_ai_scope_${scope.name.lowercase()}")
                    )
                }
            }

            Button(
                onClick = { onAnalyzeAll(selectedScope) },
                enabled = !running,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audit_ai_analyze_button"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Running Moderated AI Audit Sweep…", style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Analyze Audit Logs (${selectedScope.chipLabel})", style = MaterialTheme.typography.labelMedium)
                }
            }

            AnimatedVisibility(visible = error != null) {
                if (error != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = trustColors.tamperContainer,
                        border = BorderStroke(1.dp, trustColors.tamper),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audit_ai_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Audit AI Error",
                                tint = trustColors.tamper,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onAnalyzeAll(selectedScope) },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("audit_ai_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry analysis", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = onClearError,
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("audit_ai_clear_error_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = report != null) {
                if (report != null) {
                    val verdictColor = when (report.overallVerdict) {
                        AiInitVerdict.APPROVED -> trustColors.verified
                        AiInitVerdict.FLAGGED -> trustColors.drift
                        AiInitVerdict.BLOCKED -> trustColors.tamper
                        AiInitVerdict.PENDING -> MaterialTheme.colorScheme.secondary
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = trustColors.hairline)

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TelemetryPill(text = report.overallVerdict.label, color = verdictColor)
                            TelemetryPill(text = "RISK ${report.riskScore}/100", color = verdictColor)
                            TelemetryPill(text = report.sourceLabel, color = MaterialTheme.colorScheme.primary)
                            TelemetryPill(
                                text = "${report.analyzedLedgerCount} BLK • ${report.analyzedWalCount} WAL",
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Text(
                            text = "SCOPE: ${report.scopeLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (report.flaggedEvents.isNotEmpty()) {
                            Text(
                                text = "FLAGGED SECURITY EVENTS (${report.flaggedEvents.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            report.flaggedEvents.forEachIndexed { idx, rec ->
                                val key = "${idx}_${rec.eventRef}"
                                val alreadyFiled = key in filedRefs
                                FlaggedEventRecommendationCard(
                                    index = idx,
                                    rec = rec,
                                    alreadyFiled = alreadyFiled,
                                    onCreateConcern = {
                                        filedRefs = filedRefs + key
                                        onCreateConcern(rec)
                                    }
                                )
                            }
                        }

                        if (report.globalRecommendations.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, trustColors.hairline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "MODERATED HARDENING RECOMMENDATIONS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    report.globalRecommendations.forEachIndexed { i, step ->
                                        Text(
                                            text = "${i + 1}. $step",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSealReport,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("audit_ai_seal_button"),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Seal Triage to Ledger",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onDismissReport,
                                modifier = Modifier.testTag("audit_ai_dismiss_button")
                            ) {
                                Text("Dismiss", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlaggedEventRecommendationCard(
    index: Int,
    rec: FlaggedEventRecommendation,
    alreadyFiled: Boolean,
    onCreateConcern: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val actionColor: Color = when (rec.moderationAction.uppercase()) {
        "QUARANTINE" -> trustColors.tamper
        "HOLD_PROMOTION", "REMEDIATE" -> trustColors.drift
        "CLEAR" -> trustColors.verified
        else -> MaterialTheme.colorScheme.primary
    }
    val severityColor: Color = when (rec.severity.uppercase()) {
        "CRITICAL" -> trustColors.tamper
        "HIGH" -> trustColors.drift
        "MEDIUM" -> MaterialTheme.colorScheme.primary
        else -> trustColors.verified
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, actionColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audit_ai_flagged_event_$index")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TelemetryPill(text = rec.moderationAction, color = actionColor)
                TelemetryPill(text = rec.severity, color = severityColor)
                TelemetryPill(text = rec.platformTrack, color = MaterialTheme.colorScheme.secondary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GppMaybe,
                    contentDescription = "Flagged security event",
                    tint = actionColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = rec.eventTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "REF: ${rec.eventRef}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = rec.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            rec.recommendedSteps.forEachIndexed { sIdx, step ->
                Text(
                    text = "  ${sIdx + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            OutlinedButton(
                onClick = onCreateConcern,
                enabled = !alreadyFiled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audit_ai_file_concern_$index"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                border = BorderStroke(
                    1.dp,
                    if (alreadyFiled) trustColors.verified.copy(alpha = 0.6f) else actionColor.copy(alpha = 0.6f)
                )
            ) {
                Icon(
                    imageVector = if (alreadyFiled) Icons.Rounded.CheckCircle else Icons.Rounded.AddAlert,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = if (alreadyFiled) trustColors.verified else actionColor
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (alreadyFiled) "Remediation Concern Filed" else "File Remediation Concern",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

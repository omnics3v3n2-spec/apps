package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ConcernSeverity
import com.example.data.model.PlatformTrack
import com.example.data.services.SentinelObservedEvent
import com.example.data.services.SentinelServiceRuntimeState
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SystemAccessibilityMonitorCard(
    runtimeState: SentinelServiceRuntimeState,
    osAccessibilityEnabled: Boolean,
    onRunInAppScan: () -> Unit,
    onClearEvents: () -> Unit,
    onSealServiceTelemetry: (String) -> Unit,
    onFileAnomalyConcern: (title: String, summary: String, severity: ConcernSeverity, track: PlatformTrack, step: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val (statusLabel, statusColor) = when {
        runtimeState.totalAnomaliesDetected > 0 -> "FINDINGS LOGGED" to trustColors.drift
        osAccessibilityEnabled -> "OS A11Y ACTIVE" to trustColors.verified
        else -> "IN-APP GUARD READY" to trustColors.verified
    }

    SovereignCard(
        highlighted = true,
        accentBorder = statusColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sentinel_system_service_card")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = "In-app accessibility monitor status",
                        tint = statusColor,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "IN-APP ACCESSIBILITY TREE MONITOR",
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor
                    )
                }
                TelemetryPill(text = statusLabel, color = statusColor)
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, trustColors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = "On-device privacy guard",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Zero-Permission Privacy Guard: Audits Fairchild Protiot's own active Compose/View hierarchy strictly in-app for unlabeled controls and <48dp touch targets without accessing other apps or system accessibility privileges.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ServiceKpiChip(
                    label = "SCANS",
                    value = runtimeState.totalEventsObserved.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                ServiceKpiChip(
                    label = "UNLABELED",
                    value = runtimeState.lastWindowUnlabeledNodes.toString(),
                    accent = if (runtimeState.lastWindowUnlabeledNodes > 0) trustColors.drift else trustColors.verified,
                    modifier = Modifier.weight(1f)
                )
                ServiceKpiChip(
                    label = "<48DP",
                    value = runtimeState.lastWindowSmallTargets.toString(),
                    accent = if (runtimeState.lastWindowSmallTargets > 0) trustColors.drift else trustColors.verified,
                    modifier = Modifier.weight(1f)
                )
                ServiceKpiChip(
                    label = "ANOMALIES",
                    value = runtimeState.totalAnomaliesDetected.toString(),
                    accent = if (runtimeState.totalAnomaliesDetected > 0) trustColors.tamper else trustColors.verified,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SCOPE: ${runtimeState.activePackageName}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (runtimeState.recentEvents.isNotEmpty()) {
                    TextButton(
                        onClick = onClearEvents,
                        modifier = Modifier.testTag("sentinel_clear_events_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear observed events",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunInAppScan,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sentinel_scan_tree_button")
                ) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Active Screen", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sentinel_enable_service_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("OS Accessibility", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (runtimeState.recentEvents.isNotEmpty()) {
                HorizontalDivider(color = trustColors.hairline)
                Text(
                    text = "RECENT IN-APP AUDIT SCANS (${runtimeState.recentEvents.size})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    runtimeState.recentEvents.take(6).forEach { event ->
                        ObservedEventRow(
                            event = event,
                            timestamp = timeFormatter.format(Date(event.timestampMs))
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val summary = "In-App Accessibility Hygiene Telemetry • Scans=${runtimeState.totalEventsObserved} • " +
                            "Scope=${runtimeState.activePackageName} • Unlabeled=${runtimeState.lastWindowUnlabeledNodes} • " +
                            "SmallTargets=${runtimeState.lastWindowSmallTargets} • Anomalies=${runtimeState.totalAnomaliesDetected}"
                        onSealServiceTelemetry(summary)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sentinel_seal_service_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Seal Hygiene Telemetry", style = MaterialTheme.typography.labelSmall)
                }

                if (runtimeState.totalAnomaliesDetected > 0) {
                    OutlinedButton(
                        onClick = {
                            onFileAnomalyConcern(
                                "Accessibility Tree Hygiene Anomaly (${runtimeState.activePackageName})",
                                "In-App Accessibility Sentinel detected ${runtimeState.totalAnomaliesDetected} anomaly scan(s) with ${runtimeState.lastWindowUnlabeledNodes} unlabeled clickable node(s) and ${runtimeState.lastWindowSmallTargets} <48dp target(s).",
                                ConcernSeverity.HIGH,
                                PlatformTrack.ANDROID,
                                "Inspect interactive controls to assign TalkBack contentDescription labels and enforce >=48dp touch targets."
                            )
                        },
                        border = BorderStroke(1.dp, trustColors.tamper.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sentinel_file_service_concern_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddAlert,
                            contentDescription = null,
                            tint = trustColors.tamper,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("File Anomaly", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceKpiChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, trustColors.hairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ObservedEventRow(
    event: SentinelObservedEvent,
    timestamp: String
) {
    val trustColors = LocalTrustColors.current
    val borderColor = if (event.isAnomaly) trustColors.tamper.copy(alpha = 0.6f) else trustColors.hairline
    val badgeColor = if (event.isAnomaly) trustColors.tamper else MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sentinel_event_${event.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${event.eventTypeLabel} • ${event.packageName}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    ),
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timestamp,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = event.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

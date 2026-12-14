package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WarRoomScenarioResult
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors

/**
 * AI War-Room Scenario Generator card embedded in the iWar Vector Siege visualizer.
 * Synthesizes custom attack drills from live TrustGates, endpoint drift telemetry,
 * and open Remediation Concerns, with one-tap deployment onto the live radar.
 */
@Composable
internal fun WarRoomAiScenarioCard(
    scenario: WarRoomScenarioResult?,
    running: Boolean,
    error: String?,
    isOfflineMock: Boolean,
    onGenerateScenario: () -> Unit,
    onDeployToRadar: (WarRoomScenarioResult) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current

    SovereignCard(
        highlighted = scenario != null,
        accentBorder = if (scenario != null) MaterialTheme.colorScheme.primary else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("iwar_war_room_ai_card")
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
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI War-Room Scenario Generator",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
                        Text(
                            text = "AI WAR-ROOM SCENARIO SYNTHESIZER",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isOfflineMock) {
                                "Offline Mock AI • Maps live drift & concerns to radar drills"
                            } else {
                                "Firebase AI • Synthesizes custom siege vectors from live posture"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (scenario != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss war-room scenario",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (error != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = trustColors.tamperContainer,
                    border = BorderStroke(1.dp, trustColors.tamper),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (scenario != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = scenario.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryPill(
                                text = "${scenario.targetTrack} • ${"%.1fx".format(scenario.recommendedIntensity)}",
                                color = trustColors.tamper
                            )
                        }
                        Text(
                            text = scenario.threatBrief,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        scenario.defenseDirectives.forEachIndexed { idx, dir ->
                            Text(
                                text = "${idx + 1}. $dir",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "SOURCE: ${scenario.sourceLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onGenerateScenario,
                    enabled = !running,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iwar_generate_ai_scenario_button")
                ) {
                    if (running) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (running) "Synthesizing…" else "Synthesize AI Drill",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                if (scenario != null) {
                    Button(
                        onClick = { onDeployToRadar(scenario) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = trustColors.tamper,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("iwar_deploy_ai_scenario_button")
                    ) {
                        Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Deploy to Radar", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AiInitVerdict
import com.example.data.model.AiTriageResult
import com.example.data.model.PlatformTrack
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.AiTaskState

@Composable
fun SovereignCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val borderColor = accentBorder ?: if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        LocalTrustColors.current.hairline
    }
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
            tonalElevation = if (highlighted) 3.dp else 1.dp,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            color = containerColor,
            border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
            tonalElevation = if (highlighted) 3.dp else 1.dp,
            content = content
        )
    }
}

@Composable
fun TelemetryPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlatformTrackBadge(track: PlatformTrack, modifier: Modifier = Modifier) {
    val color = LocalTrustColors.current.trackColor(track)
    TelemetryPill(text = track.displayName, color = color, modifier = modifier)
}

@Composable
fun OptimalityMeter(
    score: Long,
    threshold: Long,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    val meets = score >= threshold
    val barColor = when {
        score >= threshold + 6 -> trustColors.verified
        meets -> MaterialTheme.colorScheme.primary
        score >= threshold - 12 -> trustColors.drift
        else -> trustColors.tamper
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OPTIMALITY $score / 100",
                style = MaterialTheme.typography.labelMedium,
                color = barColor
            )
            Text(
                text = "MIN THRESHOLD $threshold",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (score.coerceIn(0L, 100L) / 100f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
fun AiTaskBanner(
    aiTaskState: AiTaskState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    when (aiTaskState) {
        AiTaskState.Idle -> Unit
        is AiTaskState.Running -> {
            val transition = rememberInfiniteTransition(label = "ai_shimmer")
            val shimmerPhase by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "shimmer_phase"
            )
            val gold = MaterialTheme.colorScheme.primary
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("ai_running_banner"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, gold.copy(alpha = 0.4f + shimmerPhase * 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    gold.copy(alpha = 0.08f + shimmerPhase * 0.08f),
                                    Color.Transparent,
                                    trustColors.verified.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI triage running",
                        tint = gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = aiTaskState.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = gold
                        )
                    }
                }
            }
        }
        is AiTaskState.Error -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("ai_error_banner"),
                shape = MaterialTheme.shapes.medium,
                color = trustColors.tamperContainer,
                border = BorderStroke(1.dp, trustColors.tamper)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "AI error",
                        tint = trustColors.tamper
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = aiTaskState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
        is AiTaskState.ResultReady -> {
            AiTriageResultDialog(
                targetTitle = aiTaskState.targetTitle,
                result = aiTaskState.result,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
fun AiTriageResultDialog(
    targetTitle: String,
    result: AiTriageResult,
    onDismiss: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val verdictColor = when (result.verdict) {
        AiInitVerdict.APPROVED -> trustColors.verified
        AiInitVerdict.FLAGGED -> trustColors.drift
        AiInitVerdict.BLOCKED -> trustColors.tamper
        AiInitVerdict.PENDING -> MaterialTheme.colorScheme.secondary
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = when (result.verdict) {
                    AiInitVerdict.APPROVED -> Icons.Rounded.CheckCircle
                    AiInitVerdict.FLAGGED -> Icons.Rounded.WarningAmber
                    else -> Icons.Rounded.ErrorOutline
                },
                contentDescription = "AI verdict icon",
                tint = verdictColor
            )
        },
        title = {
            Column {
                Text(
                    text = "Moderated AI Triage",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = targetTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryPill(text = result.verdict.label, color = verdictColor)
                    TelemetryPill(text = "RISK ${result.riskScore}/100", color = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    text = "Engine: ${result.sourceLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (result.findings.isNotEmpty()) {
                    Text(
                        text = "FINDINGS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    result.findings.forEach { finding ->
                        Text(
                            text = "• $finding",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (result.remediationSteps.isNotEmpty()) {
                    Text(
                        text = "REMEDIATION PLAYBOOK",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    result.remediationSteps.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_ai_result_button")
            ) {
                Text("Acknowledge")
            }
        }
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun SealStatusDot(sealed: Boolean, modifier: Modifier = Modifier) {
    val trustColors = LocalTrustColors.current
    val color = if (sealed) trustColors.verified else trustColors.drift
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (sealed) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            contentDescription = if (sealed) "Sealed" else "Unlocked",
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
fun SovereignBrailleFooter(modifier: Modifier = Modifier) {
    val seal = IntegrityEngine.toBrailleSeal("fairchild gatetrust")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "◈ $seal ◈",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        )
        Text(
            text = "TRUST_NEVER_BROKEN // GOLDEN FAIRCHILD SOVEREIGN CONSOLE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
        )
    }
}

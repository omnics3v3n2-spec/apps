package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.EndpointDriftSample
import com.example.data.model.ProbeStatus
import com.example.data.model.ResearchEndpoint
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive multi-series Endpoint Drift Telemetry Monitor (native Jetpack Compose).
 * Supports touch/drag crosshair scrubbing, latency + drift risk + HTTP status overlays,
 * SLA threshold reference line, endpoint filtering, Sweep All probes, and baseline rollback.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndpointDriftTelemetryMonitor(
    endpoints: List<ResearchEndpoint>,
    samples: List<EndpointDriftSample>,
    isSweepRunning: Boolean,
    onSweepAllEndpoints: () -> Unit,
    onRollbackBaseline: (ResearchEndpoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    var selectedEndpointId by remember { mutableStateOf<String?>(null) }
    var showLatencySeries by remember { mutableStateOf(true) }
    var showDriftSeries by remember { mutableStateOf(true) }
    var showHttpMarkers by remember { mutableStateOf(true) }

    val filteredSamples = remember(samples, selectedEndpointId) {
        val list = if (selectedEndpointId == null) {
            samples
        } else {
            samples.filter { it.endpointId == selectedEndpointId }
        }
        list.takeLast(24)
    }

    var scrubbedIndex by remember(filteredSamples.size, selectedEndpointId) {
        mutableIntStateOf((filteredSamples.size - 1).coerceAtLeast(0))
    }
    val activeSample = filteredSamples.getOrNull(scrubbedIndex)

    val driftCount = remember(filteredSamples) {
        filteredSamples.count { it.status == ProbeStatus.DRIFT_DETECTED || it.status == ProbeStatus.ERROR }
    }
    val avgLatencyMs = remember(filteredSamples) {
        if (filteredSamples.isEmpty()) 0L else filteredSamples.map { it.latencyMs }.average().roundToInt().toLong()
    }
    val maxLatencyMs = remember(filteredSamples) {
        (filteredSamples.maxOfOrNull { it.latencyMs } ?: 300L).coerceAtLeast(300L)
    }

    val rollbackCandidate = remember(endpoints, selectedEndpointId) {
        val pool = if (selectedEndpointId == null) endpoints else endpoints.filter { it.id == selectedEndpointId }
        pool.firstOrNull { it.probeStatusEnum() == ProbeStatus.DRIFT_DETECTED }
    }

    SovereignCard(
        highlighted = driftCount > 0,
        accentBorder = if (driftCount > 0) trustColors.tamper else MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .testTag("endpoint_drift_telemetry_monitor")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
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
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = "Drift telemetry monitor",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "LIVE ENDPOINT DRIFT TELEMETRY",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Touch or drag chart to scrub SHA-256 probes & latency",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TelemetryPill(
                    text = if (driftCount == 0) "0 DRIFT" else "$driftCount DRIFT",
                    color = if (driftCount == 0) trustColors.verified else trustColors.tamper
                )
            }

            // Endpoint Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedEndpointId == null,
                    onClick = { selectedEndpointId = null },
                    label = { Text("All (${samples.size})", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("telemetry_filter_all")
                )
                endpoints.forEach { ep ->
                    FilterChip(
                        selected = selectedEndpointId == ep.id,
                        onClick = { selectedEndpointId = ep.id },
                        label = {
                            Text(
                                text = ep.name.take(18),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("telemetry_filter_${ep.id}")
                    )
                }
            }

            // Series Layer Toggles + KPI Strip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = showLatencySeries,
                    onClick = { showLatencySeries = !showLatencySeries },
                    label = { Text("Latency (${avgLatencyMs}ms avg)", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = showDriftSeries,
                    onClick = { showDriftSeries = !showDriftSeries },
                    label = { Text("Drift Score", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = showHttpMarkers,
                    onClick = { showHttpMarkers = !showHttpMarkers },
                    label = { Text("HTTP Nodes", style = MaterialTheme.typography.labelSmall) }
                )
            }

            // Interactive Multi-Series Telemetry Canvas
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, trustColors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${maxLatencyMs}ms / 100%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "SLA 250ms ----",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp
                            ),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                        )
                    }

                    val gold = MaterialTheme.colorScheme.primary
                    val verifiedColor = trustColors.verified
                    val tamperColor = trustColors.tamper
                    val driftColor = trustColors.drift
                    val gridColor = trustColors.hairline

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .testTag("endpoint_drift_chart_canvas")
                            .pointerInput(filteredSamples) {
                                detectTapGestures { offset ->
                                    if (filteredSamples.isNotEmpty() && size.width > 0) {
                                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (filteredSamples.size - 1)).roundToInt()
                                            .coerceIn(0, filteredSamples.lastIndex)
                                    }
                                }
                            }
                            .pointerInput(filteredSamples) {
                                detectHorizontalDragGestures { change, _ ->
                                    if (filteredSamples.isNotEmpty() && size.width > 0) {
                                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        scrubbedIndex = (frac * (filteredSamples.size - 1)).roundToInt()
                                            .coerceIn(0, filteredSamples.lastIndex)
                                    }
                                }
                            }
                    ) {
                        val padTop = 10.dp.toPx()
                        val padBottom = 10.dp.toPx()
                        val padSide = 8.dp.toPx()
                        val plotW = (size.width - padSide * 2).coerceAtLeast(1f)
                        val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                        // Horizontal dashed gridlines (0%, 33%, 66%, 100%)
                        val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        for (i in 0..3) {
                            val y = padTop + (plotH * i / 3f)
                            drawLine(
                                color = gridColor.copy(alpha = 0.55f),
                                start = Offset(padSide, y),
                                end = Offset(size.width - padSide, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashGrid
                            )
                        }

                        // SLA 250ms reference line
                        val slaNorm = (250f / maxLatencyMs.toFloat()).coerceIn(0.05f, 0.95f)
                        val slaY = padTop + plotH * (1f - slaNorm)
                        drawLine(
                            color = gold.copy(alpha = 0.45f),
                            start = Offset(padSide, slaY),
                            end = Offset(size.width - padSide, slaY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )

                        if (filteredSamples.isEmpty()) return@Canvas

                        val count = filteredSamples.size
                        fun xFor(idx: Int): Float = if (count <= 1) {
                            padSide + plotW * 0.5f
                        } else {
                            padSide + (plotW * idx / (count - 1).toFloat())
                        }

                        // 1. Latency Area + Curve (Gold)
                        if (showLatencySeries) {
                            val linePath = Path()
                            val fillPath = Path()
                            filteredSamples.forEachIndexed { idx, s ->
                                val x = xFor(idx)
                                val norm = (s.latencyMs.toFloat() / maxLatencyMs.toFloat()).coerceIn(0f, 1f)
                                val y = padTop + plotH * (1f - norm)
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, padTop + plotH)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            if (count > 1) {
                                fillPath.lineTo(xFor(count - 1), padTop + plotH)
                                fillPath.close()
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(gold.copy(alpha = 0.28f), Color.Transparent),
                                        startY = padTop,
                                        endY = padTop + plotH
                                    )
                                )
                                drawPath(
                                    path = linePath,
                                    color = gold,
                                    style = Stroke(
                                        width = 2.2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }

                        // 2. Drift Risk Curve (Crimson / Amber spikes)
                        if (showDriftSeries && count > 1) {
                            val driftPath = Path()
                            filteredSamples.forEachIndexed { idx, s ->
                                val x = xFor(idx)
                                val norm = (s.driftScore / 100f).coerceIn(0f, 1f)
                                val y = padTop + plotH * (1f - norm)
                                if (idx == 0) driftPath.moveTo(x, y) else driftPath.lineTo(x, y)
                            }
                            drawPath(
                                path = driftPath,
                                color = tamperColor.copy(alpha = 0.85f),
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                )
                            )
                        }

                        // 3. HTTP / Status Node Dots
                        if (showHttpMarkers) {
                            filteredSamples.forEachIndexed { idx, s ->
                                val x = xFor(idx)
                                val norm = (s.latencyMs.toFloat() / maxLatencyMs.toFloat()).coerceIn(0f, 1f)
                                val y = padTop + plotH * (1f - norm)
                                val dotColor = when (s.status) {
                                    ProbeStatus.VERIFIED -> verifiedColor
                                    ProbeStatus.DRIFT_DETECTED, ProbeStatus.ERROR -> tamperColor
                                    ProbeStatus.UNPROBED -> driftColor
                                }
                                drawCircle(
                                    color = dotColor,
                                    radius = if (idx == scrubbedIndex) 5.5.dp.toPx() else 3.2.dp.toPx(),
                                    center = Offset(x, y)
                                )
                            }
                        }

                        // 4. Active Interactive Scrubber Crosshair
                        val safeIdx = scrubbedIndex.coerceIn(0, count - 1)
                        val cx = xFor(safeIdx)
                        val s = filteredSamples[safeIdx]
                        val cy = padTop + plotH * (1f - (s.latencyMs.toFloat() / maxLatencyMs.toFloat()).coerceIn(0f, 1f))
                        drawLine(
                            color = gold.copy(alpha = 0.8f),
                            start = Offset(cx, padTop),
                            end = Offset(cx, padTop + plotH),
                            strokeWidth = 1.3.dp.toPx()
                        )
                        drawCircle(
                            color = gold.copy(alpha = 0.25f),
                            radius = 10.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = gold,
                            radius = 4.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }

                    // Active Scrubbed Tooltip Bar
                    if (activeSample != null) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (activeSample.status == ProbeStatus.DRIFT_DETECTED) trustColors.tamper.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("telemetry_scrubber_tooltip")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${activeSample.endpointName} • ${timeFormatter.format(Date(activeSample.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = activeSample.status.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp
                                        ),
                                        color = if (activeSample.status == ProbeStatus.VERIFIED) trustColors.verified else trustColors.tamper
                                    )
                                }
                                Text(
                                    text = "HTTP ${if (activeSample.httpStatus > 0) activeSample.httpStatus else "--"} • ${activeSample.latencyMs}ms • DRIFT ${activeSample.driftScore}% • SHA ${IntegrityEngine.shortHash(activeSample.observedSha256)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Action Controls: Sweep All Endpoints + One-Tap Baseline Rollback
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSweepAllEndpoints,
                    enabled = !isSweepRunning && endpoints.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("telemetry_sweep_all_button")
                ) {
                    if (isSweepRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSweepRunning) "Sweeping…" else "Sweep All Probes",
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                if (rollbackCandidate != null) {
                    OutlinedButton(
                        onClick = { onRollbackBaseline(rollbackCandidate) },
                        border = BorderStroke(1.dp, trustColors.drift.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("telemetry_rollback_baseline_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = null,
                            tint = trustColors.drift,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Rollback Baseline", style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (filteredSamples.isNotEmpty()) {
                                scrubbedIndex = (scrubbedIndex - 1).coerceAtLeast(0)
                            }
                        },
                        enabled = filteredSamples.size > 1 && scrubbedIndex > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Step History (${scrubbedIndex + 1}/${filteredSamples.size.coerceAtLeast(1)})", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

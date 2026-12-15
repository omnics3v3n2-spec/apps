package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PlatformTrackBadge
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IwarVectorAttackVisualizerSection(
    world: DevIslandWorld,
    siege: VectorSiegeState,
    influence: DevInfluenceSummary,
    isSiegeRunning: Boolean,
    animTimeSec: Float,
    frameTick: Long,
    geofenceOverlayName: String?,
    geofenceRadiusMeters: Float,
    reducedMotion: Boolean,
    onOpenGeofenceConfig: () -> Unit,
    onToggleSiegeRunning: () -> Unit,
    onStepSingleTick: () -> Unit,
    onLaunchAttackVolley: () -> Unit,
    onResetSiege: () -> Unit,
    onSelectScenario: (IwarAttackScenario) -> Unit,
    onChangeIntensity: (Float) -> Unit,
    onSelectTool: (VectorTacticalTool) -> Unit,
    onTapHex: (row: Int, col: Int) -> Unit,
    onSealSiegeToLedger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live Interactive Vector Siege Radar & Territorial Expansion Canvas Card
        SovereignCard(
            highlighted = true,
            accentBorder = if (siege.attackVectors.any { !it.intercepted }) trustColors.tamper else MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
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
                        Text(
                            text = "iWAR VECTOR SIEGE // EXPANSION & ATTACK RADAR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${siege.scenario.label} • Intensity ${"%.2fx".format(siege.attackIntensity)} • ${siege.bastions.size} Aegis Bastions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TelemetryPill(
                            text = "T+${siege.turn}",
                            color = if (isSiegeRunning) trustColors.tamper else MaterialTheme.colorScheme.primary
                        )
                        TelemetryPill(
                            text = "${siege.territoryControlPct}% CTRL",
                            color = trustColors.verified
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("NW: ANDROID", style = MaterialTheme.typography.labelSmall, color = trustColors.trackAndroid)
                    Text("NE: CHROMEOS", style = MaterialTheme.typography.labelSmall, color = trustColors.trackChromeOs)
                }

                IwarVectorSiegeCanvas(
                    world = world,
                    siege = siege,
                    animTimeSec = if (reducedMotion) 0f else animTimeSec,
                    frameTick = frameTick,
                    geofenceOverlayName = geofenceOverlayName,
                    geofenceRadiusMeters = geofenceRadiusMeters,
                    onTapCell = onTapHex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.16f)
                        .clip(MaterialTheme.shapes.small)
                        .testTag("iwar_vector_siege_canvas")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SW: EDGEOS", style = MaterialTheme.typography.labelSmall, color = trustColors.trackEdgeOs)
                    OutlinedButton(
                        onClick = onOpenGeofenceConfig,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, trustColors.verified.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("vector_open_geofence_button")
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(13.dp), tint = trustColors.verified)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (geofenceOverlayName != null) "GEO ${geofenceRadiusMeters.roundToInt()}m" else "Project Geofence",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text("SE: SERVO", style = MaterialTheme.typography.labelSmall, color = trustColors.trackServo)
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, trustColors.hairline)
                ) {
                    Text(
                        text = siege.lastEventSummary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VectorLegendDot("Expansion Vec", Color(0xFF4CE8A7))
                    VectorLegendDot("Counter-Thrust", Color(0xFFFFDF7A))
                    VectorLegendDot("Attack Vector", Color(0xFFFF5964))
                    VectorLegendDot("Aegis Bastion", Color(0xFF38BDF8))
                    VectorLegendDot("Intercepted", Color(0xFFA5F3FC))
                }
            }
        }

        // 2. Live Expansion vs. Attack Pressure Sparkline + Tactical KPIs Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TERRITORIAL CONTROL VS. ATTACK PRESSURE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TelemetryPill(
                        text = "${siege.defenseIntegrityPct}% AEGIS DEF",
                        color = if (siege.defenseIntegrityPct >= 65) trustColors.verified else trustColors.tamper
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SiegeKpi("EXPANSIONS", "${siege.totalExpansions}", trustColors.verified)
                    SiegeKpi("INTERCEPTS", "${siege.totalIntercepts}", Color(0xFF38BDF8))
                    SiegeKpi("BREACHES", "${siege.totalBreaches}", trustColors.tamper)
                    SiegeKpi("INFLUENCE", "${influence.totalInfluencePoints}", MaterialTheme.colorScheme.primary)
                }

                TerritorialPressureChart(
                    controlHistory = siege.controlHistory,
                    pressureHistory = siege.pressureHistory,
                    controlColor = trustColors.verified,
                    pressureColor = trustColors.tamper,
                    gridColor = trustColors.hairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .testTag("iwar_vector_pressure_chart")
                )

                // Per-Track Territorial Front Breakdown
                siege.sectorTelemetry.forEach { sec ->
                    val trackColor = trustColors.trackColor(sec.track)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlatformTrackBadge(sec.track)
                                Text(
                                    text = "${sec.ownedHexes}/${sec.totalHexes} hex • +${sec.expansionThrust} exp • ${sec.incomingAttacks} atk",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val momPrefix = if (sec.netMomentum >= 0) "+" else ""
                            Text(
                                text = "${sec.dominancePct}% ($momPrefix${sec.netMomentum})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (sec.netMomentum >= 0) trackColor else trustColors.tamper
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (sec.dominancePct / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            color = trackColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // 3. Interactive Simulated Attack & Tactical Tool Command Deck
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "SIMULATED ATTACK COMMAND DECK",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onToggleSiegeRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vector_siege_play_pause_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSiegeRunning) trustColors.tamper else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isSiegeRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSiegeRunning) "Pause Siege" else "Run Siege")
                    }

                    OutlinedButton(
                        onClick = onStepSingleTick,
                        modifier = Modifier.testTag("vector_siege_step_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Advance 1 siege tick", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+1")
                    }

                    OutlinedButton(
                        onClick = onLaunchAttackVolley,
                        modifier = Modifier.testTag("vector_siege_volley_button"),
                        border = BorderStroke(1.dp, trustColors.tamper.copy(alpha = 0.65f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlashOn,
                            contentDescription = "Launch attack volley",
                            tint = trustColors.tamper,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onResetSiege,
                        modifier = Modifier.testTag("vector_siege_reset_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset siege", modifier = Modifier.size(18.dp))
                    }
                }

                Text(
                    text = "ATTACK SCENARIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IwarAttackScenario.entries.forEach { scenario ->
                        FilterChip(
                            selected = siege.scenario == scenario,
                            onClick = { onSelectScenario(scenario) },
                            label = { Text(scenario.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("siege_scenario_${scenario.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = siege.scenario.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ATTACK VECTOR INTENSITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "%.2fx".format(siege.attackIntensity),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = trustColors.tamper
                        )
                    }
                    Slider(
                        value = siege.attackIntensity,
                        onValueChange = onChangeIntensity,
                        valueRange = 0.25f..2.0f,
                        modifier = Modifier.testTag("siege_intensity_slider")
                    )
                }

                Text(
                    text = "TACTICAL MAP TAP TOOL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VectorTacticalTool.entries.forEach { tool ->
                        val icon = when (tool) {
                            VectorTacticalTool.DEPLOY_EXPANSION -> Icons.AutoMirrored.Rounded.TrendingUp
                            VectorTacticalTool.LAUNCH_ATTACK -> Icons.Rounded.GppMaybe
                            VectorTacticalTool.FORTIFY_BASTION -> Icons.Rounded.Shield
                        }
                        FilterChip(
                            selected = siege.activeTool == tool,
                            onClick = { onSelectTool(tool) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text(tool.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("siege_tool_${tool.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = siege.activeTool.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onSealSiegeToLedger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("siege_seal_ledger_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Seal Vector Siege Telemetry to SHA-256 Ledger")
                }
            }
        }
    }
}

@Composable
private fun IwarVectorSiegeCanvas(
    world: DevIslandWorld,
    siege: VectorSiegeState,
    animTimeSec: Float,
    frameTick: Long,
    geofenceOverlayName: String?,
    geofenceRadiusMeters: Float,
    onTapCell: (row: Int, col: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)

    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF0E1D2F), Color(0xFF060B13))
                )
            )
            .pointerInput(world) {
                detectTapGestures { tapOffset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    if (w <= 0f || h <= 0f) return@detectTapGestures
                    val hexRadius = computeHexRadius(w, h, world.cols, world.rows)
                    val hexWidth = sqrt(3f) * hexRadius
                    val vertStep = 1.5f * hexRadius
                    val totalW = hexWidth * (world.cols + 0.5f)
                    val totalH = vertStep * (world.rows - 1) + 2f * hexRadius
                    val offsetX = (w - totalW) / 2f + hexWidth / 2f
                    val offsetY = (h - totalH) / 2f + hexRadius

                    var bestR = -1
                    var bestC = -1
                    var bestDist = Float.MAX_VALUE
                    for (r in 0 until world.rows) {
                        val rowShift = if (r % 2 == 1) hexWidth / 2f else 0f
                        val cy = offsetY + r * vertStep
                        for (c in 0 until world.cols) {
                            val cx = offsetX + c * hexWidth + rowShift
                            val d = hypot(tapOffset.x - cx, tapOffset.y - cy)
                            if (d < bestDist) {
                                bestDist = d
                                bestR = r
                                bestC = c
                            }
                        }
                    }
                    if (bestR in 0 until world.rows && bestC in 0 until world.cols && bestDist <= hexRadius * 1.2f) {
                        onTapCell(bestR, bestC)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val cxCenter = w / 2f
            val cyCenter = h / 2f
            val minDim = minOf(w, h)

            // 1. Tactical Radar Range Rings & Sweep Beam
            for (ring in 1..3) {
                drawCircle(
                    color = Color(0xFF4AD2F5).copy(alpha = 0.09f),
                    radius = minDim * 0.16f * ring,
                    center = Offset(cxCenter, cyCenter),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    )
                )
            }
            val sweepAngle = animTimeSec * 0.85f
            drawLine(
                color = Color(0xFFE5B84B).copy(alpha = 0.16f),
                start = Offset(cxCenter, cyCenter),
                end = Offset(
                    cxCenter + cos(sweepAngle) * minDim * 0.49f,
                    cyCenter + sin(sweepAngle) * minDim * 0.49f
                ),
                strokeWidth = 1.5.dp.toPx()
            )

            // 2. Hex Territorial Grid
            val hexRadius = computeHexRadius(w, h, world.cols, world.rows)
            val hexWidth = sqrt(3f) * hexRadius
            val vertStep = 1.5f * hexRadius
            val totalW = hexWidth * (world.cols + 0.5f)
            val totalH = vertStep * (world.rows - 1) + 2f * hexRadius
            val offsetX = (w - totalW) / 2f + hexWidth / 2f
            val offsetY = (h - totalH) / 2f + hexRadius

            fun hexCenter(r: Int, c: Int): Offset {
                val shift = if (r % 2 == 1) hexWidth / 2f else 0f
                return Offset(offsetX + c * hexWidth + shift, offsetY + r * vertStep)
            }

            val hexPath = Path()
            for (r in 0 until world.rows) {
                for (c in 0 until world.cols) {
                    val center = hexCenter(r, c)
                    val state = world.get(r, c)
                    val cellIdx = r * world.cols + c
                    val isBreached = cellIdx in siege.recentlyBreachedKeys

                    hexPath.reset()
                    val drawR = hexRadius * 0.93f
                    for (v in 0 until 6) {
                        val angleRad = ((60 * v - 30) * PI / 180.0)
                        val vx = center.x + drawR * cos(angleRad).toFloat()
                        val vy = center.y + drawR * sin(angleRad).toFloat()
                        if (v == 0) hexPath.moveTo(vx, vy) else hexPath.lineTo(vx, vy)
                    }
                    hexPath.close()

                    val fill = when (state) {
                        0 -> Color(0xFF0A1B2E).copy(alpha = 0.52f)
                        1 -> Color(0xFF1A5B6B).copy(alpha = 0.85f)
                        2 -> Color(0xFFC96B2B).copy(alpha = 0.88f)
                        3 -> Color(0xFF238F5C).copy(alpha = 0.90f)
                        4 -> Color(0xFFA7B334).copy(alpha = 0.94f)
                        5 -> Color(0xFFE5B84B).copy(alpha = 0.96f)
                        else -> Color(0xFF0A1B2E)
                    }
                    drawPath(path = hexPath, color = fill)
                    drawPath(
                        path = hexPath,
                        color = if (isBreached) Color(0xFFFF5964) else gridLineColor,
                        style = Stroke(width = if (isBreached) 1.6.dp.toPx() else 0.7.dp.toPx())
                    )

                    if (isBreached) {
                        val heat = 0.25f + 0.25f * sin(animTimeSec * 6.5f)
                        drawCircle(
                            color = Color(0xFFFF5964).copy(alpha = heat),
                            radius = hexRadius * 0.65f,
                            center = center
                        )
                    }
                }
            }

            // Sector crosshairs
            drawLine(
                color = Color(0xFFE5B84B).copy(alpha = 0.20f),
                start = Offset(cxCenter, 6f),
                end = Offset(cxCenter, h - 6f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = Color(0xFFE5B84B).copy(alpha = 0.20f),
                start = Offset(6f, cyCenter),
                end = Offset(w - 6f, cyCenter),
                strokeWidth = 1.dp.toPx()
            )

            // 3. Aegis TrustGate Bastion Umbrellas
            siege.bastions.forEach { bastion ->
                val center = hexCenter(bastion.row, bastion.col)
                val pulse = 0.5f + 0.5f * sin(animTimeSec * 3.2f + bastion.row)
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = 0.12f + pulse * 0.08f),
                    radius = hexRadius * 2.1f,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = 0.68f),
                    radius = hexRadius * 2.1f,
                    center = center,
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), animTimeSec * 24f)
                    )
                )
                drawCircle(
                    color = Color(0xFFE0F2FE),
                    radius = hexRadius * 0.34f,
                    center = center
                )
            }

            // 4. Territorial Expansion Vectors (Animated Outbound Arrowheads)
            val flowPhase = (animTimeSec * 1.15f) % 1f
            siege.expansionVectors.forEach { vec ->
                val start = hexCenter(vec.fromRow, vec.fromCol)
                val end = hexCenter(vec.toRow, vec.toCol)
                val color = if (vec.isCounterThrust) Color(0xFFFFDF7A) else Color(0xFF4CE8A7)
                drawDirectionalVector(
                    start = start,
                    end = end,
                    color = color,
                    strokeWidth = (1.8f + vec.magnitude * 1.1f).dp.toPx(),
                    headSize = 6.5.dp.toPx(),
                    pulseFraction = flowPhase
                )
            }

            // 5. Simulated Attack Vectors (Incoming Perimeter Trajectories + Reticles / Intercepts)
            val atkPhase = (animTimeSec * 1.55f) % 1f
            siege.attackVectors.forEach { atk ->
                val origin = Offset(atk.originNx * w, atk.originNy * h)
                val target = hexCenter(atk.targetRow, atk.targetCol)
                val effectiveEnd = if (atk.intercepted) {
                    Offset(
                        origin.x + (target.x - origin.x) * 0.72f,
                        origin.y + (target.y - origin.y) * 0.72f
                    )
                } else {
                    target
                }
                val rayColor = if (atk.intercepted) Color(0xFFFF9E64) else Color(0xFFFF4D5A)

                drawLine(
                    color = rayColor.copy(alpha = 0.45f),
                    start = origin,
                    end = effectiveEnd,
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), -animTimeSec * 38f)
                )
                drawDirectionalVector(
                    start = Offset(
                        origin.x + (effectiveEnd.x - origin.x) * 0.45f,
                        origin.y + (effectiveEnd.y - origin.y) * 0.45f
                    ),
                    end = effectiveEnd,
                    color = rayColor,
                    strokeWidth = 2.0.dp.toPx(),
                    headSize = 7.dp.toPx(),
                    pulseFraction = atkPhase
                )

                // Launch origin blip
                drawCircle(
                    color = rayColor,
                    radius = 3.2.dp.toPx(),
                    center = origin
                )

                if (atk.intercepted) {
                    val burst = 0.5f + 0.5f * sin(animTimeSec * 7f + atk.id)
                    drawCircle(
                        color = Color(0xFFA5F3FC).copy(alpha = 0.85f),
                        radius = (5.5f + burst * 4.5f).dp.toPx(),
                        center = effectiveEnd,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                } else {
                    val reticlePulse = 0.5f + 0.5f * sin(animTimeSec * 6f + atk.id)
                    drawCircle(
                        color = Color(0xFFFF4D5A).copy(alpha = 0.88f),
                        radius = (6.0f + reticlePulse * 4.0f).dp.toPx(),
                        center = target,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // 6. Projected Project Geofenced Zone Perimeter Overlay
            if (geofenceOverlayName != null) {
                val geoFraction = (0.24f + ((geofenceRadiusMeters - 50f) / 2450f) * 0.20f).coerceIn(0.24f, 0.44f)
                val geoRadiusPx = minDim * geoFraction
                drawCircle(
                    color = Color(0xFF2EC486).copy(alpha = 0.08f),
                    radius = geoRadiusPx,
                    center = Offset(cxCenter, cyCenter)
                )
                drawCircle(
                    color = Color(0xFF2EC486).copy(alpha = 0.78f),
                    radius = geoRadiusPx,
                    center = Offset(cxCenter, cyCenter),
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), animTimeSec * 16f)
                    )
                )
            }
        }

        if (geofenceOverlayName != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xCC07151D),
                border = BorderStroke(1.dp, Color(0xFF2EC486).copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "GEO: $geofenceOverlayName • ${geofenceRadiusMeters.roundToInt()}m",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp
                    ),
                    color = Color(0xFF5CF2B8),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawDirectionalVector(
    start: Offset,
    end: Offset,
    color: Color,
    strokeWidth: Float,
    headSize: Float,
    pulseFraction: Float
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val dist = hypot(dx, dy)
    if (dist < 1f) return
    val angle = atan2(dy, dx)

    drawLine(
        color = color.copy(alpha = 0.85f),
        start = start,
        end = end,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )

    // Animated traveling energy bead along vector shaft
    val px = start.x + dx * pulseFraction
    val py = start.y + dy * pulseFraction
    drawCircle(
        color = Color.White.copy(alpha = 0.9f),
        radius = strokeWidth * 1.15f,
        center = Offset(px, py)
    )

    // Crisp vector arrowhead
    val wingAngle = 0.52f
    val leftWing = Offset(
        end.x - headSize * cos(angle - wingAngle),
        end.y - headSize * sin(angle - wingAngle)
    )
    val rightWing = Offset(
        end.x - headSize * cos(angle + wingAngle),
        end.y - headSize * sin(angle + wingAngle)
    )
    val headPath = Path().apply {
        moveTo(end.x, end.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(path = headPath, color = color)
}

@Composable
private fun TerritorialPressureChart(
    controlHistory: List<Int>,
    pressureHistory: List<Int>,
    controlColor: Color,
    pressureColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Horizontal reference lines (25%, 50%, 75%)
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = h * frac
            drawLine(
                color = gridColor.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        fun drawTrace(values: List<Int>, color: Color) {
            if (values.isEmpty()) return
            val path = Path()
            val count = values.size
            values.forEachIndexed { idx, v ->
                val x = if (count == 1) w else (idx.toFloat() / (count - 1)) * w
                val y = h - (v.coerceIn(0, 100) / 100f) * h
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            if (count == 1) {
                val y = h - (values[0].coerceIn(0, 100) / 100f) * h
                drawLine(color = color, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 2.dp.toPx())
            } else {
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            val lastY = h - (values.last().coerceIn(0, 100) / 100f) * h
            drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(w, lastY))
        }

        drawTrace(pressureHistory, pressureColor)
        drawTrace(controlHistory, controlColor)
    }
}

@Composable
private fun SiegeKpi(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VectorLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

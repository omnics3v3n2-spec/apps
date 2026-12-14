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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.prefs.ConsolePreferences
import com.example.ui.components.PlatformTrackBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.TrustAgentUiState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private enum class IslandViewMode(val label: String, val tag: String) {
    VECTOR_SIEGE("Vector Siege", "island_mode_vector_siege"),
    ARCHIPELAGO("Archipelago", "island_mode_archipelago"),
    ISMP_ACRYLIC("ISMP 3D • Zz", "island_mode_ismp_acrylic")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IslandSimTab(
    uiState: TrustAgentUiState,
    preferences: ConsolePreferences,
    isWideScreen: Boolean,
    onLogSnapshotToLedger: (summary: String) -> Unit,
    onOpenGeofenceConfig: () -> Unit,
    onGenerateWarRoomScenario: () -> Unit,
    onDismissWarRoomScenario: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    val influence = remember(
        uiState.trustGates,
        uiState.featureFlags,
        uiState.endpoints,
        uiState.concerns,
        uiState.auditLedger
    ) {
        computeDevInfluence(uiState)
    }

    var world by remember { mutableStateOf(buildWorldFromContributions(influence)) }
    var sprintGen by remember { mutableIntStateOf(0) }
    var isRunning by remember { mutableStateOf(false) }
    var speedMultiplier by remember { mutableIntStateOf(1) }
    var velocity by remember { mutableFloatStateOf(1.0f) }
    var activeBrush by remember { mutableStateOf(IwarRegglippeeBrush.PHASE_NUDGE) }
    var weatherOverride by remember { mutableStateOf<IslandWeather?>(null) }
    var regglippeeCombo by remember { mutableIntStateOf(0) }
    var selectedSectorInfo by remember {
        mutableStateOf("Tap any hex to Phase-Nudge toward KING Balance or trigger a Regglippee Flip.")
    }
    var syncCounter by remember { mutableIntStateOf(7) }
    var viewMode by remember { mutableStateOf(IslandViewMode.VECTOR_SIEGE) }
    var siegeState by remember { mutableStateOf(createInitialVectorSiegeState(world, influence)) }
    var isSiegeRunning by remember { mutableStateOf(false) }

    val ecosystem = remember(world, influence, velocity, regglippeeCombo, weatherOverride) {
        computeEcosystemMetrics(world, influence, velocity, regglippeeCombo, weatherOverride)
    }

    // Smooth 60fps particle + ripple pools shared with Canvas
    val particles = remember { mutableListOf<IslandParticle>() }
    val ripples = remember { mutableListOf<WaterRipple>() }
    var canvasPixelSize by remember { mutableStateOf(IntSize.Zero) }
    var animTimeSec by remember { mutableFloatStateOf(0f) }
    var frameCounter by remember { mutableLongStateOf(0L) }

    // Continuous 60fps frame loop for ocean waves, coastal caustics, weather, flora pollen & golden spores
    LaunchedEffect(ecosystem.weather, ecosystem.floraDensityPercent, ecosystem.pKingBalance) {
        val rng = Random(System.nanoTime())
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    animTimeSec += dt
                    advanceParticlesAndRipples(dt, particles, ripples, ecosystem, rng)
                    frameCounter += 1L
                }
                lastNanos = now
            }
        }
    }

    // Re-sync island terrain automatically when real workspace contributions change at gen 0
    LaunchedEffect(influence.totalInfluencePoints) {
        if (sprintGen == 0 && siegeState.turn == 0) {
            val fresh = buildWorldFromContributions(influence, syncCounter)
            world = fresh
            siegeState = createInitialVectorSiegeState(fresh, influence)
        }
    }

    // Auto-step iWar Vector Siege (territorial expansion vectors vs. simulated attacks)
    LaunchedEffect(isSiegeRunning, speedMultiplier, influence) {
        if (!isSiegeRunning) return@LaunchedEffect
        val rng = Random(System.currentTimeMillis())
        while (isSiegeRunning) {
            delay((780L / speedMultiplier).coerceAtLeast(180L))
            val (nextWorld, nextSiege) = stepVectorSiegeTurn(world, siegeState, influence, rng)
            world = nextWorld
            siegeState = nextSiege
        }
    }

    // Auto-step Habiger × Regglippee CA turns when playing
    LaunchedEffect(isRunning, speedMultiplier, velocity, influence, ecosystem.weather) {
        if (!isRunning) return@LaunchedEffect
        val rng = Random(System.currentTimeMillis())
        while (isRunning) {
            delay((720L / speedMultiplier).coerceAtLeast(150L))
            val (nextWorld, promotions) = stepIwarHabigerWorld(world, influence, velocity, ecosystem.weather, rng)
            world = nextWorld
            sprintGen += 1
            if (canvasPixelSize.width > 0 && canvasPixelSize.height > 0) {
                promotions.take(5).forEach { promo ->
                    val (nx, ny) = hexCenterNormalized(
                        promo.row,
                        promo.col,
                        canvasPixelSize.width.toFloat(),
                        canvasPixelSize.height.toFloat(),
                        world.cols,
                        world.rows
                    )
                    val burstColor = when (promo.newState) {
                        5 -> Color(0xFFFFDF7A)
                        4 -> Color(0xFFE5B84B)
                        3 -> Color(0xFF4CE8A7)
                        else -> Color(0xFF6AD5E8)
                    }
                    spawnBurstParticles(particles, ripples, nx, ny, burstColor, count = 8, rng = rng)
                }
            }
        }
    }

    val mapCard: @Composable () -> Unit = {
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "iWAR REGGLIPPEE // ARCHIPELAGO",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${influence.tierTitle} • ${ecosystem.resonanceScore} Resonance",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (regglippeeCombo > 0) {
                            TelemetryPill(
                                text = "COMBO x$regglippeeCombo",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TelemetryPill(
                            text = "TURN +$sprintGen",
                            color = if (isRunning) trustColors.verified else MaterialTheme.colorScheme.secondary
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

                AnimatedIwarIslandCanvas(
                    world = world,
                    ecosystem = ecosystem,
                    animTimeSec = animTimeSec,
                    frameTick = frameCounter,
                    particles = particles,
                    ripples = ripples,
                    onSizeMeasured = { canvasPixelSize = it },
                    onTapCell = { r, c, nx, ny ->
                        val sector = world.sectorForCell(r, c)
                        val sectorStats = influence.tracks.firstOrNull { it.track == sector }
                        val (nextWorld, delta) = applyBrushToWorld(world, r, c, activeBrush)
                        world = nextWorld
                        regglippeeCombo = (regglippeeCombo + delta).coerceAtLeast(0)

                        val burstColor = when (activeBrush) {
                            IwarRegglippeeBrush.PHASE_NUDGE -> Color(0xFFFFDF7A)
                            IwarRegglippeeBrush.REGGLIPPEE_FLIP -> Color(0xFF4CE8A7)
                            IwarRegglippeeBrush.SEED_FLORA -> Color(0xFF7BE86B)
                            IwarRegglippeeBrush.DRIFT_EROSION -> Color(0xFFFF6B70)
                        }
                        spawnBurstParticles(
                            particles = particles,
                            ripples = ripples,
                            nx = nx,
                            ny = ny,
                            accentColor = burstColor,
                            count = if (activeBrush == IwarRegglippeeBrush.REGGLIPPEE_FLIP) 28 else 20
                        )
                        val stateName = when (nextWorld.get(r, c)) {
                            5 -> "Regglippee Bloom (◈)"
                            4 -> "KING Balance (K)"
                            3 -> "Noble Grove (N)"
                            2 -> "Militia Reef (M)"
                            1 -> "Peasant Shoal (P)"
                            else -> "Void Sea (.)"
                        }
                        selectedSectorInfo = "${sector.displayName} [R${r + 1}:C${c + 1}] -> $stateName • " +
                            "${sectorStats?.influencePoints ?: 0} dev pts • " +
                            "Flora ${ecosystem.floraDensityPercent}%"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.16f)
                        .clip(MaterialTheme.shapes.small)
                        .testTag("island_sim_canvas")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("SW: EDGEOS", style = MaterialTheme.typography.labelSmall, color = trustColors.trackEdgeOs)
                    Text("SE: SERVO", style = MaterialTheme.typography.labelSmall, color = trustColors.trackServo)
                }

                Text(
                    text = selectedSectorInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IslandLegendChip("Void Sea (.)", Color(0xFF0A2138))
                    IslandLegendChip("Peasant (P)", Color(0xFF1F6E7F))
                    IslandLegendChip("Militia (M)", Color(0xFFD97D3A))
                    IslandLegendChip("Noble Flora (N)", Color(0xFF2EB872))
                    IslandLegendChip("KING Balance (K)", Color(0xFFB5BE3E))
                    IslandLegendChip("Regglippee (◈)", Color(0xFFE5B84B))
                }
            }
        }
    }

    val controlsAndEcosystemColumn: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Dynamic Ecosystem Telemetry Card (Flora Density, Weather & iWar Anacyclosis Balance)
            SovereignCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE ECOSYSTEM & iWAR ANACYCLOSIS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TelemetryPill(
                            text = ecosystem.weather.label,
                            color = when (ecosystem.weather) {
                                IslandWeather.SOLAR_RADIANCE -> MaterialTheme.colorScheme.primary
                                IslandWeather.TRADE_BREEZE -> trustColors.verified
                                IslandWeather.MONSOON_SURGE -> trustColors.trackChromeOs
                                IslandWeather.DRIFT_SQUALL -> trustColors.tamper
                            }
                        )
                    }

                    // Weather Condition Panel
                    val weatherColor = when (ecosystem.weather) {
                        IslandWeather.SOLAR_RADIANCE -> MaterialTheme.colorScheme.primary
                        IslandWeather.TRADE_BREEZE -> trustColors.verified
                        IslandWeather.MONSOON_SURGE -> trustColors.trackChromeOs
                        IslandWeather.DRIFT_SQUALL -> trustColors.tamper
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = weatherColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, weatherColor.copy(alpha = 0.38f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = when (ecosystem.weather) {
                                    IslandWeather.SOLAR_RADIANCE -> Icons.Rounded.WbSunny
                                    IslandWeather.TRADE_BREEZE -> Icons.Rounded.Air
                                    IslandWeather.MONSOON_SURGE -> Icons.Rounded.WaterDrop
                                    IslandWeather.DRIFT_SQUALL -> Icons.Rounded.Thunderstorm
                                },
                                contentDescription = ecosystem.weather.label,
                                tint = weatherColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ecosystem.weather.label} • ${ecosystem.weather.windKnots} kt wind • ${ecosystem.weather.precipitationPct}% precip",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = ecosystem.weather.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Flora Density Meter
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Eco,
                                    contentDescription = "Flora density",
                                    tint = trustColors.verified,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "FLORA DENSITY • ${ecosystem.biomeStage}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${ecosystem.floraDensityPercent}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = trustColors.verified
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ecosystem.floraDensityPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = trustColors.verified,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round
                        )
                    }

                    // iWar Anacyclosis Attractor Probabilities: P(KING) vs P(OLIGARCHY) vs P(TYRANNY)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "ANACYCLOSIS STEERING (HABIGER)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "P(KING) ${ecosystem.pKingBalance}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(ecosystem.pKingBalance.coerceAtLeast(1).toFloat())
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(ecosystem.pOligarchy.coerceAtLeast(1).toFloat())
                                    .fillMaxSize()
                                    .background(trustColors.trackChromeOs)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(ecosystem.pTyranny.coerceAtLeast(1).toFloat())
                                    .fillMaxSize()
                                    .background(trustColors.tamper)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "KING ${ecosystem.pKingBalance}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "OLIGARCHY ${ecosystem.pOligarchy}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = trustColors.trackChromeOs
                            )
                            Text(
                                text = "TYRANNY ${ecosystem.pTyranny}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = trustColors.tamper
                            )
                        }
                    }

                    // Quick Weather Preview Override (Auto by default from real dev activity)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = weatherOverride == null,
                            onClick = { weatherOverride = null },
                            label = { Text("Auto Weather", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("island_weather_auto")
                        )
                        IslandWeather.entries.forEach { w ->
                            FilterChip(
                                selected = weatherOverride == w,
                                onClick = { weatherOverride = w },
                                label = { Text(w.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("island_weather_${w.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Real Dev Influence Breakdown Card
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "REAL CONTRIBUTION TELEMETRY",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TelemetryPill(text = "${world.landPercent()}% ARCHIPELAGO", color = trustColors.verified)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IslandMetric("INFLUENCE", "${influence.totalInfluencePoints}", MaterialTheme.colorScheme.primary)
                        IslandMetric("SEALED", "${influence.sealedGates}", trustColors.verified)
                        IslandMetric("KING", "${world.kingCount()}", Color(0xFFB5BE3E))
                        IslandMetric("BLOOMS", "${world.bloomCount()}", MaterialTheme.colorScheme.primary)
                    }

                    val maxTrackPts = (influence.tracks.maxOfOrNull { it.influencePoints } ?: 100).coerceAtLeast(100)
                    influence.tracks.forEach { tm ->
                        val trackColor = trustColors.trackColor(tm.track)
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
                                    PlatformTrackBadge(tm.track)
                                    Text(
                                        text = "${tm.sealedGates}/${tm.totalGates} gates • ${tm.verifiedEndpoints} eps • ${tm.completedSteps} steps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${tm.influencePoints} pts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = trackColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (tm.influencePoints.toFloat() / maxTrackPts).coerceIn(0.08f, 1f) },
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

            // iWar Regglippee Controls & Brushes Card
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "REGGLIPPEE STEERING & GROWTH CONTROLS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { isRunning = !isRunning },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("island_play_pause_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRunning) trustColors.drift else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isRunning) "Pause" else "Simulate")
                        }

                        OutlinedButton(
                            onClick = {
                                val rng = Random(System.nanoTime())
                                val (nextWorld, promotions) = stepIwarHabigerWorld(
                                    world, influence, velocity, ecosystem.weather, rng
                                )
                                world = nextWorld
                                sprintGen += 1
                                if (canvasPixelSize.width > 0 && canvasPixelSize.height > 0) {
                                    promotions.take(6).forEach { promo ->
                                        val (nx, ny) = hexCenterNormalized(
                                            promo.row,
                                            promo.col,
                                            canvasPixelSize.width.toFloat(),
                                            canvasPixelSize.height.toFloat(),
                                            world.cols,
                                            world.rows
                                        )
                                        spawnBurstParticles(
                                            particles, ripples, nx, ny, Color(0xFFFFDF7A), count = 10, rng = rng
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("island_step_button")
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Advance 1 turn", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+1")
                        }

                        OutlinedButton(
                            onClick = {
                                isRunning = false
                                syncCounter += 5
                                regglippeeCombo = 0
                                world = buildWorldFromContributions(influence, syncCounter)
                                sprintGen = 0
                                spawnBurstParticles(particles, ripples, 0.5f, 0.5f, Color(0xFF4CE8A7), count = 24)
                            },
                            modifier = Modifier.testTag("island_sync_contrib_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync from real workspace contributions", modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "SIM SPEED",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(1, 2, 4).forEach { mult ->
                            FilterChip(
                                selected = speedMultiplier == mult,
                                onClick = { speedMultiplier = mult },
                                label = { Text("${mult}x", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("island_speed_${mult}x")
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "CONTRIBUTOR VELOCITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "%.2fx".format(velocity),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = velocity,
                            onValueChange = { velocity = it },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier.testTag("island_velocity_slider")
                        )
                    }

                    Text(
                        text = "iWAR REGGLIPPEE BRUSH (TAP HEX)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IwarRegglippeeBrush.entries.forEach { brush ->
                            FilterChip(
                                selected = activeBrush == brush,
                                onClick = { activeBrush = brush },
                                label = { Text(brush.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("island_brush_${brush.name.lowercase()}")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onLogSnapshotToLedger(
                                "iWar Regglippee Island (${influence.tierTitle}) • ${influence.totalInfluencePoints} pts • " +
                                    "Flora=${ecosystem.floraDensityPercent}% • Weather=${ecosystem.weather.label} • " +
                                    "P(KING)=${ecosystem.pKingBalance}% • Blooms=${world.bloomCount()} • Turn +$sprintGen"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("island_log_snapshot_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Seal iWar Island Snapshot to SHA-256 Ledger")
                    }
                }
            }
        }
    }

    val viewModeBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IslandViewMode.entries.forEach { mode ->
                val icon = when (mode) {
                    IslandViewMode.VECTOR_SIEGE -> Icons.Rounded.TrackChanges
                    IslandViewMode.ARCHIPELAGO -> Icons.Rounded.Landscape
                    IslandViewMode.ISMP_ACRYLIC -> Icons.Rounded.Layers
                }
                FilterChip(
                    selected = viewMode == mode,
                    onClick = {
                        viewMode = mode
                        if (mode != IslandViewMode.VECTOR_SIEGE) isSiegeRunning = false
                        if (mode != IslandViewMode.ARCHIPELAGO) isRunning = false
                    },
                    leadingIcon = {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag(mode.tag)
                )
            }
        }
    }

    val vectorSiegeContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WarRoomAiScenarioCard(
                scenario = uiState.warRoomScenario,
                running = uiState.warRoomRunning,
                error = uiState.warRoomError,
                isOfflineMock = uiState.isOfflineMock,
                onGenerateScenario = onGenerateWarRoomScenario,
                onDeployToRadar = { aiDrill ->
                    val mapped = IwarAttackScenario.entries.firstOrNull {
                        it.name.equals(aiDrill.recommendedScenario, ignoreCase = true)
                    } ?: IwarAttackScenario.DRIFT_INCURSION
                    val prepared = siegeState.copy(
                        scenario = mapped,
                        attackIntensity = aiDrill.recommendedIntensity.coerceIn(0.6f, 2.0f),
                        lastEventSummary = "AI War-Room deployed '${aiDrill.title}' (${mapped.label} @ ${"%.1fx".format(aiDrill.recommendedIntensity)} targeting ${aiDrill.targetTrack})."
                    )
                    val (nextWorld, nextSiege) = stepVectorSiegeTurn(
                        world, prepared, influence, Random(System.nanoTime())
                    )
                    world = nextWorld
                    siegeState = nextSiege
                },
                onDismiss = onDismissWarRoomScenario
            )
            IwarVectorAttackVisualizerSection(
                world = world,
                siege = siegeState,
                influence = influence,
                isSiegeRunning = isSiegeRunning,
                animTimeSec = animTimeSec,
                frameTick = frameCounter,
                geofenceOverlayName = if (preferences.geofenceProjectedOnRadar) preferences.geofenceZoneName else null,
                geofenceRadiusMeters = preferences.geofenceRadiusMeters,
                reducedMotion = preferences.sentinelReducedMotion,
            onOpenGeofenceConfig = onOpenGeofenceConfig,
            onToggleSiegeRunning = { isSiegeRunning = !isSiegeRunning },
            onStepSingleTick = {
                val (nextWorld, nextSiege) = stepVectorSiegeTurn(
                    world, siegeState, influence, Random(System.nanoTime())
                )
                world = nextWorld
                siegeState = nextSiege
            },
            onLaunchAttackVolley = {
                val boosted = siegeState.copy(attackIntensity = (siegeState.attackIntensity + 0.35f).coerceAtMost(2.0f))
                val (nextWorld, nextSiege) = stepVectorSiegeTurn(
                    world, boosted, influence, Random(System.nanoTime())
                )
                world = nextWorld
                siegeState = nextSiege.copy(attackIntensity = siegeState.attackIntensity)
            },
            onResetSiege = {
                isSiegeRunning = false
                syncCounter += 3
                val fresh = buildWorldFromContributions(influence, syncCounter)
                world = fresh
                siegeState = createInitialVectorSiegeState(fresh, influence)
            },
            onSelectScenario = { scenario ->
                siegeState = siegeState.copy(
                    scenario = scenario,
                    lastEventSummary = "Scenario switched to ${scenario.label}: ${scenario.description}"
                )
            },
            onChangeIntensity = { intensity ->
                siegeState = siegeState.copy(attackIntensity = intensity)
            },
            onSelectTool = { tool ->
                siegeState = siegeState.copy(activeTool = tool)
            },
            onTapHex = { r, c ->
                val (nextWorld, nextSiege) = applyTacticalTapToSiege(
                    world, siegeState, r, c, Random(System.nanoTime())
                )
                world = nextWorld
                siegeState = nextSiege
            },
            onSealSiegeToLedger = {
                onLogSnapshotToLedger(
                    "iWar Vector Siege [${siegeState.scenario.label}] T+${siegeState.turn} • " +
                        "Control=${siegeState.territoryControlPct}% • AegisDef=${siegeState.defenseIntegrityPct}% • " +
                        "Expansions=${siegeState.totalExpansions} • Intercepts=${siegeState.totalIntercepts} • " +
                        "Breaches=${siegeState.totalBreaches} • Influence=${influence.totalInfluencePoints}pts"
                )
            }
        )
        }
    }

    val headerTitle = when (viewMode) {
        IslandViewMode.VECTOR_SIEGE -> "iWar Vector Siege Radar"
        IslandViewMode.ARCHIPELAGO -> "iWar Regglippee Island"
        IslandViewMode.ISMP_ACRYLIC -> "Geminisland ISMP Acrylic"
    }
    val headerSubtitle = when (viewMode) {
        IslandViewMode.VECTOR_SIEGE -> "Live territorial expansion vectors & Aegis defenses under simulated attack waves"
        IslandViewMode.ARCHIPELAGO -> "Living Habiger archipelago with dynamic water, flora density & weather"
        IslandViewMode.ISMP_ACRYLIC -> "Ortho-stereo Z0–Z4 acrylic stack • 6-frame OBSERVE→SETTLE Zz[persist]"
    }

    if (isWideScreen) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1.22f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    SectionHeader(
                        title = headerTitle,
                        subtitle = headerSubtitle,
                        trailing = {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    )
                }
                item { viewModeBar() }
                when (viewMode) {
                    IslandViewMode.VECTOR_SIEGE -> item { vectorSiegeContent() }
                    IslandViewMode.ARCHIPELAGO -> item { mapCard() }
                    IslandViewMode.ISMP_ACRYLIC -> item {
                        IsmpAcrylicStackSection(
                            world = world,
                            influence = influence,
                            ecosystem = ecosystem,
                            animTimeSec = animTimeSec,
                            frameTick = frameCounter,
                            onLogSnapshotToLedger = onLogSnapshotToLedger
                        )
                    }
                }
                item { SovereignBrailleFooter() }
            }
            LazyColumn(
                modifier = Modifier.weight(0.95f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item { controlsAndEcosystemColumn() }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = headerTitle,
                    subtitle = headerSubtitle,
                    trailing = {
                        TelemetryPill(
                            text = if (viewMode == IslandViewMode.VECTOR_SIEGE) {
                                "${siegeState.territoryControlPct}% CTRL"
                            } else {
                                "${ecosystem.floraDensityPercent}% FLORA"
                            },
                            color = trustColors.verified
                        )
                    }
                )
            }
            item { viewModeBar() }
            when (viewMode) {
                IslandViewMode.VECTOR_SIEGE -> item { vectorSiegeContent() }
                IslandViewMode.ARCHIPELAGO -> {
                    item { mapCard() }
                    item { controlsAndEcosystemColumn() }
                }
                IslandViewMode.ISMP_ACRYLIC -> item {
                    IsmpAcrylicStackSection(
                        world = world,
                        influence = influence,
                        ecosystem = ecosystem,
                        animTimeSec = animTimeSec,
                        frameTick = frameCounter,
                        onLogSnapshotToLedger = onLogSnapshotToLedger
                    )
                }
            }
            item { SovereignBrailleFooter() }
        }
    }
}

@Composable
private fun AnimatedIwarIslandCanvas(
    world: DevIslandWorld,
    ecosystem: EcosystemMetrics,
    animTimeSec: Float,
    frameTick: Long,
    particles: List<IslandParticle>,
    ripples: List<WaterRipple>,
    onSizeMeasured: (IntSize) -> Unit,
    onTapCell: (row: Int, col: Int, nx: Float, ny: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val sectorDividerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val weather = ecosystem.weather
    val floraFactor = ecosystem.floraDensityPercent / 100f

    val oceanBgColors = when (weather) {
        IslandWeather.SOLAR_RADIANCE -> listOf(Color(0xFF0E3554), Color(0xFF071A2E))
        IslandWeather.TRADE_BREEZE -> listOf(Color(0xFF0D2E49), Color(0xFF071626))
        IslandWeather.MONSOON_SURGE -> listOf(Color(0xFF0A243A), Color(0xFF05111E))
        IslandWeather.DRIFT_SQUALL -> listOf(Color(0xFF1A1629), Color(0xFF080D18))
    }

    Box(
        modifier = modifier
            .background(Brush.radialGradient(oceanBgColors))
            .onSizeChanged { onSizeMeasured(it) }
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
                    var bestCx = tapOffset.x
                    var bestCy = tapOffset.y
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
                                bestCx = cx
                                bestCy = cy
                            }
                        }
                    }
                    if (bestR in 0 until world.rows && bestC in 0 until world.cols && bestDist <= hexRadius * 1.18f) {
                        onTapCell(bestR, bestC, (bestCx / w).coerceIn(0f, 1f), (bestCy / h).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick so Compose invalidates draw smoothly at 60fps
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val t = animTimeSec
            val chop = weather.waveChop

            // 1. Dynamic Ocean Swells & Shimmering Caustic Ribbons (background water layer)
            drawAnimatedOceanWaves(w, h, t, chop, weather)

            val hexRadius = computeHexRadius(w, h, world.cols, world.rows)
            val hexWidth = sqrt(3f) * hexRadius
            val vertStep = 1.5f * hexRadius
            val totalW = hexWidth * (world.cols + 0.5f)
            val totalH = vertStep * (world.rows - 1) + 2f * hexRadius
            val offsetX = (w - totalW) / 2f + hexWidth / 2f
            val offsetY = (h - totalH) / 2f + hexRadius

            val hexPath = Path()

            // 2. Hex Grid with Animated Coastal Surf, Flora Clusters & Sovereign Citadels
            for (r in 0 until world.rows) {
                val rowShift = if (r % 2 == 1) hexWidth / 2f else 0f
                val cy = offsetY + r * vertStep
                for (c in 0 until world.cols) {
                    val cx = offsetX + c * hexWidth + rowShift
                    val state = world.get(r, c)
                    val wavePhase = sin(t * (1.8f * chop) + c * 0.65f + r * 0.45f)

                    hexPath.reset()
                    val drawR = hexRadius * 0.94f
                    for (v in 0 until 6) {
                        val angleRad = ((60 * v - 30) * PI / 180.0)
                        val vx = cx + drawR * cos(angleRad).toFloat()
                        val vy = cy + drawR * sin(angleRad).toFloat()
                        if (v == 0) hexPath.moveTo(vx, vy) else hexPath.lineTo(vx, vy)
                    }
                    hexPath.close()

                    if (state == 0) {
                        // Animated deep water / coastal surf hex
                        val isCoastal = world.isCoastalWater(r, c)
                        val shimmerAlpha = (0.10f + 0.08f * wavePhase).coerceIn(0.03f, 0.25f)
                        val waterFill = if (isCoastal) {
                            Color(0xFF164A6A).copy(alpha = 0.55f + 0.14f * wavePhase)
                        } else {
                            Color(0xFF0A2138).copy(alpha = 0.45f + shimmerAlpha)
                        }
                        drawPath(path = hexPath, color = waterFill)
                        drawPath(path = hexPath, color = gridLineColor.copy(alpha = 0.18f), style = Stroke(0.6.dp.toPx()))

                        // Animated foaming coastal surf ring on land-adjacent ocean hexes
                        if (isCoastal) {
                            val foamPulse = 0.5f + 0.5f * sin(t * 2.5f * chop + (r + c) * 0.9f)
                            drawCircle(
                                color = Color(0xFF8BE8FF).copy(alpha = 0.16f + foamPulse * 0.22f),
                                radius = hexRadius * (0.42f + foamPulse * 0.28f),
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                    } else {
                        val fillColor = when (state) {
                            1 -> Color(0xFF1F6E7F) // Peasant Shoal
                            2 -> Color(0xFFD97D3A) // Militia Reef
                            3 -> Color(0xFF2EB872) // Noble Flora Grove
                            4 -> Color(0xFFB5BE3E) // KING Balance Citadel
                            5 -> Color(0xFFE5B84B) // Regglippee Sovereign Bloom
                            else -> Color(0xFF1F6E7F)
                        }
                        drawPath(path = hexPath, color = fillColor)

                        // Soft sunlit top rim bevel
                        val borderColor = when (state) {
                            5 -> Color(0xFFFFF4C8).copy(alpha = 0.85f + 0.15f * sin(t * 3.5f))
                            4 -> Color(0xFFFFE38E).copy(alpha = 0.72f)
                            3 -> Color(0xFF89F7B7).copy(alpha = 0.45f)
                            else -> gridLineColor
                        }
                        drawPath(
                            path = hexPath,
                            color = borderColor,
                            style = Stroke(width = if (state >= 4) 1.4.dp.toPx() else 0.8.dp.toPx())
                        )

                        // Flora Canopy Tufts driven by real-time floraDensityPercent
                        if (state == 1 || state == 3 || state == 4) {
                            val swayX = sin(t * (1.6f * chop) + r * 0.7f + c * 1.1f) * hexRadius * 0.08f
                            val canopyScale = (0.45f + floraFactor * 0.55f).coerceIn(0.4f, 1.0f)
                            val tuftColor = when (state) {
                                1 -> Color(0xFF5EE0A8).copy(alpha = 0.55f * canopyScale)
                                3 -> Color(0xFF7AF79F).copy(alpha = 0.78f * canopyScale)
                                else -> Color(0xFFFFE585).copy(alpha = 0.72f)
                            }
                            drawCircle(
                                color = tuftColor,
                                radius = hexRadius * 0.22f * canopyScale,
                                center = Offset(cx + swayX, cy - hexRadius * 0.10f)
                            )
                            if (floraFactor > 0.48f && state >= 3) {
                                drawCircle(
                                    color = Color(0xFFB8FFA6).copy(alpha = 0.62f * canopyScale),
                                    radius = hexRadius * 0.13f * canopyScale,
                                    center = Offset(cx - hexRadius * 0.2f + swayX, cy + hexRadius * 0.14f)
                                )
                            }
                        }

                        // KING (4) & Regglippee Sovereign Bloom (5) radiant pulse core
                        if (state == 5) {
                            val pulse = 0.5f + 0.5f * sin(t * 3.8f + (r + c) * 0.6f)
                            drawCircle(
                                color = Color(0xFFFFF2B8).copy(alpha = 0.25f + pulse * 0.35f),
                                radius = hexRadius * (0.52f + pulse * 0.22f),
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color(0xFF1A1300),
                                radius = hexRadius * 0.26f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color(0xFFFFE580),
                                radius = hexRadius * 0.12f,
                                center = Offset(cx, cy)
                            )
                        } else if (state == 4) {
                            drawCircle(
                                color = Color(0xFFE5B84B).copy(alpha = 0.8f),
                                radius = hexRadius * 0.19f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }

            // 3. Sector Crosshairs (Android / ChromeOS / EdgeOS / Servo)
            drawLine(
                color = sectorDividerColor,
                start = Offset(w / 2f, 8f),
                end = Offset(w / 2f, h - 8f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = sectorDividerColor,
                start = Offset(8f, h / 2f),
                end = Offset(w - 8f, h / 2f),
                strokeWidth = 1.dp.toPx()
            )

            // 4. Expanding Water & Phase-Nudge Ripples
            val minDim = minOf(w, h)
            for (rip in ripples) {
                val radius = minDim * rip.maxRadiusFraction * rip.progress
                val alpha = (1f - rip.progress).coerceIn(0f, 1f) * 0.78f
                drawCircle(
                    color = rip.color.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(rip.x * w, rip.y * h),
                    style = Stroke(width = (2.2f * (1f - rip.progress * 0.6f)).dp.toPx())
                )
            }

            // 5. Smooth Living Particles (Golden Spores, Flora Pollen, Rain, Wind, Tap Bursts)
            for (p in particles) {
                val px = p.x * w
                val py = p.y * h
                val col = p.color.copy(alpha = p.alpha.coerceIn(0f, 1f))
                when (p.kind) {
                    ParticleKind.RAIN_DROP -> {
                        drawLine(
                            color = col,
                            start = Offset(px, py),
                            end = Offset(px + p.vx * 18f, py + p.vy * 16f),
                            strokeWidth = p.radiusDp.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    ParticleKind.WIND_STREAK -> {
                        drawLine(
                            color = col,
                            start = Offset(px - 18f, py),
                            end = Offset(px + 18f, py + p.vy * 10f),
                            strokeWidth = p.radiusDp.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    ParticleKind.GOLDEN_SPORE, ParticleKind.BURST_SPARK -> {
                        val rPx = p.radiusDp.dp.toPx()
                        drawCircle(
                            color = col.copy(alpha = (p.alpha * 0.32f).coerceIn(0f, 1f)),
                            radius = rPx * 2.4f,
                            center = Offset(px, py)
                        )
                        drawCircle(
                            color = col,
                            radius = rPx,
                            center = Offset(px, py)
                        )
                    }
                    ParticleKind.FLORA_POLLEN -> {
                        drawCircle(
                            color = col,
                            radius = p.radiusDp.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }
            }

            // 6. Atmospheric Weather Overlay (Solar Rays or Drift Squall Flash)
            if (weather == IslandWeather.SOLAR_RADIANCE) {
                val sunPulse = 0.06f + 0.04f * sin(t * 1.1f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFFDF80).copy(alpha = sunPulse),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(w * 0.85f, h * 0.85f)
                    )
                )
            } else if (weather == IslandWeather.DRIFT_SQUALL) {
                // Occasional subtle atmospheric lightning pulse
                val flash = sin(t * 5.7f) * sin(t * 13.3f)
                if (flash > 0.92f) {
                    drawRect(color = Color(0xFFFFB4B8).copy(alpha = (flash - 0.92f) * 2.2f))
                }
            }
        }
    }
}

private fun DrawScope.drawAnimatedOceanWaves(
    w: Float,
    h: Float,
    t: Float,
    chop: Float,
    weather: IslandWeather
) {
    val waveColor = when (weather) {
        IslandWeather.SOLAR_RADIANCE -> Color(0xFF4AD2F5).copy(alpha = 0.14f)
        IslandWeather.TRADE_BREEZE -> Color(0xFF3CBCE0).copy(alpha = 0.13f)
        IslandWeather.MONSOON_SURGE -> Color(0xFF69C5EA).copy(alpha = 0.16f)
        IslandWeather.DRIFT_SQUALL -> Color(0xFF8CA5D9).copy(alpha = 0.15f)
    }

    val wavePath = Path()
    val bands = 6
    for (b in 0 until bands) {
        val baseY = h * ((b + 0.5f) / bands)
        val amp = (3.5f + b % 2 * 2f) * chop
        val freq = 0.018f + (b % 3) * 0.004f
        val speed = (1.1f + b * 0.18f) * chop
        wavePath.reset()
        var x = 0f
        val step = (w / 24f).coerceAtLeast(10f)
        while (x <= w + step) {
            val y = baseY + sin(x * freq + t * speed + b * 1.4f) * amp
            if (x == 0f) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            x += step
        }
        drawPath(
            path = wavePath,
            color = waveColor,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun IslandMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun IslandLegendChip(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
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

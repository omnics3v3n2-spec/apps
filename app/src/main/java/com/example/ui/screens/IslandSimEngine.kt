package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.FlagStage
import com.example.data.model.PlatformTrack
import com.example.data.model.ProbeStatus
import com.example.viewmodel.TrustAgentUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * iWar Protocol × Regglippee Game — Habiger Cellular Automata & Dev Ecosystem Engine.
 *
 * Tile States (Habiger × Dev Contribution mapping):
 * 0 = Void Sea (.)            — Uncharted ocean / unseeded cells
 * 1 = Peasant Shoal (P)       — Draft commits, coastal settlement, emergent flora sprouts
 * 2 = Militia Reef (M)        — Active canary flags / open concerns, tyranny & drift tension
 * 3 = Noble Grove (N)         — Verified SHA-256 endpoints & mitigating playbooks, lush canopy
 * 4 = King Balance Citadel(K) — Mixed constitution balance; optimal sealed TrustGates
 * 5 = Regglippee Bloom (◈)    — Apex golden resonance bloom where multi-track mastery converges
 */
internal const val GRID_COLS = 15
internal const val GRID_ROWS = 13

enum class IwarRegglippeeBrush(val label: String) {
    PHASE_NUDGE("Phase-Nudge (KING)"),
    REGGLIPPEE_FLIP("Regglippee Flip"),
    SEED_FLORA("Seed Flora (+Commit)"),
    DRIFT_EROSION("Drift Squall (-Tile)")
}

enum class IslandWeather(
    val label: String,
    val subtitle: String,
    val windKnots: Int,
    val precipitationPct: Int,
    val waveChop: Float
) {
    SOLAR_RADIANCE(
        label = "Solar Radiance",
        subtitle = "Zero tamper drift • High sealed-gate harmony & lush bloom",
        windKnots = 7,
        precipitationPct = 5,
        waveChop = 0.65f
    ),
    TRADE_BREEZE(
        label = "Trade Breeze",
        subtitle = "Steady multi-track shipping • Pollen carrying across sectors",
        windKnots = 16,
        precipitationPct = 22,
        waveChop = 1.0f
    ),
    MONSOON_SURGE(
        label = "Monsoon Surge",
        subtitle = "High contributor velocity • Rapid flora & reef expansion",
        windKnots = 28,
        precipitationPct = 68,
        waveChop = 1.45f
    ),
    DRIFT_SQUALL(
        label = "Drift Squall",
        subtitle = "Active SHA-256 drift or kill-switch storm • Steer toward KING",
        windKnots = 44,
        precipitationPct = 92,
        waveChop = 2.0f
    )
}

internal data class TrackInfluenceMetrics(
    val track: PlatformTrack,
    val sealedGates: Int,
    val totalGates: Int,
    val activeFlags: Int,
    val killedFlags: Int,
    val verifiedEndpoints: Int,
    val driftEndpoints: Int,
    val completedSteps: Int,
    val influencePoints: Int
)

internal data class DevInfluenceSummary(
    val totalInfluencePoints: Int,
    val sealedGates: Int,
    val totalGates: Int,
    val promotedFlags: Int,
    val killedFlags: Int,
    val verifiedEndpoints: Int,
    val driftEndpoints: Int,
    val openCriticalConcerns: Int,
    val completedPlaybookSteps: Int,
    val auditBlocks: Int,
    val avgOptimality: Int,
    val tracks: List<TrackInfluenceMetrics>,
    val tierTitle: String
)

internal data class EcosystemMetrics(
    val floraDensityPercent: Int,
    val biomeStage: String,
    val weather: IslandWeather,
    val pKingBalance: Int,
    val pOligarchy: Int,
    val pTyranny: Int,
    val resonanceScore: Int
)

internal class DevIslandWorld(
    val cols: Int = GRID_COLS,
    val rows: Int = GRID_ROWS,
    val cells: IntArray
) {
    fun get(r: Int, c: Int): Int = if (r in 0 until rows && c in 0 until cols) cells[r * cols + c] else 0
    fun landCount(): Int = cells.count { it >= 1 }
    fun canopyCount(): Int = cells.count { it >= 3 }
    fun kingCount(): Int = cells.count { it == 4 }
    fun bloomCount(): Int = cells.count { it == 5 }
    fun militiaCount(): Int = cells.count { it == 2 }
    fun landPercent(): Int = ((landCount() * 100f) / (cols * rows)).toInt()

    fun isCoastalWater(r: Int, c: Int): Boolean {
        if (get(r, c) != 0) return false
        return hexNeighbors(r, c).any { (nr, nc) -> get(nr, nc) >= 1 }
    }

    fun sectorForCell(r: Int, c: Int): PlatformTrack = when {
        r < rows / 2 && c < cols / 2 -> PlatformTrack.ANDROID
        r < rows / 2 && c >= cols / 2 -> PlatformTrack.CHROMEOS
        r >= rows / 2 && c < cols / 2 -> PlatformTrack.EDGEOS
        else -> PlatformTrack.SERVO
    }
}

internal data class CellPromotion(val row: Int, val col: Int, val newState: Int)

internal enum class ParticleKind {
    GOLDEN_SPORE,
    FLORA_POLLEN,
    RAIN_DROP,
    WIND_STREAK,
    BURST_SPARK
}

internal data class IslandParticle(
    var x: Float,       // normalized 0..1 of canvas width
    var y: Float,       // normalized 0..1 of canvas height
    var vx: Float,      // normalized units/sec
    var vy: Float,
    var radiusDp: Float,
    var alpha: Float,
    var life: Float,
    var maxLife: Float,
    val color: Color,
    val kind: ParticleKind,
    val phase: Float = 0f
)

internal data class WaterRipple(
    val x: Float,       // normalized 0..1
    val y: Float,
    var progress: Float, // 0..1
    val maxRadiusFraction: Float,
    val color: Color
)

internal fun hexNeighbors(r: Int, c: Int): List<Pair<Int, Int>> {
    val offsets = if (r % 2 == 0) {
        listOf(-1 to -1, -1 to 0, 0 to -1, 0 to 1, 1 to -1, 1 to 0)
    } else {
        listOf(-1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to 0, 1 to 1)
    }
    return offsets.map { (dr, dc) -> (r + dr) to (c + dc) }
        .filter { (nr, nc) -> nr in 0 until GRID_ROWS && nc in 0 until GRID_COLS }
}

internal fun computeHexRadius(width: Float, height: Float, cols: Int, rows: Int): Float {
    val maxRByWidth = (width * 0.94f) / (sqrt(3f) * (cols + 0.5f))
    val maxRByHeight = (height * 0.94f) / (1.5f * (rows - 1) + 2f)
    return min(maxRByWidth, maxRByHeight).coerceAtLeast(4f)
}

internal fun hexCenterNormalized(r: Int, c: Int, w: Float, h: Float, cols: Int, rows: Int): Pair<Float, Float> {
    if (w <= 0f || h <= 0f) return 0.5f to 0.5f
    val hexRadius = computeHexRadius(w, h, cols, rows)
    val hexWidth = sqrt(3f) * hexRadius
    val vertStep = 1.5f * hexRadius
    val totalW = hexWidth * (cols + 0.5f)
    val totalH = vertStep * (rows - 1) + 2f * hexRadius
    val offsetX = (w - totalW) / 2f + hexWidth / 2f
    val offsetY = (h - totalH) / 2f + hexRadius
    val rowShift = if (r % 2 == 1) hexWidth / 2f else 0f
    return ((offsetX + c * hexWidth + rowShift) / w) to ((offsetY + r * vertStep) / h)
}

internal fun computeDevInfluence(state: TrustAgentUiState): DevInfluenceSummary {
    val trackMetrics = PlatformTrack.entries.map { track ->
        val gates = state.trustGates.filter { it.trackEnum() == track }
        val sealedGates = gates.count { it.tamperSealed }
        val avgOpt = if (gates.isEmpty()) 0 else gates.map { it.optimalityScore }.average().toInt()
        val flags = state.featureFlags.filter { it.trackEnum() == track }
        val activeFlags = flags.count { it.enabled && !it.killSwitchActive }
        val lockedFlags = flags.count { it.stageEnum() == FlagStage.LOCKED }
        val killedFlags = flags.count { it.killSwitchActive }
        val endpoints = state.endpoints.filter { it.trackEnum() == track }
        val verifiedEps = endpoints.count { it.probeStatusEnum() == ProbeStatus.VERIFIED }
        val driftEps = endpoints.count { it.probeStatusEnum() == ProbeStatus.DRIFT_DETECTED }
        val concerns = state.concerns.filter { it.trackEnum() == track }
        val completedSteps = concerns.sumOf { it.completedStepIndices.size }
        val resolvedConcerns = concerns.count {
            it.statusEnum() == ConcernStatus.VERIFIED || it.statusEnum() == ConcernStatus.CLOSED
        }
        val trackAudit = state.auditLedger.count { it.platformTrack == track.name }

        val points = (
            sealedGates * 85 +
                avgOpt +
                activeFlags * 45 +
                lockedFlags * 40 +
                verifiedEps * 70 +
                completedSteps * 25 +
                resolvedConcerns * 75 +
                trackAudit * 18 -
                killedFlags * 30 -
                driftEps * 25
            ).coerceAtLeast(15)

        TrackInfluenceMetrics(
            track = track,
            sealedGates = sealedGates,
            totalGates = gates.size,
            activeFlags = activeFlags,
            killedFlags = killedFlags,
            verifiedEndpoints = verifiedEps,
            driftEndpoints = driftEps,
            completedSteps = completedSteps,
            influencePoints = points
        )
    }

    val systemAuditBonus = state.auditLedger.size * 15
    val totalPoints = trackMetrics.sumOf { it.influencePoints } + systemAuditBonus
    val avgOpt = if (state.trustGates.isEmpty()) 80 else state.trustGates.map { it.optimalityScore }.average().toInt()
    val tierTitle = when {
        totalPoints >= 1100 -> "KING Balance Architect"
        totalPoints >= 750 -> "Sovereign Fleet Maintainer"
        totalPoints >= 450 -> "Noble Trust Steward"
        else -> "Frontier Settler"
    }

    return DevInfluenceSummary(
        totalInfluencePoints = totalPoints,
        sealedGates = state.trustGates.count { it.tamperSealed },
        totalGates = state.trustGates.size,
        promotedFlags = state.featureFlags.count {
            it.stageEnum() == FlagStage.STAGED || it.stageEnum() == FlagStage.LOCKED
        },
        killedFlags = state.featureFlags.count { it.killSwitchActive },
        verifiedEndpoints = state.endpoints.count { it.probeStatusEnum() == ProbeStatus.VERIFIED },
        driftEndpoints = state.endpoints.count { it.probeStatusEnum() == ProbeStatus.DRIFT_DETECTED },
        openCriticalConcerns = state.concerns.count {
            it.statusEnum() != ConcernStatus.CLOSED && it.severityEnum() == ConcernSeverity.CRITICAL
        },
        completedPlaybookSteps = state.concerns.sumOf { it.completedStepIndices.size },
        auditBlocks = state.auditLedger.size,
        avgOptimality = avgOpt,
        tracks = trackMetrics,
        tierTitle = tierTitle
    )
}

internal fun computeEcosystemMetrics(
    world: DevIslandWorld,
    influence: DevInfluenceSummary,
    velocityMultiplier: Float,
    regglippeeCombo: Int,
    weatherOverride: IslandWeather?
): EcosystemMetrics {
    val land = world.landCount().coerceAtLeast(1)
    val canopyRatio = world.canopyCount().toFloat() / land
    val contribFloraBoost = (
        influence.sealedGates * 6 +
            influence.verifiedEndpoints * 8 +
            influence.completedPlaybookSteps * 4 +
            influence.promotedFlags * 5 -
            influence.driftEndpoints * 12 -
            influence.killedFlags * 10
        )
    val floraDensity = ((canopyRatio * 55f) + 22f + contribFloraBoost + regglippeeCombo * 2)
        .toInt()
        .coerceIn(6, 100)

    val biomeStage = when {
        floraDensity >= 82 -> "Sovereign Regglippee Biosphere"
        floraDensity >= 62 -> "Lush Noble Emerald Canopy"
        floraDensity >= 38 -> "Coastal Peasant Grove"
        else -> "Emergent Volcanic Shoal"
    }

    val autoWeather = when {
        influence.driftEndpoints > 0 || influence.killedFlags > 0 || influence.openCriticalConcerns >= 2 ->
            IslandWeather.DRIFT_SQUALL
        velocityMultiplier >= 1.45f || influence.auditBlocks >= 8 ->
            IslandWeather.MONSOON_SURGE
        influence.avgOptimality >= 86 && influence.sealedGates >= 2 && floraDensity >= 65 ->
            IslandWeather.SOLAR_RADIANCE
        else ->
            IslandWeather.TRADE_BREEZE
    }
    val weather = weatherOverride ?: autoWeather

    // iWar Anacyclosis Attractor probabilities: P(KING) vs P(OLIGARCHY) vs P(TYRANNY)
    val kingAndBloom = world.kingCount() + world.bloomCount() * 2
    val kingRaw = (18 + (kingAndBloom * 100f / (land + 10f)) * 1.15f + influence.sealedGates * 6 - influence.driftEndpoints * 14).toInt()
    val tyrannyRaw = (6 + (world.militiaCount() * 55f / (land + 8f)) + influence.killedFlags * 12 + influence.driftEndpoints * 14).toInt()
    val pKing = kingRaw.coerceIn(8, 86)
    val pTyranny = tyrannyRaw.coerceIn(3, (96 - pKing).coerceAtLeast(3))
    val pOligarchy = (100 - pKing - pTyranny).coerceAtLeast(2)

    val resonanceScore = (
        influence.totalInfluencePoints +
            floraDensity * 4 +
            pKing * 5 +
            regglippeeCombo * 35
        )

    return EcosystemMetrics(
        floraDensityPercent = floraDensity,
        biomeStage = biomeStage,
        weather = weather,
        pKingBalance = pKing,
        pOligarchy = pOligarchy,
        pTyranny = pTyranny,
        resonanceScore = resonanceScore
    )
}

internal fun buildWorldFromContributions(summary: DevInfluenceSummary, seed: Int = 7): DevIslandWorld {
    val arr = IntArray(GRID_ROWS * GRID_COLS) { 0 }
    val rng = Random(seed + summary.totalInfluencePoints)

    val anchors = mapOf(
        PlatformTrack.ANDROID to (3.5 to 4.0),
        PlatformTrack.CHROMEOS to (3.5 to 10.5),
        PlatformTrack.EDGEOS to (9.0 to 4.0),
        PlatformTrack.SERVO to (9.0 to 10.5)
    )

    val centerR = GRID_ROWS / 2.0
    val centerC = GRID_COLS / 2.0
    val hubRadius = (1.2 + (summary.auditBlocks.coerceAtMost(12) * 0.14)).coerceAtMost(2.9)

    for (r in 0 until GRID_ROWS) {
        for (c in 0 until GRID_COLS) {
            var bestLevel = 0
            val distHub = hypot(r - centerR, c - centerC)
            if (distHub < hubRadius * 0.6 && summary.sealedGates >= 2) {
                bestLevel = maxOf(bestLevel, 5)
            } else if (distHub < hubRadius) {
                bestLevel = maxOf(bestLevel, if (summary.auditBlocks >= 3) 4 else 3)
            }

            summary.tracks.forEach { tm ->
                val (ar, ac) = anchors[tm.track] ?: return@forEach
                val dist = hypot(r - ar, c - ac)
                val normalized = (tm.influencePoints / 260.0).coerceIn(0.28, 1.48)
                val radius = 1.65 + normalized * 2.1
                val level = when {
                    dist < 0.95 && tm.sealedGates > 0 -> 5
                    dist < radius * 0.45 -> if (tm.sealedGates > 0) 4 else 3
                    dist < radius * 0.72 -> if (tm.verifiedEndpoints > 0 || tm.completedSteps > 0) 3 else 2
                    dist < radius -> if (rng.nextFloat() < 0.78f) 2 else 1
                    dist < radius + 0.85 -> if (rng.nextFloat() < 0.68f) 1 else 0
                    else -> 0
                }
                if (level > bestLevel) bestLevel = level
            }
            arr[r * GRID_COLS + c] = bestLevel
        }
    }
    return DevIslandWorld(cells = arr)
}

/**
 * Executes one generation of the iWar Regglippee × Habiger Cellular Automaton:
 * Faithful to Uprising (P->M), Revolt (M->P), Nobility (M->N), Empire (N->K),
 * Decay (K->N), Collapse (N->Void), plus Regglippee Sovereign Bloom (K->5) when dev influence surges.
 */
internal fun stepIwarHabigerWorld(
    current: DevIslandWorld,
    summary: DevInfluenceSummary,
    velocityMultiplier: Float,
    weather: IslandWeather,
    rng: Random
): Pair<DevIslandWorld, List<CellPromotion>> {
    val next = current.cells.copyOf()
    val promotions = mutableListOf<CellPromotion>()
    val trackBoost = summary.tracks.associate { tm ->
        tm.track to (0.65f + (tm.influencePoints / 250f).coerceIn(0.22f, 1.45f))
    }
    val weatherGrowthMod = when (weather) {
        IslandWeather.SOLAR_RADIANCE -> 1.25f
        IslandWeather.TRADE_BREEZE -> 1.05f
        IslandWeather.MONSOON_SURGE -> 1.32f
        IslandWeather.DRIFT_SQUALL -> 0.78f
    }

    for (r in 0 until current.rows) {
        for (c in 0 until current.cols) {
            val idx = r * current.cols + c
            val state = current.cells[idx]
            val sector = current.sectorForCell(r, c)
            val sectorPower = (trackBoost[sector] ?: 1f) * velocityMultiplier * weatherGrowthMod
            val neighbors = hexNeighbors(r, c).map { (nr, nc) -> current.get(nr, nc) }
            val liveN = neighbors.count { it >= 1 }
            val peasantN = neighbors.count { it == 1 }
            val nobleN = neighbors.count { it == 3 }
            val kingN = neighbors.count { it >= 4 }

            val newState = when (state) {
                0 -> { // Void Sea -> Peasant Shoal colonization
                    if (liveN >= 2 && rng.nextFloat() < 0.22f * sectorPower) 1 else 0
                }
                1 -> { // Peasant (P) -> Militia uprising OR Noble elevation under King balance
                    when {
                        kingN >= 1 && rng.nextFloat() < 0.34f * sectorPower -> 3
                        peasantN >= 3 && rng.nextFloat() < 0.30f -> 2
                        liveN >= 3 && rng.nextFloat() < 0.26f * sectorPower -> 3
                        liveN == 0 && rng.nextFloat() < 0.22f -> 0
                        else -> 1
                    }
                }
                2 -> { // Militia (M) -> Nobility (N) or Revolt (P)
                    when {
                        nobleN >= 2 && rng.nextFloat() < 0.36f * sectorPower -> 3
                        kingN >= 1 && rng.nextFloat() < 0.32f * sectorPower -> 3
                        peasantN >= 4 && rng.nextFloat() < 0.25f -> 1
                        weather == IslandWeather.DRIFT_SQUALL && rng.nextFloat() < 0.14f -> 2
                        else -> 2
                    }
                }
                3 -> { // Noble (N) -> Empire (K) or Collapse (Void)
                    when {
                        kingN >= 1 && liveN >= 4 && rng.nextFloat() < 0.30f * sectorPower -> 4
                        liveN < 2 && rng.nextFloat() < 0.20f -> 0
                        else -> 3
                    }
                }
                4 -> { // King Balance (K) -> Regglippee Sovereign Bloom (5) or Decay (N)
                    when {
                        liveN >= 5 && kingN <= 3 && rng.nextFloat() < 0.20f * sectorPower -> 5
                        liveN < 3 && rng.nextFloat() < 0.16f -> 3
                        else -> 4
                    }
                }
                5 -> { // Sovereign Bloom (◈) holds radiant balance unless isolated in storm
                    if (liveN <= 1 && weather == IslandWeather.DRIFT_SQUALL && rng.nextFloat() < 0.15f) 4 else 5
                }
                else -> state
            }
            next[idx] = newState
            if (newState > state && promotions.size < 18) {
                promotions += CellPromotion(r, c, newState)
            }
        }
    }
    return DevIslandWorld(cells = next) to promotions
}

internal fun applyBrushToWorld(
    world: DevIslandWorld,
    row: Int,
    col: Int,
    brush: IwarRegglippeeBrush
): Pair<DevIslandWorld, Int> {
    val updated = world.cells.copyOf()
    val idx = row * world.cols + col
    var comboDelta = 0
    when (brush) {
        IwarRegglippeeBrush.PHASE_NUDGE -> {
            // Kwame Ashanti resonance steering toward KING Balance & Sovereign Bloom
            updated[idx] = if (updated[idx] >= 4) 5 else 4
            hexNeighbors(row, col).forEach { (nr, nc) ->
                val nIdx = nr * world.cols + nc
                if (updated[nIdx] < 3) updated[nIdx] = (updated[nIdx] + 1).coerceAtMost(3)
            }
            comboDelta = 2
        }
        IwarRegglippeeBrush.REGGLIPPEE_FLIP -> {
            // Classic Regglippee wave-flip: flips center and cascades 6 neighbors along Habiger wheel
            updated[idx] = when (updated[idx]) {
                0 -> 3
                1, 2 -> 4
                3 -> 5
                4 -> 5
                else -> 3
            }
            hexNeighbors(row, col).forEach { (nr, nc) ->
                val nIdx = nr * world.cols + nc
                updated[nIdx] = when (updated[nIdx]) {
                    0 -> 1
                    1 -> 3
                    2 -> 3
                    3 -> 4
                    4 -> 5
                    else -> 4
                }
            }
            comboDelta = 3
        }
        IwarRegglippeeBrush.SEED_FLORA -> {
            updated[idx] = (updated[idx] + 2).coerceAtMost(4)
            hexNeighbors(row, col).forEach { (nr, nc) ->
                val nIdx = nr * world.cols + nc
                if (updated[nIdx] == 0) updated[nIdx] = 1
                else if (updated[nIdx] == 2) updated[nIdx] = 3
            }
            comboDelta = 1
        }
        IwarRegglippeeBrush.DRIFT_EROSION -> {
            updated[idx] = 0
            hexNeighbors(row, col).forEach { (nr, nc) ->
                val nIdx = nr * world.cols + nc
                updated[nIdx] = (updated[nIdx] - 1).coerceAtLeast(0)
            }
            comboDelta = -2
        }
    }
    return DevIslandWorld(cells = updated) to comboDelta
}

internal fun spawnBurstParticles(
    particles: MutableList<IslandParticle>,
    ripples: MutableList<WaterRipple>,
    nx: Float,
    ny: Float,
    accentColor: Color,
    count: Int = 20,
    rng: Random = Random.Default
) {
    ripples += WaterRipple(
        x = nx,
        y = ny,
        progress = 0f,
        maxRadiusFraction = 0.22f,
        color = accentColor
    )
    if (ripples.size > 16) ripples.removeAt(0)

    repeat(count) {
        val angle = rng.nextFloat() * (2f * PI.toFloat())
        val speed = 0.045f + rng.nextFloat() * 0.14f
        particles += IslandParticle(
            x = nx,
            y = ny,
            vx = cos(angle) * speed,
            vy = sin(angle) * speed - 0.025f,
            radiusDp = 1.6f + rng.nextFloat() * 2.4f,
            alpha = 0.95f,
            life = 0f,
            maxLife = 0.75f + rng.nextFloat() * 0.75f,
            color = accentColor,
            kind = ParticleKind.BURST_SPARK,
            phase = rng.nextFloat() * 6.28f
        )
    }
    while (particles.size > 160) {
        particles.removeAt(0)
    }
}

internal fun advanceParticlesAndRipples(
    dt: Float,
    particles: MutableList<IslandParticle>,
    ripples: MutableList<WaterRipple>,
    ecosystem: EcosystemMetrics,
    rng: Random
) {
    val safeDt = dt.coerceIn(0.001f, 0.05f)

    // 1. Update existing ripples
    val rippleIter = ripples.iterator()
    while (rippleIter.hasNext()) {
        val rip = rippleIter.next()
        rip.progress += safeDt * 0.75f
        if (rip.progress >= 1f) rippleIter.remove()
    }

    // 2. Update existing particles
    val iter = particles.iterator()
    while (iter.hasNext()) {
        val p = iter.next()
        p.life += safeDt
        if (p.life >= p.maxLife || p.x < -0.1f || p.x > 1.1f || p.y < -0.1f || p.y > 1.15f) {
            // Rain drops splash when hitting water
            if (p.kind == ParticleKind.RAIN_DROP && p.y > 0.2f && rng.nextFloat() < 0.22f && ripples.size < 14) {
                ripples += WaterRipple(
                    x = p.x.coerceIn(0.05f, 0.95f),
                    y = p.y.coerceIn(0.05f, 0.95f),
                    progress = 0f,
                    maxRadiusFraction = 0.055f,
                    color = Color(0xFF7AD7F0).copy(alpha = 0.55f)
                )
            }
            iter.remove()
            continue
        }
        val t = p.life / p.maxLife
        when (p.kind) {
            ParticleKind.GOLDEN_SPORE -> {
                p.x += (p.vx + sin(p.life * 2.8f + p.phase) * 0.015f) * safeDt
                p.y += p.vy * safeDt
                p.alpha = (sin(t * PI.toFloat())).coerceIn(0f, 1f) * 0.9f
            }
            ParticleKind.FLORA_POLLEN -> {
                p.x += (p.vx + cos(p.life * 2.2f + p.phase) * 0.02f) * safeDt
                p.y += p.vy * safeDt
                p.alpha = (sin(t * PI.toFloat())).coerceIn(0f, 1f) * 0.8f
            }
            ParticleKind.RAIN_DROP -> {
                p.x += p.vx * safeDt
                p.y += p.vy * safeDt
                p.alpha = (1f - t * 0.35f) * 0.72f
            }
            ParticleKind.WIND_STREAK -> {
                p.x += p.vx * safeDt
                p.y += p.vy * safeDt
                p.alpha = sin(t * PI.toFloat()).coerceIn(0f, 1f) * 0.48f
            }
            ParticleKind.BURST_SPARK -> {
                p.vx *= (1f - 2.2f * safeDt).coerceAtLeast(0.75f)
                p.vy *= (1f - 2.2f * safeDt).coerceAtLeast(0.75f)
                p.x += p.vx * safeDt
                p.y += p.vy * safeDt
                p.alpha = (1f - t) * 0.95f
            }
        }
    }

    // 3. Spawn ambient golden spores (scaled by KING Balance)
    val maxAmbient = 95
    if (particles.size < maxAmbient) {
        if (rng.nextFloat() < 0.25f + ecosystem.pKingBalance * 0.005f) {
            particles += IslandParticle(
                x = 0.12f + rng.nextFloat() * 0.76f,
                y = 0.16f + rng.nextFloat() * 0.74f,
                vx = (rng.nextFloat() - 0.5f) * 0.018f,
                vy = -0.022f - rng.nextFloat() * 0.026f,
                radiusDp = 1.6f + rng.nextFloat() * 1.9f,
                alpha = 0f,
                life = 0f,
                maxLife = 2.0f + rng.nextFloat() * 1.8f,
                color = Color(0xFFFFDF7A),
                kind = ParticleKind.GOLDEN_SPORE,
                phase = rng.nextFloat() * 6.28f
            )
        }

        // 4. Spawn emerald flora pollen (scaled by floraDensityPercent)
        if (rng.nextFloat() < ecosystem.floraDensityPercent * 0.008f) {
            particles += IslandParticle(
                x = 0.10f + rng.nextFloat() * 0.80f,
                y = 0.15f + rng.nextFloat() * 0.75f,
                vx = 0.018f + rng.nextFloat() * 0.025f,
                vy = -0.012f + (rng.nextFloat() - 0.5f) * 0.02f,
                radiusDp = 1.5f + rng.nextFloat() * 1.6f,
                alpha = 0f,
                life = 0f,
                maxLife = 1.8f + rng.nextFloat() * 1.5f,
                color = if (rng.nextBoolean()) Color(0xFF4CE8A7) else Color(0xFFA8F582),
                kind = ParticleKind.FLORA_POLLEN,
                phase = rng.nextFloat() * 6.28f
            )
        }

        // 5. Weather-driven particles
        when (ecosystem.weather) {
            IslandWeather.MONSOON_SURGE -> {
                repeat(2) {
                    if (rng.nextFloat() < 0.72f) {
                        particles += IslandParticle(
                            x = rng.nextFloat() * 1.15f,
                            y = -0.04f,
                            vx = -0.18f,
                            vy = 0.78f + rng.nextFloat() * 0.25f,
                            radiusDp = 1.3f,
                            alpha = 0.65f,
                            life = 0f,
                            maxLife = 0.85f + rng.nextFloat() * 0.5f,
                            color = Color(0xFF8BE2FF),
                            kind = ParticleKind.RAIN_DROP
                        )
                    }
                }
            }
            IslandWeather.DRIFT_SQUALL -> {
                repeat(3) {
                    if (rng.nextFloat() < 0.82f) {
                        val isCrimsonSpark = rng.nextFloat() < 0.14f
                        particles += IslandParticle(
                            x = rng.nextFloat() * 1.2f,
                            y = -0.05f,
                            vx = -0.32f,
                            vy = 0.96f + rng.nextFloat() * 0.3f,
                            radiusDp = if (isCrimsonSpark) 2.2f else 1.4f,
                            alpha = 0.78f,
                            life = 0f,
                            maxLife = 0.75f + rng.nextFloat() * 0.4f,
                            color = if (isCrimsonSpark) Color(0xFFFF7A7E) else Color(0xFFB4D6F5),
                            kind = ParticleKind.RAIN_DROP
                        )
                    }
                }
            }
            IslandWeather.TRADE_BREEZE -> {
                if (rng.nextFloat() < 0.32f) {
                    particles += IslandParticle(
                        x = -0.05f,
                        y = 0.08f + rng.nextFloat() * 0.84f,
                        vx = 0.24f + rng.nextFloat() * 0.14f,
                        vy = (rng.nextFloat() - 0.5f) * 0.04f,
                        radiusDp = 1.5f,
                        alpha = 0f,
                        life = 0f,
                        maxLife = 1.6f + rng.nextFloat() * 0.8f,
                        color = Color(0xFFD6F7FF),
                        kind = ParticleKind.WIND_STREAK
                    )
                }
            }
            IslandWeather.SOLAR_RADIANCE -> {
                // Warm golden sunlit motes
                if (rng.nextFloat() < 0.26f) {
                    particles += IslandParticle(
                        x = rng.nextFloat(),
                        y = rng.nextFloat(),
                        vx = 0.01f,
                        vy = -0.014f,
                        radiusDp = 2.0f + rng.nextFloat() * 1.6f,
                        alpha = 0f,
                        life = 0f,
                        maxLife = 2.4f + rng.nextFloat() * 1.2f,
                        color = Color(0xFFFFE7A3),
                        kind = ParticleKind.GOLDEN_SPORE,
                        phase = rng.nextFloat() * 6.28f
                    )
                }
            }
        }
    }
}

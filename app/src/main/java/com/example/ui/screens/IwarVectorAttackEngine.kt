package com.example.ui.screens

import com.example.data.model.PlatformTrack
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive iWar Territorial Expansion Vector & Simulated Attack Engine.
 * Models live directional expansion fronts pushed by developer influence against
 * perimeter and multi-flank simulated attack trajectories across Android,
 * ChromeOS, EdgeOS, and Servo quadrants.
 */
enum class IwarAttackScenario(
    val label: String,
    val shortLabel: String,
    val description: String,
    val baseVolleyCount: Int,
    val breachPower: Float
) {
    DRIFT_INCURSION(
        label = "Drift Incursion",
        shortLabel = "Drift Raid",
        description = "Coastal SHA-256 payload raids probing unsealed NW/SE perimeter hexes.",
        baseVolleyCount = 3,
        breachPower = 0.58f
    ),
    TYRANNY_PINCER(
        label = "Tyranny Pincer",
        shortLabel = "Pincer",
        description = "Dual-flank Militia surge compressing the central KING Citadel corridor.",
        baseVolleyCount = 4,
        breachPower = 0.72f
    ),
    KILL_SWITCH_BLITZ(
        label = "Kill-Switch Blitz",
        shortLabel = "KS Blitz",
        description = "Precision strikes targeting apex Sovereign Blooms and KING Citadels.",
        baseVolleyCount = 3,
        breachPower = 0.86f
    ),
    FULL_SPECTRUM_SIEGE(
        label = "Full-Spectrum Siege",
        shortLabel = "Full Siege",
        description = "Synchronized 4-quadrant assault testing multi-track TrustGate resilience.",
        baseVolleyCount = 6,
        breachPower = 0.92f
    )
}

enum class VectorTacticalTool(val label: String, val hint: String) {
    DEPLOY_EXPANSION(
        label = "Expansion Vector",
        hint = "Tap any hex to project an outbound sovereign territorial expansion spearhead."
    ),
    LAUNCH_ATTACK(
        label = "Simulate Attack",
        hint = "Tap any hex to launch a perimeter attack trajectory directly at that coordinate."
    ),
    FORTIFY_BASTION(
        label = "Fortify Bastion",
        hint = "Tap any hex to erect an Aegis TrustGate shield that intercepts incoming attack vectors."
    )
}

internal data class ExpansionVector(
    val id: Long,
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val track: PlatformTrack,
    val magnitude: Float, // 0.3..1.0
    val isCounterThrust: Boolean = false
)

internal data class AttackVectorRay(
    val id: Long,
    val originNx: Float, // Perimeter origin normalized 0..1
    val originNy: Float,
    val targetRow: Int,
    val targetCol: Int,
    val track: PlatformTrack,
    val intensity: Float,
    val scenario: IwarAttackScenario,
    val intercepted: Boolean
)

internal data class AegisBastion(
    val row: Int,
    val col: Int,
    val track: PlatformTrack,
    val remainingTurns: Int
)

internal data class SectorFrontTelemetry(
    val track: PlatformTrack,
    val ownedHexes: Int,
    val totalHexes: Int,
    val apexCitadels: Int,
    val incomingAttacks: Int,
    val expansionThrust: Int,
    val netMomentum: Int,
    val dominancePct: Int
)

internal data class VectorSiegeState(
    val turn: Int = 0,
    val scenario: IwarAttackScenario = IwarAttackScenario.DRIFT_INCURSION,
    val attackIntensity: Float = 1.0f,
    val activeTool: VectorTacticalTool = VectorTacticalTool.DEPLOY_EXPANSION,
    val expansionVectors: List<ExpansionVector> = emptyList(),
    val attackVectors: List<AttackVectorRay> = emptyList(),
    val bastions: List<AegisBastion> = emptyList(),
    val recentlyBreachedKeys: Set<Int> = emptySet(),
    val totalIntercepts: Int = 0,
    val totalBreaches: Int = 0,
    val totalExpansions: Int = 0,
    val controlHistory: List<Int> = emptyList(),
    val pressureHistory: List<Int> = emptyList(),
    val sectorTelemetry: List<SectorFrontTelemetry> = emptyList(),
    val lastEventSummary: String = "Tap any hex to deploy an Expansion Vector, fire a Simulated Attack, or fortify an Aegis Bastion.",
    val nextVectorId: Long = 1L
) {
    val territoryControlPct: Int
        get() = controlHistory.lastOrNull() ?: 0

    val attackPressurePct: Int
        get() = pressureHistory.lastOrNull() ?: 0

    val defenseIntegrityPct: Int
        get() {
            val total = totalIntercepts + totalBreaches
            return if (total == 0) 100 else ((totalIntercepts * 100f) / total).roundToInt().coerceIn(0, 100)
        }
}

internal fun createInitialVectorSiegeState(
    world: DevIslandWorld,
    influence: DevInfluenceSummary
): VectorSiegeState {
    val seedBastions = buildList {
        // Place starter Aegis bastions on top apex citadels / blooms
        val apexCandidates = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until world.rows) {
            for (c in 0 until world.cols) {
                if (world.get(r, c) >= 4) apexCandidates += r to c
            }
        }
        val picked = mutableListOf<Pair<Int, Int>>()
        for (cand in apexCandidates) {
            if (picked.none { (pr, pc) -> hypot((pr - cand.first).toFloat(), (pc - cand.second).toFloat()) < 3.6f }) {
                picked += cand
                add(AegisBastion(cand.first, cand.second, world.sectorForCell(cand.first, cand.second), remainingTurns = 10))
                if (size >= 3) break
            }
        }
    }
    val initialExpansions = computeNaturalExpansionVectors(world, startId = 1L)
    val controlPct = computeTerritoryControlPct(world)
    val telemetry = computeSectorFrontTelemetry(world, initialExpansions, emptyList())
    return VectorSiegeState(
        turn = 0,
        scenario = if (influence.driftEndpoints > 0 || influence.killedFlags > 0) {
            IwarAttackScenario.DRIFT_INCURSION
        } else {
            IwarAttackScenario.TYRANNY_PINCER
        },
        expansionVectors = initialExpansions,
        bastions = seedBastions,
        controlHistory = listOf(controlPct),
        pressureHistory = listOf(12),
        sectorTelemetry = telemetry,
        nextVectorId = 1L + initialExpansions.size
    )
}

internal fun computeTerritoryControlPct(world: DevIslandWorld): Int {
    val total = (world.rows * world.cols).coerceAtLeast(1)
    var weighted = 0f
    for (cell in world.cells) {
        weighted += when (cell) {
            1 -> 0.45f
            2 -> 0.35f // contested militia
            3 -> 0.80f
            4 -> 1.00f
            5 -> 1.15f
            else -> 0f
        }
    }
    return ((weighted / total) * 100f).roundToInt().coerceIn(0, 100)
}

internal fun computeSectorFrontTelemetry(
    world: DevIslandWorld,
    expansions: List<ExpansionVector>,
    attacks: List<AttackVectorRay>
): List<SectorFrontTelemetry> {
    return PlatformTrack.entries.map { track ->
        var owned = 0
        var total = 0
        var apex = 0
        for (r in 0 until world.rows) {
            for (c in 0 until world.cols) {
                if (world.sectorForCell(r, c) == track) {
                    total += 1
                    val s = world.get(r, c)
                    if (s >= 1) owned += 1
                    if (s >= 4) apex += 1
                }
            }
        }
        val thrust = expansions.count { it.track == track }
        val incoming = attacks.count { it.track == track && !it.intercepted }
        val dom = if (total == 0) 0 else ((owned * 100f) / total).roundToInt().coerceIn(0, 100)
        SectorFrontTelemetry(
            track = track,
            ownedHexes = owned,
            totalHexes = total,
            apexCitadels = apex,
            incomingAttacks = incoming,
            expansionThrust = thrust,
            netMomentum = thrust - incoming,
            dominancePct = dom
        )
    }
}

private fun computeNaturalExpansionVectors(
    world: DevIslandWorld,
    startId: Long
): List<ExpansionVector> {
    val result = mutableListOf<ExpansionVector>()
    var vid = startId
    for (r in 0 until world.rows) {
        for (c in 0 until world.cols) {
            val s = world.get(r, c)
            if (s >= 3) {
                val target = hexNeighbors(r, c).firstOrNull { (nr, nc) -> world.get(nr, nc) < s - 1 }
                if (target != null) {
                    result += ExpansionVector(
                        id = vid++,
                        fromRow = r,
                        fromCol = c,
                        toRow = target.first,
                        toCol = target.second,
                        track = world.sectorForCell(target.first, target.second),
                        magnitude = (0.45f + s * 0.11f).coerceIn(0.45f, 1.0f),
                        isCounterThrust = s == 5
                    )
                    if (result.size >= 14) return result
                }
            }
        }
    }
    return result
}

private fun perimeterOriginForTarget(
    targetRow: Int,
    targetCol: Int,
    rows: Int,
    cols: Int,
    rng: Random
): Pair<Float, Float> {
    val nx = (targetCol + 0.5f) / cols.toFloat()
    val ny = (targetRow + 0.5f) / rows.toFloat()
    val angle = atan2(ny - 0.5f, nx - 0.5f) + (rng.nextFloat() - 0.5f) * 0.48f
    val ox = (0.5f + cos(angle) * 0.56f).coerceIn(0.02f, 0.98f)
    val oy = (0.5f + sin(angle) * 0.56f).coerceIn(0.02f, 0.98f)
    return ox to oy
}

internal fun stepVectorSiegeTurn(
    world: DevIslandWorld,
    siege: VectorSiegeState,
    influence: DevInfluenceSummary,
    rng: Random = Random.Default
): Pair<DevIslandWorld, VectorSiegeState> {
    val nextCells = world.cells.copyOf()
    val newExpansions = mutableListOf<ExpansionVector>()
    val newAttacks = mutableListOf<AttackVectorRay>()
    val breachedKeys = mutableSetOf<Int>()
    var vid = siege.nextVectorId
    var intercepts = 0
    var breaches = 0

    // 1. Decay existing Aegis bastions
    val activeBastions = siege.bastions
        .mapNotNull { b -> if (b.remainingTurns > 1) b.copy(remainingTurns = b.remainingTurns - 1) else null }
        .toMutableList()

    // 2. Territorial Expansion Phase (driven by real developer influence per platform track)
    val trackPower = influence.tracks.associate { tm ->
        tm.track to (0.55f + (tm.influencePoints / 260f).coerceIn(0.20f, 1.45f))
    }

    for (r in 0 until world.rows) {
        for (c in 0 until world.cols) {
            val s = world.get(r, c)
            if (s < 3) continue
            val sector = world.sectorForCell(r, c)
            val power = trackPower[sector] ?: 0.9f
            val candidates = hexNeighbors(r, c).filter { (nr, nc) -> world.get(nr, nc) < s }
            if (candidates.isEmpty()) continue
            val expandChance = (0.12f + s * 0.045f) * power
            if (rng.nextFloat() < expandChance && newExpansions.size < 18) {
                val (tr, tc) = candidates[rng.nextInt(candidates.size)]
                val tIdx = tr * world.cols + tc
                val prevTarget = nextCells[tIdx]
                val promoted = when (prevTarget) {
                    0 -> 1
                    1 -> 3
                    2 -> 3
                    3 -> if (s >= 4) 4 else 3
                    4 -> if (s == 5 && rng.nextFloat() < 0.35f) 5 else 4
                    else -> prevTarget
                }
                if (promoted > prevTarget) {
                    nextCells[tIdx] = promoted
                    newExpansions += ExpansionVector(
                        id = vid++,
                        fromRow = r,
                        fromCol = c,
                        toRow = tr,
                        toCol = tc,
                        track = world.sectorForCell(tr, tc),
                        magnitude = (0.45f + power * 0.35f).coerceIn(0.4f, 1.0f),
                        isCounterThrust = false
                    )
                }
            }
        }
    }

    // 3. Simulated Attack Vector Volley Phase
    val volleyCount = (siege.scenario.baseVolleyCount * siege.attackIntensity)
        .roundToInt()
        .coerceIn(1, 10)

    val landTargets = mutableListOf<Pair<Int, Int>>()
    val apexTargets = mutableListOf<Pair<Int, Int>>()
    val coastalTargets = mutableListOf<Pair<Int, Int>>()

    for (r in 0 until world.rows) {
        for (c in 0 until world.cols) {
            val s = nextCells[r * world.cols + c]
            if (s >= 1) {
                landTargets += r to c
                if (s >= 4) apexTargets += r to c
                if (hexNeighbors(r, c).any { (nr, nc) -> nextCells[nr * world.cols + nc] == 0 }) {
                    coastalTargets += r to c
                }
            }
        }
    }

    val targetPool = when (siege.scenario) {
        IwarAttackScenario.DRIFT_INCURSION -> coastalTargets.ifEmpty { landTargets }
        IwarAttackScenario.KILL_SWITCH_BLITZ -> apexTargets.ifEmpty { landTargets }
        IwarAttackScenario.TYRANNY_PINCER -> landTargets.filter { (r, c) ->
            val t = world.sectorForCell(r, c)
            t == PlatformTrack.ANDROID || t == PlatformTrack.SERVO || (r in 4..8 && c in 5..9)
        }.ifEmpty { landTargets }
        IwarAttackScenario.FULL_SPECTRUM_SIEGE -> landTargets
    }

    repeat(volleyCount) {
        if (targetPool.isEmpty()) return@repeat
        val (tr, tc) = targetPool[rng.nextInt(targetPool.size)]
        val (ox, oy) = perimeterOriginForTarget(tr, tc, world.rows, world.cols, rng)
        val track = world.sectorForCell(tr, tc)
        val trackMetrics = influence.tracks.firstOrNull { it.track == track }
        val sealedBoost = (trackMetrics?.sealedGates ?: 0) * 0.14f
        val shieldedByBastion = activeBastions.any { b ->
            hypot((b.row - tr).toFloat(), (b.col - tc).toFloat()) <= 2.15f
        }
        val tIdx = tr * world.cols + tc
        val tileTier = nextCells[tIdx]
        val defenseScore = (if (shieldedByBastion) 0.62f else 0.14f) + sealedBoost + (tileTier * 0.06f)
        val attackPower = siege.scenario.breachPower * siege.attackIntensity * (0.75f + rng.nextFloat() * 0.45f)
        val intercepted = defenseScore >= attackPower

        newAttacks += AttackVectorRay(
            id = vid++,
            originNx = ox,
            originNy = oy,
            targetRow = tr,
            targetCol = tc,
            track = track,
            intensity = siege.attackIntensity,
            scenario = siege.scenario,
            intercepted = intercepted
        )

        if (intercepted) {
            intercepts += 1
            // Counter-thrust expansion vector from defended tile outward!
            val counterTarget = hexNeighbors(tr, tc).firstOrNull { (nr, nc) ->
                nextCells[nr * world.cols + nc] < tileTier
            }
            if (counterTarget != null) {
                val cIdx = counterTarget.first * world.cols + counterTarget.second
                nextCells[cIdx] = (nextCells[cIdx] + 1).coerceAtMost(4)
                newExpansions += ExpansionVector(
                    id = vid++,
                    fromRow = tr,
                    fromCol = tc,
                    toRow = counterTarget.first,
                    toCol = counterTarget.second,
                    track = track,
                    magnitude = 0.95f,
                    isCounterThrust = true
                )
            }
        } else {
            breaches += 1
            breachedKeys += tIdx
            nextCells[tIdx] = when {
                tileTier >= 4 -> 2 // Forced back to contested Militia under breach
                tileTier == 3 -> 2
                tileTier == 2 -> 1
                else -> 0
            }
        }
    }

    val nextWorld = DevIslandWorld(cols = world.cols, rows = world.rows, cells = nextCells)
    val controlPct = computeTerritoryControlPct(nextWorld)
    val pressurePct = ((volleyCount * 10f * siege.scenario.breachPower) + breaches * 9f - intercepts * 4f)
        .roundToInt()
        .coerceIn(5, 100)

    val telemetry = computeSectorFrontTelemetry(nextWorld, newExpansions, newAttacks)
    val summary = buildString {
        append("Turn #${siege.turn + 1} [${siege.scenario.shortLabel}]: ")
        append("${newExpansions.size} expansion vecs • ")
        append("$intercepts intercepted, $breaches breached • ")
        append("Control $controlPct%")
    }

    val nextSiege = siege.copy(
        turn = siege.turn + 1,
        expansionVectors = newExpansions.ifEmpty { computeNaturalExpansionVectors(nextWorld, vid) },
        attackVectors = newAttacks,
        bastions = activeBastions,
        recentlyBreachedKeys = breachedKeys,
        totalIntercepts = siege.totalIntercepts + intercepts,
        totalBreaches = siege.totalBreaches + breaches,
        totalExpansions = siege.totalExpansions + newExpansions.size,
        controlHistory = (siege.controlHistory + controlPct).takeLast(24),
        pressureHistory = (siege.pressureHistory + pressurePct).takeLast(24),
        sectorTelemetry = telemetry,
        lastEventSummary = summary,
        nextVectorId = vid + 16L
    )
    return nextWorld to nextSiege
}

internal fun applyTacticalTapToSiege(
    world: DevIslandWorld,
    siege: VectorSiegeState,
    row: Int,
    col: Int,
    rng: Random = Random.Default
): Pair<DevIslandWorld, VectorSiegeState> {
    val nextCells = world.cells.copyOf()
    val idx = row * world.cols + col
    val track = world.sectorForCell(row, col)
    var vid = siege.nextVectorId
    val expansions = siege.expansionVectors.toMutableList()
    val attacks = siege.attackVectors.toMutableList()
    val bastions = siege.bastions.toMutableList()
    val breached = siege.recentlyBreachedKeys.toMutableSet()
    var intercepts = siege.totalIntercepts
    var breaches = siege.totalBreaches
    var totalExp = siege.totalExpansions
    val msg: String

    when (siege.activeTool) {
        VectorTacticalTool.DEPLOY_EXPANSION -> {
            nextCells[idx] = (nextCells[idx] + 2).coerceIn(3, 5)
            val neighbors = hexNeighbors(row, col)
            neighbors.take(4).forEach { (nr, nc) ->
                val nIdx = nr * world.cols + nc
                if (nextCells[nIdx] < 4) {
                    nextCells[nIdx] = (nextCells[nIdx] + 1).coerceAtMost(4)
                }
                expansions += ExpansionVector(
                    id = vid++,
                    fromRow = row,
                    fromCol = col,
                    toRow = nr,
                    toCol = nc,
                    track = track,
                    magnitude = 0.96f,
                    isCounterThrust = true
                )
                totalExp += 1
            }
            msg = "Projected territorial expansion spearhead in ${track.displayName} [R${row + 1}:C${col + 1}] (+${neighbors.take(4).size} vectors)."
        }

        VectorTacticalTool.LAUNCH_ATTACK -> {
            val (ox, oy) = perimeterOriginForTarget(row, col, world.rows, world.cols, rng)
            val shielded = bastions.any { b -> hypot((b.row - row).toFloat(), (b.col - col).toFloat()) <= 2.15f }
            attacks += AttackVectorRay(
                id = vid++,
                originNx = ox,
                originNy = oy,
                targetRow = row,
                targetCol = col,
                track = track,
                intensity = siege.attackIntensity.coerceAtLeast(1.1f),
                scenario = siege.scenario,
                intercepted = shielded
            )
            if (shielded) {
                intercepts += 1
                msg = "Simulated attack on ${track.displayName} [R${row + 1}:C${col + 1}] INTERCEPTED by Aegis TrustGate Bastion!"
            } else {
                breaches += 1
                breached += idx
                nextCells[idx] = (nextCells[idx] - 2).coerceAtLeast(0)
                hexNeighbors(row, col).take(2).forEach { (nr, nc) ->
                    val nIdx = nr * world.cols + nc
                    nextCells[nIdx] = (nextCells[nIdx] - 1).coerceAtLeast(0)
                }
                msg = "Simulated attack BREACHED ${track.displayName} [R${row + 1}:C${col + 1}] — perimeter eroded!"
            }
        }

        VectorTacticalTool.FORTIFY_BASTION -> {
            nextCells[idx] = maxOf(nextCells[idx], 4)
            bastions.removeAll { it.row == row && it.col == col }
            bastions += AegisBastion(row = row, col = col, track = track, remainingTurns = 12)
            while (bastions.size > 6) bastions.removeAt(0)
            msg = "Aegis TrustGate Bastion fortified at ${track.displayName} [R${row + 1}:C${col + 1}] (12-turn intercept umbrella)."
        }
    }

    val nextWorld = DevIslandWorld(cols = world.cols, rows = world.rows, cells = nextCells)
    val controlPct = computeTerritoryControlPct(nextWorld)
    val trimmedExp = expansions.takeLast(22)
    val trimmedAtk = attacks.takeLast(12)
    val telemetry = computeSectorFrontTelemetry(nextWorld, trimmedExp, trimmedAtk)

    val nextSiege = siege.copy(
        expansionVectors = trimmedExp,
        attackVectors = trimmedAtk,
        bastions = bastions,
        recentlyBreachedKeys = breached,
        totalIntercepts = intercepts,
        totalBreaches = breaches,
        totalExpansions = totalExp,
        controlHistory = (siege.controlHistory + controlPct).takeLast(24),
        pressureHistory = (siege.pressureHistory + ((trimmedAtk.count { !it.intercepted } * 16).coerceIn(8, 100))).takeLast(24),
        sectorTelemetry = telemetry,
        lastEventSummary = msg,
        nextVectorId = vid
    )
    return nextWorld to nextSiege
}

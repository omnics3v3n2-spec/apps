package com.example.ui.screens

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Geminisland ISMP (Interstate Multiphase) Orthographic Stereoscopic Acrylic Stack Engine
 * + 6-Frame Kinetic Balance Cycle (OBSERVE -> LOAD -> JUDGE -> DODGE -> REBALANCE -> SETTLE Zz[persist]).
 */
enum class IsmpStereoMode(val label: String) {
    SBS_3D("SBS-3D"),
    ANAGLYPH("Red/Cyan"),
    IMAGER_2D("2D Imager")
}

enum class IsmpPosture(val label: String) {
    STACK("STACK"),
    FAN("FAN"),
    FOLD("FOLD")
}

internal data class AcrylicLayerSpec(
    val index: Int,
    val code: String,
    val title: String,
    val color: Color,
    val rimColor: Color,
    val halfSize: Float
)

internal val ACRYLIC_LAYERS = listOf(
    AcrylicLayerSpec(0, "Z0", "Ocean / Void Base", Color(0xFF0EA5E9), Color(0xFF7DD3FC), 3.65f),
    AcrylicLayerSpec(1, "Z1", "Persistent Etch Substrate", Color(0xFF22D3EE), Color(0xFFA5F3FC), 3.22f),
    AcrylicLayerSpec(2, "Z2", "Militia / Flags Tier", Color(0xFF34D399), Color(0xFF6EE7B7), 2.78f),
    AcrylicLayerSpec(3, "Z3", "Noble Flora Canopy", Color(0xFFA3E635), Color(0xFFD9F99D), 2.34f),
    AcrylicLayerSpec(4, "Z4", "KING / Regglippee Apex", Color(0xFFFACC15), Color(0xFFFEF08A), 1.90f)
)

internal data class Z1EtchMark(
    val u: Float,          // normalized -1..1 on Z1 slab
    val v: Float,          // normalized -1..1 on Z1 slab
    val color: Color,
    val isStarlight: Boolean,
    var ageSec: Float = 0f
)

internal data class IsmpSpark3D(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var life: Float,
    val maxLife: Float,
    val color: Color
)

internal data class StarlightWitness(
    val id: Int,
    val latch17Hex: String,
    val morton34Hex: String,
    val harmonicHz: Int,
    val mullEpsilon: Float,
    val verdict: String,
    val tag: String,
    val noCull: Boolean = true
)

internal data class Vec3(val x: Float, val y: Float, val z: Float)

internal data class ProjectedPoint(
    val sx: Float,
    val sy: Float,
    val camZ: Float
)

/**
 * 17-bit latch rotation & 34-bit Morton Z-order braiding (braid17 / unbraid34)
 * with MULL convergence (epsilon <= 0.045 -> n == 'iwin').
 */
internal object IsmpCryptoBraider {
    const val INITIAL_LATCH_17: Int = 0x1B6DB
    private const val MASK_17: Int = 0x1FFFF

    fun rotateLatch17(current: Int, poiCode: Int): Int {
        val shifted = ((current shl 3) or (current ushr 14)) and MASK_17
        return (shifted xor (poiCode and MASK_17) xor 0x05A5A) and MASK_17
    }

    fun braid17(a17: Int, b17: Int): Long {
        var out = 0L
        val x = a17 and MASK_17
        val y = b17 and MASK_17
        for (bit in 0 until 17) {
            out = out or (((x.toLong() shr bit) and 1L) shl (bit * 2))
            out = out or (((y.toLong() shr bit) and 1L) shl (bit * 2 + 1))
        }
        return out
    }

    fun computeMullEpsilon(latch17: Int, floraDensity: Int, pKing: Int): Float {
        val norm = ((latch17 and 0xFF) / 255f) * 0.022f
        val stabilityBonus = ((floraDensity + pKing) / 200f) * 0.015f
        return (0.036f - stabilityBonus + norm).coerceIn(0.008f, 0.044f)
    }

    fun harmonicForStep(stepCount: Int): Int = when (stepCount % 3) {
        0 -> 111
        1 -> 222
        else -> 333
    }
}

/**
 * Exact Oblique Shear Orthographic Stereo Projection:
 *   x_shifted = x_c + shear * (z_c + focusDist)
 * Left eye uses +shear, Right eye uses -shear, 2D Imager uses shear = 0.
 * Zero vertical keystone distortion and zero disparity at camera depth z_c = -focusDist.
 */
internal fun projectOrthoObliqueStereo(
    p: Vec3,
    yawRad: Float,
    pitchRad: Float,
    focusDist: Float,
    shear: Float,
    viewportX: Float,
    viewportY: Float,
    viewportW: Float,
    viewportH: Float,
    orthoScale: Float
): ProjectedPoint {
    // Rotate world point into camera space (yaw around Y, then pitch around X)
    val cosY = cos(yawRad)
    val sinY = sin(yawRad)
    val x1 = p.x * cosY - p.z * sinY
    val z1 = p.x * sinY + p.z * cosY

    val cosP = cos(pitchRad)
    val sinP = sin(pitchRad)
    val y2 = p.y * cosP - z1 * sinP
    val z2 = p.y * sinP + z1 * cosP

    // Camera positioned at distance cameraDist looking toward origin along -Z_cam
    val cameraDist = 14.0f
    val zCam = z2 - cameraDist

    // Oblique horizontal shear anchored on focusDist
    val xShifted = x1 + shear * (zCam + focusDist)

    val cx = viewportX + viewportW * 0.5f
    val cy = viewportY + viewportH * 0.54f
    val sx = cx + xShifted * orthoScale
    val sy = cy - y2 * orthoScale
    return ProjectedPoint(sx, sy, zCam)
}

internal fun computeSlabTransform(
    layerIndex: Int,
    posture: IsmpPosture,
    stateMix: Float,
    activePhase: Float,
    animTimeSec: Float
): Triple<Float, Float, Float> {
    // Returns (offsetX, offsetY, tiltYawDelta)
    val phaseDist = abs(layerIndex - activePhase)
    val resonance = cos((phaseDist.coerceAtMost(2.5f) / 2.5f) * (PI / 2.0)).toFloat().coerceAtLeast(0f)
    val baseSpacing = 0.92f * stateMix

    return when (posture) {
        IsmpPosture.STACK -> {
            val y = (layerIndex - 2f) * baseSpacing + resonance * 0.14f * sin(animTimeSec * 2.2f)
            Triple(0f, y, 0f)
        }
        IsmpPosture.FAN -> {
            val spread = (layerIndex - 2f) * 1.15f * stateMix
            val y = (layerIndex - 2f) * 0.62f * stateMix + resonance * 0.12f
            val fanAngle = (layerIndex - 2f) * 0.14f * stateMix
            Triple(spread, y, fanAngle)
        }
        IsmpPosture.FOLD -> {
            val foldArc = sin(((layerIndex - 2f) / 2f) * (PI.toFloat() * 0.45f)) * 0.95f * stateMix
            val y = (layerIndex - 2f) * 0.38f * stateMix + abs(layerIndex - 2f) * 0.18f * stateMix
            val twist = (layerIndex - 2f) * 0.24f * stateMix
            Triple(foldArc, y, twist)
        }
    }
}

internal fun spawnIsmpSparks(
    sparks: MutableList<IsmpSpark3D>,
    x: Float,
    y: Float,
    z: Float,
    color: Color,
    count: Int = 22,
    rng: Random = Random.Default
) {
    repeat(count) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val elev = (rng.nextFloat() - 0.35f) * PI.toFloat() * 0.6f
        val speed = 1.2f + rng.nextFloat() * 2.4f
        sparks += IsmpSpark3D(
            x = x,
            y = y,
            z = z,
            vx = cos(a) * cos(elev) * speed,
            vy = sin(elev) * speed + 0.8f,
            vz = sin(a) * cos(elev) * speed,
            life = 0f,
            maxLife = 0.7f + rng.nextFloat() * 0.65f,
            color = color
        )
    }
    while (sparks.size > 110) sparks.removeAt(0)
}

internal fun advanceIsmpSparks(dt: Float, sparks: MutableList<IsmpSpark3D>, etches: MutableList<Z1EtchMark>) {
    val safeDt = dt.coerceIn(0.001f, 0.05f)
    val it = sparks.iterator()
    while (it.hasNext()) {
        val s = it.next()
        s.life += safeDt
        if (s.life >= s.maxLife) {
            it.remove()
        } else {
            s.x += s.vx * safeDt
            s.y += s.vy * safeDt
            s.z += s.vz * safeDt
            s.vy -= 1.6f * safeDt
            s.vx *= (1f - 1.4f * safeDt).coerceAtLeast(0.7f)
            s.vz *= (1f - 1.4f * safeDt).coerceAtLeast(0.7f)
        }
    }
    for (i in etches.indices) {
        etches[i].ageSec += safeDt
    }
}

/**
 * 6-Frame Kinetic Balance Choreography:
 * FRAME 01 OBSERVE -> FRAME 02 LOAD -> FRAME 03 JUDGE -> FRAME 04 DODGE -> FRAME 05 REBALANCE -> FRAME 06 SETTLE Zz[persist]
 */
enum class KineticBalanceFrame(
    val frameNum: String,
    val title: String,
    val qLoad: Float,
    val qLabel: String,
    val pressValue: Float?,
    val cueLabel: String,
    val orbGlyph: String,
    val markerGlyph: String,
    val leftBarDensity: Float,
    val rightBarDensity: Float,
    val orbX: Float,       // -1..+1 relative to center axis
    val orbY: Float,       // -1..+1 relative to center axis
    val asciiPreview: String
) {
    OBSERVE(
        frameNum = "01",
        title = "OBSERVE",
        qLoad = 0.02f,
        qLabel = "Q +.02",
        pressValue = null,
        cueLabel = "RESTING SCAN",
        orbGlyph = "○",
        markerGlyph = "│",
        leftBarDensity = 0.24f,
        rightBarDensity = 0.24f,
        orbX = 0.28f,
        orbY = -0.58f,
        asciiPreview = "       ·     ○\n          ╲\n    ░░░░░░ │ ░░░░░░\n           │\n         Q +.02"
    ),
    LOAD(
        frameNum = "02",
        title = "LOAD",
        qLoad = 0.47f,
        qLabel = "Q +.47",
        pressValue = 0.47f,
        cueLabel = "← LOAD VECTOR",
        orbGlyph = "◎",
        markerGlyph = "│",
        leftBarDensity = 0.24f,
        rightBarDensity = 0.86f,
        orbX = 0.64f,
        orbY = -0.54f,
        asciiPreview = "       ·        ◎\n              ╱\n    ░░░░░░ │ ▒▓███\n           │\n         Q +.47  ←"
    ),
    JUDGE(
        frameNum = "03",
        title = "JUDGE",
        qLoad = 0.71f,
        qLabel = "Q +.71",
        pressValue = 0.76f,
        cueLabel = "PRESS .76",
        orbGlyph = "◎",
        markerGlyph = "×",
        leftBarDensity = 0.24f,
        rightBarDensity = 0.96f,
        orbX = 0.54f,
        orbY = -0.34f,
        asciiPreview = "                ◎\n              ··╲\n    ░░░░░░ │ ▒▓███\n           ×\n     Q +.71  PRESS .76"
    ),
    DODGE(
        frameNum = "04",
        title = "DODGE",
        qLoad = 0.39f,
        qLabel = "Q +.39",
        pressValue = 0.39f,
        cueLabel = "DODGE ←",
        orbGlyph = "○",
        markerGlyph = "↙",
        leftBarDensity = 0.16f,
        rightBarDensity = 0.32f,
        orbX = -0.52f,
        orbY = 0.28f,
        asciiPreview = "                ◎\n             ╱  ··\n         ○ ↙\n     ○     │\n     Q +.39  DODGE ←"
    ),
    REBALANCE(
        frameNum = "05",
        title = "REBALANCE",
        qLoad = 0.08f,
        qLabel = "Q +.08",
        pressValue = 0.08f,
        cueLabel = "RETURN │",
        orbGlyph = "○",
        markerGlyph = "*",
        leftBarDensity = 0.88f,
        rightBarDensity = 0.88f,
        orbX = -0.18f,
        orbY = -0.34f,
        asciiPreview = "        ○\n          ╲\n    ░▒▓███│██▓▒░\n          *\n     Q +.08  RETURN │"
    ),
    SETTLE(
        frameNum = "06",
        title = "SETTLE",
        qLoad = 0.01f,
        qLabel = "Q +.01",
        pressValue = 0.01f,
        cueLabel = "Zz[persist]",
        orbGlyph = "·",
        markerGlyph = "│",
        leftBarDensity = 0.64f,
        rightBarDensity = 0.64f,
        orbX = 0.0f,
        orbY = -0.06f,
        asciiPreview = "           ·\n    ░░▒▓██│██▓▒░░\n           │\n         Q +.01\n       Zz[persist]"
    )
}

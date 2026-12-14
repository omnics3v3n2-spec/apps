package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive Geminisland ISMP Orthographic Stereoscopic Acrylic Stack (Z0–Z4)
 * + 6-Frame Kinetic Balance Cycle (OBSERVE -> LOAD -> JUDGE -> DODGE -> REBALANCE -> SETTLE Zz[persist]).
 *
 * 100% native Jetpack Compose Canvas — zero external CDN or API calls, runs at 60fps in both
 * Live Cloud Mode and Offline Mock Mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IsmpAcrylicStackSection(
    world: DevIslandWorld,
    influence: DevInfluenceSummary,
    ecosystem: EcosystemMetrics,
    animTimeSec: Float,
    frameTick: Long,
    onLogSnapshotToLedger: (summary: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current

    // ISMP Orthographic Stereoscopic controls
    var stereoMode by remember { mutableStateOf(IsmpStereoMode.SBS_3D) }
    var posture by remember { mutableStateOf(IsmpPosture.STACK) }
    var stateMix by remember { mutableFloatStateOf(1.0f) }        // 0 = 2D collapsed, 1 = 3D acrylic stack
    var activePhase by remember { mutableFloatStateOf(1.0f) }     // Z0..Z4 focus slab
    var shearAmount by remember { mutableFloatStateOf(0.052f) }   // oblique stereo depth

    // 17-bit latch, 34-bit Morton braid, MULL convergence, & NO_CULL Starlight lane
    var latch17 by remember { mutableIntStateOf(IsmpCryptoBraider.INITIAL_LATCH_17) }
    var impactCount by remember { mutableIntStateOf(0) }
    var lastMortonHex by remember {
        mutableStateOf(
            "0x" + IsmpCryptoBraider.braid17(0x13579, IsmpCryptoBraider.INITIAL_LATCH_17)
                .toString(16).uppercase().padStart(9, '0')
        )
    }
    var lastMullEpsilon by remember { mutableFloatStateOf(0.024f) }
    var lastHarmonicHz by remember { mutableIntStateOf(111) }

    val etches = remember {
        mutableStateListOf(
            Z1EtchMark(0f, 0f, Color(0xFFFFDF7A), isStarlight = true, ageSec = 1f)
        )
    }
    val sparks = remember { mutableListOf<IsmpSpark3D>() }
    val starlightLane = remember {
        mutableStateListOf(
            StarlightWitness(
                id = 1,
                latch17Hex = "0x1B6DB",
                morton34Hex = lastMortonHex,
                harmonicHz = 111,
                mullEpsilon = 0.024f,
                verdict = "n == 'iwin'",
                tag = "Zz[persist]"
            )
        )
    }

    // 6-Frame Kinetic Balance Cycle state
    var balanceFrameIdx by remember { mutableIntStateOf(0) }
    var autoCycleBalance by remember { mutableStateOf(true) }
    var burstCycleRemaining by remember { mutableIntStateOf(0) }

    val currentFrame = KineticBalanceFrame.entries[balanceFrameIdx]

    // Advance 3D sparks smoothly using parent 60fps tick
    LaunchedEffect(frameTick) {
        advanceIsmpSparks(0.016f, sparks, etches)
    }

    // Auto-step 6-Frame Kinetic Balance cycle (or fast burst when IMPACT triggers)
    LaunchedEffect(autoCycleBalance, burstCycleRemaining) {
        while (autoCycleBalance || burstCycleRemaining > 0) {
            delay(if (burstCycleRemaining > 0) 420L else 1250L)
            balanceFrameIdx = (balanceFrameIdx + 1) % KineticBalanceFrame.entries.size
            if (burstCycleRemaining > 0) {
                burstCycleRemaining -= 1
            }
        }
    }

    fun triggerImpactMull(u: Float, v: Float, pinStarlight: Boolean) {
        val rng = Random(System.nanoTime())
        impactCount += 1
        val poiCode = (((u + 1f) * 4096f).toInt() xor (((v + 1f) * 4096f).toInt() shl 5)) and 0x1FFFF
        val nextLatch = IsmpCryptoBraider.rotateLatch17(latch17, poiCode)
        latch17 = nextLatch
        val morton = IsmpCryptoBraider.braid17(poiCode, nextLatch)
        val mortonHex = "0x" + morton.toString(16).uppercase().padStart(9, '0')
        val eps = IsmpCryptoBraider.computeMullEpsilon(nextLatch, ecosystem.floraDensityPercent, ecosystem.pKingBalance)
        val hz = IsmpCryptoBraider.harmonicForStep(impactCount)
        lastMortonHex = mortonHex
        lastMullEpsilon = eps
        lastHarmonicHz = hz

        val accent = if (pinStarlight) Color(0xFFFFDF7A) else Color(0xFF22D3EE)
        etches += Z1EtchMark(u.coerceIn(-0.85f, 0.85f), v.coerceIn(-0.85f, 0.85f), accent, isStarlight = pinStarlight)
        // Only trim non-starlight regular etches; NEVER cull starlight marks (NO_CULL invariant)
        val regularIndices = etches.indices.filter { !etches[it].isStarlight }
        if (regularIndices.size > 16) {
            etches.removeAt(regularIndices.first())
        }

        val slabSpec = ACRYLIC_LAYERS[1]
        spawnIsmpSparks(
            sparks = sparks,
            x = u * slabSpec.halfSize * 0.82f,
            y = -0.92f * stateMix,
            z = v * slabSpec.halfSize * 0.82f,
            color = accent,
            count = if (pinStarlight) 26 else 18,
            rng = rng
        )

        if (pinStarlight || impactCount % 2 == 1) {
            starlightLane.add(
                0,
                StarlightWitness(
                    id = starlightLane.size + 1,
                    latch17Hex = "0x" + nextLatch.toString(16).uppercase().padStart(5, '0'),
                    morton34Hex = mortonHex,
                    harmonicHz = hz,
                    mullEpsilon = eps,
                    verdict = "n == 'iwin'",
                    tag = "Zz[persist]"
                )
            )
        }

        // Drive full 6-frame OBSERVE -> LOAD -> JUDGE -> DODGE -> REBALANCE -> SETTLE Zz[persist]
        balanceFrameIdx = 1 // jump into LOAD
        burstCycleRemaining = 5 // step through JUDGE -> DODGE -> REBALANCE -> SETTLE
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Orthographic Stereoscopic Acrylic Stack Viewport Card
        SovereignCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GEMINISLAND ISMP // ORTHO-STEREO ACRYLIC STACK",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${stereoMode.label} • ${posture.label} • Focus Z${activePhase.toInt().coerceIn(0, 4)} • ${lastHarmonicHz} Hz",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TelemetryPill(
                        text = "n == 'iwin'",
                        color = trustColors.verified
                    )
                }

                // 60fps Orthographic Oblique-Shear Stereoscopic Canvas
                IsmpAcrylicStereoCanvas(
                    world = world,
                    stereoMode = stereoMode,
                    posture = posture,
                    stateMix = stateMix,
                    activePhase = activePhase,
                    shearAmount = shearAmount,
                    animTimeSec = animTimeSec,
                    frameTick = frameTick,
                    etches = etches,
                    sparks = sparks,
                    kineticFrame = currentFrame,
                    onTapViewport = { u, v ->
                        triggerImpactMull(u, v, pinStarlight = false)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (stereoMode == IsmpStereoMode.SBS_3D) 1.65f else 1.25f)
                        .clip(MaterialTheme.shapes.small)
                        .testTag("ismp_acrylic_stereo_canvas")
                )

                // Cryptographic Braid & MULL Telemetry Strip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "LATCH17 0x${latch17.toString(16).uppercase().padStart(5, '0')} • MORTON34 $lastMortonHex",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "MULL ε=%.3f ≤ 0.045 • NO_CULL STARLIGHT: ${starlightLane.size} • Z1 ETCH: ${etches.size}".format(
                                    lastMullEpsilon
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TelemetryPill(text = "Zz[persist]", color = MaterialTheme.colorScheme.primary)
                    }
                }

                // Stereo Projection Mode & Posture Controls
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IsmpStereoMode.entries.forEach { mode ->
                        FilterChip(
                            selected = stereoMode == mode,
                            onClick = { stereoMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("ismp_stereo_${mode.name.lowercase()}")
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    IsmpPosture.entries.forEach { p ->
                        FilterChip(
                            selected = posture == p,
                            onClick = { posture = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("ismp_posture_${p.name.lowercase()}")
                        )
                    }
                }

                // Sliders: StateMix (2D <-> 3D), ActivePhase (Z0..Z4 Focus), Oblique Shear
                IsmpSliderRow(
                    label = "STATE MIX (2D ↔ 3D)",
                    valueText = "%.2f".format(stateMix),
                    value = stateMix,
                    range = 0f..1f,
                    onValueChange = { stateMix = it },
                    tag = "ismp_state_mix_slider"
                )
                IsmpSliderRow(
                    label = "ACTIVE PHASE (FOCAL SLICE)",
                    valueText = "Z%.1f".format(activePhase),
                    value = activePhase,
                    range = 0f..4f,
                    onValueChange = { activePhase = it },
                    tag = "ismp_active_phase_slider"
                )
                IsmpSliderRow(
                    label = "OBLIQUE STEREO SHEAR",
                    valueText = "%.3f".format(shearAmount),
                    value = shearAmount,
                    range = 0f..0.09f,
                    onValueChange = { shearAmount = it },
                    tag = "ismp_shear_slider"
                )

                // Impact -> MULL -> 'iwin' & Zz[persist] Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val rng = Random(System.nanoTime())
                            triggerImpactMull(
                                u = (rng.nextFloat() - 0.5f) * 1.2f,
                                v = (rng.nextFloat() - 0.5f) * 1.2f,
                                pinStarlight = true
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ismp_impact_iwin_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("IMPACT → 'iwin'", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            // Clear non-starlight temporary etches only (strict NO_CULL on Starlight!)
                            etches.removeAll { !it.isStarlight }
                        },
                        modifier = Modifier.testTag("ismp_clear_etch_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear temp etch", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Trim", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 2. 6-Frame Kinetic Balance Cycle Card (OBSERVE -> LOAD -> JUDGE -> DODGE -> REBALANCE -> SETTLE Zz[persist])
        KineticBalanceCycleCard(
            currentFrame = currentFrame,
            autoCycle = autoCycleBalance,
            onToggleAutoCycle = { autoCycleBalance = !autoCycleBalance },
            onSelectFrame = { idx ->
                autoCycleBalance = false
                burstCycleRemaining = 0
                balanceFrameIdx = idx
            },
            onSealPersistToLedger = {
                onLogSnapshotToLedger(
                    "ISMP Ortho-Stereo [${stereoMode.label}/${posture.label}] • Frame ${currentFrame.frameNum} " +
                        "${currentFrame.title} (${currentFrame.qLabel}) • Latch 0x${latch17.toString(16).uppercase()} • " +
                        "Morton $lastMortonHex • MULL ε=%.3f n=='iwin' • Zz[persist] NO_CULL=${starlightLane.size} • ".format(lastMullEpsilon) +
                        "Flora=${ecosystem.floraDensityPercent}% P(KING)=${ecosystem.pKingBalance}%"
                )
            }
        )

        // 3. NO_CULL / Zz[persist] Starlight Lane Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Starlight lane",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "NO_CULL STARLIGHT LANE // Zz[persist]",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TelemetryPill(text = "${starlightLane.size} PINNED", color = trustColors.verified)
                }
                Text(
                    text = "Rare & quiet harmonic signals are permanently preserved here and never overwritten by transient etch buffers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                starlightLane.take(4).forEach { w ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${w.id}  ${w.latch17Hex}  ${w.morton34Hex}  ${w.harmonicHz}Hz",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ε=%.3f ${w.tag}".format(w.mullEpsilon),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IsmpSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .height(28.dp)
                .testTag(tag)
        )
    }
}

@Composable
private fun IsmpAcrylicStereoCanvas(
    world: DevIslandWorld,
    stereoMode: IsmpStereoMode,
    posture: IsmpPosture,
    stateMix: Float,
    activePhase: Float,
    shearAmount: Float,
    animTimeSec: Float,
    frameTick: Long,
    etches: List<Z1EtchMark>,
    sparks: List<IsmpSpark3D>,
    kineticFrame: KineticBalanceFrame,
    onTapViewport: (u: Float, v: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF101929), Color(0xFF070B12))
                )
            )
            .pointerInput(stereoMode) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val localX = if (stereoMode == IsmpStereoMode.SBS_3D) {
                        val halfW = w * 0.5f
                        ((tap.x % halfW) / halfW) * 2f - 1f
                    } else {
                        (tap.x / w) * 2f - 1f
                    }
                    val localY = (tap.y / h) * 2f - 1f
                    onTapViewport(localX.coerceIn(-0.9f, 0.9f), localY.coerceIn(-0.9f, 0.9f))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Smooth isometric rotation driven by time + kinetic Q load
            val baseYaw = 0.68f + sin(animTimeSec * 0.35f) * 0.24f + kineticFrame.orbX * 0.14f
            // Morph pitch smoothly between flat 2D imager (top-down ~1.48 rad) and isometric 3D (~0.62 rad)
            val pitch = 1.48f - stateMix * 0.86f
            // Focal convergence depth tracks activePhase slab
            val focusY = (activePhase - 2f) * 0.92f * stateMix
            val focusDist = 14.0f - focusY * sin(pitch)

            when (stereoMode) {
                IsmpStereoMode.SBS_3D -> {
                    val halfW = w * 0.5f
                    val scale = min(halfW, h) * 0.105f
                    drawAcrylicEyePass(
                        world = world,
                        posture = posture,
                        stateMix = stateMix,
                        activePhase = activePhase,
                        yawRad = baseYaw,
                        pitchRad = pitch,
                        focusDist = focusDist,
                        shear = +shearAmount,
                        vx = 0f,
                        vy = 0f,
                        vw = halfW,
                        vh = h,
                        scale = scale,
                        animTimeSec = animTimeSec,
                        etches = etches,
                        sparks = sparks,
                        tintOverride = null,
                        blendMode = BlendMode.SrcOver
                    )
                    drawAcrylicEyePass(
                        world = world,
                        posture = posture,
                        stateMix = stateMix,
                        activePhase = activePhase,
                        yawRad = baseYaw,
                        pitchRad = pitch,
                        focusDist = focusDist,
                        shear = -shearAmount,
                        vx = halfW,
                        vy = 0f,
                        vw = halfW,
                        vh = h,
                        scale = scale,
                        animTimeSec = animTimeSec,
                        etches = etches,
                        sparks = sparks,
                        tintOverride = null,
                        blendMode = BlendMode.SrcOver
                    )
                    // Center stereoscopic divider line
                    drawLine(
                        color = Color(0xFFE5B84B).copy(alpha = 0.45f),
                        start = Offset(halfW, 0f),
                        end = Offset(halfW, h),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }
                IsmpStereoMode.ANAGLYPH -> {
                    val scale = min(w, h) * 0.115f
                    // Left eye: pure Red channel (+shear)
                    drawAcrylicEyePass(
                        world = world,
                        posture = posture,
                        stateMix = stateMix,
                        activePhase = activePhase,
                        yawRad = baseYaw,
                        pitchRad = pitch,
                        focusDist = focusDist,
                        shear = +shearAmount * 1.15f,
                        vx = 0f,
                        vy = 0f,
                        vw = w,
                        vh = h,
                        scale = scale,
                        animTimeSec = animTimeSec,
                        etches = etches,
                        sparks = sparks,
                        tintOverride = Color(0xFFFF384C),
                        blendMode = BlendMode.Plus
                    )
                    // Right eye: pure Cyan channel (-shear)
                    drawAcrylicEyePass(
                        world = world,
                        posture = posture,
                        stateMix = stateMix,
                        activePhase = activePhase,
                        yawRad = baseYaw,
                        pitchRad = pitch,
                        focusDist = focusDist,
                        shear = -shearAmount * 1.15f,
                        vx = 0f,
                        vy = 0f,
                        vw = w,
                        vh = h,
                        scale = scale,
                        animTimeSec = animTimeSec,
                        etches = etches,
                        sparks = sparks,
                        tintOverride = Color(0xFF2CEBFF),
                        blendMode = BlendMode.Plus
                    )
                }
                IsmpStereoMode.IMAGER_2D -> {
                    val scale = min(w, h) * 0.115f
                    drawAcrylicEyePass(
                        world = world,
                        posture = posture,
                        stateMix = stateMix,
                        activePhase = activePhase,
                        yawRad = baseYaw,
                        pitchRad = pitch,
                        focusDist = focusDist,
                        shear = 0f,
                        vx = 0f,
                        vy = 0f,
                        vw = w,
                        vh = h,
                        scale = scale,
                        animTimeSec = animTimeSec,
                        etches = etches,
                        sparks = sparks,
                        tintOverride = null,
                        blendMode = BlendMode.SrcOver
                    )
                }
            }
        }

        // Subtle viewport eye badges
        if (stereoMode == IsmpStereoMode.SBS_3D) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "L-EYE (+S)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp
                    ),
                    color = Color(0xFFA5F3FC).copy(alpha = 0.78f)
                )
                Text(
                    text = "R-EYE (-S)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp
                    ),
                    color = Color(0xFFA5F3FC).copy(alpha = 0.78f)
                )
            }
        } else {
            Text(
                text = if (stereoMode == IsmpStereoMode.ANAGLYPH) "ANAGLYPH R/C • TAP TO ETCH Z1" else "2D ORTHO IMAGER • TAP TO ETCH Z1",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                ),
                color = Color(0xFFA5F3FC).copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            )
        }
    }
}

private fun DrawScope.drawAcrylicEyePass(
    world: DevIslandWorld,
    posture: IsmpPosture,
    stateMix: Float,
    activePhase: Float,
    yawRad: Float,
    pitchRad: Float,
    focusDist: Float,
    shear: Float,
    vx: Float,
    vy: Float,
    vw: Float,
    vh: Float,
    scale: Float,
    animTimeSec: Float,
    etches: List<Z1EtchMark>,
    sparks: List<IsmpSpark3D>,
    tintOverride: Color?,
    blendMode: BlendMode
) {
    // Draw slabs from bottom Z0 up to apex Z4 for accurate translucent layering
    ACRYLIC_LAYERS.forEach { layer ->
        val (offX, offY, tiltDelta) = computeSlabTransform(
            layer.index, posture, stateMix, activePhase, animTimeSec
        )
        val slabYaw = yawRad + tiltDelta
        val half = layer.halfSize
        val thickness = 0.14f * (0.35f + 0.65f * stateMix)
        val phaseDist = abs(layer.index - activePhase)
        val focusResonance = cos((phaseDist.coerceAtMost(2.2f) / 2.2f) * (PI / 2.0)).toFloat().coerceAtLeast(0f)

        fun proj(x: Float, y: Float, z: Float): ProjectedPoint = projectOrthoObliqueStereo(
            p = Vec3(x + offX, y + offY, z),
            yawRad = slabYaw,
            pitchRad = pitchRad,
            focusDist = focusDist,
            shear = shear,
            viewportX = vx,
            viewportY = vy,
            viewportW = vw,
            viewportH = vh,
            orthoScale = scale
        )

        val topCorners = listOf(
            proj(-half, thickness, -half),
            proj(half, thickness, -half),
            proj(half, thickness, half),
            proj(-half, thickness, half)
        )
        val botCorners = listOf(
            proj(-half, -thickness, -half),
            proj(half, -thickness, -half),
            proj(half, -thickness, half),
            proj(-half, -thickness, half)
        )

        val fillBase = tintOverride ?: layer.color
        val rimBase = tintOverride ?: layer.rimColor
        val slabAlpha = (0.14f + focusResonance * 0.20f) * if (tintOverride != null) 0.72f else 1f

        val topPath = Path().apply {
            moveTo(topCorners[0].sx, topCorners[0].sy)
            lineTo(topCorners[1].sx, topCorners[1].sy)
            lineTo(topCorners[2].sx, topCorners[2].sy)
            lineTo(topCorners[3].sx, topCorners[3].sy)
            close()
        }

        // Translucent acrylic face
        drawPath(
            path = topPath,
            color = fillBase.copy(alpha = slabAlpha),
            blendMode = blendMode
        )

        // Vertical acrylic edge thickness strokes (laser-cut glass bevel)
        if (stateMix > 0.08f) {
            for (i in 0 until 4) {
                drawLine(
                    color = rimBase.copy(alpha = 0.34f + focusResonance * 0.32f),
                    start = Offset(topCorners[i].sx, topCorners[i].sy),
                    end = Offset(botCorners[i].sx, botCorners[i].sy),
                    strokeWidth = 1.0.dp.toPx(),
                    blendMode = blendMode
                )
            }
        }

        // Crisp glowing acrylic rim outline
        drawPath(
            path = topPath,
            color = rimBase.copy(alpha = 0.42f + focusResonance * 0.48f),
            style = Stroke(width = (1.1f + focusResonance * 1.1f).dp.toPx()),
            blendMode = blendMode
        )

        // Project real DevIslandWorld tiles belonging to this elevation tier onto the acrylic sheet
        val targetMinState = layer.index + 1
        for (r in 0 until world.rows step 2) {
            for (c in 0 until world.cols step 2) {
                val cellState = world.get(r, c)
                if (cellState >= targetMinState) {
                    val u = ((c.toFloat() / (world.cols - 1)) * 2f - 1f) * half * 0.80f
                    val v = ((r.toFloat() / (world.rows - 1)) * 2f - 1f) * half * 0.80f
                    val pt = proj(u, thickness + 0.04f, v)
                    drawCircle(
                        color = rimBase.copy(alpha = 0.48f + focusResonance * 0.40f),
                        radius = (1.6f + focusResonance * 1.4f).dp.toPx(),
                        center = Offset(pt.sx, pt.sy),
                        blendMode = blendMode
                    )
                }
            }
        }

        // Persistent Z1 Etch Layer (etch rings + NO_CULL Starlight diamonds)
        if (layer.index == 1) {
            etches.forEach { mark ->
                val ex = mark.u * half * 0.80f
                val ez = mark.v * half * 0.80f
                val center = proj(ex, thickness + 0.05f, ez)
                val pulse = 1f + 0.18f * sin(animTimeSec * 3.5f + mark.ageSec)
                val ringColor = tintOverride ?: mark.color
                drawCircle(
                    color = ringColor.copy(alpha = if (mark.isStarlight) 0.90f else 0.65f),
                    radius = (if (mark.isStarlight) 6.0f else 4.2f).dp.toPx() * pulse,
                    center = Offset(center.sx, center.sy),
                    style = Stroke(width = 1.4.dp.toPx()),
                    blendMode = blendMode
                )
                if (mark.isStarlight) {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.92f),
                        radius = 2.4.dp.toPx(),
                        center = Offset(center.sx, center.sy),
                        blendMode = blendMode
                    )
                }
            }
        }
    }

    // 3D Impact Sparks projected into stereo eye
    sparks.forEach { sp ->
        val p = projectOrthoObliqueStereo(
            p = Vec3(sp.x, sp.y, sp.z),
            yawRad = yawRad,
            pitchRad = pitchRad,
            focusDist = focusDist,
            shear = shear,
            viewportX = vx,
            viewportY = vy,
            viewportW = vw,
            viewportH = vh,
            orthoScale = scale
        )
        val alpha = (1f - sp.life / sp.maxLife).coerceIn(0f, 1f)
        drawCircle(
            color = (tintOverride ?: sp.color).copy(alpha = alpha * 0.92f),
            radius = 2.2.dp.toPx(),
            center = Offset(p.sx, p.sy),
            blendMode = blendMode
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KineticBalanceCycleCard(
    currentFrame: KineticBalanceFrame,
    autoCycle: Boolean,
    onToggleAutoCycle: () -> Unit,
    onSelectFrame: (Int) -> Unit,
    onSealPersistToLedger: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val animOrbX by animateFloatAsState(
        targetValue = currentFrame.orbX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "kineticOrbX"
    )
    val animOrbY by animateFloatAsState(
        targetValue = currentFrame.orbY,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "kineticOrbY"
    )
    val animLeftBar by animateFloatAsState(
        targetValue = currentFrame.leftBarDensity,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "leftBar"
    )
    val animRightBar by animateFloatAsState(
        targetValue = currentFrame.rightBarDensity,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "rightBar"
    )

    val phaseAccent = when (currentFrame) {
        KineticBalanceFrame.OBSERVE -> MaterialTheme.colorScheme.secondary
        KineticBalanceFrame.LOAD -> trustColors.drift
        KineticBalanceFrame.JUDGE -> trustColors.tamper
        KineticBalanceFrame.DODGE -> trustColors.trackChromeOs
        KineticBalanceFrame.REBALANCE -> trustColors.verified
        KineticBalanceFrame.SETTLE -> MaterialTheme.colorScheme.primary
    }

    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FRAME ${currentFrame.frameNum} // ${currentFrame.title}",
                        style = MaterialTheme.typography.labelMedium,
                        color = phaseAccent
                    )
                    Text(
                        text = "${currentFrame.qLabel} • ${currentFrame.cueLabel}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TelemetryPill(text = currentFrame.cueLabel, color = phaseAccent)
                    OutlinedButton(
                        onClick = onToggleAutoCycle,
                        modifier = Modifier.testTag("kinetic_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (autoCycle) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (autoCycle) "Pause cycle" else "Play cycle",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Live Kinetic Vector Equilibrium Visualizer + ASCII Telemetry Readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(126.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A0F17))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val cx = w * 0.5f
                        val cy = h * 0.54f

                        // Center equilibrium axis │
                        drawLine(
                            color = Color(0xFF94A3B8).copy(alpha = 0.5f),
                            start = Offset(cx, h * 0.14f),
                            end = Offset(cx, h * 0.88f),
                            strokeWidth = 1.5.dp.toPx()
                        )

                        // Dual density bars (░░░░░░ │ ▒▓███ -> ░▒▓███│██▓▒░ -> ░░▒▓██│██▓▒░░)
                        val barMaxW = w * 0.36f
                        val barH = 14.dp.toPx()
                        val leftW = barMaxW * animLeftBar
                        val rightW = barMaxW * animRightBar

                        drawRoundRect(
                            color = phaseAccent.copy(alpha = 0.25f + animLeftBar * 0.55f),
                            topLeft = Offset(cx - leftW - 4.dp.toPx(), cy - barH / 2f),
                            size = Size(leftW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                        drawRoundRect(
                            color = phaseAccent.copy(alpha = 0.25f + animRightBar * 0.55f),
                            topLeft = Offset(cx + 4.dp.toPx(), cy - barH / 2f),
                            size = Size(rightW, barH),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )

                        // Kinetic vector ray from equilibrium to moving orb
                        val orbPos = Offset(cx + animOrbX * (w * 0.36f), cy + animOrbY * (h * 0.38f))
                        drawLine(
                            color = phaseAccent.copy(alpha = 0.72f),
                            start = Offset(cx, cy),
                            end = orbPos,
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Threshold contact / harmonic center mark (× / * / ·)
                        drawCircle(
                            color = phaseAccent,
                            radius = if (currentFrame == KineticBalanceFrame.JUDGE) 5.dp.toPx() else 3.5.dp.toPx(),
                            center = Offset(cx, cy)
                        )

                        // Moving kinetic orb (○ / ◎ / ·)
                        drawCircle(
                            color = phaseAccent.copy(alpha = 0.22f),
                            radius = 12.dp.toPx(),
                            center = orbPos
                        )
                        drawCircle(
                            color = phaseAccent,
                            radius = 6.dp.toPx(),
                            center = orbPos,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(0.95f)
                        .height(126.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, phaseAccent.copy(alpha = 0.40f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = currentFrame.asciiPreview,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Interactive 6-Frame Step Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KineticBalanceFrame.entries.forEachIndexed { idx, frame ->
                    FilterChip(
                        selected = currentFrame == frame,
                        onClick = { onSelectFrame(idx) },
                        label = {
                            Text(
                                text = "${frame.frameNum} ${frame.title}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("kinetic_frame_${frame.frameNum}")
                    )
                }
            }

            OutlinedButton(
                onClick = onSealPersistToLedger,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ismp_seal_persist_ledger_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Seal ISMP + Zz[persist] Snapshot to SHA-256 Ledger")
            }
        }
    }
}

package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.PlatformTrack
import com.example.data.model.ThemeMode

@Immutable
data class TrustSemanticColors(
    val verified: Color,
    val drift: Color,
    val tamper: Color,
    val tamperContainer: Color,
    val trackAndroid: Color,
    val trackChromeOs: Color,
    val trackEdgeOs: Color,
    val trackServo: Color,
    val hairline: Color
) {
    fun trackColor(track: PlatformTrack): Color = when (track) {
        PlatformTrack.ANDROID -> trackAndroid
        PlatformTrack.CHROMEOS -> trackChromeOs
        PlatformTrack.EDGEOS -> trackEdgeOs
        PlatformTrack.SERVO -> trackServo
    }
}

val LocalTrustColors = staticCompositionLocalOf {
    TrustSemanticColors(
        verified = DarkVerifiedEmerald,
        drift = DarkDriftAmber,
        tamper = DarkTamperCrimson,
        tamperContainer = DarkTamperContainer,
        trackAndroid = TrackAndroidDark,
        trackChromeOs = TrackChromeOsDark,
        trackEdgeOs = TrackEdgeOsDark,
        trackServo = TrackServoDark,
        hairline = ObsidianOutline
    )
}

private val ObsidianGoldColorScheme = darkColorScheme(
    primary = SovereignGold,
    onPrimary = SovereignGoldInk,
    primaryContainer = SovereignGoldContainer,
    onPrimaryContainer = SovereignGoldOnContainer,
    secondary = CoolTitanium,
    onSecondary = CoolTitaniumInk,
    secondaryContainer = SlateCarbonHigh,
    onSecondaryContainer = ObsidianOnSurface,
    tertiary = DarkVerifiedEmerald,
    onTertiary = Color(0xFF002114),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = SlateCarbonSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = SlateCarbonContainer,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = Color(0xFF12171E),
    surfaceContainer = SlateCarbonSurface,
    surfaceContainerHigh = SlateCarbonContainer,
    surfaceContainerHighest = SlateCarbonHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = DarkTamperCrimson,
    onError = Color(0xFFFFFFFF),
    errorContainer = DarkTamperContainer,
    onErrorContainer = Color(0xFFFFDADA)
)

private val PorcelainLabColorScheme = lightColorScheme(
    primary = BurnishedBronzeGold,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = BurnishedGoldContainer,
    onPrimaryContainer = BurnishedGoldOnContainer,
    secondary = GraphiteSlate,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = SoftStoneContainer,
    onSecondaryContainer = PorcelainOnSurface,
    tertiary = LightVerifiedEmerald,
    onTertiary = Color(0xFFFFFFFF),
    background = PorcelainBg,
    onBackground = PorcelainOnSurface,
    surface = LabWhiteSurface,
    onSurface = PorcelainOnSurface,
    surfaceVariant = SoftStoneContainer,
    onSurfaceVariant = PorcelainOnSurfaceVariant,
    surfaceContainerLowest = LabWhiteSurface,
    surfaceContainerLow = Color(0xFFFAF8F4),
    surfaceContainer = SoftStoneContainer,
    surfaceContainerHigh = SoftStoneHigh,
    surfaceContainerHighest = Color(0xFFDAD4C6),
    outline = PorcelainOutline,
    outlineVariant = PorcelainOutlineVariant,
    error = LightTamperCrimson,
    onError = Color(0xFFFFFFFF),
    errorContainer = LightTamperContainer,
    onErrorContainer = Color(0xFF5D0A10)
)

private val DarkSemantic = TrustSemanticColors(
    verified = DarkVerifiedEmerald,
    drift = DarkDriftAmber,
    tamper = DarkTamperCrimson,
    tamperContainer = DarkTamperContainer,
    trackAndroid = TrackAndroidDark,
    trackChromeOs = TrackChromeOsDark,
    trackEdgeOs = TrackEdgeOsDark,
    trackServo = TrackServoDark,
    hairline = ObsidianOutline
)

private val LightSemantic = TrustSemanticColors(
    verified = LightVerifiedEmerald,
    drift = LightDriftAmber,
    tamper = LightTamperCrimson,
    tamperContainer = LightTamperContainer,
    trackAndroid = TrackAndroidLight,
    trackChromeOs = TrackChromeOsLight,
    trackEdgeOs = TrackEdgeOsLight,
    trackServo = TrackServoLight,
    hairline = PorcelainOutline
)

val FairchildShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FairchildTrustTheme(
    themeMode: ThemeMode = ThemeMode.OBSIDIAN_GOLD,
    highContrast: Boolean = false,
    largeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.OBSIDIAN_GOLD -> true
        ThemeMode.PORCELAIN_LAB -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val baseScheme = if (useDark) ObsidianGoldColorScheme else PorcelainLabColorScheme
    val colorScheme = if (!highContrast) {
        baseScheme
    } else if (useDark) {
        baseScheme.copy(
            background = Color(0xFF05070A),
            surface = Color(0xFF0C1016),
            surfaceContainer = Color(0xFF10151E),
            surfaceContainerLow = Color(0xFF090D12),
            surfaceContainerHigh = Color(0xFF161D29),
            onBackground = Color(0xFFFFFFFF),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFFD6E0EC),
            primary = Color(0xFFFFD666),
            onPrimary = Color(0xFF0D0900),
            outline = Color(0xFF8CA0B8)
        )
    } else {
        baseScheme.copy(
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surfaceContainer = Color(0xFFF5F3EE),
            onBackground = Color(0xFF000000),
            onSurface = Color(0xFF000000),
            onSurfaceVariant = Color(0xFF222A33),
            primary = Color(0xFF6B4700),
            onPrimary = Color(0xFFFFFFFF),
            outline = Color(0xFF475569)
        )
    }

    val baseSemantic = if (useDark) DarkSemantic else LightSemantic
    val semanticColors = if (!highContrast) {
        baseSemantic
    } else if (useDark) {
        baseSemantic.copy(
            verified = Color(0xFF5CF2B8),
            drift = Color(0xFFFFBD59),
            tamper = Color(0xFFFF7A80),
            hairline = Color(0xFF8CA0B8)
        )
    } else {
        baseSemantic.copy(
            verified = Color(0xFF09593B),
            drift = Color(0xFF8A4700),
            tamper = Color(0xFF9E141B),
            hairline = Color(0xFF475569)
        )
    }

    val baseDensity = LocalDensity.current
    val effectiveDensity = if (largeText) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * 1.15f).coerceAtMost(2.0f)
        )
    } else {
        baseDensity
    }

    CompositionLocalProvider(
        LocalTrustColors provides semanticColors,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FairchildTypography,
            shapes = FairchildShapes,
            content = content
        )
    }
}

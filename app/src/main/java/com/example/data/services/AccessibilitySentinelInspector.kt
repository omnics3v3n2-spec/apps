package com.example.data.services

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.CaptioningManager
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.prefs.ConsolePreferences
import com.example.ui.theme.TrustSemanticColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class WcagGrade(val label: String, val passing: Boolean) {
    AAA("WCAG AAA", true),
    AA("WCAG AA", true),
    AA_LARGE("AA LARGE", true),
    FAIL("BELOW AA", false)
}

data class ContrastAuditCheck(
    val id: String,
    val label: String,
    val foreground: Color,
    val background: Color,
    val ratio: Double,
    val grade: WcagGrade,
    val isGraphicalElement: Boolean = false
)

data class AccessibilitySentinelSnapshot(
    val osAccessibilityEnabled: Boolean,
    val touchExplorationActive: Boolean,
    val activeOsServiceCount: Int,
    val systemFontScale: Float,
    val boldTextActive: Boolean,
    val reducedMotionOsActive: Boolean,
    val captioningEnabled: Boolean,
    val contrastChecks: List<ContrastAuditCheck>,
    val overallScore: Int,
    val failingCheckCount: Int,
    val capturedAtMs: Long
)

/**
 * Creator-Program-compliant in-app Accessibility Sentinel inspector.
 * Uses only standard read-only Android AccessibilityManager/Settings queries and
 * WCAG 2.1 luminance calculations inside the app — zero BIND_ACCESSIBILITY_SERVICE.
 */
object AccessibilitySentinelInspector {

    fun captureSnapshot(
        context: Context,
        colorScheme: ColorScheme,
        trustColors: TrustSemanticColors,
        preferences: ConsolePreferences
    ): AccessibilitySentinelSnapshot {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val osEnabled = am?.isEnabled == true
        val touchExplore = am?.isTouchExplorationEnabled == true
        val serviceCount = runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)?.size ?: 0
        }.getOrDefault(0)

        val config = context.resources.configuration
        val fontScale = config.fontScale
        val boldText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            config.fontWeightAdjustment > 0
        } else {
            false
        }

        val animatorScale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }.getOrDefault(1.0f)
        val reducedMotionOs = animatorScale <= 0.01f

        val captioning = runCatching {
            val cm = context.getSystemService(Context.CAPTIONING_SERVICE) as? CaptioningManager
            cm?.isEnabled == true
        }.getOrDefault(false)

        val checks = listOf(
            buildCheck(
                id = "primary_action",
                label = "Primary Action Ink / Gold",
                fg = colorScheme.onPrimary,
                bg = colorScheme.primary
            ),
            buildCheck(
                id = "body_surface",
                label = "Primary Copy / Card Surface",
                fg = colorScheme.onSurface,
                bg = colorScheme.surface
            ),
            buildCheck(
                id = "secondary_copy",
                label = "Secondary Telemetry / Surface",
                fg = colorScheme.onSurfaceVariant,
                bg = colorScheme.surface
            ),
            buildCheck(
                id = "verified_badge",
                label = "Verified Status / Container",
                fg = trustColors.verified,
                bg = colorScheme.surfaceContainer
            ),
            buildCheck(
                id = "tamper_alert",
                label = "Tamper Alert Copy / Container",
                fg = colorScheme.onErrorContainer,
                bg = colorScheme.errorContainer
            ),
            buildCheck(
                id = "border_focus",
                label = "Card Outline / Surface (UI 3:1)",
                fg = colorScheme.outline,
                bg = colorScheme.surface,
                isGraphical = true
            )
        )

        val failingCount = checks.count { !it.grade.passing }
        val aaaCount = checks.count { it.grade == WcagGrade.AAA }
        val baseContrastScore = ((checks.size - failingCount).toFloat() / checks.size) * 70f
        val aaaBonus = (aaaCount.toFloat() / checks.size) * 18f
        val guardrailBonus = (if (preferences.sentinelHighContrast) 5f else 0f) +
            (if (preferences.sentinelSpokenAlerts) 4f else 0f) +
            (if (preferences.sentinelLargeText || fontScale >= 1.1f) 3f else 0f) +
            (if (preferences.sentinelReducedMotion || reducedMotionOs) 2f else 0f)
        val overallScore = (baseContrastScore + aaaBonus + guardrailBonus).roundToInt().coerceIn(0, 100)

        return AccessibilitySentinelSnapshot(
            osAccessibilityEnabled = osEnabled,
            touchExplorationActive = touchExplore,
            activeOsServiceCount = serviceCount,
            systemFontScale = fontScale,
            boldTextActive = boldText,
            reducedMotionOsActive = reducedMotionOs,
            captioningEnabled = captioning,
            contrastChecks = checks,
            overallScore = overallScore,
            failingCheckCount = failingCount,
            capturedAtMs = System.currentTimeMillis()
        )
    }

    fun computeContrastRatio(foreground: Color, background: Color): Double {
        val l1 = foreground.luminance().toDouble()
        val l2 = background.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun buildCheck(
        id: String,
        label: String,
        fg: Color,
        bg: Color,
        isGraphical: Boolean = false
    ): ContrastAuditCheck {
        val ratio = computeContrastRatio(fg, bg)
        val grade = if (isGraphical) {
            when {
                ratio >= 4.5 -> WcagGrade.AAA
                ratio >= 3.0 -> WcagGrade.AA
                else -> WcagGrade.FAIL
            }
        } else {
            when {
                ratio >= 7.0 -> WcagGrade.AAA
                ratio >= 4.5 -> WcagGrade.AA
                ratio >= 3.0 -> WcagGrade.AA_LARGE
                else -> WcagGrade.FAIL
            }
        }
        return ContrastAuditCheck(
            id = id,
            label = label,
            foreground = fg,
            background = bg,
            ratio = ratio,
            grade = grade,
            isGraphicalElement = isGraphical
        )
    }
}

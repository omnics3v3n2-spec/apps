package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConcernSeverity
import com.example.data.model.PlatformTrack
import com.example.data.prefs.ConsolePreferences
import com.example.data.services.AccessibilitySentinelBus
import com.example.data.services.AccessibilitySentinelInspector
import com.example.data.services.ContrastAuditCheck
import com.example.data.services.FairchildAccessibilitySentinelScanner
import com.example.data.services.WcagGrade
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors

enum class SentinelSubTab(val label: String, val testTag: String) {
    ACCESSIBILITY("Accessibility", "sentinel_tab_accessibility"),
    GEOFENCE("Geofenced Zone", "sentinel_tab_geofence")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessibilitySentinelScreen(
    preferences: ConsolePreferences,
    initialTab: SentinelSubTab = SentinelSubTab.ACCESSIBILITY,
    onBack: () -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onToggleLargeText: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleSpokenAlerts: (Boolean) -> Unit,
    onSaveGeofenceZone: (name: String, lat: Double, lon: Double, radiusMeters: Float, projectedOnRadar: Boolean) -> Unit,
    onSelectGeofencePolygonId: (String) -> Unit,
    onToggleGeofenceAdminRestriction: (Boolean) -> Unit,
    onSealSentinelAudit: (targetLabel: String, summary: String) -> Unit,
    onFileAccessibilityConcern: (title: String, summary: String, severity: ConcernSeverity, track: PlatformTrack, step: String) -> Unit,
    onTriggerPerimeterLockdown: (zoneName: String, distanceMeters: Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val trustColors = LocalTrustColors.current

    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var lastAnnouncement by remember { mutableStateOf("") }
    val serviceRuntime by AccessibilitySentinelBus.state.collectAsStateWithLifecycle()
    val osAccessibilityEnabled = remember(refreshTick, serviceRuntime.totalEventsObserved) {
        FairchildAccessibilitySentinelScanner.isOsAccessibilityActive(context)
    }

    val snapshot = remember(
        refreshTick,
        colorScheme,
        trustColors,
        preferences.sentinelHighContrast,
        preferences.sentinelLargeText,
        preferences.sentinelReducedMotion,
        preferences.sentinelSpokenAlerts
    ) {
        AccessibilitySentinelInspector.captureSnapshot(
            context = context,
            colorScheme = colorScheme,
            trustColors = trustColors,
            preferences = preferences
        )
    }

    val scoreColor = when {
        snapshot.overallScore >= 85 -> trustColors.verified
        snapshot.overallScore >= 65 -> trustColors.drift
        else -> trustColors.tamper
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("sentinel_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to console"
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = "Accessibility Sentinel",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ACCESSIBILITY SENTINEL",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "In-App WCAG Auditor, OS Telemetry & Guardrails",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { refreshTick += 1 },
                    modifier = Modifier.testTag("sentinel_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Re-scan accessibility state",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        HorizontalDivider(color = trustColors.hairline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SentinelSubTab.entries.forEach { tab ->
                        val icon = if (tab == SentinelSubTab.ACCESSIBILITY) {
                            Icons.Rounded.AccessibilityNew
                        } else {
                            Icons.Rounded.Radar
                        }
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag(tab.testTag)
                        )
                    }
                }
            }

            if (activeTab == SentinelSubTab.GEOFENCE) {
                item {
                    GeofenceZoneSection(
                        preferences = preferences,
                        onSaveGeofenceZone = onSaveGeofenceZone,
                        onSelectPolygonId = onSelectGeofencePolygonId,
                        onToggleAdminRestriction = onToggleGeofenceAdminRestriction,
                        onSealGeofenceAttestation = { summary ->
                            onSealSentinelAudit("Project Geofenced Zone", summary)
                        },
                        onFileBreachConcern = onFileAccessibilityConcern,
                        onTriggerPerimeterLockdown = onTriggerPerimeterLockdown
                    )
                }
            } else {
            // 0. In-App Accessibility Hygiene Monitor Card
            item {
                SystemAccessibilityMonitorCard(
                    runtimeState = serviceRuntime,
                    osAccessibilityEnabled = osAccessibilityEnabled,
                    onRunInAppScan = {
                        FairchildAccessibilitySentinelScanner.scanInAppViewTree(
                            rootView = view.rootView,
                            screenLabel = "Fairchild Protiot Sentinel"
                        )
                    },
                    onClearEvents = { AccessibilitySentinelBus.clearEvents() },
                    onSealServiceTelemetry = { summary ->
                        onSealSentinelAudit("In-App Accessibility Sentinel", summary)
                    },
                    onFileAnomalyConcern = onFileAccessibilityConcern
                )
            }

            // 1. Sentinel Posture & Live OS Telemetry Card
            item {
                SovereignCard(
                    highlighted = true,
                    accentBorder = scoreColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sentinel_posture_card")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = "Sentinel status",
                                    tint = scoreColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "IN-APP SENTINEL ACTIVE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scoreColor
                                )
                            }
                            TelemetryPill(text = "${snapshot.overallScore}/100 WCAG", color = scoreColor)
                        }

                        LinearProgressIndicator(
                            progress = { snapshot.overallScore / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape),
                            color = scoreColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TelemetryPill(
                                text = if (snapshot.touchExplorationActive) "TALKBACK ON" else "TALKBACK OFF",
                                color = if (snapshot.touchExplorationActive) trustColors.verified else MaterialTheme.colorScheme.secondary
                            )
                            TelemetryPill(
                                text = "FONT ${"%.2fx".format(snapshot.systemFontScale)}",
                                color = MaterialTheme.colorScheme.primary
                            )
                            TelemetryPill(
                                text = if (snapshot.boldTextActive) "BOLD TEXT ON" else "REGULAR WEIGHT",
                                color = MaterialTheme.colorScheme.secondary
                            )
                            TelemetryPill(
                                text = if (snapshot.reducedMotionOsActive) "OS REDUCED MOTION" else "STANDARD MOTION",
                                color = if (snapshot.reducedMotionOsActive) trustColors.verified else MaterialTheme.colorScheme.secondary
                            )
                            TelemetryPill(
                                text = "OS SERVICES: ${snapshot.activeOsServiceCount}",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Text(
                            text = "Pairs live WCAG 2.1 contrast auditing, in-app view-tree hygiene checks, and AccessibilityManager telemetry strictly on-device inside Fairchild Protiot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. Active In-App Guardrail Controls
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ACTIVE IN-APP GUARDRAILS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        SentinelToggleRow(
                            title = "High-Contrast AAA Boost",
                            subtitle = "Upgrades borders, surface ink, and telemetry badges for maximum luminance contrast across the console.",
                            checked = preferences.sentinelHighContrast,
                            onCheckedChange = onToggleHighContrast,
                            tag = "sentinel_toggle_high_contrast"
                        )
                        HorizontalDivider(color = trustColors.hairline)

                        SentinelToggleRow(
                            title = "Large Text Readability (+15%)",
                            subtitle = "Scales typography cleanly on top of your system font scale while preserving touch targets.",
                            checked = preferences.sentinelLargeText,
                            onCheckedChange = onToggleLargeText,
                            tag = "sentinel_toggle_large_text"
                        )
                        HorizontalDivider(color = trustColors.hairline)

                        SentinelToggleRow(
                            title = "Reduced Motion Mode",
                            subtitle = "Dampens continuous radar and ambient particle motion for motion-sensitive sessions.",
                            checked = preferences.sentinelReducedMotion,
                            onCheckedChange = onToggleReducedMotion,
                            tag = "sentinel_toggle_reduced_motion"
                        )
                        HorizontalDivider(color = trustColors.hairline)

                        SentinelToggleRow(
                            title = "Live Spoken Security Announcements",
                            subtitle = "Dispatches in-app accessibility live-region announcements for sentinel checks and C2 actions.",
                            checked = preferences.sentinelSpokenAlerts,
                            onCheckedChange = onToggleSpokenAlerts,
                            tag = "sentinel_toggle_spoken_alerts"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val msg = "Fairchild Protiot Accessibility Sentinel active. Score ${snapshot.overallScore} of 100. ${snapshot.failingCheckCount} contrast findings."
                                    lastAnnouncement = msg
                                    @Suppress("DEPRECATION")
                                    view.announceForAccessibility(msg)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sentinel_test_announce_button")
                            ) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Live Alert", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sentinel_open_os_settings_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("OS Settings", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        if (lastAnnouncement.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        liveRegion = LiveRegionMode.Polite
                                        contentDescription = lastAnnouncement
                                    }
                                    .testTag("sentinel_live_region_banner")
                            ) {
                                Text(
                                    text = "LIVE REGION: $lastAnnouncement",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Live WCAG 2.1 Contrast Audit Matrix
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                    imageVector = Icons.Rounded.Contrast,
                                    contentDescription = "WCAG contrast audit",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "LIVE WCAG 2.1 CONTRAST AUDIT",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TelemetryPill(
                                text = if (snapshot.failingCheckCount == 0) "ALL PASS" else "${snapshot.failingCheckCount} BELOW AA",
                                color = if (snapshot.failingCheckCount == 0) trustColors.verified else trustColors.tamper
                            )
                        }

                        snapshot.contrastChecks.forEach { check ->
                            ContrastAuditRow(check = check)
                        }
                    }
                }
            }

            // 4. Ledger Seal & Remediation Actions
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "SENTINEL GOVERNANCE ACTIONS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(
                            onClick = {
                                val summary = "Accessibility Sentinel Audit • WCAG=${snapshot.overallScore}/100 • " +
                                    "Failing=${snapshot.failingCheckCount} • TalkBack=${snapshot.touchExplorationActive} • " +
                                    "Font=${"%.2fx".format(snapshot.systemFontScale)} • HighContrast=${preferences.sentinelHighContrast} • " +
                                    "LargeText=${preferences.sentinelLargeText}"
                                onSealSentinelAudit("Accessibility Sentinel", summary)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sentinel_seal_ledger_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Seal Accessibility Audit to SHA-256 Ledger")
                        }
                        if (snapshot.failingCheckCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    val failedNames = snapshot.contrastChecks
                                        .filter { !it.grade.passing }
                                        .joinToString(", ") { "${it.label} (${"%.1f".format(it.ratio)}:1)" }
                                    onFileAccessibilityConcern(
                                        "WCAG Contrast Finding (${snapshot.failingCheckCount} surface pairs)",
                                        "Accessibility Sentinel detected low-contrast surfaces: $failedNames.",
                                        ConcernSeverity.MEDIUM,
                                        PlatformTrack.ANDROID,
                                        "Enable High-Contrast AAA Boost or increase foreground/background luminance separation to >= 4.5:1."
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sentinel_file_concern_button"),
                                border = BorderStroke(1.dp, trustColors.drift.copy(alpha = 0.65f))
                            ) {
                                Icon(Icons.Rounded.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp), tint = trustColors.drift)
                                Spacer(Modifier.width(6.dp))
                                Text("File WCAG Remediation Concern")
                            }
                        }
                    }
                }
            }
            }

            item { SovereignBrailleFooter() }
        }
    }
}

@Composable
private fun SentinelToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun ContrastAuditRow(check: ContrastAuditCheck) {
    val trustColors = LocalTrustColors.current
    val gradeColor = when (check.grade) {
        WcagGrade.AAA -> trustColors.verified
        WcagGrade.AA -> MaterialTheme.colorScheme.primary
        WcagGrade.AA_LARGE -> trustColors.drift
        WcagGrade.FAIL -> trustColors.tamper
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, trustColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sentinel_contrast_${check.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(check.background),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = check.foreground
                    )
                }
                Column {
                    Text(
                        text = check.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Contrast ${"%.2f".format(check.ratio)}:1",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TelemetryPill(text = check.grade.label, color = gradeColor)
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConcernSeverity
import com.example.data.model.PlatformTrack
import com.example.data.prefs.ConsolePreferences
import com.example.data.services.ApprovedPolygonCatalog
import com.example.data.services.ApprovedPolygonZone
import com.example.data.services.GeoPoint
import com.example.data.services.GeofenceBoundaryAlertType
import com.example.data.services.GeofenceBreachState
import com.example.data.services.GeofenceLocationSource
import com.example.data.services.GeofenceSentinelBus
import com.example.data.services.LiveGpsReading
import com.example.data.services.PolygonGeofenceCalculator
import com.example.data.services.PolygonGeofenceEvaluation
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GeofenceZoneSection(
    preferences: ConsolePreferences,
    onSaveGeofenceZone: (name: String, lat: Double, lon: Double, radiusMeters: Float, projectedOnRadar: Boolean) -> Unit,
    onSelectPolygonId: (String) -> Unit,
    onToggleAdminRestriction: (Boolean) -> Unit,
    onSealGeofenceAttestation: (summary: String) -> Unit,
    onFileBreachConcern: (title: String, summary: String, severity: ConcernSeverity, track: PlatformTrack, step: String) -> Unit,
    onTriggerPerimeterLockdown: (zoneName: String, distanceMeters: Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trustColors = LocalTrustColors.current
    val snapshot by GeofenceSentinelBus.snapshot.collectAsStateWithLifecycle()
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    var zoneName by remember(preferences.geofenceZoneName) { mutableStateOf(preferences.geofenceZoneName) }
    var latInput by remember(preferences.geofenceLat) { mutableStateOf("%.5f".format(preferences.geofenceLat)) }
    var lonInput by remember(preferences.geofenceLon) { mutableStateOf("%.5f".format(preferences.geofenceLon)) }
    var radiusMeters by remember(preferences.geofenceRadiusMeters) { mutableFloatStateOf(preferences.geofenceRadiusMeters) }
    var projectOnRadar by remember(preferences.geofenceProjectedOnRadar) { mutableStateOf(preferences.geofenceProjectedOnRadar) }

    var hasLocationPermission by remember {
        mutableStateOf(checkForegroundLocationGranted(context))
    }
    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }
    var liveGps by remember { mutableStateOf<LiveGpsReading?>(null) }

    val parsedLat = latInput.toDoubleOrNull()?.coerceIn(-90.0, 90.0) ?: preferences.geofenceLat
    val parsedLon = lonInput.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: preferences.geofenceLon

    val activePolygon = remember(
        preferences.geofencePolygonId,
        zoneName,
        parsedLat,
        parsedLon,
        radiusMeters
    ) {
        ApprovedPolygonCatalog.resolveById(
            polygonId = preferences.geofencePolygonId,
            customName = zoneName.trim().ifBlank { "Custom Anchor Polygon" },
            customLat = parsedLat,
            customLon = parsedLon,
            customRadiusMeters = radiusMeters
        )
    }

    LaunchedEffect(activePolygon.id, activePolygon.vertices) {
        if (snapshot.activePolygon.id != activePolygon.id || activePolygon.isCustom) {
            GeofenceSentinelBus.selectPolygon(
                polygon = activePolygon,
                resetMockToInside = snapshot.activePolygon.id != activePolygon.id
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            permissionDeniedNote = null
            GeofenceSentinelBus.setLocationSource(GeofenceLocationSource.LIVE_GPS)
        } else {
            GeofenceSentinelBus.setLocationSource(GeofenceLocationSource.MOCK_POLYGON)
            permissionDeniedNote = "Foreground location permission was denied. Continuing in Mock Polygon Simulation mode."
        }
    }

    val isLiveGpsMode = snapshot.locationSource == GeofenceLocationSource.LIVE_GPS

    // Real foreground-only Android LocationManager listener (strictly active when Live GPS mode is selected & granted)
    DisposableEffect(hasLocationPermission, isLiveGpsMode, activePolygon) {
        if (!hasLocationPermission || !isLiveGpsMode) {
            return@DisposableEffect onDispose {}
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            permissionDeniedNote = "Location service unavailable on this device."
            return@DisposableEffect onDispose {}
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val reading = LiveGpsReading(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy,
                    provider = location.provider ?: "gps",
                    timestampMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
                )
                liveGps = reading
                val pt = GeoPoint(reading.latitude, reading.longitude)
                val eval = PolygonGeofenceCalculator.evaluate(activePolygon, pt)
                GeofenceSentinelBus.publishPolygonEvaluation(
                    polygon = activePolygon,
                    point = pt,
                    evaluation = eval,
                    source = GeofenceLocationSource.LIVE_GPS,
                    locationLabel = "Live GPS (${reading.provider.uppercase()} ±${reading.accuracyMeters.roundToInt()}m)"
                )
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        @SuppressLint("MissingPermission")
        fun attachForegroundUpdates() {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            )
            val bestLast = providers.mapNotNull { p ->
                runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            }.maxByOrNull { it.time }
            if (bestLast != null) {
                listener.onLocationChanged(bestLast)
            }
            providers.forEach { provider ->
                runCatching {
                    if (lm.isProviderEnabled(provider)) {
                        lm.requestLocationUpdates(provider, 2500L, 2f, listener)
                    }
                }
            }
        }

        attachForegroundUpdates()
        onDispose {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    val evaluation = remember(snapshot.activePolygon, snapshot.currentPoint) {
        PolygonGeofenceCalculator.evaluate(snapshot.activePolygon, snapshot.currentPoint)
    }

    val statusColor = when (snapshot.state) {
        GeofenceBreachState.INSIDE_ZONE -> trustColors.verified
        GeofenceBreachState.PERIMETER_WARNING -> trustColors.drift
        GeofenceBreachState.OUTSIDE_BREACH -> trustColors.tamper
        GeofenceBreachState.AWAITING_FIX -> MaterialTheme.colorScheme.primary
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Live Interactive Polygon Geofence Map & Mock Location Simulator
        SovereignCard(
            highlighted = true,
            accentBorder = statusColor,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("geofence_projection_card")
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
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = "Geofenced polygon map",
                            tint = statusColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "POLYGON GEOFENCE BOUNDARY GUARD",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${snapshot.activePolygon.name} • ${snapshot.activePolygon.vertices.size} vertices",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    TelemetryPill(text = snapshot.state.label, color = statusColor)
                }

                // Location Source Mode Selector (Explicit Mock Simulation Indicator vs Live Foreground GPS)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = snapshot.locationSource == GeofenceLocationSource.MOCK_POLYGON,
                        onClick = { GeofenceSentinelBus.setLocationSource(GeofenceLocationSource.MOCK_POLYGON) },
                        leadingIcon = {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Mock Polygon Sim", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_mode_mock_chip")
                    )
                    FilterChip(
                        selected = snapshot.locationSource == GeofenceLocationSource.LIVE_GPS,
                        onClick = {
                            if (hasLocationPermission) {
                                GeofenceSentinelBus.setLocationSource(GeofenceLocationSource.LIVE_GPS)
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Live Foreground GPS", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_mode_gps_chip")
                    )
                }

                // Approved Polygon Zone Presets
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ApprovedPolygonCatalog.presets.forEach { preset ->
                        FilterChip(
                            selected = preferences.geofencePolygonId == preset.id,
                            onClick = {
                                onSelectPolygonId(preset.id)
                                GeofenceSentinelBus.selectPolygon(preset, resetMockToInside = true)
                            },
                            label = {
                                Text(
                                    text = preset.name.removePrefix("Fairchild "),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("geofence_preset_${preset.id}")
                        )
                    }
                    FilterChip(
                        selected = preferences.geofencePolygonId == ApprovedPolygonCatalog.CUSTOM_POLYGON_ID,
                        onClick = {
                            onSelectPolygonId(ApprovedPolygonCatalog.CUSTOM_POLYGON_ID)
                            val custom = ApprovedPolygonCatalog.buildCustomHexPolygon(
                                name = zoneName,
                                centerLat = parsedLat,
                                centerLon = parsedLon,
                                radiusMeters = radiusMeters
                            )
                            GeofenceSentinelBus.selectPolygon(custom, resetMockToInside = true)
                        },
                        label = { Text("Custom Anchor", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("geofence_preset_custom")
                    )
                }

                // Interactive Polygon Containment Canvas (tap or drag in Mock mode to test boundary alerts)
                PolygonGeofenceMapCanvas(
                    polygon = snapshot.activePolygon,
                    evaluation = evaluation,
                    statusColor = statusColor,
                    isMockMode = snapshot.locationSource == GeofenceLocationSource.MOCK_POLYGON,
                    projectedOnRadar = projectOnRadar,
                    onPlaceMockCoordinate = { pt ->
                        GeofenceSentinelBus.setMockLocation(pt, "Canvas Pin")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.32f)
                        .clip(MaterialTheme.shapes.small)
                        .testTag("geofence_radar_canvas")
                )

                if (snapshot.locationSource == GeofenceLocationSource.MOCK_POLYGON) {
                    Text(
                        text = "MOCK POLYGON SIMULATION: Tap or drag anywhere on the map above—or pick a quick waypoint below—to trigger real-time boundary alerts and test admin restrictions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        snapshot.activePolygon.mockWaypoints.forEach { wp ->
                            val isSelected = snapshot.mockLocationLabel == wp.label
                            OutlinedButton(
                                onClick = { GeofenceSentinelBus.setMockLocation(wp.point, wp.label) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) statusColor else trustColors.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("geofence_waypoint_${wp.id}")
                            ) {
                                Text(
                                    text = wp.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Telemetry Pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TelemetryPill(
                        text = snapshot.locationSource.label,
                        color = if (snapshot.locationSource == GeofenceLocationSource.MOCK_POLYGON) {
                            trustColors.drift
                        } else {
                            trustColors.verified
                        }
                    )
                    TelemetryPill(
                        text = "BUFFER ${snapshot.activePolygon.bufferMeters.roundToInt()}m",
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (evaluation.distanceToBoundaryMeters != null) {
                        val edgeLabel = if (evaluation.isInsidePolygon) {
                            "EDGE MARGIN ${evaluation.distanceToBoundaryMeters.roundToInt()}m"
                        } else {
                            "OUTSIDE BY ${evaluation.distanceToBoundaryMeters.roundToInt()}m"
                        }
                        TelemetryPill(text = edgeLabel, color = statusColor)
                    }
                    if (snapshot.currentPoint != null) {
                        TelemetryPill(
                            text = "${"%.4f".format(snapshot.currentPoint!!.lat)}, ${"%.4f".format(snapshot.currentPoint!!.lon)}",
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (permissionDeniedNote != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = trustColors.tamperContainer,
                        border = BorderStroke(1.dp, trustColors.tamper)
                    ) {
                        Text(
                            text = permissionDeniedNote!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // 2. Administrative Action Restriction Policy Card
        SovereignCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("geofence_admin_policy_card"),
            accentBorder = if (snapshot.isAdminActionRestricted) trustColors.tamper else trustColors.verified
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
                            imageVector = if (snapshot.isAdminActionRestricted) Icons.Rounded.LocationOff else Icons.Rounded.VerifiedUser,
                            contentDescription = "Admin zone enforcement status",
                            tint = if (snapshot.isAdminActionRestricted) trustColors.tamper else trustColors.verified,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "ZONE-GATED ADMIN ENFORCEMENT",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (snapshot.isAdminActionRestricted) trustColors.tamper else trustColors.verified
                        )
                    }
                    TelemetryPill(
                        text = if (snapshot.isAdminActionRestricted) "ADMIN LOCKED" else "ADMIN PERMITTED",
                        color = if (snapshot.isAdminActionRestricted) trustColors.tamper else trustColors.verified
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Restrict Admin Actions Outside Approved Polygons",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Blocks TrustGate seal/unlock, pipeline track promotions, feature flag mutations, kill-switches, manifest imports, and signed WAL exports whenever outside the active polygon. Defensive lockdown & audit verification stay enabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.geofenceAdminRestrictionEnabled,
                        onCheckedChange = { enabled ->
                            onToggleAdminRestriction(enabled)
                            GeofenceSentinelBus.setAdminRestrictionEnabled(enabled)
                        },
                        modifier = Modifier.testTag("geofence_admin_restriction_switch")
                    )
                }

                if (snapshot.lastBlockedActionLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = trustColors.tamperContainer,
                        border = BorderStroke(1.dp, trustColors.tamper)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GppBad,
                                contentDescription = "Blocked admin attempt",
                                tint = trustColors.tamper,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Last blocked outside zone: ${snapshot.lastBlockedActionLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // 3. Real-Time Boundary Crossing & Restriction Alert Log
        SovereignCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("geofence_boundary_alerts_card")
        ) {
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
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = "Boundary alerts",
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "BOUNDARY CROSSING ALERTS (${snapshot.boundaryAlerts.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (snapshot.boundaryAlerts.isNotEmpty()) {
                        TextButton(
                            onClick = { GeofenceSentinelBus.clearBoundaryAlerts() },
                            modifier = Modifier.testTag("geofence_clear_alerts_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (snapshot.boundaryAlerts.isEmpty()) {
                    Text(
                        text = "No boundary transitions recorded yet. Tap 'Boundary Buffer' or 'Outside Breach' above—or drag the mock pin outside the polygon—to observe live boundary alerts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    snapshot.boundaryAlerts.take(6).forEach { alert ->
                        val alertColor = when (alert.alertType) {
                            GeofenceBoundaryAlertType.OUTSIDE_ZONE_BREACH,
                            GeofenceBoundaryAlertType.ADMIN_ACTION_BLOCKED -> trustColors.tamper
                            GeofenceBoundaryAlertType.BOUNDARY_BUFFER_ALERT -> trustColors.drift
                            GeofenceBoundaryAlertType.ENTERED_ZONE -> trustColors.verified
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, alertColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("geofence_alert_item_${alert.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TelemetryPill(text = alert.alertType.label, color = alertColor)
                                    Text(
                                        text = "${timeFormat.format(Date(alert.timestampMs))} • ${alert.source.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = alert.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Custom Anchor Coordinates, Radar Projection & Lockdown Actions Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CUSTOM ANCHOR & PERIMETER ACTIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = zoneName,
                    onValueChange = { zoneName = it },
                    label = { Text("Custom Zone Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("geofence_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latInput,
                        onValueChange = { latInput = it },
                        label = { Text("Anchor Latitude") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_lat_input")
                    )
                    OutlinedTextField(
                        value = lonInput,
                        onValueChange = { lonInput = it },
                        label = { Text("Anchor Longitude") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_lon_input")
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "CUSTOM POLYGON RADIUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${radiusMeters.roundToInt()} meters",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = radiusMeters,
                        onValueChange = { radiusMeters = it },
                        valueRange = 50f..2000f,
                        modifier = Modifier.testTag("geofence_radius_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Project Zone onto iWar Vector Radar",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Renders the active polygon perimeter label on the Island Vector Siege radar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = projectOnRadar,
                        onCheckedChange = {
                            projectOnRadar = it
                            onSaveGeofenceZone(snapshot.activePolygon.name, parsedLat, parsedLon, radiusMeters, it)
                        },
                        modifier = Modifier.testTag("geofence_project_radar_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onSaveGeofenceZone(
                                zoneName.trim().ifBlank { "Custom Anchor Polygon" },
                                parsedLat,
                                parsedLon,
                                radiusMeters,
                                projectOnRadar
                            )
                            onSelectPolygonId(ApprovedPolygonCatalog.CUSTOM_POLYGON_ID)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_save_zone_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Custom Hex", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val fix = liveGps
                            if (fix != null) {
                                latInput = "%.5f".format(fix.latitude)
                                lonInput = "%.5f".format(fix.longitude)
                                onSaveGeofenceZone(
                                    zoneName.trim().ifBlank { "Custom Anchor Polygon" },
                                    fix.latitude,
                                    fix.longitude,
                                    radiusMeters,
                                    projectOnRadar
                                )
                                onSelectPolygonId(ApprovedPolygonCatalog.CUSTOM_POLYGON_ID)
                            } else if (!hasLocationPermission) {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                GeofenceSentinelBus.setLocationSource(GeofenceLocationSource.LIVE_GPS)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("geofence_anchor_here_button")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Anchor to GPS", style = MaterialTheme.typography.labelSmall)
                    }
                }

                HorizontalDivider(color = trustColors.hairline)

                OutlinedButton(
                    onClick = {
                        val edgeDist = evaluation.distanceToBoundaryMeters?.let { "${it.roundToInt()}m" } ?: "N/A"
                        val summary = "Polygon Geofence [${snapshot.activePolygon.name}] (${snapshot.activePolygon.vertices.size} vertices) • " +
                            "Source=${snapshot.locationSource.name} • State=${snapshot.state.name} • EdgeDist=$edgeDist • " +
                            "AdminLock=${snapshot.adminRestrictionEnabled} • Alerts=${snapshot.boundaryAlerts.size}"
                        onSealGeofenceAttestation(summary)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("geofence_seal_ledger_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Seal Polygon Boundary Log to SHA-256 Ledger")
                }

                Button(
                    onClick = {
                        onTriggerPerimeterLockdown(
                            snapshot.activePolygon.name,
                            evaluation.distanceToBoundaryMeters ?: evaluation.distanceToCentroidMeters
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (snapshot.state == GeofenceBreachState.OUTSIDE_BREACH) {
                            trustColors.tamper
                        } else {
                            trustColors.drift
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("geofence_trigger_lockdown_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Execute Geofence TrustGate Lockdown")
                }

                if (snapshot.state == GeofenceBreachState.OUTSIDE_BREACH) {
                    OutlinedButton(
                        onClick = {
                            val dist = evaluation.distanceToBoundaryMeters?.roundToInt() ?: 0
                            onFileBreachConcern(
                                "Polygon Geofence Breach: ${snapshot.activePolygon.name}",
                                "${snapshot.locationSource.label} positioned ${dist}m outside approved ${snapshot.activePolygon.vertices.size}-vertex polygon boundary. Administrative mutations restricted.",
                                ConcernSeverity.HIGH,
                                PlatformTrack.ANDROID,
                                "Return operator device inside ${snapshot.activePolygon.name} approved polygon and verify zone attestation before unlocking TrustGates."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("geofence_file_breach_button"),
                        border = BorderStroke(1.dp, trustColors.tamper.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Rounded.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp), tint = trustColors.tamper)
                        Spacer(Modifier.width(6.dp))
                        Text("File Polygon Breach Concern")
                    }
                }
            }
        }
    }
}

@Composable
private fun PolygonGeofenceMapCanvas(
    polygon: ApprovedPolygonZone,
    evaluation: PolygonGeofenceEvaluation,
    statusColor: Color,
    isMockMode: Boolean,
    projectedOnRadar: Boolean,
    onPlaceMockCoordinate: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(listOf(Color(0xFF0E2336), Color(0xFF060C14)))
            )
            .pointerInput(polygon, evaluation.boundsHalfExtentMeters, isMockMode) {
                if (!isMockMode) return@pointerInput
                detectTapGestures { offset ->
                    val halfSpan = minOf(size.width, size.height) * 0.44f
                    if (halfSpan > 1f) {
                        val nx = ((offset.x - size.width / 2f) / halfSpan).coerceIn(-0.96f, 0.96f)
                        val ny = ((offset.y - size.height / 2f) / halfSpan).coerceIn(-0.96f, 0.96f)
                        val geo = PolygonGeofenceCalculator.canvasNormalizedToGeoPoint(
                            polygon = polygon,
                            normalizedX = nx,
                            normalizedY = ny,
                            boundsHalfExtentMeters = evaluation.boundsHalfExtentMeters
                        )
                        onPlaceMockCoordinate(geo)
                    }
                }
            }
            .pointerInput(polygon, evaluation.boundsHalfExtentMeters, isMockMode) {
                if (!isMockMode) return@pointerInput
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = change.position
                    val halfSpan = minOf(size.width, size.height) * 0.44f
                    if (halfSpan > 1f) {
                        val nx = ((pos.x - size.width / 2f) / halfSpan).coerceIn(-0.96f, 0.96f)
                        val ny = ((pos.y - size.height / 2f) / halfSpan).coerceIn(-0.96f, 0.96f)
                        val geo = PolygonGeofenceCalculator.canvasNormalizedToGeoPoint(
                            polygon = polygon,
                            normalizedX = nx,
                            normalizedY = ny,
                            boundsHalfExtentMeters = evaluation.boundsHalfExtentMeters
                        )
                        onPlaceMockCoordinate(geo)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val cx = w / 2f
            val cy = h / 2f
            val halfSpan = minOf(w, h) * 0.44f

            // Subtle tactical range rings & crosshairs
            drawCircle(
                color = Color(0xFF8EA2B8).copy(alpha = 0.14f),
                radius = halfSpan * 0.96f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f))
            )
            drawLine(
                color = Color(0xFF8EA2B8).copy(alpha = 0.16f),
                start = Offset(cx, 10f),
                end = Offset(cx, h - 10f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = Color(0xFF8EA2B8).copy(alpha = 0.16f),
                start = Offset(10f, cy),
                end = Offset(w - 10f, cy),
                strokeWidth = 1.dp.toPx()
            )

            // Draw approved multi-vertex polygon
            val verts = evaluation.normalizedPolygonVertices
            if (verts.size >= 3) {
                val polyPath = Path().apply {
                    verts.forEachIndexed { idx, (vx, vy) ->
                        val px = cx + vx * halfSpan
                        val py = cy + vy * halfSpan
                        if (idx == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                // Fill interior
                drawPath(
                    path = polyPath,
                    color = statusColor.copy(alpha = 0.16f)
                )

                // Inner dashed buffer contour (scaled slightly inward toward centroid)
                val bufferFactor = (1.0 - (polygon.bufferMeters / evaluation.boundsHalfExtentMeters).coerceIn(0.08, 0.28)).toFloat()
                val innerPath = Path().apply {
                    verts.forEachIndexed { idx, (vx, vy) ->
                        val px = cx + vx * halfSpan * bufferFactor
                        val py = cy + vy * halfSpan * bufferFactor
                        if (idx == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(
                    path = innerPath,
                    color = Color(0xFFF29F3D).copy(alpha = 0.42f),
                    style = Stroke(
                        width = 1.1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f),
                        join = StrokeJoin.Round
                    )
                )

                // Crisp polygon boundary perimeter
                drawPath(
                    path = polyPath,
                    color = statusColor,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        join = StrokeJoin.Round,
                        cap = StrokeCap.Round
                    )
                )

                // Sovereign gold vertex pins
                verts.forEach { (vx, vy) ->
                    val px = cx + vx * halfSpan
                    val py = cy + vy * halfSpan
                    drawCircle(
                        color = Color(0xFF060C14),
                        radius = 5.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = Color(0xFFE5B84B),
                        radius = 3.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }

            // Centroid anchor marker
            drawCircle(
                color = Color(0xFFE5B84B).copy(alpha = 0.65f),
                radius = 3.dp.toPx(),
                center = Offset(cx, cy)
            )

            // Operator position & nearest-edge vector
            if (evaluation.distanceToBoundaryMeters != null) {
                val px = cx + evaluation.normalizedPointX * halfSpan
                val py = cy + evaluation.normalizedPointY * halfSpan
                val nx = cx + evaluation.nearestEdgeNormalizedX * halfSpan
                val ny = cy + evaluation.nearestEdgeNormalizedY * halfSpan

                drawLine(
                    color = statusColor.copy(alpha = 0.85f),
                    start = Offset(px, py),
                    end = Offset(nx, ny),
                    strokeWidth = 1.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = statusColor,
                    radius = 3.dp.toPx(),
                    center = Offset(nx, ny)
                )
                drawCircle(
                    color = statusColor.copy(alpha = 0.28f),
                    radius = 13.dp.toPx(),
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color.White,
                    radius = 5.dp.toPx(),
                    center = Offset(px, py)
                )
                drawCircle(
                    color = statusColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }

        // Top-left tactical simulation / sensor badge
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFF060C14).copy(alpha = 0.78f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = if (isMockMode) "MOCK POLYGON SIM • TAP/DRAG PIN" else "LIVE FOREGROUND GPS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isMockMode) Color(0xFFF29F3D) else Color(0xFF2EC486),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }

        // Top-right north + extent label
        Text(
            text = "N • ±${evaluation.boundsHalfExtentMeters.roundToInt()}m",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp),
            color = Color(0xFFA5F3FC).copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        )

        // Bottom-left radar projection indicator
        Text(
            text = if (projectedOnRadar) "RADAR OVERLAY ON" else "RADAR OVERLAY OFF",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp),
            color = Color(0xFFE5B84B).copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        )
    }
}

private fun checkForegroundLocationGranted(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

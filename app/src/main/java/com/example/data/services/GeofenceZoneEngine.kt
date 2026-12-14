package com.example.data.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class GeofenceBreachState(val label: String) {
    AWAITING_FIX("AWAITING GPS FIX"),
    INSIDE_ZONE("INSIDE APPROVED ZONE"),
    PERIMETER_WARNING("BOUNDARY BUFFER ALERT"),
    OUTSIDE_BREACH("OUTSIDE ZONE BREACH")
}

enum class GeofenceLocationSource(val label: String) {
    MOCK_POLYGON("MOCK POLYGON SIM"),
    LIVE_GPS("LIVE FOREGROUND GPS")
}

enum class GeofenceBoundaryAlertType(val label: String) {
    ENTERED_ZONE("ENTERED ZONE"),
    BOUNDARY_BUFFER_ALERT("BUFFER ALERT"),
    OUTSIDE_ZONE_BREACH("BOUNDARY BREACH"),
    ADMIN_ACTION_BLOCKED("ADMIN BLOCKED")
}

data class GeoPoint(
    val lat: Double,
    val lon: Double
)

data class MockLocationWaypoint(
    val id: String,
    val label: String,
    val point: GeoPoint,
    val description: String
)

data class ApprovedPolygonZone(
    val id: String,
    val name: String,
    val description: String,
    val vertices: List<GeoPoint>,
    val bufferMeters: Double = 35.0,
    val mockWaypoints: List<MockLocationWaypoint> = emptyList(),
    val isCustom: Boolean = false
) {
    fun centroid(): GeoPoint {
        if (vertices.isEmpty()) return GeoPoint(37.4220, -122.0841)
        val avgLat = vertices.sumOf { it.lat } / vertices.size
        val avgLon = vertices.sumOf { it.lon } / vertices.size
        return GeoPoint(avgLat, avgLon)
    }

    fun boundingRadiusMeters(): Double {
        val c = centroid()
        return vertices.maxOfOrNull { v ->
            GeofenceZoneCalculator.haversineMeters(c.lat, c.lon, v.lat, v.lon)
        }?.coerceAtLeast(30.0) ?: 250.0
    }
}

data class GeofenceBoundaryAlert(
    val id: String = UUID.randomUUID().toString().take(8),
    val timestampMs: Long = System.currentTimeMillis(),
    val zoneName: String,
    val alertType: GeofenceBoundaryAlertType,
    val distanceToBoundaryMeters: Double?,
    val source: GeofenceLocationSource,
    val message: String
)

data class GeofenceZoneConfig(
    val name: String,
    val centerLat: Double,
    val centerLon: Double,
    val radiusMeters: Float,
    val projectedOnRadar: Boolean
)

data class LiveGpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val provider: String,
    val timestampMs: Long
)

data class GeofenceEvaluation(
    val state: GeofenceBreachState,
    val distanceMeters: Double?,
    val bearingDegrees: Double?,
    val normalizedOffsetX: Float, // -1.3..1.3 relative to zone radius
    val normalizedOffsetY: Float
)

data class PolygonGeofenceEvaluation(
    val state: GeofenceBreachState,
    val isInsidePolygon: Boolean,
    val distanceToBoundaryMeters: Double?,
    val distanceToCentroidMeters: Double?,
    val bearingFromCentroidDegrees: Double?,
    val normalizedPolygonVertices: List<Pair<Float, Float>>,
    val normalizedPointX: Float,
    val normalizedPointY: Float,
    val nearestEdgeNormalizedX: Float,
    val nearestEdgeNormalizedY: Float,
    val boundsHalfExtentMeters: Double
)

/**
 * Pure WGS-84 Haversine distance & initial bearing calculator for foreground geofence evaluation.
 */
object GeofenceZoneCalculator {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun evaluate(zone: GeofenceZoneConfig, reading: LiveGpsReading?): GeofenceEvaluation {
        if (reading == null) {
            return GeofenceEvaluation(
                state = GeofenceBreachState.AWAITING_FIX,
                distanceMeters = null,
                bearingDegrees = null,
                normalizedOffsetX = 0f,
                normalizedOffsetY = 0f
            )
        }
        val dist = haversineMeters(
            zone.centerLat,
            zone.centerLon,
            reading.latitude,
            reading.longitude
        )
        val bearing = initialBearingDegrees(
            zone.centerLat,
            zone.centerLon,
            reading.latitude,
            reading.longitude
        )
        val radius = zone.radiusMeters.toDouble().coerceAtLeast(10.0)
        val state = when {
            dist > radius -> GeofenceBreachState.OUTSIDE_BREACH
            dist >= radius * 0.85 -> GeofenceBreachState.PERIMETER_WARNING
            else -> GeofenceBreachState.INSIDE_ZONE
        }
        val clampedRatio = (dist / radius).coerceAtMost(1.35).toFloat()
        val rad = bearing * PI / 180.0
        val nx = (sin(rad) * clampedRatio).toFloat()
        val ny = (-cos(rad) * clampedRatio).toFloat()

        return GeofenceEvaluation(
            state = state,
            distanceMeters = dist,
            bearingDegrees = bearing,
            normalizedOffsetX = nx,
            normalizedOffsetY = ny
        )
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun initialBearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }
}

/**
 * Pure Kotlin multi-vertex polygon geofence engine supporting exact ray-casting
 * point-in-polygon containment, nearest-edge boundary distance in meters,
 * perimeter buffer alerts, and bidirectional local tangent-plane projection
 * for interactive mock location placement.
 */
object PolygonGeofenceCalculator {
    private const val METERS_PER_DEG_LAT = 111_320.0

    fun toLocalMeters(origin: GeoPoint, point: GeoPoint): Pair<Double, Double> {
        val metersPerDegLon = METERS_PER_DEG_LAT * cos(Math.toRadians(origin.lat)).coerceAtLeast(0.01)
        val east = (point.lon - origin.lon) * metersPerDegLon
        val north = (point.lat - origin.lat) * METERS_PER_DEG_LAT
        return east to north
    }

    fun fromLocalMeters(origin: GeoPoint, eastMeters: Double, northMeters: Double): GeoPoint {
        val metersPerDegLon = METERS_PER_DEG_LAT * cos(Math.toRadians(origin.lat)).coerceAtLeast(0.01)
        val lat = (origin.lat + northMeters / METERS_PER_DEG_LAT).coerceIn(-89.9, 89.9)
        val lon = (origin.lon + eastMeters / metersPerDegLon).coerceIn(-179.9, 179.9)
        return GeoPoint(lat, lon)
    }

    /**
     * Ray-casting even-odd rule in local meter coordinates around polygon centroid.
     * Points lying within 0.25m of any edge are treated as inside/on-boundary.
     */
    fun isPointInPolygon(point: GeoPoint, vertices: List<GeoPoint>): Boolean {
        if (vertices.size < 3) return false
        val origin = GeoPoint(
            lat = vertices.sumOf { it.lat } / vertices.size,
            lon = vertices.sumOf { it.lon } / vertices.size
        )
        val localVerts = vertices.map { toLocalMeters(origin, it) }
        val (px, py) = toLocalMeters(origin, point)

        // Check direct edge proximity first
        for (i in localVerts.indices) {
            val (ax, ay) = localVerts[i]
            val (bx, by) = localVerts[(i + 1) % localVerts.size]
            if (distancePointToSegment(px, py, ax, ay, bx, by).first <= 0.25) {
                return true
            }
        }

        var inside = false
        var j = localVerts.lastIndex
        for (i in localVerts.indices) {
            val (xi, yi) = localVerts[i]
            val (xj, yj) = localVerts[j]
            val intersects = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi).takeIf { abs(it) > 1e-9 } ?: 1e-9) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Returns (distanceMeters, nearestPointOnBoundary) from point to the closest polygon edge.
     */
    fun nearestBoundaryProjection(point: GeoPoint, vertices: List<GeoPoint>): Pair<Double, GeoPoint> {
        if (vertices.isEmpty()) return 0.0 to point
        if (vertices.size == 1) {
            val d = GeofenceZoneCalculator.haversineMeters(point.lat, point.lon, vertices[0].lat, vertices[0].lon)
            return d to vertices[0]
        }
        val origin = GeoPoint(
            lat = vertices.sumOf { it.lat } / vertices.size,
            lon = vertices.sumOf { it.lon } / vertices.size
        )
        val localVerts = vertices.map { toLocalMeters(origin, it) }
        val (px, py) = toLocalMeters(origin, point)

        var bestDist = Double.POSITIVE_INFINITY
        var bestEast = localVerts[0].first
        var bestNorth = localVerts[0].second

        for (i in localVerts.indices) {
            val (ax, ay) = localVerts[i]
            val (bx, by) = localVerts[(i + 1) % localVerts.size]
            val (dist, proj) = distancePointToSegment(px, py, ax, ay, bx, by)
            if (dist < bestDist) {
                bestDist = dist
                bestEast = proj.first
                bestNorth = proj.second
            }
        }
        return bestDist to fromLocalMeters(origin, bestEast, bestNorth)
    }

    fun evaluate(polygon: ApprovedPolygonZone, point: GeoPoint?): PolygonGeofenceEvaluation {
        val origin = polygon.centroid()
        val localVerts = polygon.vertices.map { toLocalMeters(origin, it) }
        val maxVertExtent = localVerts.maxOfOrNull { (e, n) -> max(abs(e), abs(n)) }?.coerceAtLeast(50.0) ?: 200.0
        val halfExtent = maxVertExtent * 1.45

        val normalizedVerts = localVerts.map { (e, n) ->
            (e / halfExtent).toFloat() to (-n / halfExtent).toFloat()
        }

        if (point == null || polygon.vertices.size < 3) {
            return PolygonGeofenceEvaluation(
                state = GeofenceBreachState.AWAITING_FIX,
                isInsidePolygon = false,
                distanceToBoundaryMeters = null,
                distanceToCentroidMeters = null,
                bearingFromCentroidDegrees = null,
                normalizedPolygonVertices = normalizedVerts,
                normalizedPointX = 0f,
                normalizedPointY = 0f,
                nearestEdgeNormalizedX = 0f,
                nearestEdgeNormalizedY = 0f,
                boundsHalfExtentMeters = halfExtent
            )
        }

        val inside = isPointInPolygon(point, polygon.vertices)
        val (distToBoundary, nearestBoundaryPt) = nearestBoundaryProjection(point, polygon.vertices)
        val distToCentroid = GeofenceZoneCalculator.haversineMeters(origin.lat, origin.lon, point.lat, point.lon)
        val bearingFromCentroid = GeofenceZoneCalculator.initialBearingDegrees(origin.lat, origin.lon, point.lat, point.lon)

        val state = when {
            !inside -> GeofenceBreachState.OUTSIDE_BREACH
            distToBoundary <= polygon.bufferMeters -> GeofenceBreachState.PERIMETER_WARNING
            else -> GeofenceBreachState.INSIDE_ZONE
        }

        val (pe, pn) = toLocalMeters(origin, point)
        val (ne, nn) = toLocalMeters(origin, nearestBoundaryPt)

        return PolygonGeofenceEvaluation(
            state = state,
            isInsidePolygon = inside,
            distanceToBoundaryMeters = distToBoundary,
            distanceToCentroidMeters = distToCentroid,
            bearingFromCentroidDegrees = bearingFromCentroid,
            normalizedPolygonVertices = normalizedVerts,
            normalizedPointX = (pe / halfExtent).toFloat().coerceIn(-0.96f, 0.96f),
            normalizedPointY = (-pn / halfExtent).toFloat().coerceIn(-0.96f, 0.96f),
            nearestEdgeNormalizedX = (ne / halfExtent).toFloat().coerceIn(-0.96f, 0.96f),
            nearestEdgeNormalizedY = (-nn / halfExtent).toFloat().coerceIn(-0.96f, 0.96f),
            boundsHalfExtentMeters = halfExtent
        )
    }

    /**
     * Converts a normalized canvas tap position (-1..1, -1..1 where +Y is South) back to WGS-84 coordinates.
     */
    fun canvasNormalizedToGeoPoint(
        polygon: ApprovedPolygonZone,
        normalizedX: Float,
        normalizedY: Float,
        boundsHalfExtentMeters: Double
    ): GeoPoint {
        val origin = polygon.centroid()
        val east = normalizedX.toDouble().coerceIn(-0.96, 0.96) * boundsHalfExtentMeters
        val north = -normalizedY.toDouble().coerceIn(-0.96, 0.96) * boundsHalfExtentMeters
        return fromLocalMeters(origin, east, north)
    }

    private fun distancePointToSegment(
        px: Double,
        py: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double
    ): Pair<Double, Pair<Double, Double>> {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-9) {
            return hypot(px - ax, py - ay) to (ax to ay)
        }
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return hypot(px - projX, py - projY) to (projX to projY)
    }
}

/**
 * Curated mock location polygon zones for administrative access control testing and live GPS evaluation.
 */
object ApprovedPolygonCatalog {
    const val DEFAULT_POLYGON_ID = "fairchild_hq_pentagon"
    const val SILICON_HEX_ID = "silicon_corridor_hex"
    const val SOVEREIGN_ENCLAVE_ID = "sovereign_edge_enclave"
    const val CUSTOM_POLYGON_ID = "custom_anchor_hex"

    val fairchildHqPentagon: ApprovedPolygonZone = run {
        val origin = GeoPoint(37.4220, -122.0841)
        val vertices = listOf(
            PolygonGeofenceCalculator.fromLocalMeters(origin, -180.0, 145.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 165.0, 185.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 230.0, -35.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 75.0, -195.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, -210.0, -110.0)
        )
        ApprovedPolygonZone(
            id = DEFAULT_POLYGON_ID,
            name = "Fairchild HQ Pentagon",
            description = "5-vertex primary sovereign command perimeter with 40m inner buffer.",
            vertices = vertices,
            bufferMeters = 40.0,
            mockWaypoints = listOf(
                MockLocationWaypoint(
                    id = "hq_inside",
                    label = "Inside Core",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 15.0, 10.0),
                    description = "Verified center of Fairchild HQ Pentagon"
                ),
                MockLocationWaypoint(
                    id = "hq_buffer",
                    label = "Boundary Buffer",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 165.0, 140.0),
                    description = "Inside perimeter within 40m boundary warning threshold"
                ),
                MockLocationWaypoint(
                    id = "hq_outside",
                    label = "Outside Breach",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 280.0, 140.0),
                    description = "Outside approved polygon — restricts administrative actions"
                )
            )
        )
    }

    val siliconCorridorHex: ApprovedPolygonZone = run {
        val origin = GeoPoint(37.3861, -122.0839)
        val vertices = listOf(
            PolygonGeofenceCalculator.fromLocalMeters(origin, -160.0, 210.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 150.0, 230.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 290.0, 35.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 175.0, -210.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, -140.0, -225.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, -270.0, -20.0)
        )
        ApprovedPolygonZone(
            id = SILICON_HEX_ID,
            name = "Silicon Corridor Hex Vault",
            description = "6-vertex R&D hardware lab polygon governing patch promotions.",
            vertices = vertices,
            bufferMeters = 45.0,
            mockWaypoints = listOf(
                MockLocationWaypoint(
                    id = "hex_inside",
                    label = "Inside Vault",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, -10.0, 25.0),
                    description = "Inside Silicon Corridor Hex Vault"
                ),
                MockLocationWaypoint(
                    id = "hex_buffer",
                    label = "East Buffer",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 245.0, 30.0),
                    description = "Near eastern vertex boundary (<45m buffer)"
                ),
                MockLocationWaypoint(
                    id = "hex_outside",
                    label = "Outside Corridor",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, -310.0, 170.0),
                    description = "External street sector outside hex boundary"
                )
            )
        )
    }

    val sovereignEdgeEnclave: ApprovedPolygonZone = run {
        val origin = GeoPoint(37.7749, -122.4194)
        // Concave L-notched enclave polygon to demonstrate non-convex ray-casting fidelity
        val vertices = listOf(
            PolygonGeofenceCalculator.fromLocalMeters(origin, -210.0, 200.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 200.0, 200.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 200.0, 20.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 30.0, 20.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, 30.0, -200.0),
            PolygonGeofenceCalculator.fromLocalMeters(origin, -210.0, -200.0)
        )
        ApprovedPolygonZone(
            id = SOVEREIGN_ENCLAVE_ID,
            name = "Sovereign Edge Enclave",
            description = "6-vertex concave enclave with restricted SE courtyard cutout.",
            vertices = vertices,
            bufferMeters = 35.0,
            mockWaypoints = listOf(
                MockLocationWaypoint(
                    id = "enclave_inside",
                    label = "West Wing",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, -105.0, 70.0),
                    description = "Inside approved West Wing interior"
                ),
                MockLocationWaypoint(
                    id = "enclave_buffer",
                    label = "Notch Buffer",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 12.0, -70.0),
                    description = "Approaching concave courtyard cutout"
                ),
                MockLocationWaypoint(
                    id = "enclave_cutout_outside",
                    label = "Cutout Breach",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, 125.0, -105.0),
                    description = "Inside restricted SE cutout outside concave polygon"
                )
            )
        )
    }

    val presets: List<ApprovedPolygonZone> = listOf(
        fairchildHqPentagon,
        siliconCorridorHex,
        sovereignEdgeEnclave
    )

    val defaultPolygon: ApprovedPolygonZone = fairchildHqPentagon

    fun buildCustomHexPolygon(
        name: String,
        centerLat: Double,
        centerLon: Double,
        radiusMeters: Float
    ): ApprovedPolygonZone {
        val origin = GeoPoint(centerLat, centerLon)
        val r = radiusMeters.toDouble().coerceIn(50.0, 2000.0)
        val vertices = (0 until 6).map { i ->
            val angle = (i * 60.0 + 15.0) * PI / 180.0
            PolygonGeofenceCalculator.fromLocalMeters(
                origin = origin,
                eastMeters = cos(angle) * r,
                northMeters = sin(angle) * r
            )
        }
        val buffer = (r * 0.16).coerceIn(15.0, 120.0)
        return ApprovedPolygonZone(
            id = CUSTOM_POLYGON_ID,
            name = name.ifBlank { "Custom Anchor Polygon" },
            description = "6-vertex custom polygon centered at ${"%.4f".format(centerLat)}, ${"%.4f".format(centerLon)}.",
            vertices = vertices,
            bufferMeters = buffer,
            mockWaypoints = listOf(
                MockLocationWaypoint(
                    id = "custom_inside",
                    label = "Inside Anchor",
                    point = origin,
                    description = "Center of custom anchor polygon"
                ),
                MockLocationWaypoint(
                    id = "custom_buffer",
                    label = "Edge Buffer",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, r * 0.78, 0.0),
                    description = "Within inner buffer of custom polygon"
                ),
                MockLocationWaypoint(
                    id = "custom_outside",
                    label = "Outside Breach",
                    point = PolygonGeofenceCalculator.fromLocalMeters(origin, r * 1.25, r * 0.35),
                    description = "Outside custom polygon boundary"
                )
            ),
            isCustom = true
        )
    }

    fun resolveById(
        polygonId: String,
        customName: String = "Fairchild Protiot Perimeter",
        customLat: Double = 37.4220,
        customLon: Double = -122.0841,
        customRadiusMeters: Float = 250f
    ): ApprovedPolygonZone {
        if (polygonId == CUSTOM_POLYGON_ID) {
            return buildCustomHexPolygon(customName, customLat, customLon, customRadiusMeters)
        }
        return presets.firstOrNull { it.id == polygonId } ?: defaultPolygon
    }
}

data class GeofenceRuntimeSnapshot(
    val zoneName: String = ApprovedPolygonCatalog.defaultPolygon.name,
    val radiusMeters: Float = ApprovedPolygonCatalog.defaultPolygon.boundingRadiusMeters().toFloat(),
    val activePolygon: ApprovedPolygonZone = ApprovedPolygonCatalog.defaultPolygon,
    val locationSource: GeofenceLocationSource = GeofenceLocationSource.MOCK_POLYGON,
    val currentPoint: GeoPoint? = ApprovedPolygonCatalog.defaultPolygon.mockWaypoints.first().point,
    val mockLocationLabel: String = ApprovedPolygonCatalog.defaultPolygon.mockWaypoints.first().label,
    val state: GeofenceBreachState = GeofenceBreachState.INSIDE_ZONE,
    val isInsidePolygon: Boolean = true,
    val distanceMeters: Double? = 18.0,
    val distanceToBoundaryMeters: Double? = 145.0,
    val bearingDegrees: Double? = 56.0,
    val adminRestrictionEnabled: Boolean = true,
    val boundaryAlerts: List<GeofenceBoundaryAlert> = emptyList(),
    val lastBlockedActionLabel: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val lockdownExecutedAtMs: Long = 0L
) {
    val requiresLockdownAttention: Boolean
        get() = state == GeofenceBreachState.OUTSIDE_BREACH || state == GeofenceBreachState.PERIMETER_WARNING

    val isAdminActionRestricted: Boolean
        get() = adminRestrictionEnabled && state == GeofenceBreachState.OUTSIDE_BREACH
}

object GeofenceSentinelBus {
    private const val MAX_ALERT_HISTORY = 16

    private val _snapshot = MutableStateFlow(createInitialSnapshot())
    val snapshot: StateFlow<GeofenceRuntimeSnapshot> = _snapshot

    private fun createInitialSnapshot(): GeofenceRuntimeSnapshot {
        val polygon = ApprovedPolygonCatalog.defaultPolygon
        val initialWaypoint = polygon.mockWaypoints.first()
        val eval = PolygonGeofenceCalculator.evaluate(polygon, initialWaypoint.point)
        return GeofenceRuntimeSnapshot(
            zoneName = polygon.name,
            radiusMeters = polygon.boundingRadiusMeters().toFloat(),
            activePolygon = polygon,
            locationSource = GeofenceLocationSource.MOCK_POLYGON,
            currentPoint = initialWaypoint.point,
            mockLocationLabel = initialWaypoint.label,
            state = eval.state,
            isInsidePolygon = eval.isInsidePolygon,
            distanceMeters = eval.distanceToCentroidMeters,
            distanceToBoundaryMeters = eval.distanceToBoundaryMeters,
            bearingDegrees = eval.bearingFromCentroidDegrees,
            adminRestrictionEnabled = true,
            boundaryAlerts = emptyList(),
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun selectPolygon(polygon: ApprovedPolygonZone, resetMockToInside: Boolean = true) {
        val current = _snapshot.value
        val nextPoint = if (current.locationSource == GeofenceLocationSource.MOCK_POLYGON && resetMockToInside) {
            polygon.mockWaypoints.firstOrNull()?.point ?: polygon.centroid()
        } else {
            current.currentPoint
        }
        val nextLabel = if (current.locationSource == GeofenceLocationSource.MOCK_POLYGON && resetMockToInside) {
            polygon.mockWaypoints.firstOrNull()?.label ?: "Zone Core"
        } else {
            current.mockLocationLabel
        }
        val eval = PolygonGeofenceCalculator.evaluate(polygon, nextPoint)
        publishPolygonEvaluation(
            polygon = polygon,
            point = nextPoint,
            evaluation = eval,
            source = current.locationSource,
            locationLabel = nextLabel
        )
    }

    fun setLocationSource(source: GeofenceLocationSource) {
        val current = _snapshot.value
        if (current.locationSource == source) return
        if (source == GeofenceLocationSource.MOCK_POLYGON) {
            val pt = current.currentPoint ?: current.activePolygon.mockWaypoints.firstOrNull()?.point ?: current.activePolygon.centroid()
            val lbl = current.activePolygon.mockWaypoints.firstOrNull { it.point == pt }?.label ?: "Mock Position"
            val eval = PolygonGeofenceCalculator.evaluate(current.activePolygon, pt)
            publishPolygonEvaluation(current.activePolygon, pt, eval, source, lbl)
        } else {
            _snapshot.value = current.copy(
                locationSource = source,
                state = GeofenceBreachState.AWAITING_FIX,
                currentPoint = null,
                mockLocationLabel = "Awaiting Foreground GPS Fix",
                distanceMeters = null,
                distanceToBoundaryMeters = null,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun setMockLocation(point: GeoPoint, label: String = "Custom Mock Pin") {
        val current = _snapshot.value
        val eval = PolygonGeofenceCalculator.evaluate(current.activePolygon, point)
        publishPolygonEvaluation(
            polygon = current.activePolygon,
            point = point,
            evaluation = eval,
            source = GeofenceLocationSource.MOCK_POLYGON,
            locationLabel = label
        )
    }

    fun setAdminRestrictionEnabled(enabled: Boolean) {
        _snapshot.value = _snapshot.value.copy(
            adminRestrictionEnabled = enabled,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun publishPolygonEvaluation(
        polygon: ApprovedPolygonZone,
        point: GeoPoint?,
        evaluation: PolygonGeofenceEvaluation,
        source: GeofenceLocationSource,
        locationLabel: String
    ) {
        val prev = _snapshot.value
        val alerts = prev.boundaryAlerts.toMutableList()
        val zoneChanged = prev.activePolygon.id != polygon.id
        val stateChanged = prev.state != evaluation.state

        if (stateChanged && evaluation.state != GeofenceBreachState.AWAITING_FIX) {
            val distText = evaluation.distanceToBoundaryMeters?.let { "%.0fm".format(it) } ?: "--"
            val alert = when (evaluation.state) {
                GeofenceBreachState.OUTSIDE_BREACH -> GeofenceBoundaryAlert(
                    zoneName = polygon.name,
                    alertType = GeofenceBoundaryAlertType.OUTSIDE_ZONE_BREACH,
                    distanceToBoundaryMeters = evaluation.distanceToBoundaryMeters,
                    source = source,
                    message = "Crossed outside ${polygon.name} ($distText past perimeter). Admin actions restricted."
                )
                GeofenceBreachState.PERIMETER_WARNING -> GeofenceBoundaryAlert(
                    zoneName = polygon.name,
                    alertType = GeofenceBoundaryAlertType.BOUNDARY_BUFFER_ALERT,
                    distanceToBoundaryMeters = evaluation.distanceToBoundaryMeters,
                    source = source,
                    message = "Approaching ${polygon.name} boundary ($distText from edge; buffer ${polygon.bufferMeters.toInt()}m)."
                )
                GeofenceBreachState.INSIDE_ZONE -> if (prev.state == GeofenceBreachState.OUTSIDE_BREACH || prev.state == GeofenceBreachState.PERIMETER_WARNING || zoneChanged) {
                    GeofenceBoundaryAlert(
                        zoneName = polygon.name,
                        alertType = GeofenceBoundaryAlertType.ENTERED_ZONE,
                        distanceToBoundaryMeters = evaluation.distanceToBoundaryMeters,
                        source = source,
                        message = "Entered approved zone ${polygon.name} ($distText inside perimeter). Admin access restored."
                    )
                } else null
                GeofenceBreachState.AWAITING_FIX -> null
            }
            if (alert != null) {
                alerts.add(0, alert)
                if (alerts.size > MAX_ALERT_HISTORY) {
                    alerts.subList(MAX_ALERT_HISTORY, alerts.size).clear()
                }
            }
        }

        _snapshot.value = prev.copy(
            zoneName = polygon.name,
            radiusMeters = polygon.boundingRadiusMeters().toFloat(),
            activePolygon = polygon,
            locationSource = source,
            currentPoint = point,
            mockLocationLabel = locationLabel,
            state = evaluation.state,
            isInsidePolygon = evaluation.isInsidePolygon,
            distanceMeters = evaluation.distanceToCentroidMeters,
            distanceToBoundaryMeters = evaluation.distanceToBoundaryMeters,
            bearingDegrees = evaluation.bearingFromCentroidDegrees,
            boundaryAlerts = alerts,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun recordBlockedAdminAttempt(actionLabel: String) {
        val current = _snapshot.value
        val distText = current.distanceToBoundaryMeters?.let { "%.0fm".format(it) } ?: "outside"
        val alert = GeofenceBoundaryAlert(
            zoneName = current.zoneName,
            alertType = GeofenceBoundaryAlertType.ADMIN_ACTION_BLOCKED,
            distanceToBoundaryMeters = current.distanceToBoundaryMeters,
            source = current.locationSource,
            message = "Blocked admin action '$actionLabel' ($distText outside ${current.zoneName})."
        )
        val updatedAlerts = (listOf(alert) + current.boundaryAlerts).take(MAX_ALERT_HISTORY)
        _snapshot.value = current.copy(
            boundaryAlerts = updatedAlerts,
            lastBlockedActionLabel = actionLabel,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun clearBoundaryAlerts() {
        _snapshot.value = _snapshot.value.copy(
            boundaryAlerts = emptyList(),
            lastBlockedActionLabel = null,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun publishEvaluation(zone: GeofenceZoneConfig, evaluation: GeofenceEvaluation) {
        _snapshot.value = _snapshot.value.copy(
            zoneName = zone.name,
            radiusMeters = zone.radiusMeters,
            state = evaluation.state,
            distanceMeters = evaluation.distanceMeters,
            bearingDegrees = evaluation.bearingDegrees,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun markLockdownExecuted() {
        _snapshot.value = _snapshot.value.copy(
            lockdownExecutedAtMs = System.currentTimeMillis()
        )
    }

    fun resetForTest() {
        _snapshot.value = createInitialSnapshot()
    }
}

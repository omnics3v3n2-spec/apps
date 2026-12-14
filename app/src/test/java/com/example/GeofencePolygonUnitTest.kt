package com.example

import com.example.data.services.ApprovedPolygonCatalog
import com.example.data.services.GeofenceBoundaryAlertType
import com.example.data.services.GeofenceBreachState
import com.example.data.services.GeofenceSentinelBus
import com.example.data.services.PolygonGeofenceCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeofencePolygonUnitTest {

    @Before
    fun resetBus() {
        GeofenceSentinelBus.resetForTest()
    }

    @Test
    fun pentagonPresetClassifiesInsideBufferAndOutsideAccurately() {
        val pentagon = ApprovedPolygonCatalog.fairchildHqPentagon
        val insideWp = pentagon.mockWaypoints[0]
        val bufferWp = pentagon.mockWaypoints[1]
        val outsideWp = pentagon.mockWaypoints[2]

        val insideEval = PolygonGeofenceCalculator.evaluate(pentagon, insideWp.point)
        assertTrue(insideEval.isInsidePolygon)
        assertEquals(GeofenceBreachState.INSIDE_ZONE, insideEval.state)
        assertTrue((insideEval.distanceToBoundaryMeters ?: 0.0) > pentagon.bufferMeters)

        val bufferEval = PolygonGeofenceCalculator.evaluate(pentagon, bufferWp.point)
        assertTrue(bufferEval.isInsidePolygon)
        assertEquals(GeofenceBreachState.PERIMETER_WARNING, bufferEval.state)
        assertTrue((bufferEval.distanceToBoundaryMeters ?: 999.0) <= pentagon.bufferMeters)

        val outsideEval = PolygonGeofenceCalculator.evaluate(pentagon, outsideWp.point)
        assertFalse(outsideEval.isInsidePolygon)
        assertEquals(GeofenceBreachState.OUTSIDE_BREACH, outsideEval.state)
        assertTrue((outsideEval.distanceToBoundaryMeters ?: 0.0) > 10.0)
    }

    @Test
    fun concaveEnclaveCutoutIsDetectedAsOutsideBreach() {
        val enclave = ApprovedPolygonCatalog.sovereignEdgeEnclave
        val westWing = enclave.mockWaypoints[0]
        val cutoutOutside = enclave.mockWaypoints[2]

        assertTrue(PolygonGeofenceCalculator.isPointInPolygon(westWing.point, enclave.vertices))
        assertFalse(PolygonGeofenceCalculator.isPointInPolygon(cutoutOutside.point, enclave.vertices))

        val cutoutEval = PolygonGeofenceCalculator.evaluate(enclave, cutoutOutside.point)
        assertEquals(GeofenceBreachState.OUTSIDE_BREACH, cutoutEval.state)
    }

    @Test
    fun sentinelBusRestrictsAdminActionsOutsideApprovedPolygonAndLogsAlerts() {
        val pentagon = ApprovedPolygonCatalog.fairchildHqPentagon
        GeofenceSentinelBus.selectPolygon(pentagon, resetMockToInside = true)
        GeofenceSentinelBus.setAdminRestrictionEnabled(true)

        // Initially inside approved polygon -> admin actions permitted
        assertEquals(GeofenceBreachState.INSIDE_ZONE, GeofenceSentinelBus.snapshot.value.state)
        assertFalse(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)

        // Move to boundary buffer -> warning alert recorded, still inside so not yet locked
        val bufferWp = pentagon.mockWaypoints[1]
        GeofenceSentinelBus.setMockLocation(bufferWp.point, bufferWp.label)
        assertEquals(GeofenceBreachState.PERIMETER_WARNING, GeofenceSentinelBus.snapshot.value.state)
        assertFalse(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)
        assertEquals(
            GeofenceBoundaryAlertType.BOUNDARY_BUFFER_ALERT,
            GeofenceSentinelBus.snapshot.value.boundaryAlerts.first().alertType
        )

        // Step outside approved polygon -> admin actions restricted + breach alert logged
        val outsideWp = pentagon.mockWaypoints[2]
        GeofenceSentinelBus.setMockLocation(outsideWp.point, outsideWp.label)
        assertEquals(GeofenceBreachState.OUTSIDE_BREACH, GeofenceSentinelBus.snapshot.value.state)
        assertTrue(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)
        assertEquals(
            GeofenceBoundaryAlertType.OUTSIDE_ZONE_BREACH,
            GeofenceSentinelBus.snapshot.value.boundaryAlerts.first().alertType
        )

        // Record blocked administrative action attempt
        GeofenceSentinelBus.recordBlockedAdminAttempt("TrustGate Unlock (Servo Sandbox)")
        val latest = GeofenceSentinelBus.snapshot.value.boundaryAlerts.first()
        assertEquals(GeofenceBoundaryAlertType.ADMIN_ACTION_BLOCKED, latest.alertType)
        assertEquals("TrustGate Unlock (Servo Sandbox)", GeofenceSentinelBus.snapshot.value.lastBlockedActionLabel)

        // Disabling enforcement policy lifts restriction even while outside
        GeofenceSentinelBus.setAdminRestrictionEnabled(false)
        assertFalse(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)

        // Re-enabling policy and returning inside restores access and emits ENTERED_ZONE alert
        GeofenceSentinelBus.setAdminRestrictionEnabled(true)
        assertTrue(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)
        val insideWp = pentagon.mockWaypoints[0]
        GeofenceSentinelBus.setMockLocation(insideWp.point, insideWp.label)
        assertFalse(GeofenceSentinelBus.snapshot.value.isAdminActionRestricted)
        assertEquals(
            GeofenceBoundaryAlertType.ENTERED_ZONE,
            GeofenceSentinelBus.snapshot.value.boundaryAlerts.first().alertType
        )
    }

    @Test
    fun canvasCoordinateRoundTripMatchesPolygonEvaluation() {
        val hex = ApprovedPolygonCatalog.siliconCorridorHex
        val centerEval = PolygonGeofenceCalculator.evaluate(hex, hex.centroid())
        val farPoint = PolygonGeofenceCalculator.canvasNormalizedToGeoPoint(
            polygon = hex,
            normalizedX = 0.90f,
            normalizedY = -0.90f,
            boundsHalfExtentMeters = centerEval.boundsHalfExtentMeters
        )
        val farEval = PolygonGeofenceCalculator.evaluate(hex, farPoint)
        assertNotNull(farEval.distanceToBoundaryMeters)
        assertEquals(GeofenceBreachState.OUTSIDE_BREACH, farEval.state)
    }
}

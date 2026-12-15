package com.example.data.wal

import com.example.data.crypto.IntegrityEngine
import com.example.data.model.ConcernStatus
import com.example.data.model.ProbeStatus
import com.example.data.services.GeofenceSentinelBus
import com.example.viewmodel.TrustAgentUiState
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SecurityGovernanceReport(
    val reportId: String,
    val timestamp: Long,
    val isoDate: String,
    val userId: String,
    val isOfflineMock: Boolean,
    val jsonPretty: String,
    val suggestedFileName: String,
    val payloadSha256: String,
    val threatVectorCount: Int
)

object SecurityGovernanceReportExporter {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)

    fun generateReport(uiState: TrustAgentUiState, currentUserId: String): SecurityGovernanceReport {
        val now = System.currentTimeMillis()
        val iso = dateFormat.format(Date(now))
        val reportId = "gov-rpt-${UUID.randomUUID().toString().take(8)}"

        val root = JSONObject()
        root.put("reportId", reportId)
        root.put("timestamp", now)
        root.put("isoDate", iso)
        root.put("application", "ADOnAI Trust Console")
        root.put("userId", currentUserId.ifEmpty { "anonymous_operator" })
        root.put("isOfflineMock", uiState.isOfflineMock)

        // 1. Console Status Section
        val consoleStatus = JSONObject()
        
        val gatesArr = JSONArray()
        var sealedGates = 0
        uiState.trustGates.forEach { gate ->
            if (gate.tamperSealed) sealedGates++
            val gObj = JSONObject()
            gObj.put("gateId", gate.id)
            gObj.put("title", gate.title)
            gObj.put("track", gate.platformTrack)
            gObj.put("status", gate.status)
            gObj.put("tamperSealed", gate.tamperSealed)
            gObj.put("optimalityScore", gate.optimalityScore)
            gatesArr.put(gObj)
        }
        consoleStatus.put("totalGates", uiState.trustGates.size)
        consoleStatus.put("sealedGates", sealedGates)
        consoleStatus.put("trustGates", gatesArr)

        val flagsArr = JSONArray()
        var activeFlags = 0
        var killedFlags = 0
        uiState.featureFlags.forEach { flag ->
            if (flag.killSwitchActive) killedFlags++ else activeFlags++
            val fObj = JSONObject()
            fObj.put("flagKey", flag.key)
            fObj.put("label", flag.label)
            fObj.put("stage", flag.stage)
            fObj.put("killSwitchActive", flag.killSwitchActive)
            flagsArr.put(fObj)
        }
        consoleStatus.put("totalFeatureFlags", uiState.featureFlags.size)
        consoleStatus.put("activeFeatureFlags", activeFlags)
        consoleStatus.put("killSwitchedFlags", killedFlags)
        consoleStatus.put("featureFlags", flagsArr)

        val endpointsArr = JSONArray()
        var probedEndpoints = 0
        uiState.endpoints.forEach { ep ->
            val statusEnum = ep.probeStatusEnum()
            if (statusEnum == ProbeStatus.VERIFIED || statusEnum == ProbeStatus.DRIFT_DETECTED) probedEndpoints++
            val eObj = JSONObject()
            eObj.put("endpointId", ep.id)
            eObj.put("name", ep.name)
            eObj.put("url", ep.url)
            eObj.put("probeStatus", ep.probeStatus)
            endpointsArr.put(eObj)
        }
        consoleStatus.put("totalEndpoints", uiState.endpoints.size)
        consoleStatus.put("probedEndpoints", probedEndpoints)
        consoleStatus.put("endpoints", endpointsArr)

        val geofenceSnapshot = GeofenceSentinelBus.snapshot.value
        val geoObj = JSONObject()
        geoObj.put("state", geofenceSnapshot.state.name)
        geoObj.put("activeZoneName", geofenceSnapshot.activePolygon.name)
        geoObj.put("requiresLockdownAttention", geofenceSnapshot.requiresLockdownAttention)
        geoObj.put("isAdminActionRestricted", geofenceSnapshot.isAdminActionRestricted)
        consoleStatus.put("geofenceSentinel", geoObj)

        root.put("consoleStatus", consoleStatus)

        // 2. Active Threat Vectors Section
        val threatsArr = JSONArray()

        // Check remediation concerns (open)
        uiState.concerns.forEach { concern ->
            val statusEnum = concern.statusEnum()
            if (statusEnum == ConcernStatus.OPEN || statusEnum == ConcernStatus.MITIGATING) {
                val tObj = JSONObject()
                tObj.put("vectorType", "REMEDIATION_CONCERN")
                tObj.put("id", concern.id)
                tObj.put("title", concern.title)
                tObj.put("severity", concern.severity)
                tObj.put("status", concern.status)
                tObj.put("summary", concern.summary)
                threatsArr.put(tObj)
            }
        }

        // Check drift or error endpoints
        uiState.endpoints.forEach { ep ->
            val statusEnum = ep.probeStatusEnum()
            if (statusEnum == ProbeStatus.DRIFT_DETECTED || statusEnum == ProbeStatus.ERROR) {
                val tObj = JSONObject()
                tObj.put("vectorType", "ENDPOINT_DRIFT_OR_ERROR")
                tObj.put("id", ep.id)
                tObj.put("name", ep.name)
                tObj.put("url", ep.url)
                tObj.put("probeStatus", ep.probeStatus)
                threatsArr.put(tObj)
            }
        }

        // Check flagged audit entries
        uiState.auditLedger.forEach { entry ->
            val act = entry.actionType
            if (act.contains("FLAG") || act.contains("DRIFT") || act.contains("KILL") || act.contains("UNLOCKED")) {
                val tObj = JSONObject()
                tObj.put("vectorType", "FLAGGED_AUDIT_ENTRY")
                tObj.put("id", entry.id)
                tObj.put("actionType", entry.actionType)
                tObj.put("summary", entry.summary)
                tObj.put("sequenceIndex", entry.sequenceIndex)
                threatsArr.put(tObj)
            }
        }

        // Check geofence perimeter warning or breach
        if (geofenceSnapshot.requiresLockdownAttention) {
            val tObj = JSONObject()
            tObj.put("vectorType", "GEOFENCE_PERIMETER_BREACH")
            tObj.put("state", geofenceSnapshot.state.name)
            tObj.put("zoneName", geofenceSnapshot.activePolygon.name)
            tObj.put("details", "Device position exceeds perimeter boundary.")
            threatsArr.put(tObj)
        }

        root.put("activeThreatVectors", threatsArr)

        val prettyJson = root.toString(4)
        val payloadSha = IntegrityEngine.sha256Hex(prettyJson.toByteArray(Charsets.UTF_8))
        root.put("payloadSha256", payloadSha)

        val finalPretty = root.toString(4)
        val suggestedName = "ADOnAI_Governance_Audit_${reportId}.json"

        return SecurityGovernanceReport(
            reportId = reportId,
            timestamp = now,
            isoDate = iso,
            userId = currentUserId,
            isOfflineMock = uiState.isOfflineMock,
            jsonPretty = finalPretty,
            suggestedFileName = suggestedName,
            payloadSha256 = payloadSha,
            threatVectorCount = threatsArr.length()
        )
    }
}

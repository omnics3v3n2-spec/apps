package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode(val label: String) {
    OBSIDIAN_GOLD("Obsidian & Gold"),
    PORCELAIN_LAB("Porcelain Lab"),
    SYSTEM("System Adaptive")
}

enum class PlatformTrack(val displayName: String) {
    ANDROID("Android"),
    CHROMEOS("ChromeOS"),
    EDGEOS("EdgeOS"),
    SERVO("Servo");

    fun nextTrack(): PlatformTrack? = when (this) {
        ANDROID -> CHROMEOS
        CHROMEOS -> EDGEOS
        EDGEOS -> SERVO
        SERVO -> null
    }

    fun previousTrack(): PlatformTrack? = when (this) {
        ANDROID -> null
        CHROMEOS -> ANDROID
        EDGEOS -> CHROMEOS
        SERVO -> EDGEOS
    }
}

enum class GateStatus(val label: String) {
    OPTIMAL_LOCKED("Optimal Locked"),
    UNLOCKED_REVIEW("Unlocked Review"),
    NONOPTIMAL_BLOCKED("Nonoptimal Blocked"),
    REMEDIATED("Remediated")
}

enum class FlagStage(val label: String) {
    DRAFT("Draft"),
    CANARY("Canary"),
    STAGED("Staged"),
    LOCKED("Locked"),
    KILLED("Killed");

    fun nextStage(): FlagStage? = when (this) {
        DRAFT -> CANARY
        CANARY -> STAGED
        STAGED -> LOCKED
        LOCKED, KILLED -> null
    }
}

enum class ProbeStatus(val label: String) {
    UNPROBED("Unprobed"),
    VERIFIED("Verified Match"),
    DRIFT_DETECTED("Tamper Drift"),
    ERROR("Probe Error")
}

enum class AiInitVerdict(val label: String) {
    PENDING("Pending Init"),
    APPROVED("Approved"),
    FLAGGED("Flagged"),
    BLOCKED("Blocked")
}

enum class ConcernSeverity(val label: String, val sortOrder: Int) {
    CRITICAL("Critical", 0),
    HIGH("High", 1),
    MEDIUM("Medium", 2),
    LOW("Low", 3)
}

enum class ConcernStatus(val label: String) {
    OPEN("Open"),
    MITIGATING("Mitigating"),
    VERIFIED("Verified"),
    CLOSED("Closed")
}

enum class AuditActionType(val label: String) {
    GENESIS("Genesis Seal"),
    GATE_LOCKED("Gate Locked"),
    GATE_UNLOCKED("Gate Unlocked"),
    KILL_SWITCH("Kill-Switch Tripped"),
    ENDPOINT_PROBED("Endpoint Probed"),
    DRIFT_ALERT("SHA-256 Drift Alert"),
    AI_TRIAGE("Moderated AI Triage"),
    CONCERN_REMEDIATED("Concern Remediated"),
    MANIFEST_IMPORTED("Manifest Imported"),
    FLAG_UPDATED("Feature Flag Updated")
}

inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

@Keep
@IgnoreExtraProperties
data class TrustGate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val platformTrack: String = PlatformTrack.ANDROID.name,
    val status: String = GateStatus.UNLOCKED_REVIEW.name,
    val optimalityScore: Long = 80L,
    val policyThreshold: Long = 85L,
    val tamperSealed: Boolean = false,
    val linkedEndpointId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackEnum(): PlatformTrack = enumValueOrDefault(platformTrack, PlatformTrack.ANDROID)
    fun statusEnum(): GateStatus = enumValueOrDefault(status, GateStatus.UNLOCKED_REVIEW)
    fun meetsThreshold(): Boolean = optimalityScore >= policyThreshold
}

@Keep
@IgnoreExtraProperties
data class FeatureFlagGate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val key: String = "",
    val label: String = "",
    val platformTrack: String = PlatformTrack.ANDROID.name,
    val stage: String = FlagStage.DRAFT.name,
    val enabled: Boolean = false,
    val killSwitchActive: Boolean = false,
    val linkedGateId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackEnum(): PlatformTrack = enumValueOrDefault(platformTrack, PlatformTrack.ANDROID)
    fun stageEnum(): FlagStage = enumValueOrDefault(stage, FlagStage.DRAFT)
}

@Keep
@IgnoreExtraProperties
data class ResearchEndpoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val platformTrack: String = PlatformTrack.ANDROID.name,
    val baselineSha256: String = "",
    val lastObservedSha256: String = "",
    val lastHttpStatus: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val probeStatus: String = ProbeStatus.UNPROBED.name,
    val aiInitVerdict: String = AiInitVerdict.PENDING.name,
    val aiInitSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackEnum(): PlatformTrack = enumValueOrDefault(platformTrack, PlatformTrack.ANDROID)
    fun probeStatusEnum(): ProbeStatus = enumValueOrDefault(probeStatus, ProbeStatus.UNPROBED)
    fun aiVerdictEnum(): AiInitVerdict = enumValueOrDefault(aiInitVerdict, AiInitVerdict.PENDING)
}

@Keep
@IgnoreExtraProperties
data class RemediationConcern(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val summary: String = "",
    val severity: String = ConcernSeverity.MEDIUM.name,
    val status: String = ConcernStatus.OPEN.name,
    val platformTrack: String = PlatformTrack.ANDROID.name,
    val linkedEntityId: String = "",
    val playbookSteps: List<String> = emptyList(),
    val completedStepIndices: List<Long> = emptyList(),
    val aiGenerated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun trackEnum(): PlatformTrack = enumValueOrDefault(platformTrack, PlatformTrack.ANDROID)
    fun severityEnum(): ConcernSeverity = enumValueOrDefault(severity, ConcernSeverity.MEDIUM)
    fun statusEnum(): ConcernStatus = enumValueOrDefault(status, ConcernStatus.OPEN)
}

@Keep
@IgnoreExtraProperties
data class AuditLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sequenceIndex: Long = 0L,
    val actionType: String = AuditActionType.GENESIS.name,
    val targetLabel: String = "",
    val platformTrack: String = "SYSTEM",
    val summary: String = "",
    val previousHash: String = "GENESIS_ROOT",
    val entryHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun actionEnum(): AuditActionType = enumValueOrDefault(actionType, AuditActionType.GENESIS)
}

data class ProbeOutcome(
    val httpStatus: Int,
    val latencyMs: Long,
    val observedSha256: String,
    val headersSummary: String,
    val errorMessage: String? = null,
    val isOfflineMock: Boolean = false
)

data class AiTriageResult(
    val verdict: AiInitVerdict,
    val riskScore: Int,
    val recommendedOptimalityScore: Int,
    val summary: String,
    val findings: List<String>,
    val remediationSteps: List<String>,
    val sourceLabel: String
)

data class ChainVerificationReport(
    val valid: Boolean,
    val verifiedBlocks: Int,
    val brokenSequenceIndex: Long? = null,
    val message: String
)

data class ParsedManifestImport(
    val gates: List<TrustGate>,
    val flags: List<FeatureFlagGate>,
    val concerns: List<RemediationConcern>
)

data class FlaggedEventRecommendation(
    val eventRef: String,
    val eventTitle: String,
    val platformTrack: String,
    val severity: String,
    val moderationAction: String,
    val rationale: String,
    val recommendedSteps: List<String>
)

data class AuditLogTriageReport(
    val overallVerdict: AiInitVerdict,
    val riskScore: Int,
    val summary: String,
    val flaggedEvents: List<FlaggedEventRecommendation>,
    val globalRecommendations: List<String>,
    val analyzedLedgerCount: Int,
    val analyzedWalCount: Int,
    val flaggedCount: Int,
    val sourceLabel: String,
    val scopeLabel: String
)

data class EndpointDriftSample(
    val id: Long,
    val timestampMs: Long,
    val endpointId: String,
    val endpointName: String,
    val platformTrack: String,
    val latencyMs: Long,
    val httpStatus: Int,
    val driftScore: Int, // 0 = verified match, 50 = elevated/unprobed, 100 = SHA-256 tamper drift / error
    val observedSha256: String,
    val baselineSha256: String,
    val status: ProbeStatus
)

data class WarRoomScenarioResult(
    val title: String,
    val recommendedScenario: String, // DRIFT_INCURSION, TYRANNY_PINCER, KILL_SWITCH_BLITZ, FULL_SPECTRUM_SIEGE
    val recommendedIntensity: Float, // 0.6f..2.0f
    val targetTrack: String,
    val threatBrief: String,
    val defenseDirectives: List<String>,
    val sourceLabel: String
)



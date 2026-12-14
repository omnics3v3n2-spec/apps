package com.example.data.repository

import com.example.data.model.AiInitVerdict
import com.example.data.model.AuditActionType
import com.example.data.model.AuditLedgerEntry
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.FeatureFlagGate
import com.example.data.model.FlagStage
import com.example.data.model.GateStatus
import com.example.data.model.ParsedManifestImport
import com.example.data.model.PlatformTrack
import com.example.data.model.ProbeStatus
import com.example.data.model.RemediationConcern
import com.example.data.model.ResearchEndpoint
import com.example.data.model.TrustGate
import kotlinx.coroutines.flow.Flow

interface TrustWorkspaceRepository {
    val isOfflineMock: Boolean

    fun observeTrustGates(userId: String): Flow<List<TrustGate>>
    fun observeFeatureFlags(userId: String): Flow<List<FeatureFlagGate>>
    fun observeEndpoints(userId: String): Flow<List<ResearchEndpoint>>
    fun observeConcerns(userId: String): Flow<List<RemediationConcern>>
    fun observeAuditLedger(userId: String): Flow<List<AuditLedgerEntry>>

    suspend fun seedStarterWorkspaceIfEmpty(userId: String): Result<Unit>

    suspend fun updateGateLockState(
        userId: String,
        gate: TrustGate,
        seal: Boolean,
        auditReason: String
    ): Result<Unit>

    suspend fun updateGateTrackOrScore(
        userId: String,
        gate: TrustGate,
        newTrack: PlatformTrack,
        newScore: Long,
        newStatus: GateStatus,
        tamperSealed: Boolean,
        auditSummary: String
    ): Result<Unit>

    suspend fun createTrustGate(
        userId: String,
        title: String,
        description: String,
        track: PlatformTrack,
        optimalityScore: Long,
        policyThreshold: Long,
        linkedEndpointId: String
    ): Result<Unit>

    suspend fun updateFeatureFlag(
        userId: String,
        flag: FeatureFlagGate,
        newStage: FlagStage,
        enabled: Boolean,
        killSwitchActive: Boolean,
        notes: String
    ): Result<Unit>

    suspend fun tripKillSwitch(
        userId: String,
        flag: FeatureFlagGate,
        reason: String,
        fileHighConcern: Boolean
    ): Result<Unit>

    suspend fun createFeatureFlag(
        userId: String,
        key: String,
        label: String,
        track: PlatformTrack,
        stage: FlagStage,
        notes: String
    ): Result<Unit>

    suspend fun recordEndpointProbe(
        userId: String,
        endpoint: ResearchEndpoint,
        baselineSha256: String,
        observedSha256: String,
        httpStatus: Int,
        latencyMs: Long,
        probeStatus: ProbeStatus,
        autoFileDriftConcern: Boolean
    ): Result<Unit>

    suspend fun recordEndpointAiVerdict(
        userId: String,
        endpoint: ResearchEndpoint,
        verdict: AiInitVerdict,
        summary: String
    ): Result<Unit>

    suspend fun createEndpoint(
        userId: String,
        name: String,
        url: String,
        track: PlatformTrack
    ): Result<Unit>

    suspend fun toggleConcernStep(
        userId: String,
        concern: RemediationConcern,
        stepIndex: Int
    ): Result<Unit>

    suspend fun appendConcernPlaybook(
        userId: String,
        concern: RemediationConcern,
        newSteps: List<String>,
        aiGenerated: Boolean
    ): Result<Unit>

    suspend fun updateConcernStatus(
        userId: String,
        concern: RemediationConcern,
        newStatus: ConcernStatus
    ): Result<Unit>

    suspend fun createConcern(
        userId: String,
        title: String,
        summary: String,
        severity: ConcernSeverity,
        track: PlatformTrack,
        linkedEntityId: String,
        playbookSteps: List<String>
    ): Result<Unit>

    suspend fun importManifest(
        userId: String,
        manifest: ParsedManifestImport
    ): Result<Unit>

    suspend fun appendAuditEntry(
        userId: String,
        actionType: AuditActionType,
        targetLabel: String,
        platformTrack: String,
        summary: String
    ): Result<Unit>

    suspend fun resetOfflineMockData(): Result<Unit>
}

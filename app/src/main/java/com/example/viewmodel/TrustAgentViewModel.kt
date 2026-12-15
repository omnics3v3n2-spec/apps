package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AiInitVerdict
import com.example.data.model.AiTriageResult
import com.example.data.model.AuditActionType
import com.example.data.model.AuditLedgerEntry
import com.example.data.model.AuditLogTriageReport
import com.example.data.model.ChainVerificationReport
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.EndpointDriftSample
import com.example.data.model.FeatureFlagGate
import com.example.data.model.FlagStage
import com.example.data.model.FlaggedEventRecommendation
import com.example.data.model.GateStatus
import com.example.data.model.PlatformTrack
import com.example.data.model.ProbeOutcome
import com.example.data.model.ProbeStatus
import com.example.data.model.RemediationConcern
import com.example.data.model.ResearchEndpoint
import com.example.data.model.TrustGate
import com.example.data.model.WarRoomScenarioResult
import com.example.data.model.enumValueOrDefault
import com.example.data.services.GeofenceSentinelBus
import com.example.data.repository.TrustWorkspaceRepository
import com.example.data.services.AiTriageService
import com.example.data.services.EndpointProbeService
import com.example.data.wal.C2ReceiptDecision
import com.example.data.wal.C2WalReceipt
import com.example.data.wal.PersistentWalLineageStore
import com.example.data.wal.PreservedLineageSnapshot
import com.example.data.wal.SignedExportVerificationResult
import com.example.data.wal.SignedWalExportResult
import com.example.data.wal.SignedWalExporter
import com.example.data.wal.SecurityGovernanceReport
import com.example.data.wal.SecurityGovernanceReportExporter
import com.example.data.wal.WalLineageMirrorState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "TrustAgentVM"
private const val STOP_TIMEOUT_MILLIS = 5000L

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val label: String) : AiTaskState
    data class ResultReady(val targetTitle: String, val result: AiTriageResult) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

enum class AuditTriageScope(val chipLabel: String, val scopeTitle: String) {
    ALL_EVENTS("All Flagged", "Full Audit & WAL Sweep"),
    DRIFT_AND_TAMPER("Drift & Tamper", "SHA-256 Drift & Tamper Focus"),
    KILL_SWITCH_AND_UNLOCKS("Kill-Switch / Unlocks", "Kill-Switches & Policy Unlocks"),
    WAL_CONTINUITY("WAL Continuity", "fsync WAL & Hash-Chain Continuity")
}

data class TrustAgentUiState(
    val isOfflineMock: Boolean = false,
    val isLoading: Boolean = true,
    val streamError: String? = null,
    val selectedTrackFilter: PlatformTrack? = null,
    val trustGates: List<TrustGate> = emptyList(),
    val featureFlags: List<FeatureFlagGate> = emptyList(),
    val endpoints: List<ResearchEndpoint> = emptyList(),
    val concerns: List<RemediationConcern> = emptyList(),
    val auditLedger: List<AuditLedgerEntry> = emptyList(),
    val chainReport: ChainVerificationReport? = null,
    val aiTaskState: AiTaskState = AiTaskState.Idle,
    val activeProbeEndpointId: String? = null,
    val lastProbeHeadersByEndpointId: Map<String, String> = emptyMap(),
    val selectedGateId: String? = null,
    val selectedEndpointId: String? = null,
    val selectedConcernId: String? = null,
    val snackbarMessage: String? = null,
    val activeUserId: String = "",
    val dbAgentReport: AiTriageResult? = null,
    val dbAgentRunning: Boolean = false,
    val dbAgentError: String? = null,
    val walMirrorState: WalLineageMirrorState = WalLineageMirrorState(),
    val signedWalExport: SignedWalExportResult? = null,
    val signedWalVerification: SignedExportVerificationResult? = null,
    val signedExportInProgress: Boolean = false,
    val auditAiReport: AuditLogTriageReport? = null,
    val auditAiRunning: Boolean = false,
    val auditAiError: String? = null,
    val endpointDriftHistory: List<EndpointDriftSample> = emptyList(),
    val isEndpointSweepRunning: Boolean = false,
    val warRoomScenario: WarRoomScenarioResult? = null,
    val warRoomRunning: Boolean = false,
    val warRoomError: String? = null,
    val governanceReport: SecurityGovernanceReport? = null,
    val governanceExportInProgress: Boolean = false
)

class TrustAgentViewModel(
    private val repository: TrustWorkspaceRepository,
    private val probeService: EndpointProbeService,
    private val aiService: AiTriageService,
    private val walStore: PersistentWalLineageStore,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedTrackFilter = MutableStateFlow<PlatformTrack?>(null)
    private val _chainReport = MutableStateFlow<ChainVerificationReport?>(null)
    private val _aiTaskState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    private val _activeProbeEndpointId = MutableStateFlow<String?>(null)
    private val _probeHeaders = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _selectedGateId = MutableStateFlow<String?>(null)
    private val _selectedEndpointId = MutableStateFlow<String?>(null)
    private val _selectedConcernId = MutableStateFlow<String?>(null)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    private val _dbAgentState = MutableStateFlow(DbAgentBundle())
    private val _auditAiState = MutableStateFlow(AuditAiBundle())
    private val _signedExportState = MutableStateFlow(SignedExportBundle())
    private val _governanceExportState = MutableStateFlow(GovernanceExportBundle())
    private val _telemetryState = MutableStateFlow(TelemetryBundle())
    private val _warRoomState = MutableStateFlow(WarRoomBundle())
    private var nextSampleId = 1L
    private var auditAiJob: Job? = null

    private fun <T> Flow<List<T>>.toSafeStream(label: String): StateFlow<StreamState<List<T>>> =
        this.map<List<T>, StreamState<List<T>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to observe $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = StreamState.Loading
            )

    private val gatesStream = repository.observeTrustGates(currentUserId).toSafeStream("trustgates")
    private val flagsStream = repository.observeFeatureFlags(currentUserId).toSafeStream("feature_flags")
    private val endpointsStream = repository.observeEndpoints(currentUserId).toSafeStream("endpoints")
    private val concernsStream = repository.observeConcerns(currentUserId).toSafeStream("concerns")
    private val ledgerStream = repository.observeAuditLedger(currentUserId).toSafeStream("audit_ledger")

    private val dataBundleFlow = combine(
        gatesStream,
        flagsStream,
        endpointsStream,
        concernsStream,
        ledgerStream
    ) { gates, flags, endpoints, concerns, ledger ->
        DataStreamsBundle(gates, flags, endpoints, concerns, ledger)
    }

    private val interactionBundleFlow = combine(
        _selectedTrackFilter,
        _chainReport,
        _aiTaskState,
        _activeProbeEndpointId,
        _probeHeaders
    ) { filter, chain, ai, probingId, headers ->
        InteractionBundle(filter, chain, ai, probingId, headers)
    }

    private val selectionBundleFlow = combine(
        _selectedGateId,
        _selectedEndpointId,
        _selectedConcernId,
        _snackbarMessage,
        _signedExportState
    ) { gateId, endpointId, concernId, snack, signedExport ->
        SelectionBundle(gateId, endpointId, concernId, snack, signedExport)
    }

    private val agentsBundleFlow = combine(
        _dbAgentState,
        _auditAiState,
        _telemetryState,
        _warRoomState,
        _governanceExportState
    ) { dbAgent, auditAi, telemetry, warRoom, govExport ->
        AgentsBundle(dbAgent, auditAi, telemetry, warRoom, govExport)
    }

    val uiState: StateFlow<TrustAgentUiState> = combine(
        dataBundleFlow,
        interactionBundleFlow,
        selectionBundleFlow,
        agentsBundleFlow,
        walStore.state
    ) { data, interaction, selection, agents, walMirror ->
        val errors = listOf(data.gates, data.flags, data.endpoints, data.concerns, data.ledger)
            .filterIsInstance<StreamState.Error>()
        val isLoading = listOf(data.gates, data.flags, data.endpoints, data.concerns, data.ledger)
            .any { it is StreamState.Loading }
        val gatesList = (data.gates as? StreamState.Success)?.data.orEmpty()
            .sortedByDescending { it.optimalityScore }
        val flagsList = (data.flags as? StreamState.Success)?.data.orEmpty()
            .sortedBy { it.label }
        val endpointsList = (data.endpoints as? StreamState.Success)?.data.orEmpty()
            .sortedBy { it.name }
        val concernsList = (data.concerns as? StreamState.Success)?.data.orEmpty()
            .sortedWith(compareBy<RemediationConcern> { it.statusEnum() == ConcernStatus.CLOSED }.thenBy { it.severityEnum().sortOrder })
        val ledgerList = (data.ledger as? StreamState.Success)?.data.orEmpty()
            .sortedByDescending { it.sequenceIndex }

        val computedChain = interaction.chainReport ?: if (ledgerList.isNotEmpty()) {
            IntegrityEngine.verifyAuditChain(ledgerList)
        } else null

        TrustAgentUiState(
            isOfflineMock = repository.isOfflineMock,
            isLoading = isLoading && errors.isEmpty(),
            streamError = errors.firstOrNull()?.message,
            selectedTrackFilter = interaction.filter,
            trustGates = gatesList,
            featureFlags = flagsList,
            endpoints = endpointsList,
            concerns = concernsList,
            auditLedger = ledgerList,
            chainReport = computedChain,
            aiTaskState = interaction.aiState,
            activeProbeEndpointId = interaction.probingEndpointId,
            lastProbeHeadersByEndpointId = interaction.probeHeaders,
            selectedGateId = selection.gateId ?: gatesList.firstOrNull()?.id,
            selectedEndpointId = selection.endpointId ?: endpointsList.firstOrNull()?.id,
            selectedConcernId = selection.concernId ?: concernsList.firstOrNull()?.id,
            snackbarMessage = selection.snackbar,
            activeUserId = currentUserId,
            dbAgentReport = agents.dbAgent.report,
            dbAgentRunning = agents.dbAgent.running,
            dbAgentError = agents.dbAgent.error,
            walMirrorState = walMirror,
            signedWalExport = selection.signedExport.result,
            signedWalVerification = selection.signedExport.verification,
            signedExportInProgress = selection.signedExport.inProgress,
            auditAiReport = agents.auditAi.report,
            auditAiRunning = agents.auditAi.running,
            auditAiError = agents.auditAi.error,
            endpointDriftHistory = agents.telemetry.samples,
            isEndpointSweepRunning = agents.telemetry.sweepRunning,
            warRoomScenario = agents.warRoom.scenario,
            warRoomRunning = agents.warRoom.running,
            warRoomError = agents.warRoom.error,
            governanceReport = agents.govExport.result,
            governanceExportInProgress = agents.govExport.inProgress
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TrustAgentUiState(isOfflineMock = repository.isOfflineMock)
    )

    private val mirrorModeLabel: String
        get() = if (repository.isOfflineMock) "OFFLINE_LOCAL_FSYNC" else "CLOUD_AND_FSYNC_MIRROR"

    init {
        viewModelScope.launch {
            walStore.initializeAndVerify()
            repository.seedStarterWorkspaceIfEmpty(currentUserId).onFailure { err ->
                Log.w(TAG, "Starter seed notice: ${err.message}")
            }
        }
        // Continuously mirror all preserved lineage state on every committed stream emission
        viewModelScope.launch {
            dataBundleFlow.collect { bundle ->
                val gates = (bundle.gates as? StreamState.Success)?.data ?: return@collect
                val flags = (bundle.flags as? StreamState.Success)?.data ?: return@collect
                val endpoints = (bundle.endpoints as? StreamState.Success)?.data ?: return@collect
                val concerns = (bundle.concerns as? StreamState.Success)?.data ?: return@collect
                val ledger = (bundle.ledger as? StreamState.Success)?.data ?: return@collect
                if (endpoints.isNotEmpty() && _telemetryState.value.samples.isEmpty()) {
                    seedInitialDriftHistory(endpoints)
                }
                if (gates.isNotEmpty() || ledger.isNotEmpty() || endpoints.isNotEmpty()) {
                    walStore.mirrorLineageIfChanged(
                        snapshot = PreservedLineageSnapshot(
                            userId = currentUserId,
                            gates = gates,
                            flags = flags,
                            endpoints = endpoints,
                            concerns = concerns,
                            auditLedger = ledger
                        ),
                        mirrorMode = mirrorModeLabel
                    )
                }
            }
        }
    }

    private fun seedInitialDriftHistory(endpoints: List<ResearchEndpoint>) {
        val now = System.currentTimeMillis()
        val seeded = endpoints.mapIndexed { idx, ep ->
            val st = ep.probeStatusEnum()
            val score = when (st) {
                ProbeStatus.VERIFIED -> 0
                ProbeStatus.DRIFT_DETECTED, ProbeStatus.ERROR -> 100
                ProbeStatus.UNPROBED -> 25
            }
            EndpointDriftSample(
                id = nextSampleId++,
                timestampMs = now - (endpoints.size - idx) * 60_000L,
                endpointId = ep.id,
                endpointName = ep.name,
                platformTrack = ep.platformTrack,
                latencyMs = ep.lastLatencyMs.coerceAtLeast(48L),
                httpStatus = ep.lastHttpStatus.toInt(),
                driftScore = score,
                observedSha256 = ep.lastObservedSha256,
                baselineSha256 = ep.baselineSha256,
                status = st
            )
        }
        _telemetryState.update { it.copy(samples = seeded) }
    }

    private fun appendDriftSample(
        endpoint: ResearchEndpoint,
        httpStatus: Int,
        latencyMs: Long,
        observedSha: String,
        baselineSha: String,
        status: ProbeStatus
    ) {
        val driftScore = when (status) {
            ProbeStatus.VERIFIED -> 0
            ProbeStatus.DRIFT_DETECTED -> 100
            ProbeStatus.ERROR -> 90
            ProbeStatus.UNPROBED -> 25
        }
        val sample = EndpointDriftSample(
            id = nextSampleId++,
            timestampMs = System.currentTimeMillis(),
            endpointId = endpoint.id,
            endpointName = endpoint.name,
            platformTrack = endpoint.platformTrack,
            latencyMs = latencyMs.coerceAtLeast(1L),
            httpStatus = httpStatus,
            driftScore = driftScore,
            observedSha256 = observedSha,
            baselineSha256 = baselineSha,
            status = status
        )
        _telemetryState.update { current ->
            current.copy(samples = (current.samples + sample).takeLast(48))
        }
    }

    private fun currentLineageSnapshot(extraStarlight: List<String> = emptyList()): PreservedLineageSnapshot {
        val s = uiState.value
        return PreservedLineageSnapshot(
            userId = currentUserId,
            gates = s.trustGates,
            flags = s.featureFlags,
            endpoints = s.endpoints,
            concerns = s.concerns,
            auditLedger = s.auditLedger,
            starlightWitnesses = extraStarlight
        )
    }

    private suspend fun commitC2Receipt(
        decision: C2ReceiptDecision,
        targetId: String,
        targetLabel: String,
        platformTrack: String,
        summary: String,
        extraStarlight: List<String> = emptyList()
    ) {
        runCatching {
            walStore.recordC2ReceiptAndMirror(
                decision = decision,
                targetId = targetId,
                targetLabel = targetLabel,
                platformTrack = platformTrack,
                summary = summary,
                snapshot = currentLineageSnapshot(extraStarlight),
                mirrorMode = mirrorModeLabel
            )
        }.onFailure { err ->
            Log.w(TAG, "C2 WAL receipt commit notice: ${err.message}")
        }
    }

    fun setTrackFilter(track: PlatformTrack?) {
        _selectedTrackFilter.value = track
    }

    fun selectGate(gateId: String?) {
        _selectedGateId.value = gateId
    }

    fun selectEndpoint(endpointId: String?) {
        _selectedEndpointId.value = endpointId
    }

    fun selectConcern(concernId: String?) {
        _selectedConcernId.value = concernId
    }

    fun dismissSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissAiResult() {
        _aiTaskState.value = AiTaskState.Idle
    }

    private fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    private fun checkGeofenceAdminAllowed(actionLabel: String): Boolean {
        val snap = GeofenceSentinelBus.snapshot.value
        if (!snap.isAdminActionRestricted) return true
        val distStr = snap.distanceToBoundaryMeters?.let { "${it.toInt()}m outside" } ?: "outside"
        GeofenceSentinelBus.recordBlockedAdminAttempt(actionLabel)
        postMessage("GEOFENCE RESTRICTED: '$actionLabel' blocked ($distStr ${snap.zoneName}). Return inside approved polygon.")
        return false
    }

    fun toggleGateSeal(gate: TrustGate, auditReason: String = "") {
        val targetSeal = !gate.tamperSealed
        if (!checkGeofenceAdminAllowed("TrustGate ${if (targetSeal) "Seal" else "Unlock"} (${gate.title})")) return
        if (targetSeal && !gate.meetsThreshold()) {
            postMessage("Blocked: Optimality ${gate.optimalityScore} is below policy threshold ${gate.policyThreshold}. Run AI Triage or remediate first.")
            return
        }
        viewModelScope.launch {
            repository.updateGateLockState(currentUserId, gate, targetSeal, auditReason)
                .onSuccess {
                    commitC2Receipt(
                        decision = if (targetSeal) C2ReceiptDecision.GATE_SEALED else C2ReceiptDecision.GATE_UNLOCKED,
                        targetId = gate.id,
                        targetLabel = gate.title,
                        platformTrack = gate.platformTrack,
                        summary = auditReason.ifBlank {
                            if (targetSeal) "C2 TrustGate sealed (optimality ${gate.optimalityScore}/${gate.policyThreshold})."
                            else "C2 TrustGate audited unlock recorded."
                        }
                    )
                    postMessage(if (targetSeal) "C2 Receipt fsync'd & '${gate.title}' sealed." else "C2 Unlock receipt fsync'd for '${gate.title}'.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to update gate seal.") }
        }
    }

    fun moveGateTrack(gate: TrustGate, forward: Boolean) {
        if (!checkGeofenceAdminAllowed("Gate Pipeline ${if (forward) "Promote" else "Rollback"} (${gate.title})")) return
        val currentTrack = gate.trackEnum()
        val targetTrack = if (forward) currentTrack.nextTrack() else currentTrack.previousTrack()
        if (targetTrack == null) {
            postMessage(if (forward) "Already at final Servo pipeline track." else "Already at initial Android pipeline track.")
            return
        }
        if (forward && !gate.meetsThreshold()) {
            postMessage("Promotion blocked: optimality ${gate.optimalityScore} < threshold ${gate.policyThreshold}.")
            return
        }
        viewModelScope.launch {
            val summary = if (forward) {
                "Promoted trustgate from ${currentTrack.displayName} -> ${targetTrack.displayName}."
            } else {
                "Rolled back trustgate from ${currentTrack.displayName} -> ${targetTrack.displayName}."
            }
            repository.updateGateTrackOrScore(
                userId = currentUserId,
                gate = gate,
                newTrack = targetTrack,
                newScore = gate.optimalityScore,
                newStatus = gate.statusEnum(),
                tamperSealed = gate.tamperSealed,
                auditSummary = summary
            ).onSuccess {
                commitC2Receipt(
                    decision = if (forward) C2ReceiptDecision.TRACK_PROMOTED else C2ReceiptDecision.TRACK_ROLLBACK,
                    targetId = gate.id,
                    targetLabel = gate.title,
                    platformTrack = targetTrack.name,
                    summary = summary
                )
                postMessage(summary)
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to move pipeline track.")
            }
        }
    }

    fun createTrustGate(
        title: String,
        description: String,
        track: PlatformTrack,
        optimalityScore: Long,
        policyThreshold: Long
    ) {
        if (!checkGeofenceAdminAllowed("Create TrustGate ($title)")) return
        viewModelScope.launch {
            repository.createTrustGate(
                userId = currentUserId,
                title = title,
                description = description,
                track = track,
                optimalityScore = optimalityScore,
                policyThreshold = policyThreshold,
                linkedEndpointId = ""
            ).onSuccess {
                postMessage("Trustgate '$title' created.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to create trustgate.")
            }
        }
    }

    fun runGateAiTriage(gate: TrustGate, applyRecommendedScore: Boolean = true) {
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Triaging ${gate.title}...")
            aiService.triageTrustGate(gate)
                .onSuccess { result ->
                    _aiTaskState.value = AiTaskState.ResultReady(gate.title, result)
                    if (applyRecommendedScore) {
                        val updatedScore = result.recommendedOptimalityScore.toLong()
                        val updatedStatus = when {
                            result.verdict == AiInitVerdict.BLOCKED || updatedScore < gate.policyThreshold -> GateStatus.NONOPTIMAL_BLOCKED
                            gate.tamperSealed -> GateStatus.OPTIMAL_LOCKED
                            else -> GateStatus.REMEDIATED
                        }
                        repository.updateGateTrackOrScore(
                            userId = currentUserId,
                            gate = gate,
                            newTrack = gate.trackEnum(),
                            newScore = updatedScore,
                            newStatus = updatedStatus,
                            tamperSealed = gate.tamperSealed && updatedScore >= gate.policyThreshold,
                            auditSummary = "${result.sourceLabel}: verdict=${result.verdict.name}, risk=${result.riskScore}, optimality=$updatedScore."
                        )
                    }
                    if (result.verdict != AiInitVerdict.APPROVED && result.remediationSteps.isNotEmpty()) {
                        repository.createConcern(
                            userId = currentUserId,
                            title = "AI Triage Finding: ${gate.title}".take(140),
                            summary = result.summary,
                            severity = if (result.riskScore >= 70) ConcernSeverity.HIGH else ConcernSeverity.MEDIUM,
                            track = gate.trackEnum(),
                            linkedEntityId = gate.id,
                            playbookSteps = result.remediationSteps
                        )
                    }
                }
                .onFailure { err ->
                    _aiTaskState.value = AiTaskState.Error(err.localizedMessage ?: "Moderated AI Triage failed.")
                }
        }
    }

    fun toggleFeatureFlag(flag: FeatureFlagGate) {
        if (!checkGeofenceAdminAllowed("Toggle Feature Flag (${flag.label})")) return
        if (flag.killSwitchActive) {
            postMessage("Kill-switch is active on '${flag.label}'. Restore to DRAFT stage first.")
            return
        }
        viewModelScope.launch {
            repository.updateFeatureFlag(
                userId = currentUserId,
                flag = flag,
                newStage = flag.stageEnum(),
                enabled = !flag.enabled,
                killSwitchActive = false,
                notes = flag.notes
            ).onSuccess {
                postMessage("${flag.label} ${if (!flag.enabled) "enabled" else "paused"}.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to toggle feature flag.")
            }
        }
    }

    fun promoteFeatureFlag(flag: FeatureFlagGate) {
        if (!checkGeofenceAdminAllowed("Promote Feature Flag (${flag.label})")) return
        val next = flag.stageEnum().nextStage()
        if (next == null) {
            postMessage("Feature flag '${flag.label}' is already at terminal stage ${flag.stageEnum().label}.")
            return
        }
        viewModelScope.launch {
            repository.updateFeatureFlag(
                userId = currentUserId,
                flag = flag,
                newStage = next,
                enabled = true,
                killSwitchActive = false,
                notes = "Promoted to ${next.label} stage."
            ).onSuccess {
                postMessage("Promoted '${flag.label}' to ${next.label}.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to promote feature flag.")
            }
        }
    }

    fun restoreKilledFlag(flag: FeatureFlagGate) {
        if (!checkGeofenceAdminAllowed("Restore Killed Flag (${flag.label})")) return
        viewModelScope.launch {
            repository.updateFeatureFlag(
                userId = currentUserId,
                flag = flag,
                newStage = FlagStage.DRAFT,
                enabled = false,
                killSwitchActive = false,
                notes = "Restored from kill-switch to DRAFT (disabled) for re-validation."
            ).onSuccess {
                postMessage("Restored '${flag.label}' to DRAFT (disabled).")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to restore feature flag.")
            }
        }
    }

    fun triggerKillSwitch(flag: FeatureFlagGate, reason: String, fileConcern: Boolean) {
        if (!checkGeofenceAdminAllowed("Emergency Kill-Switch (${flag.label})")) return
        viewModelScope.launch {
            repository.tripKillSwitch(currentUserId, flag, reason, fileConcern)
                .onSuccess {
                    commitC2Receipt(
                        decision = C2ReceiptDecision.KILL_SWITCH,
                        targetId = flag.id,
                        targetLabel = flag.label,
                        platformTrack = flag.platformTrack,
                        summary = "C2 EMERGENCY KILL-SWITCH on ${flag.key}: ${reason.ifBlank { "Manual halt" }}"
                    )
                    postMessage("EMERGENCY KILL-SWITCH engaged & C2 WAL receipt fsync'd.")
                }
                .onFailure {
                    postMessage(it.localizedMessage ?: "Failed to trip kill-switch.")
                }
        }
    }

    fun createFeatureFlag(key: String, label: String, track: PlatformTrack, stage: FlagStage, notes: String) {
        if (!checkGeofenceAdminAllowed("Create Feature Flag ($label)")) return
        viewModelScope.launch {
            repository.createFeatureFlag(currentUserId, key, label, track, stage, notes)
                .onSuccess { postMessage("Feature flag '$label' created.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to create feature flag.") }
        }
    }

    fun probeEndpoint(endpoint: ResearchEndpoint, sealAsBaseline: Boolean = false) {
        viewModelScope.launch {
            _activeProbeEndpointId.value = endpoint.id
            try {
                val outcome: ProbeOutcome = probeService.probe(endpoint.url)
                if (outcome.headersSummary.isNotBlank()) {
                    _probeHeaders.update { it + (endpoint.id to outcome.headersSummary) }
                }
                if (outcome.errorMessage != null) {
                    repository.recordEndpointProbe(
                        userId = currentUserId,
                        endpoint = endpoint,
                        baselineSha256 = endpoint.baselineSha256,
                        observedSha256 = endpoint.lastObservedSha256,
                        httpStatus = outcome.httpStatus,
                        latencyMs = outcome.latencyMs,
                        probeStatus = ProbeStatus.ERROR,
                        autoFileDriftConcern = false
                    )
                    appendDriftSample(
                        endpoint = endpoint,
                        httpStatus = outcome.httpStatus,
                        latencyMs = outcome.latencyMs,
                        observedSha = endpoint.lastObservedSha256,
                        baselineSha = endpoint.baselineSha256,
                        status = ProbeStatus.ERROR
                    )
                    postMessage("Probe failed: ${outcome.errorMessage}")
                } else {
                    val effectiveBaseline = when {
                        sealAsBaseline || endpoint.baselineSha256.isBlank() -> outcome.observedSha256
                        else -> endpoint.baselineSha256
                    }
                    val status = if (effectiveBaseline == outcome.observedSha256) {
                        ProbeStatus.VERIFIED
                    } else {
                        ProbeStatus.DRIFT_DETECTED
                    }
                    repository.recordEndpointProbe(
                        userId = currentUserId,
                        endpoint = endpoint,
                        baselineSha256 = effectiveBaseline,
                        observedSha256 = outcome.observedSha256,
                        httpStatus = outcome.httpStatus,
                        latencyMs = outcome.latencyMs,
                        probeStatus = status,
                        autoFileDriftConcern = status == ProbeStatus.DRIFT_DETECTED
                    )
                    appendDriftSample(
                        endpoint = endpoint,
                        httpStatus = outcome.httpStatus,
                        latencyMs = outcome.latencyMs,
                        observedSha = outcome.observedSha256,
                        baselineSha = effectiveBaseline,
                        status = status
                    )
                    commitC2Receipt(
                        decision = if (status == ProbeStatus.DRIFT_DETECTED) C2ReceiptDecision.DRIFT_QUARANTINED else C2ReceiptDecision.ENDPOINT_VERIFIED,
                        targetId = endpoint.id,
                        targetLabel = endpoint.name,
                        platformTrack = endpoint.platformTrack,
                        summary = "HTTP ${outcome.httpStatus} (${outcome.latencyMs}ms) • ${status.label} • SHA ${IntegrityEngine.shortHash(outcome.observedSha256)}"
                    )
                    val modeTag = if (outcome.isOfflineMock) "[Mock JSON] " else ""
                    val msg = when {
                        sealAsBaseline || endpoint.baselineSha256.isBlank() ->
                            "${modeTag}Baseline SHA-256 sealed (${outcome.httpStatus}, ${outcome.latencyMs}ms)."
                        status == ProbeStatus.VERIFIED ->
                            "${modeTag}Verified SHA-256 match (${outcome.httpStatus}, ${outcome.latencyMs}ms)."
                        else ->
                            "${modeTag}TAMPER DRIFT DETECTED! Ledger alert, C2 receipt & Critical concern filed."
                    }
                    postMessage(msg)
                }
            } finally {
                _activeProbeEndpointId.value = null
            }
        }
    }

    fun sweepAllEndpoints() {
        val list = uiState.value.endpoints
        if (list.isEmpty() || _telemetryState.value.sweepRunning) return
        viewModelScope.launch {
            _telemetryState.update { it.copy(sweepRunning = true) }
            var driftHits = 0
            try {
                for (ep in list) {
                    _activeProbeEndpointId.value = ep.id
                    val outcome = probeService.probe(ep.url)
                    if (outcome.headersSummary.isNotBlank()) {
                        _probeHeaders.update { it + (ep.id to outcome.headersSummary) }
                    }
                    if (outcome.errorMessage != null) {
                        driftHits += 1
                        repository.recordEndpointProbe(
                            userId = currentUserId,
                            endpoint = ep,
                            baselineSha256 = ep.baselineSha256,
                            observedSha256 = ep.lastObservedSha256,
                            httpStatus = outcome.httpStatus,
                            latencyMs = outcome.latencyMs,
                            probeStatus = ProbeStatus.ERROR,
                            autoFileDriftConcern = false
                        )
                        appendDriftSample(ep, outcome.httpStatus, outcome.latencyMs, ep.lastObservedSha256, ep.baselineSha256, ProbeStatus.ERROR)
                    } else {
                        val baseline = ep.baselineSha256.ifBlank { outcome.observedSha256 }
                        val status = if (baseline == outcome.observedSha256) ProbeStatus.VERIFIED else ProbeStatus.DRIFT_DETECTED
                        if (status == ProbeStatus.DRIFT_DETECTED) driftHits += 1
                        repository.recordEndpointProbe(
                            userId = currentUserId,
                            endpoint = ep,
                            baselineSha256 = baseline,
                            observedSha256 = outcome.observedSha256,
                            httpStatus = outcome.httpStatus,
                            latencyMs = outcome.latencyMs,
                            probeStatus = status,
                            autoFileDriftConcern = status == ProbeStatus.DRIFT_DETECTED
                        )
                        appendDriftSample(ep, outcome.httpStatus, outcome.latencyMs, outcome.observedSha256, baseline, status)
                    }
                }
                postMessage("Telemetry sweep complete across ${list.size} endpoint(s) • $driftHits drift/error finding(s).")
            } finally {
                _activeProbeEndpointId.value = null
                _telemetryState.update { it.copy(sweepRunning = false) }
            }
        }
    }

    fun rollbackEndpointBaseline(endpoint: ResearchEndpoint) {
        viewModelScope.launch {
            val lastVerified = _telemetryState.value.samples
                .lastOrNull { it.endpointId == endpoint.id && it.status == ProbeStatus.VERIFIED && it.observedSha256.isNotBlank() }
            val restoredSha = lastVerified?.observedSha256
                ?: endpoint.baselineSha256.ifBlank { endpoint.lastObservedSha256 }
            if (restoredSha.isBlank()) {
                probeEndpoint(endpoint, sealAsBaseline = true)
                return@launch
            }
            repository.recordEndpointProbe(
                userId = currentUserId,
                endpoint = endpoint,
                baselineSha256 = restoredSha,
                observedSha256 = restoredSha,
                httpStatus = endpoint.lastHttpStatus.toInt().coerceAtLeast(200),
                latencyMs = endpoint.lastLatencyMs.coerceAtLeast(50L),
                probeStatus = ProbeStatus.VERIFIED,
                autoFileDriftConcern = false
            ).onSuccess {
                appendDriftSample(
                    endpoint = endpoint,
                    httpStatus = endpoint.lastHttpStatus.toInt().coerceAtLeast(200),
                    latencyMs = endpoint.lastLatencyMs.coerceAtLeast(50L),
                    observedSha = restoredSha,
                    baselineSha = restoredSha,
                    status = ProbeStatus.VERIFIED
                )
                commitC2Receipt(
                    decision = C2ReceiptDecision.ENDPOINT_VERIFIED,
                    targetId = endpoint.id,
                    targetLabel = endpoint.name,
                    platformTrack = endpoint.platformTrack,
                    summary = "Rolled back endpoint baseline to verified SHA ${IntegrityEngine.shortHash(restoredSha)}."
                )
                postMessage("Rolled back '${endpoint.name}' to verified baseline ${IntegrityEngine.shortHash(restoredSha)}.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Baseline rollback failed.")
            }
        }
    }

    fun runModeratedEndpointInit(endpoint: ResearchEndpoint) {
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Moderated AI Init: ${endpoint.name}...")
            val headers = _probeHeaders.value[endpoint.id].orEmpty()
            aiService.moderatedEndpointInit(endpoint, headers)
                .onSuccess { result ->
                    _aiTaskState.value = AiTaskState.ResultReady(endpoint.name, result)
                    repository.recordEndpointAiVerdict(
                        userId = currentUserId,
                        endpoint = endpoint,
                        verdict = result.verdict,
                        summary = "${result.sourceLabel}: ${result.summary}"
                    )
                    postMessage("AI Init verdict for '${endpoint.name}': ${result.verdict.label}.")
                }
                .onFailure { err ->
                    _aiTaskState.value = AiTaskState.Error(err.localizedMessage ?: "Moderated AI Init failed.")
                }
        }
    }

    fun addEndpoint(name: String, url: String, track: PlatformTrack) {
        viewModelScope.launch {
            repository.createEndpoint(currentUserId, name, url, track)
                .onSuccess { postMessage("Endpoint '$name' registered.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to register endpoint.") }
        }
    }

    fun importManifestJson(rawJson: String) {
        if (!checkGeofenceAdminAllowed("Import Manifest JSON")) return
        viewModelScope.launch {
            IntegrityEngine.parseManifestJson(rawJson, currentUserId)
                .onSuccess { parsed ->
                    repository.importManifest(currentUserId, parsed)
                        .onSuccess {
                            postMessage("Imported ${parsed.gates.size} gate(s), ${parsed.flags.size} flag(s), ${parsed.concerns.size} concern(s).")
                        }
                        .onFailure { postMessage(it.localizedMessage ?: "Failed to persist manifest.") }
                }
                .onFailure { err ->
                    postMessage("Invalid JSON manifest: ${err.localizedMessage}")
                }
        }
    }

    fun toggleConcernStep(concern: RemediationConcern, stepIndex: Int) {
        viewModelScope.launch {
            repository.toggleConcernStep(currentUserId, concern, stepIndex)
                .onFailure { postMessage(it.localizedMessage ?: "Unable to update step.") }
        }
    }

    fun generateAiPlaybook(concern: RemediationConcern) {
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Generating playbook for ${concern.title}...")
            aiService.generateRemediationPlaybook(concern)
                .onSuccess { steps ->
                    _aiTaskState.value = AiTaskState.Idle
                    repository.appendConcernPlaybook(currentUserId, concern, steps, aiGenerated = true)
                        .onSuccess { postMessage("Added ${steps.size} remediation steps.") }
                        .onFailure { postMessage(it.localizedMessage ?: "Failed to save playbook steps.") }
                }
                .onFailure { err ->
                    _aiTaskState.value = AiTaskState.Error(err.localizedMessage ?: "Playbook generation failed.")
                }
        }
    }

    fun transitionConcernStatus(concern: RemediationConcern, target: ConcernStatus) {
        viewModelScope.launch {
            repository.updateConcernStatus(currentUserId, concern, target)
                .onSuccess { postMessage("Concern '${concern.title}' marked ${target.label}.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to update concern status.") }
        }
    }

    fun createConcern(
        title: String,
        summary: String,
        severity: ConcernSeverity,
        track: PlatformTrack,
        initialStep: String
    ) {
        viewModelScope.launch {
            val steps = if (initialStep.isBlank()) emptyList() else listOf(initialStep.trim())
            repository.createConcern(currentUserId, title, summary, severity, track, "", steps)
                .onSuccess { postMessage("Tracked concern '$title'.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to create concern.") }
        }
    }

    fun verifyLedgerIntegrity() {
        viewModelScope.launch {
            val entries = uiState.value.auditLedger
            val report = IntegrityEngine.verifyAuditChain(entries)
            _chainReport.value = report
            val walStatus = walStore.initializeAndVerify()
            val combined = if (report.valid && walStatus.walChainValid && walStatus.mirrorFileValid) {
                "Verified: ${report.verifiedBlocks} ledger blocks + ${walStatus.receipts.size} fsync WAL receipts (${walStatus.totalPreservedCount} lineage records)."
            } else {
                "${report.message} | ${walStatus.verificationMessage}"
            }
            postMessage(combined)
        }
    }

    fun flushWalLineageCheckpoint(anchorToCloudLedger: Boolean = true) {
        viewModelScope.launch {
            val receipt = walStore.recordC2ReceiptAndMirror(
                decision = C2ReceiptDecision.LINEAGE_CHECKPOINT,
                targetId = currentUserId,
                targetLabel = "Full Preserved Lineage Checkpoint",
                platformTrack = "SYSTEM",
                summary = "Zero-loss fsync WAL checkpoint mirroring all gates, flags, endpoints, concerns, audit blocks & Zz[persist] witnesses.",
                snapshot = currentLineageSnapshot(),
                mirrorMode = mirrorModeLabel
            )
            if (anchorToCloudLedger) {
                repository.appendAuditEntry(
                    userId = currentUserId,
                    actionType = AuditActionType.MANIFEST_IMPORTED,
                    targetLabel = "C2 WAL Lineage Checkpoint",
                    platformTrack = "SYSTEM",
                    summary = "Anchored ${receipt.receiptId} (LSN #${receipt.lsn}) • Root ${IntegrityEngine.shortHash(receipt.lineageStateHash)} • ${receipt.preservedRecordCount} records."
                )
            }
            postMessage("Checkpoint ${receipt.receiptId} fsync'd (${receipt.preservedRecordCount} preserved lineage records).")
        }
    }

    fun exportWalBundleJson(onReady: (json: String, sha256: String) -> Unit) {
        viewModelScope.launch {
            val (json, digest) = walStore.exportVerifiableWalBundleJson()
            onReady(json, digest)
            postMessage("Copied verifiable C2 WAL + Lineage Mirror bundle (SHA-256 ${IntegrityEngine.shortHash(digest)}).")
        }
    }

    fun generateSignedWalExport() {
        if (!checkGeofenceAdminAllowed("Signed C2 WAL Export")) return
        viewModelScope.launch {
            _signedExportState.update { it.copy(inProgress = true, verification = null) }
            runCatching {
                walStore.exportSignedWalPayload(
                    fallbackSnapshot = currentLineageSnapshot(),
                    mirrorMode = mirrorModeLabel
                )
            }.onSuccess { result ->
                val selfVerify = SignedWalExporter.verifySignedExportEnvelope(result.signedJsonPretty)
                _signedExportState.value = SignedExportBundle(
                    result = result,
                    verification = selfVerify,
                    inProgress = false
                )
            }.onFailure { err ->
                _signedExportState.update { it.copy(inProgress = false) }
                postMessage(err.localizedMessage ?: "Failed to sign WAL export.")
            }
        }
    }

    fun verifyCurrentSignedWalExport() {
        val current = _signedExportState.value.result ?: return
        val verification = SignedWalExporter.verifySignedExportEnvelope(current.signedJsonPretty)
        _signedExportState.update { it.copy(verification = verification) }
        postMessage(verification.message)
    }

    fun dismissSignedWalExport() {
        _signedExportState.value = SignedExportBundle()
    }

    fun generateGovernanceReport() {
        viewModelScope.launch {
            _governanceExportState.update { it.copy(inProgress = true) }
            runCatching {
                SecurityGovernanceReportExporter.generateReport(uiState.value, currentUserId)
            }.onSuccess { report ->
                _governanceExportState.value = GovernanceExportBundle(result = report, inProgress = false)
                postMessage("Generated Security Governance & Threat JSON Report (${report.threatVectorCount} active vectors).")
            }.onFailure { err ->
                _governanceExportState.update { it.copy(inProgress = false) }
                postMessage("Failed to generate governance report: ${err.localizedMessage}")
            }
        }
    }

    fun dismissGovernanceExport() {
        _governanceExportState.value = GovernanceExportBundle()
    }

    fun notifySignedExportAction(message: String) {
        postMessage(message)
    }

    fun resetMockWorkspace() {
        if (!repository.isOfflineMock) return
        viewModelScope.launch {
            repository.resetOfflineMockData()
                .onSuccess {
                    _chainReport.value = null
                    _dbAgentState.value = DbAgentBundle()
                    _auditAiState.value = AuditAiBundle()
                    postMessage("Offline Mock JSON workspace & local WAL mirror reset to baseline.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Reset failed.") }
        }
    }

    fun logIslandSnapshot(summary: String) {
        viewModelScope.launch {
            val isIsmpPersist = summary.contains("Zz[persist]") || summary.contains("ISMP")
            commitC2Receipt(
                decision = if (isIsmpPersist) C2ReceiptDecision.ISMP_ZZ_PERSIST else C2ReceiptDecision.LINEAGE_CHECKPOINT,
                targetId = if (isIsmpPersist) "ismp_starlight_zz" else "iwar_island_sim",
                targetLabel = if (isIsmpPersist) "ISMP Zz[persist] Starlight" else "iWar Regglippee Island",
                platformTrack = "SYSTEM",
                summary = summary.take(320),
                extraStarlight = if (isIsmpPersist) listOf(summary.take(260)) else emptyList()
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.MANIFEST_IMPORTED,
                targetLabel = if (isIsmpPersist) "ISMP Zz[persist] Lineage" else "Dev Influence Island",
                platformTrack = "SYSTEM",
                summary = summary.take(280)
            ).onSuccess {
                postMessage("Lineage snapshot fsync'd to C2 WAL & sealed into SHA-256 ledger.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to log island snapshot.")
            }
        }
    }

    fun runDbAgentQuery(query: String) {
        val cleanQuery = query.trim().ifBlank { "Audit schema health, referential integrity, and top governance risks." }
        viewModelScope.launch {
            _dbAgentState.update { it.copy(running = true, error = null) }
            val digest = buildCompactWorkspaceDigest(uiState.value)
            aiService.analyzeDatabaseGovernance(cleanQuery, digest)
                .onSuccess { result ->
                    _dbAgentState.value = DbAgentBundle(report = result, running = false, error = null)
                    postMessage("DB Agent analysis complete (${result.verdict.label}).")
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "DB Agent analysis failed."
                    _dbAgentState.update { it.copy(running = false, error = msg) }
                }
        }
    }

    fun clearDbAgentError() {
        _dbAgentState.update { it.copy(error = null) }
    }

    fun sealDbAgentAudit(summary: String) {
        viewModelScope.launch {
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = "db_agent_audit",
                targetLabel = "DB Agent Audit",
                platformTrack = "SYSTEM",
                summary = summary.take(320)
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "DB Agent Audit",
                platformTrack = "SYSTEM",
                summary = summary.take(280)
            ).onSuccess {
                postMessage("DB Agent governance audit sealed into C2 WAL & SHA-256 ledger.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to seal DB Agent audit.")
            }
        }
    }

    fun sealSentinelOrGeofenceAudit(targetLabel: String, summary: String) {
        viewModelScope.launch {
            commitC2Receipt(
                decision = C2ReceiptDecision.LINEAGE_CHECKPOINT,
                targetId = targetLabel.lowercase().replace(" ", "_"),
                targetLabel = targetLabel,
                platformTrack = "ANDROID",
                summary = summary.take(320)
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.MANIFEST_IMPORTED,
                targetLabel = targetLabel,
                platformTrack = "ANDROID",
                summary = summary.take(280)
            ).onSuccess {
                postMessage("$targetLabel attestation sealed to C2 WAL & SHA-256 ledger.")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to seal $targetLabel attestation.")
            }
        }
    }

    fun executeGeofencePerimeterLockdown(zoneName: String, distanceMeters: Double?) {
        val state = uiState.value
        viewModelScope.launch {
            var sealedCount = 0
            var killedCount = 0
            val distText = distanceMeters?.let { "${it.toInt()}m from boundary" } ?: "perimeter boundary"
            val reason = "Geofence Perimeter Lockdown ($zoneName • $distText)"

            state.trustGates.filter { !it.tamperSealed && it.meetsThreshold() }.forEach { gate ->
                repository.updateGateLockState(currentUserId, gate, true, reason).onSuccess {
                    sealedCount += 1
                }
            }
            state.featureFlags.filter { it.enabled && !it.killSwitchActive && it.stageEnum() != FlagStage.LOCKED }.forEach { flag ->
                repository.tripKillSwitch(currentUserId, flag, reason, fileHighConcern = false).onSuccess {
                    killedCount += 1
                }
            }
            repository.createConcern(
                userId = currentUserId,
                title = "Geofence Perimeter Lockdown: $zoneName".take(140),
                summary = "Automated perimeter lockdown sealed $sealedCount TrustGate(s) and halted $killedCount active feature flag(s) at $distText.",
                severity = ConcernSeverity.HIGH,
                track = PlatformTrack.ANDROID,
                linkedEntityId = "geofence_lockdown",
                playbookSteps = listOf(
                    "Confirm operator physical return inside $zoneName perimeter.",
                    "Inspect SHA-256 ledger & C2 WAL receipts sealed during lockdown.",
                    "Selectively restore feature flags from KILLED to DRAFT after verification."
                )
            )
            commitC2Receipt(
                decision = C2ReceiptDecision.KILL_SWITCH,
                targetId = "geofence_perimeter_lockdown",
                targetLabel = zoneName,
                platformTrack = "ANDROID",
                summary = "$reason • Sealed $sealedCount gate(s), halted $killedCount flag(s)."
            )
            GeofenceSentinelBus.markLockdownExecuted()
            postMessage("Perimeter Lockdown complete: sealed $sealedCount gate(s), halted $killedCount flag(s) & fsync'd C2 WAL.")
        }
    }

    fun generateWarRoomScenario() {
        val state = uiState.value
        val digest = buildString {
            append(buildCompactWorkspaceDigest(state))
            val recentDrifts = state.endpointDriftHistory.takeLast(8)
            if (recentDrifts.isNotEmpty()) {
                appendLine("Recent Endpoint Drift Telemetry (${recentDrifts.size} probes):")
                recentDrifts.forEach { s ->
                    appendLine(" - [${s.platformTrack}] ${s.endpointName}: status=${s.status.name}, latency=${s.latencyMs}ms, drift=${s.driftScore}%, http=${s.httpStatus}")
                }
            }
        }
        viewModelScope.launch {
            _warRoomState.update { it.copy(running = true, error = null) }
            aiService.generateWarRoomScenario(digest)
                .onSuccess { scenario ->
                    _warRoomState.value = WarRoomBundle(scenario = scenario, running = false, error = null)
                    postMessage("War-Room AI synthesized '${scenario.title}' (${scenario.targetTrack}).")
                }
                .onFailure { err ->
                    _warRoomState.update {
                        it.copy(running = false, error = err.localizedMessage ?: "War-Room scenario generation failed.")
                    }
                }
        }
    }

    fun clearWarRoomError() {
        _warRoomState.update { it.copy(error = null) }
    }

    fun dismissWarRoomScenario() {
        _warRoomState.update { it.copy(scenario = null, error = null) }
    }

    fun buildWorkspaceSnapshotJson(): Pair<String, String> {
        val s = uiState.value
        val root = org.json.JSONObject().apply {
            put("engine", if (s.isOfflineMock) "OFFLINE_MOCK_JSON" else "FIREBASE_FIRESTORE_NAMED_DB")
            put("userId", currentUserId)
            put("chainValid", s.chainReport?.valid ?: true)
            put("counts", org.json.JSONObject().apply {
                put("trustgates", s.trustGates.size)
                put("feature_flags", s.featureFlags.size)
                put("endpoints", s.endpoints.size)
                put("concerns", s.concerns.size)
                put("audit_ledger", s.auditLedger.size)
            })
            put("trustgates", org.json.JSONArray().apply {
                s.trustGates.forEach { g ->
                    put(org.json.JSONObject().apply {
                        put("id", g.id)
                        put("title", g.title)
                        put("platformTrack", g.platformTrack)
                        put("status", g.status)
                        put("optimalityScore", g.optimalityScore)
                        put("policyThreshold", g.policyThreshold)
                        put("tamperSealed", g.tamperSealed)
                    })
                }
            })
            put("feature_flags", org.json.JSONArray().apply {
                s.featureFlags.forEach { f ->
                    put(org.json.JSONObject().apply {
                        put("id", f.id)
                        put("key", f.key)
                        put("label", f.label)
                        put("platformTrack", f.platformTrack)
                        put("stage", f.stage)
                        put("enabled", f.enabled)
                        put("killSwitchActive", f.killSwitchActive)
                    })
                }
            })
            put("endpoints", org.json.JSONArray().apply {
                s.endpoints.forEach { e ->
                    put(org.json.JSONObject().apply {
                        put("id", e.id)
                        put("name", e.name)
                        put("url", e.url)
                        put("probeStatus", e.probeStatus)
                        put("aiInitVerdict", e.aiInitVerdict)
                        put("baselineSha256", e.baselineSha256)
                    })
                }
            })
            put("concerns", org.json.JSONArray().apply {
                s.concerns.forEach { c ->
                    put(org.json.JSONObject().apply {
                        put("id", c.id)
                        put("title", c.title)
                        put("severity", c.severity)
                        put("status", c.status)
                        put("platformTrack", c.platformTrack)
                        put("completedSteps", c.completedStepIndices.size)
                        put("totalSteps", c.playbookSteps.size)
                    })
                }
            })
            put("audit_ledger_head", s.auditLedger.firstOrNull()?.entryHash ?: "EMPTY")
        }
        val pretty = root.toString(2)
        val digest = IntegrityEngine.sha256Hex(pretty)
        return pretty to digest
    }

    private fun buildCompactWorkspaceDigest(state: TrustAgentUiState): String = buildString {
        appendLine("Engine: ${if (state.isOfflineMock) "Offline Local JSON (Zero API)" else "Cloud Firestore + Local Persistent Cache"}")
        val chainTag = if (state.chainReport?.valid == false) "CHAIN_BROKEN" else "CHAIN_VERIFIED"
        appendLine("Audit Ledger: ${state.auditLedger.size} blocks ($chainTag)")
        appendLine("TrustGates (${state.trustGates.size}):")
        state.trustGates.take(12).forEach { g ->
            appendLine(" - [${g.platformTrack}] ${g.title} | status=${g.status} | score=${g.optimalityScore}/${g.policyThreshold} | sealed=${g.tamperSealed}")
        }
        appendLine("FeatureFlags (${state.featureFlags.size}):")
        state.featureFlags.take(12).forEach { f ->
            appendLine(" - [${f.platformTrack}] ${f.key} (${f.label}) | stage=${f.stage} | enabled=${f.enabled} | killSwitch=${f.killSwitchActive}")
        }
        appendLine("Endpoints (${state.endpoints.size}):")
        state.endpoints.take(10).forEach { e ->
            appendLine(" - [${e.platformTrack}] ${e.name} (${e.url}) | probe=${e.probeStatus} | aiVerdict=${e.aiInitVerdict} | http=${e.lastHttpStatus}")
        }
        appendLine("Concerns (${state.concerns.size}):")
        state.concerns.take(12).forEach { c ->
            appendLine(" - [${c.severity}/${c.status}] ${c.title} (${c.platformTrack}) | steps=${c.completedStepIndices.size}/${c.playbookSteps.size}")
        }
    }

    fun runAuditLogAiAnalysis(scope: AuditTriageScope = AuditTriageScope.ALL_EVENTS) {
        val state = uiState.value
        val (digest, flaggedCount) = buildAuditTelemetryDigest(state, scope = scope)
        auditAiJob?.cancel()
        auditAiJob = viewModelScope.launch {
            _auditAiState.update { it.copy(running = true, error = null) }
            aiService.analyzeAuditLogs(
                scopeLabel = scope.scopeTitle,
                auditTelemetryDigest = digest,
                analyzedLedgerCount = state.auditLedger.size,
                analyzedWalCount = state.walMirrorState.receipts.size,
                flaggedInputCount = flaggedCount
            ).onSuccess { report ->
                _auditAiState.value = AuditAiBundle(report = report, running = false, error = null)
                postMessage("Audit AI triage complete (${report.overallVerdict.label} • Risk ${report.riskScore}/100).")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Audit log AI analysis failed."
                _auditAiState.update { it.copy(running = false, error = msg) }
            }
        }
    }

    fun triageFlaggedLedgerEntry(entry: AuditLedgerEntry) {
        val state = uiState.value
        val focus = buildString {
            appendLine("PRIMARY FLAGGED LEDGER BLOCK:")
            appendLine(" - Block #${entry.sequenceIndex} | action=${entry.actionType} | track=${entry.platformTrack} | target=${entry.targetLabel}")
            appendLine(" - summary=${entry.summary}")
            appendLine(" - entryHash=${IntegrityEngine.shortHash(entry.entryHash)} | prevHash=${IntegrityEngine.shortHash(entry.previousHash)}")
            if (state.chainReport?.brokenSequenceIndex == entry.sequenceIndex) {
                appendLine(" - INTEGRITY ALERT: CHAIN_BROKEN at sequenceIndex=${entry.sequenceIndex}")
            }
        }
        val (digest, flaggedCount) = buildAuditTelemetryDigest(state, focusHeader = focus)
        auditAiJob?.cancel()
        auditAiJob = viewModelScope.launch {
            _auditAiState.update { it.copy(running = true, error = null) }
            aiService.analyzeAuditLogs(
                scopeLabel = "Block #${entry.sequenceIndex}: ${entry.targetLabel}",
                auditTelemetryDigest = digest,
                analyzedLedgerCount = state.auditLedger.size,
                analyzedWalCount = state.walMirrorState.receipts.size,
                flaggedInputCount = maxOf(1, flaggedCount)
            ).onSuccess { report ->
                _auditAiState.value = AuditAiBundle(report = report, running = false, error = null)
                postMessage("Triaged Block #${entry.sequenceIndex} (${report.overallVerdict.label}).")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Ledger event AI triage failed."
                _auditAiState.update { it.copy(running = false, error = msg) }
            }
        }
    }

    fun triageFlaggedWalReceipt(receipt: C2WalReceipt) {
        val state = uiState.value
        val focus = buildString {
            appendLine("PRIMARY FLAGGED C2 WAL RECEIPT:")
            appendLine(" - LSN #${receipt.lsn} (${receipt.receiptId}) | decision=${receipt.decision.name} | track=${receipt.platformTrack} | target=${receipt.targetLabel}")
            appendLine(" - summary=${receipt.summary}")
            appendLine(" - fsyncDurable=${receipt.fsyncDurable} | preservedRecords=${receipt.preservedRecordCount} | sha=${IntegrityEngine.shortHash(receipt.entrySha256)}")
        }
        val (digest, flaggedCount) = buildAuditTelemetryDigest(state, focusHeader = focus)
        auditAiJob?.cancel()
        auditAiJob = viewModelScope.launch {
            _auditAiState.update { it.copy(running = true, error = null) }
            aiService.analyzeAuditLogs(
                scopeLabel = "LSN #${receipt.lsn} (${receipt.receiptId})",
                auditTelemetryDigest = digest,
                analyzedLedgerCount = state.auditLedger.size,
                analyzedWalCount = state.walMirrorState.receipts.size,
                flaggedInputCount = maxOf(1, flaggedCount)
            ).onSuccess { report ->
                _auditAiState.value = AuditAiBundle(report = report, running = false, error = null)
                postMessage("Triaged C2 Receipt LSN #${receipt.lsn} (${report.overallVerdict.label}).")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "C2 receipt AI triage failed."
                _auditAiState.update { it.copy(running = false, error = msg) }
            }
        }
    }

    fun createConcernFromAuditRecommendation(rec: FlaggedEventRecommendation) {
        viewModelScope.launch {
            val severity = enumValueOrDefault(rec.severity, ConcernSeverity.HIGH)
            val track = enumValueOrDefault(rec.platformTrack, PlatformTrack.ANDROID)
            val title = "[${rec.moderationAction}] ${rec.eventTitle}".take(140)
            val summary = "${rec.eventRef}: ${rec.rationale}".take(500)
            repository.createConcern(
                userId = currentUserId,
                title = title,
                summary = summary,
                severity = severity,
                track = track,
                linkedEntityId = rec.eventRef,
                playbookSteps = rec.recommendedSteps.ifEmpty {
                    listOf("Review ${rec.eventRef} and verify SHA-256 chain & C2 WAL integrity.")
                }
            ).onSuccess {
                commitC2Receipt(
                    decision = C2ReceiptDecision.AI_VERDICT,
                    targetId = rec.eventRef,
                    targetLabel = rec.eventTitle,
                    platformTrack = track.name,
                    summary = "Moderated AI Triage filed ${severity.name} concern (${rec.moderationAction}): ${rec.rationale.take(180)}"
                )
                postMessage("Filed ${severity.label} remediation concern for ${rec.eventRef}.")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to create remediation concern.")
            }
        }
    }

    fun quickInstallAuditRecommendation(rec: FlaggedEventRecommendation) {
        if (!checkGeofenceAdminAllowed("Quick Install Mitigation (${rec.eventRef})")) return
        viewModelScope.launch {
            val state = uiState.value
            val outcomeSummary = installMitigationForRecommendation(rec, state)
            val track = enumValueOrDefault(rec.platformTrack, PlatformTrack.ANDROID)
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = rec.eventRef,
                targetLabel = rec.eventTitle,
                platformTrack = track.name,
                summary = outcomeSummary.take(220)
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "Quick-Installed: ${rec.eventTitle}".take(160),
                platformTrack = track.name,
                summary = outcomeSummary.take(280)
            )
            postMessage(outcomeSummary)
        }
    }

    fun quickInstallAllAuditRecommendations() {
        val report = _auditAiState.value.report ?: return
        if (report.flaggedEvents.isEmpty()) {
            postMessage("No flagged events require mitigation installation.")
            return
        }
        if (!checkGeofenceAdminAllowed("Quick Install All Mitigations (${report.flaggedEvents.size})")) return
        viewModelScope.launch {
            val installedActions = mutableListOf<String>()
            report.flaggedEvents.forEach { rec ->
                val state = uiState.value
                installedActions += installMitigationForRecommendation(rec, state)
            }
            val summary = "Quick-installed ${installedActions.size} moderated AI triage mitigations (${report.scopeLabel})."
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = "audit_ai_quick_install_all",
                targetLabel = "Batch AI Triage Mitigation",
                platformTrack = "SYSTEM",
                summary = summary
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "Batch AI Mitigation Installed",
                platformTrack = "SYSTEM",
                summary = summary
            )
            postMessage(summary)
        }
    }

    fun quickInstallSelectedRecommendations(selectedIndices: Set<Int>) {
        val report = _auditAiState.value.report ?: return
        if (selectedIndices.isEmpty() || report.flaggedEvents.isEmpty()) {
            postMessage("No flagged security events selected for quick install.")
            return
        }
        if (!checkGeofenceAdminAllowed("Quick Install Selected Mitigations (${selectedIndices.size})")) return
        viewModelScope.launch {
            val installedActions = mutableListOf<String>()
            report.flaggedEvents.forEachIndexed { idx, rec ->
                if (idx in selectedIndices) {
                    val state = uiState.value
                    installedActions += installMitigationForRecommendation(rec, state)
                }
            }
            val summary = "Quick-installed ${installedActions.size} selected moderated AI triage mitigations (${report.scopeLabel})."
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = "audit_ai_quick_install_selected",
                targetLabel = "Batch Selected AI Mitigation",
                platformTrack = "SYSTEM",
                summary = summary
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "Batch Selected AI Mitigation Installed",
                platformTrack = "SYSTEM",
                summary = summary
            )
            postMessage(summary)
        }
    }

    fun fileConcernsForSelectedRecommendations(selectedIndices: Set<Int>) {
        val report = _auditAiState.value.report ?: return
        if (selectedIndices.isEmpty() || report.flaggedEvents.isEmpty()) {
            postMessage("No flagged security events selected to file concerns.")
            return
        }
        viewModelScope.launch {
            var filedCount = 0
            report.flaggedEvents.forEachIndexed { idx, rec ->
                if (idx in selectedIndices) {
                    val track = enumValueOrDefault(rec.platformTrack, PlatformTrack.ANDROID)
                    val severity = enumValueOrDefault(rec.severity, ConcernSeverity.HIGH)
                    val steps = rec.recommendedSteps.ifEmpty { listOf("Review ${rec.eventRef} security finding.") }
                    repository.createConcern(
                        userId = currentUserId,
                        title = "[BULK TRIAGE] ${rec.eventTitle}".take(140),
                        summary = "${rec.eventRef}: ${rec.rationale}".take(500),
                        severity = severity,
                        track = track,
                        linkedEntityId = rec.eventRef,
                        playbookSteps = steps
                    ).onSuccess {
                        filedCount++
                    }
                }
            }
            val summary = "Filed $filedCount concerns from selected flagged security events."
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = "audit_ai_bulk_file_concerns",
                targetLabel = "Bulk Concern Filing",
                platformTrack = "SYSTEM",
                summary = summary
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "Bulk Concerns Filed",
                platformTrack = "SYSTEM",
                summary = summary
            )
            postMessage(summary)
        }
    }

    private suspend fun installMitigationForRecommendation(
        rec: FlaggedEventRecommendation,
        state: TrustAgentUiState
    ): String {
        val action = rec.moderationAction.uppercase()
        val track = enumValueOrDefault(rec.platformTrack, PlatformTrack.ANDROID)
        val severity = enumValueOrDefault(rec.severity, ConcernSeverity.HIGH)
        val steps = rec.recommendedSteps.ifEmpty {
            listOf("Verify ${rec.eventRef} policy lock and audit SHA-256 chain integrity.")
        }
        val actionsTaken = mutableListOf<String>()

        val matchingFlag = state.featureFlags.firstOrNull { flag ->
            !flag.killSwitchActive && (
                flag.key.equals(rec.eventRef, ignoreCase = true) ||
                    rec.eventTitle.contains(flag.label, ignoreCase = true) ||
                    flag.trackEnum() == track
                )
        }
        val matchingGate = state.trustGates.firstOrNull { gate ->
            !gate.tamperSealed && (
                gate.id.equals(rec.eventRef, ignoreCase = true) ||
                    rec.eventTitle.contains(gate.title, ignoreCase = true) ||
                    gate.trackEnum() == track
                )
        }

        when (action) {
            "QUARANTINE" -> {
                if (matchingFlag != null) {
                    repository.tripKillSwitch(
                        userId = currentUserId,
                        flag = matchingFlag,
                        reason = "Moderated AI Triage Quarantine (${rec.eventRef}): ${rec.rationale.take(120)}",
                        fileHighConcern = false
                    ).onSuccess {
                        actionsTaken += "Killed flag '${matchingFlag.key}'"
                    }
                }
                if (matchingGate != null && matchingGate.meetsThreshold()) {
                    repository.updateGateLockState(
                        userId = currentUserId,
                        gate = matchingGate,
                        seal = true,
                        auditReason = "Quick-installed AI Quarantine seal (${rec.eventRef})"
                    ).onSuccess {
                        actionsTaken += "Sealed '${matchingGate.title}'"
                    }
                }
                repository.createConcern(
                    userId = currentUserId,
                    title = "[INSTALLED: QUARANTINE] ${rec.eventTitle}".take(140),
                    summary = "${rec.eventRef}: ${rec.rationale}".take(500),
                    severity = severity,
                    track = track,
                    linkedEntityId = rec.eventRef,
                    playbookSteps = steps
                ).onSuccess {
                    actionsTaken += "Installed ${steps.size}-step playbook"
                }
            }

            "HOLD_PROMOTION", "REMEDIATE", "MONITOR" -> {
                if (matchingFlag != null && matchingFlag.enabled && matchingFlag.stageEnum() != FlagStage.LOCKED) {
                    repository.updateFeatureFlag(
                        userId = currentUserId,
                        flag = matchingFlag,
                        newStage = FlagStage.DRAFT,
                        enabled = false,
                        killSwitchActive = false,
                        notes = "AI Triage Hold (${rec.eventRef}): ${rec.rationale.take(120)}"
                    ).onSuccess {
                        actionsTaken += "Held flag '${matchingFlag.key}' at DRAFT"
                    }
                }
                if (matchingGate != null && matchingGate.meetsThreshold()) {
                    repository.updateGateLockState(
                        userId = currentUserId,
                        gate = matchingGate,
                        seal = true,
                        auditReason = "Quick-installed AI ${action} policy lock (${rec.eventRef})"
                    ).onSuccess {
                        actionsTaken += "Sealed '${matchingGate.title}'"
                    }
                }
                repository.createConcern(
                    userId = currentUserId,
                    title = "[INSTALLED: $action] ${rec.eventTitle}".take(140),
                    summary = "${rec.eventRef}: ${rec.rationale}".take(500),
                    severity = severity,
                    track = track,
                    linkedEntityId = rec.eventRef,
                    playbookSteps = steps
                ).onSuccess {
                    actionsTaken += "Installed ${steps.size}-step playbook"
                }
            }

            "CLEAR" -> {
                val matchingConcern = state.concerns.firstOrNull { concern ->
                    concern.statusEnum() != ConcernStatus.CLOSED && (
                        concern.linkedEntityId.equals(rec.eventRef, ignoreCase = true) ||
                            concern.trackEnum() == track
                        )
                }
                if (matchingConcern != null) {
                    repository.updateConcernStatus(
                        userId = currentUserId,
                        concern = matchingConcern,
                        newStatus = ConcernStatus.VERIFIED
                    ).onSuccess {
                        actionsTaken += "Verified concern '${matchingConcern.title}'"
                    }
                } else {
                    actionsTaken += "Cleared ${rec.eventRef}"
                }
            }

            else -> {
                repository.createConcern(
                    userId = currentUserId,
                    title = "[INSTALLED: $action] ${rec.eventTitle}".take(140),
                    summary = "${rec.eventRef}: ${rec.rationale}".take(500),
                    severity = severity,
                    track = track,
                    linkedEntityId = rec.eventRef,
                    playbookSteps = steps
                ).onSuccess {
                    actionsTaken += "Installed ${steps.size}-step playbook"
                }
            }
        }

        val detail = if (actionsTaken.isEmpty()) "Applied $action policy record" else actionsTaken.joinToString(" + ")
        return "Quick-installed $action for ${rec.eventRef}: $detail"
    }

    fun sealAuditAiReportToLedger() {
        val report = _auditAiState.value.report ?: return
        viewModelScope.launch {
            val summary = "${report.sourceLabel} [${report.scopeLabel}] • Verdict=${report.overallVerdict.name} • Risk=${report.riskScore}/100 • Flagged=${report.flaggedEvents.size} • ${report.summary}".take(280)
            commitC2Receipt(
                decision = C2ReceiptDecision.AI_VERDICT,
                targetId = "audit_ai_triage",
                targetLabel = "Firebase AI Audit Triage",
                platformTrack = "SYSTEM",
                summary = summary
            )
            repository.appendAuditEntry(
                userId = currentUserId,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = "Firebase AI Audit Triage",
                platformTrack = "SYSTEM",
                summary = summary
            ).onSuccess {
                postMessage("Moderated AI audit triage sealed to C2 WAL & SHA-256 ledger.")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to seal audit AI triage.")
            }
        }
    }

    fun clearAuditAiError() {
        _auditAiState.update { it.copy(error = null) }
    }

    fun dismissAuditAiReport() {
        _auditAiState.update { it.copy(report = null, error = null) }
    }

    private fun buildAuditTelemetryDigest(
        state: TrustAgentUiState,
        focusHeader: String? = null,
        scope: AuditTriageScope = AuditTriageScope.ALL_EVENTS
    ): Pair<String, Int> {
        var flaggedCount = 0
        val wal = state.walMirrorState
        val chainValid = state.chainReport?.valid ?: true
        val walHealthy = wal.walChainValid && wal.mirrorFileValid
        if (!chainValid) flaggedCount += 1
        if (!walHealthy) flaggedCount += 1

        val filteredWal = when (scope) {
            AuditTriageScope.ALL_EVENTS -> wal.receipts
            AuditTriageScope.DRIFT_AND_TAMPER -> wal.receipts.filter {
                it.decision == C2ReceiptDecision.DRIFT_QUARANTINED || it.decision == C2ReceiptDecision.AI_VERDICT
            }.ifEmpty { wal.receipts }
            AuditTriageScope.KILL_SWITCH_AND_UNLOCKS -> wal.receipts.filter {
                it.decision == C2ReceiptDecision.KILL_SWITCH ||
                    it.decision == C2ReceiptDecision.GATE_UNLOCKED ||
                    it.decision == C2ReceiptDecision.TRACK_ROLLBACK
            }.ifEmpty { wal.receipts }
            AuditTriageScope.WAL_CONTINUITY -> wal.receipts
        }

        val filteredLedger = when (scope) {
            AuditTriageScope.ALL_EVENTS -> state.auditLedger
            AuditTriageScope.DRIFT_AND_TAMPER -> state.auditLedger.filter {
                val act = it.actionEnum()
                state.chainReport?.brokenSequenceIndex == it.sequenceIndex ||
                    act == AuditActionType.DRIFT_ALERT ||
                    act == AuditActionType.ENDPOINT_PROBED
            }.ifEmpty { state.auditLedger }
            AuditTriageScope.KILL_SWITCH_AND_UNLOCKS -> state.auditLedger.filter {
                val act = it.actionEnum()
                act == AuditActionType.KILL_SWITCH ||
                    act == AuditActionType.GATE_UNLOCKED ||
                    act == AuditActionType.FLAG_UPDATED
            }.ifEmpty { state.auditLedger }
            AuditTriageScope.WAL_CONTINUITY -> state.auditLedger
        }

        val digest = buildString {
            if (!focusHeader.isNullOrBlank()) {
                appendLine(focusHeader.trim())
                appendLine()
            }
            appendLine("TRIAGE FOCUS: ${scope.scopeTitle}")
            appendLine("INTEGRITY POSTURE:")
            val brokenIdx = state.chainReport?.brokenSequenceIndex
            appendLine(" - SHA-256 Audit Chain: ${if (chainValid) "CHAIN_VERIFIED" else "CHAIN_BROKEN (seq=$brokenIdx)"} (${state.auditLedger.size} blocks)")
            appendLine(" - C2 WAL Journal: ${if (wal.walChainValid) "WAL_OK" else "WAL_BROKEN"} | Mirror: ${if (wal.mirrorFileValid) "MIRROR_OK" else "MIRROR_DRIFT"} | LSN=#${wal.latestLsn} | TornRecovered=${wal.recoveredTornLines}")
            appendLine(" - Active Workspace Posture: ${state.trustGates.count { it.tamperSealed }}/${state.trustGates.size} gates sealed, ${state.featureFlags.count { it.killSwitchActive }} kill-switches active, ${state.endpoints.count { it.probeStatusEnum() == ProbeStatus.DRIFT_DETECTED }} drifted endpoints")
            appendLine()
            appendLine("RECENT C2 WAL RECEIPTS (${filteredWal.size} matched of ${wal.receipts.size} total, showing up to 15):")
            if (filteredWal.isEmpty()) {
                appendLine(" - (No C2 WAL receipts recorded yet)")
            } else {
                filteredWal.take(15).forEach { r ->
                    val isFlagged = r.decision in setOf(
                        C2ReceiptDecision.KILL_SWITCH,
                        C2ReceiptDecision.DRIFT_QUARANTINED,
                        C2ReceiptDecision.GATE_UNLOCKED,
                        C2ReceiptDecision.TRACK_ROLLBACK
                    )
                    if (isFlagged) flaggedCount += 1
                    val prefix = if (isFlagged) "[FLAGGED]" else "[NORMAL]"
                    appendLine(" - $prefix LSN #${r.lsn} (${r.receiptId}) | ${r.decision.name} | ${r.platformTrack} | ${r.targetLabel} | ${r.summary.take(160)}")
                }
            }
            appendLine()
            appendLine("RECENT SHA-256 AUDIT LEDGER BLOCKS (${filteredLedger.size} matched of ${state.auditLedger.size} total, showing up to 18):")
            if (filteredLedger.isEmpty()) {
                appendLine(" - (No SHA-256 audit blocks recorded yet)")
            } else {
                filteredLedger.take(18).forEach { e ->
                    val action = e.actionEnum()
                    val isBroken = state.chainReport?.brokenSequenceIndex == e.sequenceIndex
                    val isFlagged = isBroken || action in setOf(
                        AuditActionType.KILL_SWITCH,
                        AuditActionType.DRIFT_ALERT,
                        AuditActionType.GATE_UNLOCKED
                    )
                    if (isFlagged) flaggedCount += 1
                    val prefix = if (isBroken) "[FLAGGED:CHAIN_BROKEN]" else if (isFlagged) "[FLAGGED]" else "[NORMAL]"
                    appendLine(" - $prefix Block #${e.sequenceIndex} | ${action.name} | ${e.platformTrack} | ${e.targetLabel} | ${e.summary.take(160)}")
                }
            }
        }
        return digest to flaggedCount
    }

    private data class DataStreamsBundle(
        val gates: StreamState<List<TrustGate>>,
        val flags: StreamState<List<FeatureFlagGate>>,
        val endpoints: StreamState<List<ResearchEndpoint>>,
        val concerns: StreamState<List<RemediationConcern>>,
        val ledger: StreamState<List<AuditLedgerEntry>>
    )

    private data class InteractionBundle(
        val filter: PlatformTrack?,
        val chainReport: ChainVerificationReport?,
        val aiState: AiTaskState,
        val probingEndpointId: String?,
        val probeHeaders: Map<String, String>
    )

    private data class SelectionBundle(
        val gateId: String?,
        val endpointId: String?,
        val concernId: String?,
        val snackbar: String?,
        val signedExport: SignedExportBundle
    )

    private data class DbAgentBundle(
        val report: AiTriageResult? = null,
        val running: Boolean = false,
        val error: String? = null
    )

    private data class AuditAiBundle(
        val report: AuditLogTriageReport? = null,
        val running: Boolean = false,
        val error: String? = null
    )

    private data class TelemetryBundle(
        val samples: List<EndpointDriftSample> = emptyList(),
        val sweepRunning: Boolean = false
    )

    private data class WarRoomBundle(
        val scenario: WarRoomScenarioResult? = null,
        val running: Boolean = false,
        val error: String? = null
    )

    private data class AgentsBundle(
        val dbAgent: DbAgentBundle = DbAgentBundle(),
        val auditAi: AuditAiBundle = AuditAiBundle(),
        val telemetry: TelemetryBundle = TelemetryBundle(),
        val warRoom: WarRoomBundle = WarRoomBundle(),
        val govExport: GovernanceExportBundle = GovernanceExportBundle()
    )

    private data class SignedExportBundle(
        val result: SignedWalExportResult? = null,
        val verification: SignedExportVerificationResult? = null,
        val inProgress: Boolean = false
    )

    private data class GovernanceExportBundle(
        val result: SecurityGovernanceReport? = null,
        val inProgress: Boolean = false
    )
}

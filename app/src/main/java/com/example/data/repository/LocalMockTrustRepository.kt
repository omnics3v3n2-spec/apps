package com.example.data.repository

import android.content.Context
import com.example.data.crypto.IntegrityEngine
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
import com.example.data.wal.PersistentWalLineageStore
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Purely local, zero-API repository powered by assets/offline_mock_workspace.json
 * with automatic zero-loss cold-start recovery from PersistentWalLineageStore.
 * Makes zero Firestore, Auth, Gemini, or live network calls.
 */
class LocalMockTrustRepository(
    private val context: Context,
    private val walStore: PersistentWalLineageStore? = null
) : TrustWorkspaceRepository {

    override val isOfflineMock: Boolean = true

    private val _gates = MutableStateFlow<List<TrustGate>>(emptyList())
    private val _flags = MutableStateFlow<List<FeatureFlagGate>>(emptyList())
    private val _endpoints = MutableStateFlow<List<ResearchEndpoint>>(emptyList())
    private val _concerns = MutableStateFlow<List<RemediationConcern>>(emptyList())
    private val _ledger = MutableStateFlow<List<AuditLedgerEntry>>(emptyList())

    init {
        val restored = walStore?.loadPersistedSnapshotBlocking()
        if (restored != null && (restored.gates.isNotEmpty() || restored.auditLedger.isNotEmpty())) {
            _gates.value = restored.gates
            _flags.value = restored.flags
            _endpoints.value = restored.endpoints
            _concerns.value = restored.concerns
            _ledger.value = restored.auditLedger
        } else {
            loadFromBundledJson()
        }
    }

    private fun loadFromBundledJson() {
        val raw = context.applicationContext.assets
            .open("offline_mock_workspace.json")
            .bufferedReader()
            .use { it.readText() }
        val root = JSONObject(raw)
        val now = Timestamp.now()
        val mockUid = "offline_mock_user"

        val gatesJson = root.optJSONArray("trustgates") ?: JSONArray()
        val gatesList = (0 until gatesJson.length()).map { i ->
            val obj = gatesJson.getJSONObject(i)
            TrustGate(
                id = obj.optString("id", "gate_$i"),
                userId = mockUid,
                title = obj.getString("title"),
                description = obj.optString("description", ""),
                platformTrack = obj.optString("platformTrack", PlatformTrack.ANDROID.name),
                status = obj.optString("status", GateStatus.UNLOCKED_REVIEW.name),
                optimalityScore = obj.optLong("optimalityScore", 80L),
                policyThreshold = obj.optLong("policyThreshold", 85L),
                tamperSealed = obj.optBoolean("tamperSealed", false),
                linkedEndpointId = obj.optString("linkedEndpointId", ""),
                createdAt = now,
                updatedAt = now
            )
        }

        val flagsJson = root.optJSONArray("feature_flags") ?: JSONArray()
        val flagsList = (0 until flagsJson.length()).map { i ->
            val obj = flagsJson.getJSONObject(i)
            FeatureFlagGate(
                id = obj.optString("id", "flag_$i"),
                userId = mockUid,
                key = obj.getString("key"),
                label = obj.getString("label"),
                platformTrack = obj.optString("platformTrack", PlatformTrack.ANDROID.name),
                stage = obj.optString("stage", FlagStage.DRAFT.name),
                enabled = obj.optBoolean("enabled", false),
                killSwitchActive = obj.optBoolean("killSwitchActive", false),
                linkedGateId = obj.optString("linkedGateId", ""),
                notes = obj.optString("notes", ""),
                createdAt = now,
                updatedAt = now
            )
        }

        val endpointsJson = root.optJSONArray("endpoints") ?: JSONArray()
        val endpointsList = (0 until endpointsJson.length()).map { i ->
            val obj = endpointsJson.getJSONObject(i)
            ResearchEndpoint(
                id = obj.optString("id", "ep_$i"),
                userId = mockUid,
                name = obj.getString("name"),
                url = obj.getString("url"),
                platformTrack = obj.optString("platformTrack", PlatformTrack.ANDROID.name),
                baselineSha256 = obj.optString("baselineSha256", ""),
                lastObservedSha256 = obj.optString("lastObservedSha256", ""),
                lastHttpStatus = obj.optLong("lastHttpStatus", 0L),
                lastLatencyMs = obj.optLong("lastLatencyMs", 0L),
                probeStatus = obj.optString("probeStatus", ProbeStatus.UNPROBED.name),
                aiInitVerdict = obj.optString("aiInitVerdict", AiInitVerdict.PENDING.name),
                aiInitSummary = obj.optString("aiInitSummary", ""),
                createdAt = now,
                updatedAt = now
            )
        }

        val concernsJson = root.optJSONArray("concerns") ?: JSONArray()
        val concernsList = (0 until concernsJson.length()).map { i ->
            val obj = concernsJson.getJSONObject(i)
            val stepsArr = obj.optJSONArray("playbookSteps") ?: JSONArray()
            val doneArr = obj.optJSONArray("completedStepIndices") ?: JSONArray()
            RemediationConcern(
                id = obj.optString("id", "concern_$i"),
                userId = mockUid,
                title = obj.getString("title"),
                summary = obj.optString("summary", ""),
                severity = obj.optString("severity", ConcernSeverity.MEDIUM.name),
                status = obj.optString("status", ConcernStatus.OPEN.name),
                platformTrack = obj.optString("platformTrack", PlatformTrack.ANDROID.name),
                linkedEntityId = obj.optString("linkedEntityId", ""),
                playbookSteps = (0 until stepsArr.length()).map { stepsArr.getString(it) },
                completedStepIndices = (0 until doneArr.length()).map { doneArr.getLong(it) },
                aiGenerated = obj.optBoolean("aiGenerated", false),
                createdAt = now,
                updatedAt = now
            )
        }

        val seedsJson = root.optJSONArray("audit_ledger_seeds") ?: JSONArray()
        val builtLedger = mutableListOf<AuditLedgerEntry>()
        var prevHash = IntegrityEngine.GENESIS_PREVIOUS_HASH
        for (i in 0 until seedsJson.length()) {
            val obj = seedsJson.getJSONObject(i)
            val seq = obj.optLong("sequenceIndex", i.toLong())
            val actionType = obj.optString("actionType", AuditActionType.GENESIS.name)
            val targetLabel = obj.optString("targetLabel", "TrustAgent")
            val track = obj.optString("platformTrack", "SYSTEM")
            val summary = obj.optString("summary", "")
            val hash = IntegrityEngine.computeAuditHash(seq, prevHash, actionType, targetLabel, track, summary)
            builtLedger.add(
                AuditLedgerEntry(
                    id = obj.optString("id", "ledger_%04d".format(seq)),
                    userId = mockUid,
                    sequenceIndex = seq,
                    actionType = actionType,
                    targetLabel = targetLabel,
                    platformTrack = track,
                    summary = summary,
                    previousHash = prevHash,
                    entryHash = hash,
                    createdAt = now
                )
            )
            prevHash = hash
        }

        _gates.value = gatesList
        _flags.value = flagsList
        _endpoints.value = endpointsList
        _concerns.value = concernsList
        _ledger.value = builtLedger
    }

    override fun observeTrustGates(userId: String): Flow<List<TrustGate>> = _gates.asStateFlow()
    override fun observeFeatureFlags(userId: String): Flow<List<FeatureFlagGate>> = _flags.asStateFlow()
    override fun observeEndpoints(userId: String): Flow<List<ResearchEndpoint>> = _endpoints.asStateFlow()
    override fun observeConcerns(userId: String): Flow<List<RemediationConcern>> = _concerns.asStateFlow()
    override fun observeAuditLedger(userId: String): Flow<List<AuditLedgerEntry>> = _ledger.asStateFlow()

    override suspend fun seedStarterWorkspaceIfEmpty(userId: String): Result<Unit> = Result.success(Unit)

    override suspend fun updateGateLockState(
        userId: String,
        gate: TrustGate,
        seal: Boolean,
        auditReason: String
    ): Result<Unit> {
        if (seal && !gate.meetsThreshold()) {
            return Result.failure(
                IllegalStateException("Policy guardrail blocked seal: optimality ${gate.optimalityScore} < threshold ${gate.policyThreshold}.")
            )
        }
        val newStatus = if (seal) GateStatus.OPTIMAL_LOCKED else GateStatus.UNLOCKED_REVIEW
        _gates.update { list ->
            list.map {
                if (it.id == gate.id) it.copy(status = newStatus.name, tamperSealed = seal, updatedAt = Timestamp.now())
                else it
            }
        }
        appendAuditEntry(
            userId = userId,
            actionType = if (seal) AuditActionType.GATE_LOCKED else AuditActionType.GATE_UNLOCKED,
            targetLabel = gate.title,
            platformTrack = gate.platformTrack,
            summary = auditReason.ifBlank { if (seal) "Sealed trustgate locally." else "Unlocked trustgate locally." }
        )
        return Result.success(Unit)
    }

    override suspend fun updateGateTrackOrScore(
        userId: String,
        gate: TrustGate,
        newTrack: PlatformTrack,
        newScore: Long,
        newStatus: GateStatus,
        tamperSealed: Boolean,
        auditSummary: String
    ): Result<Unit> {
        _gates.update { list ->
            list.map {
                if (it.id == gate.id) {
                    it.copy(
                        platformTrack = newTrack.name,
                        optimalityScore = newScore.coerceIn(0L, 100L),
                        status = newStatus.name,
                        tamperSealed = tamperSealed,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
        }
        appendAuditEntry(userId, AuditActionType.AI_TRIAGE, gate.title, newTrack.name, auditSummary)
        return Result.success(Unit)
    }

    override suspend fun createTrustGate(
        userId: String,
        title: String,
        description: String,
        track: PlatformTrack,
        optimalityScore: Long,
        policyThreshold: Long,
        linkedEndpointId: String
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Gate title cannot be blank."))
        val score = optimalityScore.coerceIn(0L, 100L)
        val threshold = policyThreshold.coerceIn(0L, 100L)
        val status = if (score >= threshold) GateStatus.UNLOCKED_REVIEW else GateStatus.NONOPTIMAL_BLOCKED
        val now = Timestamp.now()
        val gate = TrustGate(
            id = "gate_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            title = cleanTitle,
            description = description.trim().take(1000),
            platformTrack = track.name,
            status = status.name,
            optimalityScore = score,
            policyThreshold = threshold,
            tamperSealed = false,
            linkedEndpointId = linkedEndpointId,
            createdAt = now,
            updatedAt = now
        )
        _gates.update { listOf(gate) + it }
        appendAuditEntry(userId, AuditActionType.GATE_UNLOCKED, cleanTitle, track.name, "Created trustgate ($score/$threshold) in Offline Mock Mode.")
        return Result.success(Unit)
    }

    override suspend fun updateFeatureFlag(
        userId: String,
        flag: FeatureFlagGate,
        newStage: FlagStage,
        enabled: Boolean,
        killSwitchActive: Boolean,
        notes: String
    ): Result<Unit> {
        _flags.update { list ->
            list.map {
                if (it.id == flag.id) {
                    it.copy(
                        stage = newStage.name,
                        enabled = enabled,
                        killSwitchActive = killSwitchActive,
                        notes = notes.take(600),
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
        }
        appendAuditEntry(userId, AuditActionType.FLAG_UPDATED, flag.label, flag.platformTrack, "Stage=${newStage.name}, enabled=$enabled (local JSON state).")
        return Result.success(Unit)
    }

    override suspend fun tripKillSwitch(
        userId: String,
        flag: FeatureFlagGate,
        reason: String,
        fileHighConcern: Boolean
    ): Result<Unit> {
        val cleanReason = reason.trim().ifBlank { "Emergency kill-switch engaged." }
        _flags.update { list ->
            list.map {
                if (it.id == flag.id) {
                    it.copy(
                        stage = FlagStage.KILLED.name,
                        enabled = false,
                        killSwitchActive = true,
                        notes = cleanReason.take(600),
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
        }
        appendAuditEntry(userId, AuditActionType.KILL_SWITCH, flag.label, flag.platformTrack, "EMERGENCY KILL-SWITCH TRIPPED on ${flag.key}: $cleanReason")
        if (fileHighConcern) {
            createConcern(
                userId = userId,
                title = "Kill-Switch Tripped: ${flag.label}".take(140),
                summary = cleanReason,
                severity = ConcernSeverity.HIGH,
                track = flag.trackEnum(),
                linkedEntityId = flag.id,
                playbookSteps = listOf(
                    "Confirm ${flag.key} disabled across ${flag.platformTrack} nodes",
                    "Remediate nonoptimal condition before restoring to DRAFT"
                )
            )
        }
        return Result.success(Unit)
    }

    override suspend fun createFeatureFlag(
        userId: String,
        key: String,
        label: String,
        track: PlatformTrack,
        stage: FlagStage,
        notes: String
    ): Result<Unit> {
        val cleanKey = key.trim().take(100)
        if (cleanKey.isBlank()) return Result.failure(IllegalArgumentException("Flag key cannot be blank."))
        val cleanLabel = label.trim().ifBlank { cleanKey }.take(120)
        val now = Timestamp.now()
        val flag = FeatureFlagGate(
            id = "flag_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            key = cleanKey,
            label = cleanLabel,
            platformTrack = track.name,
            stage = stage.name,
            enabled = stage != FlagStage.DRAFT && stage != FlagStage.KILLED,
            killSwitchActive = stage == FlagStage.KILLED,
            linkedGateId = "",
            notes = notes.trim().take(600),
            createdAt = now,
            updatedAt = now
        )
        _flags.update { listOf(flag) + it }
        appendAuditEntry(userId, AuditActionType.FLAG_UPDATED, cleanLabel, track.name, "Registered feature flag $cleanKey in Offline Mock Mode.")
        return Result.success(Unit)
    }

    override suspend fun recordEndpointProbe(
        userId: String,
        endpoint: ResearchEndpoint,
        baselineSha256: String,
        observedSha256: String,
        httpStatus: Int,
        latencyMs: Long,
        probeStatus: ProbeStatus,
        autoFileDriftConcern: Boolean
    ): Result<Unit> {
        _endpoints.update { list ->
            list.map {
                if (it.id == endpoint.id) {
                    it.copy(
                        baselineSha256 = baselineSha256,
                        lastObservedSha256 = observedSha256,
                        lastHttpStatus = httpStatus.toLong(),
                        lastLatencyMs = latencyMs,
                        probeStatus = probeStatus.name,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
        }
        val action = if (probeStatus == ProbeStatus.DRIFT_DETECTED) AuditActionType.DRIFT_ALERT else AuditActionType.ENDPOINT_PROBED
        appendAuditEntry(
            userId = userId,
            actionType = action,
            targetLabel = endpoint.name,
            platformTrack = endpoint.platformTrack,
            summary = "[Mock Probe] HTTP $httpStatus (${latencyMs}ms) • ${probeStatus.label} • SHA-256 ${IntegrityEngine.shortHash(observedSha256)}"
        )
        if (autoFileDriftConcern && probeStatus == ProbeStatus.DRIFT_DETECTED) {
            createConcern(
                userId = userId,
                title = "SHA-256 Drift: ${endpoint.name}".take(140),
                summary = "Observed local mock digest ${IntegrityEngine.shortHash(observedSha256)} diverged from baseline ${IntegrityEngine.shortHash(baselineSha256)}.",
                severity = ConcernSeverity.CRITICAL,
                track = endpoint.trackEnum(),
                linkedEntityId = endpoint.id,
                playbookSteps = listOf(
                    "Audit drift manifest for ${endpoint.url}",
                    "Execute Moderated AI Init before opening sandbox",
                    "Re-seal SHA-256 baseline after verification"
                )
            )
        }
        return Result.success(Unit)
    }

    override suspend fun recordEndpointAiVerdict(
        userId: String,
        endpoint: ResearchEndpoint,
        verdict: AiInitVerdict,
        summary: String
    ): Result<Unit> {
        _endpoints.update { list ->
            list.map {
                if (it.id == endpoint.id) {
                    it.copy(aiInitVerdict = verdict.name, aiInitSummary = summary.take(1200), updatedAt = Timestamp.now())
                } else it
            }
        }
        appendAuditEntry(userId, AuditActionType.AI_TRIAGE, endpoint.name, endpoint.platformTrack, "Offline Mock AI Init verdict=${verdict.name}: ${summary.take(260)}")
        return Result.success(Unit)
    }

    override suspend fun createEndpoint(
        userId: String,
        name: String,
        url: String,
        track: PlatformTrack
    ): Result<Unit> {
        val cleanName = name.trim().take(120)
        val cleanUrl = url.trim().take(500)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Endpoint name is required."))
        if (!cleanUrl.startsWith("https://")) return Result.failure(IllegalArgumentException("Endpoint URL must start with https://"))
        val now = Timestamp.now()
        val ep = ResearchEndpoint(
            id = "ep_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            name = cleanName,
            url = cleanUrl,
            platformTrack = track.name,
            probeStatus = ProbeStatus.UNPROBED.name,
            aiInitVerdict = AiInitVerdict.PENDING.name,
            aiInitSummary = "Ready for Offline Mock JSON probe and Moderated AI Init.",
            createdAt = now,
            updatedAt = now
        )
        _endpoints.update { listOf(ep) + it }
        appendAuditEntry(userId, AuditActionType.ENDPOINT_PROBED, cleanName, track.name, "Registered HTTPS endpoint $cleanUrl in Offline Mock Mode.")
        return Result.success(Unit)
    }

    override suspend fun toggleConcernStep(
        userId: String,
        concern: RemediationConcern,
        stepIndex: Int
    ): Result<Unit> {
        if (concern.statusEnum() == ConcernStatus.CLOSED) {
            return Result.failure(IllegalStateException("Closed concerns are terminal-locked."))
        }
        _concerns.update { list ->
            list.map { item ->
                if (item.id == concern.id) {
                    val set = item.completedStepIndices.toMutableSet()
                    val idx = stepIndex.toLong()
                    if (!set.add(idx)) set.remove(idx)
                    val sorted = set.sorted()
                    val nextStatus = when {
                        item.playbookSteps.isNotEmpty() && sorted.size >= item.playbookSteps.size -> ConcernStatus.VERIFIED
                        sorted.isNotEmpty() -> ConcernStatus.MITIGATING
                        else -> ConcernStatus.OPEN
                    }
                    item.copy(completedStepIndices = sorted, status = nextStatus.name, updatedAt = Timestamp.now())
                } else item
            }
        }
        return Result.success(Unit)
    }

    override suspend fun appendConcernPlaybook(
        userId: String,
        concern: RemediationConcern,
        newSteps: List<String>,
        aiGenerated: Boolean
    ): Result<Unit> {
        if (concern.statusEnum() == ConcernStatus.CLOSED) {
            return Result.failure(IllegalStateException("Closed concerns are terminal-locked."))
        }
        _concerns.update { list ->
            list.map { item ->
                if (item.id == concern.id) {
                    val merged = (item.playbookSteps + newSteps.map { it.trim() }.filter { it.isNotBlank() }).distinct().take(30)
                    val nextStatus = if (item.statusEnum() == ConcernStatus.OPEN) ConcernStatus.MITIGATING else item.statusEnum()
                    item.copy(playbookSteps = merged, aiGenerated = item.aiGenerated || aiGenerated, status = nextStatus.name, updatedAt = Timestamp.now())
                } else item
            }
        }
        appendAuditEntry(userId, AuditActionType.AI_TRIAGE, concern.title, concern.platformTrack, "Appended ${newSteps.size} playbook step(s) from Offline Mock JSON.")
        return Result.success(Unit)
    }

    override suspend fun updateConcernStatus(
        userId: String,
        concern: RemediationConcern,
        newStatus: ConcernStatus
    ): Result<Unit> {
        if (concern.statusEnum() == ConcernStatus.CLOSED) {
            return Result.failure(IllegalStateException("Closed concerns cannot be reopened."))
        }
        _concerns.update { list ->
            list.map { item ->
                if (item.id == concern.id) item.copy(status = newStatus.name, updatedAt = Timestamp.now())
                else item
            }
        }
        if (newStatus == ConcernStatus.VERIFIED || newStatus == ConcernStatus.CLOSED) {
            appendAuditEntry(userId, AuditActionType.CONCERN_REMEDIATED, concern.title, concern.platformTrack, "Concern transitioned to ${newStatus.name}.")
        }
        return Result.success(Unit)
    }

    override suspend fun createConcern(
        userId: String,
        title: String,
        summary: String,
        severity: ConcernSeverity,
        track: PlatformTrack,
        linkedEntityId: String,
        playbookSteps: List<String>
    ): Result<Unit> {
        val cleanTitle = title.trim().take(140)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Concern title cannot be blank."))
        val now = Timestamp.now()
        val item = RemediationConcern(
            id = "concern_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            title = cleanTitle,
            summary = summary.trim().take(1500),
            severity = severity.name,
            status = ConcernStatus.OPEN.name,
            platformTrack = track.name,
            linkedEntityId = linkedEntityId,
            playbookSteps = playbookSteps.take(30),
            completedStepIndices = emptyList(),
            aiGenerated = false,
            createdAt = now,
            updatedAt = now
        )
        _concerns.update { listOf(item) + it }
        return Result.success(Unit)
    }

    override suspend fun importManifest(
        userId: String,
        manifest: ParsedManifestImport
    ): Result<Unit> {
        val now = Timestamp.now()
        val newGates = manifest.gates.map { it.copy(id = "gate_${UUID.randomUUID().toString().take(8)}", createdAt = now, updatedAt = now) }
        val newFlags = manifest.flags.map { it.copy(id = "flag_${UUID.randomUUID().toString().take(8)}", createdAt = now, updatedAt = now) }
        val newConcerns = manifest.concerns.map { it.copy(id = "concern_${UUID.randomUUID().toString().take(8)}", createdAt = now, updatedAt = now) }
        _gates.update { newGates + it }
        _flags.update { newFlags + it }
        _concerns.update { newConcerns + it }
        appendAuditEntry(
            userId = userId,
            actionType = AuditActionType.MANIFEST_IMPORTED,
            targetLabel = "JSON Governance Manifest",
            platformTrack = "SYSTEM",
            summary = "Materialized ${newGates.size} gates, ${newFlags.size} flags, ${newConcerns.size} concerns locally."
        )
        return Result.success(Unit)
    }

    override suspend fun appendAuditEntry(
        userId: String,
        actionType: AuditActionType,
        targetLabel: String,
        platformTrack: String,
        summary: String
    ): Result<Unit> {
        val current = _ledger.value
        val latest = current.maxByOrNull { it.sequenceIndex }
        val nextSeq = (latest?.sequenceIndex ?: -1L) + 1L
        val prevHash = latest?.entryHash?.ifBlank { IntegrityEngine.GENESIS_PREVIOUS_HASH }
            ?: IntegrityEngine.GENESIS_PREVIOUS_HASH
        val cleanTarget = targetLabel.trim().ifBlank { "TrustAgent" }.take(160)
        val cleanSummary = summary.trim().ifBlank { actionType.label }.take(1000)
        val hash = IntegrityEngine.computeAuditHash(nextSeq, prevHash, actionType.name, cleanTarget, platformTrack, cleanSummary)
        val entry = AuditLedgerEntry(
            id = "ledger_%04d".format(nextSeq),
            userId = userId,
            sequenceIndex = nextSeq,
            actionType = actionType.name,
            targetLabel = cleanTarget,
            platformTrack = platformTrack,
            summary = cleanSummary,
            previousHash = prevHash,
            entryHash = hash,
            createdAt = Timestamp.now()
        )
        _ledger.update { it + entry }
        return Result.success(Unit)
    }

    override suspend fun resetOfflineMockData(): Result<Unit> {
        walStore?.clearAllForReset()
        loadFromBundledJson()
        return Result.success(Unit)
    }
}

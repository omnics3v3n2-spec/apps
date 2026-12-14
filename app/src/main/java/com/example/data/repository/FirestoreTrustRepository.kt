package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.crypto.IntegrityEngine
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "FirestoreTrustRepo"

class FirestoreTrustRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : TrustWorkspaceRepository {

    override val isOfflineMock: Boolean = false

    constructor(context: Context) : this(
        createConfiguredFirestore(context)
    )

    companion object {
        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(dbId)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
                firestore.firestoreSettings = settings
            } catch (e: Exception) {
                Log.d(TAG, "Firestore settings already initialized: ${e.message}")
            }
            return firestore
        }
    }

    private fun requireSignedInUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    private fun <T> observeCollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
        queryBuilder: (Query) -> Query = { it }
    ): Flow<List<T>> = flow {
        val uid = requireSignedInUid(userId)
        val path = "users/$uid/$collectionName"
        val query = queryBuilder(userRoot(uid).collection(collectionName))
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeTrustGates(userId: String): Flow<List<TrustGate>> =
        observeCollection(userId, "trustgates", TrustGate::class.java)

    override fun observeFeatureFlags(userId: String): Flow<List<FeatureFlagGate>> =
        observeCollection(userId, "feature_flags", FeatureFlagGate::class.java)

    override fun observeEndpoints(userId: String): Flow<List<ResearchEndpoint>> =
        observeCollection(userId, "endpoints", ResearchEndpoint::class.java)

    override fun observeConcerns(userId: String): Flow<List<RemediationConcern>> =
        observeCollection(userId, "concerns", RemediationConcern::class.java)

    override fun observeAuditLedger(userId: String): Flow<List<AuditLedgerEntry>> =
        observeCollection(userId, "audit_ledger", AuditLedgerEntry::class.java)

    override suspend fun seedStarterWorkspaceIfEmpty(userId: String): Result<Unit> {
        val basePath = "users/$userId/audit_ledger"
        return try {
            val uid = requireSignedInUid(userId)
            val existingLedger = userRoot(uid).collection("audit_ledger").limit(1).get().await()
            if (!existingLedger.isEmpty) return Result.success(Unit)

            val batch = db.batch()
            val now = FieldValue.serverTimestamp()

            // Seed two confirmed grok.me research endpoints
            val epCloverRef = userRoot(uid).collection("endpoints").document("ep_light_clover")
            batch.set(
                epCloverRef,
                mapOf(
                    "userId" to uid,
                    "name" to "Light Clover Delta Opal",
                    "url" to "https://light-clover-delta-opal.grok.me/",
                    "platformTrack" to PlatformTrack.ANDROID.name,
                    "baselineSha256" to "",
                    "lastObservedSha256" to "",
                    "lastHttpStatus" to 0L,
                    "lastLatencyMs" to 0L,
                    "probeStatus" to ProbeStatus.UNPROBED.name,
                    "aiInitVerdict" to AiInitVerdict.PENDING.name,
                    "aiInitSummary" to "Awaiting live SHA-256 probe and Moderated AI Init.",
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            val epTulipRef = userRoot(uid).collection("endpoints").document("ep_tulip_wind")
            batch.set(
                epTulipRef,
                mapOf(
                    "userId" to uid,
                    "name" to "Tulip Wind Polar Trail",
                    "url" to "https://tulip-wind-polar-trail.grok.me/",
                    "platformTrack" to PlatformTrack.EDGEOS.name,
                    "baselineSha256" to "",
                    "lastObservedSha256" to "",
                    "lastHttpStatus" to 0L,
                    "lastLatencyMs" to 0L,
                    "probeStatus" to ProbeStatus.UNPROBED.name,
                    "aiInitVerdict" to AiInitVerdict.PENDING.name,
                    "aiInitSummary" to "Awaiting live SHA-256 probe and Moderated AI Init.",
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )

            // Seed starter TrustGates spanning Android -> ChromeOS -> EdgeOS -> Servo
            val gates = listOf(
                Triple("gate_android_attest", "Android App Check & Keystore Gate", PlatformTrack.ANDROID) to Triple(95L, 85L, GateStatus.OPTIMAL_LOCKED),
                Triple("gate_chromeos_arc", "ChromeOS ARC++ Bridge Isolation", PlatformTrack.CHROMEOS) to Triple(90L, 85L, GateStatus.OPTIMAL_LOCKED),
                Triple("gate_edgeos_patch", "EdgeOS Telemetry Envelope Policy", PlatformTrack.EDGEOS) to Triple(72L, 85L, GateStatus.NONOPTIMAL_BLOCKED),
                Triple("gate_servo_render", "Servo WebRender Memory Guard", PlatformTrack.SERVO) to Triple(84L, 82L, GateStatus.UNLOCKED_REVIEW)
            )
            gates.forEach { (meta, scores) ->
                val (docId, title, track) = meta
                val (score, threshold, status) = scores
                val sealed = status == GateStatus.OPTIMAL_LOCKED
                batch.set(
                    userRoot(uid).collection("trustgates").document(docId),
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "description" to "Cryptographic governance policy protecting $track runtime transitions and preventing nonoptimal tampering.",
                        "platformTrack" to track.name,
                        "status" to status.name,
                        "optimalityScore" to score,
                        "policyThreshold" to threshold,
                        "tamperSealed" to sealed,
                        "linkedEndpointId" to if (track == PlatformTrack.ANDROID || track == PlatformTrack.CHROMEOS) "ep_light_clover" else "ep_tulip_wind",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }

            // Seed starter Feature Flags
            val flags = listOf(
                listOf("flag_sovereign_seal", "fairchild.sovereign.hash_chain_strict", "Strict Hash-Chain Enforcement", PlatformTrack.ANDROID.name, FlagStage.LOCKED.name, true, "gate_android_attest"),
                listOf("flag_chromeos_rail", "fairchild.chromeos.adaptive_rail_sync", "ChromeOS Dual-Pane Policy Sync", PlatformTrack.CHROMEOS.name, FlagStage.STAGED.name, true, "gate_chromeos_arc"),
                listOf("flag_edgeos_fastpath", "fairchild.edgeos.zero_copy_ingress", "EdgeOS Zero-Copy Ingress Fastpath", PlatformTrack.EDGEOS.name, FlagStage.CANARY.name, true, "gate_edgeos_patch"),
                listOf("flag_servo_gpu_fence", "fairchild.servo.webrender_gpu_fence", "Servo GPU Fence Strict Barrier", PlatformTrack.SERVO.name, FlagStage.DRAFT.name, false, "gate_servo_render")
            )
            flags.forEach { f ->
                batch.set(
                    userRoot(uid).collection("feature_flags").document(f[0] as String),
                    mapOf(
                        "userId" to uid,
                        "key" to (f[1] as String),
                        "label" to (f[2] as String),
                        "platformTrack" to (f[3] as String),
                        "stage" to (f[4] as String),
                        "enabled" to (f[5] as Boolean),
                        "killSwitchActive" to false,
                        "linkedGateId" to (f[6] as String),
                        "notes" to "Initialized in Fairchild patch pipeline.",
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }

            // Seed initial concern
            batch.set(
                userRoot(uid).collection("concerns").document("concern_edge_policy"),
                mapOf(
                    "userId" to uid,
                    "title" to "EdgeOS Optimality Below 85 Threshold",
                    "summary" to "EdgeOS Telemetry Envelope Policy currently scores 72/100. Run Moderated AI Triage or complete remediation steps before sealing.",
                    "severity" to ConcernSeverity.HIGH.name,
                    "status" to ConcernStatus.OPEN.name,
                    "platformTrack" to PlatformTrack.EDGEOS.name,
                    "linkedEntityId" to "gate_edgeos_patch",
                    "playbookSteps" to listOf(
                        "Probe linked Tulip Wind Polar Trail endpoint to seal SHA-256 baseline",
                        "Run Moderated AI Risk Triage on EdgeOS trustgate",
                        "Verify zero-copy ingress kill-switch rollback latency"
                    ),
                    "completedStepIndices" to emptyList<Long>(),
                    "aiGenerated" to false,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )

            // Seed Genesis SHA-256 Audit Block
            val genesisSummary = "Genesis trust anchor sealed for Fairchild Protiot workspace."
            val genesisHash = IntegrityEngine.computeAuditHash(
                sequenceIndex = 0L,
                previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
                actionType = AuditActionType.GENESIS.name,
                targetLabel = "Fairchild Protiot Workspace",
                platformTrack = "SYSTEM",
                summary = genesisSummary
            )
            batch.set(
                userRoot(uid).collection("audit_ledger").document("block_0000"),
                mapOf(
                    "userId" to uid,
                    "sequenceIndex" to 0L,
                    "actionType" to AuditActionType.GENESIS.name,
                    "targetLabel" to "Fairchild Protiot Workspace",
                    "platformTrack" to "SYSTEM",
                    "summary" to genesisSummary,
                    "previousHash" to IntegrityEngine.GENESIS_PREVIOUS_HASH,
                    "entryHash" to genesisHash,
                    "createdAt" to now
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    override suspend fun updateGateLockState(
        userId: String,
        gate: TrustGate,
        seal: Boolean,
        auditReason: String
    ): Result<Unit> {
        val path = "users/$userId/trustgates/${gate.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(gate.id.isNotBlank()) { "Gate ID must not be blank." }
            if (seal && !gate.meetsThreshold()) {
                return Result.failure(
                    IllegalStateException("Policy guardrail blocked seal: optimality ${gate.optimalityScore} < threshold ${gate.policyThreshold}.")
                )
            }
            val newStatus = if (seal) GateStatus.OPTIMAL_LOCKED else GateStatus.UNLOCKED_REVIEW
            userRoot(uid).collection("trustgates").document(gate.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "tamperSealed" to seal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditEntry(
                userId = uid,
                actionType = if (seal) AuditActionType.GATE_LOCKED else AuditActionType.GATE_UNLOCKED,
                targetLabel = gate.title.take(160),
                platformTrack = gate.platformTrack,
                summary = auditReason.ifBlank { if (seal) "Sealed trustgate." else "Audited unlock requested." }.take(1000)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
        val path = "users/$userId/trustgates/${gate.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(gate.id.isNotBlank()) { "Gate ID must not be blank." }
            val boundedScore = newScore.coerceIn(0L, 100L)
            userRoot(uid).collection("trustgates").document(gate.id).update(
                mapOf(
                    "platformTrack" to newTrack.name,
                    "optimalityScore" to boundedScore,
                    "status" to newStatus.name,
                    "tamperSealed" to tamperSealed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = gate.title.take(160),
                platformTrack = newTrack.name,
                summary = auditSummary.take(1000)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
        val path = "users/$userId/trustgates"
        return try {
            val uid = requireSignedInUid(userId)
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Gate title cannot be empty." }
            val score = optimalityScore.coerceIn(0L, 100L)
            val threshold = policyThreshold.coerceIn(0L, 100L)
            val status = if (score >= threshold) GateStatus.UNLOCKED_REVIEW else GateStatus.NONOPTIMAL_BLOCKED
            val docRef = userRoot(uid).collection("trustgates").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "description" to description.trim().take(1000),
                    "platformTrack" to track.name,
                    "status" to status.name,
                    "optimalityScore" to score,
                    "policyThreshold" to threshold,
                    "tamperSealed" to false,
                    "linkedEndpointId" to linkedEndpointId.trim().take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.GATE_UNLOCKED,
                targetLabel = cleanTitle,
                platformTrack = track.name,
                summary = "Created trustgate ($score/$threshold) on ${track.displayName} track."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateFeatureFlag(
        userId: String,
        flag: FeatureFlagGate,
        newStage: FlagStage,
        enabled: Boolean,
        killSwitchActive: Boolean,
        notes: String
    ): Result<Unit> {
        val path = "users/$userId/feature_flags/${flag.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(flag.id.isNotBlank()) { "Feature flag ID must not be blank." }
            userRoot(uid).collection("feature_flags").document(flag.id).update(
                mapOf(
                    "stage" to newStage.name,
                    "enabled" to enabled,
                    "killSwitchActive" to killSwitchActive,
                    "notes" to notes.take(600),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.FLAG_UPDATED,
                targetLabel = flag.label.take(160),
                platformTrack = flag.platformTrack,
                summary = "Stage=${newStage.name}, enabled=$enabled, killSwitch=$killSwitchActive."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun tripKillSwitch(
        userId: String,
        flag: FeatureFlagGate,
        reason: String,
        fileHighConcern: Boolean
    ): Result<Unit> {
        val path = "users/$userId/feature_flags/${flag.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(flag.id.isNotBlank()) { "Feature flag ID must not be blank." }
            val cleanReason = reason.trim().ifBlank { "Emergency kill-switch engaged." }.take(600)
            userRoot(uid).collection("feature_flags").document(flag.id).update(
                mapOf(
                    "stage" to FlagStage.KILLED.name,
                    "enabled" to false,
                    "killSwitchActive" to true,
                    "notes" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.KILL_SWITCH,
                targetLabel = flag.label.take(160),
                platformTrack = flag.platformTrack,
                summary = "EMERGENCY KILL-SWITCH TRIPPED on ${flag.key}: $cleanReason".take(1000)
            )

            if (fileHighConcern) {
                createConcern(
                    userId = uid,
                    title = "Kill-Switch Tripped: ${flag.label}".take(140),
                    summary = cleanReason,
                    severity = ConcernSeverity.HIGH,
                    track = flag.trackEnum(),
                    linkedEntityId = flag.id,
                    playbookSteps = listOf(
                        "Confirm ${flag.key} is disabled across all ${flag.platformTrack} clients",
                        "Root-cause nonoptimal regression before re-enabling in DRAFT stage",
                        "Run Moderated AI Triage and seal linked trustgate"
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun createFeatureFlag(
        userId: String,
        key: String,
        label: String,
        track: PlatformTrack,
        stage: FlagStage,
        notes: String
    ): Result<Unit> {
        val path = "users/$userId/feature_flags"
        return try {
            val uid = requireSignedInUid(userId)
            val cleanKey = key.trim().take(100)
            val cleanLabel = label.trim().ifBlank { cleanKey }.take(120)
            require(cleanKey.isNotBlank()) { "Flag key cannot be empty." }
            val docRef = userRoot(uid).collection("feature_flags").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "key" to cleanKey,
                    "label" to cleanLabel,
                    "platformTrack" to track.name,
                    "stage" to stage.name,
                    "enabled" to (stage != FlagStage.DRAFT && stage != FlagStage.KILLED),
                    "killSwitchActive" to (stage == FlagStage.KILLED),
                    "linkedGateId" to "",
                    "notes" to notes.trim().take(600),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.FLAG_UPDATED,
                targetLabel = cleanLabel,
                platformTrack = track.name,
                summary = "Registered feature flag $cleanKey at stage ${stage.name}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
        val path = "users/$userId/endpoints/${endpoint.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(endpoint.id.isNotBlank()) { "Endpoint ID must not be blank." }
            userRoot(uid).collection("endpoints").document(endpoint.id).update(
                mapOf(
                    "baselineSha256" to baselineSha256.take(128),
                    "lastObservedSha256" to observedSha256.take(128),
                    "lastHttpStatus" to httpStatus.coerceIn(0, 999).toLong(),
                    "lastLatencyMs" to latencyMs.coerceIn(0L, 600_000L),
                    "probeStatus" to probeStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val action = if (probeStatus == ProbeStatus.DRIFT_DETECTED) {
                AuditActionType.DRIFT_ALERT
            } else {
                AuditActionType.ENDPOINT_PROBED
            }
            appendAuditEntry(
                userId = uid,
                actionType = action,
                targetLabel = endpoint.name.take(160),
                platformTrack = endpoint.platformTrack,
                summary = "HTTP $httpStatus (${latencyMs}ms) • ${probeStatus.label} • SHA-256 ${IntegrityEngine.shortHash(observedSha256)}"
            )

            if (autoFileDriftConcern && probeStatus == ProbeStatus.DRIFT_DETECTED) {
                createConcern(
                    userId = uid,
                    title = "SHA-256 Drift: ${endpoint.name}".take(140),
                    summary = "Observed digest ${IntegrityEngine.shortHash(observedSha256)} diverged from baseline ${IntegrityEngine.shortHash(baselineSha256)}.",
                    severity = ConcernSeverity.CRITICAL,
                    track = endpoint.trackEnum(),
                    linkedEntityId = endpoint.id,
                    playbookSteps = listOf(
                        "Inspect response payload and security headers on ${endpoint.url}",
                        "Run Moderated AI Init before opening endpoint in WebView sandbox",
                        "Re-seal baseline SHA-256 only after verifying authentic deployment"
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordEndpointAiVerdict(
        userId: String,
        endpoint: ResearchEndpoint,
        verdict: AiInitVerdict,
        summary: String
    ): Result<Unit> {
        val path = "users/$userId/endpoints/${endpoint.id}"
        return try {
            val uid = requireSignedInUid(userId)
            require(endpoint.id.isNotBlank()) { "Endpoint ID must not be blank." }
            userRoot(uid).collection("endpoints").document(endpoint.id).update(
                mapOf(
                    "aiInitVerdict" to verdict.name,
                    "aiInitSummary" to summary.take(1200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = endpoint.name.take(160),
                platformTrack = endpoint.platformTrack,
                summary = "Moderated AI Init verdict=${verdict.name}: ${summary.take(300)}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun createEndpoint(
        userId: String,
        name: String,
        url: String,
        track: PlatformTrack
    ): Result<Unit> {
        val path = "users/$userId/endpoints"
        return try {
            val uid = requireSignedInUid(userId)
            val cleanName = name.trim().take(120)
            val cleanUrl = url.trim().take(500)
            require(cleanName.isNotBlank()) { "Endpoint name is required." }
            require(cleanUrl.startsWith("https://") && cleanUrl.length >= 10) {
                "Endpoint URL must use HTTPS (e.g., https://...)."
            }
            val docRef = userRoot(uid).collection("endpoints").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "url" to cleanUrl,
                    "platformTrack" to track.name,
                    "baselineSha256" to "",
                    "lastObservedSha256" to "",
                    "lastHttpStatus" to 0L,
                    "lastLatencyMs" to 0L,
                    "probeStatus" to ProbeStatus.UNPROBED.name,
                    "aiInitVerdict" to AiInitVerdict.PENDING.name,
                    "aiInitSummary" to "Awaiting first SHA-256 probe and Moderated AI Init.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.ENDPOINT_PROBED,
                targetLabel = cleanName,
                platformTrack = track.name,
                summary = "Registered HTTPS research endpoint $cleanUrl."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun toggleConcernStep(
        userId: String,
        concern: RemediationConcern,
        stepIndex: Int
    ): Result<Unit> {
        val path = "users/$userId/concerns/${concern.id}"
        return try {
            val uid = requireSignedInUid(userId)
            if (concern.statusEnum() == ConcernStatus.CLOSED) {
                return Result.failure(IllegalStateException("Closed concerns are terminal-locked."))
            }
            val current = concern.completedStepIndices.toMutableSet()
            val idxLong = stepIndex.toLong()
            if (!current.add(idxLong)) current.remove(idxLong)
            val updatedIndices = current.sorted()
            val nextStatus = when {
                concern.playbookSteps.isNotEmpty() && updatedIndices.size >= concern.playbookSteps.size -> ConcernStatus.VERIFIED
                updatedIndices.isNotEmpty() -> ConcernStatus.MITIGATING
                else -> ConcernStatus.OPEN
            }
            userRoot(uid).collection("concerns").document(concern.id).update(
                mapOf(
                    "completedStepIndices" to updatedIndices,
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun appendConcernPlaybook(
        userId: String,
        concern: RemediationConcern,
        newSteps: List<String>,
        aiGenerated: Boolean
    ): Result<Unit> {
        val path = "users/$userId/concerns/${concern.id}"
        return try {
            val uid = requireSignedInUid(userId)
            if (concern.statusEnum() == ConcernStatus.CLOSED) {
                return Result.failure(IllegalStateException("Closed concerns are terminal-locked."))
            }
            val merged = (concern.playbookSteps + newSteps.map { it.trim() }.filter { it.isNotBlank() })
                .distinct()
                .take(30)
            val nextStatus = if (concern.statusEnum() == ConcernStatus.OPEN) ConcernStatus.MITIGATING else concern.statusEnum()
            userRoot(uid).collection("concerns").document(concern.id).update(
                mapOf(
                    "playbookSteps" to merged,
                    "completedStepIndices" to concern.completedStepIndices,
                    "aiGenerated" to (concern.aiGenerated || aiGenerated),
                    "status" to nextStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.AI_TRIAGE,
                targetLabel = concern.title.take(160),
                platformTrack = concern.platformTrack,
                summary = "Appended ${newSteps.size} remediation playbook step(s) (aiGenerated=$aiGenerated)."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateConcernStatus(
        userId: String,
        concern: RemediationConcern,
        newStatus: ConcernStatus
    ): Result<Unit> {
        val path = "users/$userId/concerns/${concern.id}"
        return try {
            val uid = requireSignedInUid(userId)
            if (concern.statusEnum() == ConcernStatus.CLOSED) {
                return Result.failure(IllegalStateException("Closed concerns cannot be reopened."))
            }
            userRoot(uid).collection("concerns").document(concern.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "completedStepIndices" to concern.completedStepIndices,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (newStatus == ConcernStatus.VERIFIED || newStatus == ConcernStatus.CLOSED) {
                appendAuditEntry(
                    userId = uid,
                    actionType = AuditActionType.CONCERN_REMEDIATED,
                    targetLabel = concern.title.take(160),
                    platformTrack = concern.platformTrack,
                    summary = "Concern transitioned to ${newStatus.name} (${concern.completedStepIndices.size}/${concern.playbookSteps.size} steps complete)."
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
        val path = "users/$userId/concerns"
        return try {
            val uid = requireSignedInUid(userId)
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.isNotBlank()) { "Concern title cannot be blank." }
            val docRef = userRoot(uid).collection("concerns").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "summary" to summary.trim().take(1500),
                    "severity" to severity.name,
                    "status" to ConcernStatus.OPEN.name,
                    "platformTrack" to track.name,
                    "linkedEntityId" to linkedEntityId.trim().take(128),
                    "playbookSteps" to playbookSteps.take(30),
                    "completedStepIndices" to emptyList<Long>(),
                    "aiGenerated" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun importManifest(
        userId: String,
        manifest: ParsedManifestImport
    ): Result<Unit> {
        val path = "users/$userId/trustgates"
        return try {
            val uid = requireSignedInUid(userId)
            val batch = db.batch()
            val now = FieldValue.serverTimestamp()

            manifest.gates.forEach { g ->
                val ref = userRoot(uid).collection("trustgates").document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "title" to g.title.take(120),
                        "description" to g.description.take(1000),
                        "platformTrack" to g.platformTrack,
                        "status" to g.status,
                        "optimalityScore" to g.optimalityScore.coerceIn(0L, 100L),
                        "policyThreshold" to g.policyThreshold.coerceIn(0L, 100L),
                        "tamperSealed" to g.tamperSealed,
                        "linkedEndpointId" to g.linkedEndpointId.take(128),
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            manifest.flags.forEach { f ->
                val ref = userRoot(uid).collection("feature_flags").document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "key" to f.key.take(100),
                        "label" to f.label.take(120),
                        "platformTrack" to f.platformTrack,
                        "stage" to f.stage,
                        "enabled" to f.enabled,
                        "killSwitchActive" to f.killSwitchActive,
                        "linkedGateId" to f.linkedGateId.take(128),
                        "notes" to f.notes.take(600),
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            manifest.concerns.forEach { c ->
                val ref = userRoot(uid).collection("concerns").document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "title" to c.title.take(140),
                        "summary" to c.summary.take(1500),
                        "severity" to c.severity,
                        "status" to c.status,
                        "platformTrack" to c.platformTrack,
                        "linkedEntityId" to c.linkedEntityId.take(128),
                        "playbookSteps" to c.playbookSteps.take(30),
                        "completedStepIndices" to emptyList<Long>(),
                        "aiGenerated" to false,
                        "createdAt" to now,
                        "updatedAt" to now
                    )
                )
            }
            batch.commit().await()
            appendAuditEntry(
                userId = uid,
                actionType = AuditActionType.MANIFEST_IMPORTED,
                targetLabel = "JSON Governance Manifest",
                platformTrack = "SYSTEM",
                summary = "Materialized ${manifest.gates.size} gates, ${manifest.flags.size} flags, ${manifest.concerns.size} concerns."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun appendAuditEntry(
        userId: String,
        actionType: AuditActionType,
        targetLabel: String,
        platformTrack: String,
        summary: String
    ): Result<Unit> {
        val path = "users/$userId/audit_ledger"
        return try {
            val uid = requireSignedInUid(userId)
            val allDocs = userRoot(uid).collection("audit_ledger").get().await()
                .toObjects(AuditLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val latest = allDocs.maxByOrNull { it.sequenceIndex }
            val nextSeq = (latest?.sequenceIndex ?: -1L) + 1L
            val prevHash = latest?.entryHash?.ifBlank { IntegrityEngine.GENESIS_PREVIOUS_HASH }
                ?: IntegrityEngine.GENESIS_PREVIOUS_HASH
            val cleanTarget = targetLabel.trim().ifBlank { "TrustAgent" }.take(160)
            val cleanTrack = if (platformTrack in setOf("ANDROID", "CHROMEOS", "EDGEOS", "SERVO", "SYSTEM")) {
                platformTrack
            } else {
                "SYSTEM"
            }
            val cleanSummary = summary.trim().ifBlank { actionType.label }.take(1000)
            val entryHash = IntegrityEngine.computeAuditHash(
                sequenceIndex = nextSeq,
                previousHash = prevHash,
                actionType = actionType.name,
                targetLabel = cleanTarget,
                platformTrack = cleanTrack,
                summary = cleanSummary
            )
            val docId = "block_%04d_%d".format(nextSeq, System.currentTimeMillis() % 10000)
            userRoot(uid).collection("audit_ledger").document(docId).set(
                mapOf(
                    "userId" to uid,
                    "sequenceIndex" to nextSeq,
                    "actionType" to actionType.name,
                    "targetLabel" to cleanTarget,
                    "platformTrack" to cleanTrack,
                    "summary" to cleanSummary,
                    "previousHash" to prevHash,
                    "entryHash" to entryHash,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun resetOfflineMockData(): Result<Unit> = Result.success(Unit)
}

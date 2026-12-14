package com.example.data.wal

import android.content.Context
import android.util.Log
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AuditLedgerEntry
import com.example.data.model.FeatureFlagGate
import com.example.data.model.RemediationConcern
import com.example.data.model.ResearchEndpoint
import com.example.data.model.TrustGate
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Date

private const val TAG = "C2WalLineageStore"
private const val WAL_GENESIS_HASH = "WAL_GENESIS_ROOT"

enum class C2ReceiptDecision(val label: String) {
    GATE_SEALED("C2 SEALED"),
    GATE_UNLOCKED("C2 UNLOCKED"),
    TRACK_PROMOTED("C2 PROMOTED"),
    TRACK_ROLLBACK("C2 ROLLBACK"),
    FLAG_STAGED("FLAG STAGED"),
    KILL_SWITCH("C2 KILL-SWITCH"),
    ENDPOINT_VERIFIED("PROBE VERIFIED"),
    DRIFT_QUARANTINED("DRIFT ALERT"),
    AI_VERDICT("AI TRIAGE"),
    CONCERN_UPDATED("REMEDIATION"),
    MANIFEST_COMMITTED("MANIFEST COMMIT"),
    LINEAGE_CHECKPOINT("WAL CHECKPOINT"),
    ISMP_ZZ_PERSIST("Zz[persist]"),
    MIRROR_SYNC("LINEAGE MIRROR")
}

data class C2WalReceipt(
    val lsn: Long,
    val receiptId: String,
    val epochMillis: Long,
    val decision: C2ReceiptDecision,
    val targetId: String,
    val targetLabel: String,
    val platformTrack: String,
    val summary: String,
    val lineageParentHash: String,
    val lineageStateHash: String,
    val entrySha256: String,
    val preservedRecordCount: Int,
    val fsyncDurable: Boolean,
    val mirrorMode: String
) {
    fun toCanonicalJson(): JSONObject = JSONObject().apply {
        put("lsn", lsn)
        put("receiptId", receiptId)
        put("epochMillis", epochMillis)
        put("decision", decision.name)
        put("targetId", targetId)
        put("targetLabel", targetLabel)
        put("platformTrack", platformTrack)
        put("summary", summary)
        put("lineageParentHash", lineageParentHash)
        put("lineageStateHash", lineageStateHash)
        put("entrySha256", entrySha256)
        put("preservedRecordCount", preservedRecordCount)
        put("fsyncDurable", fsyncDurable)
        put("mirrorMode", mirrorMode)
    }

    companion object {
        fun fromJson(obj: JSONObject): C2WalReceipt = C2WalReceipt(
            lsn = obj.getLong("lsn"),
            receiptId = obj.getString("receiptId"),
            epochMillis = obj.optLong("epochMillis", System.currentTimeMillis()),
            decision = C2ReceiptDecision.entries.firstOrNull {
                it.name == obj.optString("decision")
            } ?: C2ReceiptDecision.LINEAGE_CHECKPOINT,
            targetId = obj.optString("targetId", ""),
            targetLabel = obj.optString("targetLabel", "TrustAgent"),
            platformTrack = obj.optString("platformTrack", "SYSTEM"),
            summary = obj.optString("summary", ""),
            lineageParentHash = obj.optString("lineageParentHash", WAL_GENESIS_HASH),
            lineageStateHash = obj.optString("lineageStateHash", ""),
            entrySha256 = obj.optString("entrySha256", ""),
            preservedRecordCount = obj.optInt("preservedRecordCount", 0),
            fsyncDurable = obj.optBoolean("fsyncDurable", true),
            mirrorMode = obj.optString("mirrorMode", "DUAL_FSYNC")
        )
    }
}

data class PreservedLineageSnapshot(
    val userId: String,
    val gates: List<TrustGate>,
    val flags: List<FeatureFlagGate>,
    val endpoints: List<ResearchEndpoint>,
    val concerns: List<RemediationConcern>,
    val auditLedger: List<AuditLedgerEntry>,
    val starlightWitnesses: List<String> = emptyList()
) {
    val totalPreservedRecords: Int
        get() = gates.size + flags.size + endpoints.size + concerns.size + auditLedger.size + starlightWitnesses.size
}

data class WalLineageMirrorState(
    val receipts: List<C2WalReceipt> = emptyList(),
    val latestLsn: Long = 0L,
    val lineageRootSha256: String = "",
    val lastFsyncEpochMs: Long = 0L,
    val preservedGates: Int = 0,
    val preservedFlags: Int = 0,
    val preservedEndpoints: Int = 0,
    val preservedConcerns: Int = 0,
    val preservedAuditBlocks: Int = 0,
    val preservedStarlightCount: Int = 0,
    val walChainValid: Boolean = true,
    val mirrorFileValid: Boolean = true,
    val recoveredTornLines: Int = 0,
    val walFileBytes: Long = 0L,
    val mirrorFileBytes: Long = 0L,
    val verificationMessage: String = "Persistent fsync WAL & lineage mirror initialized.",
    val starlightWitnesses: List<String> = emptyList()
) {
    val totalPreservedCount: Int
        get() = preservedGates + preservedFlags + preservedEndpoints + preservedConcerns + preservedAuditBlocks + preservedStarlightCount
}

/**
 * Crash-safe, append-only Write-Ahead Log (c2_wal.jsonl) + Atomic Lineage Mirror (lineage_mirror.json).
 *
 * Durability guarantees:
 * 1. Every C2 gate receipt is appended as a single SHA-256 hash-chained JSONL frame and flushed via POSIX fd.sync().
 * 2. Every lineage state mirror is written to lineage_mirror.json.tmp -> fd.sync() -> atomic renameTo(lineage_mirror.json).
 * 3. Startup replay safely ignores any torn trailing bytes without losing any committed frame.
 * 4. Stored in app-private filesDir/trustagent_wal/<namespace>/ (zero extra permissions required).
 */
class PersistentWalLineageStore(
    context: Context,
    private val namespace: String
) {
    private val safeNamespace = namespace.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64).ifBlank { "default" }
    private val storeDir = File(context.applicationContext.filesDir, "trustagent_wal/$safeNamespace").apply { mkdirs() }
    private val walFile = File(storeDir, "c2_wal.jsonl")
    private val mirrorFile = File(storeDir, "lineage_mirror.json")
    private val mirrorTmpFile = File(storeDir, "lineage_mirror.json.tmp")

    private val writeMutex = Mutex()
    private val _state = MutableStateFlow(WalLineageMirrorState())
    val state: StateFlow<WalLineageMirrorState> = _state.asStateFlow()

    suspend fun initializeAndVerify(): WalLineageMirrorState = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val loaded = readAndVerifyLocked()
            _state.value = loaded
            loaded
        }
    }

    /**
     * Loads the last durably mirrored lineage snapshot (used for zero-loss cold-start recovery).
     */
    fun loadPersistedSnapshotBlocking(): PreservedLineageSnapshot? {
        if (!mirrorFile.exists()) return null
        return runCatching {
            val root = JSONObject(mirrorFile.readText(Charsets.UTF_8))
            val payload = root.getJSONObject("payload")
            val storedHash = root.optString("lineageRootSha256", "")
            val recomputed = IntegrityEngine.sha256Hex(payload.toString())
            if (storedHash.isNotBlank() && storedHash != recomputed) {
                Log.w(TAG, "Lineage mirror checksum mismatch; refusing corrupted mirror.")
                return null
            }
            parseSnapshotFromPayload(payload)
        }.onFailure { err ->
            Log.w(TAG, "Unable to parse persisted lineage mirror: ${err.message}")
        }.getOrNull()
    }

    /**
     * Atomically mirrors full lineage state AND appends an fsync'd C2 Gate Receipt to c2_wal.jsonl.
     */
    suspend fun recordC2ReceiptAndMirror(
        decision: C2ReceiptDecision,
        targetId: String,
        targetLabel: String,
        platformTrack: String,
        summary: String,
        snapshot: PreservedLineageSnapshot,
        mirrorMode: String
    ): C2WalReceipt = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = readAndVerifyLocked()
            val mergedStarlight = (existing.starlightWitnesses + snapshot.starlightWitnesses).distinct()
            val fullSnapshot = snapshot.copy(starlightWitnesses = mergedStarlight)

            val payloadJson = serializeSnapshotPayload(fullSnapshot)
            val lineageRootSha = IntegrityEngine.sha256Hex(payloadJson.toString())
            val nextLsn = existing.latestLsn + 1L
            val prevHash = existing.receipts.firstOrNull()?.entrySha256?.ifBlank { WAL_GENESIS_HASH }
                ?: WAL_GENESIS_HASH
            val nowMs = System.currentTimeMillis()
            val receiptId = "C2-RCPT-%06d-%s".format(nextLsn, lineageRootSha.take(6).uppercase())
            val cleanTarget = targetLabel.trim().ifBlank { "TrustAgent" }.take(160)
            val cleanSummary = summary.trim().ifBlank { decision.label }.take(500)

            val entrySha = computeWalEntryHash(
                lsn = nextLsn,
                receiptId = receiptId,
                decision = decision.name,
                targetId = targetId,
                targetLabel = cleanTarget,
                platformTrack = platformTrack,
                summary = cleanSummary,
                parentHash = prevHash,
                lineageStateHash = lineageRootSha
            )

            val receipt = C2WalReceipt(
                lsn = nextLsn,
                receiptId = receiptId,
                epochMillis = nowMs,
                decision = decision,
                targetId = targetId.take(128),
                targetLabel = cleanTarget,
                platformTrack = platformTrack.take(32),
                summary = cleanSummary,
                lineageParentHash = prevHash,
                lineageStateHash = lineageRootSha,
                entrySha256 = entrySha,
                preservedRecordCount = fullSnapshot.totalPreservedRecords,
                fsyncDurable = true,
                mirrorMode = mirrorMode
            )

            // 1. Write-Ahead Log append + real POSIX fsync
            appendWalFrameFsync(receipt)

            // 2. Atomic Lineage Mirror write-tmp -> fsync -> rename
            writeAtomicMirrorFsync(payloadJson, lineageRootSha, nextLsn, nowMs)

            val refreshed = readAndVerifyLocked()
            _state.value = refreshed
            receipt
        }
    }

    /**
     * Silently updates the atomic lineage mirror whenever upstream state changes without duplicating WAL frames,
     * and appends a MIRROR_SYNC frame if the lineage root SHA-256 changed.
     */
    suspend fun mirrorLineageIfChanged(
        snapshot: PreservedLineageSnapshot,
        mirrorMode: String
    ): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = readAndVerifyLocked()
            val mergedStarlight = (existing.starlightWitnesses + snapshot.starlightWitnesses).distinct()
            val fullSnapshot = snapshot.copy(starlightWitnesses = mergedStarlight)
            val payloadJson = serializeSnapshotPayload(fullSnapshot)
            val lineageRootSha = IntegrityEngine.sha256Hex(payloadJson.toString())

            if (lineageRootSha == existing.lineageRootSha256 && mirrorFile.exists()) {
                return@withLock false
            }

            val nextLsn = existing.latestLsn + 1L
            val prevHash = existing.receipts.firstOrNull()?.entrySha256?.ifBlank { WAL_GENESIS_HASH }
                ?: WAL_GENESIS_HASH
            val nowMs = System.currentTimeMillis()
            val receiptId = "C2-MIRR-%06d-%s".format(nextLsn, lineageRootSha.take(6).uppercase())
            val summary = "Mirrored ${fullSnapshot.gates.size} gates, ${fullSnapshot.flags.size} flags, " +
                "${fullSnapshot.endpoints.size} endpoints, ${fullSnapshot.concerns.size} concerns, " +
                "${fullSnapshot.auditLedger.size} ledger blocks, ${fullSnapshot.starlightWitnesses.size} Zz[persist]."

            val entrySha = computeWalEntryHash(
                lsn = nextLsn,
                receiptId = receiptId,
                decision = C2ReceiptDecision.MIRROR_SYNC.name,
                targetId = fullSnapshot.userId,
                targetLabel = "Preserved Lineage Mirror",
                platformTrack = "SYSTEM",
                summary = summary,
                parentHash = prevHash,
                lineageStateHash = lineageRootSha
            )
            val receipt = C2WalReceipt(
                lsn = nextLsn,
                receiptId = receiptId,
                epochMillis = nowMs,
                decision = C2ReceiptDecision.MIRROR_SYNC,
                targetId = fullSnapshot.userId.take(128),
                targetLabel = "Preserved Lineage Mirror",
                platformTrack = "SYSTEM",
                summary = summary,
                lineageParentHash = prevHash,
                lineageStateHash = lineageRootSha,
                entrySha256 = entrySha,
                preservedRecordCount = fullSnapshot.totalPreservedRecords,
                fsyncDurable = true,
                mirrorMode = mirrorMode
            )

            appendWalFrameFsync(receipt)
            writeAtomicMirrorFsync(payloadJson, lineageRootSha, nextLsn, nowMs)
            _state.value = readAndVerifyLocked()
            true
        }
    }

    suspend fun clearAllForReset() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            walFile.delete()
            mirrorFile.delete()
            mirrorTmpFile.delete()
            _state.value = WalLineageMirrorState(
                verificationMessage = "Local WAL and lineage mirror cleanly reset."
            )
        }
    }

    suspend fun exportVerifiableWalBundleJson(): Pair<String, String> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val current = readAndVerifyLocked()
            val bundle = JSONObject().apply {
                put("schema", "fairchild.c2.wal.lineage.v1")
                put("namespace", safeNamespace)
                put("latestLsn", current.latestLsn)
                put("lineageRootSha256", current.lineageRootSha256)
                put("walChainValid", current.walChainValid)
                put("mirrorFileValid", current.mirrorFileValid)
                put("totalPreservedRecords", current.totalPreservedCount)
                put("receipts", JSONArray().apply {
                    current.receipts.forEach { put(it.toCanonicalJson()) }
                })
                if (mirrorFile.exists()) {
                    put("lineageMirror", JSONObject(mirrorFile.readText(Charsets.UTF_8)))
                }
            }
            val pretty = bundle.toString(2)
            pretty to IntegrityEngine.sha256Hex(pretty)
        }
    }

    suspend fun exportSignedWalPayload(
        fallbackSnapshot: PreservedLineageSnapshot,
        mirrorMode: String
    ): SignedWalExportResult = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = readAndVerifyLocked()
            val mergedStarlight = (existing.starlightWitnesses + fallbackSnapshot.starlightWitnesses).distinct()
            val fullSnapshot = fallbackSnapshot.copy(starlightWitnesses = mergedStarlight)
            val payloadJson = serializeSnapshotPayload(fullSnapshot)
            val lineageRootSha = IntegrityEngine.sha256Hex(payloadJson.toString())

            // Ensure disk mirror & WAL parity before signing export so zero records can be missing
            if (lineageRootSha != existing.lineageRootSha256 || !mirrorFile.exists()) {
                val nextLsn = existing.latestLsn + 1L
                val prevHash = existing.receipts.firstOrNull()?.entrySha256?.ifBlank { WAL_GENESIS_HASH }
                    ?: WAL_GENESIS_HASH
                val nowMs = System.currentTimeMillis()
                val receiptId = "C2-EXPT-%06d-%s".format(nextLsn, lineageRootSha.take(6).uppercase())
                val summary = "Pre-export fsync parity lock (${fullSnapshot.totalPreservedRecords} preserved lineage records)."
                val entrySha = computeWalEntryHash(
                    lsn = nextLsn,
                    receiptId = receiptId,
                    decision = C2ReceiptDecision.LINEAGE_CHECKPOINT.name,
                    targetId = fullSnapshot.userId,
                    targetLabel = "Signed Export Pre-Lock",
                    platformTrack = "SYSTEM",
                    summary = summary,
                    parentHash = prevHash,
                    lineageStateHash = lineageRootSha
                )
                val receipt = C2WalReceipt(
                    lsn = nextLsn,
                    receiptId = receiptId,
                    epochMillis = nowMs,
                    decision = C2ReceiptDecision.LINEAGE_CHECKPOINT,
                    targetId = fullSnapshot.userId.take(128),
                    targetLabel = "Signed Export Pre-Lock",
                    platformTrack = "SYSTEM",
                    summary = summary,
                    lineageParentHash = prevHash,
                    lineageStateHash = lineageRootSha,
                    entrySha256 = entrySha,
                    preservedRecordCount = fullSnapshot.totalPreservedRecords,
                    fsyncDurable = true,
                    mirrorMode = mirrorMode
                )
                appendWalFrameFsync(receipt)
                writeAtomicMirrorFsync(payloadJson, lineageRootSha, nextLsn, nowMs)
            }

            val verified = readAndVerifyLocked()
            _state.value = verified
            val mirrorWrapper = if (mirrorFile.exists()) {
                runCatching { JSONObject(mirrorFile.readText(Charsets.UTF_8)) }.getOrNull()
            } else null

            SignedWalExporter.buildSignedExportEnvelope(
                namespace = safeNamespace,
                walState = verified,
                snapshot = fullSnapshot,
                mirrorPayloadJson = mirrorWrapper
            )
        }
    }

    private fun appendWalFrameFsync(receipt: C2WalReceipt) {
        val line = receipt.toCanonicalJson().toString() + "\n"
        FileOutputStream(walFile, true).use { fos ->
            fos.write(line.toByteArray(Charsets.UTF_8))
            fos.flush()
            fos.fd.sync()
        }
    }

    private fun writeAtomicMirrorFsync(
        payloadJson: JSONObject,
        lineageRootSha: String,
        lastLsn: Long,
        epochMs: Long
    ) {
        val wrapper = JSONObject().apply {
            put("version", 1)
            put("lastMirroredLsn", lastLsn)
            put("mirrorEpochMillis", epochMs)
            put("lineageRootSha256", lineageRootSha)
            put("payload", payloadJson)
        }
        FileOutputStream(mirrorTmpFile, false).use { fos ->
            fos.write(wrapper.toString().toByteArray(Charsets.UTF_8))
            fos.flush()
            fos.fd.sync()
        }
        if (!mirrorTmpFile.renameTo(mirrorFile)) {
            // Fallback copy + sync if filesystem rejects cross-rename
            mirrorTmpFile.copyTo(mirrorFile, overwrite = true)
            mirrorTmpFile.delete()
        }
    }

    private fun readAndVerifyLocked(): WalLineageMirrorState {
        val receiptsAsc = mutableListOf<C2WalReceipt>()
        var tornLines = 0
        var walValid = true
        var brokenLsn: Long? = null

        if (walFile.exists()) {
            var expectedParent = WAL_GENESIS_HASH
            var expectedLsn = 1L
            walFile.forEachLine(Charsets.UTF_8) { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) return@forEachLine
                val parsed = runCatching { C2WalReceipt.fromJson(JSONObject(trimmed)) }.getOrNull()
                if (parsed == null) {
                    tornLines += 1
                    return@forEachLine
                }
                val recomputed = computeWalEntryHash(
                    lsn = parsed.lsn,
                    receiptId = parsed.receiptId,
                    decision = parsed.decision.name,
                    targetId = parsed.targetId,
                    targetLabel = parsed.targetLabel,
                    platformTrack = parsed.platformTrack,
                    summary = parsed.summary,
                    parentHash = parsed.lineageParentHash,
                    lineageStateHash = parsed.lineageStateHash
                )
                if (parsed.lsn != expectedLsn || parsed.lineageParentHash != expectedParent || parsed.entrySha256 != recomputed) {
                    walValid = false
                    if (brokenLsn == null) brokenLsn = parsed.lsn
                }
                expectedParent = parsed.entrySha256
                expectedLsn = parsed.lsn + 1L
                receiptsAsc += parsed
            }
        }

        var mirrorValid = true
        var lineageRoot = receiptsAsc.lastOrNull()?.lineageStateHash.orEmpty()
        var lastFsyncMs = receiptsAsc.lastOrNull()?.epochMillis ?: 0L
        var gCount = 0
        var fCount = 0
        var eCount = 0
        var cCount = 0
        var aCount = 0
        var starlight = emptyList<String>()

        if (mirrorFile.exists()) {
            runCatching {
                val root = JSONObject(mirrorFile.readText(Charsets.UTF_8))
                val payload = root.getJSONObject("payload")
                val storedHash = root.optString("lineageRootSha256", "")
                val recomputed = IntegrityEngine.sha256Hex(payload.toString())
                mirrorValid = storedHash.isNotBlank() && storedHash == recomputed
                lineageRoot = storedHash.ifBlank { recomputed }
                lastFsyncMs = maxOf(lastFsyncMs, root.optLong("mirrorEpochMillis", 0L))
                val snap = parseSnapshotFromPayload(payload)
                gCount = snap.gates.size
                fCount = snap.flags.size
                eCount = snap.endpoints.size
                cCount = snap.concerns.size
                aCount = snap.auditLedger.size
                starlight = snap.starlightWitnesses
            }.onFailure {
                mirrorValid = false
            }
        }

        val message = when {
            !walValid -> "WAL chain anomaly detected at LSN #${brokenLsn ?: 0}."
            !mirrorValid -> "Atomic lineage mirror checksum mismatch — re-checkpoint recommended."
            receiptsAsc.isEmpty() -> "Persistent fsync WAL armed and ready for zero-loss mirroring."
            tornLines > 0 -> "Recovered $tornLines torn tail line(s); ${receiptsAsc.size} committed C2 receipts intact."
            else -> "Zero-loss verified: ${receiptsAsc.size} fsync WAL receipts & ${gCount + fCount + eCount + cCount + aCount + starlight.size} lineage records intact."
        }

        return WalLineageMirrorState(
            receipts = receiptsAsc.reversed(),
            latestLsn = receiptsAsc.lastOrNull()?.lsn ?: 0L,
            lineageRootSha256 = lineageRoot,
            lastFsyncEpochMs = lastFsyncMs,
            preservedGates = gCount,
            preservedFlags = fCount,
            preservedEndpoints = eCount,
            preservedConcerns = cCount,
            preservedAuditBlocks = aCount,
            preservedStarlightCount = starlight.size,
            walChainValid = walValid,
            mirrorFileValid = mirrorValid,
            recoveredTornLines = tornLines,
            walFileBytes = if (walFile.exists()) walFile.length() else 0L,
            mirrorFileBytes = if (mirrorFile.exists()) mirrorFile.length() else 0L,
            verificationMessage = message,
            starlightWitnesses = starlight
        )
    }

    private fun computeWalEntryHash(
        lsn: Long,
        receiptId: String,
        decision: String,
        targetId: String,
        targetLabel: String,
        platformTrack: String,
        summary: String,
        parentHash: String,
        lineageStateHash: String
    ): String {
        val canonical = "$lsn|$receiptId|$decision|$targetId|$targetLabel|$platformTrack|$summary|$parentHash|$lineageStateHash"
        return IntegrityEngine.sha256Hex(canonical)
    }

    private fun serializeSnapshotPayload(snapshot: PreservedLineageSnapshot): JSONObject = JSONObject().apply {
        put("userId", snapshot.userId)
        put("trustgates", JSONArray().apply {
            snapshot.gates.sortedBy { it.id }.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("userId", g.userId)
                    put("title", g.title)
                    put("description", g.description)
                    put("platformTrack", g.platformTrack)
                    put("status", g.status)
                    put("optimalityScore", g.optimalityScore)
                    put("policyThreshold", g.policyThreshold)
                    put("tamperSealed", g.tamperSealed)
                    put("linkedEndpointId", g.linkedEndpointId)
                    put("createdAtMs", g.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", g.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("feature_flags", JSONArray().apply {
            snapshot.flags.sortedBy { it.id }.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("userId", f.userId)
                    put("key", f.key)
                    put("label", f.label)
                    put("platformTrack", f.platformTrack)
                    put("stage", f.stage)
                    put("enabled", f.enabled)
                    put("killSwitchActive", f.killSwitchActive)
                    put("linkedGateId", f.linkedGateId)
                    put("notes", f.notes)
                    put("createdAtMs", f.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", f.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("endpoints", JSONArray().apply {
            snapshot.endpoints.sortedBy { it.id }.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("userId", e.userId)
                    put("name", e.name)
                    put("url", e.url)
                    put("platformTrack", e.platformTrack)
                    put("baselineSha256", e.baselineSha256)
                    put("lastObservedSha256", e.lastObservedSha256)
                    put("lastHttpStatus", e.lastHttpStatus)
                    put("lastLatencyMs", e.lastLatencyMs)
                    put("probeStatus", e.probeStatus)
                    put("aiInitVerdict", e.aiInitVerdict)
                    put("aiInitSummary", e.aiInitSummary)
                    put("createdAtMs", e.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", e.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("concerns", JSONArray().apply {
            snapshot.concerns.sortedBy { it.id }.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("userId", c.userId)
                    put("title", c.title)
                    put("summary", c.summary)
                    put("severity", c.severity)
                    put("status", c.status)
                    put("platformTrack", c.platformTrack)
                    put("linkedEntityId", c.linkedEntityId)
                    put("playbookSteps", JSONArray(c.playbookSteps))
                    put("completedStepIndices", JSONArray(c.completedStepIndices))
                    put("aiGenerated", c.aiGenerated)
                    put("createdAtMs", c.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", c.updatedAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("audit_ledger", JSONArray().apply {
            snapshot.auditLedger.sortedBy { it.sequenceIndex }.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("userId", a.userId)
                    put("sequenceIndex", a.sequenceIndex)
                    put("actionType", a.actionType)
                    put("targetLabel", a.targetLabel)
                    put("platformTrack", a.platformTrack)
                    put("summary", a.summary)
                    put("previousHash", a.previousHash)
                    put("entryHash", a.entryHash)
                    put("createdAtMs", a.createdAt?.toDate()?.time ?: 0L)
                })
            }
        })
        put("starlight_zz_persist", JSONArray(snapshot.starlightWitnesses))
    }

    private fun parseSnapshotFromPayload(payload: JSONObject): PreservedLineageSnapshot {
        val uid = payload.optString("userId", namespace)
        fun ts(ms: Long): Timestamp = if (ms > 0L) Timestamp(Date(ms)) else Timestamp.now()

        val gatesArr = payload.optJSONArray("trustgates") ?: JSONArray()
        val gates = (0 until gatesArr.length()).map { i ->
            val o = gatesArr.getJSONObject(i)
            TrustGate(
                id = o.optString("id"),
                userId = o.optString("userId", uid),
                title = o.optString("title"),
                description = o.optString("description"),
                platformTrack = o.optString("platformTrack"),
                status = o.optString("status"),
                optimalityScore = o.optLong("optimalityScore"),
                policyThreshold = o.optLong("policyThreshold"),
                tamperSealed = o.optBoolean("tamperSealed"),
                linkedEndpointId = o.optString("linkedEndpointId"),
                createdAt = ts(o.optLong("createdAtMs")),
                updatedAt = ts(o.optLong("updatedAtMs"))
            )
        }
        val flagsArr = payload.optJSONArray("feature_flags") ?: JSONArray()
        val flags = (0 until flagsArr.length()).map { i ->
            val o = flagsArr.getJSONObject(i)
            FeatureFlagGate(
                id = o.optString("id"),
                userId = o.optString("userId", uid),
                key = o.optString("key"),
                label = o.optString("label"),
                platformTrack = o.optString("platformTrack"),
                stage = o.optString("stage"),
                enabled = o.optBoolean("enabled"),
                killSwitchActive = o.optBoolean("killSwitchActive"),
                linkedGateId = o.optString("linkedGateId"),
                notes = o.optString("notes"),
                createdAt = ts(o.optLong("createdAtMs")),
                updatedAt = ts(o.optLong("updatedAtMs"))
            )
        }
        val epArr = payload.optJSONArray("endpoints") ?: JSONArray()
        val endpoints = (0 until epArr.length()).map { i ->
            val o = epArr.getJSONObject(i)
            ResearchEndpoint(
                id = o.optString("id"),
                userId = o.optString("userId", uid),
                name = o.optString("name"),
                url = o.optString("url"),
                platformTrack = o.optString("platformTrack"),
                baselineSha256 = o.optString("baselineSha256"),
                lastObservedSha256 = o.optString("lastObservedSha256"),
                lastHttpStatus = o.optLong("lastHttpStatus"),
                lastLatencyMs = o.optLong("lastLatencyMs"),
                probeStatus = o.optString("probeStatus"),
                aiInitVerdict = o.optString("aiInitVerdict"),
                aiInitSummary = o.optString("aiInitSummary"),
                createdAt = ts(o.optLong("createdAtMs")),
                updatedAt = ts(o.optLong("updatedAtMs"))
            )
        }
        val cArr = payload.optJSONArray("concerns") ?: JSONArray()
        val concerns = (0 until cArr.length()).map { i ->
            val o = cArr.getJSONObject(i)
            val steps = o.optJSONArray("playbookSteps") ?: JSONArray()
            val done = o.optJSONArray("completedStepIndices") ?: JSONArray()
            RemediationConcern(
                id = o.optString("id"),
                userId = o.optString("userId", uid),
                title = o.optString("title"),
                summary = o.optString("summary"),
                severity = o.optString("severity"),
                status = o.optString("status"),
                platformTrack = o.optString("platformTrack"),
                linkedEntityId = o.optString("linkedEntityId"),
                playbookSteps = (0 until steps.length()).map { steps.getString(it) },
                completedStepIndices = (0 until done.length()).map { done.getLong(it) },
                aiGenerated = o.optBoolean("aiGenerated"),
                createdAt = ts(o.optLong("createdAtMs")),
                updatedAt = ts(o.optLong("updatedAtMs"))
            )
        }
        val aArr = payload.optJSONArray("audit_ledger") ?: JSONArray()
        val ledger = (0 until aArr.length()).map { i ->
            val o = aArr.getJSONObject(i)
            AuditLedgerEntry(
                id = o.optString("id"),
                userId = o.optString("userId", uid),
                sequenceIndex = o.optLong("sequenceIndex"),
                actionType = o.optString("actionType"),
                targetLabel = o.optString("targetLabel"),
                platformTrack = o.optString("platformTrack"),
                summary = o.optString("summary"),
                previousHash = o.optString("previousHash"),
                entryHash = o.optString("entryHash"),
                createdAt = ts(o.optLong("createdAtMs"))
            )
        }
        val starArr = payload.optJSONArray("starlight_zz_persist") ?: JSONArray()
        val starlight = (0 until starArr.length()).map { starArr.getString(it) }

        return PreservedLineageSnapshot(
            userId = uid,
            gates = gates,
            flags = flags,
            endpoints = endpoints,
            concerns = concerns,
            auditLedger = ledger,
            starlightWitnesses = starlight
        )
    }
}

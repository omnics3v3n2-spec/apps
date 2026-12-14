package com.example.data.crypto

import com.example.data.model.AuditLedgerEntry
import com.example.data.model.ChainVerificationReport
import com.example.data.model.ConcernSeverity
import com.example.data.model.ConcernStatus
import com.example.data.model.FeatureFlagGate
import com.example.data.model.FlagStage
import com.example.data.model.GateStatus
import com.example.data.model.ParsedManifestImport
import com.example.data.model.PlatformTrack
import com.example.data.model.RemediationConcern
import com.example.data.model.TrustGate
import com.example.data.model.enumValueOrDefault
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

object IntegrityEngine {
    const val GENESIS_PREVIOUS_HASH = "GENESIS_ROOT"

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                append("%02x".format(b))
            }
        }
    }

    fun sha256Hex(input: String): String = sha256Hex(input.toByteArray(Charsets.UTF_8))

    fun computeAuditHash(
        sequenceIndex: Long,
        previousHash: String,
        actionType: String,
        targetLabel: String,
        platformTrack: String,
        summary: String
    ): String {
        val canonical = "$sequenceIndex|$previousHash|$actionType|$targetLabel|$platformTrack|$summary"
        return sha256Hex(canonical)
    }

    fun verifyAuditChain(entries: List<AuditLedgerEntry>): ChainVerificationReport {
        if (entries.isEmpty()) {
            return ChainVerificationReport(
                valid = true,
                verifiedBlocks = 0,
                message = "Ledger awaiting genesis block."
            )
        }
        val sorted = entries.sortedBy { it.sequenceIndex }
        var expectedPrev = GENESIS_PREVIOUS_HASH
        for ((idx, block) in sorted.withIndex()) {
            val expectedSeq = idx.toLong()
            if (block.sequenceIndex != expectedSeq) {
                return ChainVerificationReport(
                    valid = false,
                    verifiedBlocks = idx,
                    brokenSequenceIndex = block.sequenceIndex,
                    message = "Sequence gap at block #${block.sequenceIndex} (expected #$expectedSeq)."
                )
            }
            if (block.previousHash != expectedPrev) {
                return ChainVerificationReport(
                    valid = false,
                    verifiedBlocks = idx,
                    brokenSequenceIndex = block.sequenceIndex,
                    message = "Broken previousHash link at block #${block.sequenceIndex}."
                )
            }
            val recomputed = computeAuditHash(
                sequenceIndex = block.sequenceIndex,
                previousHash = block.previousHash,
                actionType = block.actionType,
                targetLabel = block.targetLabel,
                platformTrack = block.platformTrack,
                summary = block.summary
            )
            if (block.entryHash != recomputed) {
                return ChainVerificationReport(
                    valid = false,
                    verifiedBlocks = idx,
                    brokenSequenceIndex = block.sequenceIndex,
                    message = "SHA-256 tamper mismatch at block #${block.sequenceIndex}."
                )
            }
            expectedPrev = block.entryHash
        }
        return ChainVerificationReport(
            valid = true,
            verifiedBlocks = sorted.size,
            message = "All ${sorted.size} blocks cryptographically verified from Genesis."
        )
    }

    fun shortHash(hash: String): String {
        if (hash.length <= 16) return hash
        return "${hash.take(10)}…${hash.takeLast(6)}"
    }

    fun parseManifestJson(rawJson: String, userId: String): Result<ParsedManifestImport> = runCatching {
        val root = JSONObject(rawJson.trim())
        val gates = mutableListOf<TrustGate>()
        val flags = mutableListOf<FeatureFlagGate>()
        val concerns = mutableListOf<RemediationConcern>()

        val gatesArr = root.optJSONArray("trustgates") ?: root.optJSONArray("gates") ?: JSONArray()
        for (i in 0 until gatesArr.length()) {
            val obj = gatesArr.getJSONObject(i)
            val title = obj.optString("title").trim().take(120)
            require(title.isNotBlank()) { "Manifest trustgate[$i] is missing a non-empty 'title'." }
            val track = enumValueOrDefault(obj.optString("platformTrack"), PlatformTrack.ANDROID)
            val score = obj.optInt("optimalityScore", 80).coerceIn(0, 100).toLong()
            val threshold = obj.optInt("policyThreshold", 85).coerceIn(0, 100).toLong()
            val status = if (score >= threshold) GateStatus.UNLOCKED_REVIEW else GateStatus.NONOPTIMAL_BLOCKED
            gates.add(
                TrustGate(
                    userId = userId,
                    title = title,
                    description = obj.optString("description", "Imported from JSON governance manifest.").take(1000),
                    platformTrack = track.name,
                    status = enumValueOrDefault(obj.optString("status"), status).name,
                    optimalityScore = score,
                    policyThreshold = threshold,
                    tamperSealed = obj.optBoolean("tamperSealed", false) && score >= threshold,
                    linkedEndpointId = obj.optString("linkedEndpointId", "").take(128)
                )
            )
        }

        val flagsArr = root.optJSONArray("feature_flags") ?: root.optJSONArray("flags") ?: JSONArray()
        for (i in 0 until flagsArr.length()) {
            val obj = flagsArr.getJSONObject(i)
            val key = obj.optString("key").trim().take(100)
            val label = obj.optString("label", key).trim().take(120)
            require(key.isNotBlank()) { "Manifest feature_flags[$i] is missing 'key'." }
            val track = enumValueOrDefault(obj.optString("platformTrack"), PlatformTrack.ANDROID)
            val stage = enumValueOrDefault(obj.optString("stage"), FlagStage.DRAFT)
            val killed = obj.optBoolean("killSwitchActive", stage == FlagStage.KILLED)
            flags.add(
                FeatureFlagGate(
                    userId = userId,
                    key = key,
                    label = label,
                    platformTrack = track.name,
                    stage = if (killed) FlagStage.KILLED.name else stage.name,
                    enabled = if (killed) false else obj.optBoolean("enabled", false),
                    killSwitchActive = killed,
                    linkedGateId = obj.optString("linkedGateId", "").take(128),
                    notes = obj.optString("notes", "Imported from manifest.").take(600)
                )
            )
        }

        val concernsArr = root.optJSONArray("concerns") ?: JSONArray()
        for (i in 0 until concernsArr.length()) {
            val obj = concernsArr.getJSONObject(i)
            val title = obj.optString("title").trim().take(140)
            require(title.isNotBlank()) { "Manifest concerns[$i] is missing 'title'." }
            val stepsArr = obj.optJSONArray("playbookSteps") ?: JSONArray()
            val steps = (0 until stepsArr.length().coerceAtMost(30))
                .map { stepsArr.optString(it).trim() }
                .filter { it.isNotBlank() }
            concerns.add(
                RemediationConcern(
                    userId = userId,
                    title = title,
                    summary = obj.optString("summary", "Imported remediation concern.").take(1500),
                    severity = enumValueOrDefault(obj.optString("severity"), ConcernSeverity.MEDIUM).name,
                    status = enumValueOrDefault(obj.optString("status"), ConcernStatus.OPEN).name,
                    platformTrack = enumValueOrDefault(obj.optString("platformTrack"), PlatformTrack.ANDROID).name,
                    linkedEntityId = obj.optString("linkedEntityId", "").take(128),
                    playbookSteps = steps,
                    completedStepIndices = emptyList(),
                    aiGenerated = false
                )
            )
        }

        require(gates.isNotEmpty() || flags.isNotEmpty() || concerns.isNotEmpty()) {
            "Manifest JSON must contain at least one entry in 'trustgates', 'feature_flags', or 'concerns'."
        }
        ParsedManifestImport(gates = gates, flags = flags, concerns = concerns)
    }

    private val brailleMap = mapOf(
        'a' to '⠁', 'b' to '⠃', 'c' to '⠉', 'd' to '⠙', 'e' to '⠑', 'f' to '⠋',
        'g' to '⠛', 'h' to '⠓', 'i' to '⠊', 'j' to '⠚', 'k' to '⠅', 'l' to '⠇',
        'm' to '⠍', 'n' to '⠝', 'o' to '⠕', 'p' to '⠏', 'q' to '⠟', 'r' to '⠗',
        's' to '⠎', 't' to '⠞', 'u' to '⠥', 'v' to '⠧', 'w' to '⠺', 'x' to '⠭',
        'y' to '⠽', 'z' to '⠵', ' ' to '⠀'
    )

    fun toBrailleSeal(text: String): String =
        text.lowercase().map { brailleMap[it] ?: it }.joinToString("")
}

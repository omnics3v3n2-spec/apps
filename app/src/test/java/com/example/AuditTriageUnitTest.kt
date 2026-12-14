package com.example

import com.example.data.crypto.IntegrityEngine
import com.example.data.model.AuditActionType
import com.example.data.model.AuditLedgerEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditTriageUnitTest {

    @Test
    fun verifyAuditChain_validatesLinkedSha256Blocks() {
        val genesisHash = IntegrityEngine.computeAuditHash(
            sequenceIndex = 0L,
            previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
            actionType = AuditActionType.GENESIS.name,
            targetLabel = "Fairchild Protiot",
            platformTrack = "SYSTEM",
            summary = "Genesis anchor"
        )
        val driftHash = IntegrityEngine.computeAuditHash(
            sequenceIndex = 1L,
            previousHash = genesisHash,
            actionType = AuditActionType.DRIFT_ALERT.name,
            targetLabel = "Tulip Wind Polar Trail",
            platformTrack = "EDGEOS",
            summary = "Observed SHA-256 diverged from baseline"
        )

        val entries = listOf(
            AuditLedgerEntry(
                id = "b0",
                sequenceIndex = 0L,
                actionType = AuditActionType.GENESIS.name,
                targetLabel = "Fairchild Protiot",
                platformTrack = "SYSTEM",
                summary = "Genesis anchor",
                previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
                entryHash = genesisHash
            ),
            AuditLedgerEntry(
                id = "b1",
                sequenceIndex = 1L,
                actionType = AuditActionType.DRIFT_ALERT.name,
                targetLabel = "Tulip Wind Polar Trail",
                platformTrack = "EDGEOS",
                summary = "Observed SHA-256 diverged from baseline",
                previousHash = genesisHash,
                entryHash = driftHash
            )
        )

        val report = IntegrityEngine.verifyAuditChain(entries)
        assertTrue(report.valid)
        assertEquals(2, report.verifiedBlocks)
    }

    @Test
    fun verifyAuditChain_detectsTamperedBlockHash() {
        val genesisHash = IntegrityEngine.computeAuditHash(
            sequenceIndex = 0L,
            previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
            actionType = AuditActionType.GENESIS.name,
            targetLabel = "Fairchild Protiot",
            platformTrack = "SYSTEM",
            summary = "Genesis anchor"
        )
        val entries = listOf(
            AuditLedgerEntry(
                id = "b0",
                sequenceIndex = 0L,
                actionType = AuditActionType.GENESIS.name,
                targetLabel = "Fairchild Protiot",
                platformTrack = "SYSTEM",
                summary = "Genesis anchor",
                previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
                entryHash = genesisHash
            ),
            AuditLedgerEntry(
                id = "b1",
                sequenceIndex = 1L,
                actionType = AuditActionType.KILL_SWITCH.name,
                targetLabel = "EdgeOS Fastpath",
                platformTrack = "EDGEOS",
                summary = "Tampered summary",
                previousHash = genesisHash,
                entryHash = "0".repeat(64)
            )
        )

        val report = IntegrityEngine.verifyAuditChain(entries)
        assertFalse(report.valid)
        assertEquals(1L, report.brokenSequenceIndex)
    }

    @Test
    fun verifyAuditChain_detectsSequenceGap() {
        val genesisHash = IntegrityEngine.computeAuditHash(
            sequenceIndex = 0L,
            previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
            actionType = AuditActionType.GENESIS.name,
            targetLabel = "Fairchild Protiot",
            platformTrack = "SYSTEM",
            summary = "Genesis anchor"
        )
        val skippedHash = IntegrityEngine.computeAuditHash(
            sequenceIndex = 2L,
            previousHash = genesisHash,
            actionType = AuditActionType.AI_TRIAGE.name,
            targetLabel = "Firebase AI Audit Triage",
            platformTrack = "SYSTEM",
            summary = "Skipped sequence index 1"
        )
        val entries = listOf(
            AuditLedgerEntry(
                id = "b0",
                sequenceIndex = 0L,
                actionType = AuditActionType.GENESIS.name,
                targetLabel = "Fairchild Protiot",
                platformTrack = "SYSTEM",
                summary = "Genesis anchor",
                previousHash = IntegrityEngine.GENESIS_PREVIOUS_HASH,
                entryHash = genesisHash
            ),
            AuditLedgerEntry(
                id = "b2",
                sequenceIndex = 2L,
                actionType = AuditActionType.AI_TRIAGE.name,
                targetLabel = "Firebase AI Audit Triage",
                platformTrack = "SYSTEM",
                summary = "Skipped sequence index 1",
                previousHash = genesisHash,
                entryHash = skippedHash
            )
        )

        val report = IntegrityEngine.verifyAuditChain(entries)
        assertFalse(report.valid)
        assertEquals(2L, report.brokenSequenceIndex)
        assertTrue(IntegrityEngine.shortHash(genesisHash).contains("…"))
    }
}

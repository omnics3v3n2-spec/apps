package com.example.data.wal

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.data.crypto.IntegrityEngine
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val TAG = "SignedWalExporter"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val SIGNING_ALGORITHM = "SHA256withECDSA"

data class SignedWalExportResult(
    val signedJsonPretty: String,
    val suggestedFileName: String,
    val payloadSha256: String,
    val signatureBase64: String,
    val keyIdSha256: String,
    val keyAlias: String,
    val keyStoreBacked: Boolean,
    val receiptCount: Int,
    val preservedRecordCount: Int,
    val latestLsn: Long
)

data class SignedExportVerificationResult(
    val valid: Boolean,
    val message: String,
    val keyIdSha256: String = "",
    val payloadSha256: String = ""
)

/**
 * Cryptographically signs C2 Gate Receipts + Preserved WAL Lineage Mirror snapshots
 * as a self-verifying JSON envelope using an ECDSA P-256 (secp256r1) keypair
 * backed by AndroidKeyStore (with automatic in-memory ECDSA fallback on headless JVM unit tests).
 */
object SignedWalExporter {

    private var jvmFallbackKeyPair: KeyPair? = null

    private data class SignerKeyMaterial(
        val privateKey: PrivateKey,
        val publicKey: PublicKey,
        val keyAlias: String,
        val keyStoreBacked: Boolean
    )

    fun buildSignedExportEnvelope(
        namespace: String,
        walState: WalLineageMirrorState,
        snapshot: PreservedLineageSnapshot?,
        mirrorPayloadJson: JSONObject?
    ): SignedWalExportResult {
        val nowMs = System.currentTimeMillis()
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val exportedAtIso = isoFormatter.format(Date(nowMs))

        val canonicalPayload = JSONObject().apply {
            put("schema", "fairchild.c2.wal.signed_export.v1")
            put("exportedAtIso", exportedAtIso)
            put("exportedEpochMillis", nowMs)
            put("namespace", namespace)
            put("userId", snapshot?.userId ?: namespace)
            put("integrity", JSONObject().apply {
                put("latestLsn", walState.latestLsn)
                put("lineageRootSha256", walState.lineageRootSha256)
                put("walChainValid", walState.walChainValid)
                put("mirrorFileValid", walState.mirrorFileValid)
                put("recoveredTornLines", walState.recoveredTornLines)
                put("receiptCount", walState.receipts.size)
                put("totalPreservedRecords", walState.totalPreservedCount)
                put("walFileBytes", walState.walFileBytes)
                put("mirrorFileBytes", walState.mirrorFileBytes)
            })
            put("c2GateReceipts", JSONArray().apply {
                walState.receipts.sortedBy { it.lsn }.forEach { put(it.toCanonicalJson()) }
            })
            put("starlightZzPersist", JSONArray(walState.starlightWitnesses))
            if (mirrorPayloadJson != null) {
                put("walLineageMirror", mirrorPayloadJson)
            } else {
                put("walLineageMirror", JSONObject())
            }
        }

        // Canonical compact string is signed byte-for-byte with SHA256withECDSA
        val canonicalPayloadBytes = canonicalPayload.toString().toByteArray(Charsets.UTF_8)
        val payloadSha256 = IntegrityEngine.sha256Hex(canonicalPayloadBytes)

        val keyAlias = "fairchild_c2_wal_signer_${namespace.take(32)}"
        val keyMaterial = loadOrCreateSigningKey(keyAlias)

        val signatureBytes = Signature.getInstance(SIGNING_ALGORITHM).run {
            initSign(keyMaterial.privateKey)
            update(canonicalPayloadBytes)
            sign()
        }
        val signatureBase64 = Base64.encodeToString(signatureBytes, Base64.NO_WRAP)

        val spkiBytes = keyMaterial.publicKey.encoded
        val keyIdSha256 = IntegrityEngine.sha256Hex(spkiBytes)
        val spkiBase64 = Base64.encodeToString(spkiBytes, Base64.NO_WRAP)
        val publicKeyPem = buildString {
            appendLine("-----BEGIN PUBLIC KEY-----")
            spkiBase64.chunked(64).forEach { appendLine(it) }
            append("-----END PUBLIC KEY-----")
        }

        val envelope = JSONObject().apply {
            put("schema", "fairchild.c2.wal.signed_export.v1")
            put("payload", canonicalPayload)
            put("signature", JSONObject().apply {
                put("algorithm", SIGNING_ALGORITHM)
                put("curve", "secp256r1 (P-256)")
                put("keyAlias", keyMaterial.keyAlias)
                put("keyStoreProvider", if (keyMaterial.keyStoreBacked) ANDROID_KEYSTORE else "JCA-InMemory")
                put("keyIdSha256", keyIdSha256)
                put("publicKeySpkiPem", publicKeyPem)
                put("payloadSha256", payloadSha256)
                put("signatureBase64", signatureBase64)
                put("signedAtIso", exportedAtIso)
            })
        }

        val fileName = "fairchild_c2_wal_lsn${walState.latestLsn}_signed.json"
        return SignedWalExportResult(
            signedJsonPretty = envelope.toString(2),
            suggestedFileName = fileName,
            payloadSha256 = payloadSha256,
            signatureBase64 = signatureBase64,
            keyIdSha256 = keyIdSha256,
            keyAlias = keyMaterial.keyAlias,
            keyStoreBacked = keyMaterial.keyStoreBacked,
            receiptCount = walState.receipts.size,
            preservedRecordCount = walState.totalPreservedCount,
            latestLsn = walState.latestLsn
        )
    }

    /**
     * Independently verifies a signed WAL export JSON envelope using its embedded SPKI ECDSA public key.
     */
    fun verifySignedExportEnvelope(rawJson: String): SignedExportVerificationResult {
        return runCatching {
            val root = JSONObject(rawJson)
            val payload = root.getJSONObject("payload")
            val sigObj = root.getJSONObject("signature")

            val canonicalBytes = payload.toString().toByteArray(Charsets.UTF_8)
            val recomputedSha = IntegrityEngine.sha256Hex(canonicalBytes)
            val declaredSha = sigObj.getString("payloadSha256")
            if (recomputedSha != declaredSha) {
                return SignedExportVerificationResult(
                    valid = false,
                    message = "Payload SHA-256 mismatch (payload altered after signing).",
                    payloadSha256 = recomputedSha
                )
            }

            val pem = sigObj.getString("publicKeySpkiPem")
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace("\\s".toRegex(), "")
            val spkiBytes = Base64.decode(pem, Base64.DEFAULT)
            val keyId = IntegrityEngine.sha256Hex(spkiBytes)
            val pubKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spkiBytes))

            val sigBytes = Base64.decode(sigObj.getString("signatureBase64"), Base64.DEFAULT)
            val ok = Signature.getInstance(SIGNING_ALGORITHM).run {
                initVerify(pubKey)
                update(canonicalBytes)
                verify(sigBytes)
            }

            SignedExportVerificationResult(
                valid = ok,
                message = if (ok) {
                    "ECDSA P-256 signature & SHA-256 payload digest cryptographically verified."
                } else {
                    "ECDSA signature verification failed."
                },
                keyIdSha256 = keyId,
                payloadSha256 = recomputedSha
            )
        }.getOrElse { err ->
            SignedExportVerificationResult(
                valid = false,
                message = "Verification error: ${err.localizedMessage ?: "Invalid envelope"}"
            )
        }
    }

    private fun loadOrCreateSigningKey(alias: String): SignerKeyMaterial {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!ks.containsAlias(alias)) {
                val spec = KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .build()
                val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
                kpg.initialize(spec)
                kpg.generateKeyPair()
            }
            val entry = ks.getEntry(alias, null) as KeyStore.PrivateKeyEntry
            SignerKeyMaterial(
                privateKey = entry.privateKey,
                publicKey = entry.certificate.publicKey,
                keyAlias = alias,
                keyStoreBacked = true
            )
        }.getOrElse { err ->
            Log.w(TAG, "AndroidKeyStore unavailable (${err.message}); using JCA EC P-256 fallback")
            val kp = jvmFallbackKeyPair ?: KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }.generateKeyPair().also { jvmFallbackKeyPair = it }
            SignerKeyMaterial(
                privateKey = kp.private,
                publicKey = kp.public,
                keyAlias = "$alias-jca",
                keyStoreBacked = false
            )
        }
    }
}

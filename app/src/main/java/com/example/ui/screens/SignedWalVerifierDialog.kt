package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.crypto.IntegrityEngine
import com.example.data.wal.SignedExportVerificationResult
import com.example.data.wal.SignedWalExporter
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import org.json.JSONObject

private data class ImportedEnvelopeSummary(
    val verification: SignedExportVerificationResult,
    val schema: String,
    val exportedAt: String,
    val latestLsn: Long,
    val receiptCount: Int,
    val importedRootSha: String,
    val matchesLiveRoot: Boolean
)

/**
 * Interactive Signed C2 Receipt & WAL Envelope Verifier Dialog.
 * Verifies ECDSA P-256 signatures and SHA-256 digests of pasted or exported JSON bundles
 * and cross-checks their lineage root against the live local WAL mirror.
 */
@Composable
fun SignedWalVerifierDialog(
    liveLineageRootSha256: String,
    latestExportedJson: String?,
    onSealVerificationToLedger: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val clipboard = LocalClipboardManager.current

    var rawJson by remember { mutableStateOf(latestExportedJson.orEmpty()) }
    var inspection by remember { mutableStateOf<ImportedEnvelopeSummary?>(null) }

    fun runVerify(input: String) {
        val result = SignedWalExporter.verifySignedExportEnvelope(input)
        val parsed = runCatching {
            val env = JSONObject(input)
            val payload = env.optJSONObject("payload")
            val integrity = payload?.optJSONObject("integrity")
            val importedRoot = integrity?.optString("lineageRootSha256").orEmpty()
            ImportedEnvelopeSummary(
                verification = result,
                schema = env.optString("schema", "unknown"),
                exportedAt = payload?.optString("exportedAtIso", "—").orEmpty(),
                latestLsn = integrity?.optLong("latestLsn", 0L) ?: 0L,
                receiptCount = integrity?.optInt("receiptCount", 0) ?: 0,
                importedRootSha = importedRoot,
                matchesLiveRoot = importedRoot.isNotBlank() &&
                    liveLineageRootSha256.isNotBlank() &&
                    importedRoot == liveLineageRootSha256
            )
        }.getOrElse {
            ImportedEnvelopeSummary(
                verification = result,
                schema = "invalid",
                exportedAt = "—",
                latestLsn = 0L,
                receiptCount = 0,
                importedRootSha = "",
                matchesLiveRoot = false
            )
        }
        inspection = parsed
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Verify Signed C2 Receipt JSON", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "ECDSA P-256 + SHA-256 envelope & cross-device lineage verifier",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text.orEmpty()
                            if (pasted.isNotBlank()) {
                                rawJson = pasted
                                runVerify(pasted)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wal_verifier_paste_button")
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Paste Clipboard", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = { runVerify(rawJson) },
                        enabled = rawJson.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wal_verifier_run_button")
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Verify Signature", style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    label = { Text("Signed C2 WAL JSON Envelope") },
                    placeholder = { Text("Paste a fairchild.c2.wal.signed_export.v1 JSON payload…") },
                    textStyle = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .testTag("wal_verifier_json_input")
                )

                inspection?.let { report ->
                    val ok = report.verification.valid
                    val accent = if (ok) trustColors.verified else trustColors.tamper
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wal_verifier_result_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ok) Icons.Rounded.VerifiedUser else Icons.Rounded.GppBad,
                                        contentDescription = "Verification verdict",
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (ok) "SIGNATURE VERIFIED" else "TAMPER / INVALID",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = accent
                                    )
                                }
                                TelemetryPill(
                                    text = if (report.matchesLiveRoot) "LIVE ROOT MATCH" else "EXTERNAL SNAPSHOT",
                                    color = if (report.matchesLiveRoot) trustColors.verified else MaterialTheme.colorScheme.primary
                                )
                            }

                            Text(
                                text = report.verification.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = "SCHEMA: ${report.schema}\n" +
                                    "EXPORTED: ${report.exportedAt} • LSN #${report.latestLsn} (${report.receiptCount} receipts)\n" +
                                    "KEY ID  : ${IntegrityEngine.shortHash(report.verification.keyIdSha256)}\n" +
                                    "PAYLOAD : ${IntegrityEngine.shortHash(report.verification.payloadSha256)}\n" +
                                    "ROOT SHA: ${IntegrityEngine.shortHash(report.importedRootSha)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedButton(
                                onClick = {
                                    val summary = "C2 Signed Export Verification • Valid=$ok • LSN=#${report.latestLsn} • " +
                                        "Receipts=${report.receiptCount} • LiveRootMatch=${report.matchesLiveRoot} • " +
                                        "Key=${IntegrityEngine.shortHash(report.verification.keyIdSha256)}"
                                    onSealVerificationToLedger(summary)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wal_verifier_seal_button")
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Seal Verification Result to Ledger", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("wal_verifier_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

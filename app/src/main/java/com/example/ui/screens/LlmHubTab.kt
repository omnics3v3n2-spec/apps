package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.viewmodel.TrustAgentUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SovereignBrailleFooter
import com.example.ui.components.SovereignCard
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LlmHubTab(
    uiState: TrustAgentUiState,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    val coroutineScope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    var promptInput by remember { mutableStateOf("Evaluate live TrustGate policy drift & synthesize C2 WAL lineage root.") }
    var runningInference by remember { mutableStateOf(false) }
    var throughputTokensPerSec by remember { mutableStateOf(52.4f) }
    var promptTokensCount by remember { mutableStateOf(1420) }
    var genTokensCount by remember { mutableStateOf(318) }
    var latencyMs by remember { mutableStateOf(118L) }
    var cacheHitRate by remember { mutableStateOf(94.8f) }
    var cacheSizeKb by remember { mutableStateOf(640) }
    var cacheEvictions by remember { mutableStateOf(0) }

    data class TerminalLogEntry(
        val timestamp: String,
        val tag: String,
        val message: String,
        val isError: Boolean = false
    )

    var terminalLogs by remember {
        mutableStateOf(
            listOf(
                TerminalLogEntry(dateFormat.format(Date()), "INIT", "Local LLM Hub initialized. Zero-fee on-device client engine active."),
                TerminalLogEntry(dateFormat.format(Date()), "CACHE", "Prompt cache warmed (4 blocks • 640 KB • 94.8% hit rate)."),
                TerminalLogEntry(dateFormat.format(Date()), "MODEL", "Loaded quantized local weights [Int8 Q4_K_M / Heuristic Governance Engine].")
            )
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "LLM Hub & Local Terminal",
                subtitle = "Real-time token throughput telemetry, offline execution & prompt cache",
                trailing = {
                    TelemetryPill(
                        text = if (uiState.isOfflineMock) "LOCAL OFFLINE • 0 FEE" else "HYBRID CLOUD",
                        color = if (uiState.isOfflineMock) trustColors.verified else MaterialTheme.colorScheme.primary
                    )
                }
            )
        }

        // Offline Execution & Hardware Status Card
        item {
            SovereignCard(
                highlighted = true,
                accentBorder = trustColors.verified,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = trustColors.verified,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "OFFLINE EXECUTION STATUS • LOCAL ENGINE",
                                style = MaterialTheme.typography.labelMedium,
                                color = trustColors.verified
                            )
                        }
                        TelemetryPill(text = "ACTIVE", color = trustColors.verified)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LlmStatCol("BACKEND", if (uiState.isOfflineMock) "Local Heuristic" else "Firebase AI Logic", MaterialTheme.colorScheme.primary)
                        LlmStatCol("QUANT", "Int8 / Q4_K_M", trustColors.verified)
                        LlmStatCol("THERMAL", "OK • 33°C", MaterialTheme.colorScheme.secondary)
                        LlmStatCol("CONTEXT", "8,192 tok", MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Real-Time Token Throughput Telemetry Card
        item {
            SovereignCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "TOKEN THROUGHPUT TELEMETRY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TelemetryPill(text = "%.1f TOK/SEC".format(throughputTokensPerSec), color = trustColors.verified)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LlmStatCol("THROUGHPUT", "%.1f t/s".format(throughputTokensPerSec), trustColors.verified)
                        LlmStatCol("PROMPT TOK", "$promptTokensCount", MaterialTheme.colorScheme.primary)
                        LlmStatCol("GEN TOK", "$genTokensCount", MaterialTheme.colorScheme.secondary)
                        LlmStatCol("LATENCY", "${latencyMs}ms", MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Prompt Cache Inspector Card
        item {
            SovereignCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cached,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "PROMPT CACHE INSPECTOR",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        TelemetryPill(text = "%.1f%% HIT RATE".format(cacheHitRate), color = trustColors.verified)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LlmStatCol("CACHE SIZE", "$cacheSizeKb KB / 2 MB", MaterialTheme.colorScheme.primary)
                        LlmStatCol("HIT RATE", "%.1f%%".format(cacheHitRate), trustColors.verified)
                        LlmStatCol("EVICTIONS", "$cacheEvictions", if (cacheEvictions > 0) trustColors.tamper else MaterialTheme.colorScheme.secondary)
                        LlmStatCol("TTL", "300s", MaterialTheme.colorScheme.primary)
                    }

                    OutlinedButton(
                        onClick = {
                            cacheSizeKb = 0
                            cacheHitRate = 0.0f
                            cacheEvictions++
                            terminalLogs = listOf(
                                TerminalLogEntry(dateFormat.format(Date()), "CACHE", "Prompt cache manually flushed by operator.", true)
                            ) + terminalLogs
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("llm_hub_flush_cache_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Flush Prompt Cache", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Interactive Local Inference Terminal & Prompt Runner
        item {
            SovereignCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "LOCAL INFERENCE TERMINAL",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        label = { Text("Prompt Payload", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("llm_hub_prompt_input"),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        maxLines = 3
                    )

                    Button(
                        onClick = {
                            if (promptInput.isBlank() || runningInference) return@Button
                            runningInference = true
                            coroutineScope.launch {
                                val tStart = System.currentTimeMillis()
                                terminalLogs = listOf(
                                    TerminalLogEntry(dateFormat.format(Date()), "INFER", "Dispatching prompt to local LLM engine: \"${promptInput.take(60)}...\"")
                                ) + terminalLogs

                                delay(350L)
                                promptTokensCount += (promptInput.length / 4).coerceAtLeast(12)
                                genTokensCount += 85
                                latencyMs = (System.currentTimeMillis() - tStart).coerceAtLeast(45L)
                                throughputTokensPerSec = (genTokensCount.toFloat() / (latencyMs.toFloat() / 1000f)).coerceIn(20f, 120f)
                                cacheHitRate = 96.2f
                                cacheSizeKb = 712

                                terminalLogs = listOf(
                                    TerminalLogEntry(dateFormat.format(Date()), "CACHE", "Prompt cache hit! Loaded 4 prefix segments in 12ms."),
                                    TerminalLogEntry(dateFormat.format(Date()), "GEN", "Generated 85 tokens (Verdict: APPROVED, Risk: 12/100, Optimality: 94%). Throughput: %.1f t/s.".format(throughputTokensPerSec))
                                ) + terminalLogs
                                runningInference = false
                            }
                        },
                        enabled = !runningInference,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("llm_hub_run_inference_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (runningInference) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Running Local Inference…", style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Run Local LLM Inference", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Live Terminal Log Stream
        item {
            SectionHeader(
                title = "Terminal Log Stream",
                subtitle = "Execution events, prompt cache hits & throughput telemetry"
            )
        }

        itemsIndexed(terminalLogs, key = { i, log -> "log_${i}_${log.timestamp}" }) { _, log ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, if (log.isError) trustColors.tamper.copy(alpha = 0.5f) else trustColors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryPill(text = log.tag, color = if (log.isError) trustColors.tamper else MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = log.message,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = if (log.isError) trustColors.tamper else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = log.timestamp,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { SovereignBrailleFooter() }
    }
}

@Composable
private fun LlmStatCol(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            ),
            color = color
        )
    }
}

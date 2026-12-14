package com.example.data.services

import android.content.Context
import android.os.SystemClock
import com.example.data.crypto.IntegrityEngine
import com.example.data.model.ProbeOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

interface EndpointProbeService {
    suspend fun probe(url: String): ProbeOutcome
}

class LiveEndpointProbeService : EndpointProbeService {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    override suspend fun probe(url: String): ProbeOutcome = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) {
            return@withContext ProbeOutcome(
                httpStatus = 0,
                latencyMs = 0L,
                observedSha256 = "",
                headersSummary = "",
                errorMessage = "Only HTTPS endpoints are permitted."
            )
        }
        val start = SystemClock.elapsedRealtime()
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Fairchild-Protiot/1.0")
                .header("Accept", "text/html,application/json,*/*")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val latency = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                val bodyBytes = response.body?.bytes() ?: ByteArray(0)
                val sha256 = IntegrityEngine.sha256Hex(bodyBytes)
                val interestingHeaders = listOf(
                    "content-type",
                    "content-security-policy",
                    "strict-transport-security",
                    "x-frame-options",
                    "cache-control",
                    "server"
                ).mapNotNull { key ->
                    response.header(key)?.let { "$key: $it" }
                }.joinToString("; ")
                ProbeOutcome(
                    httpStatus = response.code,
                    latencyMs = latency,
                    observedSha256 = sha256,
                    headersSummary = interestingHeaders.ifBlank { "No security headers advertised." },
                    isOfflineMock = false
                )
            }
        } catch (e: Exception) {
            val latency = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            ProbeOutcome(
                httpStatus = 0,
                latencyMs = latency,
                observedSha256 = "",
                headersSummary = "",
                errorMessage = e.localizedMessage ?: "HTTPS probe failed.",
                isOfflineMock = false
            )
        }
    }
}

/**
 * Purely local mock probe service reading assets/offline_mock_workspace.json.
 * Zero network or API calls.
 */
class LocalMockProbeService(private val context: Context) : EndpointProbeService {
    private val mockProbesJson: JSONObject by lazy {
        val raw = context.applicationContext.assets
            .open("offline_mock_workspace.json")
            .bufferedReader()
            .use { it.readText() }
        JSONObject(raw).optJSONObject("mock_probes") ?: JSONObject()
    }

    override suspend fun probe(url: String): ProbeOutcome = withContext(Dispatchers.IO) {
        delay(220L)
        val entry = mockProbesJson.optJSONObject(url)
        if (entry != null) {
            ProbeOutcome(
                httpStatus = entry.optInt("httpStatus", 200),
                latencyMs = entry.optLong("latencyMs", 95L),
                observedSha256 = entry.optString("observedSha256", IntegrityEngine.sha256Hex(url)),
                headersSummary = entry.optString("headersSummary", "x-fairchild-mock: local-json"),
                isOfflineMock = true
            )
        } else {
            ProbeOutcome(
                httpStatus = 200,
                latencyMs = 76L,
                observedSha256 = IntegrityEngine.sha256Hex("offline_mock_payload::$url"),
                headersSummary = "strict-transport-security: max-age=31536000; x-fairchild-mock: synthesized-local",
                isOfflineMock = true
            )
        }
    }
}

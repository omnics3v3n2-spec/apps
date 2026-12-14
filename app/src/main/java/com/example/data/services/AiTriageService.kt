package com.example.data.services

import android.content.Context
import android.util.Log
import com.example.data.model.AiInitVerdict
import com.example.data.model.AiTriageResult
import com.example.data.model.AuditLogTriageReport
import com.example.data.model.FlaggedEventRecommendation
import com.example.data.model.ProbeStatus
import com.example.data.model.RemediationConcern
import com.example.data.model.ResearchEndpoint
import com.example.data.model.TrustGate
import com.example.data.model.WarRoomScenarioResult
import com.example.data.model.enumValueOrDefault
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiTriageService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "max_tokens"
)

interface AiTriageService {
    suspend fun triageTrustGate(gate: TrustGate): Result<AiTriageResult>
    suspend fun moderatedEndpointInit(endpoint: ResearchEndpoint, headersSummary: String): Result<AiTriageResult>
    suspend fun generateRemediationPlaybook(concern: RemediationConcern): Result<List<String>>
    suspend fun analyzeDatabaseGovernance(query: String, workspaceDigest: String): Result<AiTriageResult>
    suspend fun analyzeAuditLogs(
        scopeLabel: String,
        auditTelemetryDigest: String,
        analyzedLedgerCount: Int,
        analyzedWalCount: Int,
        flaggedInputCount: Int
    ): Result<AuditLogTriageReport>
    suspend fun generateWarRoomScenario(postureDigest: String): Result<WarRoomScenarioResult>
}

internal fun parseAuditTriageReportJson(
    json: JSONObject,
    analyzedLedgerCount: Int,
    analyzedWalCount: Int,
    flaggedInputCount: Int,
    sourceLabel: String,
    scopeLabel: String
): AuditLogTriageReport {
    val verdict = enumValueOrDefault(json.optString("overallVerdict"), AiInitVerdict.FLAGGED)
    val flaggedArr = json.optJSONArray("flaggedEvents") ?: JSONArray()
    val flaggedEvents = (0 until flaggedArr.length()).mapNotNull { i ->
        val obj = flaggedArr.optJSONObject(i) ?: return@mapNotNull null
        val stepsArr = obj.optJSONArray("recommendedSteps") ?: JSONArray()
        val steps = (0 until stepsArr.length())
            .map { stepsArr.optString(it).trim() }
            .filter { it.isNotBlank() }
        FlaggedEventRecommendation(
            eventRef = obj.optString("eventRef").trim().ifBlank { "Event #${i + 1}" },
            eventTitle = obj.optString("eventTitle").trim().ifBlank { "Flagged Security Event" },
            platformTrack = obj.optString("platformTrack").trim().ifBlank { "SYSTEM" }.uppercase(),
            severity = obj.optString("severity").trim().ifBlank { "MEDIUM" }.uppercase(),
            moderationAction = obj.optString("moderationAction").trim().ifBlank { "REMEDIATE" }.uppercase(),
            rationale = obj.optString("rationale").trim().ifBlank { "Requires security review." },
            recommendedSteps = steps.ifEmpty {
                listOf("Verify event lineage hash and confirm policy posture before track promotion.")
            }
        )
    }
    val globalArr = json.optJSONArray("globalRecommendations") ?: JSONArray()
    val globalRecs = (0 until globalArr.length())
        .map { globalArr.optString(it).trim() }
        .filter { it.isNotBlank() }

    return AuditLogTriageReport(
        overallVerdict = verdict,
        riskScore = json.optInt("riskScore", 35).coerceIn(0, 100),
        summary = json.optString("summary").trim().ifBlank { "Moderated audit log analysis complete." },
        flaggedEvents = flaggedEvents,
        globalRecommendations = globalRecs,
        analyzedLedgerCount = analyzedLedgerCount,
        analyzedWalCount = analyzedWalCount,
        flaggedCount = maxOf(flaggedEvents.size, flaggedInputCount),
        sourceLabel = sourceLabel,
        scopeLabel = scopeLabel
    )
}

/**
 * Live Gemini structured triage via Firebase AI Logic + App Check.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW, 25s) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL, 35s) on transient 429/503/timeouts.
 */
class FirebaseAiTriageService : AiTriageService {

    private val triageSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("APPROVED", "FLAGGED", "BLOCKED"),
                description = "Moderated governance decision"
            ),
            "riskScore" to Schema.integer(description = "Risk score from 0 (safe) to 100 (critical)"),
            "recommendedOptimalityScore" to Schema.integer(description = "Recommended optimality score from 0 to 100"),
            "summary" to Schema.string(description = "Concise 1-2 sentence technical security summary"),
            "findings" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 concrete risk or compliance findings"
            ),
            "remediationSteps" to Schema.array(
                items = Schema.string(),
                description = "2 to 5 actionable remediation steps"
            )
        )
    )

    private val playbookSchema = Schema.obj(
        properties = mapOf(
            "steps" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 concrete, ordered engineering remediation and verification steps"
            )
        )
    )

    private val auditLogTriageSchema = Schema.obj(
        properties = mapOf(
            "overallVerdict" to Schema.enumeration(
                values = listOf("APPROVED", "FLAGGED", "BLOCKED"),
                description = "Overall moderated security posture verdict across the analyzed audit logs"
            ),
            "riskScore" to Schema.integer(description = "Aggregate security risk score from 0 (benign) to 100 (critical breach/tamper)"),
            "summary" to Schema.string(description = "Concise 2-sentence executive audit log triage summary"),
            "flaggedEvents" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "eventRef" to Schema.string(description = "Exact reference such as Block #2 or LSN #5 / C2-RCPT-..."),
                        "eventTitle" to Schema.string(description = "Concise security event title (max 80 chars)"),
                        "platformTrack" to Schema.enumeration(
                            values = listOf("ANDROID", "CHROMEOS", "EDGEOS", "SERVO", "SYSTEM"),
                            description = "Affected platform track"
                        ),
                        "severity" to Schema.enumeration(
                            values = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW"),
                            description = "Security severity classification"
                        ),
                        "moderationAction" to Schema.enumeration(
                            values = listOf("QUARANTINE", "REMEDIATE", "HOLD_PROMOTION", "MONITOR", "CLEAR"),
                            description = "Moderated C2 enforcement recommendation"
                        ),
                        "rationale" to Schema.string(description = "Concise 1-sentence factual explanation of why this event was flagged"),
                        "recommendedSteps" to Schema.array(
                            items = Schema.string(),
                            description = "2 to 3 concise engineering triage and verification steps"
                        )
                    )
                ),
                description = "Structured moderated triage recommendations for flagged or noteworthy security events (0 to 5 items)"
            ),
            "globalRecommendations" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 concise cross-cutting audit hardening and lineage verification recommendations"
            )
        )
    )

    private val warRoomScenarioSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Tactical codename for this iWar Island Sim drill"),
            "recommendedScenario" to Schema.enumeration(
                values = listOf("DRIFT_INCURSION", "TYRANNY_PINCER", "KILL_SWITCH_BLITZ", "FULL_SPECTRUM_SIEGE"),
                description = "Best matching iWar attack scenario based on live security posture"
            ),
            "recommendedIntensity" to Schema.double(description = "Recommended attack intensity between 0.6 and 2.0"),
            "targetTrack" to Schema.enumeration(
                values = listOf("ANDROID", "CHROMEOS", "EDGEOS", "SERVO"),
                description = "Primary vulnerable platform quadrant to defend"
            ),
            "threatBrief" to Schema.string(description = "2-sentence tactical briefing tying live concerns, drift, and weak gates to this siege drill"),
            "defenseDirectives" to Schema.array(
                items = Schema.string(),
                description = "3 concise tactical defense directives for the operator"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are Fairchild Protiot's moderated security governance engine. " +
                "Analyze Android, ChromeOS, EdgeOS, and Servo trustgates, SHA-256 endpoint drift telemetry, " +
                "C2 WAL receipts, SHA-256 audit ledger entries, and security concerns with crisp, factual engineering precision. " +
                "Return strict JSON matching the schema."
        )
    }

    private fun triageConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = triageSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun playbookConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = playbookSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun auditTriageConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = auditLogTriageSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun warRoomConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = warRoomScenarioSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryTriageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = triageConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackTriageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = triageConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryPlaybookModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = playbookConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackPlaybookModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = playbookConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryAuditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = auditTriageConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackAuditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = auditTriageConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryWarRoomModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = warRoomConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackWarRoomModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = warRoomConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Throwable): Boolean {
        val causes = generateSequence(e) { it.cause }.toList()
        val combinedMessages = causes.joinToString(" | ") { it.message.orEmpty() }.lowercase()
        if ("app check" in combinedMessages || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessages)) {
            return false
        }
        if (causes.any { it is RequestTimeoutException || it is QuotaExceededException || it is ResponseStoppedException }) {
            return true
        }
        if (causes.any { it is ServerException }) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessages) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in combinedMessages }
        }
        return false
    }

    private suspend fun collectStreamedJson(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString().trim()
    }

    private suspend fun streamJsonWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): Pair<String, String> {
        try {
            val json = withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStreamedJson(primary, prompt)
            }
            if (json.isNotBlank()) {
                return json to "Gemini 4 Hydrogen"
            }
            Log.w(TAG, "Primary model returned an empty streamed payload; failing over to flash-lite")
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }

        val json = withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStreamedJson(fallback, prompt)
        }
        return json to "Gemini 3.5 Flash-Lite"
    }

    override suspend fun triageTrustGate(gate: TrustGate): Result<AiTriageResult> = try {
        val prompt = """
            Evaluate this TrustGate policy for tampering risk and optimality before track promotion:
            Title: ${gate.title}
            Platform Track: ${gate.platformTrack}
            Current Status: ${gate.status}
            Optimality Score: ${gate.optimalityScore}/100 (Policy Threshold: ${gate.policyThreshold}/100)
            Tamper Sealed: ${gate.tamperSealed}
            Description: ${gate.description}
        """.trimIndent()
        val (rawJson, modelLabel) = streamJsonWithFailover(primaryTriageModel, fallbackTriageModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty triage payload." }
        Result.success(parseTriageResult(JSONObject(rawJson), modelLabel))
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "TrustGate AI triage timed out", e)
        Result.failure(Exception("AI risk triage timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "TrustGate AI triage failed", e)
        Result.failure(e)
    }

    override suspend fun moderatedEndpointInit(
        endpoint: ResearchEndpoint,
        headersSummary: String
    ): Result<AiTriageResult> = try {
        val prompt = """
            Perform a Moderated AI Pre-Flight Init check before allowing this research endpoint inside an Android WebView sandbox:
            Endpoint Name: ${endpoint.name}
            URL: ${endpoint.url}
            Platform Track: ${endpoint.platformTrack}
            Probe Status: ${endpoint.probeStatus}
            HTTP Status: ${endpoint.lastHttpStatus}
            Latency: ${endpoint.lastLatencyMs} ms
            Baseline SHA-256: ${endpoint.baselineSha256.ifBlank { "UNSEALED" }}
            Observed SHA-256: ${endpoint.lastObservedSha256.ifBlank { "UNPROBED" }}
            Observed Security Headers: ${headersSummary.ifBlank { "Not captured yet" }}
        """.trimIndent()
        val (rawJson, modelLabel) = streamJsonWithFailover(primaryTriageModel, fallbackTriageModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty pre-flight payload." }
        Result.success(parseTriageResult(JSONObject(rawJson), modelLabel))
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Endpoint AI init timed out", e)
        Result.failure(Exception("Moderated AI Init timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Endpoint AI init failed", e)
        Result.failure(e)
    }

    override suspend fun generateRemediationPlaybook(concern: RemediationConcern): Result<List<String>> = try {
        val prompt = """
            Generate concrete engineering remediation playbook steps for this tracked security concern:
            Title: ${concern.title}
            Severity: ${concern.severity}
            Platform Track: ${concern.platformTrack}
            Summary: ${concern.summary}
            Existing Steps: ${concern.playbookSteps.joinToString(" | ").ifBlank { "None" }}
        """.trimIndent()
        val (rawJson, _) = streamJsonWithFailover(primaryPlaybookModel, fallbackPlaybookModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty playbook payload." }
        val arr = JSONObject(rawJson).getJSONArray("steps")
        val steps = (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotBlank() }
        require(steps.isNotEmpty()) { "Gemini returned zero playbook steps." }
        Result.success(steps)
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Playbook generation timed out", e)
        Result.failure(Exception("AI Playbook generation timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Playbook generation failed", e)
        Result.failure(e)
    }

    override suspend fun analyzeDatabaseGovernance(
        query: String,
        workspaceDigest: String
    ): Result<AiTriageResult> = try {
        val prompt = """
            You are operating as DB Agent inside Fairchild Protiot.
            Answer the engineer's database governance request strictly using the live collection telemetry below.
            Engineer Request: $query

            Live Governed Database Snapshot:
            $workspaceDigest

            Return strict JSON with verdict (APPROVED if healthy, FLAGGED if anomalies exist, BLOCKED if critical integrity/drift issues exist),
            riskScore (0-100), recommendedOptimalityScore (overall DB health 0-100), concise summary, concrete findings, and actionable remediationSteps.
        """.trimIndent()
        val (rawJson, modelLabel) = streamJsonWithFailover(primaryTriageModel, fallbackTriageModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty DB Agent report." }
        Result.success(parseTriageResult(JSONObject(rawJson), "$modelLabel • DB Agent"))
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "DB Agent query timed out", e)
        Result.failure(Exception("DB Agent analysis timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "DB Agent query failed", e)
        Result.failure(e)
    }

    override suspend fun analyzeAuditLogs(
        scopeLabel: String,
        auditTelemetryDigest: String,
        analyzedLedgerCount: Int,
        analyzedWalCount: Int,
        flaggedInputCount: Int
    ): Result<AuditLogTriageReport> = try {
        val prompt = """
            Analyze the following Fairchild Protiot tamper-evident SHA-256 audit ledger and fsync C2 WAL receipts.
            Scope: $scopeLabel
            Identify flagged security events (such as emergency kill-switches, SHA-256 endpoint drift alerts, unauthorized or audited gate unlocks, rollbacks, broken hash chains, or WAL integrity mismatches) and provide moderated C2 triage recommendations.
            If no high-risk anomalies are present, set overallVerdict to APPROVED with low riskScore and provide proactive verification guidance.

            Audit & WAL Telemetry:
            $auditTelemetryDigest
        """.trimIndent()
        val (rawJson, modelLabel) = streamJsonWithFailover(primaryAuditModel, fallbackAuditModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty audit log triage report." }
        Result.success(
            parseAuditTriageReportJson(
                json = JSONObject(rawJson),
                analyzedLedgerCount = analyzedLedgerCount,
                analyzedWalCount = analyzedWalCount,
                flaggedInputCount = flaggedInputCount,
                sourceLabel = "$modelLabel • Audit AI",
                scopeLabel = scopeLabel
            )
        )
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Audit log AI triage timed out", e)
        Result.failure(Exception("Audit log AI analysis timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Audit log AI triage failed", e)
        Result.failure(e)
    }

    override suspend fun generateWarRoomScenario(postureDigest: String): Result<WarRoomScenarioResult> = try {
        val prompt = """
            Synthesize a custom tactical iWar Vector Siege war-room drill for Fairchild Protiot based strictly on this live security governance posture.
            Map endpoint drift, open critical concerns, killed feature flags, and weak TrustGate optimality scores into the right scenario, target quadrant, attack intensity (0.6-2.0), and defense directives:

            $postureDigest
        """.trimIndent()
        val (rawJson, modelLabel) = streamJsonWithFailover(primaryWarRoomModel, fallbackWarRoomModel, prompt)
        require(rawJson.isNotBlank()) { "Gemini returned an empty war-room scenario payload." }
        val json = JSONObject(rawJson)
        val dirArr = json.optJSONArray("defenseDirectives") ?: JSONArray()
        val directives = (0 until dirArr.length()).map { dirArr.optString(it).trim() }.filter { it.isNotBlank() }
        Result.success(
            WarRoomScenarioResult(
                title = json.optString("title", "Operation Sovereign Perimeter"),
                recommendedScenario = json.optString("recommendedScenario", "DRIFT_INCURSION"),
                recommendedIntensity = json.optDouble("recommendedIntensity", 1.25).toFloat().coerceIn(0.6f, 2.0f),
                targetTrack = json.optString("targetTrack", "ANDROID"),
                threatBrief = json.optString("threatBrief", "Targeted multi-vector probe against exposed trustgates."),
                defenseDirectives = directives.ifEmpty {
                    listOf("Fortify Aegis Bastions along exposed coastal hexes.", "Launch counter-thrust vectors into vulnerable quadrant.")
                },
                sourceLabel = "$modelLabel • War-Room AI"
            )
        )
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "War-room AI scenario timed out", e)
        Result.failure(Exception("War-room scenario generation timed out. Please retry."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "War-room AI scenario failed", e)
        Result.failure(e)
    }

    private fun parseTriageResult(json: JSONObject, sourceLabel: String): AiTriageResult {
        val verdict = enumValueOrDefault(json.optString("verdict"), AiInitVerdict.FLAGGED)
        val findingsArr = json.optJSONArray("findings") ?: JSONArray()
        val stepsArr = json.optJSONArray("remediationSteps") ?: JSONArray()
        return AiTriageResult(
            verdict = verdict,
            riskScore = json.optInt("riskScore", 50).coerceIn(0, 100),
            recommendedOptimalityScore = json.optInt("recommendedOptimalityScore", 85).coerceIn(0, 100),
            summary = json.optString("summary", "Moderated AI triage complete."),
            findings = (0 until findingsArr.length()).map { findingsArr.optString(it).trim() }.filter { it.isNotBlank() },
            remediationSteps = (0 until stepsArr.length()).map { stepsArr.optString(it).trim() }.filter { it.isNotBlank() },
            sourceLabel = sourceLabel
        )
    }
}

/**
 * Purely local mock AI triage service powered by assets/offline_mock_workspace.json.
 * Zero Firebase AI Logic / Gemini API calls.
 */
class LocalMockAiTriageService(private val context: Context) : AiTriageService {
    private val mockResponses: JSONObject by lazy {
        val raw = context.applicationContext.assets
            .open("offline_mock_workspace.json")
            .bufferedReader()
            .use { it.readText() }
        JSONObject(raw).optJSONObject("mock_ai_responses") ?: JSONObject()
    }

    override suspend fun triageTrustGate(gate: TrustGate): Result<AiTriageResult> = withContext(Dispatchers.IO) {
        delay(260L)
        val key = if (gate.meetsThreshold()) "gate_triage_optimal" else "gate_triage_nonoptimal"
        val obj = mockResponses.optJSONObject(key) ?: return@withContext Result.failure(
            IllegalStateException("Missing $key in offline_mock_workspace.json")
        )
        Result.success(parseLocalResult(obj))
    }

    override suspend fun moderatedEndpointInit(
        endpoint: ResearchEndpoint,
        headersSummary: String
    ): Result<AiTriageResult> = withContext(Dispatchers.IO) {
        delay(260L)
        val isClean = endpoint.probeStatusEnum() != ProbeStatus.DRIFT_DETECTED &&
            endpoint.probeStatusEnum() != ProbeStatus.ERROR
        val key = if (isClean) "endpoint_init_approved" else "endpoint_init_flagged"
        val obj = mockResponses.optJSONObject(key) ?: return@withContext Result.failure(
            IllegalStateException("Missing $key in offline_mock_workspace.json")
        )
        Result.success(parseLocalResult(obj))
    }

    override suspend fun generateRemediationPlaybook(concern: RemediationConcern): Result<List<String>> =
        withContext(Dispatchers.IO) {
            delay(240L)
            val arr = mockResponses.optJSONArray("playbook_steps_default") ?: JSONArray()
            val steps = (0 until arr.length()).map { arr.getString(it) }
            Result.success(
                steps.ifEmpty {
                    listOf("[Mock Playbook] Verify ${concern.platformTrack} trustgate policy and seal SHA-256 ledger.")
                }
            )
        }

    override suspend fun analyzeDatabaseGovernance(
        query: String,
        workspaceDigest: String
    ): Result<AiTriageResult> = withContext(Dispatchers.IO) {
        delay(220L)
        val hasDrift = workspaceDigest.contains("DRIFT_DETECTED", ignoreCase = true)
        val hasCritical = workspaceDigest.contains("CRITICAL", ignoreCase = true)
        val hasBroken = workspaceDigest.contains("CHAIN_BROKEN", ignoreCase = true)
        val hasNonOptimal = workspaceDigest.contains("NONOPTIMAL_BLOCKED", ignoreCase = true)

        val verdict = when {
            hasBroken || (hasDrift && hasCritical) -> AiInitVerdict.BLOCKED
            hasDrift || hasCritical || hasNonOptimal -> AiInitVerdict.FLAGGED
            else -> AiInitVerdict.APPROVED
        }
        val riskScore = when (verdict) {
            AiInitVerdict.BLOCKED -> 82
            AiInitVerdict.FLAGGED -> 44
            else -> 14
        }
        val findings = buildList {
            add("Evaluated local JSON datastore for query: \"${query.take(90)}\".")
            if (hasBroken) add("CRITICAL: Audit ledger SHA-256 chain continuity mismatch detected.")
            if (hasDrift) add("Endpoint payload drift detected against sealed SHA-256 baseline.")
            if (hasNonOptimal) add("One or more TrustGates remain below policy optimality threshold.")
            if (hasCritical) add("Active Critical remediation concern requires verified playbook closure.")
            if (size == 1) add("All inspected collections satisfy schema, ownership, and SHA-256 ledger invariants.")
        }
        val steps = buildList {
            if (hasDrift) add("Re-probe drifted endpoint and run Moderated AI Init before reopening WebView sandbox.")
            if (hasNonOptimal) add("Remediate sub-threshold TrustGates before promoting along Android -> ChromeOS -> EdgeOS -> Servo.")
            if (hasCritical) add("Complete all checklist steps on Critical concerns and transition status to VERIFIED/CLOSED.")
            add("Seal a DB Agent snapshot entry to the append-only SHA-256 audit ledger.")
        }
        Result.success(
            AiTriageResult(
                verdict = verdict,
                riskScore = riskScore,
                recommendedOptimalityScore = (100 - riskScore).coerceIn(10, 99),
                summary = "[Offline Mock DB Agent] Analyzed live local JSON collections with zero external API calls. Verdict: ${verdict.label}.",
                findings = findings,
                remediationSteps = steps,
                sourceLabel = "Offline Mock DB Agent (Zero API)"
            )
        )
    }

    override suspend fun analyzeAuditLogs(
        scopeLabel: String,
        auditTelemetryDigest: String,
        analyzedLedgerCount: Int,
        analyzedWalCount: Int,
        flaggedInputCount: Int
    ): Result<AuditLogTriageReport> = withContext(Dispatchers.IO) {
        delay(240L)
        val hasKillSwitch = auditTelemetryDigest.contains("KILL_SWITCH", ignoreCase = true)
        val hasDrift = auditTelemetryDigest.contains("DRIFT", ignoreCase = true)
        val hasChainBroken = auditTelemetryDigest.contains("CHAIN_BROKEN", ignoreCase = true) ||
            auditTelemetryDigest.contains("WAL_BROKEN", ignoreCase = true)
        val hasUnlock = auditTelemetryDigest.contains("GATE_UNLOCKED", ignoreCase = true)

        val verdict = when {
            hasChainBroken || (hasKillSwitch && hasDrift) -> AiInitVerdict.BLOCKED
            hasKillSwitch || hasDrift || hasUnlock || flaggedInputCount > 0 -> AiInitVerdict.FLAGGED
            else -> AiInitVerdict.APPROVED
        }
        val riskScore = when {
            hasChainBroken -> 92
            hasKillSwitch && hasDrift -> 84
            hasDrift || hasKillSwitch -> 64
            hasUnlock -> 38
            else -> 12
        }

        val flaggedList = buildList {
            if (hasChainBroken) {
                add(
                    FlaggedEventRecommendation(
                        eventRef = "INTEGRITY_CHAIN",
                        eventTitle = "Cryptographic Chain / WAL Continuity Anomaly",
                        platformTrack = "SYSTEM",
                        severity = "CRITICAL",
                        moderationAction = "QUARANTINE",
                        rationale = "Hash-chain continuity mismatch detected in local audit verification.",
                        recommendedSteps = listOf(
                            "Export a signed ECDSA P-256 WAL snapshot immediately for forensic preservation",
                            "Halt promotions across Android -> ChromeOS -> EdgeOS -> Servo tracks",
                            "Verify latest fsync lineage root against known-good checkpoint"
                        )
                    )
                )
            }
            if (hasDrift) {
                add(
                    FlaggedEventRecommendation(
                        eventRef = "DRIFT_EVENT",
                        eventTitle = "Endpoint SHA-256 Payload Drift Detected",
                        platformTrack = "EDGEOS",
                        severity = "CRITICAL",
                        moderationAction = "QUARANTINE",
                        rationale = "Observed endpoint response digest diverged from the sealed baseline hash.",
                        recommendedSteps = listOf(
                            "Block WebView sandbox access until Moderated AI Init approves the endpoint",
                            "Inspect HTTPS headers and verify deployment authenticity",
                            "Re-seal SHA-256 baseline only after remediation sign-off"
                        )
                    )
                )
            }
            if (hasKillSwitch) {
                add(
                    FlaggedEventRecommendation(
                        eventRef = "KILL_SWITCH_EVENT",
                        eventTitle = "Emergency Feature-Flag Kill-Switch Engaged",
                        platformTrack = "ANDROID",
                        severity = "HIGH",
                        moderationAction = "HOLD_PROMOTION",
                        rationale = "An emergency kill-switch tripped to halt a nonoptimal feature rollout.",
                        recommendedSteps = listOf(
                            "Keep feature flag locked in KILLED state until root cause is documented",
                            "Verify linked TrustGate optimality meets policy threshold before restoring to DRAFT"
                        )
                    )
                )
            }
            if (hasUnlock && size < 3) {
                add(
                    FlaggedEventRecommendation(
                        eventRef = "GATE_UNLOCK_EVENT",
                        eventTitle = "Audited TrustGate Unlock Recorded",
                        platformTrack = "SERVO",
                        severity = "MEDIUM",
                        moderationAction = "MONITOR",
                        rationale = "A TrustGate policy lock was opened for review; ensure timely re-sealing.",
                        recommendedSteps = listOf(
                            "Confirm unlock justification matches active remediation ticket",
                            "Re-seal TrustGate once optimality meets policy threshold"
                        )
                    )
                )
            }
        }

        val globals = listOf(
            "Maintain 100% fsync WAL parity and periodically export an ECDSA P-256 signed JSON snapshot.",
            "Require Moderated AI Triage before promoting any track following a kill-switch or drift event.",
            "Seal resolved audit findings back into the append-only SHA-256 ledger."
        )

        Result.success(
            AuditLogTriageReport(
                overallVerdict = verdict,
                riskScore = riskScore,
                summary = "[Offline Mock Audit AI] Analyzed $analyzedLedgerCount ledger blocks and $analyzedWalCount WAL receipts ($scopeLabel) with zero API calls.",
                flaggedEvents = flaggedList,
                globalRecommendations = globals,
                analyzedLedgerCount = analyzedLedgerCount,
                analyzedWalCount = analyzedWalCount,
                flaggedCount = maxOf(flaggedList.size, flaggedInputCount),
                sourceLabel = "Offline Mock Audit AI (Zero API)",
                scopeLabel = scopeLabel
            )
        )
    }

    private fun parseLocalResult(json: JSONObject): AiTriageResult {
        val findingsArr = json.optJSONArray("findings") ?: JSONArray()
        val stepsArr = json.optJSONArray("remediationSteps") ?: JSONArray()
        return AiTriageResult(
            verdict = enumValueOrDefault(json.optString("verdict"), AiInitVerdict.FLAGGED),
            riskScore = json.optInt("riskScore", 25).coerceIn(0, 100),
            recommendedOptimalityScore = json.optInt("recommendedOptimalityScore", 90).coerceIn(0, 100),
            summary = json.optString("summary", "[Offline Mock JSON] Local triage result."),
            findings = (0 until findingsArr.length()).map { findingsArr.getString(it) },
            remediationSteps = (0 until stepsArr.length()).map { stepsArr.getString(it) },
            sourceLabel = "Offline Mock JSON (Zero API)"
        )
    }

    override suspend fun generateWarRoomScenario(postureDigest: String): Result<WarRoomScenarioResult> =
        withContext(Dispatchers.IO) {
            delay(220L)
            val hasDrift = postureDigest.contains("DRIFT_DETECTED", ignoreCase = true)
            val hasKill = postureDigest.contains("killSwitch=true", ignoreCase = true)
            val hasCritical = postureDigest.contains("CRITICAL", ignoreCase = true)
            val targetTrack = when {
                postureDigest.contains("SERVO", ignoreCase = true) && hasCritical -> "SERVO"
                postureDigest.contains("EDGEOS", ignoreCase = true) && hasDrift -> "EDGEOS"
                postureDigest.contains("CHROMEOS", ignoreCase = true) -> "CHROMEOS"
                else -> "ANDROID"
            }
            val (scenario, intensity, title) = when {
                hasDrift && hasKill -> Triple("FULL_SPECTRUM_SIEGE", 1.7f, "Operation Redline Convergence")
                hasKill -> Triple("KILL_SWITCH_BLITZ", 1.45f, "Operation Apex Breaker")
                hasDrift -> Triple("DRIFT_INCURSION", 1.35f, "Operation Hash-Drift Raid")
                else -> Triple("TYRANNY_PINCER", 1.1f, "Operation Bastion Readiness")
            }
            Result.success(
                WarRoomScenarioResult(
                    title = title,
                    recommendedScenario = scenario,
                    recommendedIntensity = intensity,
                    targetTrack = targetTrack,
                    threatBrief = "[Offline Mock War-Room] Synthesized $scenario drill focused on $targetTrack based on live workspace trustgate, drift, and concern telemetry.",
                    defenseDirectives = listOf(
                        "Fortify 2 Aegis Bastions guarding the $targetTrack coastal perimeter.",
                        "Fire outbound Expansion Vectors after absorbing the initial attack volley.",
                        "Seal the post-drill telemetry snapshot into the C2 WAL & SHA-256 ledger."
                    ),
                    sourceLabel = "Offline Mock War-Room (Zero API)"
                )
            )
        }
}

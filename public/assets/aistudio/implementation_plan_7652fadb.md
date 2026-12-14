# Golden Fairchild TrustAgent

Golden Fairchild TrustAgent is a native Android and ChromeOS security governance console designed to prevent tampering with nonoptimal future trustgates, stage feature flags across Android, ChromeOS, EdgeOS, and Servo patch pipelines, verify live research endpoints with SHA-256 drift detection, and remediate concerns with moderated Gemini AI risk triage and a hash-chained audit ledger.

## User Review & Critical Decisions

> [!IMPORTANT]
> All four clarification dimensions from Phase 1 have been incorporated into this unified plan. Approving this plan will initiate Firebase backend provisioning (Firestore, Google Sign-In, App Check, and Firebase AI Logic), which will prompt a one-time Firebase terms confirmation dialog before app code generation begins.

- **Confirmed Core Suite**: Full governance suite combining Trustgate Policy Locks, SHA-256 Hash-Chained Audit Ledger, Remediation Playbooks & Concern Tracker, Feature-Flag Staging & Kill-Switches across the `Android -> ChromeOS -> EdgeOS // Servo` patch pipeline, and Moderated AI Risk Triage.
- **Confirmed Research Endpoint Integration**: Full multi-mode integration for `https://light-clover-delta-opal.grok.me/` and `https://tulip-wind-polar-trail.grok.me/` (plus user-added endpoints): live HTTP + SHA-256 fingerprint drift probes, an in-app policy-gated WebView sandbox with Moderated AI pre-flight checks, one-tap external browser launch, and manual JSON/spec manifest import.
- **Confirmed Hybrid Persistence**: Cloud-synced Firebase Firestore (with built-in persistent local disk caching for seamless offline-first continuity) gated by Google Sign-In via Jetpack Credential Manager, paired with local DataStore for instant theme and console preferences.
- **Confirmed Visual Aesthetic & Form Factors**: Adaptive dual-theme console supporting **Obsidian & Warm Gold** (Dark), **Crisp Porcelain Lab** (Light), and **System Adaptive** modes, with responsive layouts scaling from handheld phones (`NavigationBar`) to tablets, foldables, and ChromeOS (`NavigationRail` + two-pane Master/Detail views).
- **App Identity (Default)**: Display launcher name set to **Fairchild TrustAgent** (Play-compliant, concise) with **GOLDEN FAIRCHILD // TRUSTAGENT** console header branding inside the app.

---

## 1. Overview & Core Concept

- **What It Does**: Provides a centralized, tamper-evident control plane for governing research & development projects before features or trustgates reach downstream runtime targets (`Android`, `ChromeOS`, `EdgeOS`, `Servo`). Users register research endpoints and feature manifests, enforce cryptographic trustgate locks, run live SHA-256 integrity probes on hosted sandboxes, execute moderated AI pre-flight risk triage before unlocking or promoting changes, pull emergency kill-switches on nonoptimal features, and audit every mutation against a verifiable SHA-256 hash chain.
- **Target Audience / Persona**: Independent AI/systems researchers, security engineers, and cross-platform release maintainers coordinating experimental sandboxes and multi-target patch tracks across mobile, ChromeOS, and edge/browser-engine runtimes.
- **Key Value**: Eliminates silent configuration drift and accidental promotion of nonoptimal trustgates by combining real network fingerprint verification, immutable hash-chained audit logging, instant kill-switch rollback controls, and structured AI remediation playbooks in one offline-capable cloud-synced app.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Authenticated Zero-State & Onboarding**:
   - Launches into a refined **Sovereign Gate Sign-In** screen featuring a custom obsidian-and-gold cryptographic seal hero banner and Google Sign-In via Jetpack Credential Manager.
   - Upon sign-in, if the user's workspace is new, the app seeds starter records for the two research endpoints (`light-clover-delta-opal.grok.me` and `tulip-wind-polar-trail.grok.me`), baseline trustgates spanning `Android`, `ChromeOS`, `EdgeOS`, and `Servo`, initial feature-flag kill-switches, and a genesis SHA-256 audit block so the console is immediately operational and verifiable.

2. **Trustgates & Patch Pipeline Hub (Primary Tab)**:
   - Displays an executive **Integrity Posture Header** showing active sealed gates, open concerns, chain verification badge (`VERIFIED` / `DRIFT DETECTED`), and platform pipeline filter chips (`All`, `Android`, `ChromeOS`, `EdgeOS`, `Servo`).
   - Lists Trustgate policy cards with optimality score meters, tamper-lock status, and target runtime badges.
   - Tapping a gate opens its **Gate Detail & Policy Control** sheet/pane where users can:
     - Lock/Seal or request an audited Unlock (blocking nonoptimal mutations unless moderated AI pre-flight check passes or an audited remediation reason is recorded).
     - Trigger **Moderated AI Risk Triage** to evaluate policy optimality and auto-generate remediation tasks.
     - Promote or roll back a gate along the `Android -> ChromeOS -> EdgeOS // Servo` patch track.
   - A dedicated **Feature Flags & Kill-Switches** section within the hub allows instant toggle/stage promotion (`Draft`, `Canary`, `Staged`, `Locked`) and an explicit **Emergency Kill-Switch** confirmation that immediately disables a feature and seals a high-priority audit entry.

3. **Research Endpoints & Moderated Sandbox (Second Tab)**:
   - Displays live endpoint cards for `https://light-clover-delta-opal.grok.me/`, `https://tulip-wind-polar-trail.grok.me/`, and any user-registered endpoints.
   - **Live Integrity Probe**: One tap executes a real HTTPS request, measures response status and latency, computes a SHA-256 fingerprint of the response body, and compares it against the sealed baseline hash—highlighting **Baseline Sealed**, **Verified Match**, or **Tamper Drift Detected**.
   - **Moderated AI Init & Gated Sandbox**: Before launching an endpoint inside the in-app WebView sandbox, runs a Moderated AI pre-flight risk inspection on the endpoint's telemetry and policy headers; only verified (or explicitly audited-override) endpoints open in the host-restricted WebView, with a live policy header bar and an option to launch externally in the system browser.
   - **Manifest Import Sheet**: Allows pasting or importing JSON feature/trustgate specs to parse, run AI optimality screening, and materialize new trustgates or feature flags in one click.

4. **Remediation & AI Triage Center (Third Tab)**:
   - Lists tracked concerns filtered by severity (`Critical`, `High`, `Medium`, `Low`) and lifecycle state (`Open`, `Mitigating`, `Verified`, `Closed`).
   - Expanding or selecting a concern reveals its interactive **Remediation Playbook** checklist, linked trustgate/endpoint reference, and a **Generate AI Playbook** action powered by Gemini structured output (`Schema.obj`) that appends concrete remediation steps and verification criteria.

5. **Tamper-Evident Audit Ledger (Fourth Tab)**:
   - Chronological cryptographic ledger of all workspace mutations (gate locks, kill-switches, endpoint hash drifts, AI triage decisions, remediation closures).
   - Each card displays its short SHA-256 `entryHash`, `previousHash` linkage indicator, actor, target platform, and timestamp.
   - Top bar includes a **Verify Chain Integrity** action that locally re-hashes every block from Genesis forward and visually reports exact chain validity or pinpoints the first broken link.

6. **Settings & Console Preferences (Top-Bar Drawer / Modal)**:
   - Switch visual theme (**Obsidian & Gold**, **Porcelain Lab**, or **System Adaptive**), toggle **Strict Moderated AI Init**, view hybrid sync status (Firestore cloud + local offline cache), inspect signed-in Google account, and sign out safely.

### Visual Identity & Theme

- **Aesthetic Direction**: *Precision Sovereign Security Console* — high-craft aerospace/cryptographic telemetry aesthetic balancing disciplined restraint, crisp 1dp hairline borders, layered tonal elevation, and deliberate gold accents that communicate verified trust without clutter.
- **Color Palette & Mood**:
  - **Obsidian & Warm Gold (Dark Theme)**:
    - `--background`: Deep Obsidian (`#0D1015`)
    - `--surface` / `--surface-container`: Slate Carbon (`#151A22` / `#1D2430`)
    - `--primary`: Brushed Sovereign Gold (`#E5B84B`) with deep ink on-primary (`#1A1300`)
    - `--secondary`: Cool Titanium (`#8EA2B8`)
    - `--tertiary` / Status Semantics: Verified Emerald (`#2EC486`), Drift Amber (`#F29F3D`), Tamper Crimson (`#E8555A`)
  - **Porcelain Research Lab (Light Theme)**:
    - `--background`: Warm Archival Porcelain (`#F7F5F0`)
    - `--surface` / `--surface-container`: Pure Lab White (`#FFFFFF`) & Soft Stone (`#EDE9DF`)
    - `--primary`: Burnished Bronze Gold (`#8C6200`) with warm white on-primary (`#FFFFFF`)
    - `--secondary`: Graphite Slate (`#445366`)
    - `--tertiary` / Status Semantics: Deep Emerald (`#137A52`), Warning Ochre (`#B86200`), Alert Crimson (`#C22B32`)
- **Typography & Hierarchy**:
  - **Display & Headings**: `Space Grotesk` (bundled locally) — technical geometric clarity for console headers and metric numerals.
  - **Body & Labels**: `Plus Jakarta Sans` (bundled locally) — crisp legibility across dense policy cards and remediation checklists.
  - **Cryptographic Telemetry**: `JetBrains Mono` (bundled locally) — monospace alignment for SHA-256 hashes, HTTP status codes, latencies, and JSON manifests.
- **Component Styling & Adaptive Layout**:
  - Full edge-to-edge rendering (`enableEdgeToEdge()`) with proper `WindowInsets` handling for notches and gesture bars.
  - **Compact Width (Phones)**: Standard Material 3 `NavigationBar` with 4 destinations (`Gates`, `Endpoints`, `Remediate`, `Ledger`).
  - **Medium / Expanded Width (Tablets, Foldables, ChromeOS)**: Canonical `NavigationRail` on the leading edge paired with a side-by-side **Master/Detail** split view (list on left, live gate/endpoint/remediation inspector on right) and `widthIn(max = 1200.dp)` rhythm.
- **Interactive Feedback & Motion**:
  - Subtle spring transitions (`spring()`) on trustgate lock seals, kill-switch arming, and card expansion (`AnimatedVisibility`).
  - Custom Canvas hash-chain linkage line connecting ledger cards and animated radial shimmer during live AI risk triage and endpoint probes.
  - Clear loading skeletons, informative empty states, and non-blocking Material 3 snackbars for confirmations and actionable error recovery.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Hybrid Cloud + Offline Storage via Firestore Persistent Cache + DataStore**
  - *Chosen Approach*: Use Firebase Firestore (named database with persistent local disk cache enabled) behind Google Sign-In for all durable user records (trustgates, feature flags, endpoints, concerns, audit ledger), and Jetpack DataStore for client UI preferences (theme, strict AI mode, track filters).
  - *Why*: Satisfies the hybrid offline/cloud requirement natively without dual-database synchronization bugs (such as split-brain conflicts between Room and Firestore). Every write persists locally immediately and synchronizes across Android and ChromeOS devices automatically once online.
  - *Alternatives Considered*: Maintaining a parallel Room database plus manual sync engine was passed over to avoid conflict-resolution fragility and redundant schema maintenance.

- **Decision 2: Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` Failover) for Moderated AI Init**
  - *Chosen Approach*: Route all AI risk triage, moderated endpoint pre-flight checks, and remediation playbook generation through Firebase AI Logic with App Check attestation, strict `Schema.obj` structured JSON output, streaming collection, and split-timeout failover (`25s` primary `ThinkingLevel.LOW` -> `35s` fallback `ThinkingLevel.MINIMAL`).
  - *Why*: Zero client API key exposure, resilient latency under load, deterministic JSON parsing into typed Kotlin models, and transparent error surfacing (no mock/hardcoded AI fallback strings).
  - *Alternatives Considered*: Direct REST Gemini calls with user-managed API keys were rejected in favor of zero-key App Check security.

- **Decision 3: Cryptographic Tamper-Evidence in Client + Zero-Trust Firestore Rules**
  - *Chosen Approach*: Compute deterministic SHA-256 hashes (`MessageDigest`) for both live endpoint responses and chained audit ledger entries, while enforcing strict per-user ownership and append-only immutability on audit ledger documents (`allow update, delete: if false`) inside `firestore.rules`.
  - *Why*: Combines client-verifiable cryptographic hash chains with server-enforced immutability so historical audit entries cannot be silently altered or deleted even by compromised clients.
  - *Alternatives Considered*: Mutable log documents were passed over because they cannot guarantee tamper resistance.

- **Decision 4: Google Play Creator Program Compliance by Default**
  - *Chosen Approach*: Use only standard `INTERNET` permission, zero ad SDKs, zero prohibited/sensitive permissions, and an allowlisted in-app WebView sandbox (with safe settings: no file access, HTTPS-only navigation guard) plus standard `Intent.ACTION_VIEW` for external launch.
  - *Why*: Keeps the app fully eligible for Google Play Creator Program distribution and avoids invasive device permissions.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### System & Component Architecture

```
┌──────────────────────────────────────────────────────────────────────────────┐
│                        ADAPTIVE COMPOSE UI LAYER                             │
│  ┌──────────────────────┐   ┌─────────────────────────────────────────────┐  │
│  │ Auth Gate (key(uid)) │──▶│ Responsive Shell (Compact NavBar /          │  │
│  │ Google Sign-In       │   │ ChromeOS & Tablet NavRail + Master/Detail)  │  │
│  └──────────────────────┘   └──────┬──────────┬──────────┬──────────┬─────┘  │
│                                    ▼          ▼          ▼          ▼        │
│                             ┌───────────┐┌─────────┐┌──────────┐┌─────────┐  │
│                             │ Trustgates││Endpoints││Remediate ││ Audit   │  │
│                             │ & Flags   ││& Sandbox││& AI Lab  ││ Ledger  │  │
│                             └─────┬─────┘└────┬────┘└────┬─────┘└────┬────┘  │
└───────────────────────────────────┼───────────┼──────────┼───────────┼───────┘
                                    ▼           ▼          ▼           ▼
┌──────────────────────────────────────────────────────────────────────────────┐
│                     MVVM VIEWMODEL & DOMAIN ENGINE                           │
│  ┌──────────────────────────────┐   ┌─────────────────────────────────────┐  │
│  │ TrustAgentViewModel          │   │ Cryptographic Integrity Engine      │  │
│  │ • StateFlow UI State         │◀─▶│ • SHA-256 Hash-Chain Builder        │  │
│  │ • Optimality & Lock Rules    │   │ • Full-Ledger Integrity Verifier    │  │
│  │ • Platform Patch Pipeline    │   │ • Manifest JSON Importer & Parser   │  │
│  └──────┬────────────────┬──────┘   └─────────────────────────────────────┘  │
└─────────┼────────────────┼───────────────────────────────────────────────────┘
          ▼                ▼                          ▼
┌───────────────────┐ ┌───────────────────────┐ ┌──────────────────────────────┐
│ Firestore Repo    │ │ Gemini AI Triage Repo │ │ Live Endpoint Probe Service  │
│ (Offline Cache +  │ │ (Firebase AI Logic +  │ │ (OkHttp HTTPS Probes +       │
│  Cloud Sync via   │ │  App Check + Failover │ │  SHA-256 Payload Digest +    │
│  Named DB ID)     │ │  Structured JSON)     │ │  Baseline Drift Detection)   │
└─────────┬─────────┘ └──────────┬────────────┘ └──────────────┬───────────────┘
          ▼                      ▼                             ▼
┌───────────────────┐ ┌───────────────────────┐ ┌──────────────────────────────┐
│ Firebase Auth &   │ │ Gemini 4 Hydrogen /   │ │ grok.me Research Sandboxes   │
│ Firestore Rules   │ │ 3.5 Flash-Lite        │ │ & User-Registered Endpoints  │
│ (/users/{uid}/..) │ │                       │ │                              │
└───────────────────┘ └───────────────────────┘ └──────────────────────────────┘
```

### Data Model & State (Per-User Scoped under `/users/{uid}/...`)

- **TrustGate** (`/users/{uid}/trustgates/{gateId}`):
  - `userId`, `title`, `description`, `platformTrack` (`ANDROID`, `CHROMEOS`, `EDGEOS`, `SERVO`), `status` (`OPTIMAL_LOCKED`, `UNLOCKED_REVIEW`, `NONOPTIMAL_BLOCKED`, `REMEDIATED`), `optimalityScore` (`0..100`), `policyThreshold` (`0..100`), `tamperSealed` (`Boolean`), `linkedEndpointId`, `createdAt`, `updatedAt`.
- **FeatureFlagGate** (`/users/{uid}/feature_flags/{flagId}`):
  - `userId`, `key`, `label`, `platformTrack`, `stage` (`DRAFT`, `CANARY`, `STAGED`, `LOCKED`, `KILLED`), `enabled` (`Boolean`), `killSwitchActive` (`Boolean`), `linkedGateId`, `notes`, `createdAt`, `updatedAt`.
- **ResearchEndpoint** (`/users/{uid}/endpoints/{endpointId}`):
  - `userId`, `name`, `url` (HTTPS validated), `platformTrack`, `baselineSha256`, `lastObservedSha256`, `lastHttpStatus`, `lastLatencyMs`, `probeStatus` (`UNPROBED`, `VERIFIED`, `DRIFT_DETECTED`, `ERROR`), `aiInitVerdict` (`PENDING`, `APPROVED`, `FLAGGED`, `BLOCKED`), `aiInitSummary`, `createdAt`, `updatedAt`.
- **RemediationConcern** (`/users/{uid}/concerns/{concernId}`):
  - `userId`, `title`, `summary`, `severity` (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`), `status` (`OPEN`, `MITIGATING`, `VERIFIED`, `CLOSED`), `platformTrack`, `linkedEntityId`, `playbookSteps` (`List<String>`), `completedStepIndices` (`List<Int>`), `aiGenerated` (`Boolean`), `createdAt`, `updatedAt`.
- **AuditLedgerEntry** (`/users/{uid}/audit_ledger/{entryId}` — **append-only immutable** in Firestore rules):
  - `userId`, `sequenceIndex` (`Long`), `actionType` (`GENESIS`, `GATE_LOCKED`, `GATE_UNLOCKED`, `KILL_SWITCH`, `ENDPOINT_PROBED`, `DRIFT_ALERT`, `AI_TRIAGE`, `CONCERN_REMEDIATED`, `MANIFEST_IMPORTED`), `targetLabel`, `platformTrack`, `summary`, `previousHash`, `entryHash` (deterministic SHA-256 over canonical fields), `createdAt`.
- **Local Console Preferences (DataStore)**:
  - `themeMode` (`SYSTEM`, `OBSIDIAN_GOLD`, `PORCELAIN_LAB`), `strictModeratedAiInit` (`Boolean`), `defaultPlatformFilter`.

### Interactive Component & State Mapping

- **Auth Gate (`AuthScreen`)**: Triggers silent `GetGoogleIdOption` auto-sign-in on launch and exposes an interactive `GetSignInWithGoogleOption` button. Transitions into `key(uid)` scoped ViewModel only when `user != null`, safely cancelling listeners via `NonCancellable` on sign-out.
- **Trustgate Cards & Detail Inspector**:
  - Toggle Seal / Lock -> validates `optimalityScore >= policyThreshold` -> updates gate in Firestore -> appends chained `AuditLedgerEntry` atomically in repository workflow -> shows confirmation snackbar.
  - Attempt nonoptimal promotion (`optimalityScore < policyThreshold`) -> blocked by policy guardrail -> prompts user to run **Moderated AI Triage** or create a **Remediation Concern** before retrying.
- **Feature Flag Kill-Switch**:
  - Tapping **Kill-Switch** opens confirmation dialog -> sets `killSwitchActive = true`, `enabled = false`, `stage = KILLED` -> appends `KILL_SWITCH` ledger entry -> optionally files a High-severity concern.
- **Endpoint Probe & Gated Sandbox**:
  - **Probe Now** -> runs OkHttp GET on `Dispatchers.IO` -> captures HTTP status, latency, and SHA-256 digest of response body -> if `baselineSha256` is empty, offers/seals baseline; if mismatch, flags `DRIFT_DETECTED` and logs a `DRIFT_ALERT` ledger block + Remediation Concern.
  - **Moderated AI Init** -> sends endpoint URL, headers, HTTP status, drift state, and policy context to Gemini structured schema -> receives `verdict`, `riskScore`, `findings`, and `remediationSteps` -> persists verdict on endpoint and enables/gates in-app WebView sandbox launch.
  - **Import JSON Manifest** -> validates pasted JSON schema (`gates`, `flags`, `concerns`), runs optional AI optimality review, and batch-creates entities with a `MANIFEST_IMPORTED` audit entry.
- **Remediation Checklist**:
  - Checking playbook steps updates `completedStepIndices` in Firestore; when all steps complete, prompts transition to `VERIFIED` / `CLOSED` and logs `CONCERN_REMEDIATED`.
- **Audit Ledger Verifier**:
  - Clicking **Verify Chain** iterates sorted entries from sequence 0 upward, recomputing SHA-256(`sequenceIndex|previousHash|actionType|targetLabel|platformTrack|summary`) and verifying both `entry.previousHash == prev.entryHash` and `entry.entryHash == recomputed`, highlighting exact integrity status.

### Key Security & Verification Sequences

1. **App Check & Firebase Setup**: Provision `["firestore", "ai_logic"]` via `ProvisionFirebase` after user terms confirmation; wire `configureAppCheck(this, intent)` in `MainActivity.onCreate()` prior to UI/ViewModel initialization; initialize Firestore exclusively with `R.string.firestore_database_id`.
2. **Zero-Trust Security Rules & Emulator Verification**: Author `firebase-blueprint.json` and hardened `firestore.rules` enforcing owner-only access, field validation, and append-only immutability on `audit_ledger`; validate with local Firestore emulator JS unit tests (`firestore.test.js`) before deploying via `DeployRules`.
3. **Structured AI Triage Failover**: Every Gemini call uses lazy `Firebase.ai.generativeModel` with `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout) failing over to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout) on transient 429/503/timeout errors, surfacing real errors cleanly to UI state without mock placeholders.

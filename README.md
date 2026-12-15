# Fairchild Protiot (`FAIRCHILD // PROTIOT`)

**Fairchild Protiot** (`com.fairchild.trustagent`) is a native Android and ChromeOS security governance console built with Kotlin and Jetpack Compose (Material 3). It provides tamper-evident trustgate policy enforcement, feature-flag staging and kill-switches across the `ANDROID -> CHROMEOS -> EDGEOS -> SERVO` pipeline, live HTTPS SHA-256 endpoint drift probing, polygon geofenced administrative controls, ECDSA-signed C2 write-ahead log (WAL) lineage, and moderated Gemini AI risk triage—with full **Offline Mock Mode (Zero API)** parity.

---

## Core Capabilities

- **Trustgates & Patch Pipeline (`TrustGatesTab.kt`)**:
  - Enforces optimality thresholds (`optimalityScore >= policyThreshold`) before locking/sealing gates or promoting across `ANDROID`, `CHROMEOS`, `EDGEOS`, and `SERVO`.
  - Feature-flag staging (`DRAFT -> CANARY -> STAGED -> LOCKED`) with explicit emergency kill-switches (`KILLED`) and optional hardware biometric gating (`BiometricGateManager.kt`).
  - Integrated **Island Growth & iWar Vector Siege Sim** (`IslandSimTab.kt`, `IwarVectorAttackVisualizer.kt`) and **ISMP Acrylic Stack** telemetry view (`IsmpAcrylicStackView.kt`), plus a **War-Room AI** drill generator (`WarRoomAiCard.kt`).
- **Research Endpoints & Drift Telemetry (`EndpointsTab.kt`, `EndpointDriftTelemetryMonitor.kt`)**:
  - Executes live HTTPS probes via OkHttp (`EndpointProbeService.kt`), computes response-body SHA-256 digests against sealed baselines, and charts latency + drift risk over time with interactive scrubbing.
  - Supports **Moderated AI Init** pre-flight inspection before opening endpoints in an HTTPS-only, host-restricted in-app WebView sandbox or external browser, plus JSON manifest import.
- **Remediation & AI Triage (`RemediationTab.kt`, `AuditAiTriageCard.kt`, `DbAgentScreen.kt`)**:
  - Tracks security concerns (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`) with interactive remediation checklists and structured JSON playbooks generated via Firebase AI Logic (`AiTriageService.kt`: `gemini-4-hydrogen` primary with `ThinkingLevel.LOW` failing over to `gemini-3.5-flash-lite` `ThinkingLevel.MINIMAL`).
  - Includes an **Audit Log AI Triage** inspector and **Governed Database Health Agent** (`DbAgentScreen.kt`).
- **Tamper-Evident Audit Ledger & Signed C2 WAL (`AuditLedgerTab.kt`, `PersistentWalLineageStore.kt`)**:
  - Maintains a deterministic SHA-256 hash chain (`IntegrityEngine.kt`) verified from Genesis forward (`sequenceIndex`, `previousHash`, `entryHash`).
  - Supports ECDSA-signed C2 WAL JSON export (`SignedWalExportDialog.kt`) and signature verification (`SignedWalVerifierDialog.kt`).
- **Polygon Geofenced Zone Engine (`GeofenceZoneSection.kt`, `GeofenceZoneEngine.kt`)**:
  - Evaluates ray-casting multi-vertex polygon containment (`PolygonGeofenceCalculator`) across curated zone presets or custom anchor coordinates.
  - Can lock high-impact administrative mutations (TrustGate changes, flag promotions, kill-switches, manifest imports, signed C2 exports) whenever the active probe sits outside an approved polygon zone, with optional foreground-only `LocationManager` GPS mode.
- **Accessibility Sentinel (`AccessibilitySentinelScreen.kt`, `FairchildAccessibilitySentinelService.kt`)**:
  - Play-compliant in-app contrast, touch-target, motion, and spoken-alert scanner (`AccessibilitySentinelInspector.kt`)—without using `BIND_ACCESSIBILITY_SERVICE`.

---

## Architecture & Project Layout

```text
app/src/
├── main/
│   ├── AndroidManifest.xml                  # Permissions + optional hardware <uses-feature required="false">
│   ├── assets/offline_mock_workspace.json   # Local zero-API seed workspace
│   ├── res/values/
│   │   ├── strings.xml                      # App identity ("Fairchild Protiot") & UI strings
│   │   └── firebase_applet_config.xml       # Named Firestore DB ID & release reCAPTCHA key
│   └── java/com/example/
│       ├── MainActivity.kt                  # Edge-to-edge host, App Check init, auth/mock session gate
│       ├── viewmodel/TrustAgentViewModel.kt # Central MVVM StateFlow & governance orchestrator
│       ├── data/
│       │   ├── crypto/IntegrityEngine.kt    # SHA-256 chain builder/verifier & JSON manifest parser
│       │   ├── firebase/                    # AppCheckSetup, optional Auth/CredentialManager helpers, error mapper
│       │   ├── model/TrustModels.kt         # Domain models, enums & serialization helpers
│       │   ├── prefs/ConsolePreferencesRepository.kt # DataStore preferences (theme, strict AI, geofence, mock mode)
│       │   ├── repository/                  # FirestoreTrustRepository & LocalMockTrustRepository
│       │   ├── security/BiometricGateManager.kt
│       │   ├── services/                    # AiTriageService, EndpointProbeService, GeofenceZoneEngine, Sentinel
│       │   └── wal/PersistentWalLineageStore.kt
│       └── ui/
│           ├── components/                  # Reusable cards, badges, telemetry pills
│           ├── theme/                       # Dual theme (Obsidian & Gold / Porcelain Lab) + local fonts
│           └── screens/                     # Adaptive NavBar / NavRail shell, tabs, dialogs & visualizers
├── debug/java/com/example/data/firebase/AppCheckDebugHook.kt   # Installs DebugAppCheckProviderFactory
└── release/java/com/example/data/firebase/AppCheckDebugHook.kt # No-op in release builds
```

---

## Security, Firebase & Optional Capabilities (Caveats)

### Firestore & Zero-Trust Rules (`/firestore.rules`)
- All cloud data is scoped strictly under `/users/{uid}/...` (`trustgates`, `feature_flags`, `endpoints`, `concerns`, `audit_ledger`) in the named Firestore database (`R.string.firestore_database_id`), never `(default)`.
- `audit_ledger` is strictly **append-only** (`allow update, delete: if false;`), and `concerns` cannot be modified once `CLOSED`.
- Schema rules can be validated locally against the emulator via `firestore.test.js`.

### Optional Cloud & Hardware Caveats (Play Publishability)
To support phones, tablets, foldables, ChromeOS, and devices without Play Services or specialized sensors:
- **Location & Biometrics (`AndroidManifest.xml`)**: Declares `android.hardware.location`, `location.gps`, `location.network`, `fingerprint`, and `biometrics.face` with `android:required="false"`. Devices without GPS or biometrics fall back to polygon simulation and operator confirmation.
- **Firebase Auth, Firestore, AI Logic & Credential Manager (`AuthHelper.kt`, `MainActivity.kt`)**: Guarded at runtime via `optionalFirebaseAuth()` and `createOptionalCredentialManager()`. If Google Play Services, Credential Manager, or Firebase initialization is unavailable, users can launch **Offline Mock Mode (Zero API)** directly from `AuthScreen` or `SettingsDialog`.
- **Release App Check & Signing Caveats**:
  - `firebase-appcheck-debug` is scoped strictly to `debugImplementation` (`src/debug/`), while release builds bundle only `firebase-appcheck-recaptcha` (`src/release/`).
  - Live Google Sign-In on Google Play-distributed release builds requires registering your **Play App Signing SHA-1** fingerprint in Firebase Console.
  - `isMinifyEnabled` is kept `false` in `app/build.gradle.kts` to preserve reflection safety for Firebase/Credential Manager payloads.

---

## Build, Dependencies & Verification

- **Application ID**: `com.fairchild.trustagent` (`namespace = "com.example"`, `minSdk = 24`, `targetSdk = 36`, `versionCode = 2`, `versionName = "1.0"`).
- **BOMs & Key Dependencies (`gradle/libs.versions.toml`, `app/build.gradle.kts`)**:
  - Firebase BOM `35.1.0` (`firebase-ai`, `firebase-firestore`, `firebase-auth`, `firebase-appcheck-recaptcha`, plus debug-only `firebase-appcheck-debug`)
  - Jetpack Compose BOM `2024.09.00` (`material3`, `material-icons-extended`, `ui`, `ui-graphics`, `activity-compose`)
  - Jetpack Lifecycle `2.8.7` (`lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`), DataStore `1.1.7`, Credential Manager `1.5.0`, GoogleId `1.1.1`, OkHttp `4.12.0`

### Common Gradle Commands
```bash
# Verify release Kotlin compilation and release lint
./gradlew :app:compileReleaseKotlin :app:lintVitalRelease

# Run local JVM unit tests (SHA-256 ledger integrity, AI triage, polygon geofencing)
./gradlew :app:testDebugUnitTest \
  --tests "com.example.GeofencePolygonUnitTest" \
  --tests "com.example.AuditTriageUnitTest" \
  --tests "com.example.ExampleUnitTest"
```
> **Note**: `ExampleRobolectricTest` requires network/cache access to fetch the Robolectric Android SDK 36 artifact in environments without a pre-populated `.m2`/Gradle cache.

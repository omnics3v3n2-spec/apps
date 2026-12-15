package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.createOptionalCredentialManager
import com.example.data.firebase.optionalFirebaseAuth
import com.example.data.firebase.performSignOut
import com.example.data.prefs.ConsolePreferences
import com.example.data.prefs.ConsolePreferencesRepository
import com.example.data.repository.FirestoreTrustRepository
import com.example.data.repository.LocalMockTrustRepository
import com.example.data.services.ApprovedPolygonCatalog
import com.example.data.services.FirebaseAiTriageService
import com.example.data.services.GeofenceSentinelBus
import com.example.data.services.LiveEndpointProbeService
import com.example.data.services.LocalMockAiTriageService
import com.example.data.services.LocalMockProbeService
import com.example.data.wal.PersistentWalLineageStore
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.TrustConsoleShell
import com.example.ui.theme.FairchildTrustTheme
import com.example.viewmodel.TrustAgentViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before any Firebase AI Logic / Firestore calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val appContext = applicationContext
        val prefsRepository = ConsolePreferencesRepository(appContext)

        setContent {
            val preferences by prefsRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = ConsolePreferences()
            )
            val scope = rememberCoroutineScope()
            val credentialManager = remember { createOptionalCredentialManager(this@MainActivity) }
            val firebaseAuth = remember { optionalFirebaseAuth(appContext) }

            var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
            var showSettingsDialog by remember { mutableStateOf(false) }

            DisposableEffect(firebaseAuth) {
                val auth = firebaseAuth
                if (auth == null) {
                    onDispose {}
                } else {
                    val listener = FirebaseAuth.AuthStateListener { state ->
                        currentUser = state.currentUser
                    }
                    auth.addAuthStateListener(listener)
                    onDispose {
                        auth.removeAuthStateListener(listener)
                    }
                }
            }

            // Sync persisted geofence polygon & admin-lock preference into GeofenceSentinelBus
            LaunchedEffect(preferences.geofenceAdminRestrictionEnabled) {
                GeofenceSentinelBus.setAdminRestrictionEnabled(preferences.geofenceAdminRestrictionEnabled)
            }
            LaunchedEffect(
                preferences.geofencePolygonId,
                preferences.geofenceZoneName,
                preferences.geofenceLat,
                preferences.geofenceLon,
                preferences.geofenceRadiusMeters
            ) {
                val resolved = ApprovedPolygonCatalog.resolveById(
                    polygonId = preferences.geofencePolygonId,
                    customName = preferences.geofenceZoneName,
                    customLat = preferences.geofenceLat,
                    customLon = preferences.geofenceLon,
                    customRadiusMeters = preferences.geofenceRadiusMeters
                )
                if (GeofenceSentinelBus.snapshot.value.activePolygon.id != resolved.id) {
                    GeofenceSentinelBus.selectPolygon(resolved, resetMockToInside = true)
                }
            }

            FairchildTrustTheme(
                themeMode = preferences.themeMode,
                highContrast = preferences.sentinelHighContrast,
                largeText = preferences.sentinelLargeText
            ) {
                if (preferences.offlineMockMode) {
                    // Purely local zero-API workspace powered by assets/offline_mock_workspace.json
                    key("offline_mock_session") {
                        val mockViewModel: TrustAgentViewModel = viewModel(
                            key = "offline_mock_session",
                            factory = viewModelFactory {
                                initializer {
                                    val walStore = PersistentWalLineageStore(appContext, "offline_mock_user")
                                    TrustAgentViewModel(
                                        repository = LocalMockTrustRepository(appContext, walStore),
                                        probeService = LocalMockProbeService(appContext),
                                        aiService = LocalMockAiTriageService(appContext),
                                        walStore = walStore,
                                        currentUserId = "offline_mock_user"
                                    )
                                }
                            }
                        )
                        TrustConsoleShell(
                            viewModel = mockViewModel,
                            preferences = preferences,
                            onOpenSettings = { showSettingsDialog = true },
                            onToggleHighContrast = { enabled ->
                                scope.launch { prefsRepository.setSentinelHighContrast(enabled) }
                            },
                            onToggleLargeText = { enabled ->
                                scope.launch { prefsRepository.setSentinelLargeText(enabled) }
                            },
                            onToggleReducedMotion = { enabled ->
                                scope.launch { prefsRepository.setSentinelReducedMotion(enabled) }
                            },
                            onToggleSpokenAlerts = { enabled ->
                                scope.launch { prefsRepository.setSentinelSpokenAlerts(enabled) }
                            },
                            onSaveGeofenceZone = { name, lat, lon, radius, projected ->
                                scope.launch {
                                    prefsRepository.updateGeofenceZone(name, lat, lon, radius, projected)
                                }
                            },
                            onSelectGeofencePolygonId = { polygonId ->
                                scope.launch { prefsRepository.setGeofencePolygonId(polygonId) }
                            },
                            onToggleGeofenceAdminRestriction = { enabled ->
                                scope.launch { prefsRepository.setGeofenceAdminRestrictionEnabled(enabled) }
                            }
                        )
                        if (showSettingsDialog) {
                            SettingsDialog(
                                preferences = preferences,
                                signedInEmail = currentUser?.email,
                                onToggleOfflineMockMode = { enabled ->
                                    scope.launch { prefsRepository.setOfflineMockMode(enabled) }
                                },
                                onResetMockData = { mockViewModel.resetMockWorkspace() },
                                onSelectThemeMode = { mode ->
                                    scope.launch { prefsRepository.setThemeMode(mode) }
                                },
                                onToggleStrictAiInit = { strict ->
                                    scope.launch { prefsRepository.setStrictModeratedAiInit(strict) }
                                },
                                onToggleBiometricGate = { enabled ->
                                    scope.launch { prefsRepository.setBiometricGateEnabled(enabled) }
                                },
                                onToggleGeofenceAdminRestriction = { enabled ->
                                    scope.launch { prefsRepository.setGeofenceAdminRestrictionEnabled(enabled) }
                                },
                                onSignOut = if (currentUser != null) {
                                    {
                                        showSettingsDialog = false
                                        performSignOut(appContext, credentialManager, scope) {
                                            currentUser = null
                                        }
                                    }
                                } else null,
                                onDismiss = { showSettingsDialog = false }
                            )
                        }
                    }
                } else {
                    val activeUser = currentUser
                    if (activeUser == null) {
                        AuthScreen(
                            onAuthSuccess = {
                                currentUser = firebaseAuth?.currentUser
                            },
                            onEnableOfflineMockMode = {
                                scope.launch { prefsRepository.setOfflineMockMode(true) }
                            },
                            onOpenSettings = { showSettingsDialog = true }
                        )
                        if (showSettingsDialog) {
                            SettingsDialog(
                                preferences = preferences,
                                signedInEmail = null,
                                onToggleOfflineMockMode = { enabled ->
                                    scope.launch { prefsRepository.setOfflineMockMode(enabled) }
                                },
                                onResetMockData = null,
                                onSelectThemeMode = { mode ->
                                    scope.launch { prefsRepository.setThemeMode(mode) }
                                },
                                onToggleStrictAiInit = { strict ->
                                    scope.launch { prefsRepository.setStrictModeratedAiInit(strict) }
                                },
                                onToggleBiometricGate = { enabled ->
                                    scope.launch { prefsRepository.setBiometricGateEnabled(enabled) }
                                },
                                onToggleGeofenceAdminRestriction = { enabled ->
                                    scope.launch { prefsRepository.setGeofenceAdminRestrictionEnabled(enabled) }
                                },
                                onSignOut = null,
                                onDismiss = { showSettingsDialog = false }
                            )
                        }
                    } else {
                        val uid = activeUser.uid
                        key(uid) {
                            val liveViewModel: TrustAgentViewModel = viewModel(
                                key = uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val walStore = PersistentWalLineageStore(appContext, uid)
                                        TrustAgentViewModel(
                                            repository = FirestoreTrustRepository(appContext),
                                            probeService = LiveEndpointProbeService(),
                                            aiService = FirebaseAiTriageService(),
                                            walStore = walStore,
                                            currentUserId = uid
                                        )
                                    }
                                }
                            )
                            TrustConsoleShell(
                                viewModel = liveViewModel,
                                preferences = preferences,
                                onOpenSettings = { showSettingsDialog = true },
                                onToggleHighContrast = { enabled ->
                                    scope.launch { prefsRepository.setSentinelHighContrast(enabled) }
                                },
                                onToggleLargeText = { enabled ->
                                    scope.launch { prefsRepository.setSentinelLargeText(enabled) }
                                },
                                onToggleReducedMotion = { enabled ->
                                    scope.launch { prefsRepository.setSentinelReducedMotion(enabled) }
                                },
                                onToggleSpokenAlerts = { enabled ->
                                    scope.launch { prefsRepository.setSentinelSpokenAlerts(enabled) }
                                },
                                onSaveGeofenceZone = { name, lat, lon, radius, projected ->
                                    scope.launch {
                                        prefsRepository.updateGeofenceZone(name, lat, lon, radius, projected)
                                    }
                                },
                                onSelectGeofencePolygonId = { polygonId ->
                                    scope.launch { prefsRepository.setGeofencePolygonId(polygonId) }
                                },
                                onToggleGeofenceAdminRestriction = { enabled ->
                                    scope.launch { prefsRepository.setGeofenceAdminRestrictionEnabled(enabled) }
                                }
                            )
                            if (showSettingsDialog) {
                                SettingsDialog(
                                    preferences = preferences,
                                    signedInEmail = activeUser.email,
                                    onToggleOfflineMockMode = { enabled ->
                                        scope.launch { prefsRepository.setOfflineMockMode(enabled) }
                                    },
                                    onResetMockData = null,
                                    onSelectThemeMode = { mode ->
                                        scope.launch { prefsRepository.setThemeMode(mode) }
                                    },
                                    onToggleStrictAiInit = { strict ->
                                        scope.launch { prefsRepository.setStrictModeratedAiInit(strict) }
                                    },
                                    onToggleBiometricGate = { enabled ->
                                        scope.launch { prefsRepository.setBiometricGateEnabled(enabled) }
                                    },
                                    onToggleGeofenceAdminRestriction = { enabled ->
                                        scope.launch { prefsRepository.setGeofenceAdminRestrictionEnabled(enabled) }
                                    },
                                    onSignOut = {
                                        showSettingsDialog = false
                                        performSignOut(appContext, credentialManager, scope) {
                                            currentUser = null
                                        }
                                    },
                                    onDismiss = { showSettingsDialog = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

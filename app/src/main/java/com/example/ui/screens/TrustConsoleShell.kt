package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.prefs.ConsolePreferences
import com.example.data.services.GeofenceBreachState
import com.example.data.services.GeofenceLocationSource
import com.example.data.services.GeofenceRuntimeSnapshot
import com.example.data.services.GeofenceSentinelBus
import com.example.ui.components.AiTaskBanner
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTrustColors
import com.example.viewmodel.AuditTriageScope
import com.example.viewmodel.TrustAgentViewModel
import kotlin.math.roundToInt

enum class ConsoleTab(val label: String, val icon: ImageVector, val testTag: String) {
    GATES("Gates", Icons.Rounded.Shield, "nav_gates"),
    ENDPOINTS("Endpoints", Icons.Rounded.Public, "nav_endpoints"),
    REMEDIATE("Remediate", Icons.Rounded.Build, "nav_remediate"),
    LEDGER("Ledger", Icons.Rounded.HistoryEdu, "nav_ledger"),
    ISLAND("Island", Icons.Rounded.Landscape, "nav_island"),
    LLM_HUB("LLM Hub", Icons.Rounded.AutoAwesome, "nav_llm_hub")
}

@Composable
fun TrustConsoleShell(
    viewModel: TrustAgentViewModel,
    preferences: ConsolePreferences,
    onOpenSettings: () -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onToggleLargeText: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleSpokenAlerts: (Boolean) -> Unit,
    onSaveGeofenceZone: (name: String, lat: Double, lon: Double, radiusMeters: Float, projectedOnRadar: Boolean) -> Unit,
    onSelectGeofencePolygonId: (String) -> Unit,
    onToggleGeofenceAdminRestriction: (Boolean) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val geofenceSnapshot by GeofenceSentinelBus.snapshot.collectAsStateWithLifecycle()
    val trustColors = LocalTrustColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(ConsoleTab.GATES) }
    var showDbAgent by rememberSaveable { mutableStateOf(false) }
    var showSentinel by rememberSaveable { mutableStateOf(false) }
    var sentinelInitialTab by rememberSaveable { mutableStateOf(SentinelSubTab.ACCESSIBILITY) }

    BackHandler(enabled = !showDbAgent && !showSentinel && currentTab != ConsoleTab.GATES) {
        currentTab = ConsoleTab.GATES
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissSnackbar()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!showDbAgent && !showSentinel) {
                    ConsoleTopHeader(
                        isOfflineMock = uiState.isOfflineMock,
                        isWideScreen = isWideScreen,
                        geofenceSnapshot = geofenceSnapshot,
                        onOpenGeofence = {
                            sentinelInitialTab = SentinelSubTab.GEOFENCE
                            showSentinel = true
                        },
                        onOpenSentinel = {
                            sentinelInitialTab = SentinelSubTab.ACCESSIBILITY
                            showSentinel = true
                        },
                        onOpenDbAgent = { showDbAgent = true },
                        onOpenSettings = onOpenSettings
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen && !showDbAgent && !showSentinel) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (showDbAgent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    DbAgentScreen(
                        uiState = uiState,
                        onBack = { showDbAgent = false },
                        onRunDbAgentQuery = viewModel::runDbAgentQuery,
                        onClearDbAgentError = viewModel::clearDbAgentError,
                        onVerifyChain = viewModel::verifyLedgerIntegrity,
                        onSealAuditReport = viewModel::sealDbAgentAudit,
                        onFileConcern = viewModel::createConcern,
                        onBuildSnapshotJson = viewModel::buildWorkspaceSnapshotJson,
                        modifier = Modifier.widthIn(max = 1200.dp)
                    )
                }
            } else if (showSentinel) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    AccessibilitySentinelScreen(
                        preferences = preferences,
                        initialTab = sentinelInitialTab,
                        onBack = { showSentinel = false },
                        onToggleHighContrast = onToggleHighContrast,
                        onToggleLargeText = onToggleLargeText,
                        onToggleReducedMotion = onToggleReducedMotion,
                        onToggleSpokenAlerts = onToggleSpokenAlerts,
                        onSaveGeofenceZone = onSaveGeofenceZone,
                        onSelectGeofencePolygonId = onSelectGeofencePolygonId,
                        onToggleGeofenceAdminRestriction = onToggleGeofenceAdminRestriction,
                        onSealSentinelAudit = viewModel::sealSentinelOrGeofenceAudit,
                        onFileAccessibilityConcern = viewModel::createConcern,
                        onTriggerPerimeterLockdown = viewModel::executeGeofencePerimeterLockdown,
                        modifier = Modifier.widthIn(max = 1200.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Spacer(Modifier.size(8.dp))
                            ConsoleTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            NavigationRailItem(
                                selected = false,
                                onClick = {
                                    sentinelInitialTab = SentinelSubTab.ACCESSIBILITY
                                    showSentinel = true
                                },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AccessibilityNew,
                                        contentDescription = "Accessibility Sentinel & Geofence",
                                        tint = trustColors.verified
                                    )
                                },
                                label = { Text("Sentinel") },
                                modifier = Modifier.testTag("rail_sentinel_button")
                            )
                            NavigationRailItem(
                                selected = false,
                                onClick = { showDbAgent = true },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = "DB Agent",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                label = { Text("DB Agent") },
                                modifier = Modifier.testTag("rail_dbagent_button")
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        VerticalDivider(color = trustColors.hairline)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 1200.dp)
                        ) {
                            AnimatedVisibility(visible = geofenceSnapshot.requiresLockdownAttention) {
                                GlobalGeofenceBoundaryBanner(
                                    snapshot = geofenceSnapshot,
                                    onOpenGeofenceMap = {
                                        sentinelInitialTab = SentinelSubTab.GEOFENCE
                                        showSentinel = true
                                    },
                                    onReturnInsideMockZone = {
                                        val insideWp = geofenceSnapshot.activePolygon.mockWaypoints.firstOrNull()
                                        val targetPt = insideWp?.point ?: geofenceSnapshot.activePolygon.centroid()
                                        GeofenceSentinelBus.setMockLocation(
                                            targetPt,
                                            insideWp?.label ?: "Inside Core"
                                        )
                                    },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }

                            AiTaskBanner(
                                aiTaskState = uiState.aiTaskState,
                                onDismiss = viewModel::dismissAiResult,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )

                            if (uiState.streamError != null) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                        .testTag("stream_error_banner"),
                                    shape = MaterialTheme.shapes.medium,
                                    color = trustColors.tamperContainer,
                                    border = BorderStroke(1.dp, trustColors.tamper)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = "Sync error",
                                            tint = trustColors.tamper
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = uiState.streamError!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            if (uiState.isLoading && uiState.trustGates.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = if (uiState.isOfflineMock) {
                                                "Loading Offline Mock JSON Workspace..."
                                            } else {
                                                "Syncing Sovereign Governance Workspace..."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                when (currentTab) {
                                    ConsoleTab.GATES -> TrustGatesTab(
                                        uiState = uiState,
                                        isWideScreen = isWideScreen,
                                        biometricGateEnabled = preferences.biometricGateEnabled,
                                        onSelectTrackFilter = viewModel::setTrackFilter,
                                        onSelectGate = viewModel::selectGate,
                                        onToggleGateSeal = viewModel::toggleGateSeal,
                                        onMoveGateTrack = viewModel::moveGateTrack,
                                        onRunGateAiTriage = { gate -> viewModel.runGateAiTriage(gate) },
                                        onCreateGate = viewModel::createTrustGate,
                                        onToggleFlag = viewModel::toggleFeatureFlag,
                                        onPromoteFlag = viewModel::promoteFeatureFlag,
                                        onRestoreKilledFlag = viewModel::restoreKilledFlag,
                                        onTripKillSwitch = viewModel::triggerKillSwitch,
                                        onCreateFlag = viewModel::createFeatureFlag,
                                        onExecuteGeofenceLockdown = viewModel::executeGeofencePerimeterLockdown,
                                        onOpenGeofenceZone = {
                                            sentinelInitialTab = SentinelSubTab.GEOFENCE
                                            showSentinel = true
                                        },
                                        onQuickAuditTriage = {
                                            viewModel.runAuditLogAiAnalysis(AuditTriageScope.ALL_EVENTS)
                                            currentTab = ConsoleTab.LEDGER
                                        },
                                        onNotifyBiometricResult = viewModel::notifySignedExportAction
                                    )

                                    ConsoleTab.ENDPOINTS -> EndpointsTab(
                                        uiState = uiState,
                                        strictModeratedAiInit = preferences.strictModeratedAiInit,
                                        onProbeEndpoint = viewModel::probeEndpoint,
                                        onSweepAllEndpoints = viewModel::sweepAllEndpoints,
                                        onRollbackBaseline = viewModel::rollbackEndpointBaseline,
                                        onRunModeratedAiInit = viewModel::runModeratedEndpointInit,
                                        onAddEndpoint = viewModel::addEndpoint,
                                        onImportManifest = viewModel::importManifestJson
                                    )

                                    ConsoleTab.REMEDIATE -> RemediationTab(
                                        uiState = uiState,
                                        onToggleStep = viewModel::toggleConcernStep,
                                        onGenerateAiPlaybook = viewModel::generateAiPlaybook,
                                        onTransitionStatus = viewModel::transitionConcernStatus,
                                        onCreateConcern = viewModel::createConcern
                                    )

                                    ConsoleTab.LEDGER -> AuditLedgerTab(
                                        uiState = uiState,
                                        biometricGateEnabled = preferences.biometricGateEnabled,
                                        onVerifyChain = viewModel::verifyLedgerIntegrity,
                                        onFlushWalCheckpoint = { viewModel.flushWalLineageCheckpoint(anchorToCloudLedger = true) },
                                        onRequestSignedExport = viewModel::generateSignedWalExport,
                                        onVerifySignedExport = viewModel::verifyCurrentSignedWalExport,
                                        onSealVerificationResult = { summary ->
                                            viewModel.sealSentinelOrGeofenceAudit("Signed C2 Receipt Verification", summary)
                                        },
                                        onNotifySignedExportAction = viewModel::notifySignedExportAction,
                                        onDismissSignedExport = viewModel::dismissSignedWalExport,
                                        onAnalyzeAuditLogs = { scope -> viewModel.runAuditLogAiAnalysis(scope) },
                                        onTriageFlaggedReceipt = viewModel::triageFlaggedWalReceipt,
                                        onTriageFlaggedLedgerEntry = viewModel::triageFlaggedLedgerEntry,
                                        onQuickInstallRecommendation = viewModel::quickInstallAuditRecommendation,
                                        onQuickInstallAllRecommendations = viewModel::quickInstallAllAuditRecommendations,
                                        onCreateConcernFromRecommendation = viewModel::createConcernFromAuditRecommendation,
                                        onSealAuditAiReport = viewModel::sealAuditAiReportToLedger,
                                        onClearAuditAiError = viewModel::clearAuditAiError,
                                        onDismissAuditAiReport = viewModel::dismissAuditAiReport,
                                         onExportGovernanceReport = viewModel::generateGovernanceReport,
                                         onDismissGovernanceExport = viewModel::dismissGovernanceExport
                                    )

                                    ConsoleTab.ISLAND -> IslandSimTab(
                                        uiState = uiState,
                                        preferences = preferences,
                                        isWideScreen = isWideScreen,
                                        onLogSnapshotToLedger = viewModel::logIslandSnapshot,
                                        onOpenGeofenceConfig = {
                                            sentinelInitialTab = SentinelSubTab.GEOFENCE
                                            showSentinel = true
                                        },
                                        onGenerateWarRoomScenario = viewModel::generateWarRoomScenario,
                                        onDismissWarRoomScenario = viewModel::dismissWarRoomScenario
                                    )

                                     ConsoleTab.LLM_HUB -> LlmHubTab(
                                         uiState = uiState
                                     )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleTopHeader(
    isOfflineMock: Boolean,
    isWideScreen: Boolean,
    geofenceSnapshot: GeofenceRuntimeSnapshot,
    onOpenGeofence: () -> Unit,
    onOpenSentinel: () -> Unit,
    onOpenDbAgent: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val trustColors = LocalTrustColors.current
    val zoneColor = when (geofenceSnapshot.state) {
        GeofenceBreachState.INSIDE_ZONE -> trustColors.verified
        GeofenceBreachState.PERIMETER_WARNING -> trustColors.drift
        GeofenceBreachState.OUTSIDE_BREACH -> trustColors.tamper
        GeofenceBreachState.AWAITING_FIX -> MaterialTheme.colorScheme.secondary
    }
    val zonePillLabel = when {
        geofenceSnapshot.isAdminActionRestricted -> "OUTSIDE • LOCKED"
        geofenceSnapshot.state == GeofenceBreachState.OUTSIDE_BREACH -> "OUTSIDE ZONE"
        geofenceSnapshot.state == GeofenceBreachState.PERIMETER_WARNING -> "BUFFER ALERT"
        geofenceSnapshot.state == GeofenceBreachState.INSIDE_ZONE -> "ZONE OK"
        else -> "NO FIX"
    }

    Column {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = stringResource(R.string.app_name),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.console_brand_header),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clickable(onClick = onOpenSettings)
                            .testTag("top_mode_badge")
                    ) {
                        Icon(
                            imageVector = if (isOfflineMock) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = if (isOfflineMock) trustColors.verified else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isOfflineMock) {
                                "OFFLINE MOCK • ZERO API"
                            } else {
                                "LIVE CLOUD • HYBRID CACHE"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = if (isOfflineMock) trustColors.verified else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Quick Geofence Zone Status Pill (jumps directly to Polygon Geofence Map)
                Surface(
                    onClick = onOpenGeofence,
                    shape = RoundedCornerShape(8.dp),
                    color = zoneColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, zoneColor.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("top_geofence_zone_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (geofenceSnapshot.isAdminActionRestricted) Icons.Rounded.LocationOff else Icons.Rounded.Radar,
                            contentDescription = "Open Geofenced Polygon Zone",
                            tint = zoneColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isWideScreen) zonePillLabel else zonePillLabel.substringBefore(" •"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = zoneColor,
                            maxLines = 1
                        )
                    }
                }

                // Accessibility Sentinel Launcher
                IconButton(
                    onClick = onOpenSentinel,
                    modifier = Modifier.testTag("top_sentinel_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = "Accessibility Sentinel & Geofenced Zone",
                        tint = trustColors.verified
                    )
                }

                // Prominent DB Agent Console Launcher
                Surface(
                    onClick = onOpenDbAgent,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("top_dbagent_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = "Open DB Agent",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isWideScreen) "DB AGENT" else "DB",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.width(2.dp))

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("top_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Console Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(color = trustColors.hairline)
    }
}

@Composable
private fun GlobalGeofenceBoundaryBanner(
    snapshot: GeofenceRuntimeSnapshot,
    onOpenGeofenceMap: () -> Unit,
    onReturnInsideMockZone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trustColors = LocalTrustColors.current
    val isBreach = snapshot.state == GeofenceBreachState.OUTSIDE_BREACH
    val accent = if (isBreach) trustColors.tamper else trustColors.drift
    val distMeters = snapshot.distanceToBoundaryMeters?.roundToInt()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("global_geofence_boundary_banner"),
        shape = MaterialTheme.shapes.medium,
        color = if (isBreach) trustColors.tamperContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isBreach) Icons.Rounded.LocationOff else Icons.Rounded.Radar,
                        contentDescription = "Geofence boundary alert",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (snapshot.isAdminActionRestricted) {
                            "OUTSIDE POLYGON • ADMIN ACTIONS RESTRICTED"
                        } else if (isBreach) {
                            "OUTSIDE APPROVED POLYGON BREACH"
                        } else {
                            "GEOFENCE BOUNDARY BUFFER ALERT"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TelemetryPill(text = snapshot.locationSource.label, color = accent)
            }

            val detail = if (isBreach) {
                "${snapshot.zoneName}: ${distMeters ?: 0}m outside approved ${snapshot.activePolygon.vertices.size}-vertex polygon. " +
                    if (snapshot.isAdminActionRestricted) "TrustGate mutations, flag changes, kill-switches, manifest imports & signed exports are locked."
                    else "Admin restriction enforcement is currently paused in settings."
            } else {
                "${snapshot.zoneName}: ${distMeters ?: 0}m from polygon boundary (buffer ${snapshot.activePolygon.bufferMeters.roundToInt()}m). Exiting perimeter will lock administrative actions."
            }

            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenGeofenceMap,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("banner_open_geofence_map_button")
                ) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Polygon Map", style = MaterialTheme.typography.labelSmall, color = accent)
                }

                if (isBreach && snapshot.locationSource == GeofenceLocationSource.MOCK_POLYGON) {
                    Button(
                        onClick = onReturnInsideMockZone,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = trustColors.verified),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("banner_return_inside_zone_button")
                    ) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Return Inside Zone", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}


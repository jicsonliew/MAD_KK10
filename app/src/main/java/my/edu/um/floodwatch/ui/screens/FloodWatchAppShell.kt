package my.edu.um.floodwatch.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import my.edu.um.floodwatch.ui.components.BenchmarkStatusPill
import my.edu.um.floodwatch.ui.components.OfflineModeBanner
import my.edu.um.floodwatch.ui.components.icon
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary

private enum class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    MAP("map", "UM Map", Icons.Filled.Map),
    FEED("feed", "Reports", Icons.Filled.DynamicFeed),
    AI_ADVISOR("ai", "AI Advisor", Icons.Filled.AutoAwesome),
    SAFETY("safety", "Safety", Icons.Filled.HealthAndSafety),
    PROFILE("profile", "Profile", Icons.Filled.ManageAccounts)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloodWatchAppShell(viewModel: FloodWatchViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showBenchmarkDialog by rememberSaveable { mutableStateOf(false) }
    var pendingReportZoneId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }
    }

    if (uiState.isBootstrapping) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            CircularProgressIndicator(color = UmNavyPrimary)
        }
        return
    }

    if (!uiState.profile.isLoggedIn) {
        AuthScreen(
            selectedCommuteMode = uiState.profile.commuteMode,
            registeredAccountsCount = uiState.registeredAccountsCount,
            isAuthSubmitting = uiState.isAuthSubmitting,
            errorMessage = uiState.authErrorMessage,
            statusMessage = uiState.snackbarMessage,
            onSelectCommuteMode = viewModel::selectCommuteMode,
            onLoginUmCredentials = viewModel::loginWithUmCredentials,
            onRegisterUmAccount = viewModel::registerUmAccount,
            onResendVerification = viewModel::resendVerificationEmail,
            onForgotPassword = viewModel::sendPasswordResetEmail,
            onContinueAsGuest = viewModel::continueAsGuest,
            onClearError = viewModel::clearAuthError
        )
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: BottomNavDestination.MAP.route

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = UmNavyDark,
                        titleContentColor = Color.White
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = UmGoldAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "UM FloodWatch",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Universiti Malaya • SDG 13",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            // Active Commute Mode quick indicator
                            Surface(
                                color = Color(0x26FFFFFF),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, UmGoldAccent),
                                modifier = Modifier.clickable {
                                    navigateToTab(BottomNavDestination.PROFILE.route)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = uiState.profile.commuteMode.icon(),
                                        contentDescription = null,
                                        tint = UmGoldAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = uiState.profile.commuteMode.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }

                            // NFR 1 (<3000ms) subtle load-time benchmark metric pill
                            BenchmarkStatusPill(
                                benchmark = uiState.benchmark,
                                onClick = { showBenchmarkDialog = true }
                            )
                        }
                    }
                )

                // NFR 2: Automatic Offline Mode Banner
                if (!uiState.isOnline) {
                    OfflineModeBanner(
                        isSimulatedOffline = uiState.isSimulatedOffline,
                        lastSyncEpochMs = uiState.benchmark.lastSyncEpochMs,
                        onDisableSimulation = if (uiState.isSimulatedOffline) {
                            { viewModel.setSimulatedOfflineMode(false) }
                        } else {
                            null
                        }
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                BottomNavDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(dest.route) },
                        icon = {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label
                            )
                        },
                        label = {
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = UmNavyPrimary,
                            indicatorColor = UmNavyPrimary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            if (uiState.profile.role == my.edu.um.floodwatch.domain.model.UserRole.GUEST ||
                uiState.profile.isDemoAccount || !uiState.profile.isEmailVerified
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Read-only access. A verified UM Firebase account is required to publish reports or vote.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            NavHost(
                navController = navController,
                startDestination = BottomNavDestination.MAP.route,
                modifier = Modifier.fillMaxSize().weight(1f)
            ) {
            composable(BottomNavDestination.MAP.route) {
                MapScreen(
                    uiState = uiState,
                    onSelectLayer = viewModel::selectMapLayer,
                    onSelectZone = viewModel::selectMapZone,
                    onToggleSubscribe = viewModel::toggleZoneSubscription,
                    onOpenReportForZone = { zoneId ->
                        pendingReportZoneId = zoneId
                        navigateToTab(BottomNavDestination.FEED.route)
                    },
                    onOpenDetourForZone = { zoneId ->
                        viewModel.selectDetourTarget(zoneId)
                        navigateToTab(BottomNavDestination.SAFETY.route)
                    },
                    onOpenAiAdvisor = {
                        navigateToTab(BottomNavDestination.AI_ADVISOR.route)
                    }
                )
            }

            composable(BottomNavDestination.FEED.route) {
                CommunityFeedScreen(
                    uiState = uiState,
                    initialReportZoneId = pendingReportZoneId,
                    onConsumeInitialReportZone = { pendingReportZoneId = null },
                    onSetSortOption = viewModel::setFeedSort,
                    onSetFilterZone = viewModel::setFeedZoneFilter,
                    onUpvoteStillFlooded = viewModel::upvoteReportStillFlooded,
                    onMarkAsCleared = viewModel::markReportCleared,
                    onVerifyPhoto = viewModel::runAiPhotoVerification,
                    onClearPhotoVerification = viewModel::clearPhotoVerification,
                    onSubmitReport = { zoneId, hazard, depth, desc, uri ->
                        viewModel.submitReport(zoneId, hazard, depth, desc, uri) {}
                    }
                )
            }

            composable(BottomNavDestination.AI_ADVISOR.route) {
                AiAdvisorScreen(
                    uiState = uiState,
                    onRefreshSummary = viewModel::refreshStormSummary,
                    onAskQuestion = viewModel::askAiQuestion,
                    onSetSimulatedRainfall = viewModel::setSimulatedRainfall
                )
            }

            composable(BottomNavDestination.SAFETY.route) {
                SafetyEmergencyScreen(
                    uiState = uiState,
                    detourRecommendation = viewModel.computeCurrentDetour(),
                    onSelectDetourTarget = viewModel::selectDetourTarget
                )
            }

            composable(BottomNavDestination.PROFILE.route) {
                ProfileSettingsScreen(
                    uiState = uiState,
                    onSelectCommuteMode = viewModel::selectCommuteMode,
                    onToggleZoneSubscription = viewModel::toggleZoneSubscription,
                    onSimulate5PmStorm = viewModel::trigger5PmStormAlertDemo,
                    onResetDemoData = viewModel::resetDemoCampusData,
                    onToggleSimulatedOffline = viewModel::setSimulatedOfflineMode,
                    onFlushOfflineQueue = viewModel::flushOfflineQueueManual,
                    onChangePassword = viewModel::changePassword,
                    onClearPasswordError = viewModel::clearPasswordChangeError,
                    onSignOut = viewModel::signOut
                )
            }
            }
        }
    }

    if (showBenchmarkDialog) {
        val totalMs = uiState.benchmark.mapDataQueryMs + uiState.benchmark.feedQueryMs
        AlertDialog(
            onDismissRequest = { showBenchmarkDialog = false },
            title = { Text("NFR 1 & NFR 2 Telemetry Benchmark") },
            text = {
                Text(
                    text = buildString {
                        appendLine("Measured local Room query time: $totalMs ms")
                        appendLine("Compose screen render time is not measured by this benchmark.")
                        appendLine()
                        appendLine("• App data initialization: ${uiState.benchmark.startupInitializationMs} ms")
                        appendLine("• Campus zone Room query (${uiState.benchmark.cachedZonesCount} zones): ${uiState.benchmark.mapDataQueryMs} ms")
                        appendLine("• Community Feed Query (${uiState.benchmark.cachedReportsCount} reports): ${uiState.benchmark.feedQueryMs} ms")
                        appendLine("• Network State: ${if (uiState.isOnline) "Online" else "Offline Mode (Room Cache Active)"}")
                        appendLine("• AI Engine: ${if (uiState.isGeminiConfigured) "Gemini 2.5 Flash API Configured" else "Heuristic CV + Campus NLP Fallback"}")
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showBenchmarkDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

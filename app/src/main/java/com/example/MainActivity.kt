package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.configureAppCheck
import com.example.ui.LanDeckViewModel
import com.example.ui.screens.ControlDeckScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.GuideSubTab
import com.example.ui.screens.HostsScreen
import com.example.ui.screens.PairHostSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LanDeckTheme

private enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOSTS("hosts", "Hosts", Icons.Rounded.Devices, Icons.Outlined.Devices),
    DECK("deck", "Deck", Icons.Rounded.Gamepad, Icons.Outlined.Gamepad),
    GUIDE("guide", "Guide", Icons.Rounded.TravelExplore, Icons.Outlined.TravelExplore),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val vm: LanDeckViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()

            LanDeckTheme(darkTheme = prefs.darkTheme) {
                LanDeckApp(vm = vm)
            }
        }
    }
}

@Composable
private fun LanDeckApp(vm: LanDeckViewModel) {
    val hosts by vm.hosts.collectAsStateWithLifecycle()
    val macros by vm.macros.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val discovered by vm.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by vm.isScanning.collectAsStateWithLifecycle()
    val scanMessage by vm.scanMessage.collectAsStateWithLifecycle()
    val localNet by vm.localNet.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val screenState by vm.screenState.collectAsStateWithLifecycle()
    val pairing by vm.pairing.collectAsStateWithLifecycle()
    val netGuideState by vm.netGuideState.collectAsStateWithLifecycle()
    val guideHistory by vm.guideHistory.collectAsStateWithLifecycle()
    val snackbarMsg by vm.snackbarMessage.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(AppDestination.HOSTS) }
    var guideSubTab by remember { mutableStateOf(GuideSubTab.NET_GUIDE) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentDestination != AppDestination.HOSTS) {
        currentDestination = AppDestination.HOSTS
    }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.consumeSnackbar()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                if (currentDestination == AppDestination.HOSTS) {
                    FloatingActionButton(
                        onClick = { vm.openPairingSheet() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("hosts_fab_add"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Pair a new PC",
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                when (currentDestination) {
                    AppDestination.HOSTS -> HostsScreen(
                        hosts = hosts,
                        discoveredDevices = discovered,
                        isScanning = isScanning,
                        scanMessage = scanMessage,
                        localNet = localNet,
                        session = session,
                        onRefreshNetwork = vm::refreshLocalNetwork,
                        onToggleScan = vm::toggleLanScan,
                        onPairManual = { vm.openPairingSheet() },
                        onPairDiscovered = { vm.openPairingSheet(it) },
                        onOpenHostDeck = { host ->
                            vm.selectHost(host)
                            currentDestination = AppDestination.DECK
                        },
                        onWakeHost = vm::sendWakeOnLan,
                        onDeleteHost = vm::deleteHost,
                        onOpenSetupScript = {
                            guideSubTab = GuideSubTab.WINDOWS_MSI
                            currentDestination = AppDestination.GUIDE
                        },
                    )

                    AppDestination.DECK -> ControlDeckScreen(
                        hosts = hosts,
                        macros = macros,
                        session = session,
                        screenState = screenState,
                        hapticsEnabled = prefs.hapticsEnabled,
                        keepScreenAwake = prefs.keepScreenAwake,
                        onSelectHost = vm::selectHost,
                        onReconnect = vm::connectToHost,
                        onWakeHost = vm::sendWakeOnLan,
                        onOpenHostsTab = { currentDestination = AppDestination.HOSTS },
                        onMouseMove = vm::sendMouseMove,
                        onMouseClick = vm::sendMouseClick,
                        onMouseAbs = vm::sendMouseAbs,
                        onScroll = vm::sendScroll,
                        onSendText = vm::sendText,
                        onSendKeyCombo = vm::sendKeyCombo,
                        onMediaAction = vm::sendMediaAction,
                        onPowerAction = vm::sendPowerAction,
                        onRunMacro = vm::runMacro,
                        onAddMacro = { label, combo -> vm.addMacro(label, combo) },
                        onDeleteMacro = vm::deleteMacro,
                        onStartScreenStream = vm::startScreenStream,
                        onStopScreenStream = vm::stopScreenStream,
                        onToggleScreenPause = vm::toggleScreenPause,
                        onScreenQualityChange = vm::setScreenQuality,
                        onInputModeChange = vm::setRemoteInputMode,
                        onToggleDragLock = vm::toggleDragLock,
                        onSelectMonitor = vm::selectMonitor,
                        onToggleStatsHud = vm::toggleStatsHud,
                        onPullClipboard = vm::pullClipboardFromPc,
                        onPushClipboard = vm::pushClipboardToPc,
                        onReconnectScreen = vm::reconnectScreenStream,
                    )

                    AppDestination.GUIDE -> GuideScreen(
                        initialSubTab = guideSubTab,
                        netGuideState = netGuideState,
                        history = guideHistory,
                        onAskNetGuide = vm::askNetGuide,
                        onNotify = vm::showSnackbar,
                    )

                    AppDestination.SETTINGS -> SettingsScreen(
                        prefs = prefs,
                        localNet = localNet,
                        isKeystoreAvailable = vm.isKeystoreAvailable,
                        auditLogs = auditLogs,
                        onTrackpadSensitivity = vm::setTrackpadSensitivity,
                        onScrollSensitivity = vm::setScrollSensitivity,
                        onNaturalScrolling = vm::setNaturalScrolling,
                        onHapticsEnabled = vm::setHapticsEnabled,
                        onKeepScreenAwake = vm::setKeepScreenAwake,
                        onDarkTheme = vm::setDarkTheme,
                        onClearLogs = vm::clearAuditLogs,
                    )
                }
            }
        }

        if (pairing.isOpen) {
            PairHostSheet(
                state = pairing,
                onDismiss = vm::closePairingSheet,
                onUpdate = vm::updatePairingForm,
                onInspectCert = vm::inspectHostCertificate,
                onPairAndSave = vm::pairAndSaveHost,
                onSaveForLater = vm::saveHostProfileForLater,
                onQrScanned = vm::applyScannedQr,
            )
        }
    }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.model.MosfetToggleRequest
import com.example.ui.BatteryViewModel
import com.example.ui.screens.CellsScreen
import com.example.ui.screens.EnergyScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppleBlueLight
import com.example.ui.theme.AppleRedLight
import com.example.ui.theme.IosLightBackground
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SakoEnergyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: BatteryViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            LaunchedEffect(prefs.useDarkTheme) {
                if (prefs.useDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb()),
                        navigationBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb())
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            IosLightBackground.toArgb(),
                            IosLightBackground.toArgb()
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            IosLightBackground.toArgb(),
                            IosLightBackground.toArgb()
                        )
                    )
                }
            }
            SakoEnergyTheme(darkTheme = prefs.useDarkTheme) {
                SakoEnergyApp(viewModel = vm)
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val Destinations = listOf(
    NavDestination(AppTab.ENERGY, R.string.nav_energy, Icons.Rounded.Bolt, Icons.Outlined.Bolt, "nav_energy"),
    NavDestination(AppTab.CELLS, R.string.nav_cells, Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_cells"),
    NavDestination(AppTab.HISTORY, R.string.nav_history, Icons.Rounded.ShowChart, Icons.Outlined.ShowChart, "nav_history"),
    NavDestination(AppTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
)

@Composable
fun SakoEnergyApp(viewModel: BatteryViewModel = viewModel()) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val activeScenario by viewModel.activeScenario.collectAsStateWithLifecycle()
    val scannedDevices by viewModel.scannedDevices.collectAsStateWithLifecycle()
    val bondedDevices by viewModel.bondedDevices.collectAsStateWithLifecycle()
    val savedBatteries by viewModel.savedBatteries.collectAsStateWithLifecycle()
    val historySamples by viewModel.historySamples.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val historyRange by viewModel.historyRange.collectAsStateWithLifecycle()
    val historyMetric by viewModel.historyMetric.collectAsStateWithLifecycle()
    val consoleLogs by viewModel.consoleLogs.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pendingMosfet by viewModel.pendingMosfetRequest.collectAsStateWithLifecycle()
    val widgetCustomization by viewModel.widgetCustomization.collectAsStateWithLifecycle()

    // Re-check Bluetooth/Location/Permissions and fast-refresh telemetry every time app resumes
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                viewModel.refreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasBlePermissionsNow = remember(resumeTick) { viewModel.bleManager.hasBlePermissions() }
    val isBluetoothEnabledNow = remember(resumeTick) { viewModel.bleManager.isBluetoothEnabled }
    val isLocationEnabledNow = remember(resumeTick) { viewModel.bleManager.isLocationEnabled }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 84.dp)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                        dampingRatio = 0.9f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    (fadeIn(tween(200)) + slideInHorizontally(slideSpec) { w ->
                        if (forward) w / 12 else -w / 12
                    }) togetherWith (fadeOut(tween(150)) + slideOutHorizontally(tween(160)) { w ->
                        if (forward) -w / 16 else w / 16
                    })
                },
                modifier = Modifier.fillMaxSize(),
                label = "apple_tab_transition"
            ) { tab ->
                when (tab) {
                    AppTab.ENERGY -> EnergyScreen(
                        telemetry = telemetry,
                        connectionState = connectionState,
                        preferences = preferences,
                        activeScenario = activeScenario,
                        onSelectScenario = viewModel::selectScenario,
                        onRequestMosfet = viewModel::requestMosfetToggle,
                        onToggleDarkTheme = viewModel::setDarkTheme,
                        onOpenCells = { viewModel.selectTab(AppTab.CELLS) },
                        onOpenBleSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                        onDisconnectBle = viewModel::disconnectBle,
                        onReconnect = viewModel::refreshOnResume
                    )
                    AppTab.CELLS -> CellsScreen(
                        telemetry = telemetry,
                        preferences = preferences,
                        onNavigateHome = { viewModel.selectTab(AppTab.ENERGY) }
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        samples = historySamples,
                        events = events,
                        selectedRange = historyRange,
                        selectedMetric = historyMetric,
                        preferences = preferences,
                        onSelectRange = viewModel::selectHistoryRange,
                        onSelectMetric = viewModel::selectHistoryMetric,
                        onClearHistory = viewModel::clearHistory,
                        onClearEvents = viewModel::clearEvents,
                        onExportCsv = viewModel::exportCsv,
                        onNavigateHome = { viewModel.selectTab(AppTab.ENERGY) }
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        connectionState = connectionState,
                        hasBleHardware = viewModel.bleManager.hasBleHardware,
                        hasBlePermissions = hasBlePermissionsNow,
                        isBluetoothEnabled = isBluetoothEnabledNow,
                        isLocationEnabled = isLocationEnabledNow,
                        scannedDevices = scannedDevices,
                        bondedDevices = bondedDevices,
                        savedBatteries = savedBatteries,
                        preferences = preferences,
                        widgetCustomization = widgetCustomization,
                        consoleLogs = consoleLogs,
                        onStartScan = viewModel::startBleScan,
                        onStopScan = viewModel::stopBleScan,
                        onConnectDevice = viewModel::connectToDevice,
                        onDisconnectBle = viewModel::disconnectBle,
                        onDeleteSavedBattery = viewModel::deleteSavedBattery,
                        onSetSimulationMode = viewModel::setSimulationMode,
                        onSetUseFahrenheit = viewModel::setUseFahrenheit,
                        onSetDarkTheme = viewModel::setDarkTheme,
                        onSetAutoConnect = viewModel::setAutoConnectEnabled,
                        onUpdateWidgetCustomization = viewModel::updateWidgetCustomization,
                        onSetProtocol = viewModel::setProtocol,
                        onSetPollingInterval = viewModel::setPollingInterval,
                        onSetFilterBmsOnly = viewModel::setFilterBmsOnly,
                        onSetLowSocThreshold = viewModel::setLowSocThreshold,
                        onSetHighTempThreshold = viewModel::setHighTempThreshold,
                        onSetHighDeltaThreshold = viewModel::setHighDeltaThreshold,
                        onClearConsole = viewModel::clearConsole,
                        onNavigateHome = { viewModel.selectTab(AppTab.ENERGY) }
                    )
                }
            }

            // Floating Translucent iOS Liquid Glass Capsule Tab Bar
            AppleFloatingTabBar(
                selectedTab = selectedTab,
                darkTheme = preferences.useDarkTheme,
                onSelectTab = viewModel::selectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }

    pendingMosfet?.let { req ->
        val bodyRes = when (req) {
            is MosfetToggleRequest.Charge -> if (req.enable)
                R.string.mosfet_confirm_enable_charge else R.string.mosfet_confirm_disable_charge
            is MosfetToggleRequest.Discharge -> if (req.enable)
                R.string.mosfet_confirm_enable_discharge else R.string.mosfet_confirm_disable_discharge
        }
        val confirmColor = if (req.targetEnabled) AppleBlueLight else AppleRedLight
        AlertDialog(
            onDismissRequest = viewModel::dismissMosfetDialog,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.mosfet_confirm_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(bodyRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissMosfetDialog) {
                    Text(stringResource(R.string.action_cancel), color = AppleBlueLight)
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmMosfetToggle,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = confirmColor,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("mosfet_confirm_button")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        )
    }
}

/**
 * Floating iOS 26 Liquid Glass capsule dock with spring-sliding active pill highlight.
 */
@Composable
private fun AppleFloatingTabBar(
    selectedTab: AppTab,
    darkTheme: Boolean,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val fontScale = LocalDensity.current.fontScale
    val dockHeight = (64f + (fontScale - 1f).coerceIn(0f, 0.6f) * 22f).dp
    val dockSurface = if (darkTheme) Color(0xF01C1C1E) else Color(0xEBFFFFFF)
    val dockBorder = if (darkTheme) Color(0x28FFFFFF) else Color(0x14000000)
    val pillColor = if (darkTheme) Color(0x26FFFFFF) else Color(0xFF007AFF).copy(alpha = 0.11f)
    val activeTint = MaterialTheme.colorScheme.primary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .height(dockHeight)
            .then(
                if (darkTheme) Modifier
                else Modifier.shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.10f)
                )
            ),
        shape = CircleShape,
        color = dockSurface,
        border = BorderStroke(0.75.dp, dockBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
        ) {
            val itemWidth = maxWidth / Destinations.size
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedTab.ordinal,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
                label = "ios_dock_indicator"
            )

            // Smooth spring-sliding liquid pill rendered on GPU thread without re-layout
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = indicatorOffset.toPx()
                    }
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(pillColor)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Destinations.forEach { dest ->
                    val selected = selectedTab == dest.tab
                    val tint by animateColorAsState(
                        targetValue = if (selected) activeTint else inactiveTint,
                        animationSpec = tween(200),
                        label = "ios_tab_tint_${dest.tag}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(dest.tab)
                                    }
                                }
                            )
                            .testTag(dest.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = stringResource(dest.labelRes),
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

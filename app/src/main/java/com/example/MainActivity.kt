package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.automation.AutomationBus
import com.example.automation.OverlayControlService
import com.example.ui.screens.CalibrationScreen
import com.example.ui.screens.ControlCenterScreen
import com.example.ui.screens.SimulatorScreen
import com.example.ui.theme.BlokAsistanTheme
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.viewmodel.AppTab
import com.example.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            BlokAsistanTheme {
                BlokAsistanApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}

@Composable
private fun BlokAsistanApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val isAutoPlaying by viewModel.isAutoPlaying.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val sessionStats by viewModel.sessionStats.collectAsStateWithLifecycle()
    val latestLiveAnalysis by viewModel.latestLiveAnalysis.collectAsStateWithLifecycle()
    val sandbox by viewModel.sandbox.collectAsStateWithLifecycle()

    if (selectedTab != AppTab.CONTROL) {
        BackHandler {
            viewModel.selectTab(AppTab.CONTROL)
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.onMediaProjectionGranted(result.resultCode, result.data!!)
        }
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val requestProjection: () -> Unit = {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    val requestOverlay: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        settingsLauncher.launch(intent)
    }

    val requestAccessibility: () -> Unit = {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        settingsLauncher.launch(intent)
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val launchOverlayCalibration: () -> Unit = {
        if (Settings.canDrawOverlays(context)) {
            if (!AutomationBus.isOverlayActive.value) {
                OverlayControlService.start(context)
            }
            AutomationBus.setOverlayCalibrationMode(true)
            viewModel.refreshPermissions()
        } else {
            requestOverlay()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, isSelected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, isSelected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier.widthIn(max = 720.dp)
                    when (selectedTab) {
                        AppTab.CONTROL -> ControlCenterScreen(
                            permissions = permissions,
                            calibration = calibration,
                            isAutoPlaying = isAutoPlaying,
                            statusMessage = statusMessage,
                            sessionStats = sessionStats,
                            latestAnalysis = latestLiveAnalysis,
                            onRequestOverlayPermission = requestOverlay,
                            onRequestAccessibilitySettings = requestAccessibility,
                            onRequestMediaProjection = requestProjection,
                            onStopMediaProjection = { viewModel.stopMediaProjection() },
                            onRequestNotificationPermission = requestNotifications,
                            onToggleOverlay = { viewModel.toggleFloatingOverlay() },
                            onToggleAutoPlay = { viewModel.toggleAutoPlayFromApp() },
                            onOpenCalibrationTab = { viewModel.selectTab(AppTab.CALIBRATION) },
                            onOpenSimulatorTab = { viewModel.selectTab(AppTab.SIMULATOR) },
                            onResetStats = { viewModel.resetStats() },
                            modifier = contentModifier
                        )

                        AppTab.CALIBRATION -> CalibrationScreen(
                            calibration = calibration,
                            importedScreenshot = sandbox.importedScreenshot,
                            overlayGranted = permissions.overlayGranted,
                            onUpdateCalibration = { transform -> viewModel.updateCalibration(transform) },
                            onSetGridSize = { size -> viewModel.setGridSize(size) },
                            onApplyPreset = { preset -> viewModel.applyCalibrationPreset(preset) },
                            onResetCalibration = { viewModel.resetCalibration() },
                            onLaunchOverlayCalibration = launchOverlayCalibration,
                            onScreenshotPicked = { uri -> viewModel.analyzeSelectedScreenshot(uri) },
                            onClearScreenshot = { viewModel.clearImportedScreenshot() },
                            modifier = contentModifier
                        )

                        AppTab.SIMULATOR -> SimulatorScreen(
                            sandbox = sandbox,
                            onToggleCell = { r, c -> viewModel.toggleSandboxCell(r, c) },
                            onClearBoard = { viewModel.clearSandboxBoard() },
                            onRandomize = { viewModel.randomizeSandboxScenario() },
                            onSelectPiece = { slot, piece -> viewModel.setSandboxPiece(slot, piece) },
                            onSelectStep = { step -> viewModel.selectSandboxStep(step) },
                            onApplyTurn = { viewModel.applySolvedTurnToSandbox() },
                            onScreenshotPicked = { uri -> viewModel.analyzeSelectedScreenshot(uri) },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.CONTROL -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.CALIBRATION -> if (selected) Icons.Filled.GridOn else Icons.Outlined.GridOn
    AppTab.SIMULATOR -> if (selected) Icons.Filled.Psychology else Icons.Outlined.Psychology
}

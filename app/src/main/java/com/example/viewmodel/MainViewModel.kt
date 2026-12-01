package com.example.viewmodel

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.AutomationBus
import com.example.automation.BlockBlastAccessibilityService
import com.example.automation.OverlayControlService
import com.example.automation.ScreenCaptureService
import com.example.data.CalibrationRepository
import com.example.engine.ScreenBoardAnalyzer
import com.example.model.BoardCalibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    CONTROL("Kontrol"),
    CALIBRATION("Tahta Boyutu")
}

enum class CalibrationPreset(val title: String) {
    STANDARD_20_9("Standart (20:9)"),
    COMPACT_16_9("Kompakt (16:9)"),
    WIDE_TABLET("Geniş / Tablet")
}

data class PermissionReadiness(
    val overlayGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val notificationGranted: Boolean = true,
    val projectionActive: Boolean = false,
    val overlayActive: Boolean = false
) {
    val readyForOverlayAssist: Boolean get() = overlayGranted && projectionActive
    val readyForFullAutomation: Boolean get() = overlayGranted && accessibilityEnabled && projectionActive
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = CalibrationRepository.getInstance(appContext)
    private val analyzer = ScreenBoardAnalyzer()

    private val _selectedTab = MutableStateFlow(AppTab.CONTROL)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    val calibration: StateFlow<BoardCalibration> = repository.calibrationFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BoardCalibration())

    private val _permissions = MutableStateFlow(PermissionReadiness())
    val permissions: StateFlow<PermissionReadiness> = _permissions.asStateFlow()

    private val _importedScreenshot = MutableStateFlow<Bitmap?>(null)
    val importedScreenshot: StateFlow<Bitmap?> = _importedScreenshot.asStateFlow()

    val isAutoPlaying: StateFlow<Boolean> = AutomationBus.isAutoPlaying
    val statusMessage: StateFlow<String> = AutomationBus.statusMessage
    val sessionStats = AutomationBus.sessionStats
    val latestLiveAnalysis = AutomationBus.latestAnalysis

    init {
        refreshPermissions()
        viewModelScope.launch {
            calibration.collectLatest { cal -> AutomationBus.updateCalibration(cal) }
        }
        viewModelScope.launch { AutomationBus.isProjectionActive.collect { active -> _permissions.update { it.copy(projectionActive = active) } } }
        viewModelScope.launch { AutomationBus.isOverlayActive.collect { active -> _permissions.update { it.copy(overlayActive = active) } } }
        viewModelScope.launch { AutomationBus.isAccessibilityConnected.collect { active -> _permissions.update { it.copy(accessibilityEnabled = active) } } }
    }

    fun selectTab(tab: AppTab) { _selectedTab.value = tab }

    fun refreshPermissions() {
        val overlayOk = Settings.canDrawOverlays(appContext)
        val accOk = BlockBlastAccessibilityService.isEnabled(appContext)
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        _permissions.update {
            it.copy(
                overlayGranted = overlayOk,
                accessibilityEnabled = accOk,
                notificationGranted = notifOk,
                projectionActive = AutomationBus.isProjectionActive.value,
                overlayActive = AutomationBus.isOverlayActive.value
            )
        }
    }

    fun onMediaProjectionGranted(resultCode: Int, data: Intent) {
        AutomationBus.projectionResultCode = resultCode
        AutomationBus.projectionDataIntent = data
        ScreenCaptureService.start(appContext, resultCode, data)
        refreshPermissions()
    }

    fun stopMediaProjection() { ScreenCaptureService.stop(appContext); refreshPermissions() }

    fun toggleFloatingOverlay() {
        if (!Settings.canDrawOverlays(appContext)) return
        if (AutomationBus.isOverlayActive.value) OverlayControlService.stop(appContext)
        else OverlayControlService.start(appContext)
        refreshPermissions()
    }

    fun toggleAutoPlayFromApp() {
        if (!AutomationBus.isOverlayActive.value && Settings.canDrawOverlays(appContext)) OverlayControlService.start(appContext)
        AutomationBus.toggleAutoPlaying()
    }

    fun resetStats() { AutomationBus.resetSessionStats() }

    fun updateCalibration(transform: (BoardCalibration) -> BoardCalibration) {
        val updated = transform(calibration.value).clamped()
        AutomationBus.updateCalibration(updated)
        viewModelScope.launch { repository.saveCalibration(updated) }
    }

    fun setGridSize(size: Int) { updateCalibration { it.copy(gridSize = size.coerceIn(6, 10)) } }

    fun applyCalibrationPreset(preset: CalibrationPreset) {
        val updated = when (preset) {
            CalibrationPreset.STANDARD_20_9 -> BoardCalibration(
                gridSize = calibration.value.gridSize,
                boardLeftNorm = 0.068f,
                boardTopNorm = 0.235f,
                boardWidthNorm = 0.864f,
                boardHeightNorm = 0.415f,
                trayTopNorm = 0.69f,
                trayHeightNorm = 0.17f,
                trayHorizontalPaddingNorm = 0.055f,
                dragLiftOffsetNorm = 0.19f,
                dragDurationMs = 100L,
                dragTravelGainX = 0.77f,
                dragTravelGainY = 0.90f,
                dragOffsetXNorm = 0.0f,
                autoTuneEnabled = true,
                comboFocusWeight = 2.2f
            )
            CalibrationPreset.COMPACT_16_9 -> BoardCalibration(
                gridSize = calibration.value.gridSize,
                boardLeftNorm = 0.080f,
                boardTopNorm = 0.200f,
                boardWidthNorm = 0.840f,
                boardHeightNorm = 0.470f,
                trayTopNorm = 0.725f,
                trayHeightNorm = 0.180f
            )
            CalibrationPreset.WIDE_TABLET -> BoardCalibration(
                gridSize = calibration.value.gridSize,
                boardLeftNorm = 0.240f,
                boardTopNorm = 0.180f,
                boardWidthNorm = 0.520f,
                boardHeightNorm = 0.480f,
                trayTopNorm = 0.710f,
                trayHeightNorm = 0.185f,
                trayHorizontalPaddingNorm = 0.18f
            )
        }
        updateCalibration { updated }
    }

    fun resetCalibration() {
        viewModelScope.launch {
            repository.saveCalibration(BoardCalibration(
                trayTopNorm = 0.69f,
                trayHeightNorm = 0.17f,
                dragLiftOffsetNorm = 0.19f,
                dragDurationMs = 100L,
                dragTravelGainX = 0.77f,
                dragTravelGainY = 0.90f,
                autoTuneEnabled = true,
                comboFocusWeight = 2.2f
            ))
        }
    }

    fun analyzeSelectedScreenshot(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = try {
                appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            } catch (_: Throwable) null
            if (decoded != null) {
                val bitmap = Bitmap.createScaledBitmap(decoded, decoded.width.coerceAtLeast(1), decoded.height.coerceAtLeast(1), true)
                _importedScreenshot.value = bitmap
            }
        }
    }

    fun clearImportedScreenshot() { _importedScreenshot.value = null }
}

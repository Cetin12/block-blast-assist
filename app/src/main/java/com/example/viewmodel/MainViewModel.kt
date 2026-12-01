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
import com.example.engine.BlockBlastSolver
import com.example.engine.ScreenBoardAnalyzer
import com.example.model.BitBoard
import com.example.model.BlockPiece
import com.example.model.BoardAnalysisSnapshot
import com.example.model.BoardCalibration
import com.example.model.PieceCatalog
import com.example.model.SessionStats
import com.example.model.SolveResult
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
import kotlin.random.Random

enum class AppTab(val label: String) {
    CONTROL("Kontrol"),
    CALIBRATION("Tahta Boyutu"),
    SIMULATOR("Analiz & Test")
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

data class SandboxState(
    val board: BitBoard = createInitialDemoBoard(8),
    val trayPieces: List<BlockPiece?> = listOf(
        PieceCatalog.allPieces.first { it.id == "l3_bl" },
        PieceCatalog.allPieces.first { it.id == "line_1x4" },
        PieceCatalog.allPieces.first { it.id == "sq_2x2" }
    ),
    val solveResult: SolveResult? = null,
    val selectedPreviewStep: Int = -1,
    val importedScreenshot: Bitmap? = null,
    val screenshotDiagnostic: String? = null
)

private fun createInitialDemoBoard(n: Int): BitBoard {
    var board = BitBoard(gridSize = n)
    val presetCells = listOf(
        0 to 0, 0 to 1, 0 to 2, 0 to 5, 0 to 6,
        1 to 0, 1 to 1, 1 to 5, 1 to 6,
        2 to 0, 2 to 4, 2 to 5,
        3 to 3, 3 to 4, 3 to 5, 3 to 6, 3 to 7,
        4 to 0, 4 to 1, 4 to 2, 4 to 6, 4 to 7,
        5 to 3, 5 to 4, 5 to 6,
        6 to 0, 6 to 1, 6 to 2, 6 to 4, 6 to 5,
        7 to 0, 7 to 1, 7 to 2, 7 to 3, 7 to 4
    )
    for ((r, c) in presetCells) {
        if (r < n && c < n) {
            board = board.withCell(r, c, true)
        }
    }
    return board
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = CalibrationRepository.getInstance(appContext)
    private val solver = BlockBlastSolver()
    private val analyzer = ScreenBoardAnalyzer()

    private val _selectedTab = MutableStateFlow(AppTab.CONTROL)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    val calibration: StateFlow<BoardCalibration> = repository.calibrationFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BoardCalibration())

    private val _permissions = MutableStateFlow(PermissionReadiness())
    val permissions: StateFlow<PermissionReadiness> = _permissions.asStateFlow()

    val isAutoPlaying: StateFlow<Boolean> = AutomationBus.isAutoPlaying
    val statusMessage: StateFlow<String> = AutomationBus.statusMessage
    val sessionStats: StateFlow<SessionStats> = AutomationBus.sessionStats
    val latestLiveAnalysis: StateFlow<BoardAnalysisSnapshot?> = AutomationBus.latestAnalysis

    private val _sandbox = MutableStateFlow(SandboxState())
    val sandbox: StateFlow<SandboxState> = _sandbox.asStateFlow()

    init {
        refreshPermissions()
        solveSandbox()

        viewModelScope.launch {
            calibration.collectLatest { cal ->
                AutomationBus.updateCalibration(cal)
                if (_sandbox.value.board.gridSize != cal.gridSize) {
                    _sandbox.update { state ->
                        state.copy(
                            board = createInitialDemoBoard(cal.gridSize),
                            solveResult = null,
                            selectedPreviewStep = -1
                        )
                    }
                    solveSandbox()
                }
                _sandbox.value.importedScreenshot?.let { bmp ->
                    reAnalyzeBitmap(bmp, cal)
                }
            }
        }

        viewModelScope.launch {
            AutomationBus.isProjectionActive.collect { active ->
                _permissions.update { it.copy(projectionActive = active) }
            }
        }

        viewModelScope.launch {
            AutomationBus.isOverlayActive.collect { active ->
                _permissions.update { it.copy(overlayActive = active) }
            }
        }

        viewModelScope.launch {
            AutomationBus.isAccessibilityConnected.collect { active ->
                _permissions.update { it.copy(accessibilityEnabled = active) }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun refreshPermissions() {
        val overlayOk = Settings.canDrawOverlays(appContext)
        val accOk = BlockBlastAccessibilityService.isEnabled(appContext)
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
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

    fun stopMediaProjection() {
        ScreenCaptureService.stop(appContext)
        refreshPermissions()
    }

    fun toggleFloatingOverlay() {
        if (!Settings.canDrawOverlays(appContext)) return
        if (AutomationBus.isOverlayActive.value) {
            OverlayControlService.stop(appContext)
        } else {
            OverlayControlService.start(appContext)
        }
        refreshPermissions()
    }

    fun toggleAutoPlayFromApp() {
        if (!AutomationBus.isOverlayActive.value && Settings.canDrawOverlays(appContext)) {
            OverlayControlService.start(appContext)
        }
        AutomationBus.toggleAutoPlaying()
    }

    fun resetStats() {
        AutomationBus.resetSessionStats()
    }

    // --- Board Calibration Controls ---

    fun updateCalibration(transform: (BoardCalibration) -> BoardCalibration) {
        val updated = transform(calibration.value).clamped()
        AutomationBus.updateCalibration(updated)
        viewModelScope.launch {
            repository.saveCalibration(updated)
        }
    }

    fun setGridSize(size: Int) {
        updateCalibration { it.copy(gridSize = size.coerceIn(6, 10)) }
    }

    fun applyCalibrationPreset(preset: CalibrationPreset) {
        val updated = when (preset) {
            CalibrationPreset.STANDARD_20_9 -> BoardCalibration(
                gridSize = calibration.value.gridSize,
                boardLeftNorm = 0.068f,
                boardTopNorm = 0.235f,
                boardWidthNorm = 0.864f,
                boardHeightNorm = 0.415f,
                trayTopNorm = 0.715f,
                trayHeightNorm = 0.165f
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
            repository.resetToDefault()
        }
    }

    // --- Simulator & Screenshot Analyzer ---

    fun toggleSandboxCell(row: Int, col: Int) {
        _sandbox.update { state ->
            val current = state.board.isOccupied(row, col)
            state.copy(
                board = state.board.withCell(row, col, !current),
                selectedPreviewStep = -1
            )
        }
        solveSandbox()
    }

    fun clearSandboxBoard() {
        _sandbox.update { state ->
            state.copy(
                board = BitBoard(gridSize = calibration.value.gridSize),
                selectedPreviewStep = -1
            )
        }
        solveSandbox()
    }

    fun randomizeSandboxScenario() {
        val n = calibration.value.gridSize
        var board = BitBoard(gridSize = n)
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (Random.nextFloat() < 0.34f) {
                    board = board.withCell(r, c, true)
                }
            }
        }
        val pool = PieceCatalog.allPieces
        val picked = List(3) { pool[Random.nextInt(pool.size)] }
        _sandbox.update { state ->
            state.copy(
                board = board,
                trayPieces = picked,
                selectedPreviewStep = -1
            )
        }
        solveSandbox()
    }

    fun setSandboxPiece(slotIndex: Int, piece: BlockPiece?) {
        _sandbox.update { state ->
            val mutable = state.trayPieces.toMutableList()
            if (slotIndex in 0..2) {
                mutable[slotIndex] = piece
            }
            state.copy(trayPieces = mutable, selectedPreviewStep = -1)
        }
        solveSandbox()
    }

    fun solveSandbox() {
        val current = _sandbox.value
        val cal = calibration.value
        viewModelScope.launch(Dispatchers.Default) {
            val result = solver.solve(
                board = current.board,
                trayPieces = current.trayPieces,
                comboFocusWeight = cal.comboFocusWeight
            )
            _sandbox.update { state ->
                state.copy(
                    solveResult = result,
                    selectedPreviewStep = if (result.moves.isNotEmpty()) 0 else -1
                )
            }
        }
    }

    fun selectSandboxStep(stepIndex: Int) {
        _sandbox.update { it.copy(selectedPreviewStep = stepIndex) }
    }

    fun applySolvedTurnToSandbox() {
        val lastMove = _sandbox.value.solveResult?.moves?.lastOrNull() ?: return
        val pool = PieceCatalog.allPieces
        _sandbox.update { state ->
            state.copy(
                board = lastMove.boardAfterClear,
                trayPieces = List(3) { pool[Random.nextInt(pool.size)] },
                selectedPreviewStep = -1
            )
        }
        solveSandbox()
    }

    fun analyzeSelectedScreenshot(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = try {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (_: Throwable) {
                null
            }
            if (decoded != null) {
                reAnalyzeBitmap(decoded, calibration.value)
            } else {
                _sandbox.update {
                    it.copy(screenshotDiagnostic = "Görsel okunamadı, lütfen başka bir ekran görüntüsü seçin.")
                }
            }
        }
    }

    private suspend fun reAnalyzeBitmap(bitmap: Bitmap, cal: BoardCalibration) {
        val analyzed = withContext(Dispatchers.Default) {
            analyzer.analyze(bitmap, cal)
        }
        val solved = withContext(Dispatchers.Default) {
            solver.solve(analyzed.board, analyzed.trayPieces, cal.comboFocusWeight)
        }
        _sandbox.update { state ->
            state.copy(
                board = analyzed.board,
                trayPieces = analyzed.trayPieces,
                solveResult = solved,
                selectedPreviewStep = if (solved.moves.isNotEmpty()) 0 else -1,
                importedScreenshot = bitmap,
                screenshotDiagnostic = analyzed.diagnosticMessage
            )
        }
    }

    fun clearImportedScreenshot() {
        _sandbox.update { it.copy(importedScreenshot = null, screenshotDiagnostic = null) }
    }
}

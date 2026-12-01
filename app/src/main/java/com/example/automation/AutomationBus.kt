package com.example.automation

import android.content.Intent
import com.example.model.BoardAnalysisSnapshot
import com.example.model.BoardCalibration
import com.example.model.SessionStats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface AutomationCommand {
    data object AnalyzeOnce : AutomationCommand
    data object PlayTurnOnce : AutomationCommand
}

object AutomationBus {
    private val _isProjectionActive = MutableStateFlow(false)
    val isProjectionActive: StateFlow<Boolean> = _isProjectionActive.asStateFlow()

    private val _isOverlayActive = MutableStateFlow(false)
    val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _isAutoPlaying = MutableStateFlow(false)
    val isAutoPlaying: StateFlow<Boolean> = _isAutoPlaying.asStateFlow()

    private val _isOverlayCalibrationMode = MutableStateFlow(false)
    val isOverlayCalibrationMode: StateFlow<Boolean> = _isOverlayCalibrationMode.asStateFlow()

    private val _currentCalibration = MutableStateFlow(BoardCalibration())
    val currentCalibration: StateFlow<BoardCalibration> = _currentCalibration.asStateFlow()

    private val _latestAnalysis = MutableStateFlow<BoardAnalysisSnapshot?>(null)
    val latestAnalysis: StateFlow<BoardAnalysisSnapshot?> = _latestAnalysis.asStateFlow()

    private val _statusMessage = MutableStateFlow("Hazır • İzinleri kontrol edin")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _sessionStats = MutableStateFlow(SessionStats())
    val sessionStats: StateFlow<SessionStats> = _sessionStats.asStateFlow()

    private val _commands = MutableSharedFlow<AutomationCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<AutomationCommand> = _commands.asSharedFlow()

    // Cached MediaProjection permission grant for the current app session
    @Volatile
    var projectionResultCode: Int? = null
    @Volatile
    var projectionDataIntent: Intent? = null

    fun setProjectionActive(active: Boolean) {
        _isProjectionActive.value = active
        if (!active) {
            _isAutoPlaying.value = false
        }
    }

    fun setOverlayActive(active: Boolean) {
        _isOverlayActive.value = active
        if (!active) {
            _isOverlayCalibrationMode.value = false
            _isAutoPlaying.value = false
        }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setAutoPlaying(playing: Boolean) {
        _isAutoPlaying.value = playing
    }

    fun toggleAutoPlaying() {
        _isAutoPlaying.value = !_isAutoPlaying.value
    }

    fun setOverlayCalibrationMode(enabled: Boolean) {
        _isOverlayCalibrationMode.value = enabled
        if (enabled) {
            _isAutoPlaying.value = false
            _statusMessage.value = "Kalibrasyon Modu: Tahtayı sürükleyip boyutlandırın"
        }
    }

    fun updateCalibration(calibration: BoardCalibration) {
        _currentCalibration.value = calibration.clamped()
    }

    fun updateLatestAnalysis(snapshot: BoardAnalysisSnapshot?) {
        _latestAnalysis.value = snapshot
    }

    fun setStatus(message: String) {
        _statusMessage.value = message
    }

    fun recordTurnExecuted(movesCount: Int, linesCleared: Int, pointsEarned: Int, solveMs: Long) {
        _sessionStats.update { prev ->
            prev.copy(
                movesPlayed = prev.movesPlayed + movesCount,
                linesCleared = prev.linesCleared + linesCleared,
                totalEstimatedScore = prev.totalEstimatedScore + pointsEarned,
                activeComboStreak = if (linesCleared > 0) prev.activeComboStreak + 1 else 0,
                lastSolveTimeMs = solveMs
            )
        }
    }

    fun resetSessionStats() {
        _sessionStats.value = SessionStats()
    }

    fun emitCommand(command: AutomationCommand) {
        _commands.tryEmit(command)
    }
}

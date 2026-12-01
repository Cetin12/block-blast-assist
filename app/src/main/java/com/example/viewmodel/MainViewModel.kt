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

enum class AppTab(val label: String) {
    CONTROL("Kontrol"),
    CALIBRATION("Tahta Boyutu")
}


package com.example.automation

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CalibrationRepository
import com.example.engine.BlockBlastSolver
import com.example.engine.ScreenBoardAnalyzer
import com.example.model.BitBoard
import com.example.model.BoardAnalysisSnapshot
import com.example.model.BoardCalibration
import com.example.model.PlannedMove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

class ScreenCaptureService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val analyzer = ScreenBoardAnalyzer()
    private val solver = BlockBlastSolver()

    private var screenWidth = 1080
    private var screenHeight = 2400
    private var screenDensity = 420

    private var autoLoopJob: Job? = null
    private var isExecutingTurn = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            super.onStop()
            AutomationBus.setProjectionActive(false)
            AutomationBus.setStatus("Ekran okuma durduruldu")
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        updateScreenMetrics()

        val repo = CalibrationRepository.getInstance(this)
        serviceScope.launch {
            repo.calibrationFlow.collectLatest { cal -> AutomationBus.updateCalibration(cal) }
        }

        serviceScope.launch {
            AutomationBus.commands.collect { command ->
                when (command) {
                    AutomationCommand.AnalyzeOnce -> analyzeCurrentScreen(executeMoves = false)
                    AutomationCommand.PlayTurnOnce -> analyzeCurrentScreen(executeMoves = true)
                }
            }
        }

        serviceScope.launch {
            AutomationBus.isAutoPlaying.collectLatest { playing ->
                autoLoopJob?.cancel()
                if (playing) {
                    autoLoopJob = launch { runAutoPlayLoop() }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: AutomationBus.projectionResultCode
            ?: Activity.RESULT_CANCELED

        val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA_INTENT)
        } ?: AutomationBus.projectionDataIntent

        if (resultCode == Activity.RESULT_OK && dataIntent != null && mediaProjection == null) {
            startProjection(resultCode, dataIntent)
        } else if (mediaProjection == null) {
            AutomationBus.setProjectionActive(false)
            AutomationBus.setStatus("Ekran yakalama izni eksik")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        updateScreenMetrics()
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mgr.getMediaProjection(resultCode, data) ?: run {
            AutomationBus.setProjectionActive(false)
            AutomationBus.setStatus("Ekran yakalama başlatılamadı")
            stopSelf()
            return
        }
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val captureW = screenWidth.coerceAtLeast(360)
        val captureH = screenHeight.coerceAtLeast(640)
        imageReader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)

        virtualDisplay = projection.createVirtualDisplay(
            "BlokAsistanCapture",
            captureW,
            captureH,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            mainHandler
        )

        AutomationBus.setProjectionActive(true)
        AutomationBus.setStatus("Gerçek zamanlı ekran okuma aktif")
    }

    private suspend fun runAutoPlayLoop() {
        AutomationBus.setStatus("Oto-Oynama aktif • Tahta taranıyor...")
        while (serviceScope.isActive && AutomationBus.isAutoPlaying.value) {
            if (AutomationBus.isOverlayCalibrationMode.value) {
                delay(250L)
                continue
            }
            val didExecute = analyzeCurrentScreen(executeMoves = true)
            val delayMs = if (didExecute) {
                AutomationBus.currentCalibration.value.settleDelayMs + 280L
            } else 320L
            delay(delayMs)
        }
    }

    private suspend fun analyzeCurrentScreen(executeMoves: Boolean): Boolean {
        if (isExecutingTurn) return false
        if (!AutomationBus.isProjectionActive.value) {
            AutomationBus.setStatus("Önce ekran yakalamayı başlatın")
            return false
        }

        val bitmap = captureLatestBitmap()
        if (bitmap == null) {
            AutomationBus.setStatus("Kare bekleniyor • Oyun ekranına geçin")
            return false
        }

        val calibration = AutomationBus.currentCalibration.value
        val analyzed = try {
            withContext(Dispatchers.Default) { analyzer.analyze(bitmap, calibration) }
        } finally {
            bitmap.recycle()
        }

        val activePiecesCount = analyzed.trayPieces.count { it != null }
        if (activePiecesCount == 0) {
            AutomationBus.updateLatestAnalysis(
                BoardAnalysisSnapshot(analyzed.board, analyzed.trayPieces, null, statusNote = "Alt tepside parça bekleniyor")
            )
            AutomationBus.setStatus("Parça bekleniyor • Tahta: ${analyzed.board.occupiedCount()} dolu")
            return false
        }

        val solveResult = withContext(Dispatchers.Default) {
            solver.solve(analyzed.board, analyzed.trayPieces, calibration.comboFocusWeight)
        }

        AutomationBus.updateLatestAnalysis(
            BoardAnalysisSnapshot(analyzed.board, analyzed.trayPieces, solveResult, statusNote = analyzed.diagnosticMessage)
        )

        if (solveResult.isGameOver || solveResult.moves.isEmpty()) {
            AutomationBus.setStatus("Geçerli hamle bulunamadı (${solveResult.solveTimeMs}ms)")
            AutomationBus.setAutoPlaying(false)
            return false
        }

        AutomationBus.setStatus("En iyi ${solveResult.moves.size} hamle: +${solveResult.totalScoreGain} puan (${solveResult.solveTimeMs}ms)")
        if (!executeMoves) return false

        val accService = BlockBlastAccessibilityService.instance
        if (accService == null) {
            AutomationBus.setStatus("Otomatik sürükleme için Erişilebilirlik Servisi gerekli")
            AutomationBus.setAutoPlaying(false)
            return false
        }

        isExecutingTurn = true
        return try {
            var playedCount = 0
            for (move in solveResult.moves) {
                if (!serviceScope.isActive) break
                val liveCalibration = AutomationBus.currentCalibration.value
                if (!dispatchMoveGesture(accService, move, liveCalibration)) break
                playedCount++
                delay(liveCalibration.settleDelayMs)

                val landing = verifyLanding(move)
                learnFromLanding(move, landing)
                if (landing.status == LandingStatus.SHIFTED || landing.status == LandingStatus.UNCHANGED) {
                    AutomationBus.setStatus("Parça beklenen yere oturmadı • yeniden planlanıyor")
                    break
                }
            }

            if (playedCount > 0) {
                AutomationBus.recordTurnExecuted(
                    movesCount = playedCount,
                    linesCleared = solveResult.totalLinesCleared,
                    pointsEarned = solveResult.totalScoreGain,
                    solveMs = solveResult.solveTimeMs
                )
            }
            playedCount > 0
        } finally {
            isExecutingTurn = false
        }
    }

    private enum class LandingStatus { MATCHED, SHIFTED, UNCHANGED, UNKNOWN }

    private data class LandingResult(
        val status: LandingStatus,
        val dRow: Int = 0,
        val dCol: Int = 0
    )

    private data class LandingObservation(
        val slotIndex: Int,
        val pRow: Float,
        val pCol: Float,
        val eRow: Int,
        val eCol: Int,
        val offsetX: Float,
        val offsetY: Float
    )

    private val landingObservations = ArrayList<LandingObservation>()

    private fun boardDistance(a: BitBoard, b: BitBoard): Int =
        java.lang.Long.bitCount(a.lo xor b.lo) + java.lang.Long.bitCount(a.hi xor b.hi)

    private fun placePiece(board: BitBoard, move: PlannedMove, dRow: Int, dCol: Int): BitBoard? {
        val n = board.gridSize
        var result = board
        for (cell in move.piece.cells) {
            val r = move.targetRow + dRow + cell.row
            val c = move.targetCol + dCol + cell.col
            if (r < 0 || c < 0 || r >= n || c >= n) return null
            if (result.isOccupied(r, c)) return null
            result = result.withCell(r, c, true)
        }
        return result
    }

    private suspend fun verifyLanding(move: PlannedMove): LandingResult {
        if (move.clearedRows.isNotEmpty() || move.clearedCols.isNotEmpty()) {
            return LandingResult(LandingStatus.UNKNOWN)
        }
        val bitmap = captureLatestBitmap() ?: return LandingResult(LandingStatus.UNKNOWN)
        val calibration = AutomationBus.currentCalibration.value
        val after = try {
            withContext(Dispatchers.Default) { analyzer.analyze(bitmap, calibration).board }
        } finally {
            bitmap.recycle()
        }
        if (after.gridSize != move.boardBefore.gridSize) return LandingResult(LandingStatus.UNKNOWN)

        var bestDist = Int.MAX_VALUE
        var secondDist = Int.MAX_VALUE
        var bestResult = LandingResult(LandingStatus.UNKNOWN)

        fun consider(candidate: BitBoard, result: LandingResult) {
            val d = boardDistance(after, candidate)
            if (d < bestDist) {
                secondDist = bestDist
                bestDist = d
                bestResult = result
            } else if (d < secondDist) {
                secondDist = d
            }
        }

        consider(move.boardAfterClear, LandingResult(LandingStatus.MATCHED))
        consider(move.boardBefore, LandingResult(LandingStatus.UNCHANGED))
        for (dr in -3..3) {
            for (dc in -3..3) {
                if (dr == 0 && dc == 0) continue
                val candidate = placePiece(move.boardBefore, move, dr, dc) ?: continue
                consider(candidate, LandingResult(LandingStatus.SHIFTED, dr, dc))
            }
        }

        val tolerance = if (move.piece.cellCount >= 3) 1 else 0
        val accepted = bestDist == 0 || (bestDist <= tolerance && secondDist - bestDist >= 2)
        return if (accepted) bestResult else LandingResult(LandingStatus.UNKNOWN)
    }

    private suspend fun learnFromLanding(move: PlannedMove, landing: LandingResult) {
        val cal = AutomationBus.currentCalibration.value
        if (!cal.autoTuneEnabled) {
            landingObservations.clear()
            return
        }
        if (landing.status != LandingStatus.MATCHED && landing.status != LandingStatus.SHIFTED) return

        val slot = move.pieceSlotIndex.coerceIn(0, 2)
        val n = cal.gridSize
        val (centerRow, centerCol) = move.targetPieceCenterGrid()
        landingObservations.add(
            LandingObservation(
                slotIndex = slot,
                pRow = centerRow - n / 2f,
                pCol = centerCol - n / 2f,
                eRow = landing.dRow,
                eCol = landing.dCol,
                offsetX = cal.traySlotOffsetXNorm(slot),
                offsetY = cal.traySlotOffsetYNorm(slot)
            )
        )

        landingObservations.retainAll { it.slotIndex == slot &&
            abs(it.offsetX - cal.traySlotOffsetXNorm(slot)) < 1e-4f &&
            abs(it.offsetY - cal.traySlotOffsetYNorm(slot)) < 1e-4f }
        while (landingObservations.size > 24) landingObservations.removeAt(0)
        if (landingObservations.size < 4) return
        if (landingObservations.all { it.eRow == 0 && it.eCol == 0 }) {
            landingObservations.clear()
            return
        }

        val meanRowError = landingObservations.map { it.eRow.toFloat() }.average().toFloat()
        val meanColError = landingObservations.map { it.eCol.toFloat() }.average().toFloat()

        val cellWidthShift = meanColError * cal.cellWidthNorm()
        val cellHeightShift = meanRowError * cal.cellHeightNorm()

        val updated = cal
            .withTraySlotOffsetX(slot, cal.traySlotOffsetXNorm(slot) - cellWidthShift * 0.75f)
            .withTraySlotOffsetY(slot, cal.traySlotOffsetYNorm(slot) - cellHeightShift * 0.75f)
            .clamped()

        landingObservations.clear()
        AutomationBus.updateCalibration(updated)
        CalibrationRepository.getInstance(this).saveCalibration(updated)
        AutomationBus.setStatus(
            "${when (slot) { 0 -> "Sol"; 1 -> "Orta"; else -> "Sağ" }} parça yuvası otomatik düzeltildi"
        )
    }

    private suspend fun dispatchMoveGesture(
        accService: BlockBlastAccessibilityService,
        move: PlannedMove,
        calibration: BoardCalibration
    ): Boolean {
        updateScreenMetrics()
        val slot = move.pieceSlotIndex.coerceIn(0, 2)
        val (startNormX, startNormY) = calibration.traySlotCenterNorm(slot)
        val (targetGridRow, targetGridCol) = move.targetPieceCenterGrid()

        val boardCenterNormX = calibration.boardLeftNorm + calibration.boardWidthNorm / 2f
        val boardCenterNormY = calibration.boardTopNorm + calibration.boardHeightNorm / 2f
        val rawEndNormX = calibration.boardLeftNorm + targetGridCol * calibration.cellWidthNorm()
        val rawPieceNormY = calibration.boardTopNorm + targetGridRow * calibration.cellHeightNorm()

        val endNormX = boardCenterNormX +
            (rawEndNormX - boardCenterNormX) * calibration.dragTravelGainX +
            calibration.dragOffsetXNorm
        val pieceTargetNormY = boardCenterNormY +
            (rawPieceNormY - boardCenterNormY) * calibration.dragTravelGainY
        val endNormY = (pieceTargetNormY + calibration.dragLiftOffsetNorm).coerceIn(0.05f, 0.96f)

        val endOffsetX = calibration.traySlotOffsetXNorm(slot)
        val endOffsetY = calibration.traySlotOffsetYNorm(slot)

        return accService.performDrag(
            startX = (startNormX - endOffsetX) * screenWidth,
            startY = (startNormY - endOffsetY) * screenHeight,
            endX = (endNormX + endOffsetX) * screenWidth,
            endY = (endNormY + endOffsetY) * screenHeight,
            durationMs = calibration.dragDurationMs
        )
    }

    private fun captureLatestBitmap(): Bitmap? {
        val reader = imageReader ?: return null
        var image: Image? = null
        return try {
            image = reader.acquireLatestImage() ?: return null
            val planes = image.planes
            if (planes.isEmpty()) return null
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val rawBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)
            if (rowPadding == 0) rawBitmap
            else {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                rawBitmap.recycle()
                cropped
            }
        } catch (_: Throwable) {
            null
        } finally {
            image?.close()
        }
    }

    private fun updateScreenMetrics() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
            screenDensity = resources.displayMetrics.densityDpi
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
            screenDensity = metrics.densityDpi
        }
    }

    private fun stopCapture() {
        autoLoopJob?.cancel()
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        mediaProjection = null
        AutomationBus.setProjectionActive(false)
        AutomationBus.setAutoPlaying(false)
    }

    override fun onDestroy() {
        stopCapture()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_body))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA_INTENT = "extra_data_intent"
        const val ACTION_STOP = "com.example.automation.ACTION_STOP_CAPTURE"
        private const val CHANNEL_ID = "blok_asistan_projection"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}

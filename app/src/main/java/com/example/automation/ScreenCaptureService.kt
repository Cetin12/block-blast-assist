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
import kotlin.math.max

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

    // Kullanıcıya ayar yaptırmadan hamle sonucuna göre otomatik ayarlanan ince Y kayması
    private var runtimeLiftAdjustNorm = 0f
    private var retryDirectionSign = 1f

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

        // Keep AutomationBus calibration synced with DataStore
        val repo = CalibrationRepository.getInstance(this)
        serviceScope.launch {
            repo.calibrationFlow.collectLatest { cal ->
                AutomationBus.updateCalibration(cal)
            }
        }

        // Listen for manual commands from the floating overlay
        serviceScope.launch {
            AutomationBus.commands.collect { command ->
                when (command) {
                    AutomationCommand.AnalyzeOnce -> analyzeCurrentScreen(executeMoves = false)
                    AutomationCommand.PlayTurnOnce -> analyzeCurrentScreen(executeMoves = true)
                }
            }
        }

        // Observe continuous auto-play toggle
        serviceScope.launch {
            AutomationBus.isAutoPlaying.collectLatest { playing ->
                autoLoopJob?.cancel()
                if (playing) {
                    autoLoopJob = launch {
                        runAutoPlayLoop()
                    }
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
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA_INTENT)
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
            } else {
                320L
            }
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
            withContext(Dispatchers.Default) {
                analyzer.analyze(bitmap, calibration)
            }
        } finally {
            bitmap.recycle()
        }

        val activePiecesCount = analyzed.trayPieces.count { it != null }
        if (activePiecesCount == 0) {
            AutomationBus.updateLatestAnalysis(
                BoardAnalysisSnapshot(
                    board = analyzed.board,
                    detectedPieces = analyzed.trayPieces,
                    solveResult = null,
                    statusNote = "Alt tepside parça bekleniyor"
                )
            )
            AutomationBus.setStatus("Parça bekleniyor • Tahta: ${analyzed.board.occupiedCount()} dolu")
            return false
        }

        val solveResult = withContext(Dispatchers.Default) {
            solver.solve(
                board = analyzed.board,
                trayPieces = analyzed.trayPieces,
                comboFocusWeight = calibration.comboFocusWeight
            )
        }

        AutomationBus.updateLatestAnalysis(
            BoardAnalysisSnapshot(
                board = analyzed.board,
                detectedPieces = analyzed.trayPieces,
                solveResult = solveResult,
                statusNote = analyzed.diagnosticMessage
            )
        )

        if (solveResult.isGameOver || solveResult.moves.isEmpty()) {
            AutomationBus.setStatus("Geçerli hamle bulunamadı (${solveResult.solveTimeMs}ms)")
            AutomationBus.setAutoPlaying(false)
            return false
        }

        AutomationBus.setStatus(
            "En iyi ${solveResult.moves.size} hamle: +${solveResult.totalScoreGain} puan (${solveResult.solveTimeMs}ms)"
        )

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
            var currentOccupied = analyzed.board.occupiedCount()

            for (move in solveResult.moves) {
                if (!serviceScope.isActive) break

                val gestureSent = dispatchMoveGesture(accService, move, calibration)
                if (!gestureSent) break

                delay(calibration.settleDelayMs)

                val postState = inspectPostMoveBoard(calibration)
                val pieceCellsCount = move.piece.cells.size

                if (postState != null) {
                    val didPlace = postState.occupiedCount > currentOccupied ||
                        postState.remainingPiecesCount < activePiecesCount

                    if (!didPlace) {
                        val stepNorm = (calibration.cellHeightNorm() * 0.14f).coerceIn(0.002f, 0.015f)
                        runtimeLiftAdjustNorm = (runtimeLiftAdjustNorm + retryDirectionSign * stepNorm)
                            .coerceIn(-0.08f, 0.08f)
                        retryDirectionSign = -retryDirectionSign

                        val retrySent = dispatchMoveGesture(accService, move, calibration)
                        if (retrySent) {
                            delay(calibration.settleDelayMs)
                            val retryState = inspectPostMoveBoard(calibration)
                            currentOccupied = retryState?.occupiedCount ?: (currentOccupied + pieceCellsCount)
                        }
                    } else {
                        currentOccupied = postState.occupiedCount
                    }
                } else {
                    currentOccupied += pieceCellsCount
                }

                playedCount++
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

    private data class PostMoveBoardState(
        val occupiedCount: Int,
        val remainingPiecesCount: Int
    )

    private suspend fun inspectPostMoveBoard(calibration: BoardCalibration): PostMoveBoardState? {
        val bitmap = captureLatestBitmap() ?: return null
        return try {
            val frame = withContext(Dispatchers.Default) {
                analyzer.analyze(bitmap, calibration)
            }
            PostMoveBoardState(
                occupiedCount = frame.board.occupiedCount(),
                remainingPiecesCount = frame.trayPieces.count { it != null }
            )
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun dispatchMoveGesture(
        accService: BlockBlastAccessibilityService,
        move: PlannedMove,
        calibration: BoardCalibration
    ): Boolean {
        updateScreenMetrics()
        val cal = calibration.clamped()
        val n = cal.gridSize.coerceIn(6, 10)
        val cellHNorm = cal.cellHeightNorm()

        val (startNormX, startNormY) = cal.traySlotCenterNorm(move.pieceSlotIndex)
        val (targetGridRow, targetGridCol) = move.targetPieceCenterGrid()

        // Parçanın kendi satır yüksekliğini bul (1..5 arası)
        val minR = move.piece.cells.minOfOrNull { it.row } ?: 0
        val maxR = move.piece.cells.maxOfOrNull { it.row } ?: 0
        val pieceRows = max(1, maxR - minR + 1)

        // Uzun parçalarda sabit kaldırma payı üst/alt satırı kaydırabilir;
        // yükseklik arttıkça kaldırma payını kademeli azaltıp parça merkezini koruruz.
        val heightScale = (1f - ((pieceRows - 1) * 0.16f)).coerceIn(0.42f, 1f)
        val effectiveLiftNorm = (cal.dragLiftOffsetNorm * heightScale + runtimeLiftAdjustNorm)
            .coerceIn(-0.08f, 0.14f)

        // Üst veya alt satıra yaklaşırken aşırı yukarı/aşağı taşmayı önleyen yumuşak denge
        val rowRatio = (targetGridRow / max(1f, (n - 1).toFloat())).coerceIn(0f, 1f)
        val edgeBalanceNorm = (0.5f - rowRatio) * (cellHNorm * 0.18f)

        val boardCenterNormX = cal.boardLeftNorm + cal.boardWidthNorm / 2f
        val boardCenterNormY = cal.boardTopNorm + cal.boardHeightNorm / 2f
        val rawEndNormX = cal.boardLeftNorm + targetGridCol * cal.cellWidthNorm()
        val rawPieceNormY = cal.boardTopNorm + targetGridRow * cellHNorm

        val endNormX = (boardCenterNormX + (rawEndNormX - boardCenterNormX) * cal.dragTravelGainX)
            .coerceIn(
                cal.boardLeftNorm + cal.cellWidthNorm() * 0.2f,
                cal.boardLeftNorm + cal.boardWidthNorm - cal.cellWidthNorm() * 0.2f
            )

        val pieceTargetNormY =
            boardCenterNormY + (rawPieceNormY - boardCenterNormY) * cal.dragTravelGainY

        val endNormY = (pieceTargetNormY + effectiveLiftNorm + edgeBalanceNorm)
            .coerceIn(
                cal.boardTopNorm + cellHNorm * 0.2f,
                cal.boardTopNorm + cal.boardHeightNorm - cellHNorm * 0.2f
            )

        val startX = startNormX * screenWidth
        val startY = startNormY * screenHeight
        val endX = endNormX * screenWidth
        val endY = endNormY * screenHeight

        return accService.performDrag(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            durationMs = cal.dragDurationMs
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
            if (rowPadding == 0) {
                rawBitmap
            } else {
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
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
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
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}

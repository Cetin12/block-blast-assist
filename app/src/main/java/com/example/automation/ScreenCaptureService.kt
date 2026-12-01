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
import kotlin.math.max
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
            for (move in solveResult.moves) {
                if (!serviceScope.isActive) break
                val liveCalibration = AutomationBus.currentCalibration.value
                val ok = dispatchMoveGesture(accService, move, liveCalibration)
                if (!ok) break
                playedCount++
                delay(liveCalibration.settleDelayMs)

                // Hamleden sonra parçanın gerçekten planlanan yere oturup oturmadığını kontrol et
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
        val pRow: Float,
        val pCol: Float,
        val eRow: Int,
        val eCol: Int,
        val gainX: Float,
        val gainY: Float,
        val lift: Float,
        val offsetX: Float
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

    /**
     * Hamleden sonra ekranı okuyup parçanın hangi hücreye oturduğunu bulur.
     * Satır silen hamleler animasyon yüzünden doğrulanmaz (UNKNOWN).
     */
    private suspend fun verifyLanding(move: PlannedMove): LandingResult {
        if (move.clearedRows.isNotEmpty() || move.clearedCols.isNotEmpty()) {
            return LandingResult(LandingStatus.UNKNOWN)
        }
        val bitmap = captureLatestBitmap() ?: return LandingResult(LandingStatus.UNKNOWN)
        val calibration = AutomationBus.currentCalibration.value
        val after = try {
            withContext(Dispatchers.Default) {
                analyzer.analyze(bitmap, calibration).board
            }
        } finally {
            bitmap.recycle()
        }
        if (after.gridSize != move.boardBefore.gridSize) {
            return LandingResult(LandingStatus.UNKNOWN)
        }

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

    private fun fitLine(ps: List<Float>, es: List<Float>): Pair<Float, Float>? {
        val n = ps.size
        if (n < 2) return null
        val meanP = ps.sum() / n
        val meanE = es.sum() / n
        var varP = 0f
        var cov = 0f
        for (i in 0 until n) {
            val dp = ps[i] - meanP
            varP += dp * dp
            cov += dp * (es[i] - meanE)
        }
        varP /= n
        cov /= n
        if (varP < 0.8f) return null
        val slope = cov / varP
        val intercept = meanE - slope * meanP
        return slope to intercept
    }

    private fun sameParams(o: LandingObservation, c: BoardCalibration): Boolean =
        abs(o.gainX - c.dragTravelGainX) < 1e-4f &&
            abs(o.gainY - c.dragTravelGainY) < 1e-4f &&
            abs(o.lift - c.dragLiftOffsetNorm) < 1e-4f &&
            abs(o.offsetX - c.dragOffsetXNorm) < 1e-4f

    /**
     * Gözlenen kaymalardan (hücre cinsinden) mesafe düzeltmesini ve sabit kaymayı otomatik öğrenir.
     * Hata modeli: hata = eğim * (hedefin tahta merkezine uzaklığı) + sabit.
     */
    private suspend fun learnFromLanding(move: PlannedMove, landing: LandingResult) {
        val cal = AutomationBus.currentCalibration.value
        if (!cal.autoTuneEnabled) {
            landingObservations.clear()
            return
        }
        if (landing.status != LandingStatus.MATCHED && landing.status != LandingStatus.SHIFTED) return

        val n = cal.gridSize
        val (centerRow, centerCol) = move.targetPieceCenterGrid()
        landingObservations.add(
            LandingObservation(
                pRow = centerRow - n / 2f,
                pCol = centerCol - n / 2f,
                eRow = landing.dRow,
                eCol = landing.dCol,
                gainX = cal.dragTravelGainX,
                gainY = cal.dragTravelGainY,
                lift = cal.dragLiftOffsetNorm,
                offsetX = cal.dragOffsetXNorm
            )
        )
        landingObservations.retainAll { sameParams(it, cal) }
        while (landingObservations.size > 24) landingObservations.removeAt(0)
        if (landingObservations.size < 6) return

        if (landingObservations.all { it.eRow == 0 && it.eCol == 0 }) {
            landingObservations.clear()
            return
        }

        val damp = 0.8f
        var gainX = cal.dragTravelGainX
        var gainY = cal.dragTravelGainY
        var lift = cal.dragLiftOffsetNorm
        var offsetX = cal.dragOffsetXNorm
        var changed = false

        val rowFit = fitLine(
            landingObservations.map { it.pRow },
            landingObservations.map { it.eRow.toFloat() }
        )
        if (rowFit != null) {
            val s = rowFit.first.coerceIn(-0.5f, 0.5f)
            val a = rowFit.second.coerceIn(-2f, 2f)
            gainY = (cal.dragTravelGainY / (1f + damp * s)).coerceIn(0.55f, 1.20f)
            lift = (cal.dragLiftOffsetNorm -
                damp * a * cal.cellHeightNorm() * cal.dragTravelGainY / max(0.5f, 1f + s)
                ).coerceIn(0f, 0.30f)
            changed = true
        }

        val colFit = fitLine(
            landingObservations.map { it.pCol },
            landingObservations.map { it.eCol.toFloat() }
        )
        if (colFit != null) {
            val s = colFit.first.coerceIn(-0.5f, 0.5f)
            val a = colFit.second.coerceIn(-2f, 2f)
            gainX = (cal.dragTravelGainX / (1f + damp * s)).coerceIn(0.55f, 1.20f)
            offsetX = (cal.dragOffsetXNorm -
                damp * a * cal.cellWidthNorm() * cal.dragTravelGainX / max(0.5f, 1f + s)
                ).coerceIn(-0.08f, 0.08f)
            changed = true
        }

        if (!changed) return

        val updated = cal.copy(
            dragTravelGainX = gainX,
            dragTravelGainY = gainY,
            dragLiftOffsetNorm = lift,
            dragOffsetXNorm = offsetX
        ).clamped()
        landingObservations.clear()
        AutomationBus.updateCalibration(updated)
        CalibrationRepository.getInstance(this).saveCalibration(updated)
        AutomationBus.setStatus(
            "Otomatik ayar güncellendi • Dikey %${(updated.dragTravelGainY * 100).roundToInt()} " +
                "• Yatay %${(updated.dragTravelGainX * 100).roundToInt()}"
        )
    }

    private suspend fun dispatchMoveGesture(
        accService: BlockBlastAccessibilityService,
        move: PlannedMove,
        calibration: BoardCalibration
    ): Boolean {
        updateScreenMetrics()
        val (startNormX, startNormY) = calibration.traySlotCenterNorm(move.pieceSlotIndex)
        val (targetGridRow, targetGridCol) = move.targetPieceCenterGrid()

        // Düzeltme tahtanın merkezine göre uygulanır: kenarlara giderken fazla kayma azaltılır
        val boardCenterNormX = calibration.boardLeftNorm + calibration.boardWidthNorm / 2f
        val boardCenterNormY = calibration.boardTopNorm + calibration.boardHeightNorm / 2f
        val rawEndNormX = calibration.boardLeftNorm + targetGridCol * calibration.cellWidthNorm()
        val rawPieceNormY = calibration.boardTopNorm + targetGridRow * calibration.cellHeightNorm()
        val endNormX = boardCenterNormX + (rawEndNormX - boardCenterNormX) * calibration.dragTravelGainX +
            calibration.dragOffsetXNorm
        val pieceTargetNormY = boardCenterNormY + (rawPieceNormY - boardCenterNormY) * calibration.dragTravelGainY
        // Finger stays below the lifted piece by dragLiftOffsetNorm
        val endNormY = (pieceTargetNormY + calibration.dragLiftOffsetNorm).coerceIn(0.05f, 0.96f)

        val startX = startNormX * screenWidth
        val startY = startNormY * screenHeight
        val endX = endNormX * screenWidth
        val endY = endNormY * screenHeight

        return accService.performDrag(
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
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

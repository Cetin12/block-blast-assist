package com.example.automation

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.CalibrationRepository
import com.example.model.BoardAnalysisSnapshot
import com.example.model.BoardCalibration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

class OverlayControlService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var repository: CalibrationRepository

    private var gridOverlayView: BoardGridOverlayView? = null
    private var controlBarView: View? = null
    private var controlBarParams: WindowManager.LayoutParams? = null
    private var gridOverlayParams: WindowManager.LayoutParams? = null

    private var statusTextView: TextView? = null
    private var playBtnTextView: TextView? = null
    private var calibrateBtnTextView: TextView? = null

    private var screenWidth = 1080
    private var screenHeight = 2400

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        repository = CalibrationRepository.getInstance(this)
        updateScreenMetrics()

        attachGridOverlay()
        attachFloatingControlBar()

        serviceScope.launch {
            repository.calibrationFlow.collectLatest { cal ->
                AutomationBus.updateCalibration(cal)
                gridOverlayView?.updateState(
                    calibration = cal,
                    analysis = AutomationBus.latestAnalysis.value,
                    isCalibrationMode = AutomationBus.isOverlayCalibrationMode.value
                )
            }
        }

        serviceScope.launch {
            combine(
                AutomationBus.latestAnalysis,
                AutomationBus.isOverlayCalibrationMode,
                AutomationBus.isAutoPlaying,
                AutomationBus.statusMessage
            ) { analysis, calibMode, autoPlaying, status ->
                QuadState(analysis, calibMode, autoPlaying, status)
            }.collectLatest { state ->
                gridOverlayView?.updateState(
                    calibration = AutomationBus.currentCalibration.value,
                    analysis = state.analysis,
                    isCalibrationMode = state.calibMode
                )
                updateOverlayTouchability(state.calibMode)
                statusTextView?.text = state.status
                playBtnTextView?.text = if (state.autoPlaying) "❚❚ Durdur" else "▶ Oto-Oyna"
                playBtnTextView?.setBackgroundColor(
                    if (state.autoPlaying) Color.parseColor("#FF5252") else Color.parseColor("#00E5FF")
                )
                playBtnTextView?.setTextColor(
                    if (state.autoPlaying) Color.WHITE else Color.parseColor("#002026")
                )
                calibrateBtnTextView?.text = if (state.calibMode) "✓ Kaydet" else "⊞ Tahta Boyutu"
                calibrateBtnTextView?.setBackgroundColor(
                    if (state.calibMode) Color.parseColor("#00E676") else Color.parseColor("#243147")
                )
                calibrateBtnTextView?.setTextColor(
                    if (state.calibMode) Color.parseColor("#002412") else Color.parseColor("#FFB300")
                )
            }
        }

        AutomationBus.setOverlayActive(true)
    }

    private data class QuadState(
        val analysis: BoardAnalysisSnapshot?,
        val calibMode: Boolean,
        val autoPlaying: Boolean,
        val status: String
    )

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun attachGridOverlay() {
        val view = BoardGridOverlayView(
            context = this,
            onCalibrationChanged = { updated ->
                AutomationBus.updateCalibration(updated)
                serviceScope.launch {
                    repository.saveCalibration(updated)
                }
            }
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        gridOverlayView = view
        gridOverlayParams = params
        windowManager.addView(view, params)
    }

    private fun updateOverlayTouchability(isCalibrationMode: Boolean) {
        val view = gridOverlayView ?: return
        val params = gridOverlayParams ?: return
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val targetFlags = if (isCalibrationMode) {
            baseFlags
        } else {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (params.flags != targetFlags) {
            params.flags = targetFlags
            windowManager.updateViewLayout(view, params)
        }
    }

    private fun attachFloatingControlBar() {
        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#E60E1522"))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "BLOK ASİSTAN"
            textSize = 11f
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, 0, (12 * density).toInt(), 0)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 14f
            setTextColor(Color.parseColor("#FF5252"))
            setPadding((10 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
            setOnClickListener {
                AutomationBus.setAutoPlaying(false)
                stopSelf()
            }
        }

        headerRow.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(closeBtn)

        val statusTv = TextView(this).apply {
            text = AutomationBus.statusMessage.value
            textSize = 11f
            setTextColor(Color.parseColor("#C7D2E0"))
            maxLines = 1
            setPadding(0, (4 * density).toInt(), 0, (6 * density).toInt())
        }
        statusTextView = statusTv

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val playBtn = TextView(this).apply {
            text = "▶ Oto-Oyna"
            textSize = 12f
            setTextColor(Color.parseColor("#002026"))
            setBackgroundColor(Color.parseColor("#00E5FF"))
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
            setOnClickListener {
                if (AutomationBus.isOverlayCalibrationMode.value) {
                    AutomationBus.setOverlayCalibrationMode(false)
                }
                AutomationBus.toggleAutoPlaying()
            }
        }
        playBtnTextView = playBtn

        val stepBtn = TextView(this).apply {
            text = "⚡ Tek Hamle"
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#243147"))
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            setOnClickListener {
                AutomationBus.emitCommand(AutomationCommand.PlayTurnOnce)
            }
        }

        val calibBtn = TextView(this).apply {
            text = "⊞ Tahta Boyutu"
            textSize = 12f
            setTextColor(Color.parseColor("#FFB300"))
            setBackgroundColor(Color.parseColor("#243147"))
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            setOnClickListener {
                AutomationBus.setOverlayCalibrationMode(!AutomationBus.isOverlayCalibrationMode.value)
            }
        }
        calibrateBtnTextView = calibBtn

        val spacer1 = View(this)
        val spacer2 = View(this)
        btnRow.addView(playBtn)
        btnRow.addView(spacer1, LinearLayout.LayoutParams((6 * density).toInt(), 1))
        btnRow.addView(stepBtn)
        btnRow.addView(spacer2, LinearLayout.LayoutParams((6 * density).toInt(), 1))
        btnRow.addView(calibBtn)

        root.addView(headerRow)
        root.addView(statusTv)
        root.addView(btnRow)

        val container = FrameLayout(this).apply {
            addView(root)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (72 * density).toInt()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        headerRow.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (startX + (event.rawX - downRawX)).toInt().coerceIn(0, screenWidth - 150)
                    params.y = (startY + (event.rawY - downRawY)).toInt().coerceIn(0, screenHeight - 150)
                    windowManager.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        controlBarView = container
        controlBarParams = params
        windowManager.addView(container, params)
    }

    private fun updateScreenMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
        }
    }

    override fun onDestroy() {
        gridOverlayView?.let { windowManager.removeView(it) }
        controlBarView?.let { windowManager.removeView(it) }
        AutomationBus.setOverlayActive(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            context.startService(Intent(context, OverlayControlService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayControlService::class.java))
        }
    }
}

private class BoardGridOverlayView(
    context: Context,
    private val onCalibrationChanged: (BoardCalibration) -> Unit
) : View(context) {

    private var calibration = BoardCalibration()
    private var analysis: BoardAnalysisSnapshot? = null
    private var isCalibrationMode = false

    private enum class DragHandle { NONE, MOVE_BOARD, RESIZE_BOARD_BR, MOVE_TRAY, RESIZE_TRAY_B }
    private var activeHandle = DragHandle.NONE
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val boardFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#00E5FF")
    }

    private val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = Color.parseColor("#6600E5FF")
    }

    private val trayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        color = Color.parseColor("#FFB300")
    }

    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFB300")
    }

    private val ghostFillPaints = listOf(
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#7700E5FF") },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#77FFB300") },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#7700E676") }
    )

    private val ghostBorderPaints = listOf(
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.parseColor("#00E5FF") },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.parseColor("#FFB300") },
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.parseColor("#00E676") }
    )

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 30f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    fun updateState(
        calibration: BoardCalibration,
        analysis: BoardAnalysisSnapshot?,
        isCalibrationMode: Boolean
    ) {
        this.calibration = calibration
        this.analysis = analysis
        this.isCalibrationMode = isCalibrationMode
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val bLeft = calibration.boardLeftNorm * w
        val bTop = calibration.boardTopNorm * h
        val bWidth = calibration.boardWidthNorm * w
        val bHeight = calibration.boardHeightNorm * h
        val boardRect = RectF(bLeft, bTop, bLeft + bWidth, bTop + bHeight)

        val n = calibration.gridSize.coerceIn(6, 10)
        val cellW = bWidth / n
        val cellH = bHeight / n

        // Draw subtle calibration grid when calibrating or ghost preview enabled
        if (isCalibrationMode || calibration.showGhostPreview) {
            boardFramePaint.alpha = if (isCalibrationMode) 255 else 110
            gridLinePaint.alpha = if (isCalibrationMode) 160 else 50
            canvas.drawRect(boardRect, boardFramePaint)
            for (i in 1 until n) {
                val gx = bLeft + i * cellW
                val gy = bTop + i * cellH
                canvas.drawLine(gx, bTop, gx, bTop + bHeight, gridLinePaint)
                canvas.drawLine(bLeft, gy, bLeft + bWidth, gy, gridLinePaint)
            }
        }

        // Draw tray zone + handles in calibration mode
        if (isCalibrationMode) {
            val tPad = calibration.trayHorizontalPaddingNorm * w
            val tTop = calibration.trayTopNorm * h
            val tBottom = (calibration.trayTopNorm + calibration.trayHeightNorm) * h
            val trayRect = RectF(tPad, tTop, w - tPad, tBottom)
            canvas.drawRect(trayRect, trayPaint)

            val slotW = (w - 2f * tPad) / 3f
            canvas.drawLine(tPad + slotW, tTop, tPad + slotW, tBottom, trayPaint)
            canvas.drawLine(tPad + 2f * slotW, tTop, tPad + 2f * slotW, tBottom, trayPaint)

            // Corner resize handle for board
            canvas.drawCircle(bLeft + bWidth, bTop + bHeight, 24f, handlePaint)
            // Bottom edge handle for tray height
            canvas.drawCircle(w * 0.5f, tBottom, 20f, handlePaint)

            badgeTextPaint.textSize = 32f
            canvas.drawText(
                "TAHTA (${n}×${n}) • Sürükle veya Sağ Alt Köşeden Boyutlandır",
                w * 0.5f,
                (bTop - 20f).coerceAtLeast(60f),
                badgeTextPaint
            )
        }

        // Draw optimal #1, #2, #3 Ghost Move hints
        val moves = analysis?.solveResult?.moves
        if (!isCalibrationMode && calibration.showGhostPreview && !moves.isNullOrEmpty()) {
            moves.forEachIndexed { idx, move ->
                val fillPaint = ghostFillPaints[idx % 3]
                val borderPaint = ghostBorderPaints[idx % 3]

                for (cell in move.piece.cells) {
                    val rr = move.targetRow + cell.row
                    val cc = move.targetCol + cell.col
                    val cLeft = bLeft + cc * cellW + 3f
                    val cTop = bTop + rr * cellH + 3f
                    val cRect = RectF(cLeft, cTop, cLeft + cellW - 6f, cTop + cellH - 6f)
                    canvas.drawRoundRect(cRect, 8f, 8f, fillPaint)
                    canvas.drawRoundRect(cRect, 8f, 8f, borderPaint)
                }

                // Draw arrow from tray slot to target center
                val (sxNorm, syNorm) = calibration.traySlotCenterNorm(move.pieceSlotIndex)
                val (tr, tc) = move.targetPieceCenterGrid()
                val ex = bLeft + tc * cellW
                val ey = bTop + tr * cellH
                canvas.drawLine(sxNorm * w, syNorm * h, ex, ey, borderPaint)

                // Step badge (#1, #2, #3)
                badgeTextPaint.textSize = 28f
                canvas.drawText("#${idx + 1}", ex, ey + 10f, badgeTextPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isCalibrationMode) return false
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        val bLeft = calibration.boardLeftNorm * w
        val bTop = calibration.boardTopNorm * h
        val bRight = bLeft + calibration.boardWidthNorm * w
        val bBottom = bTop + calibration.boardHeightNorm * h

        val tTop = calibration.trayTopNorm * h
        val tBottom = (calibration.trayTopNorm + calibration.trayHeightNorm) * h

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                activeHandle = when {
                    abs(event.x - bRight) < 64f && abs(event.y - bBottom) < 64f -> DragHandle.RESIZE_BOARD_BR
                    abs(event.x - w * 0.5f) < 90f && abs(event.y - tBottom) < 55f -> DragHandle.RESIZE_TRAY_B
                    event.x in bLeft..bRight && event.y in bTop..bBottom -> DragHandle.MOVE_BOARD
                    event.y in tTop..tBottom -> DragHandle.MOVE_TRAY
                    else -> DragHandle.NONE
                }
                return activeHandle != DragHandle.NONE
            }
            MotionEvent.ACTION_MOVE -> {
                val dxNorm = (event.x - lastTouchX) / w
                val dyNorm = (event.y - lastTouchY) / h
                lastTouchX = event.x
                lastTouchY = event.y

                val updated = when (activeHandle) {
                    DragHandle.MOVE_BOARD -> calibration.copy(
                        boardLeftNorm = calibration.boardLeftNorm + dxNorm,
                        boardTopNorm = calibration.boardTopNorm + dyNorm
                    )
                    DragHandle.RESIZE_BOARD_BR -> {
                        val newW = (calibration.boardWidthNorm + dxNorm).coerceIn(0.35f, 0.96f)
                        val newH = if (calibration.lockSquareAspect) {
                            (newW * (w / h)).coerceIn(0.20f, 0.65f)
                        } else {
                            (calibration.boardHeightNorm + dyNorm).coerceIn(0.20f, 0.65f)
                        }
                        calibration.copy(boardWidthNorm = newW, boardHeightNorm = newH)
                    }
                    DragHandle.MOVE_TRAY -> calibration.copy(
                        trayTopNorm = calibration.trayTopNorm + dyNorm
                    )
                    DragHandle.RESIZE_TRAY_B -> calibration.copy(
                        trayHeightNorm = calibration.trayHeightNorm + dyNorm
                    )
                    DragHandle.NONE -> calibration
                }.clamped()

                if (updated != calibration) {
                    calibration = updated
                    invalidate()
                    onCalibrationChanged(updated)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeHandle = DragHandle.NONE
                return true
            }
        }
        return false
    }
}

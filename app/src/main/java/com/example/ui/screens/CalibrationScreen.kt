package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.BoardCalibration
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TacticalAmber
import com.example.viewmodel.CalibrationPreset
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PreviewDragMode {
    NONE,
    MOVE_BOARD,
    RESIZE_BOARD_CORNER,
    MOVE_TRAY,
    RESIZE_TRAY_BOTTOM
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalibrationScreen(
    calibration: BoardCalibration,
    importedScreenshot: Bitmap?,
    overlayGranted: Boolean,
    onUpdateCalibration: ((BoardCalibration) -> BoardCalibration) -> Unit,
    onSetGridSize: (Int) -> Unit,
    onApplyPreset: (CalibrationPreset) -> Unit,
    onResetCalibration: () -> Unit,
    onLaunchOverlayCalibration: () -> Unit,
    onScreenshotPicked: (android.net.Uri) -> Unit,
    onClearScreenshot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onScreenshotPicked) }
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header & Live Overlay Calibration Trigger
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp)),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tahta Boyutu & Konum Kalibrasyonu",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Doğru yere sürükleyip bırakmak için oyun tahtasının boyutunu ve alt 3 parça tepsisini cihazınıza göre ayarlayın. Önizlemede tahtayı sürükleyebilir veya turuncu köşe tutamacından büyütebilirsiniz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onLaunchOverlayCalibration,
                        enabled = overlayGranted,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("overlay_calibration_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TacticalAmber,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Oyun Üstünde Ayarla", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pick_calibration_screenshot_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ekran Görüntüsü")
                    }
                }
                if (importedScreenshot != null) {
                    OutlinedButton(
                        onClick = onClearScreenshot,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Örnek Şablona Dön")
                    }
                }
            }
        }

        // Interactive Visual Resizable Board Preview
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            InteractiveCalibrationCanvas(
                calibration = calibration,
                screenshot = importedScreenshot,
                onUpdateCalibration = onUpdateCalibration,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .fillMaxWidth(0.76f)
                    .aspectRatio(9f / 19.5f)
            )
        }

        // Grid Size Selector (6x6 .. 10x10)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp)),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tahta Izgara Boyutu",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(6, 7, 8, 9, 10).forEach { size ->
                        FilterChip(
                            selected = calibration.gridSize == size,
                            onClick = { onSetGridSize(size) },
                            label = {
                                Text(
                                    text = "${size}×${size}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("grid_size_${size}_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }
        }

        // Precision Board Size & Position Controls
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp)),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tahta Büyüklüğü ve Konumu",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "1:1 Oran",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = calibration.lockSquareAspect,
                            onCheckedChange = { locked ->
                                onUpdateCalibration { it.copy(lockSquareAspect = locked) }
                            },
                            modifier = Modifier.testTag("lock_square_switch")
                        )
                    }
                }

                PrecisionStepperSlider(
                    label = "Tahta Genişliği",
                    valueText = "%${(calibration.boardWidthNorm * 100).roundToInt()}",
                    value = calibration.boardWidthNorm,
                    range = 0.35f..0.96f,
                    step = 0.005f,
                    accent = ElectricCyan,
                    onValueChange = { newW ->
                        onUpdateCalibration { cur ->
                            val clampedW = newW.coerceIn(0.35f, 0.96f)
                            val newH = if (cur.lockSquareAspect) {
                                // Typical 9:19.5 phone ratio: square in pixels has heightNorm ≈ widthNorm * 0.48
                                val ratio = cur.boardHeightNorm / cur.boardWidthNorm.coerceAtLeast(0.1f)
                                (clampedW * ratio).coerceIn(0.20f, 0.65f)
                            } else {
                                cur.boardHeightNorm
                            }
                            cur.copy(boardWidthNorm = clampedW, boardHeightNorm = newH)
                        }
                    },
                    testTag = "board_width_slider"
                )

                PrecisionStepperSlider(
                    label = "Tahta Yüksekliği",
                    valueText = "%${(calibration.boardHeightNorm * 100).roundToInt()}",
                    value = calibration.boardHeightNorm,
                    range = 0.20f..0.65f,
                    step = 0.005f,
                    accent = ElectricCyan,
                    onValueChange = { newH ->
                        onUpdateCalibration { cur ->
                            val clampedH = newH.coerceIn(0.20f, 0.65f)
                            val newW = if (cur.lockSquareAspect) {
                                val ratio = cur.boardWidthNorm / cur.boardHeightNorm.coerceAtLeast(0.1f)
                                (clampedH * ratio).coerceIn(0.35f, 0.96f)
                            } else {
                                cur.boardWidthNorm
                            }
                            cur.copy(boardWidthNorm = newW, boardHeightNorm = clampedH)
                        }
                    },
                    testTag = "board_height_slider"
                )

                PrecisionStepperSlider(
                    label = "Yatay Konum (Sol Kenar)",
                    valueText = "%${(calibration.boardLeftNorm * 100).roundToInt()}",
                    value = calibration.boardLeftNorm,
                    range = 0.01f..0.40f,
                    step = 0.005f,
                    accent = TacticalAmber,
                    onValueChange = { left ->
                        onUpdateCalibration { it.copy(boardLeftNorm = left) }
                    },
                    testTag = "board_left_slider"
                )

                PrecisionStepperSlider(
                    label = "Dikey Konum (Üst Kenar)",
                    valueText = "%${(calibration.boardTopNorm * 100).roundToInt()}",
                    value = calibration.boardTopNorm,
                    range = 0.08f..0.45f,
                    step = 0.005f,
                    accent = TacticalAmber,
                    onValueChange = { top ->
                        onUpdateCalibration { it.copy(boardTopNorm = top) }
                    },
                    testTag = "board_top_slider"
                )
            }
        }

        // Tray & Finger Offset Calibration
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp)),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Parça Tepsisi & Otomatik Sürükleme Telafisi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                PrecisionStepperSlider(
                    label = "Alt Tepsi Üst Konumu",
                    valueText = "%${(calibration.trayTopNorm * 100).roundToInt()}",
                    value = calibration.trayTopNorm,
                    range = 0.55f..0.84f,
                    step = 0.005f,
                    accent = TacticalAmber,
                    onValueChange = { v -> onUpdateCalibration { it.copy(trayTopNorm = v) } },
                    testTag = "tray_top_slider"
                )

                PrecisionStepperSlider(
                    label = "Alt Tepsi Yüksekliği",
                    valueText = "%${(calibration.trayHeightNorm * 100).roundToInt()}",
                    value = calibration.trayHeightNorm,
                    range = 0.09f..0.28f,
                    step = 0.005f,
                    accent = TacticalAmber,
                    onValueChange = { v -> onUpdateCalibration { it.copy(trayHeightNorm = v) } },
                    testTag = "tray_height_slider"
                )

                PrecisionStepperSlider(
                    label = "Parmak Dikey Telafisi (Blok Yukarı Kayması)",
                    valueText = "%${(calibration.dragLiftOffsetNorm * 100).roundToInt()}",
                    value = calibration.dragLiftOffsetNorm,
                    range = 0.0f..0.30f,
                    step = 0.005f,
                    accent = EmeraldPulse,
                    onValueChange = { v -> onUpdateCalibration { it.copy(dragLiftOffsetNorm = v) } },
                    testTag = "drag_lift_slider"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Otomatik Hassas Ayar (parça kayarsa kendi düzeltir)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = calibration.autoTuneEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateCalibration { it.copy(autoTuneEnabled = enabled) }
                        },
                        modifier = Modifier.testTag("auto_tune_switch")
                    )
                }

                PrecisionStepperSlider(
                    label = "Yatay Mesafe Düzeltmesi (Sağ/Sol Fazla Kayıyorsa Azalt)",
                    valueText = String.format("%.0f%%", calibration.dragTravelGainX * 100),
                    value = calibration.dragTravelGainX,
                    range = 0.55f..1.20f,
                    step = 0.01f,
                    accent = EmeraldPulse,
                    onValueChange = { v -> onUpdateCalibration { it.copy(dragTravelGainX = v) } },
                    testTag = "drag_gain_x_slider"
                )

                PrecisionStepperSlider(
                    label = "Dikey Mesafe Düzeltmesi (Üst/Alt Fazla Kayıyorsa Azalt)",
                    valueText = String.format("%.0f%%", calibration.dragTravelGainY * 100),
                    value = calibration.dragTravelGainY,
                    range = 0.55f..1.20f,
                    step = 0.01f,
                    accent = EmeraldPulse,
                    onValueChange = { v -> onUpdateCalibration { it.copy(dragTravelGainY = v) } },
                    testTag = "drag_gain_y_slider"
                )

                PrecisionStepperSlider(
                    label = "Sürükleme Süresi",
                    valueText = "${calibration.dragDurationMs} ms",
                    value = calibration.dragDurationMs.toFloat(),
                    range = 140f..550f,
                    step = 20f,
                    accent = ElectricCyan,
                    onValueChange = { v -> onUpdateCalibration { it.copy(dragDurationMs = v.toLong()) } },
                    testTag = "drag_duration_slider"
                )

                PrecisionStepperSlider(
                    label = "Strateji (Hayatta Kalma ↔ Kombo Skoru)",
                    valueText = String.format("%.1fx", calibration.comboFocusWeight),
                    value = calibration.comboFocusWeight,
                    range = 0.6f..2.2f,
                    step = 0.1f,
                    accent = ElectricCyan,
                    onValueChange = { v -> onUpdateCalibration { it.copy(comboFocusWeight = v) } },
                    testTag = "combo_weight_slider"
                )
            }
        }

        // Presets & Reset
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CalibrationPreset.entries.forEach { preset ->
                OutlinedButton(
                    onClick = { onApplyPreset(preset) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(preset.title, style = MaterialTheme.typography.labelMedium)
                }
            }
            OutlinedButton(
                onClick = onResetCalibration,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("reset_calibration_btn")
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sıfırla", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun InteractiveCalibrationCanvas(
    calibration: BoardCalibration,
    screenshot: Bitmap?,
    onUpdateCalibration: ((BoardCalibration) -> BoardCalibration) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestCalibration by rememberUpdatedState(calibration)
    var dragMode by remember { mutableStateOf(PreviewDragMode.NONE) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0A1020))
            .border(2.dp, ObsidianCardBorder, RoundedCornerShape(24.dp))
    ) {
        if (screenshot != null) {
            Image(
                bitmap = screenshot.asImageBitmap(),
                contentDescription = "Kalibrasyon Ekran Görüntüsü",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val cal = latestCalibration
                            val bL = cal.boardLeftNorm * w
                            val bT = cal.boardTopNorm * h
                            val bR = bL + cal.boardWidthNorm * w
                            val bB = bT + cal.boardHeightNorm * h
                            val tT = cal.trayTopNorm * h
                            val tB = tT + cal.trayHeightNorm * h

                            dragMode = when {
                                abs(offset.x - bR) < 42f && abs(offset.y - bB) < 42f ->
                                    PreviewDragMode.RESIZE_BOARD_CORNER
                                abs(offset.x - w * 0.5f) < 60f && abs(offset.y - tB) < 36f ->
                                    PreviewDragMode.RESIZE_TRAY_BOTTOM
                                offset.x in bL..bR && offset.y in bT..bB ->
                                    PreviewDragMode.MOVE_BOARD
                                offset.y in tT..tB ->
                                    PreviewDragMode.MOVE_TRAY
                                else -> PreviewDragMode.NONE
                            }
                        },
                        onDragEnd = { dragMode = PreviewDragMode.NONE },
                        onDragCancel = { dragMode = PreviewDragMode.NONE },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val dx = dragAmount.x / w
                            val dy = dragAmount.y / h

                            onUpdateCalibration { cur ->
                                when (dragMode) {
                                    PreviewDragMode.MOVE_BOARD -> cur.copy(
                                        boardLeftNorm = cur.boardLeftNorm + dx,
                                        boardTopNorm = cur.boardTopNorm + dy
                                    )
                                    PreviewDragMode.RESIZE_BOARD_CORNER -> {
                                        val newW = (cur.boardWidthNorm + dx).coerceIn(0.35f, 0.96f)
                                        val newH = if (cur.lockSquareAspect) {
                                            val ratio = cur.boardHeightNorm / cur.boardWidthNorm.coerceAtLeast(0.1f)
                                            (newW * ratio).coerceIn(0.20f, 0.65f)
                                        } else {
                                            (cur.boardHeightNorm + dy).coerceIn(0.20f, 0.65f)
                                        }
                                        cur.copy(boardWidthNorm = newW, boardHeightNorm = newH)
                                    }
                                    PreviewDragMode.MOVE_TRAY -> cur.copy(
                                        trayTopNorm = cur.trayTopNorm + dy
                                    )
                                    PreviewDragMode.RESIZE_TRAY_BOTTOM -> cur.copy(
                                        trayHeightNorm = cur.trayHeightNorm + dy
                                    )
                                    PreviewDragMode.NONE -> cur
                                }
                            }
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val n = calibration.gridSize.coerceIn(6, 10)

            // Reference top score bar when no screenshot imported
            if (screenshot == null) {
                drawRoundRect(
                    color = Color(0xFF162038),
                    topLeft = Offset(w * 0.15f, h * 0.08f),
                    size = Size(w * 0.70f, h * 0.075f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }

            val bL = calibration.boardLeftNorm * w
            val bT = calibration.boardTopNorm * h
            val bW = calibration.boardWidthNorm * w
            val bH = calibration.boardHeightNorm * h
            val cellW = bW / n
            val cellH = bH / n

            // Board dark backdrop
            drawRoundRect(
                color = ElectricCyan.copy(alpha = if (screenshot == null) 0.14f else 0.08f),
                topLeft = Offset(bL, bT),
                size = Size(bW, bH),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = ElectricCyan,
                topLeft = Offset(bL, bT),
                size = Size(bW, bH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 3f)
            )

            // Grid lines
            for (i in 1 until n) {
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.55f),
                    start = Offset(bL + i * cellW, bT),
                    end = Offset(bL + i * cellW, bT + bH),
                    strokeWidth = 1.2f
                )
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.55f),
                    start = Offset(bL, bT + i * cellH),
                    end = Offset(bL + bW, bT + i * cellH),
                    strokeWidth = 1.2f
                )
            }

            // Corner resize handle
            drawCircle(
                color = TacticalAmber,
                radius = 13f,
                center = Offset(bL + bW, bT + bH)
            )
            drawCircle(
                color = Color.White,
                radius = 5f,
                center = Offset(bL + bW, bT + bH)
            )

            // Tray zone
            val tPad = calibration.trayHorizontalPaddingNorm * w
            val tTop = calibration.trayTopNorm * h
            val tH = calibration.trayHeightNorm * h
            val tW = w - 2f * tPad
            drawRoundRect(
                color = TacticalAmber.copy(alpha = 0.12f),
                topLeft = Offset(tPad, tTop),
                size = Size(tW, tH),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = TacticalAmber,
                topLeft = Offset(tPad, tTop),
                size = Size(tW, tH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(
                    width = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                )
            )
            val slotW = tW / 3f
            drawLine(TacticalAmber, Offset(tPad + slotW, tTop), Offset(tPad + slotW, tTop + tH), 1.5f)
            drawLine(TacticalAmber, Offset(tPad + 2f * slotW, tTop), Offset(tPad + 2f * slotW, tTop + tH), 1.5f)

            // Tray bottom resize dot
            drawCircle(
                color = TacticalAmber,
                radius = 10f,
                center = Offset(w * 0.5f, tTop + tH)
            )

            // Drag lift indicator (center cell -> finger position below)
            val samplePieceY = bT + bH * 0.5f
            val fingerDropY = (samplePieceY + calibration.dragLiftOffsetNorm * h).coerceAtMost(h * 0.96f)
            drawLine(
                color = EmeraldPulse,
                start = Offset(bL + bW * 0.5f, samplePieceY),
                end = Offset(bL + bW * 0.5f, fingerDropY),
                strokeWidth = 2.5f
            )
            drawCircle(
                color = EmeraldPulse,
                radius = 6f,
                center = Offset(bL + bW * 0.5f, fingerDropY)
            )
        }
    }
}

@Composable
private fun PrecisionStepperSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    accent: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onValueChange((value - step).coerceIn(range.start, range.endInclusive)) },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Remove, contentDescription = "$label azalt", tint = accent)
            }
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onValueChange,
                valueRange = range,
                modifier = Modifier
                    .weight(1f)
                    .testTag(testTag),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = ObsidianSurfaceVariant
                )
            )
            IconButton(
                onClick = { onValueChange((value + step).coerceIn(range.start, range.endInclusive)) },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Add, contentDescription = "$label artır", tint = accent)
            }
        }
    }
}

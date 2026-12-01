package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.BitBoard
import com.example.model.BlockPiece
import com.example.model.BoardCalibration
import com.example.model.CellOffset
import com.example.model.PieceCatalog
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class AnalyzedFrame(
    val board: BitBoard,
    val trayPieces: List<BlockPiece?>,
    val cellConfidences: List<Float>,
    val detectedEmptyBaselineColor: Int,
    val diagnosticMessage: String
)

class ScreenBoardAnalyzer {

    private data class CellStats(
        val rMean: Float,
        val gMean: Float,
        val bMean: Float,
        val satMean: Float,
        val valMean: Float
    )

    fun analyze(bitmap: Bitmap, calibration: BoardCalibration): AnalyzedFrame {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) {
            return AnalyzedFrame(
                board = BitBoard(calibration.gridSize),
                trayPieces = listOf(null, null, null),
                cellConfidences = emptyList(),
                detectedEmptyBaselineColor = Color.BLACK,
                diagnosticMessage = "Geçersiz ekran görüntüsü boyutu"
            )
        }

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val n = calibration.gridSize.coerceIn(6, 10)
        val boardLeftPx = calibration.boardLeftNorm * width
        val boardTopPx = calibration.boardTopNorm * height
        val boardWidthPx = calibration.boardWidthNorm * width
        val boardHeightPx = calibration.boardHeightNorm * height
        val cellW = boardWidthPx / n
        val cellH = boardHeightPx / n

        val cellStatsList = ArrayList<CellStats>(n * n)
        val hsv = FloatArray(3)

        for (r in 0 until n) {
            for (c in 0 until n) {
                val x0 = boardLeftPx + c * cellW
                val y0 = boardTopPx + r * cellH

                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                var sSum = 0f
                var vSum = 0f
                var count = 0

                // Sample 5x5 points inside the inner 44% of each cell to avoid border/bevel glow
                for (sy in 0 until 5) {
                    val py = (y0 + cellH * (0.28f + sy * 0.11f)).roundToInt().coerceIn(0, height - 1)
                    val rowOffset = py * width
                    for (sx in 0 until 5) {
                        val px = (x0 + cellW * (0.28f + sx * 0.11f)).roundToInt().coerceIn(0, width - 1)
                        val argb = pixels[rowOffset + px]
                        val red = Color.red(argb)
                        val green = Color.green(argb)
                        val blue = Color.blue(argb)
                        Color.RGBToHSV(red, green, blue, hsv)

                        rSum += red
                        gSum += green
                        bSum += blue
                        sSum += hsv[1]
                        vSum += hsv[2]
                        count++
                    }
                }

                cellStatsList.add(
                    CellStats(
                        rMean = rSum / count,
                        gMean = gSum / count,
                        bMean = bSum / count,
                        satMean = sSum / count,
                        valMean = vSum / count
                    )
                )
            }
        }

        // Estimate empty-cell background baseline from darkest low-saturation cells
        val darkestCells = cellStatsList
            .sortedBy { it.valMean + it.satMean * 0.45f }
            .take(max(4, (n * n) / 5))

        val baseR = darkestCells.map { it.rMean }.average().toFloat()
        val baseG = darkestCells.map { it.gMean }.average().toFloat()
        val baseB = darkestCells.map { it.bMean }.average().toFloat()
        val baseSat = darkestCells.map { it.satMean }.average().toFloat()
        val baseVal = darkestCells.map { it.valMean }.average().toFloat()

        val occupiedGrid = MutableList(n) { MutableList(n) { false } }
        val confidences = ArrayList<Float>(n * n)

        for (r in 0 until n) {
            for (c in 0 until n) {
                val st = cellStatsList[r * n + c]
                val dr = st.rMean - baseR
                val dg = st.gMean - baseG
                val db = st.bMean - baseB
                val colorDist = sqrt(dr * dr + dg * dg + db * db)
                val satDelta = st.satMean - baseSat
                val valDelta = st.valMean - baseVal

                // Occupied blocks in Block Blast are vibrant/brighter than dark navy/slate empty cells
                val score = (colorDist / 45f) + (satDelta * 2.2f) + (max(0f, valDelta) * 1.8f)
                val isOccupied = colorDist > 40f || (satDelta > 0.18f && valDelta > 0.08f) || valDelta > 0.18f
                occupiedGrid[r][c] = isOccupied
                confidences.add(score.coerceIn(0f, 1f))
            }
        }

        val bitBoard = BitBoard.fromBooleanGrid(occupiedGrid)

        // Extract 3 pieces from the bottom tray
        val trayTopPx = (calibration.trayTopNorm * height).roundToInt().coerceIn(0, height - 2)
        val trayBottomPx = ((calibration.trayTopNorm + calibration.trayHeightNorm) * height)
            .roundToInt()
            .coerceIn(trayTopPx + 2, height - 1)
        val trayPadPx = (calibration.trayHorizontalPaddingNorm * width).roundToInt()
        val usableTrayW = (width - 2 * trayPadPx).coerceAtLeast(30)
        val slotW = usableTrayW / 3f

        val pieces = (0 until 3).map { slotIdx ->
            val sLeft = (trayPadPx + slotIdx * slotW).roundToInt().coerceIn(0, width - 2)
            val sRight = (trayPadPx + (slotIdx + 1) * slotW).roundToInt().coerceIn(sLeft + 2, width - 1)
            extractTrayPiece(
                pixels = pixels,
                imgWidth = width,
                left = sLeft,
                top = trayTopPx,
                right = sRight,
                bottom = trayBottomPx,
                expectedMiniCellPx = cellW * 0.50f,
                slotIndex = slotIdx
            )
        }

        val baselineColor = Color.rgb(
            baseR.roundToInt().coerceIn(0, 255),
            baseG.roundToInt().coerceIn(0, 255),
            baseB.roundToInt().coerceIn(0, 255)
        )

        val pieceCount = pieces.count { it != null }
        return AnalyzedFrame(
            board = bitBoard,
            trayPieces = pieces,
            cellConfidences = confidences,
            detectedEmptyBaselineColor = baselineColor,
            diagnosticMessage = "${bitBoard.occupiedCount()} dolu hücre, $pieceCount parça algılandı"
        )
    }

    private fun extractTrayPiece(
        pixels: IntArray,
        imgWidth: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        expectedMiniCellPx: Float,
        slotIndex: Int
    ): BlockPiece? {
        val w = right - left
        val h = bottom - top
        if (w < 12 || h < 12) return null

        // Sample slot border corners to estimate tray background
        val cornerOffsets = listOf(
            left + 2 to top + 2,
            right - 3 to top + 2,
            left + 2 to bottom - 3,
            right - 3 to bottom - 3
        )
        var bgR = 0f
        var bgG = 0f
        var bgB = 0f
        for ((cx, cy) in cornerOffsets) {
            val argb = pixels[cy * imgWidth + cx]
            bgR += Color.red(argb)
            bgG += Color.green(argb)
            bgB += Color.blue(argb)
        }
        bgR /= 4f
        bgG /= 4f
        bgB /= 4f

        val fgMask = BooleanArray(w * h)
        val hsv = FloatArray(3)
        var minX = w
        var maxX = -1
        var minY = h
        var maxY = -1
        var fgCount = 0

        for (y in 0 until h) {
            val rowOff = (top + y) * imgWidth
            for (x in 0 until w) {
                val argb = pixels[rowOff + left + x]
                val r = Color.red(argb)
                val g = Color.green(argb)
                val b = Color.blue(argb)
                val dr = r - bgR
                val dg = g - bgG
                val db = b - bgB
                val dist = sqrt(dr * dr + dg * dg + db * db)
                Color.RGBToHSV(r, g, b, hsv)

                // Block Blast tray pieces are saturated/bright relative to dark tray background
                val isFg = dist > 44f || (hsv[1] > 0.28f && hsv[2] > 0.28f && dist > 26f)
                if (isFg) {
                    fgMask[y * w + x] = true
                    fgCount++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val minRequiredPixels = max(16, (expectedMiniCellPx * expectedMiniCellPx * 0.22f).roundToInt())
        if (fgCount < minRequiredPixels || maxX <= minX || maxY <= minY) {
            return null
        }

        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1

        // Infer piece grid dimensions (1..5) using mini-cell pitch with projection profile refinement
        val cellPitch = max(8f, expectedMiniCellPx)
        val estCols = inferDimensionCount(
            fgMask = fgMask,
            stride = w,
            minX = minX,
            minY = minY,
            boxW = boxW,
            boxH = boxH,
            isHorizontal = true,
            priorPitch = cellPitch
        )
        val estRows = inferDimensionCount(
            fgMask = fgMask,
            stride = w,
            minX = minX,
            minY = minY,
            boxW = boxW,
            boxH = boxH,
            isHorizontal = false,
            priorPitch = cellPitch
        )

        val cells = ArrayList<CellOffset>()
        val subW = boxW.toFloat() / estCols
        val subH = boxH.toFloat() / estRows

        for (r in 0 until estRows) {
            for (c in 0 until estCols) {
                val sx0 = (minX + (c + 0.25f) * subW).roundToInt().coerceIn(minX, maxX)
                val sx1 = (minX + (c + 0.75f) * subW).roundToInt().coerceIn(sx0, maxX)
                val sy0 = (minY + (r + 0.25f) * subH).roundToInt().coerceIn(minY, maxY)
                val sy1 = (minY + (r + 0.75f) * subH).roundToInt().coerceIn(sy0, maxY)

                var hit = 0
                var tot = 0
                for (yy in sy0..sy1) {
                    for (xx in sx0..sx1) {
                        tot++
                        if (fgMask[yy * w + xx]) hit++
                    }
                }
                if (tot > 0 && hit.toFloat() / tot >= 0.34f) {
                    cells.add(CellOffset(r, c))
                }
            }
        }

        if (cells.isEmpty()) return null
        return PieceCatalog.matchOrCreate(cells, colorIndex = slotIndex % 6)
    }

    private fun inferDimensionCount(
        fgMask: BooleanArray,
        stride: Int,
        minX: Int,
        minY: Int,
        boxW: Int,
        boxH: Int,
        isHorizontal: Boolean,
        priorPitch: Float
    ): Int {
        val span = if (isHorizontal) boxW else boxH
        val initialGuess = (span / priorPitch).roundToInt().coerceIn(1, 5)

        // Refine guess by checking if a candidate count 1..5 aligns cleanly with seam valleys
        var bestCount = initialGuess
        var bestScore = Float.NEGATIVE_INFINITY
        val crossSpan = if (isHorizontal) boxH else boxW

        for (count in 1..5) {
            val unitSize = span.toFloat() / count
            if (unitSize < priorPitch * 0.58f || unitSize > priorPitch * 1.65f) continue

            // Prefer candidate counts close to priorPitch and having low pixel density on internal seams
            val pitchPenalty = abs(unitSize - priorPitch) / priorPitch
            var seamPenalty = 0f
            if (count > 1) {
                for (k in 1 until count) {
                    val seamPos = ((if (isHorizontal) minX else minY) + k * unitSize).roundToInt()
                    var seamHits = 0
                    for (t in 0 until crossSpan) {
                        val px = if (isHorizontal) seamPos else minX + t
                        val py = if (isHorizontal) minY + t else seamPos
                        if (fgMask[py * stride + px]) seamHits++
                    }
                    seamPenalty += (seamHits.toFloat() / max(1, crossSpan))
                }
                seamPenalty /= (count - 1)
            }

            val candidateScore = 1.0f - pitchPenalty * 1.4f - seamPenalty * 0.25f
            if (candidateScore > bestScore) {
                bestScore = candidateScore
                bestCount = count
            }
        }
        return bestCount
    }
}

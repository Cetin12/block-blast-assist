package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class BoardCalibration(
    val gridSize: Int = 8,
    val boardLeftNorm: Float = 0.068f,
    val boardTopNorm: Float = 0.235f,
    val boardWidthNorm: Float = 0.864f,
    val boardHeightNorm: Float = 0.415f,
    val lockSquareAspect: Boolean = true,
    val trayTopNorm: Float = 0.715f,
    val trayHeightNorm: Float = 0.165f,
    val trayHorizontalPaddingNorm: Float = 0.055f,
    val dragLiftOffsetNorm: Float = 0.085f,
    val dragDurationMs: Long = 260L,
    val dragTravelGainX: Float = 1.0f,
    val dragTravelGainY: Float = 1.0f,
    val dragOffsetXNorm: Float = 0.0f,
    val traySlot0OffsetXNorm: Float = 0.0f,
    val traySlot1OffsetXNorm: Float = 0.0f,
    val traySlot2OffsetXNorm: Float = 0.0f,
    val traySlot0OffsetYNorm: Float = 0.0f,
    val traySlot1OffsetYNorm: Float = 0.0f,
    val traySlot2OffsetYNorm: Float = 0.0f,
    val autoTuneEnabled: Boolean = true,
    val settleDelayMs: Long = 380L,
    val autoPlayEnabled: Boolean = true,
    val showGhostPreview: Boolean = true,
    val comboFocusWeight: Float = 1.4f
) {
    fun cellWidthNorm(): Float = boardWidthNorm / gridSize.coerceAtLeast(1)
    fun cellHeightNorm(): Float = boardHeightNorm / gridSize.coerceAtLeast(1)

    fun traySlotOffsetXNorm(slotIndex: Int): Float = when (slotIndex.coerceIn(0, 2)) {
        0 -> traySlot0OffsetXNorm
        1 -> traySlot1OffsetXNorm
        else -> traySlot2OffsetXNorm
    }

    fun traySlotOffsetYNorm(slotIndex: Int): Float = when (slotIndex.coerceIn(0, 2)) {
        0 -> traySlot0OffsetYNorm
        1 -> traySlot1OffsetYNorm
        else -> traySlot2OffsetYNorm
    }

    fun withTraySlotOffsetX(slotIndex: Int, offset: Float): BoardCalibration {
        val safeOffset = offset.coerceIn(-0.12f, 0.12f)
        return when (slotIndex.coerceIn(0, 2)) {
            0 -> copy(traySlot0OffsetXNorm = safeOffset)
            1 -> copy(traySlot1OffsetXNorm = safeOffset)
            else -> copy(traySlot2OffsetXNorm = safeOffset)
        }
    }

    fun withTraySlotOffsetY(slotIndex: Int, offset: Float): BoardCalibration {
        val safeOffset = offset.coerceIn(-0.12f, 0.12f)
        return when (slotIndex.coerceIn(0, 2)) {
            0 -> copy(traySlot0OffsetYNorm = safeOffset)
            1 -> copy(traySlot1OffsetYNorm = safeOffset)
            else -> copy(traySlot2OffsetYNorm = safeOffset)
        }
    }

    fun cellCenterNorm(row: Int, col: Int): Pair<Float, Float> {
        val cw = cellWidthNorm()
        val ch = cellHeightNorm()
        val cx = boardLeftNorm + (col + 0.5f) * cw
        val cy = boardTopNorm + (row + 0.5f) * ch
        return cx to cy
    }

    fun traySlotCenterNorm(slotIndex: Int): Pair<Float, Float> {
        val safeSlot = slotIndex.coerceIn(0, 2)
        val usableWidth = (1f - 2f * trayHorizontalPaddingNorm).coerceAtLeast(0.2f)
        val slotW = usableWidth / 3f
        val cx = (trayHorizontalPaddingNorm + (safeSlot + 0.5f) * slotW) + traySlotOffsetXNorm(safeSlot)
        val cy = trayTopNorm + trayHeightNorm * 0.5f + traySlotOffsetYNorm(safeSlot)
        return cx to cy
    }

    fun clamped(): BoardCalibration {
        val gs = gridSize.coerceIn(6, 10)
        val w = boardWidthNorm.coerceIn(0.35f, 0.96f)
        val h = boardHeightNorm.coerceIn(0.20f, 0.65f)
        val left = boardLeftNorm.coerceIn(0.01f, (1f - w - 0.01f).coerceAtLeast(0.01f))
        val top = boardTopNorm.coerceIn(0.05f, (0.85f - h).coerceAtLeast(0.05f))
        val tH = trayHeightNorm.coerceIn(0.08f, 0.30f)
        val tTop = trayTopNorm.coerceIn(0.50f, (0.96f - tH).coerceAtLeast(0.50f))
        return copy(
            gridSize = gs,
            boardLeftNorm = left,
            boardTopNorm = top,
            boardWidthNorm = w,
            boardHeightNorm = h,
            trayTopNorm = tTop,
            trayHeightNorm = tH,
            trayHorizontalPaddingNorm = trayHorizontalPaddingNorm.coerceIn(0.0f, 0.20f),
            dragLiftOffsetNorm = dragLiftOffsetNorm.coerceIn(0.0f, 0.30f),
            dragDurationMs = dragDurationMs.coerceIn(120L, 600L),
            dragTravelGainX = dragTravelGainX.coerceIn(0.55f, 1.20f),
            dragTravelGainY = dragTravelGainY.coerceIn(0.55f, 1.20f),
            dragOffsetXNorm = dragOffsetXNorm.coerceIn(-0.08f, 0.08f),
            traySlot0OffsetXNorm = traySlot0OffsetXNorm.coerceIn(-0.12f, 0.12f),
            traySlot1OffsetXNorm = traySlot1OffsetXNorm.coerceIn(-0.12f, 0.12f),
            traySlot2OffsetXNorm = traySlot2OffsetXNorm.coerceIn(-0.12f, 0.12f),
            traySlot0OffsetYNorm = traySlot0OffsetYNorm.coerceIn(-0.12f, 0.12f),
            traySlot1OffsetYNorm = traySlot1OffsetYNorm.coerceIn(-0.12f, 0.12f),
            traySlot2OffsetYNorm = traySlot2OffsetYNorm.coerceIn(-0.12f, 0.12f),
            settleDelayMs = settleDelayMs.coerceIn(180L, 900L),
            comboFocusWeight = comboFocusWeight.coerceIn(0.5f, 2.5f)
        )
    }
}

@Immutable
data class CellOffset(val row: Int, val col: Int)

@Immutable
data class BlockPiece(
    val id: String,
    val name: String,
    val cells: List<CellOffset>,
    val colorIndex: Int = 0
) {
    val rows: Int = (cells.maxOfOrNull { it.row } ?: 0) + 1
    val cols: Int = (cells.maxOfOrNull { it.col } ?: 0) + 1
    val cellCount: Int = cells.size

    fun normalized(): BlockPiece {
        if (cells.isEmpty()) return this
        val minR = cells.minOf { it.row }
        val minC = cells.minOf { it.col }
        val sorted = cells.map { CellOffset(it.row - minR, it.col - minC) }
            .distinct()
            .sortedWith(compareBy({ it.row }, { it.col }))
        return copy(cells = sorted)
    }

    fun signature(): String {
        val norm = normalized()
        return norm.cells.joinToString(";") { "${it.row},${it.col}" }
    }
}

@Immutable
data class BitBoard(val gridSize: Int = 8, val lo: Long = 0L, val hi: Long = 0L) {
    fun isOccupied(row: Int, col: Int): Boolean {
        val idx = row * gridSize + col
        return if (idx < 64) ((lo ushr idx) and 1L) != 0L
        else ((hi ushr (idx - 64)) and 1L) != 0L
    }

    fun withCell(row: Int, col: Int, occupied: Boolean): BitBoard {
        val idx = row * gridSize + col
        return if (idx < 64) {
            val mask = 1L shl idx
            copy(lo = if (occupied) (lo or mask) else (lo and mask.inv()))
        } else {
            val mask = 1L shl (idx - 64)
            copy(hi = if (occupied) (hi or mask) else (hi and mask.inv()))
        }
    }

    fun occupiedCount(): Int = java.lang.Long.bitCount(lo) + java.lang.Long.bitCount(hi)
    fun isEmpty(): Boolean = lo == 0L && hi == 0L
    fun toBooleanGrid(): List<List<Boolean>> = List(gridSize) { r ->
        List(gridSize) { c -> isOccupied(r, c) }
    }

    companion object {
        fun fromBooleanGrid(grid: List<List<Boolean>>): BitBoard {
            val n = grid.size
            var lo = 0L
            var hi = 0L
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (grid[r][c]) {
                        val idx = r * n + c
                        if (idx < 64) lo = lo or (1L shl idx)
                        else hi = hi or (1L shl (idx - 64))
                    }
                }
            }
            return BitBoard(gridSize = n, lo = lo, hi = hi)
        }
    }
}

@Immutable
data class PlannedMove(
    val stepIndex: Int,
    val pieceSlotIndex: Int,
    val piece: BlockPiece,
    val targetRow: Int,
    val targetCol: Int,
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    val pointsEarned: Int,
    val boardBefore: BitBoard,
    val boardAfterClear: BitBoard
) {
    fun targetPieceCenterGrid(): Pair<Float, Float> {
        val centerCol = targetCol + piece.cols / 2f
        val centerRow = targetRow + piece.rows / 2f
        return centerRow to centerCol
    }
}

@Immutable
data class SolveResult(
    val moves: List<PlannedMove>,
    val totalScoreGain: Int,
    val totalLinesCleared: Int,
    val heuristicScore: Double,
    val solveTimeMs: Long,
    val isGameOver: Boolean,
    val evaluatedNodes: Int
)

@Immutable
data class BoardAnalysisSnapshot(
    val board: BitBoard,
    val detectedPieces: List<BlockPiece?>,
    val solveResult: SolveResult?,
    val timestampMs: Long = System.currentTimeMillis(),
    val statusNote: String = ""
)

@Immutable
data class SessionStats(
    val movesPlayed: Int = 0,
    val linesCleared: Int = 0,
    val totalEstimatedScore: Int = 0,
    val activeComboStreak: Int = 0,
    val lastSolveTimeMs: Long = 0L
)

object PieceCatalog {
    private fun p(id: String, name: String, color: Int, vararg coords: Pair<Int, Int>): BlockPiece =
        BlockPiece(id = id, name = name, cells = coords.map { CellOffset(it.first, it.second) }, colorIndex = color).normalized()

    val allPieces: List<BlockPiece> = listOf(
        p("dot_1x1", "1×1 Tekli", 0, 0 to 0),
        p("line_1x2", "1×2 Yatay", 1, 0 to 0, 0 to 1),
        p("line_2x1", "2×1 Dikey", 1, 0 to 0, 1 to 0),
        p("line_1x3", "1×3 Yatay", 2, 0 to 0, 0 to 1, 0 to 2),
        p("line_3x1", "3×1 Dikey", 2, 0 to 0, 1 to 0, 2 to 0),
        p("line_1x4", "1×4 Yatay", 3, 0 to 0, 0 to 1, 0 to 2, 0 to 3),
        p("line_4x1", "4×1 Dikey", 3, 0 to 0, 1 to 0, 2 to 0, 3 to 0),
        p("line_1x5", "1×5 Yatay", 4, 0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4),
        p("line_5x1", "5×1 Dikey", 4, 0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
        p("sq_2x2", "2×2 Kare", 1, 0 to 0, 0 to 1, 1 to 0, 1 to 1),
        p("sq_3x3", "3×3 Büyük Kare", 3, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2),
        p("rect_2x3", "2×3 Dikdörtgen", 5, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2),
        p("rect_3x2", "3×2 Dikdörtgen", 5, 0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1),
        p("l2_tl", "2×2 L (Sol Üst)", 2, 0 to 0, 0 to 1, 1 to 0),
        p("l2_tr", "2×2 L (Sağ Üst)", 2, 0 to 0, 0 to 1, 1 to 1),
        p("l2_bl", "2×2 L (Sol Alt)", 2, 0 to 0, 1 to 0, 1 to 1),
        p("l2_br", "2×2 L (Sağ Alt)", 2, 0 to 1, 1 to 0, 1 to 1),
        p("l3_bl", "3×3 L (Sol Alt)", 0, 0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2),
        p("l3_br", "3×3 L (Sağ Alt)", 0, 0 to 2, 1 to 2, 2 to 0, 2 to 1, 2 to 2),
        p("l3_tl", "3×3 L (Sol Üst)", 0, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 2 to 0),
        p("l3_tr", "3×3 L (Sağ Üst)", 0, 0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2),
        p("j_1", "3×2 J (Alt)", 4, 0 to 0, 1 to 0, 2 to 0, 2 to 1),
        p("j_2", "3×2 J (Ters)", 4, 0 to 1, 1 to 1, 2 to 0, 2 to 1),
        p("j_3", "2×3 L (Yatay)", 4, 0 to 0, 0 to 1, 0 to 2, 1 to 0),
        p("j_4", "2×3 L (Sağ)", 4, 0 to 0, 0 to 1, 0 to 2, 1 to 2),
        p("t_up", "T (Yukarı)", 5, 0 to 1, 1 to 0, 1 to 1, 1 to 2),
        p("t_down", "T (Aşağı)", 5, 0 to 0, 0 to 1, 0 to 2, 1 to 1),
        p("t_left", "T (Sol)", 5, 0 to 1, 1 to 0, 1 to 1, 2 to 1),
        p("t_right", "T (Sağ)", 5, 0 to 0, 1 to 0, 1 to 1, 2 to 0),
        p("z_h", "Z (Yatay)", 3, 0 to 0, 0 to 1, 1 to 1, 1 to 2),
        p("s_h", "S (Yatay)", 3, 0 to 1, 0 to 2, 1 to 0, 1 to 1),
        p("z_v", "Z (Dikey)", 3, 0 to 1, 1 to 0, 1 to 1, 2 to 0),
        p("s_v", "S (Dikey)", 3, 0 to 0, 1 to 0, 1 to 1, 2 to 1)
    )

    private val bySignature: Map<String, BlockPiece> = allPieces.associateBy { it.signature() }

    fun matchOrCreate(cells: List<CellOffset>, colorIndex: Int = 0): BlockPiece {
        if (cells.isEmpty()) return allPieces.first()
        val raw = BlockPiece(id = "custom", name = "Özel Parça", cells = cells, colorIndex = colorIndex).normalized()
        return bySignature[raw.signature()]?.copy(colorIndex = colorIndex)
            ?: raw.copy(id = "custom_${raw.rows}x${raw.cols}_${raw.cellCount}", name = "${raw.rows}×${raw.cols} Blok (${raw.cellCount})")
    }
}

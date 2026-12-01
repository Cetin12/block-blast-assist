package com.example.engine

import com.example.model.BitBoard
import com.example.model.BlockPiece
import com.example.model.PlannedMove
import com.example.model.SolveResult
import kotlin.math.max

class BlockBlastSolver {

    private class GridMasks(val n: Int) {
        val rowLo = LongArray(n)
        val rowHi = LongArray(n)
        val colLo = LongArray(n)
        val colHi = LongArray(n)
        val sq3x3Lo = LongArray(max(0, (n - 2) * (n - 2)))
        val sq3x3Hi = LongArray(max(0, (n - 2) * (n - 2)))

        init {
            for (r in 0 until n) {
                var rLo = 0L
                var rHi = 0L
                for (c in 0 until n) {
                    val idx = r * n + c
                    if (idx < 64) rLo = rLo or (1L shl idx) else rHi = rHi or (1L shl (idx - 64))
                }
                rowLo[r] = rLo
                rowHi[r] = rHi
            }
            for (c in 0 until n) {
                var cLo = 0L
                var cHi = 0L
                for (r in 0 until n) {
                    val idx = r * n + c
                    if (idx < 64) cLo = cLo or (1L shl idx) else cHi = cHi or (1L shl (idx - 64))
                }
                colLo[c] = cLo
                colHi[c] = cHi
            }
            if (n >= 3) {
                var k = 0
                for (r in 0..n - 3) {
                    for (c in 0..n - 3) {
                        var sLo = 0L
                        var sHi = 0L
                        for (dr in 0 until 3) {
                            for (dc in 0 until 3) {
                                val idx = (r + dr) * n + (c + dc)
                                if (idx < 64) sLo = sLo or (1L shl idx) else sHi = sHi or (1L shl (idx - 64))
                            }
                        }
                        sq3x3Lo[k] = sLo
                        sq3x3Hi[k] = sHi
                        k++
                    }
                }
            }
        }
    }

    private data class CandidateStep(
        val slotIndex: Int,
        val piece: BlockPiece,
        val row: Int,
        val col: Int,
        val clearedRows: List<Int>,
        val clearedCols: List<Int>,
        val pointsEarned: Int,
        val boardBefore: BitBoard,
        val boardAfter: BitBoard,
        val immediateHeuristic: Double
    )

    fun solve(
        board: BitBoard,
        trayPieces: List<BlockPiece?>,
        comboFocusWeight: Float = 1.4f
    ): SolveResult {
        val startTime = System.nanoTime()
        val n = board.gridSize.coerceIn(6, 10)
        val masks = GridMasks(n)

        val activePieces = trayPieces.mapIndexedNotNull { index, piece ->
            piece?.let { index to it.normalized() }
        }

        if (activePieces.isEmpty()) {
            return SolveResult(
                moves = emptyList(),
                totalScoreGain = 0,
                totalLinesCleared = 0,
                heuristicScore = 0.0,
                solveTimeMs = 0L,
                isGameOver = false,
                evaluatedNodes = 0
            )
        }

        var evaluatedNodes = 0
        var bestSequence: List<CandidateStep> = emptyList()
        var bestScoreGain = 0
        var bestLines = 0
        var bestHeuristic = Double.NEGATIVE_INFINITY

        // Generate all permutations of activePieces (max 3! = 6)
        val permutations = generatePermutations(activePieces)

        // Beam width limits keep worst-case 1x1+1x1+1x1 solves under ~20ms
        val beamWidthDepth0 = when (activePieces.size) {
            1 -> 100
            2 -> 42
            else -> 24
        }
        val beamWidthDepth1 = 16

        fun expandLevel(
            currentBoard: BitBoard,
            order: List<Pair<Int, BlockPiece>>,
            depth: Int,
            accumulated: List<CandidateStep>,
            accScore: Int,
            accLines: Int
        ) {
            if (depth == order.size) {
                val endBonus = evaluateBoard(currentBoard, masks, accLines > 0, comboFocusWeight) +
                    accScore * (1.25 * comboFocusWeight)
                if (accumulated.size > bestSequence.size ||
                    (accumulated.size == bestSequence.size && endBonus > bestHeuristic)
                ) {
                    bestSequence = accumulated
                    bestScoreGain = accScore
                    bestLines = accLines
                    bestHeuristic = endBonus
                }
                return
            }

            val (slotIdx, piece) = order[depth]
            val candidates = generatePlacements(
                board = currentBoard,
                slotIndex = slotIdx,
                piece = piece,
                masks = masks,
                comboFocusWeight = comboFocusWeight
            )
            evaluatedNodes += candidates.size

            if (candidates.isEmpty()) {
                // Partial sequence fallback if full 3-piece completion isn't possible
                if (accumulated.isNotEmpty()) {
                    val partialScore = evaluateBoard(currentBoard, masks, accLines > 0, comboFocusWeight) +
                        accScore * 1.1 - 400.0 * (order.size - depth)
                    if (accumulated.size > bestSequence.size ||
                        (accumulated.size == bestSequence.size && partialScore > bestHeuristic)
                    ) {
                        bestSequence = accumulated
                        bestScoreGain = accScore
                        bestLines = accLines
                        bestHeuristic = partialScore
                    }
                }
                return
            }

            val limit = when (depth) {
                0 -> beamWidthDepth0
                1 -> beamWidthDepth1
                else -> 1 // At final depth, the top sorted placement is strictly optimal!
            }

            val bounded = if (candidates.size > limit) {
                candidates.sortedByDescending { it.immediateHeuristic }.take(limit)
            } else {
                candidates
            }

            for (step in bounded) {
                expandLevel(
                    currentBoard = step.boardAfter,
                    order = order,
                    depth = depth + 1,
                    accumulated = accumulated + step,
                    accScore = accScore + step.pointsEarned,
                    accLines = accLines + step.clearedRows.size + step.clearedCols.size
                )
            }
        }

        for (perm in permutations) {
            expandLevel(
                currentBoard = board,
                order = perm,
                depth = 0,
                accumulated = emptyList(),
                accScore = 0,
                accLines = 0
            )
        }

        val elapsedMs = ((System.nanoTime() - startTime) / 1_000_000L).coerceAtLeast(1L)
        val plannedMoves = bestSequence.mapIndexed { idx, step ->
            PlannedMove(
                stepIndex = idx,
                pieceSlotIndex = step.slotIndex,
                piece = step.piece,
                targetRow = step.row,
                targetCol = step.col,
                clearedRows = step.clearedRows,
                clearedCols = step.clearedCols,
                pointsEarned = step.pointsEarned,
                boardBefore = step.boardBefore,
                boardAfterClear = step.boardAfter
            )
        }

        return SolveResult(
            moves = plannedMoves,
            totalScoreGain = bestScoreGain,
            totalLinesCleared = bestLines,
            heuristicScore = if (bestHeuristic == Double.NEGATIVE_INFINITY) 0.0 else bestHeuristic,
            solveTimeMs = elapsedMs,
            isGameOver = plannedMoves.isEmpty(),
            evaluatedNodes = evaluatedNodes
        )
    }

    private fun generatePlacements(
        board: BitBoard,
        slotIndex: Int,
        piece: BlockPiece,
        masks: GridMasks,
        comboFocusWeight: Float
    ): List<CandidateStep> {
        val n = masks.n
        if (piece.rows > n || piece.cols > n || piece.cells.isEmpty()) return emptyList()

        val result = ArrayList<CandidateStep>(32)
        val maxR = n - piece.rows
        val maxC = n - piece.cols

        for (r in 0..maxR) {
            for (c in 0..maxC) {
                var pLo = 0L
                var pHi = 0L
                for (cell in piece.cells) {
                    val idx = (r + cell.row) * n + (c + cell.col)
                    if (idx < 64) pLo = pLo or (1L shl idx) else pHi = pHi or (1L shl (idx - 64))
                }

                if ((board.lo and pLo) != 0L || (board.hi and pHi) != 0L) {
                    continue
                }

                val placedLo = board.lo or pLo
                val placedHi = board.hi or pHi

                var clearMaskLo = 0L
                var clearMaskHi = 0L
                val clearedRows = ArrayList<Int>(4)
                val clearedCols = ArrayList<Int>(4)

                for (rr in 0 until n) {
                    val rmLo = masks.rowLo[rr]
                    val rmHi = masks.rowHi[rr]
                    if ((placedLo and rmLo) == rmLo && (placedHi and rmHi) == rmHi) {
                        clearMaskLo = clearMaskLo or rmLo
                        clearMaskHi = clearMaskHi or rmHi
                        clearedRows.add(rr)
                    }
                }
                for (cc in 0 until n) {
                    val cmLo = masks.colLo[cc]
                    val cmHi = masks.colHi[cc]
                    if ((placedLo and cmLo) == cmLo && (placedHi and cmHi) == cmHi) {
                        clearMaskLo = clearMaskLo or cmLo
                        clearMaskHi = clearMaskHi or cmHi
                        clearedCols.add(cc)
                    }
                }

                val finalLo = placedLo and clearMaskLo.inv()
                val finalHi = placedHi and clearMaskHi.inv()
                val afterBoard = BitBoard(gridSize = n, lo = finalLo, hi = finalHi)

                val lineCount = clearedRows.size + clearedCols.size
                val linePoints = if (lineCount > 0) {
                    10 * lineCount * lineCount + (lineCount - 1) * 10
                } else {
                    0
                }
                val boardClearBonus = if (afterBoard.isEmpty()) 300 else 0
                val points = piece.cellCount + linePoints + boardClearBonus

                val heuristic = evaluateBoard(afterBoard, masks, lineCount > 0, comboFocusWeight) +
                    points * (1.25 * comboFocusWeight)

                result.add(
                    CandidateStep(
                        slotIndex = slotIndex,
                        piece = piece,
                        row = r,
                        col = c,
                        clearedRows = clearedRows,
                        clearedCols = clearedCols,
                        pointsEarned = points,
                        boardBefore = board,
                        boardAfter = afterBoard,
                        immediateHeuristic = heuristic
                    )
                )
            }
        }
        return result
    }

    private fun evaluateBoard(
        board: BitBoard,
        masks: GridMasks,
        hadLineClear: Boolean,
        comboFocusWeight: Float
    ): Double {
        val n = masks.n
        val totalCells = n * n
        val occupied = board.occupiedCount()
        val emptyCells = totalCells - occupied

        var score = emptyCells * 3.8

        // Combo preservation reward
        if (hadLineClear) {
            score += 48.0 * comboFocusWeight
        }

        // Open 3x3 survival pockets (crucial for surviving 3x3 and 3x3-L pieces)
        var open3x3 = 0
        for (i in masks.sq3x3Lo.indices) {
            if ((board.lo and masks.sq3x3Lo[i]) == 0L && (board.hi and masks.sq3x3Hi[i]) == 0L) {
                open3x3++
            }
        }
        score += open3x3 * 9.5

        // Surface smoothness & isolated 1x1 hole penalty
        var transitions = 0
        var isolatedHoles = 0
        var nearCompleteLines = 0

        for (r in 0 until n) {
            var rowOcc = 0
            var prevOcc = true // Wall boundary
            for (c in 0 until n) {
                val occ = board.isOccupied(r, c)
                if (occ) rowOcc++
                if (occ != prevOcc) transitions++
                prevOcc = occ

                if (!occ) {
                    val up = r == 0 || board.isOccupied(r - 1, c)
                    val down = r == n - 1 || board.isOccupied(r + 1, c)
                    val left = c == 0 || board.isOccupied(r, c - 1)
                    val right = c == n - 1 || board.isOccupied(r, c + 1)
                    if (up && down && left && right) {
                        isolatedHoles++
                    }
                }
            }
            if (!prevOcc) transitions++
            if (rowOcc == n - 1) nearCompleteLines++
        }

        for (c in 0 until n) {
            var colOcc = 0
            var prevOcc = true
            for (r in 0 until n) {
                val occ = board.isOccupied(r, c)
                if (occ) colOcc++
                if (occ != prevOcc) transitions++
                prevOcc = occ
            }
            if (!prevOcc) transitions++
            if (colOcc == n - 1) nearCompleteLines++
        }

        score -= transitions * 2.4
        score -= isolatedHoles * 28.0
        score += nearCompleteLines * (11.0 * comboFocusWeight)

        return score
    }

    private fun <T> generatePermutations(items: List<T>): List<List<T>> {
        if (items.size <= 1) return listOf(items)
        if (items.size == 2) return listOf(listOf(items[0], items[1]), listOf(items[1], items[0]))
        val result = ArrayList<List<T>>(6)
        for (i in items.indices) {
            val rest = items.filterIndexed { idx, _ -> idx != i }
            for (sub in generatePermutations(rest)) {
                result.add(listOf(items[i]) + sub)
            }
        }
        return result
    }
}

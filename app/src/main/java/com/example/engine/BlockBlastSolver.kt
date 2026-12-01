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

        init {
            for (r in 0 until n) {
                var lo = 0L
                var hi = 0L
                for (c in 0 until n) {
                    val idx = r * n + c
                    if (idx < 64) lo = lo or (1L shl idx) else hi = hi or (1L shl (idx - 64))
                }
                rowLo[r] = lo
                rowHi[r] = hi
            }
            for (c in 0 until n) {
                var lo = 0L
                var hi = 0L
                for (r in 0 until n) {
                    val idx = r * n + c
                    if (idx < 64) lo = lo or (1L shl idx) else hi = hi or (1L shl (idx - 64))
                }
                colLo[c] = lo
                colHi[c] = hi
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

    private data class SearchKey(
        val lo: Long,
        val hi: Long,
        val remainingSignature: String
    )

    private data class SearchResult(
        val moves: List<CandidateStep>,
        val scoreGain: Int,
        val linesCleared: Int,
        val heuristic: Double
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
            return SolveResult(emptyList(), 0, 0, 0.0, 0L, false, 0)
        }

        var evaluatedNodes = 0
        val memo = HashMap<SearchKey, SearchResult>(2048)

        fun search(currentBoard: BitBoard, order: List<Pair<Int, BlockPiece>>): SearchResult {
            if (order.isEmpty()) {
                val heuristic = evaluateBoard(currentBoard, masks, comboFocusWeight)
                return SearchResult(emptyList(), 0, 0, heuristic)
            }

            val signature = buildString(order.size * 12) {
                for ((slot, piece) in order) append(slot).append(':').append(piece.signature()).append('|')
            }
            val key = SearchKey(currentBoard.lo, currentBoard.hi, signature)
            memo[key]?.let { return it }

            val (slotIndex, piece) = order.first()
            val candidates = generatePlacements(
                board = currentBoard,
                slotIndex = slotIndex,
                piece = piece,
                masks = masks,
                comboFocusWeight = comboFocusWeight
            )
            evaluatedNodes += candidates.size

            if (candidates.isEmpty()) {
                val partial = SearchResult(
                    moves = emptyList(),
                    scoreGain = 0,
                    linesCleared = 0,
                    heuristic = evaluateBoard(currentBoard, masks, comboFocusWeight) -
                        order.size * 180.0
                )
                memo[key] = partial
                return partial
            }

            var best = SearchResult(
                moves = emptyList(),
                scoreGain = Int.MIN_VALUE,
                linesCleared = 0,
                heuristic = Double.NEGATIVE_INFINITY
            )

            for (step in candidates) {
                val suffix = search(step.boardAfter, order.drop(1))
                val moves = listOf(step) + suffix.moves
                val gain = step.pointsEarned + suffix.scoreGain
                val lines = step.clearedRows.size + step.clearedCols.size + suffix.linesCleared
                val heuristic = suffix.heuristic +
                    gain * (1.35 * comboFocusWeight) +
                    (step.clearedRows.size + step.clearedCols.size) * 24.0

                val better = heuristic > best.heuristic ||
                    (kotlin.math.abs(heuristic - best.heuristic) < 0.0001 &&
                        (gain > best.scoreGain ||
                            (gain == best.scoreGain && moves.size > best.moves.size)))

                if (better) {
                    best = SearchResult(moves, gain, lines, heuristic)
                }
            }

            memo[key] = best
            return best
        }

        var bestResult = SearchResult(emptyList(), 0, 0, Double.NEGATIVE_INFINITY)
        for (permutation in generatePermutations(activePieces)) {
            val result = search(board, permutation)
            val totalHeuristic = result.heuristic
            if (totalHeuristic > bestResult.heuristic ||
                (kotlin.math.abs(totalHeuristic - bestResult.heuristic) < 0.0001 &&
                    result.scoreGain > bestResult.scoreGain)
            ) {
                bestResult = result
            }
        }

        val elapsedMs = ((System.nanoTime() - startTime) / 1_000_000L).coerceAtLeast(1L)
        val plannedMoves = bestResult.moves.mapIndexed { index, step ->
            PlannedMove(
                stepIndex = index,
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
            totalScoreGain = bestResult.scoreGain.coerceAtLeast(0),
            totalLinesCleared = bestResult.linesCleared,
            heuristicScore = if (bestResult.heuristic.isFinite()) bestResult.heuristic else 0.0,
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

        val result = ArrayList<CandidateStep>(64)
        val maxR = n - piece.rows
        val maxC = n - piece.cols

        for (r in 0..maxR) {
            for (c in 0..maxC) {
                var pLo = 0L
                var pHi = 0L
                var occupied = false

                for (cell in piece.cells) {
                    val idx = (r + cell.row) * n + (c + cell.col)
                    val bit = if (idx < 64) 1L shl idx else 1L shl (idx - 64)
                    if (idx < 64) {
                        if ((board.lo and bit) != 0L) occupied = true
                        pLo = pLo or bit
                    } else {
                        if ((board.hi and bit) != 0L) occupied = true
                        pHi = pHi or bit
                    }
                }
                if (occupied) continue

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

                val afterBoard = BitBoard(
                    gridSize = n,
                    lo = placedLo and clearMaskLo.inv(),
                    hi = placedHi and clearMaskHi.inv()
                )
                val lineCount = clearedRows.size + clearedCols.size
                val linePoints = if (lineCount > 0) {
                    10 * lineCount * lineCount + (lineCount - 1) * 10
                } else 0
                val boardClearBonus = if (afterBoard.isEmpty()) 300 else 0
                val points = piece.cellCount + linePoints + boardClearBonus

                val heuristic = evaluateBoard(afterBoard, masks, comboFocusWeight) +
                    points * (1.35 * comboFocusWeight)

                result.add(CandidateStep(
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
                ))
            }
        }
        return result
    }

    private fun evaluateBoard(
        board: BitBoard,
        masks: GridMasks,
        comboFocusWeight: Float
    ): Double {
        val n = masks.n
        val occupied = board.occupiedCount()
        val empty = n * n - occupied

        var score = empty * 4.2
        var isolatedHoles = 0
        var transitions = 0
        var nearCompleteRows = 0
        var nearCompleteCols = 0
        var open2x2 = 0

        for (r in 0 until n) {
            var rowCount = 0
            var prev = true
            for (c in 0 until n) {
                val occ = board.isOccupied(r, c)
                if (occ) rowCount++
                if (occ != prev) transitions++
                prev = occ

                if (!occ) {
                    val up = r == 0 || board.isOccupied(r - 1, c)
                    val down = r == n - 1 || board.isOccupied(r + 1, c)
                    val left = c == 0 || board.isOccupied(r, c - 1)
                    val right = c == n - 1 || board.isOccupied(r, c + 1)
                    if (up && down && left && right) isolatedHoles++
                }
            }
            if (!prev) transitions++
            if (rowCount == n - 1) nearCompleteRows++
        }

        for (c in 0 until n) {
            var colCount = 0
            var prev = true
            for (r in 0 until n) {
                val occ = board.isOccupied(r, c)
                if (occ) colCount++
                if (occ != prev) transitions++
                prev = occ
            }
            if (!prev) transitions++
            if (colCount == n - 1) nearCompleteCols++
        }

        for (r in 0 until n - 1) {
            for (c in 0 until n - 1) {
                if (!board.isOccupied(r, c) && !board.isOccupied(r, c + 1) &&
                    !board.isOccupied(r + 1, c) && !board.isOccupied(r + 1, c + 1)
                ) open2x2++
            }
        }

        score -= isolatedHoles * 42.0
        score -= transitions * 3.2
        score += open2x2 * 5.5
        score += (nearCompleteRows + nearCompleteCols) * (13.0 * comboFocusWeight)
        if (occupied > n * n * 78 / 100) score -= (occupied - n * n * 78 / 100) * 8.0

        return score
    }

    private fun <T> generatePermutations(items: List<T>): List<List<T>> {
        if (items.size <= 1) return listOf(items)
        if (items.size == 2) return listOf(listOf(items[0], items[1]), listOf(items[1], items[0]))
        val result = ArrayList<List<T>>(6)
        for (i in items.indices) {
            val rest = items.filterIndexed { index, _ -> index != i }
            for (sub in generatePermutations(rest)) result.add(listOf(items[i]) + sub)
        }
        return result
    }
}

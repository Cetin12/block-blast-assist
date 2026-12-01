package com.example

import com.example.engine.BlockBlastSolver
import com.example.model.BitBoard
import com.example.model.BoardCalibration
import com.example.model.CellOffset
import com.example.model.PieceCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockBlastSolverTest {

    private val solver = BlockBlastSolver()

    @Test
    fun `solver clears double line and finds optimal permutation order`() {
        var board = BitBoard(gridSize = 8)
        for (c in 0..3) board = board.withCell(0, c, true)
        for (r in 1..7) board = board.withCell(r, 7, true)

        val sq2x2 = PieceCatalog.allPieces.first { it.id == "sq_2x2" }
        val bar1x4 = PieceCatalog.allPieces.first { it.id == "line_1x4" }
        val dot1x1 = PieceCatalog.allPieces.first { it.id == "dot_1x1" }

        val result = solver.solve(board, listOf(sq2x2, bar1x4, dot1x1))
        assertFalse(result.isGameOver)
        assertEquals(3, result.moves.size)
        assertTrue(result.totalLinesCleared >= 2)
        assertTrue(result.totalScoreGain >= 50)
    }

    @Test
    fun `solver handles 10x10 board without bit overflow`() {
        var board = BitBoard(gridSize = 10)
        for (c in 0..7) board = board.withCell(9, c, true)

        val line1x2 = PieceCatalog.allPieces.first { it.id == "line_1x2" }
        val result = solver.solve(board, listOf(line1x2, null, null))

        assertEquals(1, result.moves.size)
        val move = result.moves.first()
        assertEquals(9, move.targetRow)
        assertEquals(8, move.targetCol)
        assertEquals(listOf(9), move.clearedRows)
        assertEquals(0, move.boardAfterClear.occupiedCount())
    }

    @Test
    fun `solver detects game over when no valid placement exists`() {
        var board = BitBoard(gridSize = 6)
        for (r in 0 until 6) {
            for (c in 0 until 6) {
                board = board.withCell(r, c, true)
            }
        }
        val dot1x1 = PieceCatalog.allPieces.first { it.id == "dot_1x1" }
        val result = solver.solve(board, listOf(dot1x1))
        assertTrue(result.isGameOver)
        assertTrue(result.moves.isEmpty())
    }

    @Test
    fun `calibration clamping preserves valid normalized bounds`() {
        val raw = BoardCalibration(
            gridSize = 12,
            boardWidthNorm = 1.4f,
            boardHeightNorm = 0.05f,
            boardLeftNorm = -0.2f
        ).clamped()
        assertEquals(10, raw.gridSize)
        assertTrue(raw.boardWidthNorm in 0.35f..0.96f)
        assertTrue(raw.boardHeightNorm in 0.20f..0.65f)
        assertTrue(raw.boardLeftNorm >= 0.01f)
    }

    @Test
    fun `piece catalog normalizes custom shapes accurately`() {
        val shifted = listOf(CellOffset(3, 4), CellOffset(3, 5), CellOffset(4, 4), CellOffset(4, 5))
        val matched = PieceCatalog.matchOrCreate(shifted)
        assertEquals("sq_2x2", matched.id)
    }
}

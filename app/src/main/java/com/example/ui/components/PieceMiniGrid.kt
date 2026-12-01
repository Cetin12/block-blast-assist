package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BitBoard
import com.example.model.BlockPiece
import com.example.model.PlannedMove
import com.example.ui.theme.BlockAmber
import com.example.ui.theme.BlockCoral
import com.example.ui.theme.BlockCyan
import com.example.ui.theme.BlockEmerald
import com.example.ui.theme.BlockRoyalBlue
import com.example.ui.theme.BlockViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TacticalAmber

fun pieceColorByIndex(index: Int): Color = when ((index % 6 + 6) % 6) {
    0 -> BlockCyan
    1 -> BlockAmber
    2 -> BlockEmerald
    3 -> BlockCoral
    4 -> BlockViolet
    else -> BlockRoyalBlue
}

@Composable
fun BlockPieceMiniView(
    piece: BlockPiece?,
    modifier: Modifier = Modifier,
    boxSize: Dp = 64.dp
) {
    Box(
        modifier = modifier
            .size(boxSize)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg.copy(alpha = 0.7f))
            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        if (piece != null) {
            val baseColor = pieceColorByIndex(piece.colorIndex)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxDim = maxOf(piece.rows, piece.cols, 3).toFloat()
                val cellSize = minOf(size.width, size.height) / maxDim
                val totalW = piece.cols * cellSize
                val totalH = piece.rows * cellSize
                val offsetX = (size.width - totalW) * 0.5f
                val offsetY = (size.height - totalH) * 0.5f
                val gap = (cellSize * 0.12f).coerceAtLeast(1.5f)

                for (cell in piece.cells) {
                    val left = offsetX + cell.col * cellSize + gap * 0.5f
                    val top = offsetY + cell.row * cellSize + gap * 0.5f
                    val dim = cellSize - gap
                    drawRoundRect(
                        color = baseColor,
                        topLeft = Offset(left, top),
                        size = Size(dim, dim),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.28f),
                        topLeft = Offset(left + 1.5f, top + 1.5f),
                        size = Size((dim - 3f).coerceAtLeast(1f), (dim * 0.28f).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }
        }
    }
}

@Composable
fun InteractiveBoardCanvas(
    board: BitBoard,
    highlightedMove: PlannedMove?,
    allMoves: List<PlannedMove>,
    modifier: Modifier = Modifier,
    onCellTapped: ((row: Int, col: Int) -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val n = board.gridSize.coerceIn(6, 10)
    val displayBoard = highlightedMove?.boardBefore ?: board

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianSurfaceVariant)
            .border(1.5.dp, ObsidianCardBorder, RoundedCornerShape(18.dp))
            .padding(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (onCellTapped != null) {
                        Modifier.pointerInput(n) {
                            detectTapGestures { pos ->
                                val cellW = size.width.toFloat() / n
                                val cellH = size.height.toFloat() / n
                                val col = (pos.x / cellW).toInt().coerceIn(0, n - 1)
                                val row = (pos.y / cellH).toInt().coerceIn(0, n - 1)
                                onCellTapped(row, col)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val cellW = size.width / n
            val cellH = size.height / n
            val pad = (minOf(cellW, cellH) * 0.08f).coerceAtLeast(2f)

            val moveStepColors = listOf(ElectricCyan, TacticalAmber, EmeraldPulse)

            // Base cells
            for (r in 0 until n) {
                for (c in 0 until n) {
                    val left = c * cellW + pad
                    val top = r * cellH + pad
                    val cw = cellW - pad * 2f
                    val ch = cellH - pad * 2f
                    val isOcc = displayBoard.isOccupied(r, c)

                    drawRoundRect(
                        color = if (isOcc) Color(0xFF3E63DD) else Color(0xFF0E1420),
                        topLeft = Offset(left, top),
                        size = Size(cw, ch),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    if (isOcc) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(left + 2f, top + 2f),
                            size = Size((cw - 4f).coerceAtLeast(1f), (ch * 0.26f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            // Cleared line beam highlight for active step
            if (highlightedMove != null) {
                for (cr in highlightedMove.clearedRows) {
                    drawRoundRect(
                        color = EmeraldPulse.copy(alpha = 0.26f),
                        topLeft = Offset(0f, cr * cellH + pad * 0.5f),
                        size = Size(size.width, cellH - pad),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
                for (cc in highlightedMove.clearedCols) {
                    drawRoundRect(
                        color = EmeraldPulse.copy(alpha = 0.26f),
                        topLeft = Offset(cc * cellW + pad * 0.5f, 0f),
                        size = Size(cellW - pad, size.height),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }

            // Highlighted move or all planned moves preview
            val movesToShow = if (highlightedMove != null) listOf(highlightedMove) else allMoves
            movesToShow.forEach { move ->
                val accent = moveStepColors[move.stepIndex % 3]
                for (cell in move.piece.cells) {
                    val rr = move.targetRow + cell.row
                    val cc = move.targetCol + cell.col
                    if (rr in 0 until n && cc in 0 until n) {
                        val left = cc * cellW + pad
                        val top = rr * cellH + pad
                        val cw = cellW - pad * 2f
                        val ch = cellH - pad * 2f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.55f),
                            topLeft = Offset(left, top),
                            size = Size(cw, ch),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(left, top),
                            size = Size(cw, ch),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(width = 2.5f)
                        )
                    }
                }

                // Step badge
                val (centerR, centerC) = move.targetPieceCenterGrid()
                val label = "#${move.stepIndex + 1}"
                val measured = textMeasurer.measure(
                    text = label,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = centerC * cellW - measured.size.width * 0.5f,
                        y = centerR * cellH - measured.size.height * 0.5f
                    )
                )
            }
        }
    }
}

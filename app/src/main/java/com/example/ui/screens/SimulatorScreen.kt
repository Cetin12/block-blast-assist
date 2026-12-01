package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BlockPiece
import com.example.model.PieceCatalog
import com.example.ui.components.BlockPieceMiniView
import com.example.ui.components.InteractiveBoardCanvas
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TacticalAmber
import com.example.viewmodel.SandboxState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulatorScreen(
    sandbox: SandboxState,
    onToggleCell: (row: Int, col: Int) -> Unit,
    onClearBoard: () -> Unit,
    onRandomize: () -> Unit,
    onSelectPiece: (slotIndex: Int, piece: BlockPiece?) -> Unit,
    onSelectStep: (Int) -> Unit,
    onApplyTurn: () -> Unit,
    onScreenshotPicked: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingSlotIndex by remember { mutableIntStateOf(-1) }
    val showAllOverview = remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onScreenshotPicked) }
    )

    val solveResult = sandbox.solveResult
    val activeMove = if (!showAllOverview.value && sandbox.selectedPreviewStep >= 0) {
        solveResult?.moves?.getOrNull(sandbox.selectedPreviewStep)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Screenshot Vision Import & Randomize Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("analyze_screenshot_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Default.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ekran Görüntüsü Analiz Et", style = MaterialTheme.typography.labelLarge)
            }

            FilledTonalButton(
                onClick = onRandomize,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("randomize_sandbox_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Casino, contentDescription = "Rastgele Senaryo")
            }

            OutlinedButton(
                onClick = onClearBoard,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("clear_sandbox_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Tahtayı Temizle")
            }
        }

        sandbox.screenshotDiagnostic?.let { diag ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElectricCyan.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = "Piksel Analizi: $diag",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Interactive Board
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            InteractiveBoardCanvas(
                board = sandbox.board,
                highlightedMove = activeMove,
                allMoves = solveResult?.moves.orEmpty(),
                onCellTapped = onToggleCell,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .testTag("simulator_board_canvas")
            )
        }

        Text(
            text = "Hücrelere dokunarak dolu/boş durumunu değiştirebilir, alttaki 3 parçadan birine dokunarak şekli seçebilirsiniz.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 3 Tray Piece Slots
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            (0 until 3).forEach { idx ->
                val piece = sandbox.trayPieces.getOrNull(idx)
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { editingSlotIndex = idx }
                        .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
                        .testTag("tray_slot_$idx"),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PARÇA ${idx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        BlockPieceMiniView(piece = piece, boxSize = 58.dp)
                        Text(
                            text = piece?.name ?: "Boş",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Optimal Solution Card
        if (solveResult != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (solveResult.isGameOver) CoralDanger.copy(alpha = 0.6f) else EmeraldPulse.copy(alpha = 0.5f),
                        RoundedCornerShape(18.dp)
                    ),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Bolt,
                                contentDescription = null,
                                tint = if (solveResult.isGameOver) CoralDanger else EmeraldPulse
                            )
                            Text(
                                text = if (solveResult.isGameOver) "Geçerli Hamle Yok" else "En İyi Hamle Sırası",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${solveResult.solveTimeMs} ms • ${solveResult.evaluatedNodes} düğüm",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }

                    if (!solveResult.isGameOver) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TacticalAmber.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "+${solveResult.totalScoreGain} Tahmini Puan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TacticalAmber,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldPulse.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${solveResult.totalLinesCleared} Satır/Sütun Temizliği",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldPulse,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Step-by-step clickable cards
                        solveResult.moves.forEachIndexed { idx, move ->
                            val selected = !showAllOverview.value && sandbox.selectedPreviewStep == idx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) ElectricCyan.copy(alpha = 0.16f) else ObsidianSurfaceVariant
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) ElectricCyan else ObsidianCardBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        showAllOverview.value = false
                                        onSelectStep(idx)
                                    }
                                    .padding(10.dp)
                                    .testTag("solve_step_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (idx == 0) ElectricCyan else if (idx == 1) TacticalAmber else EmeraldPulse,
                                    fontWeight = FontWeight.Bold
                                )
                                BlockPieceMiniView(piece = move.piece, boxSize = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${move.piece.name} (Parça ${move.pieceSlotIndex + 1})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val clearedCount = move.clearedRows.size + move.clearedCols.size
                                    Text(
                                        text = "Hedef: Satır ${move.targetRow + 1}, Sütun ${move.targetCol + 1}" +
                                            if (clearedCount > 0) " • $clearedCount hat temizler" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "+${move.pointsEarned}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TacticalAmber
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showAllOverview.value = !showAllOverview.value },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (showAllOverview.value) "Adım Adım Göster" else "Tümünü Göster")
                            }
                            Button(
                                onClick = onApplyTurn,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("apply_turn_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPulse,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Oyna & Yeni Tur")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (editingSlotIndex in 0..2) {
        ModalBottomSheet(
            onDismissRequest = { editingSlotIndex = -1 },
            containerColor = ObsidianSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Parça ${editingSlotIndex + 1} Şeklini Seç",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = {
                            onSelectPiece(editingSlotIndex, null)
                            editingSlotIndex = -1
                        }
                    ) {
                        Text("Boş Bırak")
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 86.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(380.dp)
                ) {
                    items(PieceCatalog.allPieces, key = { it.id }) { catalogPiece ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianSurfaceVariant)
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectPiece(editingSlotIndex, catalogPiece)
                                    editingSlotIndex = -1
                                }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BlockPieceMiniView(piece = catalogPiece, boxSize = 52.dp)
                            Text(
                                text = catalogPiece.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BoardAnalysisSnapshot
import com.example.model.BoardCalibration
import com.example.model.SessionStats
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import com.example.ui.theme.TacticalAmber
import com.example.viewmodel.PermissionReadiness

@Composable
fun ControlCenterScreen(
    permissions: PermissionReadiness,
    calibration: BoardCalibration,
    isAutoPlaying: Boolean,
    statusMessage: String,
    sessionStats: SessionStats,
    latestAnalysis: BoardAnalysisSnapshot?,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilitySettings: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onStopMediaProjection: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleOverlay: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onOpenCalibrationTab: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(modifier = Modifier.fillMaxWidth().border(1.dp, ObsidianCardBorder, RoundedCornerShape(22.dp)), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = ObsidianSurface)) {
            Box(modifier = Modifier.fillMaxWidth().height(172.dp)) {
                Image(painter = painterResource(id = R.drawable.img_scanner_hero), contentDescription = "BlokAsistan Gerçek Zamanlı Tarayıcı", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors = listOf(ObsidianBg.copy(alpha = 0.25f), ObsidianBg.copy(alpha = 0.92f)))))
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusBadgePill(text = when { isAutoPlaying -> "OTOMATİK OYNUYOR"; permissions.overlayActive && permissions.projectionActive -> "CANLI İZLEME HAZIR"; else -> "KURULUM BEKLENİYOR" }, color = when { isAutoPlaying -> EmeraldPulse; permissions.overlayActive && permissions.projectionActive -> ElectricCyan; else -> TacticalAmber })
                        Surface(shape = RoundedCornerShape(10.dp), color = ObsidianSurfaceVariant.copy(alpha = 0.85f), modifier = Modifier.border(1.dp, ObsidianCardBorder, RoundedCornerShape(10.dp))) {
                            Text(text = "${calibration.gridSize}×${calibration.gridSize} TAHTA", style = MaterialTheme.typography.labelMedium, color = ElectricCyan, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "BlokAsistan Otomasyon", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(text = statusMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onToggleOverlay, enabled = permissions.overlayGranted, modifier = Modifier.weight(1f).height(54.dp).testTag("toggle_overlay_button"), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = if (permissions.overlayActive) CoralDanger else ElectricCyan, contentColor = if (permissions.overlayActive) Color.White else MaterialTheme.colorScheme.onPrimary)) {
                Icon(if (permissions.overlayActive) Icons.Default.Layers else Icons.Default.AutoAwesome, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)); Text(if (permissions.overlayActive) "Katmanı Kapat" else "Katmanı Başlat")
            }
            FilledTonalButton(onClick = onToggleAutoPlay, enabled = permissions.readyForFullAutomation, modifier = Modifier.weight(1f).height(54.dp).testTag("toggle_autoplay_button"), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = if (isAutoPlaying) TacticalAmber else MaterialTheme.colorScheme.primaryContainer, contentColor = if (isAutoPlaying) ObsidianBg else ElectricCyan)) {
                Icon(if (isAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)); Text(if (isAutoPlaying) "Durdur" else "Oto-Oyna")
            }
        }

        Card(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onOpenCalibrationTab).border(1.dp, TacticalAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp)).testTag("open_calibration_card"), colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceVariant)) {
            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(TacticalAmber.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.GridOn, null, tint = TacticalAmber) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tahta Boyutunu & Konumunu Ayarla", style = MaterialTheme.typography.titleMedium)
                    Text("Genişlik: ${(calibration.boardWidthNorm * 100).toInt()}% • Yükseklik: ${(calibration.boardHeightNorm * 100).toInt()}% • ${calibration.gridSize}×${calibration.gridSize}", style = MaterialTheme.typography.labelMedium, color = TacticalAmber)
                }
                Icon(Icons.Default.Tune, "Ayarla", tint = TacticalAmber)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Oturum Telemetrisi", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onResetStats, modifier = Modifier.minimumInteractiveComponentSize()) { Icon(Icons.Default.Refresh, "İstatistikleri Sıfırla") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TelemetryTile("HAMLE", "${sessionStats.movesPlayed}", ElectricCyan, Modifier.weight(1f))
            TelemetryTile("TEMİZLENEN", "${sessionStats.linesCleared} satır", EmeraldPulse, Modifier.weight(1f))
            TelemetryTile("TAHMİNİ SKOR", "+${sessionStats.totalEstimatedScore}", TacticalAmber, Modifier.weight(1f))
        }

        if (latestAnalysis?.solveResult != null) {
            val sr = latestAnalysis.solveResult
            Card(modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldPulse.copy(alpha = 0.4f), RoundedCornerShape(16.dp)), colors = CardDefaults.cardColors(containerColor = ObsidianSurface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Son Canlı Çözüm • ${sr.solveTimeMs} ms", style = MaterialTheme.typography.labelMedium, color = EmeraldPulse)
                    Text("${sr.moves.size} hamlede +${sr.totalScoreGain} puan (${sr.totalLinesCleared} satır/sütun temizliği)", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        Text("Sistem İzinleri ve Servisler", style = MaterialTheme.typography.titleMedium)
        PermissionStepCard("1. Ekran Görüntüsü Yakalama (MediaProjection)", "Block Blast tahtasını ve alt 3 parçayı gerçek zamanlı tarar.", permissions.projectionActive, Icons.Default.ScreenshotMonitor, if (permissions.projectionActive) "Durdur" else "İzin Ver", if (permissions.projectionActive) onStopMediaProjection else onRequestMediaProjection, "permission_projection_btn")
        PermissionStepCard("2. Üst Katman (Yüzen Tahta & Kontrol)", "Oyunun üzerinde kalibrasyon ızgarası ve hayalet hamle okları gösterir.", permissions.overlayGranted, Icons.Default.Layers, if (permissions.overlayGranted) "Aktif" else "Ayarlara Git", onRequestOverlayPermission, "permission_overlay_btn")
        PermissionStepCard("3. Erişilebilirlik Servisi (Oto-Sürükleme)", "Hesaplanan en yüksek skorlu hamleleri otomatik sürükleyip bırakır.", permissions.accessibilityEnabled, Icons.Default.AccessibilityNew, if (permissions.accessibilityEnabled) "Bağlı" else "Etkinleştir", onRequestAccessibilitySettings, "permission_accessibility_btn")
        if (!permissions.notificationGranted) PermissionStepCard("4. Bildirim İzni", "Arka plan ekran tarama servisinin kesintisiz çalışması için gereklidir.", false, Icons.Default.NotificationsActive, "İzin Ver", onRequestNotificationPermission, "permission_notification_btn")
        Spacer(Modifier.height(12.dp))
    }
}

@Composable private fun StatusBadgePill(text: String, color: Color) {
    Row(modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color)); Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun TelemetryTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier.border(1.dp, ObsidianCardBorder, RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = ObsidianSurface)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold) }
    }
}

@Composable private fun PermissionStepCard(title: String, description: String, isReady: Boolean, icon: ImageVector, actionLabel: String, onClick: () -> Unit, testTag: String) {
    Card(modifier = Modifier.fillMaxWidth().border(1.dp, if (isReady) EmeraldPulse.copy(alpha = 0.45f) else ObsidianCardBorder, RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = ObsidianSurface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background((if (isReady) EmeraldPulse else ElectricCyan).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(if (isReady) Icons.Default.CheckCircle else icon, null, tint = if (isReady) EmeraldPulse else ElectricCyan) }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            FilledTonalButton(onClick = onClick, modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = if (isReady) EmeraldPulse.copy(alpha = 0.15f) else ObsidianSurfaceVariant, contentColor = if (isReady) EmeraldPulse else ElectricCyan)) { Text(actionLabel, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

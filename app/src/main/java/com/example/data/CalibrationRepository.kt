package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BoardCalibration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.calibrationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "blok_asistan_calibration"
)

class CalibrationRepository(private val context: Context) {

    private object Keys {
        val GRID_SIZE = intPreferencesKey("grid_size")
        val BOARD_LEFT = floatPreferencesKey("board_left")
        val BOARD_TOP = floatPreferencesKey("board_top")
        val BOARD_WIDTH = floatPreferencesKey("board_width")
        val BOARD_HEIGHT = floatPreferencesKey("board_height")
        val LOCK_SQUARE = booleanPreferencesKey("lock_square")
        val TRAY_TOP = floatPreferencesKey("tray_top")
        val TRAY_HEIGHT = floatPreferencesKey("tray_height")
        val TRAY_PAD = floatPreferencesKey("tray_pad")
        val DRAG_LIFT_OFFSET = floatPreferencesKey("drag_lift_offset")
        val DRAG_DURATION_MS = longPreferencesKey("drag_duration_ms")
        val DRAG_TRAVEL_GAIN_X = floatPreferencesKey("drag_travel_gain_x")
        val DRAG_TRAVEL_GAIN_Y = floatPreferencesKey("drag_travel_gain_y")
        val DRAG_OFFSET_X = floatPreferencesKey("drag_offset_x")
        val SLOT0_OFFSET_X = floatPreferencesKey("tray_slot0_offset_x")
        val SLOT1_OFFSET_X = floatPreferencesKey("tray_slot1_offset_x")
        val SLOT2_OFFSET_X = floatPreferencesKey("tray_slot2_offset_x")
        val SLOT0_OFFSET_Y = floatPreferencesKey("tray_slot0_offset_y")
        val SLOT1_OFFSET_Y = floatPreferencesKey("tray_slot1_offset_y")
        val SLOT2_OFFSET_Y = floatPreferencesKey("tray_slot2_offset_y")
        val AUTO_TUNE = booleanPreferencesKey("auto_tune")
        val SETTLE_DELAY_MS = longPreferencesKey("settle_delay_ms")
        val AUTO_PLAY = booleanPreferencesKey("auto_play")
        val GHOST_PREVIEW = booleanPreferencesKey("ghost_preview")
        val COMBO_WEIGHT = floatPreferencesKey("combo_weight")
    }

    val calibrationFlow: Flow<BoardCalibration> = context.calibrationDataStore.data.map { prefs ->
        val d = BoardCalibration()
        BoardCalibration(
            gridSize = prefs[Keys.GRID_SIZE] ?: d.gridSize,
            boardLeftNorm = prefs[Keys.BOARD_LEFT] ?: d.boardLeftNorm,
            boardTopNorm = prefs[Keys.BOARD_TOP] ?: d.boardTopNorm,
            boardWidthNorm = prefs[Keys.BOARD_WIDTH] ?: d.boardWidthNorm,
            boardHeightNorm = prefs[Keys.BOARD_HEIGHT] ?: d.boardHeightNorm,
            lockSquareAspect = prefs[Keys.LOCK_SQUARE] ?: d.lockSquareAspect,
            trayTopNorm = prefs[Keys.TRAY_TOP] ?: d.trayTopNorm,
            trayHeightNorm = prefs[Keys.TRAY_HEIGHT] ?: d.trayHeightNorm,
            trayHorizontalPaddingNorm = prefs[Keys.TRAY_PAD] ?: d.trayHorizontalPaddingNorm,
            dragLiftOffsetNorm = prefs[Keys.DRAG_LIFT_OFFSET] ?: d.dragLiftOffsetNorm,
            dragDurationMs = prefs[Keys.DRAG_DURATION_MS] ?: d.dragDurationMs,
            dragTravelGainX = prefs[Keys.DRAG_TRAVEL_GAIN_X] ?: d.dragTravelGainX,
            dragTravelGainY = prefs[Keys.DRAG_TRAVEL_GAIN_Y] ?: d.dragTravelGainY,
            dragOffsetXNorm = prefs[Keys.DRAG_OFFSET_X] ?: d.dragOffsetXNorm,
            traySlot0OffsetXNorm = prefs[Keys.SLOT0_OFFSET_X] ?: d.traySlot0OffsetXNorm,
            traySlot1OffsetXNorm = prefs[Keys.SLOT1_OFFSET_X] ?: d.traySlot1OffsetXNorm,
            traySlot2OffsetXNorm = prefs[Keys.SLOT2_OFFSET_X] ?: d.traySlot2OffsetXNorm,
            traySlot0OffsetYNorm = prefs[Keys.SLOT0_OFFSET_Y] ?: d.traySlot0OffsetYNorm,
            traySlot1OffsetYNorm = prefs[Keys.SLOT1_OFFSET_Y] ?: d.traySlot1OffsetYNorm,
            traySlot2OffsetYNorm = prefs[Keys.SLOT2_OFFSET_Y] ?: d.traySlot2OffsetYNorm,
            autoTuneEnabled = prefs[Keys.AUTO_TUNE] ?: d.autoTuneEnabled,
            settleDelayMs = prefs[Keys.SETTLE_DELAY_MS] ?: d.settleDelayMs,
            autoPlayEnabled = prefs[Keys.AUTO_PLAY] ?: d.autoPlayEnabled,
            showGhostPreview = prefs[Keys.GHOST_PREVIEW] ?: d.showGhostPreview,
            comboFocusWeight = prefs[Keys.COMBO_WEIGHT] ?: d.comboFocusWeight
        ).clamped()
    }

    suspend fun saveCalibration(calibration: BoardCalibration) {
        val clean = calibration.clamped()
        context.calibrationDataStore.edit { prefs ->
            prefs[Keys.GRID_SIZE] = clean.gridSize
            prefs[Keys.BOARD_LEFT] = clean.boardLeftNorm
            prefs[Keys.BOARD_TOP] = clean.boardTopNorm
            prefs[Keys.BOARD_WIDTH] = clean.boardWidthNorm
            prefs[Keys.BOARD_HEIGHT] = clean.boardHeightNorm
            prefs[Keys.LOCK_SQUARE] = clean.lockSquareAspect
            prefs[Keys.TRAY_TOP] = clean.trayTopNorm
            prefs[Keys.TRAY_HEIGHT] = clean.trayHeightNorm
            prefs[Keys.TRAY_PAD] = clean.trayHorizontalPaddingNorm
            prefs[Keys.DRAG_LIFT_OFFSET] = clean.dragLiftOffsetNorm
            prefs[Keys.DRAG_DURATION_MS] = clean.dragDurationMs
            prefs[Keys.DRAG_TRAVEL_GAIN_X] = clean.dragTravelGainX
            prefs[Keys.DRAG_TRAVEL_GAIN_Y] = clean.dragTravelGainY
            prefs[Keys.DRAG_OFFSET_X] = clean.dragOffsetXNorm
            prefs[Keys.SLOT0_OFFSET_X] = clean.traySlot0OffsetXNorm
            prefs[Keys.SLOT1_OFFSET_X] = clean.traySlot1OffsetXNorm
            prefs[Keys.SLOT2_OFFSET_X] = clean.traySlot2OffsetXNorm
            prefs[Keys.SLOT0_OFFSET_Y] = clean.traySlot0OffsetYNorm
            prefs[Keys.SLOT1_OFFSET_Y] = clean.traySlot1OffsetYNorm
            prefs[Keys.SLOT2_OFFSET_Y] = clean.traySlot2OffsetYNorm
            prefs[Keys.AUTO_TUNE] = clean.autoTuneEnabled
            prefs[Keys.SETTLE_DELAY_MS] = clean.settleDelayMs
            prefs[Keys.AUTO_PLAY] = clean.autoPlayEnabled
            prefs[Keys.GHOST_PREVIEW] = clean.showGhostPreview
            prefs[Keys.COMBO_WEIGHT] = clean.comboFocusWeight
        }
    }

    suspend fun resetToDefault() {
        saveCalibration(BoardCalibration())
    }

    companion object {
        @Volatile
        private var instance: CalibrationRepository? = null

        fun getInstance(context: Context): CalibrationRepository {
            return instance ?: synchronized(this) {
                instance ?: CalibrationRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}

package com.example.data.repository

import android.content.Context
import android.media.MediaActionSound
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.db.GalleryDao
import com.example.data.db.GalleryEntity
import com.example.data.db.PresetDao
import com.example.data.db.PresetEntity
import com.example.data.models.AspectRatioMode
import com.example.data.models.CameraState
import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.GridType
import com.example.data.models.LiveViewScene
import com.example.data.models.PeakingColor
import com.example.data.models.PictureProfile
import com.example.usb.SonyUsbManager
import com.example.usb.ptp.Ptp
import com.example.usb.ptp.PtpDevice
import com.example.usb.ptp.SonyValueCodecs
import androidx.core.content.edit
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class CameraEvent {
    data class ShutterTriggered(val photoUri: String, val fileName: String) : CameraEvent()
    data class FocusLocked(val x: Float, val y: Float) : CameraEvent()
    data class VideoRecordingToggled(val isRecording: Boolean) : CameraEvent()
    data class MessageToast(val message: String) : CameraEvent()
}

class CameraRepository(
    private val context: Context,
    val sonyUsbManager: SonyUsbManager,
    private val presetDao: PresetDao,
    private val galleryDao: GalleryDao
) {
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    private val _cameraState = MutableStateFlow(CameraState())
    val cameraState: StateFlow<CameraState> = _cameraState.asStateFlow()

    private val _events = MutableSharedFlow<CameraEvent>()
    val events: SharedFlow<CameraEvent> = _events.asSharedFlow()

    val allPresets = presetDao.getAllPresets()
    val galleryMedia = galleryDao.getAllGalleryMedia()

    private var videoTimerJob: Job? = null
    private val mediaActionSound = MediaActionSound()

    init {
        mediaActionSound.load(MediaActionSound.SHUTTER_CLICK)
        mediaActionSound.load(MediaActionSound.START_VIDEO_RECORDING)
        mediaActionSound.load(MediaActionSound.STOP_VIDEO_RECORDING)

        scope.launch {
            sonyUsbManager.detectedCameraModel.collect { model ->
                _cameraState.update { it.copy(connectedModel = model) }
            }
        }
        scope.launch {
            sonyUsbManager.isConnected.collect { conn ->
                _cameraState.update { it.copy(isConnected = conn) }
            }
        }
        scope.launch {
            sonyUsbManager.isSimulatedMode.collect { sim ->
                _cameraState.update { it.copy(isSimulatedMode = sim) }
            }
        }

        // Seed initial sample gallery items ONCE on first run if database is empty
        scope.launch {
            val prefs = context.getSharedPreferences("sony_remote_prefs", Context.MODE_PRIVATE)
            val hasSeeded = prefs.getBoolean("has_seeded_gallery_initial_v3", false)
            if (!hasSeeded) {
                val currentItems = galleryDao.getAllGalleryMedia().first()
                if (currentItems.isEmpty()) {
                    val sample1 = GalleryEntity(
                        fileName = "DSC_20260810_194200.JPG",
                        localUri = "liveview_landscape_1786415393307",
                        cameraModel = "Sony Alpha 7R III (ILCE-7RM3)",
                        iso = "100",
                        aperture = "f/1.8",
                        shutterSpeed = "1/1000s",
                        focalLength = "85mm f/1.4 GM",
                        isRaw = true,
                        fileSizeBytes = 42_800_000L,
                        focusX = 0.52f,
                        focusY = 0.38f,
                        focusAreaName = "AF-C 实时眼部对焦",
                        isEyeAfLocked = true
                    )
                    val sample2 = GalleryEntity(
                        fileName = "DSC_20260810_183015.JPG",
                        localUri = "liveview_landscape_1786415393307",
                        cameraModel = "Sony Alpha 7 IV (ILCE-7M4)",
                        iso = "400",
                        aperture = "f/4.0",
                        shutterSpeed = "1/250s",
                        focalLength = "24-70mm f/2.8 GM II",
                        isRaw = false,
                        fileSizeBytes = 14_200_000L,
                        focusX = 0.65f,
                        focusY = 0.52f,
                        focusAreaName = "AF-C 自由点 M 跟踪",
                        isEyeAfLocked = false
                    )
                    galleryDao.insertMedia(sample1)
                    galleryDao.insertMedia(sample2)
                }
                prefs.edit { putBoolean("has_seeded_gallery_initial_v3", true) }
            }
        }
    }

    fun updateIso(newIso: String) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeIso(newIso)
            if (raw >= 0) dev.setSonyProperty(Ptp.PROP_SONY_ISO2, raw, 4)
        }
        _cameraState.update { it.copy(iso = newIso) }
        triggerVibration(15)
    }

    fun updateShutterSpeed(newSpeed: String) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeShutterSpeed(newSpeed)
            if (raw >= 0) dev.setSonyProperty(Ptp.PROP_SONY_SHUTTER_SPEED2, raw, 4)
        }
        _cameraState.update { it.copy(shutterSpeed = newSpeed) }
        triggerVibration(15)
    }

    fun updateAperture(newAperture: String) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeFNumber(newAperture)
            if (raw >= 0) dev.setSonyProperty(Ptp.PROP_SONY_QX_APERTURE, raw.toLong(), 4)
        }
        _cameraState.update { it.copy(aperture = newAperture) }
        triggerVibration(15)
    }

    fun updateExposureComp(newEv: String) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeExposureComp(newEv)
            if (raw >= 0) dev.setSonyProperty(Ptp.PROP_SONY_EXPOSURE_COMPENSATION, raw.toLong(), 2)
        }
        _cameraState.update { it.copy(exposureCompensation = newEv) }
        triggerVibration(15)
    }

    fun updateWhiteBalance(newWb: String) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeWhiteBalance(newWb)
            dev.setSonyProperty(Ptp.PROP_SONY_QX_WHITE_BALANCE, raw.toLong(), 2)
        }
        _cameraState.update { it.copy(whiteBalance = newWb) }
        triggerVibration(15)
    }

    fun updateFocusMode(mode: FocusMode) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeFocusMode(mode)
            dev.setSonyProperty(Ptp.PROP_SONY_FOCUS_MODE_SETTING, raw.toLong(), 2)
        }
        _cameraState.update { it.copy(focusMode = mode) }
        triggerVibration(20)
    }

    fun updateFocusArea(area: FocusArea) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            // FocusArea (0xD22C) is an enumeration; value ordering is body-specific, so we
            // send a best-effort index and let hardware report what it accepts.
            val raw = SonyValueCodecs.focusAreaOrder(area)
            dev.setSonyProperty(Ptp.PROP_SONY_FOCUS_AREA, raw.toLong(), 4)
        }
        _cameraState.update { it.copy(focusArea = area) }
        triggerVibration(20)
    }

    fun updateDriveMode(mode: DriveMode) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            val raw = SonyValueCodecs.encodeDriveMode(mode)
            dev.setSonyProperty(Ptp.PROP_SONY_QX_DRIVE_MODE, raw, 4)
        }
        _cameraState.update { it.copy(driveMode = mode) }
        triggerVibration(20)
    }

    fun updatePictureProfile(profile: PictureProfile) {
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            // PictureProfile (0xD23F) is a vendor property with body-specific codes; no-op here.
        }
        _cameraState.update { it.copy(pictureProfile = profile) }
        triggerVibration(20)
    }

    fun setTouchFocusPoint(x: Float, y: Float) {
        _cameraState.update {
            it.copy(
                focusPointX = x.coerceIn(0.1f, 0.9f),
                focusPointY = y.coerceIn(0.1f, 0.9f),
                isFocusLocked = true
            )
        }
        triggerVibration(30)
        scope.launch {
            _events.emit(CameraEvent.FocusLocked(x, y))
            delay(2500.milliseconds)
            _cameraState.update { it.copy(isFocusLocked = false) }
        }
    }

    fun setManualFocusNudge(deltaMeters: Float) {
        _cameraState.update {
            val newDist = (it.manualFocusDistance + deltaMeters).coerceIn(0.1f, 100f)
            it.copy(manualFocusDistance = newDist, focusMode = FocusMode.MF)
        }
        triggerVibration(10)
    }

    fun toggleGrid(grid: GridType) {
        _cameraState.update { it.copy(showGrid = grid) }
    }

    fun setAspectRatio(ratio: AspectRatioMode) {
        _cameraState.update { it.copy(aspectRatio = ratio) }
    }

    fun togglePeaking(enabled: Boolean) {
        _cameraState.update { it.copy(showPeaking = enabled) }
    }

    fun setPeakingColor(color: PeakingColor) {
        _cameraState.update { it.copy(peakingColor = color) }
    }

    fun toggleZebra(enabled: Boolean) {
        _cameraState.update { it.copy(showZebra = enabled) }
    }

    fun toggleHistogram(enabled: Boolean) {
        _cameraState.update { it.copy(showHistogram = enabled) }
    }

    fun setLiveViewScene(scene: LiveViewScene) {
        _cameraState.update { it.copy(liveViewScene = scene) }
    }

    fun triggerShutterRelease() {
        triggerVibration(60)
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            // Real device: send the Sony shutter-press/release sequence to the camera.
            scope.launch {
                val fired = dev.captureShutter(waitForFocus = false)
                val timeStampStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "DSC_${timeStampStr}.JPG"
                _events.emit(CameraEvent.ShutterTriggered("", fileName))
            }
            return
        }
        try {
            mediaActionSound.play(MediaActionSound.SHUTTER_CLICK)
        } catch (_: Exception) {
            // Audio click fallback
        }

        scope.launch {
            val currentState = _cameraState.value
            val timeStampStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "DSC_${timeStampStr}.JPG"
            val mockUri = "android.resource://${context.packageName}/drawable/${currentState.liveViewScene.imageResName}"

            // Save to Room Gallery database
            val mediaEntity = GalleryEntity(
                fileName = fileName,
                localUri = mockUri,
                cameraModel = currentState.connectedModel.modelName,
                iso = currentState.iso,
                aperture = currentState.aperture,
                shutterSpeed = currentState.shutterSpeed,
                focalLength = "50mm f/1.2 GM",
                isRaw = false,
                fileSizeBytes = 12_450_000L,
                focusX = currentState.focusPointX,
                focusY = currentState.focusPointY,
                focusAreaName = currentState.focusArea.displayName,
                isEyeAfLocked = currentState.isFocusLocked
            )
            galleryDao.insertMedia(mediaEntity)

            _cameraState.update {
                it.copy(
                    sdCardRemainingShots = (it.sdCardRemainingShots - 1).coerceAtLeast(0)
                )
            }
            _events.emit(CameraEvent.ShutterTriggered(mockUri, fileName))
        }
    }

    fun toggleVideoRecording() {
        val currentlyRecording = _cameraState.value.isRecordingVideo
        val nextState = !currentlyRecording

        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            // Real device: send the MovieRec button control to the camera.
            dev.toggleMovieRecording()
            _cameraState.update { it.copy(isRecordingVideo = nextState, videoRecordingSeconds = 0) }
            scope.launch {
                _events.emit(CameraEvent.VideoRecordingToggled(nextState))
            }
            return
        }

        try {
            if (nextState) {
                mediaActionSound.play(MediaActionSound.START_VIDEO_RECORDING)
            } else {
                mediaActionSound.play(MediaActionSound.STOP_VIDEO_RECORDING)
            }
        } catch (_: Exception) {}

        triggerVibration(80)

        _cameraState.update { it.copy(isRecordingVideo = nextState, videoRecordingSeconds = 0) }

        if (nextState) {
            videoTimerJob?.cancel()
            videoTimerJob = scope.launch {
                while (true) {
                    delay(1000.milliseconds)
                    _cameraState.update { it.copy(videoRecordingSeconds = it.videoRecordingSeconds + 1) }
                }
            }
        } else {
            videoTimerJob?.cancel()
            videoTimerJob = null
        }

        scope.launch {
            _events.emit(CameraEvent.VideoRecordingToggled(nextState))
        }
    }

    fun saveCurrentAsPreset(presetName: String, category: String) {
        scope.launch {
            val state = _cameraState.value
            val preset = PresetEntity(
                name = presetName,
                category = category,
                iso = state.iso,
                shutterSpeed = state.shutterSpeed,
                aperture = state.aperture,
                exposureCompensation = state.exposureCompensation,
                whiteBalance = state.whiteBalance,
                focusMode = state.focusMode.name,
                focusArea = state.focusArea.name,
                driveMode = state.driveMode.name,
                pictureProfile = state.pictureProfile.name
            )
            presetDao.insertPreset(preset)
            _events.emit(CameraEvent.MessageToast("已保存预设: $presetName"))
        }
    }

    fun applyPreset(preset: PresetEntity) {
        _cameraState.update {
            it.copy(
                iso = preset.iso,
                shutterSpeed = preset.shutterSpeed,
                aperture = preset.aperture,
                exposureCompensation = preset.exposureCompensation,
                whiteBalance = preset.whiteBalance,
                focusMode = try { FocusMode.valueOf(preset.focusMode) } catch (_: Exception) { FocusMode.AF_C },
                focusArea = try { FocusArea.valueOf(preset.focusArea) } catch (_: Exception) { FocusArea.TRACKING_SPOT_M },
                driveMode = try { DriveMode.valueOf(preset.driveMode) } catch (_: Exception) { DriveMode.SINGLE },
                pictureProfile = try { PictureProfile.valueOf(preset.pictureProfile) } catch (_: Exception) { PictureProfile.CREATIVE_LOOK_ST }
            )
        }
        triggerVibration(40)
        scope.launch {
            _events.emit(CameraEvent.MessageToast("已应用预设: ${preset.name}"))
        }
    }

    fun deletePreset(id: Long) {
        scope.launch {
            presetDao.deletePresetById(id)
            _events.emit(CameraEvent.MessageToast("已删除预设"))
        }
    }

    fun deleteGalleryMedia(id: Long) {
        scope.launch {
            galleryDao.deleteMediaById(id)
            _events.emit(CameraEvent.MessageToast("已删除相册图片"))
        }
    }

    fun deleteBatchGalleryMedia(ids: List<Long>) {
        if (ids.isEmpty()) return
        scope.launch {
            galleryDao.deleteMediaByIds(ids)
            _events.emit(CameraEvent.MessageToast("已成功删除 ${ids.size} 张照片"))
        }
    }

    private fun triggerVibration(milliseconds: Long) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(milliseconds)
            }
        } catch (_: Exception) {
            // Ignore vibration error on unsupported platforms
        }
    }
}

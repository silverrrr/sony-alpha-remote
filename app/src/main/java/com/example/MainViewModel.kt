package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.db.GalleryEntity
import com.example.data.db.PresetEntity
import com.example.data.models.AspectRatioMode
import com.example.data.models.CameraState
import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.GridType
import com.example.data.models.LiveViewScene
import com.example.data.models.MovieFormat
import com.example.data.models.MovieQuality
import com.example.data.models.PeakingColor
import com.example.data.models.PictureProfile
import com.example.data.models.SonyCameraModel
import com.example.data.repository.CameraEvent
import com.example.data.repository.CameraRepository
import com.example.usb.SonyUsbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val sonyUsbManager = SonyUsbManager(application)
    val cameraRepository = CameraRepository(
        context = application,
        sonyUsbManager = sonyUsbManager,
        presetDao = db.presetDao(),
        galleryDao = db.galleryDao()
    )

    val cameraState: StateFlow<CameraState> = cameraRepository.cameraState
    val cameraEvents = cameraRepository.events

    val liveViewFrame: StateFlow<android.graphics.Bitmap?> = cameraRepository.liveViewFrame
    val liveViewStatus: StateFlow<String> = cameraRepository.liveViewStatus
    val deviceStatus: StateFlow<String> = cameraRepository.deviceStatus

    val presets: StateFlow<List<PresetEntity>> = cameraRepository.allPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val galleryMedia: StateFlow<List<GalleryEntity>> = cameraRepository.galleryMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        sonyUsbManager.registerReceivers()
    }

    override fun onCleared() {
        super.onCleared()
        sonyUsbManager.shutdown()
    }

    fun scanUsbDevices() {
        sonyUsbManager.scanForSonyDevices()
    }

    /** Gracefully tear down the PTP session / USB connection (falls back to simulator). */
    fun disconnectPtp() {
        sonyUsbManager.disconnectUsb()
    }

    /** Re-open the last connected PTP device. forceReconnect() is blocking, so run it off the main thread. */
    fun reconnectPtp() {
        viewModelScope.launch(Dispatchers.IO) {
            sonyUsbManager.forceReconnect()
        }
    }

    fun selectSimulatedModel(model: SonyCameraModel) {
        sonyUsbManager.selectModelSimulated(model)
    }

    fun updateIso(iso: String) = cameraRepository.updateIso(iso)
    fun updateShutterSpeed(speed: String) = cameraRepository.updateShutterSpeed(speed)
    fun updateAperture(aperture: String) = cameraRepository.updateAperture(aperture)
    fun updateExposureComp(ev: String) = cameraRepository.updateExposureComp(ev)
    fun updateWhiteBalance(wb: String) = cameraRepository.updateWhiteBalance(wb)
    fun updateFocusMode(mode: FocusMode) = cameraRepository.updateFocusMode(mode)
    fun updateFocusArea(area: FocusArea) = cameraRepository.updateFocusArea(area)
    fun updateDriveMode(mode: DriveMode) = cameraRepository.updateDriveMode(mode)
    fun updatePictureProfile(profile: PictureProfile) = cameraRepository.updatePictureProfile(profile)
    fun updateMovieFormat(format: MovieFormat) = cameraRepository.updateMovieFormat(format)
    fun updateMovieQuality(quality: MovieQuality) = cameraRepository.updateMovieQuality(quality)

    fun setTouchFocusPoint(x: Float, y: Float) = cameraRepository.setTouchFocusPoint(x, y)
    fun setManualFocusNudge(delta: Float) = cameraRepository.setManualFocusNudge(delta)

    fun toggleGrid(grid: GridType) = cameraRepository.toggleGrid(grid)
    fun setAspectRatio(ratio: AspectRatioMode) = cameraRepository.setAspectRatio(ratio)
    fun togglePeaking(enabled: Boolean) = cameraRepository.togglePeaking(enabled)
    fun setPeakingColor(color: PeakingColor) = cameraRepository.setPeakingColor(color)
    fun toggleZebra(enabled: Boolean) = cameraRepository.toggleZebra(enabled)
    fun toggleHistogram(enabled: Boolean) = cameraRepository.toggleHistogram(enabled)
    fun setLiveViewScene(scene: LiveViewScene) = cameraRepository.setLiveViewScene(scene)

    fun triggerShutterRelease() = cameraRepository.triggerShutterRelease()
    fun toggleVideoRecording() = cameraRepository.toggleVideoRecording()

    fun saveCurrentAsPreset(name: String, category: String) = cameraRepository.saveCurrentAsPreset(name, category)
    fun applyPreset(preset: PresetEntity) = cameraRepository.applyPreset(preset)
    fun deletePreset(id: Long) = cameraRepository.deletePreset(id)
    fun deleteGalleryMedia(id: Long) = cameraRepository.deleteGalleryMedia(id)
    fun deleteBatchGalleryMedia(ids: List<Long>) = cameraRepository.deleteBatchGalleryMedia(ids)
    fun downloadToPhone(media: GalleryEntity) = cameraRepository.downloadToPhone(media)
}

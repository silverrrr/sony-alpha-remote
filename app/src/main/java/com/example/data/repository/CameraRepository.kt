package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaActionSound
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.util.Log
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
import com.example.usb.ptp.PtpException
import com.example.usb.ptp.PtpStallException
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

    // Real-device outputs: decoded live-view frame + human readable status.
    private val _liveViewFrame = MutableStateFlow<Bitmap?>(null)
    val liveViewFrame: StateFlow<Bitmap?> = _liveViewFrame.asStateFlow()

    private val _liveViewStatus = MutableStateFlow("未连接")
    val liveViewStatus: StateFlow<String> = _liveViewStatus.asStateFlow()

    private val _deviceStatus = MutableStateFlow("未连接")
    val deviceStatus: StateFlow<String> = _deviceStatus.asStateFlow()

    val allPresets = presetDao.getAllPresets()
    val galleryMedia = galleryDao.getAllGalleryMedia()

    private var videoTimerJob: Job? = null
    private val mediaActionSound = MediaActionSound()

    /** Object handle captured by the last ObjectAdded (0xC201) event. */
    @Volatile private var lastObjectAddedHandle: Int = 0
    private var eventHookRegistered = false

    /** Timestamp of the latest DevicePropChanged (0xC203) event; used to force an
     *  immediate appearance/PP refresh instead of waiting for the next 2s poll. */
    @Volatile private var lastPropRefreshRequest = 0L

    /** True while a RAM-image download is in progress (prevents double downloads). */
    @Volatile private var isDownloading = false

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

        // Real-device loop: property/status refresh. All PTP access is serialized via
        // sonyUsbManager.withPtpLock so it never collides with user commands.
        scope.launch {
            var lastPropPoll = 0L
            var lastStoragePoll = 0L
            var lastDiagLog = 0L
            var lvFailStreak = 0
            var lvPausedUntil = 0L
            var propFailStreak = 0
            var stallPauseUntil = 0L
            var lastObjectPoll = 0L
            while (true) {
                val dev = sonyUsbManager.ptpDevice.value
                val realMode = dev != null && !sonyUsbManager.isSimulatedMode.value
                val stalled = System.currentTimeMillis() < stallPauseUntil
                if (realMode && !stalled) {
                    if (!eventHookRegistered) {
                        eventHookRegistered = true
                        dev.setEventHook { c ->
                            if (c.isEvent) {
                                when (c.code) {
                                    Ptp.EVENT_SONY_OBJECT_ADDED -> {
                                        if (c.payload.size >= 4) {
                                            lastObjectAddedHandle = c.payloadAsInt()
                                            Log.i(TAG, "ObjectAdded event -> handle=$lastObjectAddedHandle")
                                        }
                                    }
                                    Ptp.EVENT_SONY_DEVICE_PROP_CHANGED -> {
                                        // A device property changed (appearance / PP / exposure).
                                        // Force an immediate prop refresh so the UI updates live.
                                        lastPropRefreshRequest = System.currentTimeMillis()
                                        Log.d(TAG, "DevicePropChanged event -> prop refresh scheduled")
                                    }
                                }
                            }
                        }
                    }

                    // A DevicePropChanged event forces an immediate (not 2s-later) refresh.
                    val nowEvt = System.currentTimeMillis()
                    if (lastPropRefreshRequest > 0 && nowEvt - lastPropRefreshRequest > 120 &&
                        nowEvt - lastPropPoll > 120
                    ) {
                        lastPropPoll = 0L // force the poll below to run this iteration
                        lastPropRefreshRequest = 0L
                    }

                    // ---- Watch ObjectInMemory (0xD215): auto-download photos taken with
                    //      the camera's own shutter button. ----
                    val now = System.currentTimeMillis()
                    if (now - lastObjectPoll > 5000 && !isDownloading) {
                        lastObjectPoll = now
                        try {
                            val blob = sonyUsbManager.withPtpLock { dev.getAllExtDevicePropInfo() }
                            val objInMem = blob?.let {
                                SonyPropParser.currentValueLong(it, Ptp.PROP_SONY_OBJECT_IN_MEMORY)
                            }
                            if (objInMem != null && objInMem >= 0x8000) {
                                Log.i(TAG, "auto-detect: image in memory ($objInMem), downloading")
                                scope.launch { downloadImagesInMemory(dev) }
                            }
                        } catch (_: Exception) {
                        }
                    }                    // ---- Live view ----
                    // libgphoto2 reverse-engineering + captured Sony PC traffic: the
                    // liveview frame is a virtual object 0xFFFFC002 polled with
                    // GetObjectInfo (gate) then GetObject (fetch). Pacing is essential —
                    // Sony bodies wedge (STALL the OUT endpoint) if the host polls the
                    // frame faster than the body produces it or never drains the events
                    // the camera keeps pushing to the IN pipe.
                    if (LIVE_VIEW_ENABLED && System.currentTimeMillis() > lvPausedUntil) {
                        try {
                            val bmp = sonyUsbManager.withPtpLock { dev.grabLiveViewFrame() }
                            if (bmp != null) {
                                lvFailStreak = 0
                                _liveViewStatus.value = "实时取景中"
                                _liveViewFrame.value = bmp
                            } else {
                                // null = no new frame this tick (camera answered
                                // AccessDenied / frame not ready) — this is NORMAL and
                                // must NOT count toward a reconnect. The main loop just
                                // retries next tick. Only real exceptions/STALLs trigger
                                // the auto-reconnect below.
                            }
                        } catch (e: PtpStallException) {
                            // Endpoint STALLed: recover immediately.
                            Log.w(TAG, "live view STALL; auto-reconnecting USB")
                            try { sonyUsbManager.forceReconnect() } catch (_: Exception) {}
                            lvPausedUntil = System.currentTimeMillis() + 1200
                        } catch (e: Exception) {
                            lvFailStreak++
                            if (lvFailStreak >= 3) {
                                lvFailStreak = 0
                                Log.w(TAG, "live view exception; auto-reconnecting USB")
                                try { sonyUsbManager.forceReconnect() } catch (_: Exception) {}
                                lvPausedUntil = System.currentTimeMillis() + 1200
                            }
                        }
                    } else if (!LIVE_VIEW_ENABLED) {
                        _liveViewStatus.value = "实时取景未启用"
                    }

                    // ---- Property / status refresh every 4s ----
                    val now2 = System.currentTimeMillis()
                    if (now2 - lastPropPoll > 4000) {
                        lastPropPoll = now2
                        try {
                            val blob = sonyUsbManager.withPtpLock { dev.getAllExtDevicePropInfo() }
                            propFailStreak = 0
                            if (blob != null) {
                                if (now2 - lastDiagLog > 8000) {
                                    lastDiagLog = now2
                                    Log.d(TAG, "AllExtDevicePropInfo ${blob.size}B: " +
                                        blob.take(64).joinToString(" ") { "%02x".format(it) })
                                    // Dump the whole blob in chunks so the format can be decoded.
                                    var off = 0
                                    while (off < blob.size) {
                                        val end = minOf(off + 64, blob.size)
                                        val chunk = blob.copyOfRange(off, end)
                                        Log.d(TAG, "   [$off..$end]: " +
                                            chunk.joinToString(" ") { "%02x".format(it) })
                                        off = end
                                    }
                                }
                                SonyPropParser.apply(blob)?.let { p ->
                                    _cameraState.update { s ->
                                        s.copy(
                                            iso = p.iso ?: s.iso,
                                            shutterSpeed = p.shutterSpeed ?: s.shutterSpeed,
                                            aperture = p.aperture ?: s.aperture,
                                            exposureCompensation = p.exposureCompensation ?: s.exposureCompensation,
                                            whiteBalance = p.whiteBalance ?: s.whiteBalance,
                                            batteryPercent = p.batteryPercent ?: s.batteryPercent,
                                            focusMode = p.focusMode ?: s.focusMode,
                                            focusArea = p.focusArea ?: s.focusArea,
                                            driveMode = p.driveMode ?: s.driveMode,
                                            exposureMode = p.exposureMode ?: s.exposureMode
                                        )
                                    }
                                }
                            }
                        } catch (e: PtpStallException) {
                            // A STALL means the camera's endpoints are wedged — recover
                            // immediately instead of waiting for the streak counter.
                            Log.w(TAG, "prop poll STALL (${e.message}); auto-reconnecting")
                            propFailStreak = 0
                            val ok = try { sonyUsbManager.forceReconnect() } catch (_: Exception) { false }
                            if (!ok) {
                                stallPauseUntil = System.currentTimeMillis() + 5000
                            }
                        } catch (e: Exception) {
                            // A wedged camera must not be hammered: try an automatic
                            // USB reconnect (resets the camera's endpoints), else pause.
                            propFailStreak++
                            Log.w(TAG, "prop poll failed (${e.message}); streak=$propFailStreak")
                            if (propFailStreak >= 3) {
                                propFailStreak = 0
                                Log.w(TAG, "camera STALL detected; attempting auto-reconnect")
                                val ok = try {
                                    sonyUsbManager.forceReconnect()
                                } catch (_: Exception) {
                                    false
                                }
                                if (!ok) {
                                    stallPauseUntil = System.currentTimeMillis() + 5000
                                }
                            }
                        }
                    }

                    // ---- Storage info for photo count (every 8s) ----
                    if (now - lastStoragePoll > 8000) {
                        lastStoragePoll = now
                        try {
                            val ids = sonyUsbManager.withPtpLock { dev.getStorageIds() }
                            if (ids != null && ids.isNotEmpty()) {
                                Log.d(TAG, "storageIds=${ids.joinToString(",")}")
                                _deviceStatus.value = "已连接 ${_cameraState.value.connectedModel.modelName}"
                            }
                        } catch (e: Exception) {
                            // transient
                        }
                    }
                }
                delay(80)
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

    /** Run a device-write on the IO scope, logging (not crashing) on any error. */
    private fun safeDeviceOp(block: suspend (com.example.usb.ptp.PtpDevice) -> Unit) {
        scope.launch {
            try {
                val dev = sonyUsbManager.ptpDevice.value
                if (dev != null && !sonyUsbManager.isSimulatedMode.value) block(dev)
            } catch (e: Exception) {
                Log.w(TAG, "device op failed: ${e.message}")
            }
        }
    }

    fun updateIso(newIso: String) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeIso(newIso)
            if (raw >= 0) sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_ISO2, raw, 4) }
        }
        _cameraState.update { it.copy(iso = newIso) }
        triggerVibration(15)
    }

    fun updateShutterSpeed(newSpeed: String) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeShutterSpeed(newSpeed)
            if (raw >= 0) sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_SHUTTER_SPEED2, raw, 4) }
        }
        _cameraState.update { it.copy(shutterSpeed = newSpeed) }
        triggerVibration(15)
    }

    fun updateAperture(newAperture: String) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeFNumber(newAperture)
            if (raw >= 0) sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_QX_APERTURE, raw.toLong(), 4) }
        }
        _cameraState.update { it.copy(aperture = newAperture) }
        triggerVibration(15)
    }

    fun updateExposureComp(newEv: String) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeExposureComp(newEv)
            if (raw >= 0) sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_EXPOSURE_COMPENSATION, raw.toLong(), 2) }
        }
        _cameraState.update { it.copy(exposureCompensation = newEv) }
        triggerVibration(15)
    }

    fun updateWhiteBalance(newWb: String) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeWhiteBalance(newWb)
            sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_QX_WHITE_BALANCE, raw.toLong(), 2) }
        }
        _cameraState.update { it.copy(whiteBalance = newWb) }
        triggerVibration(15)
    }

    fun updateFocusMode(mode: FocusMode) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeFocusMode(mode)
            sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_FOCUS_MODE_SETTING, raw.toLong(), 2) }
        }
        _cameraState.update { it.copy(focusMode = mode) }
        triggerVibration(20)
    }

    fun updateFocusArea(area: FocusArea) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.focusAreaOrder(area)
            sonyUsbManager.withPtpLock { dev.setSonyProperty(Ptp.PROP_SONY_FOCUS_AREA, raw.toLong(), 4) }
        }
        _cameraState.update { it.copy(focusArea = area) }
        triggerVibration(20)
    }

    fun updateDriveMode(mode: DriveMode) {
        safeDeviceOp { dev ->
            val raw = SonyValueCodecs.encodeStillCaptureMode(mode)
            // Try the Sony SDIO set channel (0x9205); the standard 0x101B path STALLs on
            // this body. If the camera rejects it (physical drive dial), this only logs.
            val ok = sonyUsbManager.withPtpLock {
                dev.setSonyProperty(Ptp.PROP_STILL_CAPTURE_MODE, raw.toLong(), 2)
            }
            Log.i(TAG, "set drive mode ${mode.name} -> 0x${raw.toString(16)} ok=$ok")
        }
        _cameraState.update { it.copy(driveMode = mode) }
        triggerVibration(20)
    }

    fun updatePictureProfile(profile: PictureProfile) {
        // PictureProfile (0xD23F) is a vendor property with body-specific codes; no-op here.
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
        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null) {
            // Real device: send the touch-focus position to the camera via ControlDevice
            // (AFAreaPosition 0xD2DC, UINT32 = X<<16 | Y) inside the PTP lock.
            scope.launch {
                try {
                    val ok = sonyUsbManager.withPtpLock { dev.setTouchFocus(x, y) }
                    if (ok) {
                        Log.d(TAG, "setTouchFocus($x, $y) -> camera OK")
                    } else {
                        Log.w(TAG, "setTouchFocus($x, $y) -> camera rejected")
                        _events.emit(CameraEvent.MessageToast("触摸对焦被相机拒绝，请确认对焦区域为自由点"))
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "setTouchFocus failed: ${e.message}")
                }
            }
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
        if (dev != null && !sonyUsbManager.isSimulatedMode.value) {
            // Real device: fire the shutter (gphoto2 sequence) and download photo(s).
            scope.launch {
                try {
                    realDeviceCapture(dev)
                } catch (e: Exception) {
                    Log.e(TAG, "shutter capture failed: $e", e)
                }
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

    /**
     * Scan raw drained IN bytes for a PTP ObjectAdded (0xC201) event container and
     * return its object-handle parameter, or null.
     */
    private fun parseObjectAddedHandle(drained: ByteArray): Int? {
        if (drained.size < 12) return null
        var off = 0
        while (off + 12 <= drained.size) {
            val len = le32(drained, off)
            if (len < 12 || off + len > drained.size) break
            val type = le16(drained, off + 4)
            val code = le16(drained, off + 6)
            if (type == Ptp.CONTAINER_EVENT && code == Ptp.EVENT_SONY_OBJECT_ADDED && len >= 16) {
                val handle = le32(drained, off + 12)
                Log.i(TAG, "ObjectAdded event -> handle=$handle")
                return handle
            }
            off += len
        }
        return null
    }

    private fun le16(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

    /**
     * Perform the Sony shutter capture sequence (per libgphoto2): half-press to focus,
     * full-press, HOLD while waiting for the image (ObjectInMemory 0xD215 >= 0x8000),
     * release, then download EVERY image still in RAM. For RAW+JPEG the camera keeps
     * two objects (0x8002) behind the same RAM handle 0xFFFFC001, so we loop until
     * ObjectInMemory drops to 0x8000.
     */
    private suspend fun realDeviceCapture(dev: com.example.usb.ptp.PtpDevice) {
        // Half press -> trigger AF
        sonyUsbManager.withPtpLock { dev.setSonyControl(Ptp.PROP_SONY_SHUTTER_HALF_RELEASE, 2, 2) }
        Log.i(TAG, "capture: half-press sent, waiting for focus")

        // Wait briefly for focus (0xD213 FocusFound == 2 or 3)
        val focusDeadline = System.currentTimeMillis() + 1500
        while (System.currentTimeMillis() < focusDeadline) {
            val blob = try { sonyUsbManager.withPtpLock { dev.getAllExtDevicePropInfo() } } catch (_: Exception) { null }
            val focus = blob?.let { SonyPropParser.currentValueLong(it, Ptp.PROP_SONY_FOCUS_FOUND) }
            if (focus == 2L || focus == 3L) {
                Log.i(TAG, "capture: focus locked ($focus)")
                break
            }
            delay(150)
        }

        // Full press -> capture
        sonyUsbManager.withPtpLock { dev.setSonyControl(Ptp.PROP_SONY_SHUTTER_RELEASE, 2, 2) }
        Log.i(TAG, "capture: full-press sent, holding for image")

        // Hold and poll for the image (up to ~20s)
        val captureDeadline = System.currentTimeMillis() + 20000
        var inMemory = 0L
        while (System.currentTimeMillis() < captureDeadline) {
            val blob = try { sonyUsbManager.withPtpLock { dev.getAllExtDevicePropInfo() } } catch (_: Exception) { null }
            val objInMem = blob?.let { SonyPropParser.currentValueLong(it, Ptp.PROP_SONY_OBJECT_IN_MEMORY) }
            if (objInMem != null && objInMem >= 0x8000) {
                inMemory = objInMem
                Log.i(TAG, "capture: ObjectInMemory=$objInMem -> downloading RAM object 0xFFFFC001")
                break
            }
            delay(500)
        }

        // Release the shutter
        try { sonyUsbManager.withPtpLock { dev.setSonyControl(Ptp.PROP_SONY_SHUTTER_RELEASE, 1, 2) } } catch (_: Exception) {}
        try { sonyUsbManager.withPtpLock { dev.setSonyControl(Ptp.PROP_SONY_SHUTTER_HALF_RELEASE, 1, 2) } } catch (_: Exception) {}

        if (inMemory < 0x8000) {
            Log.w(TAG, "capture: no image in memory after timeout")
            _events.emit(CameraEvent.MessageToast("拍摄超时，未生成照片"))
            return
        }

        // Download every image the camera keeps behind the RAM handle (JPEG, then RAW).
        downloadImagesInMemory(dev)
    }

    /** Read the camera's ObjectInMemory property (0xD215). */
    private suspend fun readObjectInMemory(dev: com.example.usb.ptp.PtpDevice): Long {
        val blob = try { sonyUsbManager.withPtpLock { dev.getAllExtDevicePropInfo() } } catch (_: Exception) { null }
        return blob?.let { SonyPropParser.currentValueLong(it, Ptp.PROP_SONY_OBJECT_IN_MEMORY) } ?: 0x8000
    }

    /**
     * Download all images the camera holds behind the RAM handle 0xFFFFC001 until
     * ObjectInMemory drops to 0x8000. Handles RAW+JPEG pairs. Returns true if any
     * image was downloaded.
     */
    private suspend fun downloadImagesInMemory(dev: com.example.usb.ptp.PtpDevice): Boolean {
        isDownloading = true
        try {
            var inMem = readObjectInMemory(dev)
            var count = 0
            while (inMem > 0x8000 && count < 4) {
                try {
                    downloadObjectToGallery(dev, 0xFFFFC001.toInt())
                    count++
                } catch (e: Exception) {
                    Log.e(TAG, "download #$count failed: $e", e)
                    break
                }
                delay(500)
                inMem = readObjectInMemory(dev)
            }
            if (count == 0) _events.emit(CameraEvent.MessageToast("检测到图像，但下载失败"))
            return count > 0
        } finally {
            isDownloading = false
        }
    }

    /** Download a captured object to app storage and add it to the gallery. */
    private suspend fun downloadObjectToGallery(dev: com.example.usb.ptp.PtpDevice, handle: Int) {
        val info = try { sonyUsbManager.withPtpLock { dev.getObjectInfo(handle) } } catch (_: Exception) { null }
        val bytes = sonyUsbManager.withPtpLock { dev.getObject(handle) }
        if (bytes == null || bytes.isEmpty()) {
            Log.w(TAG, "getObject(handle=$handle) returned no data")
            throw PtpException("getObject empty")
        }
        // Detect RAW vs JPEG by magic bytes (ARW is a TIFF container "II*\0"; JPEG is FF D8).
        val isRaw = when {
            bytes.size >= 4 && bytes[0] == 0x49.toByte() && bytes[1] == 0x49.toByte() &&
                bytes[2] == 0x2A.toByte() && bytes[3] == 0x00.toByte() -> true
            bytes.size >= 4 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x4D.toByte() &&
                bytes[2] == 0x00.toByte() && bytes[3] == 0x2A.toByte() -> true
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> false
            else -> info?.objectFormat == 0x3001 || info?.objectFormat == 0xB101
        }
        val ext = if (isRaw) "ARW" else "JPG"
        val baseName = info?.fileName
            ?.takeIf { it.isNotBlank() && it.length <= 40 }
            ?: "DSC_${System.currentTimeMillis()}.$ext"
        val fileName = if (baseName.endsWith(".$ext", ignoreCase = true)) baseName else "$baseName.$ext"
        Log.i(TAG, "Downloaded object handle=$handle size=${bytes.size}B format=0x${(info?.objectFormat ?: 0).toString(16)} isRaw=$isRaw name=$fileName")

        val file = java.io.File(context.filesDir, "captured")
        if (!file.exists()) file.mkdirs()
        val out = java.io.File(file, fileName)
        out.writeBytes(bytes)

        val state = _cameraState.value
        val entity = GalleryEntity(
            fileName = fileName,
            localUri = out.absolutePath,
            cameraModel = state.connectedModel.modelName,
            iso = state.iso,
            aperture = state.aperture,
            shutterSpeed = state.shutterSpeed,
            focalLength = "",
            isRaw = isRaw,
            fileSizeBytes = bytes.size.toLong(),
            focusX = state.focusPointX,
            focusY = state.focusPointY,
            focusAreaName = state.focusArea.displayName,
            isEyeAfLocked = state.isFocusLocked
        )
        galleryDao.insertMedia(entity)
        _cameraState.update { it.copy(sdCardRemainingShots = (it.sdCardRemainingShots - 1).coerceAtLeast(0)) }
        _events.emit(CameraEvent.ShutterTriggered(out.absolutePath, fileName))
    }

    fun toggleVideoRecording() {
        val currentlyRecording = _cameraState.value.isRecordingVideo
        val nextState = !currentlyRecording

        val dev = sonyUsbManager.ptpDevice.value
        if (dev != null && !sonyUsbManager.isSimulatedMode.value) {
            // Real device: send the MovieRec button control to the camera.
            safeDeviceOp { d ->
                try {
                    sonyUsbManager.withPtpLock { d.toggleMovieRecording() }
                } catch (e: Exception) {
                    Log.w(TAG, "movie rec control failed: ${e.message}")
                }
            }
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

    /** Copy a captured file to the phone's system gallery (MediaStore). */
    fun downloadToPhone(media: GalleryEntity) {
        scope.launch {
            try {
                val src = java.io.File(media.localUri)
                if (!src.exists() || src.length() == 0L) {
                    _events.emit(CameraEvent.MessageToast("源文件不存在或为空"))
                    return@launch
                }
                val isRaw = media.isRaw || media.fileName.endsWith(".ARW", ignoreCase = true)
                val mime = if (isRaw) "image/x-sony-arw" else "image/jpeg"
                val displayName = media.fileName
                val resolver = context.contentResolver
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/SonyAlphaRemote")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    } else {
                        @Suppress("DEPRECATION")
                        put(
                            MediaStore.Images.Media.DATA,
                            java.io.File(
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                                "SonyAlphaRemote"
                            ).apply { mkdirs() }.let { java.io.File(it, displayName).absolutePath }
                        )
                    }
                }
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val uri = resolver.insert(collection, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { it.copyTo(out) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                    Log.i(TAG, "saved to phone gallery: $displayName ($mime)")
                    _events.emit(CameraEvent.MessageToast("已保存到手机相册: $displayName"))
                } else {
                    _events.emit(CameraEvent.MessageToast("保存到手机相册失败"))
                }
            } catch (e: Exception) {
                Log.e(TAG, "downloadToPhone failed: $e", e)
                _events.emit(CameraEvent.MessageToast("保存失败: ${e.message}"))
            }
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

    companion object {
        private const val TAG = "CameraRepository"

        /**
         * Live view per captured Sony PC traffic: GetObjectInfo(0x1008) as a soft gate +
         * GetObject(0x1009) on the live-view object handle 0xFFFFC002. Enabled to
         * validate continuous frames.
         */
        private const val LIVE_VIEW_ENABLED = true
    }
}

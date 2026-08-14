package com.example.usb.ptp

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Device-property operations (PIMA 15740 standard subset) over an open [PtpSession].
 *
 * Provides typed get/set of device property values and property-description parsing so
 * callers can discover which properties a body supports and their data types / ranges.
 *
 * Property codes are the *standard* PTP codes (Ptp.PROP_*). Sony exposes the same
 * semantics through its CrDevicePropertyCode names, but raw bodies may report a
 * vendor-specific code; callers reconcile display values via [SonyValueCodecs].
 */
class PtpDevice(private val session: PtpSession) {

    /** Read the current value of a device property as raw bytes (uint32-le in [data]). */
    fun getDevicePropValue(propertyCode: Int): ByteArray? {
        val result = session.rawTransaction(
            opcode = Ptp.OP_GET_DEVICE_PROP_VALUE,
            params = intArrayOf(propertyCode),
            expectData = true
        )
        return if (result.isOk) result.data else null
    }

    /** Read current value as a signed 64-bit where applicable. */
    fun getDevicePropValueLong(propertyCode: Int): Long? {
        val data = getDevicePropValue(propertyCode) ?: return null
        if (data.isEmpty()) return 0L
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        return when (data.size) {
            1 -> buf.get().toLong()
            2 -> buf.short.toLong()
            4 -> buf.int.toLong()
            else -> buf.long
        }
    }

    /** Set a device property to a raw little-endian value of the given width. */
    fun setDevicePropValue(propertyCode: Int, value: Long, width: Int): Boolean {
        val payload = ByteBuffer.allocate(width).order(ByteOrder.LITTLE_ENDIAN)
        when (width) {
            1 -> payload.put(value.toByte())
            2 -> payload.putShort(value.toShort())
            4 -> payload.putInt(value.toInt())
            8 -> payload.putLong(value)
            else -> return false
        }
        val result = session.rawTransaction(
            opcode = Ptp.OP_SET_DEVICE_PROP_VALUE,
            params = intArrayOf(propertyCode),
            dataToSend = payload.array()
        )
        if (!result.isOk) {
            Log.w(TAG, "SetDevicePropValue(0x${propertyCode.toString(16)}) -> 0x${result.code.toString(16)}")
        }
        return result.isOk
    }

    /** Set a device property to a raw byte payload (for array/string properties). */
    fun setDevicePropValueRaw(propertyCode: Int, payload: ByteArray): Boolean {
        val result = session.rawTransaction(
            opcode = Ptp.OP_SET_DEVICE_PROP_VALUE,
            params = intArrayOf(propertyCode),
            dataToSend = payload
        )
        return result.isOk
    }

    // ================================================================== Sony =====

    /**
     * Set a regular Sony property via SDIO_SetExtDevicePropValue (0x9205).
     * The payload is the raw little-endian value of [width] bytes (mirrors libgphoto2
     * ptp_sony_setdevicecontrolvaluea / ptp_pack_DPV).
     */
    fun setSonyProperty(propertyCode: Int, value: Long, width: Int): Boolean {
        if (!session.isSony) return false
        val payload = packValue(value, width) ?: return false
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_SDIO_SET_EXT_DEVICE_PROP_VALUE,
            params = intArrayOf(propertyCode),
            dataToSend = payload
        )
        if (!result.isOk) {
            Log.w(TAG, "SetExtDevicePropValue(0x${propertyCode.toString(16)}) -> 0x${result.code.toString(16)}")
        }
        return result.isOk
    }

    /**
     * Set a Sony control/toggle property via SDIO_ControlDevice (0x9207), e.g. shutter
     * release, AF buttons, drive-mode controls. Mirrors libgphoto2
     * ptp_sony_setdevicecontrolvalueb.
     */
    fun setSonyControl(propertyCode: Int, value: Long, width: Int): Boolean {
        if (!session.isSony) return false
        val payload = packValue(value, width) ?: return false
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_SDIO_CONTROL_DEVICE,
            params = intArrayOf(propertyCode),
            dataToSend = payload
        )
        return result.isOk
    }

    /** Set a Sony control property with a raw payload (e.g. array/string values). */
    fun setSonyControlRaw(propertyCode: Int, payload: ByteArray): Boolean {
        if (!session.isSony) return false
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_SDIO_CONTROL_DEVICE,
            params = intArrayOf(propertyCode),
            dataToSend = payload
        )
        return result.isOk
    }

    /**
     * Send a protocol-2 STEP control command: SDIOControlDevice(property, UP=1 / DOWN=2).
     * Used for ISO / aperture / shutter which protocol-2 bodies control by stepping rather
     * than direct value set (mirrors Sony Camera Control PTP2 example).
     */
    fun setSonyControlStep(propertyCode: Int, up: Boolean): Boolean {
        if (!session.isSony) return false
        val dir = if (up) Ptp.CTRL_STEP_UP else Ptp.CTRL_STEP_DOWN
        val payload = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(dir.toShort()).array()
        return setSonyControlRaw(propertyCode, payload)
    }

    /** Read a Sony property value as raw bytes via SDIO_GetDevicePropertyValue (0x9204). */
    fun getSonyProperty(propertyCode: Int): ByteArray? {
        if (!session.isSony) return null
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_GET_DEVICE_PROP_VALUE,
            params = intArrayOf(propertyCode),
            expectData = true
        )
        return if (result.isOk) result.data else null
    }

    /** Read a Sony property value as a Long. */
    fun getSonyPropertyLong(propertyCode: Int): Long? {
        val data = getSonyProperty(propertyCode) ?: return null
        if (data.isEmpty()) return 0L
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        return when (data.size) {
            1 -> buf.get().toLong()
            2 -> buf.short.toLong()
            4 -> buf.int.toLong()
            8 -> buf.long
            else -> buf.get().toLong()
        }
    }

    // =========================================================== Objects =====

    /** List storage IDs (0x1004). */
    fun getStorageIds(): IntArray? {
        val result = session.rawTransaction(Ptp.OP_GET_STORAGE_IDS, expectData = true)
        Log.d(TAG, "0x1004 -> code=0x${result.code.toString(16)} (${Ptp.responseName(result.code)}) " +
            "data=${result.data?.size ?: 0}B")
        if (!result.isOk || result.data == null) return null
        val buf = ByteBuffer.wrap(result.data).order(ByteOrder.LITTLE_ENDIAN)
        val count = buf.int
        if (count < 0 || count > 64) return null
        return IntArray(count) { buf.int }
    }

    /**
     * List object handles (0x1007). A zero storage/format returns handles across all
     * storages/formats.
     */
    fun getObjectHandles(storageId: Int = 0, formatCode: Int = 0): IntArray? {
        val result = session.rawTransaction(
            opcode = Ptp.OP_GET_OBJECT_HANDLES,
            params = intArrayOf(storageId, formatCode, 0),
            expectData = true
        )
        if (!result.isOk || result.data == null) return null
        val buf = ByteBuffer.wrap(result.data).order(ByteOrder.LITTLE_ENDIAN)
        val count = buf.int
        if (count < 0 || count > 1_000_000) return null
        return IntArray(count) { buf.int }
    }

    /** Fetch object info (0x1008). */
    fun getObjectInfo(handle: Int): ObjectInfo? {
        val result = session.rawTransaction(
            opcode = Ptp.OP_GET_OBJECT_INFO,
            params = intArrayOf(handle),
            expectData = true
        )
        if (!result.isOk || result.data == null) return null
        return try {
            ObjectInfo.parse(result.data)
        } catch (e: Exception) {
            Log.w(TAG, "ObjectInfo parse failed: ${e.message}")
            null
        }
    }

    /** Download a full object (0x1009), e.g. a captured JPEG. */
    fun getObject(handle: Int): ByteArray? {
        val result = session.rawTransaction(
            opcode = Ptp.OP_GET_OBJECT,
            params = intArrayOf(handle),
            expectData = true
        )
        return if (result.isOk) result.data else null
    }

    /** Sony live view JPEG frame (0x9050). Returns raw JPEG bytes or null. */
    fun getLiveViewData(): ByteArray? {
        if (!session.isSony) return null
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_GET_LIVE_VIEW_DATA,
            expectData = true
        )
        if (!result.isOk || result.data == null) return null
        return result.data
    }

    /** Drain pending IN data (events the camera pushed, e.g. ObjectAdded after capture). */
    fun drainInput(): ByteArray = session.drainInput()

    /**
     * Poll for and drain pending event containers from the IN pipe (DevicePropChanged,
     * ObjectAdded, ...). Returns the number drained. Keeps the IN pipe from filling up,
     * which would otherwise make the camera STALL our bulk OUT writes.
     */
    fun drainEvents(maxEvents: Int = 8): Int = session.pollEvents().size

    /** Register a hook for events (e.g. ObjectAdded 0xC201) read during any transaction. */
    fun setEventHook(hook: ((PtpContainer.Container) -> Unit)?) {
        session.onEvent = hook
    }

    /**
     * Bulk-fetch all Sony ext device properties (0x9209). The returned blob is parsed
     * into (code, rawValue) pairs; see [SonyPropParser].
     */
    fun getAllExtDevicePropInfo(): ByteArray? {
        if (!session.isSony) return null
        val result = session.rawTransaction(
            opcode = Ptp.OP_SONY_SDIO_GET_ALL_EXT_DEVICE_PROP_INFO,
            expectData = true
        )
        Log.d(TAG, "0x9209 -> code=0x${result.code.toString(16)} (${Ptp.responseName(result.code)}) " +
            "data=${result.data?.size ?: 0}B")
        if (!result.isOk || result.data == null) return null
        return result.data
    }

    // ========================================================== LiveView =====

    /**
     * Grab one Sony LiveView frame and decode it to an [android.graphics.Bitmap].
     *
     * Mechanism (from libgphoto2 library.c PTP_VENDOR_SONY, confirmed by captured
     * Sony PC remote traffic on an ILCE-7RM3):
     *  - the liveview frame is exposed as a virtual object handle 0xFFFFC002
     *  - poll GetObjectInfo(0x1008) on that handle; while it reports "no frame yet"
     *    (AccessDenied) the body answers with an all-zero object info
     *  - once a frame is ready, GetObject(0x1009) returns a ~54KB blob whose payload
     *    starts with a 4-byte little-endian offset to the JPEG SOI (0xFF 0xD8)
     *
     * Each call uses a short bulk timeout so a wedged camera fails fast and the
     * caller can trigger recovery instead of freezing the live-view loop.
     *
     * @return decoded frame, or null if no frame is ready / decode failed / STALL.
     */
    fun grabLiveViewFrame(): android.graphics.Bitmap? {
        if (!session.isSony) return null
        val oldTimeout = session.setTimeout(600)
        try {
            // Drain pending events the camera may have pushed since the last frame.
            try { session.pollEvents() } catch (_: Exception) {}

            var blob: ByteArray? = null
            // Single GetObject attempt per call. The dedicated live-view coroutine retries
            // every ~30ms, so an AccessDenied ("frame not ready") simply returns null now
            // instead of burning 45ms on inner retries (which capped the frame rate).
            val result = try {
                session.rawTransaction(
                    Ptp.OP_GET_OBJECT,
                    intArrayOf(Ptp.SONY_LIVEVIEW_OBJECT_HANDLE),
                    expectData = true
                )
            } catch (e: PtpStallException) {
                // Endpoint STALLed — rethrow so the caller can trigger reconnect.
                throw e
            } catch (e: PtpException) {
                // Timeout / unresponsive: give up this tick; the caller's loop
                // retries shortly. Not a hard failure by itself.
                Log.w(TAG, "liveview GetObject error: ${e.message}")
                return null
            }
            if (result.isOk) {
                blob = result.data
            } else if (result.code != Ptp.RESPONSE_ACCESS_DENIED) {
                Log.v(TAG, "liveview GetObject -> 0x${result.code.toString(16)} (${Ptp.responseName(result.code)})")
                return null
            }
            if (blob == null || blob.size < 4) return null

            val jpegStart = findJpegStart(blob)
            val jpegBytes = if (jpegStart > 0) blob.copyOfRange(jpegStart, blob.size) else blob
            val bmp = decodeJpeg(jpegBytes)
            if (bmp == null) Log.w(TAG, "liveview JPEG decode failed (${blob.size}B, jpegStart=$jpegStart)")
            return bmp
        } finally {
            session.setTimeout(oldTimeout)
        }
    }

    /**
     * Given a raw Sony liveview blob, return the byte offset where the JPEG SOI (0xFF 0xD8)
     * begins. The blob starts with a 4-byte little-endian offset field; if it points at a
     * valid SOI we use it, otherwise we fall back to 0 (some bodies return plain JPEG).
     * Pure function, unit-testable.
     */
    companion object {
        private const val TAG = "PtpDevice"

        fun findJpegStart(blob: ByteArray): Int {
            if (blob.size < 4) return 0
            val offset = (blob[0].toInt() and 0xFF) or
                ((blob[1].toInt() and 0xFF) shl 8) or
                ((blob[2].toInt() and 0xFF) shl 16) or
                ((blob[3].toInt() and 0xFF) shl 24)
            val off = offset and 0x7FFFFFFF // strip potential sign bit from the uint32 field
            if (off in 1 until blob.size - 1 &&
                (blob[off].toInt() and 0xFF) == 0xFF &&
                (blob[off + 1].toInt() and 0xFF) == 0xD8
            ) {
                return off
            }
            // No valid offset pointer: if the blob itself starts with a JPEG SOI, decode from 0.
            return 0
        }
    }

    private fun decodeJpeg(bytes: ByteArray): android.graphics.Bitmap? {
        if (bytes.size < 4) return null
        return try {
            // Downsample to ~960px longest side: liveview JPEGs are bigger than the phone
            // screen needs, and decoding at full size costs CPU per frame which caps FPS.
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / (sample * 2) >= 960) sample *= 2

            val opts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (e: Exception) {
            Log.w(TAG, "LiveView JPEG decode failed: ${e.message}")
            null
        }
    }

    /**
     * Move the focus point to normalized coordinates (0..1) using Sony's AFAreaPosition
     * control (0xD2DC, UINT32 = X<<16 | Y). Mirrors libgphoto2 _put_Sony_SpotFocusArea.
     * The camera must be in an AF mode with a Spot focus area.
     */
    fun setTouchFocus(normX: Float, normY: Float): Boolean {
        if (!session.isSony) return false
        val x = ((normX.coerceIn(0f, 1f)) * 0xFFFF).toInt().coerceIn(0, 0xFFFF)
        val y = ((normY.coerceIn(0f, 1f)) * 0xFFFF).toInt().coerceIn(0, 0xFFFF)
        val packed = ((x.toLong() shl 16) or y.toLong())
        return setSonyControl(Ptp.PROP_SONY_AF_AREA_POSITION, packed, 4)
    }

    // ================================================= Appearance / PP =====

    /**
     * Re-read a property value (via the Sony get opcode) after a DevicePropChanged event,
     * so the UI can refresh appearance / picture-profile / exposure data live.
     */
    fun readAppearanceProperty(propertyCode: Int): Long? = getSonyPropertyLong(propertyCode)

    /** Parsed PTP ObjectInfo (PIMA 15740). */
    data class ObjectInfo(
        val storageId: Int,
        val objectFormat: Int,
        val protectionStatus: Int,
        val compressedSize: Long,
        val thumbFormat: Int,
        val thumbCompressedSize: Long,
        val thumbPixWidth: Int,
        val thumbPixHeight: Int,
        val imagePixWidth: Int,
        val imagePixHeight: Int,
        val imageBitDepth: Int,
        val parentObject: Int,
        val associationType: Int,
        val associationDesc: Int,
        val sequenceNumber: Int,
        val fileName: String,
        val captureDate: String,
        val modificationDate: String,
        val keywords: String
    ) {
        companion object {
            fun parse(data: ByteArray): ObjectInfo {
                if (data.size < 56) throw PtpException("ObjectInfo too short: ${data.size}")
                val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                val storageId = buf.int
                val objectFormat = buf.short.toInt() and 0xFFFF
                val protectionStatus = buf.short.toInt() and 0xFFFF
                val compressedSize = buf.int.toLong() and 0xFFFFFFFFL
                val thumbFormat = buf.short.toInt() and 0xFFFF
                val thumbCompressedSize = buf.int.toLong() and 0xFFFFFFFFL
                val thumbPixWidth = buf.int
                val thumbPixHeight = buf.int
                val imagePixWidth = buf.int
                val imagePixHeight = buf.int
                val imageBitDepth = buf.int
                val parentObject = buf.int
                val associationType = buf.short.toInt() and 0xFFFF
                val associationDesc = buf.int
                val sequenceNumber = buf.int
                val fileName = readPtpHString(buf)
                val captureDate = readPtpHString(buf)
                val modificationDate = readPtpHString(buf)
                val keywords = readPtpHString(buf)
                return ObjectInfo(
                    storageId, objectFormat, protectionStatus, compressedSize, thumbFormat,
                    thumbCompressedSize, thumbPixWidth, thumbPixHeight, imagePixWidth, imagePixHeight,
                    imageBitDepth, parentObject, associationType, associationDesc, sequenceNumber,
                    fileName, captureDate, modificationDate, keywords
                )
            }

            private fun readPtpHString(buf: ByteBuffer): String {
                if (buf.remaining() < 2) return ""
                val count = buf.short.toInt() and 0xFFFF
                if (count == 0) return ""
                val byteLen = count * 2
                if (byteLen > buf.remaining()) return ""
                val bytes = ByteArray(byteLen)
                buf.get(bytes)
                return String(bytes, 0, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
        }
    }

    private fun packValue(value: Long, width: Int): ByteArray? {
        val payload = ByteBuffer.allocate(width).order(ByteOrder.LITTLE_ENDIAN)
        when (width) {
            1 -> payload.put(value.toByte())
            2 -> payload.putShort(value.toShort())
            4 -> payload.putInt(value.toInt())
            8 -> payload.putLong(value)
            else -> return null
        }
        return payload.array()
    }

    /**
     * Fire the shutter: press half/full release, wait for focus or captured object event,
     * then release. Mirrors libgphoto2 library.c capture flow:
     *   ControlDevice(ShutterHalfRelease 0xD2C1, u16=2)
     *   ControlDevice(ShutterRelease    0xD2C2, u16=2)
     *   wait for FocusFound(0xD213)=2/3 or ObjectAdded(0xC201) event
     *   ControlDevice(ShutterRelease    0xD2C2, u16=1)
     *   ControlDevice(ShutterHalfRelease 0xD2C1, u16=1)
     *
     * @return true if the press sequence was sent (capture event handled by caller).
     */
    fun captureShutter(waitForFocus: Boolean = true): Boolean {
        if (!session.isSony) return false
        setSonyControl(Ptp.PROP_SONY_SHUTTER_HALF_RELEASE, 2, 2)
        setSonyControl(Ptp.PROP_SONY_SHUTTER_RELEASE, 2, 2)
        // (Waiting for focus/capture events requires a poll loop; the caller manages it.)
        setSonyControl(Ptp.PROP_SONY_SHUTTER_RELEASE, 1, 2)
        setSonyControl(Ptp.PROP_SONY_SHUTTER_HALF_RELEASE, 1, 2)
        return true
    }

    /**
     * Start or stop movie recording via the MovieRec button control (0xD2C8).
     * Mirrors the official PTP2 example: DOWN (0x0002) presses the button to start,
     * UP (0x0001) releases it to stop.
     */
    fun toggleMovieRecording(start: Boolean): Boolean {
        if (!session.isSony) return false
        return setSonyControl(Ptp.PROP_SONY_MOVIE_REC_BUTTON_HOLD, if (start) 2 else 1, 2)
    }

    /**
     * Fetch the full property description for a code: data type + supported values.
     * A null result means the property is not supported or read failed.
     */
    fun getDevicePropDesc(propertyCode: Int): PropertyDesc? {
        val result = session.rawTransaction(
            opcode = Ptp.OP_GET_DEVICE_PROP_DESC,
            params = intArrayOf(propertyCode),
            expectData = true
        )
        if (!result.isOk || result.data == null) return null
        return try {
            PropertyDesc.parse(result.data)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse prop desc 0x${propertyCode.toString(16)}: ${e.message}")
            null
        }
    }

    /** Parsed device-property description. */
    data class PropertyDesc(
        val propertyCode: Int,
        val dataType: Int,
        val getSet: Int,
        val currentValue: ByteArray,
        val factoryDefault: ByteArray?,
        val enumValues: List<ByteArray>?,
        val minValue: ByteArray?,
        val maxValue: ByteArray?,
        val stepSize: ByteArray?
    ) {
        val currentAsLong: Long get() = readNum(currentValue)
        val currentAsString: String get() = readUtf16(currentValue)

        companion object {
            private fun readNum(bytes: ByteArray): Long {
                if (bytes.isEmpty()) return 0L
                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                return when (bytes.size) {
                    1 -> buf.get().toLong()
                    2 -> buf.short.toLong()
                    4 -> buf.int.toLong()
                    8 -> buf.long
                    else -> bytes.first().toLong()
                }
            }

            private fun readUtf16(bytes: ByteArray): String {
                if (bytes.isEmpty()) return ""
                val count = (bytes[0].toInt() and 0xFF) or ((bytes[1].toInt() and 0xFF) shl 8)
                if (count <= 0) return ""
                val chars = minOf(count * 2, bytes.size - 2)
                return String(bytes, 2, chars, StandardCharsets.UTF_16LE)
            }

            fun parse(data: ByteArray): PropertyDesc {
                val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                val code = buf.int
                val dataType = buf.short.toInt() and 0xFFFF
                val getSet = buf.get().toInt() and 0xFF

                val current = readValue(buf, dataType)
                val factoryDefault = readValue(buf, dataType)
                val flag = buf.int

                var enumValues: List<ByteArray>? = null
                var minValue: ByteArray? = null
                var maxValue: ByteArray? = null
                var stepSize: ByteArray? = null

                if (flag and 0x0002 != 0) {
                    // enum
                    val count = buf.int
                    val list = mutableListOf<ByteArray>()
                    for (i in 0 until count) list.add(readValue(buf, dataType))
                    enumValues = list
                } else if (flag and 0x0001 != 0) {
                    // range
                    minValue = readValue(buf, dataType)
                    maxValue = readValue(buf, dataType)
                    stepSize = readValue(buf, dataType)
                }

                return PropertyDesc(code, dataType, getSet, current, factoryDefault, enumValues, minValue, maxValue, stepSize)
            }

            private fun readValue(buf: ByteBuffer, dataType: Int): ByteArray {
                val (width, isArray, isString) = valueMeta(dataType)
                if (isString) {
                    val count = buf.short.toInt() and 0xFFFF
                    val bytes = ByteArray(count * 2)
                    buf.get(bytes)
                    return bytes
                }
                if (isArray) {
                    val count = buf.int
                    return ByteArray(count * width).also { buf.get(it) }
                }
                val bytes = ByteArray(width)
                buf.get(bytes)
                return bytes
            }

            private fun valueMeta(dataType: Int): Triple<Int, Boolean, Boolean> {
                val base = dataType and 0x0FFF
                val width = when (base) {
                    Ptp.TYPE_INT8, Ptp.TYPE_UINT8 -> 1
                    Ptp.TYPE_INT16, Ptp.TYPE_UINT16 -> 2
                    Ptp.TYPE_INT32, Ptp.TYPE_UINT32 -> 4
                    Ptp.TYPE_INT64, Ptp.TYPE_UINT64 -> 8
                    else -> 4
                }
                val isArray = dataType and 0x4000 != 0
                val isString = dataType == Ptp.TYPE_STRING
                return Triple(width, isArray, isString)
            }
        }
    }
}

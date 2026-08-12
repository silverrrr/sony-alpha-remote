package com.example.usb.ptp

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * High-level PTP session over a [PtpUsbTransport]. Handles the OpenSession /
 * CloseSession handshake, transaction-id bookkeeping, and the device-info parse
 * (to discover the vendor extension and supported operations).
 *
 * Session is NOT thread-safe for concurrent transactions; callers should serialize
 * through a single worker (see SonyUsbManager).
 */
class PtpSession(private val transport: PtpUsbTransport) {

    private val sessionOpen = AtomicBoolean(false)
    private val sessionId = AtomicInteger(0)

    @Volatile
    var deviceInfo: DeviceInfo? = null
        private set

    @Volatile
    var sonyProtocolVersion: Int = 2
        private set

    /** True if the connected device is a Sony camera (vendor extension). */
    @Volatile
    var isSony: Boolean = false
        private set

    /**
     * Full connect handshake for a Sony Alpha/PXW body over PTP. Opens the standard PTP
     * session, then runs the Sony vendor connect sequence (from libgphoto2 ptp.c):
     *
     *   1. OpenSession
     *   2. GetDeviceInfo -> confirm Sony vendor extension (0x11)
     *   3. SDIO_Connect(1,0,0)
     *   4. SDIO_Connect(2,0,0)
     *   5. loop SDIO_GetExtDeviceInfo(0x12c, 1) until it returns data -> detect mode 2/3
     *   6. SDIO_Connect(3,0,0)
     *   7. ControlDevice(PriorityMode, INT8=1)  -- "application" priority
     *
     * Returns true on success; false leaves a valid PTP session but no Sony handshake.
     */
    fun sonyConnect(): Boolean {
        if (!open()) return false

        val info = fetchDeviceInfo() ?: run {
            Log.e(TAG, "GetDeviceInfo failed during Sony connect")
            return false
        }
        if (info.vendorExtensionID != Ptp.VENDOR_SONY) {
            Log.w(TAG, "Device vendor extension 0x${info.vendorExtensionID.toString(16)} is not Sony (0x11); skipping Sony handshake")
            isSony = false
            return false
        }
        isSony = true

        // SDIO_Connect phases 1 and 2 (expect data, discard)
        if (!rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(1, 0, 0), expectData = true).isOk) {
            Log.w(TAG, "SDIO_Connect(1) failed")
        }
        if (!rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(2, 0, 0), expectData = true).isOk) {
            Log.w(TAG, "SDIO_Connect(2) failed")
        }

        // GetExtDeviceInfo requesting protocol 3.00 until we get a response, to learn mode.
        var tried = 0
        while (tried < 20) {
            val r = rawTransaction(
                Ptp.OP_SONY_SDIO_GET_EXT_DEVICE_INFO,
                intArrayOf(Ptp.SONY_PROTOCOL_3_00, 1),
                expectData = true
            )
            if (r.isOk && r.data != null && r.data.isNotEmpty()) {
                // First uint16 little-endian = negotiated protocol version
                val ver = (r.data[0].toInt() and 0xFF) or ((r.data[1].toInt() and 0xFF) shl 8)
                sonyProtocolVersion = if (ver == Ptp.SONY_PROTOCOL_3_00) 3 else 2
                Log.i(TAG, "Sony protocol version = $sonyProtocolVersion")
                break
            }
            tried++
        }

        // SDIO_Connect phase 3
        if (!rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(3, 0, 0), expectData = true).isOk) {
            Log.w(TAG, "SDIO_Connect(3) failed")
        }

        // Set PriorityMode = 1 (application)
        val priorityPayload = ByteBuffer.allocate(1).order(ByteOrder.LITTLE_ENDIAN).put(1).array()
        rawTransaction(
            Ptp.OP_SONY_SDIO_CONTROL_DEVICE,
            intArrayOf(Ptp.PROP_SONY_PRIORITY_MODE),
            dataToSend = priorityPayload
        )
        return true
    }

    /** Open the PTP session. Returns true on success. */
    fun open(): Boolean {
        if (sessionOpen.get()) return true
        val id = (System.currentTimeMillis() and 0xFFFFFFFFL).toInt()
        val result = try {
            transport.transaction(Ptp.OP_OPEN_SESSION, intArrayOf(id))
        } catch (e: PtpException) {
            Log.e(TAG, "OpenSession failed: ${e.message}")
            return false
        }
        if (!result.isOk) {
            // 0x201E = SessionAlreadyOpen is harmless; treat as open.
            if (result.code == Ptp.RESPONSE_SESSION_ALREADY_OPEN) {
                sessionId.set(id)
                sessionOpen.set(true)
                return true
            }
            Log.e(TAG, "OpenSession rejected: 0x${result.code.toString(16)} (${Ptp.responseName(result.code)})")
            return false
        }
        sessionId.set(id)
        sessionOpen.set(true)
        return true
    }

    fun close() {
        if (!sessionOpen.get()) return
        try {
            transport.transaction(Ptp.OP_CLOSE_SESSION)
        } catch (e: PtpException) {
            Log.w(TAG, "CloseSession error (ignored): ${e.message}")
        } finally {
            sessionOpen.set(false)
        }
    }

    val isOpen: Boolean get() = sessionOpen.get()

    /** Fetch and cache GetDeviceInfo, returning the parsed struct or null. */
    fun fetchDeviceInfo(): DeviceInfo? {
        if (deviceInfo != null) return deviceInfo
        val result = try {
            transport.transaction(Ptp.OP_GET_DEVICE_INFO, expectData = true)
        } catch (e: PtpException) {
            Log.e(TAG, "GetDeviceInfo failed: ${e.message}")
            return null
        }
        if (!result.isOk || result.data == null) return null
        val info = DeviceInfo.parse(result.data)
        deviceInfo = info
        return info
    }

    /**
     * Low-level generic transaction passthrough for vendor operations that callers
     * (PtpDevice) implement on top of the standard session.
     */
    fun rawTransaction(
        opcode: Int,
        params: IntArray = IntArray(0),
        dataToSend: ByteArray? = null,
        expectData: Boolean = false
    ): PtpUsbTransport.TransactionResult {
        return transport.transaction(opcode, params, dataToSend, expectData)
    }

    /** Parsed PTP DeviceInfo (PIMA 15740). */
    data class DeviceInfo(
        val standardVersion: Int,
        val vendorExtensionID: Int,
        val vendorExtensionVersion: Int,
        val vendorExtensionDesc: String,
        val functionalMode: Int,
        val operationsSupported: IntArray,
        val eventsSupported: IntArray,
        val devicePropertiesSupported: IntArray,
        val captureFormats: IntArray,
        val imageFormats: IntArray,
        val manufacturer: String,
        val model: String,
        val deviceVersion: String,
        val serialNumber: String
    ) {
        companion object {
            fun parse(data: ByteArray): DeviceInfo {
                val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                val standardVersion = buf.int
                val vendorExtId = buf.int
                val vendorExtVersion = buf.int
                val vendorExtDesc = readString(buf)
                val functionalMode = buf.short.toInt()
                val ops = readIntArray(buf)
                val events = readIntArray(buf)
                val props = readIntArray(buf)
                val captureFormats = readIntArray(buf)
                val imageFormats = readIntArray(buf)
                val manufacturer = readString(buf)
                val model = readString(buf)
                val deviceVersion = readString(buf)
                val serial = readString(buf)
                return DeviceInfo(
                    standardVersion = standardVersion,
                    vendorExtensionID = vendorExtId,
                    vendorExtensionVersion = vendorExtVersion,
                    vendorExtensionDesc = vendorExtDesc,
                    functionalMode = functionalMode,
                    operationsSupported = ops,
                    eventsSupported = events,
                    devicePropertiesSupported = props,
                    captureFormats = captureFormats,
                    imageFormats = imageFormats,
                    manufacturer = manufacturer,
                    model = model,
                    deviceVersion = deviceVersion,
                    serialNumber = serial
                )
            }

            private fun readIntArray(buf: ByteBuffer): IntArray {
                val count = buf.int
                val out = IntArray(count)
                for (i in 0 until count) out[i] = buf.int
                return out
            }

            private fun readString(buf: ByteBuffer): String {
                val count = buf.short.toInt() and 0xFFFF
                if (count == 0) return ""
                val bytes = ByteArray(count * 2)
                buf.get(bytes)
                return String(bytes, 0, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
        }
    }

    companion object {
        private const val TAG = "PtpSession"
    }
}

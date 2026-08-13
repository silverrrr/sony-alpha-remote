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
        Log.i(TAG, "Device info: vendorExt=0x${info.vendorExtensionID.toString(16)} " +
            "ops=${info.operationsSupported.size} events=${info.eventsSupported.size} " +
            "props=${info.devicePropertiesSupported.size} model='${info.model}' manufacturer='${info.manufacturer}'")
        if (info.vendorExtensionID != Ptp.VENDOR_SONY) {
            Log.w(TAG, "Device vendor extension 0x${info.vendorExtensionID.toString(16)} is not Sony (0x11); skipping Sony handshake")
            isSony = false
            return false
        }
        isSony = true

        // SDIO_Connect phases 1 and 2 (expect data, discard)
        val c1 = rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(1, 0, 0), expectData = true)
        Log.d(TAG, "SDIO_Connect(1) -> ${Ptp.responseName(c1.code)}")
        val c2 = rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(2, 0, 0), expectData = true)
        Log.d(TAG, "SDIO_Connect(2) -> ${Ptp.responseName(c2.code)}")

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
                Log.i(TAG, "Sony protocol version = $sonyProtocolVersion (raw=0x${ver.toString(16)}, try=$tried)")
                break
            }
            Log.d(TAG, "GetExtDeviceInfo try $tried -> ${Ptp.responseName(r.code)} data=${r.data?.size?.let { "${it}B" } ?: "none"}")
            tried++
        }

        // SDIO_Connect phase 3
        val c3 = rawTransaction(Ptp.OP_SONY_SDIO_CONNECT, intArrayOf(3, 0, 0), expectData = true)
        Log.d(TAG, "SDIO_Connect(3) -> ${Ptp.responseName(c3.code)}")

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

        // Clear any data the camera pushed to the IN pipe before the first command;
        // a full IN pipe can stall bulk OUT writes (write timeout) on Sony bodies.
        transport.drainPendingInput()

        // A previous connection that was dropped without CloseSession leaves the
        // camera holding a stale session (OpenSession then returns 0x201E and the
        // camera may STALL further transfers). Send CloseSession to reset it.
        try {
            transport.transaction(Ptp.OP_CLOSE_SESSION)
        } catch (e: PtpException) {
            Log.w(TAG, "init CloseSession (cleanup) failed, ignored: ${e.message}")
        }
        transport.drainPendingInput()

        var result: PtpUsbTransport.TransactionResult? = null
        var lastError: String? = null
        for (attempt in 1..2) {
            result = try {
                transport.transaction(Ptp.OP_OPEN_SESSION, intArrayOf(id))
            } catch (e: PtpException) {
                lastError = e.message
                Log.w(TAG, "OpenSession attempt $attempt failed: ${e.message}")
                transport.drainPendingInput(2000)
                null
            }
            if (result != null) break
        }
        if (result == null) {
            Log.e(TAG, "OpenSession rejected after retries: $lastError")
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
        Log.d(TAG, "GetDeviceInfo payload (${result.data.size}B): " +
            result.data.take(256).joinToString(" ") { "%02x".format(it) })
        val info = try {
            DeviceInfo.parse(result.data)
        } catch (e: Exception) {
            // Malformed/truncated GetDeviceInfo must never crash the app.
            Log.e(TAG, "DeviceInfo parse failed: $e")
            return null
        }
        deviceInfo = info
        return info
    }

    /** Optional global event hook; invoked for every event container read during any
     *  transaction. Used to catch ObjectAdded (0xC201) after a capture. */
    @Volatile
    var onEvent: ((PtpContainer.Container) -> Unit)? = null

    /**
     * Low-level generic transaction passthrough for vendor operations that callers
     * (PtpDevice) implement on top of the standard session.
     *
     * The session-level [onEvent] hook is forwarded to the transport so that event
     * containers arriving on the IN pipe during ANY transaction are dispatched (and
     * consumed) instead of accumulating — a full IN pipe makes the camera STALL our
     * bulk OUT writes, which shows up as live view freezing.
     */
    fun rawTransaction(
        opcode: Int,
        params: IntArray = IntArray(0),
        dataToSend: ByteArray? = null,
        expectData: Boolean = false
    ): PtpUsbTransport.TransactionResult {
        return transport.transaction(opcode, params, dataToSend, expectData, onEvent = onEvent)
    }

    /**
     * GetObject: retrieve the current live-view frame blob. Per captured Sony PC traffic
     * the frame is accessed via GetObjectInfo/GetObject with handle 0xFFFFC002.
     */
    fun getObject(objectHandle: Int, expectData: Boolean = true): ByteArray? {
        val result = rawTransaction(Ptp.OP_GET_OBJECT, intArrayOf(objectHandle), expectData = expectData)
        return if (result.isOk) result.data else null
    }

    /**
     * GetObjectInfo: confirm the live-view frame (handle 0xFFFFC002) is ready before
     * GetObject.
     */
    fun getObjectInfo(objectHandle: Int): Boolean {
        val result = rawTransaction(Ptp.OP_GET_OBJECT_INFO, intArrayOf(objectHandle), expectData = true)
        return result.isOk
    }

    /**
     * Poll for pending event containers (Sony DevicePropChanged, ObjectAdded, ...).
     * Returns a list of (eventCode, param1) pairs drained from the IN pipe.
     * Callers use this to react to property changes (appearance/PP refresh) and capture
     * completion. Returns empty list when nothing is pending.
     */
    fun pollEvents(): List<Pair<Int, Int>> {
        val events = mutableListOf<Pair<Int, Int>>()
        // The transport reads one container per transaction; to drain events without a
        // command we do a lightweight read attempt with a short timeout.
        return try {
            transport.drainEvents(maxEvents = 8, onEvent = { c ->
                val p = c.params()
                events.add(c.code to (p.getOrNull(0) ?: 0))
            })
            events
        } catch (e: PtpException) {
            events
        }
    }

    /** Drain any pending IN data (e.g. ObjectAdded events after a capture). */
    fun drainInput(): ByteArray = transport.drainPendingInput()

    /** Temporarily change the transport timeout; returns the previous value. */
    fun setTimeout(ms: Int): Int {
        val old = transport.timeoutMs
        transport.timeoutMs = ms
        return old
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
                val r = ByteReader(data)
                val standardVersion = r.u16()
                val vendorExtId = r.u32()
                val vendorExtVersion = r.u16()
                val vendorExtDesc = r.string()
                val functionalMode = r.u16()
                val ops = r.u16Array()
                val events = r.u16Array()
                val props = r.u16Array()
                val captureFormats = r.u16Array()
                val imageFormats = r.u16Array()
                val manufacturer = r.string()
                val model = r.string()
                val deviceVersion = r.string()
                val serial = r.string()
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

            /**
             * Raw little-endian reader with the string-length quirk handled: some Sony
             * bodies write PTP string lengths as a single byte (e.g. 0x14 'S' ... instead
             * of 0x1400 'S' ...), which makes the uint16 length look implausibly large.
             * When that happens we fall back to a 1-byte length.
             */
            private class ByteReader(private val data: ByteArray) {
                var pos = 0

                fun u16(): Int {
                    if (pos + 2 > data.size) throw PtpException("DeviceInfo truncated at u16 (pos=$pos)")
                    val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
                    pos += 2
                    return v
                }

                fun u32(): Int {
                    if (pos + 4 > data.size) throw PtpException("DeviceInfo truncated at u32 (pos=$pos)")
                    val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8) or
                        ((data[pos + 2].toInt() and 0xFF) shl 16) or ((data[pos + 3].toInt() and 0xFF) shl 24)
                    pos += 4
                    return v
                }

                fun remaining(): Int = data.size - pos

                fun u16Array(): IntArray {
                    val count = u32()
                    if (count < 0 || count > 16384 || count * 2 > remaining()) {
                        throw PtpException("DeviceInfo invalid array count: $count (remaining=${remaining()})")
                    }
                    val out = IntArray(count)
                    for (i in 0 until count) out[i] = u16()
                    return out
                }

                fun string(): String {
                    if (remaining() < 2) throw PtpException("DeviceInfo truncated before string length")
                    var count = u16()
                    // Sony quirk: the string length is written as a single byte, so the
                    // uint16 we read is implausibly large and the "high byte" is actually
                    // the first character's low byte. Rewind one byte and use the low byte.
                    if (count > remaining() / 2) {
                        val oneByte = count and 0xFF
                        pos-- // un-consume the byte that was really the first char's high byte
                        count = oneByte
                        Log.d(TAG, "Sony 1-byte string length detected: len=$count")
                    }
                    if (count == 0) return ""
                    val byteLen = count * 2
                    val avail = remaining()
                    if (byteLen > avail) {
                        // Lenient: devices occasionally truncate trailing fields (e.g. serial).
                        Log.w(TAG, "DeviceInfo string claims $count chars but only $avail bytes left; truncating")
                        val chars = (avail / 2) * 2
                        val bytes = ByteArray(chars)
                        System.arraycopy(data, pos, bytes, 0, chars)
                        pos += chars
                        return String(bytes, 0, chars - 2, StandardCharsets.UTF_16LE)
                    }
                    val bytes = ByteArray(byteLen)
                    System.arraycopy(data, pos, bytes, 0, byteLen)
                    pos += byteLen
                    return String(bytes, 0, bytes.size - 2, StandardCharsets.UTF_16LE)
                }
            }
        }
    }

    companion object {
        private const val TAG = "PtpSession"
    }
}

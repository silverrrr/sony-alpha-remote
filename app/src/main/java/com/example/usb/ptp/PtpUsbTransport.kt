package com.example.usb.ptp

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-level PTP-over-USB transport. Wraps the claimed [UsbInterface]'s bulk endpoints
 * and implements the PICT framing: command container out, data container (optional)
 * then response container in, with event containers interleaved on the IN pipe.
 *
 * All operations are blocking and intended to be called from a dedicated IO thread.
 */
class PtpUsbTransport(
    private val connection: UsbDeviceConnection,
    private val intf: UsbInterface
) {

    private val bulkIn: UsbEndpoint? = findEndpoint(intf, UsbConstants.USB_DIR_IN)
    private val bulkOut: UsbEndpoint? = findEndpoint(intf, UsbConstants.USB_DIR_OUT)

    private val transactionId = AtomicLong(0L)

    /** Timeout (ms) for each bulk transfer. Short by default: a wedged camera that
     *  STALLs its endpoints should fail fast so the polling loop can reconnect instead
     *  of freezing for many seconds. Bulk reads of large containers use this per-packet
     *  timeout too, which is plenty on a high-speed link. */
    var timeoutMs: Int = 2000

    /**
     * Drains any data the device already pushed to the IN pipe. Some cameras (notably
     * Sony bodies in PC-Remote mode) immediately fill the IN endpoint with device
     * events; a full IN pipe can make the device NAK bulk OUT transfers, which shows up
     * as a write timeout. Returns the drained bytes for debugging.
     */
    fun drainPendingInput(maxWaitMs: Int = 1000): ByteArray {
        val drained = java.io.ByteArrayOutputStream()
        val buf = ByteArray(bulkIn!!.maxPacketSize.coerceAtLeast(512))
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            val n = connection.bulkTransfer(bulkIn, buf, 0, buf.size, 100)
            if (n <= 0) break // idle (0) or error (-1): nothing more to drain
            drained.write(buf, 0, n)
        }
        if (drained.size() > 0) {
            Log.w(TAG, "drained ${drained.size()} bytes from IN pipe: ${drained.toByteArray().toHex()}")
        }
        return drained.toByteArray()
    }

    /**
     * Hard cap for a single incoming container. Large enough for full-resolution RAW
     * files (A7R III compressed RAW ~80MB) but still guards against a corrupt length
     * field triggering a multi-GB allocation.
     */
    private val maxContainerSize = 512 * 1024 * 1024

    init {
        require(bulkIn != null && bulkOut != null) {
            "PTP interface must expose both IN and OUT bulk endpoints"
        }
    }

    private fun findEndpoint(iface: UsbInterface, direction: Int): UsbEndpoint? {
        for (i in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == direction) {
                return ep
            }
        }
        return null
    }

    private val maxPacket: Int = bulkOut!!.maxPacketSize.coerceAtLeast(512)

    /** Allocate a fresh transaction id (wraps at 32 bits). */
    fun nextTransactionId(): Int = (transactionId.incrementAndGet() and 0xFFFFFFFFL).toInt()

    /**
     * Perform a single transaction: send command (with optional data phase), then read
     * the (optional) data response and the response container. Events arriving on the
     * IN pipe during the transaction are dispatched to [onEvent] and skipped.
     *
     * @return the response container (code + params). If [expectData] is true the data
     *   payload is appended as `data`.
     */
    fun transaction(
        opcode: Int,
        params: IntArray = IntArray(0),
        dataToSend: ByteArray? = null,
        expectData: Boolean = false,
        onEvent: ((PtpContainer.Container) -> Unit)? = null
    ): TransactionResult {
        val id = nextTransactionId()
        Log.v(TAG, "-> cmd 0x${opcode.toString(16)} tx=$id params=${params.joinToString(",") { "0x${it.toString(16)}" }}" +
            (dataToSend?.let { " data=${it.size}B" } ?: ""))
        // Command container
        val cmd = PtpContainer.buildCommand(opcode, id, params)
        bulkWrite(cmd)

        // Optional data phase
        if (dataToSend != null) {
            bulkWrite(PtpContainer.buildData(id, dataToSend))
        }

        var dataPayload: ByteArray? = null
        var response: PtpContainer.Container? = null

        // Overall deadline for the whole transaction (command + data + response). Capped
        // so a wedged camera never freezes the polling loop for more than a few seconds.
        val deadline = System.currentTimeMillis() + (timeoutMs * 3).coerceIn(1000, 6000)
        while (System.currentTimeMillis() < deadline) {
            val container = try {
                readContainer()
            } catch (e: PtpException) {
                Log.w(TAG, "transaction 0x${opcode.toString(16)} tx=$id read error: ${e.message}")
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "transaction 0x${opcode.toString(16)} tx=$id unexpected error: $e")
                throw e
            }
            when {
                container.isData -> {
                    dataPayload = container.payload
                    Log.v(TAG, "   data tx=${container.transactionId} ${container.payload.size}B")
                    if (expectData) {
                        // keep reading until response
                    } else if (dataToSend != null) {
                        // A data container echoing our sent data is unexpected; ignore
                    }
                }
                container.isResponse -> {
                    response = container
                    Log.d(TAG, "<- resp 0x${container.code.toString(16)} (${Ptp.responseName(container.code)}) tx=${container.transactionId} " +
                        (dataPayload?.let { " data=${it.size}B" } ?: ""))
                    break
                }
                container.isEvent -> {
                    Log.v(TAG, "   evt 0x${container.code.toString(16)} tx=${container.transactionId}")
                    onEvent?.invoke(container)
                }
                else -> {
                    Log.w(TAG, "Unexpected container type 0x${container.type.toString(16)}")
                }
            }
        }

        val resp = response ?: throw PtpException("Transaction timed out (opcode 0x${opcode.toString(16)}, tx=$id, ${timeoutMs * 4}ms)")
        return TransactionResult(resp.code, resp.transactionId, resp.params(), dataPayload ?: dataToSend)
    }

    /** Result of a transaction: response code + any data payload. */
    class TransactionResult(
        val code: Int,
        val transactionId: Int,
        val responseParams: IntArray,
        val data: ByteArray?
    ) {
        val isOk: Boolean get() = code == Ptp.RESPONSE_OK
        val dataAsInt: Int
            get() = if (data != null && data.size >= 4) {
                ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).int
            } else 0
        val dataAsLong: Long
            get() = if (data != null && data.size >= 8) {
                ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).long
            } else dataAsInt.toLong()
    }

    /** Write a single container to the OUT bulk pipe. */
    private fun bulkWrite(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val chunk = minOf(bytes.size - offset, maxPacket)
            val written = connection.bulkTransfer(bulkOut, bytes, offset, chunk, timeoutMs)
            if (written < 0) {
                // A STALLed OUT endpoint (code -1) means the camera wedged — its IN pipe
                // is full and it stopped accepting commands. Throwing a distinguishable
                // exception lets callers trigger an automatic reconnect quickly instead
                // of waiting out a long transaction timeout.
                throw PtpStallException("bulk write failed at offset $offset (code $written)")
            }
            offset += written
        }
    }

    /**
     * Read a single container from the IN bulk pipe, reassembling multi-packet frames.
     *
     * Reads a full max-packet chunk up front: some cameras (Sony) STALL a bulk IN read
     * that requests fewer bytes than their max packet size, so we never issue a short
     * read for the 12-byte header.
     */
    private fun readContainer(): PtpContainer.Container {
        val chunk = ByteArray(chunkSize)
        val got = readChunk(chunk)
        if (got < HEADER) throw PtpException("bulk read got only $got bytes (< 12 header)")
        val len = le32(chunk, 0)
        if (len < HEADER || len > maxContainerSize) {
            throw PtpException("Invalid container length $len: ${chunk.toHex()}")
        }
        if (len <= got) {
            return parseContainer(chunk, 0, len)
        }
        // Container spans multiple packets: keep the first chunk and read the rest.
        val full = ByteArray(len)
        chunk.copyInto(full, 0, 0, got)
        readFully(full, got, len - got)
        return parseContainer(full, 0, len)
    }

    /** Single bulk read of up to [chunk.size] bytes, retrying transient STALLs and
     *  zero-length packets (a device may send a ZLP to terminate a multi-packet bulk
     *  transfer whose length is a multiple of the max packet size). */
    private fun readChunk(buf: ByteArray): Int {
        var retries = 0
        while (true) {
            val n = connection.bulkTransfer(bulkIn, buf, 0, buf.size, timeoutMs)
            if (n > 0) return n
            if (n == 0) {
                // ZLP or transient idle: a 53KB live-view blob is exactly 106*512+…,
                // so a trailing ZLP is normal. Retry a few times instead of failing.
                retries++
                if (retries > 3) throw PtpStallException("bulk read stalled: consecutive zero-length reads")
                Thread.sleep(5L * retries)
                continue
            }
            retries++
            // Keep STALL retries short: live view pulls frames continuously and a slow
            // backoff here caps the achievable frame rate.
            if (retries > 2) throw PtpStallException("bulk read stalled (code $n) after $retries retries")
            Thread.sleep(50L * retries)
        }
    }

    private fun parseContainer(data: ByteArray, offset: Int, length: Int): PtpContainer.Container {
        val buf = ByteBuffer.wrap(data, offset, length).order(ByteOrder.LITTLE_ENDIAN)
        return try {
            PtpContainer.parse(buf)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Malformed PTP container (${data.toHex()}): ${e.message}")
            throw PtpException("Malformed PTP container: ${e.message}")
        }
    }

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or
            ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or
            ((b[at + 3].toInt() and 0xFF) shl 24)

    /** Compact hex dump for debugging raw device responses. */
    private fun ByteArray.toHex(): String =
        take(256).joinToString(" ") { "%02x".format(it) } + if (size > 256) " ... (${size}B)" else ""

    private fun readFully(buffer: ByteArray, offset: Int = 0, count: Int = buffer.size) {
        var read = 0
        var zeroPackets = 0
        var consecutiveErrors = 0
        val chunk = 64 * 1024 // cap each bulk read (large object downloads)
        while (read < count) {
            val want = minOf(chunk, count - read)
            val n = connection.bulkTransfer(bulkIn, buffer, offset + read, want, timeoutMs)
            if (n < 0) {
                // Sony bodies occasionally STALL the IN endpoint transiently while a
                // large data response is being prepared; retry briefly before failing.
                consecutiveErrors++
                if (consecutiveErrors > 3) {
                    throw PtpStallException("bulk read failed (code $n) after $read bytes")
                }
                Thread.sleep(60)
                continue
            }
            consecutiveErrors = 0
            if (n == 0) {
                // zero-length packet: a device may send one to terminate a transfer; a
                // burst of them means the device went idle, so bail out instead of looping.
                zeroPackets++
                if (zeroPackets > 2) throw PtpStallException("bulk read stalled: consecutive zero-length packets")
                continue
            }
            zeroPackets = 0
            read += n
        }
    }

    /**
     * Try to drain any pending event containers from the IN pipe without sending a command.
     * Uses a short bulk-read timeout so it returns quickly when no events are pending.
     * Only event containers are surfaced; data/response containers are discarded.
     */
    fun drainEvents(maxEvents: Int = 8, onEvent: (PtpContainer.Container) -> Unit): Int {
        val originalTimeout = timeoutMs
        var drained = 0
        try {
            // Short timeout for the non-blocking poll.
            timeoutMs = 30
            while (drained < maxEvents) {
                val container = try {
                    // Single-attempt read: an idle IN pipe must return immediately
                    // instead of going through readChunk's ZLP retry backoff, which
                    // would add ~hundreds of ms per frame and tank the live-view rate.
                    readContainerNoRetry()
                } catch (e: PtpException) {
                    break // timeout / nothing pending
                }
                if (container.isEvent) {
                    onEvent(container)
                    drained++
                }
                // ignore data/response leftovers
            }
        } finally {
            timeoutMs = originalTimeout
        }
        return drained
    }

    /** Single-attempt container read: returns immediately when the IN pipe is idle. */
    private fun readContainerNoRetry(): PtpContainer.Container {
        val chunk = ByteArray(chunkSize)
        val got = connection.bulkTransfer(bulkIn, chunk, 0, chunk.size, timeoutMs)
        if (got < HEADER) throw PtpException("bulk read got only $got bytes (< 12 header)")
        val len = le32(chunk, 0)
        if (len < HEADER || len > maxContainerSize) {
            throw PtpException("Invalid container length $len: ${chunk.toHex()}")
        }
        if (len <= got) {
            return parseContainer(chunk, 0, len)
        }
        // Continuation packets use the normal (ZLP-aware) read path.
        val full = ByteArray(len)
        chunk.copyInto(full, 0, 0, got)
        readFully(full, got, len - got)
        return parseContainer(full, 0, len)
    }

    fun close() {
        // ownership of the UsbDeviceConnection is external (SonyUsbManager)
    }

    companion object {
        private const val TAG = "PtpUsbTransport"
        private const val HEADER = 12
        private const val chunkSize = 512
    }
}

/** Thrown when a PTP transaction fails at the transport/protocol level. */
open class PtpException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Thrown when a bulk transfer reports a STALL (negative transfer code, typically -1).
 * A STALLed endpoint means the camera's IN pipe is full and it stopped accepting
 * commands; the connection should be torn down and re-opened rather than retried.
 */
class PtpStallException(message: String, cause: Throwable? = null) : PtpException(message, cause)

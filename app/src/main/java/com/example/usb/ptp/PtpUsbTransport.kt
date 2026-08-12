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

    /** Timeout (ms) for each bulk transfer. */
    var timeoutMs: Int = 3000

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
        // Command container
        val cmd = PtpContainer.buildCommand(opcode, id, params)
        bulkWrite(cmd)

        // Optional data phase
        if (dataToSend != null) {
            bulkWrite(PtpContainer.buildData(id, dataToSend))
        }

        var dataPayload: ByteArray? = null
        var response: PtpContainer.Container? = null

        val deadline = System.currentTimeMillis() + timeoutMs * 4
        while (System.currentTimeMillis() < deadline) {
            val container = readContainer()
            when {
                container.isData -> {
                    dataPayload = container.payload
                    if (expectData) {
                        // keep reading until response
                    } else if (dataToSend != null) {
                        // A data container echoing our sent data is unexpected; ignore
                    }
                }
                container.isResponse -> {
                    response = container
                    break
                }
                container.isEvent -> {
                    onEvent?.invoke(container)
                }
                else -> {
                    Log.w(TAG, "Unexpected container type 0x${container.type.toString(16)}")
                }
            }
        }

        val resp = response ?: throw PtpException("Transaction timed out (opcode 0x${opcode.toString(16)})")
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
                throw PtpException("bulk write failed at offset $offset (code $written)")
            }
            offset += written
        }
    }

    /** Read a single container from the IN bulk pipe, reassembling multi-packet frames. */
    private fun readContainer(): PtpContainer.Container {
        // Read the 12-byte header first
        val header = ByteArray(12)
        readFully(header, 12)
        val len = (header[0].toInt() and 0xFF) or
            ((header[1].toInt() and 0xFF) shl 8) or
            ((header[2].toInt() and 0xFF) shl 16) or
            ((header[3].toInt() and 0xFF) shl 24)
        if (len < 12) throw PtpException("Invalid container length $len")
        val full = ByteArray(len)
        header.copyInto(full, 0)
        if (len > 12) {
            readFully(full, 12, len - 12)
        }
        val buf = ByteBuffer.wrap(full).order(ByteOrder.LITTLE_ENDIAN)
        return PtpContainer.parse(buf)
    }

    private fun readFully(buffer: ByteArray, offset: Int = 0, count: Int = buffer.size) {
        var read = 0
        while (read < count) {
            val n = connection.bulkTransfer(bulkIn, buffer, offset + read, count - read, timeoutMs)
            if (n < 0) {
                throw PtpException("bulk read failed (code $n) after $read bytes")
            }
            if (n == 0) {
                // zero-length packet: keep going but guard against infinite loop
                if (read == 0) throw PtpException("bulk read returned 0 bytes")
                continue
            }
            read += n
        }
    }

    fun close() {
        // ownership of the UsbDeviceConnection is external (SonyUsbManager)
    }

    companion object {
        private const val TAG = "PtpUsbTransport"
    }
}

/** Thrown when a PTP transaction fails at the transport/protocol level. */
class PtpException(message: String, cause: Throwable? = null) : Exception(message, cause)

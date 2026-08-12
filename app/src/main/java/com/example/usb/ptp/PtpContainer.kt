package com.example.usb.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Builds and parses PTP containers (PIMA 15740 / PICT framing) in little-endian order.
 *
 * A PTP container starts with a 12-byte header:
 *   [0..3]   length   (uint32, includes header)
 *   [4..5]   type     (uint16: command/data/response/event)
 *   [6..7]   code     (uint16: opcode for command, response code for response)
 *   [8..11]  transaction id (uint32)
 * followed by container-specific payload.
 *
 * This class is pure Kotlin / JVM-only (uses java.nio) so it is unit-testable on the
 * local JVM without any Android dependency.
 */
object PtpContainer {

    private const val HEADER_SIZE = 12
    private const val MAX_CONTAINER_SIZE = 512 * 1024 * 1024 // hard safety cap (512MB)

    /** Command container payload: opcode + up to 5 params (each uint32). */
    fun buildCommand(opcode: Int, transactionId: Int, params: IntArray): ByteArray {
        val paramWords = params.size.coerceIn(0, 5)
        val length = HEADER_SIZE + paramWords * 4
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(Ptp.CONTAINER_COMMAND.toShort())
        buf.putShort(opcode.toShort())
        buf.putInt(transactionId)
        for (i in 0 until paramWords) buf.putInt(params[i])
        return buf.array()
    }

    /** Data container: type-specific payload. */
    fun buildData(transactionId: Int, payload: ByteArray): ByteArray {
        val length = HEADER_SIZE + payload.size
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(Ptp.CONTAINER_DATA.toShort())
        buf.putShort(0x0000.toShort())
        buf.putInt(transactionId)
        buf.put(payload)
        return buf.array()
    }

    /** Response container: response code + up to 5 params. */
    fun buildResponse(code: Int, transactionId: Int, params: IntArray = IntArray(0)): ByteArray {
        val paramWords = params.size.coerceIn(0, 5)
        val length = HEADER_SIZE + paramWords * 4
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(Ptp.CONTAINER_RESPONSE.toShort())
        buf.putShort(code.toShort())
        buf.putInt(transactionId)
        for (i in 0 until paramWords) buf.putInt(params[i])
        return buf.array()
    }

    /** Event container header (Sony event code in [code], transactionId in [transactionId]). */
    fun buildEvent(eventCode: Int, transactionId: Int, params: IntArray = IntArray(0)): ByteArray {
        val paramWords = params.size.coerceIn(0, 3)
        val length = HEADER_SIZE + paramWords * 4
        val buf = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(length)
        buf.putShort(Ptp.CONTAINER_EVENT.toShort())
        buf.putShort(eventCode.toShort())
        buf.putInt(transactionId)
        for (i in 0 until paramWords) buf.putInt(params[i])
        return buf.array()
    }

    /** Parsed PTP container. */
    data class Container(
        val length: Int,
        val type: Int,
        val code: Int,
        val transactionId: Int,
        val payload: ByteArray
    ) {
        val isCommand get() = type == Ptp.CONTAINER_COMMAND
        val isData get() = type == Ptp.CONTAINER_DATA
        val isResponse get() = type == Ptp.CONTAINER_RESPONSE
        val isEvent get() = type == Ptp.CONTAINER_EVENT

        fun payloadAsInt(): Int = if (payload.size >= 4) {
            ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).int
        } else 0

        /** Response/command parameters stored as trailing uint32 words in the payload. */
        fun params(): IntArray {
            val words = payload.size / 4
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            val out = IntArray(words)
            for (i in 0 until words) out[i] = buf.int
            return out
        }
    }

    /**
     * Parse a single container from a buffer positioned at its start.
     * Returns the container and consumes it. Throws [IllegalArgumentException] on
     * malformed data (bad length / unknown type).
     */
    fun parse(buf: ByteBuffer): Container {
        val start = buf.position()
        if (buf.remaining() < HEADER_SIZE) {
            throw IllegalArgumentException("Container too short: ${buf.remaining()} < $HEADER_SIZE")
        }
        val length = buf.getInt() and 0x7FFFFFFF
        if (length < HEADER_SIZE || length > MAX_CONTAINER_SIZE) {
            throw IllegalArgumentException("Invalid container length: $length")
        }
        if (buf.remaining() + (buf.position() - start - 4) < length - 4) {
            throw IllegalArgumentException(
                "Container truncated: need ${length - 4}, have ${buf.remaining() + (buf.position() - start - 4)}"
            )
        }
        val type = buf.getShort().toInt() and 0xFFFF
        val code = buf.getShort().toInt() and 0xFFFF
        val transactionId = buf.getInt()
        val payloadSize = length - HEADER_SIZE
        val payload = ByteArray(payloadSize)
        buf.get(payload)
        return Container(length, type, code, transactionId, payload)
    }

    /** Serialize a container back to bytes (used to re-emit events or for tests). */
    fun toBytes(c: Container): ByteArray {
        val buf = ByteBuffer.allocate(c.length).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(c.length)
        buf.putShort(c.type.toShort())
        buf.putShort(c.code.toShort())
        buf.putInt(c.transactionId)
        buf.put(c.payload)
        return buf.array()
    }
}

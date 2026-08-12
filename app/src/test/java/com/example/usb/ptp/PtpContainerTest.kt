package com.example.usb.ptp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Verifies the PTP container framing (build/parse round-trip) in isolation on the JVM.
 * This is the foundation of the wire protocol and must be correct before any real USB
 * traffic is attempted.
 */
class PtpContainerTest {

    @Test
    fun `command container round trips`() {
        val bytes = PtpContainer.buildCommand(0x1001, 7, intArrayOf(1, 2))
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val c = PtpContainer.parse(buf)
        assertEquals(12 + 8, c.length)
        assertEquals(Ptp.CONTAINER_COMMAND, c.type)
        assertEquals(0x1001, c.code)
        assertEquals(7, c.transactionId)
        assertArrayEquals(intArrayOf(1, 2), c.params())
    }

    @Test
    fun `data container round trips`() {
        val payload = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val bytes = PtpContainer.buildData(99, payload)
        val c = PtpContainer.parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))
        assertEquals(Ptp.CONTAINER_DATA, c.type)
        assertEquals(99, c.transactionId)
        assertArrayEquals(payload, c.payload)
    }

    @Test
    fun `response container round trips`() {
        val bytes = PtpContainer.buildResponse(0x2001, 5, intArrayOf(0xDEADBEEF.toInt()))
        val c = PtpContainer.parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))
        assertEquals(Ptp.CONTAINER_RESPONSE, c.type)
        assertEquals(0x2001, c.code)
        assertEquals(5, c.transactionId)
        assertArrayEquals(intArrayOf(0xDEADBEEF.toInt()), c.params())
    }

    @Test
    fun `event container round trips`() {
        val bytes = PtpContainer.buildEvent(0xC101, 3, intArrayOf(0x11, 0x22))
        val c = PtpContainer.parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))
        assertEquals(Ptp.CONTAINER_EVENT, c.type)
        assertEquals(0xC101, c.code)
        assertEquals(3, c.transactionId)
        assertArrayEquals(intArrayOf(0x11, 0x22), c.params())
    }

    @Test
    fun `rejects truncated container`() {
        val bytes = PtpContainer.buildCommand(0x1001, 1, IntArray(0))
        // Truncate before the full payload
        val truncated = bytes.copyOf(8)
        assertThrows(IllegalArgumentException::class.java) {
            PtpContainer.parse(ByteBuffer.wrap(truncated).order(ByteOrder.LITTLE_ENDIAN))
        }
    }

    @Test
    fun `multiple containers parse sequentially`() {
        val b1 = PtpContainer.buildCommand(0x1002, 1, IntArray(0))
        val b2 = PtpContainer.buildResponse(0x2001, 1, IntArray(0))
        val buf = ByteBuffer.allocate(b1.size + b2.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(b1)
        buf.put(b2)
        buf.flip()
        val c1 = PtpContainer.parse(buf)
        val c2 = PtpContainer.parse(buf)
        assertEquals(Ptp.CONTAINER_COMMAND, c1.type)
        assertEquals(Ptp.CONTAINER_RESPONSE, c2.type)
        assertTrue(!buf.hasRemaining())
    }

    @Test
    fun `toBytes is identity`() {
        val c = PtpContainer.parse(
            ByteBuffer.wrap(PtpContainer.buildCommand(0x1015, 4, intArrayOf(0x5007))).order(ByteOrder.LITTLE_ENDIAN)
        )
        assertArrayEquals(PtpContainer.toBytes(c), PtpContainer.buildCommand(0x1015, 4, intArrayOf(0x5007)))
    }
}

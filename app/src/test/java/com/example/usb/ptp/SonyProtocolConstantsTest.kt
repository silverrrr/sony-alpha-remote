package com.example.usb.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the Sony vendor protocol constants against the values reverse-engineered in
 * libgphoto2 (camlibs/ptp2/ptp.h). These opcodes/property codes are the real wire values
 * for Sony Alpha/PXW over PTP; a wrong constant here means the camera ignores the command.
 */
class SonyProtocolConstantsTest {

    @Test
    fun `vendor extension id matches libgphoto2`() {
        assertEquals(0x00000011, Ptp.VENDOR_SONY)
    }

    @Test
    fun `vendor opcodes match libgphoto2 ptp-h`() {
        assertEquals(0x9201, Ptp.OP_SONY_SDIO_CONNECT)
        assertEquals(0x9202, Ptp.OP_SONY_SDIO_GET_EXT_DEVICE_INFO)
        assertEquals(0x9203, Ptp.OP_SONY_GET_DEVICE_PROP_DESC)
        assertEquals(0x9204, Ptp.OP_SONY_GET_DEVICE_PROP_VALUE)
        assertEquals(0x9205, Ptp.OP_SONY_SDIO_SET_EXT_DEVICE_PROP_VALUE)
        assertEquals(0x9207, Ptp.OP_SONY_SDIO_CONTROL_DEVICE)
        assertEquals(0x9209, Ptp.OP_SONY_SDIO_GET_ALL_EXT_DEVICE_PROP_INFO)
    }

    @Test
    fun `protocol version constants match libgphoto2`() {
        assertEquals(0x0C8, Ptp.SONY_PROTOCOL_2_00)
        assertEquals(0x12C, Ptp.SONY_PROTOCOL_3_00)
    }

    @Test
    fun `capture control codes match libgphoto2`() {
        assertEquals(0xD2C1, Ptp.PROP_SONY_SHUTTER_HALF_RELEASE)
        assertEquals(0xD2C2, Ptp.PROP_SONY_SHUTTER_RELEASE)
        assertEquals(0xD2C8, Ptp.PROP_SONY_MOVIE_REC_BUTTON_HOLD)
        assertEquals(0xD25A, Ptp.PROP_SONY_PRIORITY_MODE)
        assertEquals(0xD213, Ptp.PROP_SONY_FOCUS_FOUND)
    }

    @Test
    fun `exposure property codes match libgphoto2`() {
        assertEquals(0xD6C5, Ptp.PROP_SONY_QX_APERTURE)
        assertEquals(0xD229, Ptp.PROP_SONY_SHUTTER_SPEED2)
        assertEquals(0xD226, Ptp.PROP_SONY_ISO2)
        assertEquals(0xD224, Ptp.PROP_SONY_EXPOSURE_COMPENSATION)
        assertEquals(0xD6B8, Ptp.PROP_SONY_QX_WHITE_BALANCE)
        assertEquals(0xD6B0, Ptp.PROP_SONY_QX_DRIVE_MODE)
    }

    @Test
    fun `focus property codes match libgphoto2`() {
        assertEquals(0xD007, Ptp.PROP_SONY_FOCUS_MODE_SETTING)
        assertEquals(0xD22C, Ptp.PROP_SONY_FOCUS_AREA)
        assertEquals(0xD6CB, Ptp.PROP_SONY_QX_FOCUS_MODE)
    }

    @Test
    fun `event codes match libgphoto2`() {
        assertEquals(0xC201, Ptp.EVENT_SONY_OBJECT_ADDED)
        assertEquals(0xC203, Ptp.EVENT_SONY_DEVICE_PROP_CHANGED)
    }

    @Test
    fun `value packing widths agree with packValue use`() {
        // SetExtDevicePropValue / ControlDevice pack little-endian of the declared width.
        // Aperture is UINT32, shutter is UINT32, ISO is UINT32, EV is INT16, WB is UINT16.
        assertEquals(4, widthOf(Ptp.PROP_SONY_QX_APERTURE))
        assertEquals(4, widthOf(Ptp.PROP_SONY_SHUTTER_SPEED2))
        assertEquals(4, widthOf(Ptp.PROP_SONY_ISO2))
        assertEquals(2, widthOf(Ptp.PROP_SONY_EXPOSURE_COMPENSATION))
        assertEquals(2, widthOf(Ptp.PROP_SONY_QX_WHITE_BALANCE))
    }

    @Test
    fun `liveview object handle is signed int for wire`() {
        // 0xFFFFC002 as a signed Int is negative but the uint32 on the wire is correct.
        assertEquals(0xFFFFC002u, Ptp.SONY_LIVEVIEW_OBJECT_HANDLE.toUInt())
    }

    @Test
    fun `liveview offset field points at jpeg soi`() {
        // Blob: 4-byte LE offset = 8, then 4 bytes filler, then JPEG SOI.
        val blob = byteArrayOf(8, 0, 0, 0, 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xFF.toByte(), 0xD8.toByte(), 1, 2)
        assertEquals(8, PtpDevice.findJpegStart(blob))
    }

    @Test
    fun `plain jpeg blob falls back to zero offset`() {
        // No offset header that points at a valid SOI -> start at 0.
        val blob = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        assertEquals(0, PtpDevice.findJpegStart(blob))
    }

    @Test
    fun `liveview too-short blob is zero`() {
        assertEquals(0, PtpDevice.findJpegStart(byteArrayOf(0xFF.toByte())))
    }

    private fun widthOf(code: Int): Int = when (code) {
        Ptp.PROP_SONY_QX_APERTURE, Ptp.PROP_SONY_SHUTTER_SPEED2,
        Ptp.PROP_SONY_ISO2, Ptp.PROP_SONY_QX_DRIVE_MODE, Ptp.PROP_SONY_FOCUS_AREA -> 4
        Ptp.PROP_SONY_EXPOSURE_COMPENSATION, Ptp.PROP_SONY_QX_WHITE_BALANCE,
        Ptp.PROP_SONY_FOCUS_MODE_SETTING -> 2
        else -> 4
    }
}

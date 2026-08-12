package com.example.usb.ptp

import com.example.data.models.DriveMode
import com.example.data.models.FocusMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies that the Sony value codecs produce/interpret the exact encodings documented
 * in the CRSDK headers (CrDeviceProperty.h / CrDefines.h). These are the wire values;
 * getting them right is what makes the camera respond to the app's commands.
 */
class SonyValueCodecsTest {

    @Test
    fun `fnumber encode`() {
        assertEquals(140, SonyValueCodecs.encodeFNumber("f/1.4"))
        assertEquals(280, SonyValueCodecs.encodeFNumber("f/2.8"))
        assertEquals(1100, SonyValueCodecs.encodeFNumber("f/11"))
    }

    @Test
    fun `fnumber decode`() {
        assertEquals("f/1.4", SonyValueCodecs.decodeFNumber(140))
        assertEquals("f/2.8", SonyValueCodecs.decodeFNumber(280))
        assertEquals("--", SonyValueCodecs.decodeFNumber(0xFFFF))
    }

    @Test
    fun `shutter speed encode`() {
        assertEquals(0x000100FAL, SonyValueCodecs.encodeShutterSpeed("1/250"))
        assertEquals(0x00010004L, SonyValueCodecs.encodeShutterSpeed("1/4"))
        assertEquals(0L, SonyValueCodecs.encodeShutterSpeed("BULB"))
        // 0.5s -> 1/2
        assertEquals(0x00010002L, SonyValueCodecs.encodeShutterSpeed("0.5\""))
    }

    @Test
    fun `shutter speed decode`() {
        assertEquals("1/250", SonyValueCodecs.decodeShutterSpeed(0x000100FAL))
        assertEquals("1/4", SonyValueCodecs.decodeShutterSpeed(0x00010004L))
        assertEquals("BULB", SonyValueCodecs.decodeShutterSpeed(0L))
        assertEquals("--", SonyValueCodecs.decodeShutterSpeed(0xFFFFFFFFL))
    }

    @Test
    fun `iso encode`() {
        assertEquals(0x00000190L, SonyValueCodecs.encodeIso("400"))
        assertEquals(0x00FFFFFFL, SonyValueCodecs.encodeIso("AUTO"))
    }

    @Test
    fun `iso decode`() {
        assertEquals("400", SonyValueCodecs.decodeIso(0x00000190L))
        assertEquals("AUTO", SonyValueCodecs.decodeIso(0x00FFFFFFL))
    }

    @Test
    fun `exposure comp encode`() {
        assertEquals(0, SonyValueCodecs.encodeExposureComp("0.0 EV"))
        assertEquals(700, SonyValueCodecs.encodeExposureComp("+0.7 EV"))
        assertEquals(-1000, SonyValueCodecs.encodeExposureComp("-1.0 EV"))
    }

    @Test
    fun `exposure comp decode`() {
        assertEquals("+0.7 EV", SonyValueCodecs.decodeExposureComp(700))
        assertEquals("-1.0 EV", SonyValueCodecs.decodeExposureComp(-1000))
    }

    @Test
    fun `white balance encode by keyword`() {
        assertEquals(0x0000, SonyValueCodecs.encodeWhiteBalance("Auto (5500K)"))
        assertEquals(0x0011, SonyValueCodecs.encodeWhiteBalance("Daylight"))
        assertEquals(0x0013, SonyValueCodecs.encodeWhiteBalance("Cloudy"))
        assertEquals(0x0020, SonyValueCodecs.encodeWhiteBalance("Fluorescent"))
    }

    @Test
    fun `focus mode matches CrFocusMode`() {
        assertEquals(0x0001, SonyValueCodecs.encodeFocusMode(FocusMode.MF))
        assertEquals(0x0002, SonyValueCodecs.encodeFocusMode(FocusMode.AF_S))
        assertEquals(0x0003, SonyValueCodecs.encodeFocusMode(FocusMode.AF_C))
        assertEquals(0x0006, SonyValueCodecs.encodeFocusMode(FocusMode.DMF))
        assertEquals(FocusMode.AF_C, SonyValueCodecs.decodeFocusMode(0x0003))
    }

    @Test
    fun `drive mode matches CrDriveMode`() {
        assertEquals(0x00000001L, SonyValueCodecs.encodeDriveMode(DriveMode.SINGLE))
        assertEquals(0x00010001L, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_HIGH))
        assertEquals(0x00010002L, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_HIGH_PLUS))
        assertEquals(DriveMode.SINGLE, SonyValueCodecs.decodeDriveMode(0x00000001L))
    }

    @Test
    fun `iso round trip`() {
        for (iso in listOf("100", "200", "400", "800", "1600", "3200", "6400")) {
            assertEquals(iso, SonyValueCodecs.decodeIso(SonyValueCodecs.encodeIso(iso)))
        }
    }
}

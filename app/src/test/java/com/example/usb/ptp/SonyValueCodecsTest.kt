package com.example.usb.ptp

import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.PictureProfile
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies the Sony value codecs against the authoritative PTP2 values from Sony's
 * official "Camera Control PTP 2 Reference" example (DevicePropItemList.h / PTPDef.h).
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
    fun `shutter speed encode matches ptp2 list`() {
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
    fun `exposure comp encode matches ptp2 list`() {
        assertEquals(0, SonyValueCodecs.encodeExposureComp("0.0 EV"))
        assertEquals(0x012C, SonyValueCodecs.encodeExposureComp("+0.3 EV"))
        assertEquals(0x03E8, SonyValueCodecs.encodeExposureComp("+1.0 EV"))
        assertEquals(-0x03E8, SonyValueCodecs.encodeExposureComp("-1.0 EV"))
    }

    @Test
    fun `exposure comp decode`() {
        assertEquals("+0.3 EV", SonyValueCodecs.decodeExposureComp(0x012C))
        assertEquals("-1.0 EV", SonyValueCodecs.decodeExposureComp(-0x03E8))
    }

    @Test
    fun `white balance encode matches ptp2 list`() {
        // PTP2 WhiteBalance[]: AWB=0x0002, Daylight=0x0004, Fluorescent=0x0005,
        // Tungsten=0x0006, Flash=0x0007, Cloudy=0x8010, Shade=0x8011, C.Temp=0x8012
        assertEquals(0x0002, SonyValueCodecs.encodeWhiteBalance("Auto (5500K)"))
        assertEquals(0x0004, SonyValueCodecs.encodeWhiteBalance("Daylight (5200K)"))
        assertEquals(0x8010, SonyValueCodecs.encodeWhiteBalance("Cloudy (6000K)"))
        assertEquals(0x0005, SonyValueCodecs.encodeWhiteBalance("Fluorescent"))
        assertEquals(0x8012, SonyValueCodecs.encodeWhiteBalance("色温 4500K"))
        assertEquals(0x8023, SonyValueCodecs.encodeWhiteBalance("Custom 4500K"))
    }

    @Test
    fun `focus mode matches ptp2 FocusMode list`() {
        // PTP2 FocusMode[]: Manual=0x0001, AF-S=0x0002, AF-C=0x8004, AF-Auto=0x8005, DMF=0x8006
        assertEquals(0x0001, SonyValueCodecs.encodeFocusMode(FocusMode.MF))
        assertEquals(0x0002, SonyValueCodecs.encodeFocusMode(FocusMode.AF_S))
        assertEquals(0x8004, SonyValueCodecs.encodeFocusMode(FocusMode.AF_C))
        assertEquals(0x8005, SonyValueCodecs.encodeFocusMode(FocusMode.AF_A))
        assertEquals(0x8006, SonyValueCodecs.encodeFocusMode(FocusMode.DMF))
        assertEquals(FocusMode.AF_C, SonyValueCodecs.decodeFocusMode(0x8004))
        assertEquals(FocusMode.MF, SonyValueCodecs.decodeFocusMode(0x0001))
    }

    @Test
    fun `focus area matches ptp2 list`() {
        assertEquals(0x0001, SonyValueCodecs.encodeFocusArea(FocusArea.WIDE))
        assertEquals(0x0002, SonyValueCodecs.encodeFocusArea(FocusArea.ZONE))
        assertEquals(0x0003, SonyValueCodecs.encodeFocusArea(FocusArea.CENTER))
        assertEquals(0x0101, SonyValueCodecs.encodeFocusArea(FocusArea.SPOT_S))
        assertEquals(0x0102, SonyValueCodecs.encodeFocusArea(FocusArea.SPOT_M))
        assertEquals(0x0103, SonyValueCodecs.encodeFocusArea(FocusArea.SPOT_L))
        assertEquals(0x0104, SonyValueCodecs.encodeFocusArea(FocusArea.EXPAND_SPOT))
        assertEquals(0x0205, SonyValueCodecs.encodeFocusArea(FocusArea.TRACKING_SPOT_M))
    }

    @Test
    fun `drive mode matches ptp2 StillCaptureMode`() {
        assertEquals(0x0001, SonyValueCodecs.encodeDriveMode(DriveMode.SINGLE))
        assertEquals(0x0002, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_HIGH))
        assertEquals(0x8010, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_HIGH_PLUS))
        assertEquals(0x8015, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_MID))
        assertEquals(0x8012, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_LOW))
        assertEquals(0x8005, SonyValueCodecs.encodeDriveMode(DriveMode.SELF_TIMER_2S))
        assertEquals(0x8004, SonyValueCodecs.encodeDriveMode(DriveMode.SELF_TIMER_10S))
        assertEquals(0x8511, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_BRACKET_10_5))
        assertEquals(0x8510, SonyValueCodecs.encodeDriveMode(DriveMode.SINGLE_BRACKET_10_5))
        assertEquals(0x8537, SonyValueCodecs.encodeDriveMode(DriveMode.CONT_BRACKET_03_5))
    }

    @Test
    fun `iso round trip`() {
        for (iso in listOf("100", "200", "400", "800", "1600", "3200", "6400")) {
            assertEquals(iso, SonyValueCodecs.decodeIso(SonyValueCodecs.encodeIso(iso)))
        }
    }

    @Test
    fun `step count computes direction`() {
        // ISO list: 0x000000C8(200) at index 6, 0x00000190(400) at index 9
        assertEquals(3, SonyValueCodecs.stepCount(SonyValueCodecs.P2_ISO_LIST, 0x000000C8L, 0x00000190L))
        assertEquals(-3, SonyValueCodecs.stepCount(SonyValueCodecs.P2_ISO_LIST, 0x00000190L, 0x000000C8L))
    }

    @Test
    fun `complete ptp2 shutter list has all 56 entries`() {
        assertEquals(56, SonyValueCodecs.P2_SHUTTER_LIST.size)
        assertEquals(0x00000000L, SonyValueCodecs.P2_SHUTTER_LIST.first()) // Bulb
        assertEquals(0x012C000AL, SonyValueCodecs.P2_SHUTTER_LIST[1])       // 30s
        assertEquals(0x00011F40L, SonyValueCodecs.P2_SHUTTER_LIST.last())   // 1/8000
    }

    @Test
    fun `shutter label resolves to official raw`() {
        assertEquals(0x012C000AL, SonyValueCodecs.shutterRawForLabel("30"))
        assertEquals(0x000A000AL, SonyValueCodecs.shutterRawForLabel("1"))
        assertEquals(0x000100FAL, SonyValueCodecs.shutterRawForLabel("1/250"))
        assertEquals(0x00010004L, SonyValueCodecs.shutterRawForLabel("1/4"))
        assertEquals(0x00000000L, SonyValueCodecs.shutterRawForLabel("BULB"))
        assertEquals(null, SonyValueCodecs.shutterRawForLabel("1/999"))
    }

    @Test
    fun `iso label resolves to official raw`() {
        assertEquals(0x00000064L, SonyValueCodecs.isoRawForLabel("100"))
        assertEquals(0x00000190L, SonyValueCodecs.isoRawForLabel("400"))
        assertEquals(0x00FFFFFFL, SonyValueCodecs.isoRawForLabel("AUTO"))
        assertEquals(0x0000C800L, SonyValueCodecs.isoRawForLabel("51200"))
    }

    @Test
    fun `shutter step from 250th to 4000th`() {
        val cur = SonyValueCodecs.shutterRawForLabel("1/250")!!
        val target = SonyValueCodecs.shutterRawForLabel("1/4000")!!
        // 1/250 at index 40, 1/4000 at index 51 in the full list
        assertEquals(11, SonyValueCodecs.stepCount(SonyValueCodecs.P2_SHUTTER_LIST, cur, target))
    }

    @Test
    fun `picture effects match ptp2 list`() {
        assertEquals(0xD21B, PictureProfile.FX_OFF.propertyCode)
        assertEquals(0x8000, PictureProfile.FX_OFF.value)
        assertEquals(0x8001, PictureProfile.FX_TOY_NORMAL.value)
        assertEquals(0x8010, PictureProfile.FX_POP_COLOR.value)
        assertEquals(0x8060, PictureProfile.FX_HIGH_CONTRAST_MONO.value)
    }

    @Test
    fun `picture profile matches ptp3 list`() {
        assertEquals(0xD23F, PictureProfile.PP1.propertyCode)
        assertEquals(0x01, PictureProfile.PP1.value)
        assertEquals(0x00, PictureProfile.PP_OFF.value)
        assertEquals(0x0A, PictureProfile.PP10.value)
    }

    @Test
    fun `creative style matches ptp3 list`() {
        assertEquals(0xD240, PictureProfile.STYLE_STANDARD.propertyCode)
        assertEquals(0x01, PictureProfile.STYLE_STANDARD.value)
        assertEquals(0x02, PictureProfile.STYLE_VIVID.value)
        assertEquals(0x06, PictureProfile.STYLE_BW.value)
        assertEquals(0x0D, PictureProfile.STYLE_SEPIA.value)
    }
}

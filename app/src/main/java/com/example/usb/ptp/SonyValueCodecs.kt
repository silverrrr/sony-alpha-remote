package com.example.usb.ptp

import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.MovieFormat
import com.example.data.models.MovieQuality
import kotlin.math.roundToInt

/**
 * Encodes/decodes camera parameter values using the AUTHORITATIVE value semantics from
 * Sony's official "Camera Control PTP 2 Reference" example (example-v2-windows:
 * PTPDef.h / DevicePropItemList.h / CaptureDlg.cpp). This is what a protocol-2 Alpha
 * body (e.g. ILCE-7RM3) actually understands.
 *
 * Key protocol-2 facts used here:
 *  - ISO / Aperture / Shutter are STEP-controlled via SDIOControlDevice(code, UP=1/DOWN=2),
 *    NOT direct-set. We provide step counts computed from the official ordered lists.
 *  - FocusMode:    Manual=0x0001, AF-S=0x0002, AF-C=0x8004, AF-Auto=0x8005, DMF=0x8006
 *  - WhiteBalance: AWB=0x0002, Daylight=0x0004, Fluorescent=0x0005, Tungsten=0x0006,
 *                  Flash=0x0007, Cloudy=0x8010, Shade=0x8011, C.Temp.=0x8012, Custom=0x8023
 *  - FocusArea:    Wide=0x0001, Zone=0x0002, Center=0x0003, SpotS=0x0101, SpotM=0x0102,
 *                  SpotL=0x0103, ExpandFlexibleSpot=0x0104, LockOnAF_*=0x02xx
 *  - DriveMode (StillCaptureMode 0x5013): see encodeStillCaptureMode()
 *  - ExposureComp: value = compensation * 1000 (int16), matches official exposureCompensation[]
 *  - ShutterSpeed: upper16=numerator, lower16=denominator (uint32), matches official list
 *  - FNumber:      value = F * 100 (uint16), matches official fNumber[] (e.g. F2.8=0x0118)
 *  - ISO raw:      plain value in low 24 bits (0x00000190=400); AUTO=0x00FFFFFF
 */
object SonyValueCodecs {

    // ---------------------------------------------------------------- FNumber
    /** "f/2.8" -> 0x0118 (280). Accepts "2.8". */
    fun encodeFNumber(display: String): Int {
        val cleaned = display.lowercase().removePrefix("f/").removePrefix("f").trim()
        val value = cleaned.toDoubleOrNull() ?: return -1
        return (value * 100).roundToInt()
    }

    /** 280 -> "f/2.8". Unknown sentinel -> "--". */
    fun decodeFNumber(raw: Int): String {
        if (raw == 0xFFFD || raw == 0xFFFE || raw == 0xFFFF) return "--"
        val f = raw / 100.0
        val s = String.format(java.util.Locale.US, "%.1f", f)
        return "f/$s"
    }

    // ------------------------------------------------------------ ShutterSpeed
    /** "1/250" -> 0x000100FA (num=1, den=250). Bulb -> 0. */
    fun encodeShutterSpeed(display: String): Long {
        val s = display.trim().removeSuffix("\"").trim()
        if (s.equals("bulb", ignoreCase = true)) return 0L
        val slash = s.indexOf('/')
        if (slash >= 0) {
            val numerator = s.substring(0, slash).toDoubleOrNull()?.roundToInt() ?: return -1L
            val denominator = s.substring(slash + 1).toDoubleOrNull()?.roundToInt() ?: return -1L
            return ((numerator.toLong() and 0xFFFF) shl 16) or (denominator.toLong() and 0xFFFF)
        }
        val v = s.toDoubleOrNull() ?: return -1L
        return if (v < 1.0) {
            val den = (1.0 / v).roundToInt()
            ((1L and 0xFFFF) shl 16) or (den.toLong() and 0xFFFF)
        } else {
            ((v.roundToInt().toLong() and 0xFFFF) shl 16) or 1L
        }
    }

    fun decodeShutterSpeed(raw: Long): String {
        if (raw == 0xFFFFFFFFL) return "--"
        if (raw == 0L) return "BULB"
        val num = (raw ushr 16).toInt() and 0xFFFF
        val den = (raw and 0xFFFF).toInt()
        if (den == 0) return "BULB"
        if (num == 1) return "1/$den"
        val seconds = num.toDouble() / den
        return if (seconds >= 1.0) String.format(java.util.Locale.US, "%.1f", seconds) else "1/${(1.0 / seconds).roundToInt()}"
    }

    // --------------------------------------------------------------------- ISO
    /** "400" -> 0x00000190. "AUTO" -> 0x00FFFFFF. */
    fun encodeIso(display: String): Long {
        val s = display.trim().uppercase()
        if (s == "AUTO") return 0x00FFFFFFL
        val v = s.toLongOrNull() ?: return -1L
        return v and 0x00FFFFFFL
    }

    fun decodeIso(raw: Long): String {
        if (raw == 0x00FFFFFFL) return "AUTO"
        return (raw and 0x00FFFFFFL).toString()
    }

    // ---------------------------------------------------- ExposureBiasCompensation
    /** "0.0 EV" -> 0. "+0.7 EV" -> 0x012C. "-1.0 EV" -> -0x03E8. */
    fun encodeExposureComp(display: String): Int {
        val s = display.trim().removeSuffix("EV").trim().replace("+", "").replace(" ", "")
        val v = s.toDoubleOrNull() ?: return -1
        return (v * 1000).roundToInt()
    }

    fun decodeExposureComp(raw: Int): String {
        val v = raw / 1000.0
        val sign = if (v > 0) "+" else ""
        return String.format(java.util.Locale.US, "%s%.1f EV", sign, v)
    }

    // ------------------------------------------------------------ WhiteBalance
    // PTP2 WhiteBalance[] (DevicePropItemList.h)
    fun encodeWhiteBalance(display: String): Int {
        val d = display.lowercase()
        return when {
            d.contains("auto") -> 0x0002
            d.contains("one-push") || d.contains("one push") || d.contains("一键") -> 0x0003
            d.contains("daylight") || d.contains("5500") -> 0x0004
            d.contains("fluorescent") || d.contains("荧光") -> 0x0005
            d.contains("tungsten") || d.contains("incandescent") || d.contains("白炽") -> 0x0006
            d.contains("flash") || d.contains("闪光") -> 0x0007
            d.contains("cloudy") || d.contains("阴天") || d.contains("6000") -> 0x8010
            d.contains("shade") || d.contains("阴影") || d.contains("7000") -> 0x8011
            d.contains("temp") || d.contains("色温") -> 0x8012
            d.contains("custom") || d.contains("自定义") -> 0x8023
            d.contains("underwater") || d.contains("水下") -> 0x8030
            else -> 0x0002
        }
    }

    fun decodeWhiteBalance(raw: Int): String = when (raw) {
        0x0001 -> "Manual"
        0x0002 -> "AWB"
        0x0003 -> "One-push Auto"
        0x0004 -> "Daylight"
        0x0005 -> "Fluorescent"
        0x0006 -> "Tungsten"
        0x0007 -> "Flash"
        0x8001 -> "Fluor. Warm White"
        0x8010 -> "Cloudy"
        0x8011 -> "Shade"
        0x8012 -> "Color Temp"
        0x8023 -> "Custom"
        0x8030 -> "Underwater Auto"
        else -> "WB(0x${raw.toString(16)})"
    }

    // -------------------------------------------------------------- FocusMode
    // PTP2 FocusMode[]: Manual=1, AF-S=2, AF-C=0x8004, AF-Auto=0x8005, DMF=0x8006
    fun encodeFocusMode(mode: FocusMode): Int = when (mode) {
        FocusMode.MF -> 0x0001
        FocusMode.AF_S -> 0x0002
        FocusMode.AF_C -> 0x8004
        FocusMode.AF_A -> 0x8005
        FocusMode.DMF -> 0x8006
    }

    fun decodeFocusMode(raw: Int): FocusMode = when (raw) {
        0x0001 -> FocusMode.MF
        0x0002 -> FocusMode.AF_S
        0x8004 -> FocusMode.AF_C
        0x8005 -> FocusMode.AF_A
        0x8006 -> FocusMode.DMF
        else -> FocusMode.AF_C
    }

    // -------------------------------------------------------------- DriveMode
    // PTP2 DriveMode[] / StillCaptureMode (0x5013) values.
    fun encodeDriveMode(mode: DriveMode): Int = when (mode) {
        DriveMode.SINGLE -> 0x0001
        DriveMode.CONT_HIGH -> 0x0002
        DriveMode.CONT_HIGH_PLUS -> 0x8010
        DriveMode.CONT_MID -> 0x8015
        DriveMode.CONT_LOW -> 0x8012
        DriveMode.SELF_TIMER_2S -> 0x8005
        DriveMode.SELF_TIMER_5S -> 0x8003
        DriveMode.SELF_TIMER_10S -> 0x8004
        DriveMode.TIMELAPSE -> 0x0003
        // ---- Continuous bracket ----
        DriveMode.CONT_BRACKET_03_2P -> 0xC237
        DriveMode.CONT_BRACKET_03_2M -> 0xC23F
        DriveMode.CONT_BRACKET_03_3 -> 0x8337
        DriveMode.CONT_BRACKET_03_5 -> 0x8537
        DriveMode.CONT_BRACKET_03_7 -> 0x8737
        DriveMode.CONT_BRACKET_03_9 -> 0x8937
        DriveMode.CONT_BRACKET_05_2P -> 0xC257
        DriveMode.CONT_BRACKET_05_2M -> 0xC25F
        DriveMode.CONT_BRACKET_05_3 -> 0x8357
        DriveMode.CONT_BRACKET_05_5 -> 0x8557
        DriveMode.CONT_BRACKET_05_7 -> 0x8757
        DriveMode.CONT_BRACKET_05_9 -> 0x8957
        DriveMode.CONT_BRACKET_07_2P -> 0xC277
        DriveMode.CONT_BRACKET_07_2M -> 0xC27F
        DriveMode.CONT_BRACKET_07_3 -> 0x8377
        DriveMode.CONT_BRACKET_07_5 -> 0x8577
        DriveMode.CONT_BRACKET_07_7 -> 0x8777
        DriveMode.CONT_BRACKET_07_9 -> 0x8977
        DriveMode.CONT_BRACKET_10_2P -> 0xC211
        DriveMode.CONT_BRACKET_10_2M -> 0xC219
        DriveMode.CONT_BRACKET_10_3 -> 0x8311
        DriveMode.CONT_BRACKET_10_5 -> 0x8511
        DriveMode.CONT_BRACKET_10_7 -> 0x8711
        DriveMode.CONT_BRACKET_10_9 -> 0x8911
        DriveMode.CONT_BRACKET_20_2P -> 0xC221
        DriveMode.CONT_BRACKET_20_2M -> 0xC229
        DriveMode.CONT_BRACKET_20_3 -> 0x8321
        DriveMode.CONT_BRACKET_20_5 -> 0x8521
        DriveMode.CONT_BRACKET_30_2P -> 0xC231
        DriveMode.CONT_BRACKET_30_2M -> 0xC239
        DriveMode.CONT_BRACKET_30_3 -> 0x8331
        DriveMode.CONT_BRACKET_30_5 -> 0x8531
        // ---- Single bracket ----
        DriveMode.SINGLE_BRACKET_03_3 -> 0x8336
        DriveMode.SINGLE_BRACKET_03_5 -> 0x8536
        DriveMode.SINGLE_BRACKET_05_3 -> 0x8356
        DriveMode.SINGLE_BRACKET_05_5 -> 0x8556
        DriveMode.SINGLE_BRACKET_07_3 -> 0x8376
        DriveMode.SINGLE_BRACKET_07_5 -> 0x8576
        DriveMode.SINGLE_BRACKET_10_3 -> 0x8310
        DriveMode.SINGLE_BRACKET_10_5 -> 0x8510
        DriveMode.SINGLE_BRACKET_20_3 -> 0x8320
        DriveMode.SINGLE_BRACKET_20_5 -> 0x8520
        // ---- WB / DRO bracket ----
        DriveMode.WB_BRACKET_LO -> 0x8018
        DriveMode.WB_BRACKET_HI -> 0x8028
        DriveMode.DRO_BRACKET_LO -> 0x8019
        DriveMode.DRO_BRACKET_HI -> 0x8029
    }

    fun decodeDriveMode(raw: Int): DriveMode = DriveMode.entries.firstOrNull { encodeDriveMode(it) == raw }
        ?: DriveMode.SINGLE

    // --------------------------------------------------------------- FocusArea
    // PTP2 FocusArea[]: Wide=1, Zone=2, Center=3, FlexibleSpotS=0x101, M=0x102, L=0x103,
    // ExpandFlexibleSpot=0x104, LockOnAF_Wide=0x201, ... SpotL=0x206
    fun encodeFocusArea(area: FocusArea): Int = when (area) {
        FocusArea.WIDE -> 0x0001
        FocusArea.ZONE -> 0x0002
        FocusArea.CENTER -> 0x0003
        FocusArea.SPOT_S -> 0x0101
        FocusArea.SPOT_M -> 0x0102
        FocusArea.SPOT_L -> 0x0103
        FocusArea.EXPAND_SPOT -> 0x0104
        FocusArea.TRACKING_WIDE -> 0x0201
        FocusArea.TRACKING_ZONE -> 0x0202
        FocusArea.TRACKING_CENTER -> 0x0203
        FocusArea.TRACKING_SPOT_S -> 0x0204
        FocusArea.TRACKING_SPOT_M -> 0x0205
        FocusArea.TRACKING_SPOT_L -> 0x0206
    }

    fun decodeFocusArea(raw: Int): FocusArea = FocusArea.entries.firstOrNull { encodeFocusArea(it) == raw }
        ?: FocusArea.WIDE

    // ---------------------------------------------------------- Step controls
    // Protocol-2 ISO / aperture / shutter are stepped with SDIOControlDevice(prop, UP=1/DOWN=2).
    // We expose the official ordered lists so callers can compute how many UP/DOWN steps
    // separate the current value from the target.

    /** Official PTP2 aperture list (value=F*100), low->high (wide->narrow). */
    val P2_FNUMBER_LIST: List<Int> = listOf(
        110, 120, 130, 140, 160, 170, 180, 200, 220, 240, 250, 280, 320, 350, 400,
        450, 500, 560, 630, 670, 710, 800, 900, 950, 1000, 1100, 1300, 1400, 1600,
        1800, 1900, 2000, 2200, 2500, 2700, 2900, 3200
    )

    /**
     * Official PTP2 shutter list (uint32 = numerator<<16 | denominator), ordered
     * slow -> fast (Bulb=0 is index 0, then 30s ... 1/8000). From Sony example-v2
     * DevicePropItemList.h ShutterSpeed[].
     */
    val P2_SHUTTER_LIST: List<Long> = listOf(
        0x00000000L, // Bulb
        0x012C000AL, // 30
        0x00FA000AL, // 25
        0x00C8000AL, // 20
        0x0096000AL, // 15
        0x0082000AL, // 13
        0x0064000AL, // 10
        0x0050000AL, // 8
        0x003C000AL, // 6
        0x0032000AL, // 5
        0x0028000AL, // 4
        0x0020000AL, // 3.2
        0x0019000AL, // 2.5
        0x0014000AL, // 2
        0x0010000AL, // 1.6
        0x000D000AL, // 1.3
        0x000A000AL, // 1
        0x0008000AL, // 0.8
        0x0006000AL, // 0.6
        0x0005000AL, // 0.5
        0x0004000AL, // 0.4
        0x00010003L, // 1/3
        0x00010004L, // 1/4
        0x00010005L, // 1/5
        0x00010006L, // 1/6
        0x00010008L, // 1/8
        0x0001000AL, // 1/10
        0x0001000DL, // 1/13
        0x0001000FL, // 1/15
        0x00010014L, // 1/20
        0x00010019L, // 1/25
        0x0001001EL, // 1/30
        0x00010028L, // 1/40
        0x00010032L, // 1/50
        0x0001003CL, // 1/60
        0x00010050L, // 1/80
        0x00010064L, // 1/100
        0x0001007DL, // 1/125
        0x000100A0L, // 1/160
        0x000100C8L, // 1/200
        0x000100FAL, // 1/250
        0x00010140L, // 1/320
        0x00010190L, // 1/400
        0x000101F4L, // 1/500
        0x00010320L, // 1/800
        0x000103E8L, // 1/1000
        0x000104E2L, // 1/1250
        0x00010640L, // 1/1600
        0x000107D0L, // 1/2000
        0x000109C4L, // 1/2500
        0x00010C80L, // 1/3200
        0x00010FA0L, // 1/4000
        0x00011388L, // 1/5000
        0x00011770L, // 1/6000
        0x00011900L, // 1/6400
        0x00011F40L, // 1/8000
    )

    /** Official PTP2 ISO list (low 24-bit values), low->high. Excludes AUTO (handled separately). */
    val P2_ISO_LIST: List<Long> = listOf(
        0x00000032L, // 50
        0x00000040L, // 64
        0x00000050L, // 80
        0x00000064L, // 100
        0x0000007DL, // 125
        0x000000A0L, // 160
        0x000000C8L, // 200
        0x000000FAL, // 250
        0x00000140L, // 320
        0x00000190L, // 400
        0x000001F4L, // 500
        0x00000280L, // 640
        0x00000320L, // 800
        0x000003E8L, // 1000
        0x000004E2L, // 1250
        0x00000640L, // 1600
        0x000007D0L, // 2000
        0x000009C4L, // 2500
        0x00000C80L, // 3200
        0x00000FA0L, // 4000
        0x00001388L, // 5000
        0x00001900L, // 6400
        0x00001F40L, // 8000
        0x00002710L, // 10000
        0x00003200L, // 12800
        0x00003E80L, // 16000
        0x00004E20L, // 20000
        0x00006400L, // 25600
        0x00007D00L, // 32000
        0x00009C40L, // 40000
        0x0000C800L, // 51200
        0x0000FA00L, // 64000
        0x00013880L, // 80000
        0x00019000L, // 102400
    )

    /**
     * Compute the number of UP (positive) or DOWN (negative) step commands needed to move
     * [current] to [target] in the ordered [list]. Positive = need UP commands; negative = DOWN.
     */
    fun stepCount(list: List<Long>, current: Long, target: Long): Int {
        val ci = list.indexOfFirst { it == current }
        val ti = list.indexOfFirst { it == target }
        if (ci < 0 || ti < 0) return 0
        return ti - ci
    }

    // ---------------------------------------------------- Label -> official raw
    // The app's display strings ("30", "1/250", "0.5\"") are approximations that don't
    // always encode to the SAME raw value the official list uses (e.g. "30" -> our encoder
    // gives 30/1, official list uses 300/10). For step counting we must resolve the chosen
    // display label to the OFFICIAL raw value, so indexOf works.

    /** Official PTP2 shutter label -> official raw value. */
    private val P2_SHUTTER_BY_LABEL: Map<String, Long> = mapOf(
        "BULB" to 0x00000000L, "30" to 0x012C000AL, "25" to 0x00FA000AL,
        "20" to 0x00C8000AL, "15" to 0x0096000AL, "13" to 0x0082000AL,
        "10" to 0x0064000AL, "8" to 0x0050000AL, "6" to 0x003C000AL,
        "5" to 0x0032000AL, "4" to 0x0028000AL, "3.2" to 0x0020000AL,
        "2.5" to 0x0019000AL, "2" to 0x0014000AL, "1.6" to 0x0010000AL,
        "1.3" to 0x000D000AL, "1" to 0x000A000AL, "0.8" to 0x0008000AL,
        "0.6" to 0x0006000AL, "0.5" to 0x0005000AL, "0.4" to 0x0004000AL,
        "1/3" to 0x00010003L, "1/4" to 0x00010004L, "1/5" to 0x00010005L,
        "1/6" to 0x00010006L, "1/8" to 0x00010008L, "1/10" to 0x0001000AL,
        "1/13" to 0x0001000DL, "1/15" to 0x0001000FL, "1/20" to 0x00010014L,
        "1/25" to 0x00010019L, "1/30" to 0x0001001EL, "1/40" to 0x00010028L,
        "1/50" to 0x00010032L, "1/60" to 0x0001003CL, "1/80" to 0x00010050L,
        "1/100" to 0x00010064L, "1/125" to 0x0001007DL, "1/160" to 0x000100A0L,
        "1/200" to 0x000100C8L, "1/250" to 0x000100FAL, "1/320" to 0x00010140L,
        "1/400" to 0x00010190L, "1/500" to 0x000101F4L, "1/800" to 0x00010320L,
        "1/1000" to 0x000103E8L, "1/1250" to 0x000104E2L, "1/1600" to 0x00010640L,
        "1/2000" to 0x000107D0L, "1/2500" to 0x000109C4L, "1/3200" to 0x00010C80L,
        "1/4000" to 0x00010FA0L, "1/5000" to 0x00011388L, "1/6000" to 0x00011770L,
        "1/6400" to 0x00011900L, "1/8000" to 0x00011F40L,
    )

    /** Resolve a shutter display label to its official PTP2 raw value, or null. */
    fun shutterRawForLabel(label: String): Long? {
        val k = label.trim().removeSuffix("\"").trim()
        return P2_SHUTTER_BY_LABEL[k]
    }

    /** Official PTP2 ISO label -> official raw value. */
    private val P2_ISO_BY_LABEL: Map<String, Long> = P2_ISO_LIST.mapIndexed { i, raw ->
        // ISO labels: 50,64,80,100,...,102400 in the same order as P2_ISO_LIST
        (listOf("50", "64", "80", "100", "125", "160", "200", "250", "320", "400",
            "500", "640", "800", "1000", "1250", "1600", "2000", "2500", "3200", "4000",
            "5000", "6400", "8000", "10000", "12800", "16000", "20000", "25600", "32000",
            "40000", "51200", "64000", "80000", "102400")[i]) to raw
    }.toMap()

    /** Resolve an ISO display label to its official PTP2 raw value, or null. */
    fun isoRawForLabel(label: String): Long? {
        val k = label.trim().uppercase()
        if (k == "AUTO") return 0x00FFFFFFL
        return P2_ISO_BY_LABEL[k]
    }

    // ------------------------------------------------------------ Movie params
    // MovieFormat (0xD219) / MovieQuality (0xD242) are DIRECT-SET via
    // SDIOSetExtDevicePropValue (0x9205), unlike ISO/Shutter which are step-controlled.

    /** 0xD219 raw value -> MovieFormat, or null if unknown. */
    fun decodeMovieFormat(raw: Long): MovieFormat? =
        MovieFormat.entries.firstOrNull { it.value == raw.toInt() }

    /** MovieFormat -> 0xD219 raw value. */
    fun encodeMovieFormat(format: MovieFormat): Long = format.value.toLong()

    /** 0xD242 raw value -> MovieQuality, or null if unknown. */
    fun decodeMovieQuality(raw: Long): MovieQuality? =
        MovieQuality.entries.firstOrNull { it.value == raw.toInt() }

    /** MovieQuality -> 0xD242 raw value. */
    fun encodeMovieQuality(quality: MovieQuality): Long = quality.value.toLong()
}

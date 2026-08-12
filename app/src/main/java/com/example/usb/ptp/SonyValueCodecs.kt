package com.example.usb.ptp

import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import kotlin.math.roundToInt

/**
 * Encodes/decodes camera parameter values using the authoritative value semantics
 * documented in the Sony Camera Remote SDK headers (CrDeviceProperty.h / CrDefines.h).
 *
 * These encodings are the same ones the SDK exposes on the wire:
 *  - FNumber:            value = F number * 100            (uint16)
 *  - ShutterSpeed:       upper 16 bits = numerator, lower 16 bits = denominator (uint32)
 *  - IsoSensitivity:     bit28-31 extension, bit24-27 ISO mode, bit0-23 ISO value (uint32)
 *  - ExposureBiasComp:   value = compensation * 1000        (uint16 / signed)
 *  - WhiteBalance:       CrWhiteBalanceSetting              (uint16)
 *  - FocusMode:          CrFocusMode                        (uint16)
 *  - DriveMode:          CrDriveMode                        (uint32)
 *
 * The exact wire property codes a given body reports are discovered at runtime via
 * GetDevicePropDesc; these codecs produce/interpret the *values*.
 */
object SonyValueCodecs {

    // ---------------------------------------------------------------- FNumber
    /** "f/1.4" -> 0x008C (140). Accepts "f/2.8", "2.8", "f/11". */
    fun encodeFNumber(display: String): Int {
        val cleaned = display.lowercase().removePrefix("f/").removePrefix("f").trim()
        val value = cleaned.toDoubleOrNull() ?: return -1
        return (value * 100).roundToInt()
    }

    /** 140 -> "f/1.4". Unknown sentinel -> "--". */
    fun decodeFNumber(raw: Int): String {
        if (raw == 0xFFFD || raw == 0xFFFE || raw == 0xFFFF) return "--"
        val f = raw / 100.0
        val s = String.format(java.util.Locale.US, "%.1f", f)
        return "f/$s"
    }

    // ------------------------------------------------------------ ShutterSpeed
    /**
     * "1/250" -> 0x000100FA (num=1, den=250). Handles "1/250", "1\"", "0.5\"", "1/4\"", "250".
     * Bulb -> 0x00000000.
     */
    fun encodeShutterSpeed(display: String): Long {
        val s = display.trim().removeSuffix("\"").trim()
        if (s.equals("bulb", ignoreCase = true)) return 0L
        val slash = s.indexOf('/')
        val numerator: Int
        val denominator: Int
        if (slash >= 0) {
            numerator = s.substring(0, slash).toDoubleOrNull()?.roundToInt() ?: return -1L
            denominator = s.substring(slash + 1).toDoubleOrNull()?.roundToInt() ?: return -1L
        } else {
            // Plain seconds fraction, e.g. "0.5" -> 1/2 ; "250" is ambiguous; treat as numerator over 1
            val v = s.toDoubleOrNull() ?: return -1L
            if (v < 1.0) {
                val den = (1.0 / v).roundToInt()
                return ((1L and 0xFFFF) shl 16) or (den.toLong() and 0xFFFF)
            } else {
                return ((v.roundToInt().toLong() and 0xFFFF) shl 16) or 1L
            }
        }
        return ((numerator.toLong() and 0xFFFF) shl 16) or (denominator.toLong() and 0xFFFF)
    }

    /** 0x000100FA -> "1/250". */
    fun decodeShutterSpeed(raw: Long): String {
        if (raw == 0xFFFFFFFFL) return "--"
        if (raw == 0L) return "BULB"
        val num = (raw ushr 16).toInt() and 0xFFFF
        val den = (raw and 0xFFFF).toInt()
        if (den == 0) return "BULB"
        if (num == 1) return "1/$den"
        val seconds = num.toDouble() / den
        return "${formatSeconds(seconds)}\""
    }

    private fun formatSeconds(seconds: Double): String {
        return if (seconds >= 1.0) {
            String.format(java.util.Locale.US, "%.1f", seconds)
        } else {
            "1/${(1.0 / seconds).roundToInt()}"
        }
    }

    // --------------------------------------------------------------------- ISO
    /** "400" -> 0x00000190. "AUTO" -> 0x00FFFFFF. */
    fun encodeIso(display: String): Long {
        val s = display.trim().uppercase()
        if (s == "AUTO") return 0x00FFFFFFL
        val v = s.toLongOrNull() ?: return -1L
        // bit24-27 mode = CrISO_Normal (0), bit0-23 value
        return v and 0x00FFFFFFL
    }

    /** 0x00000190 -> "400". AUTO -> "AUTO". */
    fun decodeIso(raw: Long): String {
        if (raw == 0x00FFFFFFL) return "AUTO"
        return (raw and 0x00FFFFFFL).toString()
    }

    // ---------------------------------------------------- ExposureBiasCompensation
    /** "0.0 EV" -> 0. "+0.7 EV" -> 700. "-1.0 EV" -> -1000. */
    fun encodeExposureComp(display: String): Int {
        val s = display.trim()
            .removeSuffix("EV").trim()
            .replace("+", "")
            .replace(" ", "")
        val v = s.toDoubleOrNull() ?: return -1
        return (v * 1000).roundToInt()
    }

    /** 700 -> "+0.7 EV". -1000 -> "-1.0 EV". */
    fun decodeExposureComp(raw: Int): String {
        val v = raw / 1000.0
        val sign = if (v > 0) "+" else ""
        return String.format(java.util.Locale.US, "%s%.1f EV", sign, v)
    }

    // ------------------------------------------------------------ WhiteBalance
    // Mirrors CrWhiteBalanceSetting in CrDeviceProperty.h
    private val whiteBalanceMap = mapOf(
        "AWB" to 0x0000,
        "Daylight" to 0x0011,
        "Shadow" to 0x0012,
        "Cloudy" to 0x0013,
        "Tungsten" to 0x0014,
        "Fluorescent" to 0x0020,
        "Flash" to 0x0030,
        "ColorTemp" to 0x0100,
        "Custom" to 0x0104,
    )

    /** Map an arbitrary display string to the closest WB code by keyword. */
    fun encodeWhiteBalance(display: String): Int {
        val d = display.lowercase()
        return when {
            d.contains("auto") -> 0x0000
            d.contains("daylight") || d.contains("5500") -> 0x0011
            d.contains("shadow") -> 0x0012
            d.contains("cloudy") -> 0x0013
            d.contains("tungsten") || d.contains("indoor") || d.contains("incandescent") -> 0x0014
            d.contains("fluorescent") -> 0x0020
            d.contains("flash") || d.contains("flush") -> 0x0030
            d.contains("temp") || d.contains("色温") -> 0x0100
            d.contains("custom") || d.contains("自定义") -> 0x0104
            else -> 0x0000
        }
    }

    fun decodeWhiteBalance(raw: Int): String {
        return whiteBalanceMap.entries.firstOrNull { it.value == raw }?.key
            ?: "WB(0x${raw.toString(16)})"
    }

    // -------------------------------------------------------------- FocusMode
    // Mirrors CrFocusMode in CrDeviceProperty.h
    fun encodeFocusMode(mode: FocusMode): Int = when (mode) {
        FocusMode.MF -> 0x0001
        FocusMode.AF_S -> 0x0002
        FocusMode.AF_C -> 0x0003
        FocusMode.AF_A -> 0x0004
        FocusMode.DMF -> 0x0006
    }

    fun decodeFocusMode(raw: Int): FocusMode = when (raw) {
        0x0001 -> FocusMode.MF
        0x0002 -> FocusMode.AF_S
        0x0003 -> FocusMode.AF_C
        0x0004 -> FocusMode.AF_A
        0x0006 -> FocusMode.DMF
        else -> FocusMode.AF_C
    }

    // -------------------------------------------------------------- DriveMode
    // Mirrors CrDriveMode in CrDeviceProperty.h
    fun encodeDriveMode(mode: DriveMode): Long = when (mode) {
        DriveMode.SINGLE -> 0x00000001L
        DriveMode.CONT_HIGH_PLUS -> 0x00010002L
        DriveMode.CONT_HIGH -> 0x00010001L
        DriveMode.CONT_MID -> 0x00010005L
        DriveMode.CONT_LOW -> 0x00010004L
        DriveMode.SELF_TIMER_2S -> 0x00030001L
        DriveMode.SELF_TIMER_10S -> 0x00030003L
        DriveMode.BRACKETING -> 0x00050003L // single bracket 0.3EV x3 as a representative
    }

    fun decodeDriveMode(raw: Long): DriveMode = when (raw) {
        0x00000001L -> DriveMode.SINGLE
        0x00010002L -> DriveMode.CONT_HIGH_PLUS
        0x00010001L -> DriveMode.CONT_HIGH
        0x00010005L -> DriveMode.CONT_MID
        0x00010004L -> DriveMode.CONT_LOW
        0x00030001L -> DriveMode.SELF_TIMER_2S
        0x00030003L -> DriveMode.SELF_TIMER_10S
        else -> DriveMode.SINGLE
    }

    /**
     * Encode a drive mode for the camera's StillCaptureMode property (0x5013).
     * Values calibrated on the A7R III via the physical dial:
     * 0x0001=single, 0x8010=Hi+, 0x0002=Hi, 0x8015=Mid, 0x8012=Lo,
     * 0x8005=self timer 2s, 0x8004=self timer 10s, 0x8537=bracketing.
     */
    fun encodeStillCaptureMode(mode: DriveMode): Int = when (mode) {
        DriveMode.SINGLE -> 0x0001
        DriveMode.CONT_HIGH_PLUS -> 0x8010
        DriveMode.CONT_HIGH -> 0x0002
        DriveMode.CONT_MID -> 0x8015
        DriveMode.CONT_LOW -> 0x8012
        DriveMode.SELF_TIMER_2S -> 0x8005
        DriveMode.SELF_TIMER_10S -> 0x8004
        DriveMode.BRACKETING -> 0x8537
    }

    // --------------------------------------------------------------- FocusArea
    // Sony maps AF-area to a device-specific code; the CRSDK exposes an enum but the
    // raw value is body-dependent. We keep a stable internal ordering that callers map
    // onto the discovered property values at runtime.
    fun focusAreaOrder(area: FocusArea): Int = when (area) {
        FocusArea.WIDE -> 0
        FocusArea.ZONE -> 1
        FocusArea.CENTER -> 2
        FocusArea.SPOT_S -> 3
        FocusArea.SPOT_M -> 4
        FocusArea.SPOT_L -> 5
        FocusArea.TRACKING_SPOT_M -> 6
    }
}

package com.example.data.repository

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parses the blob returned by Sony SDIO_GetAllExtDevicePropInfo (0x9209).
 *
 * Wire format (per libgphoto2 `ptp_unpack_Sony_DPD`, mode 2):
 *   uint32 count
 *   for each property:
 *     uint16 code
 *     uint16 dataType        (PTP_DTC: 1=INT8 2=UINT8 3=INT16 4=UINT16 5=INT32 6=UINT32 ...)
 *     uint8  getSet
 *     uint8  isEnabled
 *     [factory default value]
 *     [current value]
 *     uint8  formFlag        (0x01=range, 0x02=enum, else none)
 *     if range: min,max,step ; if enum: uint16 count + count values
 */
object SonyPropParser {

    private const val TAG = "SonyPropParser"

    data class ParsedProps(
        val iso: String? = null,
        val shutterSpeed: String? = null,
        val aperture: String? = null,
        val exposureCompensation: String? = null,
        val whiteBalance: String? = null,
        val batteryPercent: Int? = null,
        val focusMode: com.example.data.models.FocusMode? = null,
        val focusArea: com.example.data.models.FocusArea? = null,
        val driveMode: com.example.data.models.DriveMode? = null,
        val exposureMode: String? = null,
        /** Raw 0xD213 AF status code (see [afStatusText]). */
        val afStatus: Int? = null,
        /** Movie file format from 0xD219 (null when the camera doesn't report it). */
        val movieFormat: com.example.data.models.MovieFormat? = null,
        /** Movie recording quality from 0xD242 (null when the camera doesn't report it). */
        val movieQuality: com.example.data.models.MovieQuality? = null
    ) {
        /** True when the camera reports it is in focus (AF-S focused 0x02 or AF-C focused 0x06). */
        val isFocused: Boolean get() = afStatus == 0x02 || afStatus == 0x06

        /** Human readable AF status from the official PTP2 AFstatus[] table. */
        val afStatusText: String get() = when (afStatus) {
            0x01 -> "AF 未锁定"
            0x02 -> "合焦 ✅ (AF-S)"
            0x03 -> "未合焦 (低对比)"
            0x05 -> "跟踪中..."
            0x06 -> "合焦 ✅ (AF-C)"
            0x07 -> "未合焦 (低对比)"
            else -> ""
        }
    }

    private class Prop(val type: Int, val value: ByteArray)

    /** Read a single property's current value as a Long from a 0x9209 blob. */
    fun currentValueLong(blob: ByteArray, propCode: Int): Long? {
        val props = parseSonyDpd(blob) ?: return null
        val p = props[propCode] ?: return null
        return when (p.type) {
            1, 2 -> leU8(p.value).toLong()
            3, 4 -> leU16(p.value).toLong()
            5, 6 -> leU32(p.value)
            else -> null
        }
    }

    /** Return parsed props or null when the blob doesn't match the expected layout. */
    fun apply(blob: ByteArray): ParsedProps? {
        val props = try {
            parseSonyDpd(blob) ?: return null
        } catch (e: Exception) {
            Log.w(TAG, "0x9209 parse failed: ${e.message}")
            return null
        }

        val keyProps = listOf(0xD21E, 0xD21F, 0xD20D, 0xD229, 0x500D, 0x5007, 0xD001, 0xD6C5,
            0x5010, 0x500E, 0xD224, 0xD6C3, 0x5005, 0xD6B8, 0xD20E, 0xD218, 0xD22C, 0x5013)
        val debug = props.entries
            .filter { it.key in keyProps }
            .joinToString(", ") { (k, v) -> "0x${k.toString(16)}(${v.type})=${v.value.toHex()}" }
        if (debug.isNotEmpty()) Log.d(TAG, "key props: $debug")

        val iso = (props[0xD21E] ?: props[0xD21F])?.let { decodeIso(it) }
        val shutter = (props[0xD20D] ?: props[0xD229] ?: props[0x500D])?.let { decodeShutter(it) }
        val aperture = (props[0x5007] ?: props[0xD6C5] ?: props[0xD001])?.let { decodeAperture(it) }
        val ev = (props[0x5010] ?: props[0xD224] ?: props[0xD6C3])?.let { decodeEv(it) }
        val wb = (props[0x5005] ?: props[0xD6B8])?.let { decodeWb(it) }
        // 0xD218 = BatteryLevel is a direct percentage; 0xD20E is a 0..16 indicator.
        val batteryIndicator = props[0xD20E]
        val battery = (props[0xD218] ?: batteryIndicator)?.let { p ->
            decodeBattery(p, isIndicator = p === batteryIndicator)
        }
        val focusMode = props[0xD007]?.let { decodeFocusMode(it) }
        val focusArea = props[0xD22C]?.let { decodeFocusArea(it) }
        val driveMode = props[0x5013]?.let { decodeDriveMode(it) }
        val exposureMode = props[0x500E]?.let { decodeExposureMode(it) }
        // 0xD213 AF status: 0x02=AF-S focused, 0x06=AF-C focused (official PTP2 AFstatus[]).
        val afStatus = props[0xD213]?.let { p ->
            when (p.type) {
                1, 2 -> leU8(p.value).toInt()
                3, 4 -> leU16(p.value)
                else -> null
            }
        }
        // Movie recording params: 0xD219 MovieFormat / 0xD242 MovieQuality.
        val movieFormat = props[0xD219]?.let { p ->
            val raw = when (p.type) {
                1, 2 -> leU8(p.value).toLong()
                3, 4 -> leU16(p.value).toLong()
                5, 6 -> leU32(p.value)
                else -> null
            } ?: return@let null
            com.example.usb.ptp.SonyValueCodecs.decodeMovieFormat(raw)
        }
        val movieQuality = props[0xD242]?.let { p ->
            val raw = when (p.type) {
                1, 2 -> leU8(p.value).toLong()
                3, 4 -> leU16(p.value).toLong()
                5, 6 -> leU32(p.value)
                else -> null
            } ?: return@let null
            com.example.usb.ptp.SonyValueCodecs.decodeMovieQuality(raw)
        }

        // Debug: raw focus/drive values for calibration
        val fRaw = props[0xD007] ?: props[0x5009]
        val dRaw = props[0xD2D6] ?: props[0x5013]
        if (fRaw != null || dRaw != null) {
            Log.d(TAG, "focusRaw=${fRaw?.value?.toHex()} driveRaw=${dRaw?.value?.toHex()} " +
                "focusMode=$focusMode focusArea=$focusArea driveMode=$driveMode")
        }

        val result = ParsedProps(iso, shutter, aperture, ev, wb, battery, focusMode, focusArea, driveMode, exposureMode, afStatus, movieFormat, movieQuality)
        Log.d(TAG, "decoded: iso=$iso shutter=$shutter ap=$aperture ev=$ev wb=$wb batt=$battery " +
            "fm=$focusMode fa=$focusArea dm=$driveMode mode=$exposureMode afStatus=$afStatus " +
            "movieFormat=$movieFormat movieQuality=$movieQuality")
        return result
    }

    private fun parseSonyDpd(blob: ByteArray): Map<Int, Prop>? {
        if (blob.size < 8) return null
        val r = Reader(blob)
        val count = r.u32()
        r.u32() // Sony header: count(u32) + 0(u32) padding; entries start at offset 8
        if (count <= 0 || count > 2000) {
            Log.w(TAG, "0x9209 unexpected count=$count (size=${blob.size})")
            return null
        }
        val out = LinkedHashMap<Int, Prop>()
        for (i in 0 until count) {
            if (r.remaining() < 6) {
                Log.w(TAG, "0x9209 truncated at property $i/$count")
                break
            }
            val code = r.u16()
            val type = r.u16()
            r.u8() // getSet
            r.u8() // isEnabled
            val defaultValue = readValue(r, type) ?: break
            val currentValue = readValue(r, type) ?: break
            out[code] = Prop(type, currentValue)

            // Form flag + optional range/enum (skip for display purposes).
            if (r.remaining() >= 1) {
                val form = r.u8()
                if (form == 0x01) { // range: min, max, step
                    readValue(r, type); readValue(r, type); readValue(r, type)
                } else if (form == 0x02) { // enum: uint16 count + values
                    if (r.remaining() >= 2) {
                        val n = r.u16()
                        for (j in 0 until n) {
                            if (readValue(r, type) == null) break
                        }
                    }
                }
            }
        }
        return out
    }

    private class Reader(val data: ByteArray) {
        var pos = 0
        fun remaining() = data.size - pos
        fun u8(): Int = data[pos++].toInt() and 0xFF
        fun u16(): Int {
            val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2
            return v
        }
        fun u32(): Int {
            val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8) or
                ((data[pos + 2].toInt() and 0xFF) shl 16) or ((data[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return v
        }
    }

    private fun readValue(r: Reader, type: Int): ByteArray? {
        val width = when (type) {
            1, 2 -> 1
            3, 4 -> 2
            5, 6 -> 4
            7, 8 -> 8
            else -> return null
        }
        if (r.remaining() < width) return null
        val bytes = ByteArray(width)
        System.arraycopy(r.data, r.pos, bytes, 0, width)
        r.pos += width
        return bytes
    }

    // ---------------------------------------------------------------- decoders

    private fun leU8(b: ByteArray): Int = b[0].toInt() and 0xFF
    private fun leU16(b: ByteArray): Int =
        (b[0].toInt() and 0xFF) or ((b[1].toInt() and 0xFF) shl 8)
    private fun leU32(b: ByteArray): Long =
        (b[0].toLong() and 0xFF) or ((b[1].toLong() and 0xFF) shl 8) or
            ((b[2].toLong() and 0xFF) shl 16) or ((b[3].toLong() and 0xFF) shl 24)

    private fun decodeIso(p: Prop): String? {
        if (p.type != 6 && p.type != 5) return null
        val v = leU32(p.value)
        return when {
            v == 0x00FFFFFFL -> "AUTO"
            v in 25..200000 -> v.toString()
            else -> null
        }
    }

    private fun decodeShutter(p: Prop): String? {
        val v = if (p.type == 6 || p.type == 5) leU32(p.value) else p.value.let { leU16(it).toLong() }
        if (v == 0L || v == 0xFFFFFFFFL || v == 0xFFFFL) return null
        val num = (v ushr 16).toInt() and 0xFFFF
        val den = (v and 0xFFFF).toInt()
        if (den == 0) return null
        return if (num == 1) "1/$den" else "${num}/$den"
    }

    private fun decodeAperture(p: Prop): String? {
        val v = if (p.type == 4 || p.type == 3) leU16(p.value).toLong() else leU32(p.value)
        if (v == 0L || v == 0xFFFFL) return null
        val f = v / 100.0
        return if (f in 0.8..64.0) "f/${"%.1f".format(f)}" else null
    }

    private fun decodeEv(p: Prop): String? {
        val raw = when (p.type) {
            1, 2 -> leU8(p.value).toLong()
            3, 4 -> leU16(p.value).toLong()
            else -> leU32(p.value)
        }
        // Standard ExposureBiasCompensation (0x5010) is EV × 1000, signed.
        val signed = if (raw >= 0x8000 && raw <= 0xFFFF) raw - 0x10000
        else if (raw > 0x7FFFFFFFL) raw - 0x100000000L
        else raw
        if (signed == 0L) return "0.0 EV"
        val ev = signed / 1000.0
        val sign = if (ev > 0) "+" else ""
        return if (ev in -6.0..6.0) "$sign${"%.1f".format(ev)} EV" else null
    }

    private fun decodeWb(p: Prop): String? {
        val v = if (p.type == 3 || p.type == 4) leU16(p.value) else leU32(p.value).toInt()
        // Standard PTP 0x5005 WhiteBalance codes (calibrated on A7R III: 2 = Auto).
        return when (v) {
            0x0001 -> "手动 (Manual)"
            0x0002 -> "自动 (Auto)"
            0x0003 -> "单按 (One-push)"
            0x0004 -> "日光 (Daylight)"
            0x0005 -> "荧光灯 (Fluorescent)"
            0x0006 -> "白炽灯 (Incandescent)"
            0x0007 -> "闪光灯 (Flash)"
            0x0008 -> "色温 (ColorTemp)"
            0x8000 -> "自动 (Auto)"
            else -> null
        }
    }

    private fun decodeFocusMode(p: Prop): com.example.data.models.FocusMode? {
        val v = if (p.type == 3 || p.type == 4) leU16(p.value) else leU32(p.value).toInt()
        // Sony/standard focus mode codes.
        return when (v) {
            0x0001 -> com.example.data.models.FocusMode.MF
            0x0002 -> com.example.data.models.FocusMode.AF_S
            0x0003 -> com.example.data.models.FocusMode.AF_C
            0x0004 -> com.example.data.models.FocusMode.AF_A
            0x0006 -> com.example.data.models.FocusMode.DMF
            else -> null
        }
    }

    private fun decodeFocusArea(p: Prop): com.example.data.models.FocusArea? {
        val v = if (p.type == 3 || p.type == 4) leU16(p.value) else leU32(p.value).toInt()
        // Calibrated on A7R III (0xD22C): 1 = 广域 (Wide).
        return when (v) {
            0x0001 -> com.example.data.models.FocusArea.WIDE
            0x0002 -> com.example.data.models.FocusArea.ZONE
            0x0003 -> com.example.data.models.FocusArea.CENTER
            0x0101 -> com.example.data.models.FocusArea.SPOT_S
            0x0102 -> com.example.data.models.FocusArea.SPOT_M
            0x0103 -> com.example.data.models.FocusArea.SPOT_L
            0x0104 -> com.example.data.models.FocusArea.TRACKING_SPOT_M
            0x0105 -> com.example.data.models.FocusArea.SPOT_M
            else -> null
        }
    }

    private fun decodeDriveMode(p: Prop): com.example.data.models.DriveMode? {
        val v = if (p.type == 3 || p.type == 4) leU16(p.value) else leU32(p.value).toInt()
        // 0x5013 StillCaptureMode values calibrated on A7R III physical dial.
        return when (v) {
            0x0001, 0x8001 -> com.example.data.models.DriveMode.SINGLE
            0x8010 -> com.example.data.models.DriveMode.CONT_HIGH_PLUS
            0x0002 -> com.example.data.models.DriveMode.CONT_HIGH
            0x8015 -> com.example.data.models.DriveMode.CONT_MID
            0x8012 -> com.example.data.models.DriveMode.CONT_LOW
            0x8005 -> com.example.data.models.DriveMode.SELF_TIMER_2S
            0x8004 -> com.example.data.models.DriveMode.SELF_TIMER_10S
            0x8537 -> com.example.data.models.DriveMode.CONT_BRACKET_03_5
            else -> null
        }
    }

    /** Standard PTP ExposureProgramMode (0x500E). */
    private fun decodeExposureMode(p: Prop): String? {
        val v = if (p.type == 3 || p.type == 4) leU16(p.value) else leU32(p.value).toInt()
        return when (v) {
            0x0001 -> "M 手动"
            0x0002 -> "P 程序自动"
            0x0003 -> "Av 光圈优先"
            0x0004 -> "Tv 快门优先"
            0x0005 -> "P 创意程序"
            0x0006 -> "运动"
            0x0007 -> "人像"
            0x0008 -> "风景"
            0x0009 -> "微距"
            0x0010 -> "日落"
            0x0011 -> "夜景"
            0x0012 -> "夜景人像"
            else -> null
        }
    }

    private fun decodeBattery(p: Prop, isIndicator: Boolean): Int? {
        val v = if (p.type == 1 || p.type == 2) leU8(p.value) else leU16(p.value)
        return if (isIndicator) {
            // 0xD20E battery indicator: 0..16 scale.
            if (v in 0..16) (v * 100 / 16).coerceIn(5, 100) else null
        } else {
            // 0xD218 battery level: direct percentage.
            if (v in 0..100) v else null
        }
    }

    private fun ByteArray.toHex(): String =
        take(8).joinToString(" ") { "%02x".format(it) } + if (size > 8) "…" else ""
}

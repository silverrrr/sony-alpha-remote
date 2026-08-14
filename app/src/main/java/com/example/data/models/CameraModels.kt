package com.example.data.models

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color

/**
 * Camera Parameter Options and State
 */
data class CameraState(
    val isConnected: Boolean = false,
    val isSimulatedMode: Boolean = true,
    val connectedModel: SonyCameraModel = SonyCameraModel.A7_IV,
    val connectionType: ConnectionType = ConnectionType.USB_PTP,
    
    // Core Exposure Parameters
    val iso: String = "400",
    val shutterSpeed: String = "1/250",
    val aperture: String = "f/2.8",
    val exposureCompensation: String = "0.0 EV",
    val whiteBalance: String = "Auto (5500K)",
    val exposureMode: String = "P",
    
    // Focus & Drive Parameters
    val focusMode: FocusMode = FocusMode.AF_C,
    val focusArea: FocusArea = FocusArea.TRACKING_SPOT_M,
    val driveMode: DriveMode = DriveMode.SINGLE,
    val pictureProfile: PictureProfile = PictureProfile.STYLE_STANDARD,
    
    // Focus status
    val isFocusLocked: Boolean = false,
    val focusStatusText: String = "",
    val focusPointX: Float = 0.5f, // 0.0 to 1.0 normalized
    val focusPointY: Float = 0.5f,
    val manualFocusDistance: Float = 2.5f, // meters
    val isEyeAfActive: Boolean = true,
    
    // Camera Status
    val batteryPercent: Int = 88,
    val sdCardRemainingShots: Int = 2450,
    val sdCardRemainingVideoMinutes: Int = 184,
    val temperatureStatus: TemperatureStatus = TemperatureStatus.NORMAL,
    val isRecordingVideo: Boolean = false,
    val videoRecordingSeconds: Int = 0,
    // Video recording parameters (PTP2 0xD219 MovieFormat / 0xD242 MovieQuality)
    val movieFormat: MovieFormat = MovieFormat.XAVC_S_4K,
    val movieQuality: MovieQuality = MovieQuality.P_24P_50M,
    
    // Live View overlays
    val showGrid: GridType = GridType.RULE_OF_THIRDS,
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_3_2,
    val showPeaking: Boolean = true,
    val peakingColor: PeakingColor = PeakingColor.RED,
    val showZebra: Boolean = false,
    val zebraThreshold: Int = 70, // %
    val showHistogram: Boolean = true,
    val liveViewScene: LiveViewScene = LiveViewScene.LANDSCAPE,

    // Real camera live view frame (null in simulation, or while no frame is ready)
    val liveViewFrame: Bitmap? = null,
    val liveViewStatus: String = "",

    // Real per-frame histogram computed from the live view frame (null in simulation).
    val liveHistogram: HistogramData? = null
)

enum class ConnectionType(val displayName: String) {
    USB_PTP("USB OTG (PC Remote / 电脑遥控)"),
    SIMULATED("模拟演示模式 (Simulated)")
}

enum class SonyCameraModel(
    val modelName: String,
    val sensorType: String,
    val megapixels: String,
    val mount: String
) {
    A7_IV("Sony Alpha 7 IV (ILCE-7M4)", "Full-Frame Exmor R CMOS", "33.0 MP", "E-Mount"),
    A7_III("Sony Alpha 7 III (ILCE-7M3)", "Full-Frame Exmor R CMOS", "24.2 MP", "E-Mount"),
    A7R_V("Sony Alpha 7R V (ILCE-7RM5)", "Full-Frame BSI CMOS", "61.0 MP", "E-Mount"),
    A7R_IV("Sony Alpha 7R IV (ILCE-7RM4)", "Full-Frame BSI CMOS", "61.0 MP", "E-Mount"),
    A7R_III("Sony Alpha 7R III (ILCE-7RM3)", "Full-Frame BSI CMOS", "42.4 MP", "E-Mount"),
    A7S_III("Sony Alpha 7S III (ILCE-7SM3)", "Full-Frame Exmor R CMOS", "12.1 MP", "E-Mount"),
    A7C("Sony Alpha 7C (ILCE-7C)", "Full-Frame Exmor R CMOS", "24.2 MP", "E-Mount"),
    A7C_II("Sony Alpha 7C II (ILCE-7CM2)", "Full-Frame Exmor R CMOS", "33.0 MP", "E-Mount"),
    A7CR("Sony Alpha 7CR (ILCE-7CR)", "Full-Frame BSI CMOS", "61.0 MP", "E-Mount"),
    A1("Sony Alpha 1 (ILCE-1)", "Full-Frame Stacked BSI CMOS", "50.1 MP", "E-Mount"),
    A9_III("Sony Alpha 9 III (ILCE-9M3)", "Full-Frame Global Shutter CMOS", "24.6 MP", "E-Mount"),
    A9_II("Sony Alpha 9 II (ILCE-9M2)", "Full-Frame Stacked CMOS", "24.2 MP", "E-Mount"),
    FX3("Sony Cinema Line FX3 (ILME-FX3)", "Full-Frame Exmor R CMOS", "12.1 MP", "E-Mount"),
    FX30("Sony Cinema Line FX30 (ILME-FX30)", "APS-C Exmor R CMOS", "26.0 MP", "E-Mount"),
    A6700("Sony Alpha 6700 (ILCE-6700)", "APS-C Exmor R CMOS", "26.0 MP", "E-Mount"),
    A6600("Sony Alpha 6600 (ILCE-6600)", "APS-C Exmor CMOS", "24.2 MP", "E-Mount"),
    A6400("Sony Alpha 6400 (ILCE-6400)", "APS-C Exmor CMOS", "24.2 MP", "E-Mount"),
    ZV_E10("Sony ZV-E10 II", "APS-C Exmor R CMOS", "26.0 MP", "E-Mount"),
    ZV_E1("Sony ZV-E1", "Full-Frame Exmor R CMOS", "12.1 MP", "E-Mount"),
    RX100_VII("Sony Cyber-shot RX100 VII (DSC-RX100M7)", "1.0-type Exmor RS CMOS", "20.1 MP", "Fixed Lens")
}

enum class FocusMode(val shortName: String, val fullName: String) {
    AF_S("AF-S", "单次自动对焦 (Single-shot AF)"),
    AF_A("AF-A", "全自动对焦 (Automatic AF)"),
    AF_C("AF-C", "连续自动对焦 (Continuous AF)"),
    DMF("DMF", "直接手动对焦 (Direct Manual Focus)"),
    MF("MF", "手动对焦 (Manual Focus)")
}

enum class FocusArea(val displayName: String) {
    WIDE("广域 (Wide)"),
    ZONE("区 (Zone)"),
    CENTER("中间 (Center)"),
    SPOT_S("自由点 S (Spot S)"),
    SPOT_M("自由点 M (Spot M)"),
    SPOT_L("自由点 L (Spot L)"),
    EXPAND_SPOT("扩展自由点 (Expand Flexible Spot)"),
    TRACKING_WIDE("跟踪: 广域 (Lock-On AF Wide)"),
    TRACKING_ZONE("跟踪: 区 (Lock-On AF Zone)"),
    TRACKING_CENTER("跟踪: 中间 (Lock-On AF Center)"),
    TRACKING_SPOT_S("跟踪: 自由点 S (Lock-On AF Spot S)"),
    TRACKING_SPOT_M("跟踪: 自由点 M (Lock-On AF Spot M)"),
    TRACKING_SPOT_L("跟踪: 自由点 L (Lock-On AF Spot L)")
}

enum class DriveMode(val displayName: String) {
    SINGLE("单张拍摄 (Single)"),
    CONT_HIGH_PLUS("连拍: Hi+ (10fps)"),
    CONT_HIGH("连拍: Hi (8fps)"),
    CONT_MID("连拍: Mid (6fps)"),
    CONT_LOW("连拍: Lo (3fps)"),
    SELF_TIMER_2S("自拍定时: 2s"),
    SELF_TIMER_5S("自拍定时: 5s"),
    SELF_TIMER_10S("自拍定时: 10s"),
    TIMELAPSE("延时拍摄 (Timelapse)"),
    // ---- Continuous Bracketing (0.3~3.0 EV, 2/3/5/7/9 images) ----
    CONT_BRACKET_03_2P("连拍包围 0.3EV 2张 +"),
    CONT_BRACKET_03_2M("连拍包围 0.3EV 2张 -"),
    CONT_BRACKET_03_3("连拍包围 0.3EV 3张"),
    CONT_BRACKET_03_5("连拍包围 0.3EV 5张"),
    CONT_BRACKET_03_7("连拍包围 0.3EV 7张"),
    CONT_BRACKET_03_9("连拍包围 0.3EV 9张"),
    CONT_BRACKET_05_2P("连拍包围 0.5EV 2张 +"),
    CONT_BRACKET_05_2M("连拍包围 0.5EV 2张 -"),
    CONT_BRACKET_05_3("连拍包围 0.5EV 3张"),
    CONT_BRACKET_05_5("连拍包围 0.5EV 5张"),
    CONT_BRACKET_05_7("连拍包围 0.5EV 7张"),
    CONT_BRACKET_05_9("连拍包围 0.5EV 9张"),
    CONT_BRACKET_07_2P("连拍包围 0.7EV 2张 +"),
    CONT_BRACKET_07_2M("连拍包围 0.7EV 2张 -"),
    CONT_BRACKET_07_3("连拍包围 0.7EV 3张"),
    CONT_BRACKET_07_5("连拍包围 0.7EV 5张"),
    CONT_BRACKET_07_7("连拍包围 0.7EV 7张"),
    CONT_BRACKET_07_9("连拍包围 0.7EV 9张"),
    CONT_BRACKET_10_2P("连拍包围 1.0EV 2张 +"),
    CONT_BRACKET_10_2M("连拍包围 1.0EV 2张 -"),
    CONT_BRACKET_10_3("连拍包围 1.0EV 3张"),
    CONT_BRACKET_10_5("连拍包围 1.0EV 5张"),
    CONT_BRACKET_10_7("连拍包围 1.0EV 7张"),
    CONT_BRACKET_10_9("连拍包围 1.0EV 9张"),
    CONT_BRACKET_20_2P("连拍包围 2.0EV 2张 +"),
    CONT_BRACKET_20_2M("连拍包围 2.0EV 2张 -"),
    CONT_BRACKET_20_3("连拍包围 2.0EV 3张"),
    CONT_BRACKET_20_5("连拍包围 2.0EV 5张"),
    CONT_BRACKET_30_2P("连拍包围 3.0EV 2张 +"),
    CONT_BRACKET_30_2M("连拍包围 3.0EV 2张 -"),
    CONT_BRACKET_30_3("连拍包围 3.0EV 3张"),
    CONT_BRACKET_30_5("连拍包围 3.0EV 5张"),
    // ---- Single Bracketing ----
    SINGLE_BRACKET_03_3("单张包围 0.3EV 3张"),
    SINGLE_BRACKET_03_5("单张包围 0.3EV 5张"),
    SINGLE_BRACKET_05_3("单张包围 0.5EV 3张"),
    SINGLE_BRACKET_05_5("单张包围 0.5EV 5张"),
    SINGLE_BRACKET_07_3("单张包围 0.7EV 3张"),
    SINGLE_BRACKET_07_5("单张包围 0.7EV 5张"),
    SINGLE_BRACKET_10_3("单张包围 1.0EV 3张"),
    SINGLE_BRACKET_10_5("单张包围 1.0EV 5张"),
    SINGLE_BRACKET_20_3("单张包围 2.0EV 3张"),
    SINGLE_BRACKET_20_5("单张包围 2.0EV 5张"),
    // ---- WB / DRO Bracket ----
    WB_BRACKET_LO("白平衡包围: 低"),
    WB_BRACKET_HI("白平衡包围: 高"),
    DRO_BRACKET_LO("DRO 包围: 低"),
    DRO_BRACKET_HI("DRO 包围: 高")
}

/**
 * Picture-appearance options, rebuilt to Sony's official protocol values:
 *  - Picture Effects (protocol-2, 0xD21B): Toy Camera / Pop Color / Posterization / Retro ...
 *  - Picture Profile  (0xD23F): PP1..PP10
 *  - Creative Style   (0xD240): Standard / Vivid / Portrait / Landscape / Sunset / B/W ...
 *
 * [propertyCode] is the PTP property to write (via SDIOSetExtDevicePropValue),
 * [value] the UINT8 value to send, [category] groups them for the UI.
 */
enum class PictureProfile(
    val displayName: String,
    val category: String,
    val propertyCode: Int,
    val value: Int
) {
    // ---- Picture Effects (PTP2, 0xD21B) ----
    FX_OFF("效果: 关", "Picture Effect", 0xD21B, 0x8000),
    FX_TOY_NORMAL("玩具相机 标准", "Picture Effect", 0xD21B, 0x8001),
    FX_TOY_COOL("玩具相机 冷色", "Picture Effect", 0xD21B, 0x8002),
    FX_TOY_WARM("玩具相机 暖色", "Picture Effect", 0xD21B, 0x8003),
    FX_POP_COLOR("流行色", "Picture Effect", 0xD21B, 0x8010),
    FX_POSTER_BW("海报化 黑白", "Picture Effect", 0xD21B, 0x8020),
    FX_POSTER_COLOR("海报化 彩色", "Picture Effect", 0xD21B, 0x8021),
    FX_RETRO("复古照片", "Picture Effect", 0xD21B, 0x8030),
    FX_SOFT_HIGHKEY("柔和高调", "Picture Effect", 0xD21B, 0x8040),
    FX_PARTIAL_RED("局部彩色 红", "Picture Effect", 0xD21B, 0x8050),
    FX_PARTIAL_GREEN("局部彩色 绿", "Picture Effect", 0xD21B, 0x8051),
    FX_PARTIAL_BLUE("局部彩色 蓝", "Picture Effect", 0xD21B, 0x8052),
    FX_PARTIAL_YELLOW("局部彩色 黄", "Picture Effect", 0xD21B, 0x8053),
    FX_HIGH_CONTRAST_MONO("高对比度单色", "Picture Effect", 0xD21B, 0x8060),
    FX_RICH_TONE_MONO("丰富色调单色", "Picture Effect", 0xD21B, 0x8090),
    // ---- Picture Profile (0xD23F, PP1..PP10) ----
    PP_OFF("PP: 关", "Picture Profile", 0xD23F, 0x00),
    PP1("PP1", "Picture Profile", 0xD23F, 0x01),
    PP2("PP2", "Picture Profile", 0xD23F, 0x02),
    PP3("PP3", "Picture Profile", 0xD23F, 0x03),
    PP4("PP4", "Picture Profile", 0xD23F, 0x04),
    PP5("PP5", "Picture Profile", 0xD23F, 0x05),
    PP6("PP6", "Picture Profile", 0xD23F, 0x06),
    PP7("PP7", "Picture Profile", 0xD23F, 0x07),
    PP8("PP8", "Picture Profile", 0xD23F, 0x08),
    PP9("PP9", "Picture Profile", 0xD23F, 0x09),
    PP10("PP10", "Picture Profile", 0xD23F, 0x0A),
    // ---- Creative Style (0xD240, classic style) ----
    STYLE_STANDARD("创意外观: 标准", "Creative Style", 0xD240, 0x01),
    STYLE_VIVID("创意外观: 鲜艳", "Creative Style", 0xD240, 0x02),
    STYLE_PORTRAIT("创意外观: 人像", "Creative Style", 0xD240, 0x03),
    STYLE_LANDSCAPE("创意外观: 风光", "Creative Style", 0xD240, 0x04),
    STYLE_SUNSET("创意外观: 日落", "Creative Style", 0xD240, 0x05),
    STYLE_BW("创意外观: 黑白", "Creative Style", 0xD240, 0x06),
    STYLE_LIGHT("创意外观: 明亮", "Creative Style", 0xD240, 0x07),
    STYLE_NEUTRAL("创意外观: 中性", "Creative Style", 0xD240, 0x08),
    STYLE_CLEAR("创意外观: 清澈", "Creative Style", 0xD240, 0x09),
    STYLE_DEEP("创意外观: 深邃", "Creative Style", 0xD240, 0x0A),
    STYLE_SEPIA("创意外观: 怀旧", "Creative Style", 0xD240, 0x0D)
}

/**
 * Movie file format for video recording, written via SDIOSetExtDevicePropValue (0x9205)
 * to property 0xD219. Values mirror the official PTP2 DevicePropItemList.h MovieFormat[].
 */
enum class MovieFormat(val displayName: String, val propertyCode: Int, val value: Int) {
    AVCHD("AVCHD", 0xD219, 0x03),
    XAVC_S_4K("XAVC S 4K", 0xD219, 0x08),
    XAVC_S_HD("XAVC S HD", 0xD219, 0x09)
}

/**
 * Movie recording quality (resolution / frame rate / bit rate), written via
 * SDIOSetExtDevicePropValue (0x9205) to property 0xD242. Values mirror the official
 * PTP2 DevicePropItemList.h MovieQuality[].
 */
enum class MovieQuality(val displayName: String, val propertyCode: Int, val value: Int) {
    P_60P_50M("60p 50M", 0xD242, 0x0001),
    P_30P_50M("30p 50M", 0xD242, 0x0002),
    P_24P_50M("24p 50M", 0xD242, 0x0003),
    P_60I_24M("60i 24M", 0xD242, 0x0006),
    P_60I_17M("60i 17M", 0xD242, 0x0008),
    P_60P_25M("60p 25M", 0xD242, 0x0018),
    P_30P_16M("30p 16M", 0xD242, 0x001A),
    P_120P_100M("120p 100M", 0xD242, 0x001C),
    P_120P_60M("120p 60M", 0xD242, 0x001E),
    P_30P_100M("30p 100M", 0xD242, 0x0020),
    P_24P_100M("24p 100M", 0xD242, 0x0022),
    P_30P_60M("30p 60M", 0xD242, 0x0023),
    P_24P_60M("24p 60M", 0xD242, 0x0024)
}

enum class GridType(val displayName: String) {
    OFF("关闭"),
    RULE_OF_THIRDS("三分构图线 (3x3)"),
    GOLDEN_RATIO("黄金分割线"),
    CROSSHAIR("中心十字")
}

enum class AspectRatioMode(val ratio: Float, val label: String) {
    RATIO_3_2(3f / 2f, "3:2 (原生)"),
    RATIO_16_9(16f / 9f, "16:9 (视频)"),
    RATIO_1_1(1f / 1f, "1:1 (正方形)"),
    RATIO_235_1(2.35f, "2.35:1 (宽银幕)")
}

enum class PeakingColor(val color: Color, val label: String) {
    RED(Color(0xFFFF3333), "红色"),
    YELLOW(Color(0xFFFFCC00), "黄色"),
    WHITE(Color(0xFFFFFFFF), "白色"),
    CYAN(Color(0xFF00E5FF), "青色")
}

enum class TemperatureStatus(val label: String) {
    NORMAL("正常"),
    WARM("稍微升温"),
    HOT("高温警告")
}

enum class LiveViewScene(val label: String, val imageResName: String) {
    LANDSCAPE("风光落日 (Sunset Landscape)", "liveview_landscape_1786415393307"),
    PORTRAIT("人像模特 (Studio Portrait)", "liveview_portrait_1786415414878")
}

/**
 * Real per-frame histogram computed from the live-view frame (256 levels per channel).
 * [lumCounts]/[redCounts]/[greenCounts]/[blueCounts] hold the number of pixels at each
 * level 0..255. Used by HistogramView to draw the actual luminance/color distribution.
 */
data class HistogramData(
    val lumCounts: IntArray,
    val redCounts: IntArray,
    val greenCounts: IntArray,
    val blueCounts: IntArray,
    val sampleCount: Int
) {
    val maxCount: Int get() = maxOf(
        lumCounts.maxOrNull() ?: 1,
        redCounts.maxOrNull() ?: 1,
        greenCounts.maxOrNull() ?: 1,
        blueCounts.maxOrNull() ?: 1
    ).coerceAtLeast(1)

    companion object {
        const val LEVELS = 256

        fun empty(): HistogramData = HistogramData(
            IntArray(LEVELS), IntArray(LEVELS), IntArray(LEVELS), IntArray(LEVELS), 0
        )
    }
}

/**
 * EXIF info for captured media item
 */
data class MediaExifInfo(
    val cameraModel: String,
    val lensModel: String,
    val iso: String,
    val aperture: String,
    val shutterSpeed: String,
    val focalLength: String,
    val timestamp: String,
    val resolution: String,
    val fileSizeBytes: Long,
    val isRaw: Boolean
)

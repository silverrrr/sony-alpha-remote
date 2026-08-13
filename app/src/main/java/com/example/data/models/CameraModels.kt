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
    val pictureProfile: PictureProfile = PictureProfile.CREATIVE_LOOK_ST,
    
    // Focus status
    val isFocusLocked: Boolean = false,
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
    val liveViewStatus: String = ""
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
    TRACKING_SPOT_M("跟踪: 自由点 M (Tracking Spot M)")
}

enum class DriveMode(val displayName: String) {
    SINGLE("单张拍摄 (Single)"),
    CONT_HIGH_PLUS("连拍: Hi+ (10fps)"),
    CONT_HIGH("连拍: Hi (8fps)"),
    CONT_MID("连拍: Mid (6fps)"),
    CONT_LOW("连拍: Lo (3fps)"),
    SELF_TIMER_2S("自拍定时: 2s"),
    SELF_TIMER_10S("自拍定时: 10s"),
    BRACKETING("曝光包围 (Bracketing)")
}

enum class PictureProfile(val displayName: String, val category: String) {
    CREATIVE_LOOK_ST("ST (Standard)", "Creative Look"),
    CREATIVE_LOOK_PT("PT (Portrait)", "Creative Look"),
    CREATIVE_LOOK_VV("VV (Vivid)", "Creative Look"),
    CREATIVE_LOOK_FL("FL (Film Like)", "Creative Look"),
    CREATIVE_LOOK_IN("IN (Instant)", "Creative Look"),
    CREATIVE_LOOK_BW("BW (B&W)", "Creative Look"),
    S_LOG3("S-Log3 / S-Gamut3.Cine", "Picture Profile (PP11)"),
    S_CINETONE("S-Cinetone", "Picture Profile (PP11)"),
    HLG("HLG3 (BT.2020)", "Picture Profile (PP10)")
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

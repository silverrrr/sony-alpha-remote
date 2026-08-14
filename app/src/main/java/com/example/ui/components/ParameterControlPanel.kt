package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.models.CameraState
import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.MovieFormat
import com.example.data.models.MovieQuality
import com.example.data.models.PictureProfile
import com.example.ui.theme.CameraBorderDark
import com.example.ui.theme.CameraSurfaceDark
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class ActiveParameter {
    NONE, ISO, SHUTTER, APERTURE, EV, WB, FOCUS_MODE, FOCUS_AREA, DRIVE_MODE, PICTURE_PROFILE, MOVIE_FORMAT, MOVIE_QUALITY
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParameterControlPanel(
    state: CameraState,
    onUpdateIso: (String) -> Unit,
    onUpdateShutter: (String) -> Unit,
    onUpdateAperture: (String) -> Unit,
    onUpdateEv: (String) -> Unit,
    onUpdateWb: (String) -> Unit,
    onUpdateFocusMode: (FocusMode) -> Unit,
    onUpdateFocusArea: (FocusArea) -> Unit,
    onUpdateDriveMode: (DriveMode) -> Unit,
    onUpdatePictureProfile: (PictureProfile) -> Unit,
    onUpdateMovieFormat: (MovieFormat) -> Unit = {},
    onUpdateMovieQuality: (MovieQuality) -> Unit = {},
    modifier: Modifier = Modifier,
    /** When true (landscape overlay style) the panel uses a translucent background so the
     *  live-view behind it shows through. */
    translucent: Boolean = false
) {
    var activeParam by remember { mutableStateOf(ActiveParameter.NONE) }

    val isoOptions = listOf("AUTO", "50", "100", "200", "400", "800", "1600", "3200", "6400", "12800", "25600", "51200")
    val shutterOptions = listOf("1/8000", "1/4000", "1/2000", "1/1000", "1/500", "1/250", "1/125", "1/60", "1/30", "1/15", "1/4", "1\"", "2\"", "5\"", "BULB")
    val apertureOptions = listOf("f/1.2", "f/1.4", "f/1.8", "f/2.0", "f/2.8", "f/4.0", "f/5.6", "f/8.0", "f/11", "f/16", "f/22")
    val evOptions = listOf("-3.0 EV", "-2.0 EV", "-1.0 EV", "-0.7 EV", "-0.3 EV", "0.0 EV", "+0.3 EV", "+0.7 EV", "+1.0 EV", "+2.0 EV", "+3.0 EV")
    val wbOptions = listOf("Auto (5500K)", "Daylight (5200K)", "Shade (7000K)", "Cloudy (6000K)", "Tungsten (3200K)", "Fluorescent", "Flash (5400K)", "Custom 4500K", "Custom 6500K")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (translucent) Color(0x6616161A) else CameraSurfaceDark)
            .border(1.dp, CameraBorderDark.copy(alpha = if (translucent) 0.35f else 1f))
            .padding(vertical = 8.dp)
    ) {
        // Main Quick Dial Row
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                ParamBadge(
                    label = "ISO",
                    value = state.iso,
                    isSelected = activeParam == ActiveParameter.ISO,
                    onClick = { activeParam = if (activeParam == ActiveParameter.ISO) ActiveParameter.NONE else ActiveParameter.ISO }
                )
            }
            item {
                ParamBadge(
                    label = "快门",
                    value = state.shutterSpeed,
                    isSelected = activeParam == ActiveParameter.SHUTTER,
                    onClick = { activeParam = if (activeParam == ActiveParameter.SHUTTER) ActiveParameter.NONE else ActiveParameter.SHUTTER }
                )
            }
            item {
                ParamBadge(
                    label = "光圈",
                    value = state.aperture,
                    isSelected = activeParam == ActiveParameter.APERTURE,
                    onClick = { activeParam = if (activeParam == ActiveParameter.APERTURE) ActiveParameter.NONE else ActiveParameter.APERTURE }
                )
            }
            item {
                ParamBadge(
                    label = "EV 曝光",
                    value = state.exposureCompensation,
                    isSelected = activeParam == ActiveParameter.EV,
                    onClick = { activeParam = if (activeParam == ActiveParameter.EV) ActiveParameter.NONE else ActiveParameter.EV }
                )
            }
            item {
                ParamBadge(
                    label = "白平衡",
                    value = state.whiteBalance.substringBefore(" "),
                    isSelected = activeParam == ActiveParameter.WB,
                    onClick = { activeParam = if (activeParam == ActiveParameter.WB) ActiveParameter.NONE else ActiveParameter.WB }
                )
            }
            item {
                ParamBadge(
                    label = "对焦",
                    value = state.focusMode.shortName,
                    isSelected = activeParam == ActiveParameter.FOCUS_MODE,
                    onClick = { activeParam = if (activeParam == ActiveParameter.FOCUS_MODE) ActiveParameter.NONE else ActiveParameter.FOCUS_MODE }
                )
            }
            item {
                ParamBadge(
                    label = "区域",
                    value = state.focusArea.displayName.substringBefore(" "),
                    isSelected = activeParam == ActiveParameter.FOCUS_AREA,
                    onClick = { activeParam = if (activeParam == ActiveParameter.FOCUS_AREA) ActiveParameter.NONE else ActiveParameter.FOCUS_AREA }
                )
            }
            item {
                ParamBadge(
                    label = "驱动",
                    value = state.driveMode.displayName.substringBefore(" "),
                    isSelected = activeParam == ActiveParameter.DRIVE_MODE,
                    onClick = { activeParam = if (activeParam == ActiveParameter.DRIVE_MODE) ActiveParameter.NONE else ActiveParameter.DRIVE_MODE }
                )
            }
            item {
                ParamBadge(
                    label = "外观/PP",
                    value = state.pictureProfile.displayName.substringBefore(" "),
                    isSelected = activeParam == ActiveParameter.PICTURE_PROFILE,
                    onClick = { activeParam = if (activeParam == ActiveParameter.PICTURE_PROFILE) ActiveParameter.NONE else ActiveParameter.PICTURE_PROFILE }
                )
            }
            item {
                ParamBadge(
                    label = "视频格式",
                    value = state.movieFormat.displayName,
                    isSelected = activeParam == ActiveParameter.MOVIE_FORMAT,
                    onClick = { activeParam = if (activeParam == ActiveParameter.MOVIE_FORMAT) ActiveParameter.NONE else ActiveParameter.MOVIE_FORMAT }
                )
            }
            item {
                ParamBadge(
                    label = "视频画质",
                    value = state.movieQuality.displayName,
                    isSelected = activeParam == ActiveParameter.MOVIE_QUALITY,
                    onClick = { activeParam = if (activeParam == ActiveParameter.MOVIE_QUALITY) ActiveParameter.NONE else ActiveParameter.MOVIE_QUALITY }
                )
            }
        }

        // Inline Expandable Value Picker
        AnimatedVisibility(visible = activeParam != ActiveParameter.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, start = 8.dp, end = 8.dp)
                    .background(CameraSurfaceElevated, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (activeParam) {
                            ActiveParameter.ISO -> "选择感光度 (ISO)"
                            ActiveParameter.SHUTTER -> "选择快门速度 (Shutter)"
                            ActiveParameter.APERTURE -> "选择镜头光圈 (Aperture)"
                            ActiveParameter.EV -> "曝光补偿 (Exposure Comp)"
                            ActiveParameter.WB -> "白平衡模式 (White Balance)"
                            ActiveParameter.FOCUS_MODE -> "对焦模式 (Focus Mode)"
                            ActiveParameter.FOCUS_AREA -> "对焦区域 (Focus Area)"
                            ActiveParameter.DRIVE_MODE -> "驱动/连拍模式 (Drive Mode)"
                            ActiveParameter.PICTURE_PROFILE -> "色彩外观 / 图片配置文件 (PP)"
                            ActiveParameter.MOVIE_FORMAT -> "视频录制格式 (Movie Format)"
                            ActiveParameter.MOVIE_QUALITY -> "视频录制画质 (Movie Quality)"
                            ActiveParameter.NONE -> ""
                        },
                        color = SonyOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "关闭 ✕",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { activeParam = ActiveParameter.NONE }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Scrollable Option Items
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (activeParam) {
                        ActiveParameter.ISO -> {
                            items(isoOptions) { item ->
                                OptionPill(text = item, isSelected = state.iso == item) {
                                    onUpdateIso(item)
                                }
                            }
                        }
                        ActiveParameter.SHUTTER -> {
                            items(shutterOptions) { item ->
                                OptionPill(text = item, isSelected = state.shutterSpeed == item) {
                                    onUpdateShutter(item)
                                }
                            }
                        }
                        ActiveParameter.APERTURE -> {
                            items(apertureOptions) { item ->
                                OptionPill(text = item, isSelected = state.aperture == item) {
                                    onUpdateAperture(item)
                                }
                            }
                        }
                        ActiveParameter.EV -> {
                            items(evOptions) { item ->
                                OptionPill(text = item, isSelected = state.exposureCompensation == item) {
                                    onUpdateEv(item)
                                }
                            }
                        }
                        ActiveParameter.WB -> {
                            items(wbOptions) { item ->
                                OptionPill(text = item, isSelected = state.whiteBalance == item) {
                                    onUpdateWb(item)
                                }
                            }
                        }
                        ActiveParameter.FOCUS_MODE -> {
                            items(FocusMode.entries.toTypedArray()) { item ->
                                OptionPill(text = item.shortName, isSelected = state.focusMode == item) {
                                    onUpdateFocusMode(item)
                                }
                            }
                        }
                        ActiveParameter.FOCUS_AREA -> {
                            items(FocusArea.entries.toTypedArray()) { item ->
                                OptionPill(text = item.displayName, isSelected = state.focusArea == item) {
                                    onUpdateFocusArea(item)
                                }
                            }
                        }
                        ActiveParameter.DRIVE_MODE -> {
                            items(DriveMode.entries.toTypedArray()) { item ->
                                OptionPill(text = item.displayName, isSelected = state.driveMode == item) {
                                    onUpdateDriveMode(item)
                                }
                            }
                        }
                        ActiveParameter.PICTURE_PROFILE -> {
                            items(PictureProfile.entries.toTypedArray()) { item ->
                                OptionPill(text = item.displayName, isSelected = state.pictureProfile == item) {
                                    onUpdatePictureProfile(item)
                                }
                            }
                        }
                        ActiveParameter.MOVIE_FORMAT -> {
                            items(MovieFormat.entries.toTypedArray()) { item ->
                                OptionPill(text = item.displayName, isSelected = state.movieFormat == item) {
                                    onUpdateMovieFormat(item)
                                }
                            }
                        }
                        ActiveParameter.MOVIE_QUALITY -> {
                            items(MovieQuality.entries.toTypedArray()) { item ->
                                OptionPill(text = item.displayName, isSelected = state.movieQuality == item) {
                                    onUpdateMovieQuality(item)
                                }
                            }
                        }
                        ActiveParameter.NONE -> {}
                    }
                }
            }
        }
    }
}

@Composable
fun ParamBadge(
    label: String,
    value: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) SonyOrange else CameraSurfaceElevated)
            .border(1.dp, if (isSelected) SonyOrange else CameraBorderDark, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = if (isSelected) Color.White else TextMuted,
                fontWeight = FontWeight.Normal
            )
            Text(
                text = value,
                fontSize = 13.sp,
                color = if (isSelected) Color.White else TextPrimary,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun OptionPill(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) SonyOrange else CameraSurfaceDark)
            .border(1.dp, if (isSelected) SonyOrange else CameraBorderDark, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (isSelected) Color.White else TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace
        )
    }
}

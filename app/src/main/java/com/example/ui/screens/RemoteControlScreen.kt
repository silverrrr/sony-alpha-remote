package com.example.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CropRotate
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.AspectRatioMode
import com.example.data.models.CameraState
import com.example.data.models.DriveMode
import com.example.data.models.FocusArea
import com.example.data.models.FocusMode
import com.example.data.models.GridType
import com.example.data.models.LiveViewScene
import com.example.data.models.MovieFormat
import com.example.data.models.MovieQuality
import com.example.data.models.PeakingColor
import com.example.data.models.PictureProfile
import com.example.ui.theme.CameraBorderDark
import com.example.ui.theme.CameraSurfaceDark
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RemoteControlScreen(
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
    onTouchFocus: (Float, Float) -> Unit,
    onManualFocusNudge: (Float) -> Unit,
    onTriggerShutter: () -> Unit,
    onToggleVideoRecord: () -> Unit,
    onToggleGrid: (GridType) -> Unit,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onTogglePeaking: (Boolean) -> Unit,
    onSetPeakingColor: (PeakingColor) -> Unit,
    onToggleZebra: (Boolean) -> Unit,
    onToggleHistogram: (Boolean) -> Unit,
    onSetScene: (LiveViewScene) -> Unit,
    onOpenGallery: () -> Unit,
    liveViewFrame: android.graphics.Bitmap? = null,
    liveViewStatus: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // 0: Auto/Sensor, 1: Forced Landscape, 2: Forced Portrait
    var orientationMode by remember { mutableIntStateOf(0) }

    fun toggleOrientation() {
        orientationMode = (orientationMode + 1) % 3
        activity?.requestedOrientation = when (orientationMode) {
            1 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val orientationLabel = when (orientationMode) {
        1 -> "横屏"
        2 -> "竖屏"
        else -> "自动"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CameraSurfaceDark)
    ) {
        val isWide = isLandscape || maxWidth > maxHeight

        if (isWide) {
            // Landscape Wide Layout: full-bleed live view as backdrop, with translucent
            // "glass" panels floating on top (top toolbar + right control column).
            Box(modifier = Modifier.fillMaxSize()) {
                // ----- Full-screen live view backdrop -----
                Box(modifier = Modifier.fillMaxSize()) {
                    LiveViewMonitor(
                        state = state,
                        onTouchFocus = onTouchFocus,
                        modifier = Modifier.fillMaxSize(),
                        frame = liveViewFrame,
                        liveViewStatus = liveViewStatus
                    )
                }

                // ----- Top translucent toolbar -----
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color(0x6616161A))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            ToolChip(
                                icon = Icons.Default.ScreenRotation,
                                label = "旋转: $orientationLabel",
                                isActive = orientationMode != 0,
                                onClick = { toggleOrientation() }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.GridOn,
                                label = state.showGrid.displayName,
                                isActive = state.showGrid != GridType.OFF,
                                onClick = {
                                    val next = when (state.showGrid) {
                                        GridType.OFF -> GridType.RULE_OF_THIRDS
                                        GridType.RULE_OF_THIRDS -> GridType.GOLDEN_RATIO
                                        GridType.GOLDEN_RATIO -> GridType.CROSSHAIR
                                        GridType.CROSSHAIR -> GridType.OFF
                                    }
                                    onToggleGrid(next)
                                }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.Visibility,
                                label = if (state.showPeaking) "峰值: ${state.peakingColor.label}" else "峰值: 关",
                                isActive = state.showPeaking,
                                onClick = {
                                    if (!state.showPeaking) {
                                        onTogglePeaking(true)
                                    } else {
                                        val nextColor = when (state.peakingColor) {
                                            PeakingColor.RED -> PeakingColor.YELLOW
                                            PeakingColor.YELLOW -> PeakingColor.CYAN
                                            PeakingColor.CYAN -> PeakingColor.WHITE
                                            PeakingColor.WHITE -> {
                                                onTogglePeaking(false)
                                                PeakingColor.RED
                                            }
                                        }
                                        onSetPeakingColor(nextColor)
                                    }
                                }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.AspectRatio,
                                label = state.aspectRatio.label,
                                isActive = true,
                                onClick = {
                                    val nextRatio = when (state.aspectRatio) {
                                        AspectRatioMode.RATIO_3_2 -> AspectRatioMode.RATIO_16_9
                                        AspectRatioMode.RATIO_16_9 -> AspectRatioMode.RATIO_1_1
                                        AspectRatioMode.RATIO_1_1 -> AspectRatioMode.RATIO_235_1
                                        AspectRatioMode.RATIO_235_1 -> AspectRatioMode.RATIO_3_2
                                    }
                                    onSetAspectRatio(nextRatio)
                                }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.Tune,
                                label = if (state.showZebra) "斑马线: 70%" else "斑马线: 关",
                                isActive = state.showZebra,
                                onClick = { onToggleZebra(!state.showZebra) }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.ShowChart,
                                label = if (state.showHistogram) "直方图: 开" else "直方图: 关",
                                isActive = state.showHistogram,
                                onClick = { onToggleHistogram(!state.showHistogram) }
                            )
                        }
                        item {
                            ToolChip(
                                icon = Icons.Default.Image,
                                label = state.liveViewScene.label.substringBefore(" "),
                                isActive = true,
                                onClick = {
                                    val nextScene = if (state.liveViewScene == LiveViewScene.LANDSCAPE) LiveViewScene.PORTRAIT else LiveViewScene.LANDSCAPE
                                    onSetScene(nextScene)
                                }
                            )
                        }
                    }
                }

                // ----- Right translucent glass control column (floating over live view) -----
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(top = 52.dp, bottom = 52.dp, end = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x5516161A))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .width(180.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ParameterControlPanel(
                        state = state,
                        onUpdateIso = onUpdateIso,
                        onUpdateShutter = onUpdateShutter,
                        onUpdateAperture = onUpdateAperture,
                        onUpdateEv = onUpdateEv,
                        onUpdateWb = onUpdateWb,
                        onUpdateFocusMode = onUpdateFocusMode,
                        onUpdateFocusArea = onUpdateFocusArea,
                        onUpdateDriveMode = onUpdateDriveMode,
                        onUpdatePictureProfile = onUpdatePictureProfile,
                        onUpdateMovieFormat = onUpdateMovieFormat,
                        onUpdateMovieQuality = onUpdateMovieQuality,
                        modifier = Modifier.weight(1f, fill = false),
                        translucent = true
                    )

                    ShutterAndFocusBar(
                        state = state,
                        onTriggerShutter = onTriggerShutter,
                        onToggleVideoRecord = onToggleVideoRecord,
                        onManualFocusNudge = onManualFocusNudge,
                        onOpenGallery = onOpenGallery,
                        translucent = true
                    )
                }
            }
        } else {
            // Portrait Standard Layout
            Column(modifier = Modifier.fillMaxSize()) {
                // Upper Quick Overlay Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CameraSurfaceDark)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Rotation Toggle Button
                        item {
                            ToolChip(
                                icon = Icons.Default.ScreenRotation,
                                label = "旋转: $orientationLabel",
                                isActive = orientationMode != 0,
                                onClick = { toggleOrientation() }
                            )
                        }

                        // Grid Toggle
                        item {
                            ToolChip(
                                icon = Icons.Default.GridOn,
                                label = state.showGrid.displayName,
                                isActive = state.showGrid != GridType.OFF,
                                onClick = {
                                    val next = when (state.showGrid) {
                                        GridType.OFF -> GridType.RULE_OF_THIRDS
                                        GridType.RULE_OF_THIRDS -> GridType.GOLDEN_RATIO
                                        GridType.GOLDEN_RATIO -> GridType.CROSSHAIR
                                        GridType.CROSSHAIR -> GridType.OFF
                                    }
                                    onToggleGrid(next)
                                }
                            )
                        }

                        // Peaking Toggle
                        item {
                            ToolChip(
                                icon = Icons.Default.Visibility,
                                label = if (state.showPeaking) "峰值: ${state.peakingColor.label}" else "峰值: 关",
                                isActive = state.showPeaking,
                                onClick = {
                                    if (!state.showPeaking) {
                                        onTogglePeaking(true)
                                    } else {
                                        val nextColor = when (state.peakingColor) {
                                            PeakingColor.RED -> PeakingColor.YELLOW
                                            PeakingColor.YELLOW -> PeakingColor.CYAN
                                            PeakingColor.CYAN -> PeakingColor.WHITE
                                            PeakingColor.WHITE -> {
                                                onTogglePeaking(false)
                                                PeakingColor.RED
                                            }
                                        }
                                        onSetPeakingColor(nextColor)
                                    }
                                }
                            )
                        }

                        // Aspect Ratio
                        item {
                            ToolChip(
                                icon = Icons.Default.AspectRatio,
                                label = state.aspectRatio.label,
                                isActive = true,
                                onClick = {
                                    val nextRatio = when (state.aspectRatio) {
                                        AspectRatioMode.RATIO_3_2 -> AspectRatioMode.RATIO_16_9
                                        AspectRatioMode.RATIO_16_9 -> AspectRatioMode.RATIO_1_1
                                        AspectRatioMode.RATIO_1_1 -> AspectRatioMode.RATIO_235_1
                                        AspectRatioMode.RATIO_235_1 -> AspectRatioMode.RATIO_3_2
                                    }
                                    onSetAspectRatio(nextRatio)
                                }
                            )
                        }

                        // Zebra Toggle
                        item {
                            ToolChip(
                                icon = Icons.Default.Tune,
                                label = if (state.showZebra) "斑马线: 70%" else "斑马线: 关",
                                isActive = state.showZebra,
                                onClick = { onToggleZebra(!state.showZebra) }
                            )
                        }

                        // Histogram Toggle
                        item {
                            ToolChip(
                                icon = Icons.Default.ShowChart,
                                label = if (state.showHistogram) "直方图: 开" else "直方图: 关",
                                isActive = state.showHistogram,
                                onClick = { onToggleHistogram(!state.showHistogram) }
                            )
                        }

                        // Switch Sample Scene (Landscape / Portrait)
                        item {
                            ToolChip(
                                icon = Icons.Default.Image,
                                label = state.liveViewScene.label.substringBefore(" "),
                                isActive = true,
                                onClick = {
                                    val nextScene = if (state.liveViewScene == LiveViewScene.LANDSCAPE) LiveViewScene.PORTRAIT else LiveViewScene.LANDSCAPE
                                    onSetScene(nextScene)
                                }
                            )
                        }
                    }
                }

                // Live View Stream Monitor
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LiveViewMonitor(
                        state = state,
                        onTouchFocus = onTouchFocus,
                        modifier = Modifier.fillMaxSize(),
                        frame = liveViewFrame,
                        liveViewStatus = liveViewStatus
                    )
                }

                // Middle Quick Parameter Dials
                ParameterControlPanel(
                    state = state,
                    onUpdateIso = onUpdateIso,
                    onUpdateShutter = onUpdateShutter,
                    onUpdateAperture = onUpdateAperture,
                    onUpdateEv = onUpdateEv,
                    onUpdateWb = onUpdateWb,
                    onUpdateFocusMode = onUpdateFocusMode,
                    onUpdateFocusArea = onUpdateFocusArea,
                    onUpdateDriveMode = onUpdateDriveMode,
                    onUpdatePictureProfile = onUpdatePictureProfile,
                    onUpdateMovieFormat = onUpdateMovieFormat,
                    onUpdateMovieQuality = onUpdateMovieQuality
                )

                // Bottom Shutter Release & Focus Bar
                ShutterAndFocusBar(
                    state = state,
                    onTriggerShutter = onTriggerShutter,
                    onToggleVideoRecord = onToggleVideoRecord,
                    onManualFocusNudge = onManualFocusNudge,
                    onOpenGallery = onOpenGallery
                )
            }
        }
    }
}

@Composable
fun ToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) SonyOrange.copy(alpha = 0.25f) else CameraSurfaceElevated)
            .border(1.dp, if (isActive) SonyOrange else CameraBorderDark, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) SonyOrange else TextMuted,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (isActive) Color.White else TextSecondary,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}

package com.example

import android.os.Bundle
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.CameraEvent
import com.example.ui.components.RemoteControlScreen
import com.example.ui.screens.CameraConnectScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.PresetsAndToolsScreen
import com.example.ui.theme.CameraBorderDark
import com.example.ui.theme.CameraSurfaceDark
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.RecRed
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.collectLatest

sealed class NavTab(val title: String, val icon: ImageVector) {
    data object Remote : NavTab("相机遥控", Icons.Default.CameraAlt)
    data object Connect : NavTab("连接/指南", Icons.Default.Usb)
    data object Presets : NavTab("预设/工具", Icons.Default.Bookmark)
    data object Gallery : NavTab("相册/媒体", Icons.Default.PhotoLibrary)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val state by viewModel.cameraState.collectAsState()
                val presets by viewModel.presets.collectAsState()
                val galleryMedia by viewModel.galleryMedia.collectAsState()
                val liveViewFrame by viewModel.liveViewFrame.collectAsState()
                val liveViewStatus by viewModel.liveViewStatus.collectAsState()
                val hasPtpSession = viewModel.sonyUsbManager.ptpDevice.collectAsState().value != null
                // In landscape the remote-control view is a full-bleed live view with
                // translucent HUD panels, so the top/bottom app bars become translucent too.
                val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                val barColor = if (isLandscape) Color(0x6616161A) else CameraSurfaceDark
                val barContainer = if (isLandscape) Color(0x6616161A) else CameraSurfaceDark

                var selectedTabIndex by remember { mutableIntStateOf(0) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.cameraEvents.collectLatest { event ->
                        when (event) {
                            is CameraEvent.ShutterTriggered -> {
                                snackbarHostState.showSnackbar("📸 快门已释放! 文件已保存: ${event.fileName}")
                            }
                            is CameraEvent.VideoRecordingToggled -> {
                                val msg = if (event.isRecording) "🔴 开启 4K/60p 视频录制" else "⏹ 视频录制已停止并保存"
                                snackbarHostState.showSnackbar(msg)
                            }
                            is CameraEvent.FocusLocked -> {
                                // 对焦点锁定仅通过取景器中的绿色合焦指示反馈，不再弹出 Snackbar。
                            }
                            is CameraEvent.MessageToast -> {
                                snackbarHostState.showSnackbar(event.message)
                            }
                        }
                    }
                }

                val tabs = listOf(
                    NavTab.Remote,
                    NavTab.Connect,
                    NavTab.Presets,
                    NavTab.Gallery
                )

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Alpha",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 18.sp,
                                            color = SonyOrange,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "REMOTE",
                                            fontWeight = FontWeight.Light,
                                            fontSize = 16.sp,
                                            color = TextPrimary,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (state.isSimulatedMode) Color.DarkGray else FocusGreen.copy(alpha = 0.2f))
                                                .border(1.dp, if (state.isSimulatedMode) Color.Gray else FocusGreen, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (state.isSimulatedMode) "SIMULATOR" else "USB OTG",
                                                fontSize = 9.sp,
                                                color = if (state.isSimulatedMode) Color.LightGray else FocusGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    // Status Header Indicators (Battery, Card Space, REC Status)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (state.isRecordingVideo) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(RecRed)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "REC 4K",
                                                    color = RecRed,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.SdCard,
                                                contentDescription = "Card",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "${state.sdCardRemainingShots}张",
                                                color = TextPrimary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.BatteryChargingFull,
                                                contentDescription = "Battery",
                                                tint = if (state.batteryPercent > 20) FocusGreen else RecRed,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "${state.batteryPercent}%",
                                                color = TextPrimary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = barContainer,
                                titleContentColor = TextPrimary
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = barColor,
                            tonalElevation = if (isLandscape) 0.dp else 8.dp
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val isSelected = selectedTabIndex == index
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTabIndex = index },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.title,
                                            tint = if (isSelected) SonyOrange else TextMuted
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.title,
                                            fontSize = 11.sp,
                                            color = if (isSelected) SonyOrange else TextMuted,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = if (isLandscape) Color(0x66FF5500) else CameraSurfaceElevated
                                    )
                                )
                            }
                        }
                    },
                    snackbarHost = {
                        // Show snackbars just below the top app bar so the bottom
                        // shutter bar stays visible.
                        Box(modifier = Modifier.fillMaxSize()) {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 88.dp, start = 16.dp, end = 16.dp)
                            )
                        }
                    },
                    containerColor = barContainer
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTabIndex) {
                            0 -> RemoteControlScreen(
                                state = state,
                                onUpdateIso = viewModel::updateIso,
                                onUpdateShutter = viewModel::updateShutterSpeed,
                                onUpdateAperture = viewModel::updateAperture,
                                onUpdateEv = viewModel::updateExposureComp,
                                onUpdateWb = viewModel::updateWhiteBalance,
                                onUpdateFocusMode = viewModel::updateFocusMode,
                                onUpdateFocusArea = viewModel::updateFocusArea,
                                onUpdateDriveMode = viewModel::updateDriveMode,
                                onUpdatePictureProfile = viewModel::updatePictureProfile,
                                onUpdateMovieFormat = viewModel::updateMovieFormat,
                                onUpdateMovieQuality = viewModel::updateMovieQuality,
                                onTouchFocus = viewModel::setTouchFocusPoint,
                                onManualFocusNudge = viewModel::setManualFocusNudge,
                                onTriggerShutter = viewModel::triggerShutterRelease,
                                onToggleVideoRecord = viewModel::toggleVideoRecording,
                                onToggleGrid = viewModel::toggleGrid,
                                onSetAspectRatio = viewModel::setAspectRatio,
                                onTogglePeaking = viewModel::togglePeaking,
                                onSetPeakingColor = viewModel::setPeakingColor,
                                onToggleZebra = viewModel::toggleZebra,
                                onToggleHistogram = viewModel::toggleHistogram,
                                onSetScene = viewModel::setLiveViewScene,
                                onOpenGallery = { selectedTabIndex = 3 },
                                liveViewFrame = liveViewFrame,
                                liveViewStatus = liveViewStatus
                            )

                            1 -> CameraConnectScreen(
                                state = state,
                                onRescanUsb = viewModel::scanUsbDevices,
                                onSelectSimulatedModel = viewModel::selectSimulatedModel,
                                onDisconnectPtp = viewModel::disconnectPtp,
                                onReconnectPtp = viewModel::reconnectPtp,
                                hasPtpSession = hasPtpSession
                            )

                            2 -> PresetsAndToolsScreen(
                                state = state,
                                presets = presets,
                                onSaveCurrentPreset = viewModel::saveCurrentAsPreset,
                                onApplyPreset = viewModel::applyPreset,
                                onDeletePreset = viewModel::deletePreset
                            )

                            3 -> GalleryScreen(
                                galleryItems = galleryMedia,
                                onDeleteMedia = viewModel::deleteGalleryMedia,
                                onDeleteBatchMedia = viewModel::deleteBatchGalleryMedia,
                                onDownloadToPhone = viewModel::downloadToPhone
                            )
                        }
                    }
                }
            }
        }
    }
}

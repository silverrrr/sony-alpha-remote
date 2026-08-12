package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.GalleryEntity
import com.example.ui.theme.CameraBorderDark
import com.example.ui.theme.CameraSurfaceDark
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.RecRed
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GalleryScreen(
    galleryItems: List<GalleryEntity>,
    onDeleteMedia: (Long) -> Unit,
    onDeleteBatchMedia: (List<Long>) -> Unit = {},
    onDownloadToPhone: (GalleryEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedItem by remember { mutableStateOf<GalleryEntity?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CameraSurfaceDark)
    ) {
        if (galleryItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "相册暂无遥控拍摄照片",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "在【相机遥控】界面点击快门拍摄后，照片元数据与焦平面焦点坐标将自动同步显示在此处。",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                // Header Bar with Batch Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isSelectionMode) {
                        Text(
                            text = "相机媒体库 (${galleryItems.size} 张)",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = SonyOrange
                        )

                        OutlinedButton(
                            onClick = {
                                isSelectionMode = true
                                selectedIds.clear()
                            },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SonyOrange)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = "批量选择",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("批量管理", fontSize = 12.sp)
                        }
                    } else {
                        Text(
                            text = "已选 ${selectedIds.size}/${galleryItems.size}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    if (selectedIds.size == galleryItems.size) {
                                        selectedIds.clear()
                                    } else {
                                        selectedIds.clear()
                                        selectedIds.addAll(galleryItems.map { it.id })
                                    }
                                }
                            ) {
                                Text(
                                    text = if (selectedIds.size == galleryItems.size) "取消全选" else "全选",
                                    fontSize = 12.sp,
                                    color = SonyOrange
                                )
                            }

                            Button(
                                onClick = { showDeleteConfirmDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RecRed,
                                    disabledContainerColor = Color.DarkGray
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "批量删除",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("删除 (${selectedIds.size})", fontSize = 11.sp, color = Color.White)
                            }

                            TextButton(
                                onClick = {
                                    isSelectionMode = false
                                    selectedIds.clear()
                                }
                            ) {
                                Text("完成", fontSize = 12.sp, color = TextMuted)
                            }
                        }
                    }
                }

                // Grid View
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(galleryItems) { media ->
                        val isSelected = selectedIds.contains(media.id)
                        val imageResId = context.resources.getIdentifier(
                            "liveview_landscape_1786415393307",
                            "drawable",
                            context.packageName
                        )
                        val realBmp = rememberMediaBitmap(media.localUri)

                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CameraSurfaceElevated)
                                .border(
                                    width = if (isSelectionMode && isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelectionMode && isSelected) SonyOrange else CameraBorderDark,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    if (isSelectionMode) {
                                        if (isSelected) {
                                            selectedIds.remove(media.id)
                                        } else {
                                            selectedIds.add(media.id)
                                        }
                                    } else {
                                        selectedItem = media
                                    }
                                }
                        ) {
                            if (realBmp != null) {
                                Image(
                                    bitmap = realBmp.asImageBitmap(),
                                    contentDescription = media.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (imageResId != 0) {
                                Image(
                                    painter = painterResource(id = imageResId),
                                    contentDescription = media.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Selection Indicator Checkbox in Selection Mode
                            if (isSelectionMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) SonyOrange else Color.Black.copy(alpha = 0.6f))
                                        .border(1.5.dp, if (isSelected) SonyOrange else Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            // RAW / JPEG Badge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(SonyOrange)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (media.isRaw) "RAW" else "JPG",
                                    fontSize = 9.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Focus Point Coordinate Badge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.75f))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CenterFocusStrong,
                                        contentDescription = null,
                                        tint = FocusGreen,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = "${(media.focusX * 100).toInt()}%,${(media.focusY * 100).toInt()}%",
                                        fontSize = 8.sp,
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Delete Confirmation Dialog for Batch Deletion
        if (showDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text("批量删除照片", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = { Text("确定要彻底删除选中的 ${selectedIds.size} 张照片吗？此操作不可撤销。", color = TextSecondary, fontSize = 13.sp) },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteBatchMedia(selectedIds.toList())
                            selectedIds.clear()
                            isSelectionMode = false
                            showDeleteConfirmDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RecRed),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text("确认删除", color = Color.White, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showDeleteConfirmDialog = false },
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text("取消", color = TextPrimary, fontSize = 12.sp)
                    }
                },
                containerColor = CameraSurfaceElevated,
                shape = RoundedCornerShape(12.dp)
            )
        }

        // Fullscreen Focus & EXIF Detail Modal Sheet
        selectedItem?.let { media ->
            var showFocusOverlay by remember { mutableStateOf(true) }
            var isFocusMagnified by remember { mutableStateOf(false) }
            var imgScale by remember { mutableFloatStateOf(1f) }
            var imgOffset by remember { mutableStateOf(Offset.Zero) }
            // Zoom center (normalized 0..1). The camera doesn't report the real focus
            // point, so the user taps to set where 焦点放大 zooms into.
            var zoomCenterX by remember { mutableFloatStateOf(0.5f) }
            var zoomCenterY by remember { mutableFloatStateOf(0.5f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.9f))
                    .clickable { selectedItem = null },
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CameraSurfaceElevated),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .clickable(enabled = false) {}
                        .border(1.dp, SonyOrange, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = media.fileName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "索尼 Alpha 焦平面与合焦点标注",
                                    fontSize = 10.sp,
                                    color = FocusGreen
                                )
                            }
                            IconButton(onClick = { selectedItem = null }) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Large Preview Container with Focus Point & Focal Plane Lines Overlay
                        val imageResId = context.resources.getIdentifier("liveview_landscape_1786415393307", "drawable", context.packageName)
                        val realBmp = rememberMediaBitmap(media.localUri)
                        // Focus-peaking edge overlay for real photos.
                        val peakingOverlay = if (realBmp != null) {
                            remember(media.id, realBmp) { createPeakingOverlay(realBmp) }
                        } else null
                        if (imageResId != 0 || realBmp != null) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black)
                            ) {
                                val boxWidth = maxWidth
                                val boxHeight = maxHeight

                                // Manual zoom (pinch) + tap-to-center focus magnification.
                                val effectiveScale = imgScale * (if (isFocusMagnified) 2.4f else 1f)
                                val displayModifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = effectiveScale
                                        scaleY = effectiveScale
                                        translationX = imgOffset.x +
                                            (if (isFocusMagnified) (0.5f - zoomCenterX) * size.width * 1.4f else 0f)
                                        translationY = imgOffset.y +
                                            (if (isFocusMagnified) (0.5f - zoomCenterY) * size.height * 1.4f else 0f)
                                    }
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            imgScale = (imgScale * zoom).coerceIn(1f, 6f)
                                            imgOffset += pan
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectTapGestures { offset ->
                                            zoomCenterX = (offset.x / size.width).coerceIn(0f, 1f)
                                            zoomCenterY = (offset.y / size.height).coerceIn(0f, 1f)
                                        }
                                    }

                                if (realBmp != null) {
                                    Image(
                                        bitmap = realBmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = displayModifier
                                    )
                                    // Focus-peaking overlay (red edge highlights).
                                    if (showFocusOverlay && peakingOverlay != null) {
                                        Image(
                                            bitmap = peakingOverlay.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            alpha = 0.85f,
                                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                                scaleX = effectiveScale
                                                scaleY = effectiveScale
                                                translationX = imgOffset.x +
                                                    (if (isFocusMagnified) (0.5f - zoomCenterX) * size.width * 1.4f else 0f)
                                                translationY = imgOffset.y +
                                                    (if (isFocusMagnified) (0.5f - zoomCenterY) * size.height * 1.4f else 0f)
                                            }
                                        )
                                    }
                                } else {
                                    Image(
                                        painter = painterResource(id = imageResId),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = displayModifier
                                    )
                                }

                                if (showFocusOverlay && !isFocusMagnified && realBmp == null) {
                                    // Focal Plane Axis Dashed Lines
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val fx = size.width * media.focusX
                                        val fy = size.height * media.focusY

                                        // Horizontal Focal Plane Axis Line
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.45f),
                                            start = Offset(0f, fy),
                                            end = Offset(size.width, fy),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                        )

                                        // Vertical Focus Axis Line
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.45f),
                                            start = Offset(fx, 0f),
                                            end = Offset(fx, size.height),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                        )
                                    }

                                    // Sony Focus Reticle Box
                                    val focusBoxWidth = 52.dp
                                    val focusBoxHeight = 52.dp
                                    val focusXDp = (boxWidth * media.focusX) - (focusBoxWidth / 2)
                                    val focusYDp = (boxHeight * media.focusY) - (focusBoxHeight / 2)

                                    Box(
                                        modifier = Modifier
                                            .offset(x = focusXDp, y = focusYDp)
                                            .size(focusBoxWidth, focusBoxHeight)
                                            .border(2.dp, FocusGreen, RoundedCornerShape(4.dp))
                                            .background(FocusGreen.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                    ) {
                                        if (media.isEyeAfLocked) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .align(Alignment.Center)
                                                    .border(1.5.dp, Color.White, RoundedCornerShape(2.dp))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .offset(y = (-14).dp)
                                                    .background(FocusGreen, RoundedCornerShape(3.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = "🎯 眼部AF",
                                                    fontSize = 8.sp,
                                                    color = Color.Black,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .align(Alignment.Center)
                                                    .background(FocusGreen, RoundedCornerShape(2.dp))
                                            )
                                        }
                                    }

                                    // Focus Point Info Badge at bottom-left
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(FocusGreen, RoundedCornerShape(3.dp))
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "焦点位: ${(media.focusX * 100).toInt()}%, ${(media.focusY * 100).toInt()}% • ${media.focusAreaName}",
                                                fontSize = 9.sp,
                                                color = Color.White,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }

                                if (isFocusMagnified) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .background(SonyOrange, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "🔍 100% 焦点放大查焦",
                                            fontSize = 10.sp,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Focus Plane Assistant Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showFocusOverlay = !showFocusOverlay },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (showFocusOverlay) FocusGreen else TextMuted
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CenterFocusStrong,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (showFocusOverlay) "焦平面: 显" else "焦平面: 隐", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { isFocusMagnified = !isFocusMagnified },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (isFocusMagnified) SonyOrange else TextMuted
                                )
                            ) {
                                Icon(
                                    imageVector = if (isFocusMagnified) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isFocusMagnified) "100% 放大中" else "焦点放大", fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // EXIF Info Table
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CameraSurfaceDark, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            ExifRow("拍摄机型", media.cameraModel)
                            ExifRow("镜头型号", media.focalLength)
                            ExifRow("对焦点坐标", "X: ${(media.focusX * 100).toInt()}% / Y: ${(media.focusY * 100).toInt()}%")
                            ExifRow("对焦模式", media.focusAreaName)
                            ExifRow("合焦状态", if (media.isEyeAfLocked) "🎯 人眼/相位 AF (精准锁定)" else "🎯 单点 AF (合焦)")
                            ExifRow("曝光参数", "ISO ${media.iso} • ${media.aperture} • ${media.shutterSpeed}")
                            ExifRow("拍摄时间", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(media.timestamp)))
                            ExifRow("文件容量", String.format("%.2f MB", media.fileSizeBytes / 1_000_000f))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onDownloadToPhone(media) },
                                colors = ButtonDefaults.buttonColors(containerColor = SonyOrange),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("下载到手机", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    onDeleteMedia(media.id)
                                    selectedItem = null
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RecRed),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("删除照片", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExifRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 11.sp, color = TextMuted)
        Text(text = value, fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
    }
}

/** Load the real captured image (a local file path) if present; else null. */
@Composable
fun rememberMediaBitmap(localUri: String): Bitmap? {
    val context = LocalContext.current
    return remember(localUri) {
        val isFile = localUri.startsWith("/") || localUri.startsWith(context.filesDir.absolutePath)
        if (isFile && java.io.File(localUri).exists()) {
            try {
                decodeSampledBitmap(localUri)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }
}

/** Decode a bitmap downsampled so it stays well under the canvas size limit. */
private fun decodeSampledBitmap(path: String, maxDim: Int = 2048): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/**
 * Build a Focus-Peaking style overlay: every high-contrast (in-focus edge) pixel is
 * turned red. Composited over the image at partial alpha it looks like camera peaking.
 */
private fun createPeakingOverlay(src: Bitmap, threshold: Int = 50): Bitmap {
    val w = src.width
    val h = src.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val outPx = IntArray(w * h)
    val red = 0xFFFF0000.toInt()
    for (y in 1 until h - 1) {
        val row = y * w
        for (x in 1 until w - 1) {
            val i = row + x
            val gc = lum(px[i])
            // Prefer edges around in-focus (mid-tones); skip blown highlights.
            if (gc > 235) continue
            val dx = kotlin.math.abs(lum(px[i - 1]) - lum(px[i + 1]))
            val dy = kotlin.math.abs(lum(px[i - w]) - lum(px[i + w]))
            if (dx > threshold || dy > threshold) outPx[i] = red
        }
    }
    out.setPixels(outPx, 0, w, 0, 0, w, h)
    return out
}

private fun lum(px: Int): Int {
    val r = (px shr 16) and 0xFF
    val g = (px shr 8) and 0xFF
    val b = px and 0xFF
    return (r * 299 + g * 587 + b * 114) / 1000
}

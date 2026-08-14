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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.produceState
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
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
                // Resolve the mock preview drawable ONCE (it's shared by every cell), instead of
                // doing a resource lookup per item per recomposition.
                val mockImageResId = remember {
                    context.resources.getIdentifier(
                        "liveview_landscape_1786415393307",
                        "drawable",
                        context.packageName
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(galleryItems, key = { it.id }) { media ->
                        val isSelected = selectedIds.contains(media.id)
                        val filePath = rememberMediaPath(media.localUri)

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
                            if (filePath != null) {
                                // Real captured image: Coil async load, auto-downsample to the
                                // grid cell size, LRU memory cache so scrolling/reopening is instant.
                                AsyncImage(
                                    model = filePath,
                                    contentDescription = media.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (mockImageResId != 0) {
                                // Mock preview drawable: Coil decodes OFF the main thread and caches
                                // the downsampled bitmap, so a large gallery no longer blocks the UI
                                // on a synchronous full-size decode per cell when the tab opens.
                                AsyncImage(
                                    model = mockImageResId,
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

        // Fullscreen Focus & EXIF Detail Modal: image on top (fills available space),
        // detailed metadata as a separate panel BELOW the image (not an overlay).
        selectedItem?.let { media ->
            var showFocusOverlay by remember { mutableStateOf(true) }
            var isFocusMagnified by remember { mutableStateOf(false) }
            var imgScale by remember { mutableFloatStateOf(1f) }
            var imgOffset by remember { mutableStateOf(Offset.Zero) }
            var zoomCenterX by remember { mutableFloatStateOf(0.5f) }
            var zoomCenterY by remember { mutableFloatStateOf(0.5f) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                // ===================== Top bar: filename + close =====================
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CameraSurfaceDark)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = media.fileName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "索尼 Alpha 焦平面与合焦点标注",
                            fontSize = 9.sp,
                            color = FocusGreen
                        )
                    }
                    IconButton(onClick = { selectedItem = null }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TextPrimary
                        )
                    }
                }

                // ===================== Image area (fills remaining space) =====================
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black)
                ) {
                    val boxWidth = maxWidth
                    val boxHeight = maxHeight
                    val imageResId = context.resources.getIdentifier("liveview_landscape_1786415393307", "drawable", context.packageName)
                    val realBmp = rememberMediaBitmap(media.localUri)
                    val peakingOverlay = if (realBmp != null) {
                        remember(media.id, realBmp) { createPeakingOverlay(realBmp) }
                    } else null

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
                            contentScale = ContentScale.Fit,
                            modifier = displayModifier
                        )
                        if (showFocusOverlay && peakingOverlay != null) {
                            Image(
                                bitmap = peakingOverlay.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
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
                            contentScale = ContentScale.Fit,
                            modifier = displayModifier
                        )
                    }

                    // Focus plane / reticle overlay (only when not magnified).
                    if (showFocusOverlay && !isFocusMagnified && realBmp == null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val fx = size.width * media.focusX
                            val fy = size.height * media.focusY
                            drawLine(
                                color = Color.White.copy(alpha = 0.45f),
                                start = Offset(0f, fy), end = Offset(size.width, fy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.45f),
                                start = Offset(fx, 0f), end = Offset(fx, size.height),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                            )
                        }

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
                                    Text("🎯 眼部AF", fontSize = 8.sp, color = Color.Black, fontWeight = FontWeight.Bold)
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
                    }

                    // ---------- Top-right: focus/magnify controls (overlay on image) ----------
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { showFocusOverlay = !showFocusOverlay },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CenterFocusStrong,
                                contentDescription = "焦平面",
                                tint = if (showFocusOverlay) FocusGreen else Color.White
                            )
                        }
                        IconButton(
                            onClick = { isFocusMagnified = !isFocusMagnified },
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isFocusMagnified) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                                contentDescription = "焦点放大",
                                tint = if (isFocusMagnified) SonyOrange else Color.White
                            )
                        }
                    }

                    // ---------- Magnify indicator ----------
                    if (isFocusMagnified) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .background(SonyOrange, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("🔍 100% 焦点放大查焦", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // ===================== Detail panel BELOW the image =====================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CameraSurfaceDark)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    // First row: key exposure as compact chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InfoChip(label = "ISO", value = media.iso)
                        InfoChip(label = "光圈", value = media.aperture)
                        InfoChip(label = "快门", value = media.shutterSpeed)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InfoChip(label = "机型", value = media.cameraModel, weight = 1.6f)
                        InfoChip(label = "镜头", value = media.focalLength, weight = 1.6f)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎯 对焦 ${media.focusAreaName} • ${(media.focusX * 100).toInt()}%,${(media.focusY * 100).toInt()}%",
                            fontSize = 10.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(media.timestamp)),
                            fontSize = 10.sp,
                            color = TextSecondary,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Actions: download + delete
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
                            Text("下载", fontSize = 12.sp)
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
                            Text("删除", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Compact "label: value" metadata chip used in the photo detail footer.
 *  Defined as a RowScope extension so the caller can use Modifier.weight(...). */
@Composable
private fun androidx.compose.foundation.layout.RowScope.InfoChip(label: String, value: String, weight: Float = 1f) {
    Row(
        modifier = Modifier
            .weight(weight)
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = Color.White.copy(alpha = 0.6f),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 11.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Return the on-disk file path of a real captured image, or null for mock URIs.
 *  The File.exists() probe runs on an IO dispatcher so grid cells never block the UI thread. */
@Composable
fun rememberMediaPath(localUri: String): String? {
    val context = LocalContext.current
    return produceState<String?>(initialValue = null, localUri) {
        value = withContext(Dispatchers.IO) {
            val isFile = localUri.startsWith("/") || localUri.startsWith(context.filesDir.absolutePath)
            if (isFile && java.io.File(localUri).exists()) localUri else null
        }
    }.value
}

/**
 * Load the real captured image (a local file path) if present; else null.
 * Decodes OFF the main thread so a big gallery never blocks the UI on open.
 */
@Composable
fun rememberMediaBitmap(localUri: String, maxDim: Int = 1200): Bitmap? {
    val context = LocalContext.current
    val isFile = localUri.startsWith("/") || localUri.startsWith(context.filesDir.absolutePath)
    val path = if (isFile && java.io.File(localUri).exists()) localUri else null
    return produceState<Bitmap?>(initialValue = null, localUri, path, maxDim) {
        value = if (path != null) decodeSampledBitmapAsync(path, maxDim) else null
    }.value
}

/** Decode a bitmap downsampled, off the main thread. */
private suspend fun decodeSampledBitmapAsync(path: String, maxDim: Int = 1200): Bitmap? =
    withContext(Dispatchers.IO) {
        decodeSampledBitmap(path, maxDim)
    }

/** Decode a bitmap downsampled so it stays well under the canvas size limit. */
private fun decodeSampledBitmap(path: String, maxDim: Int = 1200): Bitmap? {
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
 * Computed off the main thread; downsampled input keeps it fast.
 */
@Composable
fun rememberPeakingOverlay(src: Bitmap?, id: Long): Bitmap? {
    if (src == null) return null
    return produceState<Bitmap?>(initialValue = null, id, src) {
        value = withContext(Dispatchers.IO) { createPeakingOverlay(src) }
    }.value
}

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

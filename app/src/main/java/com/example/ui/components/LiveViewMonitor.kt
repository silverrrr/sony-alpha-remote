package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.AspectRatioMode
import com.example.data.models.CameraState
import com.example.data.models.GridType
import com.example.data.models.LiveViewScene
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.RecRed
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.ZebraYellow

@Composable
fun LiveViewMonitor(
    state: CameraState,
    onTouchFocus: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    frame: Bitmap? = null,
    liveViewStatus: String = ""
) {
    val context = LocalContext.current

    // Resolve sample scene image
    val imageResId = when (state.liveViewScene) {
        LiveViewScene.LANDSCAPE -> context.resources.getIdentifier("liveview_landscape_1786415393307", "drawable", context.packageName)
        LiveViewScene.PORTRAIT -> context.resources.getIdentifier("liveview_portrait_1786415414878", "drawable", context.packageName)
    }

    // Blinking REC animation
    val infiniteTransition = rememberInfiniteTransition(label = "rec")
    val recAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "recAlpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight

        Box(
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
        ) {
            // Live Preview Frame Image (real camera frame wins over the sample scene)
            if (frame != null) {
                Image(
                    bitmap = frame.asImageBitmap(),
                    contentDescription = "Live View Stream",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val normX = offset.x / size.width
                                val normY = offset.y / size.height
                                onTouchFocus(normX, normY)
                            }
                        }
                )
            } else if (imageResId != 0) {
                Image(
                    painter = painterResource(id = imageResId),
                    contentDescription = "Live View Stream",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val normX = offset.x / size.width
                                val normY = offset.y / size.height
                                onTouchFocus(normX, normY)
                            }
                        }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF18181C)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (liveViewStatus.isNotBlank()) liveViewStatus else "实时监看画面载入中...",
                        color = Color.White
                    )
                }
            }

            // Aspect Ratio Letterbox Overlay Mask
            Canvas(modifier = Modifier.fillMaxSize()) {
                val ratio = state.aspectRatio.ratio
                val screenWidth = size.width
                val screenHeight = size.height
                val targetHeight = screenWidth / ratio

                if (targetHeight < screenHeight) {
                    val barHeight = (screenHeight - targetHeight) / 2f
                    drawRect(Color.Black.copy(alpha = 0.85f), topLeft = Offset(0f, 0f), size = Size(screenWidth, barHeight))
                    drawRect(Color.Black.copy(alpha = 0.85f), topLeft = Offset(0f, screenHeight - barHeight), size = Size(screenWidth, barHeight))
                } else {
                    val targetWidth = screenHeight * ratio
                    val barWidth = (screenWidth - targetWidth) / 2f
                    drawRect(Color.Black.copy(alpha = 0.85f), topLeft = Offset(0f, 0f), size = Size(barWidth, screenHeight))
                    drawRect(Color.Black.copy(alpha = 0.85f), topLeft = Offset(screenWidth - barWidth, 0f), size = Size(barWidth, screenHeight))
                }
            }

            // Grid Line Overlay
            if (state.showGrid != GridType.OFF) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val gridColor = Color.White.copy(alpha = 0.35f)

                    when (state.showGrid) {
                        GridType.RULE_OF_THIRDS -> {
                            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1f)
                            drawLine(gridColor, Offset(2 * w / 3f, 0f), Offset(2 * w / 3f, h), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, 2 * h / 3f), Offset(w, 2 * h / 3f), strokeWidth = 1f)
                        }
                        GridType.GOLDEN_RATIO -> {
                            val x1 = w * 0.382f
                            val x2 = w * 0.618f
                            val y1 = h * 0.382f
                            val y2 = h * 0.618f
                            drawLine(gridColor, Offset(x1, 0f), Offset(x1, h), strokeWidth = 1f)
                            drawLine(gridColor, Offset(x2, 0f), Offset(x2, h), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, y1), Offset(w, y1), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, y2), Offset(w, y2), strokeWidth = 1f)
                        }
                        GridType.CROSSHAIR -> {
                            drawLine(gridColor, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
                            drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.5f)
                            drawCircle(gridColor, radius = 24.dp.toPx(), center = Offset(w / 2f, h / 2f), style = Stroke(width = 1.5f))
                        }
                        GridType.OFF -> {}
                    }
                }
            }

            // Focus Peaking Contour Canvas Effect
            if (state.showPeaking) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val peakingCol = state.peakingColor.color
                    val path = Path()
                    // Draw simulated edge peaking highlights
                    val centerX = size.width * state.focusPointX
                    val centerY = size.height * state.focusPointY

                    for (i in 0..12) {
                        val angle = i * (Math.PI / 6)
                        val rx = centerX + (80 + i * 8) * Math.cos(angle).toFloat()
                        val ry = centerY + (60 + i * 6) * Math.sin(angle).toFloat()
                        drawCircle(peakingCol, radius = 2.5f, center = Offset(rx, ry))
                    }
                }
            }

            // Zebra Pattern Canvas Effect
            if (state.showZebra) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val zebraPath = Path()
                    val step = 20.dp.toPx()
                    var x = 0f
                    while (x < size.width * 2) {
                        zebraPath.moveTo(x, 0f)
                        zebraPath.lineTo(x - size.height, size.height)
                        x += step
                    }
                    drawPath(
                        path = zebraPath,
                        color = ZebraYellow.copy(alpha = 0.4f),
                        style = Stroke(
                            width = 4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                        )
                    )
                }
            }

            // Touch Focus Point Frame Box
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boxCenterX = size.width * state.focusPointX
                val boxCenterY = size.height * state.focusPointY
                val boxSize = 64.dp.toPx()

                val boxColor = if (state.isFocusLocked) FocusGreen else SonyOrange
                val strokeW = 2.5f

                // Draw corners brackets
                val half = boxSize / 2f
                val cornerLen = 14.dp.toPx()

                // Top-Left
                drawLine(boxColor, Offset(boxCenterX - half, boxCenterY - half), Offset(boxCenterX - half + cornerLen, boxCenterY - half), strokeW)
                drawLine(boxColor, Offset(boxCenterX - half, boxCenterY - half), Offset(boxCenterX - half, boxCenterY - half + cornerLen), strokeW)

                // Top-Right
                drawLine(boxColor, Offset(boxCenterX + half, boxCenterY - half), Offset(boxCenterX + half - cornerLen, boxCenterY - half), strokeW)
                drawLine(boxColor, Offset(boxCenterX + half, boxCenterY - half), Offset(boxCenterX + half, boxCenterY - half + cornerLen), strokeW)

                // Bottom-Left
                drawLine(boxColor, Offset(boxCenterX - half, boxCenterY + half), Offset(boxCenterX - half + cornerLen, boxCenterY + half), strokeW)
                drawLine(boxColor, Offset(boxCenterX - half, boxCenterY + half), Offset(boxCenterX - half, boxCenterY + half - cornerLen), strokeW)

                // Bottom-Right
                drawLine(boxColor, Offset(boxCenterX + half, boxCenterY + half), Offset(boxCenterX + half - cornerLen, boxCenterY + half), strokeW)
                drawLine(boxColor, Offset(boxCenterX + half, boxCenterY + half), Offset(boxCenterX + half, boxCenterY + half - cornerLen), strokeW)

                // Eye AF Box if Eye AF enabled
                if (state.isEyeAfActive) {
                    val eyeX = boxCenterX + 12.dp.toPx()
                    val eyeY = boxCenterY - 10.dp.toPx()
                    val eyeW = 16.dp.toPx()
                    drawRect(
                        color = FocusGreen,
                        topLeft = Offset(eyeX - eyeW / 2, eyeY - eyeW / 2),
                        size = Size(eyeW, eyeW),
                        style = Stroke(width = 1.5f)
                    )
                }
            }

            // Focus confirmation indicator.
            // Locked state -> a compact green crosshair reticle in the blank bottom-left
            // corner (AF-lock indicator), instead of a centered text badge.
            if (state.isFocusLocked) {
                Canvas(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 18.dp)
                        .size(54.dp)
                ) {
                    val c = center
                    val r = size.minDimension * 0.26f
                    val stroke = 2.dp.toPx()
                    val tick = r * 0.8f
                    // Outer ring
                    drawCircle(FocusGreen, radius = r, center = c, style = Stroke(width = stroke))
                    // Crosshair ticks extending outward from the ring (N/E/S/W)
                    drawLine(FocusGreen, Offset(c.x, c.y - r), Offset(c.x, c.y - r - tick), strokeWidth = stroke)
                    drawLine(FocusGreen, Offset(c.x + r, c.y), Offset(c.x + r + tick, c.y), strokeWidth = stroke)
                    drawLine(FocusGreen, Offset(c.x, c.y + r), Offset(c.x, c.y + r + tick), strokeWidth = stroke)
                    drawLine(FocusGreen, Offset(c.x - r, c.y), Offset(c.x - r - tick, c.y), strokeWidth = stroke)
                    // Center dot
                    drawCircle(FocusGreen, radius = 2.dp.toPx(), center = c)
                }
            } else if (state.focusStatusText.isNotEmpty() && state.focusStatusText != "合焦 ✅ (AF-S)" && state.focusStatusText != "合焦 ✅ (AF-C)") {
                // Non-focused / tracking status: subtle grey text in the same blank corner.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 18.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = state.focusStatusText,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Top Status HUD Overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Connection badge & Model
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Usb,
                        contentDescription = "USB Status",
                        tint = if (state.isConnected) SonyOrange else Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = state.connectedModel.modelName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = state.exposureMode,
                        color = SonyOrange,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (state.isSimulatedMode) Color(0xFF333344) else SonyOrange.copy(
                                    alpha = 0.8f
                                )
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (state.isSimulatedMode) "SIM 模拟" else "USB OTG",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Video REC Timer or Mode
                if (state.isRecordingVideo) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(RecRed)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = recAlpha))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val mins = state.videoRecordingSeconds / 60
                        val secs = state.videoRecordingSeconds % 60
                        Text(
                            text = String.format("REC %02d:%02d", mins, secs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SdCard,
                            contentDescription = "SD Card",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${state.sdCardRemainingShots} 张",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Battery Status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = "Battery",
                        tint = if (state.batteryPercent > 20) FocusGreen else RecRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "${state.batteryPercent}%",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // Bottom Right Floating Histogram
            if (state.showHistogram) {
                HistogramView(
                    isoValue = state.iso,
                    histogram = state.liveHistogram,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 12.dp, end = 12.dp)
                )
            }
        }
    }
}

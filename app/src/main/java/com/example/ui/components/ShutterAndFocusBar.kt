package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.CameraState
import com.example.data.models.FocusMode
import com.example.ui.theme.CameraBorderDark
import com.example.ui.theme.CameraSurfaceDark
import com.example.ui.theme.CameraSurfaceElevated
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.RecRed
import com.example.ui.theme.SonyOrange
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ShutterAndFocusBar(
    state: CameraState,
    onTriggerShutter: () -> Unit,
    onToggleVideoRecord: () -> Unit,
    onManualFocusNudge: (Float) -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    /** When true (landscape overlay style) the panel uses a translucent background so the
     *  live-view behind it shows through. */
    translucent: Boolean = false
) {
    var isHalfPressing by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (translucent) Color(0x6616161A) else CameraSurfaceDark)
            .border(1.dp, CameraBorderDark.copy(alpha = if (translucent) 0.35f else 1f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Manual Focus Fine Nudge Row (when MF or DMF active)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = "Manual Focus Nudge",
                    tint = if (state.focusMode == FocusMode.MF) SonyOrange else TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "手动微调: ${String.format("%.1fm", state.manualFocusDistance)}",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NudgeButton(label = "≪ -1.0m") { onManualFocusNudge(-1.0f) }
                NudgeButton(label = "＜ -0.1m") { onManualFocusNudge(-0.1f) }
                NudgeButton(label = "＋ 0.1m ＞") { onManualFocusNudge(0.1f) }
                NudgeButton(label = "＋ 1.0m ≫") { onManualFocusNudge(1.0f) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gallery Quick Button
            IconButton(
                onClick = onOpenGallery,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CameraSurfaceElevated)
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = "Open Gallery",
                    tint = SonyOrange
                )
            }

            // Big 2-Stage Shutter Release Button
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isHalfPressing -> FocusGreen
                            else -> Color.White
                        }
                    )
                    .border(
                        width = 4.dp,
                        color = if (isHalfPressing) FocusGreen else SonyOrange,
                        shape = CircleShape
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                isHalfPressing = true
                                tryAwaitRelease()
                                isHalfPressing = false
                                onTriggerShutter()
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isHalfPressing -> FocusGreen.copy(alpha = 0.8f)
                                else -> Color(0xFFEEEEEE)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Camera,
                        contentDescription = "Take Photo",
                        tint = Color.Black,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Video REC Toggle Button
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (state.isRecordingVideo) RecRed else CameraSurfaceElevated)
                    .border(2.dp, RecRed, CircleShape)
                    .clickable { onToggleVideoRecord() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isRecordingVideo) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                    contentDescription = "Toggle Video Recording",
                    tint = if (state.isRecordingVideo) Color.White else RecRed,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
fun NudgeButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(CameraSurfaceElevated)
            .border(1.dp, CameraBorderDark, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
}

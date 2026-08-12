package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.db.PresetEntity
import com.example.data.models.CameraState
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
fun PresetsAndToolsScreen(
    state: CameraState,
    presets: List<PresetEntity>,
    onSaveCurrentPreset: (String, String) -> Unit,
    onApplyPreset: (PresetEntity) -> Unit,
    onDeletePreset: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var newPresetName by remember { mutableStateOf("") }
    var lapseIntervalSec by remember { mutableFloatStateOf(5f) }
    var lapseTotalFrames by remember { mutableFloatStateOf(120f) }
    var isLapseRunning by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CameraSurfaceDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Save Current State as Preset Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CameraSurfaceElevated),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SonyOrange, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Bookmark, contentDescription = null, tint = SonyOrange, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "保存当前相机参数预设",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "将当前 ISO ${state.iso} • ${state.aperture} • ${state.shutterSpeed} • ${state.pictureProfile.displayName.substringBefore(" ")} 保存为快快捷方案：",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newPresetName,
                            onValueChange = { newPresetName = it },
                            placeholder = { Text("例: 人像大光圈 / 日落风光", fontSize = 12.sp, color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SonyOrange,
                                unfocusedBorderColor = CameraBorderDark,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = {
                                if (newPresetName.isNotBlank()) {
                                    onSaveCurrentPreset(newPresetName, "Custom")
                                    newPresetName = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SonyOrange),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("保存", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Preset List
        item {
            Column {
                Text(
                    text = "我的拍摄预设方案 (${presets.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonyOrange,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                if (presets.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .background(CameraSurfaceElevated, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无已保存预设，可通过上方卡片保存", fontSize = 12.sp, color = TextMuted)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { preset ->
                            PresetItemRow(
                                preset = preset,
                                onApply = { onApplyPreset(preset) },
                                onDelete = { onDeletePreset(preset.id) }
                            )
                        }
                    }
                }
            }
        }

        // Intervalometer Tool (延时摄影/定时连拍)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CameraSurfaceElevated),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Schedule, contentDescription = null, tint = SonyOrange, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "延时摄影定时器 (Intervalometer)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(text = "间隔时间: ${lapseIntervalSec.toInt()} 秒", fontSize = 12.sp, color = TextPrimary)
                    Slider(
                        value = lapseIntervalSec,
                        onValueChange = { lapseIntervalSec = it },
                        valueRange = 1f..60f,
                        colors = SliderDefaults.colors(thumbColor = SonyOrange, activeTrackColor = SonyOrange)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(text = "拍摄总张数: ${lapseTotalFrames.toInt()} 张 (预计生成 ${(lapseTotalFrames / 24).toInt()} 秒 24fps 视频)", fontSize = 12.sp, color = TextPrimary)
                    Slider(
                        value = lapseTotalFrames,
                        onValueChange = { lapseTotalFrames = it },
                        valueRange = 10f..600f,
                        colors = SliderDefaults.colors(thumbColor = SonyOrange, activeTrackColor = SonyOrange)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { isLapseRunning = !isLapseRunning },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isLapseRunning) RecRed else FocusGreen),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = if (isLapseRunning) "停止定时延时任务" else "开始定时延时拍摄", fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
fun PresetItemRow(
    preset: PresetEntity,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CameraSurfaceElevated)
            .border(1.dp, CameraBorderDark, RoundedCornerShape(8.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = preset.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "ISO ${preset.iso} • ${preset.aperture} • ${preset.shutterSpeed} • ${preset.whiteBalance.substringBefore(" ")}",
                fontSize = 11.sp,
                color = TextSecondary,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(containerColor = SonyOrange),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text("套用", fontSize = 11.sp)
            }

            IconButton(onClick = onDelete) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = TextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

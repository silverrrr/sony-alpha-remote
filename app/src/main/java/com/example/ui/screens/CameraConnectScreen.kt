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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.models.CameraState
import com.example.data.models.SonyCameraModel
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
fun CameraConnectScreen(
    state: CameraState,
    onRescanUsb: () -> Unit,
    onSelectSimulatedModel: (SonyCameraModel) -> Unit,
    onDisconnectPtp: () -> Unit = {},
    onReconnectPtp: () -> Unit = {},
    hasPtpSession: Boolean = false,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CameraSurfaceDark)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Hero Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CameraSurfaceElevated),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (state.isConnected) SonyOrange else CameraBorderDark, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(if (state.isConnected) SonyOrange.copy(alpha = 0.2f) else Color.DarkGray)
                            .border(2.dp, if (state.isConnected) SonyOrange else Color.Gray, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Usb,
                            contentDescription = "USB",
                            tint = if (state.isConnected) SonyOrange else Color.Gray,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (state.isConnected) "Sony 相机连接正常" else "等待 USB OTG 连接",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = if (state.isSimulatedMode)
                            "当前为【模拟演示模式】(${state.connectedModel.modelName})，可通过 OTG 线缆插入索尼相机自动切换至硬件控制"
                        else
                            "已成功建立 PTP 协议 USB OTG 链路 (${state.connectedModel.modelName})",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onRescanUsb,
                        colors = ButtonDefaults.buttonColors(containerColor = SonyOrange),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("重新扫描 USB 设备", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // PTP session management: graceful disconnect + forced reconnect.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDisconnectPtp,
                            enabled = hasPtpSession,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RecRed),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("断开 PTP", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onReconnectPtp,
                            enabled = hasPtpSession,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FocusGreen),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("重连 PTP", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!hasPtpSession) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "未检测到真实 PTP 会话：断开 / 重连按钮仅在有 USB 相机链路时可用",
                            fontSize = 10.sp,
                            color = TextMuted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        // Camera Model Selector for Simulator
        item {
            Column {
                Text(
                    text = "切换模拟测试机型 (Simulator Models)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonyOrange,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .background(CameraSurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(SonyCameraModel.entries.toTypedArray()) { model ->
                        val isSelected = state.connectedModel == model
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) SonyOrange.copy(alpha = 0.25f) else CameraSurfaceDark)
                                .border(1.dp, if (isSelected) SonyOrange else CameraBorderDark, RoundedCornerShape(6.dp))
                                .clickable { onSelectSimulatedModel(model) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = if (isSelected) SonyOrange else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = model.modelName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${model.sensorType} • ${model.megapixels}",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = FocusGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sony Camera Menu USB Guide Steps
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CameraSurfaceElevated),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.HelpOutline, contentDescription = null, tint = SonyOrange, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "索尼相机 USB 连接设置指南",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    GuideStepItem(
                        stepNum = "1",
                        title = "连接 OTG 线缆",
                        desc = "使用 USB-C 到 USB-C 数据线 (或双头 OTG 线) 将手机与相机连接。"
                    )
                    GuideStepItem(
                        stepNum = "2",
                        title = "打开相机 [MENU] 菜单",
                        desc = "开启相机电源，按下相机上的 [MENU] 按键。"
                    )
                    GuideStepItem(
                        stepNum = "3",
                        title = "进入网络 / USB 设置",
                        desc = "依次进入 [网络] 或 [Setup/设置] -> [USB 连接] / [PC Remote设置]。"
                    )
                    GuideStepItem(
                        stepNum = "4",
                        title = "切换至电脑遥控 (PC Remote)",
                        desc = "将 USB 连接模式切换为【电脑遥控 (PC Remote)】或【USB 拍摄 Remote】。"
                    )
                    GuideStepItem(
                        stepNum = "5",
                        title = "授权 Android USB 权限",
                        desc = "手机弹出“允许 Alpha Remote 访问该 USB 设备”提示框时，勾选“默认”并点击【确定】。"
                    )
                }
            }
        }
    }
}

@Composable
fun GuideStepItem(
    stepNum: String,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(SonyOrange),
            contentAlignment = Alignment.Center
        ) {
            Text(text = stepNum, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(text = desc, fontSize = 11.sp, color = TextSecondary, lineHeight = 15.sp)
        }
    }
}

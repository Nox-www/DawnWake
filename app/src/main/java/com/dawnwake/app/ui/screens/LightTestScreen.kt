package com.dawnwake.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.data.WakeRuntimeState
import com.dawnwake.app.engine.HeadphoneStatus
import com.dawnwake.app.engine.MicroVibrationEngine
import com.dawnwake.app.engine.TorchHardwareInfo
import com.dawnwake.app.ui.theme.LocalDawnPalette
import kotlin.math.roundToInt

/**
 * 设备自测实验室：
 * 1. 手电筒多档试灯 + 15 秒日出全流程演示
 * 2. 震动幅度全区间（10~255）自由调节 + 儿童锁防误触 + 跟随旋律/心跳/呼吸模式试震
 * 3. 耳机路由守卫与铃声试听
 */
@Composable
fun LightTestScreen(
    config: WakeAlarmConfig,
    runtimeState: WakeRuntimeState,
    torchInfo: TorchHardwareInfo,
    headphoneStatus: HeadphoneStatus,
    mediaVolumePercent: Int,
    isPreviewPlaying: Boolean,
    onSetManualTorchLevel: (Int) -> Unit,
    onStart15SecDemo: () -> Unit,
    onStopDemo: () -> Unit,
    onUpdateVibrationAmplitude: (Int) -> Unit,
    onToggleVibrationChildLock: (Boolean) -> Unit,
    onPlayVibrationTest: () -> Unit,
    onTogglePreviewSound: () -> Unit
) {
    val palette = LocalDawnPalette.current
    var manualLevel by remember { mutableIntStateOf(0) }
    var showUnlockConfirm by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (manualLevel > 0) {
                onSetManualTorchLevel(0)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "设备自测实验室",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary
        )
        Text(
            text = "集成手电筒档位、全区间震动校准（含儿童锁）、耳机通道与铃声试听，睡前一键确认。",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )

        // 卡片 1：手电筒多档试灯 & 15 秒完整演示
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.FlashlightOn,
                    contentDescription = null,
                    tint = palette.dawnAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "手电筒多档试灯（本机支持 ${torchInfo.maxStrengthLevel} 档）",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (0..torchInfo.maxStrengthLevel).forEach { lvl ->
                    val selected = manualLevel == lvl
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.dawnAmber else palette.surfaceTertiary)
                            .clickable(role = Role.RadioButton) {
                                manualLevel = lvl
                                onSetManualTorchLevel(lvl)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (lvl == 0) "关" else "${lvl}档",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) Color(0xFF1A1205) else palette.textPrimary
                        )
                    }
                }
            }

            val isRunning = runtimeState.phase != WakePhase.IDLE
            Button(
                onClick = {
                    if (isRunning) {
                        onStopDemo()
                    } else {
                        manualLevel = 0
                        onStart15SecDemo()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) palette.cautionCoral else palette.dawnAmber
                )
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) {
                        "停止演示（当前第 ${runtimeState.currentTorchLevel}/${runtimeState.maxTorchLevel} 档）"
                    } else {
                        "15 秒日出全流程演示（渐亮 → 峰值 → 耳机/旋律震动）"
                    }
                )
            }
        }

        // 卡片 2：全区间震动校准（10~255）+ 儿童锁
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = null,
                        tint = palette.dawnAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "震动幅度校准（10~255）",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }

                // 儿童锁开关按钮
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (config.vibrationChildLock) palette.safeSageSoft else palette.surfaceTertiary)
                        .border(
                            1.dp,
                            if (config.vibrationChildLock) palette.safeSage else palette.separator,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(role = Role.Button) {
                            if (config.vibrationChildLock) {
                                showUnlockConfirm = true
                            } else {
                                onToggleVibrationChildLock(true)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (config.vibrationChildLock) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (config.vibrationChildLock) "已锁定振幅" else "点击锁定振幅",
                        tint = if (config.vibrationChildLock) palette.safeSage else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (config.vibrationChildLock) "已锁定" else "锁定防误触",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (config.vibrationChildLock) palette.safeSage else palette.textPrimary
                    )
                }
            }

            val zoneTip = when {
                config.vibrationAmplitude <= 45 -> "3 米静音参考区（极轻触感，几乎无桌面共振）"
                config.vibrationAmplitude <= 120 -> "轻中度提醒区（建议放床头实地走开 3 米听测）"
                else -> "强震区（硬木桌面可能产生明显共振声）"
            }
            Text(
                text = "当前振幅：${config.vibrationAmplitude} / 255（${config.vibrationAmplitude * 100 / 255}%）· 模式：${config.vibrationMode.title}\n$zoneTip",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            Slider(
                value = config.vibrationAmplitude.toFloat(),
                onValueChange = { if (!config.vibrationChildLock) onUpdateVibrationAmplitude(it.roundToInt()) },
                enabled = !config.vibrationChildLock,
                valueRange = MicroVibrationEngine.MIN_AMPLITUDE.toFloat()..MicroVibrationEngine.MAX_AMPLITUDE.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = palette.dawnAmber,
                    activeTrackColor = palette.dawnAmber,
                    disabledThumbColor = palette.textSecondary,
                    disabledActiveTrackColor = palette.textSecondary.copy(alpha = 0.4f)
                )
            )

            OutlinedButton(
                onClick = onPlayVibrationTest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("放床头试震 2.5 秒（按当前「${config.vibrationMode.title}」模式）", color = palette.textPrimary)
            }
        }

        // 卡片 3：耳机媒体通道与铃声联合测试
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (headphoneStatus.isConnected) Icons.Rounded.Headphones else Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = if (headphoneStatus.isConnected) palette.safeSage else palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "耳机路由与旋律联合测试",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Text(
                text = if (headphoneStatus.isConnected) {
                    "已连接「${headphoneStatus.deviceName}」· 媒体音量 ${mediaVolumePercent}%\n当前铃声：${config.customAudioName ?: config.soundPreset.title}"
                } else {
                    "未检测到蓝牙或有线耳机。\n防外放保护生效中：明早到达闹钟将 100% 静音，仅保留手电筒与震动。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            OutlinedButton(
                onClick = onTogglePreviewSound,
                enabled = headphoneStatus.isConnected || isPreviewPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (headphoneStatus.isConnected || isPreviewPlaying) palette.dawnAmber else palette.textSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isPreviewPlaying -> "停止铃声与旋律震动联测"
                        headphoneStatus.isConnected -> "试听铃声 + 跟随旋律震动联测"
                        else -> "连接耳机后可试听（严禁外放）"
                    },
                    color = if (headphoneStatus.isConnected || isPreviewPlaying) palette.textPrimary else palette.textSecondary
                )
            }
        }
    }

    if (showUnlockConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlockConfirm = false },
            containerColor = palette.surfaceElevated,
            title = { Text("解除振幅儿童锁？", color = palette.textPrimary) },
            text = {
                Text(
                    "解锁后可以自由拖动 10~255 全区间振幅滑块。调好后建议重新锁定，防止夜间误触调成强震。",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onToggleVibrationChildLock(false)
                        showUnlockConfirm = false
                    }
                ) {
                    Text("确认解锁", color = palette.dawnAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockConfirm = false }) {
                    Text("保持锁定", color = palette.textSecondary)
                }
            }
        )
    }
}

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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
 * 硬件实测实验室：
 * 1. OPPO 4 档手电筒逐档点亮实测
 * 2. 15 秒完整日出光唤醒 + 仅耳机响铃 + 极微震动端到端演示
 * 3. 3 米外静音震动强度微调与实地试震
 */
@Composable
fun LightTestScreen(
    config: WakeAlarmConfig,
    runtimeState: WakeRuntimeState,
    torchInfo: TorchHardwareInfo,
    headphoneStatus: HeadphoneStatus,
    onSetManualTorchLevel: (Int) -> Unit,
    onStart15SecDemo: () -> Unit,
    onStopDemo: () -> Unit,
    onUpdateVibrationAmplitude: (Int) -> Unit,
    onPlayQuietVibrationTest: (Int) -> Unit
) {
    val palette = LocalDawnPalette.current
    var manualLevel by remember { mutableIntStateOf(0) }

    // 离开本页时自动关闭手动试灯，避免忘关手电筒耗电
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
            text = "硬件调光与静音实测",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary
        )
        Text(
            text = "睡前花 15 秒验证手电筒档位、耳机路由与 3 米静音震动，确保明早万无一失。",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )

        // 卡片 1：手电筒多档硬件实测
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
                        "15 秒日出全流程演示（光渐亮 → 峰值 → 耳机/微震）"
                    }
                )
            }
        }

        // 卡片 2：3 米外不可闻极微震动微调
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    text = "3 米静音震动校准",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Text(
                text = "当前振幅：${config.vibrationAmplitude} / 255（约 ${config.vibrationAmplitude * 100 / 255}% 强度）。已锁死上限为 60/255，采用短脉冲消除桌面共振噪音。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )

            Slider(
                value = config.vibrationAmplitude.toFloat(),
                onValueChange = { onUpdateVibrationAmplitude(it.roundToInt()) },
                valueRange = MicroVibrationEngine.MIN_AMPLITUDE.toFloat()..MicroVibrationEngine.MAX_AMPLITUDE.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = palette.dawnAmber,
                    activeTrackColor = palette.dawnAmber
                )
            )

            OutlinedButton(
                onClick = { onPlayQuietVibrationTest(config.vibrationAmplitude) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("放床头试震 2 秒（走开 3 米验证是否听不见）", color = palette.textPrimary)
            }
        }

        // 卡片 3：耳机媒体通道防外放实时状态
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
                    text = "耳机路由实时守卫",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Text(
                text = if (headphoneStatus.isConnected) {
                    "状态：已连接「${headphoneStatus.deviceName}」\n通道：${headphoneStatus.connectionType}\n明早闹钟将仅通过耳机渐强播放，若中途断开立即静音。"
                } else {
                    "状态：未检测到蓝牙或有线耳机\n保护策略：明早到达闹钟时刻将 100% 静音，仅保留手电筒光唤醒与极微震动，绝不外放。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

package com.dawnwake.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.LightCurveType
import com.dawnwake.app.data.VibrationPatternMode
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.data.WakeRuntimeState
import com.dawnwake.app.engine.HeadphoneStatus
import com.dawnwake.app.engine.TorchHardwareInfo
import com.dawnwake.app.scheduler.AlarmScheduler
import com.dawnwake.app.system.GuardSnapshot
import com.dawnwake.app.ui.components.DawnCurveVisualizer
import com.dawnwake.app.ui.theme.LocalDawnPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WakeHomeScreen(
    config: WakeAlarmConfig,
    runtimeState: WakeRuntimeState,
    torchInfo: TorchHardwareInfo,
    headphoneStatus: HeadphoneStatus,
    mediaVolumePercent: Int,
    isPreviewPlaying: Boolean,
    guardSnapshot: GuardSnapshot,
    onUpdateConfig: (WakeAlarmConfig) -> Unit,
    onPickCustomAudio: () -> Unit,
    onTogglePreviewSound: () -> Unit,
    onDismissActiveWake: () -> Unit,
    onNavigateToLab: () -> Unit,
    onNavigateToGuard: () -> Unit
) {
    val palette = LocalDawnPalette.current
    var showTimePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 顶部标题与硬件档位标识
        Column {
            Text(
                text = "晨曦光唤醒",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary
            )
            Text(
                text = "已识别 ${torchInfo.maxStrengthLevel} 档手电筒 · 仅耳机媒体通道",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }

        // 若正在执行光唤醒或演示，顶部显示醒目控制条
        if (runtimeState.phase != WakePhase.IDLE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.dawnAmberSoft)
                    .border(1.dp, palette.dawnAmber.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (runtimeState.phase == WakePhase.LIGHT_RAMPING) {
                            "光唤醒进行中 · 第 ${runtimeState.currentTorchLevel}/${runtimeState.maxTorchLevel} 档"
                        } else {
                            "已达峰值亮度 · 唤醒中"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (runtimeState.headphoneConnected) {
                            "耳机已连接，仅耳机输出"
                        } else {
                            "未连接耳机，已严格静音"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Button(
                    onClick = onDismissActiveWake,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dawnAmber)
                ) {
                    Text("立即关闭")
                }
            }
        }

        // 守护状态轻量横幅
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (guardSnapshot.allRequiredReady) palette.safeSageSoft else palette.cautionCoralSoft
                )
                .clickable(role = Role.Button, onClick = onNavigateToGuard)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (guardSnapshot.allRequiredReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (guardSnapshot.allRequiredReady) palette.safeSage else palette.cautionCoral,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (guardSnapshot.allRequiredReady) {
                    "次日必响权限已就绪（${guardSnapshot.requiredGrantedCount}/${guardSnapshot.requiredCount}）"
                } else {
                    "还有 ${guardSnapshot.requiredCount - guardSnapshot.requiredGrantedCount} 项必响权限未开启，点此一键配置"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "进入守护中心",
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        // 核心主卡片：大号时间 + 开关 + 晨曦光弧曲线
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.surfaceElevated)
                .border(1.dp, palette.separator, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { showTimePicker = true }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    Text(
                        text = config.formattedTime(),
                        style = MaterialTheme.typography.displayLarge,
                        color = if (config.enabled) palette.textPrimary else palette.textSecondary
                    )
                    Text(
                        text = "${AlarmScheduler.formatRepeatDays(config.repeatDays)} · ${config.lightStartFormatted()} 启光（点击改时间）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = { enabled ->
                        onUpdateConfig(config.copy(enabled = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.dawnAmber
                    )
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            DawnCurveVisualizer(
                curveType = config.curveType,
                maxTorchLevels = torchInfo.maxStrengthLevel,
                durationMinutes = config.lightDurationMinutes,
                lightStartLabel = config.lightStartFormatted(),
                alarmTimeLabel = config.formattedTime(),
                activeProgress = if (runtimeState.phase != WakePhase.IDLE) runtimeState.progress else null
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "睡前请将手机屏幕朝下平放，背面手电筒朝向天花板漫反射最柔和护眼。",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = palette.separator)
            Spacer(modifier = Modifier.height(14.dp))

            val dayLabels = listOf(1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六", 7 to "日")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                dayLabels.forEach { (dayNum, label) ->
                    val selected = dayNum in config.repeatDays
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) palette.dawnAmber else palette.surfaceTertiary)
                            .clickable(role = Role.Checkbox) {
                                val next = if (selected) config.repeatDays - dayNum else config.repeatDays + dayNum
                                onUpdateConfig(config.copy(repeatDays = next))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF1A1205) else palette.textSecondary
                        )
                    }
                }
            }
        }

        // 光唤醒物理与生物钟参数卡片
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
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = palette.dawnAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "光唤醒节律",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            Text(
                text = "提前启光窗口：${config.lightDurationMinutes} 分钟",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15, 20, 30, 45).forEach { mins ->
                    val active = config.lightDurationMinutes == mins
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) palette.dawnAmberSoft else palette.surfaceTertiary)
                            .border(
                                width = 1.dp,
                                color = if (active) palette.dawnAmber else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable(role = Role.RadioButton) {
                                onUpdateConfig(config.copy(lightDurationMinutes = mins))
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "${mins}分钟",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (active) palette.dawnAmber else palette.textPrimary
                        )
                    }
                }
            }

            LightCurveType.entries.forEach { curve ->
                val selected = config.curveType == curve
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) palette.dawnAmberSoft else palette.surfaceTertiary)
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.dawnAmber else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(role = Role.RadioButton) {
                            onUpdateConfig(config.copy(curveType = curve))
                        }
                        .padding(14.dp)
                ) {
                    Text(
                        text = curve.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = curve.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) palette.dawnAmber else palette.textSecondary
                    )
                    if (selected) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = curve.scienceNote,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }

        // 仅耳机铃声与 MP3 导入卡片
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
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = palette.dawnAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "闹钟铃声（仅耳机媒体通道）",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }

            // 实时耳机状态 + 媒体音量防呆提醒
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (headphoneStatus.isConnected) palette.safeSageSoft else palette.surfaceTertiary)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (headphoneStatus.isConnected) Icons.Rounded.Headphones else Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = if (headphoneStatus.isConnected) palette.safeSage else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (headphoneStatus.isConnected) {
                        "已连「${headphoneStatus.deviceName}」· 当前媒体音量 ${mediaVolumePercent}%"
                    } else {
                        "未连耳机：明早自动静音，绝不外放"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
            }

            SettingToggleRow(
                title = "仅耳机媒体通道响铃",
                subtitle = "只走媒体通道（USAGE_MEDIA）；蓝牙/有线耳机断开时毫秒级静音",
                checked = config.headphoneAudioEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(headphoneAudioEnabled = it)) }
            )

            if (config.headphoneAudioEnabled) {
                // 内置 5 种音色 + 自定义 MP3 列表
                AlarmSoundPreset.entries.forEach { preset ->
                    val selected = config.soundPreset == preset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.dawnAmberSoft else palette.surfaceTertiary)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.dawnAmber else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable(role = Role.RadioButton) {
                                if (preset == AlarmSoundPreset.CUSTOM_MP3 && config.customAudioUri == null) {
                                    onPickCustomAudio()
                                } else {
                                    onUpdateConfig(config.copy(soundPreset = preset))
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary
                            )
                            Text(
                                text = if (preset == AlarmSoundPreset.CUSTOM_MP3 && !config.customAudioName.isNullOrBlank()) {
                                    "已导入：${config.customAudioName}"
                                } else {
                                    preset.subtitle
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) palette.dawnAmber else palette.textSecondary
                            )
                        }
                        if (preset == AlarmSoundPreset.CUSTOM_MP3) {
                            TextButton(onClick = onPickCustomAudio) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (config.customAudioUri == null) "导入 MP3" else "更换", color = palette.dawnAmber)
                            }
                        }
                    }
                }

                // 耳机试听按钮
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
                            isPreviewPlaying -> "停止试听"
                            headphoneStatus.isConnected -> "耳机试听当前铃声（同步感受旋律震动）"
                            else -> "请先连接耳机后再试听（防外放保护）"
                        },
                        color = if (headphoneStatus.isConnected || isPreviewPlaying) palette.textPrimary else palette.textSecondary
                    )
                }

                // 耳机响铃自动音量防呆校准
                Text(
                    text = "响铃时自动校准耳机媒体音量（防睡前误调 0% 听不见）",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "不自动调", 25 to "25%", 35 to "35% 推荐", 50 to "50%").forEach { (pct, text) ->
                        val active = config.autoHeadphoneVolumePercent == pct
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.dawnAmberSoft else palette.surfaceTertiary)
                                .border(
                                    1.dp,
                                    if (active) palette.dawnAmber else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(role = Role.RadioButton) {
                                    onUpdateConfig(config.copy(autoHeadphoneVolumePercent = pct))
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) palette.dawnAmber else palette.textPrimary
                            )
                        }
                    }
                }
            }
        }

        // 震动频率与振幅卡片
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
                        text = "震动频率与强度",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }
                if (config.vibrationChildLock) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "振幅已锁定",
                            tint = palette.safeSage,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("已锁", style = MaterialTheme.typography.labelMedium, color = palette.safeSage)
                    }
                }
            }

            SettingToggleRow(
                title = "开启闹钟震动",
                subtitle = "当前振幅 ${config.vibrationAmplitude}/255（${config.vibrationAmplitude * 100 / 255}%）",
                checked = config.microVibrationEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(microVibrationEnabled = it)) }
            )

            if (config.microVibrationEnabled) {
                VibrationPatternMode.entries.forEach { mode ->
                    val selected = config.vibrationMode == mode
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.dawnAmberSoft else palette.surfaceTertiary)
                            .border(
                                1.dp,
                                if (selected) palette.dawnAmber else Color.Transparent,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(role = Role.RadioButton) {
                                onUpdateConfig(config.copy(vibrationMode = mode))
                            }
                            .padding(12.dp)
                    ) {
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) palette.dawnAmber else palette.textSecondary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onNavigateToLab,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("前往「设备自测」调节振幅（10~255）、开启儿童锁并试震", color = palette.dawnAmber)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = config.hour,
            initialMinute = config.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = palette.surfaceElevated,
            title = { Text("设定唤醒时间", color = palette.textPrimary) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateConfig(
                            config.copy(
                                hour = pickerState.hour,
                                minute = pickerState.minute,
                                enabled = true
                            )
                        )
                        showTimePicker = false
                    }
                ) {
                    Text("保存并开启", color = palette.dawnAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("取消", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalDawnPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.dawnAmber
            )
        )
    }
}

package com.dawnwake.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.dawnwake.app.scheduler.AlarmScheduler
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.AlarmSoundPreset
import com.dawnwake.app.data.removeCustomTrack
import com.dawnwake.app.data.selectCustomTrack
import com.dawnwake.app.data.LightCurveType
import com.dawnwake.app.data.LightSourceMode
import com.dawnwake.app.data.VibrationPatternMode
import com.dawnwake.app.data.WakeAlarmConfig
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.data.WakeRuntimeState
import com.dawnwake.app.engine.HeadphoneStatus
import com.dawnwake.app.engine.MicroVibrationEngine
import com.dawnwake.app.system.GuardCheckItem
import com.dawnwake.app.system.GuardSnapshot
import com.dawnwake.app.ui.theme.LocalDawnPalette
import kotlin.math.roundToInt

/**
 * 「微光 · Glimmer」天光仪主界面
 *
 * - 黑夜模式：深蓝夜空基底（#070D1C），恒定不闪烁；
 * - 白天模式：晨雾浅暖白基底，深浅切换时自动平滑色彩过渡；
 * - 主屏：原地直调 86sp 巨型时间 + 15 秒屏幕日出实测；
 * - 底部三枚雕塑按键：左「唤醒设置」（已合并） · 中「启/停光环主开关」 · 右「次日守护」（带实时检测）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyspaceMainScreen(
    config: WakeAlarmConfig,
    runtimeState: WakeRuntimeState,
    headphoneStatus: HeadphoneStatus,
    guardSnapshot: GuardSnapshot,
    playingPreset: AlarmSoundPreset?,
    isDarkTheme: Boolean,
    onToggleThemePreview: () -> Unit,
    onUpdateConfig: (WakeAlarmConfig) -> Unit,
    onPickCustomAudio: () -> Unit,
    previewUri: String?,
    onEditCustomAudio: ((WakeAlarmConfig) -> WakeAlarmConfig) -> Unit,
    onPreviewSound: (AlarmSoundPreset, String?) -> Unit,
    onStopPreviewSound: () -> Unit,
    onPlayVibrationTest: () -> Unit,
    onStart15SecSunriseDemo: () -> Unit,
    onSchedule10SecLockscreenTest: () -> Unit,
    onDismissActiveWake: () -> Unit,
    onRefreshGuard: () -> Unit,
    onGuardActionClick: (String) -> Unit,
    onOpenColorOsAutoStart: () -> Unit,
    onOpenAppDetails: () -> Unit
) {
    val palette = LocalDawnPalette.current
    var editingUnit by remember { mutableStateOf("none") } // "none" | "hour" | "minute"
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showGuardSheet by remember { mutableStateOf(false) }
    var showUnlockConfirm by remember { mutableStateOf(false) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(config.hour, config.minute, config.enabled) {
        while (true) {
            now = ZonedDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val repeatLabel = AlarmScheduler.formatRepeatDays(config.repeatDays)
    val pendingChecks = guardSnapshot.requiredCount - guardSnapshot.requiredGrantedCount

    fun shiftMinutes(delta: Int) {
        var total = (config.hour * 60 + config.minute + delta) % (24 * 60)
        if (total < 0) total += 24 * 60
        onUpdateConfig(config.copy(hour = total / 60, minute = total % 60, enabled = true))
    }

    fun stepUnit(dir: Int) {
        if (editingUnit == "hour") {
            val nh = (config.hour + dir + 24) % 24
            onUpdateConfig(config.copy(hour = nh, enabled = true))
        } else if (editingUnit == "minute") {
            val nm = (config.minute + dir + 60) % 60
            onUpdateConfig(config.copy(minute = nm, enabled = true))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surfaceBase)
    ) {
        // 恒定静态天光光圈与光学刻度（绝不呼吸闪烁；仅随日/夜主题切换平滑过渡颜色）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.41f)
            val radius = size.minDimension * 0.62f
            val alphaFactor = if (config.enabled) 1f else 0.35f

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to palette.sunCore.copy(alpha = (if (palette.isDark) 0.36f else 0.50f) * alphaFactor),
                        0.28f to palette.sunMid.copy(alpha = (if (palette.isDark) 0.24f else 0.28f) * alphaFactor),
                        0.68f to palette.dawnAmber.copy(alpha = (if (palette.isDark) 0.08f else 0.10f) * alphaFactor),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // 精密光学同心圆刻度
            drawCircle(
                color = palette.separator,
                radius = 138.dp.toPx(),
                center = center,
                style = Stroke(width = 0.8.dp.toPx())
            )
            drawCircle(
                color = palette.separator.copy(alpha = 0.55f),
                radius = 170.dp.toPx(),
                center = center,
                style = Stroke(
                    width = 0.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 12f), 0f)
                )
            )
            // 水平地平线基准刻度
            drawLine(
                color = palette.separator,
                start = Offset(size.width * 0.08f, center.y),
                end = Offset(size.width * 0.22f, center.y),
                strokeWidth = 0.8.dp.toPx()
            )
            drawLine(
                color = palette.separator,
                start = Offset(size.width * 0.78f, center.y),
                end = Offset(size.width * 0.92f, center.y),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部极简仪器栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "微光",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "GLIMMER",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 日/夜色彩自然过渡切换按钮
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                            .border(0.8.dp, palette.separator, CircleShape)
                            .clickable(role = Role.Button, onClick = onToggleThemePreview),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = "切换昼夜外观",
                            tint = palette.dawnAmber,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // ARMED / STANDBY 状态胶囊
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceElevated)
                            .border(0.8.dp, palette.separator, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (config.enabled) palette.dawnAmber else palette.textSecondary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (config.enabled) "已开启" else "已关闭",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (config.enabled) palette.textPrimary else palette.textSecondary
                        )
                    }
                }
            }

            // 中央绝对主角：原地直调巨型时间 + 15 秒实测入口
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = when (runtimeState.phase) {
                        WakePhase.LIGHT_RAMPING -> "正在渐亮 · ${(runtimeState.progress * 100).toInt()}%"
                        WakePhase.ALARM_RINGING -> "已到唤醒时间"
                        WakePhase.IDLE -> AlarmScheduler.planLabel(config, now)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (config.enabled) palette.dawnAmber else palette.textSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))

                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val digits = (maxWidth.value - 52f).coerceIn(130f, 300f) / 3.5f
                    val clockStyle = MaterialTheme.typography.displayLarge.copy(
                        fontSize = (digits / LocalDensity.current.fontScale).sp,
                        lineHeight = ((digits + 8f) / LocalDensity.current.fontScale).sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (editingUnit == "hour") palette.dawnAmberSoft else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (editingUnit == "hour") palette.dawnAmber else Color.Transparent,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { editingUnit = if (editingUnit == "hour") "none" else "hour" }
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "%02d".format(config.hour),
                                style = clockStyle,
                                    maxLines = 1,
                                color = if (config.enabled) palette.textPrimary else palette.textSecondary
                            )
                        }

                        Text(
                            text = ":",
                            style = clockStyle,
                                maxLines = 1,
                            color = if (config.enabled) palette.dawnAmber else palette.textSecondary
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (editingUnit == "minute") palette.dawnAmberSoft else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (editingUnit == "minute") palette.dawnAmber else Color.Transparent,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { editingUnit = if (editingUnit == "minute") "none" else "minute" }
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "%02d".format(config.minute),
                                style = clockStyle,
                                    maxLines = 1,
                                color = if (config.enabled) palette.textPrimary else palette.textSecondary
                            )
                        }
                    }

                }
                Text(
                    text = "$repeatLabel · ${if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) "屏幕日出" else "手电筒"} · 提前 ${config.lightDurationMinutes} 分钟",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = palette.textSecondary,
                    modifier = Modifier.clickable { showSettingsSheet = true }.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))

                // 原地步进条
                if (editingUnit != "none") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(19.dp))
                                .background(palette.surfaceElevated)
                                .border(0.8.dp, palette.separator, RoundedCornerShape(19.dp))
                                .clickable { stepUnit(-1) }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (editingUnit == "hour") "-1 时" else "-1 分", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(19.dp))
                                .background(palette.dawnAmber)
                                .clickable { editingUnit = "none" }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) {
                            Text("完成", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF140D04))
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(19.dp))
                                .background(palette.surfaceElevated)
                                .border(0.8.dp, palette.separator, RoundedCornerShape(19.dp))
                                .clickable { stepUnit(1) }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (editingUnit == "hour") "+1 时" else "+1 分", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                } else {
                    Row(modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("−15分" to -15, "−5分" to -5, "+5分" to 5, "+15分" to 15).forEach { (label, delta) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.surfaceElevated)
                                    .border(0.8.dp, palette.separator, RoundedCornerShape(16.dp))
                                    .clickable { shiftMinutes(delta) }
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))

                // 15 秒屏幕日出实测胶囊（或运行中一键关闭）
                if (runtimeState.phase != WakePhase.IDLE) {
                    Button(
                        onClick = onDismissActiveWake,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.cautionCoral),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("正在运行 · 点击立即关闭")
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(palette.dawnAmberSoft)
                            .border(0.8.dp, palette.dawnAmber.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                            .clickable(role = Role.Button, onClick = onStart15SecSunriseDemo)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = palette.dawnAmber, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (config.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                                "预览屏幕日出 · 15 秒"
                            } else {
                                "预览手电筒 · 15 秒"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val sound = when {
                    !config.headphoneAudioEnabled -> "铃声已关"
                    !headphoneStatus.isConnected -> "未接耳机，响铃时静音"
                    config.soundPreset == AlarmSoundPreset.CUSTOM_MP3 && config.shuffleCustomAudio ->
                        "随机铃声 · ${config.customAudioTracks.size} 首"
                    config.soundPreset == AlarmSoundPreset.CUSTOM_MP3 -> config.customAudioName ?: "自定义铃声"
                    else -> config.soundPreset.title
                }
                Text(
                    text = "$sound · ${if (config.microVibrationEnabled) "振动 ${config.vibrationAmplitude}" else "振动已关"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                if (pendingChecks > 0) {
                    TextButton(onClick = { onRefreshGuard(); showGuardSheet = true }) {
                        Text("还有 $pendingChecks 项唤醒设置待检查", color = palette.cautionCoral)
                    }
                }
            }

            // 底部三枚雕塑感仪器按键：左「唤醒设置（已合并）」 · 中「巨型主开关」 · 右「次日守护（带实时检测红/绿点）」
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左下角：唤醒设置（合并）
                Column(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .border(0.8.dp, palette.separator, CircleShape)
                        .clickable(role = Role.Button) { showSettingsSheet = true },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "唤醒设置", tint = palette.textPrimary, modifier = Modifier.size(21.dp))
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("唤醒设置", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                }

                // 中央：巨型光环启停开关
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(if (config.enabled) palette.dawnAmberSoft else palette.surfaceElevated)
                        .border(
                            width = 1.2.dp,
                            color = if (config.enabled) palette.dawnAmber else palette.separator,
                            shape = CircleShape
                        )
                        .clickable(role = Role.Switch) {
                            onUpdateConfig(config.copy(enabled = !config.enabled))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(if (config.enabled) palette.dawnAmber else palette.surfaceTertiary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (config.enabled) Icons.Rounded.WbSunny else Icons.Rounded.DarkMode,
                            contentDescription = if (config.enabled) "关闭闹钟" else "开启闹钟",
                            tint = if (config.enabled) Color(0xFF140D04) else palette.textSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // 右下角：次日守护（带实时体检状态指示点）
                Box(contentAlignment = Alignment.TopEnd) {
                    Column(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                            .border(
                                width = 0.8.dp,
                                color = if (guardSnapshot.allRequiredReady) palette.safeSage.copy(alpha = 0.5f) else palette.cautionCoral.copy(alpha = 0.7f),
                                shape = CircleShape
                            )
                            .clickable(role = Role.Button) {
                                onRefreshGuard()
                                showGuardSheet = true
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = "次日守护",
                            tint = if (guardSnapshot.allRequiredReady) palette.safeSage else palette.cautionCoral,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text("次日守护", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    }
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (guardSnapshot.allRequiredReady) palette.safeSage else palette.cautionCoral)
                    )
                }
            }
        }
    }

    // 合并后的「唤醒设置」抽屉
    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                onStopPreviewSound()
                showSettingsSheet = false
            },
            sheetState = sheetState,
            containerColor = palette.surfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("唤醒设置", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)

                // 重复日期和起亮时间
                SectionLabel("重复 · $repeatLabel")
                val dayLabels = listOf(1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六", 7 to "日")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayLabels.forEach { (num, lbl) ->
                        val active = num in config.repeatDays
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (active) palette.dawnAmber else palette.surfaceTertiary)
                                .clickable {
                                    val next = if (active) config.repeatDays - num else config.repeatDays + num
                                    onUpdateConfig(config.copy(repeatDays = next))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, style = MaterialTheme.typography.bodyMedium, color = if (active) Color(0xFF140D04) else palette.textSecondary)
                        }
                    }
                }

                SectionLabel("提前 ${config.lightDurationMinutes} 分钟起亮")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 20, 30, 45).forEach { mins ->
                        val active = config.lightDurationMinutes == mins
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) palette.dawnAmberSoft else palette.surfaceTertiary)
                                .border(1.dp, if (active) palette.dawnAmber else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { onUpdateConfig(config.copy(lightDurationMinutes = mins)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${mins}分", style = MaterialTheme.typography.bodyLarge, color = if (active) palette.dawnAmber else palette.textPrimary)
                        }
                    }
                }

                // 光源模式（默认屏幕日出，可选手电筒）
                SectionLabel("光源模式")
                LightSourceMode.entries.forEach { mode ->
                    val selected = config.lightSourceMode == mode
                    OptionCard(
                        title = mode.title,
                        subtitle = mode.subtitle,
                        selected = selected,
                        onClick = { onUpdateConfig(config.copy(lightSourceMode = mode)) }
                    )
                }

                // 3. 生物钟调光曲线
                SectionLabel("调光曲线")
                LightCurveType.entries.forEach { curve ->
                    OptionCard(
                        title = curve.title,
                        subtitle = curve.subtitle,
                        selected = config.curveType == curve,
                        onClick = { onUpdateConfig(config.copy(curveType = curve)) }
                    )
                }

                HorizontalDivider(color = palette.separator)

                // 4. 10 首高质量内置铃声（免耳机直接试听）+ 导入本地 MP3 + 仅耳机开关
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("闹钟仅耳机媒体通道播放", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        Text("试听不限耳机；正式闹钟未连耳机则 100% 静音", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                    Switch(
                        checked = config.headphoneAudioEnabled,
                        onCheckedChange = { onUpdateConfig(config.copy(headphoneAudioEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.dawnAmber)
                    )
                }

                SectionLabel("内置铃声点按试听 · 本地铃声可多选")
                AlarmSoundPreset.entries.forEach { preset ->
                    val selected = config.soundPreset == preset
                    val isPlaying = playingPreset == preset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.dawnAmberSoft else palette.surfaceTertiary)
                            .border(1.dp, if (selected) palette.dawnAmber else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable {
                                if (preset == AlarmSoundPreset.CUSTOM_MP3 && config.customAudioUri == null) {
                                    onPickCustomAudio()
                                } else {
                                    if (preset == AlarmSoundPreset.CUSTOM_MP3) {
                                        onEditCustomAudio { it.copy(soundPreset = preset) }
                                    } else {
                                        onUpdateConfig(config.copy(soundPreset = preset))
                                        onPreviewSound(preset, null)
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${preset.title}  ·  ${preset.category}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) palette.dawnAmber else palette.textPrimary
                            )
                            Text(
                                text = if (preset == AlarmSoundPreset.CUSTOM_MP3 && !config.customAudioName.isNullOrBlank()) {
                                    val count = config.customAudioTracks.size
                                    if (config.shuffleCustomAudio) "随机播放 · $count 首"
                                    else "共 $count 首 · 固定播放：${config.customAudioName}"
                                } else {
                                    preset.subtitle
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                        if (preset == AlarmSoundPreset.CUSTOM_MP3) {
                            TextButton(onClick = onPickCustomAudio) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("添加", color = palette.dawnAmber)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) palette.dawnAmber else palette.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "停止试听" else "试听",
                                    tint = if (isPlaying) Color(0xFF140D04) else palette.dawnAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (config.customAudioTracks.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("随机播放", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                            Text(
                                if (config.customAudioTracks.size > 1) "每次响铃随机选一首，点歌名可改为固定播放"
                                else "再添加一首即可开启随机播放",
                                style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary
                            )
                        }
                        Switch(
                            checked = config.soundPreset == AlarmSoundPreset.CUSTOM_MP3 && config.shuffleCustomAudio,
                            enabled = config.customAudioTracks.size > 1,
                            onCheckedChange = { enabled ->
                                onEditCustomAudio { current ->
                                    if (current.customAudioTracks.size < 2) current
                                    else current.copy(soundPreset = AlarmSoundPreset.CUSTOM_MP3, shuffleCustomAudio = enabled)
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.dawnAmber)
                        )
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(config.customAudioTracks, key = { it.uri }) { track ->
                            val fixed = config.soundPreset == AlarmSoundPreset.CUSTOM_MP3 &&
                                !config.shuffleCustomAudio && config.customAudioUri == track.uri
                            val playing = playingPreset == AlarmSoundPreset.CUSTOM_MP3 && previewUri == track.uri
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (fixed) "✓  ${track.name}" else track.name,
                                    modifier = Modifier.weight(1f)
                                        .clickable(role = Role.Button) { onEditCustomAudio { it.selectCustomTrack(track.uri) } }
                                        .padding(vertical = 12.dp),
                                    color = if (fixed) palette.dawnAmber else palette.textPrimary,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                IconButton(onClick = { onPreviewSound(AlarmSoundPreset.CUSTOM_MP3, track.uri) }) {
                                    Icon(
                                        if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playing) "停止试听" else "试听 ${track.name}",
                                        tint = palette.dawnAmber
                                    )
                                }
                                TextButton(onClick = { onEditCustomAudio { it.removeCustomTrack(track.uri) } }) {
                                    Text("移除", color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.separator)

                var amplitude by remember(config.vibrationAmplitude) { mutableStateOf(config.vibrationAmplitude.toFloat()) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("唤醒振动", modifier = Modifier.weight(1f), color = palette.textPrimary)
                    Switch(checked = config.microVibrationEnabled, onCheckedChange = {
                        onUpdateConfig(config.copy(microVibrationEnabled = it))
                    })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("振幅 ${amplitude.roundToInt()} / 255")
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (config.vibrationChildLock) palette.safeSageSoft else palette.surfaceTertiary)
                            .clickable {
                                if (config.vibrationChildLock) {
                                    showUnlockConfirm = true
                                } else {
                                    onUpdateConfig(config.copy(vibrationChildLock = true))
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (config.vibrationChildLock) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (config.vibrationChildLock) palette.safeSage else palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (config.vibrationChildLock) "儿童锁已锁" else "锁定防误触",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (config.vibrationChildLock) palette.safeSage else palette.textPrimary
                        )
                    }
                }

                Slider(
                    value = amplitude,
                    onValueChange = { amplitude = it },
                    onValueChangeFinished = {
                        if (!config.vibrationChildLock) onUpdateConfig(config.copy(vibrationAmplitude = amplitude.roundToInt()))
                    },
                    enabled = !config.vibrationChildLock && config.microVibrationEnabled,
                    valueRange = MicroVibrationEngine.MIN_AMPLITUDE.toFloat()..MicroVibrationEngine.MAX_AMPLITUDE.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.dawnAmber,
                        activeTrackColor = palette.dawnAmber
                    )
                )

                VibrationPatternMode.entries.forEach { mode ->
                    OptionCard(
                        title = mode.title,
                        subtitle = mode.subtitle,
                        selected = config.vibrationMode == mode,
                        onClick = { onUpdateConfig(config.copy(vibrationMode = mode)) }
                    )
                }

                OutlinedButton(
                    onClick = onPlayVibrationTest,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Vibration, contentDescription = null, tint = palette.dawnAmber, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("床头试震 2.5 秒（3 米静音校准）", color = palette.textPrimary)
                }
            }
        }
    }

    // 右下角「次日守护」实时检测抽屉
    if (showGuardSheet) {
        val guardSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showGuardSheet = false },
            sheetState = guardSheetState,
            containerColor = palette.surfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("次日守护 · 实时检测", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                        Text(
                            text = "${guardSnapshot.deviceDisplayName} · 核心就绪 ${guardSnapshot.requiredGrantedCount}/${guardSnapshot.requiredCount}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                    OutlinedButton(onClick = onRefreshGuard) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新检测", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("重新检测")
                    }
                }

                // 逐项实时检测结果
                guardSnapshot.items.sortedBy { if (!it.isRequired) 2 else if (it.isGranted) 1 else 0 }.forEach { item ->
                    GuardCheckRow(item = item, onClick = { onGuardActionClick(item.id) })
                }

                HorizontalDivider(color = palette.separator)

                Button(
                    onClick = {
                        showGuardSheet = false
                        onSchedule10SecLockscreenTest()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.dawnAmber)
                ) {
                    Text("10 秒熄屏测试 · 点击后请立即锁屏")
                }

                if (guardSnapshot.isColorOsFamily) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surfaceTertiary)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ColorOS 锁屏检查", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(
                            text = "1. 后台弹出与锁屏亮屏（最关键）：点击下方「应用详情/权限」→ 权限管理 → 开启「后台弹出界面」与「锁屏显示」；并在「通知管理」开启允许锁屏通知与亮屏\n" +
                                "2. 允许自启动：打开「允许自启动」与「关联启动」\n" +
                                "3. 耗电管理：开启「允许完全后台行为」\n" +
                                "4. 多任务加锁：最近任务右上角「⋮」→「锁定」",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onOpenAppDetails,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("应用详情/权限", color = palette.textPrimary)
                            }
                            OutlinedButton(
                                onClick = onOpenColorOsAutoStart,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("自启动管理", color = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnlockConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlockConfirm = false },
            containerColor = palette.surfaceElevated,
            title = { Text("解除振幅儿童锁？", color = palette.textPrimary) },
            text = { Text("解锁后可自由调节 10~255 全区间振幅，调好后建议重新锁定防误触。", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateConfig(config.copy(vibrationChildLock = false))
                    showUnlockConfirm = false
                }) {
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

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalDawnPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = palette.textSecondary
    )
}

@Composable
private fun OptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalDawnPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.dawnAmberSoft else palette.surfaceTertiary)
            .border(1.dp, if (selected) palette.dawnAmber else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (selected) palette.dawnAmber else palette.textPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
    }
}

@Composable
private fun GuardCheckRow(
    item: GuardCheckItem,
    onClick: () -> Unit
) {
    val palette = LocalDawnPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceTertiary)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (item.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (item.isGranted) palette.safeSage else if (item.isRequired) palette.cautionCoral else palette.textSecondary,
                modifier = Modifier.padding(top = 2.dp).size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(item.title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            }
        }
        if (item.isGranted) {
            Text("已就绪", style = MaterialTheme.typography.labelMedium, color = palette.safeSage)
        } else {
            OutlinedButton(onClick = onClick) {
                Text(item.actionLabel, color = palette.dawnAmber)
            }
        }
    }
}

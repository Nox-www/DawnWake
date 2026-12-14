package com.dawnwake.app.ui.wake

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dawnwake.app.data.LightSourceMode
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.engine.LightCurveEngine
import com.dawnwake.app.receiver.AlarmTriggerReceiver
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.theme.DawnWakeTheme

/**
 * 锁屏全屏屏幕日出唤醒页（v2.0.0）
 *
 * 关键修复：
 * 1. 支持被 AlarmManager.setAlarmClock 直接拉起，并在前台可见态立即拉起 WakeForegroundService。
 * 2. 修复首帧 state.phase == IDLE 误触发 finish() 的竞态自毁 Bug：仅在观测到活跃状态后回落至 IDLE 才自动关闭。
 * 3. 初始亮度从 6% + 可见 1600K 深红余烬起亮，亮屏即清晰可见。
 */
class WakeAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockscreenWakeFlags()
        handleAlarmClockLaunchIfNeeded(intent)

        setContent {
            DawnWakeTheme(darkTheme = true) {
                val state by WakeForegroundService.runtimeState.collectAsState()
                var controlsVisible by remember { mutableStateOf(true) }
                var hasObservedActiveWake by remember { mutableStateOf(state.phase != WakePhase.IDLE) }

                // 仅在真正进入过唤醒阶段、且随后被关闭回到 IDLE 时才自动退出（彻底杜绝启动首帧自毁）
                LaunchedEffect(state.phase) {
                    if (state.phase != WakePhase.IDLE) {
                        hasObservedActiveWake = true
                    } else if (hasObservedActiveWake) {
                        finish()
                    }
                }

                val intensity = LightCurveEngine.continuousIntensity(state.progress, state.curveType)

                // 屏幕日出模式：实时将窗口硬件亮度从 6% 无级拉升到 100%（OPPO Find X8 Ultra ~800 nit）
                LaunchedEffect(intensity, state.lightSourceMode) {
                    if (state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                        val lp = window.attributes
                        lp.screenBrightness = (0.06f + intensity * 0.94f).coerceIn(0.06f, 1.0f)
                        window.attributes = lp
                    }
                }

                val (topArgb, bottomArgb, kelvin) = SunrisePaletteMath.colorsFor(intensity)
                val isBright = state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE && intensity > 0.62f
                val fgPrimary = if (isBright) Color(0xFF1A140E) else Color(0xFFFAF5EC)
                val fgSecondary = if (isBright) Color(0xB31A140E) else Color(0xB8FAF5EC)

                val bgBrush = if (state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                    Brush.verticalGradient(listOf(Color(topArgb), Color(bottomArgb)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF0C152B), Color(0xFF070D1C)))
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { controlsVisible = !controlsVisible }
                        .padding(horizontal = 28.dp, vertical = 48.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.alarmTimeLabel,
                            style = MaterialTheme.typography.displayLarge,
                            color = fgPrimary
                        )
                        Text(
                            text = if (state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                                if (state.phase == WakePhase.ALARM_RINGING) {
                                    "屏幕日出已达峰值 · ${kelvin}K · 100% 亮度"
                                } else {
                                    "屏幕日出渐亮中 · ${kelvin}K · ${(6 + intensity * 94).toInt()}% 亮度"
                                }
                            } else {
                                "手电筒第 ${state.currentTorchLevel}/${state.maxTorchLevel} 档"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = fgPrimary
                        )
                        Text(
                            text = if (state.headphoneConnected) {
                                "耳机「${state.headphoneName ?: "已连接"}」轻柔响铃中"
                            } else {
                                "未连接耳机 · 已保持绝对静音"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = fgSecondary
                        )
                    }

                    if (controlsVisible) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { snoozeAndFinish() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isBright) Color(0x661A140E) else Color(0x66FF9A3C)
                                )
                            ) {
                                Text(
                                    text = "小睡 5 分钟（保持微光）",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = fgPrimary
                                )
                            }

                            Button(
                                onClick = { dismissAndFinish() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFF9A3C),
                                    contentColor = Color(0xFF140D04)
                                )
                            ) {
                                Text(
                                    text = "我醒了 · 关闭微光与闹钟",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockscreenWakeFlags()
        handleAlarmClockLaunchIfNeeded(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // 锁屏卡片可能遮住已启动的窗口，只有获得焦点才能确认交接。
        isCurrentlyVisible = hasFocus
        if (!hasFocus || WakeForegroundService.runtimeState.value.phase == WakePhase.IDLE) return
        runCatching {
            startService(
                Intent(this, WakeForegroundService::class.java).apply {
                    action = WakeForegroundService.ACTION_NOTIFY_ACTIVITY_VISIBLE
                }
            )
        }
    }

    override fun onStop() {
        isCurrentlyVisible = false
        super.onStop()
    }

    @Suppress("DEPRECATION")
    private fun applyLockscreenWakeFlags() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // 移除 FLAG_ALLOW_LOCK_WHILE_SCREEN_ON（该标志会允许锁屏熄灭或压制亮屏！）
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        runCatching {
            val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            val wl = pm.newWakeLock(
                android.os.PowerManager.FULL_WAKE_LOCK or
                    android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    android.os.PowerManager.ON_AFTER_RELEASE,
                "Glimmer:ActivityTurnScreenOn"
            )
            wl.acquire(4_000L)
        }
        val lp = window.attributes
        if (lp.screenBrightness < 0.06f) {
            lp.screenBrightness = 0.06f
            window.attributes = lp
        }
    }

    private fun handleAlarmClockLaunchIfNeeded(launchIntent: Intent?) {
        val fromAlarm = launchIntent?.getBooleanExtra(EXTRA_FROM_ALARM_CLOCK, false) == true
        if (!fromAlarm) return

        val isDemo = launchIntent?.getBooleanExtra(EXTRA_IS_DEMO, false) == true
        val startMillis = launchIntent?.getLongExtra(
            AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS,
            System.currentTimeMillis()
        ) ?: System.currentTimeMillis()
        val targetMillis = launchIntent?.getLongExtra(
            AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS,
            startMillis + 15_000L
        ) ?: (startMillis + 15_000L)

        val serviceIntent = Intent(this, WakeForegroundService::class.java).apply {
            action = if (isDemo) {
                WakeForegroundService.ACTION_START_DEMO
            } else {
                WakeForegroundService.ACTION_START_LIGHT_WAKE
            }
            putExtra(AlarmTriggerReceiver.EXTRA_LIGHT_START_MILLIS, startMillis)
            putExtra(AlarmTriggerReceiver.EXTRA_TARGET_ALARM_MILLIS, targetMillis)
        }
        ContextCompat.startForegroundService(this, serviceIntent)
    }

    private fun snoozeAndFinish() {
        startService(
            Intent(this, WakeForegroundService::class.java).apply {
                action = WakeForegroundService.ACTION_SNOOZE
            }
        )
        finish()
    }

    private fun dismissAndFinish() {
        startService(
            Intent(this, WakeForegroundService::class.java).apply {
                action = WakeForegroundService.ACTION_DISMISS
            }
        )
        finish()
    }

    companion object {
        const val ACTION_ALARM_CLOCK_DIRECT_LAUNCH = "com.dawnwake.app.action.ALARM_CLOCK_DIRECT_LAUNCH"
        const val EXTRA_FROM_ALARM_CLOCK = "extra_from_alarm_clock"
        const val EXTRA_IS_DEMO = "extra_is_demo"

        @Volatile
        var isCurrentlyVisible: Boolean = false
    }
}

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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.LightSourceMode
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.engine.LightCurveEngine
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.theme.DawnWakeTheme

/**
 * 锁屏全屏屏幕日出唤醒页（1600K 深红 → 5600K 晨白 · 无级硬件亮度调节）
 */
class WakeAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        setContent {
            DawnWakeTheme(darkTheme = true) {
                val state by WakeForegroundService.runtimeState.collectAsState()
                var controlsVisible by remember { mutableStateOf(true) }

                // 如果服务回到 IDLE 则自动关闭全屏页
                LaunchedEffect(state.phase) {
                    if (state.phase == WakePhase.IDLE) {
                        finish()
                    }
                }

                val intensity = LightCurveEngine.continuousIntensity(state.progress, state.curveType)

                // 屏幕日出模式：实时将窗口硬件亮度从 2% 无级拉升到 100%（OPPO Find X8 Ultra ~800 nit）
                LaunchedEffect(intensity, state.lightSourceMode) {
                    if (state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                        val lp = window.attributes
                        lp.screenBrightness = (0.02f + intensity * 0.98f).coerceIn(0.02f, 1.0f)
                        window.attributes = lp
                    }
                }

                val (topColor, bottomColor, kelvin) = sunriseColorsFor(intensity)
                val isBright = state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE && intensity > 0.62f
                val fgPrimary = if (isBright) Color(0xFF1A140E) else Color(0xFFFAF5EC)
                val fgSecondary = if (isBright) Color(0xB31A140E) else Color(0xB8FAF5EC)

                val bgBrush = if (state.lightSourceMode == LightSourceMode.SCREEN_SUNRISE) {
                    Brush.verticalGradient(listOf(topColor, bottomColor))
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
                                    "屏幕日出渐亮中 · ${kelvin}K · ${(2 + intensity * 98).toInt()}% 亮度"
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

    private fun sunriseColorsFor(u: Float): Triple<Color, Color, Int> {
        val x = u.coerceIn(0f, 1f)
        return when {
            x < 0.25f -> {
                val t = x / 0.25f
                Triple(
                    lerp(Color(0xFF140604), Color(0xFF8E250E), t),
                    lerp(Color(0xFF080304), Color(0xFF400F0A), t),
                    (1600 + (500 * t)).toInt()
                )
            }
            x < 0.55f -> {
                val t = (x - 0.25f) / 0.30f
                Triple(
                    lerp(Color(0xFF8E250E), Color(0xFFE87624), t),
                    lerp(Color(0xFF400F0A), Color(0xFFB03E16), t),
                    (2100 + (1100 * t)).toInt()
                )
            }
            x < 0.82f -> {
                val t = (x - 0.55f) / 0.27f
                Triple(
                    lerp(Color(0xFFE87624), Color(0xFFFCCE7E), t),
                    lerp(Color(0xFFB03E16), Color(0xFFF2A24C), t),
                    (3200 + (1300 * t)).toInt()
                )
            }
            else -> {
                val t = (x - 0.82f) / 0.18f
                Triple(
                    lerp(Color(0xFFFCCE7E), Color(0xFFFFF9EE), t),
                    lerp(Color(0xFFF2A24C), Color(0xFFFFEACC), t),
                    (4500 + (1100 * t)).toInt()
                )
            }
        }
    }
}

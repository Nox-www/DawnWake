package com.dawnwake.app.ui.wake

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dawnwake.app.data.WakePhase
import com.dawnwake.app.service.WakeForegroundService
import com.dawnwake.app.ui.theme.DawnWakeTheme

/**
 * 锁屏全屏晨曦唤醒页（翻转手机后直接操作，支持小睡 5 分钟或彻底关闭）
 */
class WakeAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            DawnWakeTheme(darkTheme = true) {
                val state by WakeForegroundService.runtimeState.collectAsState()

                val bgBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF2B1C0E),
                        Color(0xFF1A120A),
                        Color(0xFF0D0E12)
                    )
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                        .padding(horizontal = 28.dp, vertical = 48.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = Color(0xFFF5A642),
                            modifier = Modifier.size(52.dp)
                        )
                        Text(
                            text = state.alarmTimeLabel,
                            style = MaterialTheme.typography.displayLarge,
                            color = Color(0xFFF2EFE9)
                        )
                        Text(
                            text = if (state.phase == WakePhase.LIGHT_RAMPING) {
                                "手电筒进行中 · 第 ${state.currentTorchLevel}/${state.maxTorchLevel} 档"
                            } else {
                                "晨曦已达峰值亮度（第 ${state.maxTorchLevel} 档）"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFF5A642)
                        )
                        Text(
                            text = if (state.headphoneConnected) {
                                "耳机「${state.headphoneName ?: "已连接"}」轻柔响铃中"
                            } else {
                                "未连接耳机 · 已保持绝对静音"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB8B2A8)
                        )
                    }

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
                            border = BorderStroke(1.dp, Color(0x66F5A642))
                        ) {
                            Text(
                                text = "小睡 5 分钟（保留 1 档微光）",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFF2EFE9)
                            )
                        }

                        Button(
                            onClick = { dismissAndFinish() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF5A642),
                                contentColor = Color(0xFF1A1205)
                            )
                        ) {
                            Text(
                                text = "我醒了 · 关闭手电筒与闹钟",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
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
}

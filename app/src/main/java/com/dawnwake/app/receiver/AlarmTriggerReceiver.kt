package com.dawnwake.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.dawnwake.app.service.WakeForegroundService

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_START_LIGHT_WAKE && action != ACTION_TRIGGER_ALARM_BACKUP) return

        // 短暂持有 WakeLock 确保从广播安全交接到前台服务
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val handoffLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DawnWake:ReceiverHandoff")
        handoffLock.acquire(10_000L)

        try {
            val serviceIntent = Intent(context, WakeForegroundService::class.java).apply {
                this.action = if (action == ACTION_START_LIGHT_WAKE) {
                    WakeForegroundService.ACTION_START_LIGHT_WAKE
                } else {
                    WakeForegroundService.ACTION_TRIGGER_ALARM_BACKUP
                }
                putExtra(EXTRA_TARGET_ALARM_MILLIS, intent.getLongExtra(EXTRA_TARGET_ALARM_MILLIS, 0L))
                putExtra(EXTRA_LIGHT_START_MILLIS, intent.getLongExtra(EXTRA_LIGHT_START_MILLIS, 0L))
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } finally {
            if (handoffLock.isHeld) {
                handoffLock.release()
            }
        }
    }

    companion object {
        const val ACTION_START_LIGHT_WAKE = "com.dawnwake.app.action.START_LIGHT_WAKE"
        const val ACTION_TRIGGER_ALARM_BACKUP = "com.dawnwake.app.action.TRIGGER_ALARM_BACKUP"
        const val EXTRA_TARGET_ALARM_MILLIS = "extra_target_alarm_millis"
        const val EXTRA_LIGHT_START_MILLIS = "extra_light_start_millis"
    }
}
